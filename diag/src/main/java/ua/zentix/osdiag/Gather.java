package ua.zentix.osdiag;

import java.io.BufferedReader;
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
 * card's own numbers, and the crash files at the end.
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
    private static final String GPU_FIELDS = "utilization.gpu,utilization.memory,memory.used,memory.total,clocks.gr,"
            + "clocks.mem,temperature.gpu,power.draw,pstate";
    private static final List<String> AMD_FIELDS = List.of("gpu_busy_percent", "mem_info_vram_used", "mem_info_vram_total",
            "freq1_input", "freq2_input", "temp1_input", "power1_average");

    private final Path gameDir;
    private final Path dir;
    private final List<Tail> tails = new ArrayList<>();
    private final Map<Path, String> settings = new HashMap<>();
    private long nextSettings;
    private volatile Process nvidia;

    Gather(Path gameDir, Path dir, boolean server) {
        this.gameDir = gameDir;
        this.dir = dir;
        for (String log : List.of("latest.log", "debug.log")) {
            tails.add(new Tail(gameDir.resolve("logs").resolve(log), dir.resolve("logs").resolve(log)));
        }
        if (!server) {
            Thread.ofPlatform().daemon().start(this::readNvidia);
            Runtime.getRuntime().addShutdownHook(new Thread(this::stopNvidia));
        }
    }

    void tick() {
        tails.forEach(t -> guarded(t.source.getFileName().toString(), t::pump));
        if (System.currentTimeMillis() >= nextSettings) {
            nextSettings = System.currentTimeMillis() + SETTINGS_EVERY_MS;
            guarded("settings", this::settings);
            guarded("pictures", this::boundPictures);
        }
        guarded("amdgpu", this::amdgpu);
    }

    /** The game is gone: the last lines, the crash files, how it ended. */
    void close() {
        stopNvidia();
        tick();
        closeLate(gameDir, dir);
    }

    static void closeLate(Path gameDir, Path dir) {
        guarded("closing", () -> {
            long start = Companion.number(dir, "start_utc_ms=");
            for (Path from : List.of(gameDir.resolve("crash-reports"), gameDir)) {
                for (Path p : list(from)) {
                    String name = p.getFileName().toString();
                    long at = Files.getLastModifiedTime(p).toMillis();
                    if (at >= start && name.matches("crash-.*\\.txt|hs_err_pid\\d+\\.log")) {
                        Files.writeString(Files.createDirectories(dir.resolve("crash")).resolve(at + "-" + name),
                                Clean.text(read(p)));
                    }
                }
            }
        });
        guarded("last chunk", () -> endChunk(dir));
        guarded("end", () -> {
            String how = Files.isDirectory(dir.resolve("crash")) ? "crashed"
                    : Files.exists(dir.resolve(Companion.EXITED)) ? "clean" : "killed";
            Files.writeString(dir.resolve("end.txt"), System.currentTimeMillis() + " " + how + "\n");
            Files.writeString(dir.resolve(Delivery.CLOSED), "");
        });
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
        List<Path> shots = list(dir.resolve("shots"));
        for (int i = 0; i < shots.size() - PICTURES_MAX; i++) {
            Files.deleteIfExists(shots.get(i));
        }
    }

    /** The driver's own tool in one long-running loop; absent on other cards. */
    private void readNvidia() {
        try {
            nvidia = new ProcessBuilder("nvidia-smi", "--query-gpu=" + GPU_FIELDS, "--format=csv,noheader,nounits", "-l", "1")
                    .redirectError(ProcessBuilder.Redirect.DISCARD).start();
            try (BufferedReader r = nvidia.inputReader()) {
                for (String line = r.readLine(); line != null; line = r.readLine()) {
                    Companion.append(dir.resolve("gpu.csv"), "utc_ms," + GPU_FIELDS,
                            System.currentTimeMillis() + "," + line.replace(", ", ","));
                }
            }
        } catch (IOException e) {
            // no NVIDIA driver here
        }
    }

    private void stopNvidia() {
        Process p = nvidia;
        if (p != null) {
            p.destroy();
        }
    }

    /** The AMD driver on Linux gives its numbers as files, each in the unit of its own. */
    private void amdgpu() throws IOException {
        for (Path card : list(Path.of("/sys/class/drm"))) {
            Path device = card.resolve("device");
            if (card.getFileName().toString().matches("card\\d+") && Files.exists(device.resolve("gpu_busy_percent"))) {
                Path sensors = list(device.resolve("hwmon")).stream().findFirst().orElse(device);
                List<Object> row = new ArrayList<>(List.of(System.currentTimeMillis(), card.getFileName().toString()));
                for (String n : AMD_FIELDS) {
                    Path file = (Files.exists(device.resolve(n)) ? device : sensors).resolve(n);
                    row.add(Files.isReadable(file) ? Files.readString(file).trim() : null);
                }
                Companion.append(dir.resolve("amdgpu.csv"), "utc_ms,card," + String.join(",", AMD_FIELDS), Stats.csv(row.toArray()));
            }
        }
    }

    private static List<Path> list(Path folder) throws IOException {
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

    /** Parts whose failure is in the log already. */
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();

    private interface Part {
        void run() throws Exception;
    }

    private static void guarded(String part, Part p) {
        try {
            p.run();
        } catch (Throwable e) {
            if (FAILED.add(part)) {
                Companion.log(part + " failed: " + e);
            }
        }
    }

    /** Follows a log and appends its cleaned whole lines to another file. */
    private static final class Tail {
        private final Path source;
        private final Path target;
        private final Clean.Log clean = new Clean.Log();
        private FileChannel in;
        /** A companion started anew within a game goes on from here instead of copying the log twice. */
        private boolean skip;
        private byte[] rest = new byte[0];

        Tail(Path source, Path target) {
            this.source = source;
            this.target = target;
            this.skip = Files.exists(target);
        }

        /** The open file is read to its end even after it was renamed; a shorter one of its name is the next one. */
        void pump() throws IOException {
            if (in == null) {
                if (!Files.exists(source)) {
                    return;
                }
                in = FileChannel.open(source);
                in.position(skip ? in.size() : 0);
                skip = false;
                Files.createDirectories(target.getParent());
            }
            ByteBuffer buffer = ByteBuffer.allocate(1 << 20);
            while (in.read(buffer.clear().put(rest)) > 0) {
                int end = buffer.position();
                while (end > 0 && buffer.get(end - 1) != '\n') {
                    end--;
                }
                end = end == 0 && !buffer.hasRemaining() ? buffer.position() : end; // one endless line
                rest = Arrays.copyOfRange(buffer.array(), end, buffer.position());
                String lines = new String(buffer.array(), 0, end, StandardCharsets.UTF_8).lines()
                        .map(l -> clean.accept(l, System.currentTimeMillis())).filter(Objects::nonNull)
                        .map(l -> l + "\n").collect(Collectors.joining());
                if (!Files.exists(target) || Files.size(target) < LOG_MAX) {
                    Files.writeString(target, lines, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                }
            }
            if (Files.exists(source) && Files.size(source) < in.position()) {
                in.close();
                in = null;
                rest = new byte[0];
            }
        }
    }
}
