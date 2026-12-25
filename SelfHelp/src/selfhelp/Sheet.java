/*
 * Self Help - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package selfhelp;

import java.io.File;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The Self Help sheet: tabs Info, Entries, Wiki names, Helpers and Trusted, each read as CSV. The local copy lives in
 * mods/selfhelp/sheet/&lt;tab&gt;.csv. Row 1 holds the column names, row 2 the column help text (skipped).
 */
public final class Sheet {

    static final String[] TABS = {"Info", "Entries", "Wiki names", "Helpers", "Trusted"};
    /** a column each tab must have, so a wrong or missing tab is never taken for the right one */
    private static final String[] MUST = {"Setting", "Keyword", "Game sends", "Name", "Added by"};
    static final File DIR = new File("mods/selfhelp/sheet");

    final Map<String, String> info = new LinkedHashMap<>();
    public final List<Entry> entries = new ArrayList<>();
    final Map<String, String> wikiNames = new HashMap<>();
    final Map<String, boolean[]> helpers = new HashMap<>();   // lower-case name -> {canSend}
    /** Trusted players [TP]: normal players (NOT staff) that staff let send entries to CA Help. Lower-case names. */
    final java.util.Set<String> trusted = new java.util.HashSet<>();
    final Map<String, String> raw = new LinkedHashMap<>();   // tab -> csv text

    public String version() { return info.getOrDefault("version", "?").replaceAll("\\.0+$", ""); }

    public boolean isEmpty() { return entries.isEmpty(); }

    // ======================================================================== loading
    static Sheet fromTexts(Map<String, String> texts) {
        Sheet s = new Sheet();
        for (int t = 0; t < TABS.length; t++) {
            String csv = texts.get(TABS[t]);
            if (csv == null) continue;
            s.raw.put(TABS[t], csv);
            List<Map<String, String>> rows = rows(csv);
            switch (t) {
                case 0:
                    for (Map<String, String> r : rows) {
                        String k = r.getOrDefault("setting", "").trim();
                        if (!k.isEmpty()) s.info.put(k.toLowerCase(Locale.ROOT), r.getOrDefault("value", "").trim());
                    }
                    break;
                case 1:
                    for (Map<String, String> r : rows) {
                        Entry e = Entry.of(r);
                        if (e != null) s.entries.add(e);
                    }
                    break;
                case 2:
                    for (Map<String, String> r : rows) {
                        String from = WikiFix.key(r.getOrDefault("game sends", ""));
                        String to = r.getOrDefault("right wiki page", "").trim();
                        if (!from.isEmpty() && !to.isEmpty()) s.wikiNames.put(from, to);
                    }
                    break;
                case 4:
                    for (Map<String, String> r : rows) {
                        String n = r.getOrDefault("name", "").trim();
                        if (!n.isEmpty() && !n.contains(" ")) s.trusted.add(n.toLowerCase(Locale.ROOT));
                    }
                    break;
                default:
                    for (Map<String, String> r : rows) {
                        String n = r.getOrDefault("name", "").trim();
                        if (n.isEmpty() || n.contains(" ")) continue;
                        s.helpers.put(n.toLowerCase(Locale.ROOT), new boolean[]{yes(r.getOrDefault("can send to ca help", "Y"))});
                    }
            }
        }
        return s;
    }

    static boolean yes(String v) {
        v = v.trim().toLowerCase(Locale.ROOT);
        return v.isEmpty() || v.startsWith("y") || v.equals("true") || v.equals("1");
    }

