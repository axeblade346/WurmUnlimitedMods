/*
 * Waypoint Beam - a client mod for Wurm Unlimited.
 *
 * Original mod maker: Meredit (Locath on Discord), who plays Delulu on Sklotopolis Infinity 6.
 * Meredit wrote the original Waypoint Beam 1.0 (the waypoint console command and the beam on a tile).
 * Version 2.0 to 2.3 changes by Axeblade (axeblade346 on the Sklotopolis forums): the options window,
 * the Altar of Three / Bone Altar / custom colour beams, the direction arrow, navigation and saved places.
 */
package net.encode.waypointbeam;

import com.wurmonline.client.game.NearTerrainDataBuffer;
import com.wurmonline.client.game.World;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Finds a way from you to the waypoint: along the server's highways as far as they help, and off the
 * highways over tiles no steeper than maxSlope (dirt units, 20 by default; the game only knows the land
 * around you, so slopes are checked there and the rest is planned straight). Deeds cost extra to cross,
 * so the way goes around them when that is not much longer.
 *
 * 1. Highways as a graph (Highways): the way may walk from you to any of the nearest highway ends,
 *    follow highways, and walk from a highway end to the waypoint; or just walk there. Dijkstra picks the cheapest.
 * 2. Each walk off the highways becomes tiles by A* over the land (slope and deed checks); highway
 *    pieces become the tiles along them.
 */
final class Nav {

    // settings (Waypoints sets them)
    static volatile float maxSlope = 20f;          // dirt units between corners of one tile
    static volatile float highwayCost = 0.75f;      // a highway tile costs this much of a land tile
    static volatile float deedCost = 3f;           // a deed tile costs this many land tiles (0 or 1 = ignore deeds)
    static volatile int heightRadius = 120;        // tiles around you whose heights are trusted
    static volatile boolean avoidFences = true;    // fences and walls block; gates you may open and open ones do not
    static volatile float waterCost = 10f;         // a deep or unknown water tile costs this many land tiles (1 = ignore water)
    static volatile float shallowCost = 2.5f;      // a tile under less than a metre of water
    static volatile boolean avoidThorns = true;    // thorn bushes hurt: the way goes around them (near you)

    /**
     * fences and walls on the ground, as the edges between tiles they stand on. The game's own list of
     * buildings, walls and fences (the same one its deed exporter and the Road Planner mod read): a fence
     * from (x, y) to (x + 1, y) lies between tiles (x, y - 1) and (x, y); one from (x, y) to (x, y + 1)
     * between (x - 1, y) and (x, y). Gates you may pass (or that stand open) and unfinished fences let you through.
     */
    static final class Fences {
        final java.util.Set<Long> h = new java.util.HashSet<>(), v = new java.util.HashSet<>();
        int fences, gates;

        static Fences of(com.wurmonline.client.renderer.structures.StructureData[] all) {
            Fences f = new Fences();
            if (all == null) return f;
            for (com.wurmonline.client.renderer.structures.StructureData d : all) {
                try {
                    if (d == null || d.getLayer() != 0 || d.getHeightOffset() != 0) continue;
                    int x0, y0, x1, y1;
                    boolean pass;
                    if (d instanceof com.wurmonline.client.renderer.structures.FenceData) {
                        com.wurmonline.client.renderer.structures.FenceData fd = (com.wurmonline.client.renderer.structures.FenceData) d;
                        x0 = fd.getTileX(); y0 = fd.getTileY(); x1 = fd.getTileXEnd(); y1 = fd.getTileYEnd();
                        boolean gate = fd.isGate();
                        if (gate) f.gates++;
                        pass = !fd.isComplete() || com.wurmonline.client.renderer.structures.FenceData.isAlwaysOpen(fd.getType())
                                || (gate && (fd.getMayPass() || fd.isOpen()));
                    } else if (d instanceof com.wurmonline.client.renderer.structures.WallData) {
                        com.wurmonline.client.renderer.structures.WallData wd = (com.wurmonline.client.renderer.structures.WallData) d;
                        x0 = wd.getTileX(); y0 = wd.getTileY(); x1 = wd.getTileXEnd(); y1 = wd.getTileYEnd();
                        boolean gate = wd.isGate();
                        if (gate) f.gates++;
                        pass = !wd.isComplete() || (gate && wd.getMayPass());
                    } else continue;
                    if (pass) continue;
                    f.fences++;
                    if (y0 == y1) for (int x = Math.min(x0, x1); x < Math.max(x0, x1); x++) f.h.add(Highways.key(x, y0));
                    else if (x0 == x1) for (int y = Math.min(y0, y1); y < Math.max(y0, y1); y++) f.v.add(Highways.key(x0, y));
                } catch (RuntimeException ignored) {
                    // a building part that is being changed
                }
            }
            return f;
        }

