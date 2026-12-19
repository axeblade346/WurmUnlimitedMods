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
 * of cave ceilings and cave floors, and as an option to cave walls and surface tiles. Built floors, roofs and
 * bridges can be switched on too. The game keeps these heights for drawing but never shows them.
 * Read-only: nothing is sent to the server.
 */
public class CaveHeightsMod implements WurmClientMod, PreInitable, Initable, Configurable, ConsoleListener {

	static final String VERSION = "1.2.0";
	static final String NAME = "Cave Heights ( V#: " + VERSION + " )";
	private static final Logger logger = Logger.getLogger(CaveHeightsMod.class.getName());

	/** CaveWallPicker wall sides: floor, ceiling, walls (2-5) and mine door (6); 7 and up are corners and borders */
	private static final int FLOOR = 0, CEILING = 1, FIRST_WALL = 2, LAST_WALL = 6;
	/** TilePicker section of the tile itself, not its borders or corner */
	private static final int TILE_MAIN = 0;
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
		if (!ceiling && !floor && !wall) return;
		try {
			// Livemap has the same ceiling lines built in: leave them to it, or they'd show twice
			if (ceiling && livemapShowsCeiling()) return;
			CaveDataBuffer cb = world.getCaveBuffer();
			if (cb == null) return;
			// corners: NW = (x,y), NE = (x+1,y), SW = (x,y+1), SE = (x+1,y+1). For a wall (x,y) is the open tile before it
			int[] f = { cb.getRawFloor(x, y), cb.getRawFloor(x + 1, y), cb.getRawFloor(x, y + 1), cb.getRawFloor(x + 1, y + 1) };
			int[] c = { cb.getRawCeiling(x, y), cb.getRawCeiling(x + 1, y), cb.getRawCeiling(x, y + 1), cb.getRawCeiling(x + 1, y + 1) };
			for (int i = 0; i < 4; i++) if (f[i] == NO_DATA || c[i] == NO_DATA) return;
			int[] gap = { c[0] - f[0], c[1] - f[1], c[2] - f[2], c[3] - f[3] };
			if (ceiling || wall) corners(pd, "Ceiling corners", c);
			if (floor || wall) corners(pd, "Floor corners", f);
			corners(pd, ceiling ? "From floor" : floor ? "To ceiling" : "Floor to ceiling", gap);
			if (ceiling || wall) pd.addText("Ceiling slopes : " + slopes(c));
			if (floor || wall) pd.addText("Floor slopes : " + slopes(f));
		} catch (Throwable t) {
			failed(t);
		}
	}

	/** called from TilePicker.getHoverDescription (surface tiles) after the game's own text; only with show=all */
	public static void describeSurface(PickData pd, World world, int x, int y, int section) {
		if (!enabled || !"all".equals(show) || section != TILE_MAIN || pd == null || world == null) return;
		try {
			int[] g = ground(world, x, y, 0);
			if (g == null) return;
			corners(pd, "Ground corners", g);
			pd.addText("Ground slopes : " + slopes(g));
		} catch (Throwable t) {
			failed(t);
		}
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
		return new int[] { dirt(tb.getHeight(x, y)), dirt(tb.getHeight(x + 1, y)), dirt(tb.getHeight(x, y + 1)),
				dirt(tb.getHeight(x + 1, y + 1)) };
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
		return (enabled ? "on" : "off") + ", show " + show + ", built floors " + (floors ? "on" : "off") + ", bridges " + (bridges ? "on" : "off");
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
		else if ("floors".equals(cmd) && ("on".equals(arg) || "off".equals(arg))) floors = "on".equals(arg);
		else if ("bridges".equals(cmd) && ("on".equals(arg) || "off".equals(arg))) bridges = "on".equals(arg);
		console(state() + ". Commands : caveheights on|off, caveheights show ceiling|floor|both|all, caveheights floors on|off, caveheights bridges on|off");
		return true;
	}

	@Override
	public String getVersion() {
		return VERSION;
	}
}
