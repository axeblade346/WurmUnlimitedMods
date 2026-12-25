package modprofiles;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;

import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;

import com.wurmonline.ks.ModManagerMod.ModManagerMod;

import javassist.ClassPool;
import javassist.CannotCompileException;
import javassist.CtClass;
import javassist.CtConstructor;
import javassist.expr.ExprEditor;
import javassist.expr.MethodCall;

/**
 * Mod Profiles as an add-on to "Mod Manager" by Spike (mods\ModManagerMod, class
 * com.wurmonline.ks.ModManagerMod.ModManagerMod). Mod Profiles needs it (depend.requires=ModManagerMod).
 *
 * Everything that talks to Spike's mod is in this class, and marked [Spike]. Spike's mod does:
 *   [Spike] the "Mod Manager" button on the launcher (the banner at the top), and his Mod Manager window:
 *           the list of mods with tick boxes, "Add Mod (.zip)", Save / Cancel;
 *   [Spike] switching a mod on or off (renaming mods\x.properties <-> x.properties_disabled);
 *   [Spike] restarting the launcher.
 * Mod Profiles adds (marked [Mod Profiles] in his window): mods saved per player, userpacks on/off per player,
 * SkloGraphics settings per player and copying window layouts. Switching players, Launch_Players.bat and the
 * auto login are Mod Profiles' own and only use Spike's switching and restart.
 *
 * Spike's window and his switching and restart are private in his mod, so they are reached with javassist hooks and
 * reflection. Made for Mod Manager 1.0; if a later version changes them, the hooks log a warning and Mod Profiles
 * still works without its part in his window.
 */
public final class SpikeAddon {
    static final String SPIKE_UI = "com.wurmonline.ks.ModManagerMod.ModManagerMod$1";
    static final String SPIKE_MOD_NAME = "ModManagerMod";

    /** [Spike] his launcher-button handler (ModManagerMod$1), kept so his own switching and restart can be used */
    public static volatile Object ui;
    /** the player the restarted launcher picks again */
    static volatile String restartPlayer;
    /** our part of the window that is open now */
    static CheckBox packsBox;
    static String windowPlayer;

    private SpikeAddon() {
    }

    // ---------------------------------------------------------------- hooks into Spike's mod (at game start)
    static void hook(ClassPool cp) throws Exception {
        CtClass c = cp.get(SPIKE_UI);
        // [Spike] his handler is made when the launcher opens: remember it
        for (CtConstructor k : c.getDeclaredConstructors()) k.insertAfter("{ modprofiles.SpikeAddon.ui = this; }");
        // [Spike] his Mod Manager window: our part is added just before it shows, and read when it closes
        final boolean[] found = {false};
        c.getDeclaredMethod("showModManagerDialog").instrument(new ExprEditor() {
            @Override
            public void edit(MethodCall m) throws CannotCompileException {
                if ("showAndWait".equals(m.getMethodName()) && "javafx.scene.control.Dialog".equals(m.getClassName())) {
                    m.replace("{ modprofiles.SpikeAddon.beforeShow($0); $_ = $proceed($$); modprofiles.SpikeAddon.afterClose($0, $_); }");
                    found[0] = true;
                }
            }
        });
        if (!found[0]) ModProfilesMod.LOG.warning("[ModProfiles] Spike's Mod Manager window not found: Mod Profiles' part of it is missing");
        // [Spike] after his Save switched mods (he then asks to restart): they are that player's mods now
        c.getDeclaredMethod("promptRestart").insertBefore("{ modprofiles.SpikeAddon.afterSave(); }");
        // [Spike] his restart: the restarted launcher picks the same player again
        c.getDeclaredMethod("restartLauncher").insertBefore("{ modprofiles.SpikeAddon.beforeRestart(); }");
        ModProfilesMod.LOG.info("[ModProfiles] added to Spike's Mod Manager");
    }

    // ---------------------------------------------------------------- [Spike] his switching and restart, used by Mod Profiles
    /** [Spike] switch a mod on or off with Mod Manager's own code; false if that could not be done */
    static boolean switchMod(File from, boolean on) {
        Object h = ui;
        if (h == null) return false;
        try {
            ModManagerMod.ModEntry e = new ModManagerMod.ModEntry(from);
            e.setEnabled(on);
            Method m = h.getClass().getDeclaredMethod("applyFileChange", ModManagerMod.ModEntry.class);
            m.setAccessible(true);
            m.invoke(h, e);
            return !from.exists();
        } catch (Throwable t) {
            ModProfilesMod.LOG.log(Level.WARNING, "[ModProfiles] Spike's Mod Manager could not switch " + from.getName(), t);
            return false;
        }
    }

    /** [Spike] restart the launcher with Mod Manager's own code, then pick `player` again */
    static boolean restart(String player) {
        Object h = ui;
        if (h == null) return false;
        try {
            restartPlayer = player;
            Method m = h.getClass().getDeclaredMethod("restartLauncher");
            m.setAccessible(true);
            m.invoke(h);                       // exits the game when it works
            return true;
        } catch (Throwable t) {
            ModProfilesMod.LOG.log(Level.WARNING, "[ModProfiles] Spike's Mod Manager could not restart the launcher", t);
            return false;
        }
    }

