package axeblade.wurm.tiledetails;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import com.wurmonline.client.game.CaveDataBuffer;
import com.wurmonline.client.game.World;
import com.wurmonline.client.renderer.Frustum;
import com.wurmonline.client.renderer.backend.Queue;
import com.wurmonline.client.renderer.gui.text.TextFont;

/**
 * Numbers drawn on the tile under the mouse: each corner's height near that corner and each border's slope in the
 * middle of that border. Drawn on the screen where the game draws its hover text, at the places the camera's own
 * matrices put those points of the tile. Light text with a dark outline, so it reads on snow, sand and rock.
 */
final class Overlay {

	/** one number to draw: where in the world (metres; x east, y south, h up) and in which colour */
	static final class Label {
		final float x, y, h;
		final String text;
		final float[] rgb;

		Label(float x, float y, float h, String text, float[] rgb) {
			this.x = x;
			this.y = y;
			this.h = h;
			this.text = text;
			this.rgb = rgb;
		}

		@Override
		public String toString() {
			return text + "@" + x + "," + y + "," + h;
		}
	}

	static final float TILE = 4f;
	/** corner numbers sit this far inside the tile, so the numbers of the tiles next to it don't land on them */
	static final float IN = 0.45f;
	/** a little above the ground, so the point isn't hidden in it */
	static final float UP = 0.08f;
	/** the colours from the settings (0..1): set by coloursChanged */
	static float[] HEIGHT = { 1f, 0.94f, 0.59f }, SLOPE = { 0.59f, 0.82f, 1f }, CEILING = { 1f, 0.71f, 0.39f }, STEEP = { 1f, 0.24f, 0.24f },
			OUTLINE = { 0.16f, 0.11f, 0.06f };

	static void coloursChanged() {
		float[][] c = new float[5][];
		for (int i = 0; i < 5; i++) c[i] = new float[] { TileDetailsMod.colours[i][0] / 255f, TileDetailsMod.colours[i][1] / 255f, TileDetailsMod.colours[i][2] / 255f };
		HEIGHT = c[0];
		SLOPE = c[1];
		CEILING = c[2];
		STEEP = c[3];
		OUTLINE = c[4];
	}

	/** dark text gets a light outline instead, so it never ends up dark on dark */
	private static boolean dark(float[] c) {
		return 0.299f * c[0] + 0.587f * c[1] + 0.114f * c[2] < 0.4f;
	}
	private static final int[][] AROUND = { { -1, 0 }, { 1, 0 }, { 0, -1 }, { 0, 1 }, { 1, 1 } };

	private static Field tpX, tpY, cwX, cwY, cwSide;
	private static boolean fieldsTried, broken;

	private Overlay() { }

	/** called by the game's interface renderer each frame, just before it draws the hover text */
	static void draw(Object q, Object f, Object hudObject) {
		if (broken || q == null || f == null) return;
		Queue queue = (Queue) q;
		TextFont font = (TextFont) f;
		com.wurmonline.client.renderer.gui.HeadsUpDisplay h = (com.wurmonline.client.renderer.gui.HeadsUpDisplay) hudObject;
		World world = h.getWorld();
		int width = h.getWidth(), height = h.getHeight();
		if (world == null) return;
		try {
			List<Label> labels = TileDetailsMod.overlay ? labels(world, world.getCurrentHoveredObject()) : new ArrayList<>();
			if (TileDetailsMod.road) labels.addAll(Road.labels(world));
			if (labels.isEmpty()) return;
			for (Label l : labels) {
				float[] s = toScreen(l.x, l.y, l.h, width, height);
				if (s == null) continue;
				int w = font.getWidth(l.text), sx = Math.round(s[0] - w / 2f), sy = Math.round(s[1] - font.getHeight() / 2f);
				float[] o = dark(l.rgb) ? new float[] { 0.9f, 0.9f, 0.9f } : OUTLINE;
				for (int[] d : AROUND) {
					font.moveTo(sx + d[0], sy + d[1]);
					font.paint(queue, l.text, o[0], o[1], o[2], 0.85f);
				}
				font.moveTo(sx, sy);
				font.paint(queue, l.text, l.rgb[0], l.rgb[1], l.rgb[2], 1f);
			}
		} catch (Throwable t) {
			broken = true;
			TileDetailsMod.overlayFailed(t);
		}
	}

	/** the numbers for the thing under the mouse: a surface tile, a cave floor, a cave ceiling or a cave side wall */
	static List<Label> labels(World world, Object hovered) throws Exception {
		List<Label> out = new ArrayList<>();
		if (hovered == null) return out;
		findFields();
		String cls = hovered.getClass().getName();
		if (cls.equals("com.wurmonline.client.renderer.TilePicker") && tpX != null) {
			int x = tpX.getInt(hovered), y = tpY.getInt(hovered);
			int[] g = TileDetailsMod.surfaceHeights(world, x, y);
			if (g != null) tile(out, x, y, g, HEIGHT);
		} else if (cls.equals("com.wurmonline.client.renderer.cave.CaveWallPicker") && cwX != null) {
			int x = cwX.getInt(hovered), y = cwY.getInt(hovered), side = cwSide.getInt(hovered);
			CaveDataBuffer cb = world.getCaveBuffer();
			if (cb == null) return out;
			int[] f = TileDetailsMod.caveCorners(cb, x, y, false), c = TileDetailsMod.caveCorners(cb, x, y, true);
			if (f == null || c == null) return out;
			if (side == 0) tile(out, x, y, f, HEIGHT);
			else if (side == 1) tile(out, x, y, c, CEILING);
			else if (side >= 2 && side <= 5) edge(out, x, y, side - 2, f, c);
		}
		return out;
	}

