/*
 * Waypoint Beam - a client mod for Wurm Unlimited.
 *
 * Original mod maker: Meredit (Locath on Discord), who plays Delulu on Sklotopolis Infinity 6.
 * Meredit wrote the original Waypoint Beam 1.0 (the waypoint console command and the beam on a tile).
 * Version 2.0 to 2.4 changes by Axeblade (axeblade346 on the Sklotopolis forums): the options window,
 * the Altar of Three / Bone Altar / custom colour beams, the direction arrow, navigation and saved places.
 */
package com.wurmonline.client.renderer.gui;

import com.wurmonline.client.options.Options;
import com.wurmonline.client.renderer.backend.Queue;
import com.wurmonline.client.resources.textures.ResourceTexture;
import com.wurmonline.client.resources.textures.ResourceTextureLoader;
import com.wurmonline.client.settings.SavePosManager;
import net.encode.waypointbeam.Places;
import net.encode.waypointbeam.Waypoints;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * "Waypoint beam" window (Options menu; console: waypoint gui): set the waypoint by tile or where you
 * stand, pick the beam (Altar of Three, Bone Altar, a colour of your own, rift, Christmas lights) and
 * the green direction arrow. Same look as the Live map options window: coloured text that wraps.
 * Lives in the game's gui package because the game's window parts are only visible from there.
 */
public final class WaypointBeamWindow extends WWindow {

    private static final String TITLE = "Waypoint beam";
    private static final float[] GOLD = {0.85f, 0.71f, 0.42f};
    private static final float[] GREY = {0.66f, 0.6f, 0.49f};
    private static final float[] OK = {0f, 1f, 0f}, BAD = {1f, 0f, 0f};   // green #00FF00, red #FF0000

    /** the text of each text box and drop-down, as it is (or will be) in WaypointBeam.properties */
    private final Map<String, String> vals = new LinkedHashMap<>();
    private final HeadsUpDisplay hud;
    private final Grid grid;
    private final List<Runnable> syncs = new ArrayList<>();   // put vals back into the controls
    private final List<String[]> fieldKeys = new ArrayList<>();
    private final List<WurmInputField> fieldBoxes = new ArrayList<>();
    private String message = "Type a tile and press Set waypoint (or Enter), or press Here.";
    private float[] messageColour = GREY;
    private String lastPlace = "";
    private boolean ready, enforcing;

    private void say(String text, float[] colour) { message = text; messageColour = colour; }

    private static Waypoints mod() { return Waypoints.get(); }

    public static WaypointBeamWindow attach(HeadsUpDisplay h) throws Exception {
        MainMenu mainMenu = (MainMenu) field(h, "mainMenu");
        @SuppressWarnings("unchecked") List<WurmComponent> list = (List<WurmComponent>) field(h, "components");
        SavePosManager savePos = (SavePosManager) field(h, "savePosManager");
        for (java.util.Map.Entry<WButton, WurmComponent> e : mainMenu.getMenuSet()) if (e.getValue() instanceof WaypointBeamWindow) return (WaypointBeamWindow) e.getValue();
        WaypointBeamWindow w = new WaypointBeamWindow(h);
        mainMenu.registerComponent(TITLE, w);
        // not opened here: the game opens it at login only if it was open when you last logged out (saved with its position)
        savePos.registerAndRefresh(w, "waypointbeam");
        w.enforceMinimum();
        return w;
    }

    private static Object field(Object o, String name) throws Exception {
        Class<?> c = o.getClass();
        while (c != null) {
            try { Field f = c.getDeclaredField(name); f.setAccessible(true); return f.get(o); }
            catch (NoSuchFieldException e) { c = c.getSuperclass(); }
        }
        throw new NoSuchFieldException(name);
    }

    private WaypointBeamWindow(HeadsUpDisplay hud) {
        super(TITLE, true);
        this.hud = hud;
        setTitle(TITLE);
        resizable = true;
        closeable = true;
        load();
        grid = new Grid(hud);
        build();
        grid.done();
        setInitialSize(grid.minWidth() + 16, grid.neededHeight(grid.minWidth()) + 37, false);
        setComponent(grid);
        ready = true;
        enforceMinimum();
        layout();
    }

    public void toggle() { hud.toggleComponent(this); }

    private void enforceMinimum() {
        if (!ready || enforcing) return;
        int w = Math.max(width, Math.min(SCREEN_WIDTH, grid.minWidth() + 8));
        int h = minimized ? height : Math.min(SCREEN_HEIGHT, grid.neededHeight(w - 16) + 37);
        if (w != width || h != height) {
            enforcing = true;
            try { setLocation(x, y, w, h); } finally { enforcing = false; }
        }
    }

    /** the window is always as tall as its text needs: more lines when narrow, fewer when wide */
    private void fitHeight() {
        if (ready && !minimized && grid.width >= 20 && grid.neededHeight(grid.width) + 37 != height) enforceMinimum();
    }

    @Override
    void componentResized() { enforceMinimum(); super.componentResized(); }

    @Override
    public void closePressed() { grid.cancelEditing(); hud.toggleComponent(this); }

