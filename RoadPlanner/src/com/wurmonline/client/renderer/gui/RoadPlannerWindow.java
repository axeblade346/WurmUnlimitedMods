package com.wurmonline.client.renderer.gui;

import com.wurmonline.client.options.Options;
import com.wurmonline.client.renderer.backend.Queue;
import com.wurmonline.client.resources.textures.ResourceTexture;
import com.wurmonline.client.resources.textures.ResourceTextureLoader;
import com.wurmonline.client.settings.SavePosManager;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Road planner window, opened from the game's Options menu (made like Thource's third person camera window):
 * a normal game window built from the game's own checkboxes, fields and buttons. Every control only runs
 * the mod's own console command, so the window and the console always agree.
 * Lives in the game's gui package because the game's window parts are only visible from there.
 */
public final class RoadPlannerWindow extends WWindow {
    private static final String TITLE = "Road planner";
    private final HeadsUpDisplay display;
    private final Rows rows;
    private boolean ready, enforcing;

    /** called once the game's HUD exists: adds the window to the Options menu (closed until picked there) */
    public static void attach(Object hud) throws Exception {
        HeadsUpDisplay h = (HeadsUpDisplay) hud;
        MainMenu mainMenu = (MainMenu) field(h, "mainMenu");
        @SuppressWarnings("unchecked") List<WurmComponent> list = (List<WurmComponent>) field(h, "components");
        SavePosManager savePos = (SavePosManager) field(h, "savePosManager");
        for (java.util.Map.Entry<WButton, WurmComponent> e : mainMenu.getMenuSet()) if (e.getValue() instanceof RoadPlannerWindow) return;
        RoadPlannerWindow w = new RoadPlannerWindow(h);
        mainMenu.registerComponent(TITLE, w);
        // not opened here: the game opens it at login only if it was open when you last logged out (saved with its position)
        savePos.registerAndRefresh(w, "roadplannerwindow");
        w.enforceMinimum();
    }

    private static Object field(Object o, String name) throws Exception {
        Class<?> c = o.getClass();
        while (c != null) {
            try { Field f = c.getDeclaredField(name); f.setAccessible(true); return f.get(o); }
            catch (NoSuchFieldException e) { c = c.getSuperclass(); }
        }
        throw new NoSuchFieldException(name);
    }

    private RoadPlannerWindow(HeadsUpDisplay hud) {
        super(TITLE, true);
        this.display = hud;
        setTitle(TITLE);
        resizable = true;
        closeable = true;
        rows = new Rows(hud);
        build(rows);
        rows.done();
        setInitialSize(Math.max(rows.minWidth() + 16, 300), rows.minHeight() + 37, false);
        setComponent(rows);
        ready = true;
        enforceMinimum();
        layout();
    }

    private void enforceMinimum() {
        if (!ready || enforcing) return;
        int w = Math.max(width, Math.min(SCREEN_WIDTH, rows.minWidth() + 8));
        int h = minimized ? height : Math.max(height, Math.min(SCREEN_HEIGHT, rows.minHeight() + 37));
        if (w != width || h != height) {
            enforcing = true;
            try { setLocation(x, y, w, h); } finally { enforcing = false; }
        }
    }

    @Override
    void componentResized() { enforceMinimum(); super.componentResized(); }

    @Override
    public void closePressed() { rows.cancelEditing(); display.toggleComponent(this); }

    // =========================================================================== the window's rows
    private static String radius = "64", name = "";

