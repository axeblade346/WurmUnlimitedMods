/*
 * BML Style - a shared client library for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package bmlstyle;

import java.util.ArrayList;
import java.util.List;

/** A piece of a chat line in one colour (0xRRGGBB). */
public final class ChatPiece {

    public final String text;
    public final int rgb;

    public ChatPiece(String text, int rgb) {
        this.text = text;
        this.rgb = rgb;
    }

    /**
     * Helper for rules: a line painted by character ranges. Start with {@link #painter(String, int)}, paint
     * ranges, then {@link Painter#pieces()}.
     */
    public static Painter painter(String text, int base) { return new Painter(text, base); }

    public static Painter painter(String text, List<ChatPiece> pieces, int base) {
        Painter painter = new Painter(text, base);
        if (pieces == null) return painter;
        int at = 0;
        for (ChatPiece piece : pieces) {
            int end = Math.min(text.length(), at + piece.text.length());
            painter.paint(at, end, piece.rgb);
            at = end;
        }
        return painter;
    }

    public static final class Painter {
        private final StringBuilder text;
        private final List<Integer> col = new ArrayList<>();

        Painter(String t, int base) {
            text = new StringBuilder(t);
            for (int i = 0; i < t.length(); i++) col.add(base);
        }

        public String text() { return text.toString(); }

        public Painter paint(int from, int to, int rgb) {
            for (int i = Math.max(0, from); i < Math.min(col.size(), to); i++) col.set(i, rgb);
            return this;
        }

        /** replace a range's text (e.g. a rounded number) and paint it */
        public Painter replace(int from, int to, String with, int rgb) {
            text.replace(from, to, with);
            for (int i = from; i < to; i++) col.remove(from);
            for (int i = 0; i < with.length(); i++) col.add(from + i, rgb);
            return this;
        }

        public Painter insert(int at, String value, int rgb) {
            text.insert(at, value);
            for (int i = 0; i < value.length(); i++) col.add(at + i, rgb);
            return this;
        }

        public List<ChatPiece> pieces() {
            List<ChatPiece> out = new ArrayList<>();
            int i = 0;
            while (i < col.size()) {
                int j = i + 1;
                while (j < col.size() && col.get(j).equals(col.get(i))) j++;
                out.add(new ChatPiece(text.substring(i, j), col.get(i)));
                i = j;
            }
            return out;
        }
    }
}
