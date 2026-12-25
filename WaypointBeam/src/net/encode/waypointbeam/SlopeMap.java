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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * How steep the land is on the whole map, worked out from the shading of the server's map picture. Two map
 * makers shade every tile by how much the ground rises from its north-west to its south-east corner:
 *   jonneh / bdew's map viewer : colour x (1 + tanh(rise / 160))
 *   WurmMapGen                 : black over it, rise ^ 0.95 of 255, or white, rise ^ 0.8 of 255
 * (rise in dirt, 0.1 m). The tile's own colour is known, so the rise can be read back from the pixel. Adding
 * the rises up from the shore (height 0) gives heights, evened out with the neighbours; from those comes the
 * slope of each tile's borders. A flat map without shading (Sklotopolis' mapdump-flat.png) has nothing to read,
 * but the game server's own side view next to it (mapdump.png) is shaded: see side().
 * It is an estimate from a picture that is made once a day: it makes the way go around mountains far away,
 * near you the game's own heights are used.
 */
final class SlopeMap {

    static final int VIEWER = 1, MAPGEN = 2, SERVER = 3;

    final int size;
    final int style;
    private final byte[] slope;       // steepest border of each tile in dirt, 0 to 127
    final float[] heights;            // of the north-west corners, in dirt (kept only for tests)

    private SlopeMap(int size, int style, byte[] slope, float[] heights) { this.size = size; this.style = style; this.slope = slope; this.heights = heights; }

    /** the steepest border of the tile in dirt (about), 0 in water or outside the map */
    int slope(int x, int y) { return x < 0 || y < 0 || x >= size || y >= size ? 0 : slope[y * size + x]; }

    private static float[][] palette;

    private static synchronized float[][] palette() {
        if (palette != null) return palette;
        List<float[]> l = new ArrayList<>();
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (Tiles.Tile t : Tiles.Tile.values()) {
            if (t.isCave()) continue;
            Color c = t.getColor();
            if (c == null || c.getRed() + c.getGreen() + c.getBlue() < 30 || !seen.add(c.getRGB() & 0xffffff)) continue;
            l.add(new float[]{c.getRed(), c.getGreen(), c.getBlue()});
        }
        palette = l.toArray(new float[0][]);
        return palette;
    }

    private static final float NONE = Float.NaN;

    /** {rise in dirt (NaN = not a shaded tile colour), how badly it fits} */
    static float[] rise(int rgb, int style) {
        float r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        float best = Float.MAX_VALUE, rise = NONE, bad = Float.MAX_VALUE;
        for (float[] c : palette()) {
            float d, fr, fg, fb;
            if (style == VIEWER) {
                // a channel at 255 was cut off there
                float num = 0, den = 0;
                if (r < 255) { num += (r + 0.5f) * c[0]; den += c[0] * c[0]; }
                if (g < 255) { num += (g + 0.5f) * c[1]; den += c[1] * c[1]; }
                if (b < 255) { num += (b + 0.5f) * c[2]; den += c[2] * c[2]; }
                float k = den < 1f ? 1.99f : num / den;
                if (k > 2.02f) continue;
                if ((int) c[0] == (int) r && (int) c[1] == (int) g && (int) c[2] == (int) b) k = 1f;
                k = Math.max(0.01f, Math.min(1.99f, k));
                fr = Math.min(255, (int) (k * c[0])) - r; fg = Math.min(255, (int) (k * c[1])) - g; fb = Math.min(255, (int) (k * c[2])) - b;
                d = 80f * (float) Math.log(k / (2f - k));        // 160 x atanh(k - 1)
            } else {
                float cc = c[0] * c[0] + c[1] * c[1] + c[2] * c[2], k = (r * c[0] + g * c[1] + b * c[2]) / cc;
                if (r <= c[0] + 1 && g <= c[1] + 1 && b <= c[2] + 1) {    // darker: black over it
                    k = Math.max(0f, Math.min(1f, k));
                    d = -(float) Math.pow((1 - k) * 255f, 1 / 0.95);
                    fr = k * c[0] - r; fg = k * c[1] - g; fb = k * c[2] - b;
                } else {                                                  // lighter: white over it
                    float wr = 255 - c[0], wg = 255 - c[1], wb = 255 - c[2], ww = wr * wr + wg * wg + wb * wb;
                    float a = ((r - c[0]) * wr + (g - c[1]) * wg + (b - c[2]) * wb) / ww;
                    a = Math.max(0f, Math.min(1f, a));
                    d = (float) Math.pow(a * 255f, 1 / 0.8);
                    fr = c[0] + a * wr - r; fg = c[1] + a * wg - g; fb = c[2] + a * wb - b;
                }
            }
            float off = fr * fr + fg * fg + fb * fb;
            float score = off + 0.02f * Math.abs(d);     // two tiles fit: the one that needs less of a slope
            if (score < best) { best = score; bad = off; rise = d; }
        }
        return new float[]{bad > 12f ? NONE : rise, bad};
    }

