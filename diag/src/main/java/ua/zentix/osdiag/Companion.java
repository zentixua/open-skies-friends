package ua.zentix.osdiag;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.stream.Stream;

/**
 * The small process beside each game run, in its own JVM with only this jar (no Minecraft classes). It gathers what
 * the game does not write into the session's folder (Gather) and sends the folder while it grows (Delivery). It
 * outlives the game, however that ends, until everything has arrived; what is left when the computer itself goes down
 * is taken over by the companion of the next run.
 */
public final class Companion {
    static final String BASE = "osdiag";
    static final String GAME_LOCK = "game.lock";
    static final String EXITED = ".exited";
    static final String WORLD = ".world";
    private static final String LOCK = ".lock";
    /** While a game runs on this computer: its own session, or an earlier one beside a newer game. */
    private static final long IN_GAME = 256 << 10;
    private static final long BESIDE_GAME = 128 << 10;
    /** Unsent earlier sessions that keep their pictures and JFR chunks (bounds the disk in every case). */
    private static final int MAX_PENDING = 2;
    private static final int UNSENT_MAX = 20;
    private static final long PATIENCE_MS = 30 * 60_000;
    /** No round of the main loop takes as long, with its requests and waits, unless the computer slept. */
    private static final long ROUND_MAX_MS = 5 * 60_000;

    private Companion() {
    }

