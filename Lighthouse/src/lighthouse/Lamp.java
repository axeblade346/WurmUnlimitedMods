/*
 * Lighthouse - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package lighthouse;

/** One lighthouse : where its light is, in metres, and its colour. No game classes here. */
final class Lamp {
    final String server;
    final long id;
    final float x, y, h;
    final int layer;
    final float r, g, b;
    /** true = the game shows the lamp now, false = remembered */
    final boolean live;

    Lamp(String server, long id, float x, float y, float h, int layer, float r, float g, float b, boolean live) {
        this.server = server;
        this.id = id;
        this.x = x;
        this.y = y;
        this.h = h;
        this.layer = layer;
        this.r = r;
        this.g = g;
        this.b = b;
        this.live = live;
    }

    Lamp remembered() {
        return live ? new Lamp(server, id, x, y, h, layer, r, g, b, false) : this;
    }

    /** The way the beam points now, in radians. It follows the PC's clock, so players see nearly the same turn. */
    static double angle(long id, long millis, float turnSeconds) {
        double period = turnSeconds * 1000.0;
        double start = ((id * 2654435761L >>> 8) & 0xFFFF) / 65536.0;     // lamps side by side do not turn in step
        double turn = (millis % period) / period + start;
        return (turn - Math.floor(turn)) * 2 * Math.PI;
    }

    double distanceTo(float px, float py) {
        return Math.hypot(x - px, y - py);
    }

    boolean sameAs(Lamp o) {
        return o != null && Math.abs(x - o.x) < 0.1f && Math.abs(y - o.y) < 0.1f && Math.abs(h - o.h) < 0.3f
                && Math.abs(r - o.r) < 0.08f && Math.abs(g - o.g) < 0.08f && Math.abs(b - o.b) < 0.08f;
    }

    String line() {
        return server + "\t" + id + "\t" + x + "\t" + y + "\t" + h + "\t" + r + "\t" + g + "\t" + b;
    }

    static Lamp parse(String line) {
        String[] p = line.split("\t");
        if (line.startsWith("#") || p.length != 8) return null;
        try {
            float[] f = new float[6];
            for (int i = 0; i < 6; i++) {
                f[i] = Float.parseFloat(p[i + 2]);
                if (Float.isNaN(f[i]) || Float.isInfinite(f[i])) return null;
            }
            return new Lamp(p[0], Long.parseLong(p[1]), f[0], f[1], f[2], 0, f[3], f[4], f[5], false);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
