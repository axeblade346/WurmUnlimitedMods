package textureswap;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.imageio.ImageIO;

import com.wurmonline.client.WurmClientBase;
import com.wurmonline.client.renderer.cell.CreatureCellRenderable;
import com.wurmonline.client.renderer.cell.MobileModelRenderable;
import com.wurmonline.client.renderer.gui.TextureSwapWindow;
import com.wurmonline.client.renderer.model.ModelResourceWrapper;
import com.wurmonline.client.renderer.model.collada.AbstractColladaModelData;
import com.wurmonline.client.renderer.model.collada.importer.ColladaGeometry;
import com.wurmonline.client.renderer.model.collada.importer.TriangleMesh;
import com.wurmonline.client.renderer.model.collada.material.ColladaMaterial;
import com.wurmonline.client.resources.ResourceUrl;
import com.wurmonline.client.util.SecureStrings;
import com.wurmonline.shared.constants.PlayerAction;

/** Right-click a creature > Change texture: what the window does. */
public final class Retexture {
    private Retexture() { }

    static final short CHANGE = 32611;

    /** set by the hook on addTheCreature */
    public static volatile Object listener;

    /** a material of a model that has a picture */
    public static final class Part {
        public final String material, texture;
        int triangles;
        boolean extra;   // saddle, bags, barding ... (most are hidden until worn)
        Part(String material, String texture) { this.material = material; this.texture = texture; }
    }

    // ------------------------------------------------------------------ creatures
    @SuppressWarnings("unchecked")
    private static Map<Long, CreatureCellRenderable> creatures() {
        Object l = listener;
        if (l == null) return Collections.emptyMap();
        try {
            return (Map<Long, CreatureCellRenderable>) l.getClass().getMethod("getCreatures").invoke(l);
        } catch (Exception e) { return Collections.emptyMap(); }
    }

    private static CreatureCellRenderable find(long id) { return creatures().get(id); }

    /** creatures in view whose model now points to something else get it, the way the game changes a creature's model */
    static int refresh() {
        int n = 0;
        try {
            List<CreatureCellRenderable> all = new ArrayList<>(creatures().values());
            for (CreatureCellRenderable c : all) {
                try { if (refresh(c)) n++; }
                catch (Throwable e) { Swaps.once("changing a creature in view FAILED : " + e); }
            }
        } catch (Throwable e) { Swaps.log("changing the creatures in view FAILED : " + e); }
        return n;
    }

    private static boolean refresh(CreatureCellRenderable c) throws Exception {
        ModelResourceWrapper w = c.getModelWrapper();
        SecureStrings name = c.getModelName();
        if (w == null || name == null) return false;
        ResourceUrl now = WurmClientBase.getResourceManager().getResource(name.toString());
        if (now == null || now.equals(w.getResourceUrl())) return false;
        Field f = MobileModelRenderable.class.getDeclaredField("modelName");
        f.setAccessible(true);
        f.set(c, new SecureStrings(""));   // changeModel does nothing when the name is the same
        try { c.changeModel(name); } finally { f.set(c, name); }
        return true;
    }

    // ------------------------------------------------------------------ menu
    /** HeadsUpDisplay.popupReceived, before */
    public static void addMenu(List<PlayerAction> list, long[] targets) {
        try {
            if (list == null || targets == null || targets.length != 1) return;
            CreatureCellRenderable c = find(targets[0]);
            if (c == null || parts(c).isEmpty()) return;
            // not PlayerAction(String, short, int): that String is a key bind, the name stays null and the menu crashes the game
            list.add(new PlayerAction(CHANGE, PlayerAction.ANYTHING, "Change texture", false));
        } catch (Throwable e) { Swaps.once("menu FAILED : " + e); }
    }

