package ua.zentix.osdiag;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A full heap leaves one histogram of what holds it, a few per session at most. */
class HeapWatchTest {
    @TempDir
    Path dir;

    @Test
    void rateLimited() {
        AtomicLong now = new AtomicLong(1_000);
        HeapWatch w = new HeapWatch(dir, s -> { }, (s, t) -> { }, now::get);
        assertTrue(w.admit());
        now.addAndGet(HeapWatch.MIN_GAP_MS - 1);
        assertFalse(w.admit(), "within 5 minutes of the last one");
        now.addAndGet(1);
        assertTrue(w.admit());
        now.addAndGet(HeapWatch.MIN_GAP_MS);
        assertTrue(w.admit());
        now.addAndGet(HeapWatch.MIN_GAP_MS);
        assertFalse(w.admit(), "three per session");
    }

    @Test
    void fullCollectionsOnly() {
        assertTrue(HeapWatch.full("G1 Old Generation", "end of major GC"));
        assertFalse(HeapWatch.full("G1 Young Generation", "end of minor GC"));
        assertFalse(HeapWatch.full("G1 Concurrent GC", "end of concurrent GC pause"));
        assertTrue(HeapWatch.full("ZGC Major Cycles", "end of GC cycle"));
        assertFalse(HeapWatch.full("ZGC Minor Cycles", "end of GC cycle"));
        assertFalse(HeapWatch.full("ZGC Major Pauses", "end of GC pause"));
        assertTrue(HeapWatch.full("ZGC Cycles", "end of GC cycle"));
    }

    @Test
    void keepsTopRowsAndTotal() {
        StringBuilder h = new StringBuilder(" num     #instances         #bytes  class name (module)\n"
                + "-------------------------------------------------------\n");
        for (int i = 1; i <= 60; i++) {
            h.append(String.format("%4d:          %5d        %7d  C%d%n", i, 100 - i, 10_000 - i, i));
        }
        h.append("Total        123456       7890123\n");
        String top = HeapWatch.top(h.toString(), 50);
        assertTrue(top.contains("  C50\n"));
        assertFalse(top.contains("  C51\n"));
        assertTrue(top.startsWith(" num"));
        assertTrue(top.endsWith("Total        123456       7890123\n"));
        assertEquals(53, top.lines().count());
    }

    /** The real path on this JVM: a heap over 90 % after a Full GC writes the histogram, off the caller's thread. */
    @Test
    void fullHeapWritesHistogram() throws Exception {
        List<String> notes = new ArrayList<>();
        List<Throwable> failures = new ArrayList<>();
        assertTrue(HeapWatch.listen(dir, s -> {
            synchronized (notes) {
                notes.add(s);
            }
        }, (s, t) -> failures.add(t), System::currentTimeMillis) > 0);
        Runtime rt = Runtime.getRuntime();
        System.gc();
        long used = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed();
        long fill = (long) (rt.maxMemory() * 0.92) - used;
        List<byte[]> hold = new ArrayList<>();
        for (long n = 0; n < fill; n += 8 << 10) {
            hold.add(new byte[8 << 10]);
        }
        System.gc();
        Path file = dir.resolve("heap-histogram-1.txt");
        for (int i = 0; i < 300 && !Files.exists(file); i++) {
            Thread.sleep(100);
        }
        hold.clear();
        assertTrue(failures.isEmpty(), failures.toString());
        String text = waitForNote(notes) ? Files.readString(file) : "";
        assertTrue(text.contains("histogram_ms="), text);
        assertTrue(text.contains("[B"), "byte arrays hold the heap");
        System.out.println(notes.getFirst());
    }

    private static boolean waitForNote(List<String> notes) throws InterruptedException {
        for (int i = 0; i < 300; i++) {
            synchronized (notes) {
                if (!notes.isEmpty()) {
                    return true;
                }
            }
            Thread.sleep(100);
        }
        return false;
    }
}
