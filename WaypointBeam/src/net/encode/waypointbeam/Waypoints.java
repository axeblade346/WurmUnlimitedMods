/*
 * Waypoint Beam - a client mod for Wurm Unlimited.
 *
 * Original mod maker: Meredit (Locath on Discord), who plays Delulu on Sklotopolis Infinity 6.
 * Meredit wrote the original Waypoint Beam 1.0 (the waypoint console command and the beam on a tile).
 * Version 2.0 to 2.4 changes by Axeblade (axeblade346 on the Sklotopolis forums): the options window,
 * the Altar of Three / Bone Altar / custom colour beams, the direction arrow, navigation and saved places.
 */
package net.encode.waypointbeam;

import com.wurmonline.client.game.World;
import com.wurmonline.client.renderer.Color;
import com.wurmonline.client.renderer.backend.Queue;
import com.wurmonline.client.renderer.effects.Effect;
import com.wurmonline.client.renderer.effects.LightBeamEffect;
import com.wurmonline.client.renderer.effects.RiftSpawnEffect;
import com.wurmonline.client.renderer.effects.XmasLightsEffect;
import com.wurmonline.client.renderer.gui.HeadsUpDisplay;
import com.wurmonline.client.renderer.gui.WaypointBeamWindow;
import com.wurmonline.client.renderer.light.LightSource;
import org.gotti.wurmunlimited.modloader.classhooks.HookManager;
import org.gotti.wurmunlimited.modloader.interfaces.Configurable;
import org.gotti.wurmunlimited.modloader.interfaces.Initable;
import org.gotti.wurmunlimited.modloader.interfaces.PreInitable;
import javassist.ClassPool;
import javassist.CtClass;
import javassist.CtField;
import javassist.CtMethod;
import javassist.expr.ExprEditor;
import javassist.expr.FieldAccess;
import org.gotti.wurmunlimited.modloader.interfaces.WurmClientMod;
import org.gotti.wurmunlimited.modsupport.ModClient;
import org.gotti.wurmunlimited.modsupport.console.ModConsole;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Waypoint Beam: a pillar of light on a tile of your choice, seen from far away.
 * Original mod by Meredit (Locath on Discord, Delulu on Sklotopolis Infinity 6). 2.0 by Axeblade: the Altar of Three and
 * Bone Altar beams, a beam in any colour, an options window (Options menu, or the console: waypoint gui)
 * and the green construction arrow pointing at a new waypoint for a few seconds.
 */
/**
 * Everything the mod does once the game is running. Kept apart from Waypoints (the class the mod
 * loader makes at start-up) because it uses the game's classes: loading them before every mod's preInit
 * has run freezes them, and the beam changes here (and in other mods, such as bdew's FixVBO) then fail.
 */
public class Waypoints {

    static final Logger logger = WaypointBeamMod.logger;
    private static final float TILE_SIZE = 4.0f;
    static final float GROUND = -1000000.0f;
    public static final String[] BEAMS = {"altar", "bone", "colour", "rift", "xmas"};
    public static final String[] BEAM_NAMES = {"Altar of Three", "Bone Altar", "Custom colour", "Rift", "Christmas lights"};

    private static Waypoints instance;

    private boolean enabled = true;
    private boolean showByDefault = true;
    private String beam = "altar";
    private String colour = "#00FFAA";
    private float tileX = 0.0f;
    private float tileY = 0.0f;
    private float height = GROUND;
    private boolean directionArrow = true;
    private float arrowSeconds = 10f;
    private boolean placed;   // a waypoint was set (from the file or by the player)
    private String name = "";
    private volatile boolean followPin;   // the goal is SkloGraphics' map waypoint and follows it
    private boolean pinSet;               // that pin is set right now

    // navigation
    private boolean navigate = false;
    private boolean useHighways = true;
    private boolean avoidDeeds = true;
    private boolean avoidFences = true;
    private boolean avoidWater = true;
    private String travelBy = "auto";            // auto, land, boat or crocodile
    private volatile Travel travel = new Travel(Travel.LAND, 0f, "");
    private volatile boolean wantDeeds;          // the window shows the deed list
    private final Map<String, String> waterUrls = new java.util.HashMap<>();
    private volatile String fenceNote = "";
    private volatile String bridgeNote = "";
    private volatile Nav.Route landRoute;   // the last way planned on the land (followed through highway tunnels)
    private int replanTiles = 20;
    private int arrowsAhead = 45;
    private int arrowSpacing = 3;
    private final Map<String, String> highwayUrls = new java.util.HashMap<>();
    private static volatile Nav.Route route;
    private static volatile int routeFrom;
    private static volatile boolean navShown;
    private volatile boolean planning;
    private volatile String navNote = "";
    private float movedSincePlan;
    private float lastPx = Float.NaN, lastPy;
    private boolean plannedWithHighways;
    private String lastServer = "";
    private long lastPlanAt;

    private Effect activeEffect;
    private static volatile DirectionArrow arrow;
    private WaypointBeamWindow window;
    private int groundTicks;
    private static final int PENDING_BEAM = 1, PENDING_BEAM_AND_ARROW = 2;
    private volatile int pending;
    private int pendingTicks;
    private boolean tickWarned;

    public static Waypoints get() { return instance; }

    // ============================================================================ start-up
    public void configure(Properties properties) {
        instance = this;
        enabled = Boolean.parseBoolean(properties.getProperty("enabled", "true").trim());
        showByDefault = Boolean.parseBoolean(properties.getProperty("showByDefault", "true").trim());
        beam = beamKey(properties.getProperty("beam", "altar"));
        String c = properties.getProperty("colour", properties.getProperty("color", colour)).trim();
        if (parseColour(c) != null) colour = c;
        tileX = parseFloat(properties, "x", 0.0f);
        tileY = parseFloat(properties, "y", 0.0f);
        height = parseFloat(properties, "h", GROUND);
        directionArrow = Boolean.parseBoolean(properties.getProperty("directionArrow", "true").trim());
        arrowSeconds = Math.max(1f, Math.min(120f, parseFloat(properties, "arrowSeconds", 10f)));
        placed = properties.getProperty("x") != null && (tileX != 0f || tileY != 0f);
        name = properties.getProperty("name", "").trim();
        navigate = Boolean.parseBoolean(properties.getProperty("navigate", "false").trim());
        useHighways = Boolean.parseBoolean(properties.getProperty("useHighways", "true").trim());
        avoidDeeds = Boolean.parseBoolean(properties.getProperty("avoidDeeds", "true").trim());
        Nav.maxSlope = Math.max(1f, Math.min(200f, parseFloat(properties, "maxSlope", 20f)));
        Nav.highwayCost = Math.max(10f, Math.min(100f, parseFloat(properties, "highwayCost", 75f))) / 100f;
        labelTiles = (int) Math.max(0f, Math.min(500f, parseFloat(properties, "labelTiles", 100f)));
        replanTiles = (int) Math.max(5f, Math.min(200f, parseFloat(properties, "replanTiles", 20f)));
        arrowsAhead = (int) Math.max(6f, Math.min(200f, parseFloat(properties, "arrowsAhead", 45f)));
        DirectionArrow.routeHeight = Math.max(0f, Math.min(5f, parseFloat(properties, "arrowHeight", 0.5f)));
        arrowSpacing = (int) Math.max(1f, Math.min(20f, parseFloat(properties, "arrowSpacing", 3f)));
        Nav.deedCost = avoidDeeds ? 3f : 1f;
        avoidFences = Boolean.parseBoolean(properties.getProperty("avoidFences", "true").trim());
        avoidWater = Boolean.parseBoolean(properties.getProperty("avoidWater", "true").trim());
        Nav.avoidFences = avoidFences;
        String tb = properties.getProperty("travelBy", "auto").trim().toLowerCase(Locale.ROOT);
        travelBy = java.util.Arrays.asList(Travel.KEYS).contains(tb) ? tb : "auto";
        Nav.waterCost = avoidWater ? 10f : 1f;
        Nav.avoidThorns = Boolean.parseBoolean(properties.getProperty("avoidThorns", "true").trim());
        bridgeWarnings = Boolean.parseBoolean(properties.getProperty("bridgeWarnings", "true").trim());
        Nav.farSlopes = Boolean.parseBoolean(properties.getProperty("farSlopes", "true").trim());
        String stop = properties.getProperty("deedStop", "token").trim().toLowerCase(Locale.ROOT);
        deedStop = stop.equals("side") || stop.equals("highway") ? stop : "token";
        WebStore.hours = Math.max(1f, Math.min(168f, parseFloat(properties, "webRecheckHours", 6f)));
        folderUrls.clear();
        folderUrls.putAll(perServer(properties, "webMap."));
        waterUrls.clear();
        waterUrls.putAll(perServer(properties, "waterMap."));       // the name before mapImage
        waterUrls.putAll(perServer(properties, "mapImage."));
        highwayUrls.clear();
        highwayUrls.putAll(perServer(properties, "highways."));
        deedUrls.clear();
        deedUrls.putAll(perServer(properties, "deeds."));
        mapTypes.clear();
        mapTypes.putAll(perServer(properties, "mapType."));
        changedServers.clear();
        tellWebMap();
    }

