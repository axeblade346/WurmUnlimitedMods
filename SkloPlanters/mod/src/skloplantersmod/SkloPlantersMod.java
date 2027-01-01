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
 * This mod's own jar (mods/skloplantersmod/skloplantersmod.jar) also holds the pack: mappings.txt and
 * models/*.wom, the same files as the userpack form (userpacks/SkloPlanters.jar). When the game sets up its
 * resource packs, the jar is added as a pack in front of all the others, so it works on the normal client
 * and on the beta client, and needs no other mod (not User Packs either).
 *
 * Both forms at once: no crash. This mod's pack is put in front, so its models are the ones used; the log says so.
 * Planter icons (0.4): a planted pottery planter in an inventory, rack or container is named
 * "pottery planter [woad]" by the server, but always gets the empty planter icon. With planterIcons=true the
 * icon of what grows in it is shown instead (inventory, containers, racks, toolbelt, crafting window).
 * Start-up rule: init() only names game classes as strings for javassist, it never loads them.
 */
public class SkloPlantersMod implements WurmClientMod, Configurable, Initable, Versioned {
    static final Logger LOG = Logger.getLogger("SkloPlantersMod");
    static final String VERSION = "0.4";
    static final File JAR = new File("mods" + File.separator + "skloplantersmod" + File.separator + "skloplantersmod.jar");

    static boolean planterIcons = true;
    static final Map<String, Short> ICONS = new HashMap<>();

    @Override
    public void configure(Properties p) {
        planterIcons = Boolean.parseBoolean(p.getProperty("planterIcons", "true").trim());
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
            LOG.info("[SkloPlantersMod] " + VERSION + ": planter models will be added from " + JAR.getPath());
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

    /** this mod's jar, which is also the pack; null if it is missing */
    public static File packFile() {
        if (JAR.isFile()) return JAR;
        LOG.warning("[SkloPlantersMod] " + JAR.getPath() + " not found: no planter models");
        return null;
    }

    public static void loaded(int packs) {
        System.out.println("Loaded Sklo Planters mod pack " + VERSION);
        LOG.info("[SkloPlantersMod] planter models loaded (" + packs + " packs in all)");
        File[] up = new File("userpacks").listFiles((d, n) -> n.toLowerCase().startsWith("skloplanters") && n.toLowerCase().endsWith(".jar"));
        if (up != null && up.length > 0)
            LOG.info("[SkloPlantersMod] the userpack form (userpacks\\" + up[0].getName() + ") is also there: this mod's models are used; you only need one of the two");
    }

    public static void failed(Throwable e) {
        LOG.log(Level.WARNING, "[SkloPlantersMod] could not read " + JAR.getPath(), e);
    }

    @Override
    public String getVersion() {
        return VERSION;
    }
}
