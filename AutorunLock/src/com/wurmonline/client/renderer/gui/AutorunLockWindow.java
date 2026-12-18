/*
 * Autorun Lock - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 * The window layout is the one from Axeblade's Waypoint Beam 2.1 window.
 */
package com.wurmonline.client.renderer.gui;

import autorunlock.Autorun;
import com.wurmonline.client.options.Options;
import com.wurmonline.client.renderer.backend.Queue;
import com.wurmonline.client.resources.textures.ResourceTexture;
import com.wurmonline.client.resources.textures.ResourceTextureLoader;
import com.wurmonline.client.settings.SavePosManager;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * "Autorun lock" window (Options menu; console: arl gui): autorun on and off, the direction lock, stopping at
 * slopes, and where you are (tile, facing, nearest highway).
 * Lives in the game's gui package because the game's window parts are only visible from there.
 */
public final class AutorunLockWindow extends WWindow {

    private static final String TITLE = "Autorun lock";
    private static final float[] GOLD = {0.85f, 0.71f, 0.42f};
    private static final float[] GREY = {0.66f, 0.6f, 0.49f};
    private static final float[] OK = {0f, 1f, 0f}, BAD = {1f, 0f, 0f};   // green #00FF00, red #FF0000
    private static final float[] RUN = {0.55f, 0.85f, 1f};

    private final Map<String, String> vals = new LinkedHashMap<>();
    private final HeadsUpDisplay hud;
    private final Grid grid;
    private final List<Runnable> syncs = new ArrayList<>();
    private final List<String[]> fieldKeys = new ArrayList<>();
    private final List<WurmInputField> fieldBoxes = new ArrayList<>();
    private String message = "Autorun with your autorun key (X) or the buttons; the lock holds the way you face.";
    private float[] messageColour = GREY;
    private boolean ready, enforcing;

    private void say(String text, float[] colour) { message = text; messageColour = colour; }

    private static Autorun mod() { return Autorun.get(); }