    // ---------------------------------------------------------------- each server's web map
    private final Map<String, String> folderUrls = new java.util.HashMap<>(), deedUrls = new java.util.HashMap<>(), mapTypes = new java.util.HashMap<>();
    private final java.util.Set<String> changedServers = new java.util.LinkedHashSet<>();     // servers whose map settings were changed: written by Save

    /** the settings <start><Server_name>=value that are not empty, by server name */
    private static Map<String, String> perServer(Properties p, String start) {
        Map<String, String> m = new java.util.HashMap<>();
        for (String k : p.stringPropertyNames())
            if (k.startsWith(start) && !p.getProperty(k).trim().isEmpty()) m.put(k.substring(start.length()).replace('_', ' '), p.getProperty(k).trim());
        return m;
    }

    private void tellWebMap() {
        WebMap.setOwnFolders(folderUrls);
        WebMap.setOwnDeeds(new java.util.HashMap<>(deedUrls));
        Map<String, String> t = new java.util.HashMap<>();
        for (Map.Entry<String, String> e : mapTypes.entrySet()) t.put(e.getKey(), e.getValue().toLowerCase(Locale.ROOT));
        WebMap.setMapTypes(t);
    }

    private Map<String, String> serverSetting(String key) {
        switch (key) {
            case "webMap": return folderUrls;
            case "deeds": return deedUrls;
            case "mapImage": return waterUrls;
            case "highways": return highwayUrls;
            case "mapType": return mapTypes;
            default: return null;
        }
    }

    public String serverName() { return WebMap.server(); }

    static final String[] SERVER_KEYS = {"webMap", "deeds", "mapImage", "mapType", "highways"};

    /** a web map setting of the server you are on (webMap, deeds, mapImage, mapType or highways) */
    private String setForServer(String key, String v) {
        String server = WebMap.server();
        if (server.isEmpty()) return key + " : not in a server yet";
        v = v.replace('\\', '/');                                   // a properties file eats single backslashes
        if (key.equals("mapType")) {
            v = v.toLowerCase(Locale.ROOT);
            if (v.equals("auto")) v = "";
            if (!v.isEmpty() && !v.equals("full") && !v.equals("tiles")) return "mapType : not known (auto, full or tiles)";
        } else if (!v.isEmpty() && v.matches(".*\\s.*") && !v.matches("[A-Za-z]:/.*|file:.*")) return key + " : no spaces in a web address";
        Map<String, String> m = serverSetting(key);
        if (v.equals(m.getOrDefault(server, ""))) return null;
        if (v.isEmpty()) m.remove(server); else m.put(server, v);
        changedServers.add(server);
        tellWebMap();
        reloadHighways();
        return null;
    }

    private static float parseFloat(Properties properties, String key, float defaultValue) {
        try {
            return Float.parseFloat(properties.getProperty(key, Float.toString(defaultValue)).trim());
        } catch (NumberFormatException ignored) {
            return defaultValue;
        }
    }

    /** beam names; 1.0's "light" was the Bone Altar's dark beam and "altar" the Altar of Three's white one */
    static String beamKey(String s) {
        String b = s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
        switch (b) {
            case "light": case "bone": case "dark": return "bone";
            case "colour": case "color": case "custom": return "colour";
            case "rift": return "rift";
            case "xmas": case "christmas": return "xmas";
            default: return "altar";
        }
    }

    private static com.wurmonline.client.resources.ResourceUrl redArrow;

    /** Resources.getResource("model.waypointbeam.arrow.red"): Arrow.wom from the same pack, with the red glow texture */
    public static com.wurmonline.client.resources.ResourceUrl redArrowUrl(com.wurmonline.client.resources.Resources res) {
        if (redArrow != null) return redArrow;
        try {
            com.wurmonline.client.resources.ResourceUrl base = res.getResource("model.road.link.arrow");
            if (base == null) return null;
            java.lang.reflect.Field pf = base.getClass().getDeclaredField("pack");
            pf.setAccessible(true);
            Object pack = pf.get(base);
            Class<?> packClass = Class.forName("com.wurmonline.client.resources.Pack", false, base.getClass().getClassLoader());
            java.lang.reflect.Constructor<?> c = base.getClass().getDeclaredConstructor(packClass, String.class);
            c.setAccessible(true);
            String path = base.getFilePath();
            redArrow = (com.wurmonline.client.resources.ResourceUrl) c.newInstance(pack,
                    path + "?arrowMat.texture=glowred.dds&arrowMat.emissive=1.0,1.0,1.0,1.0");
            return redArrow;
        } catch (Throwable t) {
            logger.log(Level.WARNING, "Could not make the red arrow", t);
            return null;
        }
    }

    /** called by the game after it draws its effects: the green arrow, and the red arrows of the route */
    static volatile int labelTiles = 100;   // names over beams this near (tiles; 0 = none)

    /** the game's pop-up message layer (Renderer.renderOnscreenMessageViewer): names over the beams near you */
    public static void renderLabels(Queue queue, com.wurmonline.client.renderer.gui.text.TextFont big,
                                    com.wurmonline.client.renderer.gui.text.TextFont small, int width, int height) {
        Waypoints m = instance;
        if (m == null) return;
        try { drawWarning(queue, big, width, height); } catch (Throwable t) { warning = null; }
        if (labelTiles <= 0) return;
        try {
            World world = ModClient.getWorld();
            if (world == null || world.getPlayer() == null || world.getPlayerLayer() < 0) return;
            float pxT = world.getPlayerPosX() / TILE_SIZE, pyT = world.getPlayerPosY() / TILE_SIZE;
            if (m.enabled && m.placed) m.label(queue, big, small, width, height, world, pxT, pyT, m.tileX, m.tileY, m.height, m.name, m.beam, m.colour);
            String server = WebMap.server();
            java.util.List<Places.Place> all;
            synchronized (Places.class) { all = new ArrayList<>(Places.all); }
            for (Places.Place p : all) {
                if (!(p.favourite && p.beamOn) || p.effect == null) continue;
                if (!p.server.isEmpty() && !server.isEmpty() && !p.server.equalsIgnoreCase(server)) continue;
                if (m.enabled && m.placed && p.x == m.tileX && p.y == m.tileY) continue;   // the waypoint already has its name
                m.label(queue, big, small, width, height, world, pxT, pyT, p.x, p.y, p.h, p.name, p.beam, p.colour);
            }
        } catch (Throwable t) {
            labelTiles = 0;
            logger.log(Level.WARNING, "Beam names (switched off)", t);
        }
    }

    private void label(Queue queue, com.wurmonline.client.renderer.gui.text.TextFont big, com.wurmonline.client.renderer.gui.text.TextFont small,
                       int width, int height, World world, float pxT, float pyT,
                       float tx, float ty, float h, String nm, String bm, String col) {
        float d = (float) Math.hypot(tx + 0.5f - pxT, ty + 0.5f - pyT);
        if (d > labelTiles || d < 1.5f) return;
        float gh = h < -999999f ? groundHeight(world, tx, ty) : h;
        if (gh < -299f) return;
        float[] s = Labels.toScreen((tx + 0.5f) * TILE_SIZE, (ty + 0.5f) * TILE_SIZE, gh + 3f + d * 0.05f, width, height);
        if (s == null) return;
        String title = nm == null || nm.isEmpty() ? "Tile " + (int) tx + ", " + (int) ty : nm;
        Labels.draw(queue, big, small, s[0], s[1], title, Math.round(d) + " tiles", colourOf(bm, col));
    }

