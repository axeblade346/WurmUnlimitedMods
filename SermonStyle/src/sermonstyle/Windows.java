/*
 * Sermon Style - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package sermonstyle;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.logging.Level;

/**
 * Which server BML window the game is building right now. The game builds a window in one go inside
 * ServerConnectionListenerClass.showBMLForm, so the kind is set at its start and cleared at its end.
 */
public final class Windows {

    public static final int NONE = 0, TRACKER = 1, HISTORY = 2;
    private static int building = NONE;

    private Windows() { }

    /** called first thing in showBMLForm; returns the BML to use (unchanged for now) */
    public static String begin(String title, String bml) {
        building = NONE;
        if (!Settings.enabled || bml == null) return bml;
        try {
            if (title != null && !Settings.historyTitle.isEmpty() && title.contains(Settings.historyTitle)) building = HISTORY;
            else if (!Settings.trackerMatch.isEmpty() && bml.contains(Settings.trackerMatch)) building = TRACKER;
            String d = Settings.dumpBml;
            if ("all".equals(d) || (("sermon".equals(d) || "true".equals(d)) && building != NONE)) dump(title, bml);
        } catch (Throwable t) {
            SermonStyleMod.logger.log(Level.WARNING, "Could not check a BML window", t);
        }
        return bml;
    }

    public static void end() { building = NONE; }

    public static int building() { return building; }

    public static boolean active() { return building != NONE; }

    private static void dump(String title, String bml) {
        try {
            File dir = new File("mods" + File.separator + "sermonstyle" + File.separator + "bml-dump");
            if (!dir.isDirectory() && !dir.mkdirs()) return;
            String safe = (title == null ? "untitled" : title).replaceAll("[^A-Za-z0-9 _.-]", "_").trim();
            if (safe.isEmpty()) safe = "untitled";
            if (safe.length() > 60) safe = safe.substring(0, 60);
            String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
            File f = new File(dir, safe + "-" + stamp + ".bml");
            try (Writer w = new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8)) {
                w.write("<!-- title: " + title + " -->\n");
                w.write(bml);
            }
        } catch (Exception e) {
            SermonStyleMod.logger.log(Level.FINE, "Could not save a BML dump", e);
        }
    }
}
