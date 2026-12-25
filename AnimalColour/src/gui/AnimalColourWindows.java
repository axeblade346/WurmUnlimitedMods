package com.wurmonline.client.renderer.gui;

import animalcolour.AC;
import animalcolour.Flow;
import animalcolour.Tint;
import com.wurmonline.client.settings.SavePosManager;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The two Animal Colour windows:
 *  - "Animal Colour options" (Options menu, right-click menu Animal Colour MOD > Options, console: animalcolour gui);
 *  - "Animal Colour - Modify" (right-click an animal > Animal Colour MOD > Modify): name, colour, Accept.
 */
public final class AnimalColourWindows {
    private AnimalColourWindows() { }

    private static volatile OptionsWindow options;
    private static volatile ModifyWindow modify;
    private static volatile HeadsUpDisplay hudRef;

    public static void attach(HeadsUpDisplay h) {
        hudRef = h;
        try {
            MainMenu mainMenu = (MainMenu) field(h, "mainMenu");
            @SuppressWarnings("unchecked") List<WurmComponent> list = (List<WurmComponent>) field(h, "components");
            SavePosManager savePos = (SavePosManager) field(h, "savePosManager");
            OptionsWindow o = new OptionsWindow(h);
            mainMenu.registerComponent(OptionsWindow.TITLE, o);
            // not opened here: the game opens it at login only if it was open when you last logged out (saved with its position)
            savePos.registerAndRefresh(o, "animalcolouroptions");
            o.enforceMinimum();
            options = o;
            ModifyWindow m = new ModifyWindow(h);
            savePos.registerAndRefresh(m, "animalcolourmodify");
            m.enforceMinimum();
            h.toggleComponent(m, false);   // the Modify window only opens from a creature's menu
            modify = m;
        } catch (Throwable e) {
            animalcolour.Flow.event("Animal Colour : could not add its windows : " + e, true);
        }
    }

    private static Object field(Object o, String name) throws Exception {
        Class<?> c = o.getClass();
        while (c != null) {
            try { Field f = c.getDeclaredField(name); f.setAccessible(true); return f.get(o); }
            catch (NoSuchFieldException e) { c = c.getSuperclass(); }
        }
        throw new NoSuchFieldException(name);
    }

    public static void toggleOptions() {
        OptionsWindow o = options;
        if (o != null && hudRef != null) hudRef.toggleComponent(o);
    }

    public static void modify(long id) {
        ModifyWindow m = modify;
        if (m == null || hudRef == null) return;
        m.open(id);
        hudRef.toggleComponent(m, true);
    }

    // =========================================================================== options
    static final class OptionsWindow extends AcWindow {
        static final String TITLE = "Animal Colour options";
        private static final String[][] DEFAULTS = {
                {"enabled", "true"}, {"nameColours", "true"}, {"idColours", "true"}, {"keepConditionColours", "true"},
                {"traitsOnHover", "true"}, {"sections", "true"}, {"skipMeshes", "saddle,bridle,bag,xmas,barding,horseshoe,lava,helmet"},
                {"secondMeshes", "club"}, {"secondColour", "auto"}, {"testMode", "false"}, {"testColour", "#FF00FF"},
                {"unicornBarding", "off"}, {"unicornModel", "true"}};
        private static final String[] BARDING = {"off", "cloth", "leather", "chain"};

        private final Map<String, String> vals = new LinkedHashMap<>();
        private final List<String> fieldKeys = new ArrayList<>();
        private final List<WurmInputField> fieldBoxes = new ArrayList<>();

        OptionsWindow(HeadsUpDisplay hud) {
            super(hud, TITLE, 360);
            load();
            say("Changes show straight away. Save keeps them for next login.", GREY);
            build();
            finish();
        }

