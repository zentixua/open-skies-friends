package ua.zentix.osdiag;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Runs in its own small JVM with only this jar on the class path (no Minecraft classes): waits for the game process
 * to end, adds the run's logs and crash files to each closed session folder, zips it and uploads it. A run leaves at
 * most a few folders behind; older uploaded ones are deleted (only this mod's own osdiag/ folders).
 */
public final class Uploader {
    static final String BASE = "osdiag";
    static final String EXITED = "exited";
    private static final String CLOSED = "closed";
    private static final String UPLOADED = "uploaded";
    private static final String GIVEN_UP = "given_up";
    private static final String ATTEMPTS = "attempts";
    static final String GAME_LOCK = "game.lock";
    static final String JFR_REPOSITORY = "jfr-repository";
    private static final String CHUNKS = "jfr-chunks";
    /** Unsent sessions that keep their large files; older ones are given up (bounds the disk in every case). */
    private static final int MAX_PENDING = 2;
    /** Game runs whose exits failed to send a session before it is given up (its large files deleted). */
    private static final int MAX_RUNS = 3;
    private static final long WAIT_FOR_GAME_S = 300;

    private Uploader() {
    }

    public static void main(String[] args) throws Exception {
        Path gameDir = Path.of(args[0]);
        String url = args[1];
        String key = args[2];
        long bytesPerSecond = Long.parseLong(args[3]);
        int keep = Integer.parseInt(args[4]);
        long gamePid = Long.parseLong(args[5]);
        String endedSession = args[6];
        // the server uploads to its own host: no player connection to protect, and its restarts follow at once
        boolean waitForGames = !"server".equals(args.length > 7 ? args[7] : "client");
        Path base = gameDir.resolve(BASE);
        try {
            if (gamePid != 0) {
                Optional<ProcessHandle> game = ProcessHandle.of(gamePid);
                if (game.isPresent()) {
                    game.get().onExit().get(WAIT_FOR_GAME_S, TimeUnit.SECONDS);
                }
                Path dir = base.resolve(endedSession);
                if (!Files.exists(dir.resolve(CLOSED))) {
                    closeSession(gameDir, dir, true);
                }
            }
        } catch (Throwable t) {
            log("closing " + endedSession + " failed: " + t);
        }
        try (FileChannel ch = FileChannel.open(base.resolve("upload.lock"), StandardOpenOption.CREATE,
                StandardOpenOption.WRITE); FileLock lock = ch.tryLock()) {
            if (lock == null) {
                log("another upload is running; it takes this session too");
                return;
            }
            // sessions closed while this runs (a game started and ended meanwhile) are taken on the next pass
            Set<Path> tried = new HashSet<>();
            for (Path dir = nextPending(base, tried); dir != null; dir = nextPending(base, tried)) {
                if (waitForGames && gameRunning(base)) {
                    log("a game is running: the upload waits for its exit");
                    return;
                }
                tried.add(dir);
                try {
                    upload(dir, url, key, bytesPerSecond, waitForGames ? base : null);
                } catch (IOException e) {
                    log(dir.getFileName() + ": " + e); // its attempt is counted; the next sessions still go
                }
            }
            prune(base, keep);
        } catch (Throwable t) {
            log("failed: " + t);
        }
    }

    private static Path nextPending(Path base, Set<Path> tried) throws IOException {
        for (Path dir : sessions(base)) {
            if (Files.exists(dir.resolve(CLOSED)) && !finished(dir) && !tried.contains(dir)) {
                return dir;
            }
        }
        return null;
    }

    private static boolean finished(Path dir) {
        return Files.exists(dir.resolve(UPLOADED)) || Files.exists(dir.resolve(GIVEN_UP));
    }

    /** A running game holds game.lock for its whole life (Session.start). */
    static boolean gameRunning(Path base) {
        try (FileChannel ch = FileChannel.open(base.resolve(GAME_LOCK), StandardOpenOption.CREATE,
                StandardOpenOption.WRITE)) {
            FileLock l = ch.tryLock();
            if (l == null) {
                return true;
            }
            l.release();
            return false;
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Run at every game start. A JFR repository left by a JVM that is gone (killed, crashed) is moved into the
     * session that recorded it, so that run's ring is uploaded with it, or deleted when none claims it. Unsent
     * sessions beyond the newest MAX_PENDING lose their large files. With the current ring and its exit dump this
     * bounds osdiag/ to about (MAX_PENDING + 2) rings.
     */
    static void housekeep(Path base) {
        try {
            Path repo = base.resolve(JFR_REPOSITORY);
            for (Path r : list(repo, "glob:*", true)) {
                String n = r.getFileName().toString();
                long pid = parseLong(n.substring(n.lastIndexOf('_') + 1));
                if (pid <= 0 || pid == ProcessHandle.current().pid()
                        || ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false)) {
                    continue;
                }
                Path owner = null;
                for (Path dir : sessions(base)) {
                    if (pid(dir) == pid) {
                        owner = dir;
                    }
                }
                if (owner != null && !finished(owner) && sizeOrZero(owner.resolve("recording.jfr")) == 0
                        && !Files.exists(owner.resolve(CHUNKS))) {
                    Files.move(r, owner.resolve(CHUNKS));
                } else {
                    deleteTree(r);
                }
            }
            List<Path> pending = new ArrayList<>();
            for (Path dir : sessions(base)) {
                if (!finished(dir) && Files.exists(dir.resolve(CLOSED))) {
                    pending.add(dir);
                }
            }
            for (int i = 0; i < pending.size() - MAX_PENDING; i++) {
                giveUp(pending.get(i), pending.get(i).getFileName() + ": newer sessions wait");
            }
        } catch (Throwable t) {
            log("housekeeping failed: " + t);
        }
    }

    private static long pid(Path dir) {
        try {
            for (String line : Files.readAllLines(dir.resolve("info.txt"), StandardCharsets.UTF_8)) {
                if (line.startsWith("pid=")) {
                    return parseLong(line.substring(4));
                }
            }
        } catch (IOException ignored) {
            // no info: claims no repository
        }
        return -1;
    }

    private static long parseLong(String s) {
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static long sizeOrZero(Path file) {
        try {
            return Files.size(file);
        } catch (IOException e) {
            return 0;
        }
    }

    /** A JVM crash log without its environment variables and command line, which can hold tokens. */
    private static void copyWithoutEnvironment(Path file, Path into) {
        try {
            StringBuilder b = new StringBuilder();
            boolean skip = false;
            for (String line : Files.readAllLines(file, StandardCharsets.ISO_8859_1)) {
                if (line.startsWith("Environment Variables:")) {
                    skip = true;
                    b.append("Environment Variables: <removed>\n");
                } else if (skip && line.isBlank()) {
                    skip = false;
                }
                if (line.startsWith("Command Line:") || line.startsWith("java_command:")) {
                    b.append(line, 0, line.indexOf(':') + 1).append(" <removed>\n"); // launcher arguments
                } else if (!skip) {
                    b.append(line).append('\n');
                }
            }
            Files.writeString(into.resolve(file.getFileName()), b.toString(), StandardCharsets.ISO_8859_1);
        } catch (IOException e) {
            log("can't copy " + file + ": " + e);
        }
    }

    /** Called at game start: every earlier unclosed session ended without a clean exit, so it closes now. */
    static List<Path> closeUnfinished(Path gameDir) throws IOException {
        List<Path> closed = new ArrayList<>();
        for (Path dir : sessions(gameDir.resolve(BASE))) {
            if (!Files.exists(dir.resolve(CLOSED))) {
                closeSession(gameDir, dir, false);
                closed.add(dir);
            }
        }
        return closed;
    }

    /**
     * Adds what the game wrote outside the folder during this run: its logs (the live files after a clean exit, the
     * rotated archives otherwise), crash reports and JVM crash logs, and the settings that shape the picture.
     */
    private static void closeSession(Path gameDir, Path dir, boolean gameJustEnded) throws IOException {
        long start = startMillis(dir);
        Path logs = gameDir.resolve("logs");
        Path into = dir.resolve("files");
        Files.createDirectories(into);
        if (gameJustEnded) {
            copy(logs.resolve("latest.log"), into);
            copy(logs.resolve("debug.log"), into);
        } else {
            // the next run already rotated them: the newest archives written after this run started
            newest(logs, "glob:*.log.gz", start, n -> !n.startsWith("debug")).ifPresent(p -> copyQuiet(p, into));
            newest(logs, "glob:debug-*.log.gz", start, n -> true).ifPresent(p -> copyQuiet(p, into));
        }
        copyNewer(gameDir.resolve("crash-reports"), "glob:*.txt", start, into);
        for (Path p : list(gameDir, "glob:hs_err_pid*.log")) {
            if (Files.getLastModifiedTime(p).toMillis() >= start) {
                copyWithoutEnvironment(p, into);
            }
        }
        copyNewer(gameDir, "glob:hs_err_pid*.jfr", start, into);
        copy(gameDir.resolve("options.txt"), into);
        copy(gameDir.resolve("config").resolve("iris.properties"), into);
        copyNewer(gameDir.resolve("config"), "glob:incoming-*.toml", 0, into);
        copyServerProperties(gameDir.resolve("server.properties"), into);
        Files.writeString(dir.resolve(CLOSED), Instant.now().toString(), StandardCharsets.UTF_8);
    }

    private static void upload(Path dir, String url, String key, long bytesPerSecond, Path base)
            throws IOException {
        String player = Files.exists(dir.resolve("player"))
                ? Files.readString(dir.resolve("player"), StandardCharsets.UTF_8).trim() : "";
        String name = (player.isEmpty() ? "" : player + "-") + dir.getFileName() + ".zip";
        name = name.replaceAll("[^A-Za-z0-9._-]", "_");
        // counted when it starts: an Uploader killed or interrupted mid-way still uses up one of the runs
        int runs = readInt(dir.resolve(ATTEMPTS)) + 1;
        Files.writeString(dir.resolve(ATTEMPTS), Integer.toString(runs), StandardCharsets.UTF_8);
        if (runs > MAX_RUNS) {
            giveUp(dir, name + " not sent in " + MAX_RUNS + " tries");
            return;
        }
        Path zip = zipPath(dir);
        if (!Files.exists(zip)) {
            Path part = dir.resolveSibling(dir.getFileName() + ".zip.part");
            zip(dir, part);
            Files.move(part, zip, StandardCopyOption.REPLACE_EXISTING);
        }
        long size = Files.size(zip);
        for (int attempt = 1; attempt <= 3; attempt++) {
            int code;
            try {
                code = put(zip, size, url + "/upload/" + name, key, bytesPerSecond, base);
            } catch (GameStarted e) {
                log(name + ": a game started, the upload waits for its exit");
                return;
            } catch (IOException e) {
                log(name + " attempt " + attempt + ": " + e);
                code = -1;
            }
            if (code / 100 == 2) {
                Files.writeString(dir.resolve(UPLOADED), Instant.now().toString(), StandardCharsets.UTF_8);
                dropLargeFiles(dir);
                log(name + " uploaded, " + (size >> 20) + " MB");
                return;
            }
            if (code == 400 || code == 403 || code == 413) {
                giveUp(dir, name + " refused: HTTP " + code);
                return;
            }
            log(name + " attempt " + attempt + ": HTTP " + code);
            if (attempt < 3) {
                sleep(30_000L * attempt);
            }
        }
    }

    private static Path zipPath(Path dir) {
        return dir.resolveSibling(dir.getFileName() + ".zip");
    }

    /** The server has the data now (or never will): keep only the small text files on the player's disk. */
    private static void dropLargeFiles(Path dir) throws IOException {
        Files.deleteIfExists(zipPath(dir));
        Files.deleteIfExists(dir.resolve("recording.jfr"));
        Files.deleteIfExists(dir.resolve("files").resolve("debug.log"));
        Files.deleteIfExists(dir.resolveSibling(dir.getFileName() + ".zip.part"));
        if (Files.isDirectory(dir.resolve(CHUNKS))) {
            deleteTree(dir.resolve(CHUNKS));
        }
    }

    private static void giveUp(Path dir, String why) throws IOException {
        Files.writeString(dir.resolve(GIVEN_UP), why, StandardCharsets.UTF_8);
        dropLargeFiles(dir);
        log(why + "; given up");
    }

    private static int readInt(Path file) {
        try {
            return Integer.parseInt(Files.readString(file, StandardCharsets.UTF_8).trim());
        } catch (IOException | NumberFormatException e) {
            return 0;
        }
    }

    /** server.properties without passwords and secrets (rcon, management server). */
    private static void copyServerProperties(Path file, Path into) {
        if (!Files.isRegularFile(file)) {
            return;
        }
        try {
            StringBuilder b = new StringBuilder();
            for (String line : Files.readAllLines(file, StandardCharsets.ISO_8859_1)) {
                String k = line.contains("=") ? line.substring(0, line.indexOf('=')).toLowerCase(Locale.ROOT) : "";
                if (k.contains("password") || k.contains("secret") || k.contains("token") || k.contains("key")) {
                    b.append(k).append("=<removed>\n");
                } else {
                    b.append(line).append('\n');
                }
            }
            Files.writeString(into.resolve("server.properties"), b.toString(), StandardCharsets.ISO_8859_1);
        } catch (IOException e) {
            log("can't copy " + file + ": " + e);
        }
    }

    private static final class GameStarted extends IOException {
        private static final long serialVersionUID = 1L;

        GameStarted() {
            super("a game started");
        }
    }

    private static int put(Path zip, long size, String url, String key, long bytesPerSecond, Path base)
            throws IOException {
        HttpURLConnection c = (HttpURLConnection) URI.create(url).toURL().openConnection();
        c.setRequestMethod("PUT");
        c.setDoOutput(true);
        c.setFixedLengthStreamingMode(size);
        c.setConnectTimeout(20_000);
        c.setReadTimeout(120_000);
        c.setRequestProperty("X-Diag-Key", key);
        c.setRequestProperty("Content-Type", "application/zip");
        long t0 = System.nanoTime();
        long sent = 0;
        // HttpURLConnection has no write timeout: a receiver that stops reading would hold upload.lock for hours
        long[] progress = {System.nanoTime()};
        Thread watchdog = new Thread(() -> {
            while (!Thread.currentThread().isInterrupted()) {
                sleep(10_000);
                if (System.nanoTime() - progress[0] > 120_000_000_000L) {
                    c.disconnect();
                    return;
                }
            }
        }, "osdiag-upload-watchdog");
        watchdog.setDaemon(true);
        watchdog.start();
        byte[] buf = new byte[64 * 1024];
        try (InputStream in = Files.newInputStream(zip); OutputStream out = c.getOutputStream()) {
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                sent += n;
                progress[0] = System.nanoTime();
                // a game started meanwhile: its connection comes first, its exit sends this again
                if (base != null && sent % (4 << 20) < n && gameRunning(base)) {
                    c.disconnect();
                    throw new GameStarted();
                }
                // paced so a running game (the next session) keeps its connection
                long due = (long) (sent * 1e9 / bytesPerSecond);
                long ahead = due - (System.nanoTime() - t0);
                if (ahead > 1_000_000) {
                    sleep(ahead / 1_000_000);
                }
            }
        }
        try {
            int code = c.getResponseCode();
            c.disconnect();
            return code;
        } finally {
            watchdog.interrupt();
        }
    }

    private static void zip(Path dir, Path target) throws IOException {
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(target))) {
            zos.setLevel(Deflater.DEFAULT_COMPRESSION);
            Files.walkFileTree(dir, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    zos.putNextEntry(new ZipEntry(dir.relativize(file).toString().replace('\\', '/')));
                    Files.copy(file, zos);
                    zos.closeEntry();
                    return FileVisitResult.CONTINUE;
                }
            });
        }
    }

    /** Keeps the newest {@code keep} finished sessions (uploaded or given up); never one still to be sent. */
    private static void prune(Path base, int keep) throws IOException {
        List<Path> uploaded = new ArrayList<>();
        for (Path dir : sessions(base)) {
            if (finished(dir)) {
                uploaded.add(dir);
            }
        }
        for (int i = 0; i < uploaded.size() - keep; i++) {
            deleteTree(uploaded.get(i));
        }
    }

    private static List<Path> sessions(Path base) throws IOException {
        List<Path> out = new ArrayList<>();
        if (!Files.isDirectory(base)) {
            return out;
        }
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

    private static long startMillis(Path dir) {
        try {
            for (String line : Files.readAllLines(dir.resolve("info.txt"), StandardCharsets.UTF_8)) {
                if (line.startsWith("start_utc_ms=")) {
                    return Long.parseLong(line.substring("start_utc_ms=".length()).trim());
                }
            }
        } catch (IOException | NumberFormatException ignored) {
            // no info: take every file the patterns match
        }
        return 0;
    }

    private static Optional<Path> newest(Path dir, String glob, long after,
                                         java.util.function.Predicate<String> nameOk) throws IOException {
        Path best = null;
        long bestTime = Long.MIN_VALUE;
        for (Path p : list(dir, glob)) {
            long t = Files.getLastModifiedTime(p).toMillis();
            if (t >= after && t > bestTime && nameOk.test(p.getFileName().toString())) {
                best = p;
                bestTime = t;
            }
        }
        return Optional.ofNullable(best);
    }

    private static void copyNewer(Path dir, String glob, long after, Path into) throws IOException {
        for (Path p : list(dir, glob)) {
            if (Files.getLastModifiedTime(p).toMillis() >= after) {
                copyQuiet(p, into);
            }
        }
    }

    private static List<Path> list(Path dir, String glob) throws IOException {
        return list(dir, glob, false);
    }

    private static List<Path> list(Path dir, String glob, boolean dirs) throws IOException {
        List<Path> out = new ArrayList<>();
        if (!Files.isDirectory(dir)) {
            return out;
        }
        var matcher = dir.getFileSystem().getPathMatcher(glob);
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir)) {
            for (Path p : ds) {
                if ((dirs ? Files.isDirectory(p) : Files.isRegularFile(p)) && matcher.matches(p.getFileName())) {
                    out.add(p);
                }
            }
        }
        return out;
    }

    private static void copy(Path file, Path into) {
        if (Files.isRegularFile(file)) {
            copyQuiet(file, into);
        }
    }

    private static void copyQuiet(Path file, Path into) {
        try {
            Files.copy(file, into.resolve(file.getFileName()), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            log("can't copy " + file + ": " + e);
        }
    }

    private static void deleteTree(Path dir) throws IOException {
        Files.walkFileTree(dir, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path d, IOException e) throws IOException {
                Files.delete(d);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void log(String s) {
        System.out.println(Instant.now() + " " + s);
    }
}
