/*
 * Self Help - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package com.wurmonline.client.renderer.gui;

import selfhelp.Entry;
import selfhelp.SelfHelp;
import selfhelp.Settings;
import selfhelp.Sheet;
import selfhelp.WikiFix;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * "Self Help" window (Options menu; /sh, console sh): a search box with Search and Refresh, the entry's text,
 * buttons for See also, links and Wurmpedia, and (with caSend=true) Send to CA Help for names on the Helpers or Trusted tab.
 * Built only from the game's own window parts, so it looks like the game's windows.
 */
final class SelfHelpWindow extends WWindow {

    static final String TITLE = "Self Help";

    private final HeadsUpDisplay hud;
    private final WurmInputField input;
    private final WurmLabel statusLabel, editedLabel;
    private final WurmTextPanel text;
    private final WurmArrayPanel topRow, linkRow, caRow;
    private final WurmArrayPanel seeRow;
    private Entry shown;
    private String lastQuery = "";
    /** text lines you can click: the line as added -> the keyword it opens */
    private final Map<Integer, String> clickable = new HashMap<>();

    SelfHelpWindow(HeadsUpDisplay hud) {
        super(TITLE, true);
        this.hud = hud;
        setTitle(TITLE);
        resizable = true;
        closeable = true;

        WurmBorderPanel main = new WurmBorderPanel("Self Help main panel");

        input = new WurmInputField("Self Help search", new InputFieldListener() {
            @Override public void handleInput(String s) { search(s); }
            @Override public void handleInputChanged(WurmInputField f, String s) { }
            @Override public void handleEscape(WurmInputField f) { SelfHelpWindow.this.hud.stopTyping(); }
        });
        input.setMaxInput(80);
        input.prompt = "";   // the game's input fields start with the console's "] " prompt
        input.setSize(260, 20);
        topRow = new WurmArrayPanel("Self Help top row", WurmArrayPanel.DIR_HORIZONTAL);
        topRow.addComponent(input);
        topRow.addComponent(button("Search", "Look the words up in the Self Help sheet", () -> search(input.getText())));
        topRow.addComponent(button("Refresh", "Check the Google Sheet now and download it if it changed", () -> SelfHelp.refresh(true)));
        topRow.addComponent(button("Sheet", "Opens the Self Help sheet in your web browser", () -> selfhelp.WikiFix.open(selfhelp.Settings.sheetUrl)));

        statusLabel = new WurmLabel("Self Help status", " ");
        editedLabel = new WurmLabel("Self Help edited", " ");
        WurmArrayPanel north = new WurmArrayPanel("Self Help north", WurmArrayPanel.DIR_VERTICAL);
        north.addComponent(topRow);
        north.addComponent(statusLabel);
        north.addComponent(editedLabel);
        showStatus(SelfHelp.status);

        text = new WurmTextPanel(true) {
            @Override
            protected void leftPressed(int xMouse, int yMouse, int clickCount) {
                Line l = getLineAt(yMouse);
                String k = l == null ? null : clickable.get(l.id);   // a wrapped line keeps the id of the line it came from
                if (k != null) search(k);
                else super.leftPressed(xMouse, yMouse, clickCount);
            }
        };
        text.setLineIndent("    ");
        WurmScrollPanel scroll = new WurmScrollPanel(text, false, true);

        seeRow = new WurmArrayPanel("Self Help see also", WurmArrayPanel.DIR_HORIZONTAL);
        linkRow = new WurmArrayPanel("Self Help links", WurmArrayPanel.DIR_HORIZONTAL);
        caRow = new WurmArrayPanel("Self Help CA", WurmArrayPanel.DIR_HORIZONTAL);
        WurmArrayPanel south = new WurmArrayPanel("Self Help south", WurmArrayPanel.DIR_VERTICAL);
        south.addComponent(seeRow);
        south.addComponent(linkRow);
        south.addComponent(caRow);

        main.setComponent(north, WurmBorderPanel.NORTH);
        main.setComponent(scroll, WurmBorderPanel.CENTER);
        main.setComponent(south, WurmBorderPanel.SOUTH);
        setComponent(main);
        setInitialSize(560, 520, false);
        welcome();
    }

    boolean isOpen() {
        try {
            List<?> list = (List<?>) SelfHelpGui.field(hud, "components");
            return list.contains(this);
        } catch (Throwable t) {
            return false;
        }
    }

    @Override
    void closePressed() { hud.toggleComponent(this); }

    // ============================================================================ actions
    private WButton button(String label, String hover, Runnable run) {
        return new WButton(label, new ButtonListener() {
            @Override public void buttonPressed(WButton b) { }
            @Override public void buttonClicked(WButton b) { run.run(); }
        }, hover);
    }

