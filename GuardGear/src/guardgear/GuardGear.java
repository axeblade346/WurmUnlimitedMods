package guardgear;

import com.wurmonline.client.renderer.gui.HeadsUpDisplay;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * How it works:
 *  - every tower or kingdom guard the server adds is remembered (the same values the game used to add it);
 *  - the first time the server sends gear for one, the guard is added again as a player-type creature with the
 *    matching player model (male/female, same kingdom), so the game's own player code draws the body, armour,
 *    weapons, hair and helmets (armor.xml decides what a helmet hides) and uses the player animations;
 *  - its face (face, hair, hair colour, skin, eyes, eye colour, beard or eyebrows) is worked out from its id,
 *    so the same guard always gets the same face and nothing is stored;
 *  - guards that never get gear are left alone.
 */
public final class GuardGear {
    public static volatile HeadsUpDisplay hud;
    static final File LOG = new File(new File(new File(System.getProperty("user.dir", ".")).getAbsoluteFile(), "mods"), "guardgear" + File.separator + "guardgear.log");

    private static final Map<Long, Object[]> GUARDS = new HashMap<>();   // id -> addTheCreature arguments
    private static final Set<Long> DRESSED = new HashSet<>();
    private static boolean busy;
    public static volatile boolean enabled = true;
    private static int dressedTotal;
    public static volatile Object listener;                                     // the game's server connection listener

    // ---------------------------------------------------------------- settings (guardgear.properties and the window)
    public static volatile boolean tabard = true;            // draw the kingdom tabard on dressed guards
    public static volatile boolean label = true;             // text above guards' heads
    public static volatile boolean labelAll = false;         // also above guards without gear
    public static volatile String labelText = "Guard";
    public static volatile float[] labelColour = {1f, 0.8f, 0.2f};   // #FFCC33
    public static volatile float labelRange = 80f;           // metres from the camera (a tower answers calls 20 tiles out)
    public static volatile float labelHeight = 1.95f;        // metres above the guard's feet
    public static volatile int labelSize = 0;                // not used for now: the text uses the game's normal font

    static final int TABARD = 831;                    // kingdom tabard
    static final byte TABARD_SLOT = 15;               // the display slot the server uses for a worn tabard
    static final byte COTTON = 17;                    // the tabard's material; the game picks the kingdom design itself
    private static boolean tabardBusy;

    /** addTheCreature arguments: 0 id, 1 model, 2 name, 3 hover text, ..., 11 kind (1 = player-type) */
    public static synchronized void added(Object listener, Object[] a) {
        if (busy || a == null || a.length < 12) return;
        long id = (Long) a[0];
        String model = (String) a[1];
        if (isGuard(model)) {
            GUARDS.put(id, a.clone());
            DRESSED.remove(id);
        }
    }

    public static synchronized void deleted(long id) {
        if (busy) return;
        GUARDS.remove(id);
        forget(id);
    }

    private static void forget(long id) {
        DRESSED.remove(id);
        MOVED.remove(id);
        WORN.remove(id);
    }

    // per dressed guard: the display slots it has gear in now (tabard not counted), and which of the server's
    // hand / arm slots had their item moved to a held or shield slot (server slot -> slot it is drawn in)
    private static final Map<Long, Set<Byte>> WORN = new HashMap<>();
    private static final Map<Long, Map<Byte, Byte>> MOVED = new HashMap<>();

    /** gear arrives for creature id: turn a remembered guard into a dressed one first */
    public static synchronized void gear(Object listener, long id) {
        GuardGear.listener = listener;
        if (busy || !enabled || DRESSED.contains(id)) return;
        Object[] a = GUARDS.get(id);
        if (a == null) return;
        String model = (String) a[1];
        String st = swap(listener, id, a, playerModel(model), (byte) 1, true);
        if (st == null) return;
        DRESSED.add(id);
        WORN.put(id, new HashSet<>());
        MOVED.put(id, new HashMap<>());
        dressedTotal++;
        log("dressed '" + a[2] + "' id " + id + " : " + model + " -> " + playerModel(model) + ", group " + kingdomOf(model)
                + ", face " + Long.toHexString(faceFor(id, kingdomOf(model))) + ", " + st);
    }

