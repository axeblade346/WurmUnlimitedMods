package reminders;

/** One "wait this long after you finished" reminder, in real clock time. No game classes here. */
final class Timer {

    /** the finish message and the server's own check are never exactly at the same moment */
    private static final long SLACK = 2000;

    /** the server ignores a prayer or meditation that comes sooner than this after the last one that counted */
    final long serverWait;
    long last;              // when the last one that counted was finished, 0 = never seen
    private long told;      // when the reminder was last shown for it, 0 = not yet

    Timer(long serverWait) {
        this.serverWait = serverWait;
    }

    void load(long time, long now) {
        last = Math.max(0, Math.min(time, now));    // a clock that was put back must not hold the reminder up for days
        told = 0;
    }

    /** True when it counted. One that is too soon does not restart the server's wait, so it does not restart ours. */
    boolean finished(long now, long wait) {
        if (last > now) last = 0;
        if (last != 0 && now - last < Math.min(serverWait, wait) - SLACK) return false;
        last = now;
        told = 0;
        return true;
    }

    long left(long now, long wait) {
        return Math.max(0, last + wait - now);
    }

    /** True when it has to be shown now. repeat 0 = once. */
    boolean due(long now, long wait, long repeat) {
        if (last == 0 || now - last < wait) return false;
        if (told != 0 && (repeat == 0 || now - told < repeat)) return false;
        told = now;
        return true;
    }
}
