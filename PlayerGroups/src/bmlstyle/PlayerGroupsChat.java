package bmlstyle;

import com.wurmonline.shared.util.MulticolorLineSegment;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

final class PlayerGroupsChat implements ChatDecorator {

    private static final Pattern EVENT_ON = Pattern.compile("\\bEVENT MODE ON\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern EVENT_TEST = Pattern.compile("\\bEVENT MODE TEST\\b", Pattern.CASE_INSENSITIVE);

    @Override
    public List<ChatPiece> line(String tab, String text, List<ChatPiece> styled, int baseColour) {
        if (text == null) return null;
        handleCommands(tab, text);
        if (isCaHelp(tab) || !PlayerGroupsSettings.enabled) return null;

        String visible = styled == null ? text : join(styled);
        List<int[]> groups = PlayerGroupsSettings.groupsInChat
                ? BmlStyle.nameRanges("chat", visible) : java.util.Collections.emptyList();
        List<StaffRoster.RankedName> ranks = PlayerGroupsSettings.rankTags
                ? mentions(visible, StaffRoster.findRanks(visible)) : java.util.Collections.emptyList();
        if (groups.isEmpty() && ranks.isEmpty()) return null;

        ChatPiece.Painter painter = ChatPiece.painter(visible, styled, baseColour);
        for (int[] range : groups) painter.paint(range[0], range[1], range[2]);
        for (StaffRoster.RankedName found : ranks) {
            if (found.colour >= 0) painter.paint(found.start, found.end, found.colour);
        }
        boolean changed = !groups.isEmpty();
        StaffRoster.RankedName tag = senderRank(visible, ranks);
        if (tag != null && !alreadyTagged(visible, tag.start - 1)) {
            painter.insert(tag.start - 1, "[" + tag.rank.label + "]", EventMode.tagColour(baseColour));
            changed = true;
        }
        return changed ? painter.pieces() : null;
    }

    @Override
    public List<MulticolorLineSegment> segments(String tab, List<MulticolorLineSegment> styled) {
        if (styled == null || styled.isEmpty()) return null;
        StringBuilder text = new StringBuilder();
        for (MulticolorLineSegment segment : styled) text.append(segment.getText());
        String full = text.toString();
        handleCommands(tab, full);
        if (isCaHelp(tab) || !PlayerGroupsSettings.enabled) return null;

        List<int[]> groups = PlayerGroupsSettings.groupsInChat
                ? BmlStyle.nameRanges("chat", full) : java.util.Collections.emptyList();
        List<StaffRoster.RankedName> ranks = PlayerGroupsSettings.rankTags
                ? mentions(full, StaffRoster.findRanks(full)) : java.util.Collections.emptyList();
        if (groups.isEmpty() && ranks.isEmpty()) return null;

        byte[] sourceColours = new byte[full.length()];
        int at = 0;
        for (MulticolorLineSegment segment : styled) {
            String s = segment.getText();
            java.util.Arrays.fill(sourceColours, at, at + s.length(), segment.getColor());
            at += s.length();
        }
        List<StaffRoster.RankedName> insertions = new ArrayList<>();
        StaffRoster.RankedName tag = senderRank(full, ranks);
        if (tag != null && !alreadyTagged(full, tag.start - 1)) insertions.add(tag);
        int groupAt = 0, rankAt = 0, staffAt = 0;
        int activeCode = -1;
        StringBuilder part = new StringBuilder();
        List<MulticolorLineSegment> out = new ArrayList<>();
        for (int i = 0; i < full.length(); i++) {
            while (rankAt < insertions.size() && insertions.get(rankAt).start - 1 == i) {
                if (part.length() > 0) { out.add(new MulticolorLineSegment(part.toString(), (byte) activeCode)); part.setLength(0); }
                StaffRoster.RankedName rank = insertions.get(rankAt++);
                byte tagColour = EventMode.active() ? BmlStyle.code(PlayerGroupsSettings.eventColour) : sourceColours[i];
                out.add(new MulticolorLineSegment("[" + rank.rank.label + "]", tagColour));
                activeCode = -1;
            }
            byte color = sourceColours[i];
            while (groupAt < groups.size() && groups.get(groupAt)[1] <= i) groupAt++;
            if (color >= 0 && color < BmlStyle.FIRST && groupAt < groups.size()) {
                int[] range = groups.get(groupAt);
                if (range[0] <= i && i < range[1]) color = BmlStyle.code(range[2]);
            }
            while (staffAt < ranks.size() && ranks.get(staffAt).end <= i) staffAt++;
            if (staffAt < ranks.size() && ranks.get(staffAt).start <= i
                    && i < ranks.get(staffAt).end && ranks.get(staffAt).colour >= 0) {
                color = BmlStyle.code(ranks.get(staffAt).colour);
            }
            if (activeCode != (color & 255)) {
                if (part.length() > 0) out.add(new MulticolorLineSegment(part.toString(), (byte) activeCode));
                part.setLength(0);
                activeCode = color & 255;
            }
            part.append(full.charAt(i));
        }
        if (part.length() > 0) out.add(new MulticolorLineSegment(part.toString(), (byte) activeCode));
        return out;
    }

    private static void handleCommands(String tab, String text) {
        String sender = StaffRoster.sender(text);
        boolean local = "local".equalsIgnoreCase(BmlStyle.tabName(tab));
        if (EVENT_ON.matcher(text).find() && StaffRoster.rank(sender) != null) {
            if (!EventMode.startEvent()) StaffRoster.setStatus("Could not save event-mode times.");
            else StaffRoster.setStatus("Event mode is on for two hours.");
        } else if (local && EVENT_TEST.matcher(text).find()) {
            String who = sender == null ? BmlStyle.me() : sender;
            if (StaffRoster.rank(who) != null || Groups.isMyCharacter(who)) {
                if (!EventMode.startTest()) StaffRoster.setStatus("Could not save event-mode test times.");
                else StaffRoster.setStatus("Event mode test is on for ten minutes.");
            }
        }
    }

    /** start of the sender's name (just after the '<' of "<Name>" at the start of the line), or -1 */
    static int senderStart(String text) {
        if (text == null) return -1;
        java.util.regex.Matcher m = SENDER.matcher(text);
        return m.find() ? m.start(1) : -1;
    }

    private static final Pattern SENDER = Pattern.compile("^(?:\\[[0-9:]+\\]\\s*)?<([A-Za-z][A-Za-z'-]{0,29})>");

    /** the rank found on the sender's name: the only name that gets a tag, put before its '<' */
    private static StaffRoster.RankedName senderRank(String text, List<StaffRoster.RankedName> ranks) {
        int at = senderStart(text);
        if (at <= 0) return null;
        for (StaffRoster.RankedName r : ranks) if (r.start == at && r.end < text.length() && text.charAt(r.end) == '>') return r;
        return null;
    }

    /** names inside the message keep their colour, but a name that is also a word (Sklo) only counts as the sender */
    private static List<StaffRoster.RankedName> mentions(String text, List<StaffRoster.RankedName> ranks) {
        if (ranks.isEmpty()) return ranks;
        int at = senderStart(text);
        List<StaffRoster.RankedName> out = new ArrayList<>();
        for (StaffRoster.RankedName r : ranks) {
            boolean sender = r.start == at;
            if (!sender && PlayerGroupsSettings.senderOnly(text.substring(r.start, r.end))) continue;
            out.add(r);
        }
        return out;
    }

    private static boolean isCaHelp(String tab) {
        String normalized = BmlStyle.tabName(tab).toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
        return normalized.equals("cahelp");
    }

    private static boolean alreadyTagged(String text, int start) {
        int from = Math.max(0, start - 24);
        return text.substring(from, start).matches("(?s).*\\[[A-Za-z ]+\\]\\s*$");
    }

    private static String join(List<ChatPiece> pieces) {
        StringBuilder text = new StringBuilder();
        for (ChatPiece piece : pieces) text.append(piece.text);
        return text.toString();
    }

}
