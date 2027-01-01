package ua.zentix.osdiag;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The companion's part that writes: copies what the game leaves outside the session's folder into it, cleaned, while
 * the game runs. The logs, the GC log, settings of the listed mods at the start and at each change, the graphics
 * card's and the computer's own numbers, and the crash files at the end.
 */
final class Gather {
    private static final long SETTINGS_EVERY_MS = 10_000;
    private static final long SETTINGS_MAX = 64 << 10;
    private static final long LOG_MAX = 256 << 20; // a log that runs wild
    private static final int PICTURES_MAX = 4000; // unsent ones on this disk: 5 hours, about 150 MB
    /** A settings file or folder is taken when its name, letters and digits only, starts with one of these. */
    private static final List<String> MODS = List.of("incoming", "zentix", "almighty", "create", "aero", "simulated",
            "sable", "veil", "flywheel", "colorwheel", "contraption", "immersiveaircraft", "manofmanyplanes", "doabarrelroll",
            "soundphysics", "ambientsounds", "subtleeffects", "particlerain", "dynamicfps", "voxy", "roxy", "lss",
            "lodserver", "distanthorizons", "sodium", "reeses", "iris", "euphoria", "lambdynamiclights", "lambdynlights",
            "immediatelyfast", "entityculling", "moreculling", "modernfix", "ferritecore", "lithium", "servercore",
            "clumps", "okzoomer", "notenoughanimations", "skinlayers", "3dskinlayers", "flashback", "vista", "moonlight",
            "neoforge", "fml", "forge");
    private static final Pattern SECRET_NAME = Pattern.compile("(?i).*(" + Clean.SECRET_WORD + ").*");

    private final Path gameDir;
    private final Path dir;
    private final List<Tail> tails;
    private final Map<Path, String> settings = new HashMap<>();
    private long nextSettings;
    /** null on a server: it draws nothing. */
    private final Cards cards;
    private final Machine machine;

    Gather(Path gameDir, Path dir, boolean server, ProcessHandle game) {
        this.gameDir = gameDir;
        this.dir = dir;
        tails = tails(gameDir, dir);
        cards = server ? null : new Cards(dir);
        machine = new Machine(dir, game);
    }

    void tick() {
        tails.forEach(t -> guarded(t.source.getFileName().toString(), t::pump));
        if (System.currentTimeMillis() >= nextSettings) {
            nextSettings = System.currentTimeMillis() + SETTINGS_EVERY_MS;
            guarded("settings", this::settings);
            guarded("pictures", this::boundPictures);
        }
        if (cards != null) {
            guarded("graphics card", cards::tick);
        }
        guarded("machine.csv", machine::tick);
    }

    /** The game is gone: the last lines, the crash files, how it ended. */
    void close() {
        if (cards != null) {
            cards.close();
        }
        tick();
        machine.close();
        closeLate(gameDir, dir);
    }

    private static List<Tail> tails(Path gameDir, Path dir) {
        return Stream.of("latest.log", "debug.log").map(log -> new Tail(gameDir.resolve("logs").resolve(log), dir, log)).toList();
    }

    /** Also of a session whose own companion ended with the game, or before it: a later run's one comes here. */
    static void closeLate(Path gameDir, Path dir) {
        long end = lastWritten(dir);
        for (Tail t : tails(gameDir, dir)) {
            guarded(dir, t.source.getFileName() + ", its end", t::finish);
        }
        guarded(dir, "closing", () -> {
            long start = Companion.number(dir, "start_utc_ms=");
            for (Path from : List.of(gameDir.resolve("crash-reports"), gameDir)) {
                for (Path p : list(from)) {
                    String name = p.getFileName().toString();
                    long at = Files.getLastModifiedTime(p).toMillis();
                    if (at >= start && at <= end + 60_000 && name.matches("crash-.*\\.txt|hs_err_pid\\d+\\.log")) {
                        Files.writeString(Files.createDirectories(dir.resolve("crash")).resolve(at + "-" + name),
                                Clean.text(read(p)));
                    }
                }
            }
        });
        guarded(dir, "last chunk", () -> endChunk(dir));
        guarded(dir, "end", () -> {
            String how = Files.isDirectory(dir.resolve("crash")) ? "crashed"
                    : Files.exists(dir.resolve(Companion.EXITED)) ? "clean" : "killed";
            Files.writeString(dir.resolve("end.txt"), end + " " + how + "\n");
            Files.writeString(dir.resolve(Delivery.CLOSED), "");
        });
    }

