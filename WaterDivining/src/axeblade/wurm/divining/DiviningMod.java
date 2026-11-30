package axeblade.wurm.divining;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.gotti.wurmunlimited.modloader.classhooks.HookManager;
import org.gotti.wurmunlimited.modloader.interfaces.Configurable;
import org.gotti.wurmunlimited.modloader.interfaces.Initable;
import org.gotti.wurmunlimited.modloader.interfaces.WurmClientMod;
import org.gotti.wurmunlimited.modsupport.console.ConsoleListener;
import org.gotti.wurmunlimited.modsupport.console.ModConsole;

import com.wurmonline.client.game.PlayerPosition;
import com.wurmonline.client.game.World;
import com.wurmonline.client.renderer.gui.HeadsUpDisplay;

/**
 * Water divining helper: reads the pendulum's answer from the Event tab, notes the tile you stood on,
 * and marks the tiles where the water source can be until one is left.
 * It only reads messages and your position and draws on the ground: it sends nothing to the server.
 */
public class DiviningMod implements WurmClientMod, Initable, Configurable, ConsoleListener {

	static final String VERSION = "1.3.3";
	static final String NAME = "Water divining ( V#: " + VERSION + " )";
	private static final Logger logger = Logger.getLogger(DiviningMod.class.getName());

	/** above this many tiles only the edge of the area gets markers */
	private static int maxMarkers = 60;

	private static int range = 10;
	private static boolean show = true;
	private static boolean showSpots = true;
	/** clear the readings and markers this long after the last reading, 0 = never */
	private static int clearAfterMinutes = 15;
	private static volatile long lastReadingAt = 0;

	private static HeadsUpDisplay hud;
	private static World world;
	private static final Search search = new Search();
	private static final Markers markers = new Markers();
	/** the game's message handler: markers are added through it, as the server's items are */
	private static volatile Object listener;

	/** where you stood lately: the reading comes at the end of the action, use the tile from just before */
	private static final ArrayDeque<long[]> where = new ArrayDeque<>();

	/** for 'divine debug' */
	static volatile long tickCalls = 0;
	static volatile String lastError = "none";
	private static boolean tickErrorShown = false;
	private static volatile List<int[]> testTiles = null;

	@Override
	public void configure(Properties p) {
		range = clampRange(intOf(p.getProperty("pendulumRange"), 10));
		show = !"false".equalsIgnoreCase(p.getProperty("showMarkers", p.getProperty("showTiles", "true")).trim());
		showSpots = !"false".equalsIgnoreCase(p.getProperty("showReadingSpots", "true").trim());
		clearAfterMinutes = Math.max(0, intOf(p.getProperty("clearAfterMinutes"), 15));
		maxMarkers = Math.max(10, intOf(p.getProperty("maxMarkers"), 60));
		logger.info(NAME + " : faint tugs up to " + range + " tiles");
	}

	private static int intOf(String s, int def) {
		try { return s == null ? def : Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return def; }
	}

	private static int clampRange(int r) {
		return Math.max(5, Math.min(15, r));
	}

	@Override
	public void init() {
		HookManager hm = HookManager.getInstance();
		hm.registerHook("com.wurmonline.client.renderer.gui.HeadsUpDisplay", "init", "(II)V", () -> (proxy, method, args) -> {
			Object r = method.invoke(proxy, args);
			hud = (HeadsUpDisplay) proxy;
			world = hud.getWorld();
			return r;
		});
		hm.registerHook("com.wurmonline.client.comm.ServerConnectionListenerClass", "textMessage",
				"(Ljava/lang/String;FFFLjava/lang/String;B)V", () -> (proxy, method, args) -> {
					Object r = method.invoke(proxy, args);
					listener = proxy;
					try {
						onMessage((String) args[4]);
					} catch (Throwable t) {
						logger.log(Level.WARNING, NAME + " : reading the message failed", t);
					}
					return r;
				});
		hm.registerHook("com.wurmonline.client.renderer.gui.HeadsUpDisplay", "gameTick", "()V", () -> (proxy, method, args) -> {
			Object r = method.invoke(proxy, args);
			try {
				onTick();
			} catch (Throwable t) {
				lastError = t.toString();
				StackTraceElement[] st = t.getStackTrace();
				if (st.length > 0) lastError += " at " + st[0];
				logger.log(Level.WARNING, NAME + " : " + lastError, t);
				if (!tickErrorShown) {
					tickErrorShown = true;
					console("markers failed : " + lastError + ". Please send this line to Axeblade.");
				}
			}
			return r;
		});
		ModConsole.addConsoleListener(this);
	}

	// ------------------------------------------------------------------ position

