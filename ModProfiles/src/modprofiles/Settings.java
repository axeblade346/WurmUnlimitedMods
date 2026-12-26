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
 * mods\modprofiles\release\<mod>-<version>.properties  the settings file as that release ships it (see ReleaseFile)
 * mods\modprofiles\release\applied.properties          which release each player's copy was last brought up to date with
 * mods\modprofiles\<mod>_update.txt                    there after the file changed its settings (a mod update): check them
 *
 * At every game start each player's copy is compared with the installed release's file, and settings it does not have
 * yet are added, so a copy that was missed, put back from a backup or damaged is brought up to date as well.
 */
public final class Settings {
    /** mods whose settings file is kept per player */
    static final String[] MODS = {"skloGraphics"};
    static final File STATE = new File(Profiles.DIR, "settings_state.properties");
    static final File BASE = new File(Profiles.DIR, "base");
    static final File APPLIED = new File(ReleaseFile.DIR, "applied.properties");
    /** the switched-on settings of each mod as they were when the game started */
    static final Map<String, Map<String, String>> loadedSettings = new LinkedHashMap<>();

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
        writeBytes(to, Files.readAllBytes(from.toPath()));
    }

    static void writeLines(File to, List<String> lines) throws IOException {
        writeBytes(to, String.join("\r\n", lines).concat("\r\n").getBytes(StandardCharsets.ISO_8859_1));
    }

    /** written next to the file first and then put in place, so a cut-off never leaves half a file */
    static void writeBytes(File to, byte[] b) throws IOException {
        File dir = to.getAbsoluteFile().getParentFile();
        dir.mkdirs();
        File tmp = File.createTempFile("modprofiles", ".part", dir);       // own name: several games can start at once
        try {
            Files.write(tmp.toPath(), b);
            Files.move(tmp.toPath(), to.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp.toPath());
        }
    }

    static List<String> lines(File f) throws IOException {
        return Files.readAllLines(f.toPath(), StandardCharsets.ISO_8859_1);
    }

    // ---------------------------------------------------------------- reading settings lines
    static final Pattern ACTIVE = Pattern.compile("^\\s*([A-Za-z][\\w.-]*)\\s*=(.*)$");
    static final Pattern COMMENTED = Pattern.compile("^\\s*#\\s*([A-Za-z][\\w.-]*)\\s*=(.*)$");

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

    /** the mod loader's own lines: always as the update has them */
    static final Set<String> LOADER_KEYS = new java.util.HashSet<>(java.util.Arrays.asList(
            "classname", "classpath", "sharedClassLoader", "depend.import", "depend.requires", "depend.suggests", "depend.precedes"));
    static final String KEPT = "# Kept by Mod Profiles: settings of this player that are not in the mod's own file";

    /**
     * The release's settings file with a player's own choices put back: a setting the player has switched on keeps the
     * player's value, one the player had commented out stays commented out, settings that are new in the release are
     * added as the release has them, and choices the release no longer knows are kept at the end.
     * prev: the release file the player's copy was made from (null = not known), to tell choices from old defaults.
     */
    static List<String> merge(List<String> template, List<String> old, List<String> prev) {
        Map<String, String> oldActive = active(old);
        oldActive.keySet().removeAll(LOADER_KEYS);
        Set<String> oldAll = allKeys(old), on = active(template).keySet();
        Set<String> prevOff = new LinkedHashSet<>();               // commented out in the release before: not a choice
        if (prev != null) {
            prevOff.addAll(allKeys(prev));
            prevOff.removeAll(active(prev).keySet());
        }
        // the line to switch on for a setting that is commented out in the release: "#name=" rather than a mention in a text
        Map<String, Integer> place = new LinkedHashMap<>();
        for (int i = 0; i < template.size(); i++) {
            Matcher c = COMMENTED.matcher(template.get(i));
            if (!c.matches() || on.contains(c.group(1)) || !oldActive.containsKey(c.group(1))) continue;
            Integer at = place.get(c.group(1));
            if (at == null || (!isPlain(template.get(at), c.group(1)) && isPlain(template.get(i), c.group(1)))) place.put(c.group(1), i);
        }
        List<String> out = new ArrayList<>();
        for (int i = 0; i < template.size(); i++) {
            String l = template.get(i);
            Matcher a = ACTIVE.matcher(l), c = COMMENTED.matcher(l);
            if (a.matches()) {
                String k = a.group(1);
                if (!LOADER_KEYS.contains(k)) {
                    if (oldActive.containsKey(k)) l = k + "=" + oldActive.get(k);
                    else if (oldAll.contains(k) && !prevOff.contains(k)) l = "#" + k + "=" + a.group(2).trim();
                }
            } else if (c.matches() && Integer.valueOf(i).equals(place.get(c.group(1)))) {
                l = c.group(1) + "=" + oldActive.get(c.group(1));
            }
            out.add(l);
        }
        Set<String> known = allKeys(template);
        boolean head = template.contains(KEPT);
        for (Map.Entry<String, String> e : oldActive.entrySet()) {
            if (known.contains(e.getKey())) continue;
            if (!head) out.add(KEPT);
            head = true;
            out.add(e.getKey() + "=" + e.getValue());
        }
        return out;
    }

    private static boolean isPlain(String line, String key) {
        return line.trim().startsWith("#" + key + "=");
    }

    // ---------------------------------------------------------------- damaged files
    /** null when the file is missing, unreadable, empty or not a mod settings file any more */
    static List<String> readGood(File f) {
        if (f == null || !f.isFile()) return null;
        try {
            List<String> l = lines(f);
            for (String s : l) if (s.indexOf('\0') >= 0) return null;
            return active(l).containsKey("classname") ? l : null;
        } catch (IOException e) {
            return null;
        }
    }

    /** more than a fifth of the settings are gone: a file that was cut off */
    static boolean cutOff(List<String> file, List<String> full) {
        if (full == null) return false;
        Set<String> want = allKeys(full);
        int all = want.size();
        want.removeAll(allKeys(file));
        return want.size() * 5 > all;
    }

    static boolean isDamaged(File copy, String mod) {
        List<String> l = readGood(copy);
        return l == null || cutOff(l, readGood(new File(BASE, mod + ".properties")));
    }

    static File bak(File f) {
        return new File(f.getPath() + ".bak");
    }

    /** a damaged file is kept next to where it was (or in modprofiles for the mod's own file), never thrown away */
    static void keepDamaged(File f, File as) throws IOException {
        if (f.isFile()) copyFile(f, as);
    }

    /** what a damaged or missing copy still tells about the player's choices, completed from its .bak; null = nothing left */
    static List<String> rescue(File copy) {
        List<String> left = null, bak = readGood(bak(copy));
        try {
            if (copy.isFile()) {
                left = lines(copy);
                left.removeIf(l -> l.indexOf('\0') >= 0);
                if (allKeys(left).isEmpty()) left = null;
            }
        } catch (IOException ignored) {
        }
        if (left == null) return bak;
        if (bak == null) return left;
        List<String> out = new ArrayList<>(left);
        Set<String> has = allKeys(left);
        Map<String, String> on = active(bak);
        for (String k : on.keySet()) if (!has.contains(k)) out.add(k + "=" + on.get(k));
        return out;
    }

    // ---------------------------------------------------------------- mod updates
    static Properties applied() {
        Properties p = Profiles.read(APPLIED);
        return p == null ? new Properties() : p;
    }

    static String installedVersion(String mod) {
        return ReleaseFile.MOD.equals(mod) ? ReleaseFile.version(ReleaseFile.JAR) : "";
    }

    static List<String> release(String version) {
        return version == null || version.isEmpty() ? null : readGood(ReleaseFile.file(version));
    }

    /**
     * Was mods\<mod>.properties replaced by the file of a (new) release, e.g. a zip unpacked over the old one? Then it
     * has none of the player's choices. The mod's own updater and a change in game leave the texts and the "#name=" lines alone.
     */
    static boolean isReleaseFile(List<String> now, List<String> before, boolean newVersion) {
        int end = now.size();
        for (int i = 0; i < now.size(); i++) {
            if (now.get(i).startsWith("# Added by SkloGraphics update") && !before.contains(now.get(i))) {
                end = i;
                break;
            }
        }
        Set<String> had = new java.util.HashSet<>(before), hadKeys = allKeys(before), on = active(now).keySet();
        boolean text = false;
        for (String l : now.subList(0, end)) {
            if (!l.trim().startsWith("#") || had.contains(l) || l.equals(KEPT)) continue;
            Matcher c = COMMENTED.matcher(l);
            if (!c.matches()) text = true;
            else if (!hadKeys.contains(c.group(1)) && !on.contains(c.group(1))) return true;
        }
        return newVersion && text;
    }

    /**
     * Brings everything in line: a change in mods\<mod>.properties goes to the player it belongs to, and settings that
     * are new in the installed release go to every player's copy, with each player's own choices kept.
     */
    static void bringUpToDate(String mod, String player) throws IOException {
        File cur = modFile(mod);
        if (cur == null) return;
        File base = new File(BASE, mod + ".properties"), mine = player == null ? null : copyOf(player, mod);
        List<String> before = readGood(base), now = readGood(cur), problems = new ArrayList<>(), updated = new ArrayList<>();
        String last = state().getProperty(mod), version = installedVersion(mod);
        Properties applied = applied();
        String seen = applied.getProperty("@version");
        boolean newVersion = !version.isEmpty() && seen != null && !seen.equals(version);
        List<String> rel = release(version);
        Set<String> added = new LinkedHashSet<>(), removed = new LinkedHashSet<>();

        if (before == null && last != null) before = now;          // the last-seen file is gone or damaged
        boolean changed = last == null || !sha(cur).equals(last);
        if (now == null || (changed && cutOff(now, before))) {
            // the mod's file itself is damaged: put the player's own copy back, and don't let the damage reach that copy
            List<String> good = mine == null ? null : readGood(mine);
            if (good == null || cutOff(good, before)) good = before != null ? before : rel;
            if (good == null) {
                ModProfilesMod.LOG.warning("[ModProfiles] " + cur.getName() + " is damaged and there is no good copy; nothing was changed");
                return;
            }
            keepDamaged(cur, new File(Profiles.DIR, mod + ".properties.damaged"));
            writeLines(cur, good);
            problems.add(cur.getName() + " was damaged and has been put back (the damaged file is mods\\modprofiles\\" + mod + ".properties.damaged).");
            now = good;
            changed = false;
        }

        List<String> template = rel;                              // what every copy is brought up to date with
        boolean replaced = false;
        if (changed && before != null && last != null) {
            Set<String> nk = allKeys(now), ok = allKeys(before);
            for (String k : nk) if (!ok.contains(k)) added.add(k);
            for (String k : ok) if (!nk.contains(k)) removed.add(k);
            replaced = isReleaseFile(now, before, newVersion);
            if (replaced) {
                if (rel == null) {
                    template = now;
                    if (!version.isEmpty()) writeLines(ReleaseFile.file(version), now);
                }
            } else {
                // changed in game, by the mod's own updater or by hand: that player's own choices
                if (mine != null) {
                    if (readGood(mine) != null && !sha(mine).equals(last)) copyFile(mine, bak(mine));
                    copyFile(cur, mine);
                }
                removed.clear();
                if (template == null && !added.isEmpty() && (newVersion || version.isEmpty())) template = now;
                else added.clear();
            }
        } else if (mine != null && !mine.exists() && !bak(mine).exists()) {
            copyFile(cur, mine);
        }
        if (mine != null && !mine.exists() && !replaced && !bak(mine).exists()) copyFile(cur, mine);

        // every player's copy
        boolean allDone = true;
        Set<File> copies = new java.util.TreeSet<>();
        File[] found = Profiles.PLAYERS.listFiles((d, n) -> n.endsWith("." + mod + ".properties"));
        if (found != null) copies.addAll(java.util.Arrays.asList(found));
        if (mine != null) copies.add(mine);
        for (File f : copies) {
            String who = f.getName().substring(0, f.getName().length() - mod.length() - 12);
            try {
                List<String> old = readGood(f);
                boolean damaged = old == null || cutOff(old, before);
                if (damaged) {
                    boolean gone = !f.exists();
                    List<String> left = rescue(f), full = template != null ? template : now;
                    if (left == null && gone) left = now;           // never had one: the settings as they are now
                    if (!gone) keepDamaged(f, new File(f.getPath() + ".damaged"));
                    writeLines(f, merge(full, left == null ? full : left, null));
                    problems.add(who + "'s copy was " + (gone ? "missing" : "damaged") + " and has been made again"
                            + (left == null ? " with the default settings" : " with the choices that could be found")
                            + (gone ? "." : " (the damaged file is kept as .damaged)."));
                } else if (template != null) {
                    Set<String> missing = allKeys(template);
                    missing.removeAll(allKeys(old));
                    String was = applied.getProperty(who);
                    if (!missing.isEmpty() || (was != null && !was.equals(version))) {
                        List<String> prev = release(was);
                        List<String> m = merge(template, old, prev);
                        if (!m.equals(old)) {
                            copyFile(f, bak(f));
                            writeLines(f, m);
                            updated.add(who);
                            added.addAll(missing);
                        }
                    }
                }
                if (rel != null || replaced) applied.setProperty(who, version);
            } catch (IOException e) {
                allDone = false;                                      // tried again at the next start
                problems.add(who + "'s copy could not be updated now (" + e.getClass().getSimpleName() + "); it is tried again at the next start.");
                ModProfilesMod.LOG.log(Level.WARNING, "[ModProfiles] " + f, e);
            }
        }

        // the mod's own file: the picked player's copy, or brought up to date itself
        List<String> ours = mine == null ? null : readGood(mine);
        if (ours != null && (replaced || updated.contains(ownName(mine, mod)))) {
            if (!ours.equals(now)) writeLines(cur, ours);
        } else if (template != null) {
            Set<String> missing = allKeys(template);
            missing.removeAll(allKeys(now));
            if (!missing.isEmpty()) writeLines(cur, merge(template, now, release(seen)));
        }
        copyFile(cur, base);
        setState(mod, sha(cur));

        if (newVersion && rel == null && !replaced) {
            problems.add(mod + " is now " + version + ", but the settings file of that version was not found, so its new settings could not be added.");
            problems.add("To add them: copy " + mod + ".properties from the " + mod + " " + version + " zip to mods\\modprofiles\\release\\"
                    + ReleaseFile.file(version).getName() + " and start the game again.");
        }
        if (!version.isEmpty()) applied.setProperty("@version", version);
        Profiles.write(APPLIED, applied, "Mod Profiles: the release each player's settings were last brought up to date with");
        if (updated.isEmpty() && problems.isEmpty()) return;

        List<String> note = new ArrayList<>();
        if (!updated.isEmpty()) {
            note.add(mod + (version.isEmpty() ? "" : " " + version) + ": new settings were added on " + new java.util.Date() + ".");
            if (!added.isEmpty()) note.add("New settings: " + shortList(added));
            if (!removed.isEmpty()) note.add("No longer in its file: " + shortList(removed));
            note.add((allDone ? "Every player's copy has them now" : "Not every player's copy has them yet") + ", with their own choices kept.");
            note.add("Updated copies: " + String.join(", ", updated) + " (the old ones are kept as .bak).");
        }
        note.addAll(problems);
        note.add("Check the settings in the launcher's Mod Manager window (\"Edit " + mod + " settings\"),");
        note.add("then press \"Settings checked\" there. Until then Launch_Players.bat will not start any player.");
        ModProfilesMod.LOG.warning("[ModProfiles] " + String.join(" ", note));
        writeLines(updateNote(mod), note);
    }

    private static String ownName(File copy, String mod) {
        return copy.getName().substring(0, copy.getName().length() - mod.length() - 12);
    }

    /** the window has no room for hundreds of names */
    private static String shortList(Set<String> names) {
        List<String> l = new ArrayList<>(names);
        return l.size() <= 25 ? String.join(", ", l) : String.join(", ", l.subList(0, 25)) + " and " + (l.size() - 25) + " more";
    }

    // ---------------------------------------------------------------- game start
    /** the settings files as the mods load them now; changes made outside Mod Profiles go to the player they belong to */
    static void startup(String lastPlayer) {
        for (String mod : MODS) {
            try {
                File cur = modFile(mod);
                if (cur == null) continue;
                loadedSettings.put(mod, active(lines(cur)));
                bringUpToDate(mod, lastPlayer);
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
                File mine = copyOf(player, mod);
                String last = state().getProperty(mod);
                if ((last != null && !sha(cur).equals(last)) || (mine.exists() && isDamaged(mine, mod))
                        || (!mine.exists() && bak(mine).exists())) bringUpToDate(mod, previous);
                if (!mine.exists() && bak(mine).exists()) bringUpToDate(mod, player);      // lost: made again from its .bak
                if (!mine.exists()) copyFile(cur, mine);              // first time: the settings as they are now
                else if (!isDamaged(mine, mod) && !sha(mine).equals(sha(cur))) copyFile(mine, cur);
                setState(mod, sha(cur));
                copyFile(cur, new File(BASE, mod + ".properties"));
                // new "#name=" lines change nothing in the game: only a restart when a switched-on setting differs
                Map<String, String> loaded = loadedSettings.get(mod);
                if (loaded != null && !loaded.equals(active(lines(cur)))) differ.add(mod + " settings");
            } catch (Throwable t) {
                ModProfilesMod.LOG.log(Level.WARNING, "[ModProfiles] settings of " + mod + " for " + player, t);
            }
        }
        return differ;
    }
}