    /** the local copy, or an empty sheet */
    static Sheet loadLocal() {
        Map<String, String> texts = new HashMap<>();
        for (String t : TABS) {
            File f = new File(DIR, t + ".csv");
            if (!f.isFile()) continue;
            try { texts.put(t, new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)); }
            catch (IOException e) { SelfHelpMod.logger.warning("Could not read " + f + " : " + e.getMessage()); }
        }
        return fromTexts(texts);
    }

    void saveLocal() throws IOException {
        if (!DIR.isDirectory() && !DIR.mkdirs()) throw new IOException("could not make " + DIR);
        for (Map.Entry<String, String> e : raw.entrySet()) {
            File tmp = new File(DIR, e.getKey() + ".csv.new");
            Files.write(tmp.toPath(), e.getValue().getBytes(StandardCharsets.UTF_8));
            File f = new File(DIR, e.getKey() + ".csv");
            if (f.exists() && !f.delete()) throw new IOException("could not replace " + f);
            if (!tmp.renameTo(f)) throw new IOException("could not write " + f);
        }
    }

    // ======================================================================== downloading
    private static final Pattern GOOGLE_ID = Pattern.compile("docs\\.google\\.com/spreadsheets/d/([A-Za-z0-9_-]{20,})");

    static String tabUrl(String sheetUrl, String tab) throws IOException {
        String enc = URLEncoder.encode(tab, "UTF-8").replace("+", "%20");
        Matcher m = GOOGLE_ID.matcher(sheetUrl);
        if (m.find()) return "https://docs.google.com/spreadsheets/d/" + m.group(1) + "/gviz/tq?tqx=out:csv&headers=1&sheet=" + enc;
        if (sheetUrl.contains("{tab}")) return sheetUrl.replace("{tab}", enc);
        throw new IOException("sheetUrl is not a Google Sheet link and has no {tab} in it");
    }

    /** downloads every tab; Entries must work, the others may be missing */
    static Sheet download(String sheetUrl) throws IOException {
        Map<String, String> texts = new HashMap<>();
        for (int t = 0; t < TABS.length; t++) {
            String csv;
            try {
                csv = Net.get(tabUrl(sheetUrl, TABS[t]));
            } catch (IOException e) {
                if (t == 1) throw e;
                continue;
            }
            String head = csv.trim();
            if (head.startsWith("<") || head.startsWith("/*") || head.startsWith("google.visualization")) {
                if (t == 1) throw new IOException("the sheet is not shared (Share > Anyone with the link > Viewer)");
                continue;
            }
            List<List<String>> table = parse(csv);
            if (table.isEmpty() || !hasColumn(table.get(0), MUST[t])) {
                // Google answers a missing tab with the first tab, so check the columns
                if (t == 1) throw new IOException("the Entries tab was not found (no Keyword column)");
                continue;
            }
            texts.put(TABS[t], csv);
        }
        return fromTexts(texts);
    }

    private static boolean hasColumn(List<String> header, String name) {
        for (String h : header) if (h.trim().equalsIgnoreCase(name)) return true;
        return false;
    }

    boolean sameAs(Sheet o) { return o != null && raw.equals(o.raw); }

    // ======================================================================== CSV
    /** rows as column-name (lower case) to value; row 2 (the column help text) is skipped */
    static List<Map<String, String>> rows(String csv) {
        List<List<String>> t = parse(csv);
        if (t.isEmpty()) return Collections.emptyList();
        List<String> head = new ArrayList<>();
        for (String h : t.get(0)) head.add(h.trim().toLowerCase(Locale.ROOT));
        List<Map<String, String>> out = new ArrayList<>();
        for (int i = 1; i < t.size(); i++) {
            List<String> r = t.get(i);
            Map<String, String> m = new HashMap<>();
            boolean any = false;
            for (int c = 0; c < head.size() && c < r.size(); c++) {
                m.put(head.get(c), r.get(c));
                if (!r.get(c).trim().isEmpty()) any = true;
            }
            if (!any) continue;
            if (i == 1 && looksLikeHelpRow(m)) continue;
            out.add(m);
        }
        return out;
    }

    private static boolean looksLikeHelpRow(Map<String, String> m) {
        String a = m.getOrDefault("id", m.getOrDefault("setting", m.getOrDefault("name", m.getOrDefault("game sends", ""))));
        String l = a.toLowerCase(Locale.ROOT);
        return l.startsWith("unique code") || l.startsWith("character name") || l.startsWith("what the h key") || l.startsWith("setting");
    }

    /** RFC 4180 CSV: quotes, doubled quotes, new lines inside quotes */
    static List<List<String>> parse(String s) {
        List<List<String>> out = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean q = false;
        int i = 0, n = s.length();
        if (n > 0 && s.charAt(0) == '\uFEFF') i = 1;
        for (; i < n; i++) {
            char c = s.charAt(i);
            if (q) {
                if (c == '"') {
                    if (i + 1 < n && s.charAt(i + 1) == '"') { cell.append('"'); i++; }
                    else q = false;
                } else cell.append(c);
            } else if (c == '"') {
                q = true;
            } else if (c == ',') {
                row.add(cell.toString()); cell.setLength(0);
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < n && s.charAt(i + 1) == '\n') i++;
                row.add(cell.toString()); cell.setLength(0);
                out.add(row); row = new ArrayList<>();
            } else cell.append(c);
        }
        if (cell.length() > 0 || !row.isEmpty()) { row.add(cell.toString()); out.add(row); }
        return out;
    }

    // ======================================================================== finding
    static String norm(String s) {
        return Ascii.plain(s).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]+", " ").replaceAll("\\s+", " ").trim();
    }

    /** exact keyword or alias first; then names that start with, then contain the words */
    public List<Entry> find(String query) {
        String q = norm(query);
        List<Entry> out = new ArrayList<>();
        if (q.isEmpty()) return out;
        for (Entry e : entries) if (e.show && e.names().contains(q)) { out.add(e); return out; }
        for (Entry e : entries) {
            if (!e.show) continue;
            for (String n : e.names()) if (n.startsWith(q)) { out.add(e); break; }
        }
        if (!out.isEmpty()) return out;
        String[] words = q.split(" ");
        for (Entry e : entries) {
            if (!e.show) continue;
            outer:
            for (String n : e.names()) {
                for (String w : words) if (w.length() >= 3 && !(" " + n + " ").contains(" " + w)) continue outer;
                out.add(e);
                break;
            }
        }
        return out;
    }

    public Entry byKeyword(String k) {
        String q = norm(k);
        for (Entry e : entries) if (norm(e.keyword).equals(q)) return e;
        List<Entry> f = find(k);
        return f.size() == 1 ? f.get(0) : null;
    }

    /** on the Trusted tab: a normal player, not staff */
    boolean trusted(String name) {
        return name != null && trusted.contains(name.toLowerCase(Locale.ROOT));
    }

    /** null = not on the Helpers tab; else whether they may send to CA Help */
    Boolean helper(String name) {
        if (name == null) return null;
        boolean[] b = helpers.get(name.toLowerCase(Locale.ROOT));
        return b == null ? null : b[0];
    }
}
