package ua.zentix.osdiag;

import jdk.jfr.Configuration;
import jdk.jfr.Recording;
import net.neoforged.fml.ModList;

import javax.management.ObjectName;
import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One game run: its folder under osdiag/, a JFR ring (bounded by size) dumped at exit, a GC and safepoint log, the
 * probes' CSV files. At exit, and at the next start for runs that ended without one, a separate Uploader process
 * gathers the logs once this JVM is gone, zips the folder and uploads it.
 */
final class Session {
    private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT);

    private final String side;
    private final Path gameDir;
    private final Path dir;
    private final Settings settings;
    private final Path modJar;
    private final Map<String, LineWriter> writers = new ConcurrentHashMap<>();
    private final Set<String> failed = ConcurrentHashMap.newKeySet();
    private volatile Recording recording;
    @SuppressWarnings("unused") // kept reachable: the lock lives as long as the JVM
    private static FileLock GAME_LOCK_HELD;

    private Session(Path gameDir, Path dir, Settings settings, Path modJar, String side) {
        this.side = side;
        this.gameDir = gameDir;
        this.dir = dir;
        this.settings = settings;
        this.modJar = modJar;
    }

    static Session start(Path gameDir, Settings settings, Path modJar, String side) throws IOException {
        Path base = gameDir.resolve(Uploader.BASE);
        Files.createDirectories(base);
        // Runs that ended without the exit hook (crash, killed process) close now, with the files they left
        Uploader.closeUnfinished(gameDir);
        // One bound for every way a run can end: orphaned JFR rings join their sessions, only the newest unsent
        // sessions keep their large files
        Uploader.housekeep(base);
        // Held until this JVM ends: an Uploader sees a running game by it and leaves the line to the game
        FileChannel gameLock = FileChannel.open(base.resolve(Uploader.GAME_LOCK), StandardOpenOption.CREATE,
                StandardOpenOption.WRITE);
        GAME_LOCK_HELD = gameLock.tryLock();
        String name = "session-" + ZonedDateTime.now(ZoneOffset.UTC).format(NAME) + "-" + side;
        Path dir = base.resolve(name);
        Files.createDirectories(dir);
        Session s = new Session(gameDir, dir, settings, modJar, side);
        s.writeInfo(side);
        s.startJfr();
        s.startGcLog();
        Runtime.getRuntime().addShutdownHook(new Thread(s::onExit, "osdiag-exit"));
        OsDiag.LOG.info("Recording to {}", dir);
        return s;
    }

    private void writeInfo(String side) throws IOException {
        var rt = Runtime.getRuntime();
        var os = ManagementFactory.getOperatingSystemMXBean();
        StringBuilder b = new StringBuilder();
        b.append("start_utc_ms=").append(System.currentTimeMillis()).append('\n');
        b.append("pid=").append(ProcessHandle.current().pid()).append('\n');
        b.append("side=").append(side).append('\n');
        b.append("java=").append(System.getProperty("java.vendor")).append(' ')
                .append(System.getProperty("java.runtime.version")).append('\n');
        b.append("os=").append(os.getName()).append(' ').append(os.getVersion()).append(' ').append(os.getArch())
                .append('\n');
        b.append("cpus=").append(rt.availableProcessors()).append('\n');
        b.append("max_heap_mb=").append(rt.maxMemory() >> 20).append('\n');
        if (os instanceof com.sun.management.OperatingSystemMXBean sun) {
            b.append("ram_mb=").append(sun.getTotalMemorySize() >> 20).append('\n');
        }
        // memory and GC flags only: other arguments can carry paths and -D values
        b.append("jvm_flags=").append(String.join(" ", ManagementFactory.getRuntimeMXBean().getInputArguments()
                .stream().filter(a -> a.startsWith("-X")).toList())).append('\n');
        b.append("\n[mods]\n");
        for (var mod : ModList.get().getMods()) {
            b.append(mod.getModId()).append(' ').append(mod.getVersion()).append('\n');
        }
        Files.writeString(dir.resolve("info.txt"), b.toString(), StandardCharsets.UTF_8);
    }

    private void startJfr() {
        try {
            // The ring's chunk files go to osdiag/ (on disk), not java.io.tmpdir, which is RAM on many Linux systems
            try {
                String repo = gameDir.resolve(Uploader.BASE).resolve(Uploader.JFR_REPOSITORY).toAbsolutePath()
                        .toString().replace('\\', '/');
                dcmd("jfrConfigure", "repositorypath=\"" + repo + "\"");
            } catch (Throwable t) {
                fail("jfr-repository", t); // records in the default repository instead
            }
            Recording r = new Recording(Configuration.getConfiguration("default"));
            r.setName("osdiag");
            r.setToDisk(true);
            r.setMaxSize(settings.jfrMaxMb() << 20);
            r.setDumpOnExit(true);
            r.setDestination(dir.resolve("recording.jfr"));
            // Lock and park waits that can stall the render or server thread (default thresholds are 20 ms)
            r.enable("jdk.JavaMonitorEnter").withThreshold(Duration.ofMillis(10)).withStackTrace();
            r.enable("jdk.ThreadPark").withThreshold(Duration.ofMillis(10)).withStackTrace();
            // Environment variables, system properties and the command line can hold tokens and user paths
            r.disable("jdk.InitialEnvironmentVariable");
            r.disable("jdk.InitialSystemProperty");
            r.disable("jdk.JVMInformation");
            // every process on the machine with its command line, native library and recording paths
            r.disable("jdk.SystemProcess");
            r.disable("jdk.NativeLibrary");
            r.disable("jdk.ActiveRecording");
            r.start();
            recording = r;
        } catch (Throwable t) {
            fail("jfr", t);
        }
    }

    private void startGcLog() {
        try {
            // The diagnostic command parser splits on spaces; quotes keep a path like ".../Open Skies/..." whole
            String file = dir.resolve("gc.log").toAbsolutePath().toString().replace('\\', '/');
            dcmd("vmLog", "output=\"" + file + "\"", "output_options=filecount=4,filesize=32m",
                    "what=gc*=info,safepoint=info", "decorators=utctime,uptimemillis,level,tags");
        } catch (Throwable t) {
            fail("gc-log", t);
        }
    }

    private static void dcmd(String command, String... args) throws Exception {
        ManagementFactory.getPlatformMBeanServer().invoke(
                new ObjectName("com.sun.management:type=DiagnosticCommand"), command, new Object[]{args},
                new String[]{String[].class.getName()});
    }

    /**
     * JFR's own exit hook writes recording.jfr (dump on exit); the Uploader waits for this process to end, so the
     * file is complete before it is read. Stopping the recording here would race that hook.
     */
    private void onExit() {
        note("exit");
        for (LineWriter w : writers.values()) {
            w.close();
        }
        try {
            Files.writeString(dir.resolve(Uploader.EXITED), "", StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // the Uploader then treats it as a run without a clean exit, which only adds files
        }
        launchUploader();
    }

    /**
     * A detached JVM with only this jar: waits for this process to end, then gathers, zips and uploads every closed
     * session. Nothing uploads while a game runs: a run that ended without this hook is closed at the next start and
     * sent after that run.
     */
    private void launchUploader() {
        if (System.getenv("CI") != null || settings.uploadUrl().isEmpty()) {
            return;
        }
        try {
            String java = ProcessHandle.current().info().command().orElse("java");
            Path jar = uploaderJar();
            List<String> cmd = new ArrayList<>(List.of(java, "-Xmx128m", "-XX:+UseSerialGC", "-cp",
                    jar.toAbsolutePath().toString(), Uploader.class.getName(),
                    gameDir.toAbsolutePath().toString(), settings.uploadUrl(), settings.uploadKey(),
                    Long.toString(settings.uploadBytesPerSecond()), Integer.toString(settings.keepSessions()),
                    Long.toString(ProcessHandle.current().pid()),
                    dir.getFileName().toString(), side));
            File log = gameDir.resolve(Uploader.BASE).resolve("upload.log").toFile();
            ProcessBuilder pb = new ProcessBuilder(cmd).redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.appendTo(log));
            // the game's agents and JVM flags are not the Uploader's
            pb.environment().remove("JAVA_TOOL_OPTIONS");
            pb.environment().remove("_JAVA_OPTIONS");
            pb.environment().remove("JDK_JAVA_OPTIONS");
            Process p = pb.start();
            p.getOutputStream().close();
        } catch (Throwable t) {
            fail("uploader", t);
        }
    }

    /**
     * A copy per game run, so a running Uploader never holds the jar in mods/ open (Windows would block its update)
     * and never holds the copy the next run writes. Older copies are deleted where no Uploader holds them.
     */
    private Path uploaderJar() throws IOException {
        if (Files.isDirectory(modJar)) {
            return modJar; // a development run: classes, not a jar
        }
        Path base = gameDir.resolve(Uploader.BASE);
        Path jar = base.resolve("uploader-" + ProcessHandle.current().pid() + ".jar");
        try (DirectoryStream<Path> old = Files.newDirectoryStream(base, "uploader-*.jar")) {
            for (Path p : old) {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException held) {
                    // still in use by an Uploader; the next run deletes it
                }
            }
        }
        Files.copy(modJar, jar, StandardCopyOption.REPLACE_EXISTING);
        return jar;
    }

    Path dir() {
        return dir;
    }

    LineWriter writer(String name) {
        return writers.computeIfAbsent(name, n -> new LineWriter(dir.resolve(n)));
    }

    void note(String line) {
        writer("session.log").line(System.currentTimeMillis() + " " + line);
    }

    void player(String name) {
        try {
            Files.writeString(dir.resolve("player"), name, StandardCharsets.UTF_8);
        } catch (IOException e) {
            fail("player", e);
        }
    }

    /** Logs a failing part once; the rest keeps recording. */
    void fail(String part, Throwable t) {
        if (failed.add(part)) {
            OsDiag.LOG.warn("{} failed: {}", part, t.toString());
        }
    }

    static final class LineWriter {
        private BufferedWriter out;

        LineWriter(Path file) {
            try {
                out = Files.newBufferedWriter(file, StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                        StandardOpenOption.APPEND);
            } catch (IOException e) {
                OsDiag.LOG.warn("Can't open {}: {}", file, e.toString());
            }
        }

        synchronized void line(String s) {
            if (out == null) {
                return;
            }
            try {
                out.write(s);
                out.newLine();
                out.flush();
            } catch (IOException e) {
                out = null;
            }
        }

        synchronized void close() {
            try {
                if (out != null) {
                    out.close();
                }
            } catch (IOException ignored) {
                // nothing left to write
            }
            out = null;
        }
    }
}