        /** a step of one tile from (x, y) by (dx, dy), dx or dy 0, crosses a fence */
        boolean blocks(int x, int y, int dx, int dy) {
            if (dx == 1) return v.contains(Highways.key(x + 1, y));
            if (dx == -1) return v.contains(Highways.key(x, y));
            if (dy == 1) return h.contains(Highways.key(x, y + 1));
            if (dy == -1) return h.contains(Highways.key(x, y));
            return false;
        }
    }

    static final class Route {
        final int[] x, y;            // the tiles, you first
        final int highwayTiles;
        final String note;
        float[] floor;               // each tile's height in metres where it is not the ground (cave floor, bridge deck); NaN = the ground
        byte[] layer;                // each tile: 0 ground, 1 tunnel highway, 2 bridge (null = all ground)
        boolean cave;                // planned in a cave
        boolean boat, reached;       // planned by BoatNav; it found a way all along
        int goalX, goalY;            // BoatNav: what it was planned for, to use it again
        float maxGround;
        WaterMap seaMap;
        Route(int[] x, int[] y, int highwayTiles, String note) { this.x = x; this.y = y; this.highwayTiles = highwayTiles; this.note = note; }
        int length() { return x.length; }
    }

    private static final int NEAREST = 40;   // highway ends looked at near you and near the waypoint

    private Nav() { }

    /** plans a route; called on a background thread */
    static Route plan(World world, int sx, int sy, int tx, int ty, Highways hw, boolean useHighways, Fences fences, WaterMap water, Bridges bridges, Travel travel, Route old) {
        int playerX = (int) (world.getPlayerPosX() / 4f), playerY = (int) (world.getPlayerPosY() / 4f);
        if (travel.kind == Travel.BOAT)
            return BoatNav.plan(world.getNearTerrainBuffer(), world.getWorldSize(), playerX, playerY, sx, sy, tx, ty, water, hw, travel.maxGround, old);
        Land land = new Land(world.getNearTerrainBuffer(), hw, playerX, playerY, fences, water);
        land.swims = travel.kind == Travel.BOTH;
        land.bridges = bridges;
        land.playerH = world.getPlayerPosH();
        List<int[]> legs = new ArrayList<>();   // {x0, y0, x1, y1, highway 1/0}
        if (useHighways && hw != null && hw.nx.length > 0) legs = graphLegs(hw, sx, sy, tx, ty, land);
        if (legs.isEmpty()) legs.add(new int[]{sx, sy, tx, ty, 0});

        IntList rx = new IntList(), ry = new IntList(), rl = new IntList(), rh = new IntList();   // rh: 1 = on a highway
        String note = null;
        for (int[] leg : legs) {
            int before = rx.size;
            if (leg[4] >= 1) {
                final int lay = leg[4] == 2 ? 1 : leg[4] == 3 ? 2 : 0;
                Highways.line(leg[0], leg[1], leg[2], leg[3], (x, y) -> { rx.add(x); ry.add(y); rl.add(lay); rh.add(1); });
            } else {
                int[][] p = land.walk(leg[0], leg[1], leg[2], leg[3]);
                if (p == null) {
                    note = "no way found under the slope limit near you; showing the straight way";
                    Highways.line(leg[0], leg[1], leg[2], leg[3], (x, y) -> { rx.add(x); ry.add(y); rl.add(0); rh.add(hw != null && hw.isHighway(x, y) ? 1 : 0); });
                } else {
                    for (int[] t : p) { rx.add(t[0]); ry.add(t[1]); rl.add(t[2] == 1 ? 2 : 0); rh.add(hw != null && (t[2] == 1 ? hw.bridgeTiles.contains(Highways.key(t[0], t[1])) : hw.isHighway(t[0], t[1])) ? 1 : 0); }
                }
            }
            // the next leg starts where this one ended: drop the doubled tile
            if (rx.size > 1 && before > 0 && rx.get(before) == rx.get(before - 1) && ry.get(before) == ry.get(before - 1)) { rx.remove(before); ry.remove(before); rl.remove(before); rh.remove(before); }
        }
        // no doubling back: where the way comes back to a tile it has been on (or next to where you stand), cut the loop out
        // (a tile on a bridge and the same tile under it are different places)
        int[] ax = rx.toArray(), ay = ry.toArray(), al = rl.toArray(), ah = rh.toArray();
        java.util.Map<Long, Integer> last = new java.util.HashMap<>();
        for (int i = 0; i < ax.length; i++) last.put(Highways.key(ax[i], ay[i]) * 3 + al[i], i);
        IntList cx = new IntList(), cy = new IntList(), cl = new IntList(), ch = new IntList();
        int startCut = 0;
        for (int i = 0; i < ax.length; i++) if (Math.max(Math.abs(ax[i] - sx), Math.abs(ay[i] - sy)) <= 1 && al[i] != 1) startCut = i;
        cx.add(sx); cy.add(sy); cl.add(ax.length > 0 && startCut == 0 ? al[0] : 0); ch.add(0);
        for (int i = Math.max(1, startCut); i < ax.length; i++) {
            Integer j = last.get(Highways.key(ax[i], ay[i]) * 3 + al[i]);
            if (j != null && j > i) i = j;
            if (ax[i] == cx.get(cx.size - 1) && ay[i] == cy.get(cy.size - 1) && al[i] == cl.get(cl.size - 1)) continue;
            cx.add(ax[i]); cy.add(ay[i]); cl.add(al[i]); ch.add(ah[i]);
        }
        int[] fx = cx.toArray(), fy = cy.toArray(), fl = cl.toArray(), fh = ch.toArray();
        int hwTiles = 0;
        for (int v : fh) hwTiles += v;
        Route r = new Route(fx, fy, hwTiles, note);
        r.layer = new byte[fx.length];
        r.floor = new float[fx.length];
        for (int i = 0; i < fx.length; i++) {
            r.layer[i] = (byte) fl[i];
            Bridges.Part bp = fl[i] == 2 && bridges != null ? bridges.deck(fx[i], fy[i]) : null;
            r.floor[i] = bp != null ? bp.height : Float.NaN;
        }
        return r;
    }

