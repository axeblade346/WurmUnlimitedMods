package modprofiles;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A mod's settings file (mods\<mod>.properties) kept per player, e.g. SkloGraphics' graphics settings.
 *
 * mods\modprofiles\players\<player>.<mod>.properties   that player's copy
 * mods\modprofiles\settings_state.properties           SHA-256 of each settings file as Mod Profiles last wrote or saw it
 * mods\modprofiles\base\<mod>.properties               the settings file as last seen (to spot new settings after an update)
 * mods\modprofiles\<mod>_update.txt                    there after the file changed its settings (a mod update): check them
 */
public final class Settings {
    /** mods whose settings file is kept per player */
    static final String[] MODS = {"skloGraphics"};
    static final File STATE = new File(Profiles.DIR, "settings_state.properties");
    static final File BASE = new File(Profiles.DIR, "base");
    static final Map<String, String> loadedHash = new LinkedHashMap<>();

    private Settings() {
    }

    static File modFile(String mod) {
        File on = new File(Profiles.MODS, mod + ".properties"), off = new File(Profiles.MODS, mod + ".properties_disabled");
        return on.exists() ? on : off.exists() ? off : null;
    }

    static File copyOf(String player, String mod) {
        return new File(Profiles.PLAYERS, Profiles.fileName(player).replaceAll("\\.properties$", "") + "." + mod + ".properties");
    }

    static File updateNote(String mod) {
        return new File(Profiles.DIR, mod + "_update.txt");
    }

