package guardgear;

import com.wurmonline.client.renderer.WorldRender;
import com.wurmonline.client.renderer.backend.Queue;
import com.wurmonline.client.renderer.cell.CreatureCellRenderable;
import com.wurmonline.client.renderer.gui.HeadsUpDisplay;
import com.wurmonline.client.renderer.gui.text.TextFont;

import java.lang.reflect.Field;
import java.util.Map;

/**
 * Text above guards' heads ("Guard" by default), drawn with the game's interface each frame:
 * a point a little above the guard's feet is turned into a screen position with the camera's own
 * projection and view, and the text is drawn there. Only guards in range and in front of the camera get one.
 */
public final class GuardLabels {
    private static final int[][] OUTLINE = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}, {-1, -1}, {1, 1}, {-1, 1}, {1, -1}};
    private static Field projField, viewField;
    private static boolean failed;
    private static long nextLog;
    private static int logsLeft = 12;
    private static final float[] P = new float[16], V = new float[16];

    private GuardLabels() { }

    /** called by the game's interface renderer at the start of each frame, before the windows are drawn */
    public static void draw(Object queue, HeadsUpDisplay hud, TextFont text, float frac) {
        if (!GuardGear.label || failed || hud == null || text == null || !(queue instanceof Queue)) return;
        Object l = GuardGear.listener;
        if (l == null) return;
        try {
            WorldRender wr = hud.getWorld() == null ? null : hud.getWorld().getWorldRenderer();
            if (wr == null || hud.getWorld().getPlayer() == null) return;
            if (projField == null) {
                projField = WorldRender.class.getDeclaredField("projectionMatrixWorld");
                viewField = WorldRender.class.getDeclaredField("viewMatrixWorldRender");
                projField.setAccessible(true);
                viewField.setAccessible(true);
            }
            ((com.wurmonline.client.renderer.Matrix) projField.get(wr)).get(P);
            ((com.wurmonline.client.renderer.Matrix) viewField.get(wr)).get(V);
            boolean colMajor = Math.abs(P[11] + 1f) < 0.01f || Math.abs(P[14] + 1f) >= 0.01f;   // OpenGL layout

            @SuppressWarnings("unchecked")
            Map<Long, CreatureCellRenderable> creatures = (Map<Long, CreatureCellRenderable>)
                    l.getClass().getMethod("getCreatures").invoke(l);
            long[] ids = GuardGear.labelAll ? GuardGear.guardIds() : GuardGear.dressedIds();
            if (ids.length == 0) return;

            String s = GuardGear.labelText == null ? "" : GuardGear.labelText;
            if (s.isEmpty()) return;
            // the game's own normal text font (the one that showed in 0.2); bigger fonts made by the mod never showed
            int off = 1;
            float[] c = GuardGear.labelColour;
            int w = hud.getWidth(), h = hud.getHeight();
            int tw = text.getWidth(s);
            float cx = wr.getCameraX(), cy = wr.getCameraY(), cz = wr.getCameraZ();
            float range2 = GuardGear.labelRange * GuardGear.labelRange;
            // dark colours get a light outline, light colours a dark one, so the text is readable on any background
            boolean dark = 0.299f * c[0] + 0.587f * c[1] + 0.114f * c[2] < 0.4f;
            float o = dark ? 0.9f : 0f;

            for (long id : ids) {
                CreatureCellRenderable r = creatures.get(id);
                if (r == null) continue;
                float x = r.getXPosValue(frac), y = r.getYPosValue(frac), hh = r.getHPosValue(frac) + GuardGear.labelHeight;
                float dx = x - cx, dy = hh - cy, dz = y - cz;
                if (dx * dx + dy * dy + dz * dz > range2) continue;
                // the game's view matrix holds the camera's rotation with an unrotated offset, so the point is
                // taken relative to the camera first and then turned with that rotation (x east, height up, y south)
                float[] sp = project(dx, dy, dz, colMajor, w, h);
                long now = System.currentTimeMillis();
                if (logsLeft > 0 && now >= nextLog) {
                    // a few check lines per session (one every 10 seconds) so a wrong position can be fixed from the log
                    logsLeft--;
                    nextLog = now + 10000L;
                    float[] e = mul(V, dx, dy, dz, 0f, true);
                    GuardGear.log("label check: guard " + id + " is " + Math.round(Math.sqrt(dx * dx + dy * dy + dz * dz))
                            + " m away, eye " + Math.round(e[0]) + "," + Math.round(e[1]) + "," + Math.round(e[2])
                            + ", screen " + (sp == null ? "off screen / behind" : Math.round(sp[0]) + "," + Math.round(sp[1]))
                            + " of " + w + "x" + h + ", guards with text " + ids.length + ", font " + text.getClass().getSimpleName()
                            + " " + GuardGear.labelSize + " width " + tw + " height " + text.getHeight());
                }
                if (sp == null) continue;
                int sx = Math.round(sp[0]) - tw / 2, sy = Math.round(sp[1]);
                Queue q = (Queue) queue;
                for (int[] d : OUTLINE) {
                    text.moveTo(sx + d[0] * off, sy + d[1] * off);
                    text.paint(q, s, o, o, o, 0.8f);
                }
                text.moveTo(sx, sy);
                text.paint(q, s, c[0], c[1], c[2], 1f);
            }
        } catch (Throwable e) {
            failed = true;   // stop trying for this session rather than flooding the log every frame
            GuardGear.log("label drawing stopped : " + e);
        }
    }

    private static int fontSize;
    private static TextFont bigFont;

    /** a bold font of the chosen size, made once (the game's own font class); the normal font if that fails */
    private static TextFont font(int size, TextFont fallback) {
        if (size <= 0) return fallback;
        if (bigFont != null && fontSize == size) return bigFont;
        try {
            Class<?> k = Class.forName("com.wurmonline.client.renderer.gui.text.GuiTextFont");
            java.lang.reflect.Constructor<?> c = k.getDeclaredConstructor(java.awt.Font.class);
            c.setAccessible(true);
            bigFont = (TextFont) c.newInstance(new java.awt.Font("SansSerif", java.awt.Font.BOLD, size));
            fontSize = size;
            return bigFont;
        } catch (Throwable e) {
            GuardGear.log("label font size " + size + " not available, using the normal font : " + e);
            GuardGear.labelSize = 0;
            return fallback;
        }
    }

    /** a point in render space -> screen pixels (top left 0,0), or null when behind the camera or off screen */
    private static float[] project(float x, float y, float z, boolean colMajor, int w, int h) {
        float[] e = mul(V, x, y, z, 0f, true);   // rotation only (the view matrix is column-major)
        e[3] = 1f;
        float[] c = mul(P, e[0], e[1], e[2], e[3], colMajor);
        if (c[3] <= 0.01f) return null;
        float nx = c[0] / c[3], ny = c[1] / c[3];
        if (nx < -1.2f || nx > 1.2f || ny < -1.2f || ny > 1.2f) return null;
        return new float[]{(nx + 1f) * 0.5f * w, (1f - ny) * 0.5f * h};
    }

    private static float[] mul(float[] m, float x, float y, float z, float wv, boolean colMajor) {
        float[] out = new float[4];
        for (int i = 0; i < 4; i++) {
            out[i] = colMajor
                    ? m[i] * x + m[4 + i] * y + m[8 + i] * z + m[12 + i] * wv
                    : m[i * 4] * x + m[i * 4 + 1] * y + m[i * 4 + 2] * z + m[i * 4 + 3] * wv;
        }
        return out;
    }
}
