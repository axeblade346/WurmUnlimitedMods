/*
 * BML Style - a shared client library for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package bmlstyle;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * BML Style: one place that restyles server BML windows and chat lines, for any mod to hook into.
 *
 * For mod makers (your mod's .properties needs sharedClassLoader=true, and BML Style must be installed):
 * <pre>
 *   public void init() {
 *       bmlstyle.BmlStyle.register(new MyRule());        // a bmlstyle.BmlRule for your windows
 *       bmlstyle.BmlStyle.registerChat(new MyChatRule()); // a bmlstyle.ChatRule for chat lines
 *   }
 * </pre>
 * Only how things are drawn changes; the server gets exactly the same answers as without the mod.
 * Plain Java only in this class (no game classes), so it is safe to use from any mod at any time.
 */
public final class BmlStyle {

    public static final String VERSION = "1.6.1";
    static final Logger logger = Logger.getLogger("BmlStyle");
    public static final Settings settings = new Settings();

    private static final List<BmlRule> rules = new CopyOnWriteArrayList<>();
    private static final List<ChatRule> chatRules = new CopyOnWriteArrayList<>();
    private static final List<NameColourProvider> nameColourProviders = new CopyOnWriteArrayList<>();
    private static final List<ChatDecorator> chatDecorators = new CopyOnWriteArrayList<>();
    private static final BmlRule GENERAL = new BmlRule() {
        @Override public boolean claims(String title, String bml) { return true; }
        @Override public FontSpec font() { return null; } // font settings removed in 1.2: a custom font made the text disappear
    };
    private static final java.util.regex.Pattern URL = java.util.regex.Pattern.compile("https?://[^\\s\"'<>{}]+[^\\s\"'<>{}.,;:!?)]");
    private static final java.util.regex.Pattern COMMAND = java.util.regex.Pattern.compile("\\btype\\s+(/[A-Za-z]{2,20})\\b");
    private static List<ExtraButton> pendingExtras;

    private static BmlRule building;
    private static String buildingTitle = "";
    private static volatile String me = "";

    private BmlStyle() { }

    // ---------------- for other mods ----------------

    /** add a window rule (rules registered first are asked first) */
    public static void register(BmlRule rule) { if (rule != null && !rules.contains(rule)) rules.add(rule); }

    public static void unregister(BmlRule rule) { rules.remove(rule); }

    /** add a chat rule */
    public static void registerChat(ChatRule rule) { if (rule != null && !chatRules.contains(rule)) chatRules.add(rule); }

    public static void unregisterChat(ChatRule rule) { chatRules.remove(rule); }

    private static final List<Runnable> reloadListeners = new CopyOnWriteArrayList<>();

    /** run after "bmlstyle reload" (e.g. read your own settings again); the console command reloads all */
    public static void onReload(Runnable r) { if (r != null) reloadListeners.add(r); }

    static void reloaded() {
        for (Runnable r : reloadListeners) {
            try { r.run(); } catch (Throwable t) { logger.log(Level.WARNING, "reload listener", t); }
        }
        try { Class.forName("com.wurmonline.client.renderer.gui.BmlStyleGui").getMethod("settingsChanged").invoke(null); } catch (Throwable ignored) { }
    }

    /** the name of the character you are playing ("" until the game has told it) */
    public static String me() { return me; }

    /** colour helpers: 0xRRGGBB from parts, and a straight blend (t 0..1) */
    public static int rgb(int r, int g, int b) { return (r << 16) | (g << 8) | b; }

    public static int blend(int from, int to, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int r = Math.round(((from >> 16) & 255) + (((to >> 16) & 255) - ((from >> 16) & 255)) * t);
        int g = Math.round(((from >> 8) & 255) + (((to >> 8) & 255) - ((from >> 8) & 255)) * t);
        int b = Math.round((from & 255) + ((to & 255) - (from & 255)) * t);
        return rgb(r, g, b);
    }

    // ---------------- used by BML Style's own hooks ----------------

    public static void setMe(String name) { if (name != null && !name.isEmpty()) me = name; }

