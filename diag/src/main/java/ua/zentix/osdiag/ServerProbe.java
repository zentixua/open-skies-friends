package ua.zentix.osdiag;

import com.google.common.collect.Lists;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.BaseCommandBlock;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.*;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.*;
import net.neoforged.neoforge.event.tick.*;

import java.nio.file.Files;
import java.util.*;
import java.util.stream.Collectors;

/**
 * The server, dedicated or integrated. Once a second ticks.csv (tick length Pre to Post, the mod work in Post
 * included, unlike getTickTimesNanos; the interval between tick starts, which shows the whole stall; each dimension's
 * share) and players.csv; every 10 s world.csv; marks in session.log.
 */
final class ServerProbe {
    private static final long CENSUS_NS = 10_000_000_000L;
    private static final int COUNTED_PER_TICK = 2000;
    /** Commands whose arguments say what happened in the world; of others only the name is kept, of talk nothing. */
    private static final Set<String> WITH_ARGUMENTS = Set.of("incoming", "clearsmoke", "tp", "teleport", "time",
            "weather", "kill");
    private static final Set<String> TALK = Set.of("say", "me", "msg", "tell", "w", "teammsg", "tm", "tellraw");
    private final Session session;
    private final double[] lengths = new double[64];
    private int count;
    private double maxInterval;
    private long tickStart;
    private long lastStart;
    private long windowStart;
    private final Own own;
    private long levelStart;
    /** Per dimension: summed and longest tick of this second, in nanoseconds. */
    private final Map<ServerLevel, long[]> levels = new LinkedHashMap<>();
    private final Map<ServerPlayer, Vec3> places = new HashMap<>();
    private final ArrayDeque<ServerLevel> toCount = new ArrayDeque<>();
    /** The dimension being counted: its entities, how far, and what was found by type and by chunk. */
    private List<Entity> entities;
    private int counted;
    private final Reference2IntOpenHashMap<EntityType<?>> types = new Reference2IntOpenHashMap<>();
    private final Long2IntOpenHashMap chunks = new Long2IntOpenHashMap();
    private long nextCensus;

