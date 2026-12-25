package animalcolour;

import com.wurmonline.client.renderer.Color;
import com.wurmonline.client.renderer.CreatureConditionsXml;
import com.wurmonline.client.renderer.CreatureData;
import com.wurmonline.client.renderer.PickData;
import com.wurmonline.client.renderer.cell.CreatureCellRenderable;
import com.wurmonline.client.renderer.cell.MobileModelRenderable;
import com.wurmonline.client.renderer.cell.PlayerCellRenderable;
import com.wurmonline.client.renderer.model.collada.importer.TriangleMesh;
import com.wurmonline.client.resources.textures.BuiltinTexture;
import com.wurmonline.client.resources.textures.Texture;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Paints creatures (only on this screen) with the game's own creature paint, the same way the server paints a dyed
 * or GM-coloured creature. A colour the server (or another mod) paints always wins; the mod paints again when that
 * colour is taken off. While a painted creature is drawn, its saddle, bridle, bags, barding, shoes ... are drawn
 * without the paint, and a troll's club gets a colour of its own.
 */
public final class Tint {
    private Tint() { }

    /** the game's server connection listener (ServerConnectionListenerClass) */
    public static volatile Object listener;

    private static final Set<Long> OURS = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static final Set<Long> FOREIGN = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static final Set<Long> PREVIEW = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static final Map<Long, float[]> SESSION = new ConcurrentHashMap<>();
    /** what the animal was called when it got its session colour: a new name with a colour in it wins again */
    private static final Map<Long, String> SESSION_NAME = new ConcurrentHashMap<>();
    private static final Map<Long, Color> SECOND = new ConcurrentHashMap<>();
    private static final Map<TriangleMesh, Integer> MESH_KIND = Collections.synchronizedMap(new WeakHashMap<>());
    private static boolean painting;

    /** the creature being drawn right now, if the mod painted it */
    public static MobileModelRenderable current;
    private static long currentId;

    // ---------------------------------------------------------------- game hooks
    public static void added(Object l, long id) {
        listener = l;
        CreatureCellRenderable r = find(id);
        if (r != null) { newName(id, r); apply(r); preview(r); }
    }

    public static void renamed(long id) {
        CreatureCellRenderable r = find(id);
        if (r != null) { newName(id, r); apply(r); }
    }

    private static String nameOf(CreatureCellRenderable r) {
        CreatureData d = r == null ? null : r.getCreatureData();
        String pet = d == null ? null : AC.petName(d.getName());
        return pet == null ? "" : pet;
    }

    private static void newName(long id, CreatureCellRenderable r) { if (SESSION.containsKey(id)) newName(id, nameOf(r)); }

    static void newName(long id, String pet) {
        String[] p = AC.parsePet(pet);
        if (p != null && p[1] != null && !pet.equals(SESSION_NAME.get(id))) { SESSION.remove(id); SESSION_NAME.remove(id); }
    }

    public static void deleted(long id) {
        OURS.remove(id);
        FOREIGN.remove(id);
        PREVIEW.remove(id);
        SECOND.remove(id);
    }

    /** MobileModelRenderable.setPaint, before: remember a colour painted by the server or another mod */
    public static void paintCalled(Object who, float a, int mode) {
        if (painting || mode == 1 || !(who instanceof CreatureCellRenderable)) return;
        long id = ((CreatureCellRenderable) who).getId();
        if (a == 0f) FOREIGN.remove(id);
        else { FOREIGN.add(id); OURS.remove(id); SECOND.remove(id); }
    }

    /** MobileModelRenderable.setPaint, after: that colour was taken off, so the mod's colour goes back on */
    public static void afterPaint(Object who, float a, int mode) {
        if (painting || mode == 1 || a != 0f || !(who instanceof CreatureCellRenderable)) return;
        apply((CreatureCellRenderable) who);
    }

    // ---------------------------------------------------------------- drawing
    // a creature can draw other things while it is drawn (things attached to it), so keep what was drawn before
    private static final java.util.ArrayDeque<Object[]> STACK = new java.util.ArrayDeque<>();

    public static void begin(MobileModelRenderable r, long id) {
        STACK.push(new Object[]{current, currentId});
        if (OURS.contains(id)) { current = r; currentId = id; }
        else current = null;
    }

    public static void end() {
        Object[] p = STACK.poll();
        if (p == null) { current = null; return; }
        current = (MobileModelRenderable) p[0];
        currentId = (Long) p[1];
    }

