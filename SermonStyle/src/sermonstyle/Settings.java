/*
 * Sermon Style - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package sermonstyle;

import bmlstyle.FontSpec;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

import static bmlstyle.Settings.bool;
import static bmlstyle.Settings.integer;
import static bmlstyle.Settings.number;

/** sermonstyle.properties. Colours are 0xRRGGBB. */
final class Settings {

    static volatile boolean enabled = true, chatColours = true, eventColours = true, roundGain = true, noDimSermonTab = true;
    static volatile int gainDecimals = 2;
    static volatile String chatTab = "Sermon", eventTab = "Event";
    static volatile boolean liveTimers = true;
    static volatile boolean quietRefresh = true;
    static volatile int refreshSeconds = 120;
    static volatile String trackerMatch = "View Sermon History", historyTitle = "Sermon History", warningTitle = "Sermon Warning";
    static volatile int me = 0xFFC83C, alt = 0xFFF28A, other = 0xFFFFFF, text = 0xE1E1D2, tracker = 0x78BEFF, time = 0xAAD2E6,
            empty = 0x969696, date = 0xAFAFAF, gainTop = 0x5ADC5A, gainBottom = 0xEB3C32,
            buttonText = 0xFFF0C8, buttonOffText = 0xC8C8C8, buttonOffBack = 0xFF463C, joinBorder = 0x3CDC3C, withdrawBorder = 0xEB3228,
            ready = 0xEB3C32, eventGood = 0x5ADC5A, god = 0xEB3C32, warning = 0xFF5A46;
    static volatile boolean gainViaYellow = false;
    static volatile int gainMiddle = 0xF0D23C;
    static volatile float chatGainLow = 0f, chatGainHigh = 0.5f;
    static volatile int borderWidth = 2;
    static volatile String joinIds = "join", withdrawIds = "withdraw", okIds = "ok";
    static volatile List<String> alts = new ArrayList<>();

    /** one colour per god (any god not listed gets godColour) */
    static final String GOD_COLOURS = "Fo=140,240,140; Magranon=255,160,90; Vynora=120,200,255; Libila=255,100,120; "
            + "Nahjo=255,240,180; Tosiek=200,150,255; Nathan=180,160,255; Ivan=125,235,220; Skloso=255,140,230";
    static volatile java.util.Map<String, Integer> gods = new java.util.HashMap<>();

    /** a god's own colour, else godColour */
    static int godColour(String name) {
        Integer c = name == null ? null : gods.get(name.trim().toLowerCase(Locale.ENGLISH));
        return c != null ? c : god;
    }

    /** a known god's colour, or -1 for any other word */
    static int knownGod(String word) {
        Integer c = word == null ? null : gods.get(word.trim().toLowerCase(Locale.ENGLISH));
        return c != null ? c : -1;
    }

    /** text colours are always light enough to read (dark ones are lifted) */
    private static int colour(Properties p, String key, int def) {
        return bmlstyle.Settings.readable(bmlstyle.Settings.colour(p, key, def));
    }
    static volatile FontSpec font = null;

    private Settings() { }

