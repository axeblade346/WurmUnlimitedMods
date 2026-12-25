package areamarker;

import com.wurmonline.client.renderer.gui.AreaMarkerWindow;

import java.util.Locale;

/** The "area" console command. Kept out of AreaMarkerMod so that start-up never loads game classes (see Log). */
final class Console {
    private Console() {}

    static boolean handle(String line) { return console(line); }

    /** area | area clear | area list | area here <range> [circle|outline] | area sermon | area tower | area gui */
    static boolean console(String line) {
        if (line == null) return false;
        String[] a = line.trim().toLowerCase(Locale.ROOT).split("\\s+");
        if (a.length == 0 || !a[0].equals("area")) return false;
        try {
            String cmd = a.length > 1 ? a[1] : "";
            switch (cmd) {
                case "clear": out("Cleared " + Areas.clearAll() + " area(s)"); break;
                case "list":
                    if (!Areas.any()) out("No areas shown");
                    for (Areas.Area x : Areas.list()) out(x.label());
                    break;
                case "here": {
                    int r = a.length > 2 ? Integer.parseInt(a[2]) : Settings.lastRange;
                    int shape = a.length > 3 ? (a[3].startsWith("c") ? 1 : a[3].startsWith("o") ? 2 : 0) : 0;
                    if (r < 0 || r > 200) { out("range : not a number from 0 to 200 (area here 4 = 9 x 9)"); break; }
                    out(Areas.custom(here(), r, shape, Settings.areaColour).label());
                    break;
                }
                case "sermon": out(Areas.sermon(here()).label()); break;
                case "tower": out(Areas.towerSpacing(here()).label()); break;
                case "gui": AreaMarkerWindow.open(here()); break;
                default:
                    out("Area Marker " + AreaMarkerMod.VERSION + " : area clear | area list | area here <range> [square|circle|outline] | "
                            + "area sermon | area tower | area gui. Or right-click an altar, tower, item or tile > Area Marker.");
            }
        } catch (NumberFormatException e) {
            out("range : not a number (area here 4 = 9 x 9)");
        } catch (Throwable e) {
            out("FAILED : " + e);
        }
        return true;
    }

    /** the tile you stand on */
    private static Areas.Target here() {
        com.wurmonline.client.game.World w = Areas.hud.getWorld();
        int x = w.getPlayerCurrentTileX(), y = w.getPlayerCurrentTileY();
        int layer = w.getPlayerLayer() < 0 ? -1 : 0;
        return Areas.target(com.wurmonline.mesh.Tiles.getTileId(x, y, 0, layer >= 0));
    }

    private static void out(String s) {
        try { Areas.hud.consoleOutput("Area Marker : " + s); } catch (Throwable e) { Areas.log(s); }
    }

}