    /** a dressed guard with no gear left goes back to the normal guard look */
    private static synchronized void undress(Object listener, long id) {
        Object[] a = GUARDS.get(id);
        if (a == null || !DRESSED.contains(id)) return;
        String st = swap(listener, id, a, (String) a[1], (Byte) a[11], false);
        if (st == null) return;
        forget(id);
        log("undressed '" + a[2] + "' id " + id + " (no gear left) : back to " + a[1] + ", " + st);
    }

    /**
     * the guard is removed from this screen and added again with another model and kind, where it stands now
     * (not where it stood when it came into view), keeping the health and attitude the server already sent.
     * Returns what was kept (for the log), or null if it didn't work.
     */
    private static String swap(Object listener, long id, Object[] a, String model, byte kind, boolean face) {
        busy = true;
        try {
            Object[] b = a.clone();
            b[1] = model;
            b[11] = kind;
            Class<?> c = listener.getClass();
            Method find = c.getDeclaredMethod("findCreature", long.class);
            find.setAccessible(true);
            Object old = find.invoke(listener, id);
            Object[] kept = keepState(old);
            String where = currentPlace(old, b);
            Method del = c.getDeclaredMethod("deleteCreature", long.class);
            del.setAccessible(true);
            del.invoke(listener, id);
            Method add = null;
            for (Method m : c.getDeclaredMethods()) if (m.getName().equals("addTheCreature") && m.getParameterCount() == b.length) add = m;
            if (add == null) throw new NoSuchMethodException("addTheCreature");
            add.setAccessible(true);
            add.invoke(listener, b);
            if (face) {
                Method f = c.getDeclaredMethod("setNewFace", long.class, long.class);
                f.setAccessible(true);
                f.invoke(listener, id, faceFor(id, kingdomOf((String) a[1])));
            }
            return putState(find.invoke(listener, id), kept) + ", " + where;
        } catch (Throwable e) {
            log("could not change guard " + id + " : " + e);
            return null;
        } finally { busy = false; }
    }

    /** addTheCreature arguments 5-9 are x, y, height, facing and layer: take them from the guard as it is now */
    private static String currentPlace(Object r, Object[] b) {
        if (r == null || b.length < 10) return "place from first sight";
        try {
            Class<?> k = r.getClass();
            b[5] = k.getMethod("getXPos").invoke(r);
            b[6] = k.getMethod("getYPos").invoke(r);
            b[7] = k.getMethod("getHPos").invoke(r);
            // the game stores a creature's facing as 180 - the server's value, so turn it back before sending it again
            b[8] = 180f - (Float) k.getMethod("getRot").invoke(r);
            b[9] = (byte) (int) (Integer) k.getMethod("getLayer").invoke(r);
            return "at " + b[5] + ", " + b[6];
        } catch (Throwable e) {
            return "place from first sight (" + e + ")";
        }
    }

    // ---------------------------------------------------------------- gear taken off
    /** before the game clears a slot: a moved item is cleared where it is drawn, not where the server had it */
    public static synchronized byte removing(Object listener, long id, byte slot) {
        if (busy || tabardBusy || !DRESSED.contains(id)) return slot;
        Map<Byte, Byte> m = MOVED.get(id);
        Byte to = m == null ? null : m.remove(slot);
        if (to == null) return slot;
        // a weapon and a gauntlet in the same hand share the server's slot number: the moved item (the weapon)
        // is the one taken off here; the gauntlet stays
        log("guard " + id + " : item taken off slot " + slot + ", cleared from slot " + to);
        return to;
    }