    // =========================================================================== the controls
    private void build() {
        Grid g = grid;
        g.col(0).header("Waypoint");
        g.row().label("Tile X").field("x", 7, "The tile's x (west to east), as on the map or a deed list");
        g.row().label("Tile Y").field("y", 7, "The tile's y (north to south)");
        g.row().label("Height").field("h", 7, "Metres; leave empty for on the ground");
        g.row().label("Name").field("name", 24, "A name for this place (empty = Tile x, y); Enter renames the waypoint");
        g.row().button("Set waypoint", "Put the beam on the tile above, and point the green arrow at it", this::place)
                .button("Here", "Put the beam on the tile you stand on", () -> {
                    String err = mod().placeHere();
                    if (err != null) say(err, BAD); else { sync(); say("Waypoint : here (not saved yet)", OK); }
                })
                .button("Map waypoint", "Go to the waypoint set on SkloGraphics' map (orange pin); the way follows it when you move it", () -> {
                    String err = mod().goToPin();
                    if (err != null) say(err, BAD); else { sync(); say("navigate : on, to the map waypoint", OK); }
                });
        g.row().button("Show direction", "The green arrow points at the waypoint again", () -> {
                    if (!mod().isPlaced()) { say("Waypoint : none yet (type a tile and Set, or Here)", BAD); return; }
                    mod().showArrow();
                    say("directionArrow : pointing at the waypoint", OK);
                })
                .button("Clear", "Take the beam away (Show beam On brings it back)", () -> { mod().clear(); say("enabled : off (not saved yet)", OK); });
        g.row().liveColour(() -> mod().status(), () -> mod().beamColour());
        onOff("Show beam", "enabled", "Off hides the beam and keeps the waypoint");
        onOff("Show at login", "showByDefault", "Draw the saved waypoint when you log in");

        g.header("Beam");
        g.row().label("Beam").dropdown("beam", Waypoints.BEAMS, Waypoints.BEAM_NAMES,
                "Altar of Three : white light. Bone Altar : dark beam. Custom colour : the altar beam in your colour");
        g.row().colourLabel("Custom colour", () -> {
            float[] c = Waypoints.parseColour(vals.get("colour"));
            return c != null ? c : new float[]{1f, 1f, 1f};
        }).field("colour", 9, "#HEX_Colour, HEX_Colour or R,G,B, e.g. #00FFAA, 00FFAA or 0,255,170. Used when Beam is Custom colour; it glows, so bright colours show best");
        g.row().label("Names within").field("labelTiles", 4, "Beams this many tiles from you or nearer show their name and distance (0 = no names; 100 by default)");
        onOff("Arrow when placed", "directionArrow", "The green construction arrow floats beside you and points at a new waypoint");
        g.row().label("Arrow seconds").field("arrowSeconds", 4, "How long the arrow stays: 1 to 120 seconds (10 by default)");

        g.col(1).header("Take me home");
        onOff("Navigate", "navigate", "Red arrows on the ground (or the water) show the way to the waypoint");
        g.row().label("Travel").dropdown("travelBy", new String[]{"auto", "land", "boat", "crocodile"},
                new String[]{"Automatic", "Over land", "By boat", "Crocodile"}, "Automatic : the game says what you are on");
        onOff("Use highways", "useHighways", "Go along the server's highways as far as they help (from the server's web map)");
        onOff("Bridge warnings", "bridgeWarnings", "A flashing SLOW DOWN, BRIDGE AHEAD when the way reaches a bridge (red and green when the bridge has sections missing)");
        onOff("Go around fences", "avoidFences", "Fences and walls block the way; gates you may open, and open ones, let it through (from the game's own list, like the Road Planner mod)");
        onOff("Go around thorns", "avoidThorns", "Never through thorn bushes (they hurt, and a few can kill): the game knows the bushes about 120 tiles around you");
        onOff("Go around water", "avoidWater", "Over land, water costs ten times as much to cross (shallow water under a metre: two and a half). Not used on a boat or a crocodile");
        onOff("Look far ahead", "farSlopes", "Look further than the 120 tiles the game knows in detail, and go around mountains (from the server's web map, or the game's distant view)");
        onOff("Go around deeds", "avoidDeeds", "Deeds cost three times as much to cross, so the way goes around them when that is not much longer");
        g.row().label("Go to a deed's").dropdown("deedStop", new String[]{"token", "side", "highway"},
                new String[]{"Token", "Nearest side", "Highway in"}, "Where Go on a deed leads to : its token, the middle of its side nearest to you, or where a highway comes into it (the nearest side if none does)");
        g.row().label("Highway cost %").field("highwayCost", 4, "A highway tile counts as this much of a tile off the road: 75 (default) takes a highway when it is at most a third longer; 100 = only the shortest way; 50 = up to twice as long");
        g.row().label("Max slope").field("maxSlope", 4, "The steepest tile the way may cross, in dirt (20 by default); highways are always fine");
        g.row().label("Plan every").field("replanTiles", 4, "Plan the way again after you walk this many tiles (20 by default)");
        g.row().label("Arrows ahead").field("arrowsAhead", 4, "How many tiles of the way the red arrows cover: 6 to 200 (45 by default)");
        g.row().label("Arrow height (m)").field("arrowHeight", 4, "How high the red arrows float above the ground or water, in metres: 0 to 5 (0.5 by default; you are about 1.8 tall). Enter shows it at once");
        g.row().button("Plan now", "Plan the way again from where you stand", () -> { mod().replanNow(); say("Route : planning again", OK); })
                .button("Refresh web map", "Download the server's deeds, highways and map picture again now", () -> { mod().refreshWebMap(true); say("web map : downloading again", OK); });

        g.header("Web map of this server");
        g.row().label("Map page").field("webMap", 18, "The address of the server's web map (empty = found by itself on Sklotopolis). Its deeds, roads and picture are looked for there. Press Enter");
        g.row().label("Deeds file").field("deeds", 18, "Only when the deeds are not found by themselves: the address of the deeds file (deeds.json, config.json, villages.json ...) or a file on your computer");
        g.row().label("Map picture").field("mapImage", 18, "Only when the picture is not found by itself: the address of the full flat map, or of its first tile (.../0.0.png). Choose a level with at least 1 pixel for each game tile");
        g.row().label("Picture is").dropdown("mapType", new String[]{"auto", "full", "tiles"},
                new String[]{"Automatic", "One full map", "Tiles from 0.0"}, "Automatic : an address that ends in two zeros (0.0.png, 0-0.png, 0/0.png) is the first tile");
        g.row().label("Check again every").field("webRecheckHours", 4, "Hours between downloads of the web map's files (1 to 168). The last good copies are kept in mods/WaypointBeam/webmaps and used when the web map is offline").label("hours");

        g.col(2);
        places(g);

        g.footer().liveColour(() -> mod().navStatus(), () -> mod().get("navigate").equals("true") ? new float[]{1f, 0.45f, 0.35f} : GREY);
        g.footer().live(() -> mod().highwayStatus(), GREY);
        g.footer().button("Apply", "Use what is typed in the text boxes", () -> { if (applyFields()) say("Text boxes applied (not saved yet)", OK); })
                .button("Save to WaypointBeam.properties", "Apply, then keep these settings for next login", this::save)
                .button("Reset", "Go back to what is saved in WaypointBeam.properties", this::reset);
        g.footer().liveColour(() -> message, () -> messageColour);
    }

