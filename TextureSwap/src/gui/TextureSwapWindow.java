package com.wurmonline.client.renderer.gui;

import com.wurmonline.client.settings.SavePosManager;
import textureswap.Retexture;
import textureswap.Swaps;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;

/** Right-click a creature > Change texture: type the next picture file, Apply, see it on every creature with that model. */
public final class TextureSwapWindow extends TsWindow {
    static final String TITLE = "Texture Swap - Change texture";
    private static volatile TextureSwapWindow window;

    private String called = "", model;
    private List<Retexture.Part> parts = Collections.emptyList();
    private int part;
    private WurmInputField file;

    public static void attach(HeadsUpDisplay h) {
        try {
            @SuppressWarnings("unchecked") List<WurmComponent> list = (List<WurmComponent>) field(h, "components");
            TextureSwapWindow w = new TextureSwapWindow(h);
            ((SavePosManager) field(h, "savePosManager")).registerAndRefresh(w, "textureswapchange");
            w.enforceMinimum();
            h.toggleComponent(w, false);   // only opens from an object's menu
            window = w;
        } catch (Throwable e) { Swaps.log("adding the window FAILED : " + e); }
    }

    private static Object field(Object o, String name) throws Exception {
        Field f = HeadsUpDisplay.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    public static void open(long id) {
        TextureSwapWindow w = window;
        if (w == null) return;
        w.show(id);
        w.hud.toggleComponent(w, true);
        try {   // ready to type
            Method m = HeadsUpDisplay.class.getDeclaredMethod("setKeyboardFocus", WurmInputField.class);
            m.setAccessible(true);
            m.invoke(w.hud, w.file);
            w.hud.startTyping();
        } catch (Throwable e) { /* click the box instead */ }
    }

    private TextureSwapWindow(HeadsUpDisplay hud) {
        super(hud, TITLE, 440);
        Grid g = grid;
        g.row().live(() -> called.isEmpty() ? "Right-click a creature > Change texture" : called, () -> GOLD);
        g.row().live(() -> "Model : " + (model == null ? "" : model), () -> GREY);
        g.row().live(this::partText, null).button("Next part", "Another part of this model that has its own picture", this::nextPart);
        g.row().label("New texture file");
        file = g.field("file", 0, "", "", (s) -> apply());
        g.row().live(() -> "A full path (D:\\My textures\\cow.png), a file in mods\\textureswap\\files, or a file of the game (Cow.dds). "
                + "Ctrl+V pastes. Every creature with this model changes, only on your screen.", () -> GREY);
        g.footer().button("Apply", "Show this picture now and keep it for next login (Enter in the box does the same)", this::apply)
                .button("Original look", "The game's own look again", this::original)
                .button("Close", "Close this window", this::closePressed);
        g.footer().live(() -> message, () -> messageColour);
        finish();
    }

    private Retexture.Part current() { return part < parts.size() ? parts.get(part) : null; }

    private String partText() {
        Retexture.Part p = current();
        return p == null ? "Part : " : "Part " + (part + 1) + " of " + parts.size() + " : " + p.material;
    }

    private void show(long id) {
        called = Retexture.calledName(id);
        model = Retexture.modelName(id);
        parts = Retexture.parts(id);
        part = 0;
        say("", GREY);
        fill();
    }

    private void fill() {
        Retexture.Part p = current();
        file.setTextMoveToEnd(p == null ? "" : Retexture.shown(p.texture));
    }

    private void nextPart() {
        if (parts.size() < 2) { say("This model has only one part with a picture", GREY); return; }
        part = (part + 1) % parts.size();
        fill();
    }

    private void apply() {
        Retexture.Part p = current();
        if (p == null || model == null) { say("Right-click a creature first", BAD); return; }
        String err = Retexture.apply(model, p.material, file.getText());
        if (err != null) say(err, BAD);
        else say("texture : " + file.getText().trim() + " (saved in mods/textureswap/textureswap-mappings.txt)", OK);
    }

    private void original() {
        if (model == null) { say("Right-click a creature first", BAD); return; }
        String err = Retexture.original(model);
        if (err != null) say(err, BAD);
        else say("texture : original look (saved in mods/textureswap/textureswap-mappings.txt)", OK);
    }
}
