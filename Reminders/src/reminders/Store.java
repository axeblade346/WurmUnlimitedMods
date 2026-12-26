package reminders;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** The saved times : one small file for each character on each server, so clients running side by side never share one. */
final class Store {

    private final Path folder;

    Store(Path folder) {
        this.folder = folder;
    }

    Path file(String server, String player) {
        return folder.resolve(safe(server) + "_" + safe(player) + ".txt");
    }

    private static String safe(String s) {
        return s.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9.-]", "-");
    }

    /** {last prayer, last meditation}, 0 for one that is not known */
    long[] load(Path file) throws java.io.IOException {
        long[] t = new long[2];
        if (!Files.exists(file)) return t;
        for (String line : Files.readAllLines(file, StandardCharsets.ISO_8859_1)) {
            String[] p = line.split("=", 2);
            if (p.length != 2) continue;
            int i = p[0].trim().equals("lastPrayer") ? 0 : p[0].trim().equals("lastMeditation") ? 1 : -1;
            try {
                if (i >= 0) t[i] = Long.parseLong(p[1].trim());
            } catch (NumberFormatException e) {
                // a damaged line counts as not known
            }
        }
        return t;
    }

    void save(Path file, long prayer, long meditation) throws java.io.IOException {
        Files.createDirectories(folder);
        List<String> lines = Arrays.asList(
                "# Written by the Reminders mod. Times are real clock time in milliseconds, 0 = not known.",
                "# Last prayer : " + (prayer == 0 ? "not known" : new Date(prayer)),
                "# Last meditation : " + (meditation == 0 ? "not known" : new Date(meditation)),
                "lastPrayer=" + prayer,
                "lastMeditation=" + meditation);
        // never leaves half a file behind when the game is closed or crashes
        Path part = file.resolveSibling(file.getFileName() + "." + Long.toHexString(System.nanoTime()) + ".part");
        Files.write(part, lines, StandardCharsets.ISO_8859_1);
        Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
    }
}
