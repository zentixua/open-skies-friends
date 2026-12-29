package ua.zentix.osdiag;

import org.lwjgl.opengl.ATIMeminfo;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.NVXGPUMemoryInfo;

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

    void start() {
        if (queries == null) {
            queries = new int[RING * 2];
            if (GL.getCapabilities().OpenGL33) {
                glGenQueries(queries);
            }
        }
        // not without OpenGL 3.3, nor with a card further behind than the ring
        open = queries[0] != 0 && started - read < RING;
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
    static Integer freeMemoryMb() {
        var caps = GL.getCapabilities();
        int[] kb = new int[4];
        if (caps.GL_NVX_gpu_memory_info) {
            glGetIntegerv(NVXGPUMemoryInfo.GL_GPU_MEMORY_INFO_CURRENT_AVAILABLE_VIDMEM_NVX, kb);
        } else if (caps.GL_ATI_meminfo) {
            glGetIntegerv(ATIMeminfo.GL_TEXTURE_FREE_MEMORY_ATI, kb);
        } else {
            return null;
        }
        return kb[0] >> 10;
    }
}