	private static void remember(World w) {
		PlayerPosition pos = w.getPlayer().getPos();
		long now = System.currentTimeMillis();
		synchronized (where) {
			long[] last = where.peekLast();
			if (last == null || last[1] != pos.getTileX() || last[2] != pos.getTileY()) {
				where.addLast(new long[] { now, pos.getTileX(), pos.getTileY() });
			}
			// keep the tile you were on 10 seconds ago and everything after it
			while (where.size() > 1 && secondTime() < now - 10000) where.removeFirst();
		}
	}

	private static long secondTime() {
		Iterator<long[]> it = where.iterator();
		it.next();
		return it.next()[0];
	}

	/** the tile you stood on 0.7 seconds ago: the action ran there, even if you started walking as it ended */
	private static int[] readingTile() {
		long t = System.currentTimeMillis() - 700;
		long[] pick = null;
		synchronized (where) {
			for (long[] e : where) {
				if (e[0] <= t) pick = e;
			}
			if (pick == null) pick = where.peekFirst();
		}
		if (pick == null) {
			PlayerPosition pos = world.getPlayer().getPos();
			return new int[] { pos.getTileX(), pos.getTileY() };
		}
		return new int[] { (int) pick[1], (int) pick[2] };
	}

	// ------------------------------------------------------------------ messages

	private static void onMessage(String m) {
		if (m == null || world == null) return;
		int min, max;
		String what;
		if (m.contains(" now swings frantically! There is something here!")) {
			min = 0; max = 0; what = "frantically";
		} else if (m.contains(" swings rapidly back and forth! You are close to a water source!")) {
			min = 1; max = 1; what = "rapidly";
		} else if (m.contains(" is swinging in a circle, there is probably a water source")) {
			min = 2; max = 2; what = "circle";
		} else if (m.contains(" is starting to move, indicating a flow of energy somewhere near.")) {
			min = 3; max = 4; what = "starting to move";
		} else if (m.startsWith("You think you detect some faint tugs in the ")) {
			min = 5; max = range; what = "faint tugs";
		} else if (m.startsWith("The ") && m.contains("pendulum") && m.endsWith(" seems dead.")) {
			int[] t = readingTile();
			event("seems dead at " + t[0] + ", " + t[1] + " : this tells nothing (no water within " + range
					+ " tiles, or a failed roll), so it is not used.");
			return;
		} else {
			return;
		}
		int[] t = readingTile();
		synchronized (search) {
			if (!search.readings.isEmpty()) {
				boolean near = false;
				for (Search.Reading r : search.readings) {
					if (Search.cheb(r.x, r.y, t[0], t[1]) <= 2 * range) { near = true; break; }
				}
				if (!near) {
					search.clear();
					event("new search : this reading is far from the last ones.");
				}
			}
			search.add(new Search.Reading(t[0], t[1], min, max, what));
			lastReadingAt = System.currentTimeMillis();
			report(search.readings.get(search.readings.size() - 1));
			refreshMarkers();
		}
	}

	private static void report(Search.Reading r) {
		int n = search.readings.size();
		String head = "reading " + n + " at " + r.x + ", " + r.y + " : " + r.distance() + " (" + r.what + "). ";
		if (search.best.isEmpty()) {
			event(head + "No tile fits. 'divine undo' removes the last reading, 'divine reset' starts over.");
			return;
		}
		if (search.found()) {
			int[] w = search.best.get(0);
			event(head + "The water source is at " + w[0] + ", " + w[1] + " : " + fromYou(w[0], w[1]) + ".");
			return;
		}
		int[] b = search.bounds();
		String area = search.best.size() + (search.best.size() == 1 ? " tile" : " tiles") + " left, x " + b[0] + "-" + b[2] + ", y " + b[1] + "-" + b[3];
		if (search.allFit()) {
			event(head + area + ".");
		} else {
			event(head + "The readings do not all fit one water source : there is probably more than one nearby. Showing the "
					+ area + " that fit " + search.bestScore + " of " + n + " readings. 'divine undo' removes the last reading, 'divine reset' starts over.");
		}
	}

	/** "3 tiles north-east of you" */
	private static String fromYou(int x, int y) {
		PlayerPosition pos = world.getPlayer().getPos();
		int dx = x - pos.getTileX(), dy = y - pos.getTileY();
		if (dx == 0 && dy == 0) return "the tile you are on";
		String ns = dy < 0 ? "north" : dy > 0 ? "south" : "";
		String ew = dx > 0 ? "east" : dx < 0 ? "west" : "";
		String dir = ns.isEmpty() ? ew : ew.isEmpty() ? ns : ns + "-" + ew;
		StringBuilder sb = new StringBuilder();
		if (dx != 0 && dy != 0 && Math.abs(dx) != Math.abs(dy)) {
			sb.append(Math.abs(dy)).append(" ").append(ns).append(" and ").append(Math.abs(dx)).append(" ").append(ew).append(" of you");
		} else {
			int d = Math.max(Math.abs(dx), Math.abs(dy));
			sb.append(d).append(d == 1 ? " tile " : " tiles ").append(dir).append(" of you");
		}
		return sb.toString();
	}

