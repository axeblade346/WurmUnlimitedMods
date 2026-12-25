package bmlstyle;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Local staff ranks synchronized from the approved public roster source. */
final class StaffRoster {

    static final String SOURCE_URL = "https://sklotopolis.freeforums.net/thread/48/staff-list?page=1&scrollTo=259";
    private static final File FILE = new File("mods" + File.separator + "playergroups", "staff-roster.txt");
    private static final Logger LOG = Logger.getLogger("PlayerGroups");
    private static final Map<String, Entry> APPROVED = new LinkedHashMap<>();
    private static volatile String status = "No approved local staff roster is loaded.";
    private static final Pattern TAGGED_NAME = Pattern.compile("\\[([^\\]]+)\\]<([A-Za-z][A-Za-z'-]{0,29})");
    private static final Pattern HEX_COLOUR = Pattern.compile("#([0-9a-fA-F]{6})");
    private static final Pattern FONT = Pattern.compile("(?is)<font\\b([^>]*)>(.*?)</font>");
    private static final Pattern FONT_COLOUR = Pattern.compile("(?i)\\bcolor\\s*=\\s*[\"']#?([0-9a-f]{6})[\"']");
    private static final Pattern TABLE = Pattern.compile("(?is)<table\\b[^>]*>(.*?)</table>");
    private static final Pattern ROW = Pattern.compile("(?is)<tr\\b[^>]*>(.*?)</tr>");
    private static final Pattern CELL = Pattern.compile("(?is)<td\\b[^>]*>(.*?)</td>");
    private static final Pattern NAME = Pattern.compile("[A-Za-z][A-Za-z'-]{0,29}");
    private static final int OWNER_COLOUR = 0xE10808;
    private static final int HEAD_GM_COLOUR = 0xFE8C06;
    private static final int DEV_COLOUR = 0x1979E6;
    private static final int EVENT_MANAGER_COLOUR = 0xED84F4;
    private static final int ARCH_GM_COLOUR = 0xFEE506;
    private static final int CM_CA_COLOUR = 0x499715;
    private static final int COORDINATOR_COLOUR = 0x00FFF0;

    private static final class ForumCell {
        final String text;
        final List<String> names;
        final int colour;
        ForumCell(String text, List<String> names, int colour) {
            this.text = text;
            this.names = names;
            this.colour = colour;
        }
    }

    private static final class ForumLine {
        final List<String> names;
        final int colour;
        ForumLine(List<String> names, int colour) {
            this.names = names;
            this.colour = colour;
        }
    }

    enum Rank {
        TRUSTED("TP", 5), PR("PR", 10), EVENT_COORDINATOR("EC", 10), CM("CM", 20), CA("CA", 30), GM("GM", 40),
        ARCH("ARCH", 50), DEV("Dev", 60), HEAD_GM("Head GM", 70), OWNER("Owner", 80);
        final String label;
        final int priority;
        Rank(String label, int priority) { this.label = label; this.priority = priority; }
    }

    static final class Entry {
        final String name;
        final Rank rank;
        final int colour;
        Entry(String name, Rank rank, int colour) {
            this.name = name;
            this.rank = rank;
            this.colour = colour;
        }
    }

    static final class RankedName {
        final int start, end;
        final Rank rank;
        final int colour;
        RankedName(int start, int end, Rank rank, int colour) {
            this.start = start;
            this.end = end;
            this.rank = rank;
            this.colour = colour;
        }
    }

    private StaffRoster() { }

    static synchronized void loadApproved() {
        APPROVED.clear();
        if (!FILE.isFile()) {
            status = "The approved local staff roster file is missing.";
            return;
        }
        try (InputStream in = new FileInputStream(FILE)) {
            byte[] bytes = readLimited(in, 256 * 1024);
            parseApproved(new String(bytes, StandardCharsets.UTF_8), APPROVED);
            status = APPROVED.isEmpty()
                    ? "The approved local staff roster contains no names."
                    : APPROVED.size() + " approved staff names loaded locally.";
        } catch (Exception e) {
            status = "Could not read the local staff roster: " + e.getMessage();
            LOG.log(Level.WARNING, status, e);
        }
    }

