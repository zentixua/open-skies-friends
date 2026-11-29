package ua.zentix.osdiag;

import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.Arrays;

/**
 * Server tick times (dedicated or integrated), one line a second in ticks.csv: tick length Pre to Post (the mod work
 * in Post included, unlike getTickTimesNanos) and the interval between tick starts, which shows the whole stall.
 */
final class ServerProbe {
    private final Session session;
    private final double[] lengths = new double[64];
    private int count;
    private double maxInterval;
    private long tickStart;
    private long lastStart;
    private long windowStart;

    ServerProbe(Session session) {
        this.session = session;
        session.writer("ticks.csv").line(
                "utc_ms,ticks,tick_p50_ms,tick_p95_ms,tick_max_ms,start_interval_max_ms,players,loaded_chunks");
    }

    @SubscribeEvent
    public void onPre(ServerTickEvent.Pre event) {
        long now = System.nanoTime();
        if (lastStart != 0) {
            maxInterval = Math.max(maxInterval, (now - lastStart) / 1e6);
        }
        lastStart = now;
        tickStart = now;
        if (windowStart == 0) {
            windowStart = now;
        }
    }

    @SubscribeEvent
    public void onPost(ServerTickEvent.Post event) {
        long now = System.nanoTime();
        if (tickStart == 0) {
            return;
        }
        if (count < lengths.length) {
            lengths[count++] = (now - tickStart) / 1e6;
        }
        if (now - windowStart >= 1_000_000_000L) {
            flush(event.getServer());
            windowStart = now;
        }
    }

    /** A singleplayer world switch starts a new server: the gap between worlds is not a stall. */
    @SubscribeEvent
    public void onStopped(ServerStoppedEvent event) {
        lastStart = 0;
        tickStart = 0;
        windowStart = 0;
        count = 0;
        maxInterval = 0;
    }

    private void flush(MinecraftServer server) {
        try {
            double[] sorted = Arrays.copyOf(lengths, count);
            Arrays.sort(sorted);
            int chunks = 0;
            for (var level : server.getAllLevels()) {
                chunks += level.getChunkSource().getLoadedChunksCount();
            }
            session.writer("ticks.csv").line(String.format(java.util.Locale.ROOT, "%d,%d,%.1f,%.1f,%.1f,%.1f,%d,%d",
                    System.currentTimeMillis(), count, Stats.pct(sorted, 0.5), Stats.pct(sorted, 0.95),
                    Stats.pct(sorted, 1.0), maxInterval, server.getPlayerCount(), chunks));
        } catch (Throwable t) {
            session.fail("ticks", t);
        }
        count = 0;
        maxInterval = 0;
    }
}
