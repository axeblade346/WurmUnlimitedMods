/*
 * BML Style - a shared client library for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package bmlstyle;

import java.util.List;

/**
 * A mod's colours for chat lines. Register with {@link BmlStyle#registerChat(ChatRule)}. Each line the server
 * sends goes to the registered rules in turn; the first that returns pieces wins. Tab names are given without
 * the game's leading ':' (the Event tab is "Event"). Works for one-colour and multi-colour server lines.
 */
public interface ChatRule {

    /** the line in coloured pieces, or null to leave it (and let the next rule try) */
    List<ChatPiece> line(String tab, String text);

    /** the font for a tab, or null for the game's own */
    default FontSpec font(String tab) { return null; }

    /** true: lines already read in this tab are not drawn darker */
    default boolean keepBright(String tab) { return false; }
}
