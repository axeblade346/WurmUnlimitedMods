package animalcolour;

import com.wurmonline.client.renderer.cell.CreatureCellRenderable;
import com.wurmonline.client.renderer.gui.AnimalColourWindows;
import com.wurmonline.client.renderer.gui.HeadsUpDisplay;
import com.wurmonline.shared.constants.PlayerAction;
import com.wurmonline.shared.util.MulticolorLineSegment;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Right-click menu "Animal Colour MOD" (Modify, Options) and what happens after Accept in the Modify window:
 *  1. the mod examines the animal for you; the trait line of that examine is kept out of the Event tab and turned
 *     into the trait number (how many traits show depends on your Animal Husbandry, as with a normal examine);
 *  2. it opens the game's own Manage Animal window, puts "Name HEX_Colour traitNumber" in the name box and presses
 *     Apply Changes for you (nothing else in that window changes), then closes it.
 * A GM gets a small name form instead for an animal that isn't branded; the mod fills that in too.
 * If Manage Animal doesn't open (you may not manage that animal), the colour shows only for you until you log out.
 */
public final class Flow {
    private Flow() { }

    public static volatile HeadsUpDisplay hud;

    static final short MODIFY = 32601, OPTIONS = 32602;
    static final short MANAGE_ANIMAL = 663;

    private enum Stage { IDLE, EXAMINE, RENAME, APPLIED }

    private static Stage stage = Stage.IDLE;
    private static long target, deadline, traits;
    private static String newName, petName;
    private static float[] newColour;
    private static boolean sawTraits;

    // ---------------------------------------------------------------- menu
    /** PlayerAction(String, short, int) takes a key bind, not a name: the name stays null and the menu crashes the game */
    public static PlayerAction item(String name, short id) {
        return new PlayerAction(id, PlayerAction.ANYTHING, name, false);
    }

    /** a negative id -N is a submenu with the next N entries */
    public static PlayerAction[] menu() {
        return new PlayerAction[]{item("Animal Colour MOD", (short) -2), item("Modify", MODIFY), item("Options", OPTIONS)};
    }

    /** HeadsUpDisplay.popupReceived, before: add the menu when the right-click was on one creature the mod colours */
    public static void addMenu(List<PlayerAction> list, long[] targets) {
        try {
            if (list == null || targets == null || targets.length != 1) return;
            CreatureCellRenderable r = Tint.find(targets[0]);
            if (!Tint.inScope(r)) return;
            for (PlayerAction a : menu()) list.add(a);
        } catch (RuntimeException e) { AC.log("menu : " + e); }
    }

    /** HeadsUpDisplay.sendPopupAction, before: true = one of ours, don't send it to the server */
    public static boolean menuClicked(PlayerAction a, long[] targets) {
        if (a == null) return false;
        if (a.getId() == MODIFY) {
            if (targets != null && targets.length > 0) AnimalColourWindows.modify(targets[0]);
            return true;
        }
        if (a.getId() == OPTIONS) { AnimalColourWindows.toggleOptions(); return true; }
        return false;
    }

    // ---------------------------------------------------------------- what the Modify window shows
    /** [0] name, [1] HEX_Colour, [2] what the creature is called now */
    public static String[] suggestion(long id) {
        CreatureCellRenderable r = Tint.find(id);
        String full = r == null || r.getCreatureData() == null ? "" : r.getCreatureData().getName();
        String[] p = AC.parsePet(AC.petName(full));
        String name = p != null && !p[0].isEmpty() ? p[0] : AC.idName(id);
        String hex = p != null && p[1] != null ? p[1] : AC.hex(AC.idColour(id));
        return new String[]{name, hex, full};
    }

    public static boolean busy() { return stage != Stage.IDLE; }

