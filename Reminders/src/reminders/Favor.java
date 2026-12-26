package reminders;

/** Favor reached the player's level : told once, and again only after favor has been spent. No game classes here. */
final class Favor {

    private static final float NEAR = 0.01f, SPENT = 0.5f;

    private boolean waiting = true;     // true = the next time the level is reached it is told
    private float peak;
    private long told;

    /** level : "full", a number, or a percentage of the most you can have. -1 when it is none of these. */
    static float target(String level, float most) {
        level = level.trim();
        if (level.equalsIgnoreCase("full")) return most;
        try {
            boolean part = level.endsWith("%");
            float f = Float.parseFloat(part ? level.substring(0, level.length() - 1).trim() : level);
            if (!(f > 0 && f <= 100)) return -1;
            // a level above what the character can hold would never be reached
            return part ? most * f / 100 : Math.min(f, most);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    boolean due(float favor, float most, String level, long now, long repeat) {
        float target = target(level, most);
        if (most <= 0 || target <= 0 || Float.isNaN(favor)) return false;
        boolean reached = favor >= target - NEAR;
        if (!waiting) {
            peak = Math.max(peak, favor);
            // more faith raises the most you can have : without the check on spending that would tell it again
            if (!reached && favor <= peak - SPENT) waiting = true;
        }
        if (!reached || !waiting && (repeat == 0 || now - told < repeat)) return false;
        waiting = false;
        peak = favor;
        told = now;
        return true;
    }
}
