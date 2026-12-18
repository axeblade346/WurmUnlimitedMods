/*
 * Autorun Lock - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package autorunlock;

/**
 * Going over a join of road and bridge in small taps: first let go until you stand still, then press and let go
 * until you are a tile past the join. Names none of the game's classes, so it can be tested alone.
 */
final class Taps {

    static final int GOING = 0, DONE = 1, STUCK = 2;
    private static final float TAP = 0.6f;         // metres per tap
    private static final int PRESS = 12, REST = 12, HALT = 72;   // longest, in ticks (24 a second)

    private boolean active, press, halting;
    private int ticks, idleTaps;
    private float tapX, tapY, joinX, joinY, dir;

    boolean active() { return active; }

    /** what autorun should be now (and was set to last) */
    boolean press() { return press; }

    void start(float x, float y, float dir, float join) {
        active = true;
        halting = true;
        press = false;
        ticks = 0;
        idleTaps = 0;
        tapX = x; tapY = y;
        this.dir = dir;
        joinAt(x, y, dir, join);
    }

    void stop() { active = false; press = false; }

    private void joinAt(float x, float y, float dir, float join) {
        joinX = x + (float) Math.sin(Math.toRadians(dir)) * join;
        joinY = y - (float) Math.cos(Math.toRadians(dir)) * join;
    }

    /** once a tick: where you are, metres moved since the last tick, your direction, and the join ahead (NaN = none) */
    int tick(float x, float y, float speed, float nowDir, float join) {
        ticks++;
        if (!Float.isNaN(join)) { joinAt(x, y, nowDir, join); dir = nowDir; }
        else if (Math.hypot(x - joinX, y - joinY) >= 4.0 || Math.abs(Autorun.diff(nowDir, dir)) > 60f) return finish(DONE);
        if (halting) {
            if ((ticks > 2 && speed < 0.01f) || ticks > HALT) { halting = false; down(x, y); }
            return GOING;
        }
        if (press) {
            double moved = Math.hypot(x - tapX, y - tapY);
            if (moved >= TAP || ticks >= PRESS) {
                idleTaps = moved < 0.05 ? idleTaps + 1 : 0;
                if (idleTaps >= 8) return finish(STUCK);
                press = false;
                ticks = 0;
            }
        } else if ((ticks > 2 && speed < 0.01f) || ticks >= REST) down(x, y);
        return GOING;
    }

    private void down(float x, float y) { press = true; ticks = 0; tapX = x; tapY = y; }

    private int finish(int how) { stop(); return how; }
}