    private static void build(Rows r) {
        r.row().check("Remember terrain, buildings and trees as you travel", "rp record on|off. Off: nothing new is remembered and autosave pauses",
                roadplanner.RoadPlanner::uiRecord, (v) -> roadplanner.RoadPlanner.uiCommand("rp record " + (v ? "on" : "off")));
        r.row().check("Autosave every", "rp autosave <tiles>|off: the area around you is saved to RoadPlanner\\autosave as you move",
                roadplanner.RoadPlanner::uiAutosaveOn, (v) -> roadplanner.RoadPlanner.uiCommand("rp autosave " + (v ? "on" : "off")))
            .field("Autosave tiles", "Tiles to move between autosaves (10-500); Enter to set", 5,
                () -> String.valueOf(roadplanner.RoadPlanner.uiAutosaveTiles()), (v) -> roadplanner.RoadPlanner.uiCommand("rp autosave " + v))
            .label("tiles moved");
        r.row().check("Save my /gps readings to the CSV", "rp readings on|off",
                roadplanner.RoadPlanner::uiReadings, (v) -> roadplanner.RoadPlanner.uiCommand("rp readings " + (v ? "on" : "off")));
        r.row().label("Track name").field("Track name", "rp track <name>: the next readings go in this track; empty for none; Enter to set", 0,
                roadplanner.RoadPlanner::uiTrack, (v) -> roadplanner.RoadPlanner.uiCommand("rp track " + v));
        r.row().label("Export radius").field("Export radius", "Tiles in each direction for Export area (4-1024)", 5,
                () -> radius, (v) -> radius = v.isEmpty() ? "64" : v)
            .label("name").field("Export name", "Start of the file name (letters, digits, - and _); empty for 'area'", 0,
                () -> name, (v) -> name = v);
        r.row().button("Export area", "rp export <radius> <name>: the area around you", () -> roadplanner.RoadPlanner.uiCommand("rp export " + radius + (name.isEmpty() ? "" : " " + name)), null)
            .button("Export all", "rp export all <name>: everything remembered since you logged in", () -> roadplanner.RoadPlanner.uiCommand("rp export all" + (name.isEmpty() ? "" : " " + name)), null)
            .button("Status", "rp status, in the console", () -> roadplanner.RoadPlanner.uiCommand("rp status"), null)
            .button("Clear memory", "rp clear: forget the remembered terrain (saved files stay)", () -> roadplanner.RoadPlanner.uiCommand("rp clear"),
                "Forget all the terrain, buildings and trees remembered since you logged in? Saved files stay.");
        r.row().liveLabel(roadplanner.RoadPlanner::uiMemory);
        r.row().liveLabel(roadplanner.RoadPlanner::uiLastMessage);
    }

    // =========================================================================== layout and controls
    /** rows of controls; each item has a fixed width (from its text) or shares what is left (flex) */
    private static final class Rows extends ContainerComponent {
        private final HeadsUpDisplay hud;
        private final List<List<Item>> rows = new ArrayList<>();
        private final List<Runnable> ticks = new ArrayList<>();
        private final List<WurmInputField> fields = new ArrayList<>();
        private FlexComponent[] children = new FlexComponent[0];
        private final int rowHeight;

        private static final class Item {
            final FlexComponent c; final int fixed; final boolean check;
            Item(FlexComponent c, int fixed, boolean check) { this.c = c; this.fixed = fixed; this.check = check; }
        }

        Rows(HeadsUpDisplay hud) {
            super("Road planner controls");
            this.hud = hud;
            rowHeight = Math.max(23, text.getHeight() + 9);
        }

        Rows row() { rows.add(new ArrayList<>()); return this; }

        private Rows add(FlexComponent c, int fixed, boolean check) {
            if (rows.isEmpty()) row();
            rows.get(rows.size() - 1).add(new Item(c, fixed, check));
            return this;
        }

        /** fixed text */
        Rows label(String s) { return add(new WurmLabel(s), text.getWidth(s) + 8, false); }

        /** text that follows the mod (e.g. a status line), sharing the row's free width */
        Rows liveLabel(Supplier<String> value) {
            WurmLabel l = new WurmLabel("");
            ticks.add(() -> { String v = value.get(); l.setLabel(v == null ? "" : v); });
            return add(l, -1, false);
        }

        /** a tick box: shows the mod's state, and runs on(true/false) when clicked */
        Rows check(String s, String hover, BooleanSupplier state, Consumer<Boolean> on) {
            WCheckBox b = new WCheckBox(s);
            b.setHoverString(hover);
            b.checked = state.getAsBoolean();
            final boolean[] last = { b.checked };
            ticks.add(() -> {
                if (b.checked != last[0]) on.accept(b.checked);
                last[0] = b.checked = state.getAsBoolean();
            });
            return add(b, text.getWidth(s) + 32, true);
        }

