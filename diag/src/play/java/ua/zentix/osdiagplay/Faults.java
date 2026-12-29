package ua.zentix.osdiagplay;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

/**
 * For check_play.py only, never in the pack: a game thread that waits for a worker, as the pack's server did in its stop.
 * A file "hang-frame", "hang-tick" or "hang-stop" in the game's folder holds the seconds.
 */
@Mod("osdiagplay")
public final class Faults {
    public Faults() {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Pre.class, e -> hang("frame"));
        }
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Pre.class, e -> hang("tick"));
        NeoForge.EVENT_BUS.addListener(ServerStoppingEvent.class, e -> hang("stop"));
    }

    private static void hang(String where) {
        Path order = FMLPaths.GAMEDIR.get().resolve("hang-" + where);
        if (!Files.exists(order)) {
            return;
        }
        try {
            long seconds = Long.parseLong(Files.readString(order).trim());
            Files.delete(order);
            CompletableFuture<Void> work = new CompletableFuture<>();
            Thread.ofPlatform().daemon().name("slow-worker").start(() -> busy(seconds, work));
            work.join();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static void busy(long seconds, CompletableFuture<Void> work) {
        try {
            Thread.sleep(seconds * 1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        work.complete(null);
    }
}
