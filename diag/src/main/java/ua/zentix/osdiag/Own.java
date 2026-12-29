package ua.zentix.osdiag;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * What this mod takes from one game thread, by part. A handler calls {@link #start}, then {@link #lap} after each part of its
 * work; {@link #endFrame} closes a frame or a tick. Beside the time on the clock stands the processor's: a part that
 * waited (for the card, for a lock) has little of it, a part that worked has all.
 * <p>
 * A part that can be left out is asked {@link #on} first. It is left out once it took over 2 ms in three frames within a
 * minute: for a minute, then for four, sixteen and so on, so the crowded start of a world does not cost it for the whole
 * run, and a computer that can't carry it feels it a few times in hours.
 */
final class Own {
    static final long LIMIT_NS = 2_000_000;
    private static final int DEAR_FRAMES = 3;
    private static final long WITHIN_NS = 60_000_000_000L;
    private static final long FIRST_PAUSE_NS = 60_000_000_000L;
    private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();
    private static final boolean CPU = THREADS.isCurrentThreadCpuTimeSupported();

    private static final class Part {
        /** In this frame, and of the frame of this second in which it took longest. */
        long ns;
        long cpu;
        long maxNs;
        long maxCpu;
        /** Can be left out: {@link #on} is asked for it. */
        boolean optional;
        final ArrayDeque<Long> dear = new ArrayDeque<>();
        long pause;
        long pausedUntil;
    }

    private final Consumer<String> notes;
    private final Map<String, Part> parts = new LinkedHashMap<>();
    private long clock;
    private long cpuClock;
    private long max;
    private long sum;

    Own(Consumer<String> notes) {
        this.notes = notes;
    }

    /** A handler begins; its System.nanoTime(). */
    long start() {
        cpuClock = cpu();
        return clock = System.nanoTime();
    }

    /** What ran since the start or the last lap was this part's. */
    void lap(String part) {
        long now = System.nanoTime();
        long cpu = cpu();
        add(part, now - clock, cpu - cpuClock);
        cpuClock = cpu;
        // asking for the processor's time is where the JVM or the system likes to stop a thread: that is no part's
        clock = System.nanoTime();
    }

    private static long cpu() {
        return CPU ? THREADS.getCurrentThreadCpuTime() : 0;
    }

    void add(String part, long ns, long cpu) {
        Part p = part(part);
        p.ns += ns;
        p.cpu += cpu;
    }

    private Part part(String name) {
        return parts.computeIfAbsent(name, n -> new Part());
    }

    /** Whether a part that can be left out may work now. */
    boolean on(String part, long now) {
        Part p = part(part);
        p.optional = true;
        return p.pause == 0 || now - p.pausedUntil >= 0;
    }

    void endFrame(long now) {
        long all = 0;
        for (var e : parts.entrySet()) {
            Part p = e.getValue();
            all += p.ns;
            if (p.ns > p.maxNs) {
                p.maxNs = p.ns;
                p.maxCpu = p.cpu;
            }
            if (p.ns > LIMIT_NS) {
                dear(e.getKey(), p, now);
            }
            p.ns = 0;
            p.cpu = 0;
        }
        max = Math.max(max, all);
        sum += all;
    }

    private void dear(String name, Part p, long now) {
        while (!p.dear.isEmpty() && now - p.dear.peek() > WITHIN_NS) {
            p.dear.remove();
        }
        p.dear.add(now);
        if (p.dear.size() >= DEAR_FRAMES && p.optional) {
            p.dear.clear();
            p.pause = p.pause == 0 ? FIRST_PAUSE_NS : p.pause * 4;
            p.pausedUntil = now + p.pause;
            notes.accept(name + " left out for " + p.pause / 60_000_000_000L + " min: over 2 ms in " + DEAR_FRAMES + " frames within a minute, the last " + p.ns / 1000 + " us");
        }
    }

    double maxMs() {
        return max / 1e6;
    }

    double sumMs() {
        return sum / 1e6;
    }

    /** The second's parts, the dearest first: "part=longest/processor" in ms, those under 0.01 ms left out. */
    String parts() {
        return parts.entrySet().stream().filter(e -> e.getValue().maxNs >= 10_000)
                .sorted(Comparator.comparingLong(e -> -e.getValue().maxNs))
                .map(e -> e.getKey() + "=" + Stats.csv(e.getValue().maxNs / 1e6) + "/" + Stats.csv(e.getValue().maxCpu / 1e6))
                .collect(Collectors.joining(" "));
    }

    void endSecond() {
        max = 0;
        sum = 0;
        for (Part p : parts.values()) {
            p.maxNs = 0;
            p.maxCpu = 0;
        }
    }
}
