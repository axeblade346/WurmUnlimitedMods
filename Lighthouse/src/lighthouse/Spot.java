/*
 * Lighthouse - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package lighthouse;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

/**
 * Hands turning spotlights to SkloGraphics, which draws them like its wagon lanterns. Everything goes through
 * reflection : without SkloGraphics, or with a version that works differently, this simply stays off.
 */
public final class Spot {
    private static final String FX = "com.sklotopolis.mod.client.graphics.fx.";
    private static final float REACH = 40f, INNER = 7f, OUTER = 15f;
    private static final float FARTHEST = 400f;
    private static boolean ready;
    private static volatile boolean failed;
    private static Constructor<?> make;
    private static Method cone, sees;
    private static final Map<String, Field> fields = new HashMap<>();
    private static final Map<Long, Object> lights = new HashMap<>();

    private Spot() {
    }

    private static void prepare() throws Exception {
        if (ready) return;
        Class<?> beam = Class.forName(FX + "Flashlight$Beam"), light = Class.forName(FX + "Flashlight");
        make = beam.getDeclaredConstructor(long.class);
        make.setAccessible(true);
        cone = light.getDeclaredMethod("cone", beam, boolean.class);
        cone.setAccessible(true);
        sees = light.getDeclaredMethod("enabled");
        for (String f : new String[]{"lamp", "wantOn", "level", "x", "y", "h", "fx", "fy", "fh", "cr", "cg", "cb", "glow", "range", "inner", "outer"}) {
            Field d = beam.getDeclaredField(f);
            d.setAccessible(true);
            fields.put(f, d);
        }
        ready = true;
    }

    /** true when SkloGraphics draws the spotlights : if not, the soft glow is made larger instead */
    static boolean works() {
        if (!Config.spotHooked || failed || !Config.spotlight) return false;
        try {
            prepare();
            return (Boolean) sees.invoke(null);
        } catch (Throwable t) {
            fail(t);
            return false;
        }
    }

    private static void fail(Throwable t) {
        failed = true;
        LighthouseMod.logger.log(Level.WARNING, "No spotlight : this SkloGraphics version works differently", t);
    }

    /** called by SkloGraphics once a frame : is there any light to show? */
    public static boolean any() {
        return !failed && Config.enabled && Config.spotlight && Lamps.shown.length > 0;
    }

    /** called by SkloGraphics once a frame, after it listed its own vehicle lamps */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void collect(List list, int playerLayer) {
        if (!any()) return;
        try {
            prepare();
            long now = System.currentTimeMillis();
            int n = 0;
            for (Lamp l : Lamps.shown) {                                   // nearest first
                if (n >= Config.spotMost || l.distanceTo(Lamps.playerX, Lamps.playerY) > FARTHEST) break;
                float s = Config.spotBrightness * Lamps.level(l);
                if (s <= 0.003f) continue;
                n++;
                for (int i = 0; i < Config.beams; i++) {
                    long key = l.id * 2 + i;
                    Object b = lights.get(key);
                    if (b == null) {
                        if (lights.size() > 64) lights.clear();
                        lights.put(key, b = make.newInstance(key));
                        fields.get("lamp").setBoolean(b, true);           // dims by day and casts shadows only close by
                        fields.get("wantOn").setBoolean(b, true);
                        set(b, "range", REACH);
                        set(b, "inner", INNER);
                        set(b, "outer", OUTER);
                    }
                    double a = Lamp.angle(l.id, now, Config.turnSeconds) + i * Math.PI;
                    float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
                    set(b, "level", 1f);
                    set(b, "x", l.x + dx * 0.5f);                          // in front of the lamp, or its own post is in the way
                    set(b, "y", l.y + dy * 0.5f);
                    set(b, "h", l.h);
                    set(b, "fx", dx * 0.9976f);                            // 4 degrees down
                    set(b, "fy", dy * 0.9976f);
                    set(b, "fh", -0.0698f);
                    set(b, "cr", l.r * s);
                    set(b, "cg", l.g * s);
                    set(b, "cb", l.b * s);
                    set(b, "glow", Math.min(1f, s) * 0.5f);
                    cone.invoke(null, b, playerLayer < 0);
                    list.add(b);
                }
            }
        } catch (Throwable t) {
            fail(t);
        }
    }

    private static void set(Object beam, String field, float value) throws IllegalAccessException {
        fields.get(field).setFloat(beam, value);
    }
}
