package animalcolour;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Animal Colour - settings, colours, names and the trait number.
 * Everything that has to come out the same on every player's client (suggested name and colour from a creature id,
 * reading a colour and trait number from a name) is worked out here, from the id or the name only.
 */
public final class AC {
    private AC() { }

    static final File MODS = new File(new File(System.getProperty("user.dir", ".")).getAbsoluteFile(), "mods");
    static final File DIR = new File(MODS, "animalcolour");
    static final File LOG = new File(DIR, "animalcolour.log");
    public static final File PROPS = new File(MODS, "animalcolour.properties");

    // ---------------------------------------------------------------- settings (animalcolour.properties and the options window)
    public static volatile boolean enabled = true;          // tint at all
    public static volatile boolean nameColours = true;      // colour from a HEX_Colour in the animal's name
    public static volatile boolean idColours = true;        // animals without one: a colour worked out from the creature id
    public static volatile boolean sections = true;         // leave saddles, bridles, bags, barding, shoes ... untinted
    public static volatile String[] skipMeshes = {"saddle", "bridle", "bag", "xmas", "barding", "horseshoe", "lava", "helmet"};
    public static volatile String[] secondMeshes = {"club"};
    public static volatile String secondColour = "auto";    // auto (opposite colour), none (untinted) or a colour
    public static volatile boolean keepConditionColours = true;   // raging and other conditions keep their own tint
    public static volatile boolean traitsOnHover = true;
    public static volatile boolean testMode = false;
    public static volatile float[] testColour = {1f, 0f, 1f};
    public static volatile String[] skipModels = {"humanoid.human", "gmdark"};
    public static volatile String unicornBarding = "off";    // preview on unicorns: off, cloth, leather, chain
    public static volatile boolean unicornModel = true;     // load the unicorn model that has barding parts (needs a restart)
    public static volatile int examineWaitMs = 2500;

    public static void configure(Properties p) {
        enabled = bool(p, "enabled", enabled);
        nameColours = bool(p, "nameColours", nameColours);
        idColours = bool(p, "idColours", idColours);
        sections = bool(p, "sections", sections);
        skipMeshes = list(p, "skipMeshes", skipMeshes);
        secondMeshes = list(p, "secondMeshes", secondMeshes);
        secondColour = p.getProperty("secondColour", secondColour).trim();
        keepConditionColours = bool(p, "keepConditionColours", keepConditionColours);
        traitsOnHover = bool(p, "traitsOnHover", traitsOnHover);
        testMode = bool(p, "testMode", testMode);
        float[] t = parseColour(p.getProperty("testColour", ""));
        if (t != null) testColour = t;
        skipModels = list(p, "skipModels", skipModels);
        unicornBarding = p.getProperty("unicornBarding", unicornBarding).trim().toLowerCase(Locale.ROOT);
        unicornModel = bool(p, "unicornModel", unicornModel);
        try { examineWaitMs = Integer.parseInt(p.getProperty("examineWaitMs", "" + examineWaitMs).trim()); } catch (NumberFormatException e) { /* keep */ }
        log("settings : enabled " + enabled + ", nameColours " + nameColours + ", idColours " + idColours + ", sections " + sections
                + ", testMode " + testMode + ", unicornBarding " + unicornBarding + ", unicornModel " + unicornModel);
    }

    /** one setting from the options window (same names as in the .properties file) */
    public static void setting(String key, String v) {
        Properties p = new Properties();
        p.setProperty(key, v);
        configure(p);
        Tint.refreshAll();
    }

    private static boolean bool(Properties p, String k, boolean d) {
        String v = p.getProperty(k);
        return v == null ? d : Boolean.parseBoolean(v.trim());
    }

    private static String[] list(Properties p, String k, String[] d) {
        String v = p.getProperty(k);
        if (v == null) return d;
        v = v.trim();
        if (v.isEmpty() || v.equalsIgnoreCase("none")) return new String[0];
        String[] s = v.split("\\s*,\\s*");
        for (int i = 0; i < s.length; i++) s[i] = s[i].toLowerCase(Locale.ROOT);
        return s;
    }

    public static String join(String[] s) {
        if (s.length == 0) return "none";
        StringBuilder b = new StringBuilder();
        for (String x : s) { if (b.length() > 0) b.append(','); b.append(x); }
        return b.toString();
    }

