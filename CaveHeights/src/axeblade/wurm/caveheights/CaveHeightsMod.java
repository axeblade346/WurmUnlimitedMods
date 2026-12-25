package axeblade.wurm.caveheights;

import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.gotti.wurmunlimited.modloader.classhooks.HookManager;
import org.gotti.wurmunlimited.modloader.interfaces.Configurable;
import org.gotti.wurmunlimited.modloader.interfaces.Initable;
import org.gotti.wurmunlimited.modloader.interfaces.PreInitable;
import org.gotti.wurmunlimited.modloader.interfaces.WurmClientMod;
import org.gotti.wurmunlimited.modsupport.console.ConsoleListener;
import org.gotti.wurmunlimited.modsupport.console.ModConsole;

import com.wurmonline.client.game.CaveDataBuffer;
import com.wurmonline.client.game.NearTerrainDataBuffer;
import com.wurmonline.client.game.World;
import com.wurmonline.client.renderer.PickData;
import com.wurmonline.client.renderer.gui.HeadsUpDisplay;
import com.wurmonline.client.renderer.structures.BridgePartData;
import com.wurmonline.client.renderer.structures.StructureData;

/**
 * Cave Heights: adds corner heights, the height between floor and ceiling and border slopes to the mouse-over text
 * of cave ceilings and cave floors, and as an option to cave walls and surface tiles. Since 1.3.0 it also shows how
 * deep the water is over tiles below the water line, on the surface and in caves. Since 1.4.0 a cave side wall shows
 * the heights along the edge where it meets the open tile in front of it. Since 1.5.0 the numbers can also be drawn
 * on the tile under the mouse (Overlay). Built floors, roofs and
 * bridges can be switched on too. The game keeps these heights for drawing but never shows them.
 * Read-only: nothing is sent to the server.
 */
public class CaveHeightsMod implements WurmClientMod, PreInitable, Initable, Configurable, ConsoleListener {

	static final String VERSION = "1.5.1";
	static final String NAME = "Cave Heights ( V#: " + VERSION + " )";
	private static final Logger logger = Logger.getLogger(CaveHeightsMod.class.getName());

	/** CaveWallPicker wall sides: floor, ceiling, walls (2-5) and mine door (6); 7 and up are corners and borders */
	private static final int FLOOR = 0, CEILING = 1, FIRST_WALL = 2, LAST_WALL = 6;
	/** side walls: the wall tile is west (x-1), north (y-1), east (x+1) or south (y+1) of the open tile x,y */
	private static final int WEST_WALL = 2, NORTH_WALL = 3, EAST_WALL = 4, SOUTH_WALL = 5;
	/** corner names and corner index pairs (NW 0, NE 1, SW 2, SE 3) of the edge each side wall stands on */
	private static final String[] WALL_SIDE = { "W", "N", "E", "S" };
	private static final int[][] WALL_EDGE = { { 0, 2 }, { 0, 1 }, { 1, 3 }, { 2, 3 } };
	private static final String[] CORNER = { "NW", "NE", "SW", "SE" };
	/** TilePicker sections: the tile itself, its north and west borders and its north-west corner */
	private static final int TILE_MAIN = 0, NORTH_BORDER = 1, WEST_BORDER = 2, TILE_CORNER = 3;
	/** the water line in dirt: Wurm Unlimited has no lakes above sea level, so water is everything below 0 */
	private static final int WATER_LEVEL = 0;
	/** CaveDataBuffer returns this outside the area it has data for */
	private static final int NO_DATA = -100;
	/** the server's floor level is its height offset divided by this (one storey = 3 m = 30 dirt) */
	private static final int STOREY = 30;
	/** keeps bridge corner lookups inside the bridge part's own tile */
	private static final float INSET = 0.01f;

	private static boolean enabled = true;
	/** which tiles get lines: ceiling, floor, both (cave ceiling and floor) or all (also cave walls and surface tiles) */
	private static String show = "both";
	private static boolean floors = false;
	private static boolean bridges = false;
	private static boolean water = true;
	private static boolean walls = true;
	static boolean overlay = true;
	/** on/off switch of Livemap's own copy of the ceiling lines; null when Livemap has none */
	private static java.lang.reflect.Field livemapSwitch;
	private static boolean livemapChecked = false;
	private static HeadsUpDisplay hud;
	private static boolean errorShown = false;

