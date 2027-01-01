/*
 * Lighthouse - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package lighthouse;

import com.wurmonline.client.comm.ServerConnectionListenerClass;
import com.wurmonline.client.game.World;
import com.wurmonline.client.renderer.Color;
import com.wurmonline.client.renderer.GroundItemData;
import com.wurmonline.client.renderer.cell.GroundItemCellRenderable;
import com.wurmonline.client.renderer.cell.CellRenderable;
import com.wurmonline.client.renderer.light.LightReference;
import com.wurmonline.client.renderer.light.LightSource;
import com.wurmonline.client.renderer.light.MasterLightManager;
import org.lwjgl.util.vector.Vector4f;

import java.lang.reflect.Field;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;

/** Finds the lamps with the right name, remembers them, and keeps the list of the ones to show. Game thread only. */
public final class Lamps {
    static final int MOST = 12;
    /** of all lighthouses together, in one picture */
    static final int MOST_BEAMS = 48;
    private static final Lamp[] NONE = {};
    private static final long LOOK_MS = 1000, SAVE_MS = 10000, GONE_MS = 10000;
    /** a remembered lamp this close must be there, or it is gone */
    private static final float SURELY_SEEN = 120f;
    private static final float LIGHT_HEIGHT = 1.8f, GLOW_FARTHEST = 150f;
    private static final int GLOWS = 4;
    /** the light of a beam on the ground : metres from the lamp, how far it reaches there and how bright it is */
    private static final float[] GROUND_OUT = {9f, 22f}, GROUND_REACH = {8f, 13f}, GROUND_BRIGHT = {1f, 0.8f};
    private static final int GROUND_LIGHTS = 48;
    private static final float GROUND_FARTHEST = 400f;

    /** nearest first, never changed after it is set : the drawing threads read it */
    static volatile Lamp[] shown = NONE;
    static volatile float playerX, playerY;
    private static volatile float night = 1;

    private static final Memory memory = new Memory(Paths.get("mods", "lighthouse", "lighthouses.txt"));
    private static final Map<String, Glow> glows = new HashMap<>();
    private static final Map<Long, Long> missingSince = new HashMap<>();
    private static Field groundItems, itemData, flames;
    private static boolean failed;
    private static long nextLook, nextSave;
    private static String server = "";
    private static int near;
    /** the lighthouses the game shows now, lit or not, with how it knows they are lit, and the other street lamps */
    private static Map<Lamp, String> namedNear = new LinkedHashMap<>();
    private static List<String> othersNear = new ArrayList<>();
    private static final int LISTED = 20;

    private Lamps() {
    }

    /** 0 to 1 : full at night, the daytime setting by day, always full in caves */
    static float strength(Lamp l) {
        return l.layer < 0 ? level(l) : level(l) * (Config.daytime + (1 - Config.daytime) * night);
    }

    /** the same without daylight, which SkloGraphics takes off itself : only off when the daytime setting is 0 */
    static float level(Lamp l) {
        return l.layer >= 0 && Config.daytime <= 0 ? night : 1;
    }

    static void tick() {
        if (failed) return;
        long now = System.currentTimeMillis();
        if (now < nextLook && nextLook - now <= LOOK_MS) return;
        nextLook = now + LOOK_MS;
        try {
            look(now);
        } catch (java.util.ConcurrentModificationException e) {
            // items were added at the same moment : the next look is a second away
        } catch (Throwable t) {
            failed = true;
            shown = NONE;
            stopGlows();
            LighthouseMod.logger.log(Level.WARNING, "Lighthouses are off until the next start", t);
        }
    }