    ServerProbe(Session session) {
        this.session = session;
        this.own = new Own(session::note);
        session.writer("ticks.csv").line("utc_ms,ticks,tick_p50_ms,tick_p95_ms,tick_max_ms,start_interval_max_ms,players,"
                + "loaded_chunks,dimensions_mean/max_ms,own_max_ms,dropped_items,own_parts_max/cpu_ms");
        session.writer("players.csv").line("utc_ms,name,dimension,x,y,z,yaw,pitch,ping_ms,game_mode,vehicle");
        session.writer("world.csv").line("utc_ms,dimension,loaded_chunks,ticking_block_entities,day_time,raining,"
                + "thundering,entities,types,densest_chunks");
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onPre(ServerTickEvent.Pre event) {
        long now = System.nanoTime();
        if (lastStart != 0) {
            maxInterval = Math.max(maxInterval, (now - lastStart) / 1e6);
        }
        lastStart = now;
        tickStart = now;
        session.pulse.beat(Pulse.TICK);
        if (windowStart == 0) {
            windowStart = now;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onLevelPre(LevelTickEvent.Pre event) {
        if (event.getLevel() instanceof ServerLevel) {
            levelStart = System.nanoTime();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onLevelPost(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level) {
            long[] t = levels.computeIfAbsent(level, l -> new long[2]);
            long took = System.nanoTime() - levelStart;
            t[0] += took;
            t[1] = Math.max(t[1], took);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onPost(ServerTickEvent.Post event) {
        long now = own.start();
        if (tickStart == 0) {
            return;
        }
        if (count < lengths.length) {
            lengths[count++] = (now - tickStart) / 1e6;
        }
        try {
            jumps(event.getServer());
            own.lap("places");
            count(event.getServer(), now);
            own.lap("census");
            if (now - windowStart >= 1_000_000_000L) {
                windowStart = now;
                second(event.getServer());
            }
        } catch (Throwable t) {
            session.fail("server", t);
        }
        own.lap("lines");
        own.endFrame(now);
    }

    private void second(MinecraftServer server) {
        long utc = System.currentTimeMillis();
        double[] sorted = Stats.sorted(lengths, count);
        int chunks = 0;
        int items = 0;
        for (var level : server.getAllLevels()) {
            chunks += level.getChunkSource().getLoadedChunksCount();
            for (Entity e : level.getAllEntities()) {
                items += e instanceof ItemEntity ? 1 : 0;
            }
        }
        own.lap("dropped_items");
        StringBuilder dimensions = new StringBuilder();
        levels.forEach((level, t) -> dimensions.append(dimensions.isEmpty() ? "" : " ").append(level.dimension().location())
                .append('=').append(Stats.csv(t[0] / 1e6 / Math.max(1, count))).append('/').append(Stats.csv(t[1] / 1e6)));
        session.writer("ticks.csv").line(Stats.csv(utc, count, Stats.pct(sorted, 0.5), Stats.pct(sorted, 0.95),
                Stats.pct(sorted, 1.0), maxInterval, server.getPlayerCount(), chunks, dimensions.toString(), own.maxMs(), items, own.parts()));
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            session.writer("players.csv").line(Stats.csv(utc, name(p), p.level().dimension().location(), p.getX(), p.getY(),
                    p.getZ(), p.getYRot(), p.getXRot(), p.connection.latency(), p.gameMode.getGameModeForPlayer().getName(),
                    p.getVehicle() == null ? null : p.getVehicle().getType().toShortString()));
        }
        count = 0;
        maxInterval = 0;
        own.endSecond();
        levels.clear();
    }

    /** One dimension after another, each 2000 entities a tick, so tens of thousands cost no tick. */
    private void count(MinecraftServer server, long now) {
        if (toCount.isEmpty() && now >= nextCensus) {
            nextCensus = now + CENSUS_NS;
            server.getAllLevels().forEach(toCount::add);
        }
        ServerLevel level = toCount.peek();
        if (level == null) {
            return;
        }
        if (entities == null) {
            entities = Lists.newArrayList(level.getAllEntities());
            counted = 0;
            types.clear();
            chunks.clear();
            return;
        }
        for (int end = Math.min(entities.size(), counted + COUNTED_PER_TICK); counted < end; counted++) {
            types.addTo(entities.get(counted).getType(), 1);
            chunks.addTo(entities.get(counted).chunkPosition().toLong(), 1);
        }
        if (counted == entities.size()) {
            toCount.remove();
            session.writer("world.csv").line(Stats.csv(System.currentTimeMillis(), level.dimension().location(),
                    level.getChunkSource().getLoadedChunksCount(), level.blockEntityTickers.size(), level.getDayTime(),
                    level.isRaining(), level.isThundering(), counted,
                    types.reference2IntEntrySet().stream().sorted((a, b) -> b.getIntValue() - a.getIntValue())
                            .map(e -> EntityType.getKey(e.getKey()) + "=" + e.getIntValue()).collect(Collectors.joining(" ")),
                    chunks.long2IntEntrySet().stream().sorted((a, b) -> b.getIntValue() - a.getIntValue()).limit(10)
                            .map(e -> ChunkPos.getX(e.getLongKey()) + ":" + ChunkPos.getZ(e.getLongKey()) + "="
                                    + e.getIntValue()).collect(Collectors.joining(" "))));
            entities = null;
        }
    }

    private void jumps(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Vec3 before = places.put(p, p.position());
            if (before != null && before.distanceToSqr(p.position()) > 32 * 32) {
                session.note("teleport " + name(p) + " " + at(before) + " -> " + at(p.position()));
            }
        }
    }

    private static String at(Vec3 v) {
        return Stats.csv(v.x, v.y, v.z).replace(',', ' ');
    }

    private static String name(ServerPlayer p) {
        return p.getGameProfile().getName();
    }

    @SubscribeEvent
    public void onStarted(ServerStartedEvent event) {
        session.note("world start");
        try {
            Files.writeString(session.dir().resolve(Companion.WORLD),
                    event.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().toString());
        } catch (Throwable t) {
            session.fail("world", t);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onStopping(ServerStoppingEvent event) {
        session.note("world stopping");
        session.pulse.rest(Pulse.TICK);
        session.pulse.beat(Pulse.STOP);
    }

    /** A singleplayer world switch starts a new server: the gap between worlds is not a stall. */
    @SubscribeEvent
    public void onStopped(ServerStoppedEvent event) {
        session.note("world stop");
        session.pulse.rest(Pulse.TICK);
        if (!event.getServer().isDedicatedServer()) { // a dedicated one's stop ends with its process
            session.pulse.rest(Pulse.STOP);
        } else if (session.pulse.rests(Pulse.STOP)) { // a crash comes here without ServerStoppingEvent
            session.pulse.beat(Pulse.STOP);
        }
        lastStart = tickStart = windowStart = 0;
        count = 0;
        maxInterval = 0;
        levels.clear();
        places.clear();
        toCount.clear();
        entities = null;
    }

    @SubscribeEvent
    public void onJoin(PlayerEvent.PlayerLoggedInEvent event) {
        session.note("join " + event.getEntity().getGameProfile().getName());
    }

    @SubscribeEvent
    public void onLeave(PlayerEvent.PlayerLoggedOutEvent event) {
        session.note("leave " + event.getEntity().getGameProfile().getName());
        places.remove(event.getEntity()); // equal by the entity's number, also after a respawn
    }

    @SubscribeEvent
    public void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        session.note("dimension " + event.getEntity().getGameProfile().getName() + " " + event.getFrom().location() + " -> "
                + event.getTo().location());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            var by = event.getSource().getEntity();
            places.remove(p);
            session.note("death " + name(p) + " " + event.getSource().getMsgId()
                    + (by == null ? "" : " by " + by.getType().toShortString()) + " at " + at(p.position()));
        }
    }

    @SubscribeEvent
    public void onReload(AddReloadListenerEvent event) {
        session.note("datapacks load");
    }

    @SubscribeEvent
    public void onReloaded(OnDatapackSyncEvent event) {
        if (event.getPlayer() == null) {
            session.note("datapacks loaded");
        }
    }

    /** What operators and the console ordered; command blocks repeat themselves and are left out. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onCommand(CommandEvent event) {
        try {
            CommandSourceStack source = event.getParseResults().getContext().getSource();
            if (!source.hasPermission(2) || source.source instanceof BaseCommandBlock) {
                return;
            }
            String command = command(event.getParseResults().getReader().getString());
            if (command != null) {
                session.note("command " + source.getTextName() + " " + command);
            }
        } catch (Throwable t) {
            session.fail("command", t);
        }
    }

    static String command(String typed) {
        String s = typed.strip().replaceFirst("^/?(minecraft:)?", "");
        String word = s.split("\\s", 2)[0];
        return TALK.contains(word) ? null : WITH_ARGUMENTS.contains(word) ? s.replace('\n', ' ') : word;
    }
}
