package ua.zentix.osdiag;

import oshi.SystemInfo;
import oshi.hardware.CentralProcessor;
import oshi.hardware.CentralProcessor.TickType;
import oshi.hardware.HardwareAbstractionLayer;
import oshi.hardware.PowerSource;

import java.io.IOException;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;
import java.util.stream.LongStream;

/**
 * machine.csv, every 10 s: mains or battery, the processor's clock, temperature and load, from OSHI, which the game ships.
 * What the system does not give stays empty. Each reading runs on a thread of its own in the companion's process, never in the game's:
 * one that is slow at first is given up, one that stands later is waited for and the table goes on without it.
 */
final class Machine {
    static final String COLUMNS = "utc_ms,power,charge_percent,clock_mean_mhz,clock_top_mhz,clock_max_mhz,temperature_c,"
            + "load_percent,others_percent,took_ms";
    /** Counted in ticks of a second, as in Cards: a computer that slept must not make a reading late. */
    private static final int EVERY_TICKS = 10;
    private static final int WAIT_TICKS = 5;
    private static final long SLOW_MS = 1500;

    /** What one reading gives: as many cells as its columns, null for what is not given. */
    interface Source {
        Object[] read() throws Exception;
    }

    private record Result(Object[] cells, double ms, Throwable failure) {
    }

    /** A reading with its columns. WMI ones are heavy: asked from the second round on, and no more when the first gave nothing. */
    static final class Reading {
        private final String name;
        private final int columns;
        private final boolean wmi;
        private final Source source;
        private Future<Result> running;
        private int rounds;
        private boolean out;
        private boolean told;

        Reading(String name, int columns, boolean wmi, Source source) {
            this.name = name;
            this.columns = columns;
            this.wmi = wmi;
            this.source = source;
        }

        private Result run() {
            long t0 = System.nanoTime();
            Object[] cells = null;
            Throwable failure = null;
            try {
                cells = source.read();
            } catch (Throwable t) { // a library that is not there too
                failure = t;
            }
            return new Result(cells, (System.nanoTime() - t0) / 1e6, failure);
        }
    }

    private final Path dir;
    private final List<Reading> readings;
    private final ExecutorService threads = Executors.newCachedThreadPool(r ->
            Thread.ofPlatform().daemon().priority(Thread.MIN_PRIORITY).name("machine").unstarted(r));
    private int ticks;
    private long roundAt;
    private String power;

    Machine(Path dir, ProcessHandle game) {
        this(dir, readings(game));
    }

    /** In the order of COLUMNS, the first is the power source. */
    Machine(Path dir, List<Reading> readings) {
        this.dir = dir;
        this.readings = readings;
    }

    private static List<Reading> readings(ProcessHandle game) {
        boolean linux = System.getProperty("os.name").startsWith("Linux");
        Path sys = Path.of("/sys");
        Oshi oshi = new Oshi(linux ? () -> linuxMaxHz(sys) : null);
        Load load = new Load();
        return List.of(
                // OSHI on Linux takes a wireless mouse for the computer's battery, never tells of mains, and gives any sensor's
                // temperature (a disk's) for the processor's: there the driver's files are read, as in Cards
                new Reading("power", 2, false, () -> linux ? linuxPower(sys) : power(oshi.hardware().getPowerSources())),
                new Reading("clock", 3, false, oshi::clock),
                new Reading("temperature", 1, !linux, () -> new Object[]{linux ? linuxTemperature(sys)
                        : given(oshi.hardware().getSensors().getCpuTemperature())}),
                new Reading("load", 2, false, () -> load.next(oshi.hardware().getProcessor().getSystemCpuLoadTicks(),
                        cpuMs(game), cpuMs(ProcessHandle.current()))));
    }

    /** Each second: starts a round, or puts down what a round gave. */
    void tick() throws IOException {
        int at = ticks++ % EVERY_TICKS;
        if (at == 0) {
            roundAt = System.currentTimeMillis();
            for (Reading r : readings) {
                if (r.running != null && r.running.isDone()) {
                    r.running = null; // too late for its row: old numbers do not go into this one
                }
                if (!r.out && r.running == null && ++r.rounds > (r.wmi ? 1 : 0)) {
                    r.running = threads.submit(r::run);
                }
            }
        } else if (at == WAIT_TICKS) {
            write();
        }
    }

