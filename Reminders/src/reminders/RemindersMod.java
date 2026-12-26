/*
 * Reminders - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package reminders;

import javassist.ClassPool;
import javassist.CtClass;
import org.gotti.wurmunlimited.modloader.classhooks.HookManager;
import org.gotti.wurmunlimited.modloader.interfaces.Configurable;
import org.gotti.wurmunlimited.modloader.interfaces.Initable;
import org.gotti.wurmunlimited.modloader.interfaces.PreInitable;
import org.gotti.wurmunlimited.modloader.interfaces.WurmClientMod;
import org.gotti.wurmunlimited.modsupport.console.ConsoleListener;
import org.gotti.wurmunlimited.modsupport.console.ModConsole;

import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Entry class. It must not name any of the game's own classes : a game class loaded this early can no longer be
 * changed by other mods, and the launcher then does not open. Client is first used in game.
 */
public class RemindersMod implements WurmClientMod, Configurable, PreInitable, Initable, ConsoleListener {

    private static final Logger logger = Logger.getLogger("Reminders");
    private static final String HUD = "com.wurmonline.client.renderer.gui.HeadsUpDisplay";

    @Override
    public void configure(Properties p) {
        Config.load(p);
    }

    @Override
    public void preInit() {
        try {
            ClassPool pool = HookManager.getInstance().getClassPool();
            CtClass hud = pool.get(HUD);
            hud.getMethod("textMessage", "(Ljava/lang/String;FFFLjava/lang/String;)V").insertBefore("reminders.Client.event($1, $5);");
            hud.getMethod("textMessage", "(Ljava/lang/String;Ljava/util/List;)V").insertBefore("reminders.Client.event($1, $2);");
            hud.getDeclaredMethod("gameTick").insertAfter("reminders.Client.tick(this);");
        } catch (Throwable t) {
            logger.log(Level.SEVERE, "The reminders could not be set up", t);
        }
    }

    @Override
    public void init() {
        ModConsole.addConsoleListener(this);
    }

    @Override
    public boolean handleInput(String line, Boolean silent) {
        if (line == null) return false;
        String[] a = line.trim().split("\\s+");
        if (!a[0].equalsIgnoreCase("reminders")) return false;
        Client.command(a);
        return true;
    }

    @Override
    public String getVersion() {
        return "1.0.0";
    }
}
