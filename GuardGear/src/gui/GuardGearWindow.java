package com.wurmonline.client.renderer.gui;

import com.wurmonline.client.options.Options;
import com.wurmonline.client.renderer.backend.Queue;
import com.wurmonline.client.resources.textures.ResourceTexture;
import com.wurmonline.client.resources.textures.ResourceTextureLoader;
import com.wurmonline.client.settings.SavePosManager;
import guardgear.GuardGear;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * "Guard Gear options" window (Options menu; console: guardgear gui). On/Off buttons change things straight away;
 * text boxes on Enter or Apply; Save writes them to guardgear.properties (only those lines change, comments stay);
 * Reset goes back to the file; Refresh runs the console's refresh command.
 * Lives in the game's gui package because the game's window parts are only visible from there.
 * Guard Gear, by Axeblade (built the same way as the Live map options window).
 */
public final class GuardGearWindow extends WWindow {

    private static final String TITLE = "Guard Gear options";
    private static final Path FILE = Paths.get("mods", "guardgear.properties");
    private static final float[] GOLD = {0.85f, 0.71f, 0.42f};
    private static final float[] GREY = {0.66f, 0.6f, 0.49f};
    private static final float[] OK = {0f, 1f, 0f}, BAD = {1f, 0f, 0f};

    private static final String[][] DEFAULTS = {
            {"enabled", "true"}, {"tabard", "true"}, {"label", "true"}, {"label.all", "false"},
            {"label.text", "Guard"}, {"label.colour", "#FFCC33"}, {"label.size", "0"}, {"label.range", "80"}, {"label.height", "1.95"}};

    private final Map<String, String> vals = new LinkedHashMap<>();
    private final HeadsUpDisplay hud;
    private final Grid grid;
    private final List<Runnable> syncs = new ArrayList<>();
    private final List<String> fieldKeys = new ArrayList<>();
    private final List<WurmInputField> fieldBoxes = new ArrayList<>();
    private String message = "Changes show straight away. Save keeps them for next login.";
    private float[] messageColour = GREY;
    private boolean ready, enforcing;

    private void say(String text, float[] colour) { message = text; messageColour = colour; }

