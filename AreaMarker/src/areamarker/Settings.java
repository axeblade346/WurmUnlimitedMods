package areamarker;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

/** mods/areamarker.properties : sizes, colours, last popup choices. */
public final class Settings {
    static final File FILE = new File("mods/areamarker.properties");

    // sizes in tiles out from the centre tile
    public static int sermonRange = 3;        // 3 = 7 x 7
    public static int sermonHearRange = 4;    // 4 = 9 x 9 (drawn as a ring)
    public static int towerSpacing = 50;      // next guard tower may stand this many tiles away (server: 50)
    public static int archeryTowerSpacing = 20;
    public static int maxFilledRange = 25;    // bigger filled areas are drawn as an outline

    public static float[] sermonColour = {255, 200, 40};
    public static float[] hearColour = {90, 170, 255};
    public static float[] areaColour = {0, 230, 0};
    public static float[] towerNoColour = {230, 40, 40};
    public static float[] towerOkColour = {0, 200, 200};
    public static float opacity = 0.5f;

    // last choices in the Show area popup
    public static int lastRange = 4;
    public static int lastShape = 0;          // 0 square, 1 circle, 2 outline

    static void configure(Properties p) {
        sermonRange = num(p, "sermonRange", sermonRange, 0, 50);
        sermonHearRange = num(p, "sermonHearRange", sermonHearRange, 0, 50);
        towerSpacing = num(p, "towerSpacing", towerSpacing, 1, 200);
        archeryTowerSpacing = num(p, "archeryTowerSpacing", archeryTowerSpacing, 1, 200);
        maxFilledRange = num(p, "maxFilledRange", maxFilledRange, 1, 60);
        sermonColour = col(p, "sermonColour", sermonColour);
        hearColour = col(p, "hearColour", hearColour);
        areaColour = col(p, "areaColour", areaColour);
        towerNoColour = col(p, "towerNoColour", towerNoColour);
        towerOkColour = col(p, "towerOkColour", towerOkColour);
        try { opacity = Math.max(0.05f, Math.min(1f, Float.parseFloat(p.getProperty("opacity", "" + opacity).trim()))); }
        catch (RuntimeException e) { /* keep */ }
        lastRange = num(p, "lastRange", lastRange, 0, 200);
        lastShape = num(p, "lastShape", lastShape, 0, 2);
    }

    private static int num(Properties p, String k, int def, int min, int max) {
        try { return Math.max(min, Math.min(max, Integer.parseInt(p.getProperty(k, "" + def).trim()))); }
        catch (RuntimeException e) { return def; }
    }

    private static float[] col(Properties p, String k, float[] def) {
        float[] c = parseColour(p.getProperty(k));
        return c == null ? def : c;
    }

    /** #HEX, HEX or R,G,B (0-255) ; null if not a colour */
    public static float[] parseColour(String s) {
        if (s == null) return null;
        s = s.trim();
        try {
            if (s.contains(",")) {
                String[] a = s.split(",");
                if (a.length != 3) return null;
                float[] c = new float[3];
                for (int i = 0; i < 3; i++) {
                    c[i] = Integer.parseInt(a[i].trim());
                    if (c[i] < 0 || c[i] > 255) return null;
                }
                return c;
            }
            if (s.startsWith("#")) s = s.substring(1);
            if (s.length() != 6) return null;
            int v = Integer.parseInt(s, 16);
            return new float[]{(v >> 16) & 255, (v >> 8) & 255, v & 255};
        } catch (RuntimeException e) { return null; }
    }

    public static String rgb(float[] c) { return (int) c[0] + "," + (int) c[1] + "," + (int) c[2]; }

    public static String hex(float[] c) {
        return String.format(Locale.ROOT, "#%02X%02X%02X", (int) c[0], (int) c[1], (int) c[2]);
    }

    /** changes key=value in the file (adds it at the end if missing); false if it could not be written */
    public static boolean save(String key, String value) {
        try {
            List<String> lines = FILE.exists() ? new ArrayList<>(Files.readAllLines(FILE.toPath(), StandardCharsets.UTF_8)) : new ArrayList<>();
            boolean found = false;
            for (int i = 0; i < lines.size(); i++) {
                String t = lines.get(i).trim();
                if (t.startsWith("#")) continue;
                int eq = t.indexOf('=');
                if (eq > 0 && t.substring(0, eq).trim().equals(key)) { lines.set(i, key + "=" + value); found = true; }
            }
            if (!found) lines.add(key + "=" + value);
            Files.write(FILE.toPath(), lines, StandardCharsets.UTF_8);
            return true;
        } catch (Exception e) {
            Log.log("saving " + key + " FAILED : " + e);
            return false;
        }
    }

    private Settings() { }
}