    static void load(Properties p) {
        enabled = bool(p, "enabled", true);
        chatColours = bool(p, "chatColours", true);
        eventColours = bool(p, "eventColours", true);
        roundGain = bool(p, "roundGain", true);
        gainDecimals = Math.max(0, Math.min(8, integer(p, "gainDecimals", 2)));
        noDimSermonTab = bool(p, "noDimSermonTab", true);
        chatTab = strip(p.getProperty("chatTab", "Sermon"));
        eventTab = strip(p.getProperty("eventTab", "Event"));
        liveTimers = !"false".equalsIgnoreCase(p.getProperty("liveTimers", "true").trim());
        quietRefresh = bool(p, "quietRefresh", true);
        refreshSeconds = Math.max(60, Math.min(3600, integer(p, "refreshSeconds", 120)));
        trackerMatch = p.getProperty("trackerMatch", "View Sermon History").trim();
        historyTitle = p.getProperty("historyTitle", "Sermon History").trim();
        warningTitle = p.getProperty("warningTitle", "Sermon Warning").trim();
        me = colour(p, "myColour", 0xFFC83C);
        alt = colour(p, "altColour", 0xFFF28A);
        other = colour(p, "otherNameColour", 0xFFFFFF);
        text = colour(p, "textColour", 0xE1E1D2);
        tracker = colour(p, "trackerColour", 0x78BEFF);
        time = colour(p, "timeColour", 0xAAD2E6);
        empty = colour(p, "emptySlotColour", 0x969696);
        date = colour(p, "dateColour", 0xAFAFAF);
        gainTop = colour(p, "gainTopColour", 0x5ADC5A);
        gainBottom = colour(p, "gainBottomColour", 0xEB3C32);
        gainViaYellow = bool(p, "gainViaMiddle", false);
        gainMiddle = colour(p, "gainMiddleColour", 0xF0D23C);
        chatGainLow = number(p, "chatGainLow", 0f);
        chatGainHigh = number(p, "chatGainHigh", 0.5f);
        buttonText = colour(p, "buttonTextColour", 0xFFF0C8);
        buttonOffText = colour(p, "buttonOffTextColour", 0xC8C8C8);
        buttonOffBack = bmlstyle.Settings.colour(p, "buttonOffBackColour", 0xFF463C); // a face tint, not text
        joinBorder = colour(p, "joinBorderColour", 0x3CDC3C);
        withdrawBorder = colour(p, "withdrawBorderColour", 0xEB3228);
        borderWidth = Math.max(0, Math.min(6, integer(p, "borderWidth", 2)));
        joinIds = p.getProperty("joinIds", "join").trim().toLowerCase(Locale.ENGLISH);
        withdrawIds = p.getProperty("withdrawIds", "withdraw").trim().toLowerCase(Locale.ENGLISH);
        okIds = p.getProperty("okIds", "ok").trim().toLowerCase(Locale.ENGLISH);
        ready = colour(p, "readyColour", 0xEB3C32);
        eventGood = colour(p, "eventGoodColour", 0x5ADC5A);
        god = colour(p, "godColour", 0xEB3C32);
        java.util.Map<String, Integer> gm = new java.util.HashMap<>();
        for (String e : p.getProperty("godColours", GOD_COLOURS).split(";")) {
            int eq = e.indexOf('=');
            if (eq <= 0) continue;
            int c = bmlstyle.Settings.readable(bmlstyle.Settings.parseColour(e.substring(eq + 1).trim()));
            if (c >= 0) gm.put(e.substring(0, eq).trim().toLowerCase(Locale.ENGLISH), c);
        }
        gods = gm;
        warning = colour(p, "warningColour", 0xFF5A46);
        List<String> a = new ArrayList<>();
        for (String s : p.getProperty("altNames", "").split(",")) if (!s.trim().isEmpty()) a.add(s.trim());
        alts = a;
        font = null; // font settings removed: a custom font made the text disappear (19 Dec)
    }

    static void reload() {
        Properties p = bmlstyle.Settings.read(new File("mods", "sermonstyle.properties"));
        if (p != null) load(p);
    }

    private static String strip(String s) {
        s = s == null ? "" : s.trim();
        return s.startsWith(":") ? s.substring(1) : s;
    }

    /** your colour, an alt's colour, or -1 */
    /** you and your alts first, then the player's BML Style group colour, else -1 */
    static int displayColour(String name) {
        int c = nameColour(name);
        if (c >= 0 || name == null) return c;
        try { return bmlstyle.BmlStyle.groupColour(name.trim()); } catch (Throwable t) { return -1; }
    }

    static int nameColour(String name) {
        if (name == null) return -1;
        String n = name.trim();
        if (n.isEmpty()) return -1;
        if (n.equalsIgnoreCase(bmlstyle.BmlStyle.me())) return me;
        for (String a : alts) if (n.equalsIgnoreCase(a)) return alt;
        return -1;
    }

    /** gain colour: lowest of the range gainBottom, highest gainTop, between a straight blend (or via the middle colour) */
    static int gainColour(float v, float low, float high) {
        float t = high <= low ? 1f : (v - low) / (high - low);
        t = Math.max(0f, Math.min(1f, t));
        if (!gainViaYellow) return bmlstyle.BmlStyle.blend(gainBottom, gainTop, t);
        return t < 0.5f ? bmlstyle.BmlStyle.blend(gainBottom, gainMiddle, t * 2) : bmlstyle.BmlStyle.blend(gainMiddle, gainTop, (t - 0.5f) * 2);
    }

    static boolean idIn(String id, String list) {
        if (id == null || id.isEmpty()) return false;
        String i = id.toLowerCase(Locale.ENGLISH);
        for (String s : list.split(",")) if (!s.trim().isEmpty() && i.startsWith(s.trim())) return true;
        return false;
    }
}
