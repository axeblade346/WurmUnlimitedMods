/*
 * Waypoint Beam - a client mod for Wurm Unlimited.
 *
 * Original mod maker: Meredit (Locath on Discord), who plays Delulu on Sklotopolis Infinity 6.
 * Meredit wrote the original Waypoint Beam 1.0 (the waypoint console command and the beam on a tile).
 * Version 2.0 to 2.4 changes by Axeblade (axeblade346 on the Sklotopolis forums): the options window,
 * the Altar of Three / Bone Altar / custom colour beams, the direction arrow, navigation and saved places.
 */
package net.encode.waypointbeam;

import com.wurmonline.client.game.World;
import com.wurmonline.client.renderer.cell.CreatureCellRenderable;

import java.lang.reflect.Field;
import java.util.Locale;

/**
 * How you are travelling, as the game knows it: the server tells the client how deep and how shallow the
 * vehicle or mount you steer may go (PlayerObj.maxDepth / maxHeight, the ground's height in metres).
 * A boat needs the ground below a height under the water (-0.5 m for small boats, -2 m for the larger ones),
 * a cart or horse the ground above one (-0.7 m), a crocodile has neither limit.
 */
final class Travel {

    static final int LAND = 0, BOAT = 1, BOTH = 2;
    static final String[] KEYS = {"auto", "land", "boat", "crocodile"};

    final int kind;
    final float maxGround;   // a boat: the ground must be at or below this (metres, below 0)
    final String name;       // what you are on, or ""

    Travel(int kind, float maxGround, String name) { this.kind = kind; this.maxGround = maxGround; this.name = name; }

    private static Field depthField, heightField;
    private static boolean noFields;

    boolean same(Travel o) { return o != null && o.kind == kind && o.maxGround == maxGround; }

    String text() {
        switch (kind) {
            case BOAT: return "by boat" + (name.isEmpty() ? "" : " (" + name + ")") + ", water at least " + Waypoints.number(-maxGround) + " m deep";
            case BOTH: return "over land and water" + (name.isEmpty() ? "" : " (" + name + ")");
            default: return "over land";
        }
    }

    /** setting: auto, land, boat or crocodile */
    static Travel now(World world, String setting) {
        String model = "", name = "";
        boolean steering = false;
        float depth = -2500f, height = 2500f;
        try {
            CreatureCellRenderable c = world.getPlayer().getCarrierCreature();
            if (c != null) {
                name = String.valueOf(c.getHoverName());
                model = String.valueOf(c.getModelName());
                steering = world.getPlayer().isCarrierController();
                if (steering && !noFields) {
                    if (heightField == null) {
                        Class<?> k = com.wurmonline.client.game.PlayerObj.class;
                        depthField = k.getDeclaredField("maxDepth");
                        depthField.setAccessible(true);
                        Field h = k.getDeclaredField("maxHeight");
                        h.setAccessible(true);
                        heightField = h;
                    }
                    depth = depthField.getFloat(world.getPlayer());
                    height = heightField.getFloat(world.getPlayer());
                }
            }
        } catch (NoSuchFieldException | IllegalAccessException e) {
            noFields = true;   // the model's name still says what it is
        } catch (RuntimeException ignored) {
            // getting on or off
        }
        return of(setting, model, name, steering && !noFields, depth, height);
    }

    static Travel of(String setting, String model, String name, boolean steering, float depth, float height) {
        String m = (model == null ? "" : model).toLowerCase(Locale.ROOT);
        boolean boatModel = m.contains("structure.boat") || m.contains("structure.small.boat");
        boolean croc = m.contains("crocodile");
        boolean boatLimit = steering && height < 0f;
        // a passenger is not told the limits: small boats float in half a metre, the larger ones need two
        float need = boatLimit ? height : boatModel && m.contains("small.boat") ? -0.5f : -2f;
        String on = boatLimit || boatModel || croc ? name : "";
        switch (setting) {
            case "land": return new Travel(LAND, 0f, "");
            case "boat": return new Travel(BOAT, need, on);
            case "crocodile": return new Travel(BOTH, 0f, on);
            default:
                if (boatLimit || (boatModel && !steering)) return new Travel(BOAT, need, on);
                if (croc && (!steering || depth < -2000f)) return new Travel(BOTH, 0f, on);
                return new Travel(LAND, 0f, "");
        }
    }
}
