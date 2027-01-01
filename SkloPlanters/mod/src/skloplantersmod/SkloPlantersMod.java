package skloplantersmod;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.gotti.wurmunlimited.modloader.classhooks.HookManager;
import org.gotti.wurmunlimited.modloader.interfaces.Configurable;
import org.gotti.wurmunlimited.modloader.interfaces.Initable;
import org.gotti.wurmunlimited.modloader.interfaces.Versioned;
import org.gotti.wurmunlimited.modloader.interfaces.WurmClientMod;

import javassist.ClassPool;
import javassist.CtClass;
import javassist.CtConstructor;

/**
 * Sklo Planters (mod form): the Sklo Planters models as a normal client mod.
 *
 * 0.6: this mod ships NO models and NO textures, only code and recipes (planters.txt). At game start the planters
 * are put together on the player's own PC from the Wurm Unlimited models in their packs/graphics.jar (PlanterBuilder),
 * written to mods/skloplantersmod/cache/SkloPlantersBuilt.jar, and that jar is added as a pack in front of all the
 * others. Works on the normal and the beta client and needs no other mod.
 *
 * Both forms at once: no crash. This mod's pack is put in front, so its models are the ones used; the log says so.
 * Planter icons (0.4): a planted pottery planter in an inventory, rack or container is named
 * "pottery planter [woad]" by the server, but always gets the empty planter icon. With planterIcons=true the
 * icon of what grows in it is shown instead (inventory, containers, racks, toolbelt, crafting window).
 * Start-up rule: init() only names game classes as strings for javassist, it never loads them.
 */
public class SkloPlantersMod implements WurmClientMod, Configurable, Initable, Versioned {
    static final Logger LOG = Logger.getLogger("SkloPlantersMod");
    static final String VERSION = "0.6";
    static final File JAR = new File("mods" + File.separator + "skloplantersmod" + File.separator + "skloplantersmod.jar");

    static boolean planterIcons = true;
    static boolean levelPlanters = true;
    static final Map<String, Short> ICONS = new HashMap<>();

    @Override
    public void configure(Properties p) {
        planterIcons = Boolean.parseBoolean(p.getProperty("planterIcons", "true").trim());
        levelPlanters = Boolean.parseBoolean(p.getProperty("levelPlanters", "true").trim());
    }

    @Override
    public void init() {
        if (planterIcons) try {
            loadIcons();
            CtClass item = HookManager.getInstance().getClassPool().get("com.wurmonline.client.game.inventory.InventoryMetaItem");
            String swap = "{ this.type = skloplantersmod.SkloPlantersMod.icon(this.type, this.baseName); }";
            for (CtConstructor c : item.getDeclaredConstructors()) c.insertAfter(swap);
            item.getDeclaredMethod("setType").insertAfter(swap);
            LOG.info("[SkloPlantersMod] planter icons on: " + ICONS.size() + " plants known");
        } catch (Throwable t) {
            LOG.log(Level.WARNING, "[SkloPlantersMod] planter icons could not be added; the models still work", t);
        }
        if (levelPlanters) try {
            // 0.5.1: with Terrain detail on High the game lifts or lowers every small item on the ground by the
            // little bumps it draws on grass (TerrainLod displacement), so on flat ground some pots sank lower than
            // their neighbours. Pots (model.planter.*) now stand on the real ground height, all level.
            CtClass smr = HookManager.getInstance().getClassPool().get("com.wurmonline.client.renderer.cell.StaticModelRenderable");
            final int[] n = {0};
            smr.getDeclaredMethod("updatePos").instrument(new javassist.expr.ExprEditor() {
                @Override
                public void edit(javassist.expr.MethodCall m) throws javassist.CannotCompileException {
                    if (m.getMethodName().equals("getRealDisplacement")) {
                        m.replace("{ $_ = skloplantersmod.SkloPlantersMod.level(this.modelName) ? 0.0f : $proceed($$); }");
                        n[0]++;
                    }
                }
            });
            LOG.info("[SkloPlantersMod] level planters on (" + n[0] + " place" + (n[0] == 1 ? "" : "s") + " changed)");
        } catch (Throwable t) {
            LOG.log(Level.WARNING, "[SkloPlantersMod] levelPlanters could not be added; everything else still works", t);
        }
        try {
            ClassPool cp = HookManager.getInstance().getClassPool();
            CtClass res = cp.get("com.wurmonline.client.resources.Resources");
            // after the game's own packs (and, on the beta client, the userpacks) are set up.
            // JarPack and Pack.init are package-private, so this code is compiled into Resources itself.
            String code = "{ java.io.File f = skloplantersmod.SkloPlantersMod.packFile();"
                    + "  if (f != null) {"
                    + "    try {"
                    + "      com.wurmonline.client.resources.JarPack p = new com.wurmonline.client.resources.JarPack(f);"
                    + "      p.init(this);"
                    + "      this.packs.add(0, p);"
                    + "      skloplantersmod.SkloPlantersMod.loaded(this.packs.size());"
                    + "    } catch (java.io.IOException e) {"
                    + "      skloplantersmod.SkloPlantersMod.failed(e);"
                    + "    }"
                    + "  } }";
            for (CtConstructor c : res.getDeclaredConstructors()) c.insertAfter(code);
            LOG.info("[SkloPlantersMod] " + VERSION + ": planter models will be built from the game's " + GRAPHICS.getPath() + " (no models are shipped with this mod)");
        } catch (Throwable t) {
            LOG.log(Level.SEVERE, "[SkloPlantersMod] could not add the planter models", t);
        }
    }