	@Override
	public void configure(Properties p) {
		enabled = isOn(p, "enabled", true);
		floors = isOn(p, "floors", false);
		bridges = isOn(p, "bridges", false);
		water = isOn(p, "water", true);
		walls = isOn(p, "walls", true);
		overlay = isOn(p, "overlay", true);
		String s = p.getProperty("show", "both").trim().toLowerCase();
		show = isShow(s) ? s : "both";
		logger.info(NAME + " : " + state());
	}

	private static boolean isOn(Properties p, String key, boolean def) {
		String v = p.getProperty(key, "").trim();
		return def ? !"false".equalsIgnoreCase(v) : "true".equalsIgnoreCase(v);
	}

	private static boolean isShow(String s) {
		return "ceiling".equals(s) || "floor".equals(s) || "both".equals(s) || "all".equals(s);
	}

	@Override
	public void preInit() {
		javassist.ClassPool pool = HookManager.getInstance().getClassPool();
		hook(pool, "com.wurmonline.client.renderer.cave.CaveWallPicker",
				"axeblade.wurm.caveheights.CaveHeightsMod.describe($1, world, x, y, wallSide);", "cave");
		hook(pool, "com.wurmonline.client.renderer.TilePicker",
				"axeblade.wurm.caveheights.CaveHeightsMod.describeSurface($1, world, x, y, section);", "surface tile");
		// the numbers on the tile, drawn just before the game draws its hover text (so the text box stays on top)
		// Hooked where the renderer CALLS renderHoverInfo, not inside it: SkloGraphics starts that method with
		// "if (HoverCard.render(...)) return;", so code added inside it never runs while its hover card is shown.
		try {
			javassist.CtClass renderer = pool.get("com.wurmonline.client.renderer.gui.Renderer");
			final int[] sites = { 0 };
			renderer.instrument(new javassist.expr.ExprEditor() {
				@Override
				public void edit(javassist.expr.MethodCall m) throws javassist.CannotCompileException {
					if (m.getMethodName().equals("renderHoverInfo") && m.getClassName().equals("com.wurmonline.client.renderer.gui.Renderer")) {
						m.replace("{ axeblade.wurm.caveheights.CaveHeightsMod.drawOverlay($1, this.text, this.hud); $_ = $proceed($$); }");
						sites[0]++;
					}
				}
			});
			if (sites[0] == 0) renderer.getDeclaredMethod("renderOnscreenMessageViewer").insertBefore(
					"axeblade.wurm.caveheights.CaveHeightsMod.drawOverlay($1, this.text, this.hud);");
			logger.info(NAME + " : numbers on the tile hooked at " + (sites[0] > 0 ? sites[0] + " hover call(s)" : "the message viewer"));
		} catch (Throwable t) {
			logger.log(Level.SEVERE, NAME + " : could not hook the numbers on the tile", t);
		}
		hook(pool, "com.wurmonline.client.renderer.structures.FloorData",
				"axeblade.wurm.caveheights.CaveHeightsMod.describeFloor($1, world, $0, \"Floor\");", "floor");
		hook(pool, "com.wurmonline.client.renderer.structures.RoofData",
				"axeblade.wurm.caveheights.CaveHeightsMod.describeFloor($1, world, $0, \"Roof\");", "roof");
		hook(pool, "com.wurmonline.client.renderer.structures.BridgePartData",
				"axeblade.wurm.caveheights.CaveHeightsMod.describeBridge($1, world, $0);", "bridge");
	}

	/** adds code after the game's own getHoverDescription of a class; one failing hook leaves the others working */
	private static void hook(javassist.ClassPool pool, String cls, String code, String what) {
		try {
			pool.get(cls).getDeclaredMethod("getHoverDescription").insertAfter(code);
		} catch (Throwable t) {
			logger.log(Level.SEVERE, NAME + " : could not hook the " + what + " mouse-over", t);
		}
	}

