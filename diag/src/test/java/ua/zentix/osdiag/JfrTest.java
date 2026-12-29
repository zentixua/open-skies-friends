package ua.zentix.osdiag;

import jdk.jfr.Event;
import jdk.jfr.Name;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordingFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The recording takes up other mods' events unasked, and its files survive the masking of the home folder's name. */
class JfrTest {
    @Name("test.Strike")
    static class Strike extends Event {
        int blocks;
        String path;
    }

    @TempDir
    Path dir;

    @Test
    void customEventAndMaskedHome() throws Exception {
        String home = "C:\\Users\\Артём Zed";
        var recording = Jfr.start(dir.resolve("jfr"), 64 << 20);
        Strike strike = new Strike();
        strike.blocks = 7;
        strike.path = home + "\\game";
        strike.commit();
        assertFalse(Jfr.complete(chunk()), "still being written");
        recording.stop();
        Path chunk = chunk();
        assertTrue(Jfr.complete(chunk));
        byte[] data = Files.readAllBytes(chunk);
        new Clean.Binary(home).mask(data);
        Files.write(chunk, data);
        List<RecordedEvent> strikes = new ArrayList<>();
        for (RecordedEvent e : RecordingFile.readAllEvents(chunk)) {
            if (e.getEventType().getName().equals("test.Strike")) {
                strikes.add(e);
            }
            assertFalse(e.getEventType().getName().startsWith("jdk.Socket"), "addresses");
            assertFalse(e.getEventType().getName().equals("jdk.ProcessStart"), "links a player opened");
        }
        assertEquals(1, strikes.size());
        assertEquals(7, strikes.getFirst().getInt("blocks"));
        assertEquals("C:\\Users\\жжжжжxxxx\\game", strikes.getFirst().getString("path"));
    }

    private Path chunk() throws IOException {
        try (Stream<Path> s = Files.walk(dir.resolve("jfr"))) {
            return s.filter(p -> p.toString().endsWith(".jfr")).findFirst().orElseThrow();
        }
    }

    @Test
    void numbersInCsv() {
        assertEquals("5,1.5,-2,,a;b", Stats.csv(5L, 1.499999, -2.0f, null, "a,b"));
        assertTrue(Stats.pct(new double[]{1, 2, 3, 4}, 0.5) == 2);
    }
}
