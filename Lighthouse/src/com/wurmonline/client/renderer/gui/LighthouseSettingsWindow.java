/*
 * Lighthouse - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 * Settings window. Made from the shared template (ModSettings/SettingsWindow.java.tpl) : change it there, not here.
 */
package com.wurmonline.client.renderer.gui;

import com.wurmonline.client.options.Options;
import com.wurmonline.client.renderer.backend.Queue;
import com.wurmonline.client.resources.textures.ResourceTexture;
import com.wurmonline.client.resources.textures.ResourceTextureLoader;
import com.wurmonline.client.settings.SavePosManager;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Every setting of the mod in one window. A change works at once and is written to the mod's .properties file, where
 * every comment stays. Starts closed ; the game remembers its place and whether it was open.
 *
 * All our mods with such a window share one entry in the main menu, "Mod settings" : the first mod that is there adds
 * it, and it has a button for each. The entries our other windows have in the main menu move in there too.
 * The mods only share plain Java objects for this, so any of them works alone.
 */
public final class LighthouseSettingsWindow extends WWindow {
    private static final String SHARED = "axeblade.modsettings";
    private static final Logger logger = Logger.getLogger("Lighthouse");
    private static final float[] GOLD = {0.85f, 0.71f, 0.42f}, GREY = {0.8f, 0.75f, 0.62f}, OK = {0.4f, 1f, 0.4f}, BAD = {1f, 0.45f, 0.45f};
    private static final Path FILE = Paths.get("mods", "lighthouse.properties");
    private static volatile LighthouseSettingsWindow window;

    /** one line of the spec */
    private static final class Setting {
        final String kind, key, label, normal, hover, allowed;
        final String[] picks;
        final double min, max;

        Setting(String line) {
            String[] a = line.split("\\|", -1);
            kind = a[0];
            key = a[1];
            label = a[2];
            normal = a[3];
            boolean number = kind.equals("num") || kind.equals("int");
            min = number ? Double.parseDouble(a[4]) : 0;
            max = number ? Double.parseDouble(a[5]) : 0;
            picks = kind.equals("pick") ? a[4].split(",") : kind.equals("colour") && a.length > 5 ? new String[]{a[5]} : new String[0];
            allowed = kind.equals("need") && a.length > 5 ? a[5].replace('~', '|') : ".+";       // a | would end the part
            hover = a[number ? 6 : kind.equals("pick") ? 5 : 4];
        }

        /** the value as it goes in the file ; null when it cannot be used */
        String clean(String s) {
            s = s.trim();
            switch (kind) {
                case "bool": return s.equalsIgnoreCase("true") || s.equalsIgnoreCase("false") ? s.toLowerCase(Locale.ROOT) : null;
                case "int": case "num":
                    try {
                        double d = Double.parseDouble(s.replace(',', '.'));
                        if (!(d >= min && d <= max) || kind.equals("int") && d != Math.rint(d)) return null;
                        return kind.equals("int") ? "" + (long) d : s.replace(',', '.');
                    } catch (NumberFormatException e) {
                        return null;
                    }
                case "pick": return Arrays.asList(picks).contains(s) ? s : null;
                case "colour":
                    if (picks.length > 0 && s.equalsIgnoreCase(picks[0])) return picks[0];
                    int[] c = rgb(s);
                    return c == null ? null : hex(c);
                case "need": return s.matches(allowed) ? s : null;
                default: return s;
            }
        }

        String wrong() {
            switch (kind) {
                case "int": return "a whole number from " + (long) min + " to " + (long) max;
                case "num": return "a number from " + plain(min) + " to " + plain(max);
                case "colour": return "a colour such as FFC83C or 255,200,60" + (picks.length > 0 ? ", or " + picks[0] : "");
                default: return allowed.equals(".+") ? "something, it cannot be empty" : hover;
            }
        }
    }

    private final HeadsUpDisplay hud;
    private final Map<String, Setting> settings = new LinkedHashMap<>();
    private final Map<String, String> before = new HashMap<>();
    private Properties values = new Properties();
    private Grid grid;
    private String message = "";
    private float[] messageColour = GREY;
    private long lastTick, lastLook, fileTime;

