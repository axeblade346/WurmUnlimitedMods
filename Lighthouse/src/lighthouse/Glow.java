/*
 * Lighthouse - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package lighthouse;

import com.wurmonline.client.renderer.Color;
import com.wurmonline.client.renderer.light.LightSource;
import org.lwjgl.util.vector.Vector4f;

/** The soft glow : one of the game's own round lights, going round the lamp with the beam. */
final class Glow implements LightSource {
    volatile Lamp lamp;
    volatile float brightness, reach;
    volatile boolean alive = true;
    private final Color colour = new Color(1f, 1f, 1f, 1f);
    private final Vector4f position = new Vector4f(0f, 0f, 0f, 1f);

    Glow(Lamp lamp) {
        this.lamp = lamp;
    }

    @Override
    public Color getLightColor(float part) {
        Lamp l = lamp;
        float s = brightness;
        return colour.set(l.r * s, l.g * s, l.b * s, 1f);
    }

    @Override
    public Vector4f getLightPosition(float part) {
        Lamp l = lamp;
        double a = Lamp.angle(l.id, System.currentTimeMillis(), Config.turnSeconds);
        position.x = l.x + (float) Math.cos(a) * Config.glowDistance;
        position.y = l.y + (float) Math.sin(a) * Config.glowDistance;
        position.z = l.h;
        return position;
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
