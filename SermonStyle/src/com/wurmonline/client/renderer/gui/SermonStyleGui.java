/*
 * Sermon Style - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package com.wurmonline.client.renderer.gui;

import com.wurmonline.client.options.Options;
import com.wurmonline.client.renderer.backend.Queue;
import com.wurmonline.client.renderer.gui.text.SermonFonts;
import com.wurmonline.client.renderer.gui.text.TextFont;
import com.wurmonline.client.resources.textures.ResourceTexture;
import com.wurmonline.client.resources.textures.ResourceTextureLoader;
import org.w3c.dom.Element;
import sermonstyle.Settings;
import sermonstyle.Windows;

import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The parts of Sermon Style that touch the game's GUI classes. It lives in the game's GUI package because
 * the fields it changes (a component's font, a tree row's column colours, a button's label) are package-only.
 * Everything is only done while a sermon window is being built, or for the Sermon chat tab.
 */
public final class SermonStyleGui {

    private static final Pattern GAIN = Pattern.compile("^\\(?\\s*(\\d+(?:\\.\\d+)?)\\s*\\)?$");
    private static final Pattern DATE = Pattern.compile("^\\[?[A-Z][a-z]{2} \\d{1,2}, \\d{4}.*");
    private static final Set<WButton> buttons = Collections.newSetFromMap(new WeakHashMap<WButton, Boolean>());
    private static final Set<WurmTextPanel> sermonTabs = Collections.newSetFromMap(new WeakHashMap<WurmTextPanel, Boolean>());

    private static TextFont font;
    private static int fontGeneration = -1;
    private static String loadedSkin;
    private static ResourceTexture skin;

    private SermonStyleGui() { }

    // ---------- BML windows ----------

    /** before the game reads a BML tag: colour your name, your alts and empty slots in the tracker */
    public static void beforeParse(Element e) {
        if (!Windows.active() || e == null) return;
        try {
            String tag = e.getNodeName();
            if (!"label".equals(tag) && !"text".equals(tag)) return;
            String t = e.getAttribute("text");
            if (t == null) return;
            byte k = Windows.building() == Windows.HISTORY ? cellKind(t) : Settings.nameKind(t);
            if (k == 0 && Windows.building() == Windows.TRACKER && t.contains("Empty")) k = Settings.EMPTY;
            if (k != 0) e.setAttribute("color", Settings.bmlColour(k));
        } catch (RuntimeException ignored) {
        }
    }

    /** after the game made a widget from a BML tag: remember buttons for the Live map look */
    public static void afterParse(Element e, FlexComponent c) {
        if (!Windows.active() || c == null) return;
        // the column headers are disabled buttons (id "header..."): they keep the game's own look
        String id = e == null ? "" : e.getAttribute("id");
        if (id != null && id.startsWith("header")) return;
        if (c instanceof WButton && Settings.liveMapButtons) buttons.add((WButton) c);
    }

    /**
     * a text panel or tree list was just made (before any text is put in): while a sermon window is being
     * built it gets the chosen font, so lines are measured and wrapped with that font
     */
    public static void newComponent(WurmComponent c) {
        if (!Windows.active() || c == null) return;
        try {
            TextFont f = font();
            if (f == null) return;
            if (c instanceof WurmTreeList) ((WurmTreeList<?>) c).changeText(f);
            else c.text = f;
        } catch (RuntimeException | LinkageError ignored) {
        }
    }

    /** a Sermon History row: date dimmed, you and alts in your colours, gain on the colour scale */
    public static void treeRow(TreeListItem item, int cols) {
        if (Windows.building() != Windows.HISTORY || item == null) return;
        try {
            byte k = cellKind(item.getName());
            if (k != 0) {
                float[] c = Settings.rgb(k);
                item.setCustomColor(c[0], c[1], c[2]);
            }
            for (int i = 0; i < cols; i++) {
                k = cellKind(item.getParameter(i));
                if (k == 0) continue;
                float[] c = Settings.rgb(k);
                item.setColumnColor(i, c[0], c[1], c[2]);
            }
        } catch (RuntimeException ignored) {
        }
    }