    public static void main(String[] args) throws Exception {
        Path gameDir = Path.of(args[0]);
        Path base = gameDir.resolve(BASE);
        Path dir = base.resolve(args[1]);
        Settings settings = Settings.load(gameDir);
        ProcessHandle game = ProcessHandle.of(number(dir, "pid=")).orElse(null);
        boolean server = args[1].contains("-server");
        List<FileLock> locks = new ArrayList<>(List.of(Objects.requireNonNull(lock(dir), "another companion is at work")));
        Gather gather = new Gather(gameDir, dir, server, game);
        Thread gathering = new Thread(() -> {
            Thread hangs = Thread.ofPlatform().name("hangs").start(() -> watch(dir, game));
            while (alive(game)) {
                gather.tick();
                sleep(1000);
            }
            try {
                hangs.join(); // what it writes belongs to the session
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            gather.close();
        }, "gather");
        gathering.start();
        // The server's receiver is its own host: no player's line to spare
        Delivery.Http http = new Delivery.Http(settings.uploadUrl(), settings.uploadKey(), () ->
                server || !gameRunning(base) ? settings.uploadBytesPerSecond()
                        : Math.min(settings.uploadBytesPerSecond(), alive(game) ? IN_GAME : BESIDE_GAME));
        boolean receiver = !settings.uploadUrl().isEmpty();
        List<Delivery> deliveries = new ArrayList<>(List.of(new Delivery(dir, http)));
        // told beside its data: ended by the launcher's or the system's signal, or by its own patience. No mark: killed
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            if (receiver && !deliveries.getFirst().sent()) {
                mark(dir, "the companion ends before all is sent");
            }
        }));
        long unanswered = 0;
        long round = System.currentTimeMillis();
        long nextClock = 0;
        long nextLook = 0;
        int failures = 0;
        leftovers(base);
        if (!receiver) {
            mark(dir, "no upload_url: nothing is sent, the recording stays here");
        }
        while (true) {
            boolean ended = !gathering.isAlive();
            long now = System.currentTimeMillis();
            boolean closed = Files.exists(dir.resolve(Delivery.CLOSED));
            if (ended && !closed) {
                Gather.closeLate(gameDir, dir); // failed at the game's end, a full disk perhaps
            }
            if (now - round > ROUND_MAX_MS) {
                mark(dir, "the companion stood for " + (now - round) / 60_000 + " min: the computer slept");
            }
            // the time asleep is not counted: the receiver is asked again after it
            unanswered = ended && (failures > 0 || !closed) ? unanswered + Math.min(now - round, ROUND_MAX_MS) : 0;
            round = now;
            // no receiver to wait for, sent, or no answer for long after the game's end: then the rest goes with the next run
            if (ended && (!receiver || deliveries.stream().allMatch(Delivery::sent)) || unanswered > PATIENCE_MS) {
                break;
            }
            if (now >= nextLook) {
                nextLook = now + 60_000;
                adopt(gameDir, http, deliveries, locks);
            }
            if (!receiver) {
                sleep(1000);
                continue;
            }
            try {
                if (!ended && now >= nextClock) {
                    clock(http, dir);
                    nextClock = now + 10_000;
                }
                boolean moved = false;
                for (int i = 0; i < deliveries.size() && !moved; i++) {
                    moved = deliveries.get(i).step(); // an earlier session goes when the newest has nothing to send
                }
                failures = 0;
                sleep(moved ? 0 : 1000);
            } catch (IOException | RuntimeException e) {
                if (nextClock == 0) {
                    nextClock = 1;
                    mark(dir, "no clock.csv yet, nothing sent: the receiver: " + e);
                }
                if (failures++ == 0) {
                    log("waiting for the receiver: " + e);
                }
                sleep(Math.min(60_000, 2_500L << Math.min(5, failures)));
            }
        }
        for (Delivery d : deliveries) {
            if (d.sent()) {
                log(d.dir.getFileName() + " sent");
                dropLargeFiles(d.dir);
            }
        }
        prune(base, settings.keepSessions());
    }

    private static void watch(Path dir, ProcessHandle game) {
        Hangs hangs = new Hangs(dir, game == null ? 0 : game.pid());
        for (long last = System.nanoTime(); alive(game); ) {
            sleep(1000);
            long now = System.nanoTime();
            long since = (now - last) / 1_000_000;
            last = now;
            try {
                hangs.look(since);
            } catch (IOException | RuntimeException e) {
                log("watching for hangs: " + e); // a full disk perhaps
            }
        }
    }

    /** The receiver's clock against this one's, with the way there and back: the middle of the exchange is compared. */
    private static void clock(Delivery.Http http, Path dir) throws IOException {
        long t0 = System.currentTimeMillis();
        long n0 = System.nanoTime();
        HttpResponse<String> r = http.send("GET", "/time", new byte[0]);
        long rtt = (System.nanoTime() - n0) / 1_000_000;
        long there = r.headers().firstValueAsLong("X-Time-Ms").orElseThrow(() -> new IOException("no receiver of ours"));
        append(dir.resolve("clock.csv"), "utc_ms,receiver_minus_here_ms,round_trip_ms",
                Stats.csv(t0, there - (t0 + rtt / 2), rtt));
    }

    /**
     * Sessions whose game and companion are gone are sent by this one. Only the newest MAX_PENDING of them keep their
     * large files.
     */
    private static void adopt(Path gameDir, Delivery.Http http, List<Delivery> deliveries, List<FileLock> locks) {
        try {
            Set<Path> known = new HashSet<>();
            deliveries.forEach(d -> known.add(d.dir));
            int pending = 0;
            for (Path dir : sessions(gameDir.resolve(BASE)).reversed()) {
                if (known.contains(dir) || Files.exists(dir.resolve(Delivery.SENT)) || ownerAlive(dir)) {
                    continue;
                }
                FileLock lock = lock(dir);
                if (lock == null) {
                    continue;
                }
                locks.add(lock);
                if (!Files.exists(dir.resolve(Delivery.CLOSED))) {
                    Gather.closeLate(gameDir, dir);
                }
                if (++pending > MAX_PENDING) {
                    dropLargeFiles(dir);
                }
                deliveries.add(new Delivery(dir, http));
                mark(dir, "taken over by the companion of a later run");
            }
        } catch (Throwable t) {
            log("looking for earlier sessions failed: " + t);
        }
    }

    /** The process that recorded the folder, not a later one that got its number. */
    private static boolean ownerAlive(Path dir) {
        long started = number(dir, "start_utc_ms=");
        if (started == 0) {
            return true; // a game that starts this very moment has not written it yet
        }
        return ProcessHandle.of(number(dir, "pid=")).filter(Companion::alive).flatMap(p -> p.info().startInstant())
                .map(at -> at.toEpochMilli() <= started).orElse(false);
    }

    private static boolean alive(ProcessHandle p) {
        return p != null && p.isAlive();
    }

    static long number(Path dir, String key) {
        try (Stream<String> lines = Files.lines(dir.resolve("info.txt"))) {
            return lines.filter(l -> l.startsWith(key)).mapToLong(l -> Long.parseLong(l.substring(key.length()).trim()))
                    .findFirst().orElse(0);
        } catch (IOException | RuntimeException e) {
            return 0;
        }
    }

    /** Held for this process's life; null when another companion has the folder. */
    private static FileLock lock(Path dir) {
        try {
            FileChannel ch = FileChannel.open(dir.resolve(LOCK), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            FileLock lock = ch.tryLock();
            if (lock == null) {
                ch.close();
            }
            return lock;
        } catch (IOException | OverlappingFileLockException e) {
            return null;
        }
    }

    /** A running game holds game.lock for its whole life (Session.start). */
    private static boolean gameRunning(Path base) {
        try (FileChannel ch = FileChannel.open(base.resolve(GAME_LOCK), StandardOpenOption.CREATE,
                StandardOpenOption.WRITE); FileLock l = ch.tryLock()) {
            return l == null;
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * What version 1.0.2 left: zips of sessions that go as folders now, rings outside them, sessions that were sent or
     * given up; of its unsent ones the raw copies of logs, which hold chat.
     */
    private static void leftovers(Path base) {
        try (DirectoryStream<Path> old = Files.newDirectoryStream(base, "{session-*.zip*,jfr-repository,uploader-*.jar}")) {
            for (Path p : old) {
                deleteTree(p);
            }
            for (Path dir : sessions(base)) {
                deleteTree(Files.exists(dir.resolve("uploaded")) || Files.exists(dir.resolve("given_up")) ? dir
                        : dir.resolve("files"));
            }
        } catch (IOException e) {
            log("clearing up after 1.0.2 failed: " + e);
        }
    }

    /** Text stays for the player to look at; the receiver has the rest, or newer sessions need the room. */
    private static void dropLargeFiles(Path dir) throws IOException {
        for (String name : List.of("jfr", "shots", "recording.jfr", "logs/debug.log", "files")) {
            deleteTree(dir.resolve(name));
        }
    }

    /** Sent sessions beyond the kept ones go, and unsent ones when the receiver took nothing for many runs. */
    private static void prune(Path base, int keep) throws IOException {
        List<Path> done = sessions(base);
        for (int i = 0; i < done.size() - UNSENT_MAX; i++) {
            deleteTree(done.get(i));
        }
        done.removeIf(d -> !Files.exists(d.resolve(Delivery.SENT)));
        for (int i = 0; i < done.size() - keep; i++) {
            deleteTree(done.get(i));
        }
    }

    private static List<Path> sessions(Path base) throws IOException {
        List<Path> out = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(base, "session-*")) {
            for (Path p : ds) {
                if (Files.isDirectory(p)) {
                    out.add(p);
                }
            }
        }
        out.sort(Comparator.comparing(p -> p.getFileName().toString()));
        return out;
    }

    static void deleteTree(Path path) throws IOException {
        if (Files.exists(path)) {
            try (Stream<Path> s = Files.walk(path)) {
                for (Path p : s.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(p);
                }
            }
        }
    }

    /** Appends a line to a CSV file, its heading first. */
    static void append(Path file, String heading, String line) throws IOException {
        Files.writeString(file, (Files.exists(file) ? "" : heading + "\n") + line + "\n", StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    /** A line in the session's session.log, where the game writes its own: both only append, whole lines at once. */
    static void mark(Path dir, String line) {
        log(dir.getFileName() + ": " + line);
        try {
            Files.writeString(dir.resolve("session.log"), System.currentTimeMillis() + " " + Clean.line(line).replaceAll("\\s+", " ")
                    + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            // a full disk
        }
    }

    static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    static void log(String s) {
        System.out.println(Instant.now() + " " + Clean.line(s));
    }
}
