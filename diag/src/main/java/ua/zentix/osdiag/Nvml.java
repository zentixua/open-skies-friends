package ua.zentix.osdiag;

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;

import java.io.IOException;
import java.nio.file.*;
import java.util.Locale;

/**
 * Prints NVIDIA's numbers each second, as nvidia-smi does with Cards.FIELDS, from the driver's own library: in
 * Flatpak that is there and nvidia-smi is not. A process of its own (Cards starts it), with the JNA of the game's
 * libraries on its class path: a crash in the driver ends only this.
 */
final class Nvml {
    private static final String LINUX = "libnvidia-ml.so.1";

    /** nvml.h; its structs of equal numbers are arrays here. */
    interface Lib extends Library {
        int nvmlInit_v2();

        String nvmlErrorString(int result);

        int nvmlDeviceGetCount_v2(IntByReference count);

        int nvmlDeviceGetHandleByIndex_v2(int index, PointerByReference device);

        int nvmlDeviceGetUtilizationRates(Pointer device, int[] gpuAndMemory);

        int nvmlDeviceGetMemoryInfo(Pointer device, long[] totalFreeUsed);

        int nvmlDeviceGetClockInfo(Pointer device, int type, IntByReference mhz);

        int nvmlDeviceGetTemperature(Pointer device, int sensor, IntByReference celsius);

        int nvmlDeviceGetPowerUsage(Pointer device, IntByReference milliwatts);

        int nvmlDeviceGetPerformanceState(Pointer device, IntByReference state);
    }

    private Nvml() {
    }

    public static void main(String[] args) {
        try {
            print(load());
        } catch (Throwable t) { // no library, an older one without a function, no JNA
            System.out.println(t.toString().replaceAll("\\s+", " "));
            System.exit(1);
        }
    }

    private static Lib load() throws IOException {
        if (System.getProperty("os.name").startsWith("Windows")) {
            NativeLibrary.addSearchPath("nvml", System.getenv("ProgramFiles") + "\\NVIDIA Corporation\\NVSMI"); // old drivers
            return Native.load("nvml", Lib.class);
        }
        // where the system's loader may not look: Flatpak's NVIDIA extension, NixOS
        for (String folder : new String[]{"/usr/lib/x86_64-linux-gnu/GL", "/run/opengl-driver"}) {
            if (Files.isDirectory(Path.of(folder))) {
                try (var found = Files.walk(Path.of(folder), 3, FileVisitOption.FOLLOW_LINKS)) {
                    found.filter(p -> p.endsWith(LINUX)).forEach(p -> NativeLibrary.addSearchPath(LINUX, p.getParent().toString()));
                }
            }
        }
        return Native.load(LINUX, Lib.class);
    }

    private static void print(Lib nvml) {
        check(nvml, nvml.nvmlInit_v2());
        var count = new IntByReference();
        check(nvml, nvml.nvmlDeviceGetCount_v2(count));
        if (count.getValue() == 0) {
            throw new IllegalStateException("the driver has no card");
        }
        while (!System.out.checkError()) { // the companion is gone
            for (int i = 0; i < count.getValue(); i++) {
                var device = new PointerByReference();
                check(nvml, nvml.nvmlDeviceGetHandleByIndex_v2(i, device));
                System.out.println(row(nvml, device.getValue()));
            }
            Companion.sleep(1000);
        }
    }

    private static String row(Lib nvml, Pointer d) {
        int[] load = new int[2];
        long[] memory = new long[3];
        var n = new IntByReference();
        boolean hasLoad = nvml.nvmlDeviceGetUtilizationRates(d, load) == 0;
        boolean hasMemory = nvml.nvmlDeviceGetMemoryInfo(d, memory) == 0;
        return String.join(",", value(hasLoad, load[0]), value(hasLoad, load[1]), value(hasMemory, memory[2] >> 20),
                value(hasMemory, memory[0] >> 20), value(nvml.nvmlDeviceGetClockInfo(d, 0, n) == 0, n.getValue()),
                value(nvml.nvmlDeviceGetClockInfo(d, 2, n) == 0, n.getValue()),
                value(nvml.nvmlDeviceGetTemperature(d, 0, n) == 0, n.getValue()),
                nvml.nvmlDeviceGetPowerUsage(d, n) == 0 ? String.format(Locale.ROOT, "%.2f", n.getValue() / 1000.0) : "[N/A]",
                nvml.nvmlDeviceGetPerformanceState(d, n) == 0 ? "P" + n.getValue() : "[N/A]");
    }

    private static String value(boolean there, long v) {
        return there ? Long.toString(v) : "[N/A]";
    }

    private static void check(Lib nvml, int result) {
        if (result != 0) {
            throw new IllegalStateException(nvml.nvmlErrorString(result));
        }
    }
}