    public static GuardGearWindow attach(HeadsUpDisplay h) throws Exception {
        MainMenu mainMenu = (MainMenu) field(h, "mainMenu");
        @SuppressWarnings("unchecked") List<WurmComponent> list = (List<WurmComponent>) field(h, "components");
        SavePosManager savePos = (SavePosManager) field(h, "savePosManager");
        for (java.util.Map.Entry<WButton, WurmComponent> e : mainMenu.getMenuSet()) if (e.getValue() instanceof GuardGearWindow) return (GuardGearWindow) e.getValue();
        GuardGearWindow w = new GuardGearWindow(h);
        mainMenu.registerComponent(TITLE, w);
        // not opened here: the game opens it at login only if it was open when you last logged out (saved with its position)
        savePos.registerAndRefresh(w, "guardgearoptions");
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

    private GuardGearWindow(HeadsUpDisplay hud) {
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
        g.header("Guards with gear");
        onOff("Show guards' gear", "enabled", "On: guards that wear or hold gear are drawn as a player-type body in that gear. "
                + "Off: guards seen from now on keep the normal look (guards already dressed stay so until they reload)");
        onOff("Kingdom tabard", "tabard", "A kingdom tabard over the armour of guards with gear (only on your screen; guards can't wear one on the server)");
        g.header("Text above guards");
        onOff("Show text", "label", "Text above guards' heads, so they don't look like players' characters");
        onOff("Also guards without gear", "label.all", "On: every tower and kingdom guard. Off: only guards with gear");
        g.row().label("Text").field("label.text", 14, "The text shown, e.g. Guard");
        g.row().colourLabel("Text colour", () -> {
            float[] c = GuardGear.parseColour(vals.get("label.colour"));
            return c != null ? c : new float[]{1f, 1f, 1f};
        }).field("label.colour", 9, "#HEX_Colour, HEX_Colour or R,G,B, e.g. #FFCC33, FFCC33 or 255,204,51");
        g.row().label("Text size").field("label.size", 5, "Not used for now: the text uses the game's normal font");
        g.row().label("Range").field("label.range", 5, "Only guards closer than this to the camera get the text").label("m");
        g.row().label("Height above feet").field("label.height", 5, "Raise or lower the text (metres above the guard's feet)").label("m");

        g.footer().button("Refresh", "Runs the console's refresh command (redraws the world)", this::refresh)
                .button("Apply", "Use what is typed in the text boxes", () -> { if (applyFields()) say("Text boxes applied (not saved yet)", OK); });
        g.footer().button("Save to guardgear.properties", "Apply, then keep these settings for next login", this::save)
                .button("Reset", "Go back to what is saved in guardgear.properties", this::reset);
        g.footer().liveColour(() -> message, () -> messageColour);
    }

    private void onOff(String label, String key, String hover) {
        grid.row().label(label).radio(hover, () -> Boolean.parseBoolean(vals.get(key)), (v) -> {
            vals.put(key, String.valueOf(v));
            apply(key);
            say(key + " : " + (v ? "on" : "off") + " (not saved yet)", OK);
        });
    }

    private void refresh() {
        try {
            hud.console.handleInput("refresh", false);
            say("Refresh sent", OK);
        } catch (Throwable e) {
            say("Could not run refresh : " + e.getMessage(), BAD);
        }
    }

    // =========================================================================== settings
    /** reads guardgear.properties line by line (Properties would treat the # in colours specially) */
    private void load() {
        for (String[] d : DEFAULTS) vals.put(d[0], d[1]);
        try {
            for (String line : Files.readAllLines(FILE, StandardCharsets.UTF_8)) {
                String l = line.startsWith("﻿") ? line.substring(1) : line;
                if (l.trim().startsWith("#")) continue;
                int eq = l.indexOf('=');
                if (eq <= 0) continue;
                String k = l.substring(0, eq).trim();
                if (vals.containsKey(k)) vals.put(k, l.substring(eq + 1).trim());
            }
        } catch (Exception e) {
            say("Could not read mods/guardgear.properties : " + e.getMessage(), BAD);
        }
    }

    /** puts one setting into Guard Gear; false (with a message) if the text isn't understood */
    private boolean apply(String key) {
        String v = vals.get(key);
        switch (key) {
            case "tabard": GuardGear.setTabard(Boolean.parseBoolean(v)); return true;
            case "label.colour":
                if (GuardGear.parseColour(v) == null) { say(key + " : not a colour (use #HEX_Colour, HEX_Colour or R,G,B)", BAD); return false; }
                break;
            case "label.size":
                try { Integer.parseInt(v); } catch (NumberFormatException e) { say(key + " : not a whole number", BAD); return false; }
                break;
            case "label.range":
            case "label.height":
                try { Float.parseFloat(v); } catch (NumberFormatException e) { say(key + " : not a number of metres", BAD); return false; }
                break;
            default: break;
        }
        GuardGear.setting(key, v);
        return true;
    }

    private boolean applyFields() {
        boolean ok = true;
        for (int i = 0; i < fieldBoxes.size(); i++) {
            String key = fieldKeys.get(i);
            String t = fieldBoxes.get(i).getText() == null ? "" : fieldBoxes.get(i).getText().trim();
            String old = vals.get(key);
            vals.put(key, t);
            if (!apply(key)) { vals.put(key, old); ok = false; }
        }
        return ok;
    }

    private void save() {
        if (!applyFields()) return;
        try {
            List<String> lines = new ArrayList<>(Files.readAllLines(FILE, StandardCharsets.UTF_8));
            for (Map.Entry<String, String> e : vals.entrySet()) {
                Pattern p = Pattern.compile("\\s*" + Pattern.quote(e.getKey()) + "\\s*=.*");
                boolean found = false;
                for (int i = 0; i < lines.size(); i++) {
                    if (!p.matcher(lines.get(i)).matches()) continue;
                    if (found) { lines.remove(i--); continue; }
                    lines.set(i, e.getKey() + "=" + e.getValue());
                    found = true;
                }
                if (!found) lines.add(e.getKey() + "=" + e.getValue());
            }
            Path tmp = Paths.get(FILE + ".part");
            Files.write(tmp, String.join("\r\n", lines).concat("\r\n").getBytes(StandardCharsets.UTF_8));
            Files.move(tmp, FILE, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            say("Saved in mods/guardgear.properties", OK);
        } catch (Exception e) {
            say("Could not save mods/guardgear.properties : " + e.getMessage(), BAD);
        }
    }

    private void reset() {
        load();
        for (String[] d : DEFAULTS) apply(d[0]);
        for (Runnable r : syncs) r.run();
        say("Back to what is saved in mods/guardgear.properties", OK);
    }

    // =========================================================================== layout
    /** one column of rows, then full-width footer rows; each item has a fixed width or shares what is left */
    private final class Grid extends ContainerComponent {
        private final HeadsUpDisplay hud;
        private final List<Row> rows = new ArrayList<>();
        private final List<Runnable> ticks = new ArrayList<>();
        private FlexComponent[] children = new FlexComponent[0];
        private final int rowHeight;
        private static final int COL_W = 330;

        private final class Item {
            final FlexComponent c; final int fixed; final int kind;   // kind: 0 plain, 1 text, 2 button
            Item(FlexComponent c, int fixed, int kind) { this.c = c; this.fixed = fixed; this.kind = kind; }
        }

        private final class Row {
            final boolean footer; final List<Item> items = new ArrayList<>();
            Row(boolean footer) { this.footer = footer; }
        }

        Grid(HeadsUpDisplay hud) {
            super("Guard Gear options controls");
            this.hud = hud;
            rowHeight = Math.max(22, text.getHeight() + 8);
        }

        Grid row() { rows.add(new Row(false)); return this; }
        Grid footer() { rows.add(new Row(true)); return this; }

        private Grid add(FlexComponent c, int fixed, int kind) {
            if (rows.isEmpty()) row();
            rows.get(rows.size() - 1).items.add(new Item(c, fixed, kind));
            return this;
        }

        Grid header(String s) { row(); return add(new ColourText(s, () -> GOLD), -1, 1); }
        Grid label(String s) { return add(new ColourText(s, null), -1, 1); }
        Grid colourLabel(String s, Supplier<float[]> c) { return add(new ColourText(s, c), -1, 1); }
        Grid liveColour(Supplier<String> s, Supplier<float[]> c) { return add(new ColourText(s, c), -1, 1); }

        Grid radio(String hover, Supplier<Boolean> get, java.util.function.Consumer<Boolean> set) {
            RadioButtonGroup group = new RadioButtonGroup();
            WurmRadioButton on = new WurmRadioButton("On", group);
            WurmRadioButton off = new WurmRadioButton("Off", group);
            group.add(on);
            group.add(off);
            on.setHoverString(hover);
            off.setHoverString(hover);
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

        Grid field(String key, int chars, String hover) {
            InputFieldListener l = new InputFieldListener() {
                @Override public void handleInput(String s) {
                    String old = vals.get(key);
                    vals.put(key, s.trim());
                    if (apply(key)) say(key + " : " + (s.trim().isEmpty() ? "empty" : s.trim()) + " (not saved yet)", OK);
                    else vals.put(key, old);
                }
                @Override public void handleInputChanged(WurmInputField f, String s) { }
                @Override public void handleEscape(WurmInputField f) { hud.stopTyping(); f.setTextMoveToEnd(vals.get(key)); }
            };
            WurmInputField f = new WurmInputField("GuardGearOpt_" + key, l, 1, 32);
            f.simpleInput = true;
            f.prompt = "";
            f.setText(vals.get(key));
            fieldKeys.add(key);
            fieldBoxes.add(f);
            syncs.add(() -> f.setTextMoveToEnd(vals.get(key)));
            return add(f, text.getWidth("0") * chars + 14, 0);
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

        void done() {
            List<FlexComponent> all = new ArrayList<>();
            for (Row r : rows) for (Item i : r.items) { i.c.parent = this; i.c.sizeFlags = 0; all.add(i.c); }
            children = all.toArray(new FlexComponent[0]);
        }

        int minWidth() { return COL_W + 14; }

        int neededHeight(int w) { return place(w, false) + 4; }

        @Override void childResized(FlexComponent c) { }

        @Override
        void performLayout() {
            if (children == null || width < 20) return;
            place(width, true);
        }

        private int place(int fullWidth, boolean move) {
            int inner = Math.max(1, fullWidth - 14);
            int yy = 4;
            boolean inFooter = false;
            for (Row r : rows) {
                if (r.footer && !inFooter) { yy += 4; inFooter = true; }
                yy += layoutRow(r, x + 7, inner, y + yy, move);
            }
            return yy;
        }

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

    /** text in a colour (null = the normal text colour), wrapped onto as many lines as its width needs */
    private static final class ColourText extends FlexComponent {
        private static final int[][] OUTLINE = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        private final Supplier<String> textOf;
        private final Supplier<float[]> colour;

        ColourText(String s, Supplier<float[]> colour) { this(() -> s, colour); }

        ColourText(Supplier<String> s, Supplier<float[]> colour) {
            super("GuardGearOptText");
            this.textOf = s;
            this.colour = colour;
            setSize(text.getWidth(String.valueOf(s.get())) + 8, text.getHeight() + 1);
        }

        private String current() {
            try { String s = textOf.get(); return s == null ? "" : s; } catch (RuntimeException e) { return ""; }
        }

        int lineCount(int w) { return Math.max(1, wrap(current(), w).size()); }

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
