/*
 * Waypoint Beam - a client mod for Wurm Unlimited.
 *
 * Original mod maker: Meredit (Locath on Discord), who plays Delulu on Sklotopolis Infinity 6.
 * Meredit wrote the original Waypoint Beam 1.0 (the waypoint console command and the beam on a tile).
 * Version 2.0 to 2.4 changes by Axeblade (axeblade346 on the Sklotopolis forums): the options window,
 * the Altar of Three / Bone Altar / custom colour beams, the direction arrow, navigation and saved places.
 */
package net.encode.waypointbeam;

import java.util.Arrays;

/**
 * What the game itself knows of the land further away than the detailed land around you. No web map needed:
 *  - the distant land it draws at the horizon: one height for every 16 tiles, about 2400 tiles each way.
 *    It shows mountains and large waters, not single cliffs or narrow passes.
 *  - the tiles you came past since you logged in: their real slopes and water are remembered here, so the way
 *    does not lead back up a mountain side that was already seen to be too steep.
 */
final class GameLand {

    /** heights in metres: the game's two buffers, or a test */
    interface Heights { float at(int x, int y); }

    private static final int STEP = 16, REACH = 150;     // the server sends 151 points each way
    private static final float NONE = -1f;               // what the game answers for a point it has no height of

    final int size;                  // tiles across the map
    private final int n;             // distant points across the map
    private final float[] far;       // NaN = not known
    private final byte[] seen;       // steepest border of a tile that was near you, in dirt + 1 (0 = never seen)
    private final byte[] deep;       // water on it in half metres
    volatile int farPoints;

    GameLand(int size) {
        this.size = size;
        n = size / STEP + 1;
        far = new float[n * n];
        Arrays.fill(far, Float.NaN);
        seen = new byte[size * size];
        deep = new byte[size * size];
    }

    private static volatile GameLand now;
    private static String server = "";

    /** how many heights of the distant land are known */
    static int points() { GameLand l = now; return l == null ? 0 : l.farPoints; }

    /** this server's land, brought up to date around (px, py) */
    static synchronized GameLand of(String name, int size, Heights near, Heights distant, int px, int py, int nearRadius) {
        if (size <= 0 || size > 8192) return null;
        if (now == null || now.size != size || !server.equals(name == null ? "" : name)) { now = new GameLand(size); server = name == null ? "" : name; }
        now.update(near, distant, px, py, nearRadius);
        return now;
    }

    void update(Heights near, Heights distant, int px, int py, int r) {
        if (distant != null) {
            int cx = px / STEP, cy = py / STEP, count = 0;
            for (int j = Math.max(0, cy - REACH); j <= Math.min(size / STEP - 1, cy + REACH); j++)
                for (int i = Math.max(0, cx - REACH); i <= Math.min(size / STEP - 1, cx + REACH); i++) {
                    float h = distant.at(i * STEP, j * STEP);
                    if (h != NONE) far[j * n + i] = h;
                    if (far[j * n + i] == far[j * n + i]) count++;
                }
            farPoints = count;
        }
        if (near != null) {
            int x0 = Math.max(0, px - r + 1), x1 = Math.min(size - 2, px + r - 1), y0 = Math.max(0, py - r + 1), y1 = Math.min(size - 2, py + r - 1);
            for (int y = y0; y <= y1; y++) {
                float a = near.at(x0, y), c = near.at(x0, y + 1);
                for (int x = x0; x <= x1; x++) {
                    float b = near.at(x + 1, y), d = near.at(x + 1, y + 1);
                    float m = Math.max(Math.max(Math.abs(a - b), Math.abs(c - d)), Math.max(Math.abs(a - c), Math.abs(b - d))) * 10f;
                    float w = -(a + b + c + d) / 4f;
                    seen[y * size + x] = (byte) (1 + Math.min(254, Math.round(m)));
                    deep[y * size + x] = (byte) (w <= 0f ? 0 : Math.max(1, Math.min(120, Math.round(w * 2f))));
                    a = b;
                    c = d;
                }
            }
        }
    }

    private boolean in(int x, int y) { return x >= 0 && y >= 0 && x < size && y < size; }

    boolean wasSeen(int x, int y) { return in(x, y) && seen[y * size + x] != 0; }

    /** the steepest border of a tile that was near you, in dirt */
    int seenSlope(int x, int y) { return (seen[y * size + x] & 255) - 1; }

    /** water on a tile that was near you, in metres */
    float seenWater(int x, int y) { return deep[y * size + x] / 2f; }

    /** how steep the distant land is around (x, y), in dirt for each tile (an average over 16 tiles); -1 = not known */
    float farSlope(int x, int y) {
        int i = x / STEP, j = y / STEP;
        if (!in(x, y) || i + 1 >= n || j + 1 >= n) return -1f;
        float a = far[j * n + i], b = far[j * n + i + 1], c = far[(j + 1) * n + i], d = far[(j + 1) * n + i + 1];
        if (a != a || b != b || c != c || d != d) return -1f;
        // under water there is nothing to climb
        a = Math.max(a, -1f); b = Math.max(b, -1f); c = Math.max(c, -1f); d = Math.max(d, -1f);
        float m = Math.max(Math.max(Math.abs(a - b), Math.abs(c - d)), Math.max(Math.abs(a - c), Math.abs(b - d)));
        return m * 10f / STEP;
    }

    /** the height of the distant land at (x, y) in metres, between its points; NaN = not known */
    float farHeight(int x, int y) {
        int i = x / STEP, j = y / STEP;
        if (!in(x, y) || i + 1 >= n || j + 1 >= n) return Float.NaN;
        float u = (x % STEP) / (float) STEP, v = (y % STEP) / (float) STEP;
        return (far[j * n + i] * (1 - u) + far[j * n + i + 1] * u) * (1 - v) + (far[(j + 1) * n + i] * (1 - u) + far[(j + 1) * n + i + 1] * u) * v;
    }
}
