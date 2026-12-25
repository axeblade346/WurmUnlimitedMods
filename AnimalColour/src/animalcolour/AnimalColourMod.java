package animalcolour;

import javassist.ClassPool;
import javassist.CtClass;
import javassist.CtMethod;
import org.gotti.wurmunlimited.modloader.classhooks.HookManager;
import org.gotti.wurmunlimited.modloader.interfaces.Configurable;
import org.gotti.wurmunlimited.modloader.interfaces.Initable;
import org.gotti.wurmunlimited.modloader.interfaces.PreInitable;
import org.gotti.wurmunlimited.modloader.interfaces.WurmClientMod;
import org.gotti.wurmunlimited.modsupport.console.ConsoleListener;
import org.gotti.wurmunlimited.modsupport.console.ModConsole;

import java.util.Properties;

/**
 * Animal Colour - by Axeblade.
 * Gives animals a colour (only drawn by clients that have this mod): from a HEX_Colour in the animal's name, or
 * worked out from its creature id. Right-click an animal > Animal Colour MOD > Modify to pick a name and colour;
 * the mod examines it, makes a trait number and renames it "Name HEX_Colour traitNumber" through Manage Animal,
 * so every player with the mod sees the same colour, and the traits in the mouse-over text.
 * Uses only the game's own paint, models and textures; no server mod needed.
 */
public class AnimalColourMod implements WurmClientMod, Configurable, PreInitable, Initable {
    @Override
    public void configure(Properties p) { AC.configure(p); }

    public static int failures;

    private static void hook(String what, Runnable r) {
        try { r.run(); AC.log("hook " + what + " : ok"); }
        catch (Throwable e) { failures++; AC.log("hook " + what + " FAILED : " + e); }
    }

    private interface Step { void run() throws Exception; }

    private static Runnable r(Step s) {
        return () -> { try { s.run(); } catch (Exception e) { throw new RuntimeException(e); } };
    }

    @Override
    public void preInit() {
        patch(HookManager.getInstance().getClassPool());
    }

    /** all changes to the game's classes (also used by the offline check in tools/) */
    public static void patch(ClassPool pool) {
        hook("ServerConnectionListenerClass", r(() -> {
            CtClass scl = pool.get("com.wurmonline.client.comm.ServerConnectionListenerClass");
            for (CtMethod m : scl.getDeclaredMethods("addTheCreature")) m.insertAfter("{ animalcolour.Tint.added(this, $1); animalcolour.Flow.seen($1); }");
            scl.getDeclaredMethod("rename").insertAfter("if ($1 == 2) { animalcolour.Tint.renamed($2); animalcolour.Flow.seen($2); }");
            scl.getDeclaredMethod("deleteCreature").insertBefore("animalcolour.Tint.deleted($1);");
            for (CtMethod m : scl.getDeclaredMethods("textMessage")) {
                if (m.getParameterTypes().length == 6) m.insertBefore("if (animalcolour.Flow.swallow($5)) return;");
                else if (m.getParameterTypes().length == 3) m.insertBefore("if (animalcolour.Flow.swallow($2)) return;");
            }
            scl.getDeclaredMethod("setupPermissionsManagement").insertAfter(
                    "if (animalcolour.Flow.hideWindow()) this.world.getHud().getPermissionManagementWindow().hide();");
            scl.getDeclaredMethod("showBMLForm").insertBefore(
                    "{ java.util.Map a = animalcolour.Flow.bmlForm($2, $12); if (a != null) {"
                            + " if (!a.isEmpty()) this.world.getServerConnection().sendBmlResponse(a, \"save\"); return; } }");
            scl.getDeclaredMethod("permissionsApplyChangeFail").insertBefore("animalcolour.Flow.applyFailed($2);");
        }));
        hook("PermissionManagementWindow.setup", r(() -> {
            CtClass w = pool.get("com.wurmonline.client.renderer.gui.PermissionManagementWindow");
            w.getDeclaredMethod("setup").insertAfter(
                    "if (animalcolour.Flow.takeRename($2, $3, $6)) { this.inputName.setText(animalcolour.Flow.renameTo()); this.buttonPressed(this.buttonApply); }");
        }));
        hook("MobileModelRenderable", r(() -> {
            CtClass mm = pool.get("com.wurmonline.client.renderer.cell.MobileModelRenderable");
            CtMethod sp = mm.getDeclaredMethod("setPaint");
            sp.insertBefore("animalcolour.Tint.paintCalled(this, $4, $5);");
            sp.insertAfter("animalcolour.Tint.afterPaint(this, $4, $5);");
            CtMethod render = mm.getDeclaredMethod("render");
            render.insertBefore("animalcolour.Tint.begin(this, this.getId());");
            render.insertAfter("animalcolour.Tint.end();", true);
        }));
        hook("ColladaModelRender.renderTriangleList", r(() -> {
            CtClass cr = pool.get("com.wurmonline.client.renderer.model.collada.ColladaModelRender");
            CtMethod list = cr.getDeclaredMethod("renderTriangleList");
            list.insertBefore("if (animalcolour.Tint.current != null) {"
                    + " $3 = animalcolour.Tint.meshColour($3, $9); animalcolour.Tint.maskOn($9); }");
            list.insertAfter("animalcolour.Tint.maskOff();", true);
        }));
        hook("CreatureCellRenderable.getHoverDescription", r(() -> {
            CtClass cc = pool.get("com.wurmonline.client.renderer.cell.CreatureCellRenderable");
            cc.getDeclaredMethod("getHoverDescription").insertAfter("animalcolour.Tint.hover(this, $1);");
        }));
        hook("HeadsUpDisplay", r(() -> {
            CtClass hud = pool.get("com.wurmonline.client.renderer.gui.HeadsUpDisplay");
            hud.getDeclaredMethod("init").insertAfter(
                    "{ animalcolour.Flow.hud = this; com.wurmonline.client.renderer.gui.AnimalColourWindows.attach(this); }");
            hud.getDeclaredMethod("popupReceived").insertBefore(
                    "if ($1 == this.popupRequestId) animalcolour.Flow.addMenu($2, this.popupTargets);");
            hud.getDeclaredMethod("sendPopupAction").insertBefore(
                    "if (animalcolour.Flow.menuClicked($1, this.popupTargets)) return;");
            hud.getDeclaredMethod("gameTick").insertAfter("animalcolour.Flow.tick();");
        }));
        hook("Resources.loadUserPacks", r(() -> {
            CtClass res = pool.get("com.wurmonline.client.resources.Resources");
            res.getDeclaredMethod("loadUserPacks").insertAfter("animalcolour.UnicornPack.add(this);");
        }));
    }

    @Override
    public void init() {
        try {
            ModConsole.addConsoleListener(new ConsoleListener() {
                @Override public boolean handleInput(String line, Boolean silent) { return Flow.consoleLine(line); }
            });
        } catch (Throwable e) { AC.log("console registration FAILED : " + e); }
    }
}
