/*
 * Waypoint Beam - a client mod for Wurm Unlimited.
 *
 * Original mod maker: Meredit (Locath on Discord), who plays Delulu on Sklotopolis Infinity 6.
 * Meredit wrote the original Waypoint Beam 1.0 (the waypoint console command and the beam on a tile).
 * Version 2.0 to 2.4 changes by Axeblade (axeblade346 on the Sklotopolis forums): the options window,
 * the Altar of Three / Bone Altar / custom colour beams, the direction arrow, navigation and saved places.
 */
package net.encode.waypointbeam;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

/**
 * Highways from a second map picture with them drawn on it, as bdew's version of jonneh's map viewer makes
 * (its Road button): sections-roads/ is the flat map with a red pixel on each catseye and an orange one on each
 * waystone, also on those in tunnels and on bridges, all in the same red. What is under the red on the flat map
 * tells them apart: a bridge's own colour is a bridge, a paved tile a road, anything else (grass, rock, water)
 * means the highway runs under the ground there, a tunnel.
 */
final class MarkedRoads {

    private MarkedRoads() { }

    private static boolean mark(int rgb) { int p = rgb & 0xffffff; return p == 0xff0000 || p == 0xffa500; }

    /** the colours jonneh's viewer draws bridges in (wood, marble, pottery / slate, stone) */
    private static boolean bridge(int rgb) { int p = rgb & 0xffffff; return p == 8089440 || p == 13156783 || p == 7627852 || p == 5592405; }

    /** highway pieces {x0, y0, x1, y1, kind} */
    static List<int[]> pieces(BufferedImage flat, BufferedImage roads, int worldSize) {
        int n = worldSize > 0 ? worldSize : roads.getWidth();
        float s = roads.getWidth() / (float) n;
        if (s < 1f) return new ArrayList<>();
        boolean have = flat != null && flat.getWidth() == roads.getWidth() && flat.getHeight() == roads.getHeight();
        BitSet paved = have ? RoadMap.roadTiles(flat, n) : null;
        BitSet[] kind = {new BitSet(n * n), new BitSet(n * n), new BitSet(n * n)};     // by Tolerant.BRIDGE, TUNNEL, ROAD
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            int px = (int) ((x + 0.5f) * s), py = (int) ((y + 0.5f) * s);
            int p = roads.getRGB(px, py);
            if (!mark(p)) continue;
            int under = have ? flat.getRGB(px, py) : 0;
            if (have && mark(under)) continue;                  // red on the flat map too: not a highway's red
            int k = !have || paved.get(y * n + x) ? Tolerant.ROAD : bridge(under) ? Tolerant.BRIDGE : Tolerant.TUNNEL;
            kind[k].set(y * n + x);
        }
        // a highway does not dive for one or two tiles: a catseye beside the road, a tile in an odd colour
        settle(kind[Tolerant.TUNNEL], kind[Tolerant.ROAD], n, 3);
        settle(kind[Tolerant.BRIDGE], kind[Tolerant.ROAD], n, 1);
        List<int[]> out = new ArrayList<>();
        for (int k = 0; k < 3; k++) for (int[] p : RoadMap.pieces(kind[k], n)) { p[4] = k; out.add(p); }
        return out;
    }

    /** groups of joined tiles of at most max tiles become the other kind */
    private static void settle(BitSet from, BitSet to, int n, int max) {
        BitSet seen = new BitSet(n * n);
        for (int i = from.nextSetBit(0); i >= 0; i = from.nextSetBit(i + 1)) {
            if (seen.get(i)) continue;
            List<Integer> group = new ArrayList<>();
            group.add(i);
            seen.set(i);
            for (int g = 0; g < group.size(); g++) {
                int u = group.get(g), ux = u % n, uy = u / n;
                for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) {
                    int vx = ux + dx, vy = uy + dy, v = vy * n + vx;
                    if (vx < 0 || vy < 0 || vx >= n || vy >= n || seen.get(v) || !from.get(v)) continue;
                    seen.set(v);
                    group.add(v);
                }
            }
            if (group.size() <= max) for (int u : group) { to.set(u); from.clear(u); }
        }
    }
}
