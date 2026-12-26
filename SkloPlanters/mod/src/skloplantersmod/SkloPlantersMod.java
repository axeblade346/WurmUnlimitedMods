package skloplantersmod;

import java.io.File;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.gotti.wurmunlimited.modloader.classhooks.HookManager;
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
 * Start-up rule: init() only names game classes as strings for javassist, it never loads them.
 */
public class SkloPlantersMod implements WurmClientMod, Initable, Versioned {
    static final Logger LOG = Logger.getLogger("SkloPlantersMod");
    static final String VERSION = "0.3";
    static final File JAR = new File("mods" + File.separator + "skloplantersmod" + File.separator + "skloplantersmod.jar");

    @Override
    public void init() {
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
