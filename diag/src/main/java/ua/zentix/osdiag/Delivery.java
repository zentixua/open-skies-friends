package ua.zentix.osdiag;

import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.LongSupplier;
import java.util.stream.Stream;
import java.util.zip.GZIPOutputStream;

/**
 * Sends one session's folder to the receiver, a piece at a time, each file from the offset the receiver holds. The
 * receiver's sizes are the only memory of what was sent, so a cut connection, a killed companion or a computer that
 * went down lose nothing. Files whose name starts with a dot stay here.
 */
final class Delivery {
    static final String CLOSED = ".closed";
    static final String SENT = ".sent";
    private static final long PASS_MS = 10_000;
    /** In place of a size: the receiver will not take this file. */
    private static final long REFUSED = Long.MAX_VALUE;
    /** JFR stops here, below the receiver's limit for a session: a server up for days still delivers its text. */
    private static final long JFR_MAX = 8L << 30;
    private static final Clean.Binary HOME = new Clean.Binary(System.getProperty("user.home", ""));

    final Path dir;
    private final Http http;
    private final String name;
    private Map<String, Long> have;
    /** Files still to go in this pass, when the next one starts, and whether this one found nothing left of all. */
    private List<Path> pass = List.of();
    private long nextPass;
    private boolean last;

    Delivery(Path dir, Http http) {
        this.dir = dir;
        this.http = http;
        this.name = dir.getFileName().toString();
    }

    boolean sent() {
        return Files.exists(dir.resolve(SENT));
    }

    /**
     * Sends the next piece; false when there is nothing to send now. A closed session whose files all arrived is
     * finished at the receiver and marked sent. Throws when the receiver can't be reached or refuses for now.
     */
    boolean step() throws IOException {
        if (sent()) {
            return false;
        }
        try {
            if (have == null) {
                sync();
            }
            boolean closed = Files.exists(dir.resolve(CLOSED));
            long now = System.currentTimeMillis();
            if (now >= nextPass || closed && pass.isEmpty()) {
                nextPass = now + PASS_MS;
                pass = files();
                last = closed;
            }
            while (!pass.isEmpty()) {
                int sent = sendPiece(pass.getFirst(), closed);
                if (sent < http.piece()) {
                    pass.removeFirst(); // to its end; what it grew meanwhile goes with the next pass
                }
                if (sent > 0) {
                    last = false;
                    return true;
                }
            }
            if (!closed || !last) {
                return closed;
            }
            var r = http.send("POST", "/finish/" + name, new byte[0]);
            if (r.statusCode() != 404) { // 404: the session has nothing at the receiver, as every file was refused
                check(r);
            }
            markSent();
            return true;
        } catch (IOException e) {
            have = null; // the receiver may hold more than it could tell
            throw e;
        }
    }

    private void markSent() throws IOException {
        Files.writeString(dir.resolve(SENT), Long.toString(System.currentTimeMillis()));
    }

    private void sync() throws IOException {
        var r = http.send("GET", "/session/" + name, new byte[0]);
        check(r);
        Map<String, Long> sizes = new HashMap<>();
        for (String line : r.body().lines().toList()) {
            int space = line.indexOf(' ');
            sizes.put(line.substring(space + 1), Long.parseLong(line.substring(0, space)));
        }
        have = sizes;
    }

    /** Text first, then pictures, then JFR chunks. */
    private List<Path> files() throws IOException {
        List<Path> all = new ArrayList<>();
        try (Stream<Path> s = Files.walk(dir)) {
            s.filter(p -> !p.getFileName().toString().startsWith(".") && Files.isRegularFile(p)).forEach(all::add);
        } catch (UncheckedIOException e) {
            throw e.getCause(); // a file went away under the walk (the ring's oldest chunk): later once more
        }
        all.sort(Comparator.comparingInt((Path p) -> rank(p)).thenComparing(Comparator.naturalOrder()));
        long jfr = have.entrySet().stream().filter(e -> e.getKey().endsWith(".jfr")).mapToLong(Map.Entry::getValue)
                .filter(n -> n != REFUSED).sum();
        all.removeIf(p -> rank(p) == 2 && jfr > JFR_MAX);
        return all;
    }

    private static int rank(Path p) {
        String n = p.toString();
        return n.endsWith(".jfr") ? 2 : n.endsWith(".jpg") ? 1 : 0;
    }

