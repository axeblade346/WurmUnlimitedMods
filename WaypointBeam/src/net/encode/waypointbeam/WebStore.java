/*
 * Waypoint Beam - a client mod for Wurm Unlimited.
 *
 * Original mod maker: Meredit (Locath on Discord), who plays Delulu on Sklotopolis Infinity 6.
 * Meredit wrote the original Waypoint Beam 1.0 (the waypoint console command and the beam on a tile).
 * Version 2.0 and later changes by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package net.encode.waypointbeam;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Web map files, with a copy of each kept on this computer. A copy younger than the recheck time is used without
 * asking the web map again (also after a new login); an older one is downloaded again; and when the web map is
 * offline, or sends an error page or half a file in place of the real one, the last good copy is used.
 */
final class WebStore {

    interface Check { boolean good(byte[] data); }

    private static final String AGENT = "WurmUnlimited-WaypointBeam";
    private static final long RETRY = 30 * 60000L;          // a web map that was offline is tried again after this long
    private static final long DOWN = 2 * 60000L;            // and not asked for each single file in the meantime

    static volatile Path folder = Paths.get("mods", "WaypointBeam", "webmaps");
    static volatile float hours = 6f;

    private static volatile long asked;                      // Refresh was pressed: copies from before this are old
    private static volatile long checkedAt = System.currentTimeMillis();
    private static volatile long oldest = Long.MAX_VALUE;    // the age of the oldest file in use
    private static volatile long offlineCopy;                // the oldest copy in use because its web map is offline, 0 = none
    private static final Map<String, Long> down = new ConcurrentHashMap<>();    // host -> until when it is not asked

    private WebStore() { }

    /** the copy's place: webmaps/<host>/<path with __ for /> */
    static Path copy(String address) throws IOException {
        URL u = new URL(address);
        String name = u.getFile().replaceFirst("^/+", "").replace("/", "__").replaceAll("[^A-Za-z0-9._-]", "_");
        if (name.isEmpty() || name.matches("[._]+")) name = "index";
        if (name.length() > 120) name = Integer.toHexString(name.hashCode()) + name.substring(name.length() - 100);
        String host = u.getHost().replaceAll("[^A-Za-z0-9.-]", "_") + (u.getPort() > 0 ? "_" + u.getPort() : "");
        return folder.resolve(host).resolve(name);
    }

    private static long age(Path p) {
        try { return Files.isRegularFile(p) ? Files.getLastModifiedTime(p).toMillis() : 0; } catch (IOException e) { return 0; }
    }

    private static boolean fresh(long at) {
        long now = System.currentTimeMillis();
        return at > asked && at <= now + 60000L && now - at < (long) (hours * 3600000L) - 600000L;
    }

    private static boolean isDown(String address) throws IOException {
        Long until = down.get(new URL(address).getHost());
        return until != null && until > System.currentTimeMillis();
    }

    private static void failed(String address) {
        try { down.put(new URL(address).getHost(), System.currentTimeMillis() + DOWN); } catch (IOException ignored) { }
    }

    static byte[] bytes(String address, Check check) throws Exception {
        Path p = copy(address);
        long at = age(p);
        if (at > 0 && fresh(at)) {
            byte[] b = Files.readAllBytes(p);
            if (good(address, b, check)) { oldest = Math.min(oldest, at); return b; }
        }
        Exception why;
        if (isDown(address)) why = new IOException("the web map is offline");
        else {
            try {
                byte[] b = download(address);
                if (!good(address, b, check)) throw new IOException("not the file that was expected (an error page?)");
                save(p, b);
                oldest = Math.min(oldest, System.currentTimeMillis());
                return b;
            } catch (Exception e) { why = e; }
        }
        if (at > 0) {
            byte[] b = Files.readAllBytes(p);
            if (good(address, b, check)) {
                Waypoints.logger.info("web map " + address + " : " + why.getMessage() + ", using the copy saved " + new java.util.Date(at));
                oldest = Math.min(oldest, at);
                offlineCopy = offlineCopy == 0 ? at : Math.min(offlineCopy, at);
                return b;
            }
        }
        if (!String.valueOf(why.getMessage()).startsWith("HTTP 4")) oldest = 0;       // nothing at all: try again later
        throw why;
    }

