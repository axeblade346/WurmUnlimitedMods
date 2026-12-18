/*
 * Autorun Lock - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package autorunlock;

/**
 * What is ahead on the straight way you are going: bridge sections that are not finished (or missing), and the
 * places where road and bridge (or bridge and building) join. Names none of the game's classes, so it can be tested alone.
 * Distances and heights in metres (a tile is 4), directions in degrees: 0 = north (-y), 90 = east (+x).
 */
final class Ahead {

    /** one section of a bridge */
    static final class Deck {
        final boolean done, northSouth;    // finished; the way the bridge runs
        final float from, to;              // deck height at its north (or west) and south (or east) edge
        Deck(boolean done, boolean northSouth, float from, float to) { this.done = done; this.northSouth = northSouth; this.from = from; this.to = to; }
        float height(float x, float y) {
            float f = (northSouth ? y : x) / 4f;
            f -= (float) Math.floor(f);
            return from + (to - from) * f;
        }
        /** the height at the edge you come in over, going along (step is +1 or -1) */
        float edge(int step) { return step > 0 ? from : to; }
    }

    interface Land {
        float ground(float x, float y);
        /** the bridge section on this tile whose deck is nearest this height, or null */
        Deck deck(int tx, int ty, float height);
        /** a building has a finished floor on this tile at about this height */
        boolean floor(int tx, int ty, float height);
    }

    /** a step this high (metres) can still be one surface; more is a drop, or a bridge over or under you */
    static final float STEP = 1.5f;

    float open = Float.NaN;   // metres to the first section you can't cross, NaN = none
    float join = Float.NaN;   // metres to the first join
    boolean onDeck;           // you are on a bridge now
    boolean decks;            // a bridge is under you or on your way (the ground's slopes don't count then)

    static Ahead look(Land land, float x, float y, float height, boolean onBridge, boolean onFloor, float dir, float far) {
        Ahead a = new Ahead();
        double r = Math.toRadians(dir);
        float sx = (float) Math.sin(r), sy = (float) -Math.cos(r);
        int tx = tile(x), ty = tile(y);
        Deck on = onBridge ? land.deck(tx, ty, height) : null;
        if (on != null && Math.abs(on.height(x, y) - height) > 2 * STEP) on = null;
        a.onDeck = a.decks = on != null;
        float h = on != null ? on.height(x, y) : onFloor ? height : land.ground(x, y);
        boolean floor = on == null && onFloor;
        for (float d = 0.25f; d <= far; d += 0.25f) {
            float vx = sx, vy = sy;
            if (on != null) {
                // on the bridge only the way along it counts: its sides are closed, you slide along them
                if (on.northSouth) { vx = 0; vy = Math.signum(sy) * (Math.abs(sy) < 0.35f ? 0 : 1); }
                else { vy = 0; vx = Math.signum(sx) * (Math.abs(sx) < 0.35f ? 0 : 1); }
                if (vx == 0 && vy == 0) return a;
            }
            x += vx * 0.25f;
            y += vy * 0.25f;
            int nx = tile(x), ny = tile(y);
            if (nx == tx && ny == ty) {
                h = on != null ? on.height(x, y) : floor ? h : land.ground(x, y);
                continue;
            }
            int dx = nx - tx, dy = ny - ty;
            Deck next = land.deck(nx, ny, h);
            if (on != null) {
                float end = on.northSouth ? (dy > 0 ? on.to : on.from) : (dx > 0 ? on.to : on.from);
                if (next != null && next.northSouth == on.northSouth && Math.abs(next.edge(dx + dy) - end) <= STEP) {
                    if (!next.done) { a.open = d; return a; }
                    on = next;
                } else {
                    floor = land.floor(nx, ny, end);
                    if (!floor && Math.abs(land.ground(x, y) - end) > STEP) { a.open = d; return a; }
                    if (Float.isNaN(a.join)) a.join = d;
                    on = null;
                    h = floor ? end : land.ground(x, y);
                }
            } else {
                boolean along = next != null && (next.northSouth ? dy != 0 : dx != 0);
                if (along && Math.abs(next.edge(next.northSouth ? dy : dx) - h) <= STEP) {
                    if (!next.done) { a.open = d; return a; }
                    if (Float.isNaN(a.join)) a.join = d;
                    a.decks = true;
                    on = next;
                    floor = false;
                    h = on.height(x, y);
                } else if (floor) {
                    if (!land.floor(nx, ny, h)) {
                        if (Math.abs(land.ground(x, y) - h) > STEP) return a;   // the building's end: a wall or the game stops you
                        floor = false;
                        h = land.ground(x, y);
                    }
                } else h = land.ground(x, y);
            }
            tx = nx;
            ty = ny;
        }
        return a;
    }

    /**
     * For boats: metres until the ground is higher than limit (metres, below 0: -2 = the boat needs 2 m of water), or NaN.
     * Going from shallow into deeper water is fine (leaving a harbour). depth[0] gets the water's depth there.
     */
    static float shallow(Land land, float x, float y, float dir, float limit, float far, float[] depth) {
        double r = Math.toRadians(dir);
        float sx = (float) Math.sin(r), sy = (float) -Math.cos(r);
        float last = land.ground(x, y);
        for (float d = 0.5f; d <= far; d += 0.5f) {
            float g = land.ground(x + sx * d, y + sy * d);
            if (g > limit && g > last + 0.005f) { depth[0] = Math.max(0f, -g); return d; }
            last = g;
        }
        return Float.NaN;
    }

    /**
     * On foot or riding: metres until water deeper than limit (metres, 0 = any water), or NaN. Nothing when you are in
     * water that deep already (you went in on purpose). depth[0] gets the deepest water within far.
     */
    static float deep(Land land, float x, float y, float dir, float limit, float far, float[] depth) {
        if (-land.ground(x, y) > limit) return Float.NaN;
        double r = Math.toRadians(dir);
        float sx = (float) Math.sin(r), sy = (float) -Math.cos(r), first = Float.NaN;
        depth[0] = 0f;
        for (float d = 0.5f; d <= far; d += 0.5f) {
            float w = -land.ground(x + sx * d, y + sy * d);
            if (w <= limit) continue;
            if (Float.isNaN(first)) first = d;
            depth[0] = Math.max(depth[0], w);
        }
        return first;
    }

    static int tile(float v) { return (int) Math.floor(v / 4f); }
}