    /** the cheapest mix of walking and highways from S to T, as legs; empty if just walking is best */
    /**
     * The cheapest mix of walking and highways from S to T, as legs; empty if just walking is best.
     * Besides the ends of the highway pieces, the way may join a highway anywhere along it (the point of a
     * nearby piece nearest you) and leave it anywhere (the point nearest the waypoint): standing on a highway
     * you just follow it, instead of walking back to where the piece starts.
     */
    static List<int[]> graphLegs(Highways hw, int sx, int sy, int tx, int ty, Land land) {
        int n = hw.nx.length;
        int S = n, T = n + 1;
        List<int[]> virt = new ArrayList<>();                       // {x, y}
        java.util.Map<Integer, List<double[]>> extra = new java.util.HashMap<>();   // node -> {to, cost, highway 1/0}
        List<double[]> fromS = new ArrayList<>();
        boolean[] broken = new boolean[hw.pieces];
        int brokenCount = 0;
        if (land.bridges != null) for (int i = 0; i < hw.pieces; i++) if (land.bridges.broken(hw, i)) { broken[i] = true; brokenCount++; }
        lastBroken = brokenCount;
        int[] nearS = nearest(hw, sx, sy), nearT = nearest(hw, tx, ty);
        for (int i : nearS) fromS.add(new double[]{i, walkCost(sx, sy, hw.nx[i], hw.ny[i], land), 0});
        fromS.add(new double[]{T, walkCost(sx, sy, tx, ty, land), 0});
        List<int[]> sJoins = new ArrayList<>();          // {piece, node}
        for (int[] p : joinPoints(hw, sx, sy, broken)) {            // join a piece part-way along
            int v = n + 2 + virt.size();
            sJoins.add(new int[]{p[0], v});
            virt.add(new int[]{p[1], p[2]});
            fromS.add(new double[]{v, walkCost(sx, sy, p[1], p[2], land), 0});
            int sa = hw.segA[p[0]], sb = hw.segB[p[0]];
            int lk = hw.segLeg[p[0]];
            extra.computeIfAbsent(v, k -> new ArrayList<>()).add(new double[]{sa, Math.hypot(p[1] - hw.nx[sa], p[2] - hw.ny[sa]) * highwayCost, lk});
            extra.get(v).add(new double[]{sb, Math.hypot(p[1] - hw.nx[sb], p[2] - hw.ny[sb]) * highwayCost, lk});
        }
        for (int[] p : joinPoints(hw, tx, ty, broken)) {            // leave a piece part-way along
            int v = n + 2 + virt.size();
            virt.add(new int[]{p[1], p[2]});
            int sa = hw.segA[p[0]], sb = hw.segB[p[0]];
            int lk = hw.segLeg[p[0]];
            extra.computeIfAbsent(sa, k -> new ArrayList<>()).add(new double[]{v, Math.hypot(p[1] - hw.nx[sa], p[2] - hw.ny[sa]) * highwayCost, lk});
            extra.computeIfAbsent(sb, k -> new ArrayList<>()).add(new double[]{v, Math.hypot(p[1] - hw.nx[sb], p[2] - hw.ny[sb]) * highwayCost, lk});
            extra.computeIfAbsent(v, k -> new ArrayList<>()).add(new double[]{T, walkCost(p[1], p[2], tx, ty, land), 0});
            for (int[] j : sJoins) if (j[0] == p[0]) {        // joined and left on the same piece: straight along it
                int[] js = virt.get(j[1] - n - 2);
                extra.computeIfAbsent(j[1], k -> new ArrayList<>()).add(new double[]{v, Math.hypot(p[1] - js[0], p[2] - js[1]) * highwayCost, hw.segLeg[p[0]]});
            }
        }
        int total = n + 2 + virt.size();
        double[] dist = new double[total];
        int[] prev = new int[total];
        int[] viaHighway = new int[total];   // the leg kind that reached each node (0 walk)
        Arrays.fill(dist, Double.MAX_VALUE);
        Arrays.fill(prev, -1);
        boolean[] isNearT = new boolean[n];
        for (int i : nearT) isNearT[i] = true;
        PriorityQueue<double[]> q = new PriorityQueue<>((x, y) -> Double.compare(x[0], y[0]));
        dist[S] = 0;
        q.add(new double[]{0, S});
        while (!q.isEmpty()) {
            double[] e = q.poll();
            int u = (int) e[1];
            if (e[0] > dist[u]) continue;
            if (u == T) break;
            if (u == S) {
                for (double[] ed : fromS) relax(q, dist, prev, viaHighway, S, (int) ed[0], ed[1], 0);
                continue;
            }
            if (u < n) {
                for (int[] ed : hw.edges[u]) {
                    if (ed[4] >= 0 && broken[ed[4]]) continue;   // a bridge that is not there (any more)
                    double c = ed[1] / 100.0 * (ed[2] == 1 ? highwayCost : 1.0);
                    relax(q, dist, prev, viaHighway, u, ed[0], c, ed[2] == 1 ? ed[3] : 0);
                }
                if (isNearT[u]) relax(q, dist, prev, viaHighway, u, T, walkCost(hw.nx[u], hw.ny[u], tx, ty, land), 0);
            }
            List<double[]> ex = extra.get(u);
            if (ex != null) for (double[] ed : ex) relax(q, dist, prev, viaHighway, u, (int) ed[0], ed[1], (int) ed[2]);
        }
        List<int[]> legs = new ArrayList<>();
        if (prev[T] == S || prev[T] < 0) return legs;   // walking straight there is best
        List<Integer> chain = new ArrayList<>();
        for (int v = T; v != -1; v = prev[v]) chain.add(0, v);
        for (int k = 0; k + 1 < chain.size(); k++) {
            int a = chain.get(k), b = chain.get(k + 1);
            int ax = a == S ? sx : a < n ? hw.nx[a] : virt.get(a - n - 2)[0], ay = a == S ? sy : a < n ? hw.ny[a] : virt.get(a - n - 2)[1];
            int bx = b == T ? tx : b < n ? hw.nx[b] : virt.get(b - n - 2)[0], by = b == T ? ty : b < n ? hw.ny[b] : virt.get(b - n - 2)[1];
            int kind = viaHighway[b];
            // join with the previous leg when it is the same kind, so walks stay one A*
            if (!legs.isEmpty()) {
                int[] last = legs.get(legs.size() - 1);
                if (last[4] == 0 && kind == 0) { last[2] = bx; last[3] = by; continue; }
            }
            legs.add(new int[]{ax, ay, bx, by, kind});
        }
        return legs;
    }

