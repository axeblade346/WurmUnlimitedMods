/*
 * Self Help - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package selfhelp;

import java.text.Normalizer;

/** Wurm chat shows only plain characters: long dashes, curly quotes and the like are turned into plain ones. */
final class Ascii {

    private Ascii() { }

    static String plain(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < 128) { b.append(c == '\t' ? ' ' : c); continue; }
            switch (c) {
                case '\u2010': case '\u2011': case '\u2012': case '\u2013': case '\u2014': case '\u2015': case '\u2212': case '\u00AD':
                    b.append('-'); break;
                case '\u2018': case '\u2019': case '\u201A': case '\u201B': case '\u2032': case '\u00B4': case '\u0060':
                    b.append('\''); break;
                case '\u201C': case '\u201D': case '\u201E': case '\u201F': case '\u2033': case '\u00AB': case '\u00BB':
                    b.append('"'); break;
                case '\u2026': b.append("..."); break;
                case '\u2022': case '\u00B7': case '\u2023': case '\u25CF': b.append('*'); break;
                case '\u00A0': case '\u2002': case '\u2003': case '\u2009': case '\u202F': b.append(' '); break;
                case '\u00D7': b.append('x'); break;
                case '\u2192': b.append("->"); break;
                case '\u00B0': b.append(" deg"); break;
                default:
                    String d = Normalizer.normalize(String.valueOf(c), Normalizer.Form.NFD).replaceAll("[^\\x00-\\x7F]", "");
                    b.append(d);
            }
        }
        return b.toString();
    }
}
