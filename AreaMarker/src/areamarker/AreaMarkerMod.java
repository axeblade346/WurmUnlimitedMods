package areamarker;

import javassist.ClassPool;
import javassist.CtClass;
import org.gotti.wurmunlimited.modloader.classhooks.HookManager;
import org.gotti.wurmunlimited.modloader.interfaces.Configurable;
import org.gotti.wurmunlimited.modloader.interfaces.Initable;
import org.gotti.wurmunlimited.modloader.interfaces.PreInitable;
import org.gotti.wurmunlimited.modloader.interfaces.Versioned;
import org.gotti.wurmunlimited.modloader.interfaces.WurmClientMod;
import org.gotti.wurmunlimited.modsupport.console.ConsoleListener;
import org.gotti.wurmunlimited.modsupport.console.ModConsole;

import java.util.Locale;
import java.util.Properties;

/**
 * Area Marker - by Axeblade. Idea by Spike.
 *
 * Right-click an altar > Area Marker > Show sermon area, a guard tower > Show tower spacing, or any item or tile >
 * Show area... (asks for the range).
 *
 * Start-up code here may only use Log and Settings: see Log for why (1.0.1 fix).
 * The tiles are marked the way the game marks highway protection (its own
 * TilesOverlay), so it works on the Legacy and the Modern renderer. Client side only; nothing goes to the server.
 */
public class AreaMarkerMod implements WurmClientMod, Configurable, PreInitable, Initable, Versioned {
    static final String VERSION = "1.0.3";

    @Override
    public void configure(Properties p) { Settings.configure(p); }

    @Override
    public void preInit() {
        ClassPool pool = HookManager.getInstance().getClassPool();
        try {
            CtClass hud = pool.get("com.wurmonline.client.renderer.gui.HeadsUpDisplay");
            hud.getDeclaredMethod("init").insertAfter(
                    "{ areamarker.Areas.newWorld(); areamarker.Areas.hud = this; com.wurmonline.client.renderer.gui.AreaMarkerWindow.attach(this); }");
            hud.getDeclaredMethod("gameTick").insertAfter("areamarker.Areas.tick();");
            hud.getDeclaredMethod("popupReceived").insertBefore(
                    "if ($1 == this.popupRequestId) areamarker.Menu.add($2, this.popupTargets);");
            hud.getDeclaredMethod("sendPopupAction").insertBefore(
                    "if (areamarker.Menu.clicked($1, this.popupTargets)) return;");
            Log.log("hook HeadsUpDisplay : ok");
        } catch (Throwable e) { Log.log("hook HeadsUpDisplay FAILED : " + e); }
        try {
            pool.get("com.wurmonline.client.renderer.WorldRender").getDeclaredMethod("renderPickedItem").insertAfter(
                    "areamarker.Lines.render(this.queuePick, this.customPickFill, this.customPickOutline, this.customPickFillDepth, this.world);");
            Log.log("hook WorldRender (area lines) : ok");
        } catch (Throwable e) { Log.log("hook WorldRender FAILED : " + e); }
    }

    @Override
    public void init() {
        try {
            ModConsole.addConsoleListener(new ConsoleListener() {
                @Override public boolean handleInput(String line, Boolean silent) { return Console.handle(line); }
            });
        } catch (Throwable e) { Log.log("console registration FAILED : " + e); }
    }

    @Override
    public String getVersion() { return VERSION; }
}