    /** start of a server window: which rule styles it; returns the BML to use */
    public static String begin(String title, String bml) {
        building = null;
        buildingTitle = title == null ? "" : title;
        if (!settings.enabled || bml == null) return bml;
        try {
            for (BmlRule r : rules) {
                if (r.claims(buildingTitle, bml)) { building = r; break; }
            }
            if (building == null && settings.allWindows && !skipped(buildingTitle)) building = GENERAL;
            String d = settings.dumpBml;
            if ("all".equals(d) || ("styled".equals(d) && building != null && building != GENERAL)) dump(buildingTitle, bml);
            if (building != null) {
                bml = building.rewrite(buildingTitle, bml);
                List<ExtraButton> x = building.extraButtons(buildingTitle, bml);
                pendingExtras = new java.util.ArrayList<>();
                if (x != null) pendingExtras.addAll(x);
                pendingExtras.addAll(helpers(bml));
            }
        } catch (Throwable t) {
            logger.log(Level.WARNING, "BML Style: a rule failed on window '" + title + "'", t);
            building = null;
        }
        return bml;
    }

    public static void end() { building = null; pendingExtras = null; }

    /** the extra buttons for the window being built (taken once) */
    public static List<ExtraButton> takeExtras() {
        List<ExtraButton> x = pendingExtras;
        pendingExtras = null;
        return x;
    }

    /** link and command buttons for any styled window (linkButtons / commandButtons in bmlstyle.properties) */
    private static List<ExtraButton> helpers(String bml) {
        List<ExtraButton> out = new java.util.ArrayList<>();
        java.util.Set<String> seen = new java.util.LinkedHashSet<>();
        if (settings.linkButtons) {
            java.util.regex.Matcher m = URL.matcher(bml);
            while (m.find() && seen.size() < 2) seen.add(m.group());
            for (String u : seen) {
                out.add(ExtraButton.openLink("Open " + shortLink(u), u));
                if (settings.copyLinkButtons) out.add(ExtraButton.copyText(seen.size() > 1 ? "Copy " + shortLink(u) : "Copy link", u));
            }
        }
        if (settings.commandButtons) {
            java.util.regex.Matcher m = COMMAND.matcher(bml);
            java.util.Set<String> cmds = new java.util.LinkedHashSet<>();
            while (m.find() && cmds.size() < 2) cmds.add(m.group(1));
            for (String c : cmds) out.add(ExtraButton.chatCommand("Send " + c, c).withBorder(0x3CDC3C));
        }
        return out;
    }

    private static String shortLink(String u) {
        String s = u.replaceFirst("^https?://", "").replaceFirst("^www\\.", "");
        int i = s.indexOf('/');
        return i > 0 ? s.substring(0, i) : s;
    }

    /** a line in the game's Event tab (only the player sees it) */
    public static void say(String text) { gui("say", text); }

    /** a chat command (e.g. /voted) sent to the server exactly as if typed */
    public static void sendCommand(String command) { gui("sendCommand", command); }

    private static void gui(String method, String arg) {
        try {
            Class.forName("com.wurmonline.client.renderer.gui.BmlStyleGui").getMethod(method, String.class).invoke(null, arg);
        } catch (Throwable t) {
            logger.log(Level.WARNING, "BML Style: " + method + " failed", t);
        }
    }

    public static BmlRule building() { return building; }

    public static boolean active() { return building != null; }

    /** before a tag is read */
    public static void tag(org.w3c.dom.Element e) {
        if (building == null || e == null) return;
        try {
            BmlTag t = new BmlTag(e, buildingTitle);
            String n = t.name();
            if (("text".equals(n) || "label".equals(n)) && t.attr("color").isEmpty()) {
                String s = t.text();
                if (settings.linkButtons && URL.matcher(s).find()) t.setColour(settings.linkColour);
                else if (settings.commandButtons && COMMAND.matcher(s).find()) t.setColour(settings.commandColour);
                else {
                    int c = nameColour("window", s.trim());
                    if (c >= 0) t.setColour(c);
                }
            }
            building.tag(t);
        } catch (Throwable t) { logger.log(Level.FINE, "rule tag", t); }
    }

