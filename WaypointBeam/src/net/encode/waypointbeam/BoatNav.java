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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.List;

/**
 * The way for a boat: only over water deep enough for it, whatever the slope of the sea bed. Near you the
 * game's own ground heights say how deep the water is; further away the web map says where water is (not how
 * deep, so the way keeps a little off the shores there). A waypoint on land is reached at the water nearest
 * to it that this water leads to.
 */
final class BoatNav {

    private static final int MAX_STEPS = 6_000_000, REUSE = 150;
    private static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1}, DY = {0, 0, 1, -1, 1, -1, 1, -1};

    private BoatNav() { }

    /** the water of the whole map, one bit a tile, and the part of it you are on */
    static final class Sea {
        final WaterMap map;
        final Highways hw;
        final int size;
        final BitSet water;
        private BitSet joined;

        Sea(WaterMap map, Highways hw, int size) {
            this.map = map;
            this.hw = hw;
            this.size = size;
            water = new BitSet(size * size);
            for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) if (map.isWater(x, y)) water.set(y * size + x);
            // canals of the highway list are water too, also where the picture shows something else
            if (hw != null) for (int i = 0; i < hw.segKind.length; i++) if (hw.segKind[i] == Tolerant.CANAL)
                Highways.line(hw.nx[hw.segA[i]], hw.ny[hw.segA[i]], hw.nx[hw.segB[i]], hw.ny[hw.segB[i]],
                        (x, y) -> { if (in(x, y)) water.set(y * size + x); });
        }

        boolean in(int x, int y) { return x >= 0 && y >= 0 && x < size && y < size; }

        boolean is(int x, int y) { return in(x, y) && water.get(y * size + x); }

        /** all water that joins the water at (or up to 12 tiles from) this tile; null when there is none */
        BitSet from(int x, int y) {
            int s = nearest(water, x, y, 12);
            if (s < 0) return null;
            if (joined != null && joined.get(s)) return joined;
            BitSet j = new BitSet(size * size);
            Nav.IntList todo = new Nav.IntList();
            todo.add(s);
            j.set(s);
            while (todo.size > 0) {
                int u = todo.a[--todo.size], ux = u % size, uy = u / size;
                for (int k = 0; k < 4; k++) {
                    int vx = ux + DX[k], vy = uy + DY[k], v = vy * size + vx;
                    if (is(vx, vy) && !j.get(v)) { j.set(v); todo.add(v); }
                }
            }
            joined = j;
            return j;
        }

        /** the set tile nearest (x, y), at most max tiles off; -1 if none */
        int nearest(BitSet set, int x, int y, int max) {
            int best = -1;
            long bd = Long.MAX_VALUE;
            for (int r = 0; r <= max && (long) r * r < bd; r++) {
                for (int d = -r; d <= r; d++) {
                    for (int side = 0; side < 4; side++) {
                        int tx = side == 0 || side == 1 ? x + d : side == 2 ? x - r : x + r;
                        int ty = side == 0 ? y - r : side == 1 ? y + r : y + d;
                        if (!in(tx, ty) || !set.get(ty * size + tx)) continue;
                        long q = (long) (tx - x) * (tx - x) + (long) (ty - y) * (ty - y);
                        if (q < bd) { bd = q; best = ty * size + tx; }
                    }
                }
            }
            return best;
        }
    }

    private static Sea sea;

    private static synchronized Sea seaOf(WaterMap map, Highways hw, int worldSize) {
        if (map == null) { sea = null; return null; }
        int size = worldSize > 0 ? worldSize : Math.round(map.size / map.scale);
        if (sea == null || sea.map != map || sea.hw != hw || sea.size != size) sea = new Sea(map, hw, size);
        return sea;
    }

    /** heights of the ground in metres at tile corners */
    interface Heights { float at(int x, int y); }

    static Nav.Route plan(NearTerrainDataBuffer buf, int worldSize, int px, int py, int sx, int sy, int tx, int ty,
                          WaterMap map, Highways hw, float maxGround, Nav.Route old) {
        return planOver(buf == null ? null : buf::getHeight, worldSize, px, py, sx, sy, tx, ty, map, hw, maxGround, old);
    }

    static Nav.Route planOver(Heights heights, int worldSize, int px, int py, int sx, int sy, int tx, int ty,
                              WaterMap map, Highways hw, float maxGround, Nav.Route old) {
        Sea s = seaOf(map, hw, worldSize);
        Search q = new Search(heights, s, s != null ? s.size : worldSize > 0 ? worldSize : 4096, px, py, sx, sy, maxGround);

        // the same trip as last time: only the part near you is looked at again, the rest of the way stays
        if (old != null && old.boat && old.reached && old.seaMap == map && old.goalX == tx && old.goalY == ty && old.maxGround == maxGround) {
            int at = 0;
            long bd = Long.MAX_VALUE;
            for (int i = 0; i < old.length(); i++) {
                long d = (long) (old.x[i] - sx) * (old.x[i] - sx) + (long) (old.y[i] - sy) * (old.y[i] - sy);
                if (d < bd) { bd = d; at = i; }
            }
            int join = at + REUSE;
            if (bd < 40 * 40 && join + 50 < old.length()) {
                int[][] near = q.find(old.x[join], old.y[join], 400_000);
                if (q.arrived) {
                    int n = near.length, rest = old.length() - join - 1;
                    int[] x = new int[n + rest], y = new int[n + rest];
                    for (int i = 0; i < n; i++) { x[i] = near[i][0]; y[i] = near[i][1]; }
                    System.arraycopy(old.x, join + 1, x, n, rest);
                    System.arraycopy(old.y, join + 1, y, n, rest);
                    return route(x, y, old.note, tx, ty, map, maxGround, true);
                }
            }
        }

        int gx = tx, gy = ty;
        if (s != null) {
            BitSet mine = s.from(sx, sy);
            if (mine == null) return route(new int[]{sx}, new int[]{sy}, "no water near you on the web map", tx, ty, map, maxGround, false);
            int land = s.nearest(q.landings(mine), tx, ty, s.size);
            if (land >= 0) { gx = land % s.size; gy = land / s.size; }
        }
        int[][] p = q.find(gx, gy, MAX_STEPS);
        int[] x = new int[p.length], y = new int[p.length];
        for (int i = 0; i < p.length; i++) { x[i] = p[i][0]; y[i] = p[i][1]; }
        int ex = x[x.length - 1], ey = y[y.length - 1];
        int off = (int) Math.round(Math.hypot(tx - ex, ty - ey));
        String note = null;
        if (!q.arrived) note = s == null ? "no web map here, so only the water about 120 tiles around you is known"
                : "no way deep enough all along; this leads as near as it gets, " + off + " tiles off";
        else if (off > 1) note = "landing at " + ex + ", " + ey + ", then " + off + " tiles over land";
        return route(x, y, note, tx, ty, map, maxGround, q.arrived);
    }

    private static Nav.Route route(int[] x, int[] y, String note, int tx, int ty, WaterMap map, float maxGround, boolean reached) {
        Nav.Route r = new Nav.Route(x, y, 0, note);
        r.boat = true;
        r.goalX = tx;
        r.goalY = ty;
        r.seaMap = map;
        r.maxGround = maxGround;
        r.reached = reached;
        return r;
    }

    /** A* over the whole map; memory only for the parts of it that are looked at */
    private static final class Search {
        private static final int B = 6, M = (1 << B) - 1;
        final Heights heights;
        final Sea sea;
        final int size, px, py, sx, sy, pages;
        final float maxGround;
        private float[][] cost;
        private byte[][] from;       // the step that led here + 1; + 16 when done
        private long[] heap = new long[4096];
        private int count;
        boolean arrived;

        Search(Heights heights, Sea sea, int size, int px, int py, int sx, int sy, float maxGround) {
            this.heights = heights;
            this.sea = sea;
            this.size = size;
            this.px = px;
            this.py = py;
            this.sx = sx;
            this.sy = sy;
            this.maxGround = maxGround;
            pages = (size >> B) + 1;
        }

        private boolean known(int x, int y) {
            return heights != null && Math.abs(x - px) < Nav.heightRadius && Math.abs(y - py) < Nav.heightRadius;
        }

        /** what a tile costs a boat; 0 = it cannot go there */
        float step(int x, int y) {
            if (x < 0 || y < 0 || x >= size || y >= size) return 0f;
            if (known(x, y)) {
                float a = heights.at(x, y), b = heights.at(x + 1, y), c = heights.at(x, y + 1), d = heights.at(x + 1, y + 1);
                if (Math.max(Math.max(a, b), Math.max(c, d)) <= maxGround) return 1f;
                if ((a + b + c + d) / 4f <= maxGround) return 4f;   // deep enough in the middle, a corner is not
                // moored at a shore: the way out of there
                if (Math.abs(x - sx) <= 2 && Math.abs(y - sy) <= 2 && Math.min(Math.min(a, b), Math.min(c, d)) <= maxGround) return 6f;
                return 0f;
            }
            if (sea == null || !sea.is(x, y)) return 0f;
            // not known how deep: likely shallow by a shore
            for (int k = 0; k < 8; k++) if (!sea.is(x + 2 * DX[k], y + 2 * DY[k])) return 2f;
            return 1f;
        }

        /** the water you can be on, without the tiles near you that are known to be too shallow */
        BitSet landings(BitSet mine) {
            if (heights == null) return mine;
            BitSet l = (BitSet) mine.clone();
            int r = Nav.heightRadius;
            for (int y = Math.max(0, py - r); y <= Math.min(size - 1, py + r); y++)
                for (int x = Math.max(0, px - r); x <= Math.min(size - 1, px + r); x++)
                    if (known(x, y) && l.get(y * size + x) && step(x, y) == 0f) l.clear(y * size + x);
            return l;
        }

        private float costOf(int x, int y) {
            float[] p = cost[(y >> B) * pages + (x >> B)];
            return p == null ? Float.MAX_VALUE : p[(y & M) << B | (x & M)];
        }

        private void set(int x, int y, float c, int f) {
            int pg = (y >> B) * pages + (x >> B), i = (y & M) << B | (x & M);
            if (cost[pg] == null) {
                cost[pg] = new float[1 << 2 * B];
                Arrays.fill(cost[pg], Float.MAX_VALUE);
                from[pg] = new byte[1 << 2 * B];
            }
            cost[pg][i] = c;
            from[pg][i] = (byte) f;
        }

        private static float guess(int x, int y, int gx, int gy) {
            int dx = Math.abs(gx - x), dy = Math.abs(gy - y);
            return (Math.max(dx, dy) + 0.4142f * Math.min(dx, dy)) * 1.05f;   // a little eager: far fewer tiles of open sea looked at
        }

        private void push(float f, int tile) {
            if (count == heap.length) heap = Arrays.copyOf(heap, count * 2);
            long v = (long) Float.floatToIntBits(f) << 32 | tile;
            int i = count++;
            while (i > 0) {
                int up = (i - 1) >> 1;
                if (heap[up] <= v) break;
                heap[i] = heap[up];
                i = up;
            }
            heap[i] = v;
        }

        private int pop() {
            int r = (int) heap[0];
            long v = heap[--count];
            int i = 0;
            while (true) {
                int c = 2 * i + 1;
                if (c >= count) break;
                if (c + 1 < count && heap[c + 1] < heap[c]) c++;
                if (heap[c] >= v) break;
                heap[i] = heap[c];
                i = c;
            }
            heap[i] = v;
            return r;
        }

        /** tiles from the start to (gx, gy), or (arrived = false) to the tile nearest it that can be reached */
        int[][] find(int gx, int gy, int maxSteps) {
            cost = new float[pages * pages][];
            from = new byte[pages * pages][];
            count = 0;
            arrived = false;
            set(sx, sy, 0f, 0);
            push(guess(sx, sy, gx, gy), sy * size + sx);
            int bx = sx, by = sy, steps = 0;
            double bd = Math.hypot(gx - sx, gy - sy);
            while (count > 0 && steps++ < maxSteps) {
                int u = pop(), ux = u % size, uy = u / size;
                int pg = (uy >> B) * pages + (ux >> B), i = (uy & M) << B | (ux & M);
                if ((from[pg][i] & 16) != 0) continue;
                from[pg][i] |= 16;
                double d = Math.hypot(gx - ux, gy - uy);
                if (d < bd) { bd = d; bx = ux; by = uy; }
                if (ux == gx && uy == gy) { arrived = true; break; }
                float g = cost[pg][i];
                for (int k = 0; k < 8; k++) {
                    int vx = ux + DX[k], vy = uy + DY[k];
                    float c = step(vx, vy);
                    if (c == 0f) continue;
                    if (k >= 4 && (step(vx, uy) == 0f || step(ux, vy) == 0f)) continue;   // no cutting corners of land
                    float ng = g + c * (k >= 4 ? 1.4142f : 1f);
                    if (ng < costOf(vx, vy)) { set(vx, vy, ng, k + 1); push(ng + guess(vx, vy, gx, gy), vy * size + vx); }
                }
            }
            List<int[]> out = new ArrayList<>();
            int x = bx, y = by;
            while (true) {
                out.add(new int[]{x, y});
                int f = from[(y >> B) * pages + (x >> B)][(y & M) << B | (x & M)] & 15;
                if (f == 0) break;
                x -= DX[f - 1];
                y -= DY[f - 1];
            }
            Collections.reverse(out);
            cost = null;
            from = null;
            return out.toArray(new int[0][]);
        }
    }
}
