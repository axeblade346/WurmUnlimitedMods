package axeblade.wurm.divining;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import com.wurmonline.client.game.World;

/**
 * Markers in the world, the same way the server shows deed markers: the client is told about an item with
 * a marker model and draws it. These items exist only in your client (ids no server item uses);
 * nothing is sent to the server to make them.
 */
final class Markers {

	/** the three deed marker flags (misc/Deed_Marker) and the unfinished well */
	static final String RED_DEED = "model.marker.temporary.settle";              // red "DEED"
	static final String YELLOW_PERIM = "model.marker.temporary.settle.perimeter"; // yellow "perim"
	static final String GREEN_ARROW = "model.marker.build.birchwood";            // green, arrow pointing down
	/** the water source: an unfinished stone well, where to build it (the construction marker looks like the green flag) */
	static final String WELL = "model.decoration.well.unfinished.stone";

	/** far below any real item id */
	private static final long BASE_ID = -7_340_000_000_000L;

	static final class Mark {
		final int x, y;
		final String model, name;
		Mark(int x, int y, String model, String name) { this.x = x; this.y = y; this.model = model; this.name = name; }
	}

	private final List<Long> shown = new ArrayList<>();
	private long nextId = BASE_ID;
	private Method addItem, removeItem;
	String lastError = "none";

	int count() {
		return shown.size();
	}

	/** for 'divine debug' */
	int lastSurface = 0, lastCave = 0, lastCaveSkipped = 0;

	/** take the old markers away and put these up (call on the game's own thread) */
	void show(Object listener, World world, List<Mark> marks) throws Exception {
		if (listener == null || world == null) return;
		if (addItem == null) {
			Class<?> c = listener.getClass();
			addItem = c.getDeclaredMethod("addItem", long.class, String.class, String.class, String.class, byte.class,
					float.class, float.class, float.class, float.class, byte.class, String.class, short.class, float.class,
					long.class, byte.class, byte.class, long.class, int.class);
			addItem.setAccessible(true);
			removeItem = c.getDeclaredMethod("removeItem", long.class);
			removeItem.setAccessible(true);
		}
		for (Long id : shown) removeItem.invoke(listener, id);
		shown.clear();
		if (marks.isEmpty()) return;
		int px = world.getPlayer().getPos().getTileX(), py = world.getPlayer().getPos().getTileY();
		// the game only draws items of the layer you are in: both sets go in your layer, one at the surface
		// height and one at the cave floor height, so you see whichever is in view (out of a cave entrance,
		// or into one); rock hides the rest
		boolean inCave = world.getPlayer().getPos().getLayer() < 0;
		lastSurface = 0; lastCave = 0; lastCaveSkipped = 0;
		for (Mark m : marks) {
			// on the surface, and in the cave below where the cave is open: a water source counts on both
			float h = surfaceHeight(world, m.x, m.y);
			if (!Float.isNaN(h)) { add(listener, m, h, inCave); lastSurface++; }
			float c = caveHeight(world, px, py, m.x, m.y);
			if (!Float.isNaN(c)) { add(listener, m, c, inCave); lastCave++; } else lastCaveSkipped++;
		}
	}

	private void add(Object listener, Mark m, float h, boolean cave) throws Exception {
		long id = nextId--;
		addItem.invoke(listener, id, m.model, m.name, m.name, (byte) 0,
				m.x * 4f + 2f, m.y * 4f + 2f, h, 0f, (byte) (cave ? -1 : 0), "", (short) 0, 1.0f,
				-10L, (byte) 0, (byte) 0, -10L, 0);
		shown.add(id);
	}

	/** the middle of the tile on the surface */
	private static float surfaceHeight(World w, int x, int y) {
		com.wurmonline.client.game.NearTerrainDataBuffer t = w.getNearTerrainBuffer();
		if (t == null) return Float.NaN;
		return (t.getHeight(x, y) + t.getHeight(x + 1, y) + t.getHeight(x, y + 1) + t.getHeight(x + 1, y + 1)) / 4f;
	}

	/**
	 * The middle of the tile on the cave floor, NaN where the game has no cave data (it keeps the cave
	 * around you only) or the tile is solid rock.
	 */
	static float caveHeight(World w, int px, int py, int x, int y) {
		com.wurmonline.client.game.CaveDataBuffer c = w.getCaveBuffer();
		if (c == null) return Float.NaN;
		short a = c.getRawFloor(x, y), b = c.getRawFloor(x + 1, y), d = c.getRawFloor(x, y + 1), e = c.getRawFloor(x + 1, y + 1);
		if (a == -100 || b == -100 || d == -100 || e == -100) return Float.NaN;   // -100 : outside what the game has
		com.wurmonline.mesh.Tiles.Tile t = c.getTileType(x, y);
		if (t != null && t.isSolidCave()) return Float.NaN;
		return (a + b + d + e) / 40f;   // raw floor is in tenths of a metre
	}
}