        private void build() {
            Grid g = grid;
            g.header("Colours");
            onOff("Animal Colour", "enabled", "Off: the mod paints no creature (names stay as they are)");
            onOff("Colour from the name", "nameColours", "Animals whose name holds a HEX_Colour (e.g. 'Micheal FF0000 0') get that colour, on every client with the mod");
            onOff("Colour from the creature id", "idColours", "Animals without a colour in their name get one worked out from their id (the same on every client with the mod)");
            onOff("Keep condition colours", "keepConditionColours", "On: raging and other conditions that tint a creature keep their own look");
            onOff("Traits on mouse-over", "traitsOnHover", "The traits from the trait number in an animal's name, in its mouse-over text");
            g.header("Parts");
            onOff("Only colour the body", "sections", "Saddle, bridle, bags, barding, shoes and the parts below stay uncoloured");
            g.row().label("Parts left uncoloured", 150);
            text("skipMeshes", 0, "Parts of the model whose name holds one of these words, separated by commas (none = colour all)");
            g.row().label("Parts with a 2nd colour", 150);
            text("secondMeshes", 0, "e.g. club (a troll's club)");
            g.row().live(() -> "2nd colour", () -> {
                float[] c = AC.parseColour(vals.get("secondColour"));
                return c != null ? c : null;
            });
            text("secondColour", 10, "auto (the opposite colour), none (uncoloured) or #HEX_Colour, HEX_Colour or R,G,B");
            g.header("Test mode");
            onOff("Test mode", "testMode", "Every creature the mod colours gets the test colour, whatever its name or id");
            g.row().live(() -> "Test colour", () -> {
                float[] c = AC.parseColour(vals.get("testColour"));
                return c != null ? c : null;
            });
            text("testColour", 10, "#HEX_Colour, HEX_Colour or R,G,B, e.g. #FF00FF, FF00FF or 255,0,255");
            g.header("Unicorn barding");
            g.row().label("Show on unicorns");
            g.choice("Shows barding on unicorns on your screen only (the server can't put barding on a unicorn)",
                    new String[]{"Off", "Cloth", "Leather", "Chain"},
                    () -> index(BARDING, vals.get("unicornBarding")),
                    (i) -> { vals.put("unicornBarding", BARDING[i]); AC.setting("unicornBarding", BARDING[i]); say("unicornBarding : " + BARDING[i] + " (not saved yet)", OK); });
            onOff("Unicorn model with barding", "unicornModel", "The unicorn model with the horse's barding parts; needs a game restart after Save");

            g.footer().button("Colour again", "Paints every creature in view again", () -> { Tint.refreshAll(); say("All creatures coloured again", OK); })
                    .button("Apply", "Use what is typed in the text boxes", () -> { if (applyFields()) say("Text boxes applied (not saved yet)", OK); });
            g.footer().button("Save to animalcolour.properties", "Apply, then keep these settings for next login", this::save)
                    .button("Reset", "Go back to what is saved in animalcolour.properties", this::reset);
            g.footer().live(() -> message, () -> messageColour);
        }

        private static int index(String[] a, String v) {
            for (int i = 0; i < a.length; i++) if (a[i].equalsIgnoreCase(v == null ? "" : v.trim())) return i;
            return 0;
        }

        private void onOff(String label, String key, String hover) {
            grid.row().label(label).onOff(hover, () -> Boolean.parseBoolean(vals.get(key)), (v) -> {
                vals.put(key, String.valueOf(v));
                AC.setting(key, String.valueOf(v));
                say(key + " : " + (v ? "on" : "off") + " (not saved yet)", OK);
            });
        }

        private void text(String key, int chars, String hover) {
            WurmInputField f = grid.field(key, chars, hover, vals.get(key), (s) -> {
                String old = vals.get(key);
                vals.put(key, s);
                if (apply(key)) say(key + " : " + (s.isEmpty() ? "empty" : s) + " (not saved yet)", OK);
                else vals.put(key, old);
            });
            fieldKeys.add(key);
            fieldBoxes.add(f);
        }

        private boolean apply(String key) {
            String v = vals.get(key);
            if (key.equals("testColour") && AC.parseColour(v) == null) {
                say(key + " : not a colour (use #HEX_Colour, HEX_Colour or R,G,B)", BAD);
                return false;
            }
            if (key.equals("secondColour") && !v.equalsIgnoreCase("auto") && !v.equalsIgnoreCase("none") && AC.parseColour(v) == null) {
                say(key + " : not a colour (use auto, none, #HEX_Colour, HEX_Colour or R,G,B)", BAD);
                return false;
            }
            AC.setting(key, v);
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

        /** reads animalcolour.properties line by line (Properties would treat the # in colours specially) */
        private void load() {
            for (String[] d : DEFAULTS) vals.put(d[0], d[1]);
            try {
                for (String line : Files.readAllLines(AC.PROPS.toPath(), StandardCharsets.UTF_8)) {
                    String l = line.startsWith("﻿") ? line.substring(1) : line;
                    if (l.trim().startsWith("#")) continue;
                    int eq = l.indexOf('=');
                    if (eq <= 0) continue;
                    String k = l.substring(0, eq).trim();
                    if (vals.containsKey(k)) vals.put(k, l.substring(eq + 1).trim());
                }
            } catch (Exception e) {
                say("Could not read mods/animalcolour.properties : " + e.getMessage(), BAD);
            }
        }

        private void save() {
            if (!applyFields()) return;
            Path file = AC.PROPS.toPath();
            try {
                List<String> lines = new ArrayList<>(Files.readAllLines(file, StandardCharsets.UTF_8));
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
                Path tmp = file.resolveSibling(file.getFileName() + ".part");
                Files.write(tmp, String.join("\r\n", lines).concat("\r\n").getBytes(StandardCharsets.UTF_8));
                Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                say("Saved in mods/animalcolour.properties", OK);
            } catch (Exception e) {
                say("Could not save mods/animalcolour.properties : " + e.getMessage(), BAD);
            }
        }

        private void reset() {
            load();
            for (String[] d : DEFAULTS) AC.setting(d[0], vals.get(d[0]));
            for (int i = 0; i < fieldBoxes.size(); i++) fieldBoxes.get(i).setTextMoveToEnd(vals.get(fieldKeys.get(i)));
            say("Back to what is saved in mods/animalcolour.properties", OK);
        }
    }