    // =========================================================================== remembered places
    private static final int SLOTS = 8;
    private static final int FAVOURITES = 0, RECENT = 1, DEEDS = 2;
    private int view = FAVOURITES;
    private int page;
    private String find = "";
    private List<Places.Place> shown = new ArrayList<>();
    private long shownAt;

    /** the places of the chosen list with the Find text in their name; made again twice a second */
    private List<Places.Place> shown() {
        long now = System.currentTimeMillis();
        if (now - shownAt < 500) return shown;
        shownAt = now;
        if (view == DEEDS) { shown = mod().deeds(find); return shown; }
        List<Places.Place> all = view == FAVOURITES ? Places.favourites() : Places.list();
        String f = find.toLowerCase(Locale.ROOT);
        if (!f.isEmpty()) all.removeIf(p -> !p.name.toLowerCase(Locale.ROOT).contains(f));
        shown = all;
        return shown;
    }

    private void show(int v) { view = v; page = 0; shownAt = 0; }

    private int pages() { return Math.max(1, (shown().size() + SLOTS - 1) / SLOTS); }

    private Places.Place slot(int i) {
        List<Places.Place> l = shown();
        if (page >= pages()) page = pages() - 1;
        int k = page * SLOTS + i;
        return k >= 0 && k < l.size() ? l.get(k) : null;
    }

    private String listTitle() {
        String t = view == FAVOURITES ? "Favourites (" + Places.favouriteCount() + " of " + Places.MAX_FAVOURITES + ")"
                : view == RECENT ? "Last places (" + shown().size() + ")" : "Deeds, nearest first (" + shown().size() + ")";
        return t + (pages() > 1 ? ", page " + (page + 1) + " of " + pages() : "");
    }

    /** the grey line under a place; the first one says why a list is empty */
    private String about(int n) {
        Places.Place p = slot(n);
        if (p != null) {
            if (p.deed) return p.where() + " - " + mod().away(p);
            return p.where() + (p.favourite && view != FAVOURITES ? " - favourite" : "") + (p.beamOn ? " - beam on" : "") + " - " + Waypoints.lookName(p.beam, p.colour);
        }
        if (n != 0) return "";
        if (!find.isEmpty()) return "None with \"" + find + "\" in the name.";
        return view == FAVOURITES ? "No favourites yet: press Fav on a place or a deed." : view == RECENT ? "No places yet: set a waypoint." : mod().deedStatus();
    }

    /** Beam, Col and Forget are for your own places, not for the deed list */
    private boolean deedOnly(Places.Place p, String what) {
        if (!p.deed) return false;
        say(what + " : " + p.name + " is a deed (press Go or Fav to add it to your places first)", BAD);
        return true;
    }