        /** a text box: shows the mod's value; Enter runs set(text) */
        Rows field(String name, String hover, int chars, Supplier<String> value, Consumer<String> set) {
            final WurmInputField[] box = new WurmInputField[1];
            InputFieldListener l = new InputFieldListener() {
                @Override public void handleInput(String s) { set.accept(s.trim()); box[0].setTextMoveToEnd(value.get()); }
                @Override public void handleInputChanged(WurmInputField f, String s) { }
                @Override public void handleEscape(WurmInputField f) { hud.stopTyping(); f.setTextMoveToEnd(value.get()); }
            };
            WurmInputField f = new WurmInputField(name, l, 1, 64);
            box[0] = f;
            f.simpleInput = true;
            f.prompt = "";
            f.setText(value.get());
            fields.add(f);
            ticks.add(() -> { if (!f.hasKbFocus) { String v = value.get(); if (!v.equals(f.getText())) f.setTextMoveToEnd(v); } });
            return add(f, chars <= 0 ? -1 : text.getWidth("0") * chars + 14, false);
        }

        /** a button; confirm != null asks first */
        Rows button(String s, String hover, Runnable run, String confirm) {
            ButtonListener l = new ButtonListener() {
                @Override public void buttonPressed(WButton b) { }
                @Override public void buttonClicked(WButton b) { run.run(); }
            };
            Button b = new Button(s, l);
            b.setHoverString(hover);
            b.setTextColor(0f, 0f, 0f);
            if (confirm != null) { b.setConfirm(true); b.setConfirmMessage(confirm); b.setConfirmQuestion("Are you sure?"); }
            return add(b, Math.max(text.getWidth(s) + 22, 30), false);
        }

        void done() {
            List<FlexComponent> all = new ArrayList<>();
            for (List<Item> r : rows) for (Item i : r) { i.c.parent = this; i.c.sizeFlags = 0; all.add(i.c); }
            children = all.toArray(new FlexComponent[0]);
        }

        int minWidth() {
            int w = 0;
            for (List<Item> r : rows) {
                int s = 0;
                for (Item i : r) s += (i.fixed > 0 ? i.fixed : 60) + 5;
                w = Math.max(w, s);
            }
            return w + 14;
        }

        int minHeight() { return rows.size() * rowHeight + 10; }

        @Override void childResized(FlexComponent c) { }

        @Override
        void performLayout() {
            if (children == null || height < rowHeight) return;
            int left = x + 7, top = y + 4, w = Math.max(1, width - 14);
            for (int ri = 0; ri < rows.size(); ri++) {
                List<Item> r = rows.get(ri);
                int fixed = 0, flex = 0;
                for (Item i : r) { if (i.fixed > 0) fixed += i.fixed; else flex++; }
                int gaps = Math.max(0, r.size() - 1) * 5;
                int share = flex == 0 ? 0 : Math.max(20, (w - fixed - gaps) / flex);
                boolean allButtons = true;
                for (Item i : r) allButtons &= i.c instanceof WButton;
                int even = r.isEmpty() ? 0 : Math.max(20, (w - gaps) / r.size());   // a row of buttons fills the width evenly
                int cx = left, yy = top + ri * rowHeight;
                for (int k = 0; k < r.size(); k++) {
                    Item i = r.get(k);
                    int iw = allButtons ? even : i.fixed > 0 ? i.fixed : share;
                    if (i.check || i.c instanceof WurmLabel) {
                        int h = i.c.text.getHeight() + 1;
                        i.c.setLocation(cx, yy + (rowHeight - h) / 2, Math.max(1, iw), h);
                    } else if (i.c instanceof WButton) {
                        int h = i.c.text.getHeight();
                        i.c.setLocation(cx, yy + (rowHeight - 2 - h) / 2, Math.max(1, iw), h);
                    } else {
                        i.c.setLocation(cx, yy, Math.max(1, iw), rowHeight - 2);
                    }
                    cx += iw + 5;
                }
            }
        }

        @Override
        public void gameTick() {
            for (Runnable t : ticks) { try { t.run(); } catch (RuntimeException e) { /* the mod isn't ready yet */ } }
            for (FlexComponent c : children) c.gameTick();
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
            for (WurmInputField f : fields) if (f.hasKbFocus) hud.stopTyping();
        }
    }

    /** the game's main-menu button look, text centred (as in the third person camera window) */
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
