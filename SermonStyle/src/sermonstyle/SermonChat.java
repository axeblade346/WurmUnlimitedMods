/*
 * Sermon Style - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package sermonstyle;

import com.wurmonline.shared.util.MulticolorLineSegment;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Splits a Sermon tab line into coloured pieces. The server sends each line in one colour; the game can show a
 * line in several colours (MulticolorLineSegment), and our colour codes (40+) are answered by Settings.palette.
 */
public final class SermonChat {

    private static final Pattern TAG = Pattern.compile("^\\s*<[^>]{1,40}>");
    private static final Pattern GAIN = Pattern.compile("(\\d+\\.\\d+)(?=\\s+faith)");
    private static final Pattern TIME = Pattern.compile(
            "\\b\\d+(?:\\.\\d+)?\\s+(?:seconds?|minutes?|hours?)(?:\\s+and\\s+\\d+\\s+(?:seconds?|minutes?))?\\b");
    /** a player name: a capitalised word right before one of the tracker's phrases, or after "ready! " */
    private static final Pattern NAME = Pattern.compile(
            "(?:(?<=ready! )|^|(?<=\\s))([A-Z][a-z]{1,20})(?=\\s+(?:completed|is up|will be|has|joined|left|started|was))");
    private static final Pattern WORD = Pattern.compile("\\b[A-Za-z]{2,21}\\b");

    private SermonChat() { }

    /** null: leave the line as it is */
    public static List<MulticolorLineSegment> line(String title, String message) {
        if (!Settings.enabled || !Settings.chatColours || message == null || title == null) return null;
        if (!title.equalsIgnoreCase(Settings.chatTab)) return null;
        try {
            return build(message);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** the multi-colour form of a Sermon line: joined and coloured again */
    public static List<MulticolorLineSegment> recolour(String title, List<MulticolorLineSegment> in) {
        if (in == null) return null;
        StringBuilder sb = new StringBuilder();
        for (MulticolorLineSegment s : in) sb.append(s.getText());
        return line(title, sb.toString());
    }

    static List<MulticolorLineSegment> build(String text) {
        int n = text.length();
        byte[] col = new byte[n];
        java.util.Arrays.fill(col, Settings.BASE);
        StringBuilder out = new StringBuilder(text);

        Matcher m = TAG.matcher(text);
        if (m.find()) paint(col, m.start(), m.end(), Settings.TAG);
        m = TIME.matcher(text);
        while (m.find()) paint(col, m.start(), m.end(), Settings.TIME);
        m = NAME.matcher(text);
        while (m.find()) {
            byte k = Settings.nameKind(m.group(1));
            paint(col, m.start(1), m.end(1), k != 0 ? k : Settings.OTHER);
        }
        m = WORD.matcher(text);   // your name and alts anywhere in the line
        while (m.find()) {
            byte k = Settings.nameKind(m.group());
            if (k != 0) paint(col, m.start(), m.end(), k);
        }

        // the gain last, because rounding changes the text length
        List<int[]> gains = new ArrayList<>();
        m = GAIN.matcher(text);
        while (m.find()) gains.add(new int[]{m.start(1), m.end(1)});
        List<MulticolorLineSegment> segs = new ArrayList<>();
        int pos = 0;
        for (int[] g : gains) {
            addRuns(segs, text, col, pos, g[0]);
            String num = text.substring(g[0], g[1]);
            float v = Float.parseFloat(num);
            if (Settings.roundGain) num = String.format(Locale.ENGLISH, "%." + Settings.gainDecimals + "f", v);
            segs.add(new MulticolorLineSegment(num, Settings.gainKind(v)));
            pos = g[1];
        }
        addRuns(segs, text, col, pos, n);
        return segs;
    }

    private static void paint(byte[] col, int from, int to, byte c) {
        for (int i = Math.max(0, from); i < Math.min(col.length, to); i++) col[i] = c;
    }

    private static void addRuns(List<MulticolorLineSegment> segs, String text, byte[] col, int from, int to) {
        int i = from;
        while (i < to) {
            int j = i + 1;
            while (j < to && col[j] == col[i]) j++;
            segs.add(new MulticolorLineSegment(text.substring(i, j), col[i]));
            i = j;
        }
    }
}
