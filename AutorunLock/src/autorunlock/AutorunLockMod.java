/*
 * Autorun Lock - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package autorunlock;

import javassist.ClassPool;
import javassist.CtClass;
import org.gotti.wurmunlimited.modloader.classhooks.HookManager;
import org.gotti.wurmunlimited.modloader.interfaces.Configurable;
import org.gotti.wurmunlimited.modloader.interfaces.Initable;
import org.gotti.wurmunlimited.modloader.interfaces.PreInitable;
import org.gotti.wurmunlimited.modloader.interfaces.WurmClientMod;

import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Autorun Lock: autorun on and off from a window, the walking direction held on a line while autorun is on,
 * autorun stopped before a steep slope, and where you are (tile, nearest highway) in the window and in the
 * compass's mouse-over.
 *
 * This class is what the mod loader makes at start-up. It must not name any of the game's own classes
 * (not even as a field type): a game class loaded this early is frozen, and then other mods (bdew's FixVBO,
 * SkloGraphics) can no longer change it, which stopped the client from starting once. Everything that uses
 * the game is in Autorun, first used from inside the game's own HUD.
 *
 * Hooks: only code added after the game's own methods (insertAfter), never the modloader's registerHook, which
 * moves a method's body away and so hides it from mods that edit that body (as Loot Map Assistant's
 * PlayerObj.gametick hook did to SkloGraphics' hold-X align). The mod does not touch PlayerObj's methods at all:
 * it reads and sets the player's autorun and heading from the HUD's tick.
 */
public class AutorunLockMod implements WurmClientMod, Configurable, PreInitable, Initable {

    static final Logger logger = Logger.getLogger("AutorunLock");
    private Properties properties = new Properties();
    private static Properties settings = new Properties();

    /** the settings from autorunlock.properties, for Autorun when the game first needs it */
    public static Properties settings() { return settings; }

    @Override
    public void configure(Properties p) {
        properties = p;
        settings = p;
    }

    @Override
    public void preInit() {
        ClassPool pool = HookManager.getInstance().getClassPool();
        try {
            CtClass hud = pool.get("com.wurmonline.client.renderer.gui.HeadsUpDisplay");
            hud.getDeclaredMethod("init").insertAfter("autorunlock.Autorun.hudInit(this);");
            hud.getDeclaredMethod("gameTick").insertAfter("autorunlock.Autorun.hudTick();");
        } catch (Throwable t) {
            logger.log(Level.WARNING, "Could not add the autorun lock to the game's HUD (the mod will do nothing)", t);
        }
        try {
            CtClass compass = pool.get("com.wurmonline.client.renderer.gui.CompassComponent");
            compass.getDeclaredMethod("pick").insertAfter("autorunlock.Autorun.compassPick($1);");
        } catch (Throwable t) {
            logger.log(Level.WARNING, "Could not add to the compass mouse-over", t);
        }
    }

    @Override
    public void init() {
        try {
            org.gotti.wurmunlimited.modsupport.console.ModConsole.addConsoleListener((input, silent) -> Autorun.consoleInput(input));
        } catch (Throwable t) {
            logger.log(Level.WARNING, "Could not add the console command (the window still works)", t);
        }
        logger.info("Autorun lock " + getVersion() + " loaded");
    }

    @Override
    public String getVersion() {
        return "1.3";
    }
}