    private static void look(long now) throws Exception {
        World world = org.gotti.wurmunlimited.modsupport.ModClient.getWorld();
        if (world == null || world.getServerConnection() == null || !Config.enabled) {
            shown = NONE;
            stopGlows();
            return;
        }
        String name = clean(world.getServerName());
        if (!name.equals(server)) {
            server = name;
            missingSince.clear();
            loadMemory();
        }
        float px = world.getPlayerPosX(), py = world.getPlayerPosY();
        playerX = px;
        playerY = py;
        night = Shape.night(world.getWurmTime());
        int layer = world.getPlayerLayer();

        Set<Long> there = new HashSet<>();                               // lamps the game knows about, lit or not
        long clock = world.getWurmTime();
        int hour = clock < 86400 ? 18 : (int) (clock % 86400 / 3600);     // no time from the server yet : 18 says nothing about a lamp
        Map<Lamp, String> lampsNow = new LinkedHashMap<>();
        List<String> others = new ArrayList<>();
        List<Lamp> list = new ArrayList<>();
        for (GroundItemCellRenderable item : items(world).values()) {
            GroundItemData data = (GroundItemData) itemData.get(item);
            if (data == null || data.getModelName() == null) continue;
            String model = data.getModelName().toString();
            if (!street(model)) continue;
            there.add(data.getId());
            Name named = name(data);
            String sign = litSign(item, data.getName(), model);
            boolean lit = sign != null;
            if (named == null) {
                others.add(data.getName() + " (" + data.getDescription() + ") : " + (lit ? "lit (" + sign + ")" : "not lit"));
                continue;
            }
            Lamp l = lamp(item, data, named).seen(memory.get(server, data.getId()), lit, hour);
            lampsNow.put(l, lit ? sign : "");
            if (lit) list.add(l);
        }
        near = lampsNow.size();
        namedNear = lampsNow;
        othersNear = others;
        if (Config.remember && !server.isEmpty()) {
            Set<Long> named = new HashSet<>();
            for (Lamp l : lampsNow.keySet()) {
                named.add(l.id);
                if (l.layer >= 0) memory.put(l);                          // lit or not : the name counts
            }
            for (Lamp l : memory.on(server)) {
                if (named.contains(l.id)) {
                    missingSince.remove(l.id);
                    continue;
                }
                if (there.contains(l.id)) {                               // renamed to something else
                    memory.forget(server, l.id);
                    continue;
                }
                double d = l.distanceTo(px, py);
                if (d < SURELY_SEEN && layer >= 0) {
                    Long since = missingSince.get(l.id);
                    if (since == null) missingSince.put(l.id, now);
                    else if (now - since > GONE_MS) {
                        missingSince.remove(l.id);
                        memory.forget(server, l.id);
                        continue;
                    }
                } else missingSince.remove(l.id);
                if (d <= Config.rememberedMetres && !l.out) list.add(l);
            }
            if (memory.changed() && now >= nextSave) {
                nextSave = now + SAVE_MS;
                try {
                    memory.save();
                } catch (java.io.IOException e) {
                    nextSave = now + 60000;
                    LighthouseMod.logger.log(Level.WARNING, "Could not save mods/lighthouse/lighthouses.txt", e);
                }
            }
        }
        for (Iterator<Lamp> it = list.iterator(); it.hasNext(); ) if (it.next().layer < 0 != layer < 0) it.remove();
        list.sort((a, b) -> Double.compare(a.distanceTo(px, py), b.distanceTo(px, py)));
        shown = list.subList(0, Math.min(MOST, list.size())).toArray(NONE);
        glows(world);
    }

    private static void loadMemory() {
        try {
            memory.load();
        } catch (java.io.IOException e) {
            LighthouseMod.logger.log(Level.WARNING, "Could not read mods/lighthouse/lighthouses.txt", e);
        }
    }

    private static Name name(GroundItemData data) {
        String text = Name.of(data.getDescription(), data.getName());
        return text == null ? null : Name.parse(text);
    }