    static void parseApproved(String text, Map<String, Entry> target) {
        int sectionColour = -1;
        Map<String, Integer> overrides = new LinkedHashMap<>();
        for (String line : text.split("\\r?\\n")) {
            String s = line.trim();
            if (s.isEmpty()) continue;
            if (s.startsWith("#")) {
                if (s.regionMatches(true, 0, "# Colors:", 0, 9)) {
                    overrides.clear();
                    String[] definitions = s.substring(9).split(";");
                    for (String definition : definitions) {
                        int equals = definition.indexOf('=');
                        if (equals <= 0) continue;
                        String key = definition.substring(0, equals).trim();
                        int colour = parseHex(definition.substring(equals + 1));
                        if (colour < 0) continue;
                        if ("default".equalsIgnoreCase(key) || "both columns".equalsIgnoreCase(key)) {
                            sectionColour = colour;
                        } else {
                            for (String name : key.split(",")) {
                                String normalized = normalize(name);
                                if (!normalized.isEmpty()) overrides.put(normalized, colour);
                            }
                        }
                    }
                } else {
                    Matcher colour = HEX_COLOUR.matcher(s);
                    sectionColour = colour.find() ? Integer.parseInt(colour.group(1), 16) : -1;
                    overrides.clear();
                }
                continue;
            }

            int tab = s.indexOf('\t');
            if (tab > 0) {
                Rank rank = parseRank(s.substring(0, tab));
                if (rank == null) continue;
                for (String name : s.substring(tab + 1).split(",")) {
                    String normalized = normalize(name);
                    if (!normalized.isEmpty()) put(target, normalized, rank,
                            overrides.getOrDefault(normalized, sectionColour));
                }
                continue;
            }

            Matcher tagged = TAGGED_NAME.matcher(s);
            while (tagged.find()) {
                Rank rank = parseRank(tagged.group(1));
                String name = tagged.group(2);
                if (rank != null) {
                    String normalized = normalize(name);
                    put(target, normalized, rank, overrides.getOrDefault(normalized, sectionColour));
                }
            }
        }
    }

    private static void put(Map<String, Entry> target, String name, Rank rank, int colour) {
        if (name.isEmpty()) return;
        String key = normalize(name);
        Entry old = target.get(key);
        if (old == null || rank.priority > old.rank.priority) {
            target.put(key, new Entry(name, rank, colour));
        }
    }

    private static int parseHex(String value) {
        Matcher m = HEX_COLOUR.matcher(value);
        return m.find() ? Integer.parseInt(m.group(1), 16) : -1;
    }

    private static String normalize(String name) {
        return name.trim().toLowerCase(Locale.ROOT);
    }

    static Rank parseRank(String text) {
        String s = text.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (s.contains("owner")) return Rank.OWNER;
        if (s.contains("head gm")) return Rank.HEAD_GM;
        if (s.contains("developer") || s.equals("dev")) return Rank.DEV;
        if (s.equals("arch") || s.contains("arch gm")) return Rank.ARCH;
        if (s.contains("gm")) return Rank.GM;
        if (s.equals("ca")) return Rank.CA;
        if (s.contains("cm")) return Rank.CM;
        if (s.equals("ec")) return Rank.EVENT_COORDINATOR;
        if (s.equals("pr")) return Rank.PR;
        return null;
    }

    static synchronized String rank(String name) {
        if (name == null) return null;
        Entry entry = APPROVED.get(normalize(name));
        return entry == null ? null : entry.rank.label;
    }

    static synchronized int colour(String name) {
        if (name == null) return -1;
        Entry entry = APPROVED.get(normalize(name));
        return entry == null ? -1 : entry.colour;
    }

    static synchronized List<RankedName> findRanks(String text) {
        refreshTrusted();
        if (TRUSTED.isEmpty()) return findRanks(text, APPROVED);
        Map<String, Entry> all = new LinkedHashMap<>(TRUSTED);
        all.putAll(APPROVED); // a staff rank always wins over [TP]
        return findRanks(text, all);
    }

    // ---------- Trusted players [TP]: normal players (NOT staff) listed by staff ----------
    // Read from the Self Help sheet's "Trusted" tab, which Self Help saves as mods/selfhelp/sheet/Trusted.csv
    // (column "Name"), plus an optional local list mods/playergroups/trusted.txt (one name per line).
    // They only get the [TP] tag: they never count as staff (rank() ignores them, so no event mode).
    private static final Map<String, Entry> TRUSTED = new LinkedHashMap<>();
    private static long trustedChecked, trustedStamp = -1;

