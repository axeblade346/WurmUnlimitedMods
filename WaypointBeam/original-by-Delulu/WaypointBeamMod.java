package net.encode.waypointbeam;

import com.wurmonline.client.game.World;
import org.gotti.wurmunlimited.modloader.interfaces.Configurable;
import org.gotti.wurmunlimited.modloader.interfaces.Initable;
import org.gotti.wurmunlimited.modloader.interfaces.WurmClientMod;
import org.gotti.wurmunlimited.modsupport.ModClient;
import org.gotti.wurmunlimited.modsupport.console.ModConsole;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Properties;

public class WaypointBeamMod implements WurmClientMod, Configurable, Initable {
    private static final float TILE_SIZE = 4.0f;

    private boolean enabled = true;
    private boolean showByDefault = true;
    private String beam = "light";
    private float tileX = 0.0f;
    private float tileY = 0.0f;
    private float height = -1000000.0f;

    private Object activeEffect;

    @Override
    public void configure(Properties properties) {
        enabled = Boolean.parseBoolean(properties.getProperty("enabled", "true"));
        showByDefault = Boolean.parseBoolean(properties.getProperty("showByDefault", "true"));
        beam = properties.getProperty("beam", "light").trim().toLowerCase();
        tileX = parseFloat(properties, "x", 0.0f);
        tileY = parseFloat(properties, "y", 0.0f);
        height = parseFloat(properties, "h", -1000000.0f);
    }

    private float parseFloat(Properties properties, String key, float defaultValue) {
        try {
            return Float.parseFloat(properties.getProperty(key, Float.toString(defaultValue)).trim());
        } catch (NumberFormatException ignored) {
            return defaultValue;
        }
    }

    @Override
    public void init() {
        ModConsole.addConsoleListener((input, publicCommand) -> handleConsoleInput(input));
        if (enabled && showByDefault) {
            ModClient.runTask(this::applyWaypoint);
        }
    }

    private boolean handleConsoleInput(String input) {
        if (input == null) {
            return false;
        }

        String[] parts = input.trim().split("\\s+");
        if (parts.length == 0
                || (!parts[0].equalsIgnoreCase("waypoint") && !parts[0].equalsIgnoreCase("wp"))) {
            return false;
        }

        if (parts.length == 1) {
            showStatus();
            return true;
        }

        String command = parts[1].toLowerCase();
        if (command.equals("clear") || command.equals("off")) {
            removeWaypoint();
            showStatus();
            return true;
        }
        if (command.equals("on") || command.equals("show")) {
            enabled = true;
            applyWaypoint();
            showStatus();
            return true;
        }
        if (command.equals("beam") && parts.length >= 3) {
            beam = parts[2].toLowerCase();
            applyWaypoint();
            showStatus();
            return true;
        }
        if ((command.equals("set") || command.equals("go"))
                && parts.length >= 4) {
            try {
                tileX = Float.parseFloat(parts[2]);
                tileY = Float.parseFloat(parts[3]);
                height = parts.length >= 5 ? Float.parseFloat(parts[4]) : -1000000.0f;
                enabled = true;
                applyWaypoint();
                showStatus();
            } catch (NumberFormatException ignored) {
                writeToConsole("Usage: waypoint set <tileX> <tileY> [height]");
            }
            return true;
        }
        if (command.equals("here")) {
            World world = ModClient.getWorld();
            if (world != null && world.getPlayer() != null) {
                tileX = world.getPlayerPosX() / TILE_SIZE;
                tileY = world.getPlayerPosY() / TILE_SIZE;
                height = world.getPlayerPosH();
                enabled = true;
                applyWaypoint();
                showStatus();
            }
            return true;
        }

        writeToConsole("Commands: waypoint set <x> <y> [h] | waypoint here | waypoint beam <light|altar|rift|xmas> | waypoint clear");
        return true;
    }

    private void applyWaypoint() {
        if (!enabled) {
            return;
        }

        World world = ModClient.getWorld();
        if (world == null || world.getWorldRenderer() == null) {
            ModClient.runTask(this::applyWaypoint);
            return;
        }

        removeWaypoint();

        float worldX = (tileX + 0.5f) * TILE_SIZE;
        float worldY = (tileY + 0.5f) * TILE_SIZE;
        float worldHeight = height;
        if (worldHeight < -999999.0f) {
            worldHeight = world.getNearTerrainBuffer().getHeight((int) tileX, (int) tileY);
        }

        try {
            if (beam.equals("rift")) {
                Class<?> effectClass = Class.forName(
                        "com.wurmonline.client.renderer.effects.RiftSpawnEffect",
                        true,
                        world.getClass().getClassLoader());
                Constructor<?> constructor = effectClass.getConstructor(
                        world.getClass(), float.class, float.class, float.class);
                activeEffect = constructor.newInstance(world, worldX, worldY, worldHeight);
            } else if (beam.equals("xmas")) {
                Class<?> effectClass = Class.forName(
                        "com.wurmonline.client.renderer.effects.XmasLightsEffect",
                        true,
                        world.getClass().getClassLoader());
                Constructor<?> constructor = effectClass.getConstructor(
                        world.getClass(), float.class, float.class, float.class, boolean.class);
                activeEffect = constructor.newInstance(world, worldX, worldY, worldHeight, true);
            } else {
                Class<?> effectClass = Class.forName(
                        "com.wurmonline.client.renderer.effects.LightBeamEffect",
                        true,
                        world.getClass().getClassLoader());
                Constructor<?> constructor = effectClass.getConstructor(
                        world.getClass(), float.class, float.class, float.class, boolean.class);
                activeEffect = constructor.newInstance(
                        world, worldX, worldY, worldHeight, beam.equals("altar"));
            }
            invokeEffectRenderer(world, "addEffect", activeEffect);
        } catch (ReflectiveOperationException e) {
            activeEffect = null;
            writeToConsole("Unable to create waypoint beam: " + e.getMessage());
        }
    }

    private void removeWaypoint() {
        World world = ModClient.getWorld();
        if (world != null && world.getWorldRenderer() != null && activeEffect != null) {
            try {
                invokeEffectRenderer(world, "removeEffect", activeEffect);
            } catch (ReflectiveOperationException e) {
                writeToConsole("Unable to remove waypoint beam: " + e.getMessage());
            }
            activeEffect = null;
        }
    }

    private void invokeEffectRenderer(World world, String methodName, Object effect)
            throws ReflectiveOperationException {
        Object effectRenderer = world.getWorldRenderer().getEffectRenderer();
        for (Method method : effectRenderer.getClass().getMethods()) {
            if (method.getName().equals(methodName)
                    && method.getParameterTypes().length == 1
                    && method.getParameterTypes()[0].isInstance(effect)) {
                method.invoke(effectRenderer, effect);
                return;
            }
        }
        throw new NoSuchMethodException(methodName);
    }

    private void showStatus() {
        if (activeEffect == null) {
            writeToConsole("Waypoint: off");
        } else {
            writeToConsole("Waypoint: " + beam + " beam at " + tileX + ", " + tileY
                    + ", " + (height < -999999.0f ? "surface" : height));
        }
    }

    private void writeToConsole(String message) {
        if (ModClient.getHeadsUpDisplay() != null) {
            ModClient.getHeadsUpDisplay().consoleOutput(message);
        } else {
            System.out.println("[WaypointBeam] " + message);
        }
    }

    @Override
    public String getVersion() {
        return "1.0";
    }
}