    public static AutorunLockWindow attach(HeadsUpDisplay h) throws Exception {
        MainMenu mainMenu = (MainMenu) field(h, "mainMenu");
        @SuppressWarnings("unchecked") List<WurmComponent> list = (List<WurmComponent>) field(h, "components");
        SavePosManager savePos = (SavePosManager) field(h, "savePosManager");
        for (WurmComponent c : list) if (c instanceof AutorunLockWindow) return (AutorunLockWindow) c;
        AutorunLockWindow w = new AutorunLockWindow(h);
        mainMenu.registerComponent(TITLE, w);
        list.add(w);
        savePos.registerAndRefresh(w, "autorunlock");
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

    private AutorunLockWindow(HeadsUpDisplay hud) {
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
        g.col(0).header("Autorun");
        g.row().button("Autorun on", "Start running, as the autorun key does", () -> answer("autorun", "true"))
                .button("Off", "Stop running", () -> answer("autorun", "false"));
        g.row().liveColour(() -> mod().autorunNote(), () -> mod().isAutorun() ? RUN : GREY);
        onOff("Autorun lock", "enabled", "Off: the mod leaves autorun alone (no lock, no stops at slopes)");
        onOff("Lock direction", "lockDirection", "While autorun is on, keep going the way you faced when it started");
        onOff("Compass points", "snapToPoints", "The lock turns you onto the nearest of N, NE, E, SE, S, SW, W, NW");
        onOff("Keep to the line", "keepLine", "Steer back onto the straight line when a slope, fence or creature pushes you aside");
        onOff("Mouse re-aims", "mouseReaims", "Turn by hand and the lock takes the new way once you stop turning; Off holds the way (the mouse can't turn you)");
        g.row().live(() -> "On foot only: when riding or steering a cart or boat, autorun runs as usual. "
                + "Your autorun key (X) still starts and stops it.", GREY);

        g.header("Slopes");
        onOff("Stop at slopes", "stopAtSlopes", "While autorun is on, stop before land steeper than Max slope");
        g.row().label("Max slope").field("maxSlope", 5, "In dirt per tile (20 by default; 20 dirt = 2 metres over one tile)");
        g.row().label("Check").dropdown("slopeWay", Autorun.SLOPE_WAYS, Autorun.SLOPE_WAY_NAMES, "Stop for slopes going up, going down, or both");
        g.row().live(() -> mod().slopeNote().isEmpty() ? "Start autorun again where it stopped and it carries on (you meant it)." : mod().slopeNote(),
                GREY);

        g.header("Going round");
        onOff("Thorn bushes", "avoidThorns", "While locked, steer round thorn bush tiles ahead (they hurt you); stops autorun if there is no way round");
        onOff("Trees", "avoidTrees", "Also steer round tree tiles ahead, not only when one blocks you (Off by default: forests have many)");
        g.col(1).header("Bridges");
        onOff("Stop at gaps", "stopAtGaps", "Stop one tile before a bridge section that is missing or not finished");
        g.row().label("Slow at joins").dropdown("slowJoins", Autorun.JOINS, Autorun.JOIN_NAMES,
                "Stop 3 tiles before road and bridge (or bridge and building) join, then go over the join in small taps");
        g.header("Water");
        g.row().label("Travel on").dropdown("waterMode", Autorun.WATERS, Autorun.WATER_NAMES,
                "Automatic knows boats and crocodiles. Boat: slopes under water don't count (on foot it is the same as Land). Land and water: for mounts that swim");
        onOff("Stop at water", "stopAtWater", "On foot or riding: stop one tile before water deeper than Wade up to. Start again there and it carries on");
        g.row().label("Wade up to").field("wadeDepth", 5, "Metres of water you may walk or ride into; 0 = stop at any water");
        onOff("Stop at shallows", "stopAtShallows", "On a boat: stop before land, or water less deep than the boat needs");
        g.row().label("Boat needs").field("boatDepth", 5, "Metres of water; 0 = what the game says for your boat");
        g.row().live(() -> mod().waterNote(), GREY);
        g.header("Go to");
        g.row().label("Deed or x, y").field("goTo", 16, "Part of a deed's name, or a tile as x, y, then Enter. Enter again: the next deed with that name");
        g.row().button("Next match", "The next deed with this in its name", () -> fieldEntered("goTo", box("goTo")))
                .button("Clear", "Go nowhere", () -> { mod().set("goTo", ""); sync(); say("goTo : cleared", OK); });
        g.row().liveColour(() -> mod().goToNote(), () -> mod().isGoing() ? RUN : GREY);
        g.ticks.add(() -> {   // set from the console, or cleared on another server
            String now = mod().get("goTo");
            if (now.equals(vals.get("goTo"))) return;
            vals.put("goTo", now);
            for (int i = 0; i < fieldBoxes.size(); i++)
                if (fieldKeys.get(i)[0].equals("goTo") && !fieldBoxes.get(i).hasKbFocus) fieldBoxes.get(i).setTextMoveToEnd(now);
        });
        onOff("Stop on arrival", "stopOnArrival", "Autorun stops when you come onto the deed (or the tile)");
        onOff("Wrong-way warning", "warnWrongWay", "A text when autorun takes you the wrong way, for Go to or else Waypoint Beam's way. It never turns you");
        onOff("Warning bell", "warnBell", "Ring a bell with the wrong-way text");

        g.col(2).header("Where you are");
        g.row().liveColour(() -> mod().gps(), () -> GOLD);
        g.row().liveColour(() -> mod().highwayNote(), () -> RUN);
        g.row().label("Highway range").field("highwayRange", 5, "How far to look for the nearest highway, in tiles (20 by default)");
        g.row().live(() -> mod().highwayStatus() + ". " + mod().deedStatus() + ". They come from the server's web map (web.game.sklotopolis.com), "
                + "read by this mod itself.", GREY);
        g.row().button("Reload web map", "Download the server's highways and deeds again", () -> { mod().reloadHighways(); say("web map : loading again", OK); });
        g.header("Compass");
        onOff("Mouse-over", "compassInfo", "Show the tile, the nearest highway and autorun when the mouse is over the compass");

        g.footer().button("Apply", "Use what is typed in the text boxes", () -> {
                    if (!applyFields()) return;
                    String to = box("goTo"), err = to.equals(mod().get("goTo")) ? null : mod().set("goTo", to);
                    vals.put("goTo", mod().get("goTo"));
                    if (err != null) say(err, BAD); else say("Text boxes applied (not saved yet)", OK);
                })
                .button("Save to autorunlock.properties", "Apply, then keep these settings for next login", this::save)
                .button("Reset", "Go back to what is saved in autorunlock.properties", this::reset);
        g.footer().liveColour(() -> message, () -> messageColour);
    }

    private void answer(String key, String v) {
        String err = mod().set(key, v);
        if (err != null) say(err, BAD); else say(key + " : " + (v.equals("true") ? "on" : "off"), OK);
    }

    private void onOff(String label, String key, String hover) {
        grid.row().label(label).radio(hover, () -> Boolean.parseBoolean(mod().get(key)), (v) -> {
            String err = mod().set(key, String.valueOf(v));
            if (err != null) { say(err, BAD); return; }
            say(key + " : " + (v ? "on" : "off") + " (not saved yet)", OK);
        });
    }

    // =========================================================================== settings
    private static final String[] KEYS = {"maxSlope", "highwayRange", "slopeWay", "boatDepth", "wadeDepth", "goTo", "slowJoins", "waterMode"};

    private void load() {
        for (String k : KEYS) vals.put(k, mod().get(k));
    }

    private void sync() {
        load();
        for (Runnable r : syncs) r.run();
    }

    /** Enter in a text box */
    private void fieldEntered(String key, String s) {
        String err = mod().set(key, s);
        if (err != null) { say(err, BAD); return; }
        vals.put(key, mod().get(key));
        say(key.equals("goTo") ? mod().goToNote() : key + " : " + mod().get(key) + " (not saved yet)", OK);
        hud.stopTyping();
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

    private boolean applyFields() {
        for (String key : new String[]{"maxSlope", "highwayRange", "boatDepth", "wadeDepth"}) {
            String t = box(key);
            if (t.equals(mod().get(key))) continue;
            String err = mod().set(key, t);
            if (err != null) { say(err, BAD); return false; }
            vals.put(key, mod().get(key));
        }
        return true;
    }

    private void save() {
        if (!applyFields()) return;
        String r = mod().save();
        say(r, r.startsWith("Saved") ? OK : BAD);
    }

    private void reset() {
        String err = mod().reload();
        sync();
        if (err != null) say(err, BAD); else say("Back to what is saved in autorunlock.properties", OK);
    }

    // =========================================================================== layout
    /**
     * Three columns of rows (sections), then full-width footer rows. Each item has a fixed width or
     * shares what is left of its row (flex).
     */
    private final class Grid extends ContainerComponent {
        private final HeadsUpDisplay hud;
        private final List<Row> rows = new ArrayList<>();
        private final List<Runnable> ticks = new ArrayList<>();
        private FlexComponent[] children = new FlexComponent[0];
        private final int rowHeight;
        private int col;
        private static final int COL_W = 270, GAP = 18;

        private final class Item {
            final FlexComponent c; final int fixed; final int kind;   // kind: 0 plain, 1 text, 2 button
            Item(FlexComponent c, int fixed, int kind) { this.c = c; this.fixed = fixed; this.kind = kind; }
        }

        private final class Row {
            final int col; final List<Item> items = new ArrayList<>();
            Row(int col) { this.col = col; }
        }

        Grid(HeadsUpDisplay hud) {
            super("Autorun lock controls");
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
            WurmInputField f = new WurmInputField("AutorunLock_" + key, l, 1, 32);
            f.simpleInput = true;
            f.prompt = "";
            f.setText(vals.get(key));
            fieldKeys.add(new String[]{key});
            fieldBoxes.add(f);
            syncs.add(() -> { if (!f.hasKbFocus) f.setTextMoveToEnd(vals.get(key)); });
            return add(f, text.getWidth("0") * chars + 14, 0);
        }

        /** a drop-down of names; vals[key] holds the matching entry of keys */
        Grid dropdown(String key, String[] keys, String[] names, String hover) {
            int i = java.util.Arrays.asList(keys).indexOf(vals.get(key));
            WurmDropDown d = new WurmDropDown("AutorunLock_" + key, Math.max(0, i), names);
            final int[] last = {d.getValue()};
            ticks.add(() -> {
                if (d.getValue() != last[0]) {
                    last[0] = d.getValue();
                    vals.put(key, keys[last[0]]);
                    String err = mod().set(key, keys[last[0]]);
                    if (err != null) { say(err, BAD); return; }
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

        void done() {
            List<FlexComponent> all = new ArrayList<>();
            for (Row r : rows) for (Item i : r.items) { i.c.parent = this; i.c.sizeFlags = 0; all.add(i.c); }
            children = all.toArray(new FlexComponent[0]);
        }

        int minWidth() { return 3 * COL_W + 2 * GAP + 14; }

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
            int colW = (inner - 2 * GAP) / 3;
            int[] colY = {4, 4, 4};
            int footY = -1;
            for (Row r : rows) {
                if (r.col < 0) {
                    if (footY < 0) footY = Math.max(colY[0], Math.max(colY[1], colY[2])) + 4;
                    footY += layoutRow(r, x + 7, inner, y + footY, move);
                } else {
                    colY[r.col] += layoutRow(r, x + 7 + r.col * (colW + GAP), colW, y + colY[r.col], move);
                }
            }
            return footY < 0 ? Math.max(colY[0], Math.max(colY[1], colY[2])) : footY;
        }

        /** places one row; returns its height (taller when a text in it wraps) */
        private int layoutRow(Row r, int left, int w, int yy, boolean move) {
            int fixed = 0, flex = 0;
            boolean allButtons = true;
            for (Item i : r.items) { if (i.fixed > 0) fixed += i.fixed; else flex++; allButtons &= i.kind == 2; }
            int gaps = Math.max(0, r.items.size() - 1) * 5;
            int share = flex == 0 ? 0 : Math.max(20, (w - fixed - gaps) / flex);
            int even = r.items.isEmpty() ? 0 : Math.max(20, (w - gaps) / r.items.size());
            int[] iw = new int[r.items.size()];
            int rh = rowHeight;
            for (int k = 0; k < iw.length; k++) {
                Item i = r.items.get(k);
                iw[k] = Math.max(1, allButtons ? even : i.fixed > 0 ? i.fixed : share);
                if (i.c instanceof ColourText) rh = Math.max(rh, ((ColourText) i.c).lineCount(iw[k]) * text.getHeight() + 6);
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

        ColourText(String s, Supplier<float[]> colour) { this(() -> s, colour); }

        ColourText(Supplier<String> s, Supplier<float[]> colour) {
            super("AutorunLockText");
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