    // =========================================================================== start
    public static void attach(HeadsUpDisplay h) {
        try {
            if (window != null && window.hud == h) return;
            LighthouseSettingsWindow w = new LighthouseSettingsWindow(h);
            // not opened here : the game opens it at login only if it was open when you last logged out
            ((SavePosManager) field(h, "savePosManager")).registerAndRefresh(w, "lighthousesettingswindow");
            w.grid.fit(w);
            window = w;
            shared().put("Lighthouse", (Runnable) () -> h.toggleComponent(w));
            Hub.attach(h);
        } catch (Throwable t) {
            logger.log(Level.WARNING, "The settings window is not there", t);
        }
    }

    /** opens or closes the window ; false when it is not there */
    public static boolean toggle() {
        LighthouseSettingsWindow w = window;
        if (w == null) return false;
        w.hud.toggleComponent(w);
        return true;
    }

    /** name of a mod : its Runnable that opens or closes the window. Plain Java objects only, see above */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> shared() {
        Properties p = System.getProperties();
        synchronized (p) {
            Map<String, Object> m = (Map<String, Object>) p.get(SHARED);
            if (m == null) p.put(SHARED, m = java.util.Collections.synchronizedMap(new TreeMap<>()));
            return m;
        }
    }

    private static Object field(HeadsUpDisplay h, String name) throws Exception {
        Field f = HeadsUpDisplay.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(h);
    }

    private LighthouseSettingsWindow(HeadsUpDisplay hud) throws IOException {
        super("Lighthouse settings", true);
        this.hud = hud;
        setTitle("Lighthouse settings");
        resizable = true;
        closeable = true;
        read();
        build();
        setInitialSize(grid.minWidth() + 16, grid.neededHeight(grid.minWidth()) + 37, false);
        setComponent(grid);
        grid.ready = true;
        layout();
    }

    @Override
    void componentResized() { if (grid != null) grid.fit(this); super.componentResized(); }

    @Override
    public void closePressed() {
        grid.commitAll();
        hud.toggleComponent(this);
    }

    // =========================================================================== the controls
    private void build() {
        Grid g = grid = new Grid("Lighthouse settings", 1 + (int) Arrays.stream(lighthouse.LighthouseSettingsRows.LINES).filter("||"::equals).count(), 350, hud, this);
        int column = 0;
        for (String line : lighthouse.LighthouseSettingsRows.LINES) {
            if (line.equals("||")) { g.col(++column); continue; }
            if (line.startsWith("#")) { g.row().text(() -> line.substring(1), () -> GOLD); continue; }
            if (line.startsWith("note|")) { g.row().text(() -> line.substring(5), () -> GREY); continue; }
            Setting s = new Setting(line);
            settings.put(s.key, s);
            switch (s.kind) {
                case "bool":
                    g.row().text(() -> s.label, null).choice(s.hover, new String[]{"On", "Off"},
                            () -> value(s).equals("true") ? 0 : 1, (i) -> set(s, i == 0 ? "true" : "false"));
                    break;
                case "pick":
                    g.row().text(() -> s.label, null).choice(s.hover, s.picks,
                            () -> Arrays.asList(s.picks).indexOf(value(s)), (i) -> set(s, s.picks[i]));
                    break;
                case "colour":
                    g.row().add(new Swatch(() -> rgb(value(s))), 18, 0).text(() -> s.label, null);
                    g.field(s.key + "_rgb", 11, () -> { int[] c = rgb(value(s)); return c == null ? "" : c[0] + "," + c[1] + "," + c[2]; }, (t) -> set(s, t));
                    g.field(s.key, 8, () -> { int[] c = rgb(value(s)); return c == null ? value(s) : hex(c); }, (t) -> set(s, t));
                    break;
                case "int": case "num":
                    g.row().text(() -> s.label, null).text(() -> plain(s.min) + " - " + plain(s.max), () -> GREY, 90);
                    g.field(s.key, 7, () -> value(s), (t) -> set(s, t));
                    break;
                case "long":
                    g.row().text(() -> s.label, null);
                    g.row().field(s.key, 0, () -> value(s), (t) -> set(s, t));
                    break;
                default:
                    g.row().text(() -> s.label, null).field(s.key, 20, () -> value(s), (t) -> set(s, t));
            }
            if (!s.kind.equals("bool") && !s.kind.equals("pick") && !s.hover.isEmpty()) g.hint(s.hover);
        }
        g.footer().text(() -> message.isEmpty() ? "Changes work at once and are saved. In a text box, press Enter." : message,
                () -> message.isEmpty() ? GREY : messageColour);
        g.footer().button("Undo", "Everything as it was when you opened this window", this::undo)
                .button("Defaults", "The mod's own settings. Names and addresses you typed stay. Undo brings yours back", this::defaults)
                .button("Close", "Close this window. Type lighthouse gui in the console (F1) to open it again", this::closePressed);
    }

