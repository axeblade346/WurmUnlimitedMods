/*
 * Waypoint Beam - a client mod for Wurm Unlimited.
 *
 * Original mod maker: Meredit (Locath on Discord), who plays Delulu on Sklotopolis Infinity 6.
 * Meredit wrote the original Waypoint Beam 1.0 (the waypoint console command and the beam on a tile).
 * Version 2.0 to 2.4 changes by Axeblade (axeblade346 on the Sklotopolis forums): the options window,
 * the Altar of Three / Bone Altar / custom colour beams, the direction arrow, navigation and saved places.
 */
package net.encode.waypointbeam;

import org.json.simple.JSONArray;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads deeds and highways from web map files of different makers. They differ in the wrapper
 * (plain JSON, or a JavaScript line such as "var deeds; deeds =[...];"), in where the list sits
 * ({"deeds": [...]} or just [...]), in the names of the numbers (x / startX / x1 / minX / left ...)
 * and in how a road is given (a start and an end, or a list of points). So: the JSON part is cut out
 * of the text, every object in it is looked at, and names are matched by what they usually are called.
 * Numbers may be written as text ("12"). If the JSON can not be read at all, a plain text search for
 * the same names is tried.
 */
final class Tolerant {

    private Tolerant() { }

    // ------------------------------------------------------------------ JSON, loosely
    /** the JSON in the text: from the first [ or { to the last ] or }; null if there is none that reads */
    static Object json(String text) {
        if (text == null) return null;
        int a = -1;
        for (int i = 0; i < text.length(); i++) { char c = text.charAt(i); if (c == '[' || c == '{') { a = i; break; } }
        if (a < 0) return null;
        char open = text.charAt(a), close = open == '[' ? ']' : '}';
        int b = text.lastIndexOf(close);
        while (b > a) {
            try { return new JSONParser().parse(text.substring(a, b + 1)); }
            catch (Exception e) { b = text.lastIndexOf(close, b - 1); }   // trailing JavaScript after the data
        }
        return null;
    }

    /** every JSON object in the tree (lists inside objects inside lists ...) */
    static List<JSONObject> objects(Object root) {
        List<JSONObject> out = new ArrayList<>();
        collect(root, out, 0);
        return out;
    }

    private static void collect(Object o, List<JSONObject> out, int depth) {
        if (depth > 12 || o == null) return;
        if (o instanceof JSONObject) {
            out.add((JSONObject) o);
            for (Object k : ((JSONObject) o).keySet()) {
                if (norm(String.valueOf(k)).equals("focuszones")) continue;   // a config.json's PvP zones and rift places: not deeds
                collect(((JSONObject) o).get(k), out, depth + 1);
            }
        } else if (o instanceof JSONArray) {
            for (Object v : (JSONArray) o) collect(v, out, depth + 1);
        }
    }

    /** a number under one of these names (any case, _ and - ignored), or NaN */
    static double num(JSONObject o, String... names) {
        for (Object k : o.keySet()) {
            String key = norm(String.valueOf(k));
            for (String n : names) {
                if (key.equals(n)) {
                    double v = toNum(o.get(k));
                    if (!Double.isNaN(v)) return v;
                }
            }
        }
        return Double.NaN;
    }

    private static String norm(String s) { return s.toLowerCase(Locale.ROOT).replace("_", "").replace("-", "").replace(" ", ""); }

    static double toNum(Object v) {
        if (v instanceof Number) return ((Number) v).doubleValue();
        if (v instanceof String) { try { return Double.parseDouble(((String) v).trim()); } catch (NumberFormatException e) { return Double.NaN; } }
        return Double.NaN;
    }

    private static Object get(JSONObject o, String... names) {
        for (Object k : o.keySet()) {
            String key = norm(String.valueOf(k));
            for (String n : names) if (key.equals(n)) return o.get(k);
        }
        return null;
    }

