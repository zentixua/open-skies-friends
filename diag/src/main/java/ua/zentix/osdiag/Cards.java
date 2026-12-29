package ua.zentix.osdiag;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/**
 * The graphics card's own numbers, each second. NVIDIA: gpu.csv from nvidia-smi, or from the driver's library in a process
 * of its own (Nvml) where that tool is missing. Linux: amdgpu.csv and intelgpu.csv from the driver's files under
 * /sys/class/drm. What does not work is said in session.log.
 */
final class Cards {
    static final String FIELDS = "utilization.gpu,utilization.memory,memory.used,memory.total,clocks.gr,clocks.mem,"
            + "temperature.gpu,power.draw,pstate";
    /** One row, "35,10,1234,8188,2100,8000,55,45.23,P0"; what the card does not tell is "[N/A]" or alike. */
    private static final String ROW = "(?:(?:[\\d.]+|\\[[^,]*]),){8}(?:P\\d+|\\[[^,]*])";
    /** Counted in ticks of a second, not on the clock: a computer that slept must not end a healthy source. */
    private static final int SILENT_TICKS = 30;

    /** A driver's files, seen from /sys/class/drm/card0, and the table they go into. */
    private record Table(String name, String columns, List<String> paths) {
    }

    private static final String INTEL = "actual_mhz,requested_mhz,max_mhz,idle_ms";
    private static final String AMD = "gpu_busy_percent,mem_info_vram_used,mem_info_vram_total,freq1_input,freq2_input,"
            + "temp1_input,power1_average";
    private static final List<Table> DRIVERS = List.of(
            new Table("intelgpu.csv", INTEL, List.of("gt_act_freq_mhz", "gt_cur_freq_mhz", "gt_max_freq_mhz",
                    "power/rc6_residency_ms")),
            new Table("intelgpu.csv", INTEL, List.of("device/tile0/gt0/freq0/act_freq", "device/tile0/gt0/freq0/cur_freq",
                    "device/tile0/gt0/freq0/max_freq", "device/tile0/gt0/gtidle/idle_residency_ms")));

    private final Path dir;
    private final Path drm;
    private final Map<String, List<String>> nvidia;
    private Map<Path, Table> cards;
    private volatile Process process;
    private volatile String reading = "";
    private volatile int silentTicks;
    private volatile boolean closed;

    Cards(Path dir) {
        this(dir, Path.of("/sys/class/drm"), nvidiaSources(dir));
    }

    Cards(Path dir, Path drm, Map<String, List<String>> nvidia) {
        this.dir = dir;
        this.drm = drm;
        this.nvidia = nvidia;
        Thread.ofPlatform().daemon().name("nvidia").start(this::nvidia);
        Runtime.getRuntime().addShutdownHook(new Thread(this::close));
    }

    /** What prints rows of FIELDS, in the order to try. */
    private static Map<String, List<String>> nvidiaSources(Path dir) {
        Map<String, List<String>> out = new LinkedHashMap<>();
        out.put("nvidia-smi", List.of("nvidia-smi", "--query-gpu=" + FIELDS, "--format=csv,noheader,nounits", "-l", "1"));
        // a crash of it must not look like one of the game: its report lies outside what is gathered
        out.put("NVML", List.of(ProcessHandle.current().info().command().orElse("java"), "-Xmx32m", "-XX:+UseSerialGC",
                "-XX:TieredStopAtLevel=1", "-XX:-CreateCoredumpOnCrash",
                "-XX:ErrorFile=" + dir.resolveSibling("nvml-crash.log").toAbsolutePath(),
                "-cp", System.getProperty("java.class.path"), Nvml.class.getName()));
        return out;
    }

    void close() {
        closed = true;
        stop();
    }

    private void stop() {
        Process p = process;
        if (p != null) {
            p.destroy();
        }
    }

    private void nvidia() {
        List<String> why = new ArrayList<>();
        for (var source : nvidia.entrySet()) {
            String end;
            try {
                end = read(source.getKey(), source.getValue(), why);
            } catch (IOException | RuntimeException e) {
                end = String.valueOf(e.getMessage());
            }
            process = null;
            if (closed) {
                return;
            }
            why.add(source.getKey() + ": " + end);
        }
        Companion.mark(dir, (Files.exists(dir.resolve("gpu.csv")) ? "gpu.csv ends" : "no gpu.csv") + ": " + String.join("; ", why));
    }

