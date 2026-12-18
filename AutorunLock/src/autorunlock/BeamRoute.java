/*
 * Autorun Lock - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package autorunlock;

import java.lang.reflect.Field;

/**
 * Waypoint Beam's planned way ("Take me home"), when that mod is installed and showing one. Only read, with
 * reflection, so neither mod needs the other.
 */
final class BeamRoute {

    private static Field route, from, shown, xs, ys;
    private static boolean gone;

    /**
     * The direction of the way from (x, y) (tiles, with fractions), towards a point of it about ahead tiles further on;
     * NaN when there is no way to follow, or you are at its end.
     */
    static float direction(float x, float y, int ahead) {
        if (gone) return Float.NaN;
        try {
            if (route == null && !find()) { gone = true; return Float.NaN; }
            Object r = shown.getBoolean(null) ? route.get(null) : null;
            if (r == null) return Float.NaN;
            if (xs == null) {
                Field fx = r.getClass().getDeclaredField("x"), fy = r.getClass().getDeclaredField("y");
                fx.setAccessible(true);
                fy.setAccessible(true);
                ys = fy;
                xs = fx;
            }
            return direction((int[]) xs.get(r), (int[]) ys.get(r), from.getInt(null), x, y, ahead);
        } catch (Throwable t) {
            gone = true;
            AutorunLockMod.logger.warning("Waypoint Beam's way can't be read, the wrong-way warning only uses this mod's own Go to : " + t);
            return Float.NaN;
        }
    }

    static float direction(int[] rx, int[] ry, int near, float x, float y, int ahead) {
        int n = Math.min(rx.length, ry.length);
        if (n < 2) return Float.NaN;
        int i = Math.min(n - 1, Math.max(0, near) + ahead);
        double dx = rx[i] + 0.5 - x, dy = ry[i] + 0.5 - y;
        return Math.hypot(dx, dy) < 2.5 ? Float.NaN : (float) Math.toDegrees(Math.atan2(dx, -dy));
    }

    private static boolean find() throws Exception {
        Class<?> c;
        try { c = Class.forName("net.encode.waypointbeam.Waypoints", true, BeamRoute.class.getClassLoader()); }
        catch (ClassNotFoundException | LinkageError e) { return false; }
        from = c.getDeclaredField("routeFrom");
        shown = c.getDeclaredField("navShown");
        Field r = c.getDeclaredField("route");
        from.setAccessible(true);
        shown.setAccessible(true);
        r.setAccessible(true);
        route = r;
        return true;
    }
}
