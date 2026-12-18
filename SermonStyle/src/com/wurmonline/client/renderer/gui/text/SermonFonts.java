/*
 * Sermon Style - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package com.wurmonline.client.renderer.gui.text;

import java.awt.Font;

/** Makes a game text font from any font installed on the computer (GuiTextFont's maker is package-only). */
public final class SermonFonts {

    private SermonFonts() { }

    public static TextFont make(String family, boolean bold, int size) {
        return new GuiTextFont(new Font(family, bold ? Font.BOLD : Font.PLAIN, size));
    }
}
