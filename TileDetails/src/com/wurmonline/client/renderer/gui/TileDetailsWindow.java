/*
 * Tile Details - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 * The window layout is the one from Axeblade's Autorun Lock window.
 */
package com.wurmonline.client.renderer.gui;

import axeblade.wurm.tiledetails.TileDetailsMod;
import com.wurmonline.client.game.World;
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
 * "Tile Details" window (Options menu; console: td gui): every switch of the mod, road builder mode and the text
 * colours. Starts closed; the game remembers whether it was open, with its position.
 * Lives in the game's gui package because the game's window parts are only visible from there.
 */
public final class TileDetailsWindow extends WWindow {

    private static final String TITLE = "Tile Details";
    private static final float[] GOLD = {0.85f, 0.71f, 0.42f};
    private static final float[] GREY = {0.8f, 0.75f, 0.62f};
    private static final float[] OK = {0.4f, 1f, 0.4f}, BAD = {1f, 0.4f, 0.4f};
    private static final String[] POINTS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

    private final Map<String, String> vals = new LinkedHashMap<>();
    private final HeadsUpDisplay hud;
    private final Grid grid;
    private final List<Runnable> syncs = new ArrayList<>();
    private final List<String[]> fieldKeys = new ArrayList<>();
    private final List<WurmInputField> fieldBoxes = new ArrayList<>();
    private String message = "Changes work at once; Save keeps them for next time.";
    private float[] messageColour = GREY;
    private boolean ready, enforcing;

    private void say(String text, float[] colour) { message = text; messageColour = colour; }