    private void places(Grid g) {
        g.row().liveColour(this::listTitle, () -> GOLD);
        g.row().button("Favourites", "Show your favourite places", () -> show(FAVOURITES))
                .button("Last 100", "Show the places you set, newest first", () -> show(RECENT))
                .button("Deeds", "Show this server's deeds (from its web map), the nearest first", () -> show(DEEDS))
                .button("<", "Page back", () -> { if (page > 0) page--; }, 24)
                .button(">", "Page on", () -> { if (page + 1 < pages()) page++; }, 24);
        g.row().label("Find").findField();
        for (int i = 0; i < SLOTS; i++) {
            final int n = i;
            g.row().slotField(n)
                    .button("Go", "Make this place or deed the waypoint (and where Navigate leads)", () -> {
                        Places.Place p = slot(n);
                        if (p == null) return;
                        String err = mod().goTo(p);
                        if (err != null) say(err, BAD); else { sync(); say("Waypoint : " + mod().get("name") + " (not saved yet)", OK); }
                    }, 30)
                    .button("Fav", "Favourite on / off (up to 10)", () -> {
                        Places.Place p = slot(n);
                        if (p == null) return;
                        String err = p.deed ? mod().favouriteDeed(p) : mod().setFavourite(p, !p.favourite);
                        shownAt = 0;
                        if (err != null) say(err, BAD); else say("favourite : " + p.name + (p.deed || p.favourite ? " on" : " off"), OK);
                    }, 32)
                    .button("Beam", "This favourite's own beam on / off (several can show at once)", () -> {
                        Places.Place p = slot(n);
                        if (p == null || deedOnly(p, "beam")) return;
                        if (!p.favourite) { say("beam : only favourites have their own beam (press Fav first)", BAD); return; }
                        mod().setPlaceBeam(p, !p.beamOn);
                        say("beam : " + p.name + (p.beamOn ? " on" : " off"), OK);
                    }, 40)
                    .button("Col", "Give this place's beam the Beam and Custom colour chosen on the left", () -> {
                        Places.Place p = slot(n);
                        if (p == null || deedOnly(p, "beam")) return;
                        mod().setPlaceLook(p);
                        say("beam : " + p.name + " is now " + Waypoints.lookName(p.beam, p.colour) + (p.beamOn ? "" : " (press Beam to show it)"), OK);
                    }, 30)
                    .button("Forget", "Take this place off the list", () -> {
                        Places.Place p = slot(n);
                        if (p == null || deedOnly(p, "forget")) return;
                        mod().forgetPlace(p);
                        shownAt = 0;
                        say("Forgot " + p.name, OK);
                    }, 48);
            g.row().small(() -> about(n), GREY);
        }
    }

    private void onOff(String label, String key, String hover) {
        grid.row().label(label).radio(hover, () -> Boolean.parseBoolean(mod().get(key)), (v) -> {
            String err = mod().set(key, String.valueOf(v));
            if (err != null) { say(err, BAD); return; }
            if (key.equals("enabled")) {
                if (v && !mod().isPlaced()) { say("enabled : no waypoint yet (type a tile and Set, or Here)", BAD); return; }
                mod().applyWaypoint(false);
            }
            say(key + " : " + (v ? "on" : "off") + " (not saved yet)", OK);
        });
    }

    // =========================================================================== settings
    private static final String[] KEYS = {"x", "y", "h", "name", "beam", "colour", "arrowSeconds", "maxSlope", "highwayCost", "replanTiles", "arrowsAhead", "arrowHeight", "labelTiles", "webRecheckHours", "webMap", "deeds", "mapImage", "mapType", "deedStop"};

    private void load() {
        for (String k : KEYS) vals.put(k, mod().get(k));
        lastPlace = mod().get("x") + "," + mod().get("y") + "," + mod().get("h");
    }

    /** the text boxes and drop-down show the mod's values again (after Reset, Here or a console command) */
    private void sync() {
        load();
        for (Runnable r : syncs) r.run();
    }

    /** Enter in a text box */
    private void fieldEntered(String key, String s) {
        if (key.equals("x") || key.equals("y") || key.equals("h")) { place(); return; }
        String err = mod().set(key, s);
        if (err != null) { say(err, BAD); return; }
        vals.put(key, mod().get(key));
        s = vals.get(key);
        if (key.equals("colour")) {
            if (!"colour".equals(mod().get("beam"))) { mod().set("beam", "colour"); sync(); }
            mod().applyWaypoint(false);
        }
        say(key + " : " + (s.isEmpty() ? "empty" : s) + " (not saved yet)", OK);
    }

    private String box(String key) {
        for (int i = 0; i < fieldBoxes.size(); i++) {
            if (fieldKeys.get(i)[0].equals(key)) {
                String t = fieldBoxes.get(i).getText();
                return t == null ? "" : t.trim();
            }
        }
        return vals.get(key);
    }

    /** Set waypoint: the beam goes on the typed tile and the arrow points at it */
    private void place() {
        String x = box("x"), y = box("y"), h = box("h");
        String name = box("name");
        if (name.equals(mod().get("name"))) name = "";   // not typed: the place keeps its own name, or gets Tile x, y
        String err = mod().place(x, y, h, name);
        if (err != null) { say(err, BAD); return; }
        vals.put("x", x); vals.put("y", y); vals.put("h", h); vals.put("name", mod().get("name"));
        for (Runnable r : syncs) r.run();
        lastPlace = mod().get("x") + "," + mod().get("y") + "," + mod().get("h");
        say("Waypoint : " + mod().get("x") + ", " + mod().get("y") + (h.isEmpty() ? " (ground)" : " (height " + h + ")") + " (not saved yet)", OK);
    }

