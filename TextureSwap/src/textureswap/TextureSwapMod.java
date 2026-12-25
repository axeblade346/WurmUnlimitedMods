package textureswap;

import java.util.Properties;

import javassist.ClassPool;
import javassist.CtClass;
import javassist.CtConstructor;
import javassist.CtMethod;
import org.gotti.wurmunlimited.modloader.classhooks.HookManager;
import org.gotti.wurmunlimited.modloader.interfaces.Configurable;
import org.gotti.wurmunlimited.modloader.interfaces.Initable;
import org.gotti.wurmunlimited.modloader.interfaces.PreInitable;
import org.gotti.wurmunlimited.modloader.interfaces.Versioned;
import org.gotti.wurmunlimited.modloader.interfaces.WurmClientMod;
import org.gotti.wurmunlimited.modsupport.console.ConsoleListener;
import org.gotti.wurmunlimited.modsupport.console.ModConsole;

/**
 * Texture Swap - by Axeblade.
 *
 * Swaps any texture or model the game loads for another one, set by lines in the style of the game's own
 * mappings.txt (mods/textureswap/textureswap-mappings.txt):
 *   resource name = file    the name now points to another file (from the game's jars, a pack or a loose file)
 *   file = file             every model or resource that uses the first file gets the second one instead
 * Loose files can be .dds/.png/.jpg textures, .wom/.dae models or .obj models (turned into a .wom in memory).
 *
 * Right-click a creature > Change texture : a window to type the next picture file in (writes such a line).
 *
 * Hooks the game's resource lookup (Resources, PackResourceUrl, FakeResourceUrl) and its right-click menu; nothing is
 * written to the game's files.
 */
public class TextureSwapMod implements WurmClientMod, Configurable, PreInitable, Initable, Versioned {
    static final String VERSION = "1.1.2";

    private static Properties settings = new Properties();
    private static final java.util.List<String> notes = new java.util.ArrayList<>();

    /** kept until the hooks are done, then written to the log (see preInit) */
    private static void note(String s) { notes.add(s); }

    @Override
    public void configure(Properties p) { settings = p; }

    @Override
    public void preInit() {
        hook(HookManager.getInstance().getClassPool());
        // only now: using Swaps any earlier loads FakeResourceUrl, and then the game's class can't be changed any more
        Swaps.configure(settings);
        for (String s : notes) Swaps.log(s);
        Swaps.load();
    }

    /** every change to the game's classes (separate so it can be tested outside the game) */
    static void hook(ClassPool pool) {
        final String RU = "com.wurmonline.client.resources.ResourceUrl";
        final String BRIDGE = "(Ljava/lang/String;)Lcom/wurmonline/client/resources/ResourceUrl;";

        // resource names (and files found through a resource name)
        try {
            CtClass res = pool.get("com.wurmonline.client.resources.Resources");
            for (CtConstructor c : res.getDeclaredConstructors()) c.insertAfter("textureswap.Swaps.resources = this;");
            CtMethod gr = res.getDeclaredMethod("getResource");
            // after first, so the early return of a swapped name below doesn't go through it as well
            gr.insertAfter("{ $_ = textureswap.Swaps.afterName($1, $_); }");
            gr.insertBefore("{ textureswap.Swaps.resources = this; " + RU + " ts$r = textureswap.Swaps.byName($1); if (ts$r != null) return ts$r; }");
            note("hook Resources.getResource : ok");
        } catch (Throwable e) { note("hook Resources.getResource FAILED : " + e); }

        // textures (and other files) a model asks for by its own file name: the game calls derive() on the model's url
        try {
            CtClass pru = pool.get("com.wurmonline.client.resources.PackResourceUrl");
            pru.getMethod("derive", BRIDGE).insertBefore(
                    "{ " + RU + " ts$r = textureswap.Swaps.derived(this, $1, false); if (ts$r != null) return ts$r; }");
            pru.getMethod("changeFilePath", BRIDGE).insertBefore(
                    "{ " + RU + " ts$r = textureswap.Swaps.derived(this, $1, true); if (ts$r != null) return ts$r; }");
            note("hook PackResourceUrl : ok");
        } catch (Throwable e) { note("hook PackResourceUrl FAILED : " + e); }

        // loose files: textures next to a loose model, .obj models served as .wom, overrides on loose files
        try {
            CtClass fru = pool.get("com.wurmonline.client.resources.FakeResourceUrl");
            fru.getDeclaredMethod("derive").insertBefore(
                    "{ " + RU + " ts$r = textureswap.Swaps.derivedLoose(this.url, $1, false); if (ts$r != null) return ts$r; }");
            fru.getDeclaredMethod("changeFilePath").insertBefore(
                    "{ " + RU + " ts$r = textureswap.Swaps.derivedLoose(this.url, $1, true); if (ts$r != null) return ts$r; }");
            fru.getDeclaredMethod("openStream").insertBefore(
                    "{ java.io.InputStream ts$s = textureswap.Swaps.open(this.url); if (ts$s != null) return ts$s; }");
            fru.getDeclaredMethod("getSize").insertBefore(
                    "{ long ts$n = textureswap.Swaps.size(this.url); if (ts$n >= 0L) return ts$n; }");
            fru.getDeclaredMethod("getOverrides").insertBefore(
                    "{ java.util.Map ts$m = textureswap.Swaps.overrides(this.url); if (ts$m != null) return ts$m; }");
            note("hook FakeResourceUrl : ok");
        } catch (Throwable e) { note("hook FakeResourceUrl FAILED : " + e); }

        // the window, and the console for answers to textureswap commands
        try {
            CtClass hud = pool.get("com.wurmonline.client.renderer.gui.HeadsUpDisplay");
            hud.getDeclaredMethod("init").insertAfter(
                    "{ textureswap.Swaps.hud = this; com.wurmonline.client.renderer.gui.TextureSwapWindow.attach(this); }");
            hud.getDeclaredMethod("popupReceived").insertBefore(
                    "if ($1 == this.popupRequestId) textureswap.Retexture.addMenu($2, this.popupTargets);");
            hud.getDeclaredMethod("sendPopupAction").insertBefore(
                    "if (textureswap.Retexture.menuClicked($1, this.popupTargets)) return;");
            note("hook HeadsUpDisplay : ok");
        } catch (Throwable e) { note("hook HeadsUpDisplay FAILED : " + e); }

        // the creatures in view
        try {
            CtClass scl = pool.get("com.wurmonline.client.comm.ServerConnectionListenerClass");
            for (CtMethod m : scl.getDeclaredMethods("addTheCreature")) m.insertAfter("textureswap.Retexture.listener = this;");
            note("hook addTheCreature : ok");
        } catch (Throwable e) { note("hook addTheCreature FAILED : " + e); }
    }

    @Override
    public void init() {
        try {
            ModConsole.addConsoleListener(new ConsoleListener() {
                @Override public boolean handleInput(String line, Boolean silent) { return Swaps.consoleLine(line); }
            });
        } catch (Throwable e) { Swaps.log("console registration FAILED : " + e); }
    }

    @Override
    public String getVersion() { return VERSION; }
}
