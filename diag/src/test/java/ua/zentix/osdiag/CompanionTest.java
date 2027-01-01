package ua.zentix.osdiag;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/** Promise of README.md: without a receiver's address the companion ends with the game. */
@EnabledOnOs(OS.LINUX)
class CompanionTest {
    @TempDir
    Path game;

    @Test
    void withoutAnAddressItEndsWithTheGame() throws Exception {
        Files.writeString(Files.createDirectories(game.resolve("config")).resolve("osdiag.properties"), "enabled=true\nupload_url=\n");
        Path dir = Files.createDirectories(game.resolve("osdiag/session-1-server"));
        Process process = new ProcessBuilder("sleep", "2").start();
        Files.writeString(dir.resolve("info.txt"), "start_utc_ms=" + System.currentTimeMillis() + "\npid=" + process.pid() + "\n");
        assertTimeoutPreemptively(Duration.ofSeconds(20), () -> Companion.main(new String[]{game.toString(), dir.getFileName().toString()}));
        assertFalse(process.isAlive());
        assertTrue(Files.exists(dir.resolve("end.txt")), "the session is closed all the same");
        assertTrue(Files.readString(dir.resolve("session.log")).contains("no upload_url: nothing is sent"));
        assertFalse(Files.exists(dir.resolve(Delivery.SENT)));
    }
}
