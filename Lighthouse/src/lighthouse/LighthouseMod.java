/*
 * Lighthouse - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package lighthouse;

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
 * Entry class. It must not name any of the game's own classes : a game class loaded this early can no longer be
 * changed by other mods, and the launcher then does not open. Lamps, Beams, Glow and Spot are first used in game.
 */
public class LighthouseMod implements WurmClientMod, Configurable, PreInitable, Initable {

    static final Logger logger = Logger.getLogger("Lighthouse");
    private static final String SPOTS = "com.sklotopolis.mod.client.graphics.fx.VehicleLamps";

    @Override
    public void configure(Properties p) {
        Config.load(p);
    }

    @Override
    public void preInit() {
        ClassPool pool = HookManager.getInstance().getClassPool();
        try {
            pool.get("com.wurmonline.client.renderer.effects.EffectRender").getDeclaredMethod("render")
                    .insertAfter("lighthouse.Beams.render($1, this.world);");
        } catch (Throwable t) {
            logger.log(Level.WARNING, "The turning beam could not be set up", t);
        }
        try {
            CtClass hud = pool.get("com.wurmonline.client.renderer.gui.HeadsUpDisplay");
            hud.getDeclaredMethod("init").insertAfter(
                    "{ lighthouse.Rename.hud = this; com.wurmonline.client.renderer.gui.LighthouseWindow.attach(this); }");
            hud.getMethod("textMessage", "(Ljava/lang/String;FFFLjava/lang/String;)V").insertBefore("lighthouse.MapLink.text($1, $5);");
            hud.getMethod("textMessage", "(Ljava/lang/String;Ljava/util/List;)V").insertBefore("lighthouse.MapLink.parts($1, $2);");
            hud.getDeclaredMethod("popupReceived").insertBefore(
                    "if ($1 == this.popupRequestId) lighthouse.Rename.menu($2, this.popupTargets);");
            hud.getDeclaredMethod("sendPopupAction").insertBefore(
                    "if (lighthouse.Rename.clicked($1, this.popupTargets)) return;");
            pool.get("com.wurmonline.client.comm.ServerConnectionListenerClass").getDeclaredMethod("showBMLForm").insertBefore(
                    "{ java.util.Map a = lighthouse.Rename.form($2, $12);"
                            + " if (a != null) { this.world.getServerConnection().sendBmlResponse(a, \"submit\"); return; } }");
        } catch (Throwable t) {
            logger.log(Level.WARNING, "The Lighthouse window could not be set up", t);
        }
        try {
            pool.get("com.wurmonline.client.renderer.gui.HeadsUpDisplay").getDeclaredMethod("init").insertAfter("com.wurmonline.client.renderer.gui.LighthouseSettingsWindow.attach(this);");
        } catch (Throwable t) {
            logger.log(Level.WARNING, "The settings window could not be set up", t);
        }
        // SkloGraphics asks its vehicle lamps for their spotlights once a frame : ours are added to that list, in memory only
        CtClass spots = pool.getOrNull(SPOTS);
        if (spots == null) {
            logger.info("SkloGraphics 1.1 or newer is not on : the soft glow takes the place of the spotlight");
            return;
        }
        try {
            CtClass beam = pool.get("com.sklotopolis.mod.client.graphics.fx.Flashlight$Beam");
            if (beam.getDeclaredField("lamp") == null) return;
            spots.getDeclaredMethod("collect").insertAfter("lighthouse.Spot.collect($1, $3);");
            spots.getDeclaredMethod("any").insertAfter("$_ = $_ || lighthouse.Spot.any();");
            Config.spotHooked = true;
        } catch (Throwable t) {
            logger.log(Level.WARNING, "This SkloGraphics version works differently : no spotlight, the soft glow takes its place", t);
        }
    }

    @Override
    public void init() {
        org.gotti.wurmunlimited.modsupport.console.ModConsole.addConsoleListener((input, silent) -> {
            if (input == null || !input.trim().toLowerCase(java.util.Locale.ROOT).matches("lighthouse(\\s.*)?")) return false;
            Lamps.console(input.trim());
            return true;
        });
        HookManager.getInstance().registerHook("com.wurmonline.client.renderer.gui.HeadsUpDisplay", "gameTick", "()V",
                () -> (proxy, method, args) -> {
                    Object result = method.invoke(proxy, args);
                    Lamps.tick();
                    Rename.tick();
                    return result;
                });
        logger.info("Lighthouse " + getVersion() + " loaded, spotlight " + (Config.spotHooked ? "ready" : "not available"));
    }

    @Override
    public String getVersion() {
        return "1.2.1";
    }
}
