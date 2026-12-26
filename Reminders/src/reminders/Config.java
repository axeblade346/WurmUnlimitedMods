package reminders;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/** The settings of mods/reminders.properties. No game classes here. */
final class Config {

    static Path file = Paths.get("mods", "reminders.properties");
    static final String[] KEYS = {"enabled", "prayer", "prayerMinutes", "meditation", "meditationMinutes", "cast", "castLevel",
            "sound", "repeatMinutes"};
    private static final String[] NORMAL = {"true", "true", "20", "true", "30", "true", "full", "true", "0"};

    static volatile boolean enabled, prayer, meditation, cast, sound;
    static volatile long prayerWait, meditationWait, repeat;
    static volatile String castLevel = "full";
    private static Properties values = new Properties();

    private Config() {
    }

    static synchronized void load(Properties p) {
        Properties v = new Properties();
        for (int i = 0; i < KEYS.length; i++) {
            String s = p.getProperty(KEYS[i], NORMAL[i]).trim();
            v.setProperty(KEYS[i], valid(KEYS[i], s) ? s : NORMAL[i]);
        }
        values = v;
        enabled = on("enabled");
        prayer = on("prayer");
        meditation = on("meditation");
        cast = on("cast");
        sound = on("sound");
        castLevel = get("castLevel");
        prayerWait = minutes("prayerMinutes");
        meditationWait = minutes("meditationMinutes");
        repeat = minutes("repeatMinutes");
    }

    static String get(String key) {
        return values.getProperty(key, "");
    }

    private static boolean on(String key) {
        return get(key).equalsIgnoreCase("true");
    }

    private static long minutes(String key) {
        return Math.round(Double.parseDouble(get(key)) * 60000);
    }

    static boolean valid(String key, String value) {
        switch (key) {
            case "prayerMinutes": case "meditationMinutes": case "repeatMinutes":
                try {
                    double d = Double.parseDouble(value);
                    return d >= (key.equals("repeatMinutes") ? 0 : 1) && d <= 1440;
                } catch (NumberFormatException e) {
                    return false;
                }
            case "castLevel":
                return Favor.target(value, 100) > 0;
            default:
                return value.equalsIgnoreCase("true") || value.equalsIgnoreCase("false");
        }
    }

    /** Changes one line of the file and keeps every comment. */
    static synchronized void set(String key, String value) throws java.io.IOException {
        List<String> lines = new ArrayList<>(Files.readAllLines(file, StandardCharsets.ISO_8859_1));
        boolean found = false;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).matches("\\s*" + key + "\\s*[=:].*")) {
                lines.set(i, key + "=" + value);
                found = true;
            }
        }
        if (!found) lines.add(key + "=" + value);
        Path part = file.resolveSibling(file.getFileName() + "." + Long.toHexString(System.nanoTime()) + ".part");
        Files.write(part, lines, StandardCharsets.ISO_8859_1);
        Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
        reload();
    }

    static void reload() throws java.io.IOException {
        Properties p = new Properties();
        try (java.io.InputStream in = Files.newInputStream(file)) {
            p.load(in);
        }
        load(p);
    }
}