    // ------------------------------------------------------------------ deeds
    private static final String[] X = {"x", "tilex", "centerx", "centrex", "tokenx", "posx"};
    private static final String[] Y = {"y", "tiley", "centery", "centrey", "tokeny", "posy"};
    private static final String[] N = {"tilesnorth", "north", "n", "sizenorth"};
    private static final String[] S = {"tilessouth", "south", "s", "sizesouth"};
    private static final String[] E = {"tileseast", "east", "e", "sizeeast"};
    private static final String[] W = {"tileswest", "west", "w", "sizewest"};
    private static final String[] PER = {"tilesperimeter", "perimeter", "perim", "perimetertiles", "border"};
    private static final String[] X0 = {"startx", "x1", "minx", "left", "sx", "fromx", "x0", "westx"};
    private static final String[] Y0 = {"starty", "y1", "miny", "top", "sy", "fromy", "y0", "northy"};
    private static final String[] X1 = {"endx", "x2", "maxx", "right", "ex", "tox", "eastx"};
    private static final String[] Y1 = {"endy", "y2", "maxy", "bottom", "ey", "toy", "southy"};

    /** deeds as {x0, y0, x1, y1, perimeter} in tiles (inclusive) */
    static List<int[]> deeds(String text) {
        List<int[]> out = new ArrayList<>();
        Object root = json(text);
        if (root != null) {
            for (JSONObject o : objects(root)) {
                int[] d = deed(o);
                if (d != null) out.add(d);
            }
        }
        return out;
    }

    static final class DeedPlace {
        final String name;
        final int x, y;
        final int[] box;       // {x0, y0, x1, y1, perimeter}
        DeedPlace(String name, int x, int y, int[] box) { this.name = name; this.x = x; this.y = y; this.box = box; }
    }

    /** the named deeds, each at its token (or, when the file does not say where that is, its middle) */
    static List<DeedPlace> deedPlaces(String text) {
        List<DeedPlace> out = new ArrayList<>();
        Object root = json(text);
        if (root == null) return out;
        for (JSONObject o : objects(root)) {
            int[] d = deed(o);
            Object n = get(o, "name", "deedname", "title", "villagename", "settlement");
            if (d == null || n == null || String.valueOf(n).trim().isEmpty()) continue;
            double x = num(o, X), y = num(o, Y);
            boolean token = !Double.isNaN(x) && !Double.isNaN(y) && x >= d[0] && x < d[2] + 1 && y >= d[1] && y < d[3] + 1;
            out.add(new DeedPlace(String.valueOf(n).trim(), token ? (int) x : (d[0] + d[2]) / 2, token ? (int) y : (d[1] + d[3]) / 2, d));
        }
        return out;
    }

    private static int[] deed(JSONObject o) {
        double per = num(o, PER);
        int p = Double.isNaN(per) ? 0 : (int) Math.round(per);
        double x = num(o, X), y = num(o, Y);
        double n = num(o, N), s = num(o, S), e = num(o, E), w = num(o, W);
        if (!Double.isNaN(x) && !Double.isNaN(y) && !Double.isNaN(n) && !Double.isNaN(s) && !Double.isNaN(e) && !Double.isNaN(w))
            return new int[]{(int) Math.round(x - w), (int) Math.round(y - n), (int) Math.round(x + e), (int) Math.round(y + s), p};
        double x0 = num(o, X0), y0 = num(o, Y0), x1 = num(o, X1), y1 = num(o, Y1);
        if (!Double.isNaN(x0) && !Double.isNaN(y0) && !Double.isNaN(x1) && !Double.isNaN(y1))
            return new int[]{(int) Math.round(Math.min(x0, x1)), (int) Math.round(Math.min(y0, y1)),
                    (int) Math.round(Math.max(x0, x1)), (int) Math.round(Math.max(y0, y1)), p};
        // the corners as one list: "borders": [x0, y0, x1, y1] (WurmMapGen's villages.json)
        Object box = get(o, "borders", "bounds", "bbox", "rect", "area", "box");
        if (box instanceof JSONArray && ((JSONArray) box).size() == 4) {
            JSONArray bx = (JSONArray) box;
            double a = toNum(bx.get(0)), b = toNum(bx.get(1)), c = toNum(bx.get(2)), d = toNum(bx.get(3));
            if (!Double.isNaN(a) && !Double.isNaN(b) && !Double.isNaN(c) && !Double.isNaN(d))
                return new int[]{(int) Math.round(Math.min(a, c)), (int) Math.round(Math.min(b, d)), (int) Math.round(Math.max(a, c)), (int) Math.round(Math.max(b, d)), p};
        }
        // x, y with a size: width / height (or a radius) around the middle
        double wd = num(o, "width", "w", "sizex"), ht = num(o, "height", "h", "sizey");
        if (!Double.isNaN(x) && !Double.isNaN(y) && !Double.isNaN(wd) && !Double.isNaN(ht))
            return new int[]{(int) Math.round(x - wd / 2), (int) Math.round(y - ht / 2), (int) Math.round(x + wd / 2), (int) Math.round(y + ht / 2), p};
        double r = num(o, "radius", "r", "size");
        if (!Double.isNaN(x) && !Double.isNaN(y) && !Double.isNaN(r) && (get(o, "name", "deedname", "title") != null))
            return new int[]{(int) Math.round(x - r), (int) Math.round(y - r), (int) Math.round(x + r), (int) Math.round(y + r), p};
        return null;
    }

