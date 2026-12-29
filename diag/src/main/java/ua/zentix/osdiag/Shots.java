package ua.zentix.osdiag;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import org.lwjgl.stb.*;
import org.lwjgl.system.MemoryUtil;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.*;

import static org.lwjgl.opengl.GL33C.*;

/**
 * A small picture of the world every 5 s and after a hitch, shots/<utc_ms>.jpg, without the render thread ever waiting
 * for the card. The card shrinks the frame into a small framebuffer; once a fence says that this is done, some frames
 * later, the small picture is read into a pixel buffer, a strip each frame (reading right after the shrinking makes
 * drivers without an asynchronous read, like Mesa's for old Intel cards, wait for everything ordered before it); after
 * one more fence a thread of its own copies the buffer's memory and packs the JPEG. One picture is made and thrown
 * away before the first world, so that shaders, memory and classes are ready.
 */
final class Shots {
    static final double HITCH_MS = 250;
    private static final int WIDTH = 640;
    private static final int STRIPS = 8;
    private static final int QUALITY = 60;
    private static final long MIN_GAP_NS = 1_000_000_000L;
    private static final long EVERY_NS = 5_000_000_000L;

    private enum Step { NONE, SHRINKING, READING, ARRIVING, COPYING }

    private final Session session;
    private final Own own;
    private final ExecutorService packer = Executors.newSingleThreadExecutor(
            r -> Thread.ofPlatform().daemon().priority(Thread.MIN_PRIORITY).name("osdiag-pictures").unstarted(r));
    private long last;
    private boolean requested;
    private volatile boolean broken;

    private int width;
    private int height;
    private int framebuffer;
    private int renderbuffer;
    private int pixelBuffer;
    private ByteBuffer pixels;
    /** The picture under way: how far it is, its fence, the rows read, when it was taken; "rehearsal" is not kept. */
    private Step step = Step.NONE;
    private long fence;
    private int rows;
    private long takenUtc;
    private boolean rehearsal;
    private boolean rehearsed;
    private volatile boolean copied;
    private volatile boolean packing;

    Shots(Session session, Own own) {
        this.session = session;
        this.own = own;
    }

    /** The picture before the first world: what it costs in the menu says nothing about the others. */
    boolean rehearsing() {
        return rehearsal;
    }

    void request() {
        requested = true;
    }

    /** On the render thread, before the interface is drawn. */
    void capture(long now) {
        if (Minecraft.getInstance().level != null && now - last >= (requested ? MIN_GAP_NS : EVERY_NS)) {
            shrink(now);
        }
    }

    private void shrink(long now) {
        RenderTarget world = Minecraft.getInstance().getMainRenderTarget();
        if (broken || step != Step.NONE || packing || world.width < 16 || world.height < 16 || !own.on("pictures", now)) {
            return;
        }
        requested = false;
        last = now;
        rehearsal = Minecraft.getInstance().level == null;
        rehearsed = true;
        takenUtc = System.currentTimeMillis();
        guarded(() -> {
            prepare(Math.min(WIDTH, world.width), world);
            glBindFramebuffer(GL_READ_FRAMEBUFFER, world.frameBufferId);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, framebuffer);
            // upside down: GL's rows go up, a picture's go down
            glBlitFramebuffer(0, 0, world.width, world.height, 0, height, width, 0, GL_COLOR_BUFFER_BIT, GL_LINEAR);
            fence = glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
            rows = 0;
            step = Step.SHRINKING;
        });
    }

    /** Runs GL calls and puts back what they bound. */
    private void guarded(Runnable calls) {
        int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        int draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        int buffer = glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING);
        boolean scissor = glIsEnabled(GL_SCISSOR_TEST);
        try {
            glDisable(GL_SCISSOR_TEST); // it would cut the copy
            calls.run();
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

    /** On the render thread at a frame's end: the next small step of the picture under way, if the card is ready for it. */
    void step(long now) {
        if (!rehearsed && Minecraft.getInstance().level == null) {
            shrink(now);
            return;
        }
        if (step == Step.NONE || broken || step == Step.COPYING && !copied
                || fence != 0 && glClientWaitSync(fence, 0, 0) == GL_TIMEOUT_EXPIRED) {
            return;
        }
        if (fence != 0) {
            glDeleteSync(fence);
            fence = 0;
        }
        guarded(() -> {
            glBindBuffer(GL_PIXEL_PACK_BUFFER, pixelBuffer);
            switch (step) {
                case SHRINKING, READING -> {
                    step = Step.READING;
                    int n = Math.min(height - rows, (height + STRIPS - 1) / STRIPS);
                    glBindFramebuffer(GL_READ_FRAMEBUFFER, framebuffer);
                    glReadPixels(0, rows, width, n, GL_RGBA, GL_UNSIGNED_BYTE, (long) rows * width * 4);
                    rows += n;
                    if (rows == height) {
                        fence = glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
                        step = Step.ARRIVING;
                    }
                }
                case ARRIVING -> {
                    ByteBuffer memory = Objects.requireNonNull(glMapBufferRange(GL_PIXEL_PACK_BUFFER, 0,
                            (long) width * height * 4, GL_MAP_READ_BIT), "the pixel buffer can't be mapped");
                    copied = false;
                    packing = true;
                    step = Step.COPYING;
                    packer.execute(() -> pack(memory));
                }
                default -> {
                    glUnmapBuffer(GL_PIXEL_PACK_BUFFER);
                    step = Step.NONE;
                }
            }
        });
    }

    private void stop(Throwable t) {
        broken = true;
        session.fail("pictures", t);
    }

    private void pack(ByteBuffer memory) {
        try {
            MemoryUtil.memCopy(memory, pixels);
            copied = true;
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
            if (rehearsal) {
                Files.delete(part);
            } else {
                Files.move(part, folder.resolve(takenUtc + ".jpg"));
            }
        } catch (Throwable t) {
            stop(t);
        } finally {
            packing = false;
        }
    }
}
