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
    /** 1 to 8, or 0 when the name has no number */
    final int beams;
    final boolean pulse;
    /** the lamp's name, or "" when an older version remembered it */
    final String name;
    /** height of the ground the lamp stands on, in metres, or NaN when an older version remembered it */
    final float foot;
    /** true = it was off when last seen between 20:00 and 4:00, so it gets no beam until it is seen lit again */
    final boolean out;
    /** true = it was lit when last seen between 8:00 and 16:00. Only kept and shown in the list for now. */
    final boolean litByDay;
    /** true = the game shows the lamp now, false = remembered */
    final boolean live;

    Lamp(String server, long id, float x, float y, float h, int layer, float r, float g, float b, int beams, boolean pulse, boolean live) {
        this(server, id, x, y, h, layer, r, g, b, beams, pulse, live, "", Float.NaN);
    }

    Lamp(String server, long id, float x, float y, float h, int layer, float r, float g, float b, int beams, boolean pulse, boolean live,
         String name, float foot) {
        this(server, id, x, y, h, layer, r, g, b, beams, pulse, live, name, foot, false, false);
    }

    private Lamp(String server, long id, float x, float y, float h, int layer, float r, float g, float b, int beams, boolean pulse,
                 boolean live, String name, float foot, boolean out, boolean litByDay) {
        this.server = server;
        this.id = id;
        this.x = x;
        this.y = y;
        this.h = h;
        this.layer = layer;
        this.r = r;
        this.g = g;
        this.b = b;
        this.beams = beams;
        this.pulse = pulse;
        this.live = live;
        this.name = name;
        this.foot = foot;
        this.out = out;
        this.litByDay = litByDay;
    }

    Lamp remembered() {
        return live ? new Lamp(server, id, x, y, h, layer, r, g, b, beams, pulse, false, name, foot, out, litByDay) : this;
    }

    /**
     * What is remembered of a lamp the game shows now. Most lamps are lit by the server from 17:00 to 5:00, so being off
     * only says something between 20:00 and 4:00. A lamp that is off has no light to take the colour and the height from :
     * those stay as they were when it was last seen lit.
     */
    Lamp seen(Lamp old, boolean lit, int hour) {
        boolean dark = hour >= 20 || hour < 4, day = hour >= 8 && hour < 16;
        boolean o = !lit && (dark || old != null && old.out);
        boolean d = day ? lit : old != null && old.litByDay;
        Lamp from = !lit && old != null && Math.abs(x - old.x) < 0.5f && Math.abs(y - old.y) < 0.5f ? old : this;
        return new Lamp(server, id, x, y, from.h, layer, from.r, from.g, from.b, beams, pulse, live, name, foot, o, d);
    }

    /** The way the beam points now, in radians. It follows the PC's clock, so players see nearly the same turn. */
    static double angle(long id, long millis, float turnSeconds) {
        double period = turnSeconds * 1000.0;
        double start = ((id * 2654435761L >>> 8) & 0xFFFF) / 65536.0;     // lamps side by side do not turn in step
        double turn = (millis % period) / period + start;
        return (turn - Math.floor(turn)) * 2 * Math.PI;
    }

    int beams() {
        return beams == 0 ? Config.beams : beams;
    }

    /** The brightness of a pulsing lighthouse, from 0 (off) to 1 (full) and slowly back. Always 1 for others. */
    float pulse(long millis) {
        if (!pulse) return 1;
        double period = Config.pulseSeconds * 1000.0;
        return (float) (0.5 + 0.5 * Math.cos(millis % period / period * 2 * Math.PI));
    }

    double distanceTo(float px, float py) {
        return Math.hypot(x - px, y - py);
    }

    boolean sameAs(Lamp o) {
        return o != null && out == o.out && litByDay == o.litByDay && name.equals(o.name) && Float.isNaN(foot) == Float.isNaN(o.foot) && beams == o.beams && pulse == o.pulse && Math.abs(x - o.x) < 0.1f && Math.abs(y - o.y) < 0.1f && Math.abs(h - o.h) < 0.3f
                && Math.abs(r - o.r) < 0.08f && Math.abs(g - o.g) < 0.08f && Math.abs(b - o.b) < 0.08f;
    }

    String title() {
        return !name.isEmpty() ? name : "Lighthouse" + (beams == 0 ? "" : " " + beams) + (pulse ? " Pulse" : "");
    }

    /** the tile and the height as /gps shows them : height above water, in dirt */
    String place() {
        return "X " + tile(x) + ", Y " + tile(y) + ", Z " + (Float.isNaN(foot) ? "about " + Math.round((h - 2) * 10) : "" + Math.round(foot * 10));
    }

    String mapLink(String map) {
        return map + "#" + tile(x) + "_" + tile(y);
    }

    private static int tile(float metres) {
        return (int) Math.floor(metres / 4);
    }

    String line() {
        return server + "\t" + id + "\t" + x + "\t" + y + "\t" + h + "\t" + r + "\t" + g + "\t" + b + "\t" + beams + "\t" + (pulse ? 1 : 0)
                + "\t" + (Float.isNaN(foot) ? "" : foot) + "\t" + (out ? "off" : "") + (litByDay ? "day" : "") + "\t" + name;
    }

    static Lamp parse(String line) {
        String[] p = line.split("\t", -1);
        if (line.startsWith("#") || p.length != 8 && p.length != 10 && p.length != 13) return null;
        try {
            float[] f = new float[6];
            for (int i = 0; i < 6; i++) {
                f[i] = Float.parseFloat(p[i + 2]);
                if (Float.isNaN(f[i]) || Float.isInfinite(f[i])) return null;
            }
            // versions before 1.1.0 did not keep the beams and the pulse
            int beams = p.length < 10 ? 0 : Math.max(0, Math.min(Name.MOST_BEAMS, Integer.parseInt(p[8])));
            float foot = p.length < 13 || p[10].isEmpty() ? Float.NaN : Float.parseFloat(p[10]);
            if (Float.isInfinite(foot)) foot = Float.NaN;
            return new Lamp(p[0], Long.parseLong(p[1]), f[0], f[1], f[2], 0, f[3], f[4], f[5], beams, p.length >= 10 && p[9].equals("1"), false,
                    p.length < 13 ? "" : p[12], foot, p.length == 13 && p[11].contains("off"), p.length == 13 && p[11].contains("day"));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
