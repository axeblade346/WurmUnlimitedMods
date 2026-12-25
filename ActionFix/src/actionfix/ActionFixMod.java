/*
 * Action Fix - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package actionfix;

import javassist.CtClass;
import org.gotti.wurmunlimited.modloader.classhooks.HookManager;
import org.gotti.wurmunlimited.modloader.interfaces.PreInitable;
import org.gotti.wurmunlimited.modloader.interfaces.WurmClientMod;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Lets bdew's action mod start next to Wurm HUD Remastered.
 *
 * Remastered's Keybinder makes the game load PlayerAction before the mods' init. The class is then frozen, and
 * bdew's action mod stops at its first step (the action numbers in menus), before it adds the "act" command.
 * This only marks the class as changeable again, before any mod's init. The game keeps the class it already loaded, so
 * "act" works and "act_show on" still shows no numbers. It changes no other mod's files and names no game class.
 */
public class ActionFixMod implements WurmClientMod, PreInitable {

    private static final Logger logger = Logger.getLogger("ActionFix");

    @Override
    public void preInit() {
        try {
            CtClass action = HookManager.getInstance().getClassPool().get("com.wurmonline.shared.constants.PlayerAction");
            if (action.isFrozen()) {
                action.defrost();
                logger.info("Action Fix " + getVersion() + ": PlayerAction was loaded early, bdew's action mod can start now");
            } else {
                logger.info("Action Fix " + getVersion() + ": nothing to do");
            }
        } catch (Throwable t) {
            logger.log(Level.WARNING, "Action Fix could not help bdew's action mod", t);
        }
    }

    @Override
    public String getVersion() { return "1.0.0"; }
}
