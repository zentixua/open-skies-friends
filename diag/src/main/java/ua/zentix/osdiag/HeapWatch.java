package ua.zentix.osdiag;

import java.lang.management.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Names what fills the heap: when more than {@link #THRESHOLD} of its maximum is left in use by a collection, a class
 * histogram of the top {@link #TOP} classes by bytes goes into the session's folder. JFR's old-object samples carry no
 * stacks in the default profile, so a heap death would leave no holder.
 * <p>
 * The histogram walks the heap at a safepoint. On a 4 GB heap of ~55M small objects (4 vCPU, JDK 21) it stops the
 * game for about 1.0 s with G1 and 3.7 s with generational ZGC. It runs with {@code -all} (dead objects counted too):
 * the live variant first forces one more full collection and took 1.9 s and 11.4 s. A heap in that state already
 * stalls the game in collections. At most once per {@link #MIN_GAP_MS} and {@link #MAX_DUMPS} times per session.
 */
final class HeapWatch {
    static final double THRESHOLD = 0.90;
    static final int TOP = 50;
    static final long MIN_GAP_MS = 5 * 60_000;
    static final int MAX_DUMPS = 3;

    private final Path dir;
    private final List<MemoryPoolMXBean> pools = ManagementFactory.getMemoryPoolMXBeans().stream()
            .filter(p -> p.getType() == MemoryType.HEAP && p.getCollectionUsage() != null).toList();
    private long lastDump;
    private int dumps;

    HeapWatch(Path dir) {
        this.dir = dir;
    }

    /** Asked once a second, off the game's threads; the note for the session's log when a histogram was written. */
    Optional<String> check(long now) throws Exception {
        // what each pool held right after the last collection that took it in, kept by the JVM itself
        long used = pools.stream().map(MemoryPoolMXBean::getCollectionUsage).mapToLong(MemoryUsage::getUsed).sum();
        long max = Runtime.getRuntime().maxMemory();
        if (used <= THRESHOLD * max || dumps >= MAX_DUMPS || dumps > 0 && now - lastDump < MIN_GAP_MS) {
            return Optional.empty();
        }
        lastDump = now;
        dumps++;
        String histogram = Jfr.dcmd("gcClassHistogram", "-all");
        String what = "used_mb=" + (used >> 20) + " max_mb=" + (max >> 20);
        Files.writeString(dir.resolve("heap-histogram-" + dumps + ".txt"), "utc_ms=" + now + " " + what
                + "\n# GC.class_histogram -all (dead objects counted too), top " + TOP + " classes by bytes\n\n" + top(histogram));
        return Optional.of("heap-histogram " + dumps + " " + what + " took_ms=" + (System.currentTimeMillis() - now));
    }

    /** The header, the first {@link #TOP} rows (sorted by bytes, their number in front) and the total. */
    static String top(String histogram) {
        return histogram.lines().filter(l -> !l.matches("\\s*\\d+:.*")
                || Integer.parseInt(l.substring(0, l.indexOf(':')).trim()) <= TOP).collect(Collectors.joining("\n", "", "\n"));
    }
}