    private void say(String text, float[] colour) { message = text; messageColour = colour; }

    private String value(Setting s) {
        String v = values.getProperty(s.key);
        if (v == null) return s.normal;
        String c = s.clean(v);
        return c == null ? s.normal : c;
    }

    private void set(Setting s, String typed) {
        String v = s.clean(typed);
        if (v == null) { say(s.label + " : type " + s.wrong(), BAD); return; }
        if (v.equals(value(s))) return;
        Map<String, String> m = new HashMap<>();
        m.put(s.key, v);
        if (write(m)) say(s.label + " : " + (v.equals("true") ? "on" : v.equals("false") ? "off" : v.isEmpty() ? "empty" : v), OK);
    }

    private void undo() {
        Map<String, String> m = new HashMap<>();
        for (Setting s : settings.values()) {
            String v = before.get(s.key);
            if (v != null && !v.equals(value(s))) m.put(s.key, v);
        }
        if (write(m)) say("As it was when you opened this window", OK);
    }

    private void defaults() {
        Map<String, String> m = new HashMap<>();
        for (Setting s : settings.values()) {
            boolean typed = s.kind.equals("text") || s.kind.equals("long") || s.kind.equals("need");
            if (!typed && !s.normal.equals(value(s))) m.put(s.key, s.normal);
        }
        if (write(m)) say("The mod's own settings", OK);
    }

    // =========================================================================== the file
    private void read() throws IOException {
        Properties p = new Properties();
        fileTime = Files.getLastModifiedTime(FILE).toMillis();
        try (InputStream in = Files.newInputStream(FILE)) { p.load(in); }
        values = p;
    }

    /** changes these lines of the file, keeps every other line as it is, and lets the mod use it */
    private boolean write(Map<String, String> changes) {
        try {
            store(changes);
            read();
            lighthouse.LighthouseSettingsRows.apply(values);
            return true;
        } catch (IOException | RuntimeException e) {
            logger.log(Level.WARNING, "Could not change " + FILE, e);
            say("Could not write mods/lighthouse.properties : " + e.getMessage(), BAD);
            return false;
        }
    }

    private static synchronized void store(Map<String, String> changes) throws IOException {
        if (changes.isEmpty()) return;
        List<String> lines = new ArrayList<>(Files.readAllLines(FILE, StandardCharsets.ISO_8859_1));
        for (Map.Entry<String, String> e : changes.entrySet()) {
            String now = e.getKey() + "=" + escape(e.getValue());
            boolean found = false;
            for (int i = 0; i < lines.size(); i++) {
                if (!lines.get(i).matches("\\s*" + java.util.regex.Pattern.quote(e.getKey()) + "\\s*[=:].*")) continue;
                while (goesOn(lines.get(i)) && i + 1 < lines.size()) lines.remove(i + 1);
                lines.set(i, now);
                found = true;
            }
            if (!found) lines.add(now);
        }
        // two clients can run at once : each writes its own temporary file
        Path part = FILE.resolveSibling(FILE.getFileName() + "." + Long.toHexString(System.nanoTime()) + ".part");
        Files.write(part, lines, StandardCharsets.ISO_8859_1);
        Files.move(part, FILE, StandardCopyOption.REPLACE_EXISTING);
    }

