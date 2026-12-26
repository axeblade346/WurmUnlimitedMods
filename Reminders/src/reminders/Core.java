package reminders;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/** What is remembered and when something is told, for the character that is playing. No game classes here. */
final class Core {

    private static final Logger logger = Logger.getLogger("Reminders");
    private static final Pattern PRAYED = Pattern.compile("You finish your prayer( to .+)?\\.");
    private static final Pattern MEDITATED = Pattern.compile("You finish your meditation\\.");
    /** after a login the screen is still filling : a reminder in the first seconds would be missed */
    static final long SETTLE = 10000;
    static final long PRAYER_SERVER = 20 * 60000L, MEDITATION_SERVER = 30 * 60000L;

    private final Store store;
    final Timer prayer = new Timer(PRAYER_SERVER), meditation = new Timer(MEDITATION_SERVER);
    private Favor favor = new Favor();
    private Path file;          // null until a character is in the game
    private long since;

    Core(Store store) {
        this.store = store;
    }

    boolean playing() {
        return file != null;
    }

    /** Called often; does something only when another character (or server) is playing than before. */
    boolean player(String server, String name, long now) {
        Path f = store.file(server, name);
        if (f.equals(file)) return false;
        long[] t = new long[2];
        try {
            t = store.load(f);
        } catch (Exception e) {
            logger.log(Level.WARNING, "The saved times could not be read : " + f, e);
        }
        prayer.load(t[0], now);
        meditation.load(t[1], now);
        favor = new Favor();
        file = f;
        since = now;
        return true;
    }

    /** a line of the Event tab */
    void event(String tab, String text, long now) {
        if (file == null || text == null || !(":Event".equals(tab) || "Event".equals(tab))) return;
        text = text.trim();
        boolean counted = PRAYED.matcher(text).matches() ? prayer.finished(now, Config.prayerWait)
                : MEDITATED.matcher(text).matches() && meditation.finished(now, Config.meditationWait);
        if (counted) save();
    }

    void forget() {
        prayer.last = meditation.last = 0;
        save();
    }

    private void save() {
        try {
            store.save(file, prayer.last, meditation.last);
        } catch (Exception e) {
            logger.log(Level.WARNING, "The time could not be saved : " + file, e);
        }
    }

    /** the reminders to show now; value and most are the favor you have and can have, most 0 = not known */
    List<String> tick(float value, float most, long now) {
        List<String> say = new ArrayList<>();
        if (file == null || !Config.enabled || now - since < SETTLE) return say;
        if (Config.prayer && prayer.due(now, Config.prayerWait, Config.repeat))
            say.add("Time to pray : your last prayer was " + time(now - prayer.last) + " ago.");
        if (Config.meditation && meditation.due(now, Config.meditationWait, Config.repeat))
            say.add("Time to meditate : your last meditation was " + time(now - meditation.last) + " ago.");
        if (Config.cast && favor.due(value, most, Config.castLevel, now, Config.repeat))
            say.add("Time to cast : your favor is " + (value >= most - 0.01f ? "full" : "up") + " (" + (int) (value + 0.01f) + ").");
        return say;
    }

    static String time(long ms) {
        long m = ms / 60000;
        if (m < 1) return "less than a minute";
        if (m < 60) return m + " min";
        if (m < 48 * 60) return m / 60 + " h " + m % 60 + " min";
        return m / 1440 + " days";
    }

    String left(Timer t, long wait, long now) {
        if (t.last == 0) return "starts after your next one";
        long l = t.left(now, wait);
        return l == 0 ? "due now, last one " + time(now - t.last) + " ago" : "in " + time(l + 59999);
    }
}