    /** Apply and Save: the colour and seconds boxes, and the tile boxes if they were changed */
    private boolean applyFields() {
        for (String key : new String[]{"colour", "arrowSeconds", "maxSlope", "highwayCost", "replanTiles", "arrowsAhead", "arrowHeight", "labelTiles", "webRecheckHours", "webMap", "deeds", "mapImage"}) {
            String t = box(key);
            if (t.equals(mod().get(key))) continue;
            String err = mod().set(key, t);
            if (err != null) { say(err, BAD); return false; }
            vals.put(key, t);
        }
        String typed = box("x") + "," + box("y") + "," + box("h");
        if (!typed.equals(mod().get("x") + "," + mod().get("y") + "," + mod().get("h"))) {
            String name = box("name");
            String err = mod().place(box("x"), box("y"), box("h"), name.equals(mod().get("name")) ? "" : name);
            if (err != null) { say(err, BAD); return false; }
        } else {
            if (!box("name").equals(mod().get("name")) && !box("name").isEmpty()) mod().set("name", box("name"));
            mod().applyWaypoint(false);
        }
        return true;
    }

    private void save() {
        if (!applyFields()) return;   // the message says which box is wrong
        String r = mod().save();
        say(r, r.startsWith("Saved") ? OK : BAD);
    }

    private void reset() {
        String err = mod().reload();
        sync();
        if (err != null) say(err, BAD); else say("Back to what is saved in WaypointBeam.properties", OK);
    }

    private String lastServer = "";

    /** console commands and Here change the waypoint too: show it in the boxes */
    private void followConsole() {
        String now = mod().get("x") + "," + mod().get("y") + "," + mod().get("h");
        if (!now.equals(lastPlace) || !mod().get("beam").equals(vals.get("beam")) || !mod().get("colour").equals(vals.get("colour"))
                || !mod().get("name").equals(vals.get("name")) || !mod().serverName().equals(lastServer)) {
            lastPlace = now;
            lastServer = mod().serverName();
            sync();
        }
    }

    // =========================================================================== layout
    /**
     * Three columns of rows (sections), each as wide as its widest row needs, then full-width footer rows.
     * Each item has a fixed width or shares what is left of its row (flex).
     */
    private final class Grid extends ContainerComponent {
        private final HeadsUpDisplay hud;
        private final List<Row> rows = new ArrayList<>();
        private final List<Runnable> ticks = new ArrayList<>();
        private FlexComponent[] children = new FlexComponent[0];
        private final int rowHeight;
        private int col;
        private static final int GAP = 18;
        private final int[] colMin = {230, 230, 320};   // what each column needs (done() makes them wider for a larger font)

        private final class Item {
            final FlexComponent c; final int fixed; final int kind;   // kind: 0 plain, 1 text, 2 button
            boolean grow;   // a box that takes all the room its row has left (fixed = its least width)
            Item(FlexComponent c, int fixed, int kind) { this.c = c; this.fixed = fixed; this.kind = kind; }
        }

        private final class Row {
            final int col; boolean small; final List<Item> items = new ArrayList<>();
            Row(int col) { this.col = col; }
        }

        Grid(HeadsUpDisplay hud) {
            super("Waypoint beam controls");
            this.hud = hud;
            rowHeight = Math.max(22, text.getHeight() + 8);
        }

        Grid col(int c) { col = c; return this; }
        Grid row() { rows.add(new Row(col)); return this; }
        Grid footer() { rows.add(new Row(-1)); return this; }

        private Grid add(FlexComponent c, int fixed, int kind) {
            if (rows.isEmpty()) row();
            rows.get(rows.size() - 1).items.add(new Item(c, fixed, kind));
            return this;
        }

        Grid header(String s) { row(); return add(new ColourText(s, () -> GOLD), -1, 1); }

        Grid label(String s) { return add(new ColourText(s, null), -1, 1); }

        Grid colourLabel(String s, Supplier<float[]> c) { return add(new ColourText(s, c), -1, 1); }

        Grid live(Supplier<String> s, float[] c) { return add(new ColourText(s, () -> c), -1, 1); }

        /** a line of live text that takes no more height than its letters */
        Grid small(Supplier<String> s, float[] c) { rows.get(rows.size() - 1).small = true; return live(s, c); }

        Grid liveColour(Supplier<String> s, Supplier<float[]> c) { return add(new ColourText(s, c), -1, 1); }

        /** On / Off pair: shows get(); a click runs set(on) */
        Grid radio(String hover, Supplier<Boolean> get, java.util.function.Consumer<Boolean> set) {
            RadioButtonGroup group = new RadioButtonGroup();
            WurmRadioButton on = new WurmRadioButton("On", group);
            WurmRadioButton off = new WurmRadioButton("Off", group);
            group.add(on);
            group.add(off);
            on.setHoverString(hover);
            final boolean[] last = {get.get()};
            group.click(last[0] ? on : off);
            ticks.add(() -> {
                boolean now = group.getCheckedRadioButton() == on;
                if (now != last[0]) { last[0] = now; set.accept(now); }
                boolean want = get.get();
                if (want != last[0]) { last[0] = want; group.click(want ? on : off); }
            });
            add(on, text.getWidth("On") + 26, 1);
            return add(off, text.getWidth("Off") + 26, 1);
        }

