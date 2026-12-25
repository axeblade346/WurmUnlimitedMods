package axeblade.wurm.assistedcrafting;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.gotti.wurmunlimited.modloader.classhooks.HookManager;
import org.gotti.wurmunlimited.modloader.interfaces.Configurable;
import org.gotti.wurmunlimited.modloader.interfaces.Initable;
import org.gotti.wurmunlimited.modloader.interfaces.WurmClientMod;
import org.gotti.wurmunlimited.modsupport.console.ConsoleListener;
import org.gotti.wurmunlimited.modsupport.console.ModConsole;

import com.wurmonline.client.game.inventory.InventoryMetaItem;
import com.wurmonline.client.renderer.gui.AssistedCraftingAccess;
import com.wurmonline.client.renderer.gui.CreationFrame;
import com.wurmonline.client.renderer.gui.CreationWindow;
import com.wurmonline.client.renderer.gui.HeadsUpDisplay;

/**
 * Assisted Continue Crafting: while the crafting window is open with an unfinished item in one slot and the other
 * slot empty, it puts the next component the unfinished item needs from your inventory into the empty slot, the
 * same way the game's "add to crafting window" keybind does. It never clicks Continue or Create, never repeats an
 * action, and never takes components from containers outside your inventory or from the ground: you still start every
 * action. The unfinished item itself may be in your inventory or on the ground (a guard tower, forge or ship).
 */
public class AssistedCraftingMod implements WurmClientMod, Initable, Configurable, ConsoleListener {

	static final String VERSION = "1.4.1";
	static final String NAME = "Assisted Continue Crafting ( V#: " + VERSION + " )";
	private static final Logger logger = Logger.getLogger(AssistedCraftingMod.class.getName());

	/** the least time between checks */
	static final int MIN_SECONDS = 3;
	static final int MAX_ITEMS = 100;

	private static boolean enabled = true;
	private static int seconds = 5;
	private static int itemsPerFill = 100;
	private static boolean announce = true;
	/** also use rare, supreme and fantastic items, after all the normal ones */
	private static boolean useRare = false;
	/** components to leave the last one of to the player (lower case), or "all" */
	private static final Set<String> leaveOne = new LinkedHashSet<>();

	private static HeadsUpDisplay hud;
	private static AssistedCraftingMod instance;
	private static volatile String lastMessage = "";
	private static long lastCheck = 0;
	private static String lastError = "none";
	private static boolean errorShown = false;
	private static String lastMissing = null;

	@Override
	public void configure(Properties p) {
		enabled = !"false".equalsIgnoreCase(p.getProperty("enabled", "true").trim());
		seconds = Math.max(MIN_SECONDS, intOf(p.getProperty("checkSeconds"), 5));
		itemsPerFill = Math.max(1, Math.min(MAX_ITEMS, intOf(p.getProperty("itemsPerFill"), 100)));
		announce = !"false".equalsIgnoreCase(p.getProperty("consoleMessages", "true").trim());
		useRare = "true".equalsIgnoreCase(p.getProperty("useRare", "false").trim());
		setLeaveOne(p.getProperty("leaveOne", ""));
		logger.info(NAME + " : " + (enabled ? "on" : "off") + ", every " + seconds + " s, up to " + itemsPerFill + " items");
	}

	private static int intOf(String s, int def) {
		try { return s == null ? def : Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return def; }
	}

	@Override
	public void init() {
		HookManager hm = HookManager.getInstance();
		hm.registerHook("com.wurmonline.client.renderer.gui.HeadsUpDisplay", "init", "(II)V", () -> (proxy, method, args) -> {
			Object r = method.invoke(proxy, args);
			hud = (HeadsUpDisplay) proxy;
			try {   // the settings window, in the game's Options menu
				com.wurmonline.client.renderer.gui.AssistedCraftingWindow.attach(proxy);
			} catch (Throwable t) {
				logger.log(Level.WARNING, NAME + " : could not add the settings window", t);
			}
			return r;
		});
		hm.registerHook("com.wurmonline.client.renderer.gui.HeadsUpDisplay", "gameTick", "()V", () -> (proxy, method, args) -> {
			Object r = method.invoke(proxy, args);
			long now = System.currentTimeMillis();
			if (enabled && now - lastCheck >= seconds * 1000L) {
				lastCheck = now;
				try {
					check();
				} catch (Throwable t) {
					lastError = t.toString();
					logger.log(Level.WARNING, NAME + " : " + lastError, t);
					if (!errorShown) {
						errorShown = true;
						console("stopped working : " + lastError + ". Please send this line to Axeblade.");
					}
				}
			}
			return r;
		});
		instance = this;
		ModConsole.addConsoleListener(this);
	}