    /** ColladaModelRender.renderTriangleList: the colour for one part of the creature being drawn */
    public static Color meshColour(Color c, TriangleMesh mesh) {
        if (current == null || mesh == null) return c;
        Integer k = MESH_KIND.get(mesh);
        if (k == null) { k = kind(mesh.getName()); MESH_KIND.put(mesh, k); }
        if (k == 1) return Color.ONE;
        if (k == 2) { Color s = SECOND.get(currentId); return s == null ? c : s; }
        return c;
    }

    /**
     * Some models (trolls, bears, wolves, spiders, unicorns ...) have a colour mask that keeps paint off them. The game
     * swaps it for a "paint everything" mask when a creature is painted, but another mod can stop that, so the mod
     * puts that mask in while the part is drawn and puts the model's own one back straight after.
     */
    private static TriangleMesh maskedMesh;
    private static Texture ownMask;

    public static void maskOn(TriangleMesh mesh) {
        if (current == null || mesh == null || !mesh.isMasked()) return;
        Texture own = mesh.getMaskTexture(), full = BuiltinTexture.getFullColorMask();
        if (own == null || full == null || own == full) return;
        ownMask = own;
        maskedMesh = mesh;
        mesh.setMaskTexture(full);
    }

    public static void maskOff() {
        if (maskedMesh == null) return;
        maskedMesh.setMaskTexture(ownMask);
        maskedMesh = null;
        ownMask = null;
    }

    private static int kind(String name) {
        String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
        for (String s : AC.secondMeshes) if (!s.isEmpty() && n.contains(s)) return 2;
        if (AC.sections) for (String s : AC.skipMeshes) if (!s.isEmpty() && n.contains(s)) return 1;
        return 0;
    }

    // ---------------------------------------------------------------- which colour
    static CreatureCellRenderable find(long id) {
        Object l = listener;
        if (l == null) return null;
        try {
            Object m = l.getClass().getMethod("getCreatures").invoke(l);
            return (CreatureCellRenderable) ((Map<?, ?>) m).get(id);
        } catch (Exception e) { return null; }
    }

    @SuppressWarnings("unchecked")
    static List<CreatureCellRenderable> all() {
        Object l = listener;
        if (l == null) return Collections.emptyList();
        try {
            Map<Long, CreatureCellRenderable> m = (Map<Long, CreatureCellRenderable>) l.getClass().getMethod("getCreatures").invoke(l);
            return new ArrayList<>(m.values());
        } catch (Exception e) { return Collections.emptyList(); }
    }

    /** a creature the mod may colour: not a player, not an item, a creature model not on the skip list */
    public static boolean inScope(CreatureCellRenderable r) {
        if (r == null || r instanceof PlayerCellRenderable || r.isItem()) return false;
        CreatureData d = r.getCreatureData();
        if (d == null || d.getModelName() == null) return false;
        String model = d.getModelName().toString().toLowerCase(Locale.ROOT);
        if (!model.startsWith("model.creature.")) return false;
        for (String s : AC.skipModels) if (!s.isEmpty() && model.contains(s)) return false;
        return true;
    }

    /** the colour the mod wants for this creature now, or null for none */
    static float[] wanted(CreatureCellRenderable r) {
        if (!AC.enabled || !inScope(r)) return null;
        CreatureData d = r.getCreatureData();
        if (AC.keepConditionColours && d.getModifier() != 0 && CreatureConditionsXml.findConditionColor(d.getModifier()) != null) return null;
        long id = r.getId();
        if (AC.testMode) return AC.testColour;
        float[] s = SESSION.get(id);
        if (s != null) return s;
        if (AC.nameColours) {
            String[] p = AC.parsePet(AC.petName(d.getName()));
            if (p != null && p[1] != null) return AC.parseColour(p[1]);
        }
        return AC.idColours ? AC.idColour(id) : null;
    }

    /** the colour now drawn for this creature (for the Modify window), or null */
    public static float[] shown(long id) {
        CreatureCellRenderable r = find(id);
        return r == null ? null : wanted(r);
    }

    public static void apply(CreatureCellRenderable r) {
        long id = r.getId();
        float[] c = FOREIGN.contains(id) ? null : wanted(r);
        if (c == null) {
            if (OURS.remove(id)) paint(r, -1f, -1f, -1f, 0f);
            SECOND.remove(id);
            return;
        }
        paint(r, Math.max(c[0], 0.004f), c[1], c[2], 1f);
        OURS.add(id);
        float[] s = second(c);
        if (s == null) SECOND.put(id, Color.ONE);
        else SECOND.put(id, renderColour(s));
    }

