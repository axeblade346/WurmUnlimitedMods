package skloplantersmod;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Builds the Sklo Planters models on the player's own PC, from the game's own files.
 *
 * The mod ships no models and no textures. At game start this class reads the player's packs/graphics.jar
 * (the Wurm Unlimited graphics every player already has), takes the pot and soil of the game's basil planter
 * and the game's own model of each plant (woad, mushrooms, berry bushes ...), puts them together as
 * planters.txt says, and writes the result to mods/skloplantersmod/cache/SkloPlantersBuilt.jar.
 * That jar is then added as a pack. It is only rebuilt when graphics.jar, the recipes or the mod version change.
 *
 * The .wom reading and writing follows the layout in womlib.py (the user's WOM-Converter).
 */
public final class PlanterBuilder {
    static final Logger LOG = SkloPlantersMod.LOG;
    static final float[][] UPRIGHT = {{1, 0, 0}, {0, 0, -1}, {0, 1, 0}}; // the -Z end of a lying model points up
    static final float[][] UPRIGHT_X = {{0, 1, 0}, {-1, 0, 0}, {0, 0, 1}}; // the -X end points up (flat picture cards like the sage sprig)

    // ------------------------------------------------------------------ WOM model
    static final class Mat {
        String texture, name;
        int enabled;
        float[][] props = new float[4][]; // emissive 4, shininess 1, specular 4, transparency 4 (null = not set)
    }

    static final class Mesh {
        String name;
        int tangents, binormals, colors;
        float[] pos, nrm, uv; // 3, 3, 2 per vertex
        int[] idx;
        List<Mat> mats = new ArrayList<>();
        int count() { return pos.length / 3; }
    }

    static final int[] PROP_SIZE = {4, 1, 4, 4};

    static List<Mesh> readWom(byte[] data) {
        ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        List<Mesh> meshes = new ArrayList<>();
        int n = b.getInt();
        for (int m = 0; m < n; m++) {
            Mesh x = new Mesh();
            x.tangents = b.get() & 0xff; x.binormals = b.get() & 0xff; x.colors = b.get() & 0xff;
            x.name = str(b);
            int nv = b.getInt();
            x.pos = new float[nv * 3]; x.nrm = new float[nv * 3]; x.uv = new float[nv * 2];
            for (int v = 0; v < nv; v++) {
                for (int k = 0; k < 3; k++) x.pos[v * 3 + k] = b.getFloat();
                for (int k = 0; k < 3; k++) x.nrm[v * 3 + k] = b.getFloat();
                for (int k = 0; k < 2; k++) x.uv[v * 2 + k] = b.getFloat();
                int skip = (x.colors != 0 ? 3 : 0) + (x.tangents != 0 ? 3 : 0) + (x.binormals != 0 ? 3 : 0);
                b.position(b.position() + 4 * skip);
            }
            int ni = b.getInt();
            x.idx = new int[ni];
            for (int i = 0; i < ni; i++) x.idx[i] = b.getShort() & 0xffff;
            int nm = b.getInt();
            for (int i = 0; i < nm; i++) {
                Mat mat = new Mat();
                mat.texture = str(b); mat.name = str(b); mat.enabled = b.get() & 0xff;
                for (int p = 0; p < 4; p++) {
                    if (b.get() != 0) {
                        mat.props[p] = new float[PROP_SIZE[p]];
                        for (int k = 0; k < PROP_SIZE[p]; k++) mat.props[p][k] = b.getFloat();
                    }
                }
                x.mats.add(mat);
            }
            meshes.add(x);
        }
        // joints and skinning are not needed: the planter pot and the plant models have none
        return meshes;
    }

    static String str(ByteBuffer b) {
        int n = b.getInt();
        byte[] s = new byte[n];
        b.get(s);
        return new String(s, StandardCharsets.UTF_8);
    }

    static byte[] writeWom(List<Mesh> meshes) {
        int size = 8;
        for (Mesh m : meshes) size += 64 + m.name.length() * 4 + m.count() * 32 + m.idx.length * 2 + m.mats.size() * 256 + 1;
        ByteBuffer b = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(meshes.size());
        for (Mesh m : meshes) {
            if (m.count() > 65535) throw new IllegalStateException("mesh " + m.name + " has more than 65535 vertices");
            b.put((byte) 0).put((byte) 0).put((byte) 0); // no tangents, binormals or colours
            putStr(b, m.name);
            b.putInt(m.count());
            for (int v = 0; v < m.count(); v++) {
                for (int k = 0; k < 3; k++) b.putFloat(m.pos[v * 3 + k]);
                for (int k = 0; k < 3; k++) b.putFloat(m.nrm[v * 3 + k]);
                for (int k = 0; k < 2; k++) b.putFloat(m.uv[v * 2 + k]);
            }
            b.putInt(m.idx.length);
            for (int i : m.idx) b.putShort((short) i);
            b.putInt(m.mats.size());
            for (Mat mat : m.mats) {
                putStr(b, mat.texture); putStr(b, mat.name); b.put((byte) mat.enabled);
                for (int p = 0; p < 4; p++) {
                    if (mat.props[p] == null) { b.put((byte) 0); continue; }
                    b.put((byte) 1);
                    for (float f : mat.props[p]) b.putFloat(f);
                }
            }
        }
        b.putInt(0); // joints
        for (int i = 0; i < meshes.size(); i++) b.put((byte) 0); // no skinning
        byte[] out = new byte[b.position()];
        System.arraycopy(b.array(), 0, out, 0, out.length);
        return out;
    }

    static void putStr(ByteBuffer b, String s) {
        byte[] e = s.getBytes(StandardCharsets.UTF_8);
        b.putInt(e.length).put(e);
    }

    // ------------------------------------------------------------------ recipes
    static final class Recipe {
        String file, key, source, meshes;
        String upright; boolean keepY;
        float sink;
        List<float[]> copies = new ArrayList<>();
    }

    static String potPath;
    static float soilY;
    static final List<Recipe> RECIPES = new ArrayList<>();
    static final Map<String, String> ALIASES = new LinkedHashMap<>();

    static void parseRecipes(String text) throws IOException {
        RECIPES.clear(); ALIASES.clear(); potPath = null;
        BufferedReader r = new BufferedReader(new StringReader(text));
        for (String line; (line = r.readLine()) != null; ) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] f = line.split("\\|");
            if (f[0].equals("pot")) { soilY = Float.parseFloat(f[1]); potPath = f[2]; continue; }
            if (f[0].equals("alias")) { ALIASES.put(f[1], f[2]); continue; }
            Recipe c = new Recipe();
            c.file = f[0]; c.key = f[1]; c.source = f[2]; c.meshes = f[3];
            c.upright = f[4]; c.keepY = f[5].equals("1"); c.sink = Float.parseFloat(f[6]);
            for (String cp : f[7].split(";")) {
                String[] v = cp.split(",");
                c.copies.add(new float[]{Float.parseFloat(v[0]), Float.parseFloat(v[1]), Float.parseFloat(v[2]), Float.parseFloat(v[3])});
            }
            RECIPES.add(c);
        }
        if (potPath == null) throw new IOException("planters.txt has no pot line");
    }

    // ------------------------------------------------------------------ assembly
    /** the pot and soil of the basil planter: triangles whose texture U is below 0.255 (no herb cards) */
    static Mesh potOnly(Mesh src) {
        Map<Integer, Integer> remap = new HashMap<>();
        List<Integer> tri = new ArrayList<>();
        for (int t = 0; t + 2 < src.idx.length; t += 3) {
            float u = Math.max(src.uv[src.idx[t] * 2], Math.max(src.uv[src.idx[t + 1] * 2], src.uv[src.idx[t + 2] * 2]));
            if (u >= 0.255f) continue;
            for (int k = 0; k < 3; k++) {
                int v = src.idx[t + k];
                Integer nv = remap.get(v);
                if (nv == null) { nv = remap.size(); remap.put(v, nv); }
                tri.add(nv);
            }
        }
        Mesh m = new Mesh();
        m.name = "planterPotMesh";
        m.pos = new float[remap.size() * 3]; m.nrm = new float[remap.size() * 3]; m.uv = new float[remap.size() * 2];
        for (Map.Entry<Integer, Integer> e : remap.entrySet()) {
            System.arraycopy(src.pos, e.getKey() * 3, m.pos, e.getValue() * 3, 3);
            System.arraycopy(src.nrm, e.getKey() * 3, m.nrm, e.getValue() * 3, 3);
            System.arraycopy(src.uv, e.getKey() * 2, m.uv, e.getValue() * 2, 2);
        }
        m.idx = new int[tri.size()];
        for (int i = 0; i < m.idx.length; i++) m.idx[i] = tri.get(i);
        m.mats.add(src.mats.get(0));
        return m;
    }

    static float[] mul(float[][] r, float x, float y, float z) {
        return new float[]{r[0][0] * x + r[0][1] * y + r[0][2] * z, r[1][0] * x + r[1][1] * y + r[1][2] * z, r[2][0] * x + r[2][1] * y + r[2][2] * z};
    }

    static float[][] rotY(float deg) {
        double a = Math.toRadians(deg);
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        return new float[][]{{c, 0, s}, {0, 1, 0}, {-s, 0, c}};
    }

    /** the planter: pot + the plant's meshes, each copied, scaled, turned and set in the soil */
    static List<Mesh> assemble(Mesh pot, List<Mesh> src, Recipe c) {
        List<Mesh> parts = new ArrayList<>();
        if (c.meshes.equals("all")) parts.addAll(src);
        else for (String i : c.meshes.split(",")) parts.add(src.get(Integer.parseInt(i.trim())));
        float[][] up = c.upright.equals("-x") ? UPRIGHT_X : c.upright.equals("1") ? UPRIGHT : new float[][]{{1, 0, 0}, {0, 1, 0}, {0, 0, 1}};
        float low = 0f;
        if (!c.keepY) {
            low = Float.MAX_VALUE;
            for (Mesh p : parts) for (int v = 0; v < p.count(); v++)
                low = Math.min(low, mul(up, p.pos[v * 3], p.pos[v * 3 + 1], p.pos[v * 3 + 2])[1]);
        }
        List<Mesh> out = new ArrayList<>();
        out.add(pot);
        for (Mesh p : parts) {
            int nv = p.count(), nc = c.copies.size();
            Mesh m = new Mesh();
            m.name = p.name;
            m.pos = new float[nv * nc * 3]; m.nrm = new float[nv * nc * 3]; m.uv = new float[nv * nc * 2];
            m.idx = new int[p.idx.length * nc];
            for (int k = 0; k < nc; k++) {
                float[] cp = c.copies.get(k);
                float[][] r = rotY(cp[1]);
                for (int v = 0; v < nv; v++) {
                    float[] q = mul(up, p.pos[v * 3], p.pos[v * 3 + 1], p.pos[v * 3 + 2]);
                    q = mul(r, q[0] * cp[0], (q[1] - low) * cp[0], q[2] * cp[0]);
                    int o = (k * nv + v) * 3;
                    m.pos[o] = q[0] + cp[2]; m.pos[o + 1] = q[1] + soilY - c.sink; m.pos[o + 2] = q[2] + cp[3];
                    float[] n = mul(up, p.nrm[v * 3], p.nrm[v * 3 + 1], p.nrm[v * 3 + 2]);
                    n = mul(r, n[0], n[1], n[2]);
                    System.arraycopy(n, 0, m.nrm, o, 3);
                    System.arraycopy(p.uv, v * 2, m.uv, (k * nv + v) * 2, 2);
                }
                for (int i = 0; i < p.idx.length; i++) m.idx[k * p.idx.length + i] = p.idx[i] + k * nv;
            }
            m.mats.addAll(p.mats);
            out.add(m);
        }
        return out;
    }

    // ------------------------------------------------------------------ cache jar
    /** graphics.jar entries by lower-case name, so a different letter case still finds them */
    static Map<String, JarEntry> index(JarFile jf) {
        Map<String, JarEntry> m = new HashMap<>();
        for (Enumeration<JarEntry> e = jf.entries(); e.hasMoreElements(); ) {
            JarEntry je = e.nextElement();
            if (!je.isDirectory()) m.put(je.getName().toLowerCase(), je);
        }
        return m;
    }

    static byte[] read(JarFile jf, Map<String, JarEntry> idx, String path) throws IOException {
        JarEntry e = idx.get(path.toLowerCase());
        if (e == null) throw new IOException(path + " is not in " + jf.getName());
        try (InputStream in = jf.getInputStream(e)) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] buf = new byte[65536];
            for (int n; (n = in.read(buf)) > 0; ) o.write(buf, 0, n);
            return o.toByteArray();
        }
    }

    static String dir(String path) {
        int s = path.lastIndexOf('/');
        return s < 0 ? "" : path.substring(0, s + 1);
    }

    static String stamp(File graphics, String recipes, String version) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-1");
        md.update((graphics.getCanonicalPath() + "|" + graphics.length() + "|" + graphics.lastModified() + "|" + version + "|").getBytes(StandardCharsets.UTF_8));
        md.update(recipes.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte x : md.digest()) sb.append(String.format("%02x", x));
        return sb.toString();
    }

    /** the stamp stored in an existing cache jar, or null */
    static String cachedStamp(File cache) {
        if (!cache.isFile()) return null;
        try (JarFile jf = new JarFile(cache)) {
            JarEntry e = jf.getJarEntry("built-from.txt");
            if (e == null) return null;
            try (BufferedReader r = new BufferedReader(new InputStreamReader(jf.getInputStream(e), StandardCharsets.UTF_8))) {
                for (String line; (line = r.readLine()) != null; ) if (line.startsWith("stamp=")) return line.substring(6).trim();
            }
        } catch (IOException e) {
            return null;
        }
        return null;
    }

    /**
     * Returns the cache jar with the built planters, building it first if needed; null if it could not be built.
     */
    public static File build(File graphics, File cache, String recipes, String version) {
        try {
            if (!graphics.isFile()) {
                LOG.warning("[SkloPlantersMod] " + graphics.getPath() + " not found: the planter models can't be built");
                return null;
            }
            String st = stamp(graphics, recipes, version);
            if (st.equals(cachedStamp(cache))) {
                LOG.info("[SkloPlantersMod] planter models already built (" + cache.getPath() + ")");
                return cache;
            }
            parseRecipes(recipes);
            long t0 = System.currentTimeMillis();
            File tmp = new File(cache.getPath() + ".tmp");
            if (cache.getParentFile() != null) cache.getParentFile().mkdirs();
            int built = 0;
            List<String> skipped = new ArrayList<>();
            StringBuilder mappings = new StringBuilder();
            mappings.append("# Sklo Planters ").append(version).append(": built on this PC from the game's own models in ")
                    .append(graphics.getName()).append(". Made again by the mod when the game files change; safe to delete.\n\n");
            try (JarFile jf = new JarFile(graphics); JarOutputStream out = new JarOutputStream(new FileOutputStream(tmp))) {
                Map<String, JarEntry> idx = index(jf);
                Mesh pot = potOnly(readWom(read(jf, idx, potPath)).get(0));
                Set<String> textures = new LinkedHashSet<>();
                Map<String, String> texSource = new HashMap<>();
                addTexture(textures, texSource, dir(potPath), pot.mats);
                Map<String, String> fileOf = new HashMap<>();
                for (Recipe c : RECIPES) {
                    try {
                        List<Mesh> model = assemble(pot, readWom(read(jf, idx, c.source)), c);
                        for (int i = 1; i < model.size(); i++) addTexture(textures, texSource, dir(c.source), model.get(i).mats);
                        put(out, "models/" + c.file + "Planter.wom", writeWom(model));
                        mappings.append(String.format("model.planter.%-16s = models/%sPlanter.wom%n", c.key, c.file));
                        fileOf.put(c.file, c.key);
                        built++;
                    } catch (Exception e) {
                        skipped.add(c.key);
                        LOG.log(Level.WARNING, "[SkloPlantersMod] could not build the " + c.key + " planter from " + c.source, e);
                    }
                }
                for (Map.Entry<String, String> a : ALIASES.entrySet())
                    if (fileOf.containsKey(a.getValue()))
                        mappings.append(String.format("model.planter.%-16s = models/%sPlanter.wom%n", a.getKey(), a.getValue()));
                for (String tex : textures) {
                    try {
                        put(out, "models/" + tex, read(jf, idx, texSource.get(tex)));
                    } catch (IOException e) {
                        LOG.warning("[SkloPlantersMod] texture " + texSource.get(tex) + " not found in " + graphics.getName());
                    }
                }
                put(out, "mappings.txt", mappings.toString().getBytes(StandardCharsets.UTF_8));
                put(out, "built-from.txt", ("graphics=" + graphics.getPath() + "\nsize=" + graphics.length() + "\nversion=" + version
                        + "\nstamp=" + st + "\n").getBytes(StandardCharsets.UTF_8));
            }
            if (built == 0) {
                tmp.delete();
                LOG.warning("[SkloPlantersMod] no planter model could be built");
                return null;
            }
            if (cache.exists() && !cache.delete()) {
                LOG.warning("[SkloPlantersMod] could not replace " + cache.getPath() + "; using the new models from " + tmp.getPath());
                return tmp;
            }
            if (!tmp.renameTo(cache)) return tmp;
            LOG.info("[SkloPlantersMod] built " + built + " planter models from " + graphics.getName() + " in "
                    + (System.currentTimeMillis() - t0) + " ms" + (skipped.isEmpty() ? "" : "; not built: " + skipped));
            return cache;
        } catch (Throwable t) {
            LOG.log(Level.WARNING, "[SkloPlantersMod] could not build the planter models", t);
            return null;
        }
    }

    static void addTexture(Set<String> textures, Map<String, String> texSource, String dir, List<Mat> mats) {
        for (Mat m : mats) {
            String name = m.texture;
            int s = name.lastIndexOf('/');
            if (s >= 0) { name = name.substring(s + 1); }
            String src = m.texture.startsWith("/") ? m.texture.substring(1) : dir + m.texture;
            m.texture = name;
            if (textures.add(name)) texSource.put(name, src);
        }
    }

    static void put(JarOutputStream out, String name, byte[] data) throws IOException {
        out.putNextEntry(new JarEntry(name));
        out.write(data);
        out.closeEntry();
    }

    private PlanterBuilder() { }
}
