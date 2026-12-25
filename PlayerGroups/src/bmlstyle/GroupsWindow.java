/*
 * PlayerGroups - a client-side player name and alt manager for Wurm Unlimited.
 */
package bmlstyle;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The Player groups window. It is built as a BML window on this computer and its buttons are handled here: nothing
 * is sent to the server. Every change is saved to mods/playergroups/groups.txt at once.
 */
public final class GroupsWindow {

    private static String selected = "";
    private static String message = "";
    private static List<String> lastLocal = new ArrayList<>();

    private GroupsWindow() { }

    public static final String TITLE = "Player groups";

    public static void select(String main) { selected = main == null ? "" : main; }

    /** name -> what was done (said in the Event tab) */
    public static String addMainFromMenu(String name) {
        Groups.Group g = Groups.addMain(name);
        if (g == null) return "Could not add " + name + ".";
        selected = g.main;
        Groups.save();
        return g.main + " is a main in Player groups now.";
    }

    public static String addAltFromMenu(String main, String name) {
        if (!Groups.addAlt(main, name)) return name + " is already in that group.";
        selected = main;
        Groups.save();
        return name + " added as an alt of " + main + ".";
    }

    public static String removeFromMenu(String name) {
        if (!Groups.removeName(name)) return name + " is in no group.";
        Groups.save();
        return name + " removed from Player groups.";
    }


    /** the window's BML */
    public static String bml() {
        StringBuilder b = new StringBuilder();
        b.append("border{null;null;scroll{vertical=\"true\";horizontal=\"false\";varray{rescale=\"true\";");
        b.append("text{text=\"One or more mains share a strong colour; their alts share a lighter one, in chat, "
                + "Local lists and server windows. Kept on this computer only.\"};");
        b.append("label{text=\" \"};");
        List<Groups.Group> all = Groups.all();
        if (all.isEmpty()) {
            b.append("label{text=\"No groups yet: pick or type a name below and press Add main.\"};");
        } else {
            // one row per group (a table stacks each column on its own, so names drift away from their buttons)
            for (Groups.Group g : all) {
                b.append("harray{button{text='Select';id='sel_").append(g.main).append("'};label{text=\"  \"};");
                b.append(label(String.join(", ", g.mains), g.mainRgb));
                b.append("label{text=\"   \"};");
                b.append(g.alts.isEmpty() ? "label{text=\"-\"};" : label(String.join(", ", g.alts), g.altRgb));
                b.append("};");
            }
        }
        b.append("label{text=\" \"};");
        Groups.Group sel = Groups.get(selected);
        if (sel != null) {
            b.append("harray{label{text=\"Mains: \"};").append(label(String.join(", ", sel.mains), sel.mainRgb)).append("};");
            b.append("harray{label{text=\"Main colour \"};input{id='mc';maxchars='7';text='").append(hex(sel.mainRgb))
                    .append("'};label{text=\"   Alt colour \"};input{id='ac';maxchars='7';text='").append(hex(sel.altRgb))
                    .append("'};label{text=\" \"};button{text='Set colours';id='colours'}};");
            if (!sel.alts.isEmpty()) {
                for (String a : sel.alts) {
                    b.append("harray{button{text='Remove';id='rm_").append(a).append("'};label{text=\"  \"};")
                            .append(label(a, sel.altRgb)).append("};");
                }
            }
            List<String> sug = Groups.suggestions(sel);
            if (!sug.isEmpty()) {
                b.append("harray{label{text=\"Maybe alts (names like this group): \"};");
                int n = 0;
                for (String s : sug) {
                    if (n++ >= 6) break;
                    b.append("button{text='Add ").append(s).append("';id='sug_").append(s).append("'};");
                }
                b.append("};");
            }
        } else {
            b.append("label{text=\"Press Select on a group to change its colours or alts.\"};");
        }
        b.append("label{text=\" \"};");
        lastLocal = Groups.local();
        StringBuilder opts = new StringBuilder("(Local list)");
        for (String l : lastLocal) opts.append(',').append(l);
        b.append("harray{label{text=\"Name from Local \"};dropdown{id='local';default='0';options='").append(opts)
                .append("'};label{text=\"  or type a name \"};input{id='name';maxchars='30';text=''}};");
        b.append("harray{button{text='Add main';id='addmain'};label{text=\" \"};button{text='Add main alias';id='addmainalias'};label{text=\" \"};button{text='Add alt");
        if (sel != null) b.append(" to ").append(sel.main);
        b.append("';id='addalt'};label{text=\" \"};button{text='Remove name';id='remove'}};");
        b.append("harray{button{text='Import /alts from clipboard';id='paste'};label{text=\" \"};button{text='Import files';id='files'}};");
        b.append("harray{button{text='Refresh staff list';id='staffrefresh'};label{text=\"  \"};text{text=\"")
                .append(StaffRoster.statusText()).append("\"};};");
        b.append("text{text=\"Copy the /alts text someone sends you (or names, main first) and press Import, or save it as a .txt file in mods/playergroups/import. Steam ids are never kept.\"};");
        if (!message.isEmpty()) b.append("label{text=\" \"};text{text=\"").append(message.replace("\"", "").replace("'", "")).append("\"};");
        b.append("}};null;harray{button{text='Close';id='close'}};null;null;null;null;}");
        return b.toString();
    }