    // =========================================================================== modify
    static final class ModifyWindow extends AcWindow {
        static final String TITLE = "Animal Colour - Modify";
        private static final String[][] PRESETS = {
                {"Red", "FF0000"}, {"Pink", "FF69B4"}, {"Orange", "FF8C00"}, {"Yellow", "FFD700"},
                {"Green", "32CD32"}, {"Teal", "00B3B3"}, {"Blue", "1E90FF"}, {"Purple", "8A2BE2"},
                {"White", "FFFFFF"}, {"Grey", "808080"}, {"Brown", "8B5A2B"}, {"Black", "303030"}};

        private long id;
        private String called = "";
        private WurmInputField name, colour;

        ModifyWindow(HeadsUpDisplay hud) {
            super(hud, TITLE, 360);
            build();
            finish();
        }

        private void build() {
            Grid g = grid;
            g.row().live(() -> called.isEmpty() ? "Right-click an animal > Animal Colour MOD > Modify" : "Animal : " + called, () -> GOLD);
            g.row().label("Name", 70);
            name = g.field("name", 0, "The animal's name (letters, numbers and spaces)", "", (s) -> preview());
            g.row().label("Colour", 70);
            colour = g.field("colour", 10, "#HEX_Colour, HEX_Colour or R,G,B, e.g. #FF0000, FF0000 or 255,0,0", "", (s) -> preview());
            g.live(() -> "Sample", this::chosen);
            for (int r = 0; r < PRESETS.length; r += 4) {
                g.row();
                for (int k = r; k < r + 4 && k < PRESETS.length; k++) {
                    final String hex = PRESETS[k][1];
                    g.button(PRESETS[k][0], "#" + hex, () -> { colour.setTextMoveToEnd(hex); preview(); });
                }
            }
            g.row().live(this::newNameText, () -> GREY);
            g.footer().button("Suggest", "The name and colour worked out from the creature id (the same on every client)", this::suggest)
                    .button("Accept", "Examine it (traits kept out of the Event tab) and rename it through Manage Animal", this::accept)
                    .button("Cancel", "Close without changes", () -> hud.toggleComponent(this, false));
            g.footer().live(() -> message, () -> messageColour);
        }

        void open(long creatureId) {
            id = creatureId;
            String[] s = Flow.suggestion(creatureId);
            called = s[2];
            name.setTextMoveToEnd(s[0]);
            colour.setTextMoveToEnd(s[1]);
            say("Accept examines the animal and renames it through Manage Animal (you must be allowed to manage it).", GREY);
        }

        private void suggest() {
            name.setTextMoveToEnd(AC.idName(id));
            colour.setTextMoveToEnd(AC.hex(AC.idColour(id)));
            say("Suggested from the creature id", OK);
        }

        private float[] chosen() {
            String t = colour == null ? null : colour.getText();
            return AC.parseColour(t);
        }

        private String newNameText() {
            float[] c = chosen();
            String n = name == null || name.getText() == null ? "" : name.getText().trim();
            if (c == null) return "New name : (needs a colour)";
            String pet = AC.buildPet(n, AC.hex(c), 0);
            return "New name : '" + pet.substring(0, pet.length() - 2) + " <traits>'  (the server keeps " + AC.MAX_PET_NAME
                    + " characters; a long name is shortened to fit the trait number)";
        }

        private void preview() { }

        private void accept() {
            float[] c = chosen();
            if (c == null) { say("colour : not a colour (use #HEX_Colour, HEX_Colour or R,G,B)", BAD); return; }
            String n = name.getText() == null ? "" : name.getText().trim();
            if (n.isEmpty()) { say("name : empty (type a name)", BAD); return; }
            if (!n.matches("[A-Za-z0-9'\\- .,+/!()]+")) { say("name : only letters, numbers, spaces and ' - . , + / ! ( ) (the server refuses others)", BAD); return; }
            String err = Flow.accept(id, n, c);
            if (err != null) { say(err, BAD); return; }
            say("Examining and renaming ... (see the Event tab)", OK);
            hud.toggleComponent(this, false);
        }
    }
}