	// ------------------------------------------------------------------ the check

	private static void check() throws Exception {
		if (hud == null) return;
		CreationWindow w = hud.getCreationWindow();
		if (w == null || !AssistedCraftingAccess.isOpen(hud, w)) return;          // only with the window open
		CreationFrame source = AssistedCraftingAccess.source(w), target = AssistedCraftingAccess.target(w);
		if (source == null || target == null) return;
		boolean sourceUnfinished = source.itemSize() > 0 && source.isItemUnfinished();
		boolean targetUnfinished = target.itemSize() > 0 && target.isItemUnfinished();
		if (sourceUnfinished == targetUnfinished) return;                          // exactly one unfinished item
		CreationFrame unfinished = sourceUnfinished ? source : target;
		CreationFrame other = sourceUnfinished ? target : source;
		if (other.itemSize() > 0 || other.getGroundItemId() != -1L) return;       // never replace what is there
		if (unfinished.getGroundItemId() != -1L && unfinished.isStructure()) return; // unfinished items on the ground
		                                                                           // (guard tower, forge, knarr) are fine;
		                                                                           // planned fences, walls, floors are not

		List<AssistedCraftingAccess.Needed> needed = AssistedCraftingAccess.needed(w);
		if (needed.isEmpty()) return;
		InventoryMetaItem root = AssistedCraftingAccess.inventoryRoot(w);
		if (root == null) return;
		Set<Long> skip = new HashSet<>();
		skip.add(unfinished.getFirstItemId());

		String keptForLast = null;
		for (AssistedCraftingAccess.Needed n : needed) {
			if (n.group.toLowerCase().contains("optional")) continue;              // only what it must have
			boolean leave = leavesOne(n.name);
			int need = n.count - (leave ? 1 : 0);                                  // the last one is left to you
			if (need <= 0) continue;                                               // only that one left: next component
			List<InventoryMetaItem> found = find(root, n.name, skip);
			List<InventoryMetaItem> normal = new ArrayList<>(), rare = new ArrayList<>();
			for (InventoryMetaItem it : found) (it.getRarity() == 0 ? normal : rare).add(it);
			int rareUse = useRare ? Math.min(rare.size(), need) : 0;
			int normalLimit = need - rareUse;                                      // room kept for the rare ones
			List<InventoryMetaItem> use;
			int count;
			if (normalLimit > 0) {
				if (normal.isEmpty()) {
					if (rareUse > 0 && keptForLast == null) keptForLast = n.name;
					continue;
				}
				use = normal;
				count = Math.min(Math.min(itemsPerFill, normalLimit), normal.size());
			} else if (rareUse > 0) {                                              // only the rare ones are left to add
				rare.sort(Comparator.comparingInt(InventoryMetaItem::getRarity)); // rare, then supreme, then fantastic
				use = rare;
				count = Math.min(itemsPerFill, rareUse);
			} else {
				continue;
			}
			AssistedCraftingAccess.add(w, use.get(0));                             // the game's keybind path
			CreationFrame filled = other;
			for (int i = 1; i < count; i++) filled.addItem(use.get(i));
			lastMissing = null;
			if (announce) {
				console("put " + count + " " + (use == rare ? "rare/supreme/fantastic " : "") + n.name
						+ " in the crafting window (" + n.count + " still needed" + (leave ? ", the last one is left to you" : "")
						+ (use == normal && rareUse > 0 ? ", " + rareUse + " rarity ones kept for last" : "")
						+ ", " + found.size() + " in your inventory).");
			}
			return;
		}
		if (keptForLast != null) {
			if (!("rare:" + keptForLast).equals(lastMissing)) {
				lastMissing = "rare:" + keptForLast;
				if (announce) console("no more normal " + keptForLast + " in your inventory; your rarity ones are kept for last.");
			}
			return;
		}
		String first = needed.get(0).name;
		if (!first.equals(lastMissing)) {
			lastMissing = first;
			if (announce) console("no " + first + " in your inventory for the unfinished item.");
		}
	}