	/** corners NW, NE, SW, SE in world metres */
	static float cx(int x, int i) {
		return (x + (i % 2 == 0 ? 0 : 1)) * TILE;
	}

	static float cy(int y, int i) {
		return (y + (i < 2 ? 0 : 1)) * TILE;
	}

	/** heights (dirt) of a whole tile: a number inside each corner, a slope in the middle of each border */
	private static void tile(List<Label> out, int x, int y, int[] h, float[] rgb) {
		for (int i = 0; i < 4; i++) {
			float px = cx(x, i) + (i % 2 == 0 ? IN : -IN), py = cy(y, i) + (i < 2 ? IN : -IN);
			out.add(new Label(px, py, h[i] / 10f + UP, String.valueOf(h[i]), rgb));
		}
		// borders: N (NW-NE), E (NE-SE), S (SW-SE), W (NW-SW); the middle of each, a little inside the tile
		int[][] b = { { 0, 1 }, { 1, 3 }, { 2, 3 }, { 0, 2 } };
		float[][] in = { { 0, IN }, { -IN, 0 }, { 0, -IN }, { IN, 0 } };
		for (int k = 0; k < 4; k++) {
			int a = b[k][0], c = b[k][1];
			float px = (cx(x, a) + cx(x, c)) / 2f + in[k][0], py = (cy(y, a) + cy(y, c)) / 2f + in[k][1];
			out.add(new Label(px, py, (h[a] + h[c]) / 20f + UP, String.valueOf(Math.abs(h[c] - h[a])), SLOPE));
		}
	}

	/** a side wall: floor and ceiling of the two corners it stands on, and both slopes in the middle of the edge */
	private static void edge(List<Label> out, int x, int y, int w, int[] f, int[] c) {
		int[][] e = { { 0, 2 }, { 0, 1 }, { 1, 3 }, { 2, 3 } };   // west, north, east, south
		int a = e[w][0], b = e[w][1];
		for (int i : new int[] { a, b }) {
			float px = cx(x, i) + (i % 2 == 0 ? IN : -IN), py = cy(y, i) + (i < 2 ? IN : -IN);
			out.add(new Label(px, py, f[i] / 10f + UP, String.valueOf(f[i]), HEIGHT));
			out.add(new Label(px, py, c[i] / 10f - UP, String.valueOf(c[i]), CEILING));
		}
		float mx = (cx(x, a) + cx(x, b)) / 2f, my = (cy(y, a) + cy(y, b)) / 2f;
		out.add(new Label(mx, my, (f[a] + f[b]) / 20f + UP, String.valueOf(Math.abs(f[b] - f[a])), SLOPE));
		out.add(new Label(mx, my, (c[a] + c[b]) / 20f - UP, String.valueOf(Math.abs(c[b] - c[a])), SLOPE));
	}

	private static void findFields() {
		if (fieldsTried) return;
		fieldsTried = true;
		try {
			Class<?> tp = Class.forName("com.wurmonline.client.renderer.TilePicker");
			tpX = open(tp, "x");
			tpY = open(tp, "y");
		} catch (Throwable t) {
			tpX = null;
		}
		try {
			Class<?> cw = Class.forName("com.wurmonline.client.renderer.cave.CaveWallPicker");
			cwX = open(cw, "x");
			cwY = open(cw, "y");
			cwSide = open(cw, "wallSide");
		} catch (Throwable t) {
			cwX = null;
		}
	}

	private static Field open(Class<?> c, String n) throws NoSuchFieldException {
		Field f = c.getDeclaredField(n);
		f.setAccessible(true);
		return f;
	}

	/**
	 * screen x, y of a world point (metres; x east, y south, h up), or null when behind you or off screen. The same
	 * sum as Waypoint Beam's names: the main camera's own matrices, OpenGL layout, column after column.
	 */
	static float[] toScreen(float wx, float wy, float h, int width, int height) {
		float[] mv = Frustum.mainFrustum.modelviewMatrix, p = Frustum.mainFrustum.projectionMatrix;
		float x = wx, y = h, z = wy;
		float ex = mv[0] * x + mv[4] * y + mv[8] * z + mv[12];
		float ey = mv[1] * x + mv[5] * y + mv[9] * z + mv[13];
		float ez = mv[2] * x + mv[6] * y + mv[10] * z + mv[14];
		float ew = mv[3] * x + mv[7] * y + mv[11] * z + mv[15];
		float cx = p[0] * ex + p[4] * ey + p[8] * ez + p[12] * ew;
		float cy = p[1] * ex + p[5] * ey + p[9] * ez + p[13] * ew;
		float cw = p[3] * ex + p[7] * ey + p[11] * ez + p[15] * ew;
		if (cw <= 0.01f) return null;
		float nx = cx / cw, ny = cy / cw;
		if (nx < -1.1f || nx > 1.1f || ny < -1.1f || ny > 1.1f) return null;
		return new float[] { (nx + 1f) / 2f * width, (1f - ny) / 2f * height };
	}
}
