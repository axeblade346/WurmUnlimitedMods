/*
 * Lighthouse - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package lighthouse;

import java.util.Properties;

/**
 * The settings window's rows. Made from ModSettings/specs/Lighthouse.spec : change it there, not here.
 * kind | key | name | the mod's own value | (lowest | highest, or the choices) | hover text | (what may be typed)
 */
public final class LighthouseSettingsRows {
    private LighthouseSettingsRows() { }

    public static final String[] LINES = {
            "#Lighthouses",
            "bool|enabled|Mod on|true|Turn the whole mod on or off",
            "need|names|Lamp names start with|Lighthouse|A lit streetlamp whose name starts with one of these is a lighthouse. Separate with commas",
            "num|turnSeconds|Full turn (seconds)|12|2|600|Seconds for one full turn",
            "int|beams|Beams from one lamp|1|1|2|The number of beams, unless the lamp's own name says something else",
            "num|pulseSeconds|Pulse (seconds)|6|1|120|One pulse of a lighthouse with Pulse in its name : full, slowly to off, and back to full",
            "colour|colour|Colour, or lamp|lamp|The colour of the light. lamp = the colour of the lamp's own light, so dyed lamps work|lamp",
            "num|daytime|By day (0 to 1)|0.15|0|1|How strong everything is in full daylight. 0 = off by day, 1 = the same as at night",
            "num|raiseLight|Raise the light (metres)|0|-5|50|Raises (or lowers) the light",
            "#Seen from far away",
            "bool|rememberLighthouses|Remember lighthouses|true|Keep showing lighthouses you have passed from farther away than the server sends lamps, for use at sea",
            "num|rememberedDistance|Shown up to (tiles)|1000|50|2000|How far away a remembered lighthouse still shows",
            "||",
            "#Turning beam in the air",
            "bool|beam|Beam|true|The turning beam you see in the air",
            "num|beamLength|Length (metres)|150|10|1000|The length of the beam",
            "num|beamWidth|Width (metres)|20|1|60|The width of the beam at its far end",
            "num|beamBrightness|Brightness|0.6|0|2|How strong the beam is",
            "bool|flash|Flash|true|The flash you see when the beam turns past you",
            "num|flashBrightness|Flash brightness|1|0|3|How strong the flash is",
            "#Soft glow round the lamp",
            "bool|glow|Glow|true|The soft glow that goes round the lamp with the beam",
            "num|glowReach|Reach (metres)|9|2|30|How far the glow reaches",
            "num|glowDistance|From the lamp (metres)|5|0|30|The distance of the glow from the lamp",
            "num|glowBrightness|Brightness|0.5|0|3|How strong the glow is",
            "#Spotlight on the ground (needs SkloGraphics)",
            "bool|spotlight|Spotlight|true|Sweeps over the ground and walls. Without SkloGraphics 1.1 or newer the glow gets larger instead",
            "num|spotlightBrightness|Brightness|1|0|3|How strong the spotlight is",
            "int|spotlightMost|At most, at once|3|1|6|How many lighthouses near you have one at the same time"
    };

    /** the file was changed : use it now */
    public static void apply(Properties p) {
        Config.load(p); Lamps.lookNow();
    }
}