    // ---------------------------------------------------------------- Accept
    public static synchronized String accept(long id, String name, float[] colour) {
        if (stage != Stage.IDLE) return "Still busy with the last animal, try again in a few seconds";
        if (hud == null) return "Not logged in yet";
        target = id;
        newName = name;
        newColour = colour;
        traits = 0;
        sawTraits = false;
        stage = Stage.EXAMINE;
        deadline = System.currentTimeMillis() + Math.max(800, AC.examineWaitMs);
        try {
            hud.sendAction(PlayerAction.EXAMINE, id);
        } catch (RuntimeException e) {
            stage = Stage.IDLE;
            return "Could not examine the animal : " + e.getMessage();
        }
        AC.log("examine " + id + " for '" + name + "' " + AC.hex(colour));
        return null;
    }

    /** ServerConnectionListenerClass.textMessage, before: true = keep this line out of the Event tab */
    public static boolean swallow(String message) {
        if (stage != Stage.EXAMINE || System.currentTimeMillis() > deadline + 500) return false;
        if (!AC.isTraitLine(message)) return false;
        synchronized (Flow.class) {
            traits |= AC.traitBits(message);
            sawTraits = true;
        }
        return true;
    }

    public static boolean swallow(List<MulticolorLineSegment> segments) {
        if (stage != Stage.EXAMINE || segments == null) return false;
        StringBuilder b = new StringBuilder();
        for (MulticolorLineSegment s : segments) b.append(s.getText());
        return swallow(b.toString());
    }

    /** every game tick */
    public static void tick() {
        Stage s = stage;
        if (s == Stage.IDLE) return;
        long now = System.currentTimeMillis();
        if (now < deadline) return;
        synchronized (Flow.class) {
            if (stage == Stage.EXAMINE) {
                petName = AC.buildPet(newName, AC.hex(newColour), traits);
                stage = Stage.RENAME;
                deadline = now + 6000;
                AC.log("traits " + traits + (sawTraits ? "" : " (no trait line seen)") + ", renaming " + target + " to '" + petName + "'");
                try {
                    hud.sendAction(item("Manage Animal", MANAGE_ANIMAL), target);
                } catch (RuntimeException e) { failed("could not ask for Manage Animal : " + e.getMessage()); }
            } else if (stage == Stage.RENAME) {
                failed("Manage Animal did not open. The animal must be branded to your deed, and the mayor (or a GM) must do "
                        + "the rename");
            } else if (stage == Stage.APPLIED) {
                event("Animal Colour : name sent as '" + petName + "' (if it didn't change, the server refused it)", false);
                stage = Stage.IDLE;
            }
        }
    }

    private static void failed(String why) {
        event("Animal Colour : " + why + ". The colour " + AC.hex(newColour) + " shows only for you until you log out.", true);
        Tint.sessionColour(target, newColour);
        AC.log("rename failed " + target + " : " + why);
        stage = Stage.IDLE;
    }

    /** the server opens the window once more after a change; that one is kept shut too (once, for a few seconds) */
    private static long echoUntil;
    private static boolean hideNow;

    private static boolean takeEcho() {
        boolean echo = System.currentTimeMillis() < echoUntil;
        echoUntil = 0;
        return echo;
    }

    private static void applied() {
        stage = Stage.APPLIED;
        deadline = System.currentTimeMillis() + 6000;
        echoUntil = System.currentTimeMillis() + 4000;
    }

    /**
     * ServerConnectionListenerClass.showBMLForm, before. An animal that isn't branded has no permissions, so a GM gets a
     * small form with only the name in it instead of the Manage Animal window.
     * null = not ours, show it; empty = keep it shut; else the answers to send back with the "save" button.
     */
    public static synchronized Map<String, String> bmlForm(String title, String bml) {
        if (title == null || bml == null || !title.endsWith("Manage Permissions")) return null;
        Matcher id = FORM_ID.matcher(bml);
        if (stage != Stage.RENAME) return takeEcho() ? new HashMap<>() : null;
        if (!id.find()) return null;
        if (!bml.contains("input{id=\"object\"")) {
            failed("the server doesn't let you change this animal's name");
            return new HashMap<>();
        }
        Map<String, String> answers = new HashMap<>();
        answers.put("id", id.group(1));
        answers.put("object", petName);
        if (bml.contains("input{id=\"owner\"")) answers.put("owner", "");
        applied();
        AC.log("rename form '" + title + "' : applying '" + petName + "'");
        return answers;
    }