    /** HeadsUpDisplay.sendPopupAction, before: true = ours, not for the server */
    public static boolean menuClicked(PlayerAction a, long[] targets) {
        if (a == null || a.getId() != CHANGE) return false;
        try { if (targets != null && targets.length > 0) TextureSwapWindow.open(targets[0]); }
        catch (Throwable e) { Swaps.log("window FAILED : " + e); }
        return true;
    }

    // ------------------------------------------------------------------ for the window
    public static String modelName(long id) {
        CreatureCellRenderable c = find(id);
        return c == null || c.getModelName() == null ? null : c.getModelName().toString();
    }

    public static String calledName(long id) {
        CreatureCellRenderable c = find(id);
        return c == null || c.getCreatureData() == null ? "" : String.valueOf(c.getCreatureData().getName());
    }

    /** the materials with a picture, the one covering most of the creature first, saddles and such last */
    public static List<Part> parts(long id) {
        CreatureCellRenderable c = find(id);
        return c == null ? Collections.<Part>emptyList() : parts(c);
    }

    private static List<Part> parts(CreatureCellRenderable c) {
        ModelResourceWrapper w = c.getModelWrapper();
        return w == null || !w.isLoaded() || !(w.getModelData() instanceof AbstractColladaModelData)
                ? Collections.<Part>emptyList() : parts(((AbstractColladaModelData) w.getModelData()).getModel().getGeometryArray());
    }

    private static final String[] EXTRAS = {"saddle", "bridle", "bag", "sack", "xmas", "barding", "shoe", "lava", "helmet"};

    static List<Part> parts(ColladaGeometry[] geometries) {
        Map<String, Part> m = new LinkedHashMap<>();
        for (ColladaGeometry g : geometries) {
            for (TriangleMesh t : g.getTriangleMeshArray()) {
                ColladaMaterial mat = t.getColladaMaterial();
                if (mat == null || mat.getName() == null || mat.getName().isEmpty()) continue;
                if (mat.getTextureName() == null || mat.getTextureName().isEmpty()) continue;
                Part p = m.computeIfAbsent(mat.getName(), (k) -> new Part(k, mat.getTextureName()));
                p.triangles += t.getIndexCount();
                String words = (t.getName() + " " + mat.getName()).toLowerCase(Locale.ROOT);
                for (String e : EXTRAS) if (words.contains(e)) p.extra = true;
            }
        }
        List<Part> out = new ArrayList<>(m.values());
        out.sort((a, b) -> a.extra != b.extra ? (a.extra ? 1 : -1) : b.triangles - a.triangles);
        return out;
    }

    /** a texture as the window shows it: the path without the signs the game needs around it */
    public static String shown(String texture) {
        if (!Swaps.isAbsolute(texture)) return texture;
        String s = Swaps.decodePath(texture);
        return s.startsWith("/") ? s.substring(1) : s.replace('/', '\\');
    }

    /** null = done, else what is wrong */
    public static String apply(String model, String material, String typed) {
        try {
            if (!Swaps.enabled) return "Texture Swap is switched off (console : textureswap on)";
            String t = typed == null ? "" : typed.trim();
            if (t.length() > 1 && t.startsWith("\"") && t.endsWith("\"")) t = t.substring(1, t.length() - 1).trim();
            if (t.isEmpty()) return "file : empty (type or paste where the picture is)";
            if (t.indexOf('?') >= 0) return "file : a file name can't hold a ?";
            Swaps.clearCaches();   // the file may have been changed, or be new
            ResourceUrl pic = Swaps.resolve(t);
            if (pic == null) return "file : not found : " + t;
            String bad = checkPicture(pic);
            if (bad != null) return "file : " + bad;
            File f = Swaps.looseFile(pic);
            String path = f != null ? Swaps.norm(f.getAbsolutePath()) : "/" + Swaps.norm(pic.getFilePath());
            String value = lineFor(model, material, Swaps.encodePath(path));
            if (value == null) return "this creature's model was not found";
            Swaps.saveLine(model, value);
            int n = refresh();
            Swaps.log("window : " + model + " = " + value + " (" + n + " creatures in view)");
            return null;
        } catch (Throwable e) {
            Swaps.log("window : " + typed + " FAILED : " + e);
            return "could not change it : " + e.getMessage();
        }
    }

