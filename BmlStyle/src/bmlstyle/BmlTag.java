/*
 * BML Style - a shared client library for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package bmlstyle;

import org.w3c.dom.Element;

/** One BML tag (label, text, button, header, ...) just before the game reads it. */
public final class BmlTag {

    private final Element e;
    private final String title;

    BmlTag(Element e, String title) {
        this.e = e;
        this.title = title;
    }

    /** the tag's name: label, text, button, header, input, ... */
    public String name() { return e.getNodeName(); }

    /** the window's title */
    public String windowTitle() { return title; }

    public String text() { return attr("text"); }

    public String id() { return attr("id"); }

    /** an attribute, "" when not set */
    public String attr(String key) {
        String v = e.getAttribute(key);
        return v == null ? "" : v;
    }

    /** set an attribute the game reads (color, type, hover, size ...). Never change ids. */
    public void setAttr(String key, String value) {
        if ("id".equals(key)) return;
        e.setAttribute(key, value);
    }

    /** the tag's text colour (0-255 each) */
    public void setColour(int r, int g, int b) {
        setAttr("color", clamp(r) + "," + clamp(g) + "," + clamp(b));
    }

    public void setColour(int rgb) {
        rgb = Settings.readable(rgb) & 0xFFFFFF; // never dark text on the dark skin
        setColour((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255);
    }

    /** bold, italic or bolditalic (labels and text only) */
    public void setType(String type) { setAttr("type", type); }

    private static int clamp(int v) { return Math.max(0, Math.min(255, v)); }
}
