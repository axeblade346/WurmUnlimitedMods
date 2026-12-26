/*
 * Self Help - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package selfhelp;

import com.wurmonline.client.renderer.gui.HeadsUpDisplay;
import com.wurmonline.client.renderer.gui.SelfHelpGui;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.logging.Level;

/** The mod's working parts: the sheet, the commands, the chat lines and the CA Help queue. */
public final class SelfHelp {

    private SelfHelp() { }

    private static volatile Sheet sheet;
    private static HeadsUpDisplay hud;
    private static final ConcurrentLinkedQueue<Runnable> later = new ConcurrentLinkedQueue<>();
    private static final ArrayDeque<String> caQueue = new ArrayDeque<>();
    private static String caTabName;
    private static long nextCaSend, helpLinesAt;
    private static String helpTab;
    private static volatile boolean busy;
    public static volatile String status = "Help sheet not loaded yet";
    public static volatile boolean statusOk;
    private static boolean checkedAtLogin;

    public static Sheet sheet() {
        if (sheet == null) {
            synchronized (SelfHelp.class) {
                if (sheet == null) sheet = Sheet.loadLocal();
            }
            if (!sheet.isEmpty()) status = "Local copy: version " + sheet.version() + ", " + sheet.entries.size() + " entries";
        }
        return sheet;
    }

    /** run on the game thread (next HUD tick) */
    static void later(Runnable r) { later.add(r); }

    // ============================================================================ hooks
    public static void hudInit(Object h) {
        if (!Settings.enabled) return;
        try {
            hud = (HeadsUpDisplay) h;
            sheet();
            SelfHelpGui.attach(hud);
        } catch (Throwable t) {
            SelfHelpMod.logger.log(Level.WARNING, "Could not add the Self Help window", t);
        }
    }

    public static void tick() {
        Runnable r;
        while ((r = later.poll()) != null) {
            try { r.run(); } catch (Throwable t) { SelfHelpMod.logger.log(Level.WARNING, "Self Help", t); }
        }
        if (!Settings.enabled || hud == null) return;
        long now = System.currentTimeMillis();
        if (!checkedAtLogin && Settings.checkAtLogin && playerName() != null) {
            checkedAtLogin = true;
            refresh(false);
        }
        if (helpLinesAt != 0 && now >= helpLinesAt) {
            helpLinesAt = 0;
            for (String l : helpText()) SelfHelpGui.lineToTab(hud, helpTab, l, Settings.linkColour);
        }
        if (!caQueue.isEmpty() && now >= nextCaSend) {
            String line = caQueue.poll();
            if (!SelfHelpGui.sendToTab(hud, caTabName, line)) {
                caQueue.clear();
                chat("Could not send to " + Settings.caTab + " (is the tab still open?)", Settings.cannotColour);
            }
            nextCaSend = now + Settings.caDelayMs;
        }
    }

    /** from the game's chat input: true = the mod used the line */
    public static boolean chatInput(String text) {
        if (!Settings.enabled || text == null) return false;
        String t = text.trim();
        String low = t.toLowerCase(Locale.ROOT);
        if (low.equals("/help") || low.startsWith("/help ")) {
            if (Settings.helpLines) {
                helpTab = SelfHelpGui.activeTabName(hud);
                helpLinesAt = System.currentTimeMillis() + 1500;   // after the server's own /help list
            }
            return false;
        }
        String rest;
        if (low.equals("/sh") || low.startsWith("/sh ")) rest = t.substring(3);
        else if (low.equals("/selfhelp") || low.startsWith("/selfhelp ")) rest = t.substring(9);
        else return false;
        command(rest.trim(), true);
        return true;
    }

    public static boolean consoleInput(String input) {
        if (input == null) return false;
        String t = input.trim();
        String low = t.toLowerCase(Locale.ROOT);
        String rest;
        if (low.equals("sh") || low.startsWith("sh ")) rest = t.substring(2);
        else if (low.equals("selfhelp") || low.startsWith("selfhelp ")) rest = t.substring(8);
        else return false;
        command(rest.trim(), false);
        return true;
    }

