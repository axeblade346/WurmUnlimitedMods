/*
 * Lighthouse - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package lighthouse;

import com.wurmonline.client.renderer.GroundItemData;
import com.wurmonline.client.renderer.gui.HeadsUpDisplay;
import com.wurmonline.client.renderer.gui.LighthouseWindow;
import com.wurmonline.shared.constants.PlayerAction;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The Lighthouse line in the right-click menu of a street lamp, and the renaming. The mod uses the game's own Rename :
 * it asks the server for its small rename form, fills it in and sends it back, so the server decides who may do it.
 */
public final class Rename {
    // far from the game's own actions, from server mods' ones and from our other mods'
    static final short MENU = 32701, RENAME = 59;
    private static final Pattern FORM_ID = Pattern.compile("passthrough\\{id=\"id\";text=\"(-?\\d+)\"");
    private static final long WAIT = 6000;

    private enum Stage { IDLE, ASKED, SENT }

    public static volatile HeadsUpDisplay hud;
    private static Stage stage = Stage.IDLE;
    private static long target, deadline;
    private static String newName, oldName;
    private static boolean result;

    private Rename() {
    }

    /** HeadsUpDisplay.popupReceived, before */
    public static void menu(List<PlayerAction> list, long[] targets) {
        try {
            if (list == null || targets == null || targets.length != 1 || Lamps.street(targets[0]) == null) return;
            boolean may = false;
            for (PlayerAction a : list) {
                if (a.getId() == MENU) return;
                may |= a.getId() == RENAME;
            }
            LighthouseWindow.mayRename(targets[0], may);
            // not PlayerAction(String, short, int) : that text is a key bind, the name stays null and the menu crashes the game
            list.add(new PlayerAction(MENU, PlayerAction.ANYTHING, "Lighthouse...", false));
        } catch (Throwable t) {
            LighthouseMod.logger.log(Level.WARNING, "No Lighthouse line in the menu", t);
        }
    }

    /** HeadsUpDisplay.sendPopupAction, before : true = ours, not for the server */
    public static boolean clicked(PlayerAction a, long[] targets) {
        if (a == null || a.getId() != MENU) return false;
        try {
            if (targets != null && targets.length > 0) LighthouseWindow.open(targets[0]);
        } catch (Throwable t) {
            LighthouseMod.logger.log(Level.WARNING, "The Lighthouse window did not open", t);
        }
        return true;
    }

    /** null = asked, else why not */
    public static synchronized String start(long id, String name) {
        if (stage != Stage.IDLE) return "Still busy with the last rename";
        GroundItemData data = Lamps.street(id);
        if (data == null || hud == null) return "The lamp is too far away";
        oldName = text(data);
        if (oldName.equals(name)) return "The lamp already has this name";
        target = id;
        newName = name;
        stage = Stage.ASKED;
        deadline = System.currentTimeMillis() + WAIT;
        try {
            hud.sendAction(new PlayerAction(RENAME, PlayerAction.ANYTHING, "Rename", false), id);
        } catch (RuntimeException e) {
            stage = Stage.IDLE;
            return "Could not ask the server : " + e.getMessage();
        }
        return null;
    }

    private static String text(GroundItemData data) {
        return data.getDescription() == null ? "" : data.getDescription();
    }

    /**
     * ServerConnectionListenerClass.showBMLForm, before. null = not the form we asked for, so the game shows it ;
     * else the answers to send back with its Send button.
     */
    public static synchronized Map<String, String> form(String title, String bml) {
        if (stage != Stage.ASKED || title == null || bml == null || System.currentTimeMillis() > deadline) return null;
        if (!title.startsWith("Setting description for") || !bml.contains("input{id=\"answer\"")) return null;
        if (!bml.contains("text=\"" + oldName + "\"}")) return null;              // the form of another item
        Matcher id = FORM_ID.matcher(bml);
        if (!id.find()) return null;
        Map<String, String> answers = new HashMap<>();
        answers.put("id", id.group(1));
        answers.put("answer", newName);
        stage = Stage.SENT;
        deadline = System.currentTimeMillis() + WAIT;
        return answers;
    }

    static synchronized void tick() {
        if (stage == Stage.IDLE) return;
        if (stage == Stage.SENT) {
            GroundItemData data = Lamps.street(target);
            if (data != null && text(data).equals(newName)) {
                stage = Stage.IDLE;
                Lamps.lookNow();
                LighthouseWindow.renamed(target, "Renamed : " + newName, true);
                return;
            }
        }
        if (System.currentTimeMillis() < deadline) return;
        String why = stage == Stage.ASKED
                ? "The server did not let you rename this lamp. Stand next to it ; only its last owner (or a GM) can rename it."
                : "The name was sent, but the lamp still has its old one : the server refused it, see the Event tab.";
        stage = Stage.IDLE;
        LighthouseWindow.renamed(target, why, false);
    }
}