    /** How many bytes went; a whole piece also when the same file is to be asked again. */
    private int sendPiece(Path file, boolean closed) throws IOException {
        String path = dir.relativize(file).toString().replace('\\', '/');
        long offset = have.getOrDefault(path, -1L);
        byte[] piece;
        try {
            long size = Files.size(file);
            if (size <= offset) {
                if (rank(file) == 1) {
                    Files.delete(file); // arrived whole; pictures are not kept here
                }
                return 0;
            }
            if (offset <= 0 && rank(file) == 2 && !closed && !Jfr.complete(file)) {
                return 0;
            }
            offset = Math.max(0, offset);
            piece = read(file, offset, (int) Math.min(http.piece(), size - offset));
        } catch (IOException e) {
            return 0; // gone (the ring's oldest chunk) or not readable now: it must not hold up the others
        }
        ByteArrayOutputStream zipped = new ByteArrayOutputStream(piece.length);
        try (GZIPOutputStream gz = new GZIPOutputStream(zipped)) {
            gz.write(piece);
        }
        var r = http.send("POST", "/session/" + name + "/" + path, zipped.toByteArray(), "X-Offset", Long.toString(offset),
                "Content-Encoding", "gzip");
        if (r.statusCode() == 400 || r.statusCode() == 413) {
            have.put(path, REFUSED);
            Companion.log(name + "/" + path + " refused: HTTP " + r.statusCode());
            return http.piece();
        }
        if (r.statusCode() == 409) { // an earlier piece arrived though its answer did not
            have.put(path, r.headers().firstValueAsLong("X-Size").orElseThrow(() -> new IOException("no X-Size")));
            return http.piece();
        }
        check(r);
        have.put(path, offset + piece.length);
        return piece.length;
    }

    /** A piece of a file; in a JFR file the home folder's name is masked, also where a piece's edge cuts it. */
    private static byte[] read(Path file, long offset, int length) throws IOException {
        int before = rank(file) == 2 ? (int) Math.min(offset, HOME.longest) : 0;
        int after = rank(file) == 2 ? HOME.longest : 0;
        ByteBuffer b = ByteBuffer.allocate(before + length + after);
        try (FileChannel ch = FileChannel.open(file)) {
            while (b.hasRemaining() && ch.read(b, offset - before + b.position()) > 0) {
                // until full or the file's end
            }
        }
        byte[] data = Arrays.copyOf(b.array(), b.position());
        if (rank(file) == 2) {
            HOME.mask(data);
        }
        return Arrays.copyOfRange(data, before, Math.min(data.length, before + length));
    }

    private void check(HttpResponse<?> r) throws IOException {
        if (r.statusCode() == 410) {
            markSent();
        }
        if (r.statusCode() / 100 != 2) {
            throw new IOException("HTTP " + r.statusCode());
        }
    }

    /** Requests to the receiver at the allowed rate. */
    record Http(String url, String key, LongSupplier bytesPerSecond) {
        private static final HttpClient CLIENT = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(20)).build();

        /** Beside a game a quarter of a second's share at a time, so no piece takes the line for a moment that is felt. */
        int piece() {
            return Math.clamp(bytesPerSecond.getAsLong() / 4, 32 << 10, 512 << 10);
        }

        HttpResponse<String> send(String method, String path, byte[] body, String... headers) throws IOException {
            var request = HttpRequest.newBuilder(URI.create(url + path)).timeout(Duration.ofSeconds(60))
                    .method(method, HttpRequest.BodyPublishers.ofByteArray(body)).header("X-Diag-Key", key);
            if (headers.length > 0) {
                request.headers(headers);
            }
            try {
                long t0 = System.nanoTime();
                // the request's own limit ends with the answer's head: a line that dies after it must not hold us for ever
                var response = CLIENT.sendAsync(request.build(), HttpResponse.BodyHandlers.ofString()).get(90, TimeUnit.SECONDS);
                Companion.sleep(Math.max(0, body.length * 1000L / bytesPerSecond.getAsLong()
                        - (System.nanoTime() - t0) / 1_000_000));
                return response;
            } catch (InterruptedException | ExecutionException | TimeoutException e) {
                throw e.getCause() instanceof IOException io ? io : new IOException(e);
            }
        }
    }
}