	@Override
	public void init() {
		HookManager.getInstance().registerHook("com.wurmonline.client.renderer.gui.HeadsUpDisplay", "init", "(II)V",
				() -> (proxy, method, args) -> {
					Object r = method.invoke(proxy, args);
					hud = (HeadsUpDisplay) proxy;
					return r;
				});
		ModConsole.addConsoleListener(this);
	}

	/** called from CaveWallPicker.getHoverDescription after the game's own text */
	public static void describe(PickData pd, World world, int x, int y, int side) {
		if (!enabled || pd == null || world == null) return;
		boolean all = "all".equals(show), both = all || "both".equals(show);
		boolean ceiling = side == CEILING && (both || "ceiling".equals(show));
		boolean floor = side == FLOOR && (both || "floor".equals(show));
		boolean wall = side >= FIRST_WALL && side <= LAST_WALL && all;
		boolean edge = side >= WEST_WALL && side <= SOUTH_WALL && walls;
		if (edge) wall = false;
		if (!ceiling && !floor && !wall && !edge) return;
		try {
			// Livemap has the same ceiling lines built in: leave them to it, or they'd show twice
			boolean heights = !(ceiling && livemapShowsCeiling());
			CaveDataBuffer cb = world.getCaveBuffer();
			if (cb == null) return;
			// corners: NW = (x,y), NE = (x+1,y), SW = (x,y+1), SE = (x+1,y+1). For a wall (x,y) is the open tile before it
			int[] f = { cb.getRawFloor(x, y), cb.getRawFloor(x + 1, y), cb.getRawFloor(x, y + 1), cb.getRawFloor(x + 1, y + 1) };
			int[] c = { cb.getRawCeiling(x, y), cb.getRawCeiling(x + 1, y), cb.getRawCeiling(x, y + 1), cb.getRawCeiling(x + 1, y + 1) };
			for (int i = 0; i < 4; i++) if (f[i] == NO_DATA || c[i] == NO_DATA) return;
			if (edge) {
				wallEdge(pd, side - WEST_WALL, f, c);
				return;
			}
			if (heights) {
				int[] gap = { c[0] - f[0], c[1] - f[1], c[2] - f[2], c[3] - f[3] };
				if (ceiling || wall) corners(pd, "Ceiling corners", c);
				if (floor || wall) corners(pd, "Floor corners", f);
				corners(pd, ceiling ? "From floor" : floor ? "To ceiling" : "Floor to ceiling", gap);
				if (ceiling || wall) pd.addText("Ceiling slopes : " + slopes(c));
				if (floor || wall) pd.addText("Floor slopes : " + slopes(f));
			}
			// the water over the cave floor
			if (water) waterTile(pd, f);
		} catch (Throwable t) {
			failed(t);
		}
	}

	/** called by the renderer each frame just before it draws the hover text */
	public static void drawOverlay(com.wurmonline.client.renderer.backend.Queue queue,
			com.wurmonline.client.renderer.gui.text.TextFont font, HeadsUpDisplay h) {
		if (!enabled || !overlay || h == null) return;
		Overlay.draw(queue, font, h.getWorld(), h.getWidth(), h.getHeight());
	}

	static void overlayFailed(Throwable t) {
		logger.log(Level.WARNING, NAME + " : numbers on the tile switched off : " + t, t);
		console("numbers on the tile stopped working : " + t + ". Please send this line to Axeblade.");
	}

	/** cave floor (or ceiling) heights in dirt at the corners NW, NE, SW, SE; null when not known */
	static int[] caveCorners(CaveDataBuffer cb, int x, int y, boolean ceiling) {
		int[] h = ceiling
				? new int[] { cb.getRawCeiling(x, y), cb.getRawCeiling(x + 1, y), cb.getRawCeiling(x, y + 1), cb.getRawCeiling(x + 1, y + 1) }
				: new int[] { cb.getRawFloor(x, y), cb.getRawFloor(x + 1, y), cb.getRawFloor(x, y + 1), cb.getRawFloor(x + 1, y + 1) };
		for (int v : h) if (v == NO_DATA) return null;
		return h;
	}

