/*
 * BML Style - a shared client library for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package bmlstyle;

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

import java.util.Locale;
import java.util.Properties;
import java.util.logging.Level;

/**
 * BML Style's mod-loader entry. Adds the hooks every rule uses; names none of the game's classes itself, and only
 * adds code before or after the game's own (never registerHook), so other mods can still change the same methods.
 */
public class BmlStyleMod implements WurmClientMod, Configurable, PreInitable, Initable {

    private static final String GUI = "com.wurmonline.client.renderer.gui.";
    private static final String HELP = GUI + "BmlStyleGui";
    static int failures = 0;

    @Override
    public void configure(Properties p) {
        BmlStyle.settings.load(p);
    }

    @Override
    public void preInit() {
        apply(HookManager.getInstance().getClassPool());
    }

    static void apply(ClassPool pool) {
        hook("server windows", () -> {
            CtMethod m = pool.get("com.wurmonline.client.comm.ServerConnectionListenerClass").getDeclaredMethod("showBMLForm");
            m.insertBefore("{ try { bmlstyle.BmlStyle.setMe(this.world.getPlayer().getPlayerName()); } catch (Throwable t) { }"
                    + " $12 = bmlstyle.BmlStyle.begin($2, $12); }");
            m.insertAfter(HELP + ".windowBuilt(this.world.getHud(), $1);");
            m.insertAfter("bmlstyle.BmlStyle.end();", true);
        });
        hook("window widgets", () -> {
            CtClass bml = pool.get(GUI + "BmlWindowComponent");
            CtMethod parse = bml.getDeclaredMethod("parse", new CtClass[]{pool.get("org.w3c.dom.Element")});
            parse.insertBefore(HELP + ".beforeParse($1);");
            parse.insertAfter(HELP + ".afterParse($1, $_);");
        });
        hook("window fonts", () -> {
            for (String cls : new String[]{"WurmTextPanel", "WurmTreeList"}) {
                for (CtConstructor c : pool.get(GUI + cls).getDeclaredConstructors()) c.insertAfter(HELP + ".newComponent(this);");
            }
        });
        hook("live timers", () -> pool.get(GUI + "HeadsUpDisplay").getDeclaredMethod("gameTick")
                .insertAfter(HELP + ".tick(this);"));
        hook("buttons", () -> pool.get(GUI + "WButton").getDeclaredMethod("renderComponent")
                .insertBefore("if (" + HELP + ".renderButton(this, $1)) return;"));
        hook("chat colours", () -> {
            CtClass scl = pool.get("com.wurmonline.client.comm.ServerConnectionListenerClass");
            for (CtMethod m : scl.getDeclaredMethods("textMessage")) {
                CtClass[] ps = m.getParameterTypes();
                if (ps.length == 6 && ps[4].getName().equals("java.lang.String")) {
                    m.insertBefore("{ if (bmlstyle.ChatHook.emoji($5)) { $5 = bmlstyle.ChatHook.plain($1, $2, $3, $4, $5); } else { java.util.List s = bmlstyle.ChatHook.line($1, $2, $3, $4, $5); if (s != null) { this.textMessage($1, s, $6); return; } } }");
                } else if (ps.length == 3 && ps[1].getName().equals("java.util.List")) {
                    m.insertBefore("{ java.util.List s = bmlstyle.ChatHook.recolour($1, $2); if (s != null) $2 = s; }");
                }
            }
            // chat text is drawn with com.wurmonline.client.settings.ColorDefinitions (client.jar), not the shared one
            // (1.3 hooked only the shared one, so every BML Style colour code was drawn black: fixed in 1.5)
            pool.get("com.wurmonline.client.settings.ColorDefinitions").getDeclaredMethod("getColor")
                    .insertBefore("{ float[] c = bmlstyle.BmlStyle.palette($1); if (c != null) return c; }");
            // the Event and Combat tabs lose their colours when the game's multi-colour option says so: keep ours
            for (CtMethod m : pool.get(GUI + "ChatManagerManager").getDeclaredMethods("textMessage")) {
                m.instrument(new ExprEditor() {
                    @Override
                    public void edit(MethodCall c) throws javassist.CannotCompileException {
                        if (c.getMethodName().equals("setColor") && c.getClassName().endsWith("MulticolorLineSegment")) {
                            c.replace("if ($0.getColor() < 40) $proceed($$);");
                        }
                    }
                });
            }
        });
        hook("chat tabs", () -> {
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

    private static void hook(String what, Hook h) {
        try {
            h.run();
        } catch (Throwable t) {
            failures++;
            BmlStyle.logger.log(Level.WARNING, "BML Style: could not add " + what + " (that part will do nothing)", t);
        }
    }

    @Override
    public void init() {
        try {
            org.gotti.wurmunlimited.modsupport.console.ModConsole.addConsoleListener((input, silent) -> console(input));
        } catch (Throwable t) {
            BmlStyle.logger.log(Level.WARNING, "Could not add the console command", t);
        }
        BmlStyle.logger.info("BML Style " + getVersion() + " loaded");
    }

    /** "bmlstyle reload" reads bmlstyle.properties again and tells every mod that listens */
    private static boolean console(String input) {
        if (input == null) return false;
        String s = input.trim().toLowerCase(Locale.ENGLISH);
        if (!s.startsWith("bmlstyle")) return false;
        if (s.endsWith("reload")) {
            boolean ok = BmlStyle.settings.reload();
            BmlStyle.reloaded();
            System.out.println("[BmlStyle] " + (ok ? "settings reloaded" : "could not read mods/bmlstyle.properties"));
        } else if (s.endsWith("groups")) {
            BmlStyle.openGroups();
        } else {
            System.out.println("[BML Style] BML Style " + BmlStyle.VERSION + ". Commands: bmlstyle reload, bmlstyle groups");
        }
        return true;
    }

    @Override
    public String getVersion() { return BmlStyle.VERSION; }
}
