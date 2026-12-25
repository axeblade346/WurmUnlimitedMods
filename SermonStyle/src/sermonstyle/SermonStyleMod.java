/*
 * Sermon Style - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package sermonstyle;

import org.gotti.wurmunlimited.modloader.interfaces.Configurable;
import org.gotti.wurmunlimited.modloader.interfaces.Initable;
import org.gotti.wurmunlimited.modloader.interfaces.PreInitable;
import org.gotti.wurmunlimited.modloader.classhooks.HookManager;
import javassist.ClassPool;
import javassist.CtMethod;
import org.gotti.wurmunlimited.modloader.interfaces.WurmClientMod;

import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Sermon Style: makes the sermon tracker easier to read, client side only. Built on BML Style (which must be
 * installed): the tracker, Sermon History and Sermon Warning windows, the Sermon tab and the sermon / god lines
 * of the Event tab. The server gets exactly the same answers as before.
 */
public class SermonStyleMod implements WurmClientMod, Configurable, PreInitable, Initable {

    static final Logger logger = Logger.getLogger("SermonStyle");
    /** false when the quiet refresh hooks are missing (kept here: start-up code must not load QuietRefresh, which names game classes) */
    static volatile boolean quietOk = true;

    @Override
    public void configure(Properties p) {
        Settings.load(p);
    }

    /**
     * Quiet tracker refresh hooks. Start-up code names no game class itself: everything goes through javassist by
     * name, and the inserted code calls only public methods of QuietRefresh.
     */
    @Override
    public void preInit() {
        final String Q = "sermonstyle.QuietRefresh";
        try {
            ClassPool pool = HookManager.getInstance().getClassPool();
            pool.get("com.wurmonline.client.renderer.gui.BmlStyleGui").getDeclaredMethod("forget");
        } catch (Throwable t) {
            quietOk = false;
            logger.info("Quiet tracker refresh needs BML Style 1.4 or later; it is off");
            return;
        }
        try {
            ClassPool pool = HookManager.getInstance().getClassPool();
            javassist.CtClass scc = pool.get("com.wurmonline.client.comm.SimpleServerConnectionClass");
            scc.getDeclaredMethod("sendSingleAction").insertBefore(Q + ".sentSingle($1, $2, $3);");
            scc.getDeclaredMethod("sendAction").insertBefore(Q + ".sentMulti($1, $2, $3);");
            scc.getDeclaredMethod("sendmessage5").insertBefore(Q + ".sentChat($1, $2);");
            CtMethod form = pool.get("com.wurmonline.client.comm.ServerConnectionListenerClass").getDeclaredMethod("showBMLForm");
            form.insertBefore("$1 = " + Q + ".form(this.world.getHud(), $1, $2, $12);");
            form.insertAfter(Q + ".built(this.world.getHud(), $1);");
            pool.get("com.wurmonline.client.renderer.gui.HeadsUpDisplay").getDeclaredMethod("gameTick")
                    .insertAfter(Q + ".tick(this);");
        } catch (Throwable t) {
            quietOk = false;
            logger.log(Level.WARNING, "Quiet tracker refresh could not be added; it is off", t);
        }
    }

    @Override
    public void init() {
        try {
            bmlstyle.BmlStyle.register(new SermonWindows());
            bmlstyle.BmlStyle.registerChat(new SermonChat());
            bmlstyle.BmlStyle.onReload(Settings::reload);
            logger.info("Sermon Style " + getVersion() + " loaded");
        } catch (Throwable t) {
            logger.log(Level.WARNING, "Sermon Style needs BML Style (mods/bmlstyle) with sharedClassLoader=true; it does nothing", t);
        }
    }

    @Override
    public String getVersion() { return "0.7"; }
}
