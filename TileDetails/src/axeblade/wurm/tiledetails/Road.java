package axeblade.wurm.tiledetails;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.wurmonline.client.game.CaveDataBuffer;
import com.wurmonline.client.game.World;
import com.wurmonline.client.renderer.gui.HeadsUpDisplay;

/**
 * Road builder mode: the corner heights and border slopes of the tiles ahead of you, drawn on the tiles, and a thin
 * red border (Lines) round every tile in that area that is too steep for a highway. Ahead is the way you face, rounded to the
 * nearest 45 degrees. The area is your own row plus roadAhead rows in front, each roadWide tiles wide (your line in
 * the middle). Facing diagonally it is a slanted band of whole tiles. Surface: ground heights; in a cave: cave floor.
 */
public final class Road {

	private static final Logger logger = Logger.getLogger(Road.class.getName());
	/** N, NE, E, SE, S, SW, W, NW: one step ahead (y grows to the south) */
	static final int[] DX = { 0, 1, 1, 1, 0, -1, -1, -1 }, DY = { -1, -1, 0, 1, 1, 1, 0, -1 };
	static final String[] POINTS = { "N", "NE", "E", "SE", "S", "SW", "W", "NW" };

	private static String bordersKey = "";
	private static boolean failed;

	private Road() { }

	/** facing 0..7 (N, NE ... NW) from the game's rotation in degrees (0 = north, clockwise) */
	static int facing(float rot) {
		float d = rot % 360f;
		if (d < 0) d += 360f;
		return Math.round(d / 45f) & 7;
	}

	/** the tiles of the area as {x, y}: row 0 is the row you stand on, then roadAhead rows in front */
	static List<int[]> area(int px, int py, int dir, int ahead, int wide) {
		int dx = DX[dir], dy = DY[dir];
		// across the row: at right angles for N, E, S, W; along x for the diagonals, so the band has no gaps
		int sx = dx != 0 && dy != 0 ? 1 : -dy, sy = dx != 0 && dy != 0 ? 0 : dx;
		int left = -(wide / 2), right = wide - 1 - wide / 2;
		List<int[]> out = new ArrayList<>();
		for (int r = 0; r <= ahead; r++)
			for (int s = left; s <= right; s++)
				out.add(new int[] { px + r * dx + s * sx, py + r * dy + s * sy });
		return out;
	}

	/** too steep for a highway: any border slope over the limit, or highest corner minus lowest corner over it */
	static boolean steep(int[] h, int limit) {
		int n = Math.abs(h[1] - h[0]), e = Math.abs(h[3] - h[1]), s = Math.abs(h[3] - h[2]), w = Math.abs(h[2] - h[0]);
		int hi = Math.max(Math.max(h[0], h[1]), Math.max(h[2], h[3])), lo = Math.min(Math.min(h[0], h[1]), Math.min(h[2], h[3]));
		return n > limit || e > limit || s > limit || w > limit || hi - lo > limit;
	}

	/** corner heights NW, NE, SW, SE in dirt of a tile on your layer; null when the client has no data for it */
	static int[] heights(World world, int x, int y, boolean cave) {
		if (cave) {
			CaveDataBuffer cb = world.getCaveBuffer();
			return cb == null ? null : TileDetailsMod.caveCorners(cb, x, y, false);
		}
		return TileDetailsMod.surfaceHeights(world, x, y);
	}

	/** the numbers for the whole area; a corner or border shared by two tiles gets its number once */
	static List<Overlay.Label> labels(World world) {
		List<Overlay.Label> out = new ArrayList<>();
		if (world == null) return out;
		int px = world.getPlayerCurrentTileX(), py = world.getPlayerCurrentTileY();
		boolean cave = world.getPlayerLayer() < 0;
		return labels(world, px, py, facing(world.getPlayerRotX()), cave);
	}

