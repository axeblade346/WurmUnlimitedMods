/*
 * Sermon Style - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package sermonstyle;

import bmlstyle.BmlRule;
import bmlstyle.BmlTag;
import bmlstyle.ButtonLook;
import bmlstyle.FontSpec;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** BML Style rule for the sermon tracker, Sermon History and Sermon Warning windows. */
final class SermonWindows implements BmlRule {

    private static final int NONE = 0, TRACKER = 1, HISTORY = 2, WARNING = 3;
    private static final Pattern GAIN = Pattern.compile("^\\(?\\s*(\\d+(?:\\.\\d+)?)\\s*\\)?$");
    private static final Pattern GAINS = Pattern.compile("\\(\\s*(\\d+\\.\\d+)\\s*\\)");
    private static final Pattern DATE = Pattern.compile("^\\[?[A-Z][a-z]{2} \\d{1,2}, \\d{4}.*");

    private int kind = NONE;
    private float low, high;
    /** the last history's range, for the Sermon tab's gain colours */
    static volatile float lastLow = Float.NaN, lastHigh = Float.NaN;

    @Override
    public boolean claims(String title, String bml) {
        kind = NONE;
        if (!Settings.enabled) return false;
        if (!Settings.historyTitle.isEmpty() && title.contains(Settings.historyTitle)) kind = HISTORY;
        else if (!Settings.warningTitle.isEmpty() && title.contains(Settings.warningTitle)) kind = WARNING;
        else if (!Settings.trackerMatch.isEmpty() && bml.contains(Settings.trackerMatch)) kind = TRACKER;
        return kind != NONE;
    }

    @Override
    public String rewrite(String title, String bml) {
        if (kind == HISTORY) {
            low = Float.MAX_VALUE;
            high = -Float.MAX_VALUE;
            Matcher m = GAINS.matcher(bml);
            while (m.find()) {
                float v = Float.parseFloat(m.group(1));
                low = Math.min(low, v);
                high = Math.max(high, v);
            }
            if (low <= high) { lastLow = low; lastHigh = high; }
        }
        return bml;
    }

    @Override
    public boolean liveTimers(String title) {
        return kind == TRACKER && Settings.liveTimers;
    }

    /** next to the tracker's View Sermon History button (BML Style 1.2 and later); under the window before that */
    private static bmlstyle.ExtraButton beside(bmlstyle.ExtraButton b) {
        try { return b.beside("View Sermon History"); } catch (Throwable t) { return b; }
    }

    @Override
    public java.util.List<bmlstyle.ExtraButton> extraButtons(String title, String bml) {
        if (kind != TRACKER) return null;
        try {
            bmlstyle.BmlStyle.class.getMethod("openGroups");
            return java.util.Collections.singletonList(beside(new bmlstyle.ExtraButton("Player groups", bmlstyle.BmlStyle::openGroups)));
        } catch (Throwable t) {
            return null;
        }
    }

    @Override
    public void tag(BmlTag t) {
        String n = t.name();
        if (!"label".equals(n) && !"text".equals(n)) return;
        String s = t.text().trim();
        int c = Settings.displayColour(s);
        if (c < 0) {
            if (kind == TRACKER && s.contains("Empty")) c = Settings.empty;
            else if (kind == HISTORY) {
                Matcher m = GAIN.matcher(s);
                if (m.matches() && low <= high) c = Settings.gainColour(Float.parseFloat(m.group(1)), low, high);
                else if (DATE.matcher(s).matches()) c = Settings.date;
            } else if (kind == WARNING && ("bold".equals(t.attr("type")) || "bolditalic".equals(t.attr("type")))) {
                c = Settings.warning;
            }
        }
        if (c >= 0) t.setColour(c);
    }

    @Override
    public ButtonLook button(String id, String text) {
        if (id.startsWith("header")) return null;
        ButtonLook l = new ButtonLook();
        l.text = Settings.buttonText;
        l.offText = Settings.buttonOffText;
        l.offFace = Settings.buttonOffBack;
        if (Settings.idIn(id, Settings.withdrawIds)) l.withBorder(Settings.withdrawBorder, Settings.borderWidth);
        else if (Settings.idIn(id, Settings.joinIds) || (kind == WARNING && Settings.idIn(id, Settings.okIds))) {
            l.withBorder(Settings.joinBorder, Settings.borderWidth);
        }
        return l;
    }

    @Override
    public FontSpec font() { return Settings.font; }
}
