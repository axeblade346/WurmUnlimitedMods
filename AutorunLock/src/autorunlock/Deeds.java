/*
 * Autorun Lock - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package autorunlock;

import org.json.simple.JSONArray;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The server's deeds, from deeds.json on the same web map as the highways: places you can go to. */
final class Deeds {

    static final class Deed {
        final String name;
        final int x, y, x0, y0, x1, y1;    // the token, and the deed's edges (tiles)
        Deed(String name, int x, int y, int x0, int y0, int x1, int y1) { this.name = name; this.x = x; this.y = y; this.x0 = x0; this.y0 = y0; this.x1 = x1; this.y1 = y1; }
        boolean contains(int tx, int ty) { return tx >= x0 && tx <= x1 && ty >= y0 && ty <= y1; }
    }

    private static volatile List<Deed> list = new ArrayList<>();
    private static volatile String server = "", status = "deeds : not loaded yet";
    private static volatile boolean loading;
    private static volatile long at;

    static String status() { return status; }

    /** the deeds of this server; loads them (again every 30 minutes) */
    static List<Deed> forServer(String s) {
        if (s.isEmpty()) return new ArrayList<>();
        boolean other = !s.equals(server);
        if (!loading && (other || System.currentTimeMillis() - at > 30 * 60000L)) load(s, other);
        return s.equals(server) ? list : new ArrayList<>();
    }

    private static void load(String s, boolean other) {
        String f = Highways.folder(s);
        if (f == null) { status = s.contains("Infinity") ? "deeds : finding Infinity's web map" : "deeds : no web map known for " + s; return; }
        loading = true;
        if (other) { list = new ArrayList<>(); server = s; }
        at = System.currentTimeMillis();
        status = "deeds : loading for " + s;
        Thread t = new Thread(() -> {
            try {
                List<Deed> l = parse(Highways.download(f + "deeds.json"));
                list = l;
                status = "deeds : " + l.size() + " for " + s;
            } catch (Throwable e) {
                status = "deeds : could not load for " + s + " (" + e.getMessage() + ")";
                AutorunLockMod.logger.warning("deeds.json " + f + " : " + e);
            } finally { loading = false; }
        }, "autorunlock-deeds");
        t.setDaemon(true);
        t.start();
    }

    static void reload() { at = 0; }

    static List<Deed> parse(String text) throws Exception {
        int a = text.indexOf('['), b = text.lastIndexOf(']');
        if (a < 0 || b <= a) throw new Exception("no deed list in deeds.json");
        List<Deed> out = new ArrayList<>();
        for (Object o : (JSONArray) new JSONParser().parse(text.substring(a, b + 1))) {
            if (!(o instanceof JSONObject)) continue;
            JSONObject d = (JSONObject) o;
            Object n = d.get("name");
            if (n == null || !(d.get("x") instanceof Number) || !(d.get("y") instanceof Number)) continue;
            int x = num(d, "x"), y = num(d, "y");
            out.add(new Deed(String.valueOf(n).trim(), x, y, x - num(d, "tilesWest"), y - num(d, "tilesNorth"), x + num(d, "tilesEast"), y + num(d, "tilesSouth")));
        }
        return out;
    }

    private static int num(JSONObject o, String k) { Object v = o.get(k); return v instanceof Number ? ((Number) v).intValue() : 0; }

    /** deeds with this in their name: the exact name first, then names that start with it, then the nearest */
    static List<Deed> find(List<Deed> all, String text, float tx, float ty) {
        String want = text.trim().toLowerCase(Locale.ROOT);
        List<Deed> out = new ArrayList<>();
        if (want.isEmpty()) return out;
        for (Deed d : all) if (d.name.toLowerCase(Locale.ROOT).contains(want)) out.add(d);
        out.sort((p, q) -> {
            int c = Integer.compare(rank(p, want), rank(q, want));
            return c != 0 ? c : Double.compare(Math.hypot(p.x - tx, p.y - ty), Math.hypot(q.x - tx, q.y - ty));
        });
        return out;
    }

    private static int rank(Deed d, String want) {
        String n = d.name.toLowerCase(Locale.ROOT);
        return n.equals(want) ? 0 : n.startsWith(want) ? 1 : 2;
    }
}
