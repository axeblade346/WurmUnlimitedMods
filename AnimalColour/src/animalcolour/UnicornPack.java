package animalcolour;

import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

/**
 * Adds mods/animalcolour/unicorn-barding.jar to the game's resource packs (after the user packs are loaded).
 * It holds a unicorn model that also has the horse's barding parts (same skeleton), so a unicorn that wears
 * barding - sent by a server mod, or the mod's own preview - shows it. Without barding it looks like the normal unicorn.
 */
public final class UnicornPack {
    private UnicornPack() { }

    public static final File FILE = new File(AC.DIR, "unicorn-barding.jar");

    /** Resources.loadUserPacks, after */
    @SuppressWarnings("unchecked")
    public static void add(Object resources) {
        if (!AC.unicornModel) return;
        if (!FILE.isFile()) { AC.log("unicorn model : " + FILE + " not found"); return; }
        try {
            Class<?> jar = Class.forName("com.wurmonline.client.resources.JarPack");
            Constructor<?> k = jar.getDeclaredConstructor(File.class);
            k.setAccessible(true);
            Object pack = k.newInstance(FILE);
            Method init = null;
            for (Class<?> c = jar; c != null && init == null; c = c.getSuperclass()) {
                try { init = c.getDeclaredMethod("init", resources.getClass()); } catch (NoSuchMethodException e) { /* up */ }
            }
            if (init == null) throw new NoSuchMethodException("Pack.init");
            init.setAccessible(true);
            init.invoke(pack, resources);
            Field f = resources.getClass().getDeclaredField("packs");
            f.setAccessible(true);
            ((List<Object>) f.get(resources)).add(0, pack);
            Field r = resources.getClass().getDeclaredField("resolvedResources");
            r.setAccessible(true);
            ((Map<?, ?>) r.get(resources)).clear();
            AC.log("unicorn model : loaded " + FILE.getName());
        } catch (Throwable e) {
            AC.log("unicorn model : could not load " + FILE + " : " + e);
        }
    }
}
