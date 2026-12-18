/*
 * Autorun Lock - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package autorunlock;

import com.wurmonline.client.game.NearTerrainDataBuffer;
import com.wurmonline.client.game.World;
import com.wurmonline.client.plugins.deedexport.DeedExportUtils;
import com.wurmonline.client.renderer.cell.Cell;
import com.wurmonline.client.renderer.structures.BridgeData;
import com.wurmonline.client.renderer.structures.BridgePartData;
import com.wurmonline.client.renderer.structures.StructureData;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The land, bridges and floors near you as the game knows them. Game thread only. */
final class GameLand implements Ahead.Land {

    private final World world;
    private final NearTerrainDataBuffer buf;
    private final Map<Long, List<Ahead.Deck>> decks = new HashMap<>();
    private static Field partsField;

    /** reads the bridge sections within range tiles of (tx, ty), finished or not */
    GameLand(World world, int tx, int ty, int range) {
        this.world = world;
        buf = world.getNearTerrainBuffer();
        StructureData[] all = DeedExportUtils.getStructures(world);
        for (StructureData d : all) {
            if (d instanceof BridgePartData) add((BridgePartData) d, tx, ty, range);
            else if (d instanceof BridgeData) {
                try {
                    if (partsField == null) { Field f = BridgeData.class.getDeclaredField("bridgeParts"); f.setAccessible(true); partsField = f; }
                    for (Object p : ((Map<?, ?>) partsField.get(d)).values()) if (p instanceof BridgePartData) add((BridgePartData) p, tx, ty, range);
                } catch (ReflectiveOperationException e) { throw new IllegalStateException("bridge sections can't be read", e); }
            }
        }
    }

    private void add(BridgePartData p, int tx, int ty, int range) {
        int x = p.getTileX(), y = p.getTileY();
        if (p.getLayer() != 0 || Math.abs(x - tx) > range || Math.abs(y - ty) > range) return;
        boolean ns = p.getDir() == 0 || p.getDir() == 4;
        // the deck at the tile's two ends, as the game works it out (a hair inside, so it stays on this tile)
        float a = p.getBridgeInterpolatedHeight(x * 4f + (ns ? 2f : 0.01f), y * 4f + (ns ? 0.01f : 2f));
        float b = p.getBridgeInterpolatedHeight(x * 4f + (ns ? 2f : 3.99f), y * 4f + (ns ? 3.99f : 2f));
        decks.computeIfAbsent(Highways.key(x, y), k -> new ArrayList<>(1)).add(new Ahead.Deck(p.isCompleted(), ns, a, b));
    }

    @Override
    public float ground(float x, float y) { return Autorun.ground(buf, x, y); }

    @Override
    public Ahead.Deck deck(int tx, int ty, float height) {
        Ahead.Deck best = null;
        List<Ahead.Deck> l = decks.get(Highways.key(tx, ty));
        if (l != null) for (Ahead.Deck d : l)
            if (best == null || Math.abs((d.from + d.to) / 2 - height) < Math.abs((best.from + best.to) / 2 - height)) best = d;
        return best;
    }

    @Override
    public boolean floor(int tx, int ty, float height) {
        Cell c = world.getCellRenderer().findCellFromTile(tx, ty, 0);
        if (c == null) return false;
        int above = Math.round((height - buf.getHeight(tx, ty)) * 10f);   // a floor's height counts from its tile's corner, in dirt
        return c.getFloorAtOffsetRange(tx, ty, above, 15) != null;
    }
}
