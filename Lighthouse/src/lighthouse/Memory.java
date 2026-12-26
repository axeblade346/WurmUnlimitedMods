/*
 * Lighthouse - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package lighthouse;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Lighthouses seen before, for all servers, in mods/lighthouse/lighthouses.txt. No game classes here.
 * More than one client can use the file, so each save reads it again and only puts in its own changes.
 */
final class Memory {
    private static final int MOST = 500;
    private final Path file;
    private final Map<String, Lamp> all = new LinkedHashMap<>();
    /** changes since the last save : a lamp, or null for one to forget */
    private final Map<String, Lamp> changes = new TreeMap<>();

    Memory(Path file) {
        this.file = file;
    }

    private static String key(String server, long id) {
        return server + "\t" + id;
    }

    void load() throws java.io.IOException {
        all.clear();
        if (Files.exists(file)) {
            for (String s : Files.readAllLines(file, java.nio.charset.StandardCharsets.ISO_8859_1)) {
                Lamp l = Lamp.parse(s);
                if (l != null) all.put(key(l.server, l.id), l);
            }
        }
        for (Map.Entry<String, Lamp> e : changes.entrySet()) apply(e.getKey(), e.getValue());
    }

    private void apply(String key, Lamp lamp) {
        all.remove(key);
        if (lamp != null) all.put(key, lamp);
        while (all.size() > MOST) all.remove(all.keySet().iterator().next());
    }

    void put(Lamp lamp) {
        String k = key(lamp.server, lamp.id);
        if (lamp.sameAs(all.get(k))) return;
        Lamp r = lamp.remembered();
        changes.put(k, r);
        apply(k, r);
    }

    Lamp get(String server, long id) {
        return all.get(key(server, id));
    }

    void forget(String server, long id) {
        String k = key(server, id);
        if (!all.containsKey(k)) return;
        changes.put(k, null);
        apply(k, null);
    }

    int forgetServer(String server) {
        List<Lamp> l = on(server);
        for (Lamp a : l) forget(server, a.id);
        return l.size();
    }

    List<Lamp> on(String server) {
        List<Lamp> l = new ArrayList<>();
        for (Lamp a : all.values()) if (a.server.equals(server)) l.add(a);
        return l;
    }

    boolean changed() {
        return !changes.isEmpty();
    }

    void save() throws java.io.IOException {
        load();
        List<String> lines = new ArrayList<>();
        lines.add("# Lighthouses you have passed : server, lamp number, x, y and height in metres, red, green, blue, beams (0 = as set), pulse, height of the ground, off (at night) or day (lit by day), name");
        for (Lamp l : all.values()) lines.add(l.line());
        Files.createDirectories(file.getParent());
        Config.write(file, lines);
        changes.clear();
    }
}
