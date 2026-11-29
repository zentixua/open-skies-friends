import jdk.jfr.Configuration;
import jdk.jfr.Recording;
import java.nio.file.Path;
import java.time.Duration;

/**
 * Probe for Session.onExit: our shutdown hook calls Recording.stop() while JFR's own ShutdownHook
 * (dump-on-exit, then PlatformRecorder.destroy() -> repository.clear()) runs concurrently.
 * Run many times; a run whose out file is empty or tiny lost its recording to the race.
 */
public class JfrHookRace {
    public static void main(String[] a) throws Exception {
        Path out = Path.of(a[0]);
        Recording r = new Recording(Configuration.getConfiguration("default"));
        r.setToDisk(true);
        r.setMaxSize(768L << 20);
        r.setDumpOnExit(true);
        r.setDestination(out);
        r.enable("jdk.ThreadPark").withThreshold(Duration.ofMillis(10)).withStackTrace();
        r.start();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try { r.stop(); } catch (Throwable t) { System.out.println("stop threw " + t); }
        }, "osdiag-exit"));
        byte[][] junk = new byte[2000][];
        for (int i = 0; i < 200_000; i++) junk[i % 2000] = new byte[1024];
        Thread.sleep(Long.parseLong(a[1]));
        System.exit(0);
    }
}
