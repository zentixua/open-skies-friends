package ua.zentix.osdiag;

import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * A few numbers in memory that the game and its companion share (a mapped file): each game thread changes its own as it
 * goes round, so the companion sees one that stands, whatever state the game is in (Hangs).
 */
final class Pulse {
    /** The render thread's frames, the server thread's ticks, a server's stop; 0 while there is nothing to watch. */
    static final int FRAME = 0;
    static final int TICK = 1;
    static final int STOP = 2;
    /** Raised by the companion when it wants the stacks of all threads. */
    static final int ASKED = 3;
    private static final int BYTES = 4 * Long.BYTES;
    private static final String FILE = ".pulse";
    private static final VarHandle LONGS = MethodHandles.byteBufferViewVarHandle(long[].class, ByteOrder.nativeOrder());

    private final ByteBuffer memory;

    private Pulse(ByteBuffer memory) {
        this.memory = memory;
    }

    static Pulse shared(Path dir) throws IOException {
        try (FileChannel ch = FileChannel.open(dir.resolve(FILE), StandardOpenOption.CREATE, StandardOpenOption.READ,
                StandardOpenOption.WRITE)) {
            if (ch.size() < BYTES) {
                ch.write(ByteBuffer.allocate(BYTES), 0); // its place on the disk: a full one fails here, not at a touch
            }
            return new Pulse(ch.map(FileChannel.MapMode.READ_WRITE, 0, BYTES));
        }
    }

    /** Watched by nobody. */
    static Pulse alone() {
        return new Pulse(ByteBuffer.allocateDirect(BYTES));
    }

    long get(int what) {
        return (long) LONGS.getAcquire(memory, what * Long.BYTES);
    }

    private void set(int what, long value) {
        LONGS.setRelease(memory, what * Long.BYTES, value);
    }

    void beat(int what) {
        set(what, System.nanoTime() | 1); // never 0
    }

    void rest(int what) {
        set(what, 0);
    }

    void ask() {
        set(ASKED, get(ASKED) + 1);
    }
}
