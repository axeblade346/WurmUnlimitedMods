/*
 * BML Style - a shared client library for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package bmlstyle;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

/** bmlstyle.properties. Plain Java only (used early, and from inside the game's colour table). */
public final class Settings {

    public volatile boolean enabled = true;
    public volatile boolean allWindows = true;
    public volatile boolean buttons = true;
    public volatile int buttonText = 0xFFF0C8, buttonOffText = 0xC8C8C8, buttonOffFace = 0xFF463C;
    public volatile boolean linkButtons = true, copyLinkButtons = false, commandButtons = true;
    public volatile int linkColour = 0x78BEFF, commandColour = 0xFFC83C;
    public volatile String fontName = "";
    public volatile int fontSize = 0;
    public volatile boolean fontBold = false;
    public volatile String dumpBml = "off";
    public volatile boolean loginColours = true;
    /** chat pieces in black (code 1) or in a colour code the game does not know (which it draws black) are drawn white */
    public volatile boolean noBlackChat = true;
    /** lines with SkloGraphics emoji codes stay one colour so the emoji show as pictures */
    public volatile boolean emojiLines = true;
    public volatile int loginColour = 0x78E678, lostLinkColour = 0xFFE65A, leftColour = 0xFF6E5A;
    public volatile List<String> skipTitles = new ArrayList<>();
    public volatile int generation = 0;

    void load(Properties p) {
        enabled = bool(p, "enabled", true);
        allWindows = bool(p, "allWindows", true);
        buttons = bool(p, "buttons", true);
        buttonText = colour(p, "buttonTextColour", 0xFFF0C8);
        buttonOffText = colour(p, "buttonOffTextColour", 0xC8C8C8);
        buttonOffFace = colour(p, "buttonOffBackColour", 0xFF463C);
        linkButtons = bool(p, "linkButtons", true);
        commandButtons = bool(p, "commandButtons", true);
        copyLinkButtons = bool(p, "copyLinkButtons", false);
        linkColour = colour(p, "linkColour", 0x78BEFF);
        commandColour = colour(p, "commandColour", 0xFFC83C);
        fontName = p.getProperty("fontName", "").trim();
        fontSize = integer(p, "fontSize", 0);
        fontBold = bool(p, "fontBold", false);
        loginColours = bool(p, "loginColours", true);
        noBlackChat = bool(p, "noBlackChat", true);
        emojiLines = bool(p, "emojiLines", true);
        loginColour = colour(p, "loginColour", 0x78E678);
        lostLinkColour = colour(p, "lostLinkColour", 0xFFE65A);
        leftColour = colour(p, "leftColour", 0xFF6E5A);
        dumpBml = p.getProperty("dumpBml", "off").trim().toLowerCase(Locale.ENGLISH);
        List<String> s = new ArrayList<>();
        for (String t : p.getProperty("skipTitles", "").split(",")) if (!t.trim().isEmpty()) s.add(t.trim());
        skipTitles = s;
        generation++;
    }

    boolean reload() {
        Properties p = read(new File("mods", "bmlstyle.properties"));
        if (p == null) return false;
        load(p);
        return true;
    }

    /** reads a properties file, null when it cannot */
    public static Properties read(File f) {
        Properties p = new Properties();
        try (InputStream in = new FileInputStream(f)) {
            p.load(in);
            return p;
        } catch (Exception e) {
            return null;
        }
    }

    /** #HEX_Colour, HEX_Colour or R,G,B to 0xRRGGBB; -1 when not a colour */
    public static int parseColour(String s) {
        if (s == null) return -1;
        s = s.trim();
        try {
            if (s.contains(",")) {
                String[] v = s.split(",");
                if (v.length != 3) return -1;
                int r = c255(v[0]), g = c255(v[1]), b = c255(v[2]);
                return (r << 16) | (g << 8) | b;
            }
            if (s.startsWith("#")) s = s.substring(1);
            if (s.length() != 6) return -1;
            return Integer.parseInt(s, 16);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    public static int colour(Properties p, String key, int def) {
        int c = parseColour(p.getProperty(key));
        return c < 0 ? def : c;
    }

    private static int c255(String s) {
        int v = Integer.parseInt(s.trim());
        if (v < 0 || v > 255) throw new NumberFormatException();
        return v;
    }

    public static boolean bool(Properties p, String k, boolean d) {
        String v = p.getProperty(k);
        return v == null ? d : Boolean.parseBoolean(v.trim());
    }

    public static int integer(Properties p, String k, int d) {
        try { return Integer.parseInt(p.getProperty(k, "" + d).trim()); } catch (NumberFormatException e) { return d; }
    }

    public static float number(Properties p, String k, float d) {
        try { return Float.parseFloat(p.getProperty(k, "" + d).trim()); } catch (NumberFormatException e) { return d; }
    }

    /**
     * a text colour made light enough to read on the dark skin: black, brown and other dark colours are lifted
     * towards white (light colours are kept as they are)
     */
    public static int readable(int rgb) {
        if (rgb < 0) return rgb;
        int r0 = (rgb >> 16) & 255, g0 = (rgb >> 8) & 255, b0 = rgb & 255;
        for (int i = 0; i <= 20; i++) {
            double t = i / 20.0;
            int r = (int) Math.round(r0 + (255 - r0) * t), g = (int) Math.round(g0 + (255 - g0) * t), b = (int) Math.round(b0 + (255 - b0) * t);
            // dark (black, brown, navy, dark grey...): brightest channel under 190, or too little light overall
            if (Math.max(r, Math.max(g, b)) >= 190 && 0.299 * r + 0.587 * g + 0.114 * b >= 95) return (r << 16) | (g << 8) | b;
        }
        return 0xFFFFFF;
    }
}
