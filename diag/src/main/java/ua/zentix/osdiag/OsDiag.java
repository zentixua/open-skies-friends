package ua.zentix.osdiag;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

/**
 * The black box of the friends' pack: what it records and where is in diag/README.md. Every part is guarded: a failure here logs one line and never breaks the game.
 */
@Mod(OsDiag.ID)
public final class OsDiag {
    static final String ID = "osdiag";
    static final Logger LOG = LoggerFactory.getLogger("osdiag");

    public OsDiag(IEventBus modBus) {
        try {
            Path gameDir = FMLPaths.GAMEDIR.get();
            Settings settings = Settings.load(gameDir);
            if (!settings.enabled()) {
                LOG.info("Disabled (config/osdiag.properties)");
                return;
            }
            Path modJar = ModList.get().getModFileById(ID).getFile().getFilePath();
            boolean client = FMLEnvironment.dist == Dist.CLIENT;
            Session session = Session.start(gameDir, settings, modJar, client ? "client" : "server",
                    client ? ClientProbe.playerName() : "");
            NeoForge.EVENT_BUS.register(new ServerProbe(session));
            if (client) {
                ClientProbe.register(session, modBus);
            }
        } catch (Throwable t) {
            LOG.error("Not started", t);
        }
    }
}
