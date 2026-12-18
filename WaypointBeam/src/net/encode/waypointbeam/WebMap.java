/*
 * Waypoint Beam - a client mod for Wurm Unlimited.
 *
 * Original mod maker: Meredit (Locath on Discord), who plays Delulu on Sklotopolis Infinity 6.
 * Meredit wrote the original Waypoint Beam 1.0 (the waypoint console command and the beam on a tile).
 * Version 2.0 to 2.3 changes by Axeblade (axeblade346 on the Sklotopolis forums): the options window,
 * the Altar of Three / Bone Altar / custom colour beams, the direction arrow, navigation and saved places.
 */
package net.encode.waypointbeam;

import com.wurmonline.client.game.World;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.HashMap;
import java.util.List;

/**
 * The server's web map, read by this mod itself (the same files the Live map mod reads, no other mod needed):
 * which server you are on (the game says), its folder on the Sklotopolis web map, and its deeds from deeds.json.
 * Highways (highways.json) and water (mapdump-flat.png) come from the same folder.
 *
 * Built in, as on the web map: unlimited/1 Login, 2 Liberty, 3 Novus, 4 Caza, then Old Infinity and Infinity,
 * which move up a folder each time a new Infinity opens: the newest folder with a deeds.json is Infinity.
 * Others or changes: webMap.<Server_name>=https://.../unlimited/<n>/ in WaypointBeam.properties.
 */
final class WebMap {

    static final String BASE = "https://web.game.sklotopolis.com/unlimited/";

    /** server name as the game shows it -> its web map folder (ends with /) */
    private static final Map<String, String> folders = new LinkedHashMap<>();
    private static final Map<String, String> own = new LinkedHashMap<>();   // webMap.<name>= from the settings
    private static volatile boolean infinityChecked, infinityChecking;

    static {
        folders.put("Login", BASE + "1/");
        folders.put("Liberty", BASE + "2/");
        folders.put("Novus", BASE + "3/");
        folders.put("Caza", BASE + "4/");
        folders.put("Old Infinity", BASE + "5/");
        folders.put("Infinity", BASE + "6/");
    }

    private WebMap() { }

    static void setOwnFolders(Map<String, String> m) {
        synchronized (folders) {
            own.clear();
            for (Map.Entry<String, String> e : m.entrySet()) {
                String v = e.getValue().trim();
                if (v.isEmpty()) continue;
                if (v.endsWith("deeds.json")) v = v.substring(0, v.length() - "deeds.json".length());
                if (!v.endsWith("/")) v += "/";
                own.put(e.getKey(), v);
            }
        }
    }

    /** the server you are on, as the game names it, or "" */
    static String server() {
        try {
            World w = org.gotti.wurmunlimited.modsupport.ModClient.getWorld();
            String n = w == null ? null : w.getServerName();
            return n == null ? "" : n.trim();
        } catch (Throwable t) {
            return "";
        }
    }

    /** the server's web map folder, or null (not known, or Infinity's folder is still being looked up) */
    static String folder(String server) {
        if (server == null || server.isEmpty()) return null;
        synchronized (folders) { if (own.containsKey(server)) return own.get(server); }
        if (server.contains("Infinity") && !infinityChecked) { checkInfinity(); return null; }
        synchronized (folders) { return folders.get(server); }
    }

    /** a new Infinity gets the next unlimited/<n>/ folder and the old one becomes Old Infinity: the newest folder is Infinity */
    private static void checkInfinity() {
        if (infinityChecking) return;
        infinityChecking = true;
        Thread t = new Thread(() -> {
            int n = 6;
            for (int k = 7; k <= 20 && exists(BASE + k + "/deeds.json"); k++) n = k;
            synchronized (folders) {
                folders.put("Infinity", BASE + n + "/");
                folders.put("Old Infinity", BASE + (n - 1) + "/");
            }
            infinityChecked = true;
            Waypoints.logger.info("web map: Infinity is unlimited/" + n);
        }, "waypointbeam-infinity");
        t.setDaemon(true);
        t.start();
    }

    // ------------------------------------------------------------------ reading web data or files
    /** a web address (http, https), a file: address or a path on this computer */
    static boolean isFile(String address) {
        String a = address.toLowerCase(java.util.Locale.ROOT);
        return !(a.startsWith("http://") || a.startsWith("https://"));
    }

