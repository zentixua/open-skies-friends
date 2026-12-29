package ua.zentix.osdiag;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.util.concurrent.atomic.AtomicLongArray;

/**
 * Numbers that the game's threads change as they go round. The writer thread puts them into a small file each second, so
 * the companion sees one that stands (Hangs), and no frame or tick ever waits for the disk.
 */
final class Pulse {
    /** The render thread's frames, the server thread's ticks, a server's stop; 0 while there is nothing to watch. */
    static final int FRAME = 0;
    static final int TICK = 1;
    static final int STOP = 2;
    /** The writer thread itself: when it stands, the others' numbers say nothing. */
    static final int GAME = 3;
    private static final int COUNT = 4;
    private static final String FILE = ".pulse";

    private final AtomicLongArray numbers = new AtomicLongArray(COUNT);

    void beat(int what) {
        numbers.lazySet(what, System.nanoTime() | 1); // never 0
    }

    void rest(int what) {
        numbers.lazySet(what, 0);
    }

    boolean rests(int what) {
        return numbers.get(what) == 0;
    }

    void write(Path dir) throws IOException {
        beat(GAME);
        ByteBuffer b = ByteBuffer.allocate(COUNT * Long.BYTES);
        for (int i = 0; i < COUNT; i++) {
            b.putLong(numbers.get(i));
        }
        Files.write(dir.resolve(FILE), b.array(), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
    }

    /** All 0 before the game has written. */
    static long[] read(Path dir) throws IOException {
        long[] out = new long[COUNT];
        Path file = dir.resolve(FILE);
        if (Files.exists(file) && Files.size(file) == COUNT * Long.BYTES) {
            ByteBuffer.wrap(Files.readAllBytes(file)).asLongBuffer().get(out);
        }
        return out;
    }
}
