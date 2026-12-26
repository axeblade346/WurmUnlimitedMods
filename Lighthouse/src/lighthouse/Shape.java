/*
 * Lighthouse - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package lighthouse;

import java.nio.FloatBuffer;

/**
 * The triangles of the beam in the air and of the flash : 7 numbers a corner (x, height, y, red, green, blue, alpha).
 * Drawn on top of the picture by adding light, so black means nothing there. No game classes here.
 */
final class Shape {
    static final int FLOATS = 7;
    private static final int STEPS = 12;                                  // along the beam
    private static final float[] ACROSS = {-1f, -0.5f, 0f, 0.5f, 1f};
    private static final float[] LIGHT = {0f, 0.5f, 1f, 0.5f, 0f};
    private static final float START = 0.35f;                              // half the width at the lamp
    private static final int ROUND = 20;
    static final int BEAM_CORNERS = STEPS * (ACROSS.length - 1) * 6;
    static final int FLASH_CORNERS = ROUND * 9;

    private Shape() {
    }

    /**
     * A flat strip that is turned towards the eye at every step, so it looks like a round shaft from all sides.
     * All positions are relative to the same point. (dx, dy) is the way it points, length 1.
     */
    static void beam(FloatBuffer out, float x, float h, float y, float dx, float dy, float length, float width,
                     float r, float g, float b, float ex, float eh, float ey) {
        float[][] row = new float[STEPS + 1][];
        for (int i = 0; i <= STEPS; i++) {
            float t = (float) i / STEPS;
            t = t * t * 0.5f + t * 0.5f;                                   // shorter steps near the lamp
            float d = 0.25f + t * length;
            float cx = x + dx * d, cy = y + dy * d;
            float vx = ex - cx, vh = eh - h, vy = ey - cy;
            // across = way of the beam x way to the eye
            float sx = -dy * vh, sh = dy * vx - dx * vy, sy = dx * vh;
            float s = (float) Math.sqrt(sx * sx + sh * sh + sy * sy), v = (float) Math.sqrt(vx * vx + vh * vh + vy * vy);
            float half = START + Math.max(0, width / 2 - START) * t;
            float side = s < 1e-4f ? 0 : half / s;
            // weaker when you look along the beam, or stand in it : no light filling the whole screen
            float look = v < 1e-3f ? 0 : Math.min(1, s / v * 3f) * Math.min(1, v / (half + 2f));
            float fade = (float) Math.pow(1 - t, 1.6) * look;
            row[i] = new float[]{cx, h, cy, sx * side, sh * side, sy * side, fade};
        }
        float[] all = new float[BEAM_CORNERS * FLOATS];                    // one copy is much faster than one by one
        int n = 0;
        for (int i = 0; i < STEPS; i++) {
            for (int a = 0; a < ACROSS.length - 1; a++) {
                n = corner(all, n, row[i], a, r, g, b);
                n = corner(all, n, row[i + 1], a, r, g, b);
                n = corner(all, n, row[i + 1], a + 1, r, g, b);
                n = corner(all, n, row[i], a, r, g, b);
                n = corner(all, n, row[i + 1], a + 1, r, g, b);
                n = corner(all, n, row[i], a + 1, r, g, b);
            }
        }
        out.put(all, 0, n);
    }

    private static int corner(float[] out, int n, float[] p, int a, float r, float g, float b) {
        float w = ACROSS[a], l = LIGHT[a] * p[6];
        out[n] = p[0] + p[3] * w;
        out[n + 1] = p[1] + p[4] * w;
        out[n + 2] = p[2] + p[5] * w;
        out[n + 3] = r * l;
        out[n + 4] = g * l;
        out[n + 5] = b * l;
        out[n + 6] = 1f;
        return n + FLOATS;
    }

    /** Many beams cross each other in the picture : each is a little weaker, or they turn into one white band. */
    static float share(int beams) {
        return 1 / (1 + 0.07f * (beams - 1));
    }

    /** How much of the light shines into the eye, 0 to 1. cos = 1 when the beam points right at it. */
    static float facing(float cos) {
        float t = Math.max(0, Math.min(1, (cos - 0.966f) / (0.9995f - 0.966f)));  // starts about 15 degrees away
        return t * t * (3 - 2 * t);
    }

    /** Radius of the glow around the lamp : grows with the distance so that a far lighthouse stays a clear point of light. */
    static float flashRadius(float distance, float facing) {
        return (0.35f + distance * 0.007f) * (1 + 2.2f * facing);
    }

    /** A round glow that faces the eye : bright in the middle, soft at the edge. */
    static void flash(FloatBuffer out, float x, float h, float y, float radius, float r, float g, float b,
                      float ex, float eh, float ey) {
        float vx = ex - x, vh = eh - h, vy = ey - y;
        float v = (float) Math.sqrt(vx * vx + vh * vh + vy * vy);
        if (v < 1e-3f) { vx = 1; v = 1; }
        vx /= v; vh /= v; vy /= v;
        float flat = (float) Math.hypot(vx, vy);
        float ax = flat < 1e-3f ? 1 : -vy / flat, ay = flat < 1e-3f ? 0 : vx / flat;        // level, across the view
        float bx = vh * ay, bh = vy * ax - vx * ay, by = -vh * ax;                          // up, across the view
        // a little towards the eye, so the lamp itself does not cut it off
        float near = Math.min(0.4f, v * 0.5f);
        x += vx * near; h += vh * near; y += vy * near;
        for (int i = 0; i < ROUND; i++) {
            double a0 = 2 * Math.PI * i / ROUND, a1 = 2 * Math.PI * (i + 1) / ROUND;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            float m = radius * 0.35f;
            float[] p0 = {ax * c0 + bx * s0, bh * s0, ay * c0 + by * s0}, p1 = {ax * c1 + bx * s1, bh * s1, ay * c1 + by * s1};
            point(out, x, h, y, p0, 0, r, g, b, 1f);
            point(out, x, h, y, p0, m, r, g, b, 0.3f);
            point(out, x, h, y, p1, m, r, g, b, 0.3f);
            point(out, x, h, y, p0, m, r, g, b, 0.3f);
            point(out, x, h, y, p0, radius, r, g, b, 0f);
            point(out, x, h, y, p1, radius, r, g, b, 0f);
            point(out, x, h, y, p0, m, r, g, b, 0.3f);
            point(out, x, h, y, p1, radius, r, g, b, 0f);
            point(out, x, h, y, p1, m, r, g, b, 0.3f);
        }
    }

    private static void point(FloatBuffer out, float x, float h, float y, float[] d, float f, float r, float g, float b, float l) {
        out.put(x + d[0] * f).put(h + d[1] * f).put(y + d[2] * f).put(r * l).put(g * l).put(b * l).put(1f);
    }

    /** 1 at night, 0 in full daylight. Seconds of the game's clock : the sun is lowest at midnight. */
    static float night(long wurmSeconds) {
        double sun = -Math.cos((Math.floorMod(wurmSeconds, 86400L)) / 86400.0 * 2 * Math.PI);
        double t = Math.max(0, Math.min(1, (sun + 0.3) / 0.4));
        return (float) (1 - t * t * (3 - 2 * t));
    }
}
