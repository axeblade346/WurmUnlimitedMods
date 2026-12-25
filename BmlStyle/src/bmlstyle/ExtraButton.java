/*
 * BML Style - a shared client library for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package bmlstyle;

import java.awt.Desktop;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.net.URI;
import java.util.logging.Level;

/**
 * A button BML Style adds under a server window. It is handled on the player's computer only: the server never
 * hears of it (a server window's own buttons answer the server; these do not). Use the makers below, or your own
 * Runnable (called on the game's thread).
 */
public final class ExtraButton {

    public final String label;
    public final Runnable action;
    /** border colour 0xRRGGBB, or -1 */
    public int border = -1;
    /** the text of a server button to put this one beside (e.g. "Close"); null = in a row under the window */
    public String nextTo;

    public ExtraButton(String label, Runnable action) {
        this.label = label;
        this.action = action;
    }

    /** put this button beside the server's button with this text, when the window has one */
    public ExtraButton beside(String buttonText) {
        nextTo = buttonText;
        return this;
    }

    public ExtraButton withBorder(int colour) {
        border = colour;
        return this;
    }

    /** opens a web page in the player's own browser (http and https only) */
    public static ExtraButton openLink(String label, String url) {
        return new ExtraButton(label, () -> {
            try {
                URI u = new URI(url);
                String s = u.getScheme() == null ? "" : u.getScheme().toLowerCase(java.util.Locale.ENGLISH);
                if (!s.equals("http") && !s.equals("https")) return;
                if (Desktop.isDesktopSupported()) Desktop.getDesktop().browse(u);
                BmlStyle.say("Opened " + url + " in your browser.");
            } catch (Exception e) {
                BmlStyle.logger.log(Level.WARNING, "Could not open " + url, e);
                BmlStyle.say("Could not open the browser; the link is copied instead.");
                copy(url);
            }
        });
    }

    /** copies text to the clipboard */
    public static ExtraButton copyText(String label, String text) {
        return new ExtraButton(label, () -> {
            copy(text);
            BmlStyle.say("Copied: " + text);
        });
    }

    /** sends a chat command (e.g. /voted) to the server, exactly as if typed in chat */
    public static ExtraButton chatCommand(String label, String command) {
        return new ExtraButton(label, () -> BmlStyle.sendCommand(command));
    }

    static void copy(String text) {
        try {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null);
        } catch (Exception e) {
            BmlStyle.logger.log(Level.WARNING, "Could not copy", e);
        }
    }
}