	/** surface heights in dirt at the corners NW, NE, SW, SE; null when one isn't known */
	static int[] surfaceHeights(World world, int x, int y) {
		return ground(world, x, y, 0);
	}

	/** the two corners of the open tile's edge that a side wall stands on (0 west, 1 north, 2 east, 3 south) */
	private static void wallEdge(PickData pd, int w, int[] f, int[] c) {
		int a = WALL_EDGE[w][0], b = WALL_EDGE[w][1];
		String na = CORNER[a], nb = CORNER[b];
		pd.addText("Wall edge : " + WALL_SIDE[w] + " side, corners " + na + " / " + nb);
		pd.addText("Floor : " + na + " " + f[a] + "   " + nb + " " + f[b]);
		pd.addText("Ceiling : " + na + " " + c[a] + "   " + nb + " " + c[b]);
		pd.addText("Floor to ceiling : " + na + " " + (c[a] - f[a]) + "   " + nb + " " + (c[b] - f[b]));
		pd.addText("Edge slopes : floor " + Math.abs(f[b] - f[a]) + "   ceiling " + Math.abs(c[b] - c[a]));
		if (water && (f[a] < WATER_LEVEL || f[b] < WATER_LEVEL))
			pd.addText("Water depth : " + na + " " + depth(f[a]) + "   " + nb + " " + depth(f[b]));
	}

	/**
	 * called from TilePicker.getHoverDescription (surface tiles, borders and corners) after the game's own text.
	 * Water depth for any of them; ground corners and slopes of the tile only with show=all.
	 */
	public static void describeSurface(PickData pd, World world, int x, int y, int section) {
		if (!enabled || pd == null || world == null) return;
		try {
			NearTerrainDataBuffer tb = world.getNearTerrainBuffer();
			if (tb == null) return;
			int[] g = surface(tb, x, y);
			boolean nw = g[0] != UNKNOWN, ne = g[1] != UNKNOWN, sw = g[2] != UNKNOWN, tile = nw && ne && sw && g[3] != UNKNOWN;
			if (section == TILE_MAIN && tile && "all".equals(show)) {
				corners(pd, "Ground corners", g);
				pd.addText("Ground slopes : " + slopes(g));
			}
			if (!water) return;
			// a border is the north (NW-NE) or west (NW-SW) edge of tile x,y; a corner is its NW corner
			if (section == TILE_MAIN && tile) waterTile(pd, g);
			else if (section == NORTH_BORDER && nw && ne && (g[0] < WATER_LEVEL || g[1] < WATER_LEVEL))
				pd.addText("Water depth : W " + depth(g[0]) + "   E " + depth(g[1]));
			else if (section == WEST_BORDER && nw && sw && (g[0] < WATER_LEVEL || g[2] < WATER_LEVEL))
				pd.addText("Water depth : N " + depth(g[0]) + "   S " + depth(g[2]));
			else if (section == TILE_CORNER && nw && g[0] < WATER_LEVEL) pd.addText("Water depth : " + depth(g[0]));
		} catch (Throwable t) {
			failed(t);
		}
	}

	/** water depth over the 4 corners NW, NE, SW, SE of a tile; nothing when the whole tile is dry */
	private static void waterTile(PickData pd, int[] h) {
		int deepest = 0;
		for (int v : h) deepest = Math.max(deepest, WATER_LEVEL - v);
		if (deepest <= 0) return;
		pd.addText("Water depth : NW " + depth(h[0]) + "   NE " + depth(h[1]));
		pd.addText("Water depth : SW " + depth(h[2]) + "   SE " + depth(h[3]));
		pd.addText("Deepest : " + deepest);
	}

	/** how deep the water is over a corner, or "dry" */
	private static String depth(int h) {
		return h < WATER_LEVEL ? String.valueOf(WATER_LEVEL - h) : "dry";
	}

	private static void corners(PickData pd, String label, int[] h) {
		pd.addText(label + " : NW " + h[0] + "   NE " + h[1]);
		pd.addText(label + " : SW " + h[2] + "   SE " + h[3]);
	}

