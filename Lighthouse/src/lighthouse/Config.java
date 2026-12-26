/*
 * Lighthouse - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package lighthouse;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

/** The settings of mods/lighthouse.properties. No game classes here. */
final class Config {

    static final Path FILE = Paths.get("mods", "lighthouse.properties");
    static final String[] KEYS = {"enabled", "names", "turnSeconds", "beams", "pulseSeconds", "colour", "daytime", "raiseLight", "beam",
            "beamLength", "beamWidth", "beamBrightness", "flash", "flashBrightness", "glow", "glowReach", "glowDistance",
            "glowBrightness", "spotlight", "spotlightBrightness", "spotlightMost", "rememberLighthouses", "rememberedDistance"};

    static volatile boolean spotHooked;
    static volatile boolean enabled, beam, flash, glow, spotlight, remember;
    static volatile String[] names = {"lighthouse"};
    static volatile float[] colour;          // null = the lamp's own
    static volatile float turnSeconds, pulseSeconds, daytime, raise, beamLength, beamWidth, beamBrightness, flashBrightness,
            glowReach, glowDistance, glowBrightness, spotBrightness, rememberedMetres;
    static volatile int beams, spotMost;
    private static Properties values = new Properties();

    private Config() {
    }

    static synchronized void load(Properties p) {
        Properties v = new Properties();
        for (String k : p.stringPropertyNames()) v.setProperty(k, p.getProperty(k));
        values = v;
        enabled = on("enabled");
        List<String> n = new ArrayList<>();
        for (String s : v.getProperty("names", "Lighthouse").split(","))
            if (!s.trim().isEmpty()) n.add(s.trim().toLowerCase(Locale.ROOT));
        names = n.toArray(new String[0]);
        turnSeconds = number("turnSeconds", 12, 2, 600);
        beams = Math.round(number("beams", 1, 1, Name.MOST_BEAMS));
        pulseSeconds = number("pulseSeconds", 6, 1, 120);
        colour = parseColour(v.getProperty("colour", "lamp"));
        daytime = number("daytime", 0.15f, 0, 1);
        raise = number("raiseLight", 0, -5, 50);
        beam = on("beam");
        beamLength = number("beamLength", 150, 10, 1000);
        beamWidth = number("beamWidth", 20, 1, 60);
        beamBrightness = number("beamBrightness", 0.6f, 0, 2);
        flash = on("flash");
        flashBrightness = number("flashBrightness", 1, 0, 3);
        glow = on("glow");
        glowReach = number("glowReach", 9, 2, 30);
        glowDistance = number("glowDistance", 5, 0, 30);
        glowBrightness = number("glowBrightness", 0.5f, 0, 3);
        spotlight = on("spotlight");
        spotBrightness = number("spotlightBrightness", 1, 0, 3);
        spotMost = Math.round(number("spotlightMost", 3, 1, 6));
        remember = on("rememberLighthouses");
        rememberedMetres = number("rememberedDistance", 1000, 50, 2000) * 4f;
    }

    static String get(String key) {
        return values.getProperty(key, "");
    }

    /** true when the value can be used for this setting */
    static boolean valid(String key, String value) {
        switch (key) {
            case "enabled": case "beam": case "flash": case "glow": case "spotlight": case "rememberLighthouses":
                return value.equalsIgnoreCase("true") || value.equalsIgnoreCase("false");
            case "names":
                return !value.replace(",", "").trim().isEmpty();
            case "colour":
                return value.equalsIgnoreCase("lamp") || parseColour(value) != null;
            default:
                try {
                    float f = Float.parseFloat(value);
                    return !Float.isNaN(f) && !Float.isInfinite(f);
                } catch (NumberFormatException e) {
                    return false;
                }
        }
    }

    /** Changes one line of the file and keeps every comment. */
    static synchronized void set(String key, String value) throws java.io.IOException {
        List<String> lines = new ArrayList<>(Files.readAllLines(FILE, StandardCharsets.ISO_8859_1));
        boolean found = false;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).matches("\\s*" + key + "\\s*[=:].*")) {
                lines.set(i, key + "=" + value);
                found = true;
            }
        }
        if (!found) lines.add(key + "=" + value);
        write(FILE, lines);
        values.setProperty(key, value);
        load(values);
    }

    static void reload() throws java.io.IOException {
        Properties p = new Properties();
        try (java.io.InputStream in = Files.newInputStream(FILE)) {
            p.load(in);
        }
        load(p);
    }

    static void write(Path file, List<String> lines) throws java.io.IOException {
        Path part = file.resolveSibling(file.getFileName() + "." + ProcessName.ID + ".part");
        Files.write(part, lines, StandardCharsets.ISO_8859_1);
        Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
    }

    /** two clients can run at once : each writes its own temporary file */
    private static final class ProcessName {
        static final String ID = Long.toHexString(System.nanoTime());
    }

    static float[] parseColour(String s) {
        s = s.trim();
        try {
            if (s.indexOf(',') > 0) {
                String[] p = s.split(",");
                if (p.length != 3) return null;
                float[] c = new float[3];
                for (int i = 0; i < 3; i++) {
                    int v = Integer.parseInt(p[i].trim());
                    if (v < 0 || v > 255) return null;
                    c[i] = v / 255f;
                }
                return c;
            }
            if (s.startsWith("#")) s = s.substring(1);
            if (!s.matches("[0-9a-fA-F]{6}")) return null;
            int v = Integer.parseInt(s, 16);
            return new float[]{(v >> 16) / 255f, (v >> 8 & 255) / 255f, (v & 255) / 255f};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean on(String key) {
        return Boolean.parseBoolean(values.getProperty(key, "true").trim());
    }

    private static float number(String key, float normal, float min, float max) {
        try {
            float f = Float.parseFloat(values.getProperty(key, "" + normal).trim());
            return Float.isNaN(f) ? normal : Math.max(min, Math.min(max, f));
        } catch (NumberFormatException e) {
            return normal;
        }
    }
}
