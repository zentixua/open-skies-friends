package ua.zentix.osdiag;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.Arrays;
import java.util.Locale;

/**
 * Client frame times, one line a second in frames.csv (frame interval percentiles, where the player stands), each
 * frame over 100 ms in hitches.csv, and world joins and leaves in session.log.
 */
final class ClientProbe {
    private static final double HITCH_MS = 100;
    private final Session session;
    private final double[] frames = new double[4096];
    private int count;
    private long last;
    private long windowStart;

    private ClientProbe(Session session) {
        this.session = session;
        session.writer("frames.csv").line(
                "utc_ms,frames,frame_p50_ms,frame_p95_ms,frame_p99_ms,frame_max_ms,in_world,x,y,z,dimension,"
                        + "particles,entities,heap_used_mb");
        session.writer("hitches.csv").line("utc_ms,frame_ms,x,y,z");
    }

    static void register(Session session) {
        NeoForge.EVENT_BUS.register(new ClientProbe(session));
    }

    @SubscribeEvent
    public void onFrame(RenderFrameEvent.Post event) {
        long now = System.nanoTime();
        if (last != 0) {
            double ms = (now - last) / 1e6;
            if (count < frames.length) {
                frames[count++] = ms;
            }
            if (ms >= HITCH_MS) {
                hitch(ms);
            }
        } else {
            windowStart = now;
        }
        last = now;
        if (now - windowStart >= 1_000_000_000L) {
            flush();
            windowStart = now;
        }
    }

    private void hitch(double ms) {
        try {
            var player = Minecraft.getInstance().player;
            session.writer("hitches.csv").line(player == null
                    ? String.format(Locale.ROOT, "%d,%.1f,,,", System.currentTimeMillis(), ms)
                    : String.format(Locale.ROOT, "%d,%.1f,%.1f,%.1f,%.1f", System.currentTimeMillis(), ms,
                            player.getX(), player.getY(), player.getZ()));
        } catch (Throwable t) {
            session.fail("hitch", t);
        }
    }

    private void flush() {
        try {
            double[] sorted = Arrays.copyOf(frames, count);
            Arrays.sort(sorted);
            Minecraft mc = Minecraft.getInstance();
            var player = mc.player;
            var level = mc.level;
            Runtime rt = Runtime.getRuntime();
            long heapMb = (rt.totalMemory() - rt.freeMemory()) >> 20;
            String where = player == null || level == null ? "0,,,,"
                    : String.format(Locale.ROOT, "1,%.1f,%.1f,%.1f,%s", player.getX(), player.getY(), player.getZ(),
                            level.dimension().location());
            String particles = mc.particleEngine.countParticles();
            int entities = level == null ? 0 : level.getEntityCount();
            session.writer("frames.csv").line(String.format(Locale.ROOT, "%d,%d,%.1f,%.1f,%.1f,%.1f,%s,%s,%d,%d",
                    System.currentTimeMillis(), count, Stats.pct(sorted, 0.5), Stats.pct(sorted, 0.95),
                    Stats.pct(sorted, 0.99), Stats.pct(sorted, 1.0), where, particles, entities, heapMb));
        } catch (Throwable t) {
            session.fail("frames", t);
        }
        count = 0;
    }

    @SubscribeEvent
    public void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        try {
            Minecraft mc = Minecraft.getInstance();
            ServerData server = mc.getCurrentServer();
            session.player(mc.getUser().getName());
            session.note("join " + (server == null ? "singleplayer" : "server " + server.ip));
        } catch (Throwable t) {
            session.fail("login", t);
        }
    }

    @SubscribeEvent
    public void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        session.note("leave");
    }
}