    /** {piece, x, y}: the point of each of the (up to 8) nearest highway pieces that is nearest (x, y), within 60 tiles */
    private static List<int[]> joinPoints(Highways hw, int x, int y, boolean[] broken) {
        List<double[]> found = new ArrayList<>();
        for (int i = 0; i < hw.segA.length; i++) {
            int a = hw.segA[i], b = hw.segB[i];
            if (a == b || broken[i] || hw.segKind[i] == Tolerant.TUNNEL) continue;   // a tunnel is only entered at its ends
            double ax = hw.nx[a], ay = hw.ny[a], bx = hw.nx[b], by = hw.ny[b];
            double dx = bx - ax, dy = by - ay, len2 = dx * dx + dy * dy;
            double t = Math.max(0, Math.min(1, ((x - ax) * dx + (y - ay) * dy) / len2));
            double px = ax + t * dx, py = ay + t * dy;
            double d = Math.hypot(px - x, py - y);
            if (hw.segKind[i] == Tolerant.BRIDGE && d > 1.5) continue;   // a bridge only from on it (its ends are nodes)
            if (d <= 60 && t > 0 && t < 1) found.add(new double[]{d, i, Math.round(px), Math.round(py)});
        }
        found.sort((p, q) -> Double.compare(p[0], q[0]));
        List<int[]> out = new ArrayList<>();
        for (int k = 0; k < Math.min(8, found.size()); k++) out.add(new int[]{(int) found.get(k)[1], (int) found.get(k)[2], (int) found.get(k)[3]});
        return out;
    }

