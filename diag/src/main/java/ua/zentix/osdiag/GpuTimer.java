package ua.zentix.osdiag;

import org.lwjgl.opengl.*;

import static org.lwjgl.opengl.GL33C.*;

/**
 * The graphics card's time for each frame: two time stamps in its command stream, read some frames later, when they
 * are ready. Stamps, unlike a GL_TIME_ELAPSED query, do not collide with the game's own (F3) or other mods'.
 */
final class GpuTimer {
    private static final int RING = 16;
    final double[] times = new double[4096];
    int count;
    private int[] queries;
    private long started;
    private long read;
    private boolean open;
    private boolean noMemory;

    private final Session session;

    GpuTimer(Session session) {
        this.session = session;
    }

    /** Without "on" this frame goes unmeasured; what is under way is still read. */
    void start(boolean on) {
        if (queries == null) {
            queries = new int[RING * 2];
            if (GL.getCapabilities().OpenGL33 && glGetQueryi(GL_TIMESTAMP, GL_QUERY_COUNTER_BITS) > 0) {
                glGenQueries(queries);
            } else {
                session.note("no gpu_p50_ms, gpu_max_ms: the driver has no time stamps (OpenGL 3.3)");
            }
        }
        // not without OpenGL 3.3, nor with a card further behind than the ring
        open = on && queries[0] != 0 && started - read < RING;
        if (open) {
            glQueryCounter(queries[(int) (started % RING) * 2], GL_TIMESTAMP);
        }
    }

    void end() {
        if (open) {
            open = false;
            glQueryCounter(queries[(int) (started % RING) * 2 + 1], GL_TIMESTAMP);
            started++;
        }
        // a frame is asked for only when three newer ones are under way: then the answer is there without waiting
        while (started - read > 3) {
            int i = (int) (read % RING) * 2;
            if (glGetQueryObjecti(queries[i + 1], GL_QUERY_RESULT_AVAILABLE) == 0) {
                return;
            }
            read++;
            if (count < times.length) {
                times[count++] = (glGetQueryObjecti64(queries[i + 1], GL_QUERY_RESULT)
                        - glGetQueryObjecti64(queries[i], GL_QUERY_RESULT)) / 1e6;
            }
        }
    }

    /** Free video memory as the driver tells it; null where it does not. */
    Integer freeMemoryMb() {
        var caps = GL.getCapabilities();
        int[] kb = new int[4];
        if (caps.GL_NVX_gpu_memory_info) {
            glGetIntegerv(NVXGPUMemoryInfo.GL_GPU_MEMORY_INFO_CURRENT_AVAILABLE_VIDMEM_NVX, kb);
        } else if (caps.GL_ATI_meminfo) {
            glGetIntegerv(ATIMeminfo.GL_TEXTURE_FREE_MEMORY_ATI, kb);
        } else {
            if (!noMemory) {
                noMemory = true;
                session.note("no video_memory_free_mb: the driver does not tell it");
            }
            return null;
        }
        return kb[0] >> 10;
    }
}
