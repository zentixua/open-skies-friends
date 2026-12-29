package ua.zentix.osdiag;

import com.mojang.blaze3d.audio.Channel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.sound.*;
import org.lwjgl.openal.AL10;

import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * sounds.csv: every sound asked for, with the volume it asks for and the gain its source has at the card when it starts,
 * and once a second those that play on. The card is asked on the sound engine's own thread only, as the engine does.
 */
final class Sounds {
    /** Ticks in which a sound's file may still be read from the disk before its line goes without the gain. */
    private static final int PATIENCE = 100;

    private record Asked(long utc, SoundInstance sound) {
    }

    /** A sound the engine took, whose source has not started yet. */
    private record Taken(String line, SoundInstance sound, int until) {
    }

    private final Session session;
    private final Queue<Asked> asked = new ConcurrentLinkedQueue<>();
    private final ArrayDeque<Taken> taken = new ArrayDeque<>();
    /** By the object itself: other mods' sounds may call different ones equal. */
    private final Map<SoundInstance, Float> gains = Collections.synchronizedMap(new IdentityHashMap<>());
    private Set<SoundInstance> playing = Set.of();
    private int ticks;

    Sounds(Session session) {
        this.session = session;
        session.writer("sounds.csv").line("utc_ms,sound,category,volume,pitch,x,y,z,distance,result,gain");
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onSound(PlaySoundEvent event) {
        SoundInstance s = event.getSound();
        asked.add(new Asked(System.currentTimeMillis(), s == null ? event.getOriginalSound() : s));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onSource(PlaySoundSourceEvent event) {
        gains.put(event.getSound(), gain(event.getChannel()));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onStream(PlayStreamingSourceEvent event) {
        gains.put(event.getSound(), gain(event.getChannel()));
    }

    private static float gain(Channel channel) {
        return AL10.alGetSourcef(channel.source, AL10.AL_GAIN);
    }

    /** By the end of the tick the engine has given a sound a source or refused it (silent, no source free, another mod). */
    void tick(Minecraft mc) {
        ticks++;
        var ear = mc.gameRenderer.getMainCamera().getPosition();
        for (Asked a = asked.poll(); a != null; a = asked.poll()) {
            boolean started = gains.containsKey(a.sound()) || mc.getSoundManager().isActive(a.sound());
            String line = line(a.utc(), a.sound(), ear, started ? "started" : "refused");
            if (started) {
                taken.add(new Taken(line, a.sound(), ticks + PATIENCE));
            } else {
                write(line, null);
            }
        }
        for (var it = taken.iterator(); it.hasNext(); ) {
            Taken t = it.next();
            Float gain = gains.remove(t.sound());
            if (gain != null || ticks >= t.until()) {
                write(t.line(), gain);
                it.remove();
            }
        }
        if (taken.isEmpty()) {
            gains.clear(); // of sounds that no PlaySoundEvent told about
        }
        if (ticks % 20 == 0) {
            playing(mc, ear);
        }
    }

    /** Those that played a second ago as well. */
    private void playing(Minecraft mc, Vec3 ear) {
        Set<SoundInstance> now = Collections.newSetFromMap(new IdentityHashMap<>());
        long utc = System.currentTimeMillis();
        var engine = mc.getSoundManager().soundEngine;
        Map<ChannelAccess.ChannelHandle, String> lines = new LinkedHashMap<>();
        engine.instanceToChannel.forEach((s, source) -> {
            now.add(s);
            if (playing.contains(s)) {
                lines.put(source, line(utc, s, ear, "playing"));
            }
        });
        playing = now;
        if (!lines.isEmpty()) { // the sound thread is woken once for all of them
            engine.executor.execute(() -> lines.forEach((source, line) -> {
                if (source.channel != null) { // else it has ended meanwhile
                    write(line, gain(source.channel));
                }
            }));
        }
    }

    private static String line(long utc, SoundInstance s, Vec3 ear, String result) {
        // a sound the engine never opened has no file and so no volume
        boolean open = s.getSound() != null;
        double distance = s.isRelative() ? Math.sqrt(s.getX() * s.getX() + s.getY() * s.getY() + s.getZ() * s.getZ())
                : Math.sqrt(ear.distanceToSqr(s.getX(), s.getY(), s.getZ()));
        return Stats.csv(utc, s.getLocation(), s.getSource().getName(), open ? s.getVolume() : null,
                open ? s.getPitch() : null, s.getX(), s.getY(), s.getZ(), distance, result);
    }

    private void write(String line, Float gain) {
        // three decimals more than elsewhere: a far sound's gain is small
        session.writer("sounds.csv").line(line + "," + (gain == null ? "" : Math.round(gain * 1e5) / 1e5));
    }
}