    void close() {
        threads.shutdownNow();
    }

    private void write() throws IOException {
        List<Object> row = new ArrayList<>(List.of(roundAt));
        StringJoiner took = new StringJoiner(" ");
        for (Reading r : readings) {
            Object[] cells = take(r, took);
            row.addAll(Arrays.asList(cells == null ? new Object[r.columns] : cells));
        }
        row.add(took.toString());
        Companion.append(dir.resolve("machine.csv"), COLUMNS, Stats.csv(row.toArray()));
        powerMark((String) row.get(1), row.get(2));
    }

    private void powerMark(String now, Object charge) {
        if (now != null && !now.equals(power)) {
            Companion.mark(dir, "power source: " + (power == null ? "" : power + " -> ") + now
                    + (charge == null ? "" : ", charge " + Stats.csv(charge) + " %") + " (read at " + roundAt + ")");
            power = now;
        }
    }

    /** The cells of this round; null when the reading gave none. */
    private Object[] take(Reading r, StringJoiner took) {
        if (r.running == null) {
            return null;
        }
        // the first round of the cheap ones also loads OSHI itself, beside a game that starts: their second one is judged
        boolean judged = r.rounds == 2;
        if (!r.running.isDone()) {
            tell(r, "takes over " + WAIT_TICKS + " s", judged);
            return null;
        }
        Result result = r.running.resultNow(); // run() lets nothing through
        r.running = null;
        took.add(r.name + "=" + Stats.csv(result.ms));
        if (result.failure != null) {
            tell(r, "fails: " + result.failure, r.rounds <= 2);
        } else if (judged && result.ms > SLOW_MS) {
            tell(r, "took " + Math.round(result.ms) + " ms", true);
        } else if (judged && Arrays.stream(result.cells).allMatch(Objects::isNull)) {
            tell(r, "is not given by this system", r.wmi);
        }
        return result.cells;
    }

    private void tell(Reading r, String what, boolean leaveOut) {
        if (leaveOut || !r.told) {
            Companion.mark(dir, "machine.csv: " + r.name + " " + what + (leaveOut ? ": left out" : ""));
        }
        r.told = true;
        r.out |= leaveOut;
    }

    /** OSHI's part, made by the first reading that asks: that alone takes a part of a second. */
    private static final class Oshi {
        /** null where OSHI's own is right. On Linux it starts lshw for it, and calls the present clock the highest when none is given. */
        private final Supplier<Long> maxHz;
        private HardwareAbstractionLayer hardware;
        private Long max;

        Oshi(Supplier<Long> maxHz) {
            this.maxHz = maxHz;
        }

        synchronized HardwareAbstractionLayer hardware() {
            if (hardware == null) {
                hardware = new SystemInfo().getHardware();
            }
            return hardware;
        }

        Object[] clock() {
            CentralProcessor processor = hardware().getProcessor();
            if (max == null) {
                max = maxHz == null ? processor.getMaxFreq() : maxHz.get();
            }
            return Machine.clock(processor.getCurrentFreq(), max);
        }
    }

    /** Mean and highest of the cores that tell their clock, and the processor's maximum, in MHz. */
    static Object[] clock(long[] hz, Long maxHz) {
        LongSummaryStatistics s = LongStream.of(hz).filter(f -> f > 0).summaryStatistics();
        boolean given = s.getCount() > 0;
        return new Object[]{given ? Math.round(s.getAverage() / 1e6) : null, given ? Math.round(s.getMax() / 1e6) : null,
                maxHz != null && maxHz > 0 ? Math.round(maxHz / 1e6) : null};
    }

    /** OSHI gives 0 for a temperature that it does not know. */
    static Double given(double celsius) {
        return celsius > 0 && celsius < 150 ? celsius : null;
    }

    /**
     * "mains" or "battery", and the charge. OSHI has an entry also for a computer without a battery: its flags are all
     * false and its capacity is 1.
     */
    static Object[] power(List<PowerSource> sources) {
        String from = null;
        Double charge = null;
        for (PowerSource s : sources) {
            if (s.isPowerOnLine() || s.isCharging()) {
                from = "mains";
            } else if (s.isDischarging() && from == null) {
                from = "battery";
            }
            double part = s.getRemainingCapacityPercent();
            if (charge == null && s.getMaxCapacity() > 1 && part >= 0 && part <= 1) {
                charge = part * 100;
            }
        }
        return new Object[]{from, charge};
    }

