/*
 * SkloGraphics & Wurm HUD Remastered Compatibility Fix - a client mod for Wurm Unlimited, by Axeblade
 * (axeblade346 on the Sklotopolis forums).
 */
package remasterfix;

import javassist.CannotCompileException;
import javassist.ClassPath;
import javassist.ClassPool;
import javassist.CtClass;
import javassist.CtMethod;
import javassist.expr.ExprEditor;
import javassist.expr.MethodCall;
import org.gotti.wurmunlimited.modloader.classhooks.HookManager;
import org.gotti.wurmunlimited.modloader.interfaces.Configurable;
import org.gotti.wurmunlimited.modloader.interfaces.Initable;
import org.gotti.wurmunlimited.modloader.interfaces.ModEntry;
import org.gotti.wurmunlimited.modloader.interfaces.ModListener;
import org.gotti.wurmunlimited.modloader.interfaces.WurmClientMod;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.net.URL;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Lets SkloGraphics and Wurm HUD Remastered work together. It changes neither mod's files and holds no code of theirs.
 *
 * External windows: SkloGraphics hooks WurmComponent and WWindow in its init. The Remaster makes the game load both
 * during its configure, so SkloGraphics finds them loaded and switches the feature off. Mods configure in name order
 * and "remasterfix" comes before "wurm-hud-remastered", so SkloGraphics' own installer is run here for those two
 * classes only. Its init, later on, does the rest.
 *
 * The name must also stay before "skloGraphics" : init marks the two classes as changeable again just before it.
 */
public class RemasterFixMod implements WurmClientMod, Configurable, Initable, ModListener {

    private static final Logger logger = Logger.getLogger("RemasterFix");
    private static final String G = "com.wurmonline.client.renderer.gui.";
    private static final String INSTALLER = "com.sklotopolis.mod.client.graphics.core.ExternalHooks";
    private static final String EXTERNAL = G + "ExternalWindows";
    private static final String[] EARLY = {G + "WurmComponent", G + "WWindow"};
    private static final String HELPER = G + "RemasterFixHud";
    private static final String VEHICLE_CARD = "org.highreshealthbar.client.VehicleMetadataController";

    private boolean both;
    private boolean externalWindows = true;
    private boolean emojiButton = true;
    private boolean windowMenu = true;
    private boolean bothVersions = true;
    private boolean closeTabs = true;
    private boolean vehicleWindows = true;
    private boolean eventsWindow = true;
    private boolean early;
    private boolean done;

    @Override
    public void configure(Properties p) {
        externalWindows = on(p, "externalWindows");
        emojiButton = on(p, "emojiButton");
        windowMenu = on(p, "windowMenu");
        bothVersions = on(p, "bothVersions");
        closeTabs = on(p, "closeTabs");
        vehicleWindows = on(p, "vehicleWindows");
        eventsWindow = on(p, "eventsWindow");
        ClassPool pool = HookManager.getInstance().getClassPool();
        boolean remaster = pool.getOrNull("org.chamomilo.remastered.RemasteredMod") != null;
        boolean sklo = pool.getOrNull(INSTALLER) != null;
        both = remaster && sklo;
        if (!remaster) logger.info("Wurm HUD Remastered is not on, nothing to fix");
        else if (!sklo) logger.info("SkloGraphics 1.1 or newer is not on, only the window menus are fixed");
        windowMenu &= remaster;
        bothVersions &= remaster;
        if (both && externalWindows) earlyHooks(pool);
        if (remaster && vehicleWindows) vehicleHooks(pool);
        eventsWindow &= remaster;
        if (eventsWindow) eventsHooks(pool);
        if (both && externalWindows) outsideHooks(pool);
    }

