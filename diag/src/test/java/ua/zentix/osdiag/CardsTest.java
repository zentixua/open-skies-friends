package ua.zentix.osdiag;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** Promise of README.md: a card's numbers come from whatever the computer offers, and session.log names what it does not. */
@EnabledOnOs(OS.LINUX)
class CardsTest {
    private static final String ROW = "35, 10, 1234, 8188, 2100, 8000, 55, 45.23, P0";
    @TempDir
    Path dir;

    private String run(Path drm, Map<String, List<String>> nvidia, String until) throws Exception {
        Cards cards = new Cards(dir, drm, nvidia);
        Path log = dir.resolve("session.log");
        for (int i = 0; i < 100 && !(Files.exists(log) && Files.readString(log).contains(until)); i++) {
            Thread.sleep(50);
        }
        cards.tick();
        cards.close();
        return Files.readString(log);
    }

    private static Map<String, List<String>> sources(String smi, String nvml) {
        Map<String, List<String>> out = new LinkedHashMap<>();
        out.put("nvidia-smi", smi == null ? List.of("no-such-tool") : List.of("sh", "-c", smi));
        out.put("NVML", List.of("sh", "-c", nvml));
        return out;
    }

    @Test
    void theLibraryIsReadWhereTheToolIsMissing() throws Exception {
        String log = run(dir.resolve("none"), sources(null, "echo '" + ROW + "'; sleep 5"), "gpu.csv from");
        assertTrue(log.contains("gpu.csv from NVML (nvidia-smi: Cannot run program"), log);
        List<String> table = Files.readAllLines(dir.resolve("gpu.csv"));
        assertEquals("utc_ms," + Cards.FIELDS, table.getFirst());
        assertTrue(table.get(1).matches("\\d+,35,10,1234,8188,2100,8000,55,45.23,P0"), table.get(1));
    }

    @Test
    void neitherIsSaidWithBothReasons() throws Exception {
        String log = run(dir.resolve("none"), sources("echo NVIDIA-SMI has failed; exit 9", "echo no library; exit 1"), "no gpu.csv");
        assertTrue(log.contains("no gpu.csv: nvidia-smi: NVIDIA-SMI has failed, exit code 9; NVML: no library, exit code 1"), log);
        assertTrue(log.contains("no amdgpu.csv, intelgpu.csv: /sys/class/drm has no card"), log);
        assertFalse(Files.exists(dir.resolve("gpu.csv")));
    }

    @Test
    void anIntelCardGivesItsFrequency() throws Exception {
        Path card = Files.createDirectories(dir.resolve("drm/card0"));
        Files.writeString(card.resolve("gt_act_freq_mhz"), "650\n");
        Files.writeString(card.resolve("gt_cur_freq_mhz"), "700\n");
        Files.createDirectories(card.resolve("power"));
        Files.writeString(card.resolve("power/rc6_residency_ms"), "1234\n");
        String log = run(dir.resolve("drm"), sources(null, "exit 1"), "no gpu.csv");
        assertTrue(log.contains("intelgpu.csv from card0"), log);
        assertTrue(Files.readString(dir.resolve("intelgpu.csv")).matches(
                "utc_ms,card,actual_mhz,requested_mhz,max_mhz,idle_ms\n\\d+,card0,650,700,,1234\n"));
    }

    @Test
    void anAmdCardGivesItsNumbers() throws Exception {
        Path sensors = Files.createDirectories(dir.resolve("drm/card1/device/hwmon/hwmon3"));
        Files.writeString(dir.resolve("drm/card1/device/gpu_busy_percent"), "42\n");
        Files.writeString(sensors.resolve("temp1_input"), "55000\n");
        run(dir.resolve("drm"), sources(null, "exit 1"), "no gpu.csv");
        assertTrue(Files.readString(dir.resolve("amdgpu.csv")).matches("(?s)utc_ms,card,gpu_busy.*\n\\d+,card1,42,,,,,55000,\n"));
    }
}
