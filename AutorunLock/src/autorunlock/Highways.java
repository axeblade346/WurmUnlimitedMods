/*
 * Autorun Lock - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 * The web map reading is the same as in Waypoint Beam 2.1's navigation (also by Axeblade).
 */
package autorunlock;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The server's highways, read by this mod itself from the Sklotopolis web map (no other mod needed):
 * the game says which server you are on, and https://web.game.sklotopolis.com/unlimited/<n>/highways.json has
 * var highways; highways =[{"startX":201,"startY":1152,"endX":201,"endY":1376,"type":"2"}, ...];
 * Each entry is a straight piece between two highway markers (catseyes / waystones), in tiles.
 *
 * Built in, as on the web map: unlimited/1 Login, 2 Liberty, 3 Novus, 4 Caza, then Old Infinity and Infinity,
 * which move up a folder each time a new Infinity opens: the newest folder with a deeds.json is Infinity.
 * Others or changes: webMap.<Server_name>=https://.../unlimited/<n>/ in autorunlock.properties.
 */
final class Highways {

    static final String BASE = "https://web.game.sklotopolis.com/unlimited/";
    private static final String AGENT = "WurmUnlimited-AutorunLock";

    static long key(int x, int y) { return ((long) x << 32) ^ (y & 0xffffffffL); }

    /** each piece: startX, startY, endX, endY (tiles) */
    final int[][] pieces;
    final String server;

    private Highways(String server, List<int[]> segs) {
        this.server = server;
        this.pieces = segs.toArray(new int[0][]);
    }

    /**
     * The nearest highway tile to (x, y) (tiles, with fractions): {tileX, tileY, distance x 100}, or null.
     * The closest point of each piece, rounded to its tile; a few thousand pieces, so quick enough per tile walked.
     */
    int[] nearest(float x, float y) {
        double best = Double.MAX_VALUE;
        int bx = 0, by = 0;
        for (int[] p : pieces) {
            double ax = p[0] + 0.5, ay = p[1] + 0.5, dx = p[2] - p[0], dy = p[3] - p[1];
            double len2 = dx * dx + dy * dy;
            double t = len2 == 0 ? 0 : ((x - ax) * dx + (y - ay) * dy) / len2;
            t = Math.max(0, Math.min(1, t));
            double cx = ax + t * dx, cy = ay + t * dy;
            double d = Math.hypot(x - cx, y - cy);
            if (d < best) {
                best = d;
                // the tile the closest point is on (pieces run between tile centres, so round along the piece)
                double tx = p[0] + t * dx, ty = p[1] + t * dy;
                bx = (int) Math.round(tx);
                by = (int) Math.round(ty);
            }
        }
        if (best == Double.MAX_VALUE) return null;
        double d = Math.hypot(x - (bx + 0.5), y - (by + 0.5));
        return new int[]{bx, by, (int) Math.round(d * 100)};
    }

    // ------------------------------------------------------------------ web map folders
    private static final Map<String, String> folders = new LinkedHashMap<>();
    private static final Map<String, String> own = new LinkedHashMap<>();
    private static volatile boolean infinityChecked, infinityChecking;

    static {
        folders.put("Login", BASE + "1/");
        folders.put("Liberty", BASE + "2/");
        folders.put("Novus", BASE + "3/");
        folders.put("Caza", BASE + "4/");
        folders.put("Old Infinity", BASE + "5/");
        folders.put("Infinity", BASE + "6/");
    }

    static void setOwnFolders(Map<String, String> m) {
        synchronized (folders) {
            own.clear();
            for (Map.Entry<String, String> e : m.entrySet()) {
                String v = e.getValue().trim();
                if (v.isEmpty()) continue;
                if (v.endsWith("highways.json")) v = v.substring(0, v.length() - "highways.json".length());
                if (v.endsWith("deeds.json")) v = v.substring(0, v.length() - "deeds.json".length());
                if (!v.endsWith("/")) v += "/";
                own.put(e.getKey(), v);
            }
        }
    }

