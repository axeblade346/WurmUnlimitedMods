package areamarker;

import java.util.logging.Logger;

/**
 * Logging with no link to any game class. The mod's start-up code (configure, preInit, init) may only use classes
 * like this one: a class that names a game class makes Java load that game class before the other mods have
 * changed it, and then they cannot (the 1.0.0 crash at launch: TilesOverlay was frozen for bdew's fixvbo).
 */
final class Log {
    private static final Logger LOG = Logger.getLogger("AreaMarker");
    private Log() {}
    static void log(String s) { LOG.info("[AreaMarker] " + s); }
}
