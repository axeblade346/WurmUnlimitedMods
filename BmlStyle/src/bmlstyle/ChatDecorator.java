package bmlstyle;

import com.wurmonline.shared.util.MulticolorLineSegment;

import java.util.List;

/** Optional client-side chat decoration, applied after chat colour rules. */
public interface ChatDecorator {

    List<ChatPiece> line(String tab, String text, List<ChatPiece> styled, int baseColour);

    List<MulticolorLineSegment> segments(String tab, List<MulticolorLineSegment> styled);
}