    private void search(String q) {
        q = clean(q);
        hud.stopTyping();
        if (q.isEmpty()) return;
        lastQuery = q;
        input.setTextMoveToEnd(q);
        Sheet s = SelfHelp.sheet();
        if (isListWord(q) && s.byKeyword(q) == null) { showList(); return; }
        List<Entry> f = s.find(q);
        Entry exact = f.size() > 1 ? s.byKeyword(q) : null;
        if (f.size() == 1 || exact != null) { showEntry(exact != null ? exact : f.get(0)); return; }
        shown = null;
        clearRows();
        text.removeAllLines();
        List<Entry> close = f.isEmpty() ? s.suggest(q, 3) : f;
        if (f.isEmpty() && !close.isEmpty()) {
            line("No Self Help entry for \"" + q + "\". Did you mean (click one):", Settings.textColour);
            for (Entry e : close) {
                link("- " + e.keyword + (e.summary.isEmpty() ? "" : ": " + e.summary), e.keyword);
                seeRow.addComponent(button(e.keyword, "Show this entry", () -> showEntry(e)));
            }
            final String query = q;
            linkRow.addComponent(button("Open on Wurmpedia", "Opens the right Wurmpedia page in your web browser",
                    () -> WikiFix.resolve(query, r -> WikiFix.open(r[1]))));
        } else if (f.isEmpty()) {
            line("No Self Help entry for \"" + q + "\".", Settings.textColour);
            line("Try other words, or open the Wurm wiki below. Type list to see every keyword.", Settings.dimColour);
            final String query = q;
            linkRow.addComponent(button("Open on Wurmpedia", "Opens the right Wurmpedia page in your web browser",
                    () -> WikiFix.resolve(query, r -> WikiFix.open(r[1]))));
        } else {
            line("Several entries match \"" + q + "\" (click one):", Settings.textColour);
            for (int i = 0; i < f.size() && i < 12; i++) {
                Entry e = f.get(i);
                link("- " + e.keyword + (e.summary.isEmpty() ? "" : ": " + e.summary), e.keyword);
                if (i < 6) seeRow.addComponent(button(e.keyword, "Show this entry", () -> showEntry(e)));
            }
        }
        layout();
    }

    void showEntry(Object o) {
        if (!(o instanceof Entry)) return;
        Entry e = (Entry) o;
        shown = e;
        listShown = false;
        text.removeAllLines();
        clearRows();
        line(e.keyword, Settings.titleColour);
        String tags = e.tags();
        if (!tags.isEmpty()) line(tags, Settings.dimColour);
        if (!e.summary.isEmpty()) line(e.summary, Settings.textColour);
        for (String[] sec : e.sections) {
            line("", Settings.textColour);
            boolean cannot = sec[0].equals("It cannot");
            line(sec[0], Settings.headingColour);
            for (String l : Entry.lines(sec[1])) line("- " + l, cannot ? Settings.cannotColour : Settings.textColour);
        }
        if (!e.seeAlso.isEmpty()) { line("", Settings.textColour); line("See also: " + String.join(", ", e.seeAlso), Settings.linkColour); }
        if (!e.notSame.isEmpty()) line("Not the same: " + String.join(", ", e.notSame), Settings.dimColour);
        line("", Settings.textColour);
        StringBuilder foot = new StringBuilder();
        if (!e.id.isEmpty()) foot.append("Entry ").append(e.id);
        if (!e.edited.isEmpty()) foot.append(foot.length() > 0 ? ", " : "").append("last edited ").append(e.edited);
        if (!e.editedBy.isEmpty()) foot.append(" by ").append(e.editedBy);
        if (foot.length() > 0) line(foot.toString(), Settings.dimColour);

        int n = 0;
        for (String k : e.seeAlso) if (n++ < 6) seeRow.addComponent(button(k, "Look up " + k, () -> search(k)));
        for (String k : e.notSame) if (n++ < 8) seeRow.addComponent(button(k, "Not the same thing: look up " + k, () -> search(k)));
        for (String[] l : e.links) linkRow.addComponent(button(l[0], "Opens " + l[1] + " in your web browser", () -> WikiFix.open(l[1])));
        linkRow.addComponent(button("Wurmpedia", "Opens the Wurmpedia page for " + e.keyword,
                () -> WikiFix.resolve(e.keyword, r -> WikiFix.open(r[1]))));
        if (SelfHelp.caAllowed()) {
            List<String> parts = SelfHelp.caPreview(e, false);
            line("", Settings.textColour);
            if (Settings.caSend) {
                caRow.addComponent(button("Send to CA Help", "Sends this answer to the CA Help tab, cut to the chat limit", () -> SelfHelp.sendToCa(e, false)));
                caRow.addComponent(button("Short (Summary only)", "Sends only the summary and first link", () -> SelfHelp.sendToCa(e, true)));
                line("CA Help preview (" + parts.size() + (parts.size() == 1 ? " line" : " lines") + ", " + Settings.caDelayMs / 1000f + " s apart):", Settings.dimColour);
            } else {
                line("For CA Help, copy and paste these lines (" + parts.size() + (parts.size() == 1 ? " line" : " lines") + ", each fits the chat box):", Settings.dimColour);
            }
            for (String p : parts) line(p, Settings.dimColour);
        }
        input.setTextMoveToEnd(e.keyword);
        layout();
    }