    // ---------------------------------------------------------------- colours
    /** #HEX_Colour, HEX_Colour or R,G,B (0-255); null if not understood */
    public static float[] parseColour(String s) {
        if (s == null) return null;
        s = s.trim();
        if (s.startsWith("#")) s = s.substring(1);
        try {
            if (s.matches("[0-9A-Fa-f]{6}")) {
                int v = Integer.parseInt(s, 16);
                return new float[]{(v >> 16 & 255) / 255f, (v >> 8 & 255) / 255f, (v & 255) / 255f};
            }
            String[] p = s.split("\\s*,\\s*");
            if (p.length == 3) {
                float[] c = new float[3];
                for (int i = 0; i < 3; i++) {
                    int n = Integer.parseInt(p[i].trim());
                    if (n < 0 || n > 255) return null;
                    c[i] = n / 255f;
                }
                return c;
            }
        } catch (NumberFormatException e) { return null; }
        return null;
    }

    public static String hex(float[] c) {
        return String.format(Locale.ROOT, "%02X%02X%02X", Math.round(c[0] * 255), Math.round(c[1] * 255), Math.round(c[2] * 255));
    }

    /** a well mixed 64 bit number from the creature id (SplitMix64), the same on every client */
    static long mix(long z) {
        z += 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /** a bright colour from the creature id: any hue, fairly strong, light enough to show on a texture */
    public static float[] idColour(long id) {
        long h = mix(id);
        float hue = (h & 0xFFFF) / 65536f;
        float sat = 0.55f + ((h >>> 16) & 0xFF) / 255f * 0.35f;
        float val = 0.85f + ((h >>> 24) & 0xFF) / 255f * 0.15f;
        return hsv(hue, sat, val);
    }

    static float[] hsv(float h, float s, float v) {
        int rgb = java.awt.Color.HSBtoRGB(h, s, v);
        return new float[]{(rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f};
    }

    /** the opposite hue, same strength (for a troll's club) */
    static float[] opposite(float[] c) {
        float[] hsb = java.awt.Color.RGBtoHSB(Math.round(c[0] * 255), Math.round(c[1] * 255), Math.round(c[2] * 255), null);
        return hsv((hsb[0] + 0.5f) % 1f, Math.max(0.4f, hsb[1]), Math.max(0.6f, hsb[2]));
    }

    // ---------------------------------------------------------------- names
    /** a short name from the creature id, the same on every client (letters only, 3-8 long) */
    public static String idName(long id) {
        return NAMES[(int) Long.remainderUnsigned(mix(id ^ 0x5DEECE66DL), NAMES.length)];
    }

    private static final String[] NAMES = {
            "Ash", "Amber", "Apollo", "Aster", "Aurora", "Bailey", "Basil", "Bella", "Biscuit", "Blaze", "Blossom", "Bonnie",
            "Bramble", "Breeze", "Brook", "Buttons", "Cadence", "Cameo", "Cedar", "Cinder", "Clover", "Comet", "Copper",
            "Cricket", "Daisy", "Dancer", "Dash", "Dawn", "Delta", "Dusty", "Echo", "Ember", "Fable", "Fern", "Finch",
            "Flicker", "Flint", "Fudge", "Gale", "Ginger", "Goldie", "Grace", "Hazel", "Heather", "Holly", "Honey",
            "Indigo", "Iris", "Ivy", "Jasper", "Jewel", "Juniper", "Kestrel", "Kiwi", "Lark", "Laurel", "Lily", "Lotus",
            "Lucky", "Luna", "Maple", "Marble", "Meadow", "Merry", "Micheal", "Midnight", "Mint", "Misty", "Mocha",
            "Moss", "Nova", "Nutmeg", "Oak", "Olive", "Onyx", "Opal", "Orion", "Pebble", "Pepper", "Pip", "Pixie",
            "Poppy", "Quill", "Rain", "Raven", "Reed", "Ripple", "River", "Robin", "Rosie", "Rowan", "Ruby", "Rusty",
            "Saffron", "Sage", "Scout", "Shadow", "Silver", "Sky", "Smoky", "Sorrel", "Sparky", "Spirit", "Storm",
            "Sugar", "Sunny", "Tansy", "Thistle", "Thunder", "Toffee", "Topaz", "Willow", "Wren", "Zephyr"};

    // ---------------------------------------------------------------- the name on the server
    /** the server keeps at most this many characters of an animal's name */
    public static final int MAX_PET_NAME = 19;

    private static final Pattern QUOTED = Pattern.compile("['\"]([^'\"]*)['\"]\\s*(\\([^)]*\\))?\\s*$");
    private static final Pattern TAGGED = Pattern.compile("^(.*?)\\s*\\b([0-9A-F]{6})(?:\\s+(\\d{1,8}))?\\s*$");

    /** the animal's own name (between the quotes at the end), or null */
    public static String petName(String fullName) {
        if (fullName == null) return null;
        Matcher m = QUOTED.matcher(fullName);
        return m.find() ? m.group(1).trim() : null;
    }

    /** what a pet name holds: [0] the name part, [1] HEX_Colour or null, [2] trait number or null */
    public static String[] parsePet(String pet) {
        if (pet == null) return null;
        Matcher m = TAGGED.matcher(pet.trim());
        if (!m.matches()) return new String[]{pet.trim(), null, null};
        String hex = m.group(2), num = m.group(3);
        // a word that only looks like a colour (FACADE ...) counts only with a trait number or a digit in it
        if (num == null && !hex.matches(".*[0-9].*")) return new String[]{pet.trim(), null, null};
        return new String[]{m.group(1).trim(), hex, num};
    }

    /** the pet name the mod gives an animal: Name HEX_Colour traitNumber, shortened to fit */
    public static String buildPet(String name, String hex, long traits) {
        String tail = " " + hex + " " + traits;
        String n = name == null ? "" : name.replaceAll("[^A-Za-z0-9'\\- .,+/!()]", "").trim();
        int room = MAX_PET_NAME - tail.length();
        if (n.length() > room) n = n.substring(0, Math.max(0, room)).trim();
        return (n + tail).trim();
    }

    // ---------------------------------------------------------------- traits
    /**
     * The trait number: one bit per trait the examine text shows. Order chosen so common traits make small numbers:
     * bit 0 bred in captivity, bits 1-15 the server's traits 0-14, then 19, 20, 21, 22, 27, 28, 29.
     */
    static final int[] SERVER_TRAIT = {63, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 19, 20, 21, 22, 27, 28, 29};
    static final String[] TRAIT_TEXT = {
            "It has been bred in captivity.", "It will fight fiercely.", "It has fleeter movement than normal.",
            "It is a tough bugger.", "It has a strong body.", "It has lightning movement.", "It can carry more than average.",
            "It has very strong leg muscles.", "It has keen senses.", "It has malformed hindlegs.",
            "The legs are of different length.", "It seems overly aggressive.", "It looks very unmotivated.",
            "It is unusually strong willed.", "It has some illness.", "It looks constantly hungry.",
            "It looks feeble and unhealthy.", "It looks unusually strong and healthy.", "It has a certain spark in its eyes.",
            "It has been corrupted.", "It bears the mark of the rift.", "It bears the mark of a traitor.", "It has a mark of Valrei."};
    static final String[] TRAIT_SHORT = {
            "Bred in captivity", "Fights fiercely", "Fleeter movement", "Tough bugger", "Strong body", "Lightning movement",
            "Carries more than average", "Very strong leg muscles", "Keen senses", "Malformed hindlegs",
            "Legs of different length", "Overly aggressive", "Very unmotivated", "Unusually strong willed", "Some illness",
            "Constantly hungry", "Feeble and unhealthy", "Unusually strong and healthy", "Spark in its eyes", "Corrupted",
            "Mark of the rift", "Mark of a traitor", "Mark of Valrei"};
    /** -1 bad, 0 neither, 1 good */
    static final int[] TRAIT_KIND = {0, 1, 1, 1, 1, 1, 1, 1, 1, -1, -1, -1, -1, -1, -1, -1, -1, 1, 1, 0, 0, 0, 0};

    /** the trait bits found in one line of examine text (0 if none) */
    public static long traitBits(String line) {
        long b = 0;
        if (line == null) return 0;
        for (int i = 0; i < TRAIT_TEXT.length; i++) if (line.contains(TRAIT_TEXT[i])) b |= 1L << i;
        return b;
    }

    public static boolean isTraitLine(String line) {
        if (line == null || line.isEmpty()) return false;
        String rest = line;
        for (String t : TRAIT_TEXT) rest = rest.replace(t, "");
        return traitBits(line) != 0 && rest.trim().isEmpty();
    }

    // ---------------------------------------------------------------- log
    static synchronized void log(String s) {
        try {
            DIR.mkdirs();
            try (PrintWriter w = new PrintWriter(new OutputStreamWriter(new FileOutputStream(LOG, true), StandardCharsets.UTF_8))) {
                w.println(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()) + " " + s);
            }
        } catch (Exception e) { /* nothing to do */ }
    }
}
