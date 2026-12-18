/*
 * Autorun Lock - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package autorunlock;

import com.wurmonline.client.console.ActionClass;
import com.wurmonline.client.game.NearTerrainDataBuffer;
import com.wurmonline.client.game.PlayerObj;
import com.wurmonline.client.game.World;
import com.wurmonline.client.renderer.PickData;
import com.wurmonline.client.renderer.cell.CreatureCellRenderable;
import com.wurmonline.client.renderer.gui.AutorunLockWindow;
import com.wurmonline.client.renderer.gui.HeadsUpDisplay;
import com.wurmonline.mesh.Tiles;
import com.wurmonline.shared.util.MovementChecker;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Everything the mod does once the game is running (kept apart from AutorunLockMod, see there).
 * Runs on the game's thread, from the end of the HUD's tick.
 *
 * Autorun and the heading are the player's own fields (PlayerObj.autoRun and xRotUsed), read and set here with
 * reflection: the game itself walks, so the server sees ordinary movement. Heading: 0 = north (-y), 90 = east (+x).
 */
public final class Autorun {

    static final Logger logger = AutorunLockMod.logger;
    private static final String[] POINTS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
    public static final String[] SLOPE_WAYS = {"both", "up", "down"};
    public static final String[] SLOPE_WAY_NAMES = {"Up and down", "Uphill only", "Downhill only"};

    public static final String[] JOINS = {"riding", "always", "off"};
    public static final String[] JOIN_NAMES = {"Riding and driving", "Always", "Off"};
    public static final String[] WATERS = {"auto", "land", "boat", "both"};
    public static final String[] WATER_NAMES = {"Automatic", "Land", "Boat", "Land and water"};

    private static Autorun instance;

    // settings (autorunlock.properties)
    private boolean enabled = true;
    private boolean lockDirection = true;
    private boolean snapToPoints = true;
    private boolean keepLine = true;
    private boolean mouseReaims = true;
    private boolean stopAtSlopes = true;
    private float maxSlope = 20f;
    private String slopeWay = "both";
    private int highwayRange = 20;
    private boolean compassInfo = true;
    private boolean avoidThorns = true;
    private boolean avoidTrees = false;
    private boolean stopAtGaps = true;
    private String slowJoins = "riding";
    private String waterMode = "auto";
    private boolean stopAtShallows = true;
    private boolean stopAtWater = true;
    private float wadeDepth = 0.5f;       // metres
    private float boatDepth = 0f;         // metres; 0 = what the game says for your boat
    private boolean stopOnArrival = true;
    private boolean warnWrongWay = true;
    private boolean warnBell = true;
    private final Map<String, String> webMaps = new HashMap<>();

    // the lock
    private boolean locked;
    private float heading;            // the locked heading
    private float lineX, lineY;       // a point on the line (metres)
    private float lastWritten = Float.NaN;
    private boolean turningByHand;
    private float lastSeen;
    private int restTicks;
    private boolean lastAutorun;

    // slopes
    private float stopX = Float.NaN, stopY;   // where a slope stopped autorun: no new stop within 2 tiles of it
    private float lastPx = Float.NaN, lastPy;
    private float moveDir = Float.NaN;
    private volatile String slopeNote = "";

    // bridges
    private final Taps taps = new Taps();
    private GameLand land;
    private int landTicks;
    private float speed;              // metres in the last tick
    private boolean bridgesFail;

    // where to, and the wrong-way warning
    private String goTo = "";
    private String goToName = "";
    private Deeds.Deed deed;          // null = a tile
    private int goX, goY;
    private String goServer = "";
    private boolean going, wasThere;
    private int match;
    private int wrongTicks, warnPause;

    // where you are
    private volatile String gps = "Tile : not in the game yet";
    private volatile String highwayNote = "Nearest highway : not known yet";
    private int lastTileX = Integer.MIN_VALUE, lastTileY;
    private Highways lastHighways;
    private int highwayTicks;

    private AutorunLockWindow window;
    private boolean tickWarned;

    // reflection
    private static Field autoRunField, xRotField, keysField, carrierField, checkerField, maxHeightField, maxDepthField;

    public static Autorun get() { return ensure(); }

    static Autorun ensure() {
        if (instance == null) {
            Autorun a = new Autorun();
            a.configure(AutorunLockMod.settings());
            instance = a;
        }
        return instance;
    }

    // ============================================================================ settings
    void configure(Properties p) {
        enabled = bool(p, "enabled", true);
        lockDirection = bool(p, "lockDirection", true);
        snapToPoints = bool(p, "snapToPoints", true);
        keepLine = bool(p, "keepLine", true);
        mouseReaims = bool(p, "mouseReaims", true);
        stopAtSlopes = bool(p, "stopAtSlopes", true);
        maxSlope = clamp(num(p, "maxSlope", 20f), 1f, 400f);
        slopeWay = slopeWayKey(p.getProperty("slopeWay", "both"));
        highwayRange = (int) clamp(num(p, "highwayRange", 20f), 1f, 2000f);
        compassInfo = bool(p, "compassInfo", true);
        avoidThorns = bool(p, "avoidThorns", true);
        avoidTrees = bool(p, "avoidTrees", false);
        stopAtGaps = bool(p, "stopAtGaps", true);
        slowJoins = oneOf(JOINS, p.getProperty("slowJoins"));
        waterMode = oneOf(WATERS, p.getProperty("waterMode"));
        stopAtShallows = bool(p, "stopAtShallows", true);
        stopAtWater = bool(p, "stopAtWater", true);
        wadeDepth = clamp(num(p, "wadeDepth", 0.5f), 0f, 100f);
        boatDepth = clamp(num(p, "boatDepth", 0f), 0f, 100f);
        stopOnArrival = bool(p, "stopOnArrival", true);
        warnWrongWay = bool(p, "warnWrongWay", true);
        warnBell = bool(p, "warnBell", true);
        webMaps.clear();
        for (String k : p.stringPropertyNames()) {
            if (k.startsWith("webMap.")) webMaps.put(k.substring(7).replace('_', ' '), p.getProperty(k).trim());
        }
        Highways.setOwnFolders(webMaps);
        lastTileX = Integer.MIN_VALUE;
    }