        /** a text box for vals[key]; Enter applies it */
        Grid field(String key, int chars, String hover) {
            InputFieldListener l = new InputFieldListener() {
                @Override public void handleInput(String s) { fieldEntered(key, s.trim()); }
                @Override public void handleInputChanged(WurmInputField f, String s) { }
                @Override public void handleEscape(WurmInputField f) { hud.stopTyping(); f.setTextMoveToEnd(vals.get(key)); }
            };
            WurmInputField f = new WurmInputField("WaypointBeam_" + key, l, 1, key.equals("name") ? 60 : 32);
            f.simpleInput = true;
            f.prompt = "";
            if (key.equals("webMap") || key.equals("deeds") || key.equals("mapImage")) f.setMaxInput(400);
            f.setText(vals.get(key));
            fieldKeys.add(new String[]{key});
            fieldBoxes.add(f);
            syncs.add(() -> { if (!f.hasKbFocus) f.setTextMoveToEnd(vals.get(key)); });
            add(f, text.getWidth("0") * chars + 14, 0);
            return key.equals("name") || key.equals("webMap") || key.equals("deeds") || key.equals("mapImage") ? grow() : this;
        }

        /** the box just added takes all the room its row has left */
        private Grid grow() { List<Item> l = rows.get(rows.size() - 1).items; l.get(l.size() - 1).grow = true; return this; }

        /** a drop-down of names; vals[key] holds the matching entry of keys */
        Grid dropdown(String key, String[] keys, String[] names, String hover) {
            int i = java.util.Arrays.asList(keys).indexOf(vals.get(key));
            WurmDropDown d = new WurmDropDown("WaypointBeam_" + key, Math.max(0, i), names);
            final int[] last = {d.getValue()};
            ticks.add(() -> {
                if (d.getValue() != last[0]) {
                    last[0] = d.getValue();
                    vals.put(key, keys[last[0]]);
                    String err = mod().set(key, keys[last[0]]);
                    if (err != null) { say(err, BAD); return; }
                    mod().applyWaypoint(false);
                    say(key + " : " + keys[last[0]] + " (not saved yet)", OK);
                }
            });
            syncs.add(() -> {
                int k = java.util.Arrays.asList(keys).indexOf(vals.get(key));
                d.setValue(Math.max(0, k));
                last[0] = d.getValue();
            });
            int w = 0;
            for (String n : names) w = Math.max(w, text.getWidth(n));
            return add(d, w + 34, 0);
        }

        Grid button(String s, String hover, Runnable run) {
            ButtonListener l = new ButtonListener() {
                @Override public void buttonPressed(WButton b) { }
                @Override public void buttonClicked(WButton b) { run.run(); }
            };
            Button b = new Button(s, l);
            b.setHoverString(hover);
            return add(b, -1, 2);
        }

        /** a button of a fixed width */
        Grid button(String s, String hover, Runnable run, int w) {
            ButtonListener l = new ButtonListener() {
                @Override public void buttonPressed(WButton b) { }
                @Override public void buttonClicked(WButton b) { run.run(); }
            };
            Button b = new Button(s, l);
            b.setHoverString(hover);
            return add(b, Math.max(w, text.getWidth(s) + 12), 2);
        }

        /** what to look for in the names of the list of places */
        Grid findField() {
            InputFieldListener l = new InputFieldListener() {
                @Override public void handleInput(String s) { hud.stopTyping(); }
                @Override public void handleInputChanged(WurmInputField f, String s) { }
                @Override public void handleEscape(WurmInputField f) { hud.stopTyping(); f.setTextMoveToEnd(""); }
            };
            WurmInputField f = new WurmInputField("WaypointBeam_find", l, 1, 40);
            f.simpleInput = true;
            f.prompt = "";
            fieldBoxes.add(f);
            fieldKeys.add(new String[]{"find"});
            ticks.add(() -> {
                String t = f.getText() == null ? "" : f.getText().trim();
                if (!t.equals(find)) { find = t; page = 0; shownAt = 0; }
            });
            return add(f, text.getWidth("0") * 24 + 14, 0).grow();
        }

        /** the name of the place in a slot of the places list; Enter renames it */
        Grid slotField(int n) {
            final WurmInputField[] box = new WurmInputField[1];
            final String[] shownName = {""};
            InputFieldListener l = new InputFieldListener() {
                @Override public void handleInput(String s) {
                    Places.Place p = slot(n);
                    if (p == null) { box[0].setTextMoveToEnd(""); return; }
                    if (p.deed) { deedOnly(p, "name"); box[0].setTextMoveToEnd(p.name); hud.stopTyping(); return; }
                    String err = mod().renamePlace(p, s.trim());
                    if (err != null) say(err, BAD); else { shownName[0] = p.name; say("name : " + p.name, OK); }
                    hud.stopTyping();
                }
                @Override public void handleInputChanged(WurmInputField f, String s) { }
                @Override public void handleEscape(WurmInputField f) { hud.stopTyping(); f.setTextMoveToEnd(shownName[0]); }
            };
            WurmInputField f = new WurmInputField("WaypointBeam_place" + n, l, 1, 60);
            f.simpleInput = true;
            f.prompt = "";
            box[0] = f;
            fieldBoxes.add(f);
            fieldKeys.add(new String[]{"place" + n});
            ticks.add(() -> {
                if (f.hasKbFocus) return;
                Places.Place p = slot(n);
                String want = p == null ? "" : p.name;
                if (!want.equals(shownName[0]) || !want.equals(f.getText())) { shownName[0] = want; f.setTextMoveToEnd(want); }
            });
            return add(f, text.getWidth("0") * 24 + 14, 0).grow();
        }