    /** Until the source ends; returns why it did. */
    private String read(String name, List<String> command, List<String> why) throws IOException {
        Process p = new ProcessBuilder(command).redirectErrorStream(true).start();
        p.getOutputStream().close();
        reading = name;
        silentTicks = 0;
        process = p;
        if (closed) {
            stop();
        }
        String said = null;
        boolean rows = false;
        try (BufferedReader r = p.inputReader()) {
            for (String line = r.readLine(); line != null; line = r.readLine()) {
                String row = line.replace(", ", ",");
                if (row.matches(ROW)) {
                    if (!rows) {
                        rows = true;
                        Companion.mark(dir, "gpu.csv from " + name + (why.isEmpty() ? "" : " (" + String.join("; ", why) + ")"));
                    }
                    silentTicks = 0;
                    Companion.append(dir.resolve("gpu.csv"), "utc_ms," + FIELDS, System.currentTimeMillis() + "," + row);
                } else if (said == null && line.matches(".*[A-Za-z].*")) {
                    String clean = Clean.line(line); // before the cut, which could leave a part of a path
                    said = clean.substring(0, Math.min(200, clean.length()));
                }
            }
        } finally {
            p.destroy();
        }
        try {
            return (said == null ? "ended" : said) + ", exit code " + p.waitFor();
        } catch (InterruptedException e) {
            return "interrupted";
        }
    }

    void tick() throws IOException {
        Process p = process;
        if (p != null && ++silentTicks == SILENT_TICKS) {
            Companion.mark(dir, reading + " says nothing for " + SILENT_TICKS + " s: stopped");
            p.destroyForcibly();
        }
        if (cards == null) {
            cards = new LinkedHashMap<>();
            find();
        }
        for (var card : cards.entrySet()) {
            List<Object> row = new ArrayList<>(List.of(System.currentTimeMillis(), card.getKey().getFileName().toString()));
            for (String path : card.getValue().paths) {
                Path file = card.getKey().resolve(path);
                String value = null;
                try {
                    value = Files.readString(file).trim();
                } catch (IOException e) {
                    // this one is not there, or the card sleeps
                }
                row.add(value);
            }
            Companion.append(dir.resolve(card.getValue().name), "utc_ms,card," + card.getValue().columns, Stats.csv(row.toArray()));
        }
    }

    private void find() throws IOException {
        if (!System.getProperty("os.name").startsWith("Linux")) {
            Companion.mark(dir, "no amdgpu.csv, intelgpu.csv: these are read on Linux only");
            return;
        }
        for (Path card : Gather.list(drm)) {
            if (!card.getFileName().toString().matches("card\\d+")) {
                continue;
            }
            Table found = amd(card);
            for (Table f : DRIVERS) {
                found = found == null && Files.isReadable(card.resolve(f.paths.getFirst())) ? f : found;
            }
            Path link = card.resolve("device/driver");
            String driver = card.getFileName() + " (" + (Files.exists(link) ? link.toRealPath().getFileName() : "no driver") + ")";
            if (found != null) {
                cards.put(card, found);
                Companion.mark(dir, found.name + " from " + driver);
            } else {
                Companion.mark(dir, "nothing under /sys/class/drm to read from " + driver);
            }
        }
        if (cards.isEmpty()) {
            Companion.mark(dir, "no amdgpu.csv, intelgpu.csv: /sys/class/drm has no card of amdgpu, i915 or xe");
        }
    }

    /** The AMD driver gives its numbers partly beside the card, partly beside its sensors, each in the unit of its own. */
    private static Table amd(Path card) throws IOException {
        if (!Files.exists(card.resolve("device/gpu_busy_percent"))) {
            return null;
        }
        Path sensors = Gather.list(card.resolve("device/hwmon")).stream().findFirst().orElse(card.resolve("device"));
        return new Table("amdgpu.csv", AMD, Arrays.stream(AMD.split(",")).map(n -> card.relativize(
                (Files.exists(card.resolve("device").resolve(n)) ? card.resolve("device") : sensors).resolve(n)).toString()).toList());
    }
}
