/*
 * BML Style - a shared client library for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package bmlstyle;

import com.wurmonline.shared.util.MulticolorLineSegment;

import java.util.ArrayList;
import java.util.List;

/** Turns the rules' pieces into the game's multi-colour line. Called from the game's chat code. */
public final class ChatHook {

    private ChatHook() { }

    /** ":name:" emoji codes as SkloGraphics writes them */
    private static volatile Boolean emojiMod;
    /** every emoji name SkloGraphics knows (from its emoji list), or null when the list can't be read */
    private static volatile java.util.Set<String> emojiNames;

    /**
     * True when the line holds an emoji code and the SkloGraphics emoji are loaded. SkloGraphics draws emoji only on
     * one-colour lines, so such a line stays one colour (rank tags are kept as text) and the emoji show as pictures.
     * Codes are matched against SkloGraphics' own emoji list (its emoji/emoji.tsv data file), so :100:, :+1: and
     * :8ball: count, while times such as 12:30:45 don't.
     */
    public static boolean emoji(String text) {
        Settings s = BmlStyle.settings;
        if (s != null && !s.emojiLines) return false;
        if (text == null || text.indexOf(':') < 0 || !emojiLoaded()) return false;
        java.util.Set<String> names = emojiNames;
        int i = text.indexOf(':');
        while (i >= 0) {
            int j = text.indexOf(':', i + 1);
            if (j < 0) return false;
            if (j > i + 1 && known(names, text, i, j)) return true;
            i = j;
        }
        return false;
    }

    private static boolean known(java.util.Set<String> names, String text, int i, int j) {
        String code = text.substring(i + 1, j);
        for (int k = 0; k < code.length(); k++) {
            char c = code.charAt(k);
            if (!((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '+' || c == '-')) return false;
        }
        if (names != null) return names.contains(code);
        // no list: a code with a letter, or digits not touching other digits (so 12:30:45 is not one)
        for (int k = 0; k < code.length(); k++) if (code.charAt(k) >= 'a' && code.charAt(k) <= 'z') return true;
        boolean digitBefore = i > 0 && Character.isDigit(text.charAt(i - 1));
        boolean digitAfter = j + 1 < text.length() && Character.isDigit(text.charAt(j + 1));
        return !digitBefore && !digitAfter;
    }

    private static boolean emojiLoaded() {
        Boolean m = emojiMod;
        if (m != null) return m;
        ClassLoader cl = ChatHook.class.getClassLoader();
        Class<?> chat = null;
        try {
            chat = Class.forName("com.wurmonline.client.renderer.gui.EmojiChat", false, cl);
            m = Boolean.TRUE;
        } catch (Throwable t) {
            m = Boolean.FALSE;
        }
        if (m) {
            java.util.Set<String> n = readNames(cl);
            if (n == null && chat.getClassLoader() != null) n = readNames(chat.getClassLoader());
            if (n == null) n = readNames(Thread.currentThread().getContextClassLoader());
            if (n == null) n = readNamesFromJar();
            emojiNames = n;
        }
        emojiMod = m;
        return m;
    }

    /** reads the emoji names (name, short name and aliases columns) from SkloGraphics' emoji list */
    private static java.util.Set<String> readNamesFromJar() {
        java.io.File jar = new java.io.File("mods" + java.io.File.separator + "skloGraphics", "SkloGraphics.jar");
        if (!jar.isFile()) return null;
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(jar)) {
            java.util.zip.ZipEntry e = z.getEntry("emoji/emoji.tsv");
            return e == null ? null : readNames(z.getInputStream(e));
        } catch (Throwable t) {
            return null;
        }
    }

    private static java.util.Set<String> readNames(ClassLoader cl) {
        if (cl == null) return null;
        try {
            return readNames(cl.getResourceAsStream("emoji/emoji.tsv"));
        } catch (Throwable t) {
            return null;
        }
    }

    private static java.util.Set<String> readNames(java.io.InputStream stream) {
        try (java.io.InputStream in = stream) {
            if (in == null) return null;
            java.util.Set<String> out = new java.util.HashSet<>();
            java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
            String l;
            while ((l = r.readLine()) != null) {
                String[] f = l.split("\t", -1);
                if (f.length > 0 && !f[0].isEmpty()) out.add(f[0]);
                if (f.length > 7 && !f[7].isEmpty()) out.add(f[7]);
                if (f.length > 8) for (String a : f[8].split(",")) if (!a.trim().isEmpty()) out.add(a.trim());
            }
            return out.isEmpty() ? null : out;
        } catch (Throwable t) {
            return null;
        }
    }

    /** the line's text with our rank tags, as one plain string (for emoji lines) */
    public static String plain(String context, float r, float g, float b, String text) {
        List<MulticolorLineSegment> s = line(context, r, g, b, text);
        if (s == null) return text;
        StringBuilder sb = new StringBuilder();
        for (MulticolorLineSegment x : s) sb.append(x.getText());
        return sb.toString();
    }

    /** a one-colour server line (r, g, b 0..1): the new multi-colour line, or null to leave it */
    public static List<MulticolorLineSegment> line(String context, float r, float g, float b, String text) {
        int base = (clamp(r) << 16) | (clamp(g) << 8) | clamp(b);
        return segments(BmlStyle.chat(context, text, base));
    }

    /** older form without the line's colour (white base) */
    public static List<MulticolorLineSegment> line(String context, String text) {
        return segments(BmlStyle.chat(context, text));
    }

    private static int clamp(float f) { return Math.max(0, Math.min(255, Math.round(f * 255f))); }

    private static List<MulticolorLineSegment> segments(List<ChatPiece> p) {
        if (p == null) return null;
        List<MulticolorLineSegment> out = new ArrayList<>(p.size());
        for (ChatPiece c : p) out.add(new MulticolorLineSegment(c.text, BmlStyle.code(c.rgb)));
        return out;
    }

    /** a multi-colour server line: joined and offered to the rules again, else group names painted in */
    public static List<MulticolorLineSegment> recolour(String context, List<MulticolorLineSegment> in) {
        if (in == null) return null;
        StringBuilder sb = new StringBuilder();
        for (MulticolorLineSegment s : in) sb.append(s.getText());
        List<MulticolorLineSegment> ruled = segments(BmlStyle.chat(context, sb.toString()));
        List<MulticolorLineSegment> decorated = BmlStyle.decorateSegments(context, ruled == null ? in : ruled);
        return decorated != null ? decorated : ruled;
    }
}