    static java.io.File file(String address) {
        if (address.toLowerCase(java.util.Locale.ROOT).startsWith("file:")) {
            try { return new java.io.File(new java.net.URI(address)); } catch (Exception e) { return new java.io.File(address.substring(5).replaceFirst("^/+(?=[A-Za-z]:)", "")); }
        }
        java.io.File f = new java.io.File(address);
        if (!f.isAbsolute()) f = new java.io.File("mods/WaypointBeam", address);   // a name alone: in the mod's folder
        return f;
    }

    /** the bytes at a web address or in a file */
    static byte[] bytes(String address) throws Exception {
        if (isFile(address)) return java.nio.file.Files.readAllBytes(file(address).toPath());
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(60000);
        c.setRequestProperty("User-Agent", "WurmUnlimited-WaypointBeam");
        c.setUseCaches(false);
        if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            return b.toByteArray();
        }
    }

    /** the first of these names in the folder that is there, or null */
    static String first(String folder, String... names) {
        for (String n : names) if (exists(folder + n)) return folder + n;
        return null;
    }

    static boolean exists(String address) {
        if (isFile(address)) return file(address).isFile();
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
            c.setConnectTimeout(10000);
            c.setReadTimeout(15000);
            c.setRequestProperty("User-Agent", "WurmUnlimited-WaypointBeam");
            c.setRequestProperty("Range", "bytes=0-0");
            int code = c.getResponseCode();
            c.disconnect();
            return code == 200 || code == 206;
        } catch (Exception e) {
            return false;
        }
    }

    static String download(String address) throws Exception {
        return new String(bytes(address), StandardCharsets.UTF_8);
    }

    // file names other web maps use, tried in this order when only a folder is known
    static final String[] DEED_FILES = {"deeds.json", "deeds.js", "data/deeds.json", "data/villages.json", "villages.json", "deeds.txt"};
    static final String[] HIGHWAY_FILES = {"highways.json", "roads.json", "highways.js", "data/highways.json", "highways.geojson"};
    static final String[] MAP_FILES = {"mapdump-flat.png", "mapdump.png", "map-flat.png", "map.png", "mapdump-flat.jpg", "mapdump.jpg", "map.jpg",
            "images/map_full.png", "images/{x}-{y}.png",
            "tiles-flat/tile_{z}_{x}_{y}.png", "tiles/{z}/{x}/{y}.png", "tiles/{z}/{x}/{y}.jpg"};

    /** where a server's file of this kind is: the setting for it, else the first that is there in the server's web map folder */
    static String locate(String server, String own, String[] names) {
        if (own != null && !own.trim().isEmpty()) return own.trim();
        String f = folder(server);
        if (f == null) return null;
        for (String n : names) {
            if (n.contains("{")) { if (Tiles.any(f + n)) return f + n; continue; }
            if (exists(f + n)) return f + n;
        }
        return f + names[0];   // say what was looked for
    }

    // the map picture of each server, read once and shared by the water map and the roads read from it
    // (held softly: a big map picture is let go when the memory is wanted, and read again if needed)
    private static final Map<String, java.lang.ref.SoftReference<java.awt.image.BufferedImage>> pictures = new HashMap<>();

    static java.awt.image.BufferedImage picture(String server, String own, int worldSize) throws Exception {
        synchronized (pictures) {
            java.lang.ref.SoftReference<java.awt.image.BufferedImage> ref = pictures.get(server);
            java.awt.image.BufferedImage img = ref == null ? null : ref.get();
            if (img != null) return img;
            String address = locate(server, own, MAP_FILES);
            if (address == null) throw new Exception("no web map known");
            img = address.contains("{x}") ? Tiles.stitch(address, worldSize)
                    : javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(bytes(address)));
            if (img == null) throw new Exception("not a picture (png, jpg, gif or bmp): " + address);
            pictures.put(server, new java.lang.ref.SoftReference<>(img));
            return img;
        }
    }

    static void forgetPictures() { synchronized (pictures) { pictures.clear(); } }

    private static volatile Map<String, String> ownDeeds = new HashMap<>();
    static void setOwnDeeds(Map<String, String> m) { ownDeeds = m; }

    // ------------------------------------------------------------------ deeds
    private static volatile byte[] deedMap = new byte[0];   // 0 none, 1 deed, 2 perimeter; deedSize x deedSize
    private static volatile int deedSize;
    private static volatile String deedServer = "";
    private static volatile long deedsAt;
    private static volatile boolean deedsLoading;
    private static volatile String deedStatus = "deeds : not loaded yet";

    static String deedStatus() { return deedStatus; }

    private static volatile List<Places.Place> deedPlaces = new java.util.ArrayList<>();

    /** the deeds of the server you are on, as places to go to */
    static List<Places.Place> deedPlaces() { return deedPlaces; }

    private static List<Places.Place> places(String server, List<Tolerant.DeedPlace> deeds) {
        List<Places.Place> out = new java.util.ArrayList<>();
        for (Tolerant.DeedPlace d : deeds) {
            Places.Place p = new Places.Place();
            p.name = d.name;
            p.server = server;
            p.x = d.x;
            p.y = d.y;
            p.h = Waypoints.GROUND;
            p.beam = "altar";
            p.colour = "";
            p.deed = true;
            out.add(p);
        }
        return out;
    }

    /** each game tick: the deeds of the server you are on (again every 30 minutes: the web map changes) */
    static void keepDeeds(String server) {
        if (server.isEmpty() || deedsLoading) return;
        boolean other = !server.equals(deedServer);
        if (!other && System.currentTimeMillis() - deedsAt < 30 * 60000L) return;
        String f = ownDeeds.containsKey(server) ? "" : folder(server);
        if (f == null) {
            if (other && !server.contains("Infinity")) { deedServer = server; deedsAt = System.currentTimeMillis(); deedMap = new byte[0]; deedSize = 0; deedPlaces = new java.util.ArrayList<>();
                deedStatus = "deeds : no web map known for " + server + " (add webMap." + server.replace(' ', '_') + "= to WaypointBeam.properties)"; }
            return;
        }
        if (other) { deedMap = new byte[0]; deedSize = 0; deedPlaces = new java.util.ArrayList<>(); }
        deedServer = server;
        deedsAt = System.currentTimeMillis();
        deedsLoading = true;
        deedStatus = "deeds : loading for " + server;
        Thread t = new Thread(() -> {
            try {
                String address = locate(server, ownDeeds.get(server), DEED_FILES);
                String text = download(address);
                List<int[]> found = Tolerant.deeds(text);
                List<Places.Place> named = places(server, Tolerant.deedPlaces(text));
                if (found.isEmpty()) throw new Exception("no deeds found in " + address);
                int size = 1024;
                int[][] boxes = found.toArray(new int[0][]);
                int i = boxes.length;
                for (int[] box : boxes) size = Math.max(size, Math.max(box[2], box[3]) + box[4] + 1);
                while (Integer.bitCount(size) != 1) size++;   // the maps are 1024, 2048, 4096 ...
                byte[] m = new byte[size * size];
                for (int k = 0; k < i; k++) {
                    int[] bx = boxes[k];
                    for (int x = Math.max(0, bx[0] - bx[4]); x <= Math.min(size - 1, bx[2] + bx[4]); x++)
                        for (int y = Math.max(0, bx[1] - bx[4]); y <= Math.min(size - 1, bx[3] + bx[4]); y++) {
                            boolean in = x >= bx[0] && x <= bx[2] && y >= bx[1] && y <= bx[3];
                            if (in) m[y * size + x] = 1; else if (m[y * size + x] == 0) m[y * size + x] = 2;
                        }
                }
                if (server.equals(deedServer)) { deedMap = m; deedSize = size; deedPlaces = named; deedStatus = "deeds : " + i + " for " + server; }
            } catch (Throwable e) {
                deedStatus = "deeds : could not load for " + server + " (" + e.getMessage() + ")";
                Waypoints.logger.warning("deeds for " + server + " : " + e);
            } finally {
                deedsLoading = false;
            }
        }, "waypointbeam-deeds");
        t.setDaemon(true);
        t.start();
    }

    /** 0 = no deed, 1 = deed, 2 = perimeter */
    static int deed(int x, int y) {
        byte[] m = deedMap;
        int s = deedSize;
        if (x < 0 || y < 0 || x >= s || y >= s) return 0;
        return m[y * s + x];
    }

    static void reload() { deedsAt = 0; deedServer = ""; forgetPictures(); }
}