	/** matching items in your inventory: the exact name first, then a close one. In the order root inventory,
	 *  then containers in it, then containers in those. Rare ones are left out unless useRare is on. */
	private static List<InventoryMetaItem> find(InventoryMetaItem root, String name, Set<Long> skip) {
		List<InventoryMetaItem> all = new ArrayList<>();
		List<Integer> depth = new ArrayList<>();
		collect(root, all, depth, 0);
		List<Integer> order = new ArrayList<>();
		for (int i = 0; i < all.size(); i++) order.add(i);
		order.sort(Comparator.comparingInt(depth::get));                         // stable: keeps the window order
		List<InventoryMetaItem> exact = new ArrayList<>(), close = new ArrayList<>();
		String n = name.trim().toLowerCase();
		for (int i : order) {
			InventoryMetaItem it = all.get(i);
			if (skip.contains(it.getId()) || it.isUnfinished()) continue;
			if (it.getChildren() != null && !it.getChildren().isEmpty()) continue;  // not a bag or a group
			if (it.getRarity() != 0 && !useRare) continue;                         // rarity is the item's own, not its name
			String base = it.getBaseName() == null ? "" : it.getBaseName().trim().toLowerCase();
			String shown = it.getDisplayName() == null ? "" : it.getDisplayName().trim().toLowerCase();
			if (base.equals(n) || shown.equals(n)) exact.add(it);
			else if (!base.isEmpty() && (base.endsWith(" " + n) || n.endsWith(" " + base))) close.add(it);
		}
		return exact.isEmpty() ? close : exact;
	}

	private static void collect(InventoryMetaItem item, List<InventoryMetaItem> out, List<Integer> depths, int depth) {
		if (item == null || depth > 6 || item.getChildren() == null) return;
		for (InventoryMetaItem c : new ArrayList<>(item.getChildren())) {
			out.add(c);
			depths.add(depth);
			collect(c, out, depths, depth + 1);
		}
	}

	private static boolean leavesOne(String component) {
		if (leaveOne.contains("all")) return true;
		String n = component.trim().toLowerCase();
		for (String l : leaveOne) {                                                // "peg" also matches "pegs"
			if (n.equals(l) || n.equals(l + "s") || l.equals(n + "s") || n.endsWith(" " + l) || l.endsWith(" " + n)) return true;
		}
		return false;
	}

	private static void setLeaveOne(String list) {
		leaveOne.clear();
		if (list == null) return;
		for (String x : list.split(",")) {
			String t = x.trim().toLowerCase();
			if (!t.isEmpty() && !t.equals("none")) leaveOne.add(t);
		}
	}

	/** keeps a setting in mods/assistedcrafting.properties (the other lines and comments stay as they are) */
	private static boolean saveSetting(String key, String value) {
		try {
			File f = new File("mods", "assistedcrafting.properties");
			if (!f.isFile()) return false;
			List<String> lines = new ArrayList<>(Files.readAllLines(f.toPath(), StandardCharsets.UTF_8));
			boolean done = false;
			for (int i = 0; i < lines.size(); i++) {
				if (lines.get(i).trim().startsWith(key + "=")) { lines.set(i, key + "=" + value); done = true; }
			}
			if (!done) lines.add(key + "=" + value);
			Files.write(f.toPath(), lines, StandardCharsets.UTF_8);
			return true;
		} catch (Exception e) {
			return false;
		}
	}

	// ------------------------------------------------------------------ messages and console

	private static void console(String s) {
		lastMessage = s;
		if (hud != null) hud.consoleOutput(NAME + " : " + s);
	}

