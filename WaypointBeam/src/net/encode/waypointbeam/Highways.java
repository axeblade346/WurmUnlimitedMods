/*
 * Waypoint Beam - a client mod for Wurm Unlimited.
 *
 * Original mod maker: Meredit (Locath on Discord), who plays Delulu on Sklotopolis Infinity 6.
 * Meredit wrote the original Waypoint Beam 1.0 (the waypoint console command and the beam on a tile).
 * Version 2.0 to 2.4 changes by Axeblade (axeblade346 on the Sklotopolis forums): the options window,
 * the Altar of Three / Bone Altar / custom colour beams, the direction arrow, navigation and saved places.
 */
package net.encode.waypointbeam;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The server's highways, from the web map's highways.json (next to its deeds.json):
 * var highways; highways =[{"startX":201,"startY":1152,"endX":201,"endY":1376,"type":"2"}, ...];
 * Each entry is a straight piece between two highway markers (catseyes / waystones), in tiles.
 * Kept as a graph: the ends are nodes, each piece an edge; ends a few tiles apart are joined too,
 * so pieces that almost meet still connect. Also kept as a set of tiles, for the arrows and costs.
 */
final class Highways {

    static final int JOIN = 4;   // ends this many tiles apart count as joined (walked off-road)

    final String server;
    final int[] nx, ny;               // nodes
    final int[] nk;                   // each node's layer: 0 on the ground (roads, canals), 1 in a tunnel, 2 on a bridge
    final boolean[] walkable;         // a node you can walk to over the land (not under the ground, not in the middle of a bridge)
    final List<int[]>[] edges;        // per node: {to, length in tiles (x100), highway 1 / walk 0, leg kind, piece}
    final Set<Long> tiles = new HashSet<>();        // road and canal tiles (on the ground)
    final Set<Long> tunnelTiles = new HashSet<>();
    final Set<Long> bridgeTiles = new HashSet<>();
    final int pieces;
    final int[] segA, segB;           // each piece's end nodes
    final int[] segKind;              // each piece's kind (Tolerant.BRIDGE / TUNNEL / ROAD / CANAL)
    final int[] segLeg;               // each piece as a leg: 1 road, 2 tunnel, 3 bridge

    private static final Map<String, Highways> cache = new HashMap<>();
    private static final Set<String> loading = new HashSet<>();
    private static final Set<String> old = new HashSet<>();       // loaded, to be read again: used until the new ones are there
    private static volatile String status = "no highways loaded yet";

    static String status() { return status; }

    static int layerOf(int kind) { return kind == Tolerant.TUNNEL ? 1 : kind == Tolerant.BRIDGE ? 2 : 0; }

