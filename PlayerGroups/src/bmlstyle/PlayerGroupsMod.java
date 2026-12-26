package bmlstyle;

import javassist.ClassPool;
import javassist.CtClass;
import javassist.CtMethod;
import org.gotti.wurmunlimited.modloader.classhooks.HookManager;
import org.gotti.wurmunlimited.modloader.interfaces.Configurable;
import org.gotti.wurmunlimited.modloader.interfaces.Initable;
import org.gotti.wurmunlimited.modloader.interfaces.PreInitable;
import org.gotti.wurmunlimited.modloader.interfaces.WurmClientMod;
import org.gotti.wurmunlimited.modsupport.console.ModConsole;

import java.io.File;
import java.util.Locale;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class PlayerGroupsMod implements WurmClientMod, Configurable, PreInitable, Initable {

    private static final Logger LOG = Logger.getLogger("PlayerGroups");
    private static final String GUI = "com.wurmonline.client.renderer.gui.";
    private static final NameColourProvider COLOURS = new NameColourProvider() {
        @Override
        public int colour(String context, String name) {
            if (!PlayerGroupsSettings.enabled) return -1;
            if ("chat".equalsIgnoreCase(context) && !PlayerGroupsSettings.groupsInChat) return -1;
            if ("list".equalsIgnoreCase(context) && !PlayerGroupsSettings.groupsInLists) return -1;
            if ("window".equalsIgnoreCase(context) && !PlayerGroupsSettings.groupsInWindows) return -1;
            return Groups.colour(name);
        }

        @Override
        public java.util.List<int[]> find(String context, String text) {
            if (!PlayerGroupsSettings.enabled || !PlayerGroupsSettings.groupsInChat
                    || !"chat".equalsIgnoreCase(context)) return java.util.Collections.emptyList();
            return Groups.find(text);
        }

        @Override
        public void seen(String name) { Groups.seen(name); }
    };
    private static final ChatDecorator CHAT = new PlayerGroupsChat();

    @Override
    public void configure(Properties properties) {
        Properties p = new Properties();
        p.putAll(properties);
        File ownSettings = new File("mods", "playergroups.properties");
        if (!ownSettings.isFile()) {
            Properties legacy = Settings.read(new File("mods", "bmlstyle.properties"));
            if (legacy != null) {
                for (String key : new String[]{"groups", "groupsInChat", "groupsInLists", "groupsInWindows"}) {
                    if (legacy.containsKey(key)) {
                        String target = "groups".equals(key) ? "enabled" : key;
                        if (!p.containsKey(target)) p.setProperty(target, legacy.getProperty(key));
                    }
                }
            }
        }
        PlayerGroupsSettings.load(p);
    }

    @Override
    public void preInit() {
        ClassPool pool = HookManager.getInstance().getClassPool();
        hook("Local player list", () -> {
            CtClass cmm = pool.get(GUI + "ChatManagerManager");
            cmm.getDeclaredMethod("addCreature").insertBefore("bmlstyle.Groups.localAdded($2);");
            cmm.getDeclaredMethod("removeCreature").insertBefore("bmlstyle.Groups.localRemoved($2);");
            cmm.getDeclaredMethod("reconnected").insertBefore("bmlstyle.Groups.localCleared();");
        });
        final String HELP = GUI + "PlayerGroupsGui";
        hook("player groups in the name menu", () -> pool.get(GUI + "WurmTextPanel").instrument(new javassist.expr.ExprEditor() {
            @Override
            public void edit(javassist.expr.NewExpr e) throws javassist.CannotCompileException {
                if (e.getClassName().equals(GUI + "WurmPopup$WPopupDeadButton")) {
                    e.replace("{ if ($3 != null && $3.id != null && $3.id.startsWith(\"nick_\")) " + HELP + ".nickMenu($3, $2); $_ = $proceed($$); }");
                }
            }
        }));
        hook("main menu entry", () -> {
            pool.get(GUI + "HeadsUpDisplay").getDeclaredMethod("init").insertAfter(HELP + ".addMenu(this.mainMenu);");
            pool.get(GUI + "MainMenu").getDeclaredMethod("buttonClicked")
                    .insertBefore("if (" + HELP + ".menuClicked((" + GUI + "WurmComponent) this.buttonMap.get($1))) return;");
        });
        hook("Player groups rows line up", () -> pool.get(GUI + "WurmArrayPanel").getDeclaredMethod("performLayout")
                .insertAfter("if (this.dir == 1) " + HELP + ".centerRow(this);"));
        hook("player member lists", () -> {
            CtClass tab = pool.get(GUI + "DefaultTab");
            String recolour = "{ float[] c = bmlstyle.BmlStyle.groupListColour($1); if (c != null && this.memberList.contains($1)) {"
                    + " this.memberList.removeLine($1); this.memberList.addLine($1, c[0], c[1], c[2]); this.memberList.sort(); } }";
            tab.getDeclaredMethod("addMember").insertAfter(recolour);
            tab.getDeclaredMethod("setMemberNameColor").insertAfter(recolour);
        });
    }

    private interface Hook { void run() throws Exception; }

    private static void hook(String what, Hook hook) {
        try {
            hook.run();
        } catch (Throwable t) {
            LOG.log(Level.WARNING, "PlayerGroups: could not add " + what + " (that part will do nothing)", t);
        }
    }

    @Override
    public void init() {
        Groups.load();
        StaffRoster.loadApproved();
        EventMode.load();
        BmlStyle.registerNameColourProvider(COLOURS);
        BmlStyle.registerChatDecorator(CHAT);
        BmlStyle.onReload(() -> {
            if (!PlayerGroupsSettings.reload()) LOG.warning("Could not read mods/playergroups.properties");
            Groups.load();
            StaffRoster.loadApproved();
            EventMode.load();
        });
        StaffRoster.checkSourceAtStartup();
        ModConsole.addConsoleListener((input, silent) -> console(input));
        LOG.info("PlayerGroups loaded");
    }

    private static boolean console(String input) {
        if (input == null) return false;
        String s = input.trim().toLowerCase(Locale.ROOT);
        if (!s.equals("playergroups") && !s.startsWith("playergroups ")) return false;
        if (s.equals("playergroups import")) {
            System.out.println("[PlayerGroups] " + AltsImport.importFolder());
        } else if (s.equals("playergroups reload")) {
            if (!PlayerGroupsSettings.reload()) System.out.println("[PlayerGroups] Could not read mods/playergroups.properties");
            Groups.load();
            StaffRoster.loadApproved();
            System.out.println("[PlayerGroups] Local settings and approved roster reloaded.");
        } else {
            BmlStyle.openGroups();
        }
        return true;
    }

    @Override
    public String getVersion() { return "1.4.1"; }

    public static void openGroups() { BmlStyle.openGroups(); }

    /** true when the main menu entry and the name menu are wanted (read by PlayerGroupsGui) */
    public static boolean menusOn() { return PlayerGroupsSettings.enabled && PlayerGroupsSettings.groupsMenu; }
}
