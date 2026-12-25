/*
 * Autorun Lock - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package autorunlock;

import com.wurmonline.client.game.NearTerrainDataBuffer;
import com.wurmonline.client.game.World;
import com.wurmonline.client.plugins.deedexport.DeedExportUtils;
import com.wurmonline.client.renderer.structures.FenceData;
import com.wurmonline.client.renderer.structures.StructureData;
import com.wurmonline.client.renderer.structures.WallData;
import com.wurmonline.mesh.Tiles;

import java.util.HashSet;
import java.util.Set;

/** Thorn bushes, steep ground, deep water, trees, fences and walls near you, for going round. Game thread only. */
final class ThornLand implements Round.Land {

    private final NearTerrainDataBuffer buf;
    private final float maxSlope, wades;
    /** fences and walls as the tile borders they stand on: the north border of (x, y), the west border of (x, y) */
    private final Set<Long> north = new HashSet<>(), west = new HashSet<>();

    /** maxSlope (dirt) and wades (metres): what would stop autorun on the way; infinite = nothing */
    ThornLand(World world, int tx, int ty, int range, float maxSlope, float wades) {
        buf = world.getNearTerrainBuffer();
        this.maxSlope = maxSlope;
        this.wades = wades;
        for (StructureData d : DeedExportUtils.getStructures(world)) {
            if (d == null || d.getLayer() != 0 || d.getHeightOffset() != 0) continue;
            if (Math.abs(d.getTileX() - tx) > range || Math.abs(d.getTileY() - ty) > range) continue;
            if (d instanceof FenceData) {
                FenceData f = (FenceData) d;
                if (f.isComplete() && !FenceData.isAlwaysOpen(f.getType()) && !(f.isGate() && (f.getMayPass() || f.isOpen())))
                    border(f.getTileX(), f.getTileY(), f.getTileXEnd(), f.getTileYEnd());
            } else if (d instanceof WallData) {
                WallData w = (WallData) d;
                if (w.isComplete() && !(w.isGate() && w.getMayPass())) border(w.getTileX(), w.getTileY(), w.getTileXEnd(), w.getTileYEnd());
            }
        }
    }

    private void border(int x0, int y0, int x1, int y1) {
        if (y0 == y1) for (int x = Math.min(x0, x1); x < Math.max(x0, x1); x++) north.add(Highways.key(x, y0));
        else if (x0 == x1) for (int y = Math.min(y0, y1); y < Math.max(y0, y1); y++) west.add(Highways.key(x0, y));
    }

    @Override
    public boolean thorn(int tx, int ty) {
        Tiles.Tile t = Tiles.getTile(buf.getRawType(tx, ty));
        return t == Tiles.Tile.TILE_BUSH_THORN || t == Tiles.Tile.TILE_MYCELIUM_BUSH_THORN || t == Tiles.Tile.TILE_ENCHANTED_BUSH_THORN;
    }

    @Override
    public boolean end(int tx, int ty) { return Autorun.hole(buf, tx, ty); }

    @Override
    public float cost(int tx, int ty) {
        float a = buf.getHeight(tx, ty), b = buf.getHeight(tx + 1, ty), c = buf.getHeight(tx, ty + 1), d = buf.getHeight(tx + 1, ty + 1);
        float cost = 0f;
        float steep = Math.max(Math.max(Math.abs(a - b), Math.abs(c - d)), Math.max(Math.abs(a - c), Math.abs(b - d))) * 10f;
        float low = Math.min(Math.min(a, b), Math.min(c, d));
        if (low >= 0f && steep > maxSlope) cost += 6f;
        if (-low > wades) cost += 8f;
        if (Tiles.isTree(buf.getRawType(tx, ty))) cost += 1.5f;
        return cost;
    }

    @Override
    public boolean wall(int tx, int ty, int dx, int dy) {
        return dx > 0 ? west.contains(Highways.key(tx + 1, ty)) : dx < 0 ? west.contains(Highways.key(tx, ty))
                : dy > 0 ? north.contains(Highways.key(tx, ty + 1)) : north.contains(Highways.key(tx, ty));
    }
}
