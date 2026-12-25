/*
 * Waypoint Beam - a client mod for Wurm Unlimited.
 *
 * Original mod maker: Meredit (Locath on Discord), who plays Delulu on Sklotopolis Infinity 6.
 * Meredit wrote the original Waypoint Beam 1.0 (the waypoint console command and the beam on a tile).
 * Version 2.0 to 2.4 changes by Axeblade (axeblade346 on the Sklotopolis forums): the options window,
 * the Altar of Three / Bone Altar / custom colour beams, the direction arrow, navigation and saved places.
 */
package net.encode.waypointbeam;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Where the water is on the whole map, from the server's web map picture (mapdump-flat.png next to the
 * server's deeds.json, see WebMap; one pixel per tile, water drawn blue). Used for the land the game
 * has not sent you yet; near you the ground heights say where the water is.
 */
final class WaterMap {

    final int size;          // pixels per side
    final float scale;       // pixels per tile
    private final BitSet water;

    private static final Map<String, WaterMap> cache = new HashMap<>();
    private static final Set<String> loading = new HashSet<>();
    private static final Set<String> old = new HashSet<>();       // loaded, to be read again: used until the new one is there
    private static volatile String status = "no water map loaded yet";

    static String status() { return status; }

    WaterMap(BufferedImage img, int worldSize) {
        size = img.getWidth();
        scale = worldSize > 0 ? size / (float) worldSize : 1f;
        water = new BitSet(size * img.getHeight());
        int[] row = new int[size];
        for (int y = 0; y < img.getHeight(); y++) {
            img.getRGB(0, y, size, 1, row, 0, size);
            for (int x = 0; x < size; x++) if (isWaterColour(row[x])) water.set(y * size + x);
        }
    }

    /** the web map draws water in blues: blue well above red and green */
    static boolean isWaterColour(int rgb) {
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        return b > r + 25 && b > g + 25;
    }

    boolean isWater(int tx, int ty) {
        int x = (int) (tx * scale), y = (int) (ty * scale);
        if (x < 0 || y < 0 || x >= size || y >= size) return false;
        return water.get(y * size + x);
    }

    int waterTiles() { return water.cardinality(); }

    /** the water map of this server, or null while it loads (or when none is known) */
    static WaterMap forServer(String server, String overrideUrl, int worldSize) {
        if (server == null || server.isEmpty()) { status = "water map : server not known yet "; return null; }
        synchronized (cache) {
            if (loading.contains(server)) return cache.get(server);
            if (cache.containsKey(server) && !old.contains(server)) return cache.get(server);
            loading.add(server);
        }
        String url = overrideUrl;
        if ((url == null || url.isEmpty()) && WebMap.folder(server) == null) {
            if (server.contains("Infinity")) { synchronized (cache) { loading.remove(server); return cache.get(server); } }   // still finding Infinity's folder
            status = "water map : none known for " + server + " (add webMap." + server.replace(' ', '_') + "=https://.../unlimited/<n>/ or mapImage." + server.replace(' ', '_') + "= to WaypointBeam.properties)";
            synchronized (cache) { cache.put(server, null); loading.remove(server); }
            return null;
        }
        final String own = url;
        status = "water map : loading for " + server;
        Thread t = new Thread(() -> {
            WaterMap w = null;
            String address = own;
            try {
                BufferedImage img = WebMap.picture(server, own, worldSize);
                w = new WaterMap(img, worldSize);
                synchronized (cache) { cache.put(server, w); }      // boats and shores need no slopes: they may be planned already
                status = "water map : " + w.size + " x " + w.size + " for " + server;
                if (Nav.farSlopes) SlopeMap.make(server, img, worldSize, w);
            } catch (Throwable e) {
                status = "water map : could not load for " + server + " (" + e.getMessage() + ")";
                Waypoints.logger.warning("water map " + address + " : " + e);
            }
            synchronized (cache) { if (w != null || !old.contains(server)) cache.put(server, w); old.remove(server); loading.remove(server); }
        }, "waypointbeam-watermap");
        t.setDaemon(true);
        t.start();
        synchronized (cache) { return cache.get(server); }
    }

    /** read it again, keeping the loaded one until then */
    static void recheck() { synchronized (cache) { cache.values().removeIf(java.util.Objects::isNull); old.addAll(cache.keySet()); } }

    static void reload() { SlopeMap.reload(); synchronized (cache) { cache.clear(); old.clear(); } status = "water map : reloading"; }
}