    /**
     * The Remaster's Events window (Event, Friends, Skilltracker, Support, Skills) has no close button and no way out of
     * the game. This adds both, in the same row as its text size and opacity controls.
     */
    private void eventsHooks(ClassPool pool) {
        try {
            CtClass chat = pool.get(G + "HighResChatWindow");
            pool.get(G + "HighResEventsWindow");
            CtMethod place = chat.getDeclaredMethod("layoutControls");
            CtMethod width = chat.getDeclaredMethod("tabControlsWidth");
            CtMethod paint = chat.getDeclaredMethod("paintHeaderControls");
            CtMethod at = chat.getDeclaredMethod("headerControlAt");
            for (String f : new String[]{"minimize", "opacity", "increase", "decrease"}) chat.getDeclaredField(f);
            String only = "if (this instanceof " + G + "HighResEventsWindow) ";
            place.insertAfter(only + HELPER + ".placeBar(this.window, this.minimize, new " + G + "FlexComponent[] {"
                    + "this.minimize, this.opacity, this.increase, this.decrease});");
            // the buttons are as high as one row of tabs
            width.insertAfter(only + "$_ += " + HELPER + ".barWidth(this.window, " + G + "HighResChannelStrip.HEIGHT);");
            paint.insertAfter(only + HELPER + ".paintBar(this.window, $1);");
            at.insertAfter(only + "$_ = " + HELPER + ".barAt(this.window, $1, $2, $_);");
            logger.info("Events window buttons : ready");
        } catch (Throwable t) {
            logger.log(Level.WARNING, "Events window buttons : failed", t);
        }
    }

    /** SkloGraphics moves a window that is outside the game by the game's title bars only, not by the Remaster's. */
    private void outsideHooks(ClassPool pool) {
        try {
            pool.get(EXTERNAL).getDeclaredMethod("headerSpot").insertBefore("if (" + HELPER + ".titleBar($2)) return true;");
            logger.info("Moving the Remaster's windows outside the game : ready");
        } catch (Throwable t) {
            logger.log(Level.WARNING, "Moving the Remaster's windows outside the game : failed", t);
        }
    }

    /**
     * While the player rides a vehicle, the Remaster's vehicle card opens it on the server and hides the window that
     * comes back. The server only sends a window for a container that is not open yet, so the player's own Open then
     * shows nothing until the hidden one is closed. The card reads quality and damage from an examine as well, so the
     * hidden window is left out : the request is not sent, and no window is taken away any more.
     */
    private void vehicleHooks(ClassPool pool) {
        try {
            CtClass card = pool.get(VEHICLE_CARD);
            final int[] requests = {0};
            ExprEditor count = new ExprEditor() {
                @Override
                public void edit(MethodCall c) {
                    if (c.getMethodName().equals("runAs")) requests[0]++;
                }
            };
            CtMethod tick = card.getDeclaredMethod("tick");
            CtMethod capture = card.getDeclaredMethod("captureWindow");
            tick.instrument(count);
            if (requests[0] != 1) {
                logger.warning("Vehicle windows : failed, this Remaster version works differently");
                return;
            }
            capture.insertBefore("if (true) return false;");
            tick.instrument(new ExprEditor() {
                @Override
                public void edit(MethodCall c) throws CannotCompileException {
                    if (c.getMethodName().equals("runAs")) c.replace("{}");
                }
            });
            logger.info("Vehicle windows : ready");
        } catch (Throwable t) {
            logger.log(Level.WARNING, "Vehicle windows : failed", t);
        }
    }

    private static boolean on(Properties p, String key) {
        return Boolean.parseBoolean(p.getProperty(key, "true").trim());
    }

    private void earlyHooks(ClassPool pool) {
        try {
            for (String name : EARLY) {
                if (pool.get(name).isFrozen()) {
                    logger.warning("Windows cannot leave the game: another mod already loaded " + name);
                    return;
                }
            }
            try {
                Class.forName(INSTALLER, true, getClass().getClassLoader())
                        .getMethod("install", ClassPool.class).invoke(null, new TwoClassPool(pool));
            } catch (InvocationTargetException e) {
                // expected: TwoClassPool stops the installer right after the two classes
                if (!(e.getCause() instanceof CannotCompileException)) throw e;
            }
            early = calls(pool, EARLY[0], "setLocation2") && calls(pool, EARLY[0], "ensureVisible")
                    && calls(pool, EARLY[1], "createPositionHints") && calls(pool, EARLY[1], "restorePositionHints");
            if (early) logger.info("Window hooks of SkloGraphics are in before the Remaster loads the windows");
            else logger.warning("Windows cannot leave the game: this SkloGraphics version sets them up differently");
        } catch (Throwable t) {
            logger.log(Level.WARNING, "Windows cannot leave the game", t);
        }
    }

    private static boolean calls(ClassPool pool, String cls, String method) throws Exception {
        final boolean[] found = {false};
        CtMethod m = pool.get(cls).getDeclaredMethod(method);
        m.instrument(new ExprEditor() {
            @Override
            public void edit(MethodCall c) {
                if (c.getClassName().equals(EXTERNAL)) found[0] = true;
            }
        });
        return found[0];
    }