    public static void renderExtras(Queue queue) {
        DirectionArrow a = arrow;
        if (a != null) {
            if (a.expired()) arrow = null;
            else try { a.render(queue); } catch (Throwable t) { arrow = null; logger.log(Level.WARNING, "Direction arrow", t); }
        }
        Nav.Route r = route;
        Waypoints m = instance;
        if (r != null && navShown && m != null) {
            World world = ModClient.getWorld();
            if (world == null) return;
            boolean inCave = world.getPlayerLayer() < 0;
            if (inCave != r.cave) return;   // a surface route underground or the other way round: the next plan fixes it
            try { DirectionArrow.renderRoute(queue, world, r.x, r.y, r.floor, r.layer, routeFrom, m.arrowsAhead, m.arrowSpacing, 2.5f); }
            catch (Throwable t) { navShown = false; logger.log(Level.WARNING, "Route arrows", t); }
        }
    }

    /** the first time the running game needs the mod (window, console, tick): settings read, places loaded */
    static Waypoints ensure(Properties p) {
        if (instance == null) {
            Waypoints w = new Waypoints();
            w.configure(p);
            Places.load();
        }
        return instance;
    }

    /** console input (WaypointBeamMod's listener): true when it was a waypoint command */
    public static boolean consoleInput(Properties p, String input) {
        if (input == null) return false;
        String t = input.trim().toLowerCase(Locale.ROOT);
        if (!t.startsWith("waypoint") && !t.equals("wp") && !t.startsWith("wp ")) return false;
        return ensure(p).handleConsoleInput(input);
    }

    /** after the game's HeadsUpDisplay.init: the window, and the saved beam */
    public static void hudInit(Properties p, Object hud) {
        Waypoints w = ensure(p);
        try {
            w.window = WaypointBeamWindow.attach((HeadsUpDisplay) hud);
        } catch (Throwable t) {
            logger.log(Level.WARNING, "Could not add the Waypoint beam window", t);
        }
        if (w.enabled && w.showByDefault && w.placed) w.pending = PENDING_BEAM;
        w.placeBeamsDirty = true;
    }

    /** every game tick: draw a beam that waited for the world, keep a ground beam on the ground, navigation */
    public static void hudTick() {
        Waypoints w = instance;
        if (w == null) return;
        try { w.tick(); } catch (Throwable t) { if (!w.tickWarned) { w.tickWarned = true; logger.log(Level.WARNING, "Waypoint beam tick", t); } }
    }

    // ============================================================================ console
    private boolean handleConsoleInput(String input) {
        if (input == null) return false;
        String[] parts = input.trim().split("\\s+");
        if (parts.length == 0 || (!parts[0].equalsIgnoreCase("waypoint") && !parts[0].equalsIgnoreCase("wp"))) return false;

        if (parts.length == 1) { writeToConsole(status()); return true; }
        String command = parts[1].toLowerCase(Locale.ROOT);
        switch (command) {
            case "gui": case "window": case "options":
                if (window != null) window.toggle();
                else writeToConsole("Waypoint window : not ready (log in first)");
                return true;
            case "clear": case "off":
                enabled = false;
                removeWaypoint();
                writeToConsole("enabled : off (not saved yet)");
                return true;
            case "on": case "show":
                if (!placed) { writeToConsole("enabled : no waypoint yet (waypoint set <x> <y> or waypoint here)"); return true; }
                enabled = true;
                applyWaypoint(false);
                writeToConsole("enabled : on (not saved yet)");
                return true;
            case "beam":
                if (parts.length >= 3) writeToConsole(answer("beam", parts[2]));
                else writeToConsole("beam : " + beam + " (altar, bone, colour, rift or xmas)");
                return true;
            case "colour": case "color":
                if (parts.length >= 3) {
                    String c = input.trim().substring(input.trim().toLowerCase(Locale.ROOT).indexOf(command) + command.length()).trim();
                    String err = set("colour", c);
                    if (err == null) { beam = "colour"; applyWaypoint(false); }
                    writeToConsole(err == null ? "colour : " + colour + " (not saved yet; beam : colour)" : err);
                } else writeToConsole("colour : " + colour + " (#HEX_Colour, HEX_Colour or R,G,B)");
                return true;
            case "nav": case "navigate": case "route":
                if (parts.length >= 3) {
                    boolean on = parts[2].equalsIgnoreCase("on") || parts[2].equalsIgnoreCase("true");
                    set("navigate", String.valueOf(on));
                    writeToConsole("navigate : " + (on ? "on" : "off") + " (not saved yet)");
                } else writeToConsole(navStatus() + " | " + highwayStatus());
                return true;
            case "deed": {
                String find = input.trim().replaceFirst("(?i)^\\S+\\s+deed\\s*", "");
                List<Places.Place> l = deeds(find);
                if (find.isEmpty()) { writeToConsole("deed : type part of a deed's name (waypoint deed <name>)"); return true; }
                if (l.isEmpty()) { writeToConsole("deed : none with \"" + find + "\" in its name (" + deedStatus() + ")"); return true; }
                Places.Place to = l.get(0);
                for (Places.Place d : l) if (d.name.equalsIgnoreCase(find)) { to = d; break; }
                String e = goTo(to);
                writeToConsole(e == null ? status() + " (not saved yet)" + (l.size() > 1 ? "; " + (l.size() - 1) + " more deeds match" : "") : e);
                return true;
            }
            case "map": {
                // waypoint map (what is used here) | waypoint map <webMap|deeds|mapImage|mapType|highways> [address]
                String[] w = input.trim().split("\\s+", 4);
                String at = WebMap.server();
                String key = null;
                if (w.length > 2) for (String k : SERVER_KEYS) if (k.equalsIgnoreCase(w[2])) key = k;
                if (w.length > 2 && key == null) { writeToConsole("map : not known (webMap, deeds, mapImage, mapType or highways)"); return true; }
                if (key != null) {
                    String e = set(key, w.length > 3 ? w[3] : "");
                    writeToConsole(e != null ? e : key + " for " + at + " : " + (get(key).isEmpty() ? "empty (found by itself)" : get(key)) + " (not saved yet)");
                    return true;
                }
                StringBuilder b = new StringBuilder("map for " + at);
                for (String k : SERVER_KEYS) b.append(" | ").append(k).append(" : ").append(get(k).isEmpty() ? "by itself" : get(k));
                writeToConsole(b + " | " + highwayStatus());
                return true;
            }
            case "pin": case "sklo": case "mapwaypoint": {
                String e = goToPin();
                writeToConsole(e == null ? status() + " | navigate : on" : e);
                return true;
            }
            case "arrow":
                if (placed) showArrow(); else writeToConsole("directionArrow : no waypoint yet");
                return true;
            case "save":
                writeToConsole(save());
                return true;
            case "set": case "go":
                if (parts.length >= 4) {
                    String err = place(parts[2], parts[3], parts.length >= 5 ? parts[4] : "");
                    writeToConsole(err == null ? status() + " (not saved yet)" : err);
                    return true;
                }
                break;
            case "here":
                String err = placeHere();
                writeToConsole(err == null ? status() + " (not saved yet)" : err);
                return true;
            default:
                break;
        }
        writeToConsole("Commands : waypoint set <x> <y> [h] | waypoint here | waypoint beam <altar|bone|colour|rift|xmas> | "
                + "waypoint colour <#HEX_Colour|R,G,B> | waypoint nav <on|off> | waypoint deed <name> | waypoint pin (SkloGraphics map waypoint) | waypoint arrow | waypoint gui | waypoint save | waypoint clear | waypoint on");
        return true;
    }

    private String answer(String key, String value) {
        String err = set(key, value);
        if (err != null) return err;
        applyWaypoint(false);
        return key + " : " + get(key) + " (not saved yet)";
    }