        void done() {
            List<FlexComponent> all = new ArrayList<>();
            for (Row r : rows) for (Item i : r.items) { i.c.parent = this; i.c.sizeFlags = 0; all.add(i.c); }
            children = all.toArray(new FlexComponent[0]);
            for (Row r : rows) if (r.col >= 0) colMin[r.col] = Math.max(colMin[r.col], needs(r));
        }

        /** the width a row needs to show its labels on one line and its buttons whole (live text may wrap) */
        private int needs(Row r) {
            int sum = Math.max(0, r.items.size() - 1) * 5, flex = 0, widest = 0;
            for (Item i : r.items) {
                if (i.fixed > 0) { sum += i.fixed; continue; }
                flex++;
                if (i.kind == 2) widest = Math.max(widest, text.getWidth(((Button) i.c).label) + 14);
                else if (((ColourText) i.c).still) widest = Math.max(widest, i.c.width);
            }
            return sum + flex * widest;
        }

        int minWidth() { return colMin[0] + colMin[1] + colMin[2] + 2 * GAP + 14; }

        /** the height everything needs at this width: text that doesn't fit wraps onto more lines */
        int neededHeight(int w) { return place(w, false) + 4; }

        @Override void childResized(FlexComponent c) { }

        @Override
        void performLayout() {
            if (children == null || width < 20) return;
            place(width, true);
        }

        /** works out (and with move, sets) every item's place; returns the height used */
        private int place(int fullWidth, boolean move) {
            int inner = Math.max(1, fullWidth - 14);
            // each column gets its share of the width, as much wider (or narrower on a small screen) as the window is
            float k = (inner - 2 * GAP) / (float) (colMin[0] + colMin[1] + colMin[2]);
            int[] colW = {Math.max(1, (int) (colMin[0] * k)), Math.max(1, (int) (colMin[1] * k)), Math.max(1, (int) (colMin[2] * k))};
            int[] colX = {0, colW[0] + GAP, colW[0] + colW[1] + 2 * GAP};
            int[] colY = {4, 4, 4};
            int footY = -1;
            for (Row r : rows) {
                if (r.col < 0) {
                    if (footY < 0) footY = Math.max(colY[0], Math.max(colY[1], colY[2])) + 4;
                    footY += layoutRow(r, x + 7, inner, y + footY, move);
                } else {
                    colY[r.col] += layoutRow(r, x + 7 + colX[r.col], colW[r.col], y + colY[r.col], move);
                }
            }
            return footY < 0 ? Math.max(colY[0], Math.max(colY[1], colY[2])) : footY;
        }

        /** places one row; returns its height (taller when a text in it wraps) */
        private int layoutRow(Row r, int left, int w, int yy, boolean move) {
            int fixed = 0, flex = 0, growing = 0;
            boolean grows = false;
            for (Item i : r.items) grows |= i.grow;
            for (Item i : r.items) {
                if (i.grow) growing += i.fixed;
                else if (i.fixed > 0) fixed += i.fixed;
                else if (grows && i.c instanceof ColourText) fixed += text.getWidth(((ColourText) i.c).current()) + 8;   // a label beside such a box is only as wide as its text
                else flex++;
            }
            int gaps = Math.max(0, r.items.size() - 1) * 5;
            int left0 = w - fixed - gaps;
            if (grows) fixed += growing;
            int share = flex == 0 ? 0 : Math.max(20, (w - fixed - gaps) / flex);
            int[] iw = new int[r.items.size()];
            int rh = r.small ? text.getHeight() + 2 : rowHeight;
            for (int k = 0; k < iw.length; k++) {
                Item i = r.items.get(k);
                iw[k] = Math.max(1, i.grow ? Math.max(40, left0) : i.fixed > 0 ? i.fixed : grows && i.c instanceof ColourText ? text.getWidth(((ColourText) i.c).current()) + 8 : share);
                if (i.c instanceof ColourText) rh = Math.max(rh, ((ColourText) i.c).lineCount(iw[k]) * text.getHeight() + (r.small ? 2 : 6));
            }
            if (!move) return rh;
            int cx = left;
            for (int k = 0; k < iw.length; k++) {
                Item i = r.items.get(k);
                if (i.c instanceof ColourText) {
                    int h = ((ColourText) i.c).lineCount(iw[k]) * text.getHeight() + 1;
                    i.c.setLocation(cx, yy + (rh - h) / 2, iw[k], h);
                } else if (i.kind == 1) {
                    int h = text.getHeight() + 1;
                    i.c.setLocation(cx, yy + (rh - h) / 2, iw[k], h);
                } else if (i.kind == 2) {
                    int h = text.getHeight() + 4;
                    i.c.setLocation(cx, yy + (rh - h) / 2, iw[k], h);
                } else {
                    i.c.setLocation(cx, yy + (rh - rowHeight) / 2 + 1, iw[k], rowHeight - 3);
                }
                cx += iw[k] + 5;
            }
            return rh;
        }