    static volatile int lastBroken;   // highway bridge pieces near you found broken in the last plan

    private static void relax(PriorityQueue<double[]> q, double[] dist, int[] prev, int[] via, int u, int v, double c, int hwEdge) {
        double d = dist[u] + c;
        if (d < dist[v]) { dist[v] = d; prev[v] = u; via[v] = hwEdge; q.add(new double[]{d, v}); }
    }

    /** a walk's cost, guessed from its length (deeds on the straight line cost extra) */
    private static double walkCost(int x0, int y0, int x1, int y1, Land land) {
        double d = Math.hypot(x1 - x0, y1 - y0);
        final boolean wet = waterCost > 1f && land.water != null && !land.swims;
        if ((deedCost > 1f || wet) && d < 1500) {
            double[] extra = {0};
            final boolean deedsToo = d < 400;
            Highways.line(x0, y0, x1, y1, (x, y) -> {
                if (deedCost > 1f && deedsToo && WebMap.deed(x, y) == 1) extra[0] += deedCost - 1f;
                if (wet && land.water.isWater(x, y)) extra[0] += waterCost - 1f;
            });
            d += extra[0] * 0.5;   // half: the walk can usually go around
        }
        return d * 1.05;   // a walk is never quite straight
    }

    static int[] nearestForTest(Highways hw, int x, int y) { return nearest(hw, x, y); }

    private static int[] nearest(Highways hw, int x, int y) {
        int n = hw.nx.length, k = Math.min(NEAREST, n);
        int[] best = new int[k];
        double[] bd = new double[k];
        Arrays.fill(bd, Double.MAX_VALUE);
        for (int i = 0; i < n; i++) {
            if (!hw.walkable[i]) continue;   // under the ground, or the middle of a bridge
            double d = (hw.nx[i] - x) * (double) (hw.nx[i] - x) + (hw.ny[i] - y) * (double) (hw.ny[i] - y);
            if (d >= bd[k - 1]) continue;
            int j = k - 1;
            while (j > 0 && bd[j - 1] > d) { bd[j] = bd[j - 1]; best[j] = best[j - 1]; j--; }
            bd[j] = d; best[j] = i;
        }
        return best;
    }

