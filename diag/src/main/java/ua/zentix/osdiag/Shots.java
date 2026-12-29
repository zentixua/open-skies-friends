package ua.zentix.osdiag;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import org.lwjgl.stb.STBIWriteCallback;
import org.lwjgl.stb.STBImageWrite;
import org.lwjgl.system.MemoryUtil;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.lwjgl.opengl.GL33C.*;

/**
 * A small picture of the world every 5 s and after a hitch, shots/<utc_ms>.jpg. The card shrinks the frame into a
 * small framebuffer and copies that into a pixel buffer on its own time; a fence tells when it is there, some frames
 * later; a thread of its own packs the JPEG. If the render thread still loses over 2 ms to it, pictures come rarer.
 */
final class Shots {
    static final double HITCH_MS = 250;
    private static final int WIDTH = 640;
    private static final int QUALITY = 60;
    private static final long MIN_GAP_NS = 1_000_000_000L;
    private static final long DEAR_NS = 2_000_000;

    private final Session session;
    private final ExecutorService packer = Executors.newSingleThreadExecutor(
            r -> Thread.ofPlatform().daemon().priority(Thread.MIN_PRIORITY).name("osdiag-pictures").unstarted(r));
    private long everyNs = 5_000_000_000L;
    private long last;
    private boolean requested;
    private int dear;
    private volatile boolean broken;

    private int width;
    private int height;
    private int framebuffer;
    private int renderbuffer;
    private int pixelBuffer;
    private ByteBuffer pixels;
    /** The copy under way (0: none), when it was asked for, and what it already cost this thread. */
    private long fence;
    private long takenUtc;
    private long costNs;
    private volatile boolean packing;

    Shots(Session session) {
        this.session = session;
    }

    void request() {
        requested = true;
    }

    /** On the render thread, before the interface is drawn. */
    void capture(long now) {
        Minecraft mc = Minecraft.getInstance();
        RenderTarget world = mc.getMainRenderTarget();
        if (broken || fence != 0 || packing || mc.level == null || now - last < (requested ? MIN_GAP_NS : everyNs)
                || world.width < 16 || world.height < 16) {
            return;
        }
        requested = false;
        last = now;
        int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        int draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        int buffer = glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING);
        boolean scissor = glIsEnabled(GL_SCISSOR_TEST);
        try {
            glDisable(GL_SCISSOR_TEST); // it would cut the copy
            prepare(Math.min(WIDTH, world.width), world);
            glBindFramebuffer(GL_READ_FRAMEBUFFER, world.frameBufferId);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, framebuffer);
            // upside down: GL's rows go up, a picture's go down
            glBlitFramebuffer(0, 0, world.width, world.height, 0, height, width, 0, GL_COLOR_BUFFER_BIT, GL_LINEAR);
            glBindFramebuffer(GL_READ_FRAMEBUFFER, framebuffer);
            glBindBuffer(GL_PIXEL_PACK_BUFFER, pixelBuffer);
            glReadPixels(0, 0, width, height, GL_RGBA, GL_UNSIGNED_BYTE, 0L);
            fence = glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
        } catch (Throwable t) {
            stop(t);
        } finally {
            glBindBuffer(GL_PIXEL_PACK_BUFFER, buffer);
            glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
            if (scissor) {
                glEnable(GL_SCISSOR_TEST);
            }
        }
        takenUtc = System.currentTimeMillis();
        costNs = System.nanoTime() - now;
    }

    private void prepare(int w, RenderTarget world) {
        int h = Math.clamp((long) w * world.height / world.width, 1, WIDTH);
        if (w == width && h == height) {
            return;
        }
        if (framebuffer == 0) {
            framebuffer = glGenFramebuffers();
            renderbuffer = glGenRenderbuffers();
            pixelBuffer = glGenBuffers();
        }
        int bound = glGetInteger(GL_RENDERBUFFER_BINDING);
        glBindRenderbuffer(GL_RENDERBUFFER, renderbuffer);
        glRenderbufferStorage(GL_RENDERBUFFER, GL_RGBA8, w, h);
        glBindRenderbuffer(GL_RENDERBUFFER, bound);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, framebuffer);
        glFramebufferRenderbuffer(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_RENDERBUFFER, renderbuffer);
        glBindBuffer(GL_PIXEL_PACK_BUFFER, pixelBuffer);
        glBufferData(GL_PIXEL_PACK_BUFFER, (long) w * h * 4, GL_STREAM_READ);
        pixels = MemoryUtil.memRealloc(pixels, w * h * 4);
        width = w;
        height = h;
    }

    /** On the render thread at a frame's end: fetches the picture once the card has written it. */
    void collect() {
        long t = System.nanoTime();
        if (fence == 0 || glClientWaitSync(fence, 0, 0) == GL_TIMEOUT_EXPIRED) {
            return;
        }
        glDeleteSync(fence);
        fence = 0;
        int buffer = glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING);
        glBindBuffer(GL_PIXEL_PACK_BUFFER, pixelBuffer);
        glGetBufferSubData(GL_PIXEL_PACK_BUFFER, 0, pixels.clear());
        glBindBuffer(GL_PIXEL_PACK_BUFFER, buffer);
        packing = true;
        packer.execute(this::pack);
        costNs = Math.max(costNs, System.nanoTime() - t);
        dear = costNs > DEAR_NS ? dear + 1 : Math.max(0, dear - 1);
        if (dear >= 3 && everyNs < 60_000_000_000L) {
            dear = 0;
            everyNs *= 2;
            session.note("pictures cost " + costNs / 1000 + " us, now every " + everyNs / 1_000_000_000L + " s");
        }
    }

    private void stop(Throwable t) {
        broken = true;
        session.fail("pictures", t);
    }

    private void pack() {
        try {
            // whole or not at all: the companion sends every .jpg it sees
            Path folder = Files.createDirectories(session.dir().resolve("shots"));
            ByteArrayOutputStream jpeg = new ByteArrayOutputStream(64 << 10);
            try (var write = STBIWriteCallback.create((context, data, size) -> {
                byte[] some = new byte[size];
                STBIWriteCallback.getData(data, size).get(some);
                jpeg.writeBytes(some);
            })) {
                STBImageWrite.stbi_write_jpg_to_func(write, 0L, width, height, 4, pixels, QUALITY);
            }
            Path part = Files.write(folder.resolve(".part"), jpeg.toByteArray());
            Files.move(part, folder.resolve(takenUtc + ".jpg"));
        } catch (Throwable t) {
            stop(t);
        } finally {
            packing = false;
        }
    }
}