    // ============================================================================ settings for the window
    /** the value of a setting as text, as it is written in WaypointBeam.properties */
    public String get(String key) {
        switch (key) {
            case "enabled": return String.valueOf(enabled);
            case "showByDefault": return String.valueOf(showByDefault);
            case "beam": return beam;
            case "colour": return colour;
            case "x": return number(tileX);
            case "y": return number(tileY);
            case "h": return height < -999999f ? "" : number(height);
            case "directionArrow": return String.valueOf(directionArrow);
            case "arrowSeconds": return number(arrowSeconds);
            case "name": return name;
            case "navigate": return String.valueOf(navigate);
            case "useHighways": return String.valueOf(useHighways);
            case "avoidDeeds": return String.valueOf(avoidDeeds);
            case "avoidFences": return String.valueOf(avoidFences);
            case "avoidWater": return String.valueOf(avoidWater);
            case "travelBy": return travelBy;
            case "avoidThorns": return String.valueOf(Nav.avoidThorns);
            case "bridgeWarnings": return String.valueOf(bridgeWarnings);
            case "maxSlope": return number(Nav.maxSlope);
            case "highwayCost": return String.valueOf(Math.round(Nav.highwayCost * 100f));
            case "labelTiles": return String.valueOf(labelTiles);
            case "replanTiles": return String.valueOf(replanTiles);
            case "arrowsAhead": return String.valueOf(arrowsAhead);
            case "arrowHeight": return number(DirectionArrow.routeHeight);
            case "farSlopes": return String.valueOf(Nav.farSlopes);
            case "deedStop": return deedStop;
            case "webRecheckHours": return number(WebStore.hours);
            case "webMap": case "deeds": case "mapImage": case "highways": return serverSetting(key).getOrDefault(WebMap.server(), "");
            case "mapType": return serverSetting(key).getOrDefault(WebMap.server(), "auto");
            default: return "";
        }
    }

    /** changes a setting; returns null when accepted, or the message saying what is wrong */
    public String set(String key, String value) {
        String v = value == null ? "" : value.trim();
        switch (key) {
            case "enabled": enabled = Boolean.parseBoolean(v); return null;
            case "showByDefault": showByDefault = Boolean.parseBoolean(v); return null;
            case "directionArrow": directionArrow = Boolean.parseBoolean(v); return null;
            case "navigate":
                navigate = Boolean.parseBoolean(v);
                if (navigate) { route = null; movedSincePlan = 0; } else { route = null; navShown = false; navNote = ""; }
                return null;
            case "useHighways": useHighways = Boolean.parseBoolean(v); route = null; return null;
            case "avoidDeeds": avoidDeeds = Boolean.parseBoolean(v); Nav.deedCost = avoidDeeds ? 3f : 1f; route = null; return null;
            case "avoidFences": avoidFences = Boolean.parseBoolean(v); Nav.avoidFences = avoidFences; route = null; return null;
            case "avoidWater": avoidWater = Boolean.parseBoolean(v); Nav.waterCost = avoidWater ? 10f : 1f; route = null; return null;
            case "travelBy": {
                String b = v.toLowerCase(Locale.ROOT);
                if (!java.util.Arrays.asList(Travel.KEYS).contains(b)) return "travelBy : not known (auto, land, boat or crocodile)";
                travelBy = b;
                route = null;
                return null;
            }
            case "avoidThorns": Nav.avoidThorns = Boolean.parseBoolean(v); route = null; return null;
            case "farSlopes": Nav.farSlopes = Boolean.parseBoolean(v); route = null; return null;
            case "deedStop":
                if (!v.equals("token") && !v.equals("side") && !v.equals("highway")) return "deedStop : not known (token, side or highway)";
                deedStop = v;
                return null;
            case "webRecheckHours": {
                float f;
                try { f = Float.parseFloat(v.replace(',', '.')); } catch (NumberFormatException e) { return "webRecheckHours : not a number of hours"; }
                if (!(f >= 1f && f <= 168f)) return "webRecheckHours : 1 to 168 hours";
                WebStore.hours = f;
                return null;
            }
            case "webMap": case "deeds": case "mapImage": case "highways": case "mapType": return setForServer(key, v);
            case "bridgeWarnings": bridgeWarnings = Boolean.parseBoolean(v); return null;
            case "name": {
                name = v;
                Places.Place pl = placed ? Places.find(WebMap.server(), tileX, tileY) : null;
                if (pl != null && !v.isEmpty()) { pl.name = v; Places.save(); }
                return null;
            }
            case "maxSlope": return intSetting(key, v, 1, 200, n -> { Nav.maxSlope = n; route = null; });
            case "highwayCost": return intSetting(key, v, 10, 100, n -> { Nav.highwayCost = n / 100f; route = null; });
            case "labelTiles": return intSetting(key, v, 0, 500, n -> labelTiles = (int) n);
            case "replanTiles": return intSetting(key, v, 5, 200, n -> replanTiles = n);
            case "arrowsAhead": return intSetting(key, v, 6, 200, n -> arrowsAhead = n);
            case "beam": {
                String b = v.toLowerCase(Locale.ROOT);
                if (!java.util.Arrays.asList("altar", "bone", "light", "dark", "colour", "color", "custom", "rift", "xmas", "christmas").contains(b))
                    return "beam : not a beam (altar, bone, colour, rift or xmas)";
                beam = beamKey(b);
                return null;
            }
            case "colour":
                if (parseColour(v) == null) return "colour : not a colour (use #HEX_Colour, HEX_Colour or R,G,B)";
                colour = v;
                return null;
            case "arrowHeight":
                try {
                    float m = Float.parseFloat(v.replace(',', '.'));
                    if (!(m >= 0f && m <= 5f)) return "arrowHeight : out of range (0 to 5 metres)";
                    DirectionArrow.routeHeight = m;
                    return null;
                } catch (NumberFormatException e) { return "arrowHeight : not a number (metres, e.g. 0.5)"; }
            case "arrowSeconds":
                try {
                    float s = Float.parseFloat(v);
                    if (s < 1f || s > 120f) return "arrowSeconds : out of range (1 to 120 seconds)";
                    arrowSeconds = s;
                    return null;
                } catch (NumberFormatException e) { return "arrowSeconds : not a number (seconds, e.g. 10)"; }
            default: return key + " : unknown setting";
        }
    }

    private static String intSetting(String key, String v, int min, int max, java.util.function.IntConsumer set) {
        try {
            int n = Integer.parseInt(v);
            if (n < min || n > max) return key + " : out of range (" + min + " to " + max + ")";
            set.accept(n);
            return null;
        } catch (NumberFormatException e) { return key + " : not a whole number (e.g. " + min + ")"; }
    }

    /** sets the waypoint to a tile (height empty = on the ground) and points the arrow at it */
    public String place(String xs, String ys, String hs) { return place(xs, ys, hs, ""); }

    /** the same, with a name for the new place (empty = "Tile x, y", or the name it already had) */
    public String place(String xs, String ys, String hs, String newName) {
        float nx, ny, nh;
        try { nx = Float.parseFloat(xs.trim()); } catch (NumberFormatException e) { return "x : not a tile number (e.g. 1234)"; }
        try { ny = Float.parseFloat(ys.trim()); } catch (NumberFormatException e) { return "y : not a tile number (e.g. 567)"; }
        if (hs == null || hs.trim().isEmpty() || hs.trim().equalsIgnoreCase("ground")) nh = GROUND;
        else try { nh = Float.parseFloat(hs.trim()); } catch (NumberFormatException e) { return "h : not a height in metres (empty = on the ground)"; }
        if (nx < 0 || ny < 0 || nx > 16384 || ny > 16384) return "x, y : outside the map (0 to the map's size in tiles)";
        tileX = nx;
        tileY = ny;
        height = nh;
        name = newName == null ? "" : newName.trim();
        placed = true;
        enabled = true;
        followPin = false;
        remember();
        applyWaypoint(true);
        return null;
    }

    /** the waypoint goes into the remembered places (newest first); its name comes from there if it had one */
    private void remember() {
        Places.Place p = Places.remember(name, WebMap.server(), tileX, tileY, height, beam, colour);
        name = p.name;
        route = null;
        movedSincePlan = 0;
    }

    // where Go on a deed leads to: its token, the middle of its side nearest to you, or where a highway comes into it
    static volatile String deedStop = "token";
    static final String[] SIDES = {"north side", "east side", "south side", "west side"};

    private static Places.Place stopAt(Places.Place deed) {
        World world = ModClient.getWorld();
        float px = deed.x, py = deed.y;
        if (world != null && world.getPlayer() != null) { px = world.getPlayerPosX() / TILE_SIZE; py = world.getPlayerPosY() / TILE_SIZE; }
        Highways h = "highway".equals(deedStop) ? Highways.loaded(WebMap.server()) : null;
        int[] t = h == null ? null : h.into(deed.box, px, py);
        String where = "highway";
        if (t == null) { t = side(deed.box, px, py); where = SIDES[t[2]]; }
        Places.Place p = new Places.Place();
        p.name = deed.name + " (" + where + ")";
        p.server = deed.server;
        p.x = t[0];
        p.y = t[1];
        p.h = GROUND;
        p.beam = deed.beam;
        p.colour = deed.colour;
        return p;
    }

