/*
 * Waypoint Beam - a client mod for Wurm Unlimited.
 *
 * Original mod maker: Meredit (Locath on Discord), who plays Delulu on Sklotopolis Infinity 6.
 * Version 2.0 and later changes by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package net.encode.waypointbeam;

import java.lang.reflect.Method;

/**
 * The waypoint set on SkloGraphics' map ("Set waypoint here", the orange pin). Only SkloGraphics' public
 * answers are asked for (is one set, its tile x and y, its name); none of its code is used. When SkloGraphics
 * is not installed, or an older one without map waypoints, everything here says "no pin".
 */
final class SkloPin {

    private SkloPin() { }

    private static final String CLASS = "com.sklotopolis.mod.client.graphics.map.MapWaypoint";
    private static Method active, x, y, label;
    private static boolean looked, missing;

    private static boolean find() {
        if (looked) return !missing;
        looked = true;
        for (ClassLoader l : new ClassLoader[]{SkloPin.class.getClassLoader(), Thread.currentThread().getContextClassLoader(), ClassLoader.getSystemClassLoader()}) {
            if (l == null) continue;
            try {
                Class<?> c = Class.forName(CLASS, true, l);
                active = c.getMethod("active");
                x = c.getMethod("x");
                y = c.getMethod("y");
                label = c.getMethod("label");
                return true;
            } catch (Throwable ignored) { }
        }
        missing = true;
        return false;
    }

    /** true when SkloGraphics with map waypoints is there */
    static boolean available() { return find(); }

    /** {tile x, tile y} of the pin, or null when none is set (or SkloGraphics is not there) */
    static float[] where() {
        if (!find()) return null;
        try {
            if (!(Boolean) active.invoke(null)) return null;
            return new float[]{(Float) x.invoke(null), (Float) y.invoke(null)};
        } catch (Throwable t) {
            missing = true;
            Waypoints.logger.log(java.util.logging.Level.WARNING, "SkloGraphics map waypoint could not be read", t);
            return null;
        }
    }

    static String name() {
        try { Object s = find() ? label.invoke(null) : null; return s == null || s.toString().isEmpty() ? "Map waypoint" : s.toString(); }
        catch (Throwable t) { return "Map waypoint"; }
    }
}