    // ============================================================================ commands
    public static void command(String rest, boolean fromChat) {
        String low = rest.toLowerCase(Locale.ROOT);
        String[] p = rest.split("\\s+", 2);
        String cmd = p[0].toLowerCase(Locale.ROOT);
        String arg = p.length > 1 ? p[1].trim() : "";
        if (rest.isEmpty() || low.equals("window") || low.equals("gui")) {
            if (!SelfHelpGui.toggle()) say("Self Help window : not ready (log in first)");
            return;
        }
        switch (cmd) {
            case "refresh": case "update":
                refresh(true);
                return;
            case "help": case "?":
                for (String l : helpText()) chat(l, Settings.linkColour);
                return;
            case "status":
                chat(status, Settings.dimColour);
                chat("Sheet : " + Settings.sheetUrl, Settings.dimColour);
                if (Settings.caTester(playerName())) chat("CA test mode is on for " + playerName() + " (turn it off with caTest=false in selfhelp.properties)", Settings.cannotColour);
                return;
            case "list": case "menu": case "keywords":
                for (String l : keywordList()) chat(l, Settings.linkColour);
                SelfHelpGui.showListIfOpen();
                return;
            case "sheet":
                chat("Self Help sheet: " + Settings.sheetUrl, Settings.linkColour);
                WikiFix.open(Settings.sheetUrl);
                return;
            case "ca":
                if (!Settings.caSend) { chat("Sending to " + Settings.caTab + " is turned off. Copy the lines from the Self Help tab and paste them instead.", Settings.dimColour); return; }
                if (arg.isEmpty()) { chat("/sh ca <keyword> : send the answer to " + Settings.caTab, Settings.dimColour); return; }
                Entry e = pick(arg, true);
                if (e != null) sendToCa(e, false);
                return;
            case "wiki":
                if (arg.isEmpty()) { chat("/sh wiki <name> : open the Wurmpedia page", Settings.dimColour); return; }
                WikiFix.resolve(arg, r -> {
                    chat("Opening " + (r[0] != null ? "Wurmpedia: " + r[0] : "a Wurmpedia search for " + arg), Settings.dimColour);
                    WikiFix.open(r[1]);
                });
                return;
            case "wikiclear":
                WikiFix.clearCache();
                say("Wiki answers forgotten (mods/selfhelp/wiki-cache.properties)");
                return;
            default:
                lookUp(rest);
        }
    }

