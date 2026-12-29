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
    private Pulse game;
    private Hangs hangs;

    @BeforeEach
    void start() throws IOException {
        game = Pulse.shared(dir);
        hangs = new Hangs(dir, ProcessHandle.current().pid());
        hangs.look(1000);
    }

    private void seconds(int n) throws IOException {
        for (int i = 0; i < n; i++) {
            hangs.look(1000);
        }
    }

    private List<Path> stacks() throws IOException {
        return Gather.list(dir.resolve("stacks"));
    }

    @Test
    void askedThreeTimesForOneHang() throws Exception {
        game.beat(Pulse.TICK);
        seconds(10);
        assertEquals(0, game.get(Pulse.ASKED));
        seconds(1);
        assertEquals(1, game.get(Pulse.ASKED));
        Hangs.answer(dir);
        seconds(1);
        assertTrue(stacks().getFirst().toString().endsWith("-tick.txt"));
        assertTrue(Files.readString(stacks().getFirst()).contains("HangsTest.askedThreeTimesForOneHang"));
        for (int more = 2; more <= 5; more++) {
            seconds(60);
            Files.writeString(dir.resolve(".stacks"), "an answer");
            assertEquals(Math.min(more, 3), game.get(Pulse.ASKED));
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
        assertEquals(0, game.get(Pulse.ASKED));
        seconds(1);
        assertEquals(1, game.get(Pulse.ASKED));
    }

    @Test
    void aComputerThatSleptDoesNotHang() throws IOException {
        game.beat(Pulse.FRAME);
        seconds(3);
        hangs.look(8 * 3_600_000L);
        game.beat(Pulse.FRAME);
        seconds(3);
        assertEquals(0, game.get(Pulse.ASKED));
    }

    @Test
    void jcmdWhenTheGameDoesNotAnswer() throws IOException {
        game.beat(Pulse.FRAME);
        seconds(22);
        assertTrue(Files.readString(stacks().getFirst()).contains("HangsTest.jcmdWhenTheGameDoesNotAnswer"));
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
