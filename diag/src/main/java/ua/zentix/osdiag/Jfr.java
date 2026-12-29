package ua.zentix.osdiag;

import jdk.jfr.Configuration;
import jdk.jfr.Recording;

import javax.management.ObjectName;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.time.Duration;

/**
 * The Java Flight Recorder's ring. Its chunk files lie in the session's own folder and stay there after the game's
 * end, clean or not, so the companion sends each one once it is complete and the last one afterwards. Events of other
 * mods (their own jdk.jfr.Event classes) are recorded without being named here: JFR enables every event class that no
 * setting mentions.
 */
final class Jfr {
    private Jfr() {
    }

    static Recording start(Path repository, long maxBytes) throws Exception {
        dcmd("jfrConfigure", "repositorypath=" + quoted(repository), "preserve-repository=true");
        Recording r = new Recording(Configuration.getConfiguration("default"));
        r.setName("osdiag");
        r.setToDisk(true);
        r.setMaxSize(maxBytes);
        // Lock and park waits that can stall the render or server thread (default thresholds are 20 ms)
        r.enable("jdk.JavaMonitorEnter").withThreshold(Duration.ofMillis(10)).withStackTrace();
        r.enable("jdk.ThreadPark").withThreshold(Duration.ofMillis(10)).withStackTrace();
        r.enable("jdk.CPULoad").withPeriod(Duration.ofSeconds(1));
        r.enable("jdk.PhysicalMemory").withPeriod(Duration.ofSeconds(10));
        // Environment, system properties and command line can hold tokens and user paths; sockets hold addresses
        // and so do the game's own events, one for every packet
        for (String e : new String[]{"jdk.InitialEnvironmentVariable", "jdk.InitialSystemProperty", "jdk.JVMInformation",
                "jdk.SystemProcess", "jdk.ProcessStart", "jdk.NativeLibrary", "jdk.ActiveRecording", "jdk.SocketRead", "jdk.SocketWrite",
                "minecraft.PacketSent", "minecraft.PacketReceived", "minecraft.NetworkSummary"}) {
            r.disable(e);
        }
        r.start();
        return r;
    }

    /**
     * Whether JFR has written a chunk to its end. At a rotation the next file is there before the last one is ended, so
     * the header tells, not the order: byte 64 is 0 and the size in it is the file's.
     */
    static boolean complete(Path chunk) throws IOException {
        try (FileChannel ch = FileChannel.open(chunk)) {
            ByteBuffer head = ByteBuffer.allocate(68);
            return ch.read(head, 0) == 68 && head.get(64) == 0 && head.getLong(8) == ch.size();
        }
    }

    /** The diagnostic command parser splits on spaces; quotes keep a path like ".../Open Skies/..." whole. */
    static String quoted(Path p) {
        return "\"" + p.toAbsolutePath().toString().replace('\\', '/') + "\"";
    }

    static String dcmd(String command, String... args) throws Exception {
        return (String) ManagementFactory.getPlatformMBeanServer().invoke(
                new ObjectName("com.sun.management:type=DiagnosticCommand"), command, new Object[]{args},
                new String[]{String[].class.getName()});
    }
}