    // ------------------------------------------------------------------ highways
    private static final String[] HX0 = {"startx", "x1", "sx", "fromx", "ax", "x0", "beginx"};
    private static final String[] HY0 = {"starty", "y1", "sy", "fromy", "ay", "y0", "beginy"};
    private static final String[] HX1 = {"endx", "x2", "ex", "tox", "bx", "stopx"};
    private static final String[] HY1 = {"endy", "y2", "ey", "toy", "by", "stopy"};
    private static final String[] POINTS = {"points", "path", "coords", "coordinates", "nodes", "line", "polyline", "vertices", "waypoints"};

    // what a highway piece is (the Sklotopolis web map's type numbers: 0 bridge, 1 cave, 2 road, 3 canal)
    static final int BRIDGE = 0, TUNNEL = 1, ROAD = 2, CANAL = 3;

    /** the kind of a highway piece from its type, kind or layer, in numbers or words; ROAD if none is given */
    static int kind(JSONObject o) {
        if (o == null) return ROAD;
        Object t = get(o, "type", "kind", "highwaytype", "roadtype", "category", "surface", "layer");
        if (t instanceof JSONObject) return ROAD;
        double v = toNum(t);
        if (!Double.isNaN(v)) {
            Object layer = get(o, "layer");
            if (layer != null && layer == t) return v < 0 ? TUNNEL : ROAD;   // a game layer: below 0 is underground
            int k = (int) v;
            return k >= 0 && k <= 3 ? k : ROAD;
        }
        if (t instanceof String) {
            String w = ((String) t).toLowerCase(Locale.ROOT);
            if (w.contains("cave") || w.contains("tunnel") || w.contains("under") || w.contains("mine")) return TUNNEL;
            if (w.contains("bridge")) return BRIDGE;
            if (w.contains("canal")) return CANAL;
        }
        Object tunnel = get(o, "tunnel", "cave", "underground", "iscave", "istunnel");
        if (Boolean.TRUE.equals(tunnel) || "true".equals(String.valueOf(tunnel)) || toNum(tunnel) == 1) return TUNNEL;
        Object bridge = get(o, "bridge", "isbridge");
        if (Boolean.TRUE.equals(bridge) || "true".equals(String.valueOf(bridge)) || toNum(bridge) == 1) return BRIDGE;
        return ROAD;
    }

