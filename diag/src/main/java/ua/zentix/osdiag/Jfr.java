package ua.zentix.osdiag;

import jdk.jfr.Configuration;
import jdk.jfr.Recording;

import javax.management.ObjectName;
import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import java.time.Duration;
import java.util.function.BiConsumer;

/**
 * The Java Flight Recorder's ring. Its chunk files lie in the session's own folder and stay there after the game's
 * end, clean or not, so the companion sends each one once it is complete and the last one afterwards. Events of other
 * mods (their own jdk.jfr.Event classes) are recorded without being named here: JFR enables every event class that no
 * setting mentions.
 */
final class Jfr {
    private Jfr() {
    }

    static Recording start(Path repository, long maxBytes, BiConsumer<String, Throwable> fail) throws Exception {
        try {
            dcmd("jfrConfigure", "repositorypath=" + quoted(repository), "preserve-repository=true");
        } catch (Throwable t) {
            fail.accept("jfr-repository", t); // records in the default repository instead
        }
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
        for (String e : new String[]{"InitialEnvironmentVariable", "InitialSystemProperty", "JVMInformation",
                "SystemProcess", "NativeLibrary", "ActiveRecording", "SocketRead", "SocketWrite"}) {
            r.disable("jdk." + e);
        }
        r.start();
        return r;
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