    /** the middle of the side of {x0, y0, x1, y1} nearest to (x, y): {tile x, tile y, side} */
    static int[] side(int[] b, float x, float y) {
        int mx = (b[0] + b[2]) / 2, my = (b[1] + b[3]) / 2;
        int[][] s = {{mx, b[1], 0}, {b[2], my, 1}, {mx, b[3], 2}, {b[0], my, 3}};
        int[] best = s[0];
        for (int[] k : s) if (Math.hypot(k[0] - x, k[1] - y) < Math.hypot(best[0] - x, best[1] - y)) best = k;
        return best;
    }

    /** Go on a remembered place: it becomes the waypoint (and the navigation's goal) */
    public String goTo(Places.Place p) {
        String server = WebMap.server();
        if (!p.server.isEmpty() && !server.isEmpty() && !p.server.equalsIgnoreCase(server))
            return "place : " + p.name + " is on " + p.server + ", you are on " + server;
        if (p.deed) {   // a deed from the web map: your own name for that tile, if you gave it one, stays
            Places.Place mine = Places.find(p.server, p.x, p.y);
            if (!"token".equals(deedStop) && p.box != null) p = stopAt(p);
            else if (mine != null) p = mine;
        }
        tileX = p.x;
        tileY = p.y;
        height = p.h;
        name = p.name;
        placed = true;
        enabled = true;
        followPin = false;
        remember();
        applyWaypoint(true);
        return null;
    }

    public String setFavourite(Places.Place p, boolean fav) {
        if (fav && !p.favourite && Places.favouriteCount() >= Places.MAX_FAVOURITES)
            return "favourite : already " + Places.MAX_FAVOURITES + " favourites (take one off first)";
        p.favourite = fav;
        if (!fav) p.beamOn = false;
        Places.save();
        placeBeamsDirty = true;
        return null;
    }

    /** the place's own beam gets the beam and colour now chosen in the window (Beam, Colour) */
    public String setPlaceLook(Places.Place p) {
        p.beam = beam;
        p.colour = colour;
        Places.save();
        removePlaceBeam(p);
        placeBeamsDirty = true;
        return null;
    }

    /** "Altar of Three" or "Custom colour #00FFAA" */
    public static String lookName(String beam, String colour) {
        int i = java.util.Arrays.asList(BEAMS).indexOf(beam);
        return (i < 0 ? beam : BEAM_NAMES[i]) + ("colour".equals(beam) ? " " + colour : "");
    }

    // ---------------------------------------------------------------- deeds as places to go to
    /** the deeds of this server with this in their name (empty = all), the nearest first */
    public List<Places.Place> deeds(String find) {
        wantDeeds = true;
        String f = find == null ? "" : find.trim().toLowerCase(Locale.ROOT);
        List<Places.Place> out = new ArrayList<>();
        for (Places.Place p : WebMap.deedPlaces()) if (f.isEmpty() || p.name.toLowerCase(Locale.ROOT).contains(f)) out.add(p);
        World world = ModClient.getWorld();
        if (world != null && world.getPlayer() != null) {
            final float px = world.getPlayerPosX() / TILE_SIZE, py = world.getPlayerPosY() / TILE_SIZE;
            out.sort(java.util.Comparator.comparingDouble(p -> Math.hypot(p.x - px, p.y - py)));
        }
        return out;
    }

    public String deedStatus() { return WebMap.deedStatus(); }

    /** how far it is to a place, "85 tiles north-east", or "" */
    public String away(Places.Place p) {
        World world = ModClient.getWorld();
        if (world == null || world.getPlayer() == null) return "";
        float dx = p.x + 0.5f - world.getPlayerPosX() / TILE_SIZE, dy = p.y + 0.5f - world.getPlayerPosY() / TILE_SIZE;
        return Math.round(Math.hypot(dx, dy)) + " tiles " + compass(dx, dy);
    }

    /** Fav on a deed: it joins your places as a favourite (your waypoint stays where it is) */
    public String favouriteDeed(Places.Place d) {
        Places.Place p = Places.find(d.server, d.x, d.y);
        if (p == null) {
            if (Places.favouriteCount() >= Places.MAX_FAVOURITES) return "favourite : there are already " + Places.MAX_FAVOURITES + " (take one off first)";
            p = Places.remember(d.name, d.server, d.x, d.y, d.h, beam, colour);
        }
        return setFavourite(p, true);
    }

    public void setPlaceBeam(Places.Place p, boolean on) {
        p.beamOn = on;
        Places.save();
        placeBeamsDirty = true;
    }

    public String renamePlace(Places.Place p, String newName) {
        if (newName == null || newName.trim().isEmpty()) return "name : empty (type a name)";
        p.name = newName.trim();
        if (placed && p.x == tileX && p.y == tileY) name = p.name;
        Places.save();
        return null;
    }

    public void forgetPlace(Places.Place p) {
        p.beamOn = false;
        placeBeamsDirty = true;
        removePlaceBeam(p);
        Places.forget(p);
    }

    /** the waypoint on the tile you stand on */
    public String placeHere() { return placeHere(""); }

    public String placeHere(String newName) {
        World world = ModClient.getWorld();
        if (world == null || world.getPlayer() == null) return "here : not logged in yet";
        tileX = (float) Math.floor(world.getPlayerPosX() / TILE_SIZE);
        tileY = (float) Math.floor(world.getPlayerPosY() / TILE_SIZE);
        height = GROUND;
        name = newName == null ? "" : newName.trim();
        placed = true;
        enabled = true;
        followPin = false;
        remember();
        applyWaypoint(false);   // no arrow: you are standing on it
        return null;
    }

    public void clear() {
        enabled = false;
        followPin = false;
        removeWaypoint();
    }

    public boolean isPlaced() { return placed; }

    /** Go to map waypoint: the route leads to SkloGraphics' map waypoint, and follows it when it is moved */
    public String goToPin() {
        if (!SkloPin.available()) return "map waypoint : SkloGraphics with map waypoints is not installed";
        float[] p = SkloPin.where();
        if (p == null) return "map waypoint : none set (right-click SkloGraphics' map, Set waypoint here)";
        followPin = true;
        pinSet = false;
        navigate = true;
        followPinTick();
        showArrow();
        return null;
    }

    public boolean isFollowingPin() { return followPin; }

    /** each tick while following: the goal moves with the pin; none set = no route (SkloGraphics takes it away when you arrive) */
    private void followPinTick() {
        float[] p = SkloPin.where();
        if (p == null) {
            if (pinSet) { pinSet = false; route = null; navNote = "map waypoint : taken away (you arrived, or it was cleared)"; }
            return;
        }
        float nx = (float) Math.floor(p[0]), ny = (float) Math.floor(p[1]);
        if (!pinSet || nx != tileX || ny != tileY) {
            tileX = nx;
            tileY = ny;
            height = GROUND;
            placed = true;
            enabled = true;
            route = null;
            movedSincePlan = 0;
            lastPlanAt = 0;
            removeWaypoint();   // SkloGraphics draws its own beam at the pin
        }
        name = SkloPin.name();
        pinSet = true;
    }

    public boolean isShowing() { return activeEffect != null; }

    /** "Waypoint : 1234, 567 (ground), Altar of Three - 85 tiles north-east" */
    public String status() {
        if (!placed) return "Waypoint : none yet (type a tile and Set, or Here)";
        if (followPin && !pinSet) return "Map waypoint : none set now (SkloGraphics takes it away when you arrive)";
        String where = (followPin ? "Map waypoint : " : "Waypoint : ") + (name.isEmpty() ? "" : name + " at ") + number(tileX) + ", " + number(tileY) + (height < -999999f ? " (ground)" : " (height " + number(height) + ")");
        String what = BEAM_NAMES[java.util.Arrays.asList(BEAMS).indexOf(beam)] + (beam.equals("colour") ? " " + colour : "");
        String dist = "";
        World world = ModClient.getWorld();
        if (world != null && world.getPlayer() != null) {
            float dx = tileX + 0.5f - world.getPlayerPosX() / TILE_SIZE, dy = tileY + 0.5f - world.getPlayerPosY() / TILE_SIZE;
            int d = Math.round((float) Math.sqrt(dx * dx + dy * dy));
            dist = d < 1 ? " - you are on it" : " - " + d + (d == 1 ? " tile " : " tiles ") + compass(dx, dy);
        }
        return where + ", " + what + (activeEffect == null ? " (hidden)" : "") + dist;
    }