    /** the street lamp with this number, or null when it is something else or too far away */
    public static GroundItemData street(long id) {
        try {
            World world = org.gotti.wurmunlimited.modsupport.ModClient.getWorld();
            if (world == null || world.getServerConnection() == null) return null;
            GroundItemCellRenderable item = items(world).get(id);
            GroundItemData data = item == null ? null : (GroundItemData) itemData.get(item);
            return data != null && data.getModelName() != null && street(data.getModelName().toString()) ? data : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean street(String model) {
        return model != null && model.contains("light.lamp.street");
    }

    /** the name of the server the game is on now, "" when not known */
    static String serverNow() {
        World world = org.gotti.wurmunlimited.modsupport.ModClient.getWorld();
        return world == null ? "" : clean(world.getServerName());
    }

    private static String clean(String name) {
        return name == null ? "" : name.replaceAll("[\\t\\r\\n]", " ").trim();
    }

    static void lookNow() {
        nextLook = 0;
    }

    @SuppressWarnings("unchecked")
    private static Map<Long, GroundItemCellRenderable> items(World world) throws Exception {
        if (groundItems == null) {
            Field g = ServerConnectionListenerClass.class.getDeclaredField("groundItems");
            g.setAccessible(true);
            itemData = GroundItemCellRenderable.class.getDeclaredField("item");
            itemData.setAccessible(true);
            groundItems = g;
        }
        return (Map<Long, GroundItemCellRenderable>) groundItems.get(world.getServerConnection().getServerConnectionListener());
    }

    /**
     * How the game shows that this lamp burns, or null when it is out. When a street lamp is lit or goes out, the server
     * sends its new name ("... (lit)") and adds or takes away its flame, so both follow at once. The model name the server
     * sends stays the same, and the item's own light is only used by other things.
     */
    static String litSign(GroundItemCellRenderable item, String name, String model) throws Exception {
        if (name != null && name.trim().toLowerCase(Locale.ROOT).endsWith("(lit)")) return "by its name";
        if (flame(item) != null) return "by its flame";
        if (item.getLight() != null) return "by its light";
        return model.endsWith(".lit") ? "by its model" : null;
    }

    /** the game's own flame of a burning lamp, with its place and the lamp's colour */
    private static LightSource flame(GroundItemCellRenderable item) throws Exception {
        if (flames == null) {
            Field f = CellRenderable.class.getDeclaredField("torchFlames");
            f.setAccessible(true);
            flames = f;
        }
        List<?> list = (List<?>) flames.get(item);
        return list == null || list.isEmpty() ? null : (LightSource) list.get(list.size() - 1);   // the last one is the light
    }

    private static Lamp lamp(GroundItemCellRenderable item, GroundItemData data, Name name) throws Exception {
        float r = 1f, g = 0.86f, b = 0.62f;
        float[] fixed = Config.colour;
        LightSource light = flame(item);
        if (light == null) light = item.getLight();
        if (fixed != null) {
            r = fixed[0];
            g = fixed[1];
            b = fixed[2];
        } else if (light != null) {
            Color c = light.getLightColor(1f);
            float most = Math.max(c.r, Math.max(c.g, c.b));
            if (most > 0.02f) {                                           // the colour only : a poor lamp is not a dim lighthouse
                r = c.r / most;
                g = c.g / most;
                b = c.b / most;
            }
        } else if (data.getColor() != null) {                             // off : the dye, when the server sent it
            Color c = data.getColor();
            float most = Math.max(c.r, Math.max(c.g, c.b));
            if (most > 0.02f) {
                r = c.r / most;
                g = c.g / most;
                b = c.b / most;
            }
        }
        float up = LIGHT_HEIGHT * Math.max(0.2f, data.getScale());
        if (light != null) {
            float flame = light.getLightPosition(1f).z - item.getHPos();
            if (flame > 0.3f && flame < 12f) up = Math.round(flame * 10f) / 10f;
        }
        float h = item.getHPos() + up + Config.raise;
        return new Lamp(server, data.getId(), item.getXPos(), item.getYPos(), h, item.getLayer(), r, g, b, name.beams, name.pulse, true,
                Name.of(data.getDescription(), data.getName()).replaceAll("[\\s\"]+", " ").trim(), item.getHPos());
    }

    /** the soft glow at each lamp, and the light of each beam on the ground where there is no spotlight */
    private static void glows(World world) {
        Map<String, Glow> want = new LinkedHashMap<>();
        Set<Long> spotlights = Spot.served();
        int soft = 0, onGround = 0;
        for (Lamp l : shown) {
            double d = l.distanceTo(playerX, playerY);
            if (strength(l) <= 0.01f) continue;
            if (Config.glow && l.live && soft < GLOWS && d <= GLOW_FARTHEST) {
                soft++;
                Glow glow = glow(want, l, -1, 0);
                glow.brightness = Config.glowBrightness * strength(l);
                glow.reach = Config.glowReach;
            }
            if (!Config.spotlight || spotlights.contains(l.id) || d > GROUND_FARTHEST) continue;
            int beams = l.beams();
            if (onGround + beams * GROUND_OUT.length > GROUND_LIGHTS) continue;
            onGround += beams * GROUND_OUT.length;
            for (int i = 0; i < beams; i++) {
                for (int k = 0; k < GROUND_OUT.length; k++) {
                    Glow glow = glow(want, l, i, GROUND_OUT[k]);
                    glow.brightness = Config.spotBrightness * strength(l) * GROUND_BRIGHT[k];
                    glow.reach = GROUND_REACH[k];
                    glow.ground = groundHeight(world, l, glow);
                }
            }
        }
        for (Iterator<Map.Entry<String, Glow>> it = glows.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, Glow> e = it.next();
            if (want.containsKey(e.getKey())) continue;
            e.getValue().alive = false;                                   // the game drops lights that are not alive
            it.remove();
        }
        glows.putAll(want);
        for (Glow glow : want.values()) {
            MasterLightManager lights = world.getLightManager(glow.lamp.layer);
            if (!has(lights, glow)) lights.addLight(glow);                // also after the game cleared its lights
        }
    }

    private static Glow glow(Map<String, Glow> want, Lamp l, int beam, float out) {
        String key = l.id + " " + l.layer + " " + beam + " " + out;
        Glow glow = glows.get(key);
        if (glow == null) glow = new Glow(l, beam, out);
        glow.lamp = l;
        want.put(key, glow);
        return glow;
    }

    /** as high as the lamp's light, but never in a hill, and low enough to reach the ground below a high lamp */
    private static float groundHeight(World world, Lamp l, Glow glow) {
        if (l.layer < 0) return l.h;
        try {
            Vector4f at = new Vector4f();
            glow.place(l, System.currentTimeMillis() + LOOK_MS / 2, at);
            float ground = world.getNearTerrainBuffer().getHeight((int) at.x >> 2, (int) at.y >> 2);
            if (Float.isNaN(ground)) return l.h;
            return Math.max(ground + 1.5f, Math.min(l.h, ground + glow.reach * 0.5f));
        } catch (RuntimeException e) {                                    // outside the part of the land the game has now
            return l.h;
        }
    }

    private static boolean has(MasterLightManager lights, Glow glow) {
        LightReference[] all = lights.getLightSources();
        for (int i = 0; i < lights.getNumLightSources() && i < all.length; i++)
            if (all[i] != null && all[i].source == glow) return true;
        return false;
    }

    private static void stopGlows() {
        for (Glow g : glows.values()) g.alive = false;
        glows.clear();
    }

    private static void say(String text) {
        com.wurmonline.client.renderer.gui.HeadsUpDisplay hud = org.gotti.wurmunlimited.modsupport.ModClient.getWorld() == null ? null
                : org.gotti.wurmunlimited.modsupport.ModClient.getWorld().getHud();
        if (hud != null) hud.consoleOutput(text);
    }

    /** what is on, and where every lighthouse is : the ones near you and the remembered ones, nearest first */
    static List<String> report() {
        List<String> out = new ArrayList<>();
        List<Lamp> remembered = memory.on(server);
        out.add("Lighthouse : " + (failed ? "stopped by an error, see client.log" : Config.enabled ? "on" : "off") + ", " + near
                + " near you, " + remembered.size() + " remembered on this server, " + shown.length + " shown now, spotlight : "
                + (Spot.works() ? "on" : "off"));
        if (Config.remember) {
            out.add("Be close to a lighthouse once, lit or not, and it is remembered. After that you see it from up to "
                    + Math.round(Config.rememberedMetres) + " metres away.");
        } else out.add("Remembering is off (rememberLighthouses) : you only see lighthouses near you.");
        Set<Long> kept = new HashSet<>(), live = new HashSet<>();
        for (Lamp l : remembered) kept.add(l.id);
        Map<Lamp, String> all = new LinkedHashMap<>();
        for (Map.Entry<Lamp, String> e : namedNear.entrySet()) {
            Lamp l = e.getKey();
            live.add(l.id);
            int beams = l.beams();
            all.put(l, "near you, " + (e.getValue().isEmpty() ? "not lit" : "lit (" + e.getValue() + ")") + ", "
                    + (kept.contains(l.id) ? "remembered" : l.layer < 0 ? "not remembered (in a cave)" : "not remembered")
                    + (l.litByDay ? ", lit by day" : "") + ", " + beams + (beams == 1 ? " beam" : " beams") + (l.pulse ? " and pulse" : ""));
        }
        for (Lamp l : remembered) {
            int beams = l.beams();
            if (!live.contains(l.id)) all.put(l, "remembered" + (l.out ? " (off when last seen at night, so no beam until you see it lit)" : "")
                    + (l.litByDay ? ", lit by day" : "") + ", " + beams + (beams == 1 ? " beam" : " beams") + (l.pulse ? " and pulse" : ""));
        }
        List<Lamp> order = new ArrayList<>(all.keySet());
        order.sort((a, b) -> Double.compare(a.distanceTo(playerX, playerY), b.distanceTo(playerX, playerY)));
        String map = MapLink.of(server, System.currentTimeMillis());
        for (Lamp l : order.subList(0, Math.min(LISTED, order.size()))) {
            out.add("  " + l.title() + " : " + l.place() + ", " + Math.round(l.distanceTo(playerX, playerY)) + " metres away, " + all.get(l));
            if (map != null) out.add("    " + l.mapLink(map));
        }
        if (order.size() > LISTED) out.add("  and " + (order.size() - LISTED) + " more, farther away");
        if (map == null && !order.isEmpty()) out.add("No map link known for this server yet. On Sklotopolis, type /gps once.");
        if (!othersNear.isEmpty()) out.add("Other street lamps near you, not named as a lighthouse : " + othersNear.size());
        for (int i = 0; i < Math.min(5, othersNear.size()); i++) out.add("  " + othersNear.get(i));
        return out;
    }

    /** lighthouse, lighthouse on, lighthouse off, lighthouse forget, lighthouse reload, lighthouse [setting] [value] */
    static void console(String input) {
        String[] p = input.split("\\s+", 3);
        String word = p.length > 1 ? p[1] : "";
        try {
            if (word.isEmpty()) {
                for (String s : report()) say(s);
                say("Commands : lighthouse gui (all settings in a window), on, off, forget, reload, or a setting and its value, such as : lighthouse turnSeconds 20");
                say("Settings : " + String.join(", ", Config.KEYS));
            } else if (word.equalsIgnoreCase("on") || word.equalsIgnoreCase("off")) {
                change("enabled", "" + word.equalsIgnoreCase("on"));
            } else if (word.equalsIgnoreCase("gui") || word.equalsIgnoreCase("settings")) {
                if (!com.wurmonline.client.renderer.gui.LighthouseSettingsWindow.toggle()) say("Lighthouse : log in first");
            } else if (word.equalsIgnoreCase("forget")) {
                int n = memory.forgetServer(server);
                if (memory.changed()) memory.save();
                nextLook = 0;
                say("Lighthouse : " + n + " forgotten on this server");
            } else if (word.equalsIgnoreCase("reload")) {
                Config.reload();
                nextLook = 0;
                say("Lighthouse : settings read again from mods/lighthouse.properties");
            } else {
                for (String k : Config.KEYS) {
                    if (!k.equalsIgnoreCase(word)) continue;
                    if (p.length < 3) say(k + " : " + Config.get(k));
                    else change(k, p[2].trim());
                    return;
                }
                say(word + " : no such setting (type lighthouse for the list)");
            }
        } catch (java.io.IOException e) {
            say("Lighthouse : could not write the file (" + e.getMessage() + ")");
        }
    }

    private static void change(String key, String value) throws java.io.IOException {
        if (!Config.valid(key, value)) {
            say(key + " : \"" + value + "\" cannot be used (now " + Config.get(key) + ")");
            return;
        }
        Config.set(key, value);
        nextLook = 0;
        say(key + " : " + value + " (saved in mods/lighthouse.properties)");
    }
}
