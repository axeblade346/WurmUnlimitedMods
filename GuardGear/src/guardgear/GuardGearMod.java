package guardgear;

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

/**
 * Guard Gear (proof of concept) - by Axeblade.
 * Tower and kingdom guards that wear or hold gear are drawn with the game's own player body, face, hair and
 * animations, dressed in the gear the server already sends. Guards without gear keep their normal look.
 * Uses only the game's own models and textures (graphics.jar): the mod has no model, texture or animation files.
 */
public class GuardGearMod implements WurmClientMod, Configurable, PreInitable, Initable {
    @Override
    public void configure(java.util.Properties p) { GuardGear.configure(p); }

    @Override
    public void preInit() {
        ClassPool pool = HookManager.getInstance().getClassPool();
        try {
            CtClass scl = pool.get("com.wurmonline.client.comm.ServerConnectionListenerClass");
            for (CtMethod m : scl.getDeclaredMethods("addTheCreature")) m.insertBefore("guardgear.GuardGear.added(this, $args);");
            for (CtMethod m : scl.getDeclaredMethods("addClothing")) {
                m.insertBefore("{ guardgear.GuardGear.gear(this, $1); $3 = guardgear.GuardGear.slot(this, $1, $2, $3); }");
                m.insertAfter("guardgear.GuardGear.afterGear(this, $1, $3);");
            }
            for (CtMethod m : scl.getDeclaredMethods("removeClothing")) {
                m.insertBefore("$2 = guardgear.GuardGear.removing(this, $1, $2);");
                m.insertAfter("guardgear.GuardGear.afterRemove(this, $1, $2);");
            }
            for (CtMethod m : scl.getDeclaredMethods("setEquipment")) m.insertBefore("guardgear.GuardGear.gear(this, $1);");
            for (CtMethod m : scl.getDeclaredMethods("deleteCreature")) m.insertBefore("guardgear.GuardGear.deleted($1);");
            GuardGear.log("hooks : ok");
        } catch (Throwable e) { GuardGear.log("hooks FAILED : " + e); }
        try {
            CtClass hud = pool.get("com.wurmonline.client.renderer.gui.HeadsUpDisplay");
            hud.getDeclaredMethod("init").insertAfter("{ guardgear.GuardGear.hud = this; guardgear.GuardGearWindowHook.attach(this); }");
        } catch (Throwable e) { GuardGear.log("hook HeadsUpDisplay.init FAILED : " + e); }
        try {
            // the game paints a player-type body's textures in a fixed order with the helmet after the tabard, so a
            // coif's lower part covers the tabard; for dressed guards the tabard is painted once more, last
            CtClass pcr = pool.get("com.wurmonline.client.renderer.cell.PlayerCellRenderable");
            pcr.getDeclaredMethod("changePlayerTexture").insertAfter(
                    "{ if (guardgear.GuardGear.tabardOnTop(getId())) {"
                    + " com.wurmonline.client.renderer.cell.PlayerArmorEquipement e = getEquippedArmor();"
                    + " String m = e == null ? null : e.getEquipementModelName(15);"
                    + " if (m != null) com.wurmonline.client.renderer.cell.PlayerArmorBuilder.setArmorTextures(world, m, getKingdomId(),"
                    + " isMale, armorTextureList, e.getEquipementRarity(15), e.getColor(15), e.getSecondaryColor(15)); } }");
        } catch (Throwable e) { GuardGear.log("hook tabard on top FAILED : " + e); }
        try {
            // text above guards' heads: drawn by the game's interface renderer at the start of each frame
            CtClass ren = pool.get("com.wurmonline.client.renderer.gui.Renderer");
            ren.getDeclaredMethod("execute").insertBefore("guardgear.GuardLabels.draw($1, this.hud, this.text, this.tickFraction);");
        } catch (Throwable e) { GuardGear.log("hook Renderer.execute FAILED : " + e); }
    }

    @Override
    public void init() {
        try {
            ModConsole.addConsoleListener(new ConsoleListener() {
                @Override public boolean handleInput(String line, Boolean silent) { return GuardGear.consoleLine(line); }
            });
        } catch (Throwable e) { GuardGear.log("console registration FAILED : " + e); }
    }
}