    /** "list", "menu", "keywords", also typed as "/sh menu" */
    static boolean isListWord(String q) {
        String l = q.toLowerCase(Locale.ROOT).replaceAll("^/?(sh|selfhelp)\\s+", "").trim();
        return l.equals("list") || l.equals("menu") || l.equals("keywords") || l.equals("keyword list");
    }

    /** strip what is not part of a search: a pasted "] " prompt, "/sh ", brackets and quotes at the ends */
    static String clean(String q) {
        if (q == null) return "";
        String t = q.replaceAll("^[\\s\\[\\]{}<>\"'`]+|[\\s\\[\\]{}<>\"'`]+$", "");
        String low = t.toLowerCase(Locale.ROOT);
        if (low.startsWith("/sh ")) t = t.substring(4).trim();
        else if (low.startsWith("/selfhelp ")) t = t.substring(10).trim();
        return t;
    }

    private boolean listShown;

    /** every keyword players can see, by category; click a keyword to open it */
    void showList() {
        shown = null;
        listShown = true;
        lastQuery = "list";
        clearRows();
        text.removeAllLines();
        java.util.TreeMap<String, java.util.TreeMap<String, Entry>> byCat = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        int n = 0;
        for (Entry e : SelfHelp.sheet().entries) {
            if (!e.show || e.keyword.isEmpty()) continue;
            String c = e.category.isEmpty() ? "Other" : e.category;
            java.util.TreeMap<String, Entry> m = byCat.computeIfAbsent(c, k -> new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER));
            if (m.putIfAbsent(e.keyword, e) == null) n++;
        }
        if (n == 0) { line("No keywords yet: press Refresh to download the sheet.", Settings.cannotColour); layout(); return; }
        line("Self Help keywords (" + n + "). Click one to open it, or type it in the box above.", Settings.textColour);
        for (Map.Entry<String, java.util.TreeMap<String, Entry>> c : byCat.entrySet()) {
            line("", Settings.textColour);
            line(c.getKey(), Settings.headingColour);
            for (Entry e : c.getValue().values())
                link("- " + e.keyword + (e.summary.isEmpty() ? "" : ": " + e.summary), e.keyword);
        }
        input.setTextMoveToEnd("");
        layout();
    }

    /** the window's two status lines: what the last check did, and who last edited the sheet */
    private void showStatus(String st) {
        if (st == null) st = "";
        String first = st, second = "";
        int i = st.indexOf(", last edited ");
        if (i > 0) { first = st.substring(0, i); second = "Last edited " + st.substring(i + 14); }
        setLabelText(statusLabel, first);
        setLabelText(editedLabel, second);
    }

    /** a label keeps the width it was made with, so grow it to fit its new words */
    private static void setLabelText(WurmLabel l, String s) {
        if (s.isEmpty()) s = " ";
        l.setLabel(s);
        l.setSize(l.text.getWidth(s) + 8, l.height);
    }

    void sheetChanged() {
        showStatus(SelfHelp.status);
        if (listShown) {
            showList();
        } else if (shown != null) {
            Entry again = SelfHelp.sheet().byKeyword(shown.keyword);
            if (again != null) showEntry(again);
        } else if (lastQuery.isEmpty()) {
            welcome();
        }
        layout();
    }

    private void welcome() {
        text.removeAllLines();
        line("Type a word and press Enter or Search, e.g. prayer charm.", Settings.textColour);
        line("Type list (or menu) to see every keyword, then click one to open it.", Settings.textColour);
        line("In chat: /sh <keyword> gives a short answer, /sh list lists the keywords, /sh refresh checks the sheet.", Settings.dimColour);
        Sheet s = SelfHelp.sheet();
        if (s.isEmpty()) line("No help sheet yet: press Refresh to download it.", Settings.cannotColour);
    }

    private void clearRows() {
        clickable.clear();
        text.setHoverString(null);
        seeRow.removeAllComponents();
        linkRow.removeAllComponents();
        caRow.removeAllComponents();
    }

    private void line(String s, float[] c) {
        text.addLine(s.isEmpty() ? " " : s, c[0], c[1], c[2]);
    }

    /** a line that opens a keyword when clicked */
    private void link(String s, String keyword) {
        line(s, Settings.linkColour);
        try {
            clickable.put((Integer) SelfHelpGui.field(text, "lineCounter") - 1, keyword);
        } catch (Throwable t) { /* the line just will not open anything */ }
        text.setHoverString("Click a keyword to open it");
    }

    @Override
    public void gameTick() {
        super.gameTick();
        String st = SelfHelp.status;
        if (statusLabel != null && st != null && !st.equals(lastStatus)) {
            lastStatus = st;
            showStatus(st);
        }
    }

    private String lastStatus;
}
