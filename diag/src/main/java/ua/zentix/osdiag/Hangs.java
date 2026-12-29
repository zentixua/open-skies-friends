package ua.zentix.osdiag;

import java.io.File;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * A frame, a tick or a server's stop that does not end: the companion sees it stand and gets the stacks of all threads
 * into stacks/, up to three times. It asks the game first, whose writer thread answers as soon as the JVM lets it (also on a
 * Java without tools); if no answer comes, jcmd, which needs neither that thread nor room in the heap.
 */
final class Hangs {
    private static final long AGAIN_MS = 60_000;
    private static final int TIMES = 3;
    private static final long ANSWER_MS = 10_000;
    /** What one look can add: a computer that slept, and its game with it, does not hang. */
    private static final long LOOK_MAX_MS = 5000;
    private static final int FILES_MAX = 60;
    private static final String RAW = ".stacks";
    /** Lies in the session's folder while the game is asked. */
    private static final String ASK = ".ask";
    /** The writer thread goes round a little slower than this looks. */
    private static final long GAME_STANDS_MS = 3000;

    private static final class Watched {
        final int slot;
        final String what;
        final long limitMs;
        long seen;
        long stoodMs;
        int asked;

        Watched(int slot, String what, long limitMs) {
            this.slot = slot;
            this.what = what;
            this.limitMs = limitMs;
        }
    }

    private final Path dir;
    private final long pid;
    private final Watched game = new Watched(Pulse.GAME, "game", 10_000);
    private final List<Watched> all = List.of(game, new Watched(Pulse.FRAME, "frame", 10_000),
            new Watched(Pulse.TICK, "tick", 10_000), new Watched(Pulse.STOP, "stop", 20_000));
    private String reason = "";
    /** Since the game was asked; -1 when nothing is awaited. */
    private long waitedMs = -1;
    private int files;

    Hangs(Path dir, long pid) {
        this.dir = dir;
        this.pid = pid;
    }

    /** About once a second, with the time since the last look. */
    void look(long sinceMs) throws IOException {
        long ms = Math.min(sinceMs, LOOK_MAX_MS);
        take();
        if (waitedMs >= 0 && (waitedMs += ms) >= ANSWER_MS) {
            waitedMs = -1;
            jcmd();
        }
        long[] pulse = Pulse.read(dir);
        for (Watched w : all) {
            long now = pulse[w.slot];
            if (now != w.seen || now == 0) {
                if (w.asked > 0) {
                    Companion.mark(dir, "hang over: the " + w.what + " stood for " + w.stoodMs / 1000 + " s");
                }
                w.seen = now;
                w.stoodMs = 0;
                w.asked = 0;
                continue;
            }
            if (w != game && game.stoodMs > GAME_STANDS_MS) {
                continue;
            }
            w.stoodMs += ms;
            if (w.asked < TIMES && w.stoodMs >= w.limitMs + w.asked * AGAIN_MS && files < FILES_MAX) {
                w.asked++;
                files++;
                reason = waitedMs >= 0 ? reason + "+" + w.what : w.what; // one answer for both
                Companion.mark(dir, "hang: the " + w.what + " stands for " + w.stoodMs / 1000 + " s, stacks asked for");
                Files.writeString(dir.resolve(ASK), "");
                waitedMs = 0;
            }
        }
    }

    /** The game's answer, also one that comes late. */
    private void take() throws IOException {
        Path raw = dir.resolve(RAW);
        if (Files.exists(raw)) {
            long utc = Files.getLastModifiedTime(raw).toMillis();
            String stacks = read(raw);
            Files.delete(raw);
            waitedMs = -1;
            keep(stacks, utc);
        }
    }

    /** In whatever letters: a tool's message on Windows is not UTF-8. */
    private static String read(Path file) throws IOException {
        return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
    }

    private void keep(String stacks, long utc) throws IOException {
        Files.writeString(Files.createDirectories(dir.resolve("stacks")).resolve(utc + "-" + reason + ".txt"), Clean.text(stacks));
    }

    private void jcmd() throws IOException {
        Path tool = Path.of(System.getProperty("java.home"), "bin", File.separatorChar == '\\' ? "jcmd.exe" : "jcmd");
        if (!Files.exists(tool)) {
            Companion.mark(dir, "no stacks yet: the game does not answer, and its Java has no jcmd");
            return;
        }
        Path out = dir.resolve(".jcmd");
        Process p = new ProcessBuilder(tool.toString(), Long.toString(pid), "Thread.print").redirectErrorStream(true)
                .redirectOutput(out.toFile()).start();
        try {
            boolean ended = p.waitFor(30, TimeUnit.SECONDS);
            String said = read(out);
            if (ended && p.exitValue() == 0) {
                keep(said, System.currentTimeMillis());
            } else {
                Companion.mark(dir, "no stacks yet: the game does not answer, nor to jcmd: "
                        + said.substring(0, Math.min(200, said.length())));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            p.destroyForcibly();
        }
    }

    /** In the game's writer thread, each second. A request is answered once, also when that fails. */
    static void answerIfAsked(Path dir) throws Exception {
        if (Files.deleteIfExists(dir.resolve(ASK))) {
            answer(dir);
        }
    }

    /** In the game: every thread's stack as the JVM prints it, and who holds the locks that others wait for. */
    static void answer(Path dir) throws Exception {
        StringBuilder b = new StringBuilder(Jfr.dcmd("threadPrint"));
        var threads = ManagementFactory.getThreadMXBean();
        for (ThreadInfo t : threads.getThreadInfo(threads.getAllThreadIds())) {
            if (t != null && t.getLockOwnerName() != null) {
                b.append('"').append(t.getThreadName()).append("\" waits for ").append(t.getLockName()).append(", held by \"")
                        .append(t.getLockOwnerName()).append("\"\n");
            }
        }
        Path part = dir.resolve(RAW + ".part");
        Files.writeString(part, b);
        Files.move(part, dir.resolve(RAW), StandardCopyOption.REPLACE_EXISTING);
    }
}
