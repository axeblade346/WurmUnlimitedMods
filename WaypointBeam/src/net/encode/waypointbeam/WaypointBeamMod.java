/*
 * Waypoint Beam - a client mod for Wurm Unlimited.
 *
 * Original mod maker: Meredit (Locath on Discord), who plays Delulu on Sklotopolis Infinity 6.
 * Meredit wrote the original Waypoint Beam 1.0 (the waypoint console command and the beam on a tile).
 * Version 2.0 to 2.4 changes by Axeblade (axeblade346 on the Sklotopolis forums): the options window,
 * the Altar of Three / Bone Altar / custom colour beams, the direction arrow, navigation and saved places.
 */
package net.encode.waypointbeam;

import javassist.ClassPool;
import javassist.CtClass;
import javassist.CtField;
import javassist.CtMethod;
import javassist.expr.ExprEditor;
import javassist.expr.FieldAccess;
import org.gotti.wurmunlimited.modloader.classhooks.HookManager;
import org.gotti.wurmunlimited.modloader.interfaces.Configurable;
import org.gotti.wurmunlimited.modloader.interfaces.Initable;
import org.gotti.wurmunlimited.modloader.interfaces.PreInitable;
import org.gotti.wurmunlimited.modloader.interfaces.WurmClientMod;

import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Waypoint Beam: a pillar of light on a tile of your choice, seen from far away.
 * Original mod by Meredit (Locath on Discord, Delulu on Sklotopolis Infinity 6). 2.0 to 2.4 by Axeblade.
 *
 * This class is what the mod loader makes at start-up. It must not touch any of the game's own classes
 * (not even as a field type): a game class loaded this early is frozen, so no mod can change it in preInit
 * any more - not this one and not others (bdew's FixVBO also changes LightBeamEffect). Everything else
 * lives in Waypoints, which is first used in init(), after every mod's preInit.
 */
public class WaypointBeamMod implements WurmClientMod, Configurable, PreInitable, Initable {

    static final Logger logger = Logger.getLogger("WaypointBeam");
    static boolean beamHooked, arrowHooked;
    private Properties properties = new Properties();

    @Override
    public void configure(Properties p) {
        properties = p;
    }

    /**
     * The beam is the game's own LightBeamEffect (the Altar of Three / Bone Altar beam), so it looks and
     * draws exactly like the altars. Its colour is only the grey it gives each vertex (field l1), so the
     * class gets two extra fields: wbColour (when set, the vertices take r, g, b from it in turn) and
     * wbH (when set, the beam's ground height, which can then follow the land as it loads).
     * The arrow is drawn after the game's effects (EffectRender.render).
     */
    @Override
    public void preInit() {
        ClassPool pool = HookManager.getInstance().getClassPool();
        try {
            CtClass beam = pool.get("com.wurmonline.client.renderer.effects.LightBeamEffect");
            beam.addField(CtField.make("public float[] wbColour;", beam));
            beam.addField(CtField.make("public int wbIdx;", beam));
            beam.addField(CtField.make("public float wbH;", beam), "-1.0E7f");
            CtMethod render = beam.getDeclaredMethod("render");
            render.insertBefore("wbIdx = 0;");
            ExprEditor colour = new ExprEditor() {
                @Override public void edit(FieldAccess f) throws javassist.CannotCompileException {
                    if (!f.isReader()) return;
                    if (f.getFieldName().equals("l1"))
                        f.replace("{ if (wbColour == null) { $_ = $proceed(); } else { $_ = wbColour[wbIdx % 3]; wbIdx++; } }");
                    else if (f.getFieldName().equals("h"))
                        f.replace("{ if (wbH > -999999.0f) { $_ = wbH; } else { $_ = $proceed(); } }");
                }
            };
            render.instrument(colour);
            beam.getDeclaredMethod("gameTick").instrument(colour);
            beamHooked = true;
        } catch (Throwable t) {
            logger.log(Level.WARNING, "Could not prepare the coloured beam (Custom colour will be white)", t);
        }
        // the red arrow: the game's link arrow with the red catseye glow texture, as a resource name of its own
        try {
            CtClass res = pool.get("com.wurmonline.client.resources.Resources");
            res.getDeclaredMethod("getResource").insertBefore(
                    "{ if (\"model.waypointbeam.arrow.red\".equals($1)) { com.wurmonline.client.resources.ResourceUrl wb$r = net.encode.waypointbeam.Waypoints.redArrowUrl(this); if (wb$r != null) return wb$r; } }");
        } catch (Throwable t) {
            logger.log(Level.WARNING, "Could not prepare the red arrow (the route shows green arrows)", t);
        }
        // names over the beams near you, drawn where the game draws its pop-up messages
        try {
            CtClass gr = pool.get("com.wurmonline.client.renderer.gui.Renderer");
            gr.getDeclaredMethod("renderOnscreenMessageViewer").insertAfter(
                    "net.encode.waypointbeam.Waypoints.renderLabels($1, this.headerText, this.text, this.hud.getWidth(), this.hud.getHeight());");
        } catch (Throwable t) {
            logger.log(Level.WARNING, "Could not prepare the beam names", t);
        }
        try {
            CtClass er = pool.get("com.wurmonline.client.renderer.effects.EffectRender");
            er.getDeclaredMethod("render").insertAfter("net.encode.waypointbeam.Waypoints.renderExtras($1);");
            arrowHooked = true;
        } catch (Throwable t) {
            logger.log(Level.WARNING, "Could not prepare the direction arrow", t);
        }
    }

    /**
     * Only hooks here: Waypoints (which uses the game's classes) is first loaded when the game is running,
     * after every mod's init (SkloGraphics changes LightBeamEffect in its init).
     */
    @Override
    public void init() {
        final Properties p = properties;
        org.gotti.wurmunlimited.modsupport.console.ModConsole.addConsoleListener((input, silent) -> Waypoints.consoleInput(p, input));
        HookManager.getInstance().registerHook("com.wurmonline.client.renderer.gui.HeadsUpDisplay", "init", "(II)V",
                () -> (proxy, method, args) -> {
                    Object result = method.invoke(proxy, args);
                    try { Waypoints.hudInit(p, proxy); } catch (Throwable t) { logger.log(Level.WARNING, "Waypoint beam start", t); }
                    return result;
                });
        HookManager.getInstance().registerHook("com.wurmonline.client.renderer.gui.HeadsUpDisplay", "gameTick", "()V",
                () -> (proxy, method, args) -> {
                    Object result = method.invoke(proxy, args);
                    Waypoints.hudTick();
                    return result;
                });
        logger.info("Waypoint beam " + getVersion() + " loaded");
    }

    @Override
    public String getVersion() {
        return "2.5.2";
    }
}
