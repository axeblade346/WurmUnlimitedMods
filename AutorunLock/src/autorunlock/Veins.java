/*
 * Autorun Lock - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package autorunlock;

/**
 * Ore veins ahead in a cave: a wagon or large cart that runs into one throws you off it. Names none of the game's
 * classes, so it can be tested alone.
 */
final class Veins {

    interface Rock { boolean vein(int tx, int ty); }

    /**
     * Metres from (x, y) to the first vein tile on the way ahead, looking along three lines: the middle and halfWide
     * metres to either side (what you drive is wider than a line). NaN when none is within far metres.
     */
    static float ahead(Rock rock, float x, float y, float dir, float far, float halfWide) {
        double r = Math.toRadians(dir);
        float sx = (float) Math.sin(r), sy = (float) -Math.cos(r);
        float best = Float.NaN;
        for (int side = -1; side <= 1; side++) {
            float lx = x + side * halfWide * -sy, ly = y + side * halfWide * sx;
            for (float d = 0f; d <= far; d += 0.1f) {
                if (!Float.isNaN(best) && d >= best) break;
                if (rock.vein(Ahead.tile(lx + sx * d), Ahead.tile(ly + sy * d))) { best = d; break; }
            }
        }
        return best;
    }
}
