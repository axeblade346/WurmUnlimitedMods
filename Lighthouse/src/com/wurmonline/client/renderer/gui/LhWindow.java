/*
 * Lighthouse - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package com.wurmonline.client.renderer.gui;

import com.wurmonline.client.options.Options;
import com.wurmonline.client.renderer.backend.Queue;
import com.wurmonline.client.resources.textures.ResourceTexture;
import com.wurmonline.client.resources.textures.ResourceTextureLoader;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Shared look for the Lighthouse window: one column of rows (label, On/Off, text box, buttons), long text wraps
 * when the window is narrow. Lives in the game's gui package because the game's window parts are only visible from
 * there. Same layout code as the Guard Gear options window (by Axeblade).
 */
abstract class LhWindow extends WWindow {
    static final float[] GOLD = {0.85f, 0.71f, 0.42f};
    static final float[] GREY = {0.66f, 0.6f, 0.49f};
    static final float[] OK = {0f, 1f, 0f}, BAD = {1f, 0f, 0f};

    final HeadsUpDisplay hud;
    final Grid grid;
    String message = "";
    float[] messageColour = GREY;
    private boolean ready, enforcing;

    void say(String text, float[] colour) { message = text; messageColour = colour; }

    LhWindow(HeadsUpDisplay hud, String title, int columnWidth) {
        super(title, true);
        this.hud = hud;
        setTitle(title);
        resizable = true;
        closeable = true;
        grid = new Grid(title, columnWidth);
    }

    /** call at the end of the subclass constructor, after adding the controls */
    void finish() {
        grid.done();
        setInitialSize(grid.minWidth() + 16, grid.neededHeight(grid.minWidth()) + 37, false);
        setComponent(grid);
        ready = true;
        enforceMinimum();
        layout();
    }

    void enforceMinimum() {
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

    void tick() { }

    // =========================================================================== layout
    final class Grid extends ContainerComponent {
        private final List<Row> rows = new ArrayList<>();
        private final List<Runnable> ticks = new ArrayList<>();
        final List<WurmInputField> fields = new ArrayList<>();
        private FlexComponent[] children = new FlexComponent[0];
        private final int rowHeight;
        private final int colW;

        private final class Item {
            final FlexComponent c; final int fixed; final int kind;   // kind: 0 plain, 1 text, 2 button
            Item(FlexComponent c, int fixed, int kind) { this.c = c; this.fixed = fixed; this.kind = kind; }
        }

        private final class Row {
            final boolean footer; final List<Item> items = new ArrayList<>();
            Row(boolean footer) { this.footer = footer; }
        }

        Grid(String name, int colW) {
            super(name + " controls");
            this.colW = colW;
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
        Grid label(String s, int fixedWidth) { return add(new ColourText(s, null), fixedWidth, 1); }
        Grid live(Supplier<String> s, Supplier<float[]> c) { return add(new ColourText(s, c), -1, 1); }

        Grid onOff(String hover, Supplier<Boolean> get, Consumer<Boolean> set) {
            return choice(hover, new String[]{"On", "Off"}, () -> get.get() ? 0 : 1, (i) -> set.accept(i == 0));
        }

        /** radio buttons, one of them picked */
        Grid choice(String hover, String[] names, Supplier<Integer> get, Consumer<Integer> set) {
            RadioButtonGroup group = new RadioButtonGroup();
            WurmRadioButton[] b = new WurmRadioButton[names.length];
            for (int i = 0; i < names.length; i++) {
                b[i] = new WurmRadioButton(names[i], group);
                group.add(b[i]);
                b[i].setHoverString(hover);
            }
            final int[] last = {get.get()};
            group.click(b[Math.max(0, Math.min(b.length - 1, last[0]))]);
            ticks.add(() -> {
                int now = 0;
                for (int i = 0; i < b.length; i++) if (group.getCheckedRadioButton() == b[i]) now = i;
                if (now != last[0]) { last[0] = now; set.accept(now); }
                int want = get.get();
                if (want != last[0] && want >= 0 && want < b.length) { last[0] = want; group.click(b[want]); }
            });
            for (int i = 0; i < names.length; i++) add(b[i], text.getWidth(names[i]) + 26, 1);
            return this;
        }

        /** a text box; enter = onEnter(text) */
        WurmInputField field(String id, int chars, String hover, String start, Consumer<String> onEnter) {
            InputFieldListener l = new InputFieldListener() {
                @Override public void handleInput(String s) { onEnter.accept(s.trim()); }
                @Override public void handleInputChanged(WurmInputField f, String s) { }
                @Override public void handleEscape(WurmInputField f) { hud.stopTyping(); }
            };
            WurmInputField f = new WurmInputField("Lighthouse_" + id, l, 1, 400);
            f.simpleInput = true;
            f.prompt = "";
            f.setText(start);
            // (text boxes have no hover text in this game version)
            fields.add(f);
            add(f, chars <= 0 ? -1 : text.getWidth("0") * chars + 14, 0);
            return f;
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

        int minWidth() { return colW + 14; }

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
            try { tick(); } catch (RuntimeException e) { /* not ready */ }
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
            for (WurmInputField f : fields) if (f.hasKbFocus) hud.stopTyping();
        }
    }

    /** text in a colour (null = the normal text colour), wrapped onto as many lines as its width needs */
    static final class ColourText extends FlexComponent {
        private static final int[][] OUTLINE = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        private final Supplier<String> textOf;
        private final Supplier<float[]> colour;

        ColourText(String s, Supplier<float[]> colour) { this(() -> s, colour); }

        ColourText(Supplier<String> s, Supplier<float[]> colour) {
            super("LighthouseText");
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

    /** the game's main-menu button look, darker, with light text in the middle */
    static final class Button extends WButton {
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
            float k = !isEnabled() ? 0.25f : down ? 0.3f : 0.5f;
            if (t != null) {
                if (!hoverMode || hovered) drawTexture(q, t, r * k, g * k, b * k, 1f, x, y, width, height, 0, 0, 256, 256);
            } else {
                String keep = label;
                try { label = ""; super.renderComponent(q, f); } finally { label = keep; }
            }
            int tx = x + Math.max(0, (width - text.getWidth(label)) / 2);
            text.moveTo(tx, y + (height - text.getHeight()) / 2 + text.getHeight() + (down ? 1 : 0));
            float c = isEnabled() ? 1f : 0.6f;
            text.paint(q, label, c, c * 0.95f, c * 0.82f, 1f);
        }
    }
}