    /** null: the game's own button */
    public static ButtonLook button(String id, String text) {
        if (building == null || !settings.buttons) return null;
        try { return building.button(id == null ? "" : id, text == null ? "" : text); } catch (Throwable t) { return null; }
    }

    public static FontSpec windowFont() {
        if (building == null) return null;
        try { return building.font(); } catch (Throwable t) { return null; }
    }

    private static boolean skipped(String title) {
        for (String s : settings.skipTitles) if (title.contains(s)) return true;
        return false;
    }

    // ---------------- chat ----------------

    public static String tabName(String context) {
        if (context == null) return "";
        return context.startsWith(":") ? context.substring(1) : context;
    }

    /** true when the window being built wants its time labels counted down */
    public static boolean liveTimers() {
        try { return building != null && building.liveTimers(buildingTitle); } catch (Throwable t) { return false; }
    }

    private static final java.util.regex.Pattern TIME = java.util.regex.Pattern.compile(
            "^\\s*(?:(\\d+) hours?)?(?:\\s*(?:and|,)?\\s*)?(?:(\\d+) minutes?)?\\s*$");

    /** minutes in a time text such as "1 hour and 2 minutes", or -1 when it is not one */
    public static int minutesOf(String text) {
        if (text == null) return -1;
        java.util.regex.Matcher m = TIME.matcher(text);
        if (!m.matches() || (m.group(1) == null && m.group(2) == null)) return -1;
        int h = m.group(1) == null ? 0 : Integer.parseInt(m.group(1));
        int mi = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
        return h * 60 + mi;
    }

    /** a time in minutes written the way the server writes it */
    public static String timeText(int minutes) {
        if (minutes <= 0) return "now";
        int h = minutes / 60, m = minutes % 60;
        String hs = h == 1 ? "1 hour" : h + " hours", ms = m == 1 ? "1 minute" : m + " minutes";
        if (h == 0) return ms;
        if (m == 0) return hs;
        return hs + " and " + ms;
    }

    // ---------------- optional name and chat extensions ----------------

    public static void registerNameColourProvider(NameColourProvider provider) {
        if (provider != null && !nameColourProviders.contains(provider)) nameColourProviders.add(provider);
    }

    public static void unregisterNameColourProvider(NameColourProvider provider) {
        nameColourProviders.remove(provider);
    }

    public static void registerChatDecorator(ChatDecorator decorator) {
        if (decorator != null && !chatDecorators.contains(decorator)) chatDecorators.add(decorator);
    }

    public static void unregisterChatDecorator(ChatDecorator decorator) {
        chatDecorators.remove(decorator);
    }

    public static int nameColour(String context, String name) {
        if (name == null) return -1;
        for (NameColourProvider provider : nameColourProviders) {
            try {
                int c = provider.colour(tabName(context), name);
                if (c >= 0) return c;
            } catch (RuntimeException e) {
                logger.log(Level.FINE, "name colour provider", e);
            }
        }
        return -1;
    }

    public static List<int[]> nameRanges(String context, String text) {
        if (text == null) return java.util.Collections.emptyList();
        for (NameColourProvider provider : nameColourProviders) {
            try {
                List<int[]> found = provider.find(tabName(context), text);
                if (found != null && !found.isEmpty()) return found;
            } catch (RuntimeException e) {
                logger.log(Level.FINE, "name range provider", e);
            }
        }
        return java.util.Collections.emptyList();
    }

    /** Compatibility entry point for mods written against BML Style 1.1. */
    public static int groupColour(String name) { return nameColour("chat", name); }

