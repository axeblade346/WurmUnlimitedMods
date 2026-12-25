/*
 * Waypoint Beam - a client mod for Wurm Unlimited.
 *
 * Original mod maker: Meredit (Locath on Discord), who plays Delulu on Sklotopolis Infinity 6.
 * Meredit wrote the original Waypoint Beam 1.0 (the waypoint console command and the beam on a tile).
 * Version 2.0 to 2.4 changes by Axeblade (axeblade346 on the Sklotopolis forums): the options window,
 * the Altar of Three / Bone Altar / custom colour beams, the direction arrow, navigation and saved places.
 */
package net.encode.waypointbeam;

import com.wurmonline.client.renderer.Frustum;
import com.wurmonline.client.renderer.backend.Queue;
import com.wurmonline.client.renderer.gui.text.TextFont;

/**
 * Names over the beams that are near you, drawn with the game's own fonts where it draws its pop-up messages:
 * the place's name in the beam's colour, and how far it is below it. A beam's foot (and a little above it)
 * is put through the camera's own matrices to find where it is on the screen.
 */
final class Labels {

    private Labels() { }

    /** screen x, y of a world point (metres; x east, y north-south, h up), or null when behind you or off screen */
    static float[] toScreen(float wx, float wy, float h, int width, int height) {
        float[] mv = Frustum.mainFrustum.modelviewMatrix, p = Frustum.mainFrustum.projectionMatrix;
        // this camera works in whole world positions; only what is drawn is moved to the render origin
        float x = wx, y = h, z = wy;
        // OpenGL matrices, column after column
        float ex = mv[0] * x + mv[4] * y + mv[8] * z + mv[12];
        float ey = mv[1] * x + mv[5] * y + mv[9] * z + mv[13];
        float ez = mv[2] * x + mv[6] * y + mv[10] * z + mv[14];
        float ew = mv[3] * x + mv[7] * y + mv[11] * z + mv[15];
        float cx = p[0] * ex + p[4] * ey + p[8] * ez + p[12] * ew;
        float cy = p[1] * ex + p[5] * ey + p[9] * ez + p[13] * ew;
        float cw = p[3] * ex + p[7] * ey + p[11] * ez + p[15] * ew;
        if (cw <= 0.01f) return null;
        float nx = cx / cw, ny = cy / cw;
        if (nx < -1.2f || nx > 1.2f || ny < -1.2f || ny > 1.2f) return null;
        return new float[]{(nx + 1f) / 2f * width, (1f - ny) / 2f * height};
    }

    static void draw(Queue queue, TextFont big, TextFont small, float sx, float sy, String name, String line2, float[] rgb) {
        int w = big.getWidth(name);
        big.moveTo((int) (sx - w / 2f) + 1, (int) sy + 1);
        big.paint(queue, name, 0f, 0f, 0f, 0.8f);                    // a shadow, so it reads on snow and sky
        big.moveTo((int) (sx - w / 2f), (int) sy);
        big.paint(queue, name, rgb[0], rgb[1], rgb[2], 1f);
        if (line2 != null && small != null) {
            int w2 = small.getWidth(line2);
            small.moveTo((int) (sx - w2 / 2f) + 1, (int) sy + big.getHeight() + 1);
            small.paint(queue, line2, 0f, 0f, 0f, 0.8f);
            small.moveTo((int) (sx - w2 / 2f), (int) sy + big.getHeight());
            small.paint(queue, line2, 1f, 1f, 1f, 0.9f);
        }
    }
}
