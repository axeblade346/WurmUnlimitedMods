package areamarker;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import com.wurmonline.client.game.World;
import com.wurmonline.client.renderer.Color;
import com.wurmonline.client.renderer.PickableUnit;
import com.wurmonline.client.renderer.backend.Primitive;
import com.wurmonline.client.renderer.backend.Queue;
import com.wurmonline.client.renderer.backend.RenderState;
import com.wurmonline.client.renderer.backend.VertexBuffer;

/**
 * Thin coloured outlines round each area, drawn the way the game draws its own mouse-over tile outline: the game's
 * TilePicker per tile, in WorldRender.renderPickedItem's pick queue, in the game's three passes (invisible fill,
 * outline, depth back). bdew's Scanner draws its marks with the same passes, so they show with SkloGraphics.
 * Per area part: the edge tiles get the outline; they and the tiles just inside get the fill, so only the outer line shows.
 */
public final class Lines {

    /** one colour part: edge tiles (outlined) and inner tiles (filled only) as {x, y} */
    static final class Group {
        final List<int[]> edge, inner; final float[] rgb;
        Group(List<int[]> edge, List<int[]> inner, float[] rgb) { this.edge = edge; this.inner = inner; this.rgb = rgb; }
    }

    private static final class Built { final List<PickableUnit> edge = new ArrayList<>(), inner = new ArrayList<>(); float[] rgb; }

    private static volatile List<Group> groups = new ArrayList<>();
    private static volatile boolean dirty;
    private static final List<Built> built = new ArrayList<>();
    private static Constructor<?> make;
    private static Field buffer;
    private static boolean failed;
    /** line width = this x 3.5 pixels */
    private static final float WIDTH = 0.5f;

    private Lines() { }

    static void set(List<Group> g) { groups = g; dirty = true; }

    /** every frame, from the game's WorldRender.renderPickedItem (after it) */
    public static void render(Object queuePick, Object fill, Object outline, Object fillDepth, Object worldObject) {
        if (failed || queuePick == null || fill == null || outline == null || fillDepth == null || worldObject == null) return;
        try {
            if (dirty) build((World) worldObject);
            if (built.isEmpty()) return;
            Queue q = (Queue) queuePick;
            RenderState s1 = new RenderState();
            s1.alphaval = WIDTH;
            s1.twosided = false;
            s1.depthtest = Primitive.TestFunc.ALWAYS;
            s1.depthwrite = true;
            s1.customstate = (Primitive.CustomPrimitive) fill;
            s1.nolight = true;
            RenderState s2 = new RenderState();
            s2.alphaval = WIDTH;
            s2.twosided = false;
            s2.depthtest = Primitive.TestFunc.LESS;
            s2.depthwrite = false;
            s2.blendmode = Primitive.BlendMode.ALPHABLEND;
            s2.customstate = (Primitive.CustomPrimitive) outline;
            s2.nolight = true;
            RenderState s3 = new RenderState();
            s3.customstate = (Primitive.CustomPrimitive) fillDepth;
            s3.depthtest = Primitive.TestFunc.ALWAYS;
            s3.nolight = true;
            for (Built b : built) {
                Color c = new Color(b.rgb[0], b.rgb[1], b.rgb[2], Math.max(0.3f, Settings.opacity));
                for (PickableUnit p : b.edge) p.renderPicked(q, s1, c);
                for (PickableUnit p : b.inner) p.renderPicked(q, s1, c);
                for (PickableUnit p : b.edge) p.renderPicked(q, s2, c);
                for (PickableUnit p : b.edge) p.renderPicked(q, s3, c);
                for (PickableUnit p : b.inner) p.renderPicked(q, s3, c);
            }
        } catch (Throwable t) {
            failed = true;
            Areas.log("drawing the area lines FAILED, lines switched off : " + t);
        }
    }

    private static void build(World world) throws Exception {
        dirty = false;
        for (Built b : built) { drop(b.edge); drop(b.inner); }
        built.clear();
        if (make == null) {
            Class<?> c = Class.forName("com.wurmonline.client.renderer.TilePicker");
            make = c.getDeclaredConstructor(World.class, int.class, int.class, int.class);
            make.setAccessible(true);
            buffer = c.getDeclaredField("pickedBuffer");
            buffer.setAccessible(true);
        }
        for (Group g : groups) {
            Built b = new Built();
            b.rgb = g.rgb;
            for (int[] t : g.edge) b.edge.add((PickableUnit) make.newInstance(world, t[0], t[1], 0));
            for (int[] t : g.inner) b.inner.add((PickableUnit) make.newInstance(world, t[0], t[1], 0));
            if (!b.edge.isEmpty()) built.add(b);
        }
    }

    private static void drop(List<PickableUnit> l) {
        for (PickableUnit p : l) {
            try { ((VertexBuffer) buffer.get(p)).delete(); } catch (Throwable e) { /* gone */ }
        }
    }
}
