/*
 * BML Style - a shared client library for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package bmlstyle;

/**
 * How a BML button is drawn: the game's main-menu button face of the player's GUI skin, its text colour, and
 * for a button that cannot be pressed a face tint and text colour. A border is drawn only while the button
 * can be pressed. Colours are 0xRRGGBB.
 */
public final class ButtonLook {

    public int text = 0xFFF0C8;
    public int offText = 0xC8C8C8;
    public int offFace = 0xFF463C;
    /** border colour, or -1 for none */
    public int border = -1;
    public int borderWidth = 2;

    /** BML Style's own look (its settings in bmlstyle.properties) */
    public static ButtonLook standard() {
        ButtonLook l = new ButtonLook();
        l.text = BmlStyle.settings.buttonText;
        l.offText = BmlStyle.settings.buttonOffText;
        l.offFace = BmlStyle.settings.buttonOffFace;
        return l;
    }

    public ButtonLook withBorder(int colour, int width) {
        border = colour;
        borderWidth = width;
        return this;
    }
}
