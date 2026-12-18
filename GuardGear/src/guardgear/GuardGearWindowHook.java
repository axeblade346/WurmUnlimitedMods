package guardgear;

import com.wurmonline.client.renderer.gui.GuardGearWindow;
import com.wurmonline.client.renderer.gui.HeadsUpDisplay;

/** adds the "Guard Gear options" window when the game's interface is made, and opens / closes it */
public final class GuardGearWindowHook {
    private static volatile GuardGearWindow window;

    private GuardGearWindowHook() { }

    public static void attach(HeadsUpDisplay hud) {
        try { window = GuardGearWindow.attach(hud); }
        catch (Throwable e) { GuardGear.log("could not add the Guard Gear options window : " + e); }
    }

    static boolean toggle() {
        GuardGearWindow w = window;
        if (w == null) return false;
        w.toggle();
        return true;
    }
}
