package ua.zentix.osdiag;

import jdk.jfr.Recording;
import net.neoforged.fml.ModList;

import java.io.File;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.net.URISyntaxException;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;

/**
 * One game run: its folder under osdiag/ with the JFR ring, the GC and safepoint log and the probes' files. The game
 * only writes there; a companion process started with it (Companion) adds what lies outside and sends all of it.
 */
final class Session {
    private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT);

    private final Path gameDir;
    private final Path dir;
    private final Path modJar;
    private final Map<String, LineWriter> writers = new ConcurrentHashMap<>();
    private final Set<String> failed = ConcurrentHashMap.newKeySet();
    final Pulse pulse = new Pulse();
    private Process companion;
    private int companionStarts;
    // kept reachable for the JVM's life: the ring, and the lock by which companions see a running game
    @SuppressWarnings("unused")
    private Recording recording;
    @SuppressWarnings("unused")
    private FileLock gameLock;

    private Session(Path gameDir, Path dir, Path modJar) {
        this.gameDir = gameDir;
        this.dir = dir;
        this.modJar = modJar;
    }

    static Session start(Path gameDir, Settings settings, Path modJar, String side, String player) throws IOException {
        Path base = gameDir.resolve(Companion.BASE);
        // The random end keeps two runs apart and the receiver's folder unguessable for others
        String name = "session-" + ZonedDateTime.now(ZoneOffset.UTC).format(NAME) + "-" + side
                + (player.matches("[A-Za-z0-9_]{1,16}") ? "-" + player : "")
                + String.format(Locale.ROOT, "-%08x", ThreadLocalRandom.current().nextInt());
        Path dir = Files.createDirectories(base.resolve(name));
        Session s = new Session(gameDir, dir, modJar);
        FileChannel lock = FileChannel.open(base.resolve(Companion.GAME_LOCK), StandardOpenOption.CREATE,
                StandardOpenOption.WRITE);
        s.gameLock = lock.tryLock();
        s.writeInfo(side);
        try {
            s.recording = Jfr.start(dir.resolve("jfr"), settings.jfrMaxMb() << 20);
        } catch (Throwable t) {
            s.fail("jfr", t);
        }
        try {
            // no rotation: it renames the file under the companion, and an hour writes only some MB
            Jfr.dcmd("vmLog", "output=" + Jfr.quoted(dir.resolve("gc.log")), "output_options=filecount=0", "what=gc*=info,safepoint=info",
                    "decorators=timemillis,level,tags");
        } catch (Throwable t) {
            s.fail("gc-log", t);
        }
        s.note("start " + side);
        Thread.ofPlatform().daemon().priority(Thread.MIN_PRIORITY).name("osdiag-writer").start(s::writeLoop);
        Runtime.getRuntime().addShutdownHook(new Thread(s::onExit, "osdiag-exit"));
        OsDiag.LOG.info("Recording to {}", dir);
        return s;
    }

    private void writeInfo(String side) throws IOException {
        StringBuilder b = new StringBuilder(String.format(Locale.ROOT, """
                start_utc_ms=%d
                pid=%d
                side=%s
                java=%s %s
                os=%s %s %s
                max_heap_mb=%d
                """, System.currentTimeMillis(), ProcessHandle.current().pid(), side, System.getProperty("java.vendor"),
                System.getProperty("java.runtime.version"), System.getProperty("os.name"), System.getProperty("os.version"),
                System.getProperty("os.arch"), Runtime.getRuntime().maxMemory() >> 20));
        // memory and GC flags only: other arguments can carry paths and -D values
        b.append("jvm_flags=").append(Clean.line(String.join(" ", ManagementFactory.getRuntimeMXBean()
                .getInputArguments().stream().filter(a -> a.startsWith("-X")).toList()))).append('\n');
        b.append("\n[mods]\n");
        for (var mod : ModList.get().getMods()) {
            b.append(mod.getModId()).append(' ').append(mod.getVersion()).append('\n');
        }
        Files.writeString(dir.resolve("info.txt"), b.toString(), StandardCharsets.UTF_8);
    }

    /** Everything the probes wrote reaches the disk within a second, never on a game thread. */
    private void writeLoop() {
        HeapWatch heap = new HeapWatch(dir);
        while (true) {
            try {
                writers.values().forEach(LineWriter::flush);
                pulse.write(dir);
                if (System.getenv("CI") == null && (companion == null || !companion.isAlive()) && companionStarts++ < 3) {
                    companion = startCompanion();
                }
                Hangs.answerIfAsked(dir);
                heap.check(System.currentTimeMillis()).ifPresent(this::note);
            } catch (Throwable t) {
                fail("companion, stacks, heap histogram or writing", t);
            }
            Companion.sleep(1000);
        }
    }

    private void onExit() {
        note("exit");
        writers.values().forEach(LineWriter::flush);
        try {
            Files.createFile(dir.resolve(Companion.EXITED));
        } catch (IOException ignored) {
            // the companion then calls it a crash
        }
    }

    /** A JVM with only this jar on its class path and the settings read by itself, so the key is in no command line. */
    private Process startCompanion() throws IOException {
        String java = ProcessHandle.current().info().command().orElse("java");
        // its own copy: a companion must not hold the jar in mods/ open (Windows would block its update)
        Path jar = dir.resolve(".companion.jar");
        if (!Files.isDirectory(modJar) && !Files.exists(jar)) {
            Files.copy(modJar, jar);
        }
        ProcessBuilder pb = new ProcessBuilder(java, "-Xmx96m", "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1", "-cp",
                (Files.isDirectory(modJar) ? modJar : jar).toAbsolutePath() + libraries(), Companion.class.getName(),
                gameDir.toAbsolutePath().toString(), dir.getFileName().toString());
        File log = gameDir.resolve(Companion.BASE).resolve("upload.log").toFile();
        if (log.length() > 1 << 20) {
            Files.deleteIfExists(log.toPath());
        }
        pb.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.appendTo(log));
        // the game's agents and JVM flags are not the companion's
        pb.environment().keySet().removeAll(Set.of("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS"));
        Process p = pb.start();
        p.getOutputStream().close();
        return p;
    }

    /** A class of each library the companion takes from the game, and its jar's name: JNA for Nvml, OSHI with what it needs for Machine. */
    private static final Map<String, String> LIBRARIES = Map.of("com.sun.jna.Native", "jna-\\d.*",
            "com.sun.jna.platform.win32.Kernel32", "jna-platform-\\d.*", "oshi.SystemInfo", "oshi-core-\\d.*",
            "org.slf4j.LoggerFactory", "slf4j-api-\\d.*");

    /** Their jars as the end of a class path, ":<jar>:<jar>"; one that is not found is left out. */
    private static String libraries() {
        StringBuilder out = new StringBuilder();
        LIBRARIES.forEach((type, name) -> {
            // a dedicated server's launcher names them in a property of its own
            List<String> places = new ArrayList<>(List.of((System.getProperty("java.class.path", "") + File.pathSeparator
                    + System.getProperty("legacyClassPath", "")).split(File.pathSeparator)));
            try {
                Class<?> c = Class.forName(type, false, Session.class.getClassLoader());
                places.addFirst(Path.of(c.getProtectionDomain().getCodeSource().getLocation().toURI()).toString());
            } catch (ReflectiveOperationException | URISyntaxException | RuntimeException | LinkageError e) {
                // the class path tells it as well
            }
            places.stream().filter(p -> p.endsWith(".jar") && Files.isRegularFile(Path.of(p))
                    && Path.of(p).getFileName().toString().matches(name)).findFirst().ifPresent(p -> out.append(File.pathSeparator).append(Path.of(p).toAbsolutePath()));
        });
        return out.toString();
    }

    Path dir() {
        return dir;
    }

    LineWriter writer(String name) {
        return writers.computeIfAbsent(name, n -> new LineWriter(dir.resolve(n)));
    }

    /** A mark in session.log. */
    void note(String line) {
        writer("session.log").line(System.currentTimeMillis() + " " + line);
    }

    /** Says once that a part fails; the rest keeps recording. */
    void fail(String part, Throwable t) {
        if (failed.add(part)) {
            note(Clean.line(part + " failed: " + t).replaceAll("\\s+", " "));
            OsDiag.LOG.warn("{} failed: {}", part, t.toString());
        }
    }

    /** Lines gather in memory; the writer thread puts them on the disk. */
    static final class LineWriter {
        private final Path file;
        private StringBuilder lines = new StringBuilder();

        LineWriter(Path file) {
            this.file = file;
        }

        synchronized void line(String s) {
            if (lines.length() < 1 << 22) { // a disk that takes nothing must not fill the memory
                lines.append(s).append('\n');
            }
        }

        private void flush() {
            StringBuilder out;
            boolean there = Files.exists(file);
            synchronized (this) { // exchanged, not copied: a game thread never waits here for this one
                if (lines.isEmpty() && there) {
                    return;
                }
                out = lines;
                lines = new StringBuilder();
            }
            try {
                Files.writeString(file, out, StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                        StandardOpenOption.APPEND);
            } catch (IOException e) {
                // a full disk: these lines are lost, the next ones are tried again
            }
        }
    }
}