    /** Compatibility entry point for mods written against BML Style 1.1. */
    public static float[] groupListColour(String name) {
        int c = nameColour("list", name);
        if (c >= 0) c = Settings.readable(c); // the player lists have no backing: dark colours are lightened
        return c < 0 ? null : new float[]{((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f};
    }

    /** opens the optional PlayerGroups window when that separate mod is installed */
    public static void openGroups() {
        try {
            Class.forName("com.wurmonline.client.renderer.gui.PlayerGroupsGui").getMethod("openGroups").invoke(null);
        } catch (ClassNotFoundException e) {
            logger.fine("PlayerGroups is not installed");
        } catch (Throwable t) {
            logger.log(Level.WARNING, "Could not open PlayerGroups", t);
        }
    }

    private static final java.util.regex.Pattern SENDER = java.util.regex.Pattern.compile("^(?:\\[[0-9:]+\\] )?<([A-Z][a-z]{1,30})>");

    /** a chat line with the line's own colour as base: rules first, then optional decorators */
    public static List<ChatPiece> chat(String context, String text, int base) {
        if (text != null) {
            java.util.regex.Matcher m = SENDER.matcher(text);
            if (m.find()) rememberName(m.group(1));
        }
        List<ChatPiece> p = chat(context, text);
        if (text == null) return p;
        String tab = tabName(context);
        for (ChatDecorator decorator : chatDecorators) {
            try {
                List<ChatPiece> decorated = decorator.line(tab, text, p, base);
                if (decorated != null) p = decorated;
            } catch (RuntimeException e) {
                logger.log(Level.FINE, "chat decorator", e);
            }
        }
        return p;
    }

    private static void rememberName(String name) {
        for (NameColourProvider provider : nameColourProviders) {
            try { provider.seen(name); } catch (RuntimeException e) { logger.log(Level.FINE, "name observer", e); }
        }
    }

    /** [start, end, rgb] of provider names in a text */
    public static List<int[]> groupNames(String text) {
        return nameRanges("chat", text);
    }

    /** Apply optional decorators to a line that has already been split into coloured segments. */
    public static List<com.wurmonline.shared.util.MulticolorLineSegment> decorateSegments(
            String context, List<com.wurmonline.shared.util.MulticolorLineSegment> segments) {
        if (segments == null) return null;
        List<com.wurmonline.shared.util.MulticolorLineSegment> current = segments;
        boolean changed = false;
        for (ChatDecorator decorator : chatDecorators) {
            try {
                List<com.wurmonline.shared.util.MulticolorLineSegment> decorated =
                        decorator.segments(tabName(context), current);
                if (decorated != null) { current = decorated; changed = true; }
            } catch (RuntimeException e) {
                logger.log(Level.FINE, "chat segment decorator", e);
            }
        }
        return changed ? current : null;
    }

    private static final java.util.regex.Pattern LOGIN = java.util.regex.Pattern.compile(
            "^(\\[\\d\\d:\\d\\d:\\d\\d\\] )?([A-Z][a-z]{1,30}) (has logged in|is logged in on [A-Za-z0-9 ]+)\\.\\s*$");
    private static final java.util.regex.Pattern LOST = java.util.regex.Pattern.compile(
            "^(\\[\\d\\d:\\d\\d:\\d\\d\\] )?([A-Z][a-z]{1,30}) (lost link)\\.\\s*$");
    private static final java.util.regex.Pattern LEFT = java.util.regex.Pattern.compile(
            "^(\\[\\d\\d:\\d\\d:\\d\\d\\] )?([A-Z][a-z]{1,30}) (left the world|has logged out|is logged out)\\.?\\s*$");

    /** "X has logged in." green, "X lost link." yellow, "X left the world." red; the name in its group colour */
    static List<ChatPiece> loginLine(String text) {
        if (!settings.loginColours || text == null) return null;
        java.util.regex.Matcher m;
        int c;
        if ((m = LOGIN.matcher(text)).matches()) c = settings.loginColour;
        else if ((m = LOST.matcher(text)).matches()) c = settings.lostLinkColour;
        else if ((m = LEFT.matcher(text)).matches()) c = settings.leftColour;
        else return null;
        ChatPiece.Painter p = ChatPiece.painter(text, c);
        int g = nameColour("chat", m.group(2));
        if (g >= 0) p.paint(m.start(2), m.end(2), g);
        return p.pieces();
    }

    /** the coloured pieces for a chat line, or null to leave it */
    public static List<ChatPiece> chat(String context, String text) {
        if (!settings.enabled || text == null) return null;
        String tab = tabName(context);
        if (!"CA HELP".equalsIgnoreCase(tab.trim())) {
            try { List<ChatPiece> l = loginLine(text); if (l != null) return l; } catch (Throwable t) { logger.log(Level.FINE, "login line", t); }
        }
        for (ChatRule r : chatRules) {
            try {
                List<ChatPiece> p = r.line(tab, text);
                if (p != null && !p.isEmpty()) return p;
            } catch (Throwable t) {
                logger.log(Level.FINE, "chat rule", t);
            }
        }
        return null;
    }

    public static FontSpec chatFont(String context) {
        String tab = tabName(context);
        for (ChatRule r : chatRules) {
            try { FontSpec f = r.font(tab); if (f != null) return f; } catch (Throwable ignored) { }
        }
        return null;
    }

    public static boolean keepBright(String context) {
        String tab = tabName(context);
        for (ChatRule r : chatRules) {
            try { if (r.keepBright(tab)) return true; } catch (Throwable ignored) { }
        }
        return false;
    }

    // ---------------- colour codes for chat (the game's chat colours are a small numbered table) ----------------

    static final int FIRST = 40, LAST = 127;
    private static final float[][] PALETTE = new float[128][];
    private static final Map<Integer, Integer> codeOf = new HashMap<>();
    private static int next = FIRST;

    /** a chat colour code for 0xRRGGBB (colours are rounded a little so the 88 free codes last) */
    public static synchronized byte code(int rgb) {
        int q = Settings.readable(rgb & 0xFFFFFF) & 0xF8F8F8 | 0x040404;
        Integer c = codeOf.get(q);
        if (c != null) return (byte) (int) c;
        if (next > LAST) {
            // all codes are in use: never reuse one (lines already shown would change colour), take the nearest
            int best = FIRST, bd = Integer.MAX_VALUE;
            for (Map.Entry<Integer, Integer> e : codeOf.entrySet()) {
                int k = e.getKey();
                int dr = ((k >> 16) & 255) - ((q >> 16) & 255), dg = ((k >> 8) & 255) - ((q >> 8) & 255), db = (k & 255) - (q & 255);
                int d = dr * dr + dg * dg + db * db;
                if (d < bd) { bd = d; best = e.getValue(); }
            }
            return (byte) best;
        }
        int use = next++;
        codeOf.put(q, use);
        PALETTE[use] = new float[]{((q >> 16) & 255) / 255f, ((q >> 8) & 255) / 255f, (q & 255) / 255f};
        return (byte) use;
    }

    /** answers the game's colour table for our codes; null leaves the game's own colours */
    private static final float[] WHITE = {1f, 1f, 1f};

    /**
     * Colour for a chat colour code. Our own codes come from the palette. With noBlackChat, black (1) and codes the
     * game does not know (it draws those black, e.g. codes a server sends that the client has no colour for) are
     * drawn white instead, so no chat text is ever black.
     */
    public static float[] palette(byte code) {
        float[] c = code >= FIRST && code <= LAST ? PALETTE[code] : null;
        if (c != null) return c;
        Settings s = settings;
        if (s != null && s.noBlackChat && (code == 1 || code < 0 || (code > 21 && code != 100 && code != 101))) return WHITE;
        return null;
    }

    // ---------------- saving windows (for mod makers) ----------------

    private static void dump(String title, String bml) {
        try {
            File dir = new File("mods" + File.separator + "bmlstyle" + File.separator + "bml-dump");
            if (!dir.isDirectory() && !dir.mkdirs()) return;
            String safe = title.replaceAll("[^A-Za-z0-9 _.-]", "_").trim();
            if (safe.isEmpty()) safe = "untitled";
            if (safe.length() > 60) safe = safe.substring(0, 60);
            String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
            try (Writer w = new OutputStreamWriter(new FileOutputStream(new File(dir, safe + "-" + stamp + ".bml")), StandardCharsets.UTF_8)) {
                w.write("<!-- title: " + title + " -->\n");
                w.write(bml);
            }
        } catch (Exception e) {
            logger.log(Level.FINE, "Could not save a BML dump", e);
        }
    }
}