    private static String compass(float dx, float dy) {
        String[] names = {"north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west"};
        double a = Math.toDegrees(Math.atan2(dx, -dy));   // 0 = north, clockwise; y grows to the south
        return names[(int) Math.floorMod(Math.round(a / 45.0), 8)];
    }

    /** the colour the beam is drawn in, for the window's text */
    public float[] beamColour() { return colourOf(beam, colour); }

    /** a beam's colour, for text drawn in it */
    static float[] colourOf(String beam, String colour) {
        if ("colour".equals(beam)) { float[] c = parseColour(colour); return c != null ? c : new float[]{1f, 1f, 1f}; }
        if (beam.equals("bone")) return new float[]{0.75f, 0.7f, 0.85f};
        if (beam.equals("rift")) return new float[]{0.8f, 0.4f, 1f};
        if (beam.equals("xmas")) return new float[]{0.4f, 1f, 0.4f};
        return new float[]{1f, 1f, 0.9f};
    }

    // ============================================================================ the beam
    /** (re)draws the beam; arrow = also show the green arrow pointing at it */
    public void applyWaypoint(boolean withArrow) {
        if (!enabled || !placed) { removeWaypoint(); return; }
        World world = ModClient.getWorld();
        if (world == null || world.getWorldRenderer() == null || world.getPlayer() == null) {
            pending = withArrow ? PENDING_BEAM_AND_ARROW : PENDING_BEAM;   // drawn on the next game tick that can
            return;
        }
        pending = 0;
        removeWaypoint();
        if (followPin) { if (withArrow && directionArrow) showArrow(); return; }   // SkloGraphics draws the beam at its pin

        float worldHeight = height < -999999f ? groundHeight(world, tileX, tileY) : height;
        try {
            activeEffect = addBeam(world, tileX, tileY, worldHeight, beam, colour);
            groundTicks = 0;
        } catch (Throwable e) {
            activeEffect = null;
            writeToConsole("beam : could not be drawn (" + e + ")");
            logger.log(Level.WARNING, "Could not draw the waypoint beam", e);
        }
        if (withArrow && directionArrow) showArrow();
    }

    /** draws a beam of this kind on a tile and returns it */
    private static Effect addBeam(World world, float tx, float ty, float h, String kind, String col) {
        float worldX = (tx + 0.5f) * TILE_SIZE, worldY = (ty + 0.5f) * TILE_SIZE;
        Effect e;
        switch (kind) {
            case "rift": e = new RiftSpawnEffect(world, worldX, worldY, h); break;
            case "xmas": e = new XmasLightsEffect(world, worldX, worldY, h, true); break;
            case "bone": e = new LightBeamEffect(world, worldX, worldY, h, false); break;
            case "colour": {
                float[] c = parseColour(col);
                e = new LightBeamEffect(world, worldX, worldY, h, true);
                if (c != null) colourBeam((LightBeamEffect) e, c);
                break;
            }
            default: e = new LightBeamEffect(world, worldX, worldY, h, true); break;
        }
        e.setLayer(0);
        world.getWorldRenderer().getEffectRenderer().addEffect(e);
        if (e instanceof LightSource) world.getLightManager(0).addLight((LightSource) e);
        return e;
    }

    private static void removeBeam(World world, Object e) {
        if (!(e instanceof Effect) || world == null || world.getWorldRenderer() == null) return;
        try {
            world.getWorldRenderer().getEffectRenderer().removeEffect((Effect) e);
            if (e instanceof LightSource) world.getLightManager(0).removeLight((LightSource) e);
        } catch (Throwable t) {
            logger.log(Level.WARNING, "Could not remove a beam", t);
        }
    }

    // ---------------------------------------------------------------- beams of favourite places
    private volatile boolean placeBeamsDirty = true;

    /** each favourite with its beam on (on this server) has a beam; the rest have none */
    private void refreshPlaceBeams(World world) {
        placeBeamsDirty = false;
        String server = WebMap.server();
        java.util.List<Places.Place> all;
        synchronized (Places.class) { all = new ArrayList<>(Places.all); }
        for (Places.Place p : all) {
            boolean want = p.favourite && p.beamOn && (p.server.isEmpty() || server.isEmpty() || p.server.equalsIgnoreCase(server));
            if (want && p.effect == null) {
                try { p.effect = addBeam(world, p.x, p.y, p.h < -999999f ? groundHeight(world, p.x, p.y) : p.h, p.beam, p.colour); }
                catch (Throwable t) { logger.log(Level.WARNING, "Could not draw the beam of " + p.name, t); }
            } else if (!want && p.effect != null) {
                removeBeam(world, p.effect);
                p.effect = null;
            }
        }
    }

    private void removePlaceBeam(Places.Place p) {
        if (p.effect != null) { removeBeam(ModClient.getWorld(), p.effect); p.effect = null; }
    }

    /** the green construction arrow beside you, pointing at the waypoint, for arrowSeconds */
    public void showArrow() {
        World world = ModClient.getWorld();
        if (world == null || world.getWorldRenderer() == null || !placed) return;
        if (!WaypointBeamMod.arrowHooked) { writeToConsole("directionArrow : not available (see client.log)"); return; }
        arrow = new DirectionArrow(world, (tileX + 0.5f) * TILE_SIZE, (tileY + 0.5f) * TILE_SIZE, arrowSeconds, 4f);
    }

    /**
     * the ground under the waypoint: the game only has heights for the land around you, so a far-away
     * waypoint starts below ground (the beam still shows) and settles on the ground when you come near
     */
    private static float groundHeight(World world, float tileX, float tileY) {
        if (world.getPlayer() != null) {
            float dx = tileX - world.getPlayerPosX() / TILE_SIZE, dy = tileY - world.getPlayerPosY() / TILE_SIZE;
            if (dx * dx + dy * dy < 50f * 50f) {
                try {
                    int tx = (int) tileX, ty = (int) tileY;
                    return (world.getNearTerrainBuffer().getHeight(tx, ty) + world.getNearTerrainBuffer().getHeight(tx + 1, ty)
                            + world.getNearTerrainBuffer().getHeight(tx, ty + 1) + world.getNearTerrainBuffer().getHeight(tx + 1, ty + 1)) / 4f;
                } catch (RuntimeException ignored) {
                    // not loaded
                }
            }
        }
        return -300f;
    }

    /**
     * each game tick: a beam that waited for the world is drawn; ground beams settle on the ground as the
     * land loads; favourite beams follow their on/off; the route is planned again every replanTiles tiles
     */
    private void tick() {
        World world = ModClient.getWorld();
        if (world == null || world.getWorldRenderer() == null || world.getPlayer() == null) return;
        if (pending != 0) {
            if (++pendingTicks > 20) {
                boolean withArrow = pending == PENDING_BEAM_AND_ARROW;
                pendingTicks = 0;
                applyWaypoint(withArrow);
            }
            return;
        }
        String server = WebMap.server();
        if (!server.equals(lastServer)) { lastServer = server; placeBeamsDirty = true; route = null; }
        if (WebStore.due()) refreshWebMap(false);
        if ((navigate && avoidDeeds) || wantDeeds) WebMap.keepDeeds(server);
        if (placeBeamsDirty) refreshPlaceBeams(world);
        if (++groundTicks % 40 == 0) {
            if (activeEffect instanceof LightBeamEffect && height < -999999f) setBeamField(activeEffect, "wbH", groundHeight(world, tileX, tileY));
            synchronized (Places.class) {
                for (Places.Place p : Places.all)
                    if (p.effect instanceof LightBeamEffect && p.h < -999999f) setBeamField(p.effect, "wbH", groundHeight(world, p.x, p.y));
            }
        }
        navTick(world, server);
    }

