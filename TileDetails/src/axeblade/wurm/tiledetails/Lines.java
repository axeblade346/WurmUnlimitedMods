package axeblade.wurm.tiledetails;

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
 * Thin coloured outlines round the steep tiles, drawn exactly the way the game draws its own mouse-over tile outline:
 * the game's TilePicker for each tile, in WorldRender.renderPickedItem's pick queue, in the game's three passes
 * (invisible fill that marks the tile, the outline round it, then the depth put back). bdew's Scanner draws its marks
 * with the same three passes, which is why they show with SkloGraphics. 2.0.2 drew only the middle pass, so nothing showed.
 */
public final class Lines {

	private static volatile List<int[]> tiles = new ArrayList<>();
	private static volatile boolean cave, dirty;
	private static volatile float[] colour = { 1f, 0.24f, 0.24f };
	private static final List<PickableUnit> pickers = new ArrayList<>();
	private static Constructor<?> make;
	private static Field buffer;
	private static boolean failed;
	/** line width = this x 3.5 pixels (the game's mouse-over outline uses 0.875 and more) */
	private static final float WIDTH = 0.5f;

	private Lines() { }

	/** what to outline (from the game tick); an empty list draws nothing */
	static void set(List<int[]> newTiles, boolean inCave, float[] rgb) {
		tiles = newTiles;
		cave = inCave;
		colour = rgb.clone();
		dirty = true;
	}

	/** every frame, from the game's WorldRender.renderPickedItem (after it) */
	public static void render(Object queuePick, Object fill, Object outline, Object fillDepth, Object worldObject) {
		if (failed || queuePick == null || fill == null || outline == null || fillDepth == null || worldObject == null) return;
		try {
			if (dirty) build((World) worldObject);
			if (pickers.isEmpty()) return;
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
			Color c = new Color(colour[0], colour[1], colour[2], 1f);
			for (PickableUnit p : pickers) {
				p.renderPicked(q, s1, c);
				p.renderPicked(q, s2, c);
				p.renderPicked(q, s3, c);
			}
		} catch (Throwable t) {
			failed = true;
			TileDetailsMod.linesFailed(t);
		}
	}

	private static void build(World world) throws Exception {
		dirty = false;
		for (PickableUnit p : pickers) {
			try { ((VertexBuffer) buffer.get(p)).delete(); } catch (Throwable e) { /* gone */ }
		}
		pickers.clear();
		if (cave) return;   // the game's tile outline is for the surface; in caves only the numbers show
		if (make == null) {
			Class<?> c = Class.forName("com.wurmonline.client.renderer.TilePicker");
			make = c.getDeclaredConstructor(World.class, int.class, int.class, int.class);
			make.setAccessible(true);
			buffer = c.getDeclaredField("pickedBuffer");
			buffer.setAccessible(true);
		}
		for (int[] t : tiles) pickers.add((PickableUnit) make.newInstance(world, t[0], t[1], 0));   // 0 = the whole tile
	}
}