	static List<Overlay.Label> labels(World world, int px, int py, int dir, boolean cave) {
		Map<Long, Overlay.Label> corners = new LinkedHashMap<>(), sides = new LinkedHashMap<>();
		int[][] b = { { 0, 1 }, { 1, 3 }, { 2, 3 }, { 0, 2 } };   // N, E, S, W borders by corner index
		for (int[] t : area(px, py, dir, TileDetailsMod.roadAhead, TileDetailsMod.roadWide)) {
			int[] h = heights(world, t[0], t[1], cave);
			if (h == null) continue;
			for (int i = 0; i < 4; i++) {
				int cx = t[0] + (i % 2), cy = t[1] + (i / 2);
				corners.putIfAbsent(key(cx * 2, cy * 2), new Overlay.Label(cx * Overlay.TILE, cy * Overlay.TILE, h[i] / 10f + Overlay.UP, String.valueOf(h[i]), Overlay.HEIGHT));
			}
			for (int[] e : b) {
				// the middle of a border, in half tiles, is unique to that border
				int mx = 2 * t[0] + (e[0] % 2) + (e[1] % 2), my = 2 * t[1] + (e[0] / 2) + (e[1] / 2);
				sides.putIfAbsent(key(mx, my), new Overlay.Label(mx * Overlay.TILE / 2f, my * Overlay.TILE / 2f, (h[e[0]] + h[e[1]]) / 20f + Overlay.UP,
						String.valueOf(Math.abs(h[e[1]] - h[e[0]])), Overlay.SLOPE));
			}
		}
		List<Overlay.Label> out = new ArrayList<>(corners.values());
		out.addAll(sides.values());
		return out;
	}

	private static long key(int x, int y) {
		return ((long) x << 32) ^ (y & 0xffffffffL);
	}

	/** the steep tiles of the area, as {x, y} */
	static List<int[]> steepTiles(World world, int px, int py, int dir, boolean cave) {
		List<int[]> out = new ArrayList<>();
		for (int[] t : area(px, py, dir, TileDetailsMod.roadAhead, TileDetailsMod.roadWide)) {
			int[] h = heights(world, t[0], t[1], cave);
			if (h != null && steep(h, TileDetailsMod.steepLimit)) out.add(t);
		}
		return out;
	}

	private static long rebuiltAt;

	/** every interface tick: the red borders follow you, your facing and the ground (digging changes it) */
	public static void tick(Object hudObject) {
		if (failed) return;
		try {
			World world = hudObject == null ? null : ((HeadsUpDisplay) hudObject).getWorld();
			if (world == null) return;
			if (!TileDetailsMod.enabled || !TileDetailsMod.road || !TileDetailsMod.steep) {
				clear();
				return;
			}
			int px = world.getPlayerCurrentTileX(), py = world.getPlayerCurrentTileY(), layer = world.getPlayerLayer();
			List<int[]> tiles = steepTiles(world, px, py, facing(world.getPlayerRotX()), layer < 0);
			StringBuilder k = new StringBuilder().append(layer).append(java.util.Arrays.toString(Overlay.STEEP)).append(':');
			for (int[] t : tiles) k.append(t[0]).append(',').append(t[1]).append(';');
			long now = System.currentTimeMillis();
			// heights change when someone digs: draw again now and then even when the same tiles are steep
			if (k.toString().equals(bordersKey) && now - rebuiltAt < 2000) return;
			bordersKey = k.toString();
			rebuiltAt = now;
			Lines.set(tiles, layer < 0, Overlay.STEEP);
		} catch (Throwable t) {
			failed = true;
			clear();
			logger.log(Level.WARNING, TileDetailsMod.NAME + " : red borders switched off : " + t, t);
		}
	}

	/** the four borders of every tile, as {x1, y1, x2, y2} in tile corners */
	static List<int[]> edges(List<int[]> tiles) {
		List<int[]> out = new ArrayList<>();
		for (int[] t : tiles) {
			int x = t[0], y = t[1];
			out.add(new int[] { x, y, x + 1, y });
			out.add(new int[] { x + 1, y, x + 1, y + 1 });
			out.add(new int[] { x + 1, y + 1, x, y + 1 });
			out.add(new int[] { x, y + 1, x, y });
		}
		return out;
	}

	static void clear() {
		if (!bordersKey.isEmpty()) Lines.set(new ArrayList<>(), false, Overlay.STEEP);
		bordersKey = "";
	}
}
