/*
 * Self Help - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package com.wurmonline.client.renderer.gui;

import com.wurmonline.client.settings.SavePosManager;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The mod's door into the game's gui package (the game's window and chat parts are only visible from here):
 * the Self Help window, and the chat tabs (write a line, find a tab, send to a tab).
 */
public final class SelfHelpGui {

    private SelfHelpGui() { }

    private static SelfHelpWindow window;
    private static HeadsUpDisplay hud;

    public static void attach(HeadsUpDisplay h) throws Exception {
        hud = h;
        MainMenu mainMenu = (MainMenu) field(h, "mainMenu");
        SavePosManager savePos = (SavePosManager) field(h, "savePosManager");
        for (Map.Entry<WButton, WurmComponent> e : mainMenu.getMenuSet()) {
            if (e.getValue() instanceof SelfHelpWindow) { window = (SelfHelpWindow) e.getValue(); return; }
        }
        SelfHelpWindow w = new SelfHelpWindow(h);
        mainMenu.registerComponent(SelfHelpWindow.TITLE, w);
        // not opened here: the game opens it at login only if it was open when you last logged out
        savePos.registerAndRefresh(w, "selfhelp");
        window = w;
    }

    /** open or close the window; false when it is not made yet */
    public static boolean toggle() {
        if (window == null || hud == null) return false;
        hud.toggleComponent(window);
        return true;
    }

    public static void showIfOpen(Object entry) {
        if (window != null && window.isOpen()) window.showEntry(entry);
    }

    /** /sh list in chat: also show the list in the window when it is open */
    public static void showListIfOpen() {
        if (window != null && window.isOpen()) window.showList();
    }

    public static void sheetChanged() {
        if (window != null) window.sheetChanged();
    }

    // ============================================================================ chat tabs
    public static void lineToTab(HeadsUpDisplay h, String tab, String text, float[] c) {
        if (h == null) return;
        h.textMessage(tab == null || tab.isEmpty() ? ":Event" : tab, c[0], c[1], c[2], text);
    }

    private static ChatPanelComponent chatPanel(HeadsUpDisplay h) throws Exception {
        ChatManagerManager cmm = (ChatManagerManager) field(h, "chatManager");
        return (ChatPanelComponent) field(cmm, "chatChatPanel");
    }

    /** the name of the chat tab you are typing in, or null */
    public static String activeTabName(HeadsUpDisplay h) {
        try {
            AbstractTab t = chatPanel(h).getActiveTab();
            return t == null ? null : t.name;
        } catch (Throwable t) {
            return null;
        }
    }

    /** the real name of an open chat tab ("CA HELP" also finds "CA_HELP"), or null */
    public static String findTab(HeadsUpDisplay h, String wanted) {
        if (h == null) return null;
        String w = norm(wanted);
        try {
            @SuppressWarnings("unchecked") Map<String, AbstractTab> tabs = (Map<String, AbstractTab>) field(chatPanel(h), "tabs");
            for (Map.Entry<String, AbstractTab> e : tabs.entrySet()) {
                AbstractTab t = e.getValue();
                String name = t != null && t.name != null ? t.name : e.getKey();
                if (norm(name).equals(w) && (t == null || !t.closed)) return name;
            }
        } catch (Throwable t) { /* none */ }
        return null;
    }

    private static String norm(String s) { return s == null ? "" : s.replace('_', ' ').trim().toUpperCase(Locale.ROOT); }

    /** say a line in a chat tab, as typing it there would */
    public static boolean sendToTab(HeadsUpDisplay h, String tab, String text) {
        try {
            h.getWorld().getServerConnection().sendmessage5(text, tab);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    static Object field(Object o, String name) throws Exception {
        Class<?> c = o.getClass();
        while (c != null) {
            try { Field f = c.getDeclaredField(name); f.setAccessible(true); return f.get(o); }
            catch (NoSuchFieldException e) { c = c.getSuperclass(); }
        }
        throw new NoSuchFieldException(name);
    }

}