    /** /sh list, /sh menu: every keyword players can see (Show = Y), one line per category, cut to the chat limit */
    public static List<String> keywordList() {
        java.util.TreeMap<String, java.util.TreeSet<String>> byCat = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        int n = 0;
        for (Entry e : sheet().entries) {
            if (!e.show || e.keyword.isEmpty()) continue;
            String c = e.category.isEmpty() ? "Other" : e.category;
            if (byCat.computeIfAbsent(c, k -> new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER)).add(e.keyword)) n++;
        }
        List<String> out = new ArrayList<>();
        out.add("Self Help keywords (" + n + "). Type /sh <keyword> to look one up:");
        for (Map.Entry<String, java.util.TreeSet<String>> c : byCat.entrySet())
            out.addAll(split(c.getKey() + ": " + String.join(", ", c.getValue()), Settings.chatLimit));
        return out;
    }

    /** /sh <keyword>: a short answer in the chat tab, or the wiki when the sheet has none */
    static void lookUp(String query) {
        Entry e = pick(query, true);
        if (e == null) return;
        chatEntry(e);
        SelfHelpGui.showIfOpen(e);
    }

    /** the one entry for a query; prints "did you mean" or the wiki fallback when there is not exactly one */
    static Entry pick(String query, boolean talk) {
        List<Entry> f = sheet().find(query);
        if (f.size() == 1) return f.get(0);
        if (!talk) return null;
        if (f.size() > 1) {
            Entry exact = sheet().byKeyword(query);
            if (exact != null) return exact;
            List<String> names = new ArrayList<>();
            for (int i = 0; i < f.size() && i < 8; i++) names.add(f.get(i).keyword);
            chat("Several Self Help entries match \"" + query + "\". Did you mean: " + String.join(", ", names) + "?", Settings.textColour);
            return null;
        }
        List<Entry> close = sheet().suggest(query, 3);
        if (!close.isEmpty()) {
            List<String> names = new ArrayList<>();
            for (Entry c : close) names.add(c.keyword);
            chat("No Self Help entry for \"" + query + "\". Did you mean: " + String.join(", ", names) + "?", Settings.textColour);
            chat("Type /sh " + close.get(0).keyword + " to see it.", Settings.dimColour);
            return null;
        }
        chat("No Self Help entry for \"" + query + "\".", Settings.textColour);
        WikiFix.resolve(query, r -> {
            if (r[0] != null) chat("Wurm wiki: " + r[0] + "  " + r[1], Settings.linkColour);
            else chat("Wurm wiki search: " + r[1], Settings.linkColour);
            chat("/sh wiki " + query + " opens it in your web browser.", Settings.dimColour);
        });
        return null;
    }

    static void chatEntry(Entry e) {
        chat(e.keyword + ": " + (e.summary.isEmpty() ? "(no summary yet)" : e.summary), Settings.titleColour);
        String get = joined(e.section("How to get one"));
        if (!get.isEmpty()) chat("Get: " + get, Settings.headingColour);
        String use = joined(e.section("How to use it"));
        if (!use.isEmpty()) chat("Use: " + use, Settings.textColour);
        String no = joined(e.section("It cannot"));
        if (!no.isEmpty()) chat("Cannot: " + no, Settings.cannotColour);
        if (!e.seeAlso.isEmpty()) chat("See also: " + String.join(", ", e.seeAlso), Settings.linkColour);
        for (String[] l : e.links) chat(l[0] + ": " + l[1], Settings.linkColour);
        chat("Type /sh with no word to open the full Self Help window.", Settings.dimColour);
    }

    /** a cell's lines as one sentence run: "A. B. C." */
    static String joined(String cell) {
        StringBuilder b = new StringBuilder();
        for (String l : Entry.lines(cell)) {
            if (b.length() > 0) b.append(' ');
            b.append(l);
            if (!l.matches(".*[.!?:)]$")) b.append('.');
        }
        return b.toString();
    }

    // ============================================================================ CA Help
    /** null when allowed, else why not */
    public static String caRefusal() {
        String me = playerName();
        if (me == null) return "log in first";
        if (!Settings.caTester(me) && !sheet().trusted(me)) {
            Boolean h = sheet().helper(me);
            if (h == null) return me + " is not on the Helpers or Trusted tab of the Self Help sheet";
            if (!h) return me + " may not send to CA Help (Helpers tab)";
        }
        caTabName = SelfHelpGui.findTab(hud, Settings.caTab);
        if (caTabName == null) return "you have no " + Settings.caTab + " chat tab";
        return null;
    }

    public static boolean caAllowed() { return caRefusal() == null; }

    /** the answer as sections; each section starts a new chat line */
    static List<String> caSections(Entry e, boolean shortOnly) {
        List<String> out = new ArrayList<>();
        out.add(e.keyword + ": " + (e.summary.isEmpty() ? "" : e.summary));
        if (!shortOnly) {
            String get = joined(e.section("How to get one"));
            if (!get.isEmpty()) out.add("Get: " + get);
            String use = joined(e.section("How to use it"));
            if (!use.isEmpty()) out.add("Use: " + use);
            String no = joined(e.section("It cannot"));
            if (!no.isEmpty()) out.add("Cannot: " + no);
        }
        if (shortOnly) { if (!e.links.isEmpty()) out.add("More: " + e.links.get(0)[1]); }
        else for (String[] l : e.links) out.add(l[0].equals(l[1]) ? "More: " + l[1] : l[0] + ": " + l[1]);
        return out;
    }

    /** cut at a space before the game's chat limit; plain characters only */
    static List<String> split(String text, int limit) {
        String t = Ascii.plain(text).replaceAll("\\s+", " ").trim();
        List<String> out = new ArrayList<>();
        while (t.length() > limit) {
            int parts = (t.length() + limit - 1) / limit;          // even pieces, so no tiny last line
            int target = (t.length() + parts - 1) / parts;
            int cut = t.lastIndexOf(' ', Math.min(limit, target + 20));
            if (cut < target / 2) cut = t.lastIndexOf(' ', limit);
            if (cut < limit / 2) cut = limit;
            out.add(t.substring(0, cut).trim());
            t = t.substring(cut).trim();
        }
        if (!t.isEmpty()) out.add(t);
        return out;
    }

    public static List<String> caPreview(Entry e, boolean shortOnly) {
        // each line becomes "[SELFHELP] 3/8 text": the prefix counts towards the chat limit
        String pre = Settings.caPrefix.isEmpty() ? "" : Settings.caPrefix + " ";
        List<String> parts = new ArrayList<>();
        for (String sec : caSections(e, shortOnly)) parts.addAll(split(sec, Math.max(40, Settings.chatLimit - pre.length() - 6)));
        List<String> out = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) out.add(pre + (i + 1) + "/" + parts.size() + " " + parts.get(i));
        return out;
    }

    public static void sendToCa(Entry e, boolean shortOnly) {
        if (!Settings.caSend) { chat("Sending to " + Settings.caTab + " is turned off. Copy the lines from the Self Help tab and paste them instead.", Settings.dimColour); return; }
        String no = caRefusal();
        if (no != null) { chat("CA Help : " + no, Settings.cannotColour); return; }
        if (!caQueue.isEmpty()) { chat("CA Help : still sending the last answer", Settings.cannotColour); return; }
        String me = playerName();
        if (sheet().trusted(me) && sheet().helper(me) == null && !Settings.caTester(me))
            chat("You are a Trusted player [TP], not staff: please only answer in CA Help when no staff are there.", Settings.dimColour);
        caQueue.addAll(caPreview(e, shortOnly));
        nextCaSend = 0;
    }

    // ============================================================================ the sheet
    /** download in the background; keep the new copy when it differs from the local one */
    public static void refresh(boolean byHand) {
        if (busy) { if (byHand) chat("Self Help : already checking the sheet", Settings.dimColour); return; }
        busy = true;
        if (byHand) chat("Self Help : checking the sheet...", Settings.dimColour);
        Thread t = new Thread(() -> {
            String msg;
            boolean ok = false;
            try {
                Sheet got = Sheet.download(Settings.sheetUrl);
                Sheet old = sheet();
                String when = new SimpleDateFormat("HH:mm", Locale.ENGLISH).format(new Date());
                if (got.sameAs(old)) {
                    msg = "Sheet version " + got.version() + " checked at " + when + " : up to date (" + got.entries.size() + " entries)";
                } else {
                    got.saveLocal();
                    sheet = got;
                    msg = "Sheet version " + got.version() + " downloaded at " + when + " : updated (" + got.entries.size() + " entries)";
                }
                String by = got.info.getOrDefault("updated by", "");
                String on = got.info.getOrDefault("updated", "");
                if (!on.isEmpty()) msg += ", last edited " + on + (by.isEmpty() ? "" : " by " + by);
                ok = true;
            } catch (IOException e) {
                Sheet s = sheet();
                msg = "Could not check the sheet (" + e.getMessage() + ")"
                        + (s.isEmpty() ? "; no local copy yet" : "; using the local copy, version " + s.version());
            } catch (Throwable e) {
                SelfHelpMod.logger.log(Level.WARNING, "Self Help download", e);
                msg = "Could not check the sheet (" + e + ")";
            }
            final String m = msg;
            final boolean good = ok;
            later(() -> {
                busy = false;
                status = m;
                statusOk = good;
                if (byHand) chat(m, good ? Settings.okColour : Settings.cannotColour);
                SelfHelpGui.sheetChanged();
            });
        }, "SelfHelp download");
        t.setDaemon(true);
        t.start();
    }

    static List<String> helpText() {
        List<String> l = new ArrayList<>();
        l.add("/sh <keyword> or /selfhelp <keyword> : look up a game topic in the Self Help sheet (falls back to the Wurm wiki)");
        l.add("/sh : open or close the Self Help window");
        l.add("/sh list or /sh menu : list every keyword, by category");
        l.add("/sh refresh : check the Google Sheet now and download it if it changed");
        l.add("/sh sheet : open the Self Help sheet in your web browser");
        if (hud != null && Settings.caSend && caAllowed()) l.add("/sh ca <keyword> : send the answer to " + Settings.caTab);
        return l;
    }

    // ============================================================================ output
    static String playerName() {
        try { return hud.getWorld().getPlayer().getPlayerName(); } catch (Throwable t) { return null; }
    }

    /** a line in the Self Help chat tab (plain characters only) */
    public static void chat(String text, float[] c) {
        if (hud == null) { say(text); return; }
        // the game cuts chat lines at 200 letters, and 200 is also the most you can paste into the chat box,
        // so long lines are split at a space and each piece can be copied and pasted on its own
        for (String piece : split(text, Settings.chatLimit)) SelfHelpGui.lineToTab(hud, Settings.chatTab, piece, c);
    }

    /** a console line */
    static void say(String message) {
        try {
            HeadsUpDisplay h = hud != null ? hud : org.gotti.wurmunlimited.modsupport.ModClient.getHeadsUpDisplay();
            if (h != null) { h.consoleOutput(message); return; }
        } catch (Throwable t) { /* fall through */ }
        System.out.println("[SelfHelp] " + message);
    }
}
