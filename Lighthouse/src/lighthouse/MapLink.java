/*
 * Lighthouse - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package lighthouse;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The web map of the server you are on. Sklotopolis sends its link with the login text and with every /gps, so the number
 * of the map is always the right one, also after a new Infinity. Nothing is looked up on the internet.
 */
public final class MapLink {
    // only a line that starts with the link : a link in chat has the player's name in front
    private static final Pattern LINK = Pattern.compile("\\s*(https?://andistyr\\.github\\.io/wu-map/\\d{1,9}/)#(spawn-point|\\d+_\\d+)\\s*");
    /** the server's name can come just after its login text */
    private static final long SETTLE_MS = 3000;

    private static String waiting, waitingFrom;
    private static boolean login;
    private static long waitingSince;
    private static String link, linkServer;

    private MapLink() {
    }

    /** start of HeadsUpDisplay.textMessage, for a line in one colour */
    public static void text(String window, String text) {
        try {
            if (text == null || window == null || !window.startsWith(":") || !text.contains("/wu-map/")) return;
            Matcher m = LINK.matcher(text);
            if (m.matches()) found(m.group(1), m.group(2).startsWith("spawn"), Lamps.serverNow(), System.currentTimeMillis());
        } catch (RuntimeException e) {
            // never in the way of the game's own text
        }
    }

    /** the same for a line in more colours */
    public static void parts(String window, List<?> parts) {
        try {
            if (parts == null || window == null || !window.startsWith(":")) return;
            StringBuilder s = new StringBuilder();
            for (Object o : parts) s.append(((com.wurmonline.shared.util.MulticolorLineSegment) o).getText());
            text(window, s.toString());
        } catch (RuntimeException e) {
            // never in the way of the game's own text
        }
    }

    static synchronized void found(String address, boolean atLogin, String server, long now) {
        waiting = address;
        login = atLogin;
        waitingFrom = server;
        waitingSince = now;
    }

    /** the start of the map link for this server, or null when the server has not sent it */
    static synchronized String of(String server, long now) {
        if (waiting != null && (server.equals(waitingFrom) || Math.abs(now - waitingSince) >= SETTLE_MS)) {
            // a /gps just before a trip to another server belongs to the old one
            if (login || server.equals(waitingFrom)) {
                link = waiting;
                linkServer = server;
            }
            waiting = null;
        }
        return !server.isEmpty() && server.equals(linkServer) ? link : null;
    }
}
