package ua.zentix.osdiag;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** config/osdiag.properties; read in the mod constructor, before NeoForge configs exist. A missing file disables it. */
record Settings(boolean enabled, String uploadUrl, String uploadKey, long jfrMaxMb, int keepSessions,
                long uploadBytesPerSecond) {

    static Settings load(Path gameDir) {
        Path file = gameDir.resolve("config").resolve("osdiag.properties");
        Properties p = new Properties();
        if (Files.isRegularFile(file)) {
            try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                p.load(r);
            } catch (IOException e) {
                OsDiag.LOG.warn("Can't read {}: {}", file, e.toString());
            }
        }
        return new Settings(
                Boolean.parseBoolean(p.getProperty("enabled", "false").trim()),
                p.getProperty("upload_url", "").trim(),
                p.getProperty("upload_key", "").trim(),
                parseLong(p.getProperty("jfr_max_mb"), 768),
                (int) parseLong(p.getProperty("keep_sessions"), 3),
                parseLong(p.getProperty("upload_kib_per_second"), 2048) * 1024);
    }

    private static long parseLong(String s, long fallback) {
        try {
            return s == null ? fallback : Math.max(1, Long.parseLong(s.trim()));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