    /** after the game cleared a slot: a guard with no gear left goes back to the normal guard look */
    public static void afterRemove(Object listener, long id, byte slot) {
        synchronized (GuardGear.class) {
            if (busy || tabardBusy || slot == TABARD_SLOT || !DRESSED.contains(id)) return;
            Set<Byte> w = WORN.get(id);
            if (w == null) return;
            w.remove(slot);
            if (!w.isEmpty()) return;
        }
        undress(listener, id);
    }

    // ---------------------------------------------------------------- kingdom tabard
    // The server won't let guards wear a tabard, so the mod gives dressed guards one on this screen only, the same
    // way the server would send a worn tabard. A tabard is painted onto the body texture like the coif, so it is put
    // on again after every other piece of gear arrives, to stay on top of the armour.

    /** after the game has handled a piece of gear: put the tabard on (again) so it stays on top */
    public static void afterGear(Object listener, long id, byte slot) {
        if (slot == TABARD_SLOT || tabardBusy) return;
        synchronized (GuardGear.class) {
            if (!DRESSED.contains(id)) return;
            Set<Byte> w = WORN.get(id);
            if (w != null) w.add(slot);
        }
        if (tabard) putTabard(listener, id, true);
    }

    /** put a tabard on one dressed guard (true) or take it off (false) */
    static synchronized void putTabard(Object listener, long id, boolean on) {
        if (listener == null || tabardBusy) return;
        tabardBusy = true;
        try {
            Class<?> c = listener.getClass();
            Method remove = c.getDeclaredMethod("removeClothing", long.class, byte.class);
            remove.setAccessible(true);
            remove.invoke(listener, id, TABARD_SLOT);
            if (on) {
                Method add = c.getDeclaredMethod("addClothing", long.class, int.class, byte.class, boolean.class,
                        float.class, float.class, float.class, float.class, float.class, float.class, byte.class, byte.class);
                add.setAccessible(true);
                add.invoke(listener, id, TABARD, TABARD_SLOT, false, 0f, 0f, 0f, 0f, 0f, 0f, COTTON, (byte) 0);
            }
        } catch (Throwable e) {
            log("tabard " + (on ? "on" : "off") + " failed for guard " + id + " : " + e);
        } finally { tabardBusy = false; }
    }

    /** the game paints the helmet (coif) after the tabard; for dressed guards the tabard is painted once more last */
    public static boolean tabardOnTop(long id) {
        if (!tabard) return false;
        synchronized (GuardGear.class) { return DRESSED.contains(id); }
    }

    /** the window's switch: every dressed guard gets or loses its tabard straight away */
    public static void setTabard(boolean on) {
        tabard = on;
        Object l = listener;
        if (l == null) return;
        for (long id : dressedIds()) putTabard(l, id, on);
        log("tabard : " + (on ? "on" : "off"));
    }

    static synchronized long[] dressedIds() {
        long[] a = new long[DRESSED.size()];
        int i = 0;
        for (long id : DRESSED) a[i++] = id;
        return a;
    }

    static synchronized boolean isDressed(long id) { return DRESSED.contains(id); }

    static synchronized long[] guardIds() {
        long[] a = new long[GUARDS.size()];
        int i = 0;
        for (long id : GUARDS.keySet()) a[i++] = id;
        return a;
    }

    /** #RRGGBB, RRGGBB or R,G,B (0-255); null if it isn't a colour */
    public static float[] parseColour(String s) {
        if (s == null) return null;
        String t = s.trim();
        try {
            if (t.contains(",")) {
                String[] p = t.split("\\s*,\\s*");
                if (p.length != 3) return null;
                float[] c = new float[3];
                for (int i = 0; i < 3; i++) {
                    int v = Integer.parseInt(p[i].trim());
                    if (v < 0 || v > 255) return null;
                    c[i] = v / 255f;
                }
                return c;
            }
            if (t.startsWith("#")) t = t.substring(1);
            if (t.length() != 6) return null;
            int v = Integer.parseInt(t, 16);
            return new float[]{((v >> 16) & 255) / 255f, ((v >> 8) & 255) / 255f, (v & 255) / 255f};
        } catch (NumberFormatException e) { return null; }
    }

