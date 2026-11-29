package ua.zentix.osdiag;

import com.sun.management.GarbageCollectionNotificationInfo;

import javax.management.Notification;
import javax.management.NotificationEmitter;
import javax.management.ObjectName;
import javax.management.openmbean.CompositeData;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.lang.management.MemoryUsage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.stream.Collectors;

/**
 * Names what fills the heap: when the heap stays above {@link #THRESHOLD} of its maximum after a full collection
 * (G1 Full GC, a ZGC major cycle), a class histogram of the top {@link #TOP} classes by bytes goes into the session
 * folder, uploaded with it. JFR's old-object samples carry no stacks in the default profile, so a heap death left no
 * holder before this.
 * <p>
 * The histogram walks the heap at a safepoint. On a 4 GB heap of ~55M small objects (4 vCPU, JDK 21) it stops the
 * game for about 1.0 s with G1 and 3.7 s with generational ZGC. It runs with {@code -all} (dead objects counted too):
 * the live variant first forces one more full collection and took 1.9 s and 11.4 s; right after a full collection that
 * left 90 % in use, nearly everything is live anyway. A heap in that state already stalls the game in collections.
 * It runs on its own thread (never the GC notification or render thread), at most once per {@link #MIN_GAP_MS} and
 * {@link #MAX_DUMPS} times per session.
 */
final class HeapWatch {
    static final double THRESHOLD = 0.90;
    static final int TOP = 50;
    static final long MIN_GAP_MS = 5 * 60_000;
    static final int MAX_DUMPS = 3;

    private final Path dir;
    private final Consumer<String> note;
    private final BiConsumer<String, Throwable> fail;
    private final LongSupplier clock;
    private final long maxHeap;
    private final Set<String> heapPools;
    private long lastDump;
    private int dumps;

    HeapWatch(Path dir, Consumer<String> note, BiConsumer<String, Throwable> fail, LongSupplier clock) {
        this.dir = dir;
        this.note = note;
        this.fail = fail;
        this.clock = clock;
        this.maxHeap = Runtime.getRuntime().maxMemory();
        this.heapPools = ManagementFactory.getMemoryPoolMXBeans().stream()
                .filter(p -> p.getType() == MemoryType.HEAP).map(MemoryPoolMXBean::getName)
                .collect(Collectors.toUnmodifiableSet());
    }

    static void install(Session session) {
        if (listen(session.dir(), session::note, session::fail, System::currentTimeMillis) == 0) {
            session.fail("heap-watch", new IllegalStateException("no GC notifications"));
        }
    }

    /** Subscribes a new watch to every collector; returns how many collectors send notifications. */
    static int listen(Path dir, Consumer<String> note, BiConsumer<String, Throwable> fail, LongSupplier clock) {
        HeapWatch w = new HeapWatch(dir, note, fail, clock);
        int listened = 0;
        for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
            if (gc instanceof NotificationEmitter emitter) {
                emitter.addNotificationListener((n, handback) -> w.onNotification(n), null, null);
                listened++;
            }
        }
        return listened;
    }

    private void onNotification(Notification n) {
        try {
            if (!GarbageCollectionNotificationInfo.GARBAGE_COLLECTION_NOTIFICATION.equals(n.getType())) {
                return;
            }
            var info = GarbageCollectionNotificationInfo.from((CompositeData) n.getUserData());
            if (!full(info.getGcName(), info.getGcAction())) {
                return;
            }
            long used = heapUsed(info.getGcInfo().getMemoryUsageAfterGc());
            if (used > THRESHOLD * maxHeap && admit()) {
                String cause = info.getGcName() + " (" + info.getGcCause() + ")";
                Thread t = new Thread(() -> dump(used, cause), "osdiag-heap-histogram");
                t.setDaemon(true);
                t.setPriority(Thread.MIN_PRIORITY);
                t.start();
            }
        } catch (Throwable t) {
            fail.accept("heap-watch", t);
        }
    }

    /**
     * A collection that looked at the whole heap: G1, Parallel and Serial report their full collections as "end of
     * major GC"; ZGC's major cycles (generational and not) and Shenandoah's cycles go by the collector's name.
     */
    static boolean full(String gcName, String gcAction) {
        return "end of major GC".equals(gcAction) || gcName.equals("ZGC Major Cycles") || gcName.equals("ZGC Cycles")
                || gcName.equals("Shenandoah Cycles");
    }

    private long heapUsed(Map<String, MemoryUsage> after) {
        long used = 0;
        for (var e : after.entrySet()) {
            if (heapPools.contains(e.getKey())) {
                used += e.getValue().getUsed();
            }
        }
        return used;
    }

    /** At most one per {@link #MIN_GAP_MS} and {@link #MAX_DUMPS} per session. */
    synchronized boolean admit() {
        long now = clock.getAsLong();
        if (dumps >= MAX_DUMPS || (dumps > 0 && now - lastDump < MIN_GAP_MS)) {
            return false;
        }
        lastDump = now;
        dumps++;
        return true;
    }

    private void dump(long used, String cause) {
        int n;
        synchronized (this) {
            n = dumps;
        }
        try {
            long t0 = System.nanoTime();
            String histogram = (String) ManagementFactory.getPlatformMBeanServer().invoke(
                    new ObjectName("com.sun.management:type=DiagnosticCommand"), "gcClassHistogram",
                    new Object[]{new String[]{"-all"}}, new String[]{String[].class.getName()});
            long ms = (System.nanoTime() - t0) / 1_000_000;
            String head = "utc_ms=" + clock.getAsLong() + "\nafter=" + cause + "\nheap_used_after_gc_mb=" + (used >> 20)
                    + "\nmax_heap_mb=" + (maxHeap >> 20) + "\nhistogram_ms=" + ms
                    + "\n# GC.class_histogram -all (dead objects counted too), top " + TOP + " classes by bytes\n\n";
            Files.writeString(dir.resolve("heap-histogram-" + n + ".txt"), head + top(histogram, TOP),
                    StandardCharsets.UTF_8);
            note.accept("heap-histogram " + n + " used_mb=" + (used >> 20) + " max_mb=" + (maxHeap >> 20) + " took_ms="
                    + ms);
        } catch (Throwable t) {
            fail.accept("heap-histogram", t);
        }
    }

    /**
     * The header, the first {@code rows} rows and the total of a GC.class_histogram output. Its rows are sorted by
     * bytes, largest first, and start with " num:".
     */
    static String top(String histogram, int rows) {
        StringBuilder b = new StringBuilder();
        int kept = 0;
        for (String line : histogram.split("\r?\n")) {
            if (line.trim().matches("\\d+:.*") && kept++ >= rows) {
                continue;
            }
            b.append(line).append('\n');
        }
        return b.toString();
    }
}
