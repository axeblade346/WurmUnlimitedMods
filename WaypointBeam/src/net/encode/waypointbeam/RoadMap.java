/*
 * Waypoint Beam - a client mod for Wurm Unlimited.
 *
 * Original mod maker: Meredit (Locath on Discord), who plays Delulu on Sklotopolis Infinity 6.
 * Meredit wrote the original Waypoint Beam 1.0 (the waypoint console command and the beam on a tile).
 * Version 2.0 to 2.4 changes by Axeblade (axeblade346 on the Sklotopolis forums): the options window,
 * the Altar of Three / Bone Altar / custom colour beams, the direction arrow, navigation and saved places.
 */
package net.encode.waypointbeam;

import com.wurmonline.mesh.Tiles;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

/**
 * Roads read from a map picture, for servers whose web map has no highways file. Map makers colour each
 * tile with the game's own tile colours (cobblestone 92,83,73, stone slabs 99,99,99, planks, gravel ...),
 * often shaded by the slope (a "3D" map). A pixel is a road when, of all the game's surface tile colours,
 * a road colour fits it best once the shading is taken out (rock, grey as it is, fits rock better).
 * The road pixels then become straight pieces between their crossings and bends, like a highways file.
 */
final class RoadMap {

    private RoadMap() { }

    private static float[][] palette;     // r, g, b, road 1/0
    private static float[][] roads;

    private static synchronized void palette() {
        if (palette != null) return;
        List<float[]> all = new ArrayList<>(), rd = new ArrayList<>();
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (Tiles.Tile t : Tiles.Tile.values()) {
            if (t.isCave()) continue;
            Color c = t.getColor();
            if (c == null) continue;
            int key = c.getRGB() & 0xffffff | (t.isRoad() ? 1 << 24 : 0);
            if (!seen.add(key)) continue;
            float[] e = {c.getRed(), c.getGreen(), c.getBlue(), t.isRoad() ? 1f : 0f};
            all.add(e);
            if (t.isRoad()) rd.add(e);
        }
        palette = all.toArray(new float[0][]);
        roads = rd.toArray(new float[0][]);
    }

    /** how far the pixel is from the colour once shaded to fit it best (k between 0.7 and 1.3), or MAX */
    private static float fit(int r, int g, int b, float[] c) {
        float cc = c[0] * c[0] + c[1] * c[1] + c[2] * c[2];
        if (cc < 1f) return Float.MAX_VALUE;
        float k = (r * c[0] + g * c[1] + b * c[2]) / cc;
        if (k < 0.7f || k > 1.3f) return Float.MAX_VALUE;
        float dr = r - k * c[0], dg = g - k * c[1], db = b - k * c[2];
        return dr * dr + dg * dg + db * db;
    }

    /** the road tiles of the map, worldSize x worldSize */
    static BitSet roadTiles(BufferedImage img, int worldSize) {
        palette();
        int ws = worldSize > 0 ? worldSize : img.getWidth();
        float scale = img.getWidth() / (float) ws;
        BitSet out = new BitSet(ws * ws);
        if (scale < 1f) return out;      // a small (low quality) picture: no pixel of its own for each tile, roads are blurred away
        int[] row = new int[img.getWidth()];
        for (int y = 0; y < ws; y++) {
            int py = Math.min(img.getHeight() - 1, (int) ((y + 0.5f) * scale));
            img.getRGB(0, py, img.getWidth(), 1, row, 0, img.getWidth());
            for (int x = 0; x < ws; x++) {
                int p = row[Math.min(img.getWidth() - 1, (int) ((x + 0.5f) * scale))];
                int r = (p >> 16) & 255, g = (p >> 8) & 255, b = p & 255;
                float bestRoad = Float.MAX_VALUE;
                for (float[] c : roads) bestRoad = Math.min(bestRoad, fit(r, g, b, c));
                if (bestRoad > 40f) continue;                 // nothing like a road: skip the long check
                float best = Float.MAX_VALUE;
                boolean road = false;
                for (float[] c : palette) {
                    float f = fit(r, g, b, c);
                    if (f < best || (f == best && c[3] == 0f)) { best = f; road = c[3] == 1f; }
                }
                if (road) out.set(y * ws + x);
            }
        }
        return out;
    }

    private static final int[] DX = {1, 1, 0, -1, -1, -1, 0, 1}, DY = {0, 1, 1, 1, 0, -1, -1, -1};

    /**
     * the road tiles as straight pieces {x0, y0, x1, y1, ROAD}: a piece runs from a crossing, bend or end
     * through tiles that only go straight on, to the next one. Lone road tiles are left out.
     */
    static List<int[]> pieces(BitSet road, int ws) {
        List<int[]> out = new ArrayList<>();
        for (int i = road.nextSetBit(0); i >= 0; i = road.nextSetBit(i + 1)) {
            int x = i % ws, y = i / ws;
            if (straight(road, ws, x, y) >= 0) continue;     // pieces start only at crossings, bends and ends
            for (int d = 0; d < 8; d++) {
                int nx = x + DX[d], ny = y + DY[d];
                if (!on(road, ws, nx, ny)) continue;
                if (d % 2 == 1 && (on(road, ws, x + DX[d], y) || on(road, ws, x, y + DY[d]))) continue;   // a corner: the straight steps cover it
                // follow the line while it goes straight on
                int cx = nx, cy = ny;
                while (straight(road, ws, cx, cy) == d % 4) { int tx = cx + DX[d], ty = cy + DY[d]; if (!on(road, ws, tx, ty)) break; cx = tx; cy = ty; }
                // each piece once: from the smaller end
                long a = (long) y * ws + x, b = (long) cy * ws + cx;
                if (a < b || straight(road, ws, cx, cy) >= 0) out.add(new int[]{x, y, cx, cy, Tolerant.ROAD});
            }
        }
        return out;
    }

    private static boolean on(BitSet road, int ws, int x, int y) { return x >= 0 && y >= 0 && x < ws && y < ws && road.get(y * ws + x); }

    /** 0-3 when the tile has exactly two road neighbours, opposite each other (the line's direction), else -1 */
    private static int straight(BitSet road, int ws, int x, int y) {
        int n = 0, first = -1;
        for (int d = 0; d < 8; d++) {
            if (!on(road, ws, x + DX[d], y + DY[d])) continue;
            if (d % 2 == 1 && (on(road, ws, x + DX[d], y) || on(road, ws, x, y + DY[d]))) continue;
            n++;
            if (first < 0) first = d;
        }
        if (n != 2 || first >= 4) return -1;
        return on(road, ws, x + DX[first + 4], y + DY[first + 4]) ? first : -1;
    }
}
