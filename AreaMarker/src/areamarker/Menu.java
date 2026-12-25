package areamarker;

import com.wurmonline.client.renderer.gui.AreaMarkerWindow;
import com.wurmonline.shared.constants.PlayerAction;

import java.util.ArrayList;
import java.util.List;

/** The Area Marker submenu in the game's right-click menu (client side only, never sent to the server). */
public final class Menu {
    // high ids, far from the game's own actions and from server mods' ones
    static final short SERMON = 32101, TOWER = 32102, AREA = 32103, CLEAR = 32104, CLEAR_ALL = 32105;

    /** HeadsUpDisplay.popupReceived, before */
    public static void add(List<PlayerAction> list, long[] targets) {
        try {
            if (list == null || targets == null || targets.length != 1) return;
            Areas.Target t = Areas.target(targets[0]);
            if (t == null) return;
            // not PlayerAction(String, short, int): that String is a key bind, the name stays null and the menu crashes the game
            List<PlayerAction> sub = new ArrayList<>();
            if (t.isAltar()) sub.add(new PlayerAction(SERMON, PlayerAction.ANYTHING, "Show sermon area", false));
            if (t.isGuardTower() || t.isArcheryTower()) sub.add(new PlayerAction(TOWER, PlayerAction.ANYTHING, "Show tower spacing", false));
            sub.add(new PlayerAction(AREA, PlayerAction.ANYTHING, "Show area...", false));
            if (Areas.has(t.key)) sub.add(new PlayerAction(CLEAR, PlayerAction.ANYTHING, "Clear this area", false));
            if (Areas.any()) sub.add(new PlayerAction(CLEAR_ALL, PlayerAction.ANYTHING, "Clear all areas", false));
            // a negative id is a submenu holding the next (-id) entries
            list.add(new PlayerAction((short) -sub.size(), PlayerAction.ANYTHING, "Area Marker", false));
            list.addAll(sub);
        } catch (Throwable e) { Areas.log("menu FAILED : " + e); }
    }

    /** HeadsUpDisplay.sendPopupAction, before: true = ours, not for the server */
    public static boolean clicked(PlayerAction a, long[] targets) {
        if (a == null) return false;
        short id = a.getId();
        if (id < SERMON || id > CLEAR_ALL) return false;
        try {
            Areas.Target t = targets != null && targets.length > 0 ? Areas.target(targets[0]) : null;
            switch (id) {
                case SERMON: if (t != null) say(Areas.sermon(t).label()); break;
                case TOWER: if (t != null) say(Areas.towerSpacing(t).label()); break;
                case AREA: if (t != null) AreaMarkerWindow.open(t); break;
                case CLEAR: if (t != null && Areas.remove(t.key)) say("Cleared : " + t.where()); break;
                case CLEAR_ALL: say("Cleared " + Areas.clearAll() + " area(s)"); break;
                default: break;
            }
        } catch (Throwable e) { Areas.log("menu click FAILED : " + e); }
        return true;
    }

    /** a line in the Event tab */
    static void say(String s) {
        try { Areas.hud.textMessage(":Event", 0.66f, 0.85f, 0.66f, "Area Marker : " + s); } catch (Throwable e) { /* no hud */ }
    }

    private Menu() { }
}
