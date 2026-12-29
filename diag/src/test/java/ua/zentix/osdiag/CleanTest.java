package ua.zentix.osdiag;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Nothing personal leaves the computer; what explains a fault does. */
class CleanTest {
    private static final long NOW = LocalDateTime.of(2026, 12, 30, 0, 5).atZone(ZoneId.systemDefault()).toInstant()
            .toEpochMilli();

    private static String accept(String line) {
        return new Clean.Log(false).accept(line, NOW);
    }

    @Test
    void playersChatGoes() {
        for (String said : new String[]{
                "[29Dec2026 23:59:01.123] [Render thread/INFO] [net.minecraft.client.gui.components.ChatComponent/]: [CHAT] <ZentixUA> привет",
                "[29дек.2026 23:59:01.123] [Render thread/INFO] [net.minecraft.client.gui.components.ChatComponent/]: [Not Secure] [CHAT] <A> hi",
                "[29Dec2026 23:59:01.123] [Render thread/INFO] [net.minecraft.client.gui.components.ChatComponent/]: [System] [CHAT] <A> by No Chat Reports",
                "[23:59:01] [Render thread/INFO]: [System] [CHAT] [Team] <A> hi",
                "[23:59:01] [Render thread/INFO]: [System] [CHAT] * A waves",
                "[23:59:01] [Render thread/INFO]: [System] [CHAT] A whispers to you: secret",
                "[23:59:01] [Render thread/INFO]: [System] [CHAT] A шепчет вам: секрет",
                "[23:59:01] [Render thread/INFO]: [System] [CHAT] A шепоче до вас: секрет",
                "[23:59:01] [Render thread/INFO]: [System] [CHAT] Szepczesz do gracza A: sekret",
                "[23:59:01] [Render thread/INFO]: [System] [CHAT] → [Team] <A> hi",
                "[29Dec2026 23:59:01.123] [Server thread/INFO] [net.minecraft.server.MinecraftServer/]: <A> hi",
                "[29Dec2026 23:59:01.123] [Server thread/INFO] [net.minecraft.server.MinecraftServer/]: [Not Secure] <A> hi",
                "[29Dec2026 23:59:01.123] [Server thread/INFO] [net.minecraft.server.MinecraftServer/]: [ZentixUA] said by /say",
                "[29Dec2026 23:59:01.123] [Server thread/INFO] [net.minecraft.server.MinecraftServer/]: * A waves"}) {
            assertNull(accept(said), said);
        }
    }

    @Test
    void theRestStays() {
        for (String line : new String[]{
                "[29Dec2026 23:59:01.123] [Server thread/INFO] [net.minecraft.server.MinecraftServer/]: ZentixUA joined the game",
                "[29Dec2026 23:59:01.123] [Server thread/INFO] [net.minecraft.server.MinecraftServer/]: [ZentixUA: Set the time to 1000]",
                "[23:59:01] [Render thread/INFO]: [System] [CHAT] Set the time to 1000",
                "[23:59:01] [Render thread/INFO]: [System] [CHAT] ZentixUA was slain by Zombie",
                "[23:59:01] [Render thread/INFO]: [System] [CHAT] There are 2 of a max of 20 players online: A, B",
                "[23:59:01] [Render thread/INFO]: " + "[a] ".repeat(5000),
                "[29Dec2026 23:59:01.123] [Worker-1/WARN] [mixin/]: Method overwrite conflict for foo in <init> of a.b.C"}) {
            assertNotNull(accept(line), line);
        }
    }

    @Test
    void linesOfADroppedMessageGoWithIt() {
        Clean.Log log = new Clean.Log(false);
        assertNull(log.accept("[23:59:01] [Render thread/INFO]: [CHAT] <A> one", NOW));
        assertNull(log.accept("two", NOW));
        assertNotNull(log.accept("[23:59:02] [Render thread/ERROR]: failed", NOW));
        assertEquals("\tat a.b.C(C.java:1)", log.accept("\tat a.b.C(C.java:1)", NOW));
    }

    @Test
    void localTimeBecomesUtc() {
        String line = accept("[29Dec2026 23:59:01.123] [main/INFO] [x/]: hello");
        long at = LocalDateTime.of(2026, 12, 29, 23, 59, 1, 123_000_000).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        assertEquals(at + " [main/INFO] [x/]: hello", line);
        assertEquals("2026-12-29", Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate().toString());
    }

    @Test
    void personalValues() {
        assertEquals("A[/<ip>:51234] logged in", Clean.line("A[/93.184.216.34:51234] logged in"));
        assertEquals("[/[<ip>]:51234]", Clean.line("[/[2001:db8:0:1:1:1:1:1]:51234]"));
        assertEquals("to <ip> and <ip>.", Clean.line("to 2a01:4f8::1 and 10.0.0.7."));
        assertEquals("create-1.21.1-6.0.10.jar mod-1.2.3.4.jar", Clean.line("create-1.21.1-6.0.10.jar mod-1.2.3.4.jar"));
        assertEquals("14:15:01 CodeHeap::allocate fd::x", Clean.line("14:15:01 CodeHeap::allocate fd::x"));
        assertEquals("UUID of player A is <id>", Clean.line("UUID of player A is 069a79f4-44e9-4726-a5be-fca90e38aaf5"));
        assertEquals("rcon.password=removed", Clean.line("rcon.password=hunter2"));
        assertEquals("  \"api_key\": removed", Clean.line("  \"api_key\": \"abc\","));
        assertEquals("--accessToken, removed", Clean.line("--accessToken, eyJ0, --x, y"));
        assertEquals("key_key.forward:key.keyboard.w", Clean.line("key_key.forward:key.keyboard.w"));
        assertEquals("C:\\Users\\user\\AppData", Clean.line("C:\\Users\\Artem\\AppData"));
        assertEquals("/home/user/.minecraft", Clean.line("/home/artem/.minecraft"));
        assertEquals("~/x", Clean.line(System.getProperty("user.home") + "/x"));
        assertEquals("Connecting to <server>, 25565", Clean.line("Connecting to play.example.org, 25565"));
        assertEquals("lastServer:<server>", Clean.line("lastServer:play.example.org"));
    }

    @Test
    void crashLogLosesEnvironmentAndCommandLine() {
        String s = Clean.text("# SIGSEGV\nCommand Line: -Xmx4G --accessToken x\nEnvironment Variables:\nPATH=/a\nUSER=b\n\nMemory: 4k\n");
        assertEquals("# SIGSEGV\n\nMemory: 4k\n", s);
    }

    @Test
    void settingsByAllowList() {
        for (String yes : new String[]{"incoming-server.toml", "sound_physics_remastered/soundphysics.properties", "voxy-config.json",
                "sodium-options.json", "dynamic_fps.json", "subtle_effects/general.toml", "create-client.toml"}) {
            assertTrue(Gather.allowed(java.nio.file.Path.of(yes)), yes);
        }
        for (String no : new String[]{"essential/config.toml", "osdiag.properties", "voicechat/username-cache.json", "jei/x.ini"}) {
            assertFalse(Gather.allowed(java.nio.file.Path.of(no)), no);
        }
    }
}
