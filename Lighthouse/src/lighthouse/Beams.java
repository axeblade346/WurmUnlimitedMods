/*
 * Lighthouse - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package lighthouse;

import com.wurmonline.client.game.World;
import com.wurmonline.client.renderer.Material;
import com.wurmonline.client.renderer.MaterialInstance;
import com.wurmonline.client.renderer.WorldRender;
import com.wurmonline.client.renderer.backend.Primitive;
import com.wurmonline.client.renderer.backend.Queue;
import com.wurmonline.client.renderer.backend.RenderState;
import com.wurmonline.client.renderer.backend.VertexBuffer;
import com.wurmonline.client.resources.textures.BuiltinTexture;
import com.wurmonline.client.util.GLHelper;

import java.nio.FloatBuffer;
import java.util.logging.Level;

/** Draws the beams and flashes, with the game's other effects. */
public final class Beams {
    private static final int CORNERS = Lamps.MOST_BEAMS * Shape.BEAM_CORNERS + Lamps.MOST * Shape.FLASH_CORNERS;
    /** a new picture never writes over the corners of one that is still being drawn */
    private static final VertexBuffer[] buffers = new VertexBuffer[4];
    private static int next;
    private static MaterialInstance material;
    private static boolean failed;

    private Beams() {
    }

    public static synchronized void render(Queue queue, World world) {
        Lamp[] lamps = Lamps.shown;
        if (failed || lamps.length == 0 || queue == null || !Config.enabled || !(Config.beam || Config.flash)) return;
        try {
            draw(queue, world, lamps);
        } catch (Throwable t) {
            failed = true;
            LighthouseMod.logger.log(Level.WARNING, "The beams are off until the next start", t);
        }
    }

    private static void draw(Queue queue, World world, Lamp[] lamps) {
        if (buffers[next] == null) {
            if (material == null && GLHelper.useDeferredShading()) material = Material.load("material.simple").instance();
            buffers[next] = VertexBuffer.create(VertexBuffer.Usage.EFFECT, CORNERS, true, false, false, true, false, 0, 0, true, false);
        }
        VertexBuffer vbo = buffers[next];
        next = (next + 1) % buffers.length;
        float ox = world.getRenderOriginX(), oy = world.getRenderOriginY();
        WorldRender camera = world.getWorldRenderer();
        float ex = camera.getCameraX() - ox, eh = camera.getCameraY(), ey = camera.getCameraZ() - oy;
        long now = System.currentTimeMillis();
        int corners = 0, drawn = 0;
        FloatBuffer out = vbo.lock();
        try {
            out.clear();
            for (Lamp l : lamps) {
                float strength = Lamps.strength(l) * l.pulse(now);
                int beams = l.beams();
                if ((drawn += beams) > Lamps.MOST_BEAMS) break;            // nearest first
                if (strength <= 0.003f) continue;
                float x = l.x - ox, y = l.y - oy;
                double angle = Lamp.angle(l.id, now, Config.turnSeconds);
                float facing = 0;
                float vx = ex - x, vh = eh - l.h, vy = ey - y;
                float dist = (float) Math.sqrt(vx * vx + vh * vh + vy * vy);
                for (int i = 0; i < beams; i++) {
                    double a = angle + i * 2 * Math.PI / beams;
                    float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
                    // straight above or below the lamp the beam never points at you
                    if (dist > 0.1f) facing = Math.max(facing, Shape.facing((dx * vx + dy * vy) / dist));
                    if (!Config.beam) continue;
                    float s = Config.beamBrightness * strength * Shape.share(beams);
                    float length = l.layer < 0 ? Math.min(40, Config.beamLength) : Config.beamLength;
                    Shape.beam(out, x, l.h, y, dx, dy, length, Config.beamWidth * length / Config.beamLength,
                            l.r * s, l.g * s, l.b * s, ex, eh, ey);
                    corners += Shape.BEAM_CORNERS;
                }
                if (Config.flash) {
                    float s = Config.flashBrightness * strength * (0.22f + 0.78f * facing);
                    Shape.flash(out, x, l.h, y, Shape.flashRadius(dist, facing), l.r * s, l.g * s, l.b * s, ex, eh, ey);
                    corners += Shape.FLASH_CORNERS;
                }
            }
        } finally {
            vbo.unlock();
        }
        if (corners == 0) return;
        Primitive p = queue.reservePrimitive();
        p.copyStateFrom(RenderState.RENDERSTATE_ALPHABLEND);
        p.blendmode = Primitive.BlendMode.ADD;
        p.type = Primitive.Type.TRIANGLES;
        p.twosided = true;
        p.nolight = true;
        p.nofog = true;
        p.vertex = vbo;
        p.index = null;
        p.num = corners / 3;
        p.texture[0] = null;
        if (material != null) {
            p.texture[0] = BuiltinTexture.getWhite();
            p.materialInstance = material;
            p.program = material.getProgram();
            p.bindings = material.getProgramBindings();
        }
        queue.queue(p, null);
    }
}
