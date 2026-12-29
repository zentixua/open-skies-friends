package ua.zentix.osdiag;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Takes what is personal out of everything before it may leave the computer: addresses, account ids, values of
 * passwords and tokens, the home folder's name, and players' chat in logs. Used by the game and the companion process.
 */
final class Clean {
    private static final Pattern IPV4 = Pattern.compile(
            "(?<![\\d.])(?:\\d{1,3}\\.){3}\\d{1,3}(?!\\d|\\.\\d|[\\w.+-]*\\.jar)");
    /** Whole, or shortened with "::"; only global, link-local and private prefixes, so "Heap::alloc" is no address. */
    private static final Pattern IPV6 = Pattern.compile("(?<![\\w:])(?:(?:[0-9a-fA-F]{1,4}:){7}[0-9a-fA-F]{1,4}"
            + "|(?:[23][0-9a-fA-F]{3}|[fF][cdeCDE][0-9a-fA-F]{2}):(?:[0-9a-fA-F]{0,4}:){1,6}[0-9a-fA-F]{0,4})(?![\\w:])");
    private static final Pattern UUID = Pattern.compile(
            "(?<![0-9a-fA-F])[0-9a-fA-F]{8}(-?)[0-9a-fA-F]{4}\\1[0-9a-fA-F]{4}\\1[0-9a-fA-F]{4}\\1[0-9a-fA-F]{12}"
                    + "(?![0-9a-fA-F])");
    static final String SECRET_WORD =
            "passw(?:or)?d|passphrase|secret|token|(?:api|upload|private|access|licen[cs]e|account)[-_. ]?key|authorization";
    private static final Pattern SECRET = Pattern.compile("(?i)([\\w.-]*(?:" + SECRET_WORD + ")[\\w.-]*[\"']?\\s*[:=,]\\s*)\\S.*");
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+\\.[a-zA-Z][\\w.-]*[a-zA-Z]");
    private static final Pattern SERVER = Pattern.compile("(Connecting to |lastServer:)[^\\s,]+");
    private static final Pattern HOME = Pattern.compile(
            "(?i)([\\\\/]+(?:home|users|Documents and Settings)[\\\\/]+)[^\\\\/\\s:;\"'<>|,)\\]]+");
    private static final String FOLDER = System.getProperty("user.home", "/").replace('\\', '/');
    /** The home folder as it is written in paths, in doubled backslashes and in URLs. */
    private static final List<String> HOMES = FOLDER.length() < 4 ? List.of() : List.of(FOLDER, FOLDER.replace("/", "\\"),
            FOLDER.replace("/", "\\\\"), FOLDER.replace(" ", "%20"));

    private Clean() {
    }

    static String line(String s) {
        for (String home : HOMES) {
            s = s.replace(home, "~");
        }
        s = HOME.matcher(s).replaceAll("$1user");
        s = SECRET.matcher(s).replaceFirst("$1removed");
        s = SERVER.matcher(s).replaceFirst("$1<server>");
        s = EMAIL.matcher(s).replaceAll("<mail>");
        s = UUID.matcher(s).replaceAll("<id>");
        s = IPV6.matcher(s).replaceAll("<ip>");
        return IPV4.matcher(s).replaceAll("<ip>");
    }

    /** Text files (settings, crash reports): every line, and a JVM crash log without environment and command line. */
    static String text(String s) {
        StringBuilder b = new StringBuilder();
        boolean environment = false;
        for (String l : s.lines().toList()) {
            environment = l.startsWith("Environment Variables:") || environment && !l.isBlank();
            if (!environment && !l.startsWith("Command Line:") && !l.startsWith("java_command:")
                    && !l.startsWith("jvm_args:")) {
                b.append(line(l)).append('\n');
            }
        }
        return b.toString();
    }