    private static boolean bool(Properties p, String k, boolean d) {
        String v = p.getProperty(k);
        return v == null ? d : Boolean.parseBoolean(v.trim());
    }

    private static float num(Properties p, String k, float d) {
        try { return Float.parseFloat(p.getProperty(k, Float.toString(d)).trim()); } catch (NumberFormatException e) { return d; }
    }

    private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }

    /** the entry of keys that s names, else the first */
    private static String oneOf(String[] keys, String s) {
        for (String k : keys) if (s != null && k.equalsIgnoreCase(s.trim())) return k;
        return keys[0];
    }

    static String slopeWayKey(String s) {
        String t = s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
        if (t.startsWith("up")) return "up";
        if (t.startsWith("down")) return "down";
        return "both";
    }

    /** a setting as text, as it is written in autorunlock.properties */
    public String get(String key) {
        switch (key) {
            case "enabled": return String.valueOf(enabled);
            case "lockDirection": return String.valueOf(lockDirection);
            case "snapToPoints": return String.valueOf(snapToPoints);
            case "keepLine": return String.valueOf(keepLine);
            case "mouseReaims": return String.valueOf(mouseReaims);
            case "stopAtSlopes": return String.valueOf(stopAtSlopes);
            case "maxSlope": return number(maxSlope);
            case "slopeWay": return slopeWay;
            case "highwayRange": return String.valueOf(highwayRange);
            case "compassInfo": return String.valueOf(compassInfo);
            case "avoidThorns": return String.valueOf(avoidThorns);
            case "avoidTrees": return String.valueOf(avoidTrees);
            case "stopAtGaps": return String.valueOf(stopAtGaps);
            case "slowJoins": return slowJoins;
            case "waterMode": return waterMode;
            case "stopAtShallows": return String.valueOf(stopAtShallows);
            case "boatDepth": return number(boatDepth);
            case "stopAtWater": return String.valueOf(stopAtWater);
            case "wadeDepth": return number(wadeDepth);
            case "stopOnArrival": return String.valueOf(stopOnArrival);
            case "warnWrongWay": return String.valueOf(warnWrongWay);
            case "warnBell": return String.valueOf(warnBell);
            case "goTo": return goTo;
            case "autorun": return String.valueOf(isAutorun());
            default: return "";
        }
    }

    /** changes a setting (not saved); null when fine, else the error in the style guide's form */
    public String set(String key, String value) {
        String v = value == null ? "" : value.trim();
        switch (key) {
            case "enabled": enabled = Boolean.parseBoolean(v); if (!enabled) unlock(); return null;
            case "lockDirection": lockDirection = Boolean.parseBoolean(v); if (!lockDirection) unlock(); return null;
            case "snapToPoints": snapToPoints = Boolean.parseBoolean(v); relock(); return null;
            case "keepLine": keepLine = Boolean.parseBoolean(v); relock(); return null;
            case "mouseReaims": mouseReaims = Boolean.parseBoolean(v); return null;
            case "stopAtSlopes": stopAtSlopes = Boolean.parseBoolean(v); stopX = Float.NaN; return null;
            case "compassInfo": compassInfo = Boolean.parseBoolean(v); return null;
            case "avoidThorns": avoidThorns = Boolean.parseBoolean(v); return null;
            case "avoidTrees": avoidTrees = Boolean.parseBoolean(v); return null;
            case "stopAtGaps": stopAtGaps = Boolean.parseBoolean(v); return null;
            case "slowJoins": slowJoins = oneOf(JOINS, v); return null;
            case "waterMode": waterMode = oneOf(WATERS, v); return null;
            case "stopAtShallows": stopAtShallows = Boolean.parseBoolean(v); return null;
            case "stopAtWater": stopAtWater = Boolean.parseBoolean(v); stopX = Float.NaN; return null;
            case "wadeDepth":
                try {
                    float f = Float.parseFloat(v);
                    if (!(f >= 0f && f <= 100f)) return "wadeDepth : " + v + " is out of range (0 to 100 metres; 0 = stop at any water)";
                    wadeDepth = f;
                    return null;
                } catch (NumberFormatException e) { return "wadeDepth : '" + v + "' is not a number (metres, e.g. 0.5; 0 = stop at any water)"; }
            case "stopOnArrival": stopOnArrival = Boolean.parseBoolean(v); return null;
            case "warnWrongWay": warnWrongWay = Boolean.parseBoolean(v); wrongTicks = 0; return null;
            case "warnBell": warnBell = Boolean.parseBoolean(v); return null;
            case "goTo": return setGoTo(v);
            case "boatDepth":
                try {
                    float f = Float.parseFloat(v);
                    if (!(f >= 0f && f <= 100f)) return "boatDepth : " + v + " is out of range (0 to 100 metres; 0 = what the game says for your boat)";
                    boatDepth = f;
                    return null;
                } catch (NumberFormatException e) { return "boatDepth : '" + v + "' is not a number (metres, e.g. 2; 0 = what the game says)"; }
            case "slopeWay": slopeWay = slopeWayKey(v); return null;
            case "autorun": return setAutorun(Boolean.parseBoolean(v));
            case "maxSlope":
                try {
                    float f = Float.parseFloat(v);
                    if (f < 1f || f > 400f) return "maxSlope : " + v + " is out of range (1 to 400 dirt)";
                    maxSlope = f;
                    return null;
                } catch (NumberFormatException e) { return "maxSlope : '" + v + "' is not a number (dirt, e.g. 20)"; }
            case "highwayRange":
                try {
                    int n = Integer.parseInt(v);
                    if (n < 1 || n > 2000) return "highwayRange : " + v + " is out of range (1 to 2000 tiles)";
                    highwayRange = n;
                    lastTileX = Integer.MIN_VALUE;
                    return null;
                } catch (NumberFormatException e) { return "highwayRange : '" + v + "' is not a whole number (tiles, e.g. 20)"; }
            default: return key + " : not a setting";
        }
    }

    private static final String[] KEYS = {"enabled", "lockDirection", "snapToPoints", "keepLine", "mouseReaims",
            "stopAtSlopes", "maxSlope", "slopeWay", "highwayRange", "compassInfo", "avoidThorns", "avoidTrees",
            "stopAtGaps", "slowJoins", "waterMode", "stopAtShallows", "boatDepth", "stopAtWater", "wadeDepth", "stopOnArrival", "warnWrongWay", "warnBell"};

    private static Path file() {
        Path p = Paths.get("mods", "autorunlock.properties");
        if (!Files.exists(p) && Files.exists(Paths.get("mods", "autorunlock.properties_disabled"))) return Paths.get("mods", "autorunlock.properties_disabled");
        return p;
    }

    /** writes the settings into autorunlock.properties: only those lines change, comments stay */
    public String save() {
        Path f = file();
        try {
            List<String> lines = Files.exists(f) ? new ArrayList<>(Files.readAllLines(f, StandardCharsets.UTF_8)) : new ArrayList<>();
            for (String k : KEYS) {
                Pattern p = Pattern.compile("\\s*" + Pattern.quote(k) + "\\s*[=:].*");
                boolean found = false;
                for (int i = 0; i < lines.size(); i++) {
                    if (!p.matcher(lines.get(i)).matches()) continue;
                    if (found) { lines.remove(i--); continue; }
                    lines.set(i, k + "=" + get(k));
                    found = true;
                }
                if (!found) lines.add(k + "=" + get(k));
            }
            Path tmp = Paths.get(f + ".part");
            Files.write(tmp, String.join("\r\n", lines).concat("\r\n").getBytes(StandardCharsets.UTF_8));
            Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            return "Saved in mods/" + f.getFileName();
        } catch (Exception e) {
            return "Could not save mods/" + f.getFileName() + " : " + e.getMessage();
        }
    }

    /** reads autorunlock.properties again (Reset in the window) */
    public String reload() {
        Path f = file();
        try {
            Properties p = new Properties();
            try (java.io.Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) { p.load(r); }
            configure(p);
            relock();
            return null;
        } catch (Exception e) {
            return "Could not read mods/" + f.getFileName() + " : " + e.getMessage();
        }
    }

    static String number(float f) {
        return f == Math.rint(f) ? String.valueOf((long) f) : String.valueOf(f);
    }

    // ============================================================================ hooks (from the game)
    /** after the game's HeadsUpDisplay.init: the window */
    public static void hudInit(Object hud) {
        try {
            Autorun a = ensure();
            a.window = AutorunLockWindow.attach((HeadsUpDisplay) hud);
        } catch (Throwable t) {
            logger.log(Level.WARNING, "Could not add the Autorun lock window", t);
        }
    }

    /** after every HUD tick */
    public static void hudTick() {
        Autorun a = instance;
        if (a == null) return;
        try { a.tick(); } catch (Throwable t) { if (!a.tickWarned) { a.tickWarned = true; logger.log(Level.WARNING, "Autorun lock tick", t); } }
    }

    /** after the compass's own mouse-over text (and bdew's compass mod's, when it is installed) */
    public static void compassPick(PickData pd) {
        Autorun a = instance;
        if (a == null || !a.compassInfo || pd == null) return;
        try {
            pd.addText(a.gps);
            pd.addText(a.highwayNote);
            pd.addText(a.autorunNote());
            if (a.going) pd.addText(a.goToNote());
        } catch (Throwable t) { /* never break the compass */ }
    }

    // ============================================================================ the tick
    private void tick() throws Exception {
        World world = org.gotti.wurmunlimited.modsupport.ModClient.getWorld();
        PlayerObj player = world == null ? null : world.getPlayer();
        if (player == null) return;
        if (autoRunField == null) findFields();

        float px = world.getPlayerPosX(), py = world.getPlayerPosY();
        boolean jumped = false;
        speed = 0f;
        if (!Float.isNaN(lastPx)) {
            float dx = px - lastPx, dy = py - lastPy;
            speed = (float) Math.hypot(dx, dy);
            if (speed >= 5f) { jumped = true; speed = 0f; moveDir = Float.NaN; }   // a teleport
            else if (speed > 0.02f) moveDir = (float) Math.toDegrees(Math.atan2(dx, -dy));
        }
        lastPx = px; lastPy = py;

        where(world, px, py);
        boolean arrived = arriving(world, px, py);

        boolean auto = autoRunField.getBoolean(player);
        boolean onFoot = carrierField == null || carrierField.get(player) == null;
        MovementChecker checker = checkerField == null ? null : (MovementChecker) checkerField.get(player);
        float rot = normalise(xRotField.getFloat(player));
        float dir = onFoot ? rot : checker != null ? normalise(checker.getVehicleRotation()) : moveDir;
        boolean surface = world.getPlayerLayer() >= 0;

        if (taps.active()) {
            // autorun is ours while tapping: anything else that changes it, or walking by hand, ends the tapping
            if (jumped || auto != taps.press() || !enabled || !surface || walkingByHand(player)) { endTaps(player); return; }
            if (arrived) { stop(player, "Autorun stopped : you are at " + goToName); return; }
            Ahead a = ahead(world, checker, px, py, dir);
            if (a == null) { endTaps(player); return; }
            if (gapNear(a)) { stop(player, GAP); return; }
            int t = taps.tick(px, py, speed, dir, a.join <= 13f ? a.join : Float.NaN);
            if (t == Taps.STUCK) { stop(player, "Autorun stopped : stuck at the bridge's join (steer a little and try again)"); return; }
            boolean run = t == Taps.DONE || taps.press();
            autoRunField.setBoolean(player, run);
            lastAutorun = run;
            return;
        }

        if (!auto) { if (lastAutorun) unlock(); lastAutorun = false; wrongTicks = 0; return; }
        if (!lastAutorun) { stopXIfFar(px, py); warnPause = 0; }
        lastAutorun = true;
        if (!enabled) return;
        if (!onFoot && !player.isCarrierController()) { unlock(); return; }   // a passenger: someone else steers

        if (arrived) { stop(player, "Autorun stopped : you are at " + goToName); return; }
        wrongWay(world, player, px, py);

        // on foot Boat counts as Land: you are not on one
        boolean boat = (waterMode.equals("boat") && !onFoot) || (waterMode.equals("auto") && player.isCommandingBoat());
        boolean swims = waterMode.equals("both") || (waterMode.equals("auto") && !onFoot && isCrocodile(player));
        if (boat) {
            if (stopAtShallows && surface && shallowAhead(world, player, px, py, dir)) return;
        } else {
            Ahead a = surface && !Float.isNaN(dir) ? ahead(world, checker, px, py, dir) : null;
            if (a != null) {
                if (gapNear(a)) { stop(player, GAP); return; }
                // three tiles before the join (and the way you still roll): let go, then tap over it
                if (a.join <= 12f + 6f * speed && (slowJoins.equals("always") || (slowJoins.equals("riding") && !onFoot))) {
                    taps.start(px, py, dir, a.join);
                    autoRunField.setBoolean(player, false);
                    lastAutorun = false;
                    unlock();
                    return;
                }
            }
            boolean offGround = (a != null && a.decks) || (checker != null && (checker.getBridgeId() > 0 || checker.getTargetGroundOffset() > 0));
            if (stopAtWater && !swims && surface && !offGround && deepAhead(world, player, px, py, dir, onFoot)) return;
            if (stopAtSlopes && !offGround && slopeAhead(world, px, py, dir, swims)) {
                autoRunField.setBoolean(player, false);
                unlock();
                lastAutorun = false;
                return;
            }
        }

        if (!lockDirection || !onFoot) { unlock(); return; }
        if (!locked) { lockAt(rot, px, py); }

        // turned by hand (mouse, turn keys, another mod)? then wait until it rests and lock there
        if (!Float.isNaN(lastWritten) && Math.abs(diff(rot, lastWritten)) > 0.05f) {
            if (mouseReaims) {
                if (!turningByHand) { turningByHand = true; restTicks = 0; lastSeen = rot; lastWritten = Float.NaN; return; }
            }
        }
        if (turningByHand) {
            if (Math.abs(diff(rot, lastSeen)) < 0.05f) restTicks++; else restTicks = 0;
            lastSeen = rot;
            if (restTicks < 3) return;
            turningByHand = false;
            lockAt(rot, px, py);
        }

        float want = heading;
        @SuppressWarnings("unchecked") Set<ActionClass> keys = keysField == null ? null : (Set<ActionClass>) keysField.get(player);
        boolean strafing = keys != null && (keys.contains(ActionClass.MOVE_LEFT) || keys.contains(ActionClass.MOVE_RIGHT));
        if (strafing || !keepLine) {
            lineX = px; lineY = py;   // the line moves with you
        } else {
            double r = Math.toRadians(heading);
            float off = (float) ((px - lineX) * Math.cos(r) + (py - lineY) * Math.sin(r));   // metres right of the line
            if (Math.abs(off) > 8f) { lineX = px; lineY = py; off = 0f; }               // pushed far off: a new line here
            want = heading - clamp(off * 12f, -25f, 25f);
        }
        if ((avoidThorns || avoidTrees) && !strafing) {
            float around = detour(world, px, py, want, rot);
            if (Float.isNaN(around)) {
                autoRunField.setBoolean(player, false);
                unlock();
                lastAutorun = false;
                say("Autorun stopped : " + (avoidTrees ? "thorn bushes or trees" : "thorn bushes") + " ahead with no way round");
                return;
            }
            detouring = around != want;
            want = around;
        } else detouring = false;
        float step = clamp(diff(want, rot) * 0.5f, -5f, 5f);
        float now = normalise(rot + step);
        if (Math.abs(diff(now, rot)) > 0.001f) xRotField.setFloat(player, now);
        lastWritten = now;
    }

    // ============================================================================ thorn bushes (and trees)
    private boolean detouring;
    private static final float LOOK = 8f;   // metres ahead that must be clear (two tiles)

    /** the heading to walk: want if its way is clear, else the nearest clear one (up to 80 degrees off); NaN if none */
    private float detour(World world, float px, float py, float want, float rot) {
        NearTerrainDataBuffer buf = world.getNearTerrainBuffer();
        if (buf == null || world.getPlayerLayer() < 0) return want;
        if (!blocked(buf, px, py, want)) return want;
        boolean leftFirst = diff(rot, want) < 0f;   // keep turning the way we already turn
        for (int a = 10; a <= 80; a += 10) {
            float first = normalise(want + (leftFirst ? -a : a)), second = normalise(want + (leftFirst ? a : -a));
            if (!blocked(buf, px, py, first)) return first;
            if (!blocked(buf, px, py, second)) return second;
        }
        return Float.NaN;
    }

    /** does a strip about a metre wide, LOOK metres along dir, cross a tile to keep off? (the tile you stand on is not counted) */
    private boolean blocked(NearTerrainDataBuffer buf, float px, float py, float dir) {
        double r = Math.toRadians(dir);
        float sx = (float) Math.sin(r), sy = (float) -Math.cos(r);
        int hereX = (int) Math.floor(px / 4f), hereY = (int) Math.floor(py / 4f);
        for (float d = 0.5f; d <= LOOK; d += 0.5f) {
            for (float side = -0.6f; side <= 0.61f; side += 0.6f) {
                float x = px + sx * d + sy * -side, y = py + sy * d + sx * side;
                int tx = (int) Math.floor(x / 4f), ty = (int) Math.floor(y / 4f);
                if (tx == hereX && ty == hereY) continue;
                if (avoidTile(buf, tx, ty)) return true;
            }
        }
        return false;
    }

    private boolean avoidTile(NearTerrainDataBuffer buf, int tx, int ty) {
        try {
            byte type = buf.getRawType(tx, ty);
            if (avoidThorns && isThorn(type)) return true;
            return avoidTrees && Tiles.isTree(type);
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean isThorn(byte type) {
        Tiles.Tile t = Tiles.getTile(type);
        return t == Tiles.Tile.TILE_BUSH_THORN || t == Tiles.Tile.TILE_MYCELIUM_BUSH_THORN || t == Tiles.Tile.TILE_ENCHANTED_BUSH_THORN;
    }

    // ============================================================================ bridges
    private static final String GAP = "Autorun stopped : open bridge section ahead";

    /** the bridges ahead, up to 8 tiles; null when they can't be read */
    private Ahead ahead(World world, MovementChecker checker, float px, float py, float dir) {
        if (bridgesFail || (!stopAtGaps && slowJoins.equals("off"))) return null;
        try {
            int tx = (int) Math.floor(px / 4f), ty = (int) Math.floor(py / 4f);
            if (land == null || --landTicks <= 0) { land = new GameLand(world, tx, ty, 16); landTicks = 12; }   // twice a second
            boolean bridge = checker != null && checker.getBridgeId() > 0;
            boolean floor = checker != null && checker.getTargetGroundOffset() > 0;
            return Ahead.look(land, px, py, world.getPlayerPosH(), bridge, floor, dir, 32f);
        } catch (Throwable t) {
            bridgesFail = true;
            say("Autorun lock : bridges can't be read, so it won't stop or slow down at them");
            logger.log(Level.WARNING, "Bridges", t);
            return null;
        }
    }

    /** one tile before the open section, with the way you still roll after letting go */
    private boolean gapNear(Ahead a) { return stopAtGaps && a.open <= 4.25f + 6f * speed; }

    private void stop(PlayerObj player, String why) throws IllegalAccessException {
        autoRunField.setBoolean(player, false);
        taps.stop();
        unlock();
        lastAutorun = false;
        say(why);
    }

    private void endTaps(PlayerObj player) throws IllegalAccessException {
        taps.stop();
        autoRunField.setBoolean(player, false);
        lastAutorun = false;
    }

    private static boolean walkingByHand(PlayerObj player) throws IllegalAccessException {
        Set<?> k = keysField == null ? null : (Set<?>) keysField.get(player);
        return k != null && (k.contains(ActionClass.MOVE_FORWARD) || k.contains(ActionClass.MOVE_BACK));
    }

    // ============================================================================ water
    private static boolean isCrocodile(PlayerObj player) {
        CreatureCellRenderable c = player.getCarrierCreature();
        if (c == null) return false;
        return (c.getHoverName() + " " + c.getModelName()).toLowerCase(Locale.ROOT).contains("croc");
    }

    /** on a boat: land or water less deep than the boat needs, ahead */
    private boolean shallowAhead(World world, PlayerObj player, float px, float py, float dir) throws IllegalAccessException {
        if (Float.isNaN(dir) || world.getNearTerrainBuffer() == null) return false;
        if (!Float.isNaN(stopX)) {
            if (Math.hypot(px - stopX, py - stopY) < 8f) return false;
            stopX = Float.NaN;
        }
        float limit = -boatNeeds(player);
        float[] depth = new float[1];
        float d = Ahead.shallow(groundOnly(world), px, py, dir, limit, 8f + 10f * speed, depth);
        if (Float.isNaN(d)) return false;
        stopX = px; stopY = py;
        stop(player, "Autorun stopped : " + (depth[0] > 0f ? "water only " + String.format(Locale.ROOT, "%.1f", depth[0]) + " m deep" : "land")
                + " ahead (your boat needs " + String.format(Locale.ROOT, "%.1f", -limit) + " m)");
        return true;
    }

    /** metres of water the boat needs: the setting, else what the server lets it over, else half a metre */
    private float boatNeeds(PlayerObj player) throws IllegalAccessException {
        if (boatDepth > 0f) return boatDepth;
        float highest = maxHeightField == null ? 0f : maxHeightField.getFloat(player);
        return highest < 0f ? -highest : 0.5f;
    }

    /** metres of water you may go into on foot or riding: the setting, and never more than your mount can */
    private float wades(PlayerObj player, boolean onFoot) throws IllegalAccessException {
        float lowest = onFoot || maxDepthField == null ? -2500f : maxDepthField.getFloat(player);
        return lowest < 0f ? Math.min(wadeDepth, -lowest) : wadeDepth;
    }

    /** the land as the game has it loaded round you (no web map), without bridges */
    private static Ahead.Land groundOnly(World world) {
        final NearTerrainDataBuffer buf = world.getNearTerrainBuffer();
        return new Ahead.Land() {
            @Override public float ground(float x, float y) { return Autorun.ground(buf, x, y); }
            @Override public Ahead.Deck deck(int tx, int ty, float h) { return null; }
            @Override public boolean floor(int tx, int ty, float h) { return false; }
        };
    }

    /** on foot or riding: water too deep ahead; stops one tile before it */
    private boolean deepAhead(World world, PlayerObj player, float px, float py, float dir, boolean onFoot) throws IllegalAccessException {
        if (Float.isNaN(dir) || world.getNearTerrainBuffer() == null) return false;
        if (!Float.isNaN(stopX)) {
            if (Math.hypot(px - stopX, py - stopY) < 8f) return false;   // started again here: you meant it
            stopX = Float.NaN;
        }
        float limit = wades(player, onFoot);
        float[] depth = new float[1];
        if (Float.isNaN(Ahead.deep(groundOnly(world), px, py, dir, limit, 4.5f + 6f * speed, depth))) return false;
        stopX = px; stopY = py;
        stop(player, "Autorun stopped : water " + String.format(Locale.ROOT, "%.1f", depth[0]) + " m deep ahead (stops above "
                + String.format(Locale.ROOT, "%.1f", limit) + " m)");
        return true;
    }

    /** what the water settings come to for how you travel now */
    public String waterNote() {
        World world = org.gotti.wurmunlimited.modsupport.ModClient.getWorld();
        PlayerObj player = world == null ? null : world.getPlayer();
        if (player == null) return "";
        try {
            if (autoRunField == null) findFields();
            boolean onFoot = carrierField == null || carrierField.get(player) == null;
            String now = "Now : " + (onFoot ? "on foot" : player.isCommandingBoat() ? "on a boat" : isCrocodile(player) ? "on a crocodile" : "riding or driving");
            if (!onFoot && (waterMode.equals("boat") || (waterMode.equals("auto") && player.isCommandingBoat())))
                return now + ", " + (stopAtShallows ? "stops before water under " + String.format(Locale.ROOT, "%.1f", boatNeeds(player)) + " m" : "no stops for shallows");
            if (waterMode.equals("both") || (waterMode.equals("auto") && !onFoot && isCrocodile(player))) return now + ", goes over land and water";
            return now + ", " + (stopAtWater ? "stops before water over " + String.format(Locale.ROOT, "%.1f", wades(player, onFoot)) + " m" : "no stops for water");
        } catch (Exception e) { return ""; }
    }

    // ============================================================================ where to
    /** a deed's name (or part of it), a tile as x, y, or nothing for nowhere; null when fine, else what is wrong */
    private String setGoTo(String text) {
        World world = org.gotti.wurmunlimited.modsupport.ModClient.getWorld();
        if (text.isEmpty()) { clearGoTo(); return null; }
        if (world == null || world.getPlayer() == null) return "goTo : not in the game yet";
        String server = server(world);
        float tx = world.getPlayerPosX() / 4f, ty = world.getPlayerPosY() / 4f;
        java.util.regex.Matcher m = Pattern.compile("(\\d{1,5})\\s*[, ]\\s*(\\d{1,5})").matcher(text);
        if (m.matches()) {
            deed = null;
            goX = Integer.parseInt(m.group(1));
            goY = Integer.parseInt(m.group(2));
            goToName = "tile " + goX + ", " + goY;
            match = 0;
        } else {
            List<Deeds.Deed> all = Deeds.forServer(server);
            if (all.isEmpty()) return "goTo : no deeds yet (" + Deeds.status() + ")";
            List<Deeds.Deed> found = Deeds.find(all, text, tx, ty);
            if (found.isEmpty()) return "goTo : no deed with '" + text + "' in its name (or type a tile as x, y)";
            match = text.equalsIgnoreCase(goTo) && going ? (match + 1) % found.size() : 0;   // the same name again: the next deed
            deed = found.get(match);
            goX = deed.x;
            goY = deed.y;
            goToName = deed.name + (found.size() > 1 ? " (" + (match + 1) + " of " + found.size() + ")" : "");
        }
        goTo = text;
        goServer = server;
        going = true;
        wasThere = there((int) Math.floor(tx), (int) Math.floor(ty));
        wrongTicks = 0;
        warnPause = 0;
        return null;
    }

    private void clearGoTo() { going = false; deed = null; goTo = ""; goToName = ""; wrongTicks = 0; }

    private boolean there(int tx, int ty) { return deed != null ? deed.contains(tx, ty) : Math.hypot(tx - goX, ty - goY) < 2; }

    /** true on the tick you come to where you are going */
    private boolean arriving(World world, float px, float py) {
        String server = server(world);
        Deeds.forServer(server);   // keeps the list loaded
        if (!going) return false;
        if (!server.equals(goServer)) { if (!server.isEmpty()) clearGoTo(); return false; }
        boolean now = there((int) Math.floor(px / 4f), (int) Math.floor(py / 4f)), came = now && !wasThere;
        wasThere = now;
        return came && stopOnArrival;
    }

    private float goToDirection(float px, float py) {
        double dx = goX + 0.5 - px / 4f, dy = goY + 0.5 - py / 4f;
        return (float) Math.toDegrees(Math.atan2(dx, -dy));
    }

    /**
     * Running the wrong way? Told with a text and a bell, never by turning you. The way is the one to this mod's own
     * Go to, or else the one Waypoint Beam shows.
     */
    private void wrongWay(World world, PlayerObj player, float px, float py) {
        if (warnPause > 0) warnPause--;
        if (!warnWrongWay || Float.isNaN(moveDir) || speed < 0.02f) return;
        float way = going ? (wasThere ? Float.NaN : goToDirection(px, py)) : BeamRoute.direction(px / 4f, py / 4f, 6);
        // a planned way is followed closely; a straight line to a deed is not, as roads wind
        float most = going ? 100f : 75f;
        if (Float.isNaN(way) || Math.abs(diff(moveDir, way)) <= most) { wrongTicks = 0; return; }
        if (++wrongTicks < (going ? 72 : 36) || warnPause > 0) return;   // 3 or 1.5 seconds
        warnPause = 240;                                                 // again after 10 seconds
        String text = "Wrong way! You are running " + point(moveDir) + ", " + (going ? goToName + " is " : "the way goes ") + point(way);
        HeadsUpDisplay hud = world.getHud();
        hud.consoleOutput(text);
        hud.addOnscreenMessage(text, 1f, 0.2f, 0.2f, (byte) 1);
        if (warnBell) {
            try { world.getSoundEngine().play("sound.bell.handbell", player.getPos(), 1f, 5f, 1f, true, false); }
            catch (Throwable t) { warnBell = false; logger.log(Level.WARNING, "Warning bell", t); }
        }
    }

    public String goToNote() {
        if (!going) return "Go to : nowhere (type a deed's name, or a tile as x, y)";
        if (wasThere) return "Go to : " + goToName + " - you are there";
        double d = Math.hypot(goX + 0.5 - lastPx / 4f, goY + 0.5 - lastPy / 4f);
        return "Go to : " + goToName + " at " + goX + ", " + goY + " - " + Math.round(d) + " tiles " + point(goToDirection(lastPx, lastPy));
    }

    public boolean isGoing() { return going; }
    public String deedStatus() { return Deeds.status(); }

    private void lockAt(float rot, float px, float py) {
        heading = snapToPoints ? normalise(Math.round(rot / 45f) * 45f) : rot;
        lineX = px;
        lineY = py;
        locked = true;
        turningByHand = false;
        lastWritten = Float.NaN;
    }

    private void unlock() {
        locked = false;
        turningByHand = false;
        lastWritten = Float.NaN;
    }

    /** a setting changed: the next tick locks again with it */
    private void relock() { if (locked) unlock(); }

    private void stopXIfFar(float px, float py) {
        if (!Float.isNaN(stopX) && Math.hypot(px - stopX, py - stopY) > 8f) stopX = Float.NaN;
    }

    /**
     * Is the land ahead steeper than maxSlope? Slope in dirt per tile (a tile is 4 metres, a dirt 0.1 m), from the
     * ground heights the game keeps around you, half a tile and a whole tile ahead. Surface only (not in caves,
     * not on water; a swimming mount goes from water to land, with the water's surface as level). After a stop, autorun started again within 2 tiles of that spot is left alone: you meant it.
     */
    private boolean slopeAhead(World world, float px, float py, float dir, boolean swims) {
        if (Float.isNaN(dir) || world.getPlayerLayer() < 0) { slopeNote = ""; return false; }
        if (!Float.isNaN(stopX)) {
            if (Math.hypot(px - stopX, py - stopY) < 8f) return false;
            stopX = Float.NaN;
        }
        NearTerrainDataBuffer buf = world.getNearTerrainBuffer();
        if (buf == null) return false;
        double r = Math.toRadians(dir);
        float sx = (float) Math.sin(r), sy = (float) -Math.cos(r);
        float h0 = ground(buf, px, py);
        if (swims) h0 = Math.max(0f, h0);
        if (h0 < 0f) return false;   // in water
        float worst = 0f;
        for (float d : new float[]{2f, 4f}) {
            float h = ground(buf, px + sx * d, py + sy * d);
            if (swims) h = Math.max(0f, h);
            if (h < 0f) break;
            float slope = (h - h0) / d * 4f * 10f;   // dirt per tile, + uphill
            if ("up".equals(slopeWay) && slope < 0f) continue;
            if ("down".equals(slopeWay) && slope > 0f) continue;
            if (Math.abs(slope) > Math.abs(worst)) worst = slope;
        }
        if (Math.abs(worst) <= maxSlope) return false;
        stopX = px; stopY = py;
        slopeNote = "Autorun stopped : " + (worst > 0 ? "uphill" : "downhill") + " slope of " + Math.round(Math.abs(worst))
                + " ahead (stops above " + number(maxSlope) + ")";
        say(slopeNote);
        return true;
    }

    /** ground height (metres) at a point, from the four corners of its tile */
    static float ground(NearTerrainDataBuffer buf, float x, float y) {
        float tx = x / 4f, ty = y / 4f;
        int ix = (int) Math.floor(tx), iy = (int) Math.floor(ty);
        float fx = tx - ix, fy = ty - iy;
        float a = buf.getHeight(ix, iy), b = buf.getHeight(ix + 1, iy), c = buf.getHeight(ix, iy + 1), d = buf.getHeight(ix + 1, iy + 1);
        return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy;
    }

    // ============================================================================ where you are
    private void where(World world, float px, float py) {
        int tx = (int) Math.floor(px / 4f), ty = (int) Math.floor(py / 4f);
        float rot = world.getPlayerRotX();
        gps = "Tile : " + tx + ", " + ty + (world.getPlayerLayer() < 0 ? " (cave)" : "") + "   Facing : " + point(rot) + " (" + Math.round(normalise(rot)) + ")";

        Highways h = Highways.forServer(server(world));
        if (h == null) {
            highwayNote = "Nearest highway : " + Highways.status().replace("highways : ", "");
            lastHighways = null;
            return;
        }
        // once per tile walked (and now and then, for changed settings)
        if (h == lastHighways && tx == lastTileX && ty == lastTileY && ++highwayTicks < 50) return;
        highwayTicks = 0;
        lastHighways = h;
        lastTileX = tx;
        lastTileY = ty;
        int[] n = h.nearest(px / 4f, py / 4f);
        if (n == null) { highwayNote = "Nearest highway : none on this server's web map"; return; }
        float dist = n[2] / 100f;
        if (n[0] == tx && n[1] == ty) { highwayNote = "Nearest highway : you are on one (tile " + tx + ", " + ty + ")"; return; }
        if (dist > highwayRange) { highwayNote = "Nearest highway : none within " + highwayRange + " tiles"; return; }
        float dir = (float) Math.toDegrees(Math.atan2(n[0] + 0.5f - px / 4f, -(n[1] + 0.5f - py / 4f)));
        highwayNote = "Nearest highway : tile " + n[0] + ", " + n[1] + " - " + Math.round(dist) + (Math.round(dist) == 1 ? " tile " : " tiles ") + point(dir);
    }

    private static String server(World world) {
        try { String s = world.getServerName(); return s == null ? "" : s.trim(); } catch (Throwable t) { return ""; }
    }

    public void reloadHighways() { Highways.reload(); Deeds.reload(); lastTileX = Integer.MIN_VALUE; lastHighways = null; }

    // ============================================================================ for the window and console
    public String gps() { return gps; }
    public String highwayNote() { return highwayNote; }
    public String highwayStatus() { return Highways.status(); }
    public String slopeNote() { return slopeNote; }

    public boolean isAutorun() {
        try {
            World w = org.gotti.wurmunlimited.modsupport.ModClient.getWorld();
            PlayerObj p = w == null ? null : w.getPlayer();
            if (p == null) return false;
            if (autoRunField == null) findFields();
            return taps.active() || autoRunField.getBoolean(p);
        } catch (Throwable t) { return false; }
    }

    /** autorun on or off, as the autorun key does */
    public String setAutorun(boolean on) {
        try {
            World w = org.gotti.wurmunlimited.modsupport.ModClient.getWorld();
            PlayerObj p = w == null ? null : w.getPlayer();
            if (p == null) return "autorun : not in the game yet";
            if (autoRunField == null) findFields();
            if (on && taps.active()) return null;
            taps.stop();
            autoRunField.setBoolean(p, on);
            if (!on) unlock();
            return null;
        } catch (Throwable t) {
            return "autorun : could not be changed (" + t + ")";
        }
    }

    public String autorunNote() {
        if (!isAutorun()) return "Autorun : off" + (slopeNote.isEmpty() ? "" : " - " + slopeNote.replace("Autorun stopped : ", "stopped by a "));
        if (!enabled) return "Autorun : on (Autorun lock is switched off)";
        if (taps.active()) return "Autorun : on, slowly over the bridge's join";
        if (!lockDirection) return "Autorun : on, direction free";
        if (turningByHand) return "Autorun : on, turning by hand";
        if (!locked) return "Autorun : on (riding or steering: direction free)";
        return "Autorun : on, locked to " + point(heading) + " (" + Math.round(heading) + ")" + (keepLine ? " on a line" : "")
                + (detouring ? ", going round " + (avoidTrees ? "thorns / trees" : "thorn bushes") : "");
    }

    private static void findFields() throws Exception {
        autoRunField = PlayerObj.class.getDeclaredField("autoRun");
        autoRunField.setAccessible(true);
        xRotField = PlayerObj.class.getDeclaredField("xRotUsed");
        xRotField.setAccessible(true);
        try { keysField = PlayerObj.class.getDeclaredField("keys"); keysField.setAccessible(true); } catch (Throwable t) { keysField = null; }
        try { carrierField = PlayerObj.class.getDeclaredField("carrierCreature"); carrierField.setAccessible(true); } catch (Throwable t) { carrierField = null; }
        try { checkerField = PlayerObj.class.getDeclaredField("movementChecker"); checkerField.setAccessible(true); } catch (Throwable t) { checkerField = null; }
        try { maxHeightField = PlayerObj.class.getDeclaredField("maxHeight"); maxHeightField.setAccessible(true); } catch (Throwable t) { maxHeightField = null; }
        try { maxDepthField = PlayerObj.class.getDeclaredField("maxDepth"); maxDepthField.setAccessible(true); } catch (Throwable t) { maxDepthField = null; }
    }

    static float normalise(float deg) {
        float d = deg % 360f;
        return d < 0 ? d + 360f : d;
    }

    /** b to a the short way round, -180 to 180 */
    static float diff(float a, float b) {
        float d = (a - b) % 360f;
        if (d > 180f) d -= 360f;
        if (d < -180f) d += 360f;
        return d;
    }

    static String point(float deg) { return POINTS[Math.round(normalise(deg) / 45f) & 7]; }

    // ============================================================================ console
    /** console input: true when it was one of this mod's commands (arl or autorunlock) */
    public static boolean consoleInput(String input) {
        if (input == null) return false;
        String[] parts = input.trim().split("\\s+");
        if (parts.length == 0) return false;
        String c0 = parts[0].toLowerCase(Locale.ROOT);
        if (!c0.equals("arl") && !c0.equals("autorunlock")) return false;
        Autorun a = ensure();
        String cmd = parts.length > 1 ? parts[1].toLowerCase(Locale.ROOT) : "";
        String arg = parts.length > 2 ? parts[2].toLowerCase(Locale.ROOT) : "";
        switch (cmd) {
            case "gui": case "window": case "options":
                if (a.window != null) a.window.toggle(); else say("Autorun lock window : not ready (log in first)");
                return true;
            case "on": case "off": {
                String err = a.setAutorun(cmd.equals("on"));
                say(err != null ? err : "autorun : " + cmd);
                return true;
            }
            case "toggle": {
                boolean on = !a.isAutorun();
                String err = a.setAutorun(on);
                say(err != null ? err : "autorun : " + (on ? "on" : "off"));
                return true;
            }
            case "lock": case "slopes": case "snap": case "line": case "thorns": case "trees": {
                String key = cmd.equals("lock") ? "lockDirection" : cmd.equals("slopes") ? "stopAtSlopes" : cmd.equals("snap") ? "snapToPoints"
                        : cmd.equals("thorns") ? "avoidThorns" : cmd.equals("trees") ? "avoidTrees" : "keepLine";
                if (!arg.equals("on") && !arg.equals("off")) { say(key + " : " + (Boolean.parseBoolean(a.get(key)) ? "on" : "off") + " (arl " + cmd + " on / off)"); return true; }
                a.set(key, String.valueOf(arg.equals("on")));
                say(key + " : " + arg + " (not saved yet)");
                return true;
            }
            case "slope": {
                if (arg.isEmpty()) { say("maxSlope : " + a.get("maxSlope") + " (arl slope <dirt>)"); return true; }
                String err = a.set("maxSlope", arg);
                say(err != null ? err : "maxSlope : " + a.get("maxSlope") + " (not saved yet)");
                return true;
            }
            case "range": {
                if (arg.isEmpty()) { say("highwayRange : " + a.get("highwayRange") + " (arl range <tiles>)"); return true; }
                String err = a.set("highwayRange", arg);
                say(err != null ? err : "highwayRange : " + a.get("highwayRange") + " (not saved yet)");
                return true;
            }
            case "gaps": case "warn": case "bell": case "shallows": case "stopwater": {
                String key = cmd.equals("gaps") ? "stopAtGaps" : cmd.equals("warn") ? "warnWrongWay" : cmd.equals("bell") ? "warnBell" : cmd.equals("stopwater") ? "stopAtWater" : "stopAtShallows";
                if (!arg.equals("on") && !arg.equals("off")) { say(key + " : " + (Boolean.parseBoolean(a.get(key)) ? "on" : "off") + " (arl " + cmd + " on / off)"); return true; }
                a.set(key, String.valueOf(arg.equals("on")));
                say(key + " : " + arg + " (not saved yet)");
                return true;
            }
            case "joins": case "water": {
                String key = cmd.equals("joins") ? "slowJoins" : "waterMode";
                String[] can = cmd.equals("joins") ? JOINS : WATERS;
                if (!java.util.Arrays.asList(can).contains(arg)) { say(key + " : " + a.get(key) + " (arl " + cmd + " " + String.join(" / ", can) + ")"); return true; }
                a.set(key, arg);
                say(key + " : " + arg + " (not saved yet)");
                return true;
            }
            case "goto": {
                if (arg.isEmpty()) { say(a.goToNote()); return true; }
                String to = input.trim().split("\\s+", 3)[2];
                String err = a.set("goTo", to.equalsIgnoreCase("off") ? "" : to);
                say(err != null ? err : a.goToNote());
                return true;
            }
            case "save": say(a.save()); return true;
            case "where": case "": case "status":
                say(a.gps);
                say(a.highwayNote);
                say(a.autorunNote());
                if (cmd.isEmpty()) say("arl gui | on | off | toggle | lock on/off | snap on/off | line on/off | slopes on/off | thorns on/off | trees on/off | slope <dirt> | range <tiles> | gaps on/off | joins riding/always/off | water auto/land/boat/both | shallows on/off | stopwater on/off | goto <deed or x, y> | goto off | warn on/off | bell on/off | where | save");
                return true;
            default:
                say("arl gui | on | off | toggle | lock on/off | snap on/off | line on/off | slopes on/off | thorns on/off | trees on/off | slope <dirt> | range <tiles> | gaps on/off | joins riding/always/off | water auto/land/boat/both | shallows on/off | stopwater on/off | goto <deed or x, y> | goto off | warn on/off | bell on/off | where | save");
                return true;
        }
    }

    static void say(String message) {
        try {
            HeadsUpDisplay hud = org.gotti.wurmunlimited.modsupport.ModClient.getHeadsUpDisplay();
            if (hud != null) {
                hud.consoleOutput(message);
                if (message.startsWith("Autorun stopped")) hud.addOnscreenMessage(message, 1f, 0.6f, 0.2f, (byte) 1);
                return;
            }
        } catch (Throwable t) { /* fall through */ }
        System.out.println("[AutorunLock] " + message);
    }
}
