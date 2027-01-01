package ua.zentix.osdiag;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import oshi.hardware.PowerSource;
import ua.zentix.osdiag.Machine.Reading;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** Promise of README.md: machine.csv holds what the system gives, an empty cell for the rest, and no reading holds up the others. */
class MachineTest {
    @TempDir
    Path dir;

    private void supply(String name, String... files) throws IOException {
        Path p = Files.createDirectories(dir.resolve("class/power_supply").resolve(name));
        for (int i = 0; i < files.length; i += 2) {
            Files.writeString(p.resolve(files[i]), files[i + 1] + "\n");
        }
    }

    private void linux(String power, Double charge) throws IOException {
        assertArrayEquals(new Object[]{power, charge}, Machine.linuxPower(dir));
    }

    @Test
    void aLaptopOnLinux() throws IOException {
        linux(null, null); // nothing is given
        supply("BAT1", "type", "Battery", "status", "Not charging", "capacity", "80");
        linux(null, 80.0);
        supply("ACAD", "type", "Mains", "online", "1");
        linux("mains", 80.0);
        supply("ACAD", "online", "0");
        supply("BAT1", "status", "Discharging", "capacity", "79");
        linux("battery", 79.0);
        supply("ucsi-source-psy-1", "type", "USB", "online", "1"); // charged over USB-C
        linux("mains", 79.0);
    }

    @Test
    void aMouseIsNotTheComputersBattery() throws IOException {
        supply("hidpp_battery_0", "type", "Battery", "scope", "Device", "status", "Discharging", "capacity", "30");
        supply("ucsi-source-psy-1", "type", "USB", "online", "0");
        linux(null, null);
    }

    /** As OSHI fills it: without a battery the charge is 1 of 1 and every flag is false. */
    private static PowerSource source(boolean online, boolean charging, boolean discharging, int capacity, double part) {
        Map<String, Object> values = Map.of("isPowerOnLine", online, "isCharging", charging, "isDischarging", discharging,
                "getMaxCapacity", capacity, "getRemainingCapacityPercent", part);
        return (PowerSource) Proxy.newProxyInstance(MachineTest.class.getClassLoader(), new Class<?>[]{PowerSource.class},
                (p, method, args) -> Objects.requireNonNull(values.get(method.getName()), method.getName()));
    }

    @Test
    void oshisPowerSources() {
        assertArrayEquals(new Object[]{"battery", 54.0}, Machine.power(List.of(source(false, false, true, 60000, .54))));
        assertArrayEquals(new Object[]{"mains", 100.0}, Machine.power(List.of(source(true, false, false, 60000, 1))));
        // a laptop that takes more than its power supply gives
        assertArrayEquals(new Object[]{"mains", 90.0}, Machine.power(List.of(source(true, false, true, 60000, .9))));
        assertArrayEquals(new Object[]{null, null}, Machine.power(List.of(source(false, false, false, 1, 1))));
        assertArrayEquals(new Object[]{null, null}, Machine.power(List.of(source(false, false, false, 0, Double.NaN))));
        assertArrayEquals(new Object[]{null, null}, Machine.power(List.of()));
    }

    @Test
    void theClockOfTheCoresThatTellIt() {
        assertArrayEquals(new Object[]{1500L, 2000L, 4700L, null}, Machine.clock(new long[]{1_000_000_000, 2_000_000_000, 0, -1}, 4_700_000_000L));
        assertArrayEquals(new Object[]{null, null, null, null}, Machine.clock(new long[]{-1, -1}, 0L));
        assertArrayEquals(new Object[]{null, null, null, null}, Machine.clock(new long[0], -1L));
    }

    @Test
    void theClockOfWindowsIsWhatTheProcessorHad() {
        var clock = new Machine.WindowsClock();
        long nominal = 2_600_000_000L;
        assertArrayEquals(new Object[]{null, null, 2600L, 100.0}, clock.next(Map.of("0,0", new long[]{1000, 4294967290L, 100}), nominal));
        // held at 46 % by its firmware while Windows asks for all; the base went round; the second one is new, so not known yet
        assertArrayEquals(new Object[]{1196L, 1196L, 2600L, 100.0}, clock.next(Map.of("0,0", new long[]{1460, 4, 100},
                "0,1", new long[]{5, 5, 100}), nominal));
        // the first slept, the second had turbo
        assertArrayEquals(new Object[]{3900L, 3900L, 2600L, 90.0}, clock.next(Map.of("0,0", new long[]{1460, 4, 80},
                "0,1", new long[]{15005, 105, 100}), nominal));
        // Windows gives nothing, then an error's code
        assertArrayEquals(new Object[]{null, null, 2600L, null}, clock.next(Map.of(), nominal));
        clock.next(Map.of("0,0", new long[]{-1073738810, -1073738810, -1073738810}), nominal);
        assertArrayEquals(new Object[]{null, null, 2600L, 100.0}, clock.next(Map.of("0,0", new long[]{1460, 4, 100}), nominal));
    }

    @Test
    void aCheapReadingIsGivenUpOnlyWhenItStaysSlow() throws Exception {
        AtomicInteger asked = new AtomicInteger();
        Machine machine = new Machine(dir, List.of(new Reading("power", 2, false, () -> {
            asked.incrementAndGet();
            Thread.sleep(1550);
            return new Object[]{"mains", null};
        })));
        for (int i = 0; i < 70; i++) {
            machine.tick();
            Thread.sleep(i % 10 == 4 && i < 40 ? 1700 : 2);
        }
        assertEquals(4, asked.get());
        assertTrue(marks().matches("(?s).*power source: mains.*power took 15\\d\\d ms: left out\n"), marks());
    }

