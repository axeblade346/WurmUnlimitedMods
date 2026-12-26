/*
 * Lighthouse - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package com.wurmonline.client.renderer.gui;

import com.wurmonline.client.renderer.GroundItemData;
import com.wurmonline.client.settings.SavePosManager;
import lighthouse.Lamps;
import lighthouse.Name;
import lighthouse.Rename;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Right-click a street lamp > Lighthouse... : its name, beams and pulse. Always starts closed. */
public final class LighthouseWindow extends LhWindow {
    private static volatile LighthouseWindow window;
    private static long askedFor;
    private static boolean may;

    private long target;
    private boolean mayRename = true;
    private String lampName = "";
    private WurmInputField name;
    private int beams = 1;
    private boolean pulse;

    public static void attach(HeadsUpDisplay h) {
        try {
            if (window != null && window.hud == h) return;
            LighthouseWindow w = new LighthouseWindow(h);
            Field f = HeadsUpDisplay.class.getDeclaredField("savePosManager");
            f.setAccessible(true);
            ((SavePosManager) f.get(h)).registerAndRefresh(w, "lighthousewindow");    // its place only, see tick()
            w.enforceMinimum();
            window = w;
        } catch (Throwable t) {
            Logger.getLogger("Lighthouse").log(Level.WARNING, "The Lighthouse window is not there", t);
        }
    }

    /** what the server's own menu for this lamp said */
    public static void mayRename(long id, boolean yes) {
        askedFor = id;
        may = yes;
    }

    private boolean isOpen() {
        return hud.getComponents().contains(this);
    }

    public static void open(long id) {
        LighthouseWindow w = window;
        if (w == null) return;
        w.target = id;
        w.mayRename = askedFor != id || may;
        w.read();
        if (w.mayRename) w.say("", GREY);
        else w.say("You cannot rename this lamp : only its last owner (or a GM) can.", BAD);
        if (!w.isOpen()) w.hud.toggleComponent(w);
        if (!w.mayRename) return;
        try {                                                               // ready to type the name
            Method m = HeadsUpDisplay.class.getDeclaredMethod("setKeyboardFocus", WurmInputField.class);
            m.setAccessible(true);
            m.invoke(w.hud, w.name);
            w.hud.startTyping();
        } catch (Throwable t) { /* click the box instead */ }
    }

    /** the lamp as it is now. A lamp without a name starts as a lighthouse */
    private void read() {
        GroundItemData data = Lamps.street(target);
        if (data == null) return;
        lampName = data.getName();
        String text = data.getDescription() == null ? "" : data.getDescription().trim();
        Name n = Name.parse(text);
        boolean lighthouse = Name.lighthouse(text);
        name.setTextMoveToEnd(text.isEmpty() ? "Lighthouse" : lighthouse ? n.base : text);
        beams = lighthouse && n.beams > 0 ? n.beams : Name.normalBeams();
        pulse = lighthouse && n.pulse;
    }

    public static void renamed(long id, String text, boolean good) {
        LighthouseWindow w = window;
        if (w == null) return;
        if (w.isOpen() && w.target == id) {
            w.say(text, good ? OK : BAD);
            if (good) w.read();
        } else {
            w.hud.textMessage(":Event", good ? 0.6f : 1f, good ? 1f : 0.3f, good ? 0.6f : 0.3f, "Lighthouse : " + text);
        }
    }

    private LighthouseWindow(HeadsUpDisplay hud) {
        super(hud, "Lighthouse", 400);
        Grid g = grid;
        g.row().live(() -> lampName, () -> GOLD);
        g.row().label("Name", 70);
        name = g.field("name", 0, "", "Lighthouse", (s) -> rename());
        String[] counts = new String[Name.MOST_BEAMS];
        for (int i = 0; i < counts.length; i++) counts[i] = "" + (i + 1);
        g.row().label("Beams", 70).choice("How many beams, spread evenly round the lamp", counts, () -> beams - 1, (i) -> beams = i + 1);
        g.row().label("Pulse", 70).onOff("The light slowly dims to off and comes back to full", () -> pulse, (b) -> pulse = b);
        g.row().live(this::preview, () -> wrong() == null ? GREY : BAD);
        g.footer().button("Rename", "Gives the lamp this name (Enter in the box does the same)", this::rename)
                .button("Close", "Close this window", this::closePressed);
        g.footer().live(() -> message, () -> messageColour);
        finish();
    }

    /** opened at login because it was open at logout : it has no lamp then, so it closes */
    @Override
    void tick() {
        if (target == 0 && isOpen()) hud.toggleComponent(this);
    }

    private String whole() {
        return Name.make(name.getText(), beams, pulse);
    }

    private String wrong() {
        return Name.wrong(name.getText(), whole());
    }

    private String preview() {
        String wrong = wrong();
        if (wrong != null) return wrong;
        String s = whole();
        return "New name : " + s + " (" + s.length() + " of " + Name.LONGEST + " letters)"
                + (Name.lighthouse(s) ? "" : ". This name does not make it a lighthouse.");
    }

    private void rename() {
        if (!mayRename) {
            say("You cannot rename this lamp : only its last owner (or a GM) can.", BAD);
            return;
        }
        if (wrong() != null) return;                                       // already shown in red
        String no = Rename.start(target, whole());
        if (no == null) say("Asking the server...", GREY);
        else say(no, BAD);
    }
}
