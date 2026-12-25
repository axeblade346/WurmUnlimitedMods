/*
 * Sermon Style - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package sermonstyle;

import bmlstyle.ChatPiece;
import bmlstyle.ChatRule;
import bmlstyle.FontSpec;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * BML Style chat rule: the Sermon tab's lines in colours, and the sermon and god lines in the Event tab.
 * God names are read from the sentence itself, so any god (custom ones too) works.
 */
final class SermonChat implements ChatRule {

    private static final Pattern TAG = Pattern.compile("^\\s*<[^>]{1,40}>");
    private static final Pattern GAIN = Pattern.compile("(\\d+\\.\\d+)(?=\\s+faith)");
    private static final Pattern TIME = Pattern.compile(
            "\\b\\d+(?:\\.\\d+)?\\s+(?:seconds?|minutes?|hours?)(?:\\s+and\\s+\\d+\\s+(?:seconds?|minutes?))?\\b");
    private static final Pattern NAME = Pattern.compile(
            "(?:(?<=ready! )|^|(?<=\\s))([A-Z][a-z]{1,20})(?=\\s+(?:completed|is up|will be|has|joined|left|started|was))");
    private static final Pattern WORD = Pattern.compile("\\b[A-Za-z]{2,21}\\b");

    private static final String GOD = "([A-Z][\\w'-]*(?: [A-Z][\\w'-]*){0,3})";
    private static final Pattern READY = Pattern.compile("Sermon ready! ([A-Z][a-z]{1,20}) is up to sermon");
    private static final Pattern THROAT = Pattern.compile("^(You clear your throat)( and evaluate your audience\\.?)$");
    private static final Pattern[] GOD_LINES = {
            Pattern.compile("^" + GOD + " is (?:mighty |very |quite |most )?pleased with you[.!]?$"),
            Pattern.compile("Maybe " + GOD + " is pleased with your devotion\\?"),
            Pattern.compile("^You finish this sermon by yet again praising " + GOD + " and ask"),
            Pattern.compile("^You initiate the sermon by brandishing your statuette of " + GOD + "\\.?$"),
    };

    @Override
    public List<ChatPiece> line(String tab, String text) {
        if (!Settings.enabled) return null;
        if (Settings.chatColours && tab.equalsIgnoreCase(Settings.chatTab)) return sermonTab(text);
        if (Settings.eventColours && tab.equalsIgnoreCase(Settings.eventTab)) return eventTab(text);
        return null;
    }

    @Override
    public FontSpec font(String tab) { return tab.equalsIgnoreCase(Settings.chatTab) ? Settings.font : null; }

    @Override
    public boolean keepBright(String tab) { return Settings.noDimSermonTab && tab.equalsIgnoreCase(Settings.chatTab); }

    static List<ChatPiece> sermonTab(String text) {
        ChatPiece.Painter p = ChatPiece.painter(text, Settings.text);
        Matcher m = TAG.matcher(text);
        if (m.find()) p.paint(m.start(), m.end(), Settings.tracker);
        m = TIME.matcher(text);
        while (m.find()) p.paint(m.start(), m.end(), Settings.time);
        m = NAME.matcher(text);
        while (m.find()) {
            int c = Settings.displayColour(m.group(1));
            p.paint(m.start(1), m.end(1), c >= 0 ? c : Settings.other);
        }
        m = WORD.matcher(text);
        while (m.find()) {
            int c = Settings.displayColour(m.group());
            if (c < 0) c = Settings.knownGod(m.group());
            if (c >= 0) p.paint(m.start(), m.end(), c);
        }
        // gains last and from the end, because rounding changes the text length
        java.util.List<int[]> g = new java.util.ArrayList<>();
        m = GAIN.matcher(text);
        while (m.find()) g.add(new int[]{m.start(1), m.end(1)});
        float lo = Float.isNaN(SermonWindows.lastLow) ? Settings.chatGainLow : SermonWindows.lastLow;
        float hi = Float.isNaN(SermonWindows.lastHigh) ? Settings.chatGainHigh : SermonWindows.lastHigh;
        for (int i = g.size() - 1; i >= 0; i--) {
            int[] r = g.get(i);
            String num = text.substring(r[0], r[1]);
            float v = Float.parseFloat(num);
            if (Settings.roundGain) num = String.format(Locale.ENGLISH, "%." + Settings.gainDecimals + "f", v);
            p.replace(r[0], r[1], num, Settings.gainColour(v, lo, hi));
        }
        return p.pieces();
    }

    static List<ChatPiece> eventTab(String text) {
        Matcher m = READY.matcher(text);
        if (m.find()) {
            if (Settings.nameColour(m.group(1)) < 0) return null;
            return ChatPiece.painter(text, Settings.ready).pieces();
        }
        m = THROAT.matcher(text);
        if (m.find()) {
            return ChatPiece.painter(text, Settings.eventGood).paint(m.start(1), m.end(1), Settings.ready).pieces();
        }
        for (Pattern pat : GOD_LINES) {
            m = pat.matcher(text);
            if (m.find()) return ChatPiece.painter(text, Settings.eventGood).paint(m.start(1), m.end(1), Settings.godColour(m.group(1))).pieces();
        }
        return null;
    }
}
