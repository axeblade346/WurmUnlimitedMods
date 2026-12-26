/*
 * Self Help - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package selfhelp;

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
 * Self Help: /sh &lt;keyword&gt; looks a topic up in the Self Help sheet (a Google Sheet that staff keep up to date,
 * with a local copy in mods/selfhelp/sheet), a window with Search and Refresh, CA Help mode for staff, and
 * fixed Wurmpedia look-ups for the H key menu, Find on Wurmpedia, the crafting window and the console "wiki".
 *
 * Like our other mods this class names none of the game's classes (a game class loaded this early is frozen for
 * other mods). Hooks only add code before or after the game's own (insertBefore / insertAfter).
 */
public class SelfHelpMod implements WurmClientMod, Configurable, PreInitable, Initable {

    static final Logger logger = Logger.getLogger("SelfHelp");
    public static final String VERSION = "1.0.10";

    @Override
    public void configure(Properties p) {
        Settings.load(p);
    }

    @Override
    public void preInit() {
        ClassPool pool = HookManager.getInstance().getClassPool();
        try {
            CtClass hud = pool.get("com.wurmonline.client.renderer.gui.HeadsUpDisplay");
            hud.getDeclaredMethod("init").insertAfter("selfhelp.SelfHelp.hudInit(this);");
            hud.getDeclaredMethod("gameTick").insertAfter("selfhelp.SelfHelp.tick();");
            // every "Find on Wurmpedia" (H key menu, right-click menus, crafting window) and the console's "wiki"
            hud.getDeclaredMethod("showHelpFor").insertBefore("if (selfhelp.WikiFix.intercept($1)) return;");
        } catch (Throwable t) {
            logger.log(Level.WARNING, "Could not add Self Help to the game's HUD (the window and wiki fixes will not work)", t);
        }
        try {
            CtClass cmm = pool.get("com.wurmonline.client.renderer.gui.ChatManagerManager");
            cmm.getDeclaredMethod("handleInput").insertBefore("if (selfhelp.SelfHelp.chatInput($1)) return;");
        } catch (Throwable t) {
            logger.log(Level.WARNING, "Could not add the /sh chat command (the console command still works)", t);
        }
        try {
            CtClass ws = pool.get("com.wurmonline.client.renderer.gui.WikiSearchComponent");
            ws.getDeclaredMethod("openWiki").insertBefore("if (selfhelp.WikiFix.intercept($1)) return;");
        } catch (Throwable t) {
            logger.log(Level.WARNING, "Could not add the wiki fix to the Wiki search window", t);
        }
    }

    @Override
    public void init() {
        try {
            org.gotti.wurmunlimited.modsupport.console.ModConsole.addConsoleListener((input, silent) -> SelfHelp.consoleInput(input));
        } catch (Throwable t) {
            logger.log(Level.WARNING, "Could not add the sh / selfhelp console command", t);
        }
        logger.info("Self Help " + VERSION + " loaded");
    }

    @Override
    public String getVersion() {
        return VERSION;
    }
}
