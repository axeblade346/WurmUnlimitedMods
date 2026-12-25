/*
 * Waypoint Beam - a client mod for Wurm Unlimited.
 *
 * Original mod maker: Meredit (Locath on Discord), who plays Delulu on Sklotopolis Infinity 6.
 * Meredit wrote the original Waypoint Beam 1.0 (the waypoint console command and the beam on a tile).
 * Version 2.0 to 2.4 changes by Axeblade (axeblade346 on the Sklotopolis forums): the options window,
 * the Altar of Three / Bone Altar / custom colour beams, the direction arrow, navigation and saved places.
 */
package net.encode.waypointbeam;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Remembered places: the last 100 waypoints you set (newest first), each with a name you can change,
 * and up to 10 favourites (kept however old they get). A favourite can show its own beam.
 * Saved in mods/WaypointBeam/places.txt, one place per line, fields split by tabs:
 * name, server, x, y, height (-1000000 = ground), favourite (1/0), beam shown (1/0), beam, colour, last used (ms).
 */
public final class Places {

    public static final int MAX_RECENT = 100, MAX_FAVOURITES = 10;
    private static final Path FILE = Paths.get("mods", "WaypointBeam", "places.txt");

    public static final class Place {
        public String name, server, beam, colour;
        public float x, y, h;
        public boolean favourite, beamOn;
        public long used;
        public boolean deed;   // from the web map's deed list, not one of your places
        int[] box;             // the deed's corners {x0, y0, x1, y1}
        Object effect;   // the beam drawn for it, if any (Waypoints)

        public String where() { return Waypoints.number(x) + ", " + Waypoints.number(y) + (server.isEmpty() || deed ? "" : " (" + server + ")"); }
    }

    /** newest first */
    public static final List<Place> all = new ArrayList<>();

    private Places() { }

    static synchronized void load() {
        all.clear();
        try {
            if (!Files.exists(FILE)) return;
            for (String line : Files.readAllLines(FILE, StandardCharsets.UTF_8)) {
                if (line.trim().isEmpty() || line.startsWith("#")) continue;
                String[] f = line.split("\t", -1);
                if (f.length < 10) continue;
                Place p = new Place();
                p.name = f[0];
                p.server = f[1];
                p.x = Float.parseFloat(f[2]);
                p.y = Float.parseFloat(f[3]);
                p.h = Float.parseFloat(f[4]);
                p.favourite = f[5].equals("1");
                p.beamOn = f[6].equals("1");
                p.beam = Waypoints.beamKey(f[7]);
                p.colour = f[8];
                p.used = Long.parseLong(f[9]);
                all.add(p);
            }
            all.sort((a, b) -> Long.compare(b.used, a.used));
        } catch (Exception e) {
            Waypoints.logger.warning("Could not read " + FILE + " : " + e);
        }
    }

    static synchronized void save() {
        try {
            List<String> lines = new ArrayList<>();
            lines.add("# Waypoint beam places: name, server, x, y, height (-1000000 = ground), favourite, beam shown, beam, colour, last used. Tabs between.");
            for (Place p : all) {
                lines.add(clean(p.name) + "\t" + clean(p.server) + "\t" + p.x + "\t" + p.y + "\t" + p.h + "\t" + (p.favourite ? 1 : 0)
                        + "\t" + (p.beamOn ? 1 : 0) + "\t" + p.beam + "\t" + clean(p.colour) + "\t" + p.used);
            }
            Files.createDirectories(FILE.getParent());
            Path tmp = Paths.get(FILE + ".part");
            Files.write(tmp, String.join("\r\n", lines).concat("\r\n").getBytes(StandardCharsets.UTF_8));
            Files.move(tmp, FILE, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            Waypoints.logger.warning("Could not save " + FILE + " : " + e);
        }
    }

    private static String clean(String s) { return s == null ? "" : s.replace('\t', ' ').replace('\r', ' ').replace('\n', ' '); }

    /** a waypoint was set: it becomes the newest place (the same tile on the same server is moved up, keeping its name) */
    static synchronized Place remember(String name, String server, float x, float y, float h, String beam, String colour) {
        Place p = find(server, x, y);
        if (p == null) {
            p = new Place();
            p.server = server;
            p.x = x;
            p.y = y;
            p.name = name == null || name.trim().isEmpty() ? "Tile " + Waypoints.number(x) + ", " + Waypoints.number(y) : name.trim();
            all.add(0, p);
        } else {
            all.remove(p);
            all.add(0, p);
            if (name != null && !name.trim().isEmpty()) p.name = name.trim();
        }
        p.h = h;
        p.beam = beam;
        p.colour = colour;
        p.used = System.currentTimeMillis();
        trim();
        save();
        return p;
    }

    static synchronized Place find(String server, float x, float y) {
        for (Place p : all) if (p.x == x && p.y == y && p.server.equalsIgnoreCase(server)) return p;
        return null;
    }

    /** only the 100 newest places that are not favourites are kept */
    private static void trim() {
        int recent = 0;
        for (int i = 0; i < all.size(); i++) {
            Place p = all.get(i);
            if (p.favourite) continue;
            if (++recent > MAX_RECENT) { all.remove(i--); }
        }
    }

    public static synchronized List<Place> favourites() {
        List<Place> f = new ArrayList<>();
        for (Place p : all) if (p.favourite) f.add(p);
        f.sort((a, b) -> a.name.toLowerCase(Locale.ROOT).compareTo(b.name.toLowerCase(Locale.ROOT)));
        return f;
    }

    public static synchronized int favouriteCount() {
        int n = 0;
        for (Place p : all) if (p.favourite) n++;
        return n;
    }

    /** a copy of all places, newest first */
    public static synchronized List<Place> list() { return new ArrayList<>(all); }

    static synchronized void forget(Place p) {
        all.remove(p);
        save();
    }
}