    /** The same from /sys/class/power_supply. Scope "Device" is a mouse's or a headset's battery. */
    static Object[] linuxPower(Path sys) throws IOException {
        boolean online = false;
        boolean offline = false;
        boolean charging = false;
        boolean discharging = false;
        List<Long> charge = new ArrayList<>();
        boolean battery = false;
        for (Path p : Gather.list(sys.resolve("class/power_supply"))) {
            String type = text(p.resolve("type"));
            if (type == null || "Device".equals(text(p.resolve("scope")))) {
                continue;
            }
            if (type.equals("Battery")) {
                battery = true;
                String status = text(p.resolve("status"));
                charging |= "Charging".equals(status);
                discharging |= "Discharging".equals(status);
                Long percent = number(p.resolve("capacity"));
                if (percent != null) {
                    charge.add(percent);
                }
            } else if (type.equals("Mains") || type.startsWith("USB")) {
                Long on = number(p.resolve("online"));
                online |= on != null && on > 0;
                offline |= on != null && on == 0;
            }
        }
        // a USB-C socket with nothing in it says nothing about a computer without a battery
        String from = online || charging ? "mains" : discharging || battery && offline ? "battery" : null;
        OptionalDouble mean = charge.stream().mapToLong(Long::longValue).average();
        return new Object[]{from, mean.isPresent() ? mean.getAsDouble() : null};
    }

    /** Of the processor's own sensor, the whole chip's. */
    static Double linuxTemperature(Path sys) throws IOException {
        for (Path p : Gather.list(sys.resolve("class/hwmon"))) {
            if (Set.of("coretemp", "k10temp", "zenpower").contains(String.valueOf(text(p.resolve("name"))))) {
                Long milli = number(p.resolve("temp1_input"));
                if (milli != null) {
                    return given(milli / 1000.0);
                }
            }
        }
        for (Path p : Gather.list(sys.resolve("class/thermal"))) {
            if ("x86_pkg_temp".equals(text(p.resolve("type")))) {
                Long milli = number(p.resolve("temp"));
                return milli == null ? null : given(milli / 1000.0);
            }
        }
        return null;
    }

    static Long linuxMaxHz(Path sys) {
        try {
            return Gather.list(sys.resolve("devices/system/cpu/cpufreq")).stream().map(p -> number(p.resolve("cpuinfo_max_freq")))
                    .filter(Objects::nonNull).max(Long::compare).map(khz -> khz * 1000).orElse(0L);
        } catch (IOException e) {
            return 0L;
        }
    }

    private static String text(Path file) {
        try {
            return Files.readString(file).trim();
        } catch (IOException e) {
            return null; // not there, or the driver does not know now
        }
    }

    private static Long number(Path file) {
        String s = text(file);
        return s != null && s.matches("-?\\d{1,18}") ? Long.valueOf(s) : null;
    }

    private static Long cpuMs(ProcessHandle p) {
        return p == null ? null : p.info().totalCpuDuration().map(Duration::toMillis).orElse(null);
    }

    /**
     * The whole processor's load between two readings, and the part of all processes but the game and this one: what the
     * system was busy with less their own time. So no other process is ever looked at.
     */
    static final class Load {
        private long[] ticks;
        private Long game;
        private Long own;

        Object[] next(long[] ticksNow, Long gameNow, Long ownNow) {
            Object[] out = new Object[2];
            if (ticks != null) {
                long all = 0;
                for (int i = 0; i < ticksNow.length; i++) {
                    all += ticksNow[i] - ticks[i];
                }
                long busy = all;
                // stolen: by other machines on the same host
                for (TickType t : List.of(TickType.IDLE, TickType.IOWAIT, TickType.STEAL)) {
                    busy -= ticksNow[t.getIndex()] - ticks[t.getIndex()];
                }
                if (all > 0 && busy >= 0) {
                    out[0] = 100.0 * busy / all;
                    if (game != null && own != null && gameNow != null && ownNow != null) {
                        out[1] = 100.0 * Math.max(0, busy - (gameNow - game) - (ownNow - own)) / all;
                    }
                }
            }
            ticks = ticksNow.clone();
            game = gameNow;
            own = ownNow;
            return out;
        }
    }
}
