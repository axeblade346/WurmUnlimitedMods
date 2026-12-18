/*
 * Sermon Style - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package sermonstyle;

import javassist.ClassPool;
import javassist.CtClass;
import javassist.CtConstructor;
import javassist.CtMethod;
import javassist.expr.ExprEditor;
import javassist.expr.MethodCall;
import org.gotti.wurmunlimited.modloader.classhooks.HookManager;
import org.gotti.wurmunlimited.modloader.interfaces.Configurable;
import org.gotti.wurmunlimited.modloader.interfaces.Initable;
import org.gotti.wurmunlimited.modloader.interfaces.PreInitable;
import org.gotti.wurmunlimited.modloader.interfaces.WurmClientMod;

import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Sermon Style: makes Sklotopolis' sermon tracker easier to read, client side only.
 * - Sermon tracker and Sermon History windows (server BML): your name and alts in their own colours, empty slots
 *   dimmed, gains on a low / medium / high colour scale, Live map options style buttons, your own font.
 * - Sermon chat tab: each line split into colours (tracker tag, names, times, faith gained), the gain rounded,
 *   read lines not dimmed, your own font.
 * The server gets exactly the same answers as before: only how things are drawn changes.
 *
 * Like Autorun Lock, this class names none of the game's classes, and all hooks are code added before or after
 * the game's own (never registerHook), so other mods can still change the same methods.
 */
public class SermonStyleMod implements WurmClientMod, Configurable, PreInitable, Initable {

    static final Logger logger = Logger.getLogger("SermonStyle");
    private static final String GUI = "com.wurmonline.client.renderer.gui.";
    private static final String HELP = "com.wurmonline.client.renderer.gui.SermonStyleGui";

    @Override
    public void configure(Properties p) {
        Settings.load(p);
    }

    @Override
    public void preInit() {
        apply(HookManager.getInstance().getClassPool());
    }

    /** all the changes to the game's classes (separate from preInit so a build check can run them) */
    static void apply(ClassPool pool) {
        // 1. every server BML window: note which kind is being built (and save it when dumpBml asks)
        hook("BML windows", () -> {
            CtClass scl = pool.get("com.wurmonline.client.comm.ServerConnectionListenerClass");
            CtMethod m = scl.getDeclaredMethod("showBMLForm");
            m.insertBefore("{ try { sermonstyle.Settings.setMe(this.world.getPlayer().getPlayerName()); } catch (Throwable t) { }"
                    + " $12 = sermonstyle.Windows.begin($2, $12); }");
            m.insertAfter("sermonstyle.Windows.end();", true);
        });
        // 2. the widgets of a BML window: name colours before a tag is read, buttons after
        hook("BML widgets", () -> {
            CtClass bml = pool.get(GUI + "BmlWindowComponent");
            CtMethod parse = bml.getDeclaredMethod("parse", new CtClass[]{pool.get("org.w3c.dom.Element")});
            parse.insertBefore(HELP + ".beforeParse($1);");
            parse.insertAfter(HELP + ".afterParse($1, $_);");
            bml.getDeclaredMethod("parseTreeRow").insertAfter(HELP + ".treeRow($_, $2);");
        });
        // 3. the chosen font for text panels and lists made while a sermon window is built
        hook("fonts", () -> {
            for (String cls : new String[]{"WurmTextPanel", "WurmTreeList"}) {
                for (CtConstructor c : pool.get(GUI + cls).getDeclaredConstructors()) {
                    c.insertAfter(HELP + ".newComponent(this);");
                }
            }
        });
        // 4. Live map options style buttons
        hook("buttons", () -> pool.get(GUI + "WButton").getDeclaredMethod("renderComponent")
                .insertBefore("if (" + HELP + ".renderButton(this, $1)) return;"));
        // 5. the Sermon chat tab: coloured lines
        hook("Sermon chat colours", () -> {
            CtClass scl = pool.get("com.wurmonline.client.comm.ServerConnectionListenerClass");
            for (CtMethod m : scl.getDeclaredMethods("textMessage")) {
                CtClass[] ps = m.getParameterTypes();
                if (ps.length == 6 && ps[4].getName().equals("java.lang.String")) {
                    m.insertBefore("{ java.util.List s = sermonstyle.SermonChat.line($1, $5);"
                            + " if (s != null) { this.textMessage($1, s, $6); return; } }");
                } else if (ps.length == 3 && ps[1].getName().equals("java.util.List")) {
                    m.insertBefore("{ java.util.List s = sermonstyle.SermonChat.recolour($1, $2); if (s != null) $2 = s; }");
                }
            }
            CtClass colours = pool.get("com.wurmonline.shared.util.ColorDefinitions");
            colours.getDeclaredMethod("getColor").insertBefore("{ float[] c = sermonstyle.Settings.palette($1); if (c != null) return c; }");
        });
        // 6. the Sermon tab: font, and read lines at full brightness
        hook("Sermon tab", () -> {
            for (CtConstructor c : pool.get(GUI + "DefaultTab").getDeclaredConstructors()) {
                CtClass[] ps = c.getParameterTypes();
                if (ps.length >= 2 && ps[1].getName().equals("java.lang.String")) c.insertAfter(HELP + ".tabMade($2, this.textList);");
            }
            pool.get(GUI + "WurmTextPanel").instrument(new ExprEditor() {
                @Override
                public void edit(MethodCall call) throws javassist.CannotCompileException {
                    if (call.getMethodName().equals("renderLine") && call.getClassName().startsWith(GUI + "WurmTextPanel$")) {
                        call.replace("$proceed($1, $2, $3, $4, $5 && !" + HELP + ".noDim(this));");
                    }
                }
            });
        });
    }

    private interface Hook { void run() throws Exception; }

    static int failures = 0;

    private static void hook(String what, Hook h) {
        try {
            h.run();
        } catch (Throwable t) {
            failures++;
            logger.log(Level.WARNING, "Sermon Style: could not add " + what + " (that part will do nothing)", t);
        }
    }

    @Override
    public void init() {
        try {
            org.gotti.wurmunlimited.modsupport.console.ModConsole.addConsoleListener((input, silent) -> console(input));
        } catch (Throwable t) {
            logger.log(Level.WARNING, "Could not add the console command", t);
        }
        logger.info("Sermon Style " + getVersion() + " loaded");
    }

    private static boolean console(String input) {
        if (input == null) return false;
        String s = input.trim().toLowerCase(java.util.Locale.ENGLISH);
        if (!s.startsWith("sermonstyle")) return false;
        if (s.endsWith("reload")) {
            boolean ok = Settings.reload();
            if (ok) {
                try { Class.forName(HELP).getMethod("settingsChanged").invoke(null); } catch (Throwable ignored) { }
            }
            System.out.println("[SermonStyle] " + (ok ? "settings reloaded" : "could not read mods/sermonstyle.properties"));
        } else {
            System.out.println("[SermonStyle] " + getVersionText() + " - you: " + (Settings.me().isEmpty() ? "(not known yet)" : Settings.me())
                    + ". Commands: sermonstyle reload");
        }
        return true;
    }

    private static String getVersionText() { return "Sermon Style 0.2"; }

    @Override
    public String getVersion() {
        return "0.2";
    }
}