    // ---------------------------------------------------------------- called from inside Spike's mod (see hook)
    public static void beforeRestart() {
        String p = restartPlayer != null ? restartPlayer : Profiles.currentPlayer;
        if (p == null) return;
        try {
            Files.write(Profiles.NEXT.toPath(), p.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            ModProfilesMod.LOG.log(Level.WARNING, "[ModProfiles] could not note the player for the restart", e);
        }
    }

    public static void afterSave() {
        try {
            String p = Profiles.currentPlayer;
            Map<String, Boolean> files = Profiles.scan();
            if (p != null) Profiles.saveProfile(p, files);
            Profiles.writeState(p, files);
        } catch (Throwable t) {
            ModProfilesMod.LOG.log(Level.WARNING, "[ModProfiles] could not save the mods", t);
        }
    }

    public static void afterClose(Dialog<?> d, Object result) {
        try {
            if (!(result instanceof Optional) || !((Optional<?>) result).isPresent() || windowPlayer == null) return;   // Cancel
            final String p = windowPlayer;
            if (packsBox != null) Profiles.setUserPacks(p, packsBox.isSelected());
            // the player's own settings (edited in Notepad) go in place now
            java.util.List<String> settings = Settings.switchTo(p, p);
            // [Spike] Save with mods switched: his Mod Manager switches them and asks to restart himself
            boolean modsChanged = false;
            Object list = ((Optional<?>) result).get();
            if (list instanceof java.util.List) for (Object o : (java.util.List<?>) list)
                if (o instanceof ModManagerMod.ModEntry && ((ModManagerMod.ModEntry) o).hasChanged()) modsChanged = true;
            if (!modsChanged && !settings.isEmpty()) Profiles.askRestart(p, Profiles.scan(), settings);
        } catch (Throwable t) {
            ModProfilesMod.LOG.log(Level.WARNING, "[ModProfiles] could not save Mod Profiles' choices", t);
        } finally {
            packsBox = null;
            windowPlayer = null;
        }
    }

    /** [Spike] his window, just before it shows: mark his part, add ours */
    public static void beforeShow(Dialog<?> d) {
        try {
            Node his = d.getDialogPane().getContent();
            if (his == null) return;
            // Mod Profiles needs Mod Manager: switching either off would stop the game from starting, so they are left out
            TableView<?> table = findTable(his);
            if (table != null) table.getItems().removeIf(o -> o instanceof ModManagerMod.ModEntry && isProtected(((ModManagerMod.ModEntry) o).getModName()));

            Label hisTitle = title("Mod Manager by Spike");
            Label always = small("Mod Manager and Mod Profiles are always on, so they are not in the list.");
            VBox left = new VBox(6, hisTitle, his, always);
            VBox.setVgrow(his, javafx.scene.layout.Priority.ALWAYS);

            String p = Profiles.currentPlayer;
            if (p == null) {
                javafx.scene.control.ComboBox<String> box = Profiles.userBox();
                if (box != null && box.getValue() != null && !box.getValue().trim().isEmpty()) p = box.getValue().trim();
            }
            windowPlayer = p;
            VBox ours = new VBox(8, title("Mod Profiles by Axeblade"));
            ours.setPrefWidth(330);
            if (p == null) {
                ours.getChildren().add(wrap("Pick a player in the Name box first: Mod Profiles then keeps the ticked mods for that player."));
                packsBox = null;
            } else {
                ours.getChildren().add(wrap("Player: " + p + ". Save keeps the ticked mods for " + p + "; picking another player in the "
                        + "Name box switches to that player's mods."));
                packsBox = new CheckBox("Use the packs in WurmLauncher\\userpacks");
                packsBox.setSelected(Profiles.userPacksFor(p));
                ours.getChildren().addAll(packsBox, small("Userpacks are read when you press Connect: no restart needed for them."));
                Profiles.addSettingsControls(ours, p);
            }
            HBox all = new HBox(14, left, new Separator(Orientation.VERTICAL), ours, new Separator(Orientation.VERTICAL), Profiles.layoutPane(p));
            all.setPadding(new Insets(4));
            d.getDialogPane().setContent(all);
            d.setResizable(true);
        } catch (Throwable t) {
            ModProfilesMod.LOG.log(Level.WARNING, "[ModProfiles] could not add Mod Profiles to Spike's Mod Manager window", t);
        }
    }

    static boolean isProtected(String mod) {
        return Profiles.SELF.equalsIgnoreCase(mod) || SPIKE_MOD_NAME.equalsIgnoreCase(mod);
    }

    static TableView<?> findTable(Node n) {
        if (n instanceof TableView) return (TableView<?>) n;
        if (n instanceof Pane) for (Node c : ((Pane) n).getChildrenUnmodifiable()) {
            TableView<?> t = findTable(c);
            if (t != null) return t;
        }
        return null;
    }

    static Label title(String t) {
        Label l = new Label(t);
        l.setStyle("-fx-font-weight: bold; -fx-font-size: 13px;");
        return l;
    }

    static Label small(String t) {
        Label l = wrap(t);
        l.setStyle("-fx-font-size: 11px; -fx-text-fill: #555555;");
        return l;
    }

    static Label wrap(String t) {
        Label l = new Label(t);
        l.setWrapText(true);
        l.setMaxWidth(320);
        return l;
    }

}
