package gmexec;

import com.wurmonline.client.renderer.gui.HeadsUpDisplay;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Properties;

/**
 * GM exec - by Axeblade. Runs the GM "#" lines of a console exec file one by one with a pause between them,
 * because the server only takes the first of several chat lines that arrive at the same moment.
 * Safe by design: it stays locked until the server's own Event message says this is Axeblade's test server,
 * it locks again on every new login or reconnect, and it only ever sends lines that start with "#"
 * (GM commands, which do nothing without GM power). Every other line is skipped, so it can't run actions or binds.
 */
public final class GmExec {
    static String unlockText = "This is a Test server for Axeblade mods";
    static int delayMs = 800;
    private static final int MIN_DELAY = 400;

    private static volatile boolean unlocked;
    private static volatile HeadsUpDisplay hud;
    private static final ArrayDeque<String> QUEUE = new ArrayDeque<>();
    private static long nextSend;
    private static String running;

    private GmExec() { }

    static void configure(Properties p) {
        String t = p.getProperty("unlockText");
        if (t != null && !t.trim().isEmpty()) unlockText = t.trim();
        try { delayMs = Math.max(MIN_DELAY, Integer.parseInt(p.getProperty("delayMs", String.valueOf(delayMs)).trim())); }
        catch (NumberFormatException e) { log("gmexec.properties : delayMs is not a number, using " + delayMs); }
    }

    /** the game's interface was made (new login): lock until the test-server message comes again */
    public static void hudReady(HeadsUpDisplay h) {
        hud = h;
        lock("new login");
    }

    /** the connection was made again: lock until the test-server message comes again */
    public static void reconnected() { lock("reconnect"); }

    private static synchronized void lock(String why) {
        if (unlocked) log("locked (" + why + ")");
        unlocked = false;
        QUEUE.clear();
        running = null;
    }

    /** every text line the server sends to a chat tab; only the Event tab can unlock */
    public static void text(String window, String message) {
        if (unlocked || window == null || message == null) return;
        if (!window.equalsIgnoreCase(":Event")) return;
        if (!message.contains(unlockText)) return;
        unlocked = true;
        log("unlocked : " + message.trim());
    }

    /** called once per game tick: sends the next queued line when its time has come */
    public static void tick() {
        String line;
        synchronized (GmExec.class) {
            if (!unlocked || QUEUE.isEmpty() || System.currentTimeMillis() < nextSend) return;
            line = QUEUE.poll();
            nextSend = System.currentTimeMillis() + delayMs;
            if (QUEUE.isEmpty()) { say("gmexec : " + running + " finished"); running = null; }
        }
        try {
            hud.getWorld().getServerConnection().sendmessage5(":Local", line);
        } catch (Throwable e) {
            log("could not send '" + line + "' : " + e);
        }
    }

    /** console: gmexec <file>, gmexec stop, gmexec */
    static boolean console(String input) {
        String[] a = input.trim().split("\\s+");
        if (a.length == 0 || !a[0].equalsIgnoreCase("gmexec")) return false;
        if (a.length == 1) {
            say("gmexec : " + (unlocked ? "unlocked (home test server)" : "locked - only works after the server says: " + unlockText)
                    + ", " + delayMs + " ms between lines. Use: gmexec <file> | gmexec stop");
            return true;
        }
        if (a[1].equalsIgnoreCase("stop")) {
            synchronized (GmExec.class) { int n = QUEUE.size(); QUEUE.clear(); running = null; say("gmexec : stopped, " + n + " lines dropped"); }
            return true;
        }
        if (!unlocked) { say("gmexec : locked - only works on the home test server (no test-server message this login)"); return true; }
        try {
            File f = com.wurmonline.client.WurmClientBase.getProfileManager().getScriptFile(a[1]);
            if (f == null || !f.exists()) { say("gmexec : " + a[1] + " not found in the configs folder"); return true; }
            int used = 0, skipped = 0;
            synchronized (GmExec.class) {
                for (String raw : Files.readAllLines(f.toPath(), StandardCharsets.UTF_8)) {
                    String l = raw.replace("﻿", "").trim();
                    if (l.isEmpty()) continue;
                    if (l.regionMatches(true, 0, "say ", 0, 4)) l = l.substring(4).trim();
                    if (l.startsWith("#") && l.length() > 1) { QUEUE.add(l); used++; }
                    else { skipped++; log("skipped (not a # command) : " + raw); }
                }
                // a second set while one is running joins the end of the queue; nextSend is not reset, so the
                // 1.5 s gap between lines is kept (resetting it let two lines go out together and the server dropped one)
                if (used > 0) running = running == null ? a[1] : running + " + " + a[1];
            }
            say("gmexec : " + a[1] + " - " + used + " GM lines queued" + (skipped > 0 ? ", " + skipped + " other lines skipped" : "")
                    + " (" + delayMs + " ms apart)");
        } catch (Throwable e) {
            say("gmexec : could not read " + a[1] + " : " + e.getMessage());
        }
        return true;
    }

    private static void say(String s) {
        System.out.println(s);
        log(s);
    }

    static synchronized void log(String s) {
        try (PrintWriter w = new PrintWriter(new FileWriter(new File("mods/gmexec/gmexec.log"), true))) {
            w.println(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()) + "  " + s);
        } catch (Exception ignored) { /* logging must never break the game */ }
    }
}