    public static String colourText(float[] c) {
        return String.format("#%02X%02X%02X", Math.round(c[0] * 255), Math.round(c[1] * 255), Math.round(c[2] * 255));
    }

    // Guards keep weapons, tools and shields inside a hand or arm body part, not in the held and shield slots players
    // use. The server turns those body parts into display slots the game can't draw them in, and the hand ones are
    // the same slots as the gauntlets (7 left, 8 right), so whichever arrives last wins.
    // For a dressed guard, anything in a hand or arm slot that is not armour, clothing or jewellery goes to the
    // player slots instead: shields to the shield slot (11), bows to the left held slot (0, where players' bows
    // are drawn too), everything else (weapons, tools, special items such as the Sword of Magranon) to the held slot
    // of that side (0 left, 1 right). Each move is remembered, so taking the item off clears the right slot.
    private static Object modelNames;      // the game's map of item template id -> model name
    public static byte slot(Object listener, long id, int templateId, byte slot) {
        boolean left;
        switch (slot) {
            case 5: case 7: case 26: left = true; break;     // left arm, left hand
            case 6: case 8: case 27: left = false; break;    // right arm, right hand
            default: return slot;
        }
        synchronized (GuardGear.class) { if (!DRESSED.contains(id)) return slot; }
        try {
            if (modelNames == null) {
                java.lang.reflect.Field w = field(listener.getClass(), "world");
                w.setAccessible(true);
                Object world = w.get(listener);
                modelNames = world.getClass().getMethod("getTemplateItemModelNameList").invoke(world);
            }
            Object o = ((Map<?, ?>) modelNames).get(templateId);
            if (o == null) return slot;
            String name = o.toString();
            if (name.startsWith("model.armour") || name.startsWith("model.cloth") || name.startsWith("model.decoration")) return slot;
            byte to;
            if (name.startsWith("model.shield")) to = 11;
            else if (name.startsWith("model.bow")) to = 0;
            else to = (byte) (left ? 0 : 1);
            synchronized (GuardGear.class) {
                Map<Byte, Byte> m = MOVED.get(id);
                if (m != null) m.put(slot, to);
            }
            log("guard " + id + " : " + name + " moved from slot " + slot + " to slot " + to);
            return to;
        } catch (Throwable e) {
            log("slot check failed : " + e);
            return slot;
        }
    }

    // The game keeps some values on the creature itself that the server sends only once or when they change
    // (health, attitude). A creature added again starts at 0 health ("dying"), so these are copied
    // from the old copy of the guard to the new one.
    private static final String[] KEEP = {"percentHealth", "attitude"};

    static Object[] keepState(Object r) {
        Object[] v = new Object[KEEP.length];
        if (r == null) return v;
        for (int i = 0; i < KEEP.length; i++) {
            try { java.lang.reflect.Field f = field(r.getClass(), KEEP[i]); f.setAccessible(true); v[i] = f.get(r); }
            catch (Throwable e) { v[i] = null; }
        }
        return v;
    }

    static String putState(Object r, Object[] v) {
        if (r == null) return "state not copied (guard not found)";
        StringBuilder s = new StringBuilder("kept");
        for (int i = 0; i < KEEP.length; i++) {
            if (v[i] == null) { s.append(' ').append(KEEP[i]).append("=?"); continue; }
            try { java.lang.reflect.Field f = field(r.getClass(), KEEP[i]); f.setAccessible(true); f.set(r, v[i]); s.append(' ').append(KEEP[i]).append('=').append(v[i]); }
            catch (Throwable e) { s.append(' ').append(KEEP[i]).append("=failed"); }
        }
        return s.toString();
    }

