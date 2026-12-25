/*
 * SkloGraphics & Wurm HUD Remastered Compatibility Fix - by Axeblade.
 */
package com.wurmonline.client.renderer.gui;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/** The part that runs in game. Both other mods are only reached by name, so either may be missing. */
public final class RemasterFixHud {
    private static final Logger logger = Logger.getLogger("RemasterFix");
    private static final String G = "com.wurmonline.client.renderer.gui.";
    private static boolean menuFailed;

    private RemasterFixHud() {
    }

    // ----- emoji button -----

    private static ChatManagerManager lastManager;
    private static int ticks;

    /** After login, and a few seconds later in case the chat box was set up again. */
    public static void tick(ChatManagerManager manager) {
        if (manager != lastManager) {
            lastManager = manager;
            ticks = 0;
        }
        if (ticks > 200) return;
        ticks++;
        if (ticks == 1 || ticks == 40 || ticks == 200) emojiButton(manager);
    }

    /**
     * SkloGraphics only shows its emoji button in a chat box that its tab docking has set up. The Remaster stops
     * the tab docking while its chat or events window is on, so the game's own chat box is never set up.
     */
    public static void emojiButton(ChatManagerManager manager) {
        try {
            if (Class.forName("org.highreshud.client.HighResWindowsSettings").getField("chat").getBoolean(null)) {
                if (ticks <= 1) logger.info("Emoji button : off, the Remaster's own chat window is on");
                return;
            }
            Field f = ChatManagerManager.class.getDeclaredField("chatWindow");
            f.setAccessible(true);
            WurmTabbedWindow chat = (WurmTabbedWindow) f.get(manager);
            WurmInputField input = chat == null ? null : chat.getInputField();
            if (input == null) return;
            boolean missing = !buttonShown(input);
            if (missing) {
                Method adopt = Class.forName(G + "TabDock").getDeclaredMethod("adopt", WurmTabbedWindow.class);
                adopt.setAccessible(true);
                adopt.invoke(null, chat);
            }
            if (missing && ticks <= 1) logger.info("Emoji button : " + (buttonShown(input) ? "on" : "off (see the SkloGraphics settings)"));
        } catch (Throwable t) {
            logger.log(Level.WARNING, "Emoji button could not be added", t);
        }
    }

    private static boolean buttonShown(WurmInputField input) throws Exception {
        return (Boolean) Class.forName(G + "EmojiInput").getMethod("active", WurmInputField.class).invoke(null, input);
    }

    // ----- chat tabs -----

    /**
     * SkloGraphics draws an X on a chat tab, but only its tab docking listens to it, and the Remaster stops that.
     * True when the tab was closed here.
     */
    public static boolean closeTab(WurmComponent c, int x, int y) {
        if (!(c instanceof TabButton)) return false;
        try {
            TabButton b = (TabButton) c;
            if (b.tab == null || b.tab.owner == null) return false;
            Field installed = Class.forName(G + "TabDock").getDeclaredField("installed");
            installed.setAccessible(true);
            if (installed.getBoolean(null)) return false;
            Class<?> skin = Class.forName(G + "ChatSkin");
            Method on = skin.getDeclaredMethod("on");
            on.setAccessible(true);
            Method inClose = skin.getDeclaredMethod("inClose", TabButton.class, int.class, int.class);
            inClose.setAccessible(true);
            if (!(Boolean) on.invoke(null) || !(Boolean) inClose.invoke(null, b, x, y)) return false;
            b.isCloseHovered = false;
            b.tab.owner.closeTab(b.tab);
            return true;
        } catch (Throwable t) {
            logger.log(Level.WARNING, "The chat tab could not be closed", t);
            return false;
        }
    }

    // ----- menu entries with two versions -----

    private static final Map<Object, WurmComponent> originals = new WeakHashMap<Object, WurmComponent>();

    /** Remembers the window each menu entry was made for. */
    public static void registered(Object button, WurmComponent component) {
        if (button != null && component != null && !originals.containsKey(button)) originals.put(button, component);
    }

    /** When an entry was given another window since, both versions are offered. True when that happened. */
    public static boolean menuClicked(WButton button, Object current) {
        try {
            WurmComponent original = originals.get(button);
            if (original == null || current == null || original == current) return false;
            WurmPopup menu = new WurmPopup("windowVersion", button.getLabel(), button.x, button.y + button.height);
            addVersion(menu, "base game version", original);
            addVersion(menu, "Remaster version", (WurmComponent) current);
            WurmComponent.hud.showPopupComponent(menu);
            return true;
        } catch (Throwable t) {
            logger.log(Level.WARNING, "The choice of version could not be shown", t);
            return false;
        }
    }

    private static void addVersion(WurmPopup menu, String name, WurmComponent c) {
        boolean shown = WurmComponent.hud.getComponents().contains(c);
        menu.addButton(new VersionButton(menu, (shown ? "Turn off " : "Turn on ") + name, c));
    }

    private static final class VersionButton extends WurmPopup.WPopupLiveButton {
        private final WurmComponent target;

        VersionButton(WurmPopup menu, String label, WurmComponent target) {
            menu.super(label);
            this.target = target;
        }

        @Override
        protected void handleLeftClick() {
            hud.toggleComponent(target);
        }
    }

    // ----- window menu -----

    /** After a right click in the HUD. The Remaster's title bars leave out the game's window menu. */
    public static void rightPressed(HeadsUpDisplay hud, List<WurmPopup> popups, WurmComponent c, int x, int y) {
        if (menuFailed || c == null) return;
        try {
            String type = c.getClass().getName();
            if (!type.equals(G + "HighResNativeWindow$Header") && !type.equals(G + "HighResChannelStrip")) return;
            if (!c.contains(x, y)) return;
            WurmComponent p = c;
            while (p != null && !(p instanceof WWindow)) p = p.parent;
            if (p == null) return;
            WWindow window = (WWindow) p;
            WurmPopup open = popups.isEmpty() ? null : popups.get(popups.size() - 1);
            WurmPopup menu = open != null ? open : new WurmPopup("windowMenu", "Options", x, y);
            menu.addSeparator();
            window.dragger.addContextMenuEntry(menu);
            String move = moveLabel(window);
            if (move != null) menu.addButton(new MoveButton(menu, move, window));
            if (open == null) hud.showPopupComponent(menu);
        } catch (Throwable t) {
            menuFailed = true;
            logger.log(Level.WARNING, "Window menu is off for this session", t);
        }
    }

    private static Class<?> external() throws ClassNotFoundException {
        return Class.forName(G + "ExternalWindows");
    }

    private static String moveLabel(WWindow window) {
        try {
            if (ask("isExternal", window)) return "Put back into the game";
            if (ask("canPopOut", window)) return "Move out of the game";
        } catch (Throwable t) {
            logger.log(Level.FINE, "SkloGraphics' external windows are not there", t);
        }
        return null;
    }

    private static boolean ask(String method, WWindow window) throws Exception {
        return (Boolean) external().getMethod(method, WurmComponent.class).invoke(null, window);
    }

    private static final class MoveButton extends WurmPopup.WPopupLiveButton {
        private final WWindow window;

        MoveButton(WurmPopup menu, String label, WWindow window) {
            menu.super(label);
            this.window = window;
        }

        @Override
        protected void handleLeftClick() {
            try {
                external().getMethod("toggle", WurmComponent.class).invoke(null, window);
            } catch (Throwable t) {
                logger.log(Level.WARNING, "The window could not be moved", t);
            }
        }
    }
}
