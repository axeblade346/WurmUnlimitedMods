/*
 * BML Style - a shared client library for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package bmlstyle;

/**
 * A mod's rules for some server BML windows. Register one with {@link BmlStyle#register(BmlRule)} from your
 * mod's init(). For each window the server opens, the first registered rule whose {@link #claims} answers true
 * styles it; windows no rule claims get BML Style's own general look (if allWindows=true in bmlstyle.properties).
 *
 * Everything here only changes how a window is drawn: the answer the server gets (field ids, button ids) must
 * stay the same, so never remove or rename an input, checkbox, radio, dropdown, passthrough or button.
 * All methods have defaults, so a rule only writes what it needs. They are called on the game's thread.
 */
public interface BmlRule {

    /** true: this rule styles the window. title is the window title, bml the server's BML text */
    boolean claims(String title, String bml);

    /** change the BML text before the game reads it (keep every id); return bml for no change */
    default String rewrite(String title, String bml) { return bml; }

    /** called for every tag just before the game makes a widget from it: set colours or other attributes here */
    default void tag(BmlTag tag) { }

    /**
     * the look of a button (id and text as the server sent them); null keeps the game's own button.
     * Column header buttons (ids starting "header") are best left to the game: return null for them.
     */
    default ButtonLook button(String id, String text) {
        return id != null && id.startsWith("header") ? null : ButtonLook.standard();
    }

    /**
     * buttons to add under the window, handled on the player's computer only (see {@link ExtraButton});
     * null or empty for none. Asked once, when the window is first built.
     */
    default java.util.List<ExtraButton> extraButtons(String title, String bml) { return null; }

    /** the font for this window's text, or null for the game's own */
    default FontSpec font() { return null; }
    /**
     * true: labels whose whole text is a time like "2 hours and 5 minutes" or "32 minutes" count down
     * on the player's computer while the window stays open (see BML Style 1.2).
     */
    default boolean liveTimers(String title) { return false; }

}