    // ================================================================== caves
    /**
     * In a cave the game only knows the cave about 32 tiles around you (open tiles and their floor heights;
     * the same data the Road Planner mod keeps). The way goes over open cave tiles no steeper than maxSlope,
     * to the waypoint if it is in reach, otherwise to the tile that leaves the least to go (how far it is to
     * walk there plus the straight distance on to the waypoint); a cave exit counts like any other tile.
     * Planned again every few tiles you walk, so it follows the cave as more of it is known.
     */
    static Route caveRoute(com.wurmonline.client.game.CaveDataBuffer cb, int px, int py, int tx, int ty) {
        final int R = 32, W = 2 * R + 1;
        int x0 = px - R, y0 = py - R;
        boolean[] open = new boolean[W * W];
        float[] floor = new float[W * W];
        for (int j = 0; j < W; j++) for (int i = 0; i < W; i++) {
            int x = x0 + i, y = y0 + j;
            if (x < 0 || y < 0) continue;
            try {
                com.wurmonline.mesh.Tiles.Tile t = cb.getTileType(x, y);
                if (t == null || com.wurmonline.mesh.Tiles.isSolidCave(t)) continue;
                short a = cb.getRawFloor(x, y), b = cb.getRawFloor(x + 1, y), c = cb.getRawFloor(x, y + 1), d = cb.getRawFloor(x + 1, y + 1);
                if (a == -100 || b == -100 || c == -100 || d == -100) continue;   // the buffer's "no data here"
                int steep = Math.max(Math.max(Math.abs(a - b), Math.abs(c - d)), Math.max(Math.abs(a - c), Math.abs(b - d)));
                if (steep > maxSlope && !(x == px && y == py)) continue;
                open[j * W + i] = true;
                floor[j * W + i] = (a + b + c + d) / 40f;   // dirt units (0.1 m) to metres
            } catch (RuntimeException ignored) {
                // outside the cave data
            }
        }
        int start = R * W + R;
        open[start] = true;
        float[] dist = new float[W * W];
        java.util.Arrays.fill(dist, Float.MAX_VALUE);
        int[] from = new int[W * W];
        dist[start] = 0;
        from[start] = -1;
        PriorityQueue<float[]> q = new PriorityQueue<>((p1, p2) -> Float.compare(p1[0], p2[0]));
        q.add(new float[]{0, start});
        int[] dx = {1, -1, 0, 0, 1, 1, -1, -1}, dy = {0, 0, 1, -1, 1, -1, 1, -1};
        while (!q.isEmpty()) {
            float[] e = q.poll();
            int u = (int) e[1];
            if (e[0] > dist[u]) continue;
            int ui = u % W, uj = u / W;
            for (int k = 0; k < 8; k++) {
                int vi = ui + dx[k], vj = uj + dy[k];
                if (vi < 0 || vj < 0 || vi >= W || vj >= W || !open[vj * W + vi]) continue;
                if (k >= 4 && (!open[uj * W + vi] || !open[vj * W + ui])) continue;   // no cutting rock corners
                float nd = dist[u] + (k >= 4 ? 1.4142f : 1f);
                int v = vj * W + vi;
                if (nd < dist[v]) { dist[v] = nd; from[v] = u; q.add(new float[]{nd, v}); }
            }
        }
        int best = start;
        double bestScore = Math.hypot(tx - px, ty - py);
        for (int v = 0; v < W * W; v++) {
            if (dist[v] == Float.MAX_VALUE) continue;
            int x = x0 + v % W, y = y0 + v / W;
            double score = dist[v] + Math.hypot(tx - x, ty - y);
            if (x == tx && y == ty) score -= 1000;   // the waypoint itself is in reach
            if (score < bestScore - 0.01) { bestScore = score; best = v; }
        }
        IntList rx = new IntList(), ry = new IntList();
        List<Float> fl = new ArrayList<>();
        List<Integer> chain = new ArrayList<>();
        for (int v = best; v != -1; v = from[v]) chain.add(0, v);
        for (int v : chain) { rx.add(x0 + v % W); ry.add(y0 + v / W); fl.add(floor[v]); }
        Route r = new Route(rx.toArray(), ry.toArray(), 0, chain.size() <= 1 ? "in a cave: no open way nearer the waypoint is known yet" : "in a cave");
        r.floor = new float[fl.size()];
        for (int i = 0; i < fl.size(); i++) r.floor[i] = fl.get(i);
        r.cave = true;
        return r;
    }

    // ================================================================== the land around you
    /** heights (where known), deeds and highways, for A* walks */
    static final class Land {
        private final NearTerrainDataBuffer buf;
        private final Highways hw;
        private final int px, py;
        final Fences fences;
        final WaterMap water;
        Bridges bridges;          // finished bridges near you (null = none known)
        float playerH = Float.NaN;
        boolean swims;            // on a crocodile: water is as good as land, and what is under water is no slope

        Land(NearTerrainDataBuffer buf, Highways hw, int px, int py, Fences fences, WaterMap water) {
            this.buf = buf;
            this.hw = hw;
            this.px = px;
            this.py = py;
            this.fences = fences;
            this.water = water;
        }

        /** water over the tile in metres (0 = dry), from the heights near you or the web map further away (-1 = deep, not known how deep) */
        float waterDepth(int x, int y) {
            if (buf != null && known(x, y)) {
                float a = buf.getHeight(x, y), b = buf.getHeight(x + 1, y), c = buf.getHeight(x, y + 1), d = buf.getHeight(x + 1, y + 1);
                float avg = (a + b + c + d) / 4f;
                return avg < 0f ? -avg : 0f;
            }
            return water != null && water.isWater(x, y) ? -1f : 0f;
        }

        boolean known(int x, int y) { return Math.abs(x - px) < heightRadius && Math.abs(y - py) < heightRadius; }

