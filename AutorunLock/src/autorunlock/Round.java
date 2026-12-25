/*
 * Autorun Lock - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package autorunlock;

import java.util.Arrays;
import java.util.PriorityQueue;

/**
 * The way round thorn bushes: looks 10 tiles along the line you follow, plans a way round that you (or your mount, which
 * needs room to turn) can walk, and leads back onto that same line. Names none of the game's classes, so it can be
 * tested alone. Metres and degrees: 0 = north (-y), 90 = east (+x).
 */
final class Round {

    interface Land {
        boolean thorn(int tx, int ty);
        /** how much worse than plain land this tile is to cross (0 = not; a slope or water that would stop you, trees) */
        float cost(int tx, int ty);
        /** a fence or wall between (tx, ty) and the tile dx or dy (one of them 0) further on */
        boolean wall(int tx, int ty, int dx, int dy);
        /** a cave entrance: what lies beyond is the hill above the cave, not your way */
        default boolean end(int tx, int ty) { return false; }
    }

    static final float FAR = 40f;                       // 10 tiles
    private static final float GOAL = FAR + 8f, SIDE = 24f, BACK = 8f;   // metres the plan may use: on, beside and behind
    private static final float STEP = 2.5f, CELL = 1.2f;
    private static final int TURNS = 36, REPLAN = 72, MOST = 12000;

    private boolean active, stop;
    private float[] px, py;         // the planned way, a point every half metre or so
    private boolean[] slow;         // the points in turns too sharp to run through
    private int at, replan;
    private boolean letGo;

    /** going round thorns, or on the way back to the line */
    boolean active() { return active; }

    /** thorns close ahead and no way round */
    boolean stop() { return stop; }

    static boolean stopAhead(Land land, float x, float y, float dir, float far) {
        double r = Math.toRadians(dir);
        return !Float.isNaN(first(land, x, y, (float) Math.sin(r), (float) -Math.cos(r), far, 0f));
    }