    private static float[] second(float[] c) {
        String v = AC.secondColour == null ? "auto" : AC.secondColour.trim();
        if (v.equalsIgnoreCase("none")) return null;
        if (v.equalsIgnoreCase("auto") || v.isEmpty()) return AC.opposite(c);
        float[] f = AC.parseColour(v);
        return f == null ? AC.opposite(c) : f;
    }

    /** the same sum the game uses to turn a paint colour into the colour it draws with */
    private static Color renderColour(float[] c) {
        float r = c[0], g = c[1], b = c[2];
        if (r == g && r == b) {
            float aa = 0.8f;
            return new Color(r * aa + (1f - aa) * 0.5f, g * aa + (1f - aa) * 0.5f, b * aa + (1f - aa) * 0.5f, 1f);
        }
        return new Color(r + 0.11f, g + 0.11f, b + 0.11f, 1f);
    }

    private static void paint(CreatureCellRenderable r, float red, float g, float b, float a) {
        painting = true;
        try { r.setPaint(red, g, b, a, 0); }
        catch (RuntimeException e) { AC.log("could not paint " + r.getId() + " : " + e); }
        finally { painting = false; }
    }

    /** this session only (until you log out): used when the server would not take the new name */
    public static void sessionColour(long id, float[] c) {
        CreatureCellRenderable r = find(id);
        if (c == null) { SESSION.remove(id); SESSION_NAME.remove(id); }
        else { SESSION.put(id, c); SESSION_NAME.put(id, nameOf(r)); }
        if (r != null) apply(r);
    }

    /** settings changed: everything again */
    public static void refreshAll() {
        MESH_KIND.clear();
        for (CreatureCellRenderable r : all()) {
            try { apply(r); preview(r); } catch (RuntimeException e) { /* next */ }
        }
    }

    // ---------------------------------------------------------------- unicorn barding preview
    static byte bardingMaterial() {
        switch (AC.unicornBarding) {
            case "cloth": return 17;
            case "leather": return 16;
            case "chain": return 11;
            default: return -1;
        }
    }

    static void preview(CreatureCellRenderable r) {
        CreatureData d = r.getCreatureData();
        if (d == null || d.getModelName() == null) return;
        String model = d.getModelName().toString().toLowerCase(Locale.ROOT);
        if (!model.contains(".unicorn") || model.contains("foal")) return;
        long id = r.getId();
        byte mat = bardingMaterial();
        try {
            Object l = listener;
            if (l == null) return;
            if (mat >= 0) {
                Method m = l.getClass().getDeclaredMethod("addBarding", long.class, byte.class);
                m.setAccessible(true);
                m.invoke(l, id, mat);
                PREVIEW.add(id);
            } else if (PREVIEW.remove(id)) {
                Method m = l.getClass().getDeclaredMethod("removeBarding", long.class);
                m.setAccessible(true);
                m.invoke(l, id);
            }
        } catch (Exception e) { AC.log("unicorn barding preview " + id + " : " + e); }
    }

    // ---------------------------------------------------------------- mouse-over
    /** CreatureCellRenderable.getHoverDescription, after: the traits from the trait number in the name */
    public static void hover(CreatureCellRenderable r, PickData pd) {
        if (!AC.traitsOnHover || r == null || pd == null) return;
        try {
            CreatureData d = r.getCreatureData();
            if (d == null) return;
            String[] p = AC.parsePet(AC.petName(d.getName()));
            if (p == null || p[2] == null) return;
            long bits = Long.parseLong(p[2]);
            if (bits == 0) { pd.addText("Traits : none known"); return; }
            int n = 0;
            for (int i = 0; i < AC.TRAIT_SHORT.length; i++) {
                if ((bits & 1L << i) == 0) continue;
                String mark = AC.TRAIT_KIND[i] > 0 ? "+ " : AC.TRAIT_KIND[i] < 0 ? "- " : "  ";
                pd.addText((n++ == 0 ? "Traits : " : "") + mark + AC.TRAIT_SHORT[i]);
            }
            if ((bits >>> AC.TRAIT_SHORT.length) != 0) pd.addText("Traits : unknown number " + p[2]);
        } catch (RuntimeException e) { /* not a trait number */ }
    }
}
