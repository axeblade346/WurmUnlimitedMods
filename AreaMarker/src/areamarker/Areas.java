package areamarker;

import com.wurmonline.client.comm.ServerConnectionListenerClass;
import com.wurmonline.client.game.World;
import com.wurmonline.client.renderer.cell.GroundItemCellRenderable;
import com.wurmonline.client.renderer.gui.HeadsUpDisplay;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

/**
 * The areas shown. Until 1.0.1 drawn with the game's own TilesOverlay (drew thick black with SkloGraphics); since
 * 1.0.3 as the game's own thin tile outline in each part's colour (Lines). Formerly: the same see-through tile frame as highway protection,
 * so they show on the Legacy and the Modern renderer and need no outline/line drawing.
 */
public final class Areas {
    private static final Logger LOG = Logger.getLogger("AreaMarker");
    public static volatile HeadsUpDisplay hud;

    public static void log(String s) { Log.log(s); }

    /** what to draw around one centre tile */
    static final class Part {
        final int range; final int shape; final float[] colour;   // shape: 0 square, 1 circle, 2 square outline, 3 circle outline
        Part(int range, int shape, float[] colour) { this.range = range; this.shape = shape; this.colour = colour; }
    }

    public static final class Area {
        final String key, label;
        final int cx, cy, layer, floor;
        final long bridge;
        final List<Part> parts = new ArrayList<>();
        int builtAtX = Integer.MIN_VALUE, builtAtY;
        float originX, originY;
        long builtAt;

        Area(String key, String label, int cx, int cy, int layer, int floor, long bridge) {
            this.key = key; this.label = label; this.cx = cx; this.cy = cy; this.layer = layer; this.floor = floor; this.bridge = bridge;
        }

        public String label() { return label; }
    }

    private static final Map<String, Area> areas = new LinkedHashMap<>();
    private static int ticks;

    public static boolean has(String key) { return areas.containsKey(key); }
    public static boolean any() { return !areas.isEmpty(); }
    public static List<Area> list() { return new ArrayList<>(areas.values()); }

    // ------------------------------------------------------------------ targets
    /** a spot an area can be centred on: a ground item or a tile */
    public static final class Target {
        public final String key, name, model;
        public final int x, y, layer, floor;
        public final long bridge;
        Target(String key, String name, String model, int x, int y, int layer, int floor, long bridge) {
            this.key = key; this.name = name; this.model = model; this.x = x; this.y = y; this.layer = layer; this.floor = floor; this.bridge = bridge;
        }
        public boolean isAltar() {
            return model != null && model.startsWith("model.decoration.altar") && !model.contains("unfinished");
        }
        public boolean isGuardTower() { return model != null && model.startsWith("model.structure.guardtower"); }
        public boolean isArcheryTower() { return model != null && model.startsWith("model.structure.archerytower"); }
        public String where() { return name + " (" + x + ", " + y + (layer < 0 ? ", cave" : "") + ")"; }
    }

