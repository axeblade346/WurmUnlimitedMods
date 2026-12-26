/*
 * Lighthouse - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package lighthouse;

import com.wurmonline.client.renderer.Color;
import com.wurmonline.client.renderer.light.LightSource;
import org.lwjgl.util.vector.Vector4f;

/**
 * One of the game's own round lights. Either the soft glow : it goes round the lamp with the beam, and stays in the middle
 * when there are more beams. Or the light of a beam on the ground, for lighthouses that got no spotlight.
 */
final class Glow implements LightSource {
    volatile Lamp lamp;
    volatile float brightness, reach;
    volatile boolean alive = true;
    /** height of the light on the ground, looked up now and then */
    volatile float ground;
    /** the beam this light belongs to, or -1 for the soft glow */
    final int beam;
    /** metres from the lamp, for the light of a beam */
    final float out;
    private final Color colour = new Color(1f, 1f, 1f, 1f);
    private final Vector4f position = new Vector4f(0f, 0f, 0f, 1f);

    Glow(Lamp lamp, int beam, float out) {
        this.lamp = lamp;
        this.beam = beam;
        this.out = out;
        this.ground = lamp.h;
    }

    @Override
    public Color getLightColor(float part) {
        Lamp l = lamp;
        float s = brightness * l.pulse(System.currentTimeMillis());
        return colour.set(l.r * s, l.g * s, l.b * s, 1f);
    }

    @Override
    public Vector4f getLightPosition(float part) {
        place(lamp, System.currentTimeMillis(), position);
        return position;
    }

    void place(Lamp l, long now, Vector4f to) {
        int beams = l.beams();
        double a = Lamp.angle(l.id, now, Config.turnSeconds) + Math.max(0, beam) * 2 * Math.PI / beams;
        float d = beam >= 0 ? out : beams == 1 ? Config.glowDistance : 0;
        to.x = l.x + (float) Math.cos(a) * d;
        to.y = l.y + (float) Math.sin(a) * d;
        to.z = beam >= 0 ? ground : l.h;
    }

    @Override
    public float getLightSize(float part) {
        return 25f;
    }

    /** the game makes the reach (this + 128) x 0.1 metres */
    @Override
    public int getLightModifier(float part) {
        return Math.round(reach * 10f) - 128;
    }

    @Override
    public boolean gameTick() {
        return alive;
    }

    @Override
    public int getLayer() {
        return lamp.layer;
    }

    @Override
    public boolean isAlive() {
        return alive;
    }
}