    private static final Pattern FORM_ID = Pattern.compile("passthrough\\{id=\"id\";text=\"(-?\\d+)\"");

    /** PermissionManagementWindow.setup, after: true = fill in our name and press Apply Changes */
    public static synchronized boolean takeRename(String objectType, String objectName, boolean mayRename) {
        hideNow = false;
        if (stage != Stage.RENAME) { hideNow = takeEcho(); return false; }
        hideNow = true;
        if (!mayRename) {
            failed("you may manage this animal, but only the mayor of the deed it is branded to can change its name");
            return false;
        }
        applied();
        AC.log("Manage Animal window for '" + objectName + "' (" + objectType + ") : applying '" + petName + "'");
        return true;
    }

    public static String renameTo() { return petName; }

    /** ServerConnectionListenerClass.setupPermissionsManagement, after: close the window the mod used */
    public static boolean hideWindow() { return hideNow; }

    /** the server said no */
    public static synchronized void applyFailed(String message) {
        if (stage != Stage.APPLIED) return;
        failed("the server refused the name (" + message + ")");
    }

    /** a creature was added again or renamed: was it ours, with the new name? */
    public static synchronized void seen(long id) {
        if (stage != Stage.APPLIED || id != target) return;
        CreatureCellRenderable r = Tint.find(id);
        String pet = r == null || r.getCreatureData() == null ? null : AC.petName(r.getCreatureData().getName());
        if (pet != null && pet.equals(petName)) {
            event("Animal Colour : renamed to '" + petName + "'", false);
            AC.log("renamed " + id + " to '" + petName + "'");
            Tint.sessionColour(id, null);
            stage = Stage.IDLE;
        }
    }

    public static void event(String s, boolean bad) {
        try {
            if (hud != null) {
                if (bad) hud.textMessage(":Event", 1f, 0.3f, 0.3f, s);
                else hud.textMessage(":Event", 0.6f, 1f, 0.6f, s);
            }
        } catch (RuntimeException e) { /* ignore */ }
    }

    // ---------------------------------------------------------------- console
    static void say(String s) {
        try { if (hud != null) hud.consoleOutput("[animalcolour] " + s); } catch (RuntimeException e) { /* ignore */ }
        AC.log(s);
    }

    static boolean consoleLine(String line) {
        if (line == null) return false;
        String[] a = line.trim().split("\\s+");
        if (!a[0].equalsIgnoreCase("animalcolour") && !a[0].equalsIgnoreCase("animalcolor")) return false;
        String c = a.length > 1 ? a[1].toLowerCase() : "";
        switch (c) {
            case "gui":
                AnimalColourWindows.toggleOptions();
                break;
            case "on":
            case "off":
                AC.setting("enabled", String.valueOf(c.equals("on")));
                say("enabled : " + c + " (not saved yet)");
                break;
            case "test":
                if (a.length > 2 && (a[2].equalsIgnoreCase("on") || a[2].equalsIgnoreCase("off"))) {
                    AC.setting("testMode", String.valueOf(a[2].equalsIgnoreCase("on")));
                    say("testMode : " + a[2].toLowerCase() + " (not saved yet)");
                } else if (a.length > 2 && AC.parseColour(a[2]) != null) {
                    AC.setting("testColour", a[2]);
                    AC.setting("testMode", "true");
                    say("testColour : " + AC.hex(AC.testColour) + ", testMode : on (not saved yet)");
                } else say("testMode : " + (AC.testMode ? "on" : "off") + " (animalcolour test on|off|HEX_Colour)");
                break;
            case "refresh":
                Tint.refreshAll();
                say("all creatures coloured again");
                break;
            default:
                say("enabled : " + (AC.enabled ? "on" : "off") + ", testMode : " + (AC.testMode ? "on " + AC.hex(AC.testColour) : "off")
                        + "   (animalcolour on|off, animalcolour test on|off|HEX_Colour, animalcolour refresh, animalcolour gui)");
        }
        return true;
    }
}