	private static void event(String s) {
		if (hud != null) hud.textMessage(":Event", 0.55f, 0.8f, 1.0f, NAME + " : " + s);
	}

	private static void console(String s) {
		if (hud != null) hud.consoleOutput(NAME + " : " + s);
	}

	// ------------------------------------------------------------------ drawing

	private static void refreshMarkers() {
		List<Markers.Mark> marks = new ArrayList<>();
		if (show && !search.best.isEmpty()) {
			boolean found = search.found();
			int n = search.readings.size();
			String name = found ? "Water source (divining)"
					: search.allFit() ? "Water source? (fits all " + n + " readings)"
					: "Water source? (fits " + search.bestScore + " of " + n + " readings)";
			List<int[]> tiles = search.best;
			if (!found && tiles.size() > maxMarkers) {
				tiles = edge(tiles);
				name += ", edge of the area";
			}
			// the water source itself gets the unfinished well: easy to spot
			// green arrows : fits every reading; yellow "perim" : the readings disagree; the water source : unfinished well
			String model = found ? Markers.WELL : search.allFit() ? Markers.GREEN_ARROW : Markers.YELLOW_PERIM;
			for (int[] t : tiles) marks.add(new Markers.Mark(t[0], t[1], model, name));
		}
		List<int[]> test = testTiles;
		if (show && test != null) {
			for (int[] t : test) marks.add(new Markers.Mark(t[0], t[1], Markers.GREEN_ARROW, "Water divining test marker"));
		}
		if (show && showSpots && !search.found()) {   // once found, only the water source keeps a marker
			for (int i = 0; i < search.readings.size(); i++) {
				Search.Reading r = search.readings.get(i);
				marks.add(new Markers.Mark(r.x, r.y, Markers.RED_DEED, "Divining reading " + (i + 1) + " : " + r.distance() + " (" + r.what + ")"));
			}
		}
		pendingMarks = marks;
	}

	/** the tiles of the area that have a side outside it */
	private static List<int[]> edge(List<int[]> tiles) {
		java.util.Set<Long> in = new java.util.HashSet<>();
		for (int[] t : tiles) in.add(key(t[0], t[1]));
		List<int[]> out = new ArrayList<>();
		for (int[] t : tiles) {
			if (!in.contains(key(t[0] + 1, t[1])) || !in.contains(key(t[0] - 1, t[1]))
					|| !in.contains(key(t[0], t[1] + 1)) || !in.contains(key(t[0], t[1] - 1))) out.add(t);
		}
		return out;
	}

	private static long key(int x, int y) {
		return ((long) x << 32) ^ (y & 0xffffffffL);
	}

	private static volatile List<Markers.Mark> pendingMarks = null;
	private static List<Markers.Mark> lastMarks = null;
	private static boolean lastCave = false;
	private static long lastShown = 0;
	private static long layerChangedAt = 0;

	/** every game tick: where you stand, the auto-clear, and new markers */
	private static void onTick() throws Exception {
		tickCalls++;
		if (world == null || world.getPlayer() == null) return;
		remember(world);
		autoClear();
		List<Markers.Mark> m = pendingMarks;
		boolean cave = world.getPlayer().getPos().getLayer() < 0;
		long now = System.currentTimeMillis();
		if (cave != lastCave) {
			layerChangedAt = now;   // the cave data comes in over the next seconds: put the markers up again a few times
			lastCave = cave;
		}
		long since = now - layerChangedAt;
		boolean soonAfterLayerChange = since < 8000 && now - lastShown > (since < 3000 ? 1000 : 2500);
		if (m == null && lastMarks != null && !lastMarks.isEmpty()
				&& (soonAfterLayerChange || now - lastShown > 10000)) {
			m = lastMarks;   // again: into or out of a cave, and the cave tiles around you change as you walk
		}
		if (m != null && listener != null) {
			pendingMarks = null;
			markers.show(listener, world, m);
			lastMarks = m;
			lastShown = now;
		}
	}

	/** nothing new for clearAfterMinutes: the search is over, take the readings and markers away */
	private static void autoClear() {
		if (clearAfterMinutes <= 0 || lastReadingAt == 0) return;
		if (System.currentTimeMillis() - lastReadingAt < clearAfterMinutes * 60000L) return;
		lastReadingAt = 0;
		synchronized (search) {
			if (search.readings.isEmpty()) return;
			search.clear();
			refreshMarkers();
		}
		event("readings and markers cleared : no reading for " + clearAfterMinutes + " minutes.");
	}