    static void loadIcons() throws java.io.IOException {
        // read from this mod's jar file itself: the shared class loader does not serve the jar's other files
        try (java.util.jar.JarFile jf = new java.util.jar.JarFile(JAR)) {
            java.util.jar.JarEntry e = jf.getJarEntry("planter-icons.txt");
            if (e == null) throw new java.io.FileNotFoundException("planter-icons.txt is missing from " + JAR.getPath());
            InputStream in = jf.getInputStream(e);
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line; (line = r.readLine()) != null; ) {
                line = line.trim();
                int eq = line.indexOf('=');
                if (line.isEmpty() || line.startsWith("#") || eq < 1) continue;
                try { ICONS.put(line.substring(0, eq).trim().toLowerCase(), Short.valueOf(line.substring(eq + 1).trim())); }
                catch (NumberFormatException ignored) { }
            }
        }
    }

    /** the icon for an inventory item: the plant's icon for "... planter [plant]", otherwise the server's icon */
    public static short icon(short serverIcon, String name) {
        try {
            if (name == null || !name.endsWith("]")) return serverIcon;
            int open = name.lastIndexOf(" [");
            if (open < 0 || !name.substring(0, open).endsWith("planter")) return serverIcon;
            Short plant = ICONS.get(name.substring(open + 2, name.length() - 1).replace(" ", "").toLowerCase());
            return plant != null ? plant : serverIcon;
        } catch (Throwable t) {
            return serverIcon;
        }
    }

    /** true for pottery and clay planters (model.planter.*): they are not moved by the grass bumps */
    public static boolean level(Object modelName) {
        try {
            return modelName != null && modelName.toString().startsWith("model.planter.");
        } catch (Throwable t) {
            return false;
        }
    }

    static final File GRAPHICS = new File("packs" + File.separator + "graphics.jar");
    static final File CACHE = new File("mods" + File.separator + "skloplantersmod" + File.separator + "cache" + File.separator + "SkloPlantersBuilt.jar");
    static File built;

    /**
     * 0.6: the pack with the planter models. This mod ships no models or textures: they are put together on this PC
     * from the game's own graphics.jar (see PlanterBuilder) and kept in mods/skloplantersmod/cache. null if that failed.
     */
    public static File packFile() {
        try {
            String recipes = readFromJar("planters.txt");
            built = PlanterBuilder.build(GRAPHICS, CACHE, recipes, VERSION);
            return built;
        } catch (Throwable t) {
            LOG.log(Level.WARNING, "[SkloPlantersMod] could not read planters.txt from " + JAR.getPath() + ": no planter models", t);
            return null;
        }
    }

    static String readFromJar(String name) throws java.io.IOException {
        try (java.util.jar.JarFile jf = new java.util.jar.JarFile(JAR)) {
            java.util.jar.JarEntry e = jf.getJarEntry(name);
            if (e == null) throw new java.io.FileNotFoundException(name + " is missing from " + JAR.getPath());
            try (InputStream in = jf.getInputStream(e)) {
                java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                for (int n; (n = in.read(buf)) > 0; ) o.write(buf, 0, n);
                return new String(o.toByteArray(), StandardCharsets.UTF_8);
            }
        }
    }

    public static void loaded(int packs) {
        System.out.println("Loaded Sklo Planters mod pack " + VERSION);
        LOG.info("[SkloPlantersMod] planter models loaded (" + packs + " packs in all)");
        File[] up = new File("userpacks").listFiles((d, n) -> n.toLowerCase().startsWith("skloplanters") && n.toLowerCase().endsWith(".jar"));
        if (up != null && up.length > 0)
            LOG.info("[SkloPlantersMod] the userpack form (userpacks\\" + up[0].getName() + ") is also there: this mod's models are used; you only need one of the two");
    }

    public static void failed(Throwable e) {
        LOG.log(Level.WARNING, "[SkloPlantersMod] could not read " + (built != null ? built.getPath() : CACHE.getPath()), e);
    }

    @Override
    public String getVersion() {
        return VERSION;
    }
}