    /** the right-clicked thing, or null when it has no place on the map we know */
    public static Target target(long id) {
        try {
            int type = (int) (id & 0xFFL);
            if (type == 3 || type == 17) {                       // surface tile, cave tile
                int x = (short) (id >> 32 & 0xFFFFL), y = (short) (id >> 16 & 0xFFFFL);
                int floor = Math.max(0, (short) (id >> 48 & 0xFFFFL) / 30);
                return new Target("tile:" + x + ":" + y + ":" + type, type == 17 ? "cave tile" : "tile", null, x, y, type == 17 ? -1 : 0, floor, -10L);
            }
            GroundItemCellRenderable g = groundItem(id);
            if (g == null) return null;
            Object data = field(GroundItemCellRenderable.class, g, "item");
            String model = String.valueOf(data.getClass().getMethod("getModelName").invoke(data));
            long bridge = (Long) data.getClass().getMethod("getBridgeId").invoke(data);
            float px = g.getXPos(), py = g.getYPos(), ph = g.getHPos();
            int x = (int) Math.floor(px / 4f), y = (int) Math.floor(py / 4f);   // the tile under the middle of the item
            int layer = g.getLayer() < 0 ? -1 : 0;
            int floor = 0;
            if (bridge <= 0L) {
                World w = hud.getWorld();
                float ground = layer < 0 ? w.getCaveBuffer().getInterpolatedFloor(px, py) : w.getNearTerrainBuffer().getInterpolatedHeight(px, py);
                if (ph - ground > 2.5f) floor = Math.round((ph - ground) / 3f);
            }
            return new Target("item:" + id, g.getHoverName(), model, x, y, layer, floor, bridge);
        } catch (Throwable e) {
            log("target " + id + " FAILED : " + e);
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static GroundItemCellRenderable groundItem(long id) throws Exception {
        ServerConnectionListenerClass l = hud.getWorld().getServerConnection().getServerConnectionListener();
        Map<Long, GroundItemCellRenderable> m = (Map<Long, GroundItemCellRenderable>) field(ServerConnectionListenerClass.class, l, "groundItems");
        return m.get(id);
    }

    private static Object field(Class<?> c, Object o, String name) throws Exception {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    // ------------------------------------------------------------------ making areas
    public static Area sermon(Target t) {
        Area a = new Area(t.key, "Sermon area : " + t.where(), t.x, t.y, t.layer, t.floor, t.bridge);
        a.parts.add(new Part(Settings.sermonRange, 0, Settings.sermonColour));
        if (Settings.sermonHearRange > Settings.sermonRange) a.parts.add(new Part(Settings.sermonHearRange, 2, Settings.hearColour));
        return put(a);
    }

    public static Area towerSpacing(Target t) {
        int s = t.isArcheryTower() ? Settings.archeryTowerSpacing : Settings.towerSpacing;
        Area a = new Area(t.key, "Tower spacing (" + s + " tiles) : " + t.where(), t.x, t.y, t.layer, 0, -10L);
        if (s > 1) a.parts.add(new Part(s - 1, 2, Settings.towerNoColour));   // last tile too near
        a.parts.add(new Part(s, 2, Settings.towerOkColour));                     // first tile the next tower may use
        return put(a);
    }

    /** shape 0 square, 1 circle, 2 outline (square ring) */
    public static Area custom(Target t, int range, int shape, float[] colour) {
        int side = range * 2 + 1;
        Area a = new Area(t.key, "Area " + side + " x " + side + " : " + t.where(), t.x, t.y, t.layer, t.floor, t.bridge);
        int s = shape == 2 ? 2 : shape;
        if (s != 2 && range > Settings.maxFilledRange) s = shape == 1 ? 3 : 2;   // too many tiles: outline only
        a.parts.add(new Part(range, s, colour));
        return put(a);
    }

    private static Area put(Area a) {
        remove(a.key);
        areas.put(a.key, a);
        build(a);
        return a;
    }

    public static boolean remove(String key) {
        Area a = areas.remove(key);
        if (a == null) return false;
        drop(a);
        return true;
    }

    public static int clearAll() {
        int n = areas.size();
        areas.clear();
        lines();
        return n;
    }

    /** a new game world (login, server change): the old overlays belong to the old world */
    public static void newWorld() {
        areas.clear();
        lines();
    }

    private static void drop(Area a) {
        lines();
    }

    // ------------------------------------------------------------------ drawing
    private static void build(Area a) {
        World w = hud == null ? null : hud.getWorld();
        if (w == null) return;
        a.builtAtX = w.getPlayerCurrentTileX();
        a.builtAtY = w.getPlayerCurrentTileY();
        a.builtAt = System.currentTimeMillis();
        a.originX = w.getRenderOriginX();
        a.originY = w.getRenderOriginY();
        lines();
    }

    /** tiles further than this from you are not drawn (the game keeps ground heights only near you) */
    private static final int NEAR = 60;

    /** every area's outline, one group per colour part (1.0.3: the game's own tile outline, thin and coloured) */
    static void lines() {
        List<Lines.Group> groups = new ArrayList<>();
        World w = hud == null ? null : hud.getWorld();
        int px = 0, py = 0;
        try { if (w != null) { px = w.getPlayerCurrentTileX(); py = w.getPlayerCurrentTileY(); } } catch (Throwable e) { w = null; }
        if (w != null) {
            for (Area a : areas.values()) {
                if (a.layer < 0) continue;   // the game's tile outline is for the surface
                for (Part p : a.parts) {
                    java.util.Set<Long> in = new java.util.HashSet<>();
                    for (int dx = -p.range; dx <= p.range; dx++)
                        for (int dy = -p.range; dy <= p.range; dy++)
                            if (inside(p, dx, dy)) in.add(key(a.cx + dx, a.cy + dy));
                    List<int[]> edge = new ArrayList<>(), inner = new ArrayList<>();
                    java.util.Set<Long> edgeKeys = new java.util.HashSet<>();
                    for (int dx = -p.range; dx <= p.range; dx++) {
                        for (int dy = -p.range; dy <= p.range; dy++) {
                            int x = a.cx + dx, y = a.cy + dy;
                            if (!in.contains(key(x, y)) || Math.max(Math.abs(x - px), Math.abs(y - py)) > NEAR) continue;
                            if (!in.contains(key(x, y - 1)) || !in.contains(key(x + 1, y)) || !in.contains(key(x, y + 1)) || !in.contains(key(x - 1, y))) {
                                edge.add(new int[] { x, y });
                                edgeKeys.add(key(x, y));
                            }
                        }
                    }
                    // the tiles just inside the edge are filled too, so the edge's inner line is hidden
                    for (int[] e : edge) {
                        for (int[] d : new int[][] { { 0, -1 }, { 1, 0 }, { 0, 1 }, { -1, 0 }, { 1, 1 }, { 1, -1 }, { -1, 1 }, { -1, -1 } }) {
                            long k = key(e[0] + d[0], e[1] + d[1]);
                            if (in.contains(k) && edgeKeys.add(k)) inner.add(new int[] { e[0] + d[0], e[1] + d[1] });
                        }
                    }
                    if (!edge.isEmpty())
                        groups.add(new Lines.Group(edge, inner, new float[] { p.colour[0] / 255f, p.colour[1] / 255f, p.colour[2] / 255f }));
                }
            }
        }
        Lines.set(groups);
    }

    private static long key(int x, int y) { return ((long) x << 32) ^ (y & 0xffffffffL); }

    private static boolean inCircle(int r, int dx, int dy) { return dx * dx + dy * dy <= r * r + r; }

    static boolean inside(Part p, int dx, int dy) {
        int r = p.range;
        switch (p.shape) {
            case 1: return inCircle(r, dx, dy);
            case 2: return Math.max(Math.abs(dx), Math.abs(dy)) == r;
            case 3: return inCircle(r, dx, dy) && (!inCircle(r, dx + 1, dy) || !inCircle(r, dx - 1, dy) || !inCircle(r, dx, dy + 1) || !inCircle(r, dx, dy - 1));
            default: return true;
        }
    }

    /**
     * HeadsUpDisplay.gameTick, after. The overlay reads tile heights once, when it is built, so build it again a few
     * seconds after it is made (terrain may still be loading), when you have walked 16+ tiles since, and at once when
     * the game moves its render origin (it does that every 500 metres; the overlay's corners are fixed to the old one).
     */
    public static void tick() {
        if (areas.isEmpty()) return;
        try {
            World w = hud.getWorld();
            float ox = w.getRenderOriginX(), oy = w.getRenderOriginY();
            for (Area a : areas.values()) if (a.originX != ox || a.originY != oy) { a.originX = ox; a.originY = oy; }
            if (++ticks % 40 != 0) return;
            int px = w.getPlayerCurrentTileX(), py = w.getPlayerCurrentTileY();
            long now = System.currentTimeMillis();
            for (Area a : areas.values()) {
                boolean early = now - a.builtAt > 3000L && now - a.builtAt < 6000L;
                boolean moved = Math.max(Math.abs(px - a.builtAtX), Math.abs(py - a.builtAtY)) >= 16;
                if (early || moved) build(a);
            }
        } catch (Throwable e) { /* not in the world yet */ }
    }

    private Areas() { }
}