    /** plans a few made-up ways in the background, so the first real one is quick */
    static void warmUp() {
        Thread t = new Thread(() -> {
            Land land = new Land() {
                @Override public boolean thorn(int tx, int ty) { return ty == 85 && tx > 96 && tx < 104; }
                @Override public float cost(int tx, int ty) { return 0f; }
                @Override public boolean wall(int tx, int ty, int dx, int dy) { return false; }
            };
            for (int i = 0; i < 40; i++) new Round().steer(land, 400f + i * 0.1f, 378f, 0f, 402f, 402f, 0f, 0.2f, 3f + i * 0.1f, 2f, 1f);
        }, "autorunlock-warmup");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    /** a sharp turn now: stop running forward and only turn (a mount then moves at a third of its speed) */
    boolean letGo() { return letGo; }

    void end() { active = false; stop = false; letGo = false; px = py = null; }

    /**
     * Once a tick. (lx, ly) and head: the line. speed: metres a tick; radius: the tightest circle you can turn;
     * slowRadius: the same when only turning, not running (0 = no need to). clear: metres to keep from thorn tiles. Returns the direction to steer, or NaN when there is nothing to go round.
     */
    float steer(Land land, float x, float y, float dir, float lx, float ly, float head, float speed, float radius, float slowRadius, float clear) {
        stop = letGo = false;
        double r = Math.toRadians(head);
        float ux = (float) Math.sin(r), uy = (float) -Math.cos(r);
        float along = (x - lx) * ux + (y - ly) * uy, off = (x - lx) * -uy + (y - ly) * ux;
        boolean clearLine = Float.isNaN(first(land, lx + ux * along, ly + uy * along, ux, uy, FAR, clear));
        if (!active) {
            if (clearLine) return Float.NaN;
            active = true;
            px = null;
            replan = 0;
        } else if (clearLine && Math.abs(off) < 0.6f && Math.abs(Autorun.diff(dir, head)) < 6f) {
            end();
            return Float.NaN;
        }
        // about to step onto thorns whatever the plan says: stop
        double nowDir = Math.toRadians(dir);
        if (!Float.isNaN(first(land, x, y, (float) Math.sin(nowDir), (float) -Math.cos(nowDir), Math.max(0.5f, speed * 4f), 0f))) { stop = true; return dir; }
        // past the thorns: straight back onto the line, when that is clear and not too sharp a turn
        float on = along + Math.max(Math.max(3f, speed * 14f), Math.abs(off) * 1.8f);
        float bx = lx + ux * on - x, by = ly + uy * on - y, bd = dist(bx, by);
        if (clearLine && Math.abs(Autorun.diff((float) Math.toDegrees(Math.atan2(bx, -by)), dir)) < 30f
                && Float.isNaN(first(land, x, y, bx / bd, by / bd, bd, clear))) {
            px = null;
            replan = 0;
            return (float) Math.toDegrees(Math.atan2(bx, -by));
        }
        if (--replan <= 0 || (px != null && strayed(x, y))) {
            replan = REPLAN;
            plan(new Near(land, x, y), x, y, dir, off, ux, uy, head, radius, slowRadius, clear);
            at = 0;
        }
        if (px == null) {
            double d = Math.toRadians(dir);
            stop = !Float.isNaN(first(land, x, y, (float) Math.sin(d), (float) -Math.cos(d), 6f + 8f * speed, clear));
            return dir;   // keep going while there is room: from nearer there may be a way
        }
        float best = Float.MAX_VALUE;
        for (int i = at; i < Math.min(px.length, at + 12); i++) {
            float d = dist(px[i] - x, py[i] - y);
            if (d < best) { best = d; at = i; }
        }
        int i = at;
        // a slow turn within the way you still roll after letting go?
        boolean sharp = false;
        for (int k = at; k < Math.min(px.length, at + 2 + (int) ((speed * 1.9f + 0.4f) * 2f)); k++) sharp |= slow[k];
        float ahead = sharp ? 1.2f : Math.max(radius > 3.5f ? 2f : 1f, speed * 5f);
        while (i < px.length - 1 && dist(px[i] - x, py[i] - y) < ahead) i++;
        if (dist(px[i] - x, py[i] - y) < 0.3f) return dir;
        float want = (float) Math.toDegrees(Math.atan2(px[i] - x, -(py[i] - y)));
        if (slowRadius > 0f) {
            float turn = Math.abs(Autorun.diff(want, dir));
            // in a sharp turn run only to creep on when there is little left to turn
            letGo = turn > 35f || (sharp && (turn > 8f || speed > slowRadius * 0.06f));
        }
        return want;
    }

    private boolean strayed(float x, float y) {
        for (int i = at; i < Math.min(px.length, at + 12); i++) if (dist(px[i] - x, py[i] - y) < 1.2f) return false;
        return true;
    }

    /** metres to the first thorn tile on a straight way, or NaN; the tile you stand on does not count */
    private static float first(Land land, float x, float y, float ux, float uy, float far, float clear) {
        int hx = Ahead.tile(x), hy = Ahead.tile(y);
        for (float d = 0.5f; d <= far; d += 0.5f) {
            if (land.end(Ahead.tile(x + ux * d), Ahead.tile(y + uy * d))) return Float.NaN;
            if (near(land, x + ux * d, y + uy * d, clear, hx, hy)) return d;
        }
        return Float.NaN;
    }

    /** a thorn tile here or closer than clear; not counting tile (hx, hy) */
    private static boolean near(Land land, float x, float y, float clear, int hx, int hy) {
        int x0 = Ahead.tile(x - clear), x1 = Ahead.tile(x + clear), y0 = Ahead.tile(y - clear), y1 = Ahead.tile(y + clear);
        for (int tx = x0; tx <= x1; tx++)
            for (int ty = y0; ty <= y1; ty++)
                if ((tx != hx || ty != hy) && land.thorn(tx, ty)) return true;
        return false;
    }

    /** the land round you, each tile asked for once */
    private static final class Near implements Land {
        private static final int N = 40;
        private final Land land;
        private final int x0, y0;
        private final byte[] thorns = new byte[N * N];
        private final float[] costs = new float[N * N];
        Near(Land land, float x, float y) { this.land = land; x0 = Ahead.tile(x) - N / 2; y0 = Ahead.tile(y) - N / 2; Arrays.fill(costs, Float.NaN); }
        private int i(int tx, int ty) { int a = tx - x0, b = ty - y0; return a < 0 || b < 0 || a >= N || b >= N ? -1 : b * N + a; }
        @Override public boolean thorn(int tx, int ty) {
            int i = i(tx, ty);
            if (i < 0) return land.thorn(tx, ty);
            if (thorns[i] == 0) thorns[i] = (byte) (land.thorn(tx, ty) ? 1 : 2);
            return thorns[i] == 1;
        }
        @Override public float cost(int tx, int ty) {
            int i = i(tx, ty);
            if (i < 0) return land.cost(tx, ty);
            if (Float.isNaN(costs[i])) costs[i] = land.cost(tx, ty);
            return costs[i];
        }
        @Override public boolean wall(int tx, int ty, int dx, int dy) { return land.wall(tx, ty, dx, dy); }
        @Override public boolean end(int tx, int ty) { return land.end(tx, ty); }
    }

    private static boolean walls(Land land, int tx, int ty, int nx, int ny) {
        if (Math.abs(nx - tx) > 1 || Math.abs(ny - ty) > 1) return false;
        return (nx != tx && land.wall(tx, ty, nx - tx, 0)) || (ny != ty && land.wall(nx, ty, 0, ny - ty));
    }

    /**
     * What is still to go from each 1 m square to the goal, not minding how sharply you can turn: it shows plan() the
     * way, so that only tries what can work. In the line's own frame: rows along it, columns across it.
     */
    private static final class ToGo {
        final int cols, rows;
        final float side;
        final float[] cost;

        ToGo(Land land, float sx, float sy, float off0, float ux, float uy, float clear) {
            side = SIDE + Math.abs(off0) + 1f;
            cols = (int) Math.ceil(side * 2) + 1;
            rows = (int) (GOAL + BACK) + 1;
            cost = new float[cols * rows];
            Arrays.fill(cost, Float.MAX_VALUE);
            boolean[] shut = new boolean[cost.length];
            int[] tx = new int[cost.length], ty = new int[cost.length];
            float[] step = new float[cost.length];
            PriorityQueue<float[]> open = new PriorityQueue<>((a, b) -> Float.compare(a[0], b[0]));
            for (int r = 0; r < rows; r++) for (int c = 0; c < cols; c++) {
                int i = r * cols + c;
                float a = r - BACK, o = c - side, x = sx + a * ux + (o - off0) * -uy, y = sy + a * uy + (o - off0) * ux;
                tx[i] = Ahead.tile(x);
                ty[i] = Ahead.tile(y);
                shut[i] = near(land, x, y, clear * 0.4f, Integer.MIN_VALUE, 0);
                step[i] = 1f + 0.08f * Math.max(0f, Math.abs(o) - 1f) + land.cost(tx[i], ty[i]);
                if (r == rows - 1 && !shut[i]) { cost[i] = 4f * Math.max(0f, Math.abs(o) - 1f); open.add(new float[]{cost[i], i}); }
            }
            while (!open.isEmpty()) {
                float[] n = open.poll();
                int i = (int) n[1], r = i / cols, c = i % cols;
                if (n[0] > cost[i]) continue;
                for (int dr = -1; dr <= 1; dr++) for (int dc = -1; dc <= 1; dc++) {
                    int rr = r + dr, cc = c + dc;
                    if ((dr == 0 && dc == 0) || rr < 0 || cc < 0 || rr >= rows || cc >= cols) continue;
                    int j = rr * cols + cc;
                    if (shut[j]) continue;
                    float g = n[0] + (dr != 0 && dc != 0 ? 1.4f : 1f) * Math.min(step[i], step[j]) * 0.92f;
                    if (g >= cost[j]) continue;
                    if ((tx[i] != tx[j] || ty[i] != ty[j]) && walls(land, tx[j], ty[j], tx[i], ty[i])) g += 40f;
                    if (g < cost[j]) { cost[j] = g; open.add(new float[]{g, j}); }
                }
            }
        }

        float at(float a, float o) {
            int r = Math.round(a + BACK), c = Math.round(o + side);
            if (r >= rows) return 0f;
            float best = Float.MAX_VALUE;   // the nearest open square: you may stand a little closer to thorns
            for (int rr = Math.max(0, r - 1); rr <= Math.min(rows - 1, r + 1); rr++)
                for (int cc = Math.max(0, c - 1); cc <= Math.min(cols - 1, c + 1); cc++) best = Math.min(best, cost[rr * cols + cc]);
            return best;
        }
    }

    private static final class Node {
        final float x, y, dir, g, f, gone;
        final boolean slow;
        final Node from;
        Node(float x, float y, float dir, float g, float f, float gone, boolean slow, Node from) { this.slow = slow; this.x = x; this.y = y; this.dir = dir; this.g = g; this.f = f; this.gone = gone; this.from = from; }
    }

    /** the cheapest way in arcs you can turn: short, near the line, and back on it at the end */
    private void plan(Land land, float sx, float sy, float dir, float off0, float ux, float uy, float head, float radius, float slowRadius, float clear) {
        px = py = null;
        int hx = Ahead.tile(sx), hy = Ahead.tile(sy);
        float most = (float) Math.min(60.0, Math.toDegrees(STEP / radius));
        float sharp = slowRadius > 0f ? (float) Math.min(75.0, Math.toDegrees(STEP / slowRadius)) : 0f;
        float[] turns = sharp > most * 1.3f ? new float[]{0f, -most / 2, most / 2, -most, most, -sharp, sharp, -(sharp + most) / 2, (sharp + most) / 2}
                : new float[]{0f, -most / 2, most / 2, -most, most};
        int across = (int) ((SIDE + Math.abs(off0)) / CELL) + 2, wide = 2 * across + 1;
        float[] seen = new float[((int) ((GOAL + BACK + STEP) / CELL) + 3) * wide * TURNS];
        Arrays.fill(seen, Float.MAX_VALUE);
        PriorityQueue<Node> open = new PriorityQueue<>((a, b) -> Float.compare(a.f, b.f));
        ToGo toGo = new ToGo(land, sx, sy, off0, ux, uy, clear);
        if (toGo.at(0f, off0) == Float.MAX_VALUE) return;   // shut
        open.add(new Node(sx, sy, dir, 0f, toGo.at(0f, off0), 0f, false, null));
        float startClear = clear;
        while (startClear > 0f && near(land, sx, sy, startClear, hx, hy)) startClear = Math.max(0f, startClear - 0.1f);
        Node best = null;
        float bestCost = Float.MAX_VALUE;
        double[][] sin = new double[turns.length][5], cos = new double[turns.length][5];
        for (int t = 0; t < turns.length; t++) for (int k = 0; k < 5; k++) {
            double d = Math.toRadians(turns[t] * (k + 0.5f) / 5f);
            sin[t][k] = Math.sin(d) * STEP / 5;
            cos[t][k] = Math.cos(d) * STEP / 5;
        }
        for (int n = 0; n < MOST && !open.isEmpty(); n++) {
            Node c = open.poll();
            if (c.f >= bestCost) break;
            float a = (c.x - sx) * ux + (c.y - sy) * uy, o = off0 + (c.x - sx) * -uy + (c.y - sy) * ux;
            if (a >= GOAL) {
                float cost = c.g + 4f * Math.abs(o) + 0.1f * Math.abs(Autorun.diff(c.dir, head));
                if (cost < bestCost) { bestCost = cost; best = c; }
                continue;
            }
            double cs = Math.sin(Math.toRadians(c.dir)), cc = Math.cos(Math.toRadians(c.dir));
            for (int t = 0; t < turns.length; t++) {
                float turn = turns[t];
                float x = c.x, y = c.y, cost = 0f;
                int tx = Ahead.tile(x), ty = Ahead.tile(y);
                boolean ok = true;
                for (int k = 1; k <= 5 && ok; k++) {
                    x += (float) (cs * cos[t][k - 1] + cc * sin[t][k - 1]);
                    y -= (float) (cc * cos[t][k - 1] - cs * sin[t][k - 1]);
                    // starting close beside thorns is not your choice: just don't get closer
                    if (near(land, x, y, c.gone < 3f ? startClear : clear, hx, hy)) { ok = false; break; }
                    int nx = Ahead.tile(x), ny = Ahead.tile(y);
                    if (nx != tx || ny != ty) {
                        if (walls(land, tx, ty, nx, ny)) cost += 40f;
                        tx = nx;
                        ty = ny;
                    }
                }
                if (!ok) continue;
                float na = (x - sx) * ux + (y - sy) * uy, no = off0 + (x - sx) * -uy + (y - sy) * ux;
                if (na < -BACK || Math.abs(no) > SIDE + Math.abs(off0)) continue;
                cost += STEP * (1f + 0.08f * Math.abs(no) + land.cost(tx, ty)) + 0.02f * Math.abs(turn) + (Math.abs(turn) > most + 0.1f ? STEP + 1f : 0f);
                float left = toGo.at(na, no);
                if (left == Float.MAX_VALUE) continue;
                float nd = Autorun.normalise(c.dir + turn), g = c.g + cost;
                int key = ((Math.round((na + BACK) / CELL) * wide) + Math.round(no / CELL) + across) * TURNS + Math.round(nd / (360f / TURNS)) % TURNS;
                if (seen[key] <= g) continue;
                seen[key] = g;
                open.add(new Node(x, y, nd, g, g + 1.3f * left, c.gone + STEP, Math.abs(turn) > most + 0.1f, c));
            }
        }
        if (best == null) return;
        int count = 0;
        for (Node n = best; n != null; n = n.from) count++;
        Node[] way = new Node[count];
        for (Node n = best; n != null; n = n.from) way[--count] = n;
        float[] xs = new float[way.length * 5], ys = new float[way.length * 5];
        boolean[] sl = new boolean[xs.length];
        int m = 0;
        xs[m] = sx; ys[m++] = sy;
        for (int i = 1; i < way.length; i++) {
            float x = way[i - 1].x, y = way[i - 1].y, turn = Autorun.diff(way[i].dir, way[i - 1].dir);
            for (int k = 1; k <= 5; k++) {
                double d = Math.toRadians(way[i - 1].dir + turn * (k - 0.5f) / 5f);
                x += (float) Math.sin(d) * STEP / 5f;
                y -= (float) Math.cos(d) * STEP / 5f;
                sl[m] = way[i].slow;
                xs[m] = x; ys[m++] = y;
            }
        }
        slow = Arrays.copyOf(sl, m);
        px = Arrays.copyOf(xs, m);
        py = Arrays.copyOf(ys, m);
    }

    private static float dist(float dx, float dy) { return (float) Math.sqrt(dx * dx + dy * dy); }
}
