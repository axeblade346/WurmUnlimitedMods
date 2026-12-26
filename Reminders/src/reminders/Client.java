package reminders;

import com.wurmonline.client.game.PlayerObj;
import com.wurmonline.client.game.SkillLogic;
import com.wurmonline.client.game.SkillLogicSet;
import com.wurmonline.client.game.World;
import com.wurmonline.client.renderer.gui.HeadsUpDisplay;
import com.wurmonline.shared.util.MulticolorLineSegment;

import java.nio.file.Paths;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Everything that touches the game. First used when the game's windows are made, never during start-up. */
public final class Client {

    private static final Logger logger = Logger.getLogger("Reminders");
    private static final Core core = new Core(new Store(Paths.get("mods", "reminders", "times")));
    private static final long EVERY = 500;
    private static HeadsUpDisplay hud;
    private static long next;
    private static boolean failed;

    private Client() {
    }

    /** end of HeadsUpDisplay.gameTick */
    public static void tick(HeadsUpDisplay h) {
        long now = System.currentTimeMillis();
        hud = h;
        if (now < next && next - now <= EVERY) return;
        next = now + EVERY;
        try {
            World world = h.getWorld();
            if (!player(world, now)) return;
            SkillLogic favor = SkillLogicSet.getSkill("favor"), faith = SkillLogicSet.getSkill("faith");
            boolean known = favor != null && faith != null;
            List<String> say = core.tick(known ? favor.getValue() : 0, known ? Math.min(100, faith.getValue()) : 0, now);
            for (String s : say) show(s);
            if (!say.isEmpty()) ring(world);
        } catch (Throwable t) {
            failed("The reminders", t);
        }
    }

    private static boolean player(World world, long now) throws java.io.IOException {
        PlayerObj me = world == null ? null : world.getPlayer();
        String name = me == null ? null : me.getPlayerName();
        String server = world == null ? null : world.getServerName();
        if (name == null || name.trim().isEmpty() || server == null || server.trim().isEmpty()) return false;
        // Mod Profiles can have put this character's own settings in place after the mods were loaded
        if (core.player(address(server), name, now)) Config.reload();
        return true;
    }

    /**
     * The address picked in the launcher : a character that sails from Infinity to Liberty keeps its prayer time, and
     * one with the same name on somebody else's server has its own. A home server's address can change, so its name is used.
     */
    private static String address(String server) {
        String ip = null;
        try {
            ip = (String) Class.forName("com.wurmonline.client.launcherfx.WurmMain").getMethod("getServerIp").invoke(null);
        } catch (Throwable t) {
            // started in another way : the server's name will do
        }
        return Address.key(ip, server);
    }

    /** start of HeadsUpDisplay.textMessage, for a line in one colour */
    public static void event(String tab, String text) {
        try {
            core.event(tab, text, System.currentTimeMillis());
        } catch (Throwable t) {
            failed("Reading the Event tab", t);
        }
    }

    /** the same for a line with several colours */
    public static void event(String tab, List<MulticolorLineSegment> parts) {
        if (parts == null || !(":Event".equals(tab) || "Event".equals(tab))) return;
        try {
            StringBuilder b = new StringBuilder();
            for (MulticolorLineSegment s : parts) b.append(s.getText());
            event(tab, b.toString());
        } catch (Throwable t) {
            failed("Reading the Event tab", t);
        }
    }

    private static void show(String text) {
        hud.addOnscreenMessage(text, 1f, 0.85f, 0.35f, (byte) 1);
        hud.textMessage(":Event", 1f, 0.85f, 0.35f, text);
    }

    private static void ring(World world) {
        if (!Config.sound) return;
        try {
            world.getSoundEngine().play("sound.bell.handbell", world.getPlayer().getPos(), 1f, 5f, 1f, true, false);
        } catch (Throwable t) {
            failed("The bell", t);
        }
    }

    private static void failed(String what, Throwable t) {
        if (failed) return;     // once is enough, this runs all the time
        failed = true;
        logger.log(Level.WARNING, what + " stopped working", t);
        say(what + " stopped working : " + t + ". Please send this line to Axeblade.");
    }

    private static void say(String s) {
        if (hud != null) hud.consoleOutput("Reminders : " + s);
        else logger.info(s);
    }

    static void command(String[] a) {
        String c = a.length > 1 ? a[1].toLowerCase() : "", v = a.length > 2 ? a[2].toLowerCase() : "";
        switch (c) {
            case "on": case "off":
                set("enabled", c);
                break;
            case "pray": case "prayer":
                set(v.equals("on") || v.equals("off") ? "prayer" : "prayerMinutes", v);
                break;
            case "meditate": case "meditation":
                set(v.equals("on") || v.equals("off") ? "meditation" : "meditationMinutes", v);
                break;
            case "cast": case "favor": case "favour":
                set(v.equals("on") || v.equals("off") ? "cast" : "castLevel", v);
                break;
            case "sound":
                set("sound", v);
                break;
            case "repeat":
                set("repeatMinutes", v.equals("off") ? "0" : v);
                break;
            case "test":
                if (hud == null || !core.playing()) {
                    say("log in first");
                    break;
                }
                show("This is how a reminder looks.");
                ring(hud.getWorld());
                break;
            case "forget":
                if (!core.playing()) {
                    say("log in first");
                    break;
                }
                core.forget();
                say("the last prayer and meditation of this character are forgotten. The reminders start again after the next one.");
                break;
            case "":
                status();
                break;
            default:
                say(c + " : not a command");
                help();
        }
    }

    private static void set(String key, String v) {
        String value = v.equals("on") ? "true" : v.equals("off") ? "false" : v;
        if (!Config.valid(key, value)) {
            say(key + " : \"" + v + "\" can not be used (" + (key.equals("castLevel") ? "on, off, full, a number up to 100, or a percentage such as 80%"
                    : key.equals("repeatMinutes") ? "off or 1 to 1440 minutes" : key.endsWith("Minutes") ? "on, off or 1 to 1440 minutes" : "on or off") + ")");
            return;
        }
        try {
            Config.set(key, value);
            say(key + " : " + value + " (saved in mods/reminders.properties)");
        } catch (Exception e) {
            logger.log(Level.WARNING, "Saving " + key, e);
            say(key + " : could not be saved (" + e + ")");
        }
    }

    private static void status() {
        long now = System.currentTimeMillis();
        say(Config.enabled ? "on" : "off (reminders on)");
        if (core.playing()) {
            say("prayer : " + (Config.prayer ? core.left(core.prayer, Config.prayerWait, now) : "off"));
            say("meditation : " + (Config.meditation ? core.left(core.meditation, Config.meditationWait, now) : "off"));
            SkillLogic f = SkillLogicSet.getSkill("favor"), m = SkillLogicSet.getSkill("faith");
            say("cast : " + (!Config.cast ? "off" : f == null || m == null ? "no favor on this character"
                    : "favor " + (int) (f.getValue() + 0.01f) + ", told at " + (Config.castLevel.equalsIgnoreCase("full") ? "full" : Config.castLevel)));
        }
        say("sound : " + (Config.sound ? "on" : "off") + ", repeat : " + (Config.repeat == 0 ? "off" : "every " + Config.get("repeatMinutes") + " min"));
        help();
    }

    private static void help() {
        say("commands : reminders on|off, reminders pray on|off|<minutes>, reminders meditate on|off|<minutes>, "
                + "reminders cast on|off|full|<favor>|<percent>%, reminders sound on|off, reminders repeat off|<minutes>, reminders test, reminders forget");
    }
}