    /**
     * A log's lines: the local time at the front becomes UTC milliseconds, chat of players goes. What is no chat in
     * a "[CHAT]" line (system messages, answers of commands) stays. No Chat Reports turns chat into system messages,
     * so the form of the message decides, not only its mark.
     */
    static final class Log {
        private static final Pattern HEAD = Pattern.compile(
                "\\[(?:[^\\[\\] ]+ )?(\\d\\d):(\\d\\d):(\\d\\d)(?:[.,](\\d{3}))?\\] (.*)", Pattern.DOTALL);
        private static final Pattern BODY = Pattern.compile("\\[[^\\]]*/[A-Z]+\\](?: \\[[^\\]]*\\])?: (.*)", Pattern.DOTALL);
        private static final Pattern MARKED = Pattern.compile("(?:\\[([^\\]]*)\\] )?\\[CHAT\\] (.*)", Pattern.DOTALL);
        /** "<Name> text" after any "[prefix]" or "-> [team]", "* Name does". */
        private static final Pattern SPOKEN = Pattern.compile("(?:(?:->|→) )?(?:\\[[^\\]]*\\] ?){0,8}<[^<>]{1,48}> .*"
                + "|\\* \\S.*|\\[Not Secure\\] .*", Pattern.DOTALL);
        /** Whispers and party chat, whose words are in the game's language: up to five words, a colon, the text. */
        private static final Pattern WHISPERED = Pattern.compile("(?!\\[)(?:[^\\s:]+ ){0,4}[^\\s:]+ ?: .*", Pattern.DOTALL);
        /** "/say" on a server's console: "[Name] text"; the answer of a command is "[Name: text]". */
        private static final Pattern SAID = Pattern.compile("\\[[\\w@ ]{1,16}\\] (?!\\[CHAT\\]).*", Pattern.DOTALL);
        private boolean dropping;

        /** From a log's middle: what belongs to a line that was not seen goes, it may be chat. */
        Log(boolean middle) {
            dropping = middle;
        }

        /** The line to keep, or null. A line without a time belongs to the one before it. */
        String accept(String line, long now) {
            Matcher head = HEAD.matcher(line);
            if (!head.matches()) {
                return dropping ? null : line(line);
            }
            String rest = head.group(5);
            Matcher body = BODY.matcher(rest);
            dropping = body.matches() && chat(body.group(1), rest);
            return dropping ? null : utc(head, now) + " " + line(rest);
        }

        private static boolean chat(String message, String rest) {
            Matcher m = MARKED.matcher(message);
            if (m.matches()) {
                return !"System".equals(m.group(1)) || SPOKEN.matcher(m.group(2)).matches()
                        || WHISPERED.matcher(m.group(2)).matches()
                        || SAID.matcher(m.group(2)).matches();
            }
            return SPOKEN.matcher(message).matches()
                    || rest.startsWith("[Server thread/INFO]") && SAID.matcher(message).matches();
        }

        /** The day is left out, as its month is in the computer's language: the moment nearest to now is meant. */
        private static long utc(Matcher m, long now) {
            var local = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault());
            var at = local.withHour(Integer.parseInt(m.group(1))).withMinute(Integer.parseInt(m.group(2)))
                    .withSecond(Integer.parseInt(m.group(3)))
                    .withNano(m.group(4) == null ? 0 : Integer.parseInt(m.group(4)) * 1_000_000);
            long hours = java.time.Duration.between(local, at).toHours();
            return (hours >= 12 ? at.minusDays(1) : hours <= -12 ? at.plusDays(1) : at).toInstant().toEpochMilli();
        }
    }

    /**
     * The home folder's name in a JFR file (paths of read files): replaced by as many bytes and characters, so the
     * file stays valid. JFR writes a string as UTF-8 or as one LEB128 number per character.
     */
    static final class Binary {
        /** What to find and what to put there, in both ways of writing. */
        private final Map<byte[], byte[]> pairs = new LinkedHashMap<>();
        final int longest;

        Binary(String home) {
            int name = Math.max(home.lastIndexOf('/'), home.lastIndexOf('\\')) + 1;
            if (name > 1 && name < home.length()) {
                // a stand-in of the same length in both ways for each range of characters
                String masked = home.substring(0, name) + home.substring(name).chars().mapToObj(c -> c < 0x80 ? "x"
                        : c < 0x800 ? "ж" : c < 0x4000 ? "\u2200" : "\u4e00").collect(Collectors.joining());
                for (char slash : new char[]{'\\', '/'}) {
                    pairs.put(home.replace('\\', slash).getBytes(StandardCharsets.UTF_8),
                            masked.replace('\\', slash).getBytes(StandardCharsets.UTF_8));
                    pairs.put(leb128(home.replace('\\', slash)), leb128(masked.replace('\\', slash)));
                }
            }
            longest = pairs.keySet().stream().mapToInt(p -> p.length).max().orElse(1);
        }

        private static byte[] leb128(String s) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            s.chars().forEach(c -> {
                for (; c >= 0x80; c >>>= 7) {
                    out.write(c & 0x7f | 0x80);
                }
                out.write(c);
            });
            return out.toByteArray();
        }

        void mask(byte[] data) {
            pairs.forEach((find, put) -> {
                for (int i = 0; i <= data.length - find.length; i++) {
                    if (data[i] == find[0] && Arrays.equals(data, i, i + find.length, find, 0, find.length)) {
                        System.arraycopy(put, 0, data, i, put.length);
                    }
                }
            });
        }
    }
}
