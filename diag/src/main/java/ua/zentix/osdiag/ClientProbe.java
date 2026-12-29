package ua.zentix.osdiag;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.util.Unit;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;

import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * The client: each second a line in frames.csv and every frame's time in frametimes.csv, frames over 100 ms in
 * hitches.csv, every sound asked for in sounds.csv, what the player set or opened in state.csv when it changes,
 * marks in session.log. Its own time on the render thread is a column of frames.csv.
 */
final class ClientProbe {
    private static final double HITCH_MS = 100;

    private record Asked(long utc, SoundInstance sound) {
    }

    private final Session session;
    private final GpuTimer gpu;
    private final Shots shots;
    private final double[] frames = new double[4096];
    private int count;
    private long last;
    private long windowStart;
    private final Own own;
    private final Queue<Asked> sounds = new ConcurrentLinkedQueue<>();
    private final Map<String, String> state = new HashMap<>();
    private Screen screen;
    private boolean active;
    private long focusAsked;

    private ClientProbe(Session session) {
        this.session = session;
        this.gpu = new GpuTimer(session);
        this.own = new Own(session::note);
        this.shots = new Shots(session, own);
        session.writer("frames.csv").line("utc_ms,frames,frame_p50_ms,frame_p95_ms,frame_p99_ms,frame_max_ms,in_world,x,y,z,"
                + "dimension,particles,entities,heap_used_mb,yaw,pitch,gpu_p50_ms,gpu_max_ms,video_memory_free_mb,"
                + "sound_sources,own_max_ms,own_sum_ms,own_parts_max/cpu_ms");
        session.writer("frametimes.csv").line("utc_ms,frames_in_0.1ms,gpu_in_0.1ms");
        session.writer("hitches.csv").line("utc_ms,frame_ms,x,y,z");
        session.writer("state.csv").line("utc_ms,what,value");
        session.writer("sounds.csv").line("utc_ms,sound,category,volume,pitch,x,y,z,distance,result");
    }

    static String playerName() {
        return Minecraft.getInstance().getUser().getName();
    }