    private static String label(String text, int rgb) {
        return "label{text=\"" + text + "\";color='" + ((rgb >> 16) & 255) + "," + ((rgb >> 8) & 255) + "," + (rgb & 255) + "'};";
    }

    private static String hex(int rgb) { return String.format("%06X", rgb & 0xFFFFFF); }

    /** a button was pressed: true to show the window again */
    public static boolean handle(Map<String, String> in, String button) {
        if (button == null || button.isEmpty() || button.equals("close")) return false;
        message = "";
        String name = name(in);
        if (button.startsWith("sel_")) {
            selected = button.substring(4);
        } else if (button.equals("addmain")) {
            if (name.isEmpty()) message = "Pick a name from the Local list or type one first.";
            else if (Groups.groupOf(name) != null) message = Groups.duplicateMessage(name, Groups.groupOf(name));
            else {
                Groups.Group g = Groups.addMain(name);
                if (g != null) { selected = g.main; message = g.main + " is a main now."; save(); }
            }
        } else if (button.equals("addmainalias")) {
            if (Groups.get(selected) == null) message = "Select a group first.";
            else if (name.isEmpty()) message = "Pick a name from the Local list or type one first.";
            else if (Groups.groupOf(name) != null) message = Groups.duplicateMessage(name, Groups.groupOf(name));
            else if (Groups.addMainAlias(selected, name)) { message = name + " added as a main of " + selected + "."; save(); }
        } else if (button.equals("addalt")) {
            if (Groups.get(selected) == null) message = "Select a group first (or press Add main).";
            else if (name.isEmpty()) message = "Pick a name from the Local list or type one first.";
            else if (Groups.groupOf(name) != null) message = Groups.duplicateMessage(name, Groups.groupOf(name));
            else if (Groups.addAlt(selected, name)) { message = name + " added as an alt of " + selected + "."; save(); }
            else message = name + " could not be added.";
        } else if (button.startsWith("sug_")) {
            String suggestion = button.substring(4);
            Groups.Group existing = Groups.groupOf(suggestion);
            if (existing != null) message = Groups.duplicateMessage(suggestion, existing);
            else if (Groups.addAlt(selected, suggestion)) { message = suggestion + " added as an alt of " + selected + "."; save(); }
        } else if (button.startsWith("rm_")) {
            String removed = button.substring(3);
            if (Groups.removeName(removed)) { message = removed + " removed."; if (Groups.get(selected) == null) selected = ""; save(); }
        } else if (button.equals("remove")) {
            if (name.isEmpty()) message = "Pick or type the name to remove.";
            else {
                Groups.Group g = Groups.groupOf(name);
                if (Groups.removeName(name)) {
                    message = name + " removed.";
                    if (g != null && Groups.get(selected) == null) selected = "";
                    save();
                } else message = name + " is in no group.";
            }
        } else if (button.equals("paste")) {
            message = AltsImport.importClipboard();
        } else if (button.equals("files")) {
            message = AltsImport.importFolder();
        } else if (button.equals("colours")) {
            int m = Settings.parseColour(in.getOrDefault("mc", ""));
            int a = Settings.parseColour(in.getOrDefault("ac", ""));
            if (m < 0 || a < 0) message = "Colours are HEX, like FF9632.";
            else { Groups.setColours(selected, m, a); message = "Colours set."; save(); }
        } else if (button.equals("staffrefresh")) {
            message = StaffRoster.requestRefresh();
        }
        return true;
    }

    private static void save() {
        if (!Groups.save()) message = "Could not save mods/playergroups/groups.txt.";
    }

    /** the typed name, else the one picked from the Local list */
    private static String name(Map<String, String> in) {
        String typed = in.getOrDefault("name", "").trim();
        if (!typed.isEmpty()) return typed;
        try {
            int i = Integer.parseInt(in.getOrDefault("local", "0").trim());
            if (i > 0 && i <= lastLocal.size()) return lastLocal.get(i - 1);
        } catch (NumberFormatException ignored) { }
        return "";
    }
}
