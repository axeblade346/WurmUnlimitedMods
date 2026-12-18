/*
 * Sermon Style - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package sermonstyle;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

/**
 * The settings from mods/sermonstyle.properties. Plain Java only: this class is used from the mod loader's
 * start-up and from inside the game's ColorDefinitions, so it must not name any of the game's classes.
 */
public final class Settings {

    /** chat colour codes the game does not use; ColorDefinitions.getColor answers these from here */
    public static final byte BASE = 40, TAG = 41, ME = 42, ALT = 43, OTHER = 44, TIME = 45,
            GAIN_LOW = 46, GAIN_MID = 47, GAIN_HIGH = 48, EMPTY = 49, DATE = 50,
            BUTTON_TEXT = 51, BUTTON_OFF = 52;
    private static final float[][] PALETTE = new float[64][];

    public static volatile boolean enabled = true;
    public static volatile boolean liveMapButtons = true;
    public static volatile boolean chatColours = true;
    public static volatile boolean roundGain = true;
    public static volatile int gainDecimals = 2;
    public static volatile boolean noDimSermonTab = true;
    public static volatile String dumpBml = "sermon";
    public static volatile String chatTab = "Sermon";
    public static volatile String trackerMatch = "View Sermon History";
    public static volatile String historyTitle = "Sermon History";
    public static volatile float gainMidFrom = 0.25f, gainHighFrom = 0.40f;
    public static volatile String fontName = "";
    public static volatile int fontSize = 0;
    public static volatile boolean fontBold = false;
    private static volatile List<String> alts = new ArrayList<>();
    private static volatile String me = "";
    /** bumped on every load, so cached fonts are made again */
    public static volatile int generation = 0;

    private Settings() { }

    public static void load(Properties p) {
        enabled = bool(p, "enabled", true);
        liveMapButtons = bool(p, "liveMapButtons", true);
        chatColours = bool(p, "chatColours", true);
        roundGain = bool(p, "roundGain", true);
        gainDecimals = Math.max(0, Math.min(8, integer(p, "gainDecimals", 2)));
        noDimSermonTab = bool(p, "noDimSermonTab", true);
        dumpBml = p.getProperty("dumpBml", "sermon").trim().toLowerCase(Locale.ENGLISH);
        chatTab = p.getProperty("chatTab", "Sermon").trim();
        trackerMatch = p.getProperty("trackerMatch", "View Sermon History").trim();
        historyTitle = p.getProperty("historyTitle", "Sermon History").trim();
        gainMidFrom = number(p, "gainMidFrom", 0.25f);
        gainHighFrom = number(p, "gainHighFrom", 0.40f);
        fontName = p.getProperty("fontName", "").trim();
        fontSize = integer(p, "fontSize", 0);
        fontBold = bool(p, "fontBold", false);
        List<String> a = new ArrayList<>();
        for (String s : p.getProperty("altNames", "").split(",")) if (!s.trim().isEmpty()) a.add(s.trim());
        alts = a;
        colour(p, "textColour", BASE, "225,225,210");
        colour(p, "trackerColour", TAG, "120,190,255");
        colour(p, "myColour", ME, "255,200,60");
        colour(p, "altColour", ALT, "200,150,255");
        colour(p, "otherNameColour", OTHER, "255,255,255");
        colour(p, "timeColour", TIME, "170,210,230");
        colour(p, "gainLowColour", GAIN_LOW, "235,120,100");
        colour(p, "gainMidColour", GAIN_MID, "240,200,80");
        colour(p, "gainHighColour", GAIN_HIGH, "110,225,110");
        colour(p, "emptySlotColour", EMPTY, "150,150,150");
        colour(p, "dateColour", DATE, "175,175,175");
        colour(p, "buttonTextColour", BUTTON_TEXT, "20,15,5");
        colour(p, "buttonOffTextColour", BUTTON_OFF, "105,95,80");
        generation++;
    }

    /** reads mods/sermonstyle.properties again (console: sermonstyle reload) */
    public static boolean reload() {
        File f = new File("mods", "sermonstyle.properties");
        Properties p = new Properties();
        try (InputStream in = new FileInputStream(f)) {
            p.load(in);
        } catch (Exception e) {
            return false;
        }
        load(p);
        return true;
    }

    public static void setMe(String name) { if (name != null && !name.isEmpty()) me = name; }

    public static String me() { return me; }

    /** ME, ALT or 0 */
    public static byte nameKind(String name) {
        if (name == null) return 0;
        String n = name.trim();
        if (n.isEmpty()) return 0;
        if (n.equalsIgnoreCase(me)) return ME;
        for (String a : alts) if (n.equalsIgnoreCase(a)) return ALT;
        return 0;
    }

    public static byte gainKind(float gain) {
        if (gain >= gainHighFrom) return GAIN_HIGH;
        if (gain >= gainMidFrom) return GAIN_MID;
        return GAIN_LOW;
    }

    /** answers ColorDefinitions.getColor for our codes; null leaves the game's own colours */
    public static float[] palette(byte code) {
        return code >= 40 && code < 64 ? PALETTE[code] : null;
    }

    public static float[] rgb(byte code) {
        float[] c = palette(code);
        return c == null ? new float[]{1f, 1f, 1f} : c;
    }

    /** "r,g,b" with 0-255 values, for a BML color attribute */
    public static String bmlColour(byte code) {
        float[] c = rgb(code);
        return Math.round(c[0] * 255) + "," + Math.round(c[1] * 255) + "," + Math.round(c[2] * 255);
    }

    private static void colour(Properties p, String key, byte code, String def) {
        float[] c = parseColour(p.getProperty(key, def));
        if (c == null) c = parseColour(def);
        PALETTE[code] = c;
    }

    /** #HEX_Colour, HEX_Colour or R,G,B (like the Live map options window) */
    static float[] parseColour(String s) {
        if (s == null) return null;
        s = s.trim();
        try {
            if (s.contains(",")) {
                String[] v = s.split(",");
                if (v.length != 3) return null;
                return new float[]{c255(v[0]), c255(v[1]), c255(v[2])};
            }
            if (s.startsWith("#")) s = s.substring(1);
            if (s.length() != 6) return null;
            int v = Integer.parseInt(s, 16);
            return new float[]{((v >> 16) & 255) / 255f, ((v >> 8) & 255) / 255f, (v & 255) / 255f};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static float c255(String s) {
        int v = Integer.parseInt(s.trim());
        if (v < 0 || v > 255) throw new NumberFormatException();
        return v / 255f;
    }

    private static boolean bool(Properties p, String k, boolean d) {
        String v = p.getProperty(k);
        return v == null ? d : Boolean.parseBoolean(v.trim());
    }

    private static int integer(Properties p, String k, int d) {
        try { return Integer.parseInt(p.getProperty(k, "" + d).trim()); } catch (NumberFormatException e) { return d; }
    }

    private static float number(Properties p, String k, float d) {
        try { return Float.parseFloat(p.getProperty(k, "" + d).trim()); } catch (NumberFormatException e) { return d; }
    }
}