	@Override
	public boolean handleInput(String string, Boolean silent) {
		if (string == null) return false;
		String[] a = string.trim().split("\\s+");
		if (a.length == 0 || !"assist".equalsIgnoreCase(a[0])) return false;
		String cmd = a.length > 1 ? a[1].toLowerCase() : "";
		switch (cmd) {
		case "on":
			enabled = true;
			saveSetting("enabled", "true");
			console("on : every " + seconds + " seconds, up to " + itemsPerFill + " items.");
			break;
		case "off":
			enabled = false;
			saveSetting("enabled", "false");
			console("off.");
			break;
		case "items":
			if (a.length > 2) {
				itemsPerFill = Math.max(1, Math.min(MAX_ITEMS, intOf(a[2], itemsPerFill)));
				saveSetting("itemsPerFill", String.valueOf(itemsPerFill));
			}
			console("puts up to " + itemsPerFill + " items in the slot each time (1-" + MAX_ITEMS + ").");
			break;
		case "every":
			if (a.length > 2) {
				seconds = Math.max(MIN_SECONDS, intOf(a[2], seconds));
				saveSetting("checkSeconds", String.valueOf(seconds));
			}
			console("checks every " + seconds + " seconds (" + MIN_SECONDS + " at least).");
			break;
		case "rare":
			if (a.length > 2) {
				useRare = "on".equalsIgnoreCase(a[2]);
				saved(saveSetting("useRare", String.valueOf(useRare)), "useRare");
			}
			console("rare, supreme and fantastic items : " + (useRare ? "used, after all the normal ones" : "not used") + ".");
			break;
		case "messages":
			if (a.length > 2) {
				announce = "on".equalsIgnoreCase(a[2]);
				saveSetting("consoleMessages", String.valueOf(announce));
			}
			lastMessage = "console messages : " + (announce ? "on" : "off");
			if (hud != null) hud.consoleOutput(NAME + " : " + lastMessage);
			break;
		case "leaveset": {   // the whole list at once (the settings window): comma separated, "all" or nothing
			String rest = string.trim().length() > 15 ? string.trim().substring(string.trim().toLowerCase().indexOf("leaveset") + 8).trim() : "";
			setLeaveOne(rest);
			saved(saveSetting("leaveOne", String.join(",", leaveOne)), "leaveOne");
			console("last one left to you : " + (leaveOne.isEmpty() ? "none" : String.join(", ", leaveOne)) + ".");
			break;
		}
		case "leave":
			if (a.length > 2) {
				String rest = string.trim().substring(string.trim().toLowerCase().indexOf("leave") + 5).trim().toLowerCase();
				if (rest.equals("none")) leaveOne.clear();
				else if (leaveOne.contains(rest)) leaveOne.remove(rest);
				else leaveOne.add(rest);
				saved(saveSetting("leaveOne", String.join(",", leaveOne)), "leaveOne");
			}
			console("last one left to you : " + (leaveOne.isEmpty() ? "none" : String.join(", ", leaveOne)) + ".");
			break;
		default:
			console((enabled ? "on" : "off") + ", every " + seconds + " s, up to " + itemsPerFill + " items, last error : " + lastError);
			console("rarity items : " + (useRare ? "on" : "off") + ", last one left to you : " + (leaveOne.isEmpty() ? "none" : String.join(", ", leaveOne)));
			console("commands : assist on|off, assist items <1-" + MAX_ITEMS + ">, assist every <seconds, " + MIN_SECONDS + " or more>,"
					+ " assist rare on|off, assist leave <component>|all|none, assist messages on|off");
		}
		return true;
	}

	// ------------------------------------------------------------------ for the settings window
	public static boolean uiOn() { return enabled; }
	public static int uiItems() { return itemsPerFill; }
	public static int uiSeconds() { return seconds; }
	public static boolean uiRare() { return useRare; }
	public static boolean uiMessages() { return announce; }
	public static String uiLeave() { return String.join(", ", leaveOne); }
	public static String uiLastMessage() { return lastMessage; }
	public static void uiCommand(String line) { if (instance != null) instance.handleInput(line, Boolean.FALSE); }

	private static void saved(boolean ok, String key) {
		if (!ok) console("could not save it; set " + key + " in mods/assistedcrafting.properties.");
	}

	@Override
	public String getVersion() {
		return VERSION;
	}
}
