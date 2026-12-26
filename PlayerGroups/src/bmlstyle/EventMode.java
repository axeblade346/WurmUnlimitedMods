package bmlstyle;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

final class EventMode {

    private static final long TWO_HOURS = 2L * 60L * 60L * 1000L;
    private static final long TEN_MINUTES = 10L * 60L * 1000L;
    private static final File FILE = new File("mods" + File.separator + "playergroups", "event-mode.properties");
    private static final Logger LOG = Logger.getLogger("PlayerGroups");
    private static volatile long startedAt, endsAt;

    private EventMode() { }

    static synchronized void load() {
        startedAt = 0;
        endsAt = 0;
        if (!FILE.isFile()) return;
        Properties p = new Properties();
        try (java.io.FileInputStream in = new java.io.FileInputStream(FILE)) {
            p.load(in);
            startedAt = Long.parseLong(p.getProperty("startedAt", "0"));
            endsAt = Long.parseLong(p.getProperty("endsAt", "0"));
            if (endsAt <= System.currentTimeMillis()) { startedAt = 0; endsAt = 0; }
        } catch (Exception e) {
            startedAt = 0;
            endsAt = 0;
            LOG.log(Level.WARNING, "Could not read the persisted event mode", e);
        }
    }

    static synchronized boolean startEvent() { return start(TWO_HOURS); }

    static synchronized boolean startTest() { return start(TEN_MINUTES); }

    private static boolean start(long duration) {
        long now = System.currentTimeMillis();
        long newEndsAt = now + duration;
        Properties p = new Properties();
        p.setProperty("startedAt", Long.toString(now));
        p.setProperty("endsAt", Long.toString(newEndsAt));
        Path target = FILE.toPath();
        Path temp = target.resolveSibling(target.getFileName().toString() + ".tmp");
        try {
            Files.createDirectories(target.getParent());
            try (OutputStream out = new FileOutputStream(temp.toFile())) {
                p.store(out, "PlayerGroups event mode timestamps");
            }
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            startedAt = now;
            endsAt = newEndsAt;
            return true;
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Could not persist event mode timestamps", e);
            try { Files.deleteIfExists(temp); } catch (Exception cleanup) { LOG.log(Level.FINE, "Could not remove temporary event-mode file", cleanup); }
            return false;
        }
    }

    static boolean active() { return endsAt > System.currentTimeMillis(); }

    static int tagColour(int normal) { return active() ? PlayerGroupsSettings.eventColour : normal; }

    static long startedAt() { return startedAt; }
    static long endsAt() { return endsAt; }
    static long testDuration() { return TEN_MINUTES; }
}