    /** Gives the installer the real two window classes and throwaway copies of everything else. */
    private static final class TwoClassPool extends ClassPool {
        private final ClassPool real;

        TwoClassPool(final ClassPool real) {
            super(null);
            this.real = real;
            appendClassPath(new ClassPath() {
                @Override
                public URL find(String name) {
                    // the first class the installer needs after the two window classes : hiding it ends the run there
                    return name.equals(G + "ExternalRender") ? null : real.find(name);
                }

                @Override
                public InputStream openClassfile(String name) {
                    try {
                        URL u = find(name);
                        return u == null ? null : u.openStream();
                    } catch (IOException e) {
                        return null;
                    }
                }

                // part of ClassPath in older javassist versions
                public void close() {
                }
            });
        }

        @Override
        public CtClass get(String name) throws javassist.NotFoundException {
            for (String n : EARLY) if (n.equals(name)) return real.get(name);
            return super.get(name);
        }
    }

    @Override
    public void init() {
        ClassPool pool = HookManager.getInstance().getClassPool();
        if (early) {
            try {
                for (String name : EARLY) {
                    CtClass c = pool.get(name);
                    // Loaded for certain, so the hooks SkloGraphics adds next cannot run a second time.
                    if (!c.isFrozen()) Class.forName(name, false, getClass().getClassLoader());
                    c.defrost();
                }
            } catch (Throwable t) {
                logger.log(Level.WARNING, "Windows cannot leave the game", t);
            }
        }
        if (both && emojiButton) hook(pool, "Emoji button", "HeadsUpDisplay", "gameTick", false, HELPER + ".tick(this.chatManager);");
        if (both && closeTabs) hook(pool, "Closing chat tabs with their X", "HeadsUpDisplay", "mousePressed", false,
                "if ($_ && $3 == 0 && " + HELPER + ".closeTab(this.mouseFocusComponent, $1, $2)) this.mouseFocusComponent = null;");
        if (windowMenu) hook(pool, "Right-click menu on the Remaster's title bars", "HeadsUpDisplay", "mousePressed", false,
                "if ($_ && $3 == 1) " + HELPER + ".rightPressed(this, this.popups, this.mouseFocusComponent, $1, $2);");
        if (eventsWindow) {
            hook(pool, "Dragging by a tab, press", "HeadsUpDisplay", "mousePressed", false, HELPER + ".tabPressed(this.mouseFocusComponent, $1, $2, $3);");
            hook(pool, "Dragging by a tab, drag", "HeadsUpDisplay", "mouseDragged", true,
                    "this.mouseFocusComponent = " + HELPER + ".tabDragged(this.mouseFocusComponent, $1, $2);");
        }
        if (bothVersions) {
            for (String menu : new String[]{"MainMenu", "HudSettings"}) {
                hook(pool, menu + " entries", menu, "registerComponent", false, HELPER + ".registered(this.reverseMap.get($2), $2);");
                hook(pool, menu + " choice of version", menu, "buttonClicked", true,
                        "if (" + HELPER + ".menuClicked($1, this.buttonMap.get($1))) return;");
            }
        }
    }

    private static void hook(ClassPool pool, String what, String cls, String method, boolean before, String code) {
        try {
            CtMethod m = pool.get(G + cls).getDeclaredMethod(method);
            if (before) m.insertBefore(code);
            else m.insertAfter(code);
            logger.info(what + " : ready");
        } catch (Throwable t) {
            logger.log(Level.WARNING, what + " : failed", t);
        }
    }

    /** The first call comes after every mod's init. */
    @Override
    public void modInitialized(ModEntry<?> entry) {
        if (done || !early) return;
        done = true;
        try {
            for (String name : EARLY) HookManager.getInstance().getClassPool().get(name).freeze();
            if (Class.forName(INSTALLER, true, getClass().getClassLoader()).getField("installed").getBoolean(null)) logger.info("Windows can leave the game");
            else logger.warning("Windows cannot leave the game: SkloGraphics did not switch it on");
        } catch (Throwable t) {
            logger.log(Level.WARNING, "Window check failed", t);
        }
    }

    @Override
    public String getVersion() {
        return "1.0.2";
    }
}
