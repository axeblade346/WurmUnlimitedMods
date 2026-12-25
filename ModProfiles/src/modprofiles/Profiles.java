package modprofiles;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.logging.Level;

import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;

/**
 * mods\modprofiles\players\<player>.properties   which mods that player uses (name = true / false)
 * mods\modprofiles\state.properties              the mod files as this mod last saw or set them, and for which player
 * mods\modprofiles\next_player.txt               the player to pick again after a restart
 */
public final class Profiles {
    static final String SELF = "modprofiles";
    static final File MODS = new File("mods");
    static final File DIR = new File(MODS, SELF);
    static final File PLAYERS = new File(DIR, "players");
    static final File STATE = new File(DIR, "state.properties");
    static final File NEXT = new File(DIR, "next_player.txt");

    /** the mods the mod loader loaded for this run (they can't change until the launcher restarts) */
    static Map<String, Boolean> loaded = new TreeMap<>();
    static Object browser;
    static boolean busy;

    private Profiles() {
    }

    // ---------------------------------------------------------------- files
    /** mod name -> enabled, from mods\*.properties and mods\*.properties_disabled */
    static Map<String, Boolean> scan() {
        Map<String, Boolean> m = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        File[] fs = MODS.listFiles();
        if (fs == null) return m;
        for (File f : fs) {
            String n = f.getName();
            if (!f.isFile()) continue;
            if (n.endsWith(".properties")) m.put(n.substring(0, n.length() - 11), Boolean.TRUE);
            else if (n.endsWith(".properties_disabled")) m.putIfAbsent(n.substring(0, n.length() - 20), Boolean.FALSE);
        }
        return m;
    }

    static String fileName(String player) {
        return player.replaceAll("[^A-Za-z0-9_-]", "_") + ".properties";
    }

