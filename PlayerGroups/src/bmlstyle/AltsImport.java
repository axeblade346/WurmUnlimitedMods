/*
 * PlayerGroups - a client-side player name and alt manager for Wurm Unlimited.
 */
package bmlstyle;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a player's alt list into Player groups: the text a server's /alts command prints (pasted, or saved as a
 * .txt in mods/playergroups/import), or simply names, the main first. Only names are kept: Steam ids and profile
 * links are never stored, and an imported file has those lines removed before it is renamed to .imported.txt.
 */
public final class AltsImport {

    private AltsImport() { }

    static final File FOLDER = new File("mods" + File.separator + "playergroups", "import");
    private static final File LEGACY_FOLDER = new File("mods" + File.separator + "bmlstyle", "import");

    private static final Pattern STEAM_OF = Pattern.compile("steamid of ([A-Za-z]{2,30}) is", Pattern.CASE_INSENSITIVE);
    private static final Pattern LISTED = Pattern.compile("^([A-Za-z]{2,30})\\s*\\((?:[A-Za-z0-9 ]{1,12})\\)\\s*(?:-.*)?$");
    private static final Pattern STAMP = Pattern.compile("^\\[[0-9:]{5,8}\\]\\s*");
    private static final Pattern NAME = Pattern.compile("[A-Za-z]{2,30}");
    private static final Set<String> SKIP = new java.util.HashSet<>(java.util.Arrays.asList(
            "list", "of", "alts", "on", "this", "steamid", "the", "is", "main", "alt", "and", "my", "are", "http", "https"));

    /** true for a line that carries a Steam id or profile link: never kept */
    static boolean secret(String line) {
        String l = line.toLowerCase(Locale.ROOT);
        return l.contains("steamid") || l.contains("steamcommunity") || l.matches(".*\\d{15,}.*");
    }

    /** the main (first) and the alts from a text; empty when no names are found */
    static List<String> names(String text) {
        Set<String> out = new LinkedHashSet<>();
        String main = null;
        List<String> rest = new ArrayList<>();
        for (String raw : text.split("\\r?\\n")) {
            String line = STAMP.matcher(raw.trim()).replaceFirst("").trim();
            if (line.isEmpty()) continue;
            Matcher s = STEAM_OF.matcher(line);
            if (s.find()) { main = s.group(1); continue; }
            if (secret(line) || line.toLowerCase(Locale.ROOT).startsWith("list of alts")) continue;
            Matcher l = LISTED.matcher(line);
            if (l.matches()) { rest.add(l.group(1)); continue; }
            // plain names: "Main, Alt1, Alt2" or one per line ("Main: X" / "Alts: Y, Z" also work)
            Matcher n = NAME.matcher(line);
            while (n.find()) if (!SKIP.contains(n.group().toLowerCase(Locale.ROOT))) rest.add(n.group());
        }
        if (main != null) out.add(main);
        out.addAll(rest);
        return new ArrayList<>(out);
    }

    /** imports a text; returns what happened, for the window or console */
    public static String importText(String text) {
        if (text == null || text.trim().isEmpty()) return "Nothing to import (the clipboard or file is empty).";
        List<String> n = names(text);
        if (n.isEmpty()) return "No names found to import.";
        return Groups.importNames(n);
    }

    /** imports every .txt in mods/playergroups/import; returns a short report */
    public static String importFolder() {
        if (!FOLDER.isDirectory()) FOLDER.mkdirs();
        List<File> files = new ArrayList<>();
        for (File folder : new File[]{FOLDER, LEGACY_FOLDER}) {
            File[] pending = folder.listFiles((d, name) -> name.toLowerCase(Locale.ROOT).endsWith(".txt")
                    && !name.toLowerCase(Locale.ROOT).endsWith(".imported.txt"));
            if (pending != null) java.util.Collections.addAll(files, pending);
        }
        if (files.isEmpty()) return "No new .txt files in mods\\playergroups\\import or the previous mods\\bmlstyle\\import folder.";
        StringBuilder sb = new StringBuilder();
        for (File f : files) {
            try {
                List<String> lines = Files.readAllLines(f.toPath(), StandardCharsets.UTF_8);
                String r = importText(String.join("\n", lines));
                // keep the file without any Steam id or link, renamed so it is not read twice
                List<String> kept = new ArrayList<>();
                for (String l : lines) if (!secret(l)) kept.add(l);
                File done = new File(f.getParentFile(), f.getName().replaceAll("(?i)\\.txt$", "") + ".imported.txt");
                Files.write(done.toPath(), kept, StandardCharsets.UTF_8);
                if (!f.delete()) Files.write(f.toPath(), kept, StandardCharsets.UTF_8);
                sb.append(f.getName()).append(": ").append(r).append(' ');
            } catch (Exception e) {
                BmlStyle.logger.log(Level.WARNING, "import " + f.getName(), e);
                sb.append(f.getName()).append(": could not read it. ");
            }
        }
        return sb.toString().trim();
    }

    /** imports what is on the clipboard */
    public static String importClipboard() {
        try {
            Object o = java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().getData(java.awt.datatransfer.DataFlavor.stringFlavor);
            return importText(o == null ? "" : o.toString());
        } catch (Throwable t) {
            return "Could not read the clipboard.";
        }
    }
}
