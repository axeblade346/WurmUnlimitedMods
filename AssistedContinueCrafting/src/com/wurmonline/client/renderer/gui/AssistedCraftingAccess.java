package com.wurmonline.client.renderer.gui;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import com.wurmonline.client.game.inventory.InventoryMetaItem;

/**
 * The crafting window's own parts, for Assisted Continue Crafting. Lives in the game's gui package so it can use
 * the window the way the game does: the slots, the "needed" list of an unfinished item, and the game's own
 * "add this item to the crafting window" (the keybind path), which also asks the server for the list again.
 */
public final class AssistedCraftingAccess {

	private static Field fSource, fTarget, fUnfinishedList;

	private AssistedCraftingAccess() {
	}

	/** a component the unfinished item still needs: its name and how many */
	public static final class Needed {
		public final String name;
		public final int count;
		public final String group;

		Needed(String name, int count, String group) {
			this.name = name; this.count = count; this.group = group;
		}
	}

	private static void fields() throws Exception {
		if (fSource != null) return;
		fSource = CreationWindow.class.getDeclaredField("source");
		fTarget = CreationWindow.class.getDeclaredField("target");
		fUnfinishedList = CreationWindow.class.getDeclaredField("unfinishedItemList");
		fSource.setAccessible(true);
		fTarget.setAccessible(true);
		fUnfinishedList.setAccessible(true);
	}

	public static boolean isOpen(HeadsUpDisplay hud, CreationWindow w) {
		return hud.isComponentEnabled(w);
	}

	public static CreationFrame source(CreationWindow w) throws Exception {
		fields();
		return (CreationFrame) fSource.get(w);
	}

	public static CreationFrame target(CreationWindow w) throws Exception {
		fields();
		return (CreationFrame) fTarget.get(w);
	}

	public static InventoryMetaItem inventoryRoot(CreationWindow w) {
		return w.playerInventory == null ? null : w.playerInventory.getRootItem();
	}

	/** what the unfinished item still needs, in the window's order ("" group when not under a heading) */
	@SuppressWarnings("unchecked")
	public static List<Needed> needed(CreationWindow w) throws Exception {
		fields();
		List<Needed> out = new ArrayList<>();
		WurmTreeList<CreationItemTreeLisItem> list = (WurmTreeList<CreationItemTreeLisItem>) fUnfinishedList.get(w);
		if (list == null || list.lines == null) return out;
		for (WTreeListNode<CreationItemTreeLisItem> node : new ArrayList<>(list.lines)) {
			CreationItemTreeLisItem item = node.item;
			if (item == null) continue;
			String chance = item.getChance();
			if (chance == null || chance.isEmpty() || chance.contains("%")) continue;   // headings and creation chances
			int count;
			try { count = Integer.parseInt(chance.trim()); } catch (NumberFormatException e) { continue; }
			if (count <= 0) continue;
			String group = "";
			WTreeListNode<CreationItemTreeLisItem> p = node.getParent();
			if (p != null && p.item != null && p.item.getName() != null) group = p.item.getName();
			out.add(new Needed(item.getName(), count, group));
		}
		return out;
	}

	/** the game's own "add to crafting window" for one item (as the keybind does); it picks the empty slot */
	public static void add(CreationWindow w, InventoryMetaItem item) {
		w.itemDroppedKeyBindSingle(item);
	}
}