    // ---------------------------------------------------------------- navigation
    private void navTick(World world, String server) {
        if (followPin) followPinTick();
        navShown = navigate && placed && enabled && (!followPin || pinSet);
        if (!navShown) return;
        float px = world.getPlayerPosX() / TILE_SIZE, py = world.getPlayerPosY() / TILE_SIZE;
        if (!Float.isNaN(lastPx)) {
            float d = (float) Math.hypot(px - lastPx, py - lastPy);
            if (d < 50f) movedSincePlan += d;   // a teleport is not walking
            else route = null;
        }
        lastPx = px;
        lastPy = py;
        if (world.getPlayerLayer() < 0) {
            // in a cave: a short way through the cave the game knows, planned here (it is small) every few tiles
            // when the way on the land went into a highway tunnel, follow the tunnel: head for a point of it further on
            Nav.Route cr = route;
            if (cr != null && !cr.cave) landRoute = cr;
            if (cr == null || !cr.cave || movedSincePlan >= 4f || System.currentTimeMillis() - lastPlanAt > 3000) {
                lastPlanAt = System.currentTimeMillis();
                movedSincePlan = 0;
                try {
                    int gx = (int) tileX, gy = (int) tileY;
                    Nav.Route lr = landRoute;
                    if (lr != null && lr.layer != null) {
                        int best = -1; double bd = 6 * 6;
                        for (int i = 0; i < lr.length(); i++) {
                            if (lr.layer[i] != 1) continue;
                            double d = (lr.x[i] - px) * (lr.x[i] - px) + (lr.y[i] - py) * (lr.y[i] - py);
                            if (d < bd) { bd = d; best = i; }
                        }
                        if (best >= 0) {
                            int j = best;
                            while (j + 1 < lr.length() && j - best < 28 && lr.layer[j + 1] == 1) j++;
                            if (j - best < 28 && j + 1 < lr.length()) j++;   // the tunnel's way out
                            gx = lr.x[j];
                            gy = lr.y[j];
                        }
                    }
                    Nav.Route r = Nav.caveRoute(world.getCaveBuffer(), (int) px, (int) py, gx, gy);
                    routeFrom = 0;
                    route = r;
                    navNote = r.note;
                } catch (Throwable t) {
                    navNote = "route : could not be planned in the cave (" + t + ")";
                }
            }
            return;
        }
        if (route != null && route.cave) { route = null; movedSincePlan = replanTiles; }   // out of the cave: plan on the land
        Travel now = Travel.now(world, travelBy);
        if (!now.same(travel)) { route = null; movedSincePlan = replanTiles; }             // got on or off a boat or a crocodile
        travel = now;
        boolean boat = now.kind == Travel.BOAT;
        Highways hw = useHighways ? Highways.forServer(server, highwayUrls.get(server), waterUrls.get(server), world.getWorldSize()) : null;
        WaterMap wm = avoidWater || boat || Nav.farSlopes ? WaterMap.forServer(server, waterUrls.get(server), world.getWorldSize()) : null;
        Nav.Route r = route;
        if (r != null) {
            // the route tile nearest you, looked for a little behind and ahead of the last one
            int best = routeFrom, from = Math.max(0, routeFrom - 30), to = Math.min(r.length() - 1, routeFrom + 80);
            float bd = Float.MAX_VALUE;
            for (int i = from; i <= to; i++) {
                float d = (r.x[i] + 0.5f - px) * (r.x[i] + 0.5f - px) + (r.y[i] + 0.5f - py) * (r.y[i] + 0.5f - py);
                if (d < bd) { bd = d; best = i; }
            }
            routeFrom = best;
            if (bd > 12f * 12f) movedSincePlan = replanTiles;   // well off the route: plan again
            bridgeAhead(r, best);
        }
        boolean hwArrived = (hw != null && !plannedWithHighways && useHighways) || (wm != null && !plannedWithWater)
                || (Nav.farSlopes && !boat && !plannedWithSlopes && SlopeMap.forServer(server) != null);
        boolean due = r == null || movedSincePlan >= replanTiles || hwArrived;
        if (due && !planning && System.currentTimeMillis() - lastPlanAt > 1500) startPlan(world, hw, wm, (int) px, (int) py);
    }

    private boolean plannedWithWater, plannedWithSlopes;

    // ---------------------------------------------------------------- bridge warnings
    private volatile Bridges lastBridges;
    private long warnedBridge = Long.MIN_VALUE;
    static volatile String warning;           // drawn flashing by renderLabels until warningUntil
    static volatile boolean warningMissing;   // red and green (sections missing) instead of red
    static volatile long warningUntil;
    static final int BRIDGE_WARN_TILES = 15;

    /** a bridge on the way within BRIDGE_WARN_TILES: warn once as you come up to it */
    private void bridgeAhead(Nav.Route r, int from) {
        if (r.layer == null || !bridgeWarnings) return;
        int to = Math.min(r.length() - 1, from + BRIDGE_WARN_TILES);
        long found = Long.MIN_VALUE;
        boolean missing = false;
        Bridges b = lastBridges;
        for (int i = from; i <= to; i++) {
            if (r.layer[i] != 2) continue;
            Bridges.Part p = b == null ? null : b.parts.get(Highways.key(r.x[i], r.y[i]));
            found = p != null ? p.bridge : Highways.key(r.x[i], r.y[i]);
            missing = p != null && b.missingSections(p.bridge);
            break;
        }
        if (found == Long.MIN_VALUE) {
            // nothing ahead: forget the last bridge once you are off it
            if (from < r.length() && r.layer[from] != 2) warnedBridge = Long.MIN_VALUE;
            return;
        }
        if (found == warnedBridge) return;
        warnedBridge = found;
        warningMissing = missing;
        warning = missing ? "SLOW DOWN SLOW DOWN, BRIDGE AHEAD, MISSING SECTIONS" : "SLOW DOWN, BRIDGE AHEAD";
        warningUntil = System.currentTimeMillis() + 6000L;
    }

    static volatile boolean bridgeWarnings = true;

    private static void drawWarning(Queue queue, com.wurmonline.client.renderer.gui.text.TextFont font, int width, int height) {
        String w = warning;
        long now = System.currentTimeMillis();
        if (w == null || now > warningUntil) return;
        boolean phase = (now / 350L) % 2 == 0;
        float[] c;
        if (warningMissing) c = phase ? new float[]{1f, 0f, 0f} : new float[]{0f, 1f, 0f};   // red and green
        else { if (!phase) return; c = new float[]{1f, 0f, 0f}; }                          // red, on and off
        int tw = font.getWidth(w);
        int x = (width - tw) / 2, y = height / 4;
        font.moveTo(x + 2, y + 2);
        font.paint(queue, w, 0f, 0f, 0f, 0.85f);
        font.moveTo(x, y);
        font.paint(queue, w, c[0], c[1], c[2], 1f);
    }

    private void startPlan(World world, Highways hw, WaterMap wm, int sx, int sy) {
        planning = true;
        lastPlanAt = System.currentTimeMillis();
        movedSincePlan = 0;
        plannedWithHighways = hw != null;
        plannedWithWater = wm != null;
        // the game's list of buildings, walls and fences changes as you travel: read it here, on the game's own thread
        com.wurmonline.client.renderer.structures.StructureData[] structures = null;
        Bridges bridges = null;
        try { structures = com.wurmonline.client.plugins.deedexport.DeedExportUtils.getStructures(world); }
        catch (Throwable t) { fenceNote = "fences : could not be read (" + t + ")"; }
        try { bridges = Bridges.of(structures, sx, sy); }   // bridge parts are read here too: the game changes them on this thread
        catch (Throwable t) { bridgeNote = "bridges : could not be read (" + t + ")"; }
        final com.wurmonline.client.renderer.structures.StructureData[] st = avoidFences ? structures : null;
        final Bridges br = bridges;
        if (bridges != null) lastBridges = bridges;
        final int tx = (int) tileX, ty = (int) tileY;
        final boolean withHw = useHighways;
        final Travel by = travel;
        final Nav.Route old = landRoute;
        final SlopeMap slopes = SlopeMap.forServer(WebMap.server());
        plannedWithSlopes = slopes != null;
        Thread t = new Thread(() -> {
            try {
                long t0 = System.currentTimeMillis();
                Nav.Fences fences = st == null ? null : Nav.Fences.of(st);
                if (fences != null) fenceNote = "fences : " + fences.fences + " near you, " + fences.gates + " gates";
                Nav.Route r = Nav.plan(world, sx, sy, tx, ty, hw, withHw, fences, wm, br, by, old, slopes);
                if (!by.same(travel)) return;   // got on or off meanwhile: the next plan is for that
                if (br != null) bridgeNote = "bridges : " + br.finishedCount() + " of " + br.count() + " near you finished"
                        + (Nav.lastBroken > 0 ? ", " + Nav.lastBroken + " highway bridge piece" + (Nav.lastBroken == 1 ? "" : "s") + " broken or unbuilt (gone around)" : "");
                routeFrom = 0;
                route = r;
                landRoute = r;
                navNote = (r.note != null ? r.note + "; " : "") + "planned in " + (System.currentTimeMillis() - t0) + " ms";
            } catch (Throwable e) {
                navNote = "route : could not be planned (" + e + ")";
                logger.log(Level.WARNING, "Route planning", e);
            } finally {
                planning = false;
            }
        }, "waypointbeam-route");
        t.setDaemon(true);
        t.start();
    }

