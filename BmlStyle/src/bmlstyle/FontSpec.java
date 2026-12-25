/*
 * BML Style - a shared client library for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package bmlstyle;

/** A font installed on the computer (family, e.g. "Segoe UI"), its size (0 = the game's) and bold. */
public final class FontSpec {

    public final String family;
    public final int size;
    public final boolean bold;

    public FontSpec(String family, int size, boolean bold) {
        this.family = family == null ? "" : family.trim();
        this.size = size;
        this.bold = bold;
    }

    /** null when nothing differs from the game's font */
    public static FontSpec of(String family, int size, boolean bold) {
        FontSpec f = new FontSpec(family, size, bold);
        return f.family.isEmpty() && size <= 0 && !bold ? null : f;
    }

    String key() { return family + "|" + size + "|" + bold; }
}
