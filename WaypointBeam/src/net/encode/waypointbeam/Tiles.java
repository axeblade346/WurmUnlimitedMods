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
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * A web map cut into tiles (as Google-Maps-style map pages show it): an address with {z}, {x} and {y} in it,
 * such as .../tiles-flat/tile_{z}_{x}_{y}.png or .../tiles/{z}/{x}/{y}.jpg. Makers use {z} two ways: a zoom
 * level (0, 1, 2 ...: 2^z tiles a side) or the whole map's size in pixels (1024, 2048, 4096 ...; Sklotopolis).
 * Both are tried; the first zoom whose map has at least one pixel per game tile is put together into one picture.
 * {-y} (tiles counted from the bottom) works too.
 */
final class Tiles {

    private static final int MAX_TILES = 1024;

    private Tiles() { }

    static String url(String template, int z, int x, int y, int n) {
        return template.replace("{z}", String.valueOf(z)).replace("{x}", String.valueOf(x))
                .replace("{-y}", String.valueOf(n - 1 - y)).replace("{y}", String.valueOf(y));
    }

    private static final java.util.regex.Pattern FIRST = java.util.regex.Pattern.compile("^(.*?)(?<![0-9])0([^0-9A-Za-z{}]+)0(?![0-9])(\\.[A-Za-z]+(?:\\?.*)?)$");

    /**
     * a map picture's address as it was set: one full picture, tiles with {x} and {y} in the address, or the address
     * of the first tile (0.0.png, 0-0.png, tile_2048_0_0.png, 0/0.png ...), which becomes {x} and {y}.
     * type: full, tiles or auto (a name that ends in two zeros is the first tile).
     */
    static String template(String address, String type) {
        if (address.contains("{x}") || "full".equals(type)) return address;
        java.util.regex.Matcher m = FIRST.matcher(address);
        if (m.matches()) return m.group(1) + "{x}" + m.group(2) + "{y}" + m.group(3);
        return address;
    }

    /** whether any tile of the map is there (the top left one, at a few zooms) */
    static boolean any(String template) {
        for (int z : new int[]{1024, 2048, 4096, 0, 1, 2}) if (WebMap.exists(url(template, z, 0, 0, z < 100 ? 1 << z : 1))) return true;
        return false;
    }

    /** the whole map as one picture */
    static BufferedImage stitch(String template, int worldSize) throws Exception {
        int ws = worldSize > 0 ? worldSize : 2048;
        if (!template.contains("{z}")) {
            // one zoom only ({x} and {y}, as WurmMapGen's images/{x}-{y}.png): count the tiles across
            BufferedImage t = tile(template, 0, 0, 0, 1);
            if (t == null) throw new Exception("no map tiles found at " + template);
            int n = 1;
            while (n < 32 && WebMap.exists(url(template, 0, n, 0, 1))) n++;
            return join(template, 0, n, t.getWidth());
        }
        // {z} as the map's size in pixels
        Set<Integer> sizes = new LinkedHashSet<>();
        sizes.add(ws);
        sizes.add(ws * 2);
        for (int p = 1024; p <= 16384; p *= 2) sizes.add(p);
        for (int p : sizes) {
            BufferedImage t = tile(template, p, 0, 0, 1);
            if (t == null) continue;
            int n = Math.max(1, (int) Math.ceil(p / (double) t.getWidth()));
            if (p < ws) continue;
            return join(template, p, n, t.getWidth());
        }
        // {z} as a zoom level
        for (int z = 0; z <= 10; z++) {
            int n = 1 << z;
            if (n * n > MAX_TILES) break;
            BufferedImage t = tile(template, z, 0, 0, n);
            if (t == null) continue;
            if (n * t.getWidth() < ws && (2 * n) * (2 * n) <= MAX_TILES && tile(template, z + 1, 0, 0, 2 * n) != null) continue;   // a finer zoom is there
            return join(template, z, n, t.getWidth());
        }
        throw new Exception("no map tiles found at " + template);
    }

    private static BufferedImage join(String template, int z, int n, int tileSize) throws Exception {
        if (n * n > MAX_TILES) throw new Exception("too many map tiles (" + n + " x " + n + ")");
        BufferedImage all = new BufferedImage(n * tileSize, n * tileSize, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = all.createGraphics();
        int got = 0;
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            BufferedImage t = tile(template, z, x, y, n);
            if (t == null) t = tile(template, z, x, y, n);      // once more: a busy server
            if (t == null) continue;
            g.drawImage(t, x * tileSize, y * tileSize, tileSize, tileSize, null);
            got++;
        }
        g.dispose();
        if (got == 0) throw new Exception("no map tiles found at " + template);
        return all;
    }

    private static BufferedImage tile(String template, int z, int x, int y, int n) {
        try {
            return ImageIO.read(new ByteArrayInputStream(WebMap.bytes(url(template, z, x, y, n))));
        } catch (Exception e) {
            return null;
        }
    }
}