    public static TileDetailsWindow attach(HeadsUpDisplay h) throws Exception {
        MainMenu mainMenu = (MainMenu) field(h, "mainMenu");
        SavePosManager savePos = (SavePosManager) field(h, "savePosManager");
        for (java.util.Map.Entry<WButton, WurmComponent> e : mainMenu.getMenuSet()) if (e.getValue() instanceof TileDetailsWindow) return (TileDetailsWindow) e.getValue();
        TileDetailsWindow w = new TileDetailsWindow(h);
        mainMenu.registerComponent(TITLE, w);
        // not opened here: the game opens it at login only if it was open when you last logged out (saved with its position)
        savePos.registerAndRefresh(w, "tiledetails");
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

    private TileDetailsWindow(HeadsUpDisplay hud) {
        super(TITLE, true);
        this.hud = hud;
        setTitle(TITLE + " ( V#: " + TileDetailsMod.getVersionString() + " )");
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
        g.col(0).header("Mouse-over text");
        onOff("Mod on", "enabled", "Off switches the whole mod off");
        g.row().label("Show on").dropdown("show", TileDetailsMod.SHOWS, TileDetailsMod.SHOW_NAMES, "Which tiles get heights in their mouse-over text");
        onOff("Cave walls", "walls", "A cave side wall shows the edge next to the open tile");
        onOff("Water depth", "water", "How deep the water is over tiles below the water line");
        onOff("Built floors and roofs", "floors", "Level, height and height above the ground of house floors and roofs");
        onOff("Bridges", "bridges", "Corner heights, slopes and height above the ground of bridge parts");
        g.header("Numbers on the tile");
        onOff("Tile under the mouse", "overlay", "Draw the corner heights and border slopes on the tile under the mouse");
        g.header("Road builder");
        onOff("Road builder (td road)", "road", "Numbers on the tiles ahead of you, the way you face (nearest 45 degrees)");
        g.row().label("Rows ahead").field("roadAhead", 3, "Rows in front of you, besides your own row (5 by default)");
        g.row().label("Tiles wide").field("roadWide", 3, "Your line in the middle and the rest either side (5 by default)");
        g.row().liveColour(() -> {
            World w = hud.getWorld();
            String f = w == null ? "?" : POINTS[Math.round((((w.getPlayerRotX() % 360f) + 360f) % 360f) / 45f) & 7];
            return "Facing " + f + " : " + get("roadWide") + " wide x " + (Integer.parseInt(get("roadAhead")) + 1) + " long (your row and "
                    + get("roadAhead") + " ahead)";
        }, () -> GREY);
        onOff("Mark steep tiles", "steep", "A thin border round every tile in the area that is too steep for a highway");
        g.row().label("Steeper than").field("steepLimit", 3, "A tile is steep when any border slope, or its highest corner minus its lowest, is over this (20 for highways)");
        g.col(1).header("Text colours");
        for (int i = 0; i < TileDetailsMod.COLOUR_KEYS.length; i++) {
            final String k = TileDetailsMod.COLOUR_KEYS[i];
            final int n = i;
            g.row().colourLabel(TileDetailsMod.COLOUR_NAMES[i] + "   123", () -> swatch(n));
            g.row().label("R").field(k + ".r", 3, "Red, 0 to 255").label("G").field(k + ".g", 3, "Green, 0 to 255")
                    .label("B").field(k + ".b", 3, "Blue, 0 to 255").label("HEX").field(k + ".hex", 7, "Like FFF096; Enter to use it");
        }
        g.row().live(() -> "Type a value and press Enter. Dark text gets a light outline so it stays readable.", GREY);

        g.footer().button("Defaults", "The mod's own settings and colours (not saved until you press Save)", () -> {
                    TileDetailsMod.defaults(); sync(); say("Defaults (not saved yet)", OK); })
                .button("Save", "Use what is typed in the boxes, then keep the settings in mods/tiledetails.properties", this::save)
                .button("Close", "Close this window (td gui opens it again)", this::closePressed);
        g.footer().liveColour(() -> message, () -> messageColour);
    }

    /** the colour as it is set now, for the sample text: never black on the dark window */
    private static float[] swatch(int i) {
        int[] c = rgbOf(TileDetailsMod.get(TileDetailsMod.COLOUR_KEYS[i]));
        return new float[]{c[0] / 255f, c[1] / 255f, c[2] / 255f};
    }

    private static int[] rgbOf(String s) {
        String[] a = s.split(",");
        return new int[]{Integer.parseInt(a[0].trim()), Integer.parseInt(a[1].trim()), Integer.parseInt(a[2].trim())};
    }

    private static String get(String key) { return TileDetailsMod.get(key); }

    private void onOff(String label, String key, String hover) {
        grid.row().label(label).radio(hover, () -> Boolean.parseBoolean(get(key)), (v) -> {
            String err = TileDetailsMod.set(key, String.valueOf(v));
            if (err != null) { say(err, BAD); return; }
            say(label + " : " + (v ? "on" : "off") + " (not saved yet)", OK);
        });
    }

    // =========================================================================== settings
    private void load() {
        vals.clear();
        for (String k : new String[]{"show", "roadAhead", "roadWide", "steepLimit"}) vals.put(k, get(k));
        for (String k : TileDetailsMod.COLOUR_KEYS) for (String p : new String[]{".r", ".g", ".b", ".hex"}) vals.put(k + p, get(k + p));
    }

    private void sync() {
        load();
        for (Runnable r : syncs) r.run();
    }

    /** Enter in a text box */
    private void fieldEntered(String key, String s) {
        String err = TileDetailsMod.set(key, s);
        if (err != null) { say(err, BAD); return; }
        sync();
        say(key.replace('.', ' ') + " : " + get(key) + " (not saved yet)", OK);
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

    /** what is typed in the boxes and not entered yet; HEX wins over R G B when both were changed */
    private boolean applyFields() {
        List<String> keys = new ArrayList<>();
        for (String[] k : fieldKeys) keys.add(k[0]);
        keys.sort((a, b) -> Boolean.compare(a.endsWith(".hex"), b.endsWith(".hex")));
        for (String key : keys) {
            String t = box(key);
            if (t.equalsIgnoreCase(vals.get(key))) continue;
            String err = TileDetailsMod.set(key, t);
            if (err != null) { say(err, BAD); return false; }
        }
        sync();
        return true;
    }

    private void save() {
        if (!applyFields()) return;
        String r = TileDetailsMod.save();
        say(r, r.startsWith("Saved") ? OK : BAD);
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
        private static final int COL_W = 300, GAP = 18;

        private final class Item {
            final FlexComponent c; final int fixed; final int kind;   // kind: 0 plain, 1 text, 2 button
            Item(FlexComponent c, int fixed, int kind) { this.c = c; this.fixed = fixed; this.kind = kind; }
        }

        private final class Row {
            final int col; final List<Item> items = new ArrayList<>();
            Row(int col) { this.col = col; }
        }

        Grid(HeadsUpDisplay hud) {
            super("Tile Details controls");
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
            WurmInputField f = new WurmInputField("TileDetails_" + key, l, 1, 32);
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
            WurmDropDown d = new WurmDropDown("TileDetails_" + key, Math.max(0, i), names);
            final int[] last = {d.getValue()};
            ticks.add(() -> {
                if (d.getValue() != last[0]) {
                    last[0] = d.getValue();
                    vals.put(key, keys[last[0]]);
                    String err = TileDetailsMod.set(key, keys[last[0]]);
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

        int minWidth() { return 2 * COL_W + GAP + 14; }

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
            int colW = (inner - GAP) / 2;
            int[] colY = {4, 4};
            int footY = -1;
            for (Row r : rows) {
                if (r.col < 0) {
                    if (footY < 0) footY = Math.max(colY[0], colY[1]) + 4;
                    footY += layoutRow(r, x + 7, inner, y + footY, move);
                } else {
                    colY[r.col] += layoutRow(r, x + 7 + r.col * (colW + GAP), colW, y + colY[r.col], move);
                }
            }
            return footY < 0 ? Math.max(colY[0], colY[1]) : footY;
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
            super("TileDetailsText");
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