    /** When the game last wrote into the session; its collections and probes do so all the time. */
    private static long lastWritten(Path dir) {
        long last = 0;
        for (String name : List.of("session.log", "frames.csv", "ticks.csv", "gc.log", "info.txt")) {
            last = Math.max(last, dir.resolve(name).toFile().lastModified());
        }
        return last;
    }

    /**
     * A killed game leaves its last JFR chunk marked as being written, and readers then refuse it. Its header tells the
     * size up to which all is whole (JFR writes that every second): the file is cut there and marked complete.
     */
    private static void endChunk(Path dir) throws IOException {
        try (Stream<Path> s = Files.exists(dir.resolve("jfr")) ? Files.walk(dir.resolve("jfr")) : Stream.empty()) {
            for (Path p : s.filter(f -> f.toString().endsWith(".jfr")).toList()) {
                try (FileChannel ch = FileChannel.open(p, StandardOpenOption.READ, StandardOpenOption.WRITE)) {
                    ByteBuffer head = ByteBuffer.allocate(68);
                    if (ch.read(head, 0) == 68 && head.get(64) != 0) {
                        ch.truncate(Math.max(68, head.getLong(8)));
                        ch.write(ByteBuffer.wrap(new byte[1]), 64);
                    }
                }
            }
        }
    }

    /** settings/<path> at the start, settings/<path>.<utc_ms> at each change. */
    private void settings() throws IOException {
        Path config = gameDir.resolve("config");
        List<Path> files = new ArrayList<>(List.of(gameDir.resolve("options.txt"), gameDir.resolve("server.properties")));
        try (Stream<Path> s = Files.isDirectory(config) ? Files.walk(config, 4) : Stream.empty()) {
            s.filter(p -> allowed(config.relativize(p))).forEach(files::add);
        }
        list(gameDir.resolve("shaderpacks")).stream().filter(p -> p.toString().endsWith(".txt")).forEach(files::add);
        Path world = Path.of(Files.exists(dir.resolve(Companion.WORLD)) ? Files.readString(dir.resolve(Companion.WORLD)) : "none")
                .resolve("serverconfig");
        list(world).stream().filter(p -> allowed(world.relativize(p))).forEach(files::add);
        for (Path file : files) {
            if (!Files.isRegularFile(file) || Files.size(file) > SETTINGS_MAX
                    || SECRET_NAME.matcher(file.getFileName().toString()).matches()) {
                continue;
            }
            String text = Clean.text(read(file));
            if (text.equals(settings.put(file, text))) {
                continue;
            }
            String name = (file.startsWith(world) ? "serverconfig/" + world.relativize(file) : gameDir.relativize(file).toString())
                    .replace('\\', '/').replaceAll("[^A-Za-z0-9._+/-]", "_").replaceAll("(^|/)[.+-]", "$1_");
            Path to = dir.resolve("settings").resolve(name);
            to = Files.exists(to) ? Path.of(to + "." + System.currentTimeMillis()) : to;
            Files.createDirectories(to.getParent());
            Files.writeString(to, text);
        }
    }

    static boolean allowed(Path inConfig) {
        String first = inConfig.getName(0).toString().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        String name = inConfig.getFileName().toString().toLowerCase(Locale.ROOT);
        return MODS.stream().anyMatch(first::startsWith)
                && name.matches(".*\\.(toml|json|json5|properties|cfg|conf|yml|yaml|txt|ini)");
    }