    private static void refreshTrusted() {
        long now = System.currentTimeMillis();
        if (now - trustedChecked < 60000L) return;
        trustedChecked = now;
        File sheet = new File(PlayerGroupsSettings.trustedFile), local = new File("mods" + File.separator + "playergroups", "trusted.txt");
        long stamp = (PlayerGroupsSettings.trustedTags ? 1 : 0) + sheet.lastModified() * 3 + local.lastModified() * 7 + PlayerGroupsSettings.trustedColour;
        if (stamp == trustedStamp) return;
        trustedStamp = stamp;
        TRUSTED.clear();
        if (!PlayerGroupsSettings.trustedTags) return;
        try {
            if (sheet.isFile()) {
                List<String> lines = Files.readAllLines(sheet.toPath(), StandardCharsets.UTF_8);
                int col = -1;
                for (String line : lines) {
                    List<String> cells = csv(line);
                    if (col < 0) {
                        for (int i = 0; i < cells.size(); i++) if (cells.get(i).trim().equalsIgnoreCase("Name")) col = i;
                        if (col < 0) break;
                        continue;
                    }
                    if (col < cells.size()) addTrusted(cells.get(col));
                }
            }
            if (local.isFile()) {
                for (String line : Files.readAllLines(local.toPath(), StandardCharsets.UTF_8)) {
                    if (!line.trim().startsWith("#")) addTrusted(line);
                }
            }
        } catch (Exception e) {
            LOG.log(Level.FINE, "Could not read the trusted player list", e);
        }
    }

    private static void addTrusted(String raw) {
        String name = raw == null ? "" : raw.trim();
        if (!NAME.matcher(name).matches()) return; // skips the sheet's help row and blanks
        String key = normalize(name);
        if (!key.isEmpty()) TRUSTED.put(key, new Entry(name, Rank.TRUSTED, PlayerGroupsSettings.trustedColour));
    }

