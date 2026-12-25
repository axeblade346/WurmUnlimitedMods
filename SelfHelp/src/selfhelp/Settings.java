/*
 * Self Help - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package selfhelp;

import java.util.Properties;

/** The settings from mods/selfhelp.properties. Colours as #HEX_Colour, HEX_Colour or R,G,B. */
public final class Settings {

    private Settings() { }

    public static boolean enabled = true;
    /** a Google Sheet link (any link with /d/<id>/ in it), or your own address with {tab} where the tab name goes */
    public static String sheetUrl = "https://docs.google.com/spreadsheets/d/1LvXdqIqLiJyYxxIorGI_DttQrPGFlaU52Opc8N1tct8/edit?usp=sharing";
    public static boolean checkAtLogin = true;
    public static String chatTab = "Self Help";
    public static String caTab = "CA HELP";
    public static int caDelayMs = 2000;
    /** CA test mode: lets the names in caTestNames use CA Help mode without being on the Helpers tab. For testing only. */
    /** Send to CA Help buttons and /sh ca. Off: sending did not reach CA Help in the 25 Dec 2026 test, so the
     *  code stays but nothing offers it. The window still shows the answer as lines to copy and paste. */
    public static boolean caSend = false;
    /** put in front of every CA Help line (with its number), so others see it came from Self Help; empty = none */
    public static String caPrefix = "[SELFHELP]";
    public static boolean caTest = false;
    /** comma separated character names for caTest (case does not matter) */
    public static String caTestNames = "";
    public static int chatLimit = 200;
    public static boolean wikiFix = true;
    public static String wikiSite = "https://www.wurmpedia.com";
    public static boolean helpLines = true;

    public static float[] titleColour = rgb("255,200,80");
    public static float[] headingColour = rgb("230,170,90");
    public static float[] textColour = rgb("230,225,210");
    public static float[] dimColour = rgb("160,155,140");
    public static float[] linkColour = rgb("110,180,255");
    public static float[] cannotColour = rgb("235,90,80");
    public static float[] okColour = rgb("90,220,90");

    static void load(Properties p) {
        enabled = bool(p, "enabled", enabled);
        sheetUrl = str(p, "sheetUrl", sheetUrl);
        checkAtLogin = bool(p, "checkAtLogin", checkAtLogin);
        chatTab = str(p, "chatTab", chatTab);
        caTab = str(p, "caTab", caTab);
        caSend = bool(p, "caSend", caSend);
        caPrefix = p.getProperty("caPrefix", caPrefix).trim();
        caTest = bool(p, "caTest", caTest);
        caTestNames = p.getProperty("caTestNames", caTestNames).trim();
        caDelayMs = Math.max(1000, num(p, "caDelayMs", caDelayMs));
        chatLimit = Math.max(60, Math.min(200, num(p, "chatLimit", chatLimit)));
        wikiFix = bool(p, "wikiFix", wikiFix);
        wikiSite = str(p, "wikiSite", wikiSite).replaceAll("/+$", "");
        helpLines = bool(p, "helpLines", helpLines);
        titleColour = colour(p, "titleColour", titleColour);
        headingColour = colour(p, "headingColour", headingColour);
        textColour = colour(p, "textColour", textColour);
        dimColour = colour(p, "dimColour", dimColour);
        linkColour = colour(p, "linkColour", linkColour);
        cannotColour = colour(p, "cannotColour", cannotColour);
        okColour = colour(p, "okColour", okColour);
    }

    /** true when CA test mode is on and this name is in caTestNames */
    public static boolean caTester(String name) {
        if (!caTest || name == null) return false;
        for (String n : caTestNames.split(",")) if (n.trim().equalsIgnoreCase(name.trim())) return true;
        return false;
    }

    private static String str(Properties p, String k, String d) {
        String v = p.getProperty(k);
        return v == null || v.trim().isEmpty() ? d : v.trim();
    }

    private static boolean bool(Properties p, String k, boolean d) {
        String v = p.getProperty(k);
        return v == null ? d : Boolean.parseBoolean(v.trim());
    }

    private static int num(Properties p, String k, int d) {
        try { return Integer.parseInt(p.getProperty(k, "").trim()); } catch (Exception e) { return d; }
    }

    private static float[] colour(Properties p, String k, float[] d) {
        String v = p.getProperty(k);
        if (v == null) return d;
        float[] c = rgb(v);
        if (c == null) {
            SelfHelpMod.logger.warning(k + " : not a colour (use #HEX_Colour, HEX_Colour or R,G,B)");
            return d;
        }
        return c;
    }

    /** "#FF8800", "FF8800" or "255,136,0" to 0..1 floats; null if it is not a colour */
    static float[] rgb(String s) {
        s = s.trim();
        try {
            if (s.contains(",")) {
                String[] a = s.split(",");
                if (a.length != 3) return null;
                return new float[]{Integer.parseInt(a[0].trim()) / 255f, Integer.parseInt(a[1].trim()) / 255f, Integer.parseInt(a[2].trim()) / 255f};
            }
            if (s.startsWith("#")) s = s.substring(1);
            if (s.length() != 6) return null;
            int v = Integer.parseInt(s, 16);
            return new float[]{((v >> 16) & 255) / 255f, ((v >> 8) & 255) / 255f, (v & 255) / 255f};
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
