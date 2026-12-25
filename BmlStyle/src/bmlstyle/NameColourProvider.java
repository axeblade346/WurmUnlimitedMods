package bmlstyle;

import java.util.List;

/** Optional provider of client-side name colours, for lists, windows and other mods. */
public interface NameColourProvider {

    int colour(String context, String name);

    List<int[]> find(String context, String text);

    default void seen(String name) { }
}