        /** the tile's steepest edge in dirt units (10 per metre), or 0 where heights are not known */
        float slope(int x, int y) {
            if (buf == null || !known(x, y)) return 0f;
            float a = buf.getHeight(x, y), b = buf.getHeight(x + 1, y), c = buf.getHeight(x, y + 1), d = buf.getHeight(x + 1, y + 1);
            if (swims) { a = Math.max(a, 0f); b = Math.max(b, 0f); c = Math.max(c, 0f); d = Math.max(d, 0f); }
            float m = Math.max(Math.max(Math.abs(a - b), Math.abs(c - d)), Math.max(Math.abs(a - c), Math.abs(b - d)));
            return m * 10f;
        }

        double cost(int x, int y) {
            if (hw != null && hw.isHighway(x, y)) return highwayCost;
            double c = 1.0;
            if (waterCost > 1f && !swims) {
                float w = waterDepth(x, y);
                if (w < 0f || w > 1f) c = waterCost; else if (w > 0.05f) c = shallowCost;
            }
            if (deedCost > 1f && WebMap.deed(x, y) == 1) c = Math.max(c, deedCost);
            return c;
        }

        private boolean fence(int x, int y, int dx, int dy) { return avoidFences && fences != null && fences.blocks(x, y, dx, dy); }

        /**
         * A* from (x0,y0) to (x1,y1) inside a box around them; null if every way is too steep. Tiles {x, y, on a bridge 1/0}.
         * Each tile is a place on the ground and, where a finished bridge is, a place on its deck: the deck is
         * reached only from the ground beyond its ends, walking along it, and left the same way.
         */
        int[][] walk(int x0, int y0, int x1, int y1) {
            if (x0 == x1 && y0 == y1) return new int[][]{{x0, y0, 0}};
            int margin = 40;
            int minX = Math.min(x0, x1) - margin, minY = Math.min(y0, y1) - margin;
            int w = Math.abs(x1 - x0) + 2 * margin + 1, h = Math.abs(y1 - y0) + 2 * margin + 1;
            if ((long) w * h > 900_000L) {
                // too far for a full search: search the part near you, then go straight
                double len = Math.hypot(x1 - x0, y1 - y0);
                int mx = (int) Math.round(x0 + (x1 - x0) * 300 / len), my = (int) Math.round(y0 + (y1 - y0) * 300 / len);
                int[][] near = walk(x0, y0, mx, my);
                if (near == null) return null;
                List<int[]> out = new ArrayList<>(Arrays.asList(near));
                Highways.line(mx, my, x1, y1, (x, y) -> { int[] last = out.get(out.size() - 1); if (last[0] != x || last[1] != y) out.add(new int[]{x, y, 0}); });
                return out.toArray(new int[0][]);
            }
            int cells = w * h, size = cells * 2;            // state = cell * 2 + (on a deck 1 / ground 0)
            float[] g = new float[size];
            Arrays.fill(g, Float.MAX_VALUE);
            int[] from = new int[size];
            byte[] state = new byte[size];   // 0 new, 1 open, 2 done, 3 blocked (checked)
            int startCell = (x0 - minX) + (y0 - minY) * w, goalCell = (x1 - minX) + (y1 - minY) * w;
            int start = startCell * 2;
            Bridges.Part here = bridges == null ? null : bridges.deck(x0, y0);
            if (here != null && !Float.isNaN(playerH) && !Float.isNaN(here.height) && Math.abs(playerH - here.height) < 1.5f
                    && x0 == px && y0 == py) start = startCell * 2 + 1;   // you stand on the bridge
            PriorityQueue<float[]> open = new PriorityQueue<>((a, b) -> Float.compare(a[0], b[0]));
            g[start] = 0;
            from[start] = -1;
            open.add(new float[]{heur(x0, y0, x1, y1), start});
            int[] dx = {1, -1, 0, 0, 1, 1, -1, -1}, dy = {0, 0, 1, -1, 1, -1, 1, -1};
            int steps = 0, reached = -1;
            while (!open.isEmpty()) {
                float[] e = open.poll();
                int u = (int) e[1];
                if (state[u] == 2) continue;
                state[u] = 2;
                int uc = u >> 1;
                boolean uDeck = (u & 1) == 1;
                if (uc == goalCell) { reached = u; break; }
                if (++steps > 900_000) return null;
                int ux = uc % w, uy = uc / w;
                int ax = ux + minX, ay = uy + minY;
                Bridges.Part up = uDeck ? bridges.deck(ax, ay) : null;
                for (int k = 0; k < 8; k++) {
                    int vx = ux + dx[k], vy = uy + dy[k];
                    if (vx < 0 || vy < 0 || vx >= w || vy >= h) continue;
                    int vc = vx + vy * w;
                    int wx = vx + minX, wy = vy + minY;
                    Bridges.Part vp = bridges == null ? null : bridges.deck(wx, wy);
                    // the ways on: ground to ground, ground onto a bridge's end, along a bridge, off a bridge's end
                    for (int toDeck = 0; toDeck <= 1; toDeck++) {
                        if (toDeck == 1 && vp == null) continue;
                        int v = vc * 2 + toDeck;
                        if (state[v] == 2 || state[v] == 3) continue;
                        float c;
                        if (uDeck || toDeck == 1) {
                            if (k >= 4) continue;                                   // bridges: straight steps only
                            if (uDeck && toDeck == 1) { if (up == null || vp.bridge != up.bridge || !bridges.along(up, dx[k], dy[k])) continue; }
                            else if (uDeck) { if (up == null || !bridges.along(up, dx[k], dy[k])) continue;
                                Bridges.Part under = bridges.parts.get(Highways.key(wx, wy)); if (under != null && under.bridge == up.bridge) continue;   // off only at its ends, not into a gap
                                if (vc != goalCell && blocked(wx, wy)) continue; }
                            else {                                                   // ground onto the deck: from beyond its end
                                Bridges.Part mine = bridges.parts.get(Highways.key(ax, ay));
                                if (mine != null && mine.bridge == vp.bridge) continue;   // from under it: no
                                if (!bridges.along(vp, dx[k], dy[k])) continue;
                            }
                            c = toDeck == 1 ? (hw != null && hw.bridgeTiles.contains(Highways.key(wx, wy)) ? highwayCost : 1f) : (float) cost(wx, wy);
                        } else {
                            if (vc != goalCell && blocked(wx, wy)) { state[v] = 3; continue; }
                            if (k < 4) {
                                if (fence(ax, ay, dx[k], dy[k])) continue;
                            } else {
                                // a diagonal step: no squeezing past steep corners, and both ways round the corner free of fences
                                if (blocked(ax + dx[k], ay) || blocked(ax, ay + dy[k])) continue;
                                if (fence(ax, ay, dx[k], 0) || fence(ax + dx[k], ay, 0, dy[k]) || fence(ax, ay, 0, dy[k]) || fence(ax, ay + dy[k], dx[k], 0)) continue;
                            }
                            c = (float) (cost(wx, wy) * (k >= 4 ? 1.4142f : 1f));
                        }
                        float ng = g[u] + c;
                        if (ng < g[v]) {
                            g[v] = ng;
                            from[v] = u;
                            state[v] = 1;
                            open.add(new float[]{ng + heur(wx, wy, x1, y1), v});
                        }
                    }
                }
            }
            if (reached < 0) return null;
            List<int[]> out = new ArrayList<>();
            for (int v = reached; v != -1; v = from[v]) { int c = v >> 1; out.add(0, new int[]{c % w + minX, c / w + minY, v & 1}); }
            return out.toArray(new int[0][]);
        }