    private static byte cellKind(String s) {
        if (s == null) return 0;
        String t = s.trim();
        if (t.isEmpty()) return 0;
        byte k = Settings.nameKind(t);
        if (k != 0) return k;
        Matcher m = GAIN.matcher(t);
        if (m.matches()) {
            try { return Settings.gainKind(Float.parseFloat(m.group(1))); } catch (NumberFormatException e) { return 0; }
        }
        if (DATE.matcher(t).matches()) return Settings.DATE;
        return 0;
    }

    // ---------- buttons: the Live map options window look ----------

    /** true when the button was drawn here (the game's own drawing is then skipped) */
    public static boolean renderButton(WButton b, Queue q) {
        if (!Settings.liveMapButtons || !buttons.contains(b)) return false;
        try {
            ResourceTexture t = skin();
            if (t == null) return false;
            boolean down = (b.isCloseHovered || b.isDown()) && b.isEnabled();
            boolean on = b.isEnabled();
            float k = down ? 0.5f : (on ? 1f : 0.85f);
            if (!b.hoverMode || b.hovered) b.drawTexture(q, t, b.r * k, b.g * k, b.b * k, 1f, b.x, b.y, b.width, b.height, 0, 0, 256, 256);
            String label = b.label == null ? "" : b.label;
            int tx = b.x + Math.max(0, (b.width - b.text.getWidth(label)) / 2);
            b.text.moveTo(tx, b.y + (b.height - b.text.getHeight()) / 2 + b.text.getHeight() + (down ? 1 : 0));
            float[] c = Settings.rgb(on ? Settings.BUTTON_TEXT : Settings.BUTTON_OFF);
            b.text.paint(q, label, c[0], c[1], c[2], 1f);
            return true;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private static ResourceTexture skin() {
        String n = Options.guiSkins.options[Options.guiSkins.value()].toLowerCase(Locale.ENGLISH).replace(" ", "");
        if (!n.equals(loadedSkin)) {
            skin = ResourceTextureLoader.getTexture("img.gui.button.mainmenu." + n);
            loadedSkin = n;
        }
        return skin;
    }

    // ---------- the Sermon chat tab ----------

    /** a chat tab was made: remember the Sermon tab's text panel and give it the chosen font */
    public static void tabMade(String name, WurmTextPanel panel) {
        if (panel == null || name == null || !name.equalsIgnoreCase(Settings.chatTab)) return;
        sermonTabs.add(panel);
        TextFont f = font();
        if (f != null) panel.text = f;
    }

    /** true: draw this panel's read lines at full brightness */
    public static boolean noDim(Object panel) {
        return Settings.noDimSermonTab && panel instanceof WurmTextPanel && sermonTabs.contains(panel);
    }

    /** after "sermonstyle reload": the Sermon tab gets the new font (for new lines; windows on next opening) */
    public static void settingsChanged() {
        TextFont f = font();
        TextFont use = f != null ? f : TextFont.getText();
        for (WurmTextPanel p : sermonTabs.toArray(new WurmTextPanel[0])) p.text = use;
    }

    /** the chosen font, or null for the game's own */
    static TextFont font() {
        if (fontGeneration != Settings.generation) {
            fontGeneration = Settings.generation;
            font = null;
            if (!Settings.fontName.isEmpty() || Settings.fontBold || Settings.fontSize > 0) {
                try {
                    String family = Settings.fontName.isEmpty() ? "SansSerif" : Settings.fontName;
                    int size = Settings.fontSize > 0 ? Settings.fontSize : Options.fontSizeDefault.value();
                    font = SermonFonts.make(family, Settings.fontBold, Math.max(8, Math.min(32, size)));
                } catch (RuntimeException | LinkageError e) {
                    font = null;
                }
            }
        }
        return font;
    }
}
