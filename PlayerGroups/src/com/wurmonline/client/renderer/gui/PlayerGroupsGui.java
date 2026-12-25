package com.wurmonline.client.renderer.gui;

import bmlstyle.BmlStyle;
import bmlstyle.GroupsWindow;

public final class PlayerGroupsGui {

    private static BmlWindowComponent window;
    /** true while our window is being built and placed (it is not in "window" yet) */
    private static boolean building;

    private PlayerGroupsGui() { }

    public static void openGroups() {
        final HeadsUpDisplay hud = WurmComponent.hud;
        if (hud == null) return;
        int x = -1, y = -1;
        if (window != null) {
            x = window.x;
            y = window.y;
            hud.removeDynamicComponent(window);
            window = null;
        }
        String bml = GroupsWindow.bml();
        BmlWindowComponent next;
        building = true;
        try {
        BmlStyle.begin(GroupsWindow.TITLE, bml);
        try {
            next = new BmlWindowComponent(GroupsWindow.TITLE, bml, new BmlWindowListener() {
                @Override
                public void cancel(BmlWindowComponent closed) {
                    hud.removeDynamicComponent(closed);
                    if (window == closed) window = null;
                }

                @Override
                public void submit(BmlWindowComponent submitted, String button) {
                    boolean again;
                    try {
                        again = GroupsWindow.handle(submitted.buildOutMap(), button);
                    } catch (RuntimeException e) {
                        again = false;
                    }
                    if (again) openGroups();
                    else {
                        hud.removeDynamicComponent(submitted);
                        if (window == submitted) window = null;
                    }
                }
            });
        } finally {
            BmlStyle.takeExtras();
            BmlStyle.end();
        }
        next.closeable = true;
        next.resizable = true;
        next.setInitialSize(600, 500, true);
        hud.addDynamicComponent(next);
        if (x >= 0 && y >= 0) { next.x = x; next.y = y; }
        window = next;
        } finally {
            building = false;
        }
    }

    /**
     * After the game lays out a row (harray) of the Player groups window, centre each part of the row on the row's
     * height, so a name sits level with the button next to it. Other windows are left alone.
     */
    public static void centerRow(WurmArrayPanel row) {
        final BmlWindowComponent w = window;
        if (row == null || (w == null && !building)) return;
        try {
            if (!building) {
                WurmComponent c = row.parent;
                int depth = 0;
                while (c != null && c != w && depth++ < 12) c = c.parent;
                if (c != w) return;
            }
            for (Object o : row.components) {
                FlexComponent f = (FlexComponent) o;
                int dy = (row.height - f.height) / 2;
                if (dy > 0 && f.y != row.y + dy) f.setLocation(f.x, row.y + dy, f.width, f.height);
            }
        } catch (RuntimeException ignored) {
        }
    }

    // ---------- right-click menu on a player name in chat ----------

    /** adds Player groups entries to the menu of a name in chat (next to Copy name and Open chat) */
    public static void nickMenu(WurmPopup menu, final String nick) {
        if (menu == null || nick == null || !bmlstyle.PlayerGroupsMod.menusOn()) return;
        try {
            final bmlstyle.Groups.Group g = bmlstyle.Groups.groupOf(nick);
            if (g == null) {
                menu.addButton(live(menu, "Player groups: add as main", () -> BmlStyle.say(bmlstyle.GroupsWindow.addMainFromMenu(nick))));
                java.util.List<bmlstyle.Groups.Group> all = bmlstyle.Groups.all();
                if (!all.isEmpty()) {
                    WurmPopup mains = new WurmPopup("bmlstyle_alt_" + nick);
                    for (final bmlstyle.Groups.Group m : all) {
                        mains.addButton(live(mains, m.main, () -> BmlStyle.say(bmlstyle.GroupsWindow.addAltFromMenu(m.main, nick))));
                    }
                    menu.addButton(menu.new WPopupDeadButton("Player groups: add as alt of", mains));
                }
            } else {
                menu.addButton(live(menu, "Player groups: remove " + nick, () -> BmlStyle.say(bmlstyle.GroupsWindow.removeFromMenu(nick))));
            }
            menu.addButton(live(menu, "Player groups: open", () -> {
                bmlstyle.GroupsWindow.select(g == null ? "" : g.main);
                openGroups();
            }));
        } catch (RuntimeException | LinkageError e) {
            java.util.logging.Logger.getLogger("PlayerGroups").log(java.util.logging.Level.FINE, "name menu", e);
        }
    }

    private static WurmPopup.WPopupLiveButton live(WurmPopup p, String text, final Runnable action) {
        return p.new WPopupLiveButton(text, null) {
            @Override
            protected void handleLeftClick() {
                try { action.run(); } catch (RuntimeException e) { BmlStyle.say("That did not work: " + e.getMessage()); }
            }
        };
    }

    // ---------- the game's main menu ----------

    private static WurmComponent menuEntry;

    /** adds "Player groups" to the game's main menu (the button opens our window instead of toggling one) */
    public static void addMenu(MainMenu m) {
        if (m == null || menuEntry != null || !bmlstyle.PlayerGroupsMod.menusOn()) return;
        try {
            menuEntry = new WurmTextPanel(false);
            m.registerComponent(bmlstyle.GroupsWindow.TITLE, menuEntry);
        } catch (RuntimeException | LinkageError e) {
            menuEntry = null;
        }
    }

    /** true when the pressed menu button is ours (then the game does nothing more) */
    public static boolean menuClicked(WurmComponent c) {
        if (c == null || c != menuEntry) return false;
        try { openGroups(); } catch (RuntimeException | LinkageError ignored) { }
        return true;
    }

}
