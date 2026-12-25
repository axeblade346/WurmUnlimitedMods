/*
 * Autorun Lock - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package autorunlock;

/**
 * Tile-level ground grades ahead, over land and through cave entrances onto the cave floor. Names none of the game's
 * classes, so it can be tested alone.
 */
final class Underfoot {

    interface Floors {
        float surfaceCorner(int tx, int ty);
        float caveCorner(int tx, int ty);
        default float cave(float x, float y) {
            float tx = x / 4f, ty = y / 4f;
            int ix = (int) Math.floor(tx), iy = (int) Math.floor(ty);
            float fx = tx - ix, fy = ty - iy;
            return (caveCorner(ix, iy) * (1f - fx) + caveCorner(ix + 1, iy) * fx) * (1f - fy)
                    + (caveCorner(ix, iy + 1) * (1f - fx) + caveCorner(ix + 1, iy + 1) * fx) * fy;
        }
        /** a cave entrance (or mine door) on the surface */
        boolean hole(int tx, int ty);
        /** in the cave: rock, or not known */
        boolean solid(int tx, int ty);
        /** the open side of a cave entrance, 0 south, 1 east, 2 north, 3 west; -1 = not an entrance */
        int exit(int tx, int ty);
    }

    static float tileSlope(float a, float b, float c, float d, float dir, boolean swims) {
        if (swims) {
            a = Math.max(0f, a);
            b = Math.max(0f, b);
            c = Math.max(0f, c);
            d = Math.max(0f, d);
        } else if ((a + b + c + d) / 4f < 0f) return 0f;
        double r = Math.toRadians(dir);
        float sx = (float) Math.sin(r), sy = (float) -Math.cos(r);
        float worst = 0f;
        worst = steeper(worst, ((b - a) * sx + (c - a) * sy) * 10f);
        worst = steeper(worst, ((b - a) * sx + (d - b) * sy) * 10f);
        worst = steeper(worst, ((d - c) * sx + (c - a) * sy) * 10f);
        return steeper(worst, ((d - c) * sx + (d - b) * sy) * 10f);
    }

    private static float surface(Floors f, float x, float y) {
            float tx = x / 4f, ty = y / 4f;
            int ix = (int) Math.floor(tx), iy = (int) Math.floor(ty);
            float fx = tx - ix, fy = ty - iy;
            return (f.surfaceCorner(ix, iy) * (1f - fx) + f.surfaceCorner(ix + 1, iy) * fx) * (1f - fy)
                    + (f.surfaceCorner(ix, iy + 1) * (1f - fx) + f.surfaceCorner(ix + 1, iy + 1) * fx) * fy;
    }

    /**
     * The slope (dirt per tile, + uphill) on the line you walk, over each 4 metres from where you stand up to 8 metres
     * on: only the ground under your feet counts, not a steeper tile or corner beside the line. NaN from a cave wall on.
     */
    static float[] lineSlopes(Floors f, float x, float y, boolean cave, float dir, boolean swims) {
        double r = Math.toRadians(dir);
        float sx = (float) Math.sin(r) * 0.25f, sy = (float) -Math.cos(r) * 0.25f;
        int tx = Ahead.tile(x), ty = Ahead.tile(y);
        if (!cave && f.hole(tx, ty) && !f.solid(tx, ty)) cave = true;
        float[] h = new float[9];   // every metre, 0 to 8
        java.util.Arrays.fill(h, Float.NaN);
        h[0] = cave ? f.cave(x, y) : surface(f, x, y);
        for (int i = 1; i <= 32; i++) {
            x += sx;
            y += sy;
            int nx = Ahead.tile(x), ny = Ahead.tile(y);
            if (nx != tx || ny != ty) {
                if (!cave) {
                    if (f.hole(nx, ny)) {
                        if (f.solid(nx, ny)) break;
                        cave = true;
                    }
                } else if (leaves(f.exit(tx, ty), nx - tx, ny - ty)) cave = false;
                else if (f.solid(nx, ny)) break;
                tx = nx;
                ty = ny;
            }
            if (i % 4 == 0) h[i / 4] = cave ? f.cave(x, y) : surface(f, x, y);
        }
        float[] out = new float[5];
        for (int d = 0; d <= 4; d++) {
            float a = h[d], b = h[d + 4];
            if (Float.isNaN(a) || Float.isNaN(b)) { out[d] = Float.NaN; continue; }
            if (swims) { a = Math.max(0f, a); b = Math.max(0f, b); }
            else if (a < 0f && b < 0f) { out[d] = 0f; continue; }   // in water
            out[d] = (b - a) * 10f;
        }
        return out;
    }

    static float[] tileSlopesAhead(Floors f, float x, float y, boolean cave, float dir, boolean swims) {
        int tx = Ahead.tile(x), ty = Ahead.tile(y);
        if (!cave && f.hole(tx, ty) && !f.solid(tx, ty)) cave = true;
        float current = tileSlope(f, tx, ty, cave, dir, swims);

        double r = Math.toRadians(dir);
        float sx = (float) Math.sin(r), sy = (float) -Math.cos(r);
        float txEdge = sx > 0f ? (tx + 1) * 4f : tx * 4f;
        float tyEdge = sy > 0f ? (ty + 1) * 4f : ty * 4f;
        float dx = sx == 0f ? Float.POSITIVE_INFINITY : (txEdge - x) / sx;
        float dy = sy == 0f ? Float.POSITIVE_INFINITY : (tyEdge - y) / sy;
        float distance = Math.max(0f, Math.min(dx, dy)) + 0.01f;
        int nx = Ahead.tile(x + sx * distance), ny = Ahead.tile(y + sy * distance);
        if (nx == tx && ny == ty) return new float[]{current, Float.NaN};

        if (cave) {
            if (leaves(f.exit(tx, ty), nx - tx, ny - ty)) cave = false;
            else if (f.solid(nx, ny)) return new float[]{current, Float.NaN};
        } else if (f.hole(nx, ny)) {
            if (f.solid(nx, ny)) return new float[]{current, Float.NaN};
            cave = true;
        }
        return new float[]{current, tileSlope(f, nx, ny, cave, dir, swims)};
    }

    private static float tileSlope(Floors f, int tx, int ty, boolean cave, float dir, boolean swims) {
        float a = corner(f, tx, ty, cave), b = corner(f, tx + 1, ty, cave);
        float c = corner(f, tx, ty + 1, cave), d = corner(f, tx + 1, ty + 1, cave);
        return tileSlope(a, b, c, d, dir, swims);
    }

    private static float corner(Floors f, int tx, int ty, boolean cave) {
        return cave ? f.caveCorner(tx, ty) : f.surfaceCorner(tx, ty);
    }

    private static float steeper(float a, float b) { return Math.abs(a) > Math.abs(b) ? a : b; }

    static float steepestSlope(float[] tileSlopes, String way) {
        float worst = 0f;
        for (float slope : tileSlopes) {
            if (Float.isNaN(slope)) break;
            if ("up".equals(way) && slope < 0f) continue;
            if ("down".equals(way) && slope > 0f) continue;
            if (Math.abs(slope) > Math.abs(worst)) worst = slope;
        }
        return worst;
    }

    private static boolean leaves(int side, int dx, int dy) { return side == 0 ? dy > 0 : side == 1 ? dx > 0 : side == 2 ? dy < 0 : side == 3 && dx < 0; }
}
