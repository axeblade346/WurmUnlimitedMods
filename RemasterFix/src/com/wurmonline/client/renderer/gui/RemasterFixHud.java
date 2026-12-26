/*
 * SkloGraphics & Wurm HUD Remastered Compatibility Fix - by Axeblade.
 */
package com.wurmonline.client.renderer.gui;

import com.wurmonline.client.renderer.backend.Queue;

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
            boolean tab = type.equals(TAB);
            if (!tab && !type.equals(G + "HighResNativeWindow$Header") && !type.equals(STRIP)) return;
            // a tab lies in its row, the row in the title bar : the title bar's place decides
            if (!tab && !c.contains(x, y)) return;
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
            if (bars.containsKey(window)) menu.addButton(new CloseButton(menu, window));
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

    private static final class CloseButton extends WurmPopup.WPopupLiveButton {
        private final WWindow window;

        CloseButton(WurmPopup menu, WWindow window) {
            menu.super("Close window");
            this.window = window;
        }

        @Override
        protected void handleLeftClick() {
            hud.hideComponent(window);
        }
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

    // ----- close and move out buttons on the Remaster's Events window -----

    private static final String STRIP = G + "HighResChannelStrip";
    private static final String TAB = STRIP + "$Channel";
    private static final int GAP = 3;
    private static final Map<WWindow, Bar> bars = new java.util.IdentityHashMap<WWindow, Bar>();
    private static HeadsUpDisplay barsHud;

    /** The two buttons this mod adds to one window. */
    private static final class Bar {
        final BarButton close = new BarButton(true);
        final BarButton move = new BarButton(false);
        int size;
        boolean moveShown;
    }

    private static Bar bar(WWindow w) {
        Bar b = bars.get(w);
        if (b == null) {
            // a new login has new windows
            if (barsHud != WurmComponent.hud) bars.clear();
            barsHud = WurmComponent.hud;
            bars.put(w, b = new Bar());
            b.close.window = w;
            b.move.window = w;
        }
        return b;
    }

    private static boolean canMove(WWindow w) {
        try {
            return ask("isExternal", w) || ask("offersButton", w);
        } catch (Throwable t) {
            return false;
        }
    }

    /** How much of the title bar the added buttons need. The Remaster's tabs get that much less. */
    public static int barWidth(WWindow w, int buttonSize) {
        return (canMove(w) ? 2 : 1) * (buttonSize + GAP);
    }

    /**
     * After the Remaster placed its controls, from the right edge to the left : they all move left, and the close button
     * takes the corner with the move out button beside it.
     */
    public static void placeBar(WWindow w, FlexComponent minimize, FlexComponent[] controls) {
        Bar b = bar(w);
        int size = minimize.width;
        int right = minimize.x;
        int top = minimize.y;
        boolean move = canMove(w);
        int shift = barWidth(w, size);
        for (FlexComponent c : controls) if (c != null) c.setLocation(c.x - shift, c.y, c.width, c.height);
        b.size = size;
        // Without a parent the game would keep them inside its own screen, also when the window is outside the game.
        // It is the title bar, as for the Remaster's controls : the window itself would lay itself out again each time.
        b.close.parent = minimize.parent;
        b.move.parent = minimize.parent;
        b.close.setLocation(right, top, size, size);
        b.moveShown = move;
        b.move.setLocation(right - size - GAP, top, size, size);
    }

    public static void paintBar(WWindow w, Queue q) {
        Bar b = bars.get(w);
        if (b == null || b.size == 0) return;
        b.close.render(q, 1f);
        if (b.moveShown) {
            b.move.setHoverString(moveHint(w));
            b.move.render(q, 1f);
        }
    }

    private static String moveHint(WWindow w) {
        String label = moveLabel(w);
        return label != null ? label : "The game must run in a window to move this out";
    }

    /** The added button at this place, else what the Remaster found there. */
    public static FlexComponent barAt(WWindow w, int x, int y, FlexComponent found) {
        Bar b = bars.get(w);
        if (b == null || b.size == 0) return found;
        if (b.close.contains(x, y)) return b.close;
        if (b.moveShown && b.move.contains(x, y)) return b.move;
        return found;
    }

    static final class BarButton extends WButton implements ButtonListener {
        private final boolean closes;
        WWindow window;

        BarButton(boolean closes) {
            super("", 0, 0);
            this.closes = closes;
            // the game's button keeps the height of its text otherwise
            sizeFlags = 0;
            setButtonListener(this);
            setHoverString(closes ? "Close" : "Move out of the game");
        }

        @Override
        protected void renderComponent(Queue q, float alpha) {
            float back = isDown ? 0.05f : hovered ? 0.32f : 0.14f;
            fillRect(q, 0.45f, 0.33f, 0.2f, 1f, x, y, width, height);
            fillRect(q, back * 1.2f, back, back * 0.8f, 1f, x + 1, y + 1, width - 2, height - 2);
            int m = Math.max(4, width / 4);
            int l = x + m;
            int t = y + m;
            int n = width - 2 * m;
            if (closes) {
                for (int i = 0; i < n; i++) {
                    int w = Math.min(2, n - i);
                    dot(q, l + i, t + i, w);
                    dot(q, l + n - i - w, t + i, w);
                }
            } else {
                // a window with a smaller one leaving it at the top right
                int h = Math.max(4, n * 2 / 3);
                frame(q, l, t + n - h, h);
                frame(q, l + n - h, t, h);
            }
        }

        private void dot(Queue q, int px, int py, int w) {
            fillRect(q, 1f, 0.85f, 0.55f, 1f, px, py, w, 1);
        }

        private void frame(Queue q, int px, int py, int n) {
            dot(q, px, py, n);
            dot(q, px, py + n - 1, n);
            fillRect(q, 1f, 0.85f, 0.55f, 1f, px, py, 1, n);
            fillRect(q, 1f, 0.85f, 0.55f, 1f, px + n - 1, py, 1, n);
        }

        @Override
        public void buttonPressed(WButton b) {
        }

        @Override
        public void buttonClicked(WButton b) {
            WWindow w = window;
            if (closes) hud.hideComponent(w);
            else move(w);
        }
    }

    private static void move(WWindow w) {
        try {
            external().getMethod("toggle", WurmComponent.class).invoke(null, w);
        } catch (Throwable t) {
            logger.log(Level.WARNING, "The window could not be moved", t);
        }
    }

    // ----- dragging a window by one of its tabs -----

    private static final int DRAG_START = 8;
    private static WurmComponent heldTab;
    private static int heldX;
    private static int heldY;

    public static void tabPressed(WurmComponent c, int x, int y, int button) {
        heldTab = button == 0 && c != null && c.getClass().getName().equals(TAB) ? c : null;
        heldX = x;
        heldY = y;
    }

    /**
     * The Remaster's tabs swallow a drag. After a few pixels the window is dragged instead of the tab, as if it was
     * held at the free part of the row. Returns what has the mouse from here on.
     */
    public static WurmComponent tabDragged(WurmComponent focus, int x, int y) {
        WurmComponent tab = heldTab;
        if (tab == null) return focus;
        if (tab != focus) {
            heldTab = null;
            return focus;
        }
        if (Math.abs(x - heldX) < DRAG_START && Math.abs(y - heldY) < DRAG_START) return focus;
        heldTab = null;
        try {
            WurmComponent strip = tab.parent;
            WurmComponent p = strip;
            while (p != null && !(p instanceof WWindow)) p = p.parent;
            if (p == null || !strip.getClass().getName().equals(STRIP)) return focus;
            WWindow window = (WWindow) p;
            if (window.dragger.isDisabled() || movedOut(window)) return focus;
            // let go of the tab far away from it, so it is not selected
            tab.mouseDragged(-10000, -10000);
            tab.leftReleased(-10000, -10000);
            tab.mouseExited();
            window.dragger.leftPressed(heldX, heldY, 1);
            return strip;
        } catch (Throwable t) {
            logger.log(Level.WARNING, "The window could not be dragged by its tab", t);
            return focus;
        }
    }

    private static boolean movedOut(WWindow window) {
        try {
            return ask("isExternal", window);
        } catch (Throwable t) {
            return false;
        }
    }

    /** True for the free part of a Remaster title bar : a window outside the game is moved by it. */
    public static boolean titleBar(WurmComponent c) {
        if (c == null) return false;
        String type = c.getClass().getName();
        return type.equals(STRIP) || type.equals(G + "HighResNativeWindow$Header");
    }
}
