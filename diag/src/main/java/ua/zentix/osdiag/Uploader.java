package ua.zentix.osdiag;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Runs in its own small JVM with only this jar on the class path (no Minecraft classes): waits for the game process
 * to end, adds the run's logs and crash files to each closed session folder, zips it and uploads it. A run leaves at
 * most a few folders behind; older uploaded ones are deleted (only this mod's own osdiag/ folders).
 */
public final class Uploader {
    static final String BASE = "osdiag";
    static final String EXITED = "exited";
    private static final String CLOSED = "closed";
    private static final String UPLOADED = "uploaded";
    private static final long WAIT_FOR_GAME_S = 300;

    private Uploader() {
    }

    public static void main(String[] args) throws Exception {
        Path gameDir = Path.of(args[0]);
        String url = args[1];
        String key = args[2];
        long bytesPerSecond = Long.parseLong(args[3]);
        int keep = Integer.parseInt(args[4]);
        long gamePid = Long.parseLong(args[5]);
        String endedSession = args[6];
        Path base = gameDir.resolve(BASE);
        try (FileChannel ch = FileChannel.open(base.resolve("upload.lock"), StandardOpenOption.CREATE,
                StandardOpenOption.WRITE); FileLock lock = ch.tryLock()) {
            if (lock == null) {
                log("another upload is running");
                return;
            }
            if (gamePid != 0) {
                Optional<ProcessHandle> game = ProcessHandle.of(gamePid);
                if (game.isPresent()) {
                    game.get().onExit().get(WAIT_FOR_GAME_S, TimeUnit.SECONDS);
                }
                Path dir = base.resolve(endedSession);
                if (!Files.exists(dir.resolve(CLOSED))) {
                    closeSession(gameDir, dir, true);
                }
            }
            for (Path dir : sessions(base)) {
                if (Files.exists(dir.resolve(CLOSED)) && !Files.exists(dir.resolve(UPLOADED))) {
                    upload(dir, url, key, bytesPerSecond);
                }
            }
            prune(base, keep);
        } catch (Throwable t) {
            log("failed: " + t);
        }
    }

    /** Called at game start: every earlier unclosed session ended without a clean exit, so it closes now. */
    static List<Path> closeUnfinished(Path gameDir) throws IOException {
        List<Path> closed = new ArrayList<>();
        for (Path dir : sessions(gameDir.resolve(BASE))) {
            if (!Files.exists(dir.resolve(CLOSED))) {
                closeSession(gameDir, dir, false);
                closed.add(dir);
            }
        }
        return closed;
    }

    static boolean hasUnsent(Path gameDir) throws IOException {
        for (Path dir : sessions(gameDir.resolve(BASE))) {
            if (Files.exists(dir.resolve(CLOSED)) && !Files.exists(dir.resolve(UPLOADED))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Adds what the game wrote outside the folder during this run: its logs (the live files after a clean exit, the
     * rotated archives otherwise), crash reports and JVM crash logs, and the settings that shape the picture.
     */
    private static void closeSession(Path gameDir, Path dir, boolean gameJustEnded) throws IOException {
        long start = startMillis(dir);
        Path logs = gameDir.resolve("logs");
        Path into = dir.resolve("files");
        Files.createDirectories(into);
        if (gameJustEnded) {
            copy(logs.resolve("latest.log"), into);
            copy(logs.resolve("debug.log"), into);
        } else {
            // the next run already rotated them: the newest archives written after this run started
            newest(logs, "glob:*.log.gz", start, n -> !n.startsWith("debug")).ifPresent(p -> copyQuiet(p, into));
            newest(logs, "glob:debug-*.log.gz", start, n -> true).ifPresent(p -> copyQuiet(p, into));
        }
        copyNewer(gameDir.resolve("crash-reports"), "glob:*.txt", start, into);
        copyNewer(gameDir, "glob:hs_err_pid*.log", start, into);
        copy(gameDir.resolve("options.txt"), into);
        copy(gameDir.resolve("config").resolve("iris.properties"), into);
        copyNewer(gameDir.resolve("config"), "glob:incoming-*.toml", 0, into);
        copyNewer(gameDir, "glob:server.properties", 0, into);
        Files.writeString(dir.resolve(CLOSED), Instant.now().toString(), StandardCharsets.UTF_8);
    }

    private static void upload(Path dir, String url, String key, long bytesPerSecond) throws IOException {
        String player = Files.exists(dir.resolve("player"))
                ? Files.readString(dir.resolve("player"), StandardCharsets.UTF_8).trim() : "";
        String name = (player.isEmpty() ? "" : player + "-") + dir.getFileName() + ".zip";
        name = name.replaceAll("[^A-Za-z0-9._-]", "_");
        Path zip = dir.resolveSibling(dir.getFileName() + ".zip");
        if (!Files.exists(zip)) {
            Path part = dir.resolveSibling(dir.getFileName() + ".zip.part");
            zip(dir, part);
            Files.move(part, zip, StandardCopyOption.REPLACE_EXISTING);
        }
        long size = Files.size(zip);
        for (int attempt = 1; attempt <= 5; attempt++) {
            int code;
            try {
                code = put(zip, size, url + "/upload/" + name, key, bytesPerSecond);
            } catch (IOException e) {
                log(name + " attempt " + attempt + ": " + e);
                code = -1;
            }
            if (code / 100 == 2) {
                Files.writeString(dir.resolve(UPLOADED), Instant.now().toString(), StandardCharsets.UTF_8);
                Files.delete(zip);
                log(name + " uploaded, " + (size >> 20) + " MB");
                return;
            }
            if (code == 400 || code == 403 || code == 413) {
                log(name + " refused: HTTP " + code);
                return;
            }
            log(name + " attempt " + attempt + ": HTTP " + code);
            sleep(30_000L * attempt);
        }
    }

    private static int put(Path zip, long size, String url, String key, long bytesPerSecond) throws IOException {
        HttpURLConnection c = (HttpURLConnection) URI.create(url).toURL().openConnection();
        c.setRequestMethod("PUT");
        c.setDoOutput(true);
        c.setFixedLengthStreamingMode(size);
        c.setConnectTimeout(20_000);
        c.setReadTimeout(120_000);
        c.setRequestProperty("X-Diag-Key", key);
        c.setRequestProperty("Content-Type", "application/zip");
        long t0 = System.nanoTime();
        long sent = 0;
        byte[] buf = new byte[64 * 1024];
        try (InputStream in = Files.newInputStream(zip); OutputStream out = c.getOutputStream()) {
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                sent += n;
                // paced so a running game (the next session) keeps its connection
                long due = (long) (sent * 1e9 / bytesPerSecond);
                long ahead = due - (System.nanoTime() - t0);
                if (ahead > 1_000_000) {
                    sleep(ahead / 1_000_000);
                }
            }
        }
        int code = c.getResponseCode();
        c.disconnect();
        return code;
    }

    private static void zip(Path dir, Path target) throws IOException {
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(target))) {
            zos.setLevel(Deflater.DEFAULT_COMPRESSION);
            Files.walkFileTree(dir, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    zos.putNextEntry(new ZipEntry(dir.relativize(file).toString().replace('\\', '/')));
                    Files.copy(file, zos);
                    zos.closeEntry();
                    return FileVisitResult.CONTINUE;
                }
            });
        }
    }

    /** Keeps the newest {@code keep} uploaded sessions; never deletes one that is not uploaded yet. */
    private static void prune(Path base, int keep) throws IOException {
        List<Path> uploaded = new ArrayList<>();
        for (Path dir : sessions(base)) {
            if (Files.exists(dir.resolve(UPLOADED))) {
                uploaded.add(dir);
            }
        }
        for (int i = 0; i < uploaded.size() - keep; i++) {
            deleteTree(uploaded.get(i));
        }
    }

    private static List<Path> sessions(Path base) throws IOException {
        List<Path> out = new ArrayList<>();
        if (!Files.isDirectory(base)) {
            return out;
        }
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(base, "session-*")) {
            for (Path p : ds) {
                if (Files.isDirectory(p)) {
                    out.add(p);
                }
            }
        }
        out.sort(Comparator.comparing(p -> p.getFileName().toString()));
        return out;
    }

    private static long startMillis(Path dir) {
        try {
            for (String line : Files.readAllLines(dir.resolve("info.txt"), StandardCharsets.UTF_8)) {
                if (line.startsWith("start_utc_ms=")) {
                    return Long.parseLong(line.substring("start_utc_ms=".length()).trim());
                }
            }
        } catch (IOException | NumberFormatException ignored) {
            // no info: take every file the patterns match
        }
        return 0;
    }

    private static Optional<Path> newest(Path dir, String glob, long after,
                                         java.util.function.Predicate<String> nameOk) throws IOException {
        Path best = null;
        long bestTime = Long.MIN_VALUE;
        for (Path p : list(dir, glob)) {
            long t = Files.getLastModifiedTime(p).toMillis();
            if (t >= after && t > bestTime && nameOk.test(p.getFileName().toString())) {
                best = p;
                bestTime = t;
            }
        }
        return Optional.ofNullable(best);
    }

    private static void copyNewer(Path dir, String glob, long after, Path into) throws IOException {
        for (Path p : list(dir, glob)) {
            if (Files.getLastModifiedTime(p).toMillis() >= after) {
                copyQuiet(p, into);
            }
        }
    }

    private static List<Path> list(Path dir, String glob) throws IOException {
        List<Path> out = new ArrayList<>();
        if (!Files.isDirectory(dir)) {
            return out;
        }
        var matcher = dir.getFileSystem().getPathMatcher(glob);
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir)) {
            for (Path p : ds) {
                if (Files.isRegularFile(p) && matcher.matches(p.getFileName())) {
                    out.add(p);
                }
            }
        }
        return out;
    }

    private static void copy(Path file, Path into) {
        if (Files.isRegularFile(file)) {
            copyQuiet(file, into);
        }
    }

    private static void copyQuiet(Path file, Path into) {
        try {
            Files.copy(file, into.resolve(file.getFileName()), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            log("can't copy " + file + ": " + e);
        }
    }

    private static void deleteTree(Path dir) throws IOException {
        Files.walkFileTree(dir, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path d, IOException e) throws IOException {
                Files.delete(d);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void log(String s) {
        System.out.println(Instant.now() + " " + s);
    }
}
