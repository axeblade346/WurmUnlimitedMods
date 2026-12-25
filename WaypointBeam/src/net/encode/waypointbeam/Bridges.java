/*
 * Waypoint Beam - a client mod for Wurm Unlimited.
 *
 * Original mod maker: Meredit (Locath on Discord), who plays Delulu on Sklotopolis Infinity 6.
 * Meredit wrote the original Waypoint Beam 1.0 (the waypoint console command and the beam on a tile).
 * Version 2.0 to 2.4 changes by Axeblade (axeblade346 on the Sklotopolis forums): the options window,
 * the Altar of Three / Bone Altar / custom colour beams, the direction arrow, navigation and saved places.
 */
package net.encode.waypointbeam;

import com.wurmonline.client.renderer.structures.BridgeData;
import com.wurmonline.client.renderer.structures.BridgePartData;
import com.wurmonline.client.renderer.structures.StructureData;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The bridges near you, as the game knows them (it sends every bridge part in view, with how far it is built).
 * Read on the game's thread when a route is planned, then used by the planner on its own thread.
 * <p>
 * A bridge you may walk over has all its parts finished; you get on and off only at its ends, along it.
 * Its tiles can still be walked under (a road below), but you can not step from the road up onto the bridge
 * in its middle, or down. A highway bridge (from the web map) whose tiles near you have no finished bridge
 * part (not built yet, or fallen apart) is a hole in the highway: the way goes around.
 */
final class Bridges {

    static final class Part {
        final int x, y;
        final long bridge;
        final boolean done;
        final float height;      // the deck in metres, in the middle of the tile (NaN if not known)
        Part(int x, int y, long bridge, boolean done, float height) { this.x = x; this.y = y; this.bridge = bridge; this.done = done; this.height = height; }
    }

    static final class Bridge {
        final long id;
        final List<Part> parts = new ArrayList<>();
        boolean finished = true;
        int axis;                // 1 east-west, 2 north-south, 0 one tile (either way)
        Bridge(long id) { this.id = id; }
    }

    final Map<Long, Part> parts = new HashMap<>();
    final Map<Long, Bridge> bridges = new HashMap<>();
    final int px, py;            // where you were when this was read
    static final int RANGE = 40; // tiles around you whose bridges are trusted to be known

    private Bridges(int px, int py) { this.px = px; this.py = py; }

    private static Field partsField;

    /** on the game's thread */
    static Bridges of(StructureData[] all, int px, int py) {
        Bridges b = new Bridges(px, py);
        if (all == null) return b;
        for (StructureData d : all) {
            try {
                if (d instanceof BridgePartData) b.add((BridgePartData) d, null);
                else if (d instanceof BridgeData) {
                    BridgeData bd = (BridgeData) d;
                    if (partsField == null) { partsField = BridgeData.class.getDeclaredField("bridgeParts"); partsField.setAccessible(true); }
                    Object m = partsField.get(bd);
                    if (m instanceof Map) {
                        boolean fin = bd.isFinished();
                        for (Object p : new ArrayList<>(((Map<?, ?>) m).values())) if (p instanceof BridgePartData) b.add((BridgePartData) p, fin);
                    }
                }
            } catch (Throwable ignored) {
                // a bridge being changed right now
            }
        }
        b.finish();
        return b;
    }

    /** for tests: bridges made by hand (put, then finish) */
    static Bridges empty(int px, int py) { return new Bridges(px, py); }

    void put(int x, int y, long id, boolean done, float h) {
        Part part = new Part(x, y, id, done, h);
        parts.put(Highways.key(x, y), part);
        Bridge br = bridges.computeIfAbsent(id, Bridge::new);
        br.parts.add(part);
        if (!done) br.finished = false;
    }

    void finish() {
        for (Bridge br : bridges.values()) {
            int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
            for (Part p : br.parts) { minX = Math.min(minX, p.x); maxX = Math.max(maxX, p.x); minY = Math.min(minY, p.y); maxY = Math.max(maxY, p.y); }
            br.axis = maxX > minX && maxY == minY ? 1 : maxY > minY && maxX == minX ? 2 : maxX > minX ? (maxX - minX >= maxY - minY ? 1 : 2) : 0;
        }
    }

    private void add(BridgePartData p, Boolean bridgeFinished) {
        if (p.getLayer() != 0) return;
        int x = p.getTileX(), y = p.getTileY();
        float h;
        try { h = p.getBridgeInterpolatedHeight(x * 4f + 2f, y * 4f + 2f); } catch (Throwable t) { h = Float.NaN; }
        boolean done;
        try { done = p.isCompleted(); } catch (Throwable t) { done = false; }
        Part part = new Part(x, y, p.getBridgeId(), done, h);
        parts.put(Highways.key(x, y), part);
        Bridge br = bridges.computeIfAbsent(part.bridge, Bridge::new);
        br.parts.add(part);
        if (!done || Boolean.FALSE.equals(bridgeFinished)) br.finished = false;
    }

    int count() { return bridges.size(); }

    int finishedCount() { int n = 0; for (Bridge b : bridges.values()) if (b.finished) n++; return n; }

    /** a finished bridge part is on this tile (the rest of its bridge may still have sections missing) */
    Part deck(int x, int y) {
        Part p = parts.get(Highways.key(x, y));
        return p != null && p.done ? p : null;
    }

    /** the bridge has parts that are not finished (being built, or fallen apart) */
    boolean missingSections(long bridge) {
        Bridge b = bridges.get(bridge);
        return b != null && !b.finished;
    }

    /** a step of (dx, dy) runs along this bridge */
    boolean along(Part p, int dx, int dy) {
        if (dx != 0 && dy != 0) return false;
        Bridge b = bridges.get(p.bridge);
        int axis = b == null ? 0 : b.axis;
        return axis == 0 || (axis == 1 && dy == 0) || (axis == 2 && dx == 0);
    }

    boolean near(int x, int y) { return Math.abs(x - px) <= RANGE && Math.abs(y - py) <= RANGE; }

    /** a highway bridge piece with a tile near you that has no finished bridge on it: fallen apart or not built yet */
    boolean broken(Highways hw, int piece) {
        if (hw.segKind[piece] != Tolerant.BRIDGE) return false;
        int a = hw.segA[piece], b = hw.segB[piece];
        int x0 = hw.nx[a], y0 = hw.ny[a], x1 = hw.nx[b], y1 = hw.ny[b];
        List<int[]> t = new ArrayList<>();
        Highways.line(x0, y0, x1, y1, (x, y) -> t.add(new int[]{x, y}));
        for (int i = 1; i < t.size() - 1; i++) {     // the end tiles may be the land the bridge stands on
            int[] c = t.get(i);
            if (near(c[0], c[1]) && deck(c[0], c[1]) == null && !nearDeck(c[0], c[1])) return true;
        }
        return false;
    }

    /** web map lines can be a tile off: a finished deck on this tile or a side neighbour */
    private boolean nearDeck(int x, int y) {
        return deck(x + 1, y) != null || deck(x - 1, y) != null || deck(x, y + 1) != null || deck(x, y - 1) != null;
    }

    static Collection<Part> none() { return new ArrayList<>(); }
}
