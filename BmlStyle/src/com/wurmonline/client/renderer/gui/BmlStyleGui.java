/*
 * BML Style - a shared client library for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package com.wurmonline.client.renderer.gui;

import bmlstyle.BmlStyle;
import bmlstyle.ButtonLook;
import bmlstyle.FontSpec;
import com.wurmonline.client.options.Options;
import com.wurmonline.client.renderer.backend.Queue;
import com.wurmonline.client.renderer.gui.text.BmlStyleFonts;
import com.wurmonline.client.renderer.gui.text.TextFont;
import com.wurmonline.client.resources.textures.ResourceTexture;
import com.wurmonline.client.resources.textures.ResourceTextureLoader;
import org.w3c.dom.Element;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The parts of BML Style that touch the game's GUI classes (in the game's GUI package because the fields it
 * changes are package-only): button drawing, fonts, the chat tabs' fonts and brightness.
 */
public final class BmlStyleGui {

    private static final Map<WButton, ButtonLook> buttons = new WeakHashMap<>();
    private static final Map<WurmTextPanel, String> tabs = new WeakHashMap<>();
    private static final Map<String, TextFont> fonts = new HashMap<>();
    private static int fontGeneration = -1;
    private static String loadedSkin;
    private static ResourceTexture skin;

    private BmlStyleGui() { }

    // ---------- BML windows ----------

    public static void beforeParse(Element e) {
        BmlStyle.tag(e);
    }

    // ---------- live timers ----------

    private static final class Timer {
        final WurmTextPanel panel; final long end; final float r, g, b; int shown;
        BmlWindowComponent window; short id;
        Timer(WurmTextPanel p, int minutes, float r, float g, float b) {
            panel = p; end = System.currentTimeMillis() + minutes * 60000L; this.r = r; this.g = g; this.b = b; shown = minutes;
        }
    }
    private static final java.util.List<Timer> timers = new java.util.ArrayList<>();
    private static final java.util.List<Timer> pendingTimers = new java.util.ArrayList<>();
    private static long lastTick;

    private static void timerLabel(Element e, FlexComponent c) {
        if (!(c instanceof WurmTextPanel) || !"label".equals(e.getNodeName()) || !BmlStyle.liveTimers()) return;
        int min = BmlStyle.minutesOf(e.getAttribute("text"));
        if (min < 0) return;
        float r = 1, g = 1, b = 1;
        String col = e.getAttribute("color");
        if (col != null && !col.isEmpty()) {
            String[] p = col.split(",");
            if (p.length == 3) {
                r = Integer.parseInt(p[0].trim()) / 255f; g = Integer.parseInt(p[1].trim()) / 255f; b = Integer.parseInt(p[2].trim()) / 255f;
            }
        }
        pendingTimers.add(new Timer((WurmTextPanel) c, min, r, g, b));
    }

    /** once a minute (checked every second): rewrite the time labels of open windows */
    public static void tick(HeadsUpDisplay h) {
        long now = System.currentTimeMillis();
        if (now - lastTick < 1000 || timers.isEmpty()) return;
        lastTick = now;
        try {
            java.util.Iterator<Timer> it = timers.iterator();
            while (it.hasNext()) {
                Timer t = it.next();
                if (h.getBmlWindow(t.id) != t.window) { it.remove(); continue; }
                int left = (int) Math.ceil((t.end - now) / 60000.0);
                if (left < 0) left = 0;
                if (left == t.shown) continue;
                t.shown = left;
                t.panel.removeAllLines();
                t.panel.addLine(BmlStyle.timeText(left), t.r, t.g, t.b);
            }
        } catch (RuntimeException | LinkageError ignored) {
            timers.clear();
        }
    }

    public static void afterParse(Element e, FlexComponent c) {
        if (BmlStyle.active() && e != null) {
            try { timerLabel(e, c); } catch (RuntimeException ignored) { }
        }
        if (!BmlStyle.active() || !(c instanceof WButton) || e == null) return;
        try { builtButtons.put(e.getAttribute("text").trim(), (WButton) c); } catch (RuntimeException ignored) { }
        try {
            ButtonLook l = BmlStyle.button(e.getAttribute("id"), e.getAttribute("text"));
            if (l != null) buttons.put((WButton) c, l);
        } catch (RuntimeException ignored) {
        }
    }