    private static byte[] download(String address) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(60000);
        c.setRequestProperty("User-Agent", AGENT);
        c.setUseCaches(false);
        int code;
        try { code = c.getResponseCode(); } catch (IOException e) { failed(address); throw e; }
        if (code >= 500) { failed(address); c.disconnect(); }
        if (code != 200) throw new IOException("HTTP " + code);
        long want = c.getContentLengthLong();
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            if (want >= 0 && b.size() != want && c.getContentEncoding() == null) throw new IOException("only " + b.size() + " of " + want + " bytes came");
            return b.toByteArray();
        }
    }

    /** whether the file is there: on the web map, or (when that can not be asked) as a copy */
    static boolean exists(String address) {
        try {
            long at = age(copy(address));
            if (at > 0) return true;
            if (isDown(address)) return false;
            HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
            c.setConnectTimeout(10000);
            c.setReadTimeout(15000);
            c.setRequestProperty("User-Agent", AGENT);
            c.setRequestProperty("Range", "bytes=0-0");
            int code;
            try { code = c.getResponseCode(); } catch (IOException e) { failed(address); oldest = 0; return false; }
            c.disconnect();
            if (code >= 500) { failed(address); oldest = 0; }
            return code == 200 || code == 206;
        } catch (Exception e) {
            return false;
        }
    }

    /** whether this address's web map did not answer just now */
    static boolean offline(String address) { try { return isDown(address); } catch (IOException e) { return true; } }

    private static boolean good(String address, byte[] b, Check check) {
        if (b == null || b.length == 0) return false;
        String path = address.toLowerCase(java.util.Locale.ROOT).replaceFirst("[?#].*$", "");
        if (path.matches(".*\\.(png|jpe?g|gif|bmp)$")) {
            int a = b[0] & 255, c = b.length > 1 ? b[1] & 255 : 0;
            if (!(a == 0x89 && c == 'P' || a == 0xff && c == 0xd8 || a == 'G' && c == 'I' || a == 'B' && c == 'M')) return false;
        } else if (path.matches(".*\\.(json|js|geojson|txt)$")) {
            int i = 0;
            while (i < b.length && (b[i] <= ' ')) i++;              // spaces and a byte order mark
            if (i == b.length || b[i] == '<') return false;         // a web page
        }
        return check == null || check.good(b);
    }

    static void save(Path p, byte[] b) {
        try {
            Files.createDirectories(p.getParent());
            Path part = Files.createTempFile(p.getParent(), "part", ".tmp");
            Files.write(part, b);
            Files.move(part, p, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Waypoints.logger.warning("could not keep a copy of a web map file in " + p + " : " + e);
        }
    }

    /** time to look at the web map again (every few hours; sooner when it was offline) */
    static boolean due() {
        long now = System.currentTimeMillis();
        return now - checkedAt > RETRY && oldest != Long.MAX_VALUE && now - oldest > (long) (hours * 3600000L) - 600000L;
    }

    /** a new round of reading begins; force = also download what is still fresh (the Refresh button) */
    static void again(boolean force) {
        checkedAt = System.currentTimeMillis();
        oldest = Long.MAX_VALUE;
        offlineCopy = 0;
        if (force) asked = checkedAt;
        down.clear();
    }

    static String status() {
        if (offlineCopy > 0) return "web map : offline, using the copy saved " + when(offlineCopy);
        if (oldest == 0) return "web map : offline, no copy saved yet";
        if (oldest == Long.MAX_VALUE) return "";
        return "web map : from " + when(oldest) + ", checked again every " + (hours == Math.round(hours) ? String.valueOf(Math.round(hours)) : String.valueOf(hours)) + " hours";
    }

    private static String when(long t) {
        return new java.text.SimpleDateFormat(System.currentTimeMillis() - t < 20 * 3600000L ? "HH:mm" : "d MMM HH:mm", java.util.Locale.UK).format(new java.util.Date(t));
    }
}
