package ua.zentix.osdiag;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A full heap leaves one histogram of what holds it, a few per session at most. */
class HeapWatchTest {
    @TempDir
    Path dir;

    @Test
    void keepsTopRowsAndTotal() {
        StringBuilder h = new StringBuilder(" num     #instances         #bytes  class name (module)\n"
                + "-------------------------------------------------------\n");
        for (int i = 1; i <= 80; i++) {
            h.append(String.format("%4d:  %12d  %12d  c%d%n", i, 1000 - i, 10_000 - i, i));
        }
        h.append("Total        123456       7890123\n");
        String top = HeapWatch.top(h.toString());
        assertTrue(top.contains("  c50\n"));
        assertTrue(!top.contains("  c51\n"));
        assertTrue(top.endsWith("Total        123456       7890123\n"));
        assertEquals(53, top.lines().count());
    }

    /** The real path on this JVM: a heap over 90 % after a full collection, then the limits on how often. */
    @Test
    void fullHeapWritesHistogram() throws Exception {
        HeapWatch watch = new HeapWatch(dir);
        Runtime rt = Runtime.getRuntime();
        System.gc();
        assertTrue(watch.check(1).isEmpty());
        long used = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed();
        long fill = (long) (rt.maxMemory() * 0.92) - used;
        List<byte[]> hold = new ArrayList<>();
        for (long n = 0; n < fill; n += 8 << 10) {
            hold.add(new byte[8 << 10]);
        }
        System.gc();
        long now = System.currentTimeMillis();
        String note = watch.check(now).orElseThrow();
        assertTrue(watch.check(now + HeapWatch.MIN_GAP_MS - 1).isEmpty(), "within 5 minutes of the last one");
        assertTrue(watch.check(now + HeapWatch.MIN_GAP_MS).isPresent());
        assertTrue(watch.check(now + 2 * HeapWatch.MIN_GAP_MS).isPresent());
        assertTrue(watch.check(now + 3 * HeapWatch.MIN_GAP_MS).isEmpty(), "three per session");
        assertTrue(hold.size() > 1000);
        hold.clear();
        assertTrue(Files.readString(dir.resolve("heap-histogram-1.txt")).contains("[B"), "byte arrays hold the heap");
        System.out.println(note);
    }
}