    /**
     * Pieces only meet pieces of their own layer (ground, tunnel, bridge), so a bridge over a road or a tunnel
     * under a junction is not a crossing. A tunnel or a bridge meets the ground only where it ends (an end
     * that no other piece of its layer goes on from): a tunnel entrance, the end of a bridge.
     */
    @SuppressWarnings("unchecked")
    Highways(String server, List<int[]> segs) {
        this.server = server;
        this.pieces = segs.size();
        Map<Long, Integer> index = new HashMap<>();
        List<int[]> nodes = new ArrayList<>();
        int[][] ends = new int[segs.size()][2];
        segKind = new int[segs.size()];
        segLeg = new int[segs.size()];
        for (int i = 0; i < segs.size(); i++) {
            int[] s = segs.get(i);
            int kind = s.length > 4 ? s[4] : Tolerant.ROAD;
            segKind[i] = kind;
            segLeg[i] = kind == Tolerant.TUNNEL ? 2 : kind == Tolerant.BRIDGE ? 3 : 1;
            int layer = layerOf(kind);
            for (int e = 0; e < 2; e++) {
                long k = key(s[e * 2], s[e * 2 + 1]) * 3 + layer;
                Integer n = index.get(k);
                if (n == null) { n = nodes.size(); index.put(k, n); nodes.add(new int[]{s[e * 2], s[e * 2 + 1], layer}); }
                ends[i][e] = n;
            }
            Set<Long> into = layer == 1 ? tunnelTiles : layer == 2 ? bridgeTiles : tiles;
            line(s[0], s[1], s[2], s[3], (x, y) -> into.add(key(x, y)));
        }
        nx = new int[nodes.size()];
        ny = new int[nodes.size()];
        nk = new int[nodes.size()];
        for (int i = 0; i < nodes.size(); i++) { nx[i] = nodes.get(i)[0]; ny[i] = nodes.get(i)[1]; nk[i] = nodes.get(i)[2]; }
        edges = new List[nodes.size()];
        for (int i = 0; i < edges.length; i++) edges[i] = new ArrayList<>();
        segA = new int[segs.size()];
        segB = new int[segs.size()];
        int[] degree = new int[nodes.size()];
        for (int i = 0; i < segs.size(); i++) { segA[i] = ends[i][0]; segB[i] = ends[i][1]; degree[segA[i]]++; degree[segB[i]]++; }
        for (int i = 0; i < segs.size(); i++) {
            int a = ends[i][0], b = ends[i][1];
            if (a == b) continue;
            int len = (int) Math.round(Math.hypot(nx[a] - nx[b], ny[a] - ny[b]) * 100);
            edges[a].add(new int[]{b, len, 1, segLeg[i], i});
            edges[b].add(new int[]{a, len, 1, segLeg[i], i});
        }
        walkable = new boolean[nodes.size()];
        for (int i = 0; i < walkable.length; i++) walkable[i] = nk[i] == 0 || degree[i] <= 1;
        // ends that almost meet: joined by a short walk (grid of buckets, so this stays quick). In one layer
        // within JOIN tiles; between layers only where a tunnel or bridge ends, within a tile.
        Map<Long, List<Integer>> buckets = new HashMap<>();
        for (int i = 0; i < nx.length; i++) buckets.computeIfAbsent(key(nx[i] / JOIN, ny[i] / JOIN), k -> new ArrayList<>()).add(i);
        for (int i = 0; i < nx.length; i++) {
            int bx = nx[i] / JOIN, by = ny[i] / JOIN;
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) {
                List<Integer> l = buckets.get(key(bx + dx, by + dy));
                if (l == null) continue;
                for (int j : l) {
                    if (j <= i) continue;
                    double d = Math.hypot(nx[i] - nx[j], ny[i] - ny[j]);
                    if (nk[i] == nk[j]) { if (d > JOIN || (nk[i] != 0 && d > 1.5)) continue; }
                    else if (d > 1.5 || !walkable[i] || !walkable[j]) continue;
                    int len = (int) Math.round(d * 100);
                    edges[i].add(new int[]{j, len, 0, 0, -1});
                    edges[j].add(new int[]{i, len, 0, 0, -1});
                }
            }
        }
    }

    static long key(int x, int y) { return ((long) x << 32) ^ (y & 0xffffffffL); }

    /** a road or canal tile on the ground */
    boolean isHighway(int x, int y) { return tiles.contains(key(x, y)); }

    boolean isTunnel(int x, int y) { return tunnelTiles.contains(key(x, y)) && !tiles.contains(key(x, y)); }

    interface TileVisitor { void visit(int x, int y); }

    /** every tile on the straight line from (x0,y0) to (x1,y1), both ends included (Bresenham) */
    static void line(int x0, int y0, int x1, int y1, TileVisitor v) {
        int dx = Math.abs(x1 - x0), dy = -Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1;
        int err = dx + dy;
        while (true) {
            v.visit(x0, y0);
            if (x0 == x1 && y0 == y1) break;
            int e2 = 2 * err;
            if (e2 >= dy) { err += dy; x0 += sx; }
            if (e2 <= dx) { err += dx; y0 += sy; }
        }
    }

    // ------------------------------------------------------------------ loading
    /** the highways of this server, or null while they load (or when there are none known) */
    static Highways forServer(String server, String overrideUrl, String mapUrl, int worldSize) {
        if (server == null || server.isEmpty()) { status = "highways : server not known yet "; return null; }
        synchronized (cache) {
            if (loading.contains(server)) return cache.get(server);
            if (cache.containsKey(server) && !old.contains(server)) return cache.get(server);
            loading.add(server);
        }
        String url = overrideUrl;
        if ((url == null || url.isEmpty()) && WebMap.folder(server) == null && server.contains("Infinity")) {
            synchronized (cache) { loading.remove(server); return cache.get(server); }   // still finding Infinity's folder
        }
        if ((url == null || url.isEmpty()) && WebMap.folder(server) == null && (mapUrl == null || mapUrl.isEmpty())) {
            status = "highways : no highways.json known for " + server + " (add webMap." + server.replace(' ', '_') + "=https://.../unlimited/<n>/ to WaypointBeam.properties)";
            synchronized (cache) { cache.put(server, null); loading.remove(server); }
            return null;
        }
        final String own = url;
        status = "highways : loading for " + server;
        Thread t = new Thread(() -> {
            Highways h = null;
            String address = own;
            String why = null;
            if (!"map".equalsIgnoreCase(own)) {
                try {
                    address = own != null && (own.contains("{x}") || own.toLowerCase(java.util.Locale.ROOT).matches(".*\\.(png|jpe?g|gif|bmp)$")) ? null : WebMap.locate(server, own, WebMap.HIGHWAY_FILES);
                    if (address == null && own != null && !own.isEmpty()) throw new Exception("a picture");
                    if (address == null) throw new Exception("no web map known");
                    List<int[]> segs = parse(download(address));
                    if (segs.isEmpty()) throw new Exception("no highways in " + address);
                    h = new Highways(server, segs);
                    int tn = 0, br = 0;
                    for (int k = 0; k < h.segKind.length; k++) { if (h.segKind[k] == Tolerant.TUNNEL) tn++; else if (h.segKind[k] == Tolerant.BRIDGE) br++; }
                    status = "highways : " + segs.size() + " pieces for " + server + " (" + tn + " in tunnels, " + br + " on bridges)";
                } catch (Throwable e) {
                    why = e.getMessage();
                    Waypoints.logger.info("highways " + address + " : " + e + " (roads are read from the map picture instead)");
                }
            }
            if (h == null && !"map".equalsIgnoreCase(own)) {
                // the highways drawn in red on a second picture of the map (bdew's map viewer)
                try {
                    java.awt.image.BufferedImage flat = WebMap.picture(server, mapUrl, worldSize);
                    String at = "a picture".equals(why) ? Tiles.template(own, "auto") : String.valueOf(WebMap.pictureAddress(server)).replace("sections-flat", "sections-roads");
                    if ("a picture".equals(why) || at.contains("sections-roads")) {
                        status = "highways : reading the Road picture of the map for " + server;
                        java.awt.image.BufferedImage red = at.contains("{x}") ? net.encode.waypointbeam.Tiles.stitch(at, worldSize) : javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(WebMap.bytes(at)));
                        List<int[]> segs = MarkedRoads.pieces(flat, red, worldSize);
                        if (!segs.isEmpty()) {
                            h = new Highways(server, segs);
                            int tn = 0, br = 0;
                            for (int[] s : segs) if (s[4] == Tolerant.TUNNEL) tn++; else if (s[4] == Tolerant.BRIDGE) br++;
                            status = "highways : " + segs.size() + " pieces read off the Road picture for " + server + " (" + tn + " in tunnels, " + br + " on bridges)";
                        }
                    }
                } catch (Throwable e) {
                    Waypoints.logger.info("highways from the Road picture for " + server + " : " + e);
                }
            }
            if (h == null) {
                // no highways file: the roads drawn on the map picture
                try {
                    status = "highways : reading the roads off the map picture for " + server;
                    java.awt.image.BufferedImage img = WebMap.picture(server, mapUrl, worldSize);
                    int ws = worldSize > 0 ? worldSize : img.getWidth();
                    List<int[]> segs = RoadMap.pieces(RoadMap.roadTiles(img, ws), ws);
                    if (segs.isEmpty()) throw new Exception("no roads found on the map picture");
                    h = new Highways(server, segs);
                    status = "highways : no highways file" + (why == null ? "" : " (" + why + ")") + "; " + segs.size() + " road pieces read off the map picture for " + server;
                } catch (Throwable e) {
                    status = "highways : could not load for " + server + " (" + (why != null ? why + "; " : "") + e.getMessage() + ")";
                    Waypoints.logger.warning("highways for " + server + " : " + e);
                }
            }
            synchronized (cache) { if (h != null || !old.contains(server)) cache.put(server, h); old.remove(server); loading.remove(server); }
        }, "waypointbeam-highways");
        t.setDaemon(true);
        t.start();
        synchronized (cache) { return cache.get(server); }
    }

    static Highways loaded(String server) { synchronized (cache) { return cache.get(server); } }

    /**
     * where a highway comes into a deed {x0, y0, x1, y1}: of the road, canal and bridge tiles on its border the one
     * nearest to (x, y); if none crosses it, the nearest one to the deed within 10 tiles of it; or null
     */
    int[] into(int[] box, float x, float y) {
        int[] best = null;
        double least = Double.MAX_VALUE;
        for (int out = 0; out <= 10 && best == null; out++) {
            int x0 = box[0] - out, y0 = box[1] - out, x1 = box[2] + out, y1 = box[3] + out;
            for (int ty = y0; ty <= y1; ty++) for (int tx = x0; tx <= x1; tx += ty == y0 || ty == y1 || x1 == x0 ? 1 : x1 - x0) {
                long k = key(tx, ty);
                if (!tiles.contains(k) && !bridgeTiles.contains(k)) continue;
                double d = Math.hypot(tx - x, ty - y);
                if (d < least) { least = d; best = new int[]{tx, ty}; }
            }
        }
        return best;
    }

    /** forget the loaded highways (Reload in the window) */
    static void reload() { synchronized (cache) { cache.clear(); old.clear(); } status = "highways : reloading"; }

    /** read them again, keeping the loaded ones until then */
    static void recheck() { synchronized (cache) { cache.values().removeIf(java.util.Objects::isNull); old.addAll(cache.keySet()); } }

    /** road pieces from a highways file, whatever its maker's style (see Tolerant) */
    static List<int[]> parse(String text) { return Tolerant.highways(text); }

    private static String download(String address) throws Exception { return WebMap.download(address); }
}