    /** With no receiver for hours the oldest pictures go. */
    private void boundPictures() throws IOException {
        List<Path> shots = list(dir.resolve("shots")).stream().filter(p -> p.toString().endsWith(".jpg")).toList();
        for (int i = 0; i < shots.size() - PICTURES_MAX; i++) {
            Files.deleteIfExists(shots.get(i));
        }
    }

    static List<Path> list(Path folder) throws IOException {
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> s = Files.list(folder)) {
            return s.sorted().toList();
        }
    }

    private static String read(Path file) throws IOException {
        return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
    }

    /** Sessions with the parts whose failure is in their session.log already. */
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();

    private interface Part {
        void run() throws Exception;
    }

    private void guarded(String part, Part p) {
        guarded(dir, part, p);
    }

    private static void guarded(Path dir, String part, Part p) {
        try {
            p.run();
        } catch (Throwable e) {
            if (FAILED.add(dir.getFileName() + part)) {
                Companion.mark(dir, part + " failed: " + e);
            }
        }
    }

    /**
     * Follows a log and appends its cleaned whole lines to another file. A second name for the log (a hard link) and the
     * place read up to lie beside, so that whoever goes on after this process loses nothing, though the next game
     * packs the log away as it starts.
     */
    static final class Tail {
        private final Path source;
        private final Path target;
        private final Path link;
        private final Path place;
        private Clean.Log clean;
        private FileChannel in;
        private byte[] rest = new byte[0];

        Tail(Path source, Path dir, String name) {
            this.source = source;
            this.target = dir.resolve("logs").resolve(name);
            this.link = dir.resolve("." + name);
            this.place = dir.resolve("." + name + ".at");
        }

        /** The open file is read to its end even after it was renamed; a shorter one of its name is the next one. */
        void pump() throws IOException {
            if (in == null) {
                if (!Files.exists(link)) {
                    if (!Files.exists(source)) {
                        return;
                    }
                    try {
                        Files.createLink(link, source);
                    } catch (IOException | UnsupportedOperationException e) {
                        // a disk without links: only the last second before a kill of both processes is lost
                    }
                }
                open(Files.exists(link) ? link : source);
            }
            read(System.currentTimeMillis());
            if (Files.exists(source) && Files.size(source) < in.position()) {
                forget();
            }
        }

        /** The last lines of a log that nobody follows any more. */
        void finish() throws IOException {
            if (Files.exists(link)) {
                open(link);
                read(Files.getLastModifiedTime(link).toMillis()); // its lines have no day
            }
            forget();
        }

        private void open(Path log) throws IOException {
            Files.createDirectories(target.getParent());
            String at = Files.exists(place) ? Files.readString(place) : "";
            long from = at.matches("\\d{19}") ? Long.parseLong(at) : 0; // empty: killed as it was made
            clean = new Clean.Log(from > 0);
            in = FileChannel.open(log);
            in.position(Math.min(in.size(), from));
        }

        private void forget() throws IOException {
            if (in != null) {
                in.close();
                in = null;
            }
            rest = new byte[0];
            Files.deleteIfExists(link);
            Files.deleteIfExists(place);
        }

        private void read(long now) throws IOException {
            ByteBuffer buffer = ByteBuffer.allocate(1 << 20);
            while (in.read(buffer.clear().put(rest)) > 0) {
                int end = buffer.position();
                while (end > 0 && buffer.get(end - 1) != '\n') {
                    end--;
                }
                end = end == 0 && !buffer.hasRemaining() ? buffer.position() : end; // one endless line
                rest = Arrays.copyOfRange(buffer.array(), end, buffer.position());
                String lines = new String(buffer.array(), 0, end, StandardCharsets.UTF_8).lines()
                        .map(l -> clean.accept(l, now)).filter(Objects::nonNull)
                        .map(l -> l + "\n").collect(Collectors.joining());
                if (!Files.exists(target) || Files.size(target) < LOG_MAX) {
                    Files.writeString(target, lines, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                }
                // always as long and over the old one, so a kill leaves no half of it
                Files.writeString(place, String.format(Locale.ROOT, "%019d", in.position() - rest.length),
                        StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            }
        }
    }
}
