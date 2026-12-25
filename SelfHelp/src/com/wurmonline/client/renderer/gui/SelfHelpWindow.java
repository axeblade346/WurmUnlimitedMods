/*
 * Self Help - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package com.wurmonline.client.renderer.gui;

import selfhelp.Entry;
import selfhelp.SelfHelp;
import selfhelp.Settings;
import selfhelp.Sheet;
import selfhelp.WikiFix;

import java.util.List;

/**
 * "Self Help" window (Options menu; /sh, console sh): a search box with Search and Refresh, the entry's text,
 * buttons for See also, links and Wurmpedia, and (with caSend=true) Send to CA Help for names on the Helpers or Trusted tab.
 * Built only from the game's own window parts, so it looks like the game's windows.
 */
final class SelfHelpWindow extends WWindow {

    static final String TITLE = "Self Help";

    private final HeadsUpDisplay hud;
    private final WurmInputField input;
    private final WurmLabel statusLabel;
    private final WurmTextPanel text;
    private final WurmArrayPanel topRow, linkRow, caRow;
    private final WurmArrayPanel seeRow;
    private Entry shown;
    private String lastQuery = "";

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
        input.setSize(260, 20);
        topRow = new WurmArrayPanel("Self Help top row", WurmArrayPanel.DIR_HORIZONTAL);
        topRow.addComponent(input);
        topRow.addComponent(button("Search", "Look the words up in the Self Help sheet", () -> search(input.getText())));
        topRow.addComponent(button("Refresh", "Check the Google Sheet now and download it if it changed", () -> SelfHelp.refresh(true)));
        topRow.addComponent(button("Sheet", "Opens the Self Help sheet in your web browser", () -> selfhelp.WikiFix.open(selfhelp.Settings.sheetUrl)));

        statusLabel = new WurmLabel("Self Help status", SelfHelp.status);
        WurmArrayPanel north = new WurmArrayPanel("Self Help north", WurmArrayPanel.DIR_VERTICAL);
        north.addComponent(topRow);
        north.addComponent(statusLabel);

        text = new WurmTextPanel(true);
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
        q = q == null ? "" : q.trim();
        hud.stopTyping();
        if (q.isEmpty()) return;
        lastQuery = q;
        input.setTextMoveToEnd(q);
        Sheet s = SelfHelp.sheet();
        List<Entry> f = s.find(q);
        Entry exact = f.size() > 1 ? s.byKeyword(q) : null;
        if (f.size() == 1 || exact != null) { showEntry(exact != null ? exact : f.get(0)); return; }
        shown = null;
        clearRows();
        text.removeAllLines();
        if (f.isEmpty()) {
            line("No Self Help entry for \"" + q + "\".", Settings.textColour);
            line("Try other words, or open the Wurm wiki below.", Settings.dimColour);
            final String query = q;
            linkRow.addComponent(button("Open on Wurmpedia", "Opens the right Wurmpedia page in your web browser",
                    () -> WikiFix.resolve(query, r -> WikiFix.open(r[1]))));
        } else {
            line("Several entries match \"" + q + "\":", Settings.textColour);
            for (int i = 0; i < f.size() && i < 12; i++) {
                Entry e = f.get(i);
                line("- " + e.keyword + (e.summary.isEmpty() ? "" : ": " + e.summary), Settings.textColour);
                if (i < 6) seeRow.addComponent(button(e.keyword, "Show this entry", () -> showEntry(e)));
            }
        }
        layout();
    }

    void showEntry(Object o) {
        if (!(o instanceof Entry)) return;
        Entry e = (Entry) o;
        shown = e;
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

    void sheetChanged() {
        statusLabel.setLabel(SelfHelp.status);
        if (shown != null) {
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
        line("In chat: /sh <keyword> gives a short answer, /sh refresh checks the sheet.", Settings.dimColour);
        Sheet s = SelfHelp.sheet();
        if (s.isEmpty()) line("No help sheet yet: press Refresh to download it.", Settings.cannotColour);
    }

    private void clearRows() {
        seeRow.removeAllComponents();
        linkRow.removeAllComponents();
        caRow.removeAllComponents();
    }

    private void line(String s, float[] c) {
        text.addLine(s.isEmpty() ? " " : s, c[0], c[1], c[2]);
    }

    @Override
    public void gameTick() {
        super.gameTick();
        String st = SelfHelp.status;
        if (statusLabel != null && st != null && !st.equals(lastStatus)) {
            lastStatus = st;
            statusLabel.setLabel(st);
        }
    }

    private String lastStatus;
}