        @Override
        public void gameTick() {
            try { followConsole(); } catch (RuntimeException e) { /* not ready */ }
            for (Runnable t : ticks) { try { t.run(); } catch (RuntimeException e) { /* not ready */ } }
            for (FlexComponent c : children) c.gameTick();
            fitHeight();
        }

        @Override
        protected void renderComponent(Queue q, float f) { for (FlexComponent c : children) c.render(q, f); }

        @Override
        public FlexComponent getComponentAt(int px, int py) {
            if (!contains(px, py)) return null;
            for (FlexComponent c : children) { FlexComponent hit = c.getComponentAt(px, py); if (hit != null) return hit; }
            return this;
        }

        @Override
        protected void setColor(float r, float g, float b) {
            super.setColor(r, g, b);
            if (children != null) for (FlexComponent c : children) c.setColor(r, g, b);
        }

        void cancelEditing() {
            for (WurmInputField f : fieldBoxes) if (f.hasKbFocus) hud.stopTyping();
        }
    }

    /** text in a colour (null colour = the normal text colour), wrapped onto as many lines as its width needs */
    private static final class ColourText extends FlexComponent {
        private static final int[][] OUTLINE = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        private final Supplier<String> textOf;
        private final Supplier<float[]> colour;
        private boolean still;   // a label: its text never changes

        ColourText(String s, Supplier<float[]> colour) { this(() -> s, colour); still = true; }

        ColourText(Supplier<String> s, Supplier<float[]> colour) {
            super("WaypointBeamText");
            this.textOf = s;
            this.colour = colour;
            setSize(text.getWidth(String.valueOf(s.get())) + 8, text.getHeight() + 1);
        }

        private String current() {
            try { String s = textOf.get(); return s == null ? "" : s; } catch (RuntimeException e) { return ""; }
        }

        int lineCount(int w) { return Math.max(1, wrap(current(), w).size()); }

        /** breaks at spaces; a word wider than the line is cut */
        private List<String> wrap(String s, int w) {
            List<String> out = new ArrayList<>();
            if (s.isEmpty()) return out;
            if (w < 30) { out.add(s); return out; }
            String line = "";
            for (String word : s.split(" ", -1)) {
                String tryLine = line.isEmpty() ? word : line + " " + word;
                if (text.getWidth(tryLine) <= w) { line = tryLine; continue; }
                if (!line.isEmpty()) out.add(line);
                while (word.length() > 1 && text.getWidth(word) > w) {
                    int n = word.length();
                    while (n > 1 && text.getWidth(word.substring(0, n)) > w) n--;
                    out.add(word.substring(0, n));
                    word = word.substring(n);
                }
                line = word;
            }
            out.add(line);
            return out;
        }

        @Override
        protected void renderComponent(Queue q, float f) {
            float[] c;
            try { c = colour == null ? null : colour.get(); } catch (RuntimeException e) { c = null; }
            List<String> lines = wrap(current(), width);
            // dark colours (black, brown, dark blue ...) get a thin light outline, so they stay readable on a
            // see-through window; the letters themselves keep the true colour
            boolean dark = c != null && 0.299f * c[0] + 0.587f * c[1] + 0.114f * c[2] < 0.4f;
            for (int k = 0; k < lines.size(); k++) {
                int ty = y + text.getHeight() * (k + 1);
                if (dark) {
                    for (int[] o : OUTLINE) {
                        text.moveTo(x + o[0], ty + o[1]);
                        text.paint(q, lines.get(k), 0.85f, 0.85f, 0.85f, 0.9f);
                    }
                }
                text.moveTo(x, ty);
                if (c == null) text.paint(q, lines.get(k), 1f, 1f, 1f, 1f);
                else text.paint(q, lines.get(k), c[0], c[1], c[2], 1f);
            }
        }
    }

    /** the game's main-menu button look, text centred */
    private static final class Button extends WButton {
        private String loadedSkin;
        private ResourceTexture skin;

        Button(String s, ButtonListener l) { super(s, l); }

        private ResourceTexture skin() {
            try {
                String n = Options.guiSkins.options[Options.guiSkins.value()].toLowerCase(Locale.ENGLISH).replace(" ", "");
                if (!n.equals(loadedSkin)) { skin = ResourceTextureLoader.getTexture("img.gui.button.mainmenu." + n); loadedSkin = n; }
                return skin;
            } catch (LinkageError | RuntimeException e) { return null; }
        }

        @Override
        protected void renderComponent(Queue q, float f) {
            ResourceTexture t = skin();
            boolean down = (isCloseHovered || isDown()) && isEnabled();
            float k = down ? 0.5f : 1f;
            if (t != null) {
                if (!hoverMode || hovered) drawTexture(q, t, r * k, g * k, b * k, 1f, x, y, width, height, 0, 0, 256, 256);
            } else {
                String keep = label;
                try { label = ""; super.renderComponent(q, f); } finally { label = keep; }
            }
            int tx = x + Math.max(0, (width - text.getWidth(label)) / 2);
            text.moveTo(tx, y + (height - text.getHeight()) / 2 + text.getHeight() + (down ? 1 : 0));
            float c = t == null ? 1f : 0f;
            text.paint(q, label, c, c, c, 1f);
        }
    }
}