    /** a text panel or list made while a styled window is built gets the rule's font (before text goes in) */
    public static void newComponent(WurmComponent c) {
        if (!BmlStyle.active() || c == null) return;
        try {
            TextFont f = font(BmlStyle.windowFont());
            if (f == null) return;
            if (c instanceof WurmTreeList) ((WurmTreeList<?>) c).changeText(f);
            else c.text = f;
        } catch (RuntimeException | LinkageError ignored) {
        }
    }

    /** true when the button was drawn here (the game's own drawing is then skipped) */
    public static boolean renderButton(WButton b, Queue q) {
        ButtonLook l = buttons.get(b);
        if (l == null || !BmlStyle.settings.buttons) return false;
        try {
            ResourceTexture t = skin();
            if (t == null) return false;
            boolean on = b.isEnabled();
            boolean down = (b.isCloseHovered || b.isDown()) && on;
            float k = down ? 0.6f : 1f;
            if (!b.hoverMode || b.hovered) {
                int bw = on && l.border >= 0 ? Math.max(0, Math.min(l.borderWidth, Math.min(b.width, b.height) / 3)) : 0;
                if (bw > 0) {
                    float[] bc = f(l.border);
                    b.drawTexture(q, t, bc[0], bc[1], bc[2], 1f, b.x, b.y, b.width, b.height, 0, 0, 256, 256);
                }
                float[] face = on ? new float[]{b.r, b.g, b.b} : f(l.offFace);
                b.drawTexture(q, t, face[0] * k, face[1] * k, face[2] * k, 1f,
                        b.x + bw, b.y + bw, b.width - 2 * bw, b.height - 2 * bw, 0, 0, 256, 256);
            }
            String label = b.label == null ? "" : b.label;
            int tx = b.x + Math.max(0, (b.width - b.text.getWidth(label)) / 2);
            b.text.moveTo(tx, b.y + (b.height - b.text.getHeight()) / 2 + b.text.getHeight() + (down ? 1 : 0));
            float[] c = f(on ? l.text : l.offText);
            b.text.paint(q, label, c[0], c[1], c[2], 1f);
            return true;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private static float[] f(int rgb) {
        return new float[]{((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f};
    }

    private static ResourceTexture skin() {
        String n = Options.guiSkins.options[Options.guiSkins.value()].toLowerCase(Locale.ENGLISH).replace(" ", "");
        if (!n.equals(loadedSkin)) {
            skin = ResourceTextureLoader.getTexture("img.gui.button.mainmenu." + n);
            loadedSkin = n;
        }
        return skin;
    }

    // ---------- extra buttons (handled here only; the server never hears of them) ----------

    private static final Map<BmlWindowComponent, Boolean> extended = new WeakHashMap<>();

    /**
     * An open window is about to be filled again with new content from the server (a quiet refresh): drop its
     * extra buttons and live timers, so the new content gets its own.
     */
    public static void forget(BmlWindowComponent w) {
        if (w == null) return;
        extended.remove(w);
        timers.removeIf(t -> t.window == w);
    }

    /** server buttons of the window being built, by their text */
    private static final Map<String, WButton> builtButtons = new HashMap<>();

    /** after the game built (or updated) a server window: add the rule's extra buttons under it, once */
    public static void windowBuilt(HeadsUpDisplay h, short id) {
        if (!pendingTimers.isEmpty()) {
            try {
                BmlWindowComponent w = h == null ? null : h.getBmlWindow(id);
                // an update of an open window keeps its first labels (the game reuses them), so keep their timers
                if (w != null && timers.stream().noneMatch(t -> t.window == w)) {
                    for (Timer t : pendingTimers) { t.window = w; t.id = id; timers.add(t); }
                }
            } catch (RuntimeException ignored) {
            }
            pendingTimers.clear();
        }
        java.util.List<bmlstyle.ExtraButton> extras = BmlStyle.takeExtras();
        java.util.Map<String, WButton> server = new HashMap<>(builtButtons);
        builtButtons.clear();
        if (extras == null || extras.isEmpty() || h == null) return;
        try {
            BmlWindowComponent w = h.getBmlWindow(id);
            if (w == null || extended.containsKey(w)) return;
            extended.put(w, Boolean.TRUE);
            FlexComponent old = w.getComponent();
            WurmArrayPanel row = new WurmArrayPanel(1);
            boolean inRow = false;
            for (final bmlstyle.ExtraButton x : extras) {
                WButton b = new WButton(" " + x.label + " ", new ButtonListener() {
                    @Override public void buttonPressed(WButton button) { }
                    @Override public void buttonClicked(WButton button) {
                        try { x.action.run(); } catch (RuntimeException e) { BmlStyle.say("That did not work: " + e.getMessage()); }
                    }
                });
                ButtonLook l = ButtonLook.standard();
                if (x.border >= 0) l.withBorder(x.border, 2);
                buttons.put(b, l);
                if (x.nextTo != null && beside(server.get(x.nextTo.trim()), b)) continue;
                row.addComponent(b);
                WurmTextPanel gap = new WurmTextPanel(false);
                gap.addLine(" ");
                row.addComponent(gap);
                inRow = true;
            }
            if (!inRow) return;
            WurmArrayPanel all = new WurmArrayPanel(0);
            if (old != null) all.addComponent(old);
            all.addComponent(row);
            w.setComponent(all);
        } catch (RuntimeException | LinkageError e) {
            java.util.logging.Logger.getLogger("BmlStyle").log(java.util.logging.Level.WARNING, "Could not add buttons to a window", e);
        }
    }

    /** puts b (with a small gap) just before the server button "target" in its row; false when it can't */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static boolean beside(WButton target, WButton b) {
        if (target == null || !(target.parent instanceof WurmArrayPanel)) return false;
        WurmArrayPanel row = (WurmArrayPanel) target.parent;
        int i = row.components.indexOf(target);
        if (i < 0) return false;
        WurmTextPanel gap = new WurmTextPanel(false);
        gap.addLine(" ");
        row.addComponent(b);
        row.addComponent(gap);
        row.components.remove(b);
        row.components.remove(gap);
        row.components.add(i, gap);
        row.components.add(i, b);
        row.performLayout();
        return true;
    }

    /** a line in the Event tab */
    public static void say(String text) {
        try { WurmComponent.hud.textMessage(":Event", 0.7f, 0.85f, 1f, text); } catch (RuntimeException | LinkageError ignored) { }
    }

    /** a chat command sent to the server exactly as if typed in the Local tab */
    public static void sendCommand(String command) {
        if (command == null || !command.startsWith("/")) return;
        WurmComponent.hud.world.getServerConnection().sendmessage5(":Local", command);
    }

    // ---------- chat tabs ----------

    public static void tabMade(String name, WurmTextPanel panel) {
        if (panel == null || name == null) return;
        tabs.put(panel, name);
        try {
            TextFont f = font(BmlStyle.chatFont(name));
            if (f != null) panel.text = f;
        } catch (RuntimeException | LinkageError ignored) {
        }
    }

    public static boolean noDim(Object panel) {
        if (!(panel instanceof WurmTextPanel)) return false;
        String n = tabs.get(panel);
        return n != null && BmlStyle.keepBright(n);
    }

    /** after a settings reload: chat tabs take their (new) font for new lines; windows on their next opening */
    public static void settingsChanged() {
        for (Map.Entry<WurmTextPanel, String> e : tabs.entrySet().toArray(new Map.Entry[0])) {
            try {
                TextFont f = font(BmlStyle.chatFont(e.getValue()));
                e.getKey().text = f != null ? f : TextFont.getText();
            } catch (RuntimeException | LinkageError ignored) {
            }
        }
    }

    static TextFont font(FontSpec s) {
        if (s == null) return null;
        if (fontGeneration != BmlStyle.settings.generation) { fonts.clear(); fontGeneration = BmlStyle.settings.generation; }
        String key = s.family + "|" + s.size + "|" + s.bold;
        if (fonts.containsKey(key)) return fonts.get(key);
        TextFont f = null;
        try {
            String family = s.family.isEmpty() ? "SansSerif" : s.family;
            int size = s.size > 0 ? s.size : Options.fontSizeDefault.value();
            f = BmlStyleFonts.make(family, s.bold, Math.max(8, Math.min(32, size)));
        } catch (RuntimeException | LinkageError ignored) {
        }
        fonts.put(key, f);
        return f;
    }

}