    static Properties read(File f) {
        Properties p = new Properties();
        try (Reader r = new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8)) {
            p.load(r);
            return p;
        } catch (IOException e) {
            return null;
        }
    }

    static void write(File f, Properties p, String comment) {
        try {
            f.getParentFile().mkdirs();
            File tmp = new File(f.getPath() + ".part");
            try (Writer w = new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8)) {
                p.store(w, comment);
            }
            Files.move(tmp.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            ModProfilesMod.LOG.log(Level.WARNING, "[ModProfiles] could not write " + f, e);
        }
    }

    static Map<String, Boolean> loadProfile(String player) {
        Properties p = read(new File(PLAYERS, fileName(player)));
        if (p == null) return null;
        Map<String, Boolean> m = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (String k : p.stringPropertyNames()) {
            if (!k.startsWith("@")) m.put(k, Boolean.parseBoolean(p.getProperty(k).trim()));
        }
        return m;
    }

    /** @userpacks=false in a player's profile: the game starts without WurmLauncher/userpacks for that player */
    static boolean userPacksFor(String player) {
        if (player == null) return true;
        Properties p = read(new File(PLAYERS, fileName(player)));
        return p == null || !"false".equalsIgnoreCase(p.getProperty("@userpacks", "true").trim());
    }

    static void setUserPacks(String player, boolean on) {
        File f = new File(PLAYERS, fileName(player));
        Properties p = read(f);
        if (p == null) p = new Properties();
        p.setProperty("@userpacks", String.valueOf(on));
        write(f, p, "Mods for " + player + " (true = on, false = off). @userpacks = use WurmLauncher\\userpacks. Used by Mod Profiles and Launch_Players.bat");
    }

    /** called by the game just before it loads WurmLauncher/userpacks (when Connect is pressed) */
    public static boolean userPacksAllowed() {
        String player = System.getProperty("modprofiles.player");          // started by Launch_Players.bat
        if (player == null || player.trim().isEmpty()) player = currentPlayer;
        else player = player.trim();
        if (player == null) {
            try {
                player = (String) Class.forName("com.wurmonline.client.settings.GlobalData").getMethod("getWurmPlayer").invoke(null);
            } catch (Throwable ignored) {
            }
        }
        boolean on = userPacksFor(player);
        if (!on) ModProfilesMod.LOG.info("[ModProfiles] userpacks are off for " + player);
        return on;
    }

    static void saveProfile(String player, Map<String, Boolean> mods) {
        Properties p = new Properties();
        Properties old = read(new File(PLAYERS, fileName(player)));
        if (old != null) {
            for (String k : old.stringPropertyNames()) if (k.startsWith("@")) p.setProperty(k, old.getProperty(k));
        }
        for (Map.Entry<String, Boolean> e : mods.entrySet()) {
            if (!e.getKey().equalsIgnoreCase(SELF)) p.setProperty(e.getKey(), String.valueOf(e.getValue()));
        }
        write(new File(PLAYERS, fileName(player)), p, "Mods for " + player + " (true = on, false = off). @userpacks = use WurmLauncher\\userpacks. Used by Mod Profiles and Launch_Players.bat");
        ModProfilesMod.LOG.info("[ModProfiles] saved the mods of " + player);
    }

    static String statePlayer;
    static Map<String, Boolean> stateMods;

    static void readState() {
        Properties p = read(STATE);
        statePlayer = null;
        stateMods = null;
        if (p == null) return;
        statePlayer = p.getProperty("@player");
        if (statePlayer != null && statePlayer.trim().isEmpty()) statePlayer = null;
        stateMods = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (String k : p.stringPropertyNames()) {
            if (!k.startsWith("@")) stateMods.put(k, Boolean.parseBoolean(p.getProperty(k)));
        }
    }

    static void writeState(String player, Map<String, Boolean> mods) {
        Properties p = new Properties();
        if (player != null) p.setProperty("@player", player);
        for (Map.Entry<String, Boolean> e : mods.entrySet()) p.setProperty(e.getKey(), String.valueOf(e.getValue()));
        write(STATE, p, "Mod Profiles: the mod files as last seen");
        statePlayer = player;
        stateMods = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        stateMods.putAll(mods);
    }

    static boolean same(Map<String, Boolean> a, Map<String, Boolean> b) {
        if (a == null || b == null) return false;
        for (Map.Entry<String, Boolean> e : a.entrySet()) {
            if (e.getKey().equalsIgnoreCase(SELF)) continue;
            Boolean o = b.get(e.getKey());
            if (o != null && !o.equals(e.getValue())) return false;
        }
        return true;
    }

    /** rename mods\x.properties <-> x.properties_disabled so the files match the wanted set */
    static List<String> apply(Map<String, Boolean> want) {
        List<String> changed = new ArrayList<>();
        Map<String, Boolean> now = scan();
        for (Map.Entry<String, Boolean> e : now.entrySet()) {
            String mod = e.getKey();
            if (SpikeAddon.isProtected(mod)) continue;          // Mod Profiles and Spike's Mod Manager stay on
            Boolean w = want.get(mod);
            if (w == null || w.equals(e.getValue())) continue;
            File on = new File(MODS, mod + ".properties"), off = new File(MODS, mod + ".properties_disabled");
            File from = w ? off : on, to = w ? on : off;
            if (to.exists()) {
                ModProfilesMod.LOG.warning("[ModProfiles] both " + on.getName() + " and " + off.getName() + " exist; left as they are");
                continue;
            }
            // [Spike] Mod Manager switches the mod (its own code, see SpikeAddon)
            if (SpikeAddon.switchMod(from, w)) changed.add((w ? "+" : "-") + mod);
            else ModProfilesMod.LOG.warning("[ModProfiles] could not switch " + mod + (w ? " on" : " off") + " (is Spike's Mod Manager installed?)");
        }
        return changed;
    }

    // ---------------------------------------------------------------- game start (before the launcher window)
    public static synchronized void startup() {
        DIR.mkdirs();
        loaded = scan();
        readState();
        // the mod files changed since this mod last looked (Mod Manager, or by hand): keep that for the player then
        if (statePlayer != null && stateMods != null && !same(loaded, stateMods)) {
            Map<String, Boolean> prof = loadProfile(statePlayer);
            Map<String, Boolean> merged = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            if (prof != null) merged.putAll(prof);
            merged.putAll(loaded);
            saveProfile(statePlayer, merged);
        }
        writeState(statePlayer, loaded);
        Settings.startup(statePlayer);
        ModProfilesMod.LOG.info("[ModProfiles] " + loaded.size() + " mods; last player " + statePlayer);
        syncLaunchList();
    }

    // ---------------------------------------------------------------- Launch_Players.txt
    static final String PLAYERS_MARK = "# Players (remove the # in front of a player to start it):";

    static String launchTemplate() {
        return String.join("\r\n",
                "# Players for Launch_Players.bat - one per line:",
                "#     player ; server ; port ; server password",
                "# Server, port and password are optional on a player line: if left out, the \"server =\" and",
                "# \"port =\" lines below are used (port 3724 if there is no \"port =\" line either).",
                "# Lines starting with # are skipped. Mod Profiles adds new players (with a # in front) when the",
                "# game starts, so the list below always has every player in WurmLauncher\\PlayerFiles.",
                "#",
                "# The launcher's server list shows each server as  address:port - name  (with Mod Profiles).",
                "#",
                "# Seconds to wait before the next player starts (each game has to finish loading its mods first).",
                "# first_wait is after the first player (mods such as SkloGraphics may update themselves then),",
                "# wait is after each of the others:",
                "first_wait = 60",
                "wait = 40",
                "#",
                "# Server and port used when a player line has none. Remove the # in front of a block to use it.",
                "# Sklotopolis",
                "# server = 176.9.149.249",
                "# port = 3724",
                "#",
                PLAYERS_MARK,
                "");
    }

    /** Launch_Players.txt next to WurmLauncher.exe: made on the first start, new players added (commented out) after */
    static void syncLaunchList() {
        try {
            File dir = new File(System.getProperty("user.dir"));
            File list = new File(dir, "Launch_Players.txt");
            boolean existed = list.exists();
            File[] pf = new File(dir, "PlayerFiles" + File.separator + "players").listFiles(File::isDirectory);
            List<String> players = new ArrayList<>();
            if (pf != null) for (File f : pf) players.add(f.getName());
            players.sort(String.CASE_INSENSITIVE_ORDER);
            String text = list.exists() ? new String(Files.readAllBytes(list.toPath()), StandardCharsets.UTF_8) : launchTemplate();
            java.util.Set<String> known = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            for (String line : text.split("\\r?\\n")) {
                String t = line.trim();
                while (t.startsWith("#")) t = t.substring(1).trim();
                if (t.isEmpty() || t.contains("=")) continue;
                known.add(t.split(";")[0].trim());
            }
            StringBuilder add = new StringBuilder();
            for (String pl : players) if (!known.contains(pl)) add.append("# ").append(pl).append("\r\n");
            if (list.exists() && add.length() == 0) return;
            StringBuilder out = new StringBuilder(text);
            if (out.length() > 0 && out.charAt(out.length() - 1) != '\n') out.append("\r\n");
            if (!text.contains(PLAYERS_MARK)) out.append("#\r\n").append(PLAYERS_MARK).append("\r\n");
            out.append(add);
            File tmp = new File(dir, "Launch_Players.txt.part");
            Files.write(tmp.toPath(), out.toString().getBytes(StandardCharsets.UTF_8));
            Files.move(tmp.toPath(), list.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            ModProfilesMod.LOG.info("[ModProfiles] Launch_Players.txt: " + (existed ? "added " + add.toString().split("\r\n").length + " new player(s)" : "made"));
        } catch (Throwable t) {
            ModProfilesMod.LOG.log(Level.WARNING, "[ModProfiles] could not update Launch_Players.txt", t);
        }
    }

    // ---------------------------------------------------------------- launcher
    public static void onLauncher(Object serverBrowser) {
        browser = serverBrowser;
        Platform.runLater(() -> {
            try {
                ComboBox<String> box = userBox();
                if (autoLogin(box)) return;
                String next = null;
                if (NEXT.exists()) {
                    next = new String(Files.readAllBytes(NEXT.toPath()), StandardCharsets.UTF_8).trim();
                    NEXT.delete();
                }
                if (box != null && next != null && !next.isEmpty() && !next.equals(box.getValue())) {
                    if (box.getItems().contains(next)) {
                        box.getSelectionModel().select(next);      // the launcher loads that player as if it was picked
                        if (!next.equals(currentPlayer)) onPlayer(next);
                        return;
                    }
                }
                if (box != null && box.getValue() != null) onPlayer(box.getValue());
            } catch (Throwable t) {
                ModProfilesMod.LOG.log(Level.WARNING, "[ModProfiles] launcher start", t);
            }
        });
    }

    // ---------------------------------------------------------------- [Mod Profiles] part of Spike's Mod Manager window
    /** SkloGraphics settings for `player`: the update warning and "Edit ... settings" (see SpikeAddon.beforeShow) */
    static void addSettingsControls(javafx.scene.layout.VBox box, String player) {
        for (String mod : Settings.MODS) {
            if (Settings.modFile(mod) == null) continue;
            File upd = Settings.updateNote(mod);
            if (upd.exists()) {
                String txt;
                try {
                    txt = String.join("\n", Settings.lines(upd));
                } catch (IOException ex) {
                    txt = mod + " settings changed.";
                }
                javafx.scene.control.Label warn = new javafx.scene.control.Label(txt);
                warn.setWrapText(true);
                warn.setStyle("-fx-text-fill: #b00000; -fx-font-weight: bold;");
                javafx.scene.control.Button ok = new javafx.scene.control.Button("Settings checked");
                ok.setOnAction(e -> {
                    upd.delete();
                    box.getChildren().removeAll(warn, ok);
                });
                box.getChildren().addAll(warn, ok);
            }
            javafx.scene.control.Button edit = new javafx.scene.control.Button("Edit " + mod + " settings for " + player + "...");
            edit.setOnAction(e -> {
                try {
                    File mine = Settings.copyOf(player, mod);
                    if (!mine.exists()) Settings.copyFile(Settings.modFile(mod), mine);
                    if (System.getProperty("os.name", "").toLowerCase().contains("win"))
                        new ProcessBuilder("notepad.exe", mine.getAbsolutePath()).start();
                    else java.awt.Desktop.getDesktop().open(mine);
                } catch (Exception ex) {
                    ModProfilesMod.LOG.log(Level.WARNING, "[ModProfiles] could not open the settings", ex);
                }
            });
            javafx.scene.control.Label hint = new javafx.scene.control.Label("Opens " + player + "'s own copy in Notepad. Save it there, then press Save in this window to use it.");
            hint.setWrapText(true);
            box.getChildren().addAll(edit, hint);
        }
    }

    // ---------------------------------------------------------------- window layout: copy one player's windows to others
    static File playersDir() {
        return new File(System.getProperty("user.dir"), "PlayerFiles" + File.separator + "players");
    }

    static List<String> allPlayers() {
        List<String> out = new ArrayList<>();
        File[] fs = playersDir().listFiles(File::isDirectory);
        if (fs != null) for (File f : fs) out.add(f.getName());
        out.sort(String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    static javafx.scene.layout.VBox layoutPane(String current) {
        List<String> players = allPlayers();
        javafx.scene.control.ComboBox<String> main = new javafx.scene.control.ComboBox<>(javafx.collections.FXCollections.observableArrayList(players));
        main.setValue(players.contains(current) ? current : (players.isEmpty() ? null : players.get(0)));
        javafx.scene.layout.VBox list = new javafx.scene.layout.VBox(4);
        list.setPadding(new javafx.geometry.Insets(8));
        Map<String, javafx.scene.control.CheckBox> boxes = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        Runnable fill = () -> {
            list.getChildren().clear();
            for (String p : players) {
                if (p.equals(main.getValue())) continue;
                javafx.scene.control.CheckBox cb = boxes.computeIfAbsent(p, javafx.scene.control.CheckBox::new);
                list.getChildren().add(cb);
            }
        };
        fill.run();
        main.setOnAction(e -> fill.run());
        javafx.scene.control.ScrollPane sp = new javafx.scene.control.ScrollPane(list);
        sp.setFitToWidth(true);
        sp.setPrefSize(300, 300);
        javafx.scene.control.CheckBox containers = new javafx.scene.control.CheckBox("Also container windows (the numbered ones)");
        javafx.scene.control.Tooltip.install(containers, new javafx.scene.control.Tooltip(
                "Numbered windows are opened containers (backpacks, chests...): the number is that item's id, so they only matter\nfor players who open the same items. Off: each player keeps their own."));
        javafx.scene.control.Button all = new javafx.scene.control.Button("All"), none = new javafx.scene.control.Button("None");
        all.setOnAction(e -> list.getChildren().forEach(n -> ((javafx.scene.control.CheckBox) n).setSelected(true)));
        none.setOnAction(e -> list.getChildren().forEach(n -> ((javafx.scene.control.CheckBox) n).setSelected(false)));
        javafx.scene.control.Label result = new javafx.scene.control.Label();
        result.setWrapText(true);
        javafx.scene.control.Button copy = new javafx.scene.control.Button("Copy window layout");
        copy.setOnAction(e -> {
            List<String> to = new ArrayList<>();
            for (javafx.scene.Node n : list.getChildren()) {
                javafx.scene.control.CheckBox cb = (javafx.scene.control.CheckBox) n;
                if (cb.isSelected()) to.add(cb.getText());
            }
            if (main.getValue() == null || to.isEmpty()) {
                result.setText("Pick the main player and tick the players to copy to.");
                return;
            }
            result.setText(copyLayout(main.getValue(), to, containers.isSelected()));
        });
        javafx.scene.control.Label help = new javafx.scene.control.Label(
                "Copies the window positions and sizes (windows_<screen size>.txt, every screen size) from the main player "
                + "to the ticked players. Each file is saved as .bak first. Close the games of those players first: "
                + "the game writes its own layout when it closes.");
        help.setWrapText(true);
        help.setPrefWidth(300);
        javafx.scene.layout.HBox mainRow = new javafx.scene.layout.HBox(8, new javafx.scene.control.Label("Main player:"), main);
        mainRow.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        javafx.scene.layout.VBox v = new javafx.scene.layout.VBox(8, SpikeAddon.title("Mod Profiles: window layout"), mainRow,
                new javafx.scene.control.Label("Copy to:"), new javafx.scene.layout.HBox(8, all, none), sp, containers, copy, result, help);
        v.setPrefWidth(320);
        return v;
    }

    /** windows_*.txt of `from` merged into each player in `to`; -> a short report */
    static String copyLayout(String from, List<String> to, boolean containers) {
        File src = new File(playersDir(), from);
        File[] files = src.listFiles((d, n) -> n.toLowerCase().startsWith("windows_") && n.toLowerCase().endsWith(".txt"));
        if (files == null || files.length == 0) return from + " has no window layout saved yet (play once and close the game).";
        int done = 0;
        StringBuilder err = new StringBuilder();
        for (String p : to) {
            for (File f : files) {
                try {
                    copyLayoutFile(f, new File(new File(playersDir(), p), f.getName()), containers);
                    done++;
                } catch (IOException ex) {
                    err.append("\n").append(p).append(": ").append(ex.getMessage());
                }
            }
        }
        ModProfilesMod.LOG.info("[ModProfiles] window layout of " + from + " copied to " + to);
        return "Copied " + files.length + " layout file(s) from " + from + " to " + to.size() + " player(s)." + err;
    }

    static boolean isContainer(String key) {
        return !key.isEmpty() && key.chars().allMatch(Character::isDigit);
    }

    static void copyLayoutFile(File from, File to, boolean containers) throws IOException {
        List<String> src = Files.readAllLines(from.toPath(), StandardCharsets.ISO_8859_1);
        Map<String, String> want = new java.util.LinkedHashMap<>();
        for (String l : src) {
            int eq = l.indexOf('=');
            if (l.startsWith("#") || eq <= 0) continue;
            String k = l.substring(0, eq).trim();
            if (containers || !isContainer(k)) want.put(k, l.substring(eq + 1).trim());
        }
        List<String> out = new ArrayList<>();
        if (to.exists()) {
            Files.copy(to.toPath(), new File(to.getPath() + ".bak").toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            for (String l : Files.readAllLines(to.toPath(), StandardCharsets.ISO_8859_1)) {
                int eq = l.indexOf('=');
                if (!l.startsWith("#") && eq > 0) {
                    String k = l.substring(0, eq).trim();
                    String v = want.remove(k);
                    if (v != null) l = k + "=" + v;
                }
                out.add(l);
            }
        } else {
            out.add("#Wurm Unlimited window positions");
        }
        for (Map.Entry<String, String> e : want.entrySet()) out.add(e.getKey() + "=" + e.getValue());
        to.getParentFile().mkdirs();
        File tmp = new File(to.getPath() + ".part");
        Files.write(tmp.toPath(), out, StandardCharsets.ISO_8859_1);
        Files.move(tmp.toPath(), to.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    // ---------------------------------------------------------------- start a player straight away (Launch_Players.bat)
    static boolean AUTO = System.getProperty("modprofiles.player") != null;

    /**
     * -Dmodprofiles.player=Name -Dmodprofiles.server=1.2.3.4 [-Dmodprofiles.port=3724] [-Dmodprofiles.password=...]
     * picks the player and connects through the launcher's own Connect code, so everything the launcher
     * normally sets up (logs, Steam, other mods' launcher hooks) is done as usual.
     */
    static boolean autoLogin(ComboBox<String> box) {
        String player = System.getProperty("modprofiles.player");
        if (player == null || player.trim().isEmpty()) return false;
        player = player.trim();
        String server = System.getProperty("modprofiles.server", "").trim();
        int port = 3724;
        try {
            port = Integer.parseInt(System.getProperty("modprofiles.port", "3724").trim());
        } catch (NumberFormatException ignored) {
        }
        String password = System.getProperty("modprofiles.password", "");
        if (box != null) {
            if (!box.getItems().contains(player)) box.getItems().add(player);
            box.getSelectionModel().select(player);
        }
        if (!player.equals(currentPlayer)) onPlayer(player);
        if (server.isEmpty()) {
            ModProfilesMod.LOG.warning("[ModProfiles] -Dmodprofiles.server not given: " + player + " is picked, press Connect yourself");
            return true;
        }
        final String p = player, ip = server, pw = password;
        final int pt = port;
        javafx.animation.PauseTransition wait = new javafx.animation.PauseTransition(javafx.util.Duration.seconds(1.5));
        wait.setOnFinished(e -> connect(p, ip, pt, pw));
        wait.play();
        return true;
    }

    static void connect(String player, String ip, int port, String password) {
        try {
            ModProfilesMod.LOG.info("[ModProfiles] connecting " + player + " to " + ip + ":" + port);
            Class<?> wm = Class.forName("com.wurmonline.client.launcherfx.WurmMain");
            wm.getField("serverIp").set(null, ip);
            wm.getField("serverPort").setInt(null, port);
            try {
                Object t = browser.getClass().getField("steamCallbackTimer").get(browser);
                if (t instanceof java.util.Timer) ((java.util.Timer) t).cancel();
            } catch (Throwable ignored) {
            }
            browser.getClass().getMethod("launchGame", String.class, String.class).invoke(browser, password, "");
        } catch (Throwable t) {
            ModProfilesMod.LOG.log(Level.SEVERE, "[ModProfiles] could not connect " + player, t);
        }
    }

    @SuppressWarnings("unchecked")
    static ComboBox<String> userBox() {
        if (browser == null) return null;
        try {
            Field f = browser.getClass().getDeclaredField("userNameBox");
            f.setAccessible(true);
            return (ComboBox<String>) f.get(browser);
        } catch (Throwable t) {
            return null;
        }
    }

    static String currentPlayer;

    /** a player was picked in the launcher */
    public static synchronized void onPlayer(String player) {
        if (player == null || player.trim().isEmpty() || busy) return;
        player = player.trim();
        currentPlayer = player;
        try {
            busy = true;
            Map<String, Boolean> files = scan();
            readState();
            String previous = statePlayer;
            // mods switched in Mod Manager this session (Save, then "Later"): they belong to the player that was picked then
            if (statePlayer != null && stateMods != null && !same(files, stateMods) && !statePlayer.equals(player)) {
                Map<String, Boolean> prof = loadProfile(statePlayer);
                Map<String, Boolean> merged = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
                if (prof != null) merged.putAll(prof);
                merged.putAll(files);
                saveProfile(statePlayer, merged);
            }
            Map<String, Boolean> prof = loadProfile(player);
            if (prof == null) {                       // first time: this player keeps the mods as they are
                saveProfile(player, files);
                writeState(player, files);
                Settings.switchTo(previous, player);
                return;
            }
            boolean added = false;
            for (String mod : files.keySet()) {
                if (!prof.containsKey(mod) && !mod.equalsIgnoreCase(SELF)) {
                    prof.put(mod, files.get(mod));    // a mod installed since: as it is now
                    added = true;
                }
            }
            if (added) saveProfile(player, prof);
            List<String> changed = apply(prof);
            Map<String, Boolean> after = scan();
            writeState(player, after);
            List<String> settings = Settings.switchTo(previous, player);
            if (!changed.isEmpty()) ModProfilesMod.LOG.info("[ModProfiles] " + player + ": " + changed);
            if (!same(after, loaded) || !settings.isEmpty()) {
                if (AUTO) ModProfilesMod.LOG.warning("[ModProfiles] " + player + "'s mods or settings differ from the loaded ones; they apply from the next start");
                else askRestart(player, after, settings);
            }
        } finally {
            busy = false;
        }
    }

    static void askRestart(String player, Map<String, Boolean> want, List<String> settings) {
        List<String> on = new ArrayList<>(), off = new ArrayList<>();
        for (Map.Entry<String, Boolean> e : want.entrySet()) {
            Boolean was = loaded.get(e.getKey());
            if (was == null || was.equals(e.getValue()) || e.getKey().equalsIgnoreCase(SELF)) continue;
            (e.getValue() ? on : off).add(e.getKey());
        }
        final String p = player;
        Runnable ask = () -> {
            Alert a = new Alert(Alert.AlertType.CONFIRMATION);
            a.setTitle("Mod Profiles");
            a.setHeaderText(p + " uses different mods or mod settings");
            a.setContentText((on.isEmpty() ? "" : "Switched on: " + String.join(", ", on) + "\n")
                    + (off.isEmpty() ? "" : "Switched off: " + String.join(", ", off) + "\n")
                    + (settings.isEmpty() ? "" : "Own settings: " + String.join(", ", settings) + "\n")
                    + "\nMods are loaded when the game starts. Restart the launcher now so " + p + " plays with these mods?");
            ButtonType restart = new ButtonType("Restart now");
            ButtonType later = new ButtonType("Later", ButtonBar.ButtonData.CANCEL_CLOSE);
            a.getButtonTypes().setAll(restart, later);
            if (a.showAndWait().orElse(later) == restart) restart(p);
        };
        if (Platform.isFxApplicationThread()) Platform.runLater(ask);
        else Platform.runLater(ask);
    }

    /** [Spike] Mod Manager restarts the launcher (its own code, see SpikeAddon); it then picks `player` again */
    static void restart(String player) {
        if (!SpikeAddon.restart(player)) ModProfilesMod.LOG.warning("[ModProfiles] could not restart the launcher; restart it by hand");
    }
}