    static String sha(File f) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(f.toPath()));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    static Properties state() {
        Properties p = Profiles.read(STATE);
        return p == null ? new Properties() : p;
    }

    static void setState(String mod, String hash) {
        Properties p = state();
        p.setProperty(mod, hash);
        Profiles.write(STATE, p, "Mod Profiles: settings files as last written or seen (SHA-256)");
    }

    static void copyFile(File from, File to) throws IOException {
        to.getParentFile().mkdirs();
        File tmp = new File(to.getPath() + ".part");
        Files.copy(from.toPath(), tmp.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        Files.move(tmp.toPath(), to.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    static void writeLines(File to, List<String> lines) throws IOException {
        to.getParentFile().mkdirs();
        File tmp = new File(to.getPath() + ".part");
        Files.write(tmp.toPath(), String.join("\r\n", lines).concat("\r\n").getBytes(StandardCharsets.ISO_8859_1));
        Files.move(tmp.toPath(), to.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    static List<String> lines(File f) throws IOException {
        return Files.readAllLines(f.toPath(), StandardCharsets.ISO_8859_1);
    }

    // ---------------------------------------------------------------- reading settings lines
    static final Pattern ACTIVE = Pattern.compile("^\\s*([A-Za-z][\\w.]*)\\s*=(.*)$");
    static final Pattern COMMENTED = Pattern.compile("^\\s*#\\s*([A-Za-z][\\w.]*)\\s*=(.*)$");

    static Map<String, String> active(List<String> ls) {
        Map<String, String> m = new LinkedHashMap<>();
        for (String l : ls) {
            Matcher a = ACTIVE.matcher(l);
            if (a.matches()) m.put(a.group(1), a.group(2).trim());
        }
        return m;
    }

    static Set<String> allKeys(List<String> ls) {
        Set<String> s = new LinkedHashSet<>();
        for (String l : ls) {
            Matcher a = ACTIVE.matcher(l), c = COMMENTED.matcher(l);
            if (a.matches()) s.add(a.group(1));
            else if (c.matches()) s.add(c.group(1));
        }
        return s;
    }

    /**
     * The new settings file (after a mod update) with a player's own choices put back:
     * a setting the player had switched on keeps the player's value, one the player had commented out stays
     * commented out, and settings that are new in the update keep the update's default.
     */
    /** the mod loader's own lines: always as the update has them */
    static final Set<String> LOADER_KEYS = new java.util.HashSet<>(java.util.Arrays.asList(
            "classname", "classpath", "sharedClassLoader", "depend.import", "depend.requires", "depend.suggests", "depend.precedes"));

    static List<String> merge(List<String> template, List<String> old) {
        Map<String, String> oldActive = active(old);
        oldActive.keySet().removeAll(LOADER_KEYS);
        Set<String> oldAll = allKeys(old);
        List<String> out = new ArrayList<>();
        for (String l : template) {
            Matcher a = ACTIVE.matcher(l), c = COMMENTED.matcher(l);
            if (a.matches()) {
                String k = a.group(1);
                if (LOADER_KEYS.contains(k)) {
                    out.add(l);
                    continue;
                }
                if (oldActive.containsKey(k)) l = k + "=" + oldActive.get(k);
                else if (oldAll.contains(k)) l = "#" + k + "=" + a.group(2).trim();
            } else if (c.matches()) {
                String k = c.group(1);
                if (oldActive.containsKey(k)) l = k + "=" + oldActive.get(k);
            }
            out.add(l);
        }
        return out;
    }

    // ---------------------------------------------------------------- game start
    /** the settings files as the mods load them now; changes made outside Mod Profiles go to the player they belong to */
    static void startup(String lastPlayer) {
        for (String mod : MODS) {
            try {
                File cur = modFile(mod);
                if (cur == null) continue;
                String h = sha(cur);
                loadedHash.put(mod, h);
                String last = state().getProperty(mod);
                File base = new File(BASE, mod + ".properties");
                if (last == null || !base.exists()) {                  // first time
                    copyFile(cur, base);
                    if (lastPlayer != null && !copyOf(lastPlayer, mod).exists()) copyFile(cur, copyOf(lastPlayer, mod));
                    setState(mod, h);
                    continue;
                }
                if (h.equals(last)) continue;
                // changed outside Mod Profiles: by the mod itself (an update, or settings changed in game) or by hand
                List<String> now = lines(cur), before = lines(base);
                Set<String> nk = allKeys(now), ok = allKeys(before);
                List<String> added = new ArrayList<>(), removed = new ArrayList<>();
                for (String k : nk) if (!ok.contains(k)) added.add(k);
                for (String k : ok) if (!nk.contains(k)) removed.add(k);
                if (lastPlayer != null) copyFile(cur, copyOf(lastPlayer, mod));
                if (!added.isEmpty() || !removed.isEmpty()) {
                    // an update: give every other player's copy the new file, with their own choices kept
                    List<String> updated = new ArrayList<>();
                    File[] copies = Profiles.PLAYERS.listFiles((d, n) -> n.endsWith("." + mod + ".properties"));
                    if (copies != null) for (File f : copies) {
                        if (lastPlayer != null && f.equals(copyOf(lastPlayer, mod))) continue;
                        copyFile(f, new File(f.getPath() + ".bak"));
                        writeLines(f, merge(now, lines(f)));
                        updated.add(f.getName().substring(0, f.getName().length() - mod.length() - 12));
                    }
                    List<String> note = new ArrayList<>();
                    note.add(mod + ".properties changed its settings on " + new java.util.Date() + " (probably a " + mod + " update).");
                    if (!added.isEmpty()) note.add("New settings: " + String.join(", ", added));
                    if (!removed.isEmpty()) note.add("Removed settings: " + String.join(", ", removed));
                    note.add("Every player's copy now has the new file with their own settings kept"
                            + (lastPlayer != null ? " (" + lastPlayer + " has the file exactly as the update left it)" : "") + ".");
                    if (!updated.isEmpty()) note.add("Updated copies: " + String.join(", ", updated) + " (the old ones are kept as .bak).");
                    note.add("Check the new settings in the launcher's Mod Manager window (\"Edit " + mod + " settings\"),");
                    note.add("then press \"Settings checked\" there. Until then Launch_Players.bat will not start any player.");
                    writeLines(updateNote(mod), note);
                    ModProfilesMod.LOG.warning("[ModProfiles] " + String.join(" ", note));
                }
                copyFile(cur, base);
                setState(mod, h);
            } catch (Throwable t) {
                ModProfilesMod.LOG.log(Level.WARNING, "[ModProfiles] settings of " + mod, t);
            }
        }
    }

    /**
     * a player was picked: save the settings file to the previous player if it was changed in the meantime, then put
     * the new player's copy in place. -> names of mods whose loaded settings differ from that player's
     */
    static List<String> switchTo(String previous, String player) {
        List<String> differ = new ArrayList<>();
        for (String mod : MODS) {
            try {
                File cur = modFile(mod);
                if (cur == null) continue;
                String h = sha(cur), last = state().getProperty(mod);
                if (previous != null && last != null && !h.equals(last)) copyFile(cur, copyOf(previous, mod));
                File mine = copyOf(player, mod);
                if (!mine.exists()) copyFile(cur, mine);              // first time: the settings as they are now
                else if (!sha(mine).equals(h)) copyFile(mine, cur);
                String now = sha(cur);
                setState(mod, now);
                String loaded = loadedHash.get(mod);
                if (loaded != null && !loaded.equals(now)) differ.add(mod + " settings");
            } catch (Throwable t) {
                ModProfilesMod.LOG.log(Level.WARNING, "[ModProfiles] settings of " + mod + " for " + player, t);
            }
        }
        return differ;
    }
}
