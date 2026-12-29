package ua.zentix.osdiag;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Promise of README.md: the dearest part of a second is named, and a part that costs over 2 ms again and again is left out. */
class OwnTest {
    private static final long S = 1_000_000_000L;
    private final List<String> notes = new ArrayList<>();
    private final Own own = new Own(notes::add);

    private void frame(long at, long pictures) {
        own.on("pictures", at);
        own.add("pictures", pictures, 100_000);
        own.add("lines", 300_000, 300_000);
        own.endFrame(at);
    }

    @Test
    void theDearestPartStandsFirst() {
        frame(S, 1_500_000);
        frame(2 * S, 50_000);
        assertEquals("pictures=1.5/0.1 lines=0.3/0.3", own.parts());
        assertEquals(1.8, own.maxMs(), 1e-9);
        own.endSecond();
        assertEquals("", own.parts());
    }

    @Test
    void threeDearFramesWithinAMinuteLeaveAPartOut() {
        frame(S, 3_000_000);
        frame(40 * S, 3_000_000);
        frame(70 * S, 3_000_000); // the first is over a minute ago
        assertTrue(own.on("pictures", 71 * S));
        frame(72 * S, 3_000_000);
        assertFalse(own.on("pictures", 73 * S));
        assertTrue(own.on("pictures", 133 * S));
        for (int i = 0; i < 3; i++) {
            frame(134 * S, 3_000_000);
        }
        assertFalse(own.on("pictures", 134 * S + 239 * S));
        assertTrue(own.on("pictures", 134 * S + 241 * S));
        assertEquals(2, notes.size());
    }

    @Test
    void aPartNobodyCanLeaveOutStays() {
        for (int i = 0; i < 9; i++) {
            own.add("lines", 9_000_000, 0);
            own.endFrame(S);
        }
        assertTrue(notes.isEmpty());
    }
}
