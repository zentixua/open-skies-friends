package ua.zentix.osdiag;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The disk bound holds however runs end: crashed rings join their session, old unsent sessions are given up. */
class HousekeepTest {
    private static final long DEAD_PID = 999_999_999L;

    @TempDir
    Path base;

    private Path session(String name, long pid, boolean withRecording) throws IOException {
        Path d = Files.createDirectories(base.resolve(name));
        Files.writeString(d.resolve("info.txt"), "start_utc_ms=0\npid=" + pid + "\n", StandardCharsets.UTF_8);
        Files.write(d.resolve("recording.jfr"), withRecording ? new byte[1024] : new byte[0]);
        Files.writeString(d.resolve("closed"), "x", StandardCharsets.UTF_8);
        return d;
    }

    @Test
    void crashedRingJoinsItsSession() throws IOException {
        Path crashed = session("session-20261129-100000-client", DEAD_PID, false);
        Path repo = Files.createDirectories(base.resolve("jfr-repository").resolve("2026_11_29_10_00_00_" + DEAD_PID));
        Files.write(repo.resolve("chunk.jfr"), new byte[2048]);
        Path stray = Files.createDirectories(base.resolve("jfr-repository").resolve("2026_11_28_10_00_00_999999998"));
        Files.write(stray.resolve("chunk.jfr"), new byte[2048]);

        Uploader.housekeep(base);

        assertTrue(Files.exists(crashed.resolve("jfr-chunks").resolve("chunk.jfr")), "the crash's ring is uploaded with it");
        assertFalse(Files.exists(stray), "a ring nobody claims is deleted");
    }

    @Test
    void onlyNewestUnsentSessionsKeepLargeFiles() throws IOException {
        Path a = session("session-20261121-000000-client", 1, true);
        Path b = session("session-20261122-000000-client", 1, true);
        Path c = session("session-20261123-000000-client", 1, true);
        Path d = session("session-20261124-000000-client", 1, true);

        Uploader.housekeep(base);

        assertTrue(Files.exists(a.resolve("given_up")));
        assertTrue(Files.exists(b.resolve("given_up")));
        assertFalse(Files.exists(a.resolve("recording.jfr")));
        assertFalse(Files.exists(c.resolve("given_up")));
        assertTrue(Files.exists(d.resolve("recording.jfr")));
        assertEquals(1024, Files.size(c.resolve("recording.jfr")));
    }
}
