package com.wurmonline.client.renderer.gui;

import areamarker.Areas;
import areamarker.Settings;
import com.wurmonline.client.settings.SavePosManager;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Right-click anything > Area Marker > Show area... : asks for the range, then draws it. Starts closed. */
public final class AreaMarkerWindow extends AmWindow {
    static final String TITLE = "Area Marker - Show area";
    private static volatile AreaMarkerWindow window;

    private Areas.Target target;
    private WurmInputField range, colour;
    private int shape = Settings.lastShape;

    public static void attach(HeadsUpDisplay h) {
        try {
            if (window != null && window.hud == h) return;
            AreaMarkerWindow w = new AreaMarkerWindow(h);
            // registerAndRefresh opens it if it was open at logout (window rule); never add it to the hud ourselves
            ((SavePosManager) field(h, "savePosManager")).registerAndRefresh(w, "areamarkershowarea");
            w.enforceMinimum();
            window = w;
        } catch (Throwable e) { Areas.log("adding the window FAILED : " + e); }
    }

    private static Object field(Object o, String name) throws Exception {
        Field f = HeadsUpDisplay.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    public static boolean isOpen() {
        AreaMarkerWindow w = window;
        return w != null && w.hud.getComponents().contains(w);
    }

    /** opens the window for this target (null = keep the last one) */
    public static void open(Areas.Target t) {
        AreaMarkerWindow w = window;
        if (w == null) return;
        if (t != null) w.target = t;
        w.say("", GREY);
        if (!isOpen()) w.hud.toggleComponent(w);
        try {   // ready to type the range
            Method m = HeadsUpDisplay.class.getDeclaredMethod("setKeyboardFocus", WurmInputField.class);
            m.setAccessible(true);
            m.invoke(w.hud, w.range);
            w.hud.startTyping();
        } catch (Throwable e) { /* click the box instead */ }
    }

    private AreaMarkerWindow(HeadsUpDisplay hud) {
        super(hud, TITLE, 400);
        Grid g = grid;
        g.row().live(() -> target == null ? "Right-click an item or a tile > Area Marker > Show area..." : target.where(), () -> GOLD);
        g.row().label("Range (tiles from centre)");
        range = g.field("range", 5, "", "" + Settings.lastRange, (s) -> show());
        g.live(this::sizeText, () -> GREY);
        g.row().label("Shape").choice("How to draw it", new String[]{"Square", "Circle", "Outline only"}, () -> shape, (i) -> shape = i);
        g.row().label("Colour");
        colour = g.field("colour", 11, "", Settings.rgb(Settings.areaColour), (s) -> show());
        g.live(() -> "Sample", this::sample);
        g.row().live(() -> "Colour as R,G,B (0,230,0) or #HEX (#00E600). Square is the way the game counts most ranges. "
                + "Areas over " + Settings.maxFilledRange + " tiles are drawn as an outline.", () -> GREY);
        g.footer().button("Show", "Draw this area (Enter in a box does the same)", this::show)
                .button("Clear this", "Remove the area of this item or tile", this::clearThis)
                .button("Clear all", "Remove every area shown", this::clearAll)
                .button("Close", "Close this window", this::closePressed);
        g.footer().live(() -> message, () -> messageColour);
        finish();
    }

    private int rangeValue() {
        try { return Integer.parseInt(range.getText().trim()); } catch (RuntimeException e) { return -1; }
    }

    private String sizeText() {
        int r = rangeValue();
        return r < 0 ? "" : "= " + (r * 2 + 1) + " x " + (r * 2 + 1);
    }

    private float[] sample() {
        float[] c = Settings.parseColour(colour.getText());
        return c == null ? BAD : new float[]{c[0] / 255f, c[1] / 255f, c[2] / 255f};
    }

    private void show() {
        if (target == null) { say("Right-click an item or a tile first", BAD); return; }
        int r = rangeValue();
        if (r < 0 || r > 200) { say("range : not a number from 0 to 200 (type the tiles out from the centre, 4 = 9 x 9)", BAD); return; }
        float[] c = Settings.parseColour(colour.getText());
        if (c == null) { say("colour : not a colour (use R,G,B like 0,230,0 or #HEX like #00E600)", BAD); return; }
        Areas.Area a = Areas.custom(target, r, shape, c);
        Settings.lastRange = r;
        Settings.lastShape = shape;
        Settings.areaColour = c;
        boolean saved = Settings.save("lastRange", "" + r) & Settings.save("lastShape", "" + shape) & Settings.save("areaColour", Settings.rgb(c));
        say(a.label() + (saved ? " (range, shape and colour saved in mods/areamarker.properties)" : " (not saved yet)"), OK);
    }

    private void clearThis() {
        if (target == null || !Areas.remove(target.key)) { say("No area shown for this item or tile", GREY); return; }
        say("Cleared : " + target.where(), OK);
    }

    private void clearAll() { say("Cleared " + Areas.clearAll() + " area(s)", OK); }
}
