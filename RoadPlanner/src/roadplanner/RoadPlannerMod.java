package roadplanner;

import javassist.ClassPool;
import javassist.CtClass;
import javassist.CtMethod;
import org.gotti.wurmunlimited.modloader.classhooks.HookManager;
import org.gotti.wurmunlimited.modloader.interfaces.Initable;
import org.gotti.wurmunlimited.modloader.interfaces.PreInitable;
import org.gotti.wurmunlimited.modloader.interfaces.WurmClientMod;
import org.gotti.wurmunlimited.modsupport.console.ConsoleListener;
import org.gotti.wurmunlimited.modsupport.console.ModConsole;

/**
 * Road Planner recorder for Wurm Unlimited (client mod, Ago's client mod loader).
 * Records your own "coordinates / Dirt above rock / Height above water" readings to a CSV, and
 * exports the surface heights the client already has around you as a DeedPlanner-style .MAP.
 * It never moves the character or sends anything to the server by itself.
 * What it did at start-up is written to WurmLauncher/RoadPlanner/roadplanner.log.
 */
public class RoadPlannerMod implements WurmClientMod, PreInitable, Initable {

    @Override
    public void preInit() {
        RoadPlanner.diag("preInit: loaded by the mod loader");
        ClassPool pool = HookManager.getInstance().getClassPool();
        try {   // the HUD knows the world: start listening for terrain once it exists
            CtClass hud = pool.get("com.wurmonline.client.renderer.gui.HeadsUpDisplay");
            hud.getDeclaredMethod("init").insertAfter("roadplanner.RoadPlanner.start(this.world, this);");
            RoadPlanner.diag("hook HeadsUpDisplay.init: ok");
        } catch (Throwable e) { RoadPlanner.diag("hook HeadsUpDisplay.init FAILED: " + e); }
        try {   // the building list: a background look uses the copy Road Planner made on the game's thread
            CtClass utils = pool.get("com.wurmonline.client.plugins.deedexport.DeedExportUtils");
            utils.getDeclaredMethod("getStructures").insertBefore(
                    "{ com.wurmonline.client.renderer.structures.StructureData[] own = roadplanner.RoadPlanner.ownStructures(); if (own != null) return own; }");
            RoadPlanner.diag("hook DeedExportUtils.getStructures: ok");
        } catch (Throwable e) { RoadPlanner.diag("hook DeedExportUtils.getStructures FAILED: " + e); }
        try {   // every line shown in a chat tab: pick out the /gps readings
            CtClass chat = pool.get("com.wurmonline.client.renderer.gui.ChatPanelComponent");
            int n = 0;
            for (CtMethod m : chat.getDeclaredMethods("addText")) {
                String sig = m.getSignature();
                if (sig.startsWith("(Ljava/lang/String;Ljava/util/List;")) { m.insertBefore("roadplanner.RoadPlanner.chatSegments($1, $2);"); n++; }
                else if (sig.startsWith("(Ljava/lang/String;Ljava/lang/String;")) { m.insertBefore("roadplanner.RoadPlanner.chatText($1, $2);"); n++; }
            }
            RoadPlanner.diag("hook ChatPanelComponent.addText: ok (" + n + ")");
        } catch (Throwable e) { RoadPlanner.diag("hook ChatPanelComponent.addText FAILED: " + e); }
    }

    @Override
    public void init() {
        try {   // console commands through the mod loader's own console support
            ModConsole.addConsoleListener(new ConsoleListener() {
                @Override
                public boolean handleInput(String line, Boolean silent) { return RoadPlanner.consoleLine(line); }
            });
            RoadPlanner.diag("init: console commands 'roadplanner' and 'rp' registered");
        } catch (Throwable e) { RoadPlanner.diag("init: console registration FAILED: " + e); }
    }
}