    /** for the console commands : writes one setting, so that the window shows it too. false when it could not */
    public static boolean save(String key, String value) {
        try {
            store(java.util.Collections.singletonMap(key, value));
            return true;
        } catch (IOException | RuntimeException e) {
            logger.log(Level.WARNING, "Could not change " + FILE, e);
            return false;
        }
    }

    /** the line ends in an odd number of \ : its value goes on in the next line */
    private static boolean goesOn(String line) {
        int n = 0;
        while (n < line.length() && line.charAt(line.length() - 1 - n) == '\\') n++;
        return n % 2 == 1;
    }

    private static String escape(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c == '\\') b.append("\\\\");
            else if (c > 126) b.append(String.format("\\u%04X", (int) c));
            else b.append(c);
        }
        return b.toString();
    }

    private static String plain(double d) { return d == Math.rint(d) ? "" + (long) d : "" + d; }

    /** #FF8800, FF8800 or 255,136,0 ; null when it is not a colour */
    private static int[] rgb(String s) {
        s = s.trim();
        try {
            if (s.contains(",")) {
                String[] a = s.split(",");
                if (a.length != 3) return null;
                int[] c = new int[3];
                for (int i = 0; i < 3; i++) {
                    c[i] = Integer.parseInt(a[i].trim());
                    if (c[i] < 0 || c[i] > 255) return null;
                }
                return c;
            }
            if (s.startsWith("#")) s = s.substring(1);
            if (!s.matches("[0-9a-fA-F]{6}")) return null;
            int v = Integer.parseInt(s, 16);
            return new int[]{v >> 16, v >> 8 & 255, v & 255};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String hex(int[] c) { return String.format("#%02X%02X%02X", c[0], c[1], c[2]); }

    /** a few times a second while the window is open */
    private void tick() {
        long now = System.currentTimeMillis();
        boolean opened = now - lastTick > 1500;
        lastTick = now;
        if (!opened && now - lastLook < 1000) return;
        lastLook = now;
        try {
            if (opened || Files.getLastModifiedTime(FILE).toMillis() != fileTime) read();      // changed in the console
        } catch (IOException e) {
            say("Could not read mods/lighthouse.properties : " + e.getMessage(), BAD);
        }
        if (!opened) return;
        message = "";
        before.clear();
        for (Setting s : settings.values()) before.put(s.key, value(s));
    }

    // =========================================================================== the "Mod settings" window
    /** one entry in the main menu for all our mods, with a button for each window */
    private static final class Hub extends WWindow {
        private static final String TITLE = "Mod settings";
        /** our windows that add their own entry to the main menu : those with settings, and those to play with */
        private static final List<String> OLDER = Arrays.asList("TileDetailsWindow", "AutorunLockWindow", "WaypointBeamWindow",
                "LivemapOptionsWindow", "AssistedCraftingWindow", "GuardGearWindow"),
                OTHER = Arrays.asList("LiveMapWindow", "SelfHelpWindow", "RoadPlannerWindow", "ActionGuiWindow");

        /** the main menu's entries. Ours stay in the map, so everything still finds them, but get no button in the menu */
        private static final class Entries extends LinkedHashMap<WButton, WurmComponent> {
            Entries(Map<WButton, WurmComponent> m) { super(m); }

            /** the menu makes its buttons from these two */
            @Override public java.util.Set<WButton> keySet() {
                java.util.Set<WButton> s = new java.util.LinkedHashSet<>();
                for (Map.Entry<WButton, WurmComponent> e : entrySet()) if (kind(e.getKey(), e.getValue()) == 0) s.add(e.getKey());
                return s;
            }
            @Override public int size() { return keySet().size(); }
        }

        /** 0 not ours, 1 settings, 2 another window of ours */
        private static int kind(WButton b, WurmComponent c) {
            if (c == null) return 0;
            String n = c.getClass().getSimpleName();
            if (OLDER.contains(n)) return 1;
            return OTHER.contains(n) || b.label.equals("Player groups") ? 2 : 0;
        }

        /** takes our entries out of the main menu ; when that cannot be done they stay there, and are here too */
        @SuppressWarnings("unchecked")
        private static void tidy(MainMenu menu) {
            try {
                Field f = MainMenu.class.getDeclaredField("buttonMap");
                f.setAccessible(true);
                java.lang.reflect.Method m = MainMenu.class.getDeclaredMethod("layoutColumns");
                m.setAccessible(true);
                f.set(menu, new Entries((Map<WButton, WurmComponent>) f.get(menu)));
                m.invoke(menu);
            } catch (Exception | LinkageError e) {
                logger.log(Level.WARNING, "Our entries stay in the main menu", e);
            }
        }

        private final HeadsUpDisplay hud;
        private Grid grid;
        private List<String> shown = new ArrayList<>();
        private long lastLook;

        static void attach(HeadsUpDisplay h) throws Exception {
            Map<String, Object> all = shared();
            java.lang.ref.WeakReference<?> last = (java.lang.ref.WeakReference<?>) System.getProperties().get(SHARED + ".hud");
            if (last != null && last.get() == h) return;            // another mod of ours was first
            Hub hub = new Hub(h);
            MainMenu menu = (MainMenu) field(h, "mainMenu");
            menu.registerComponent(TITLE, hub);
            tidy(menu);
            ((SavePosManager) field(h, "savePosManager")).registerAndRefresh(hub, "axemodsettings");
            hub.grid.fit(hub);
            System.getProperties().put(SHARED + ".hud", new java.lang.ref.WeakReference<>(h));
        }

        private Hub(HeadsUpDisplay hud) throws Exception {
            super(TITLE, true);
            this.hud = hud;
            setTitle(TITLE);
            resizable = true;
            closeable = true;
            fill(windows());
            setInitialSize(grid.minWidth() + 16, grid.neededHeight(grid.minWidth()) + 37, false);
        }

        /** name : what its button does. Settings start with "1", other windows with "2" */
        private Map<String, Runnable> windows() throws Exception {
            Map<String, Runnable> m = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            Map<String, Object> all = shared();
            synchronized (all) {
                for (Map.Entry<String, Object> e : all.entrySet()) m.put("1" + e.getKey(), (Runnable) e.getValue());
            }
            MainMenu menu = (MainMenu) field(hud, "mainMenu");
            for (Map.Entry<WButton, WurmComponent> e : menu.getMenuSet()) {
                WButton b = e.getKey();
                int k = kind(b, e.getValue());
                if (k > 0) m.put(k + b.label, () -> menu.buttonClicked(b));         // as if clicked in the main menu
            }
            return m;
        }

        private void fill(Map<String, Runnable> windows) {
            shown = new ArrayList<>(windows.keySet());
            Grid g = new Grid(TITLE, 1, 300, hud, null);
            section(g, windows, "1", "Settings of our mods", "Open or close the settings of ");
            section(g, windows, "2", "Windows of our mods", "Open or close ");
            g.footer().button("Close", "Close this window", this::closePressed);
            g.onTick = this::tick;
            grid = g;
            g.done();
            setComponent(g);
            g.ready = true;
        }

        private static void section(Grid g, Map<String, Runnable> windows, String kind, String title, String hover) {
            int i = 0;
            for (Map.Entry<String, Runnable> e : windows.entrySet()) {
                if (!e.getKey().startsWith(kind)) continue;
                if (i == 0) g.row().text(() -> title, () -> GOLD);
                if (i++ % 2 == 0) g.row();
                String name = e.getKey().substring(1);
                g.button(name, hover + name, e.getValue());
            }
            if (i % 2 == 1) g.text(() -> "", null);
        }

        private void tick() {
            long now = System.currentTimeMillis();
            if (now - lastLook < 1000) return;
            lastLook = now;
            try {
                Map<String, Runnable> w = windows();
                if (new ArrayList<>(w.keySet()).equals(shown)) return;
                fill(w);
                grid.fit(this);
                layout();
            } catch (Exception e) {
                logger.log(Level.FINE, "Mod settings", e);
            }
        }

        @Override
        void componentResized() { if (grid != null) grid.fit(this); super.componentResized(); }

        @Override
        public void closePressed() { hud.toggleComponent(this); }
    }

    // =========================================================================== layout
    /** columns of rows, then rows over the full width. Text that does not fit goes on on the next line */
    private static final class Grid extends ContainerComponent {
        private static final int GAP = 18;
        private final List<Row> rows = new ArrayList<>();
        private final List<Runnable> ticks = new ArrayList<>();
        private final List<Box> boxes = new ArrayList<>();
        private final HeadsUpDisplay hud;
        private final int columns, colW, rowHeight;
        private FlexComponent[] children = new FlexComponent[0];
        private int col;
        private Runnable onTick = () -> { };
        private WWindow owner;
        boolean ready, fitting;

        private static final class Item {
            final FlexComponent c; final int fixed, kind;           // 0 plain, 1 text, 2 button. fixed -1 : shares what is left
            Item(FlexComponent c, int fixed, int kind) { this.c = c; this.fixed = fixed; this.kind = kind; }
        }

        private static final class Row {
            final int col; final List<Item> items = new ArrayList<>();
            Row(int col) { this.col = col; }
        }

        private static final class Box {
            final WurmInputField field; final Supplier<String> get; final Consumer<String> set;
            boolean typing; String last;
            Box(WurmInputField field, Supplier<String> get, Consumer<String> set) { this.field = field; this.get = get; this.set = set; last = get.get(); }
        }

        Grid(String name, int columns, int colW, HeadsUpDisplay hud, LighthouseSettingsWindow w) {
            super(name + " controls");
            this.columns = columns;
            this.colW = colW;
            this.hud = hud;
            rowHeight = Math.max(20, text.getHeight() + 6);
            if (w != null) onTick = w::tick;
        }

        Grid col(int c) { col = c; return this; }
        Grid row() { rows.add(new Row(col)); return this; }
        Grid footer() { rows.add(new Row(-1)); return this; }

        Grid add(FlexComponent c, int fixed, int kind) {
            rows.get(rows.size() - 1).items.add(new Item(c, fixed, kind));
            c.parent = this;
            c.sizeFlags = 0;
            return this;
        }

        Grid text(Supplier<String> s, Supplier<float[]> c) { return text(s, c, -1); }
        Grid text(Supplier<String> s, Supplier<float[]> c, int fixed) { return add(new ColourText(s, c), fixed, 1); }

        /** the hover text of the names in this row : text boxes have none in this game version */
        void hint(String s) {
            for (Item i : rows.get(rows.size() - 1).items) if (i.c instanceof ColourText) ((ColourText) i.c).hover = s;
            Row before = rows.size() > 1 ? rows.get(rows.size() - 2) : null;
            if (before != null && rows.get(rows.size() - 1).items.size() == 1) for (Item i : before.items) if (i.c instanceof ColourText) ((ColourText) i.c).hover = s;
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
            int[] last = {Math.max(0, get.get())};
            group.click(b[last[0]]);
            ticks.add(() -> {
                int now = last[0];
                for (int i = 0; i < b.length; i++) if (group.getCheckedRadioButton() == b[i]) now = i;
                if (now != last[0]) { last[0] = now; set.accept(now); }
                int want = get.get();
                if (want != last[0] && want >= 0) { last[0] = want; group.click(b[want]); }
            });
            for (int i = 0; i < names.length; i++) add(b[i], text.getWidth(names[i]) + 26, 1);
            return this;
        }

        /** a text box ; chars 0 = as wide as there is room */
        Grid field(String id, int chars, Supplier<String> get, Consumer<String> set) {
            Box[] box = new Box[1];
            InputFieldListener l = new InputFieldListener() {
                @Override public void handleInput(String s) { commit(box[0], s); hud.stopTyping(); }
                @Override public void handleInputChanged(WurmInputField f, String s) { }
                @Override public void handleEscape(WurmInputField f) { f.setTextMoveToEnd(box[0].get.get()); hud.stopTyping(); }
            };
            WurmInputField f = new WurmInputField("lighthousesettingswindow_" + id, l, 1, 400);
            f.simpleInput = true;
            f.prompt = "";
            box[0] = new Box(f, get, set);
            f.setText(box[0].last);
            boxes.add(box[0]);
            return add(f, chars == 0 ? -1 : text.getWidth("0") * chars + 14, 0);
        }

        private void commit(Box b, String typed) {
            b.typing = false;
            String t = typed == null ? "" : typed.trim();
            if (!t.equals(b.last)) b.set.accept(t);
            b.last = b.get.get();
            b.field.setTextMoveToEnd(b.last);
        }

        /** a box you clicked away from counts as entered */
        private void boxes() {
            for (Box b : boxes) {
                if (b.field.hasKbFocus) { b.typing = true; continue; }
                if (b.typing) { commit(b, b.field.getText()); continue; }
                String now = b.get.get();
                if (now.equals(b.last)) continue;
                b.last = now;
                b.field.setTextMoveToEnd(now);
            }
        }

        void commitAll() {
            for (Box b : boxes) {
                if (!b.field.hasKbFocus && !b.typing) continue;
                String t = b.field.getText();
                if (b.field.hasKbFocus) hud.stopTyping();
                commit(b, t);
            }
        }

        Grid button(String s, String hover, Runnable run) {
            Button b = new Button(s, new ButtonListener() {
                @Override public void buttonPressed(WButton b) { }
                @Override public void buttonClicked(WButton b) { run.run(); }
            });
            b.setHoverString(hover);
            return add(b, -1, 2);
        }

        void done() {
            List<FlexComponent> all = new ArrayList<>();
            for (Row r : rows) for (Item i : r.items) all.add(i.c);
            children = all.toArray(new FlexComponent[0]);
        }

        int minWidth() { return columns * colW + (columns - 1) * GAP + 14; }

        int neededHeight(int w) {
            if (children.length == 0) done();
            return place(w, false) + 4;
        }

        /** the window is never too small for what is in it */
        void fit(WWindow w) {
            owner = w;
            if (!ready || fitting) return;
            int nw = Math.max(w.width, Math.min(SCREEN_WIDTH, minWidth() + 8));
            int nh = w.minimized ? w.height : Math.min(SCREEN_HEIGHT, neededHeight(nw - 16) + 37);
            if (nw == w.width && nh == w.height) return;
            fitting = true;
            try { w.setLocation(w.x, w.y, nw, nh); } finally { fitting = false; }
        }

        @Override void childResized(FlexComponent c) { }

        @Override
        void performLayout() { if (children != null && width >= 20) place(width, true); }

        /** works out (and with move, sets) every place ; returns the height used */
        private int place(int fullWidth, boolean move) {
            int inner = Math.max(1, fullWidth - 14), w = (inner - (columns - 1) * GAP) / columns, foot = -1;
            int[] colY = new int[columns];
            Arrays.fill(colY, 4);
            for (Row r : rows) {
                if (r.col < 0) {
                    if (foot < 0) foot = Arrays.stream(colY).max().getAsInt() + 4;
                    foot += layoutRow(r, x + 7, inner, y + foot, move);
                } else {
                    colY[r.col] += layoutRow(r, x + 7 + r.col * (w + GAP), w, y + colY[r.col], move);
                }
            }
            return foot;
        }

        private int layoutRow(Row r, int left, int w, int yy, boolean move) {
            int fixed = 0, flex = 0, n = r.items.size();
            for (Item i : r.items) { if (i.fixed > 0) fixed += i.fixed; else flex++; }
            int share = flex == 0 ? 0 : Math.max(20, (w - fixed - (n - 1) * 5) / flex);
            int rh = rowHeight;
            for (Item i : r.items)
                if (i.c instanceof ColourText) rh = Math.max(rh, ((ColourText) i.c).lineCount(i.fixed > 0 ? i.fixed : share) * text.getHeight() + 6);
            if (!move) return rh;
            int cx = left;
            for (Item i : r.items) {
                int iw = i.fixed > 0 ? i.fixed : share;
                int h = i.c instanceof ColourText ? ((ColourText) i.c).lineCount(iw) * text.getHeight() + 1
                        : i.kind == 1 ? text.getHeight() + 1 : i.kind == 2 ? text.getHeight() + 4 : rowHeight - 3;
                i.c.setLocation(cx, yy + (rh - h) / 2, iw, h);
                cx += iw + 5;
            }
            return rh;
        }

        @Override
        public void gameTick() {
            try {
                onTick.run();
                for (Runnable t : ticks) t.run();
                boxes();
            } catch (RuntimeException e) {
                logger.log(Level.FINE, "settings window", e);
            }
            for (FlexComponent c : children) c.gameTick();
            if (owner != null && !owner.minimized && width >= 20 && neededHeight(width) + 37 != owner.height) fit(owner);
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
    }

    /** a filled square in the colour, with a light edge so dark ones can be seen */
    private static final class Swatch extends FlexComponent {
        private final Supplier<int[]> colour;

        Swatch(Supplier<int[]> colour) { super("lighthousesettingswindowSwatch"); this.colour = colour; setSize(18, 16); }

        @Override
        protected void renderComponent(Queue q, float f) {
            int[] c = colour.get();
            fillRect(q, 0.8f, 0.75f, 0.62f, 1f, x, y + 1, width, height - 2);
            if (c == null) fillRect(q, 0.2f, 0.18f, 0.15f, 1f, x + 1, y + 2, width - 2, height - 4);
            else fillRect(q, c[0] / 255f, c[1] / 255f, c[2] / 255f, 1f, x + 1, y + 2, width - 2, height - 4);
        }
    }

    /** text in a colour (null = white), on as many lines as its width needs */
    private static final class ColourText extends FlexComponent {
        private final Supplier<String> textOf;
        private final Supplier<float[]> colour;
        String hover = "";
        private String wrapped;
        private int wrappedAt;
        private List<String> lines = new ArrayList<>();

        ColourText(Supplier<String> s, Supplier<float[]> colour) {
            super("lighthousesettingswindowText");
            this.textOf = s;
            this.colour = colour;
            setSize(text.getWidth(s.get()) + 8, text.getHeight() + 1);
        }

        int lineCount(int w) { return Math.max(1, wrap(w).size()); }

        private List<String> wrap(int w) {
            String s = textOf.get();
            if (s.equals(wrapped) && w == wrappedAt) return lines;
            List<String> out = new ArrayList<>();
            String line = "";
            for (String word : s.split(" ")) {
                String longer = line.isEmpty() ? word : line + " " + word;
                if (line.isEmpty() || text.getWidth(longer) <= w) { line = longer; continue; }
                out.add(line);
                line = word;
            }
            out.add(line);
            wrapped = s;
            wrappedAt = w;
            return lines = out;
        }

        @Override
        public void pick(com.wurmonline.client.renderer.PickData data, int px, int py) {
            if (hover.isEmpty()) super.pick(data, px, py);
            else data.addText(hover);
        }

        @Override
        protected void renderComponent(Queue q, float f) {
            float[] c = colour == null ? null : colour.get();
            int ty = y;
            for (String s : wrap(width)) {
                text.moveTo(x, ty += text.getHeight());
                if (c == null) text.paint(q, s, 1f, 1f, 1f, 1f);
                else text.paint(q, s, c[0], c[1], c[2], 1f);
            }
        }
    }

    /** the game's main menu button, darker, with light text in the middle */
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
            float k = down ? 0.3f : 0.5f;
            if (t != null) {
                if (!hoverMode || hovered) drawTexture(q, t, r * k, g * k, b * k, 1f, x, y, width, height, 0, 0, 256, 256);
            } else {
                fillRect(q, 0.25f * k * 2, 0.2f * k * 2, 0.14f * k * 2, 1f, x, y, width, height);
            }
            text.moveTo(x + Math.max(0, (width - text.getWidth(label)) / 2), y + (height - text.getHeight()) / 2 + text.getHeight() + (down ? 1 : 0));
            text.paint(q, label, 1f, 0.94f, 0.78f, 1f);
        }
    }
}
