package ua.zentix.osdiag;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Promise of README.md: a game thread that stands is seen from outside, and stacks/ names what it waits for, three times at most. */
class HangsTest {
    @TempDir
    Path dir;
    private final Pulse game = new Pulse();
    private Hangs hangs;
    private int asked;

    @BeforeEach
    void start() throws IOException {
        hangs = new Hangs(dir, ProcessHandle.current().pid());
        seconds(1);
    }

    /** The game's writer thread and the companion, a second each; the answers stay out. */
    private void seconds(int n) throws IOException {
        for (int i = 0; i < n; i++) {
            game.write(dir);
            hangs.look(1000);
            asked += Files.deleteIfExists(dir.resolve(".ask")) ? 1 : 0;
        }
    }

    private List<Path> stacks() throws IOException {
        return Gather.list(dir.resolve("stacks"));
    }

    @Test
    void askedThreeTimesForOneHang() throws Exception {
        game.beat(Pulse.TICK);
        seconds(10);
        assertEquals(0, asked);
        seconds(1);
        assertEquals(1, asked);
        Hangs.answer(dir);
        seconds(1);
        assertTrue(stacks().getFirst().toString().endsWith("-tick.txt"));
        assertTrue(Files.readString(stacks().getFirst()).contains("HangsTest.askedThreeTimesForOneHang"));
        for (int more = 2; more <= 5; more++) {
            seconds(60);
            Files.writeString(dir.resolve(".stacks"), "an answer");
            assertEquals(Math.min(more, 3), asked);
        }
        game.beat(Pulse.TICK);
        seconds(1);
        assertTrue(Files.readString(dir.resolve("session.log")).contains("hang over: the tick stood for 25"));
    }

    @Test
    void aStopHasTwentySecondsAndWhatRestsIsNotWatched() throws IOException {
        game.beat(Pulse.STOP);
        game.beat(Pulse.TICK);
        game.rest(Pulse.TICK);
        seconds(20);
        assertEquals(0, asked);
        seconds(1);
        assertEquals(1, asked);
    }

    @Test
    void aComputerThatSleptDoesNotHang() throws IOException {
        game.beat(Pulse.FRAME);
        seconds(3);
        hangs.look(8 * 3_600_000L);
        game.beat(Pulse.FRAME);
        seconds(3);
        assertEquals(0, asked);
    }

    @Test
    void jcmdWhenTheGameDoesNotAnswer() throws IOException {
        game.beat(Pulse.FRAME);
        seconds(22);
        assertTrue(Files.readString(stacks().getFirst()).contains("HangsTest.jcmdWhenTheGameDoesNotAnswer"));
    }

    @Test
    void aGameThatStandsWholeIsNamedSo() throws IOException {
        game.beat(Pulse.TICK);
        seconds(1);
        for (int i = 0; i < 25; i++) {
            hangs.look(1000);
        }
        assertEquals(1, stacks().size());
        assertTrue(stacks().getFirst().toString().endsWith("-game.txt"));
    }

    @Test
    void twoAtOnceShareAnAnswerThatIsGivenOnce() throws Exception {
        game.beat(Pulse.TICK);
        game.beat(Pulse.FRAME);
        for (int i = 0; i < 13; i++) {
            game.write(dir);
            hangs.look(1000);
            Hangs.answerIfAsked(dir);
        }
        assertEquals(1, stacks().size());
        assertTrue(stacks().getFirst().toString().endsWith("-frame+tick.txt"));
    }

    @Test
    void whoHoldsTheLockIsNamed() throws Exception {
        var lock = new java.util.concurrent.locks.ReentrantLock();
        lock.lock();
        Thread waiting = Thread.ofPlatform().daemon().name("waiting-one").start(lock::lock);
        while (waiting.getState() != Thread.State.WAITING) {
            Thread.sleep(10);
        }
        Hangs.answer(dir);
        lock.unlock();
        assertTrue(Files.readString(dir.resolve(".stacks")).contains("held by \"" + Thread.currentThread().getName() + "\""));
    }
}