    static void register(Session session, IEventBus modBus) {
        ClientProbe probe = new ClientProbe(session);
        NeoForge.EVENT_BUS.register(probe);
        modBus.addListener(RegisterClientReloadListenersEvent.class, e -> e.registerReloadListener(
                (barrier, manager, prepare, reload, background, game) -> {
                    session.note("resources load");
                    return barrier.wait(Unit.INSTANCE).thenRunAsync(() -> session.note("resources loaded"), game);
                }));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onFrameStart(RenderFrameEvent.Pre event) {
        gpu.start(own.on("card_time", own.start()));
        own.lap("card_time");
    }

    /** The world, the hand and their effects are drawn, nothing of the interface yet; also with the interface hidden. */
    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public void onBeforeInterface(RenderGuiEvent.Pre event) {
        shots.capture(own.start());
        own.lap("pictures");
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onFrame(RenderFrameEvent.Post event) {
        long now = own.start();
        gpu.end();
        own.lap("card_time");
        shots.step(now);
        own.lap(shots.rehearsing() ? "rehearsal" : "pictures");
        focus(now);
        own.lap("window");
        if (last != 0) {
            double ms = (now - last) / 1e6;
            if (count < frames.length) {
                frames[count++] = ms;
            }
            if (ms >= HITCH_MS) {
                hitch(ms);
                own.lap("hitch");
            }
        } else {
            windowStart = now;
        }
        last = now;
        if (now - windowStart >= 1_000_000_000L) {
            windowStart = now;
            try {
                second();
            } catch (Throwable t) {
                session.fail("frames", t);
            }
            count = 0;
            own.endSecond();
        }
        own.lap("lines");
        own.endFrame(now);
    }

    /**
     * Looked at every frame, so that the moment of a return stands beside the first frames after it. How the window is out
     * of focus is a question to the window system, which answers in its own time: once a second.
     */
    private void focus(long t) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isWindowActive() == active && (active || t - focusAsked < 1_000_000_000L)) {
            return;
        }
        active = mc.isWindowActive();
        focusAsked = t;
        long window = mc.getWindow().getWindow();
        String now = active ? "focused" : GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_ICONIFIED) != 0 ? "minimised"
                : GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_VISIBLE) == 0 ? "hidden" : "unfocused";
        if (!now.equals(state.get("window"))) {
            session.note("window " + now);
            state("window", now);
        }
    }

    private void hitch(double ms) {
        var at = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        session.writer("hitches.csv").line(Stats.csv(System.currentTimeMillis(), ms, at.x, at.y, at.z));
        if (ms >= Shots.HITCH_MS) {
            shots.request();
        }
    }

    private void second() {
        long utc = System.currentTimeMillis();
        Minecraft mc = Minecraft.getInstance();
        var player = mc.player;
        var level = mc.level;
        boolean in = player != null && level != null;
        double[] sorted = Stats.sorted(frames, count);
        double[] gpuSorted = Stats.sorted(gpu.times, gpu.count);
        Runtime rt = Runtime.getRuntime();
        own.lap("lines");
        Integer videoMemory = own.on("video_memory", last) ? gpu.freeMemoryMb() : null;
        own.lap("video_memory");
        session.writer("frames.csv").line(Stats.csv(utc, count, Stats.pct(sorted, 0.5), Stats.pct(sorted, 0.95),
                Stats.pct(sorted, 0.99), Stats.pct(sorted, 1.0), in ? 1 : 0, in ? player.getX() : null,
                in ? player.getY() : null, in ? player.getZ() : null, in ? level.dimension().location() : null,
                mc.particleEngine.countParticles(), in ? level.getEntityCount() : 0,
                (rt.totalMemory() - rt.freeMemory()) >> 20, in ? net.minecraft.util.Mth.wrapDegrees(player.getYRot()) : null,
                in ? player.getXRot() : null, gpu.count == 0 ? null : Stats.pct(gpuSorted, 0.5),
                gpu.count == 0 ? null : Stats.pct(gpuSorted, 1.0), videoMemory,
                mc.getSoundManager().getDebugString().replace("Sounds: ", ""), own.maxMs(), own.sumMs(), own.parts()));
        session.writer("frametimes.csv").line(utc + "," + tenths(frames, count) + "," + tenths(gpu.times, gpu.count));
        gpu.count = 0;
        own.lap("lines");
        state(mc);
        own.lap("state");
    }

    private static String tenths(double[] ms, int count) {
        StringBuilder b = new StringBuilder(count * 4);
        for (int i = 0; i < count; i++) {
            b.append(i == 0 ? "" : " ").append(Math.round(ms[i] * 10));
        }
        return b.toString();
    }

    private void state(Minecraft mc) {
        Window w = mc.getWindow();
        var o = mc.options;
        if (!state.containsKey("card")) {
            state("card", GL11.glGetString(GL11.GL_RENDERER));
            state("driver", GL11.glGetString(GL11.GL_VERSION));
        }
        state("size", w.getWidth() + "x" + w.getHeight() + (w.isFullscreen() ? " fullscreen" : ""));
        state("fps_limit", w.getFramerateLimit() + " (option " + o.framerateLimit().get() + ")");
        state("vsync", o.enableVsync().get());
        state("render_distance", o.getEffectiveRenderDistance() + " (option " + o.renderDistance().get() + ")");
        state("interface_hidden", o.hideGui);
        state("camera", o.getCameraType() + (mc.isPaused() ? " paused" : ""));
        state("game_mode", mc.gameMode == null || mc.level == null ? null : mc.gameMode.getPlayerMode().getName());
        var riding = mc.player == null ? null : mc.player.getVehicle();
        state("riding", riding == null ? null : riding.getType().toShortString());
    }

    private void state(String what, Object value) {
        String v = String.valueOf(value);
        if (!v.equals(state.put(what, v))) {
            session.writer("state.csv").line(Stats.csv(System.currentTimeMillis(), what, v));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onTick(ClientTickEvent.Post event) {
        own.start();
        try {
            Minecraft mc = Minecraft.getInstance();
            // compared, not taken from ScreenEvent: other mods cancel and replace screens after it
            if (mc.screen != screen) {
                screen = mc.screen;
                state("screen", screen == null ? "none" : screen.getClass().getName());
            }
            sounds(mc);
        } catch (Throwable t) {
            session.fail("client", t);
        }
        own.lap("sounds");
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onSound(PlaySoundEvent event) {
        SoundInstance s = event.getSound();
        sounds.add(new Asked(System.currentTimeMillis(), s == null ? event.getOriginalSound() : s));
    }

    /** By the end of the tick the engine has given the sound a source or refused it (silent, no source free, another mod). */
    private void sounds(Minecraft mc) {
        var ear = mc.gameRenderer.getMainCamera().getPosition();
        for (Asked a = sounds.poll(); a != null; a = sounds.poll()) {
            SoundInstance s = a.sound();
            // a sound the engine never opened has no file and so no volume
            boolean open = s.getSound() != null;
            double distance = s.isRelative() ? Math.sqrt(s.getX() * s.getX() + s.getY() * s.getY() + s.getZ() * s.getZ())
                    : Math.sqrt(ear.distanceToSqr(s.getX(), s.getY(), s.getZ()));
            session.writer("sounds.csv").line(Stats.csv(a.utc(), s.getLocation(), s.getSource().getName(),
                    open ? s.getVolume() : null, open ? s.getPitch() : null, s.getX(), s.getY(), s.getZ(), distance,
                    mc.getSoundManager().isActive(s) ? "started" : "refused"));
        }
    }

    @SubscribeEvent
    public void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        session.note("join " + (Minecraft.getInstance().getCurrentServer() == null ? "singleplayer" : "server"));
    }

    @SubscribeEvent
    public void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        session.note("leave");
    }
}