    /** one CSV line (Google's gviz export: fields in double quotes, "" inside) */
    private static List<String> csv(String line) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean q = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (q) {
                if (c == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') { cur.append('"'); i++; }
                else if (c == '"') q = false;
                else cur.append(c);
            } else if (c == '"') q = true;
            else if (c == ',') { out.add(cur.toString()); cur.setLength(0); }
            else cur.append(c);
        }
        out.add(cur.toString());
        return out;
    }

    static List<RankedName> findRanks(String text, Map<String, Entry> roster) {
        if (text == null || roster.isEmpty()) return Collections.emptyList();
        List<String> names = new ArrayList<>();
        for (String name : roster.keySet()) names.add(name);
        names.sort(Comparator.comparingInt(String::length).reversed());
        StringBuilder re = new StringBuilder("(?<![A-Za-z])(?:");
        for (int i = 0; i < names.size(); i++) {
            if (i > 0) re.append('|');
            re.append(Pattern.quote(names.get(i)));
        }
        re.append(")(?![A-Za-z])");
        Matcher m = Pattern.compile(re.toString(), Pattern.CASE_INSENSITIVE).matcher(text);
        List<RankedName> found = new ArrayList<>();
        while (m.find()) {
            Entry entry = roster.get(m.group().toLowerCase(Locale.ROOT));
            if (entry != null) found.add(new RankedName(m.start(), m.end(), entry.rank, entry.colour));
        }
        return found;
    }

    static String sender(String text) {
        if (text == null) return null;
        Matcher m = Pattern.compile("^(?:\\[[0-9:]+\\]\\s*)?<([A-Za-z][A-Za-z'-]{0,29})>").matcher(text);
        return m.find() ? m.group(1) : null;
    }

    static void checkSourceAtStartup() {
        requestRefresh();
    }

    static String requestRefresh() {
        status = "Checking staff-list source; close and reopen this window for the result.";
        Thread t = new Thread(() -> refresh(), "PlayerGroups-staff-source-check");
        t.setDaemon(true);
        t.start();
        return status;
    }

    static String refresh() {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(SOURCE_URL).openConnection();
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(8000);
            connection.setRequestProperty("User-Agent", "PlayerGroups client mod");
            connection.setRequestProperty("Accept", "text/html");
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) throw new java.io.IOException("HTTP " + code);
            byte[] body;
            try (InputStream in = connection.getInputStream()) { body = readLimited(in, 2 * 1024 * 1024); }
            return synchronizeSource(new String(body, StandardCharsets.UTF_8));
        } catch (Exception e) {
            status = "Could not refresh the staff source: " + e.getMessage();
            LOG.log(Level.WARNING, status, e);
            return status;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    static synchronized String synchronizeSource(String html) throws java.io.IOException {
        if (html.contains("POW_CHALLENGE_DATA") || html.contains("JavaScript Required")) {
            throw new java.io.IOException("the forum requires browser verification; the existing roster was retained");
        }
        String updated = renderRoster(html);
        Map<String, Entry> candidate = new LinkedHashMap<>();
        parseApproved(updated, candidate);
        if (candidate.size() < 25) throw new java.io.IOException("staff-list post was incomplete");
        if (sameRoster(APPROVED, candidate)) {
            status = "Forum post 259 matches all " + candidate.size() + " local staff names, ranks and colors.";
            return status;
        }

        writeRoster(updated);
        APPROVED.clear();
        APPROVED.putAll(candidate);
        status = "Updated the local staff roster from forum post 259 (" + candidate.size() + " names).";
        return status;
    }

    private static String renderRoster(String html) throws java.io.IOException {
        String message = sourceMessage(html);
        ForumLine owners = forumLine(message, "DEV/Owner");
        ForumLine headGms = forumLine(message, "Head GM");
        ForumLine developers = forumLine(message, "Developer");
        ForumLine eventManagers = forumLine(message, "CO Events Managers");

        List<List<List<ForumCell>>> tables = forumTables(message);
        requireHeader(tables.get(0), 6, "GM Avatar", "CA / GM Player");
        requireHeader(tables.get(1), 6, "GM Avatar", "CA / GM Player");
        requireHeader(tables.get(2), 5, "Lib/Nov/Caz");
        requireHeader(tables.get(3), 2, "Main", "Hero");
        requireHeader(tables.get(4), 2, "Main", "Hero");

        StringBuilder out = new StringBuilder("# Approved local staff roster; synchronized from forum post 259.\n")
                .append("# Source: ").append(SOURCE_URL).append('\n');
        appendSenior(out, "Owner (#" + hex(owners.colour) + ")", Rank.OWNER, owners.names);
        appendSenior(out, "Head GM (#" + hex(headGms.colour) + ")", Rank.HEAD_GM, headGms.names);
        appendSenior(out, "Developer (#" + hex(developers.colour) + ")", Rank.DEV, developers.names);
        appendSenior(out, "CO Events Managers (#" + hex(eventManagers.colour) + ")", Rank.GM,
                eventManagers.names);

        appendTable(out, "Arch GM table", "GM Avatar | CA / GM Player | Infinity 3 | Infinity 4 | Infinity 5 | Infinity 6",
                tables.get(0), 6, ARCH_GM_COLOUR, 0);
        appendTable(out, "GM table", "GM Avatar | CA / GM Player | Infinity 3 | Infinity | Infinity 5 | Infinity 6",
                tables.get(1), 6, ARCH_GM_COLOUR, 1);
        appendTable(out, "CM/CA table", "Lib/Nov/Caz | Infinity 3 | Infinity 4 | Infinity 5 | Infinity 6",
                tables.get(2), 5, CM_CA_COLOUR, 2);
        appendTable(out, "Event Coordinators table", "Main | Hero", tables.get(3), 2, COORDINATOR_COLOUR, 3);
        appendTable(out, "PR Coordinators table", "Main | Hero", tables.get(4), 2, COORDINATOR_COLOUR, 4);
        return out.toString();
    }

    private static void appendSenior(StringBuilder out, String heading, Rank rank, List<String> names) {
        out.append("\n# ").append(heading).append('\n');
        appendNames(out, names, rank);
        out.append('\n');
    }

    private static void appendTable(StringBuilder out, String heading, String columns,
                                    List<List<ForumCell>> table, int columnCount, int defaultColour, int kind)
            throws java.io.IOException {
        out.append("\n# ").append(heading).append("\n# ").append(columns).append('\n');
        Map<String, Integer> overrides = new LinkedHashMap<>();
        StringBuilder rows = new StringBuilder();
        for (int r = 1; r < table.size(); r++) {
            List<ForumCell> cells = table.get(r);
            for (int c = columnCount; c < cells.size(); c++) {
                if (!cells.get(c).names.isEmpty()) throw new java.io.IOException("staff-list table has unexpected columns");
            }
            for (int c = 0; c < columnCount; c++) {
                if (c > 0) rows.append(" | ");
                ForumCell cell = c < cells.size() ? cells.get(c) : new ForumCell("", Collections.emptyList(), defaultColour);
                for (String name : cell.names) {
                    int colour = cell.colour < 0 ? defaultColour : cell.colour;
                    if (colour != defaultColour) overrides.put(name, colour);
                }
                appendNames(rows, cell.names, rankForTable(kind, r, c, cell.names));
            }
            rows.append('\n');
        }
        out.append("# Colors: default=#").append(hex(defaultColour));
        for (Map.Entry<String, Integer> override : overrides.entrySet()) {
            out.append("; ").append(override.getKey()).append("=#").append(hex(override.getValue()));
        }
        out.append('\n').append(rows);
    }

    private static Rank rankForTable(int kind, int row, int column, List<String> names) {
        switch (kind) {
            case 0:
                if (column == 0) return contains(names, "Daria") ? Rank.GM : Rank.ARCH;
                if (column == 1) {
                    for (String name : names) {
                        String key = normalize(name);
                        if (key.equals("danky") || key.equals("michiel") || key.equals("forestshy")) return Rank.DEV;
                    }
                    return Rank.GM;
                }
                return Rank.CA;
            case 1: return column < 2 ? Rank.GM : Rank.CA;
            case 2: return Rank.CM;
            case 3: return Rank.EVENT_COORDINATOR;
            default: return Rank.PR;
        }
    }

    private static void appendNames(StringBuilder out, List<String> names, Rank rank) {
        for (int i = 0; i < names.size(); i++) {
            if (i > 0) out.append(", ");
            out.append('[').append(rank.label).append("]<").append(names.get(i)).append('>');
        }
    }

    private static ForumLine forumLine(String message, String label) throws java.io.IOException {
        Matcher m = FONT.matcher(message);
        while (m.find()) {
            String text = plainHtml(m.group(2));
            if (!text.regionMatches(true, 0, label, 0, label.length())) continue;
            int colon = text.indexOf(':');
            int colour = fontColour(m.group(1));
            if (colon < 0 || colour < 0) throw new java.io.IOException("staff-list section is incomplete: " + label);
            List<String> names = splitNames(text.substring(colon + 1));
            if (names.isEmpty()) throw new java.io.IOException("staff-list section has no names: " + label);
            return new ForumLine(names, colour);
        }
        throw new java.io.IOException("staff-list section was not found: " + label);
    }

    private static List<List<List<ForumCell>>> forumTables(String message) throws java.io.IOException {
        List<List<List<ForumCell>>> tables = new ArrayList<>();
        Matcher t = TABLE.matcher(message);
        while (t.find()) {
            List<List<ForumCell>> rows = new ArrayList<>();
            Matcher r = ROW.matcher(t.group(1));
            while (r.find()) {
                List<ForumCell> cells = new ArrayList<>();
                Matcher c = CELL.matcher(r.group(1));
                while (c.find()) {
                    String text = plainHtml(c.group(1));
                    cells.add(new ForumCell(text, splitNames(text), fontColour(c.group(1))));
                }
                if (!cells.isEmpty()) rows.add(cells);
            }
            if (!rows.isEmpty()) tables.add(rows);
        }
        if (tables.size() != 5) throw new java.io.IOException("expected five staff-list tables, found " + tables.size());
        return tables;
    }

    private static void requireHeader(List<List<ForumCell>> table, int columns, String... headings)
            throws java.io.IOException {
        if (table.isEmpty() || table.get(0).size() < columns) throw new java.io.IOException("staff-list table header is incomplete");
        for (int i = 0; i < headings.length; i++) {
            if (!table.get(0).get(i).text.equalsIgnoreCase(headings[i])) {
                throw new java.io.IOException("unexpected staff-list table header: " + table.get(0).get(i).text);
            }
        }
    }

    private static List<String> splitNames(String text) {
        String separated = text.replaceAll("(?i)\\band\\b", ",").replace('/', ',')
                .replace('(', ',').replace(')', ',');
        List<String> names = new ArrayList<>();
        for (String part : separated.split(",")) {
            String name = part.trim();
            if (NAME.matcher(name).matches() && !contains(names, name)) names.add(name);
        }
        return names;
    }

    private static boolean contains(List<String> names, String name) {
        for (String existing : names) if (existing.equalsIgnoreCase(name)) return true;
        return false;
    }

    private static String plainHtml(String html) {
        return html.replaceAll("(?is)<br\\s*/?>", " ")
                .replaceAll("(?s)<[^>]*>", " ")
                .replace("&nbsp;", " ").replace("&#160;", " ").replace("&#xA0;", " ")
                .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
                .replace("&lt;", "<").replace("&gt;", ">")
                .replaceAll("\\s+", " ").trim();
    }

    private static int fontColour(String attributes) {
        Matcher m = FONT_COLOUR.matcher(attributes);
        return m.find() ? Integer.parseInt(m.group(1), 16) : -1;
    }

    private static String hex(int colour) { return String.format("%06X", colour & 0xFFFFFF); }

    private static boolean sameRoster(Map<String, Entry> a, Map<String, Entry> b) {
        if (a.size() != b.size()) return false;
        for (Map.Entry<String, Entry> entry : a.entrySet()) {
            Entry other = b.get(entry.getKey());
            if (other == null || entry.getValue().rank != other.rank || entry.getValue().colour != other.colour) return false;
        }
        return true;
    }

    private static void writeRoster(String text) throws java.io.IOException {
        Path target = FILE.toPath();
        Path parent = target.getParent();
        Files.createDirectories(parent);
        Path temp = target.resolveSibling(target.getFileName().toString() + ".tmp");
        try {
            Files.write(temp, text.getBytes(StandardCharsets.UTF_8));
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (java.io.IOException e) {
            Files.deleteIfExists(temp);
            throw e;
        }
    }

    static String compareSource(byte[] body, Map<String, Entry> roster) throws java.io.IOException {
        return compareSource(new String(body, StandardCharsets.UTF_8), roster);
    }

    static String compareSource(String html, Map<String, Entry> roster) throws java.io.IOException {
        String message = sourceMessage(html);
        int missing = 0, colourMismatches = 0;
        for (Entry entry : roster.values()) {
            Matcher name = Pattern.compile("(?i)(?<![A-Za-z])" + Pattern.quote(entry.name) + "(?![A-Za-z])")
                    .matcher(message);
            if (!name.find()) {
                missing++;
                continue;
            }
            if (entry.colour >= 0 && colourBefore(message, name.start()) != entry.colour) colourMismatches++;
        }
        if (missing == 0 && colourMismatches == 0) {
            return "Forum post 259 contains all " + roster.size() + " approved names and colors; local roster retained.";
        }
        return "Forum post 259 differs from the approved roster (" + missing + " missing names, "
                + colourMismatches + " color differences); local roster retained.";
    }

    private static String sourceMessage(String html) throws java.io.IOException {
        Matcher post = Pattern.compile("(?i)<tr\\b[^>]*\\bid=[\"']post-259[\"'][^>]*>").matcher(html);
        if (!post.find()) throw new java.io.IOException("approved post 259 was not found");
        Matcher message = Pattern.compile("(?i)<div\\b[^>]*\\bclass=[\"'][^\"']*\\bmessage\\b[^\"']*[\"'][^>]*>")
                .matcher(html);
        message.region(post.end(), html.length());
        if (!message.find()) throw new java.io.IOException("staff-list message was not found");
        int end = html.indexOf("</article>", message.end());
        if (end < 0) throw new java.io.IOException("staff-list message was incomplete");
        return html.substring(message.start(), end);
    }

    private static int colourBefore(String html, int position) {
        Matcher colours = Pattern.compile("(?i)<font\\b[^>]*\\bcolor=[\"']#?([0-9a-f]{6})[\"'][^>]*>").matcher(html);
        colours.region(0, position);
        int colour = -1;
        while (colours.find()) colour = Integer.parseInt(colours.group(1), 16);
        return colour;
    }

    static String statusText() { return status.replace("\"", "").replace("'", ""); }

    static void setStatus(String message) { status = message; }

    private static byte[] readLimited(InputStream in, int limit) throws java.io.IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n, total = 0;
        while ((n = in.read(buffer)) != -1) {
            total += n;
            if (total > limit) throw new java.io.IOException("response exceeded " + limit + " bytes");
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }
}
