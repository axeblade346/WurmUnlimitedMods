/*
 * Self Help - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package selfhelp;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** One row of the Entries tab. */
public final class Entry {

    static final String[][] SECTIONS = {
            {"What it is", "what it is"}, {"How to get one", "how to get"}, {"How to use it", "how to use"},
            {"It cannot", "it cannot"}, {"Tips", "tips"}};

    public String id = "", keyword = "", category = "", server = "", summary = "", edited = "", editedBy = "";
    public final List<String> aliases = new ArrayList<>();
    public final List<String[]> sections = new ArrayList<>();   // {heading, text}
    public final List<String> seeAlso = new ArrayList<>();
    public final List<String> notSame = new ArrayList<>();
    public final List<String[]> links = new ArrayList<>();      // {name, url}
    public boolean show = true;
    private Set<String> names;

    static Entry of(Map<String, String> r) {
        Entry e = new Entry();
        e.keyword = r.getOrDefault("keyword", "").trim();
        if (e.keyword.isEmpty()) return null;
        e.id = r.getOrDefault("id", "").trim();
        e.category = r.getOrDefault("category", "").trim();
        e.server = r.getOrDefault("server", "").trim();
        e.summary = r.getOrDefault("summary", "").trim();
        e.edited = r.getOrDefault("edited", "").trim();
        e.editedBy = r.getOrDefault("edited by", "").trim();
        e.show = Sheet.yes(r.getOrDefault("show", "Y"));
        list(r.getOrDefault("aliases", ""), e.aliases);
        list(r.getOrDefault("see also", ""), e.seeAlso);
        list(r.getOrDefault("not the same", ""), e.notSame);
        for (String[] s : SECTIONS) {
            String t = r.getOrDefault(s[1], "").trim();
            if (!t.isEmpty()) e.sections.add(new String[]{s[0], t});
        }
        for (int i = 1; i <= 4; i++) {
            String url = r.getOrDefault("link " + i, "").trim();
            if (!url.startsWith("http")) continue;
            String name = r.getOrDefault("link " + i + " name", "").trim();
            e.links.add(new String[]{name.isEmpty() ? url : name, url});
        }
        return e;
    }

    private static void list(String s, List<String> into) {
        for (String p : s.split("[,\\n]")) if (!p.trim().isEmpty()) into.add(p.trim());
    }

    Set<String> names() {
        if (names == null) {
            names = new LinkedHashSet<>();
            names.add(Sheet.norm(keyword));
            for (String a : aliases) names.add(Sheet.norm(a));
            names.remove("");
        }
        return names;
    }

    String section(String heading) {
        for (String[] s : sections) if (s[0].equals(heading)) return s[1];
        return "";
    }

    /** one cell's lines (Alt+Enter in the sheet) */
    public static List<String> lines(String text) {
        List<String> out = new ArrayList<>();
        for (String l : text.split("\\r?\\n")) {
            l = l.trim().replaceFirst("^[-*\u2022]\\s*", "");
            if (!l.isEmpty()) out.add(l);
        }
        return out;
    }

    public String tags() {
        StringBuilder b = new StringBuilder();
        if (!category.isEmpty()) b.append(category.replace(",", " -"));
        if (!server.isEmpty() && !server.equalsIgnoreCase("all")) b.append(b.length() > 0 ? " - " : "").append(server).append(" only");
        if (!aliases.isEmpty()) b.append(b.length() > 0 ? " - " : "").append("also found by: ").append(String.join(", ", aliases));
        return b.toString();
    }
}
