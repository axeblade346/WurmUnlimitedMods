/*
 * PlayerGroups - a client-side player name and alt manager for Wurm Unlimited.
 */
package bmlstyle;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Player groups: one or more mains and their alts, each person's mains sharing a main colour and alts sharing an
 * alt colour. Stored on your computer only, in mods/playergroups/groups.txt, one line per group:
 * <pre>Main1, Main2 = MAINHEX, ALTHEX : Alt1, Alt2, Alt3</pre>
 * Other mods: {@link BmlStyle#groupColour(String)} gives a name's colour.
 */
public final class Groups {

    public static final class Group {
        public String main;
        public final List<String> mains = new ArrayList<>();
        public int mainRgb, altRgb;
        public final List<String> alts = new ArrayList<>();
        Group(String main, int m, int a) { this.main = main; mains.add(main); mainRgb = m; altRgb = a; }
    }

    /** colour pairs offered for new groups (main, alt); chosen to stay clear of the colours mods already use */
    public static final int[][] PAIRS = {
            {0x40D2BE, 0x96EBDE}, {0xFF6EB4, 0xFFAFD7}, {0xFF9632, 0xFFC88C}, {0x5AAAFF, 0xA5D2FF},
            {0xAAE63C, 0xD2F596}, {0xFF7864, 0xFFB4A5}, {0x6EE696, 0xAFF5C8}, {0xE69678, 0xF5C8B4},
            {0xDCB4FF, 0xEBD7FF}, {0xFFE650, 0xFFF0A0}, {0x50C8FF, 0xA0E1FF}, {0xFF5096, 0xFFA0C3}};

    static final File FILE = new File("mods" + File.separator + "playergroups", "groups.txt");
    private static final File LEGACY_FILE = new File("mods" + File.separator + "bmlstyle", "groups.txt");

    private static final Map<String, Group> groups = new LinkedHashMap<>();
    private static volatile Map<String, Group> byName = Collections.emptyMap();
    private static volatile Map<String, Integer> colours = Collections.emptyMap();
    private static volatile Pattern names;
    /** players seen in Local (and chat senders), newest kept */
    private static final Set<String> local = ConcurrentHashMap.newKeySet();
    private static final Set<String> seen = ConcurrentHashMap.newKeySet();

    private Groups() { }

    // ---------------- reading and saving ----------------

    public static synchronized void load() {
        groups.clear();
        File source = FILE;
        if (!FILE.exists() && LEGACY_FILE.isFile()) {
            try {
                Files.createDirectories(FILE.getParentFile().toPath());
                Files.copy(LEGACY_FILE.toPath(), FILE.toPath());
            } catch (IOException e) {
                BmlStyle.logger.log(Level.WARNING, "Could not migrate legacy groups.txt; loading it from its old location", e);
                source = LEGACY_FILE;
            }
        }
        if (source.isFile()) {
            try {
                for (String line : Files.readAllLines(source.toPath(), StandardCharsets.UTF_8)) {
                    line = line.trim();
                    if (line.isEmpty() || line.startsWith("#")) continue;
                    int eq = line.indexOf('=');
                    if (eq <= 0) continue;
                    String[] listedMains = line.substring(0, eq).split(",");
                    String main = listedMains.length == 0 ? "" : clean(listedMains[0]);
                    String rest = line.substring(eq + 1);
                    String cols = rest, alts = "";
                    int colon = rest.indexOf(':');
                    if (colon >= 0) { cols = rest.substring(0, colon); alts = rest.substring(colon + 1); }
                    String[] c = cols.split(",");
                    int[] pair = PAIRS[groups.size() % PAIRS.length];
                    int m = c.length > 0 ? hex(c[0], pair[0]) : pair[0];
                    int a = c.length > 1 ? hex(c[1], pair[1]) : pair[1];
                    if (main.isEmpty()) continue;
                    Group g = new Group(main, m, a);
                    for (int i = 1; i < listedMains.length; i++) {
                        String alias = clean(listedMains[i]);
                        if (!alias.isEmpty() && !contains(g.mains, alias)) g.mains.add(alias);
                    }
                    for (String s : alts.split(",")) { s = clean(s); if (!s.isEmpty() && !s.equalsIgnoreCase(main)) g.alts.add(s); }
                    groups.put(key(main), g);
                }
            } catch (IOException e) {
                BmlStyle.logger.log(Level.WARNING, "groups.txt", e);
            }
        }
        rebuild();
    }

    public static synchronized boolean save() {
        StringBuilder sb = new StringBuilder();
        sb.append("# PlayerGroups: mains share MAIN colour; alts share ALT colour. Main1, Main2 = MAINHEX, ALTHEX : alt, alt, ...\n");
        sb.append("# Colours as HEX (RRGGBB). Edit here or in game (console: playergroups). After editing here: playergroups reload\n");
        for (Group g : groups.values()) {
            sb.append(String.join(", ", g.mains)).append(" = ").append(String.format("%06X", g.mainRgb)).append(", ")
                    .append(String.format("%06X", g.altRgb)).append(" : ").append(String.join(", ", g.alts)).append('\n');
        }
        try {
            FILE.getParentFile().mkdirs();
            Files.write(FILE.toPath(), sb.toString().getBytes(StandardCharsets.UTF_8));
            return true;
        } catch (IOException e) {
            BmlStyle.logger.log(Level.WARNING, "groups.txt", e);
            return false;
        }
    }

    private static String clean(String s) {
        s = s.trim().replaceAll("[^A-Za-z]", "");
        if (s.isEmpty()) return s;
        return Character.toUpperCase(s.charAt(0)) + s.substring(1).toLowerCase(Locale.ROOT);
    }

    private static int hex(String s, int def) {
        int c = Settings.parseColour(s.trim());
        return c < 0 ? def : c;
    }

    private static String key(String name) { return name.toLowerCase(Locale.ROOT); }

    /** recolour table and name pattern after any change */
    private static void rebuild() {
        Map<String, Integer> c = new ConcurrentHashMap<>();
        Map<String, Group> namesToGroups = new ConcurrentHashMap<>();
        List<String> all = new ArrayList<>();
        for (Group g : groups.values()) {
            for (String main : g.mains) {
                c.put(key(main), g.mainRgb);
                namesToGroups.put(key(main), g);
                all.add(main);
            }
            for (String a : g.alts) {
                c.put(key(a), g.altRgb);
                namesToGroups.put(key(a), g);
                all.add(a);
            }
        }
        colours = c;
        byName = namesToGroups;
        if (all.isEmpty()) { names = null; return; }
        all.sort((x, y) -> y.length() - x.length());
        StringBuilder sb = new StringBuilder("(?<![A-Za-z])(?:");
        for (int i = 0; i < all.size(); i++) { if (i > 0) sb.append('|'); sb.append(Pattern.quote(all.get(i))); }
        sb.append(")(?![A-Za-z])");
        names = Pattern.compile(sb.toString());
    }

    // ---------------- reading groups ----------------

    /** a name's group colour, or -1 */
    public static int colour(String name) {
        if (name == null) return -1;
        Integer c = colours.get(key(name.trim()));
        return c == null ? -1 : c;
    }

    public static synchronized List<Group> all() { return new ArrayList<>(groups.values()); }

    public static synchronized Group get(String main) { return main == null ? null : byName.get(key(clean(main))); }

    /** the group a name is in (as main or alt), or null */
    public static synchronized Group groupOf(String name) {
        return name == null ? null : byName.get(key(clean(name)));
    }

    /** paint group names in a line; null when none is in it */
    static List<ChatPiece> paint(String text, int base) {
        Pattern p = names;
        if (p == null || text == null) return null;
        Matcher m = p.matcher(text);
        ChatPiece.Painter pt = null;
        while (m.find()) {
            if (pt == null) pt = ChatPiece.painter(text, base);
            pt.paint(m.start(), m.end(), colour(m.group()));
        }
        return pt == null ? null : pt.pieces();
    }

    /** [start, end, rgb] of each group name in a text */
    static List<int[]> find(String text) {
        Pattern p = names;
        List<int[]> out = new ArrayList<>();
        if (p == null || text == null) return out;
        Matcher m = p.matcher(text);
        while (m.find()) out.add(new int[]{m.start(), m.end(), colour(m.group())});
        return out;
    }

    // ---------------- changing groups ----------------

    /** creates a group when the name is not already assigned */
    public static synchronized Group addMain(String name) {
        String n = clean(name);
        if (n.isEmpty()) return null;
        if (byName.containsKey(key(n))) return null;
        int[] pair = freePair();
        Group g = new Group(n, pair[0], pair[1]);
        groups.put(key(n), g);
        rebuild();
        return g;
    }

    /** add another main alias to an existing person's group */
    public static synchronized boolean addMainAlias(String main, String name) {
        Group g = get(main);
        String n = clean(name);
        if (g == null || n.isEmpty() || byName.containsKey(key(n))) return false;
        g.mains.add(n);
        rebuild();
        return true;
    }

    /** adds an alt when the name is not already assigned */
    public static synchronized boolean addAlt(String main, String name) {
        Group g = get(main);
        String n = clean(name);
        if (g == null || n.isEmpty() || byName.containsKey(key(n))) return false;
        g.alts.add(n);
        rebuild();
        return true;
    }

    /** takes one name out of a group; its last main removes the whole group */
    public static synchronized boolean removeName(String name) {
        String k = key(clean(name));
        Group g = byName.get(k);
        if (g == null) return false;
        if (contains(g.mains, clean(name))) {
            g.mains.removeIf(a -> key(a).equals(k));
            if (g.mains.isEmpty()) groups.remove(key(g.main));
            else if (key(g.main).equals(k)) {
                String oldKey = key(g.main);
                g.main = g.mains.get(0);
                groups.remove(oldKey);
                groups.put(key(g.main), g);
            }
        } else {
            g.alts.removeIf(a -> key(a).equals(k));
        }
        boolean changed = true;
        if (changed) rebuild();
        return changed;
    }

    public static synchronized void setColours(String main, int m, int a) {
        Group g = get(main);
        if (g == null) return;
        if (m >= 0) g.mainRgb = m;
        if (a >= 0) g.altRgb = a;
        rebuild();
    }

    private static int[] freePair() {
        outer:
        for (int[] p : PAIRS) {
            for (Group g : groups.values()) if (g.mainRgb == p[0]) continue outer;
            return p;
        }
        return PAIRS[groups.size() % PAIRS.length];
    }


    /** imports an alt list (main first), refusing to alter any name already assigned to a group */
    public static synchronized String importNames(List<String> names) {
        List<String> clean = new ArrayList<>();
        for (String n : names) { String c = clean(n); if (!c.isEmpty() && !clean.contains(c)) clean.add(c); }
        if (clean.isEmpty()) return "No names found.";
        for (String n : clean) {
            Group existing = groupOf(n);
            if (existing != null) return duplicateMessage(n, existing);
        }
        Group g = addMain(clean.get(0));
        if (g == null) return "Could not create a group.";
        int added = 0;
        for (int i = 1; i < clean.size(); i++) if (addAlt(g.main, clean.get(i))) added++;
        rebuild();
        if (!save()) return "Names were imported, but the local groups file could not be saved.";
        return added == 0 ? "Nothing new for " + g.main + "." : added + " name" + (added == 1 ? "" : "s") + " added to the group of " + g.main + ".";
    }

    public static synchronized String duplicateMessage(String name, Group g) {
        if (g == null) return name + " is already listed.";
        return name + " is already listed. Mains: " + String.join(", ", g.mains) + " ("
                + String.format("%06X", g.mainRgb) + "); alts: "
                + (g.alts.isEmpty() ? "none" : String.join(", ", g.alts)) + " ("
                + String.format("%06X", g.altRgb) + ").";
    }

    private static boolean contains(List<String> values, String name) {
        for (String value : values) if (value.equalsIgnoreCase(name)) return true;
        return false;
    }

    public static boolean isMyCharacter(String name) {
        if (name == null || name.trim().isEmpty()) return false;
        String current = BmlStyle.me();
        if (name.equalsIgnoreCase(current)) return true;
        Group own = groupOf(current);
        return own != null && groupOf(name) == own;
    }

    // ---------------- who is around ----------------

    public static void localAdded(String name) { if (name != null && !name.isEmpty()) { local.add(name); seen.add(name); } }

    public static void localRemoved(String name) { if (name != null) local.remove(name); }

    public static void localCleared() { local.clear(); }

    static void seen(String name) { if (name != null && name.length() > 1 && seen.size() < 5000) seen.add(name); }

    /** players in Local now, sorted */
    public static List<String> local() { return new ArrayList<>(new TreeSet<>(local)); }

    /** names seen this session (Local and chat) that look like a group's names and are in no group */
    public static List<String> suggestions(Group g) {
        List<String> out = new ArrayList<>();
        if (g == null) return out;
        List<String> mine = new ArrayList<>(g.alts);
        mine.addAll(g.mains);
        for (String s : new TreeSet<>(seen)) {
            if (colour(s) >= 0) continue;
            for (String n : mine) {
                if (alike(s, n)) { out.add(s); break; }
            }
        }
        return out;
    }

    /** same first 4 letters, or at most 2 letters different for names of 5 letters or more */
    static boolean alike(String a, String b) {
        String x = a.toLowerCase(Locale.ROOT), y = b.toLowerCase(Locale.ROOT);
        if (x.length() >= 4 && y.length() >= 4 && x.regionMatches(0, y, 0, 4)) return true;
        return x.length() >= 5 && y.length() >= 5 && distance(x, y) <= 2;
    }

    private static int distance(String a, String b) {
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int c = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + c);
            }
            int[] t = prev; prev = cur; cur = t;
        }
        return prev[b.length()];
    }
}