	/** true when Livemap is loaded with its own ceiling lines switched on (livemap caveheights on|off) */
	private static boolean livemapShowsCeiling() {
		try {
			if (!livemapChecked) {
				livemapChecked = true;
				livemapSwitch = Class.forName("org.gotti.wurmonline.clientmods.livehudmap.CaveHeights", true,
						CaveHeightsMod.class.getClassLoader()).getField("enabled");
			}
			return livemapSwitch != null && livemapSwitch.getBoolean(null);
		} catch (Throwable t) {
			livemapSwitch = null;
			return false;
		}
	}

	/**
	 * called from FloorData/RoofData.getHoverDescription after the game's own text. A floor or roof is flat at its
	 * height offset above the tile's NW corner: the server sends that offset and the client places the model there.
	 */
	public static void describeFloor(PickData pd, World world, StructureData s, String what) {
		if (!enabled || !floors || pd == null || world == null || s == null) return;
		try {
			int x = s.getTileX(), y = s.getTileY();
			int offset = s.getHeightOffset();
			pd.addText(what + " level : " + Math.floorDiv(offset, STOREY) + "   (" + offset + " over NW corner)");
			int[] g = ground(world, x, y, s.getLayer());
			if (g == null) return;
			int h = g[0] + offset;
			pd.addText(what + " height : " + h);
			pd.addText("Above ground : NW " + (h - g[0]) + "   NE " + (h - g[1]));
			pd.addText("Above ground : SW " + (h - g[2]) + "   SE " + (h - g[3]));
			pd.addText("Ground slopes : " + slopes(g));
		} catch (Throwable t) {
			failed(t);
		}
	}

	/** called from BridgePartData.getHoverDescription after the game's own text; bridge parts can slope */
	public static void describeBridge(PickData pd, World world, StructureData part) {
		if (!enabled || !bridges || pd == null || world == null || part == null) return;
		try {
			// not in the signature: that could load the class before its hook goes in
			BridgePartData b = (BridgePartData) part;
			int x = b.getTileX(), y = b.getTileY();
			float x0 = x * 4 + INSET, x1 = x * 4 + 4 - INSET, y0 = y * 4 + INSET, y1 = y * 4 + 4 - INSET;
			int[] h = { dirt(b.getBridgeInterpolatedHeight(x0, y0)), dirt(b.getBridgeInterpolatedHeight(x1, y0)),
					dirt(b.getBridgeInterpolatedHeight(x0, y1)), dirt(b.getBridgeInterpolatedHeight(x1, y1)) };
			pd.addText("Bridge corners : NW " + h[0] + "   NE " + h[1]);
			pd.addText("Bridge corners : SW " + h[2] + "   SE " + h[3]);
			pd.addText("Bridge slopes : " + slopes(h));
			int[] g = ground(world, x, y, b.getLayer());
			if (g == null) return;
			pd.addText("Above ground : NW " + (h[0] - g[0]) + "   NE " + (h[1] - g[1]));
			pd.addText("Above ground : SW " + (h[2] - g[2]) + "   SE " + (h[3] - g[3]));
		} catch (Throwable t) {
			failed(t);
		}
	}

	/** ground (or cave floor) heights in dirt at the corners NW, NE, SW, SE of a tile; null when not known */
	private static int[] ground(World world, int x, int y, int layer) {
		if (layer < 0) {
			CaveDataBuffer cb = world.getCaveBuffer();
			if (cb == null) return null;
			int[] g = { cb.getRawFloor(x, y), cb.getRawFloor(x + 1, y), cb.getRawFloor(x, y + 1), cb.getRawFloor(x + 1, y + 1) };
			for (int v : g) if (v == NO_DATA) return null;
			return g;
		}
		NearTerrainDataBuffer tb = world.getNearTerrainBuffer();
		if (tb == null) return null;
		// getHeight gives -1 m for corners it has no data for, the same as a real -1 m corner: check the raw value
		if (!known(tb, x, y) || !known(tb, x + 1, y) || !known(tb, x, y + 1) || !known(tb, x + 1, y + 1)) return null;
		return surface(tb, x, y);
	}

