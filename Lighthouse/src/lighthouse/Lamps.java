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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;

/** Finds the lamps with the right name, remembers them, and keeps the list of the ones to show. Game thread only. */
public final class Lamps {
    static final int MOST = 12;
    private static final Lamp[] NONE = {};
    private static final long LOOK_MS = 1000, SAVE_MS = 10000, GONE_MS = 10000;
    /** a remembered lamp this close must be there, or it is gone */
    private static final float SURELY_SEEN = 120f;
    private static final float LIGHT_HEIGHT = 1.8f, GLOW_FARTHEST = 150f;
    private static final int GLOWS = 4;

    /** nearest first, never changed after it is set : the drawing threads read it */
    static volatile Lamp[] shown = NONE;
    static volatile float playerX, playerY;
    private static volatile float night = 1;

    private static final Memory memory = new Memory(Paths.get("mods", "lighthouse", "lighthouses.txt"));
    private static final Map<Long, Glow> glows = new HashMap<>();
    private static final Map<Long, Long> missingSince = new HashMap<>();
    private static Field groundItems, itemData, flames;
    private static boolean failed;
    private static long nextLook, nextSave;
    private static String server = "";
    private static int near;
    private static List<String> lampsNear = new ArrayList<>();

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
        String name = world.getServerName();
        name = name == null ? "" : name.replaceAll("[\\t\\r\\n]", " ").trim();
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
        Set<Long> resting = new HashSet<>();                             // named, but out by day as street lamps are : still remembered
        List<String> seen = new ArrayList<>();
        List<Lamp> list = new ArrayList<>();
        for (GroundItemCellRenderable item : items(world)) {
            GroundItemData data = (GroundItemData) itemData.get(item);
            if (data == null || data.getModelName() == null) continue;
            String model = data.getModelName().toString();
            if (model == null || !model.contains("light.lamp.street")) continue;
            there.add(data.getId());
            boolean named = named(data);
            String sign = litSign(item, data.getName(), model);
            boolean lit = sign != null;
            seen.add(data.getName() + " (" + data.getDescription() + ") : " + (lit ? "lit (" + sign + ")" : "not lit") + ", "
                    + (named ? lit ? "a lighthouse" : "a lighthouse when it is lit" : "not named as a lighthouse"));
            if (!named) continue;
            if (lit) list.add(lamp(item, data));
            else if (night < 0.9f) resting.add(data.getId());
        }
        near = list.size();
        lampsNear = seen;
        if (Config.remember && !server.isEmpty()) {
            Set<Long> lit = new HashSet<>();
            for (Lamp l : list) {
                lit.add(l.id);
                if (l.layer >= 0) memory.put(l);
            }
            for (Lamp l : memory.on(server)) {
                if (lit.contains(l.id)) {
                    missingSince.remove(l.id);
                    continue;
                }
                if (resting.contains(l.id)) continue;
                if (there.contains(l.id)) {                               // out at night, or renamed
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
                if (d <= Config.rememberedMetres) list.add(l);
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

    @SuppressWarnings("unchecked")
    private static Iterable<GroundItemCellRenderable> items(World world) throws Exception {
        if (groundItems == null) {
            Field g = ServerConnectionListenerClass.class.getDeclaredField("groundItems");
            g.setAccessible(true);
            itemData = GroundItemCellRenderable.class.getDeclaredField("item");
            itemData.setAccessible(true);
            groundItems = g;
        }
        return ((Map<Long, GroundItemCellRenderable>) groundItems.get(world.getServerConnection().getServerConnectionListener())).values();
    }

    /** the name a player gave it comes as the description, on some servers as part of the name : lamp "Lighthouse" */
    private static boolean named(GroundItemData data) {
        return matches(data.getDescription(), Config.names)
                || data.getName() != null && data.getName().indexOf('"') >= 0
                && matches(data.getName().substring(data.getName().indexOf('"')), Config.names);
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

    static boolean matches(String text, String[] names) {
        if (text == null) return false;
        String t = text.replace('"', ' ').trim().toLowerCase(Locale.ROOT);
        for (String n : names) {
            // "Lighthouse" and "Lighthouse North" but not "Lighthousekeeper"
            if (t.startsWith(n) && (t.length() == n.length() || !Character.isLetter(t.charAt(n.length())))) return true;
        }
        return false;
    }

    private static Lamp lamp(GroundItemCellRenderable item, GroundItemData data) throws Exception {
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
        }
        float up = LIGHT_HEIGHT * Math.max(0.2f, data.getScale());
        if (light != null) {
            float flame = light.getLightPosition(1f).z - item.getHPos();
            if (flame > 0.3f && flame < 12f) up = Math.round(flame * 10f) / 10f;
        }
        float h = item.getHPos() + up + Config.raise;
        return new Lamp(server, data.getId(), item.getXPos(), item.getYPos(), h, item.getLayer(), r, g, b, true);
    }

    private static void glows(World world) {
        boolean instead = !Spot.works();
        Map<Long, Lamp> want = new HashMap<>();
        if (Config.glow || Config.spotlight && instead) {
            for (Lamp l : shown) {
                if (want.size() >= GLOWS || l.distanceTo(playerX, playerY) > GLOW_FARTHEST) break;
                if (l.live && strength(l) > 0.01f) want.put(l.id, l);
            }
        }
        for (Iterator<Map.Entry<Long, Glow>> it = glows.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Long, Glow> e = it.next();
            Lamp l = want.get(e.getKey());
            if (l == null || l.layer != e.getValue().lamp.layer) {
                e.getValue().alive = false;                               // the game drops lights that are not alive
                it.remove();
            }
        }
        for (Lamp l : want.values()) {
            Glow glow = glows.get(l.id);
            if (glow == null) glows.put(l.id, glow = new Glow(l));
            glow.lamp = l;
            glow.brightness = Config.glowBrightness * strength(l) * (instead ? 1.8f : 1f);
            glow.reach = Config.glowReach * (instead ? 1.7f : 1f);
            MasterLightManager lights = world.getLightManager(l.layer);
            if (!has(lights, glow)) lights.addLight(glow);                // also after the game cleared its lights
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

    /** lighthouse, lighthouse on, lighthouse off, lighthouse forget, lighthouse reload, lighthouse [setting] [value] */
    static void console(String input) {
        String[] p = input.split("\\s+", 3);
        String word = p.length > 1 ? p[1] : "";
        try {
            if (word.isEmpty()) {
                say("Lighthouse : " + (failed ? "stopped by an error, see client.log" : Config.enabled ? "on" : "off") + ", " + near
                        + " near you, " + memory.on(server).size() + " remembered on this server, spotlight : " + (Spot.works() ? "on" : "off"));
                say("Street lamps the game shows now : " + lampsNear.size());
                for (int i = 0; i < Math.min(10, lampsNear.size()); i++) say("  " + lampsNear.get(i));
                say("Commands : lighthouse on, off, forget, reload, or a setting and its value, such as : lighthouse turnSeconds 20");
                say("Settings : " + String.join(", ", Config.KEYS));
            } else if (word.equalsIgnoreCase("on") || word.equalsIgnoreCase("off")) {
                change("enabled", "" + word.equalsIgnoreCase("on"));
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
