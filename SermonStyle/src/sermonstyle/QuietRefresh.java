/*
 * Sermon Style - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package sermonstyle;

import com.wurmonline.client.comm.SimpleServerConnectionClass;
import com.wurmonline.client.renderer.gui.BmlWindowComponent;
import com.wurmonline.client.renderer.gui.HeadsUpDisplay;
import com.wurmonline.shared.constants.PlayerAction;

/**
 * Quiet refresh of the sermon tracker. When you open the tracker, the request that opened it (the action or
 * command you sent just before) is remembered. While that tracker window stays open, the same request is sent
 * again every refreshSeconds (60 at the least), and the answer is put into the open window: no new window, no
 * pop-up, no focus change. It stops when you close the window, or when the server does not answer twice.
 * All methods called from game code are public (game classes may not call package-private methods).
 */
public final class QuietRefresh {

    private static final long MATCH_MS = 3000, ANSWER_MS = 15000;

    // the last request you sent (single action, multi action or slash command)
    private static int lastKind;
    private static long lastAt, lastSource, lastTarget;
    private static long[] lastTargets;
    private static PlayerAction lastAction;
    private static String lastWin, lastMsg;

    // the request that opened the open tracker
    private static int kind;
    private static long source, target;
    private static long[] targets;
    private static PlayerAction action;
    private static String win, msg;

    private static short id = -1;
    private static BmlWindowComponent window;
    private static long next, sentAt;
    private static int misses;
    private static boolean building, sending;

    private QuietRefresh() { }

    public static void sentSingle(long s, long t, PlayerAction a) {
        if (sending) return;
        lastKind = 1; lastSource = s; lastTarget = t; lastTargets = null; lastAction = a; lastAt = System.currentTimeMillis();
    }

    public static void sentMulti(long s, long[] t, PlayerAction a) {
        if (sending) return;
        lastKind = 2; lastSource = s; lastTargets = t == null ? null : t.clone(); lastAction = a; lastAt = System.currentTimeMillis();
    }

    public static void sentChat(String w, String m) {
        if (sending || m == null) return;
        String t = m.trim();
        if (!t.startsWith("/") && !t.startsWith("#")) return;
        lastKind = 3; lastWin = w; lastMsg = m; lastAt = System.currentTimeMillis();
    }

    private static boolean on() {
        return SermonStyleMod.quietOk && Settings.enabled && Settings.quietRefresh;
    }

    static boolean isTracker(String title, String bml) {
        if (bml == null || Settings.trackerMatch.isEmpty() || !bml.contains(Settings.trackerMatch)) return false;
        if (title != null) {
            if (!Settings.historyTitle.isEmpty() && title.contains(Settings.historyTitle)) return false;
            if (!Settings.warningTitle.isEmpty() && title.contains(Settings.warningTitle)) return false;
        }
        return true;
    }

    /**
     * A server window is about to be shown. Returns the id to show it with: the open tracker's id when this is the
     * answer to our refresh (the game then fills the open window instead of opening a new one), else newId.
     */
    public static short form(HeadsUpDisplay hud, short newId, String title, String bml) {
        building = false;
        try {
            if (!on() || !isTracker(title, bml)) return newId;
            building = true;
            long now = System.currentTimeMillis();
            if (sentAt > 0 && now - sentAt < ANSWER_MS && window != null && hud != null && hud.getBmlWindow(id) == window) {
                sentAt = 0;
                misses = 0;
                com.wurmonline.client.renderer.gui.BmlStyleGui.forget(window);
                return id;
            }
            // opened (or changed) by you or the server
            sentAt = 0;
            misses = 0;
            id = newId;
            if (lastKind != 0 && now - lastAt < MATCH_MS) {
                kind = lastKind; source = lastSource; target = lastTarget; targets = lastTargets; action = lastAction;
                win = lastWin; msg = lastMsg;
            }
            next = now + Settings.refreshSeconds * 1000L;
        } catch (Throwable t) {
            building = false;
        }
        return newId;
    }

    /** after the window is shown */
    public static void built(HeadsUpDisplay hud, short shownId) {
        if (!building) return;
        building = false;
        try {
            if (hud != null && shownId == id) window = hud.getBmlWindow(id);
        } catch (Throwable ignored) {
        }
    }

    private static void stop() {
        kind = 0; window = null; id = -1; sentAt = 0; misses = 0; targets = null; action = null; win = null; msg = null;
    }

    /** every frame: sends the request again when it is time, only while the tracker is open */
    public static void tick(HeadsUpDisplay hud) {
        if (window == null) return;
        try {
            if (!on() || kind == 0 || hud == null || hud.getBmlWindow(id) != window) { stop(); return; }
            long now = System.currentTimeMillis();
            if (sentAt > 0) {
                if (now - sentAt > ANSWER_MS) {
                    sentAt = 0;
                    if (++misses >= 2) stop();
                }
                return;
            }
            if (now < next) return;
            next = now + Settings.refreshSeconds * 1000L;
            SimpleServerConnectionClass c = hud.getWorld().getServerConnection();
            if (c == null) return;
            sending = true;
            try {
                if (kind == 1) c.sendSingleAction(source, target, action);
                else if (kind == 2) c.sendAction(source, targets, action);
                else if (kind == 3) c.sendmessage5(win, msg);
                else return;
                sentAt = now;
            } finally {
                sending = false;
            }
        } catch (Throwable t) {
            stop();
        }
    }
}