    /** the slopes of the map, or null when the picture is not shaded in a way that is known */
    static SlopeMap of(BufferedImage img, int worldSize, WaterMap water) { return of(img, worldSize, water, false); }

    static SlopeMap of(BufferedImage img, int worldSize, WaterMap water, boolean keepHeights) {
        int n = worldSize > 0 ? worldSize : img.getWidth();
        if (img.getWidth() < n || img.getHeight() < n) return null;    // a small picture: no pixel of its own for each tile
        float scale = img.getWidth() / (float) n;
        int[] px = new int[n * n];
        int[] row = new int[img.getWidth()];
        for (int y = 0; y < n; y++) {
            img.getRGB(0, Math.min(img.getHeight() - 1, (int) ((y + 0.5f) * scale)), row.length, 1, row, 0, row.length);
            for (int x = 0; x < n; x++) px[y * n + x] = row[Math.min(row.length - 1, (int) ((x + 0.5f) * scale))] & 0xffffff;
        }
        // which shading: the one that explains nearly all land, with enough shades to be a shading at all
        Map<Integer, Integer> sample = new HashMap<>();
        for (int i = 0, step = Math.max(1, n * n / 400_000); i < px.length; i += step) if (!water.isWater(i % n, i / n)) sample.merge(px[i], 1, Integer::sum);
        int style = 0;
        double bestShare = 0.85;
        long all = 0;
        for (int v : sample.values()) all += v;
        if (all == 0) return null;
        for (int s = VIEWER; s <= MAPGEN; s++) {
            double fits = 0, shaded = 0, off = 0;
            for (Map.Entry<Integer, Integer> e : sample.entrySet()) {
                float[] f = rise(e.getKey(), s);
                if (Float.isNaN(f[0])) continue;
                fits += e.getValue();
                off += Math.min(f[1], 12f) * e.getValue();
                if (Math.abs(f[0]) > 1f) shaded += e.getValue();
            }
            if (shaded / all < 0.15) continue;
            double share = fits / all - off / all / 20;
            if (share > bestShare) { bestShare = share; style = s; }
        }
        if (style == 0) return null;

        Map<Integer, Float> known = new HashMap<>();
        float[] rise = new float[n * n];
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            int i = y * n + x;
            if (water.isWater(x, y)) continue;
            Float f = known.get(px[i]);
            if (f == null) { f = rise(px[i], style)[0]; known.put(px[i], f); }
            rise[i] = Math.max(-600f, Math.min(600f, f));
        }
        px = null;
        // tiles in no tile's colour (bridges, marks on the map): as their neighbours
        gaps(rise, n);
        return finish(n, style, rise, water, keepHeights);
    }

    private static final float NODE = 3.3f / 32767f;       // a dirt in the units the server's map dump counts in

    /**
     * Slopes from the Wurm server's own two map dumps: the flat one gives each tile's colour, the side view draws the
     * tile higher up the taller it is (1 pixel for about 40 dirt) with its colour
     * x 0.8 x (1 + height / 2 + rise x 1500 / 256 x size / 128). So from the shore on each line of tiles the height so
     * far says where the next tile is drawn, and its shade how much the ground rises there.
     */
    static SlopeMap side(BufferedImage flat, BufferedImage view, int worldSize, WaterMap water, boolean keepHeights) {
        int n = worldSize > 0 ? worldSize : flat.getWidth();
        if (flat.getWidth() != n || view.getWidth() != n || flat.getHeight() != n || view.getHeight() != n) return null;
        int[] base = flat.getRGB(0, 0, n, n, null, 0, n), seen = view.getRGB(0, 0, n, n, null, 0, n);
        float per = 1500f / 256f * (n / 128f) * NODE;
        float[] rise = new float[n * n];
        float[] h = null;
        boolean[] doubt = new boolean[n * n];          // hidden behind a hill, or too dark or bright to tell how steep
        int land = 0, fits = 0;
        for (int round = 0; round < 4; round++) {
            land = fits = 0;
            java.util.Arrays.fill(rise, 0f);
            for (int k = 0; k < 2 * n - 1; k++) {
                int x = k < n ? k : 0, y = k < n ? 0 : k - n + 1;
                float at = 0;
                for (; x < n && y < n; x++, y++) {
                    if (water.isWater(x, y)) { at = 0; continue; }
                    int i = y * n + x;
                    land++;
                    float high = h == null ? at : h[i];
                    float d = NONE;
                    boolean hidden = false;
                    if (h != null) {        // behind the ground south of it
                        int top = drawn(y, high);
                        for (int s = 1; s <= 12 && y + s < n && !hidden; s++) hidden = drawn(y + s, h[i + s * n]) <= top;
                    }
                    if (!hidden) d = shade(base[i], seen, n, x, drawn(y, high), high, per);
                    rise[i] = d;
                    doubt[i] = Float.isNaN(d) || d * per < -0.9f || d * per > 1f;
                    if (!Float.isNaN(d)) { fits++; at = Math.max(0, at + d); }
                }
            }
            if (land == 0 || fits < land * 0.6) return null;
            gaps(rise, n);
            h = heights(n, rise, water, round == 3 ? 60 : 25, doubt);
        }
        byte[] sl = slopes(n, rise, h, water);
        calm(sl, rise, doubt, n);
        return new SlopeMap(n, SERVER, sl, keepHeights ? h : null);
    }

    /**
     * a line of tiles whose height went wrong behind a mountain looks like a long wall next to the lines beside it:
     * ground is only as steep as the shades within 3 tiles of it allow
     */
    private static void calm(byte[] sl, float[] rise, boolean[] doubt, int n) {
        double[] sum = new double[(n + 1) * (n + 1)];
        int[] seen = new int[(n + 1) * (n + 1)];
        for (int y = 0; y < n; y++) {
            double row = 0;
            int count = 0;
            for (int x = 0; x < n; x++) {
                int i = y * n + x;
                if (!doubt[i]) { row += Math.min(120f, Math.abs(rise[i])); count++; }
                sum[(y + 1) * (n + 1) + x + 1] = sum[y * (n + 1) + x + 1] + row;
                seen[(y + 1) * (n + 1) + x + 1] = seen[y * (n + 1) + x + 1] + count;
            }
        }
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            int x0 = Math.max(0, x - 3), y0 = Math.max(0, y - 3), x1 = Math.min(n, x + 4), y1 = Math.min(n, y + 4);
            int known = seen[y1 * (n + 1) + x1] - seen[y0 * (n + 1) + x1] - seen[y1 * (n + 1) + x0] + seen[y0 * (n + 1) + x0];
            double mean = known < 4 ? 10 : (sum[y1 * (n + 1) + x1] - sum[y0 * (n + 1) + x1] - sum[y1 * (n + 1) + x0] + sum[y0 * (n + 1) + x0]) / known;
            int i = y * n + x;
            int most = (int) Math.max(doubt[i] ? 0 : Math.abs(rise[i]) / 2f, CALM * mean);
            if (sl[i] > most) sl[i] = (byte) Math.min(127, most);
        }
    }
    static float CALM = 1.8f;

    /** the row of the side view a tile is drawn in */
    private static int drawn(int y, float height) { return y + 1 - (int) (Math.max(0f, height) * NODE * 250f); }

    private static float shade(int base, int[] seen, int n, int x, int row, float high, float per) {
        float r = (base >> 16) & 255, g = (base >> 8) & 255, b = base & 255, cc = r * r + g * g + b * b;
        if (cc < 300f) return NONE;
        float best = 60f, rise = NONE;
        for (int o = 0; o <= 4; o = o > 0 ? -o : 1 - o) {        // 0, 1, -1, 2, -2 ...: the height so far may be a little off
            if (o < -3) break;
            int y = row + o;
            if (y < 0 || y >= n) continue;
            int p = seen[y * n + x];
            float pr = ((p >> 16) & 255) + 0.5f, pg = ((p >> 8) & 255) + 0.5f, pb = (p & 255) + 0.5f;
            float k = (pr * r + pg * g + pb * b) / cc;
            float dr = pr - k * r, dg = pg - k * g, db = pb - k * b;
            float off = dr * dr + dg * dg + db * db + 6f * Math.abs(o);
            if (off < best) { best = off; rise = (k / 0.8f - 1f - high * NODE / 2f) / per; }
        }
        return rise;
    }

    private static void gaps(float[] rise, int n) {
        for (int y = 1; y < n - 1; y++) for (int x = 1; x < n - 1; x++) {
            int i = y * n + x;
            if (!Float.isNaN(rise[i])) continue;
            float s = 0; int c = 0;
            for (int j : new int[]{i - 1, i - n, i + 1, i + n}) if (!Float.isNaN(rise[j])) { s += rise[j]; c++; }
            rise[i] = c == 0 ? 0f : s / c;
        }
        for (int i = 0; i < rise.length; i++) if (Float.isNaN(rise[i])) rise[i] = 0f;
    }

    private static SlopeMap finish(int n, int style, float[] rise, WaterMap water, boolean keepHeights) {
        float[] h = heights(n, rise, water, 40, null);
        return new SlopeMap(n, style, slopes(n, rise, h, water), keepHeights ? h : null);
    }

    private static float[] heights(int n, float[] rise, WaterMap water, int passes, boolean[] doubt) {
        // heights along each north-west to south-east line of tiles, from shore to shore
        float[] h = new float[n * n];
        for (int k = 0; k < 2 * n - 1; k++) {
            int x = k < n ? k : 0, y = k < n ? 0 : k - n + 1;
            while (x < n && y < n) {
                if (water.isWater(x, y)) { h[y * n + x] = -5f; x++; y++; continue; }
                int x0 = x, y0 = y, len = 0;
                float sum = 0, vague = 0;
                while (x < n && y < n && !water.isWater(x, y)) {
                    h[y * n + x] = sum;
                    float d = rise[y * n + x];
                    sum += d;
                    vague += vague(d, doubt, y * n + x);
                    x++; y++; len++;
                }
                boolean shore = x < n && y < n;          // it ends in water: the sum should be 0 there
                float off = shore ? sum : 0f, at = 0;
                for (int s = 0; s < len; s++) {
                    int i = (y0 + s) * n + x0 + s;
                    h[i] -= off * at / vague;
                    at += vague(rise[i], doubt, i);
                }
            }
        }
        // the lines were added up one by one: even them out with each other, keeping the rises read from the picture
        for (int pass = 0; pass < passes; pass++) {
            for (int odd = 0; odd < 2; odd++) for (int y = 1; y < n - 1; y++) for (int x = 1 + ((y + odd) & 1); x < n - 1; x += 2) {
                int i = y * n + x;
                if (water.isWater(x, y)) continue;
                float line = (h[i - n - 1] + rise[i - n - 1] + h[i + n + 1] - rise[i]) * 0.5f;
                float side = (h[i - 1] + h[i + 1] + h[i - n] + h[i + n]) * 0.25f;
                if (water.isWater(x - 1, y - 1)) line = h[i + n + 1] - rise[i];
                float sure = doubt == null ? 0.8f : doubt[i] || doubt[i - n - 1] ? 0.1f : 0.7f;
                h[i] = h[i] + 1.5f * (line * sure + side * (1f - sure) - h[i]);
            }
        }
        return h;
    }

    /** how much of a line's error a tile gets: more where its rise is a guess */
    private static float vague(float rise, boolean[] doubt, int i) { return (doubt != null && doubt[i] ? 25f : 1f) + Math.abs(rise) * 0.1f; }

    private static byte[] slopes(int n, float[] rise, float[] h, WaterMap water) {
        byte[] sl = new byte[n * n];
        for (int y = 0; y < n - 1; y++) for (int x = 0; x < n - 1; x++) {
            int i = y * n + x;
            if (water.isWater(x, y)) continue;
            float a = Math.max(0, h[i]), b = Math.max(0, h[i + 1]), c = Math.max(0, h[i + n]), d = Math.max(0, h[i + n + 1]);
            float m = Math.max(Math.max(Math.abs(a - b), Math.abs(c - d)), Math.max(Math.abs(a - c), Math.abs(b - d)));
            m = Math.max(m, Math.abs(rise[i]) / 2f);
            sl[i] = (byte) Math.min(127, Math.round(m));
        }
        return sl;
    }

    // ------------------------------------------------------------------ one per server, made when the water map is
    private static final Map<String, SlopeMap> cache = new HashMap<>();
    private static volatile String status = "";

    static String status() { return status; }

    static SlopeMap forServer(String server) { synchronized (cache) { return cache.get(server); } }

    /** on the thread that read the map picture */
    static void make(String server, BufferedImage img, int worldSize, WaterMap water) {
        SlopeMap m = null;
        try {
            m = of(img, worldSize, water);
            String from = WebMap.pictureAddress(server);
            if (m == null && from != null && from.endsWith("mapdump-flat.png")) {       // the server's own side view lies next to it
                BufferedImage view = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(WebMap.bytes(from.replace("mapdump-flat.png", "mapdump.png"))));
                if (view != null) m = side(img, view, worldSize, water, false);
            }
            status = m != null ? "slopes : read off the map's shading" : "slopes : the map picture has no shading to read, only known near you";
        } catch (Throwable t) {
            status = "slopes : could not be read off the map (" + t + ")";
            Waypoints.logger.warning("slopes for " + server + " : " + t);
        }
        synchronized (cache) { if (m != null || !cache.containsKey(server)) cache.put(server, m); }
    }

    static void reload() { synchronized (cache) { cache.clear(); } status = ""; }
}