        /** a thorn bush (it hurts, and a few of them can kill): never walked through, also not on a highway */
        boolean thorn(int x, int y) {
            if (!avoidThorns || buf == null || !known(x, y)) return false;
            try {
                com.wurmonline.mesh.Tiles.Tile t = com.wurmonline.mesh.Tiles.getTile(buf.getRawType(x, y));
                return t == com.wurmonline.mesh.Tiles.Tile.TILE_BUSH_THORN || t == com.wurmonline.mesh.Tiles.Tile.TILE_MYCELIUM_BUSH_THORN
                        || t == com.wurmonline.mesh.Tiles.Tile.TILE_ENCHANTED_BUSH_THORN;
            } catch (RuntimeException e) {
                return false;
            }
        }

        private boolean blocked(int x, int y) {
            if (thorn(x, y)) return true;
            if (hw != null && hw.isHighway(x, y)) return false;   // highways are always fine
            return slope(x, y) > maxSlope;
        }

        private static float heur(int x, int y, int tx, int ty) { return (float) Math.hypot(tx - x, ty - y); }
    }

    /** a growing list of ints */
    static final class IntList {
        int[] a = new int[256];
        int size;
        void add(int v) { if (size == a.length) a = Arrays.copyOf(a, size * 2); a[size++] = v; }
        int get(int i) { return a[i]; }
        void remove(int i) { System.arraycopy(a, i + 1, a, i, size - i - 1); size--; }
        int[] toArray() { return Arrays.copyOf(a, size); }
    }
}