    /** the server's web map folder, or null (not known, or Infinity's folder is still being looked up) */
    static String folder(String server) {
        if (server == null || server.isEmpty()) return null;
        synchronized (folders) { if (own.containsKey(server)) return own.get(server); }
        if (server.contains("Infinity") && !infinityChecked) { checkInfinity(); return null; }
        synchronized (folders) { return folders.get(server); }
    }

    /** a new Infinity gets the next unlimited/<n>/ folder and the old one becomes Old Infinity */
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
        }, "autorunlock-infinity");
        t.setDaemon(true);
        t.start();
    }

    private static boolean exists(String address) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
            c.setConnectTimeout(10000);
            c.setReadTimeout(15000);
            c.setRequestProperty("User-Agent", AGENT);
            c.setRequestProperty("Range", "bytes=0-0");
            int code = c.getResponseCode();
            c.disconnect();
            return code == 200 || code == 206;
        } catch (Exception e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ loading
    private static final Map<String, Highways> cache = new HashMap<>();
    private static final Map<String, Boolean> loading = new HashMap<>();
    private static volatile String status = "highways : not loaded yet";

    static String status() { return status; }

    /** the highways of this server, or null while they load (or when there are none known) */
    static Highways forServer(String server) {
        if (server == null || server.isEmpty()) { status = "highways : server not known yet"; return null; }
        synchronized (cache) {
            if (cache.containsKey(server)) return cache.get(server);
            if (loading.containsKey(server)) return null;
        }
        String f = folder(server);
        if (f == null) {
            if (server.contains("Infinity")) { status = "highways : finding Infinity's web map"; return null; }
            status = "highways : no web map known for " + server + " (add webMap." + server.replace(' ', '_')
                    + "=https://.../unlimited/<n>/ to autorunlock.properties)";
            synchronized (cache) { cache.put(server, null); }
            return null;
        }
        synchronized (cache) { loading.put(server, Boolean.TRUE); }
        final String address = f + "highways.json";
        status = "highways : loading for " + server;
        Thread t = new Thread(() -> {
            Highways h = null;
            try {
                List<int[]> segs = parse(download(address));
                h = new Highways(server, segs);
                status = "highways : " + segs.size() + " pieces for " + server;
            } catch (Throwable e) {
                status = "highways : could not load for " + server + " (" + e.getMessage() + ")";
                AutorunLockMod.logger.warning("highways.json " + address + " : " + e);
            }
            synchronized (cache) { cache.put(server, h); loading.remove(server); }
        }, "autorunlock-highways");
        t.setDaemon(true);
        t.start();
        return null;
    }

    /** forget the loaded highways (Reload in the window) */
    static void reload() {
        synchronized (cache) { cache.clear(); }
        infinityChecked = false;
        infinityChecking = false;
        status = "highways : loading again";
    }

    private static final Pattern ENTRY = Pattern.compile("\\{([^}]*)\\}");
    private static final Pattern FIELD = Pattern.compile("\"(startX|startY|endX|endY)\"\\s*:\\s*\"?(-?\\d+)");

    static List<int[]> parse(String text) {
        List<int[]> out = new ArrayList<>();
        Matcher m = ENTRY.matcher(text);
        while (m.find()) {
            int[] s = new int[4];
            int got = 0;
            Matcher f = FIELD.matcher(m.group(1));
            while (f.find()) {
                int v = Integer.parseInt(f.group(2));
                switch (f.group(1)) {
                    case "startX": s[0] = v; got |= 1; break;
                    case "startY": s[1] = v; got |= 2; break;
                    case "endX": s[2] = v; got |= 4; break;
                    default: s[3] = v; got |= 8; break;
                }
            }
            if (got == 15) out.add(s);
        }
        return out;
    }

    static String download(String address) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", AGENT);
        c.setUseCaches(false);
        if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            return new String(b.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