	// ------------------------------------------------------------------ console

	@Override
	public boolean handleInput(String string, Boolean silent) {
		if (string == null) return false;
		String[] a = string.trim().split("\\s+");
		if (a.length == 0 || !"divine".equalsIgnoreCase(a[0])) return false;
		String cmd = a.length > 1 ? a[1].toLowerCase() : "";
		synchronized (search) {
			switch (cmd) {
			case "reset":
			case "clear":
				search.clear();
				lastReadingAt = 0;
				refreshMarkers();
				console("readings and markers cleared, start a new search.");
				break;
			case "undo":
				if (search.undo()) {
					console("last reading removed, " + search.readings.size() + " left.");
					if (!search.readings.isEmpty()) report(search.readings.get(search.readings.size() - 1));
				} else {
					console("there are no readings.");
				}
				refreshMarkers();
				break;
			case "range":
				if (a.length > 2) {
					range = clampRange(intOf(a[2], range));
					console("faint tugs now count as 5-" + range + " tiles (for new readings).");
				} else {
					console("faint tugs count as 5-" + range + " tiles. Use 'divine range <9-12>' for your pendulum's material.");
				}
				break;
			case "show":
				show = a.length < 3 || !"off".equalsIgnoreCase(a[2]);
				refreshMarkers();
				console("markers " + (show ? "shown" : "hidden") + ".");
				break;
			case "list":
				list();
				break;
			case "test":
				if (testTiles != null) {
					testTiles = null;
					console("test markers removed.");
				} else if (world != null) {
					PlayerPosition pos = world.getPlayer().getPos();
					List<int[]> l = new ArrayList<>();
					for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) l.add(new int[] { pos.getTileX() + dx, pos.getTileY() + dy });
					testTiles = l;
					console("test : a deed marker on each of the 9 tiles around you. 'divine test' again removes them.");
				}
				refreshMarkers();
				break;
			case "debug":
				debug();
				break;
			default:
				status();
				console("commands : divine, divine list, divine undo, divine reset (or clear), divine range <9-12>, divine show on|off, divine test, divine debug. Readings clear themselves "
						+ (clearAfterMinutes > 0 ? clearAfterMinutes + " minutes after the last one." : "never (clearAfterMinutes=0)."));
			}
		}
		return true;
	}

	private static void debug() {
		console("debug : markers " + (show ? "on" : "off") + ", " + markers.count() + " shown (" + markers.lastSurface + " surface, "
				+ markers.lastCave + " cave, " + markers.lastCaveSkipped + " with no cave there), game ticks " + tickCalls
				+ ", message handler " + (listener != null ? "found" : "not found yet") + ", last error : " + lastError);
		if (world != null) {
			PlayerPosition pos = world.getPlayer().getPos();
			console("debug : you are on tile " + pos.getTileX() + ", " + pos.getTileY() + ", layer " + pos.getLayer()
					+ ", position " + pos.getX() + ", " + pos.getY() + ", height " + pos.getH() + " m");
			com.wurmonline.client.game.CaveDataBuffer cb = world.getCaveBuffer();
			console("debug : cave here : floor " + cb.getRawFloor(pos.getTileX(), pos.getTileY()) + " (-100 = no cave data), tile "
					+ cb.getTileType(pos.getTileX(), pos.getTileY()) + ", cave floor height for markers "
					+ Markers.caveHeight(world, pos.getTileX(), pos.getTileY(), pos.getTileX(), pos.getTileY()));
		}
	}

	private static void status() {
		if (search.readings.isEmpty()) {
			console("no readings yet. Use a pendulum : each answer is added here.");
			return;
		}
		report(search.readings.get(search.readings.size() - 1));
	}

	private static void list() {
		for (int i = 0; i < search.readings.size(); i++) {
			Search.Reading r = search.readings.get(i);
			console("reading " + (i + 1) + " at " + r.x + ", " + r.y + " : " + r.distance() + " (" + r.what + ")");
		}
		List<int[]> l = search.bestSorted();
		StringBuilder sb = new StringBuilder();
		int shown = 0;
		for (int[] t : l) {
			if (shown == 60) { sb.append(" ..."); break; }
			if (sb.length() > 0) sb.append("; ");
			sb.append(t[0]).append(",").append(t[1]);
			shown++;
		}
		console(l.size() + (l.size() == 1 ? " tile" : " tiles") + " : " + sb);
	}

	@Override
	public String getVersion() {
		return VERSION;
	}
}