    public void replanNow() { route = null; movedSincePlan = replanTiles; lastPlanAt = 0; }

    /** the web map again: every webRecheckHours by itself (only what is older), or all of it (force: the Refresh button) */
    public void refreshWebMap(boolean force) {
        WebStore.again(force);
        Highways.recheck();
        WaterMap.recheck();
        WebMap.recheck();
        wantDeeds = wantDeeds || force;
    }

    public void reloadHighways() { Highways.reload(); WaterMap.reload(); WebMap.reload(); route = null; plannedWithHighways = false; plannedWithWater = false; }

    /** "Route : 340 tiles, 280 on highways; next plan in 12 tiles" */
    public String navStatus() {
        if (!navigate) return "Take me home : off";
        if (!placed || !enabled) return "Take me home : no waypoint shown";
        Nav.Route r = route;
        if (r == null) return planning ? "Route : planning..." : "Route : waiting";
        int left = Math.max(0, r.length() - routeFrom - 1);
        return "Route " + (r.cave ? "" : travel.text() + " ") + ": " + left + " tiles to go"
                + (r.boat ? "" : ", " + r.highwayTiles + " of " + r.length() + " on highways") + "; plans again in "
                + Math.max(0, Math.round(replanTiles - movedSincePlan)) + " tiles" + (navNote.isEmpty() ? "" : " (" + navNote + ")");
    }

    public String highwayStatus() {
        return (WebStore.status().isEmpty() ? "" : WebStore.status() + ". ") + (avoidDeeds ? WebMap.deedStatus() + ". " : "") + Highways.status() + ". " + (avoidWater || travel.kind == Travel.BOAT ? WaterMap.status() : "water : not avoided") + ". "
                + (Nav.farSlopes && !SlopeMap.status().isEmpty() ? SlopeMap.status() + ". " : "")
                + (Nav.farSlopes && SlopeMap.status().isEmpty() && GameLand.points() > 0 ? "land far away : the game's own distant view (" + GameLand.points() + " heights). " : "")
                + (avoidFences ? (fenceNote.isEmpty() ? "fences : read when the way is planned" : fenceNote) : "fences : not avoided")
                + (bridgeNote.isEmpty() ? "" : "; " + bridgeNote);
    }

    /** the beam's vertices take this colour (needs preInit's extra fields), and it lights the ground in it */
    private static void colourBeam(LightBeamEffect e, float[] c) {
        if (!WaypointBeamMod.beamHooked) return;
        setBeamField(e, "wbColour", new float[]{c[0], c[1], c[2]});
        setBeamField(e, "lightColor", new Color(Math.min(1f, c[0] + 0.15f), Math.min(1f, c[1] + 0.15f), Math.min(1f, c[2] + 0.15f), 1f));
    }

    private static void setBeamField(Object e, String name, Object value) {
        if (!WaypointBeamMod.beamHooked) return;
        try {
            java.lang.reflect.Field f = LightBeamEffect.class.getDeclaredField(name);
            f.setAccessible(true);
            f.set(e, value);
        } catch (Throwable t) {
            logger.log(Level.WARNING, "Waypoint beam : could not set " + name, t);
        }
    }

    private void removeWaypoint() {
        World world = ModClient.getWorld();
        if (activeEffect != null) removeBeam(world, activeEffect);
        activeEffect = null;
    }

    // ============================================================================ the file
    private static final String[] KEYS = {"enabled", "showByDefault", "beam", "colour", "x", "y", "h", "name", "directionArrow", "arrowSeconds",
            "navigate", "travelBy", "useHighways", "avoidDeeds", "avoidFences", "avoidWater", "avoidThorns", "bridgeWarnings", "maxSlope", "highwayCost", "replanTiles", "arrowsAhead", "arrowHeight", "labelTiles", "farSlopes", "deedStop", "webRecheckHours"};

    private static Path file() {
        Path p = Paths.get("mods", "WaypointBeam.properties");
        if (!Files.exists(p) && Files.exists(Paths.get("mods", "WaypointBeam.properties_disabled"))) return Paths.get("mods", "WaypointBeam.properties_disabled");
        return p;
    }

    /** writes the settings into WaypointBeam.properties: only those lines change, comments stay */
    public String save() {
        Path f = file();
        try {
            List<String> lines = Files.exists(f) ? new ArrayList<>(Files.readAllLines(f, StandardCharsets.UTF_8)) : new ArrayList<>();
            Map<String, String> vals = new LinkedHashMap<>();
            for (String k : KEYS) vals.put(k, k.equals("h") && height < -999999f ? "-1000000" : get(k));
            for (Map.Entry<String, String> e : vals.entrySet()) {
                String alt = e.getKey().equals("colour") ? "color" : e.getKey();
                Pattern p = Pattern.compile("\\s*(" + Pattern.quote(e.getKey()) + "|" + Pattern.quote(alt) + ")\\s*[=:].*");
                boolean found = false;
                for (int i = 0; i < lines.size(); i++) {
                    if (!p.matcher(lines.get(i)).matches()) continue;
                    if (found) { lines.remove(i--); continue; }
                    lines.set(i, e.getKey() + "=" + e.getValue());
                    found = true;
                }
                if (!found) lines.add(e.getKey() + "=" + e.getValue());
            }
            for (String server : changedServers) {
                String end = "." + server.replace(' ', '_');
                lines.removeIf(l -> l.matches("\\s*waterMap" + Pattern.quote(end) + "\\s*[=:].*"));     // mapImage since 2.4
                for (String k : SERVER_KEYS) {
                    String v = serverSetting(k).getOrDefault(server, "");
                    int at = -1;
                    for (int i = 0; i < lines.size(); i++) if (lines.get(i).matches("\\s*" + k + Pattern.quote(end) + "\\s*[=:].*")) { if (at < 0) at = i; else lines.remove(i--); }
                    if (v.isEmpty()) { if (at >= 0) lines.remove(at); }
                    else if (at >= 0) lines.set(at, k + end + "=" + v);
                    else lines.add(k + end + "=" + v);
                }
            }
            Path tmp = Paths.get(f + ".part");
            Files.write(tmp, String.join("\r\n", lines).concat("\r\n").getBytes(StandardCharsets.UTF_8));
            Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            changedServers.clear();
            return "Saved in mods/" + f.getFileName();
        } catch (Exception e) {
            return "Could not save mods/" + f.getFileName() + " : " + e.getMessage();
        }
    }

    /** reads WaypointBeam.properties again (Reset in the window) */
    public String reload() {
        Path f = file();
        try {
            Properties p = new Properties();
            try (java.io.Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) { p.load(r); }
            configure(p);
            applyWaypoint(false);
            return null;
        } catch (Exception e) {
            return "Could not read mods/" + f.getFileName() + " : " + e.getMessage();
        }
    }

    // ============================================================================ helpers
    static String number(float f) {
        return f == Math.rint(f) ? String.valueOf((long) f) : String.valueOf(f);
    }

    /** #HEX_Colour, HEX_Colour or R,G,B (0-255 each) to 0..1 values; null if not a colour */
    public static float[] parseColour(String s) {
        if (s == null) return null;
        String t = s.trim();
        try {
            if (t.contains(",")) {
                String[] p = t.split(",");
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
            if (!t.matches("[0-9A-Fa-f]{6}")) return null;
            int v = Integer.parseInt(t, 16);
            return new float[]{((v >> 16) & 255) / 255f, ((v >> 8) & 255) / 255f, (v & 255) / 255f};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static void writeToConsole(String message) {
        if (ModClient.getHeadsUpDisplay() != null) ModClient.getHeadsUpDisplay().consoleOutput(message);
        else System.out.println("[WaypointBeam] " + message);
    }

}