	/** surface heights in dirt at the corners NW, NE, SW, SE of a tile, with UNKNOWN where the client has none */
	private static int[] surface(NearTerrainDataBuffer tb, int x, int y) {
		return new int[] { corner(tb, x, y), corner(tb, x + 1, y), corner(tb, x, y + 1), corner(tb, x + 1, y + 1) };
	}

	private static final int UNKNOWN = Integer.MIN_VALUE;

	private static int corner(NearTerrainDataBuffer tb, int x, int y) {
		return known(tb, x, y) ? dirt(tb.getHeight(x, y)) : UNKNOWN;
	}

	/** the terrain buffer's own heights (metres) and its mark for "no data yet" */
	private static java.lang.reflect.Field heightsField;
	private static boolean heightsChecked = false;
	private static final float NO_TERRAIN = -3001f;

	/** false when the client has no height for this surface corner yet; true when it can't tell */
	private static boolean known(NearTerrainDataBuffer tb, int x, int y) {
		try {
			if (!heightsChecked) {
				heightsChecked = true;
				heightsField = com.wurmonline.client.game.TerrainDataBuffer.class.getDeclaredField("heights");
				heightsField.setAccessible(true);
			}
			if (heightsField == null) return true;
			float[] h = (float[]) heightsField.get(tb);
			// the buffer's own index: 512 x 512 tiles around the player
			return h[(x & 511) | ((y & 511) << 9)] != NO_TERRAIN;
		} catch (Throwable t) {
			heightsField = null;
			return true;
		}
	}

	/** metres to dirt (0.1 m) */
	private static int dirt(float metres) {
		return Math.round(metres * 10f);
	}

	/** border slopes N, E, S, W as the height difference between the border's two corners */
	private static String slopes(int[] h) {
		int n = Math.abs(h[1] - h[0]), e = Math.abs(h[3] - h[1]), s = Math.abs(h[3] - h[2]), w = Math.abs(h[2] - h[0]);
		if (n == 0 && e == 0 && s == 0 && w == 0) return "flat";
		return "N " + n + "   E " + e + "   S " + s + "   W " + w;
	}

	private static void failed(Throwable t) {
		if (!errorShown) {
			errorShown = true;
			logger.log(Level.WARNING, NAME + " : " + t, t);
			console("stopped working : " + t + ". Please send this line to Axeblade.");
		}
	}

	private static void console(String s) {
		if (hud != null) hud.consoleOutput(NAME + " : " + s);
	}

	private static String state() {
		return (enabled ? "on" : "off") + ", show " + show + ", overlay " + (overlay ? "on" : "off") + ", walls " + (walls ? "on" : "off") + ", water " + (water ? "on" : "off") + ", built floors " + (floors ? "on" : "off") + ", bridges " + (bridges ? "on" : "off");
	}

	@Override
	public boolean handleInput(String string, Boolean silent) {
		if (string == null) return false;
		String[] a = string.trim().split("\\s+");
		if (a.length == 0 || !"caveheights".equalsIgnoreCase(a[0])) return false;
		String cmd = a.length > 1 ? a[1].toLowerCase() : "";
		String arg = a.length > 2 ? a[2].toLowerCase() : "";
		if ("on".equals(cmd)) enabled = true;
		else if ("off".equals(cmd)) enabled = false;
		else if ("show".equals(cmd) && isShow(arg)) show = arg;
		else if ("overlay".equals(cmd) && ("on".equals(arg) || "off".equals(arg))) overlay = "on".equals(arg);
		else if ("walls".equals(cmd) && ("on".equals(arg) || "off".equals(arg))) walls = "on".equals(arg);
		else if ("water".equals(cmd) && ("on".equals(arg) || "off".equals(arg))) water = "on".equals(arg);
		else if ("floors".equals(cmd) && ("on".equals(arg) || "off".equals(arg))) floors = "on".equals(arg);
		else if ("bridges".equals(cmd) && ("on".equals(arg) || "off".equals(arg))) bridges = "on".equals(arg);
		console(state() + ". Commands : caveheights on|off, caveheights show ceiling|floor|both|all, caveheights overlay on|off, caveheights walls on|off, caveheights water on|off, caveheights floors on|off, caveheights bridges on|off");
		return true;
	}

	@Override
	public String getVersion() {
		return VERSION;
	}
}
