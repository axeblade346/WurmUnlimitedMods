package bmlstyle;

import java.io.File;
import java.util.Properties;

final class PlayerGroupsSettings {

    static volatile boolean enabled = true;
    static volatile boolean groupsInChat = true;
    static volatile boolean groupsInLists = true;
    static volatile boolean groupsInWindows = true;
    static volatile boolean rankTags = true;
    static volatile boolean groupsMenu = true;
    static volatile boolean trustedTags = true;
    static volatile int trustedColour = 0xA0F0C8;
    /** colour of the rank tags while event mode is on (bright teal 47,224,216) */
    static volatile int eventColour = 0x2FE0D8;
    /** staff names that are also words (Sklo = Sklotopolis, SkloGraphics): tagged and coloured only as the sender */
    static volatile java.util.Set<String> senderOnlyNames = new java.util.HashSet<>(java.util.Arrays.asList("sklo"));

    static boolean senderOnly(String name) {
        return name != null && senderOnlyNames.contains(name.trim().toLowerCase(java.util.Locale.ROOT));
    }

    static volatile String trustedFile = "mods" + File.separator + "selfhelp" + File.separator + "sheet" + File.separator + "Trusted.csv";

    private PlayerGroupsSettings() { }

    static void load(Properties p) {
        enabled = Settings.bool(p, "enabled", true);
        groupsInChat = Settings.bool(p, "groupsInChat", true);
        groupsInLists = Settings.bool(p, "groupsInLists", true);
        groupsInWindows = Settings.bool(p, "groupsInWindows", true);
        rankTags = Settings.bool(p, "rankTags", true);
        groupsMenu = Settings.bool(p, "groupsMenu", true);
        trustedTags = Settings.bool(p, "trustedTags", true);
        trustedColour = Settings.colour(p, "trustedColour", 0xA0F0C8);
        eventColour = Settings.colour(p, "eventColour", 0x2FE0D8);
        trustedFile = p.getProperty("trustedFile", trustedFile).trim();
        java.util.Set<String> so = new java.util.HashSet<>();
        for (String n : p.getProperty("senderOnlyNames", "Sklo").split(",")) if (!n.trim().isEmpty()) so.add(n.trim().toLowerCase(java.util.Locale.ROOT));
        senderOnlyNames = so;
    }

    static boolean reload() {
        Properties p = Settings.read(new File("mods", "playergroups.properties"));
        if (p == null) return false;
        load(p);
        return true;
    }
}