    /** the model's present file and overrides, with the new picture for this material */
    static String lineFor(String model, String material, String picture) {
        String file;
        Map<String, String> over = new java.util.TreeMap<>();
        String line = Swaps.names.get(model);
        if (line != null) {
            int q = line.indexOf('?');
            file = q < 0 ? line : line.substring(0, q).trim();
            if (q >= 0) over.putAll(Swaps.parseQuery(line.substring(q + 1).trim()));
        } else {
            ResourceUrl u = WurmClientBase.getResourceManager().getResource(model);
            if (u == null) return null;
            File f = Swaps.looseFile(u);
            file = f != null ? f.getPath() : u.getFilePath();
            over.putAll(Swaps.castMap(u.getOverrides()));
        }
        over.remove(Swaps.STAMP);
        over.put(material + ".texture", picture);
        return file + "?" + Swaps.query(over);
    }

    /** the game's own look again: the line becomes a comment */
    public static String original(String model) {
        try {
            if (!Swaps.names.containsKey(model)) return "nothing to undo : no line for " + model;
            Swaps.saveLine(model, null);
            refresh();
            return null;
        } catch (Throwable e) {
            Swaps.log("window : original look FAILED : " + e);
            return "could not change it : " + e.getMessage();
        }
    }

    /** null = the game can load it; a picture it can't read would crash the client */
    static String checkPicture(ResourceUrl pic) {
        String name = Swaps.bare(pic.getFilePath()), l = name.toLowerCase(Locale.ROOT);
        for (String e : new String[]{".wom", ".dae", ".obj"})
            if (l.endsWith(e) || l.endsWith(e + ".wom")) return name + " is a model, not a picture (models go in textureswap-mappings.txt)";
        try {
            byte[] b;
            try (InputStream in = pic.openStream()) {
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                byte[] buf = new byte[65536];
                for (int n; (n = in.read(buf)) > 0; ) o.write(buf, 0, n);
                b = o.toByteArray();
            }
            boolean dds = b.length > 4 && b[0] == 'D' && b[1] == 'D' && b[2] == 'S' && b[3] == ' ';
            if (dds != pic.isDDS()) return name + (dds ? " is a .dds picture with another ending (rename it to .dds)" : " is not a real .dds picture");
            if (!dds) return ImageIO.read(new ByteArrayInputStream(b)) == null ? name + " is not a picture the game can read (use .dds, .png or .jpg)" : null;
            if (b.length < 128) return name + " is cut off";
            String four = new String(b, 84, 4, "ISO-8859-1");
            if (!four.equals("DXT1") && !four.equals("DXT3") && !four.equals("DXT5"))
                return name + " : only .dds saved as DXT1, DXT3 or DXT5 works (or use .png)";
            return ddsSize(b) > b.length - 128 ? name + " is cut off" : null;
        } catch (Throwable e) {
            return name + " can't be read : " + e.getMessage();
        }
    }

    /** how many bytes the game will want after the header, by its own sum */
    private static int ddsSize(byte[] b) throws Exception {
        String p = "com.wurmonline.client.resources.textures.DdsUtils$";
        Class<?> in = Class.forName(p + "LittleEndianDataInput"), hd = Class.forName(p + "DdsHeader");
        Constructor<?> c = in.getDeclaredConstructor(InputStream.class);
        c.setAccessible(true);
        Object data = c.newInstance(new ByteArrayInputStream(b, 4, b.length - 4));
        Method read = hd.getDeclaredMethod("read", in), size = hd.getDeclaredMethod("getTotStreamSize", hd);
        read.setAccessible(true);
        size.setAccessible(true);
        return ((Number) size.invoke(null, read.invoke(null, data))).intValue();
    }
}
