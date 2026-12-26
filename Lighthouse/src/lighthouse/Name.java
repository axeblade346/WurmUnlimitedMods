/*
 * Lighthouse - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package lighthouse;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the name of a lamp says : "Lighthouse 8 Pulse" = 8 beams that pulse, "Lighthouse" = the normal number of beams.
 * A name in between is fine : "Lighthouse North 2". No game classes here.
 */
public final class Name {
    public static final int MOST_BEAMS = 8;
    /** the longest name the server takes for a lamp, and the only characters it allows */
    public static final int LONGEST = 20;
    private static final Pattern ALLOWED = Pattern.compile("[a-zA-Z0-9'\\- .,+/!()]*");
    private static final Pattern NUMBER = Pattern.compile("\\d+");
    private static final Pattern PULSE = Pattern.compile("(?<![a-z])puls(e|es|ing)(?![a-z])", Pattern.CASE_INSENSITIVE);

    /** the name without its number and Pulse */
    public final String base;
    /** 1 to 8, or 0 when the name has no number */
    public final int beams;
    public final boolean pulse;

    private Name(String base, int beams, boolean pulse) {
        this.base = base;
        this.beams = beams;
        this.pulse = pulse;
    }

    public static Name parse(String text) {
        String t = text == null ? "" : text.replace('"', ' ').trim();
        int beams = 0;
        Matcher n = NUMBER.matcher(t);
        if (n.find()) {
            String d = n.group().replaceFirst("^0+(?=.)", "");
            beams = d.length() > 2 ? MOST_BEAMS : Math.max(1, Math.min(MOST_BEAMS, Integer.parseInt(d)));
            t = t.substring(0, n.start()) + " " + t.substring(n.end());
        }
        Matcher p = PULSE.matcher(t);
        boolean pulse = p.find();
        if (pulse) t = t.substring(0, p.start()) + " " + t.substring(p.end());
        return new Name(t.replaceAll("\\s+", " ").trim(), beams, pulse);
    }

    /** the name to give the lamp. A name that makes no lighthouse gets no number and no Pulse. */
    public static String make(String base, int beams, boolean pulse) {
        String b = base.trim().replaceAll("\\s+", " ");
        if (!lighthouse(b)) return b;
        return b + (beams != Config.beams ? " " + beams : "") + (pulse ? " Pulse" : "");
    }

    public static boolean lighthouse(String text) {
        return matches(text, Config.names);
    }

    /** null, or what is wrong with the text in the name box */
    public static String wrong(String base, String whole) {
        if (base.trim().isEmpty()) return "Type a name";
        if (!ALLOWED.matcher(whole).matches()) return "The server only takes letters, numbers, spaces and ' - . , + / ! ( )";
        Name n = parse(base);
        if (lighthouse(base) && (n.beams != 0 || n.pulse)) return "Leave the number and Pulse out of the name, and pick them below";
        if (whole.length() > LONGEST) return "Too long : " + whole.length() + " letters, the server takes " + LONGEST;
        return null;
    }

    static boolean matches(String text, String[] names) {
        if (text == null) return false;
        String t = text.replace('"', ' ').trim().toLowerCase(Locale.ROOT);
        for (String n : names) {
            // "Lighthouse" and "Lighthouse North" but not "Lighthousekeeper"
            if (t.startsWith(n) && (t.length() == n.length() || !Character.isLetter(t.charAt(n.length())))) return true;
        }
        return false;
    }

    /** the part of the lamp's texts that makes it a lighthouse, or null */
    static String of(String description, String name) {
        if (lighthouse(description)) return description;
        int q = name == null ? -1 : name.indexOf('"');             // some servers put it in the name : lamp "Lighthouse"
        return q >= 0 && lighthouse(name.substring(q)) ? name.substring(q) : null;
    }

    public static int normalBeams() {
        return Config.beams;
    }
}