    /** road pieces as {x0, y0, x1, y1, kind} in tiles */
    static List<int[]> highways(String text) {
        List<int[]> out = new ArrayList<>();
        Object root = json(text);
        if (root != null) {
            java.util.Set<Object> done = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            for (JSONObject o : objects(root)) {
                if (done.contains(o)) continue;
                double x0 = num(o, HX0), y0 = num(o, HY0), x1 = num(o, HX1), y1 = num(o, HY1);
                if (!Double.isNaN(x0) && !Double.isNaN(y0) && !Double.isNaN(x1) && !Double.isNaN(y1)) {
                    out.add(new int[]{(int) Math.round(x0), (int) Math.round(y0), (int) Math.round(x1), (int) Math.round(y1), kind(o)});
                    continue;
                }
                // start / end as points: {"start": {"x":..,"y":..}, "end": [x, y]}
                double[] a = point(get(o, "start", "from", "begin", "a", "p1")), b = point(get(o, "end", "to", "stop", "b", "p2"));
                if (a != null && b != null) { out.add(new int[]{(int) Math.round(a[0]), (int) Math.round(a[1]), (int) Math.round(b[0]), (int) Math.round(b[1]), kind(o)}); continue; }
                // GeoJSON: {"properties": {"type": 1}, "geometry": {"type": "LineString", "coordinates": [[x, y], ...]}}
                Object geo = get(o, "geometry");
                if (geo instanceof JSONObject) {
                    Object props = get(o, "properties");
                    Object gp = get((JSONObject) geo, POINTS);
                    if (gp instanceof JSONArray) addLine((JSONArray) gp, out, kind(props instanceof JSONObject ? (JSONObject) props : null));
                    done.add(geo);
                    continue;
                }
                // a line of points
                Object pts = get(o, POINTS);
                if (pts instanceof JSONArray) addLine((JSONArray) pts, out, kind(o));
            }
            // a bare list of lines: [[[x, y], [x, y], ...], ...]
            if (out.isEmpty() && root instanceof JSONArray) {
                for (Object l : (JSONArray) root) if (l instanceof JSONArray) addLine((JSONArray) l, out, ROAD);
            }
        }
        if (out.isEmpty()) out.addAll(textHighways(text));
        return out;
    }

    private static void addLine(JSONArray pts, List<int[]> out, int kind) {
        double[] last = null;
        for (Object p : pts) {
            if (p instanceof JSONArray && !((JSONArray) p).isEmpty() && ((JSONArray) p).get(0) instanceof JSONArray) {
                addLine((JSONArray) p, out, kind);   // MultiLineString
                continue;
            }
            double[] c = point(p);
            if (c == null) continue;
            if (last != null && (last[0] != c[0] || last[1] != c[1]))
                out.add(new int[]{(int) Math.round(last[0]), (int) Math.round(last[1]), (int) Math.round(c[0]), (int) Math.round(c[1]), kind});
            last = c;
        }
    }

    /** [x, y] or {"x":..,"y":..} */
    static double[] point(Object p) {
        if (p instanceof JSONArray && ((JSONArray) p).size() >= 2) {
            double x = toNum(((JSONArray) p).get(0)), y = toNum(((JSONArray) p).get(1));
            return Double.isNaN(x) || Double.isNaN(y) ? null : new double[]{x, y};
        }
        if (p instanceof JSONObject) {
            double x = num((JSONObject) p, X), y = num((JSONObject) p, Y);
            return Double.isNaN(x) || Double.isNaN(y) ? null : new double[]{x, y};
        }
        return null;
    }

    private static final Pattern ENTRY = Pattern.compile("\\{([^{}]*)\\}");
    private static final Pattern FIELD = Pattern.compile("[\"']?([A-Za-z_][A-Za-z0-9_]*)[\"']?\\s*[:=]\\s*[\"']?(-?\\d+(?:\\.\\d+)?)");

    /** the last try: {startX: 1, startY: 2, endX: 3, endY: 4} anywhere in the text, quotes or not */
    private static List<int[]> textHighways(String text) {
        List<int[]> out = new ArrayList<>();
        if (text == null) return out;
        Matcher m = ENTRY.matcher(text);
        while (m.find()) {
            JSONObject o = new JSONObject();
            Matcher f = FIELD.matcher(m.group(1));
            while (f.find()) putRaw(o, f.group(1), Double.parseDouble(f.group(2)));
            double x0 = num(o, HX0), y0 = num(o, HY0), x1 = num(o, HX1), y1 = num(o, HY1);
            if (!Double.isNaN(x0) && !Double.isNaN(y0) && !Double.isNaN(x1) && !Double.isNaN(y1))
                out.add(new int[]{(int) Math.round(x0), (int) Math.round(y0), (int) Math.round(x1), (int) Math.round(y1), kind(o)});
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static void putRaw(Map<Object, Object> o, String k, Object v) { o.put(k, v); }
}