    @Test
    void theProcessorsTemperatureAndNotTheDisks() throws IOException {
        Path disk = Files.createDirectories(dir.resolve("class/hwmon/hwmon0"));
        Files.writeString(disk.resolve("name"), "nvme\n");
        Files.writeString(disk.resolve("temp1_input"), "41000\n");
        assertNull(Machine.linuxTemperature(dir));
        Path chip = Files.createDirectories(dir.resolve("class/hwmon/hwmon1"));
        Files.writeString(chip.resolve("name"), "k10temp\n");
        Files.writeString(chip.resolve("temp1_input"), "93500\n");
        assertEquals(93.5, Machine.linuxTemperature(dir));
        assertNull(Machine.given(0));
        assertNull(Machine.given(Double.NaN));
    }

    @Test
    void theHighestClockOnLinux() throws IOException {
        assertEquals(0, Machine.linuxMaxHz(dir));
        for (int i = 0; i < 2; i++) {
            Path p = Files.createDirectories(dir.resolve("devices/system/cpu/cpufreq/policy" + i));
            Files.writeString(p.resolve("cpuinfo_max_freq"), (3_900_000 + i * 800_000) + "\n");
        }
        assertEquals(4_700_000_000L, Machine.linuxMaxHz(dir));
    }

    @Test
    void theOthersLoadIsTheSystemsLessTheGames() {
        Machine.Load load = new Machine.Load();
        // user, nice, system, idle, iowait, irq, softirq, steal
        assertArrayEquals(new Object[]{null, null}, load.next(new long[]{0, 0, 0, 1, 0, 0, 0, 0}, 1000L, 0L));
        assertArrayEquals(new Object[]{50.0, 19.0}, load.next(new long[]{400, 0, 90, 451, 30, 0, 10, 20}, 1300L, 10L));
        assertArrayEquals(new Object[]{null, null}, load.next(new long[]{400, 0, 90, 451, 30, 0, 10, 20}, 1300L, 10L));
        assertArrayEquals(new Object[]{100.0, null}, load.next(new long[]{500, 0, 90, 451, 30, 0, 10, 20}, null, 10L)); // the game is gone
        assertArrayEquals(new Object[]{null, null}, load.next(new long[8], 1300L, 10L)); // not read: no base for the next one either
        assertArrayEquals(new Object[]{null, null}, load.next(new long[]{600, 0, 90, 451, 30, 0, 10, 20}, 1300L, 10L));
    }

    private List<String> rounds(int rounds, Reading... readings) throws Exception {
        Machine machine = new Machine(dir, List.of(readings));
        for (int i = 0; i < rounds * 10; i++) {
            machine.tick();
            Thread.sleep(20);
        }
        machine.close();
        return Files.readAllLines(dir.resolve("machine.csv"));
    }

    private String marks() throws IOException {
        return Files.readString(dir.resolve("session.log"));
    }

    @Test
    void aChangeOfThePowerSourceIsALineInTheLog() throws Exception {
        Iterator<String> power = Arrays.asList("mains", "mains", null, "battery").iterator();
        List<String> table = rounds(4, new Reading("power", 2, false, () -> new Object[]{power.next(), 54.5}));
        assertEquals(Machine.COLUMNS, table.getFirst());
        assertTrue(table.get(3).matches("\\d+,,54.5,power=[\\d.]+"), table.get(3));
        assertTrue(marks().matches("(?s)\\d+ power source: mains, charge 54.5 % \\(read at \\d+\\)\n"
                + "\\d+ power source: mains -> battery, charge 54.5 % \\(read at \\d+\\)\n"), marks());
    }

    @Test
    void aReadingThatStandsOrFailsOrGivesNothingIsLeftOut() throws Exception {
        AtomicInteger asked = new AtomicInteger();
        CountDownLatch never = new CountDownLatch(1);
        List<String> table = rounds(4, new Reading("power", 2, false, () -> new Object[]{null, null}),
                new Reading("clock", 4, false, () -> {
                    throw new NoClassDefFoundError("oshi");
                }),
                new Reading("temperature", 1, true, () -> {
                    asked.incrementAndGet();
                    never.await();
                    return new Object[]{1};
                }),
                new Reading("load", 2, true, () -> {
                    asked.addAndGet(10);
                    return new Object[]{null, null};
                }));
        assertEquals(11, asked.get());
        assertTrue(table.get(4).matches("\\d+(,){10}power=[\\d.]+"), table.get(4));
        assertTrue(marks().contains("machine.csv: power is not given by this system\n"), marks());
        assertTrue(marks().contains("machine.csv: clock fails: java.lang.NoClassDefFoundError: oshi: left out\n"), marks());
        assertTrue(marks().contains("machine.csv: temperature takes over 5 s: left out\n"), marks());
        assertTrue(marks().contains("machine.csv: load is not given by this system: left out\n"), marks());
    }

    @Test
    void aSlowReadingIsLeftOutAfterItsFirstTime() throws Exception {
        AtomicInteger asked = new AtomicInteger();
        Machine machine = new Machine(dir, List.of(new Reading("power", 2, false, () -> new Object[]{"mains", null}),
                new Reading("temperature", 1, true, () -> {
            asked.incrementAndGet();
            Thread.sleep(1600);
            return new Object[]{50.0};
        })));
        for (int i = 0; i < 40; i++) {
            machine.tick();
            Thread.sleep(i == 14 ? 2000 : 5);
        }
        assertEquals(1, asked.get());
        assertTrue(marks().matches("(?s).*temperature took 1[67]\\d\\d ms: left out\n"), marks());
    }
}
