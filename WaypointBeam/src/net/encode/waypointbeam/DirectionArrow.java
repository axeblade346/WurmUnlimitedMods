/*
 * Waypoint Beam - a client mod for Wurm Unlimited.
 *
 * Original mod maker: Meredit (Locath on Discord), who plays Delulu on Sklotopolis Infinity 6.
 * Meredit wrote the original Waypoint Beam 1.0 (the waypoint console command and the beam on a tile).
 * Version 2.0 to 2.3 changes by Axeblade (axeblade346 on the Sklotopolis forums): the options window,
 * the Altar of Three / Bone Altar / custom colour beams, the direction arrow, navigation and saved places.
 */
package net.encode.waypointbeam;

import com.wurmonline.client.game.NearTerrainDataBuffer;
import com.wurmonline.client.game.World;
import com.wurmonline.client.renderer.Matrix;
import com.wurmonline.client.renderer.ModelRenderMode;
import com.wurmonline.client.renderer.backend.Queue;
import com.wurmonline.client.renderer.backend.RenderState;
import com.wurmonline.client.renderer.model.ModelResourceLoader;
import com.wurmonline.client.renderer.model.ModelResourceWrapper;
import com.wurmonline.client.renderer.model.collada.importer.TriangleMesh;

/**
 * The game's highway construction arrow (model.road.link.arrow, shown when planting catseyes and
 * waystones). Green: floats beside you for a few seconds, pointing at a new waypoint. Red (the same
 * arrow with the red catseye glow texture, see Waypoints.redArrowUrl): lies on the ground along
 * the navigation route. Drawn from the game's effect pass with the game's public model drawing.
 */
final class DirectionArrow {

    static final String RED_ARROW = "model.waypointbeam.arrow.red";
    static volatile float routeHeight = 0.5f;   // the red arrows' height above the ground in metres (a player is about 1.8 m)
    private static ModelResourceWrapper green, red;
    private static final Matrix matrix = new Matrix();

    private final World world;
    private final float targetX, targetY;
    private final long until;
    private final float scale;

    DirectionArrow(World world, float targetX, float targetY, float seconds, float scale) {
        this.world = world;
        this.targetX = targetX;
        this.targetY = targetY;
        this.until = System.currentTimeMillis() + (long) (seconds * 1000f);
        this.scale = scale;
        if (green == null) green = ModelResourceLoader.getModel("model.road.link.arrow");
    }

    boolean expired() { return System.currentTimeMillis() > until; }

    void render(Queue queue) {
        if (green == null || !green.isLoaded()) return;
        float px = world.getPlayerPosX(), py = world.getPlayerPosY(), ph = world.getPlayerPosH();
        float dx = targetX - px, dy = targetY - py;
        if (dx * dx + dy * dy < 1f) return;   // standing on it
        // the model points north (-y) at yaw 0, like the game's link arrows
        float yaw = (float) Math.atan2(-dx, -dy);
        float bob = (float) Math.sin(System.currentTimeMillis() / 300.0) * 0.08f;
        draw(queue, green, world, px, py, ph + 0.1f + bob, yaw, scale);
    }

    private static void draw(Queue queue, ModelResourceWrapper m, World world, float x, float y, float h, float yaw, float s) {
        matrix.fromTranslationRotationAndNonUniformScale(x - world.getRenderOriginX(), h, y - world.getRenderOriginY(), 0f, yaw, 0f, s, s, s);
        m.render(queue, matrix, null, null, null, null, RenderState.RENDERSTATE_DEFAULT, ModelRenderMode.RENDER_NORMAL, 0, 0f, TriangleMesh.LODLevel.NONE);
    }

    /**
     * red arrows on the ground along the route, from the tile nearest you on: one every `spacing` tiles,
     * for `ahead` tiles, each pointing along the route
     */
    static void renderRoute(Queue queue, World world, int[] rx, int[] ry, float[] floor, byte[] layer, int from, int ahead, int spacing, float scale) {
        if (red == null) red = ModelResourceLoader.getModel(RED_ARROW);
        ModelResourceWrapper m = red.isLoaded() ? red : null;
        if (m == null) {
            if (green == null) green = ModelResourceLoader.getModel("model.road.link.arrow");
            if (!green.isLoaded()) return;
            m = green;   // the red one is not there (yet): better green than nothing
        }
        NearTerrainDataBuffer buf = world.getNearTerrainBuffer();
        int end = Math.min(rx.length - 1, from + ahead);
        for (int i = from + 1; i < end; i += spacing) {
            int j = Math.min(rx.length - 1, i + 2);
            float cx = rx[i] * 4f + 2f, cy = ry[i] * 4f + 2f;
            float dx = (rx[j] - rx[i]) * 4f, dy = (ry[j] - ry[i]) * 4f;
            if (dx == 0 && dy == 0) continue;
            if (layer != null && layer[i] == 1 && world.getPlayerLayer() >= 0) continue;   // a highway tunnel below you: shown when you are in it
            float yaw = (float) Math.atan2(-dx, -dy);
            // the arrow's model sits 0.35-0.82 in front of its origin and 0.26 above it: centre it on the tile, on the ground
            float len = (float) Math.hypot(dx, dy);
            float back = 0.58f * scale;
            float ox = cx - dx / len * back, oy = cy - dy / len * back;
            float gh = floor != null && !Float.isNaN(floor[i]) ? floor[i] : buf == null ? world.getPlayerPosH() : (buf.getHeight(rx[i], ry[i]) + buf.getHeight(rx[i] + 1, ry[i])
                    + buf.getHeight(rx[i], ry[i] + 1) + buf.getHeight(rx[i] + 1, ry[i] + 1)) / 4f;
            if (world.getPlayerLayer() >= 0) gh = Math.max(gh, 0f);   // over water: on the water, not on the sea bed
            draw(queue, m, world, ox, oy, gh - 0.26f * scale + routeHeight, yaw, scale);
        }
    }
}