    private static java.lang.reflect.Field field(Class<?> c, String name) throws NoSuchFieldException {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            try { return k.getDeclaredField(name); } catch (NoSuchFieldException e) { /* look in the parent class */ }
        }
        throw new NoSuchFieldException(name);
    }

    static boolean isGuard(String model) {
        if (model == null) return false;
        String m = model.toLowerCase();
        if (m.contains("spirit")) return false;                    // deed guards (spirit templars) can't wear gear
        return m.startsWith("model.creature.humanoid.human.guard");  // tower guards and kingdom guards
    }

    /** model.creature.humanoid.human.guard.tower.male.free. -> model.creature.humanoid.human.player.male.free. */
    static String playerModel(String guard) {
        String m = guard.toLowerCase();
        String sex = m.contains(".female") ? "female" : "male";
        int i = m.indexOf("." + sex);
        String tail = i < 0 ? "" : guard.substring(i + sex.length() + 1);   // kingdom suffix, e.g. ".free." or ".jenn"
        // the game has player bodies only for the four base kingdoms; any other suffix (a player made kingdom or a
        // server pack's own guard model) gets the plain player body of that sex
        String k = kingdomOf(guard);
        if (!BASE_KINGDOMS.contains(k)) tail = "";
        else if (i < 0) tail = "." + k;                              // a guard model without male/female in it
        return "model.creature.humanoid.human.player." + sex + tail;
    }

    // ---------------------------------------------------------------- looks per guard group
    // A group is the kingdom part of the guard's model name (free, jenn, molr, hots ...), so a tower of another
    // kingdom placed by anyone gets that kingdom's look. Player made kingdoms have no guard models of their own in
    // Wurm Unlimited and use their base kingdom's guards; a server pack's own guard model name becomes its own group
    // (random skin and hair colours unless guardgear.properties sets skin.<group> / hair.<group>). Each group can fix the skin colour and limit the hair
    // colours, so a group looks alike while faces, hair styles, eyes and beards still vary per guard.
    // Skin colours 1-7 (light to dark, from the game's skin textures): 3 lightest, 2 and 1 light, 4 medium,
    // 5, 6 and 7 dark. HotS guards also get the game's own pale HotS skin set (the game picks it by kingdom).
    // Hair colours 0-7: 0 black, 1 blonde, 2 brown, 3 white, 4 orange, 5 brown 2, 6 blonde 2, 7 red.
    static final Set<String> BASE_KINGDOMS = new HashSet<>(java.util.Arrays.asList("free", "jenn", "molr", "hots"));
    static final Map<String, Integer> SKIN = new HashMap<>();
    static final Map<String, int[]> HAIR = new HashMap<>();
    static {
        SKIN.put("free", 1); HAIR.put("free", new int[]{0, 1, 2, 5, 6});
        SKIN.put("jenn", 4); HAIR.put("jenn", new int[]{0, 2, 4, 5, 7});
        SKIN.put("molr", 5); HAIR.put("molr", new int[]{0, 2, 5});
        SKIN.put("hots", 2); HAIR.put("hots", new int[]{0, 3});
    }

    /** settings from guardgear.properties: skin.<group>=1-7 (or "any"), hair.<group>=list of 0-7 (or "any") */
    static void configure(java.util.Properties p) {
        for (String k : p.stringPropertyNames()) {
            String v = p.getProperty(k).trim();
            try {
                if (setting(k, v)) continue;
                if (k.startsWith("skin.")) {
                    String g = k.substring(5).toLowerCase();
                    if (v.equalsIgnoreCase("any")) SKIN.remove(g); else SKIN.put(g, Math.max(0, Math.min(7, Integer.parseInt(v))));
                } else if (k.startsWith("hair.")) {
                    String g = k.substring(5).toLowerCase();
                    if (v.equalsIgnoreCase("any")) { HAIR.remove(g); continue; }
                    String[] parts = v.split("[,\\s]+");
                    int[] c = new int[parts.length];
                    for (int i = 0; i < parts.length; i++) c[i] = Math.max(0, Math.min(7, Integer.parseInt(parts[i])));
                    HAIR.put(g, c);
                }
            } catch (NumberFormatException e) { log("guardgear.properties : " + k + " = " + v + " is not a number"); }
        }
    }

    /** one of the window's settings; true if k is one of them (a wrong value is logged and the old one kept) */
    public static boolean setting(String k, String v) {
        switch (k) {
            case "enabled": enabled = Boolean.parseBoolean(v); return true;
            case "tabard": tabard = Boolean.parseBoolean(v); return true;
            case "label": label = Boolean.parseBoolean(v); return true;
            case "label.all": labelAll = Boolean.parseBoolean(v); return true;
            case "label.text": labelText = v; return true;
            case "label.colour": {
                float[] c = parseColour(v);
                if (c == null) log("guardgear.properties : label.colour = " + v + " is not a colour (#RRGGBB, RRGGBB or R,G,B)");
                else labelColour = c;
                return true;
            }
            case "label.range": labelRange = Math.max(1f, Float.parseFloat(v)); return true;
            case "label.height": labelHeight = Float.parseFloat(v); return true;
            case "label.size": labelSize = Math.max(0, Math.min(96, Integer.parseInt(v))); return true;
            default: return false;
        }
    }

    /** the kingdom part of a guard model name: ...guard.tower.male.free. -> free, ...guard.tower.male.jenn -> jenn */
    static String kingdomOf(String model) {
        String m = model.toLowerCase();
        if (m.endsWith(".")) m = m.substring(0, m.length() - 1);
        String last = m.substring(m.lastIndexOf('.') + 1);
        return last.equals("male") || last.equals("female") || last.equals("tower") ? "default" : last;
    }

    static long faceFor(long id, String group) {
        long f = faceFor(id);
        Integer skin = SKIN.get(group);
        if (skin == null && ((f >>> 27) & 7) == 0) skin = 1;   // the game has no skin texture 0
        if (skin != null) f = (f & ~(7L << 27)) | ((long) Math.max(1, skin) << 27);
        int[] hair = HAIR.get(group);
        if (hair != null && hair.length > 0) {
            int pick = hair[(int) (((f >>> 3) ^ (id >>> 7)) & 0x7fffffff) % hair.length];
            f = (f & ~(7L << 24)) | ((long) pick << 24);
        }
        return f;
    }

    /** 10 face parts of 3 bits each (values 0-7), the way the game packs a face, taken from the guard's id */
    static long faceFor(long id) {
        long z = id + 0x9E3779B97F4A7C15L;                       // splitmix64: spreads neighbouring ids apart
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        z = z ^ (z >>> 31);
        return z & 0x3FFFFFFFL;
    }

    static boolean consoleLine(String line) {
        if (line == null) return false;
        String[] a = line.trim().split("\\s+");
        if (!a[0].equalsIgnoreCase("guardgear")) return false;
        if (a.length > 1 && a[1].equalsIgnoreCase("gui")) {
            if (!GuardGearWindowHook.toggle()) say("guardgear : the window isn't ready yet (log in first)");
            return true;
        }
        if (a.length > 1 && (a[1].equalsIgnoreCase("on") || a[1].equalsIgnoreCase("off"))) {
            enabled = a[1].equalsIgnoreCase("on");
            say("guardgear : " + (enabled ? "on" : "off") + " (guards already dressed stay dressed until they reload)");
            return true;
        }
        synchronized (GuardGear.class) {
            say("guardgear : " + (enabled ? "on" : "off") + ", guards known : " + GUARDS.size() + ", dressed now : " + DRESSED.size()
                    + ", dressed this session : " + dressedTotal + "   (guardgear on|off, guardgear gui = settings window)");
        }
        return true;
    }

    private static void say(String s) {
        try { if (hud != null) hud.consoleOutput("[guardgear] " + s); } catch (Throwable e) { /* ignore */ }
        log(s);
    }

    public static synchronized void log(String s) {
        try {
            LOG.getParentFile().mkdirs();
            try (PrintWriter out = new PrintWriter(new OutputStreamWriter(new FileOutputStream(LOG, true), StandardCharsets.UTF_8))) {
                out.println(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()) + " " + s);
            }
        } catch (Throwable e) { /* nowhere to write */ }
    }
}
