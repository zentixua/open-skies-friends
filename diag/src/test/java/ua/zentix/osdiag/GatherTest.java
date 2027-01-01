package ua.zentix.osdiag;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.*;

import static org.junit.jupiter.api.Assertions.*;

/** Promise of README.md: what a companion killed with its game did not take is taken by the next run's one. */
class GatherTest {
    @TempDir
    Path game;

    @Test
    void theLogsLastLinesAfterTheNextGamePackedItAway() throws IOException {
        Path log = Files.createDirectories(game.resolve("logs")).resolve("latest.log");
        Path dir = Files.createDirectories(game.resolve("osdiag").resolve("session-1-client"));
        Files.writeString(dir.resolve("info.txt"), "start_utc_ms=1\npid=1\n");
        Files.writeString(log, "[12:00:00] [main/INFO]: one\n[12:00:01] [main/INFO]: hal");
        new Gather(game, dir, true, null).tick(); // and killed
        Files.writeString(log, "f\n[12:00:02] [main/INFO]: <Alex> chat\nmore of it\n[12:00:03] [main/INFO]: last\n", StandardOpenOption.APPEND);
        Files.delete(log);
        Files.writeString(log, "[13:00:00] [main/INFO]: the next game\n");

        Gather.closeLate(game, dir);
        String copy = Files.readString(dir.resolve("logs/latest.log"));
        assertTrue(copy.matches("(?s)\\d+ \\[main/INFO]: one\n\\d+ \\[main/INFO]: half\n\\d+ \\[main/INFO]: last\n"), copy);
        assertFalse(Files.exists(dir.resolve(".latest.log")));
        assertTrue(Files.exists(dir.resolve(Delivery.CLOSED)));
    }
}
