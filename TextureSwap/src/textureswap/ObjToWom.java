package textureswap;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns a Wavefront .obj (with its .mtl) into a static .wom model in memory, the same way the WOM-Converter's
 * obj2wom does for a new model: one mesh per object and material, texture = the file name of map_Kd,
 * UV v flipped (1 - v), coordinates kept as they are. No skeleton: animated creatures need the WOM-Converter.
 */
final class ObjToWom {
    private ObjToWom() {}

    static final class Mat {
        String texture = "";
        float shininess = 2f;
        float[] specular = {0f, 0f, 0f, 1f};
        float[] emissive = {0f, 0f, 0f, 1f};
    }

    static final class Part {
        final String name, material;
        final List<int[]> tris = new ArrayList<>(); // per corner: v, vt, vn (-1 = none), 3 corners per triangle
        Part(String name, String material) { this.name = name; this.material = material; }
    }

    static byte[] convert(File obj) throws IOException {
        List<float[]> V = new ArrayList<>(), VT = new ArrayList<>(), VN = new ArrayList<>();
        List<Part> parts = new ArrayList<>();
        Map<String, Mat> mats = new HashMap<>();
        String object = "mesh", material = null;
        Part cur = null;
        File dir = obj.getAbsoluteFile().getParentFile();

        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(obj), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                String t = line.trim();
                if (t.isEmpty() || t.startsWith("#")) continue;
                String[] p = t.split("\\s+");
                switch (p[0]) {
                    case "v": V.add(new float[]{f(p, 1), f(p, 2), f(p, 3)}); break;
                    case "vt": VT.add(new float[]{f(p, 1), p.length > 2 ? f(p, 2) : 0f}); break;
                    case "vn": VN.add(new float[]{f(p, 1), f(p, 2), f(p, 3)}); break;
                    case "o":
                    case "g": {
                        String nm = t.substring(1).trim();
                        if (nm.isEmpty()) nm = "mesh";
                        if (p[0].equals("g") && cur != null && !cur.tris.isEmpty() && cur.name.equals(object)) break; // group inside an object
                        object = nm;
                        cur = null;
                        break;
                    }
                    case "mtllib":
                        readMtl(new File(dir, t.substring("mtllib".length()).trim()), mats);
                        break;
                    case "usemtl":
                        material = t.substring("usemtl".length()).trim();
                        cur = null;
                        break;
                    case "f": {
                        if (cur == null) { cur = new Part(object, material); parts.add(cur); }
                        int n = p.length - 1;
                        int[][] poly = new int[n][];
                        for (int i = 0; i < n; i++) poly[i] = corner(p[i + 1], V.size(), VT.size(), VN.size());
                        for (int i = 1; i < n - 1; i++) {
                            cur.tris.add(poly[0]); cur.tris.add(poly[i]); cur.tris.add(poly[i + 1]);
                        }
                        break;
                    }
                    default: break;
                }
            }
        }

        // one WOM mesh per object + material; names made unique
        List<byte[]> meshes = new ArrayList<>();
        Map<String, Integer> used = new HashMap<>();
        for (Part part : parts) {
            if (part.tris.isEmpty()) continue;
            int start = 0;
            while (start < part.tris.size()) {
                // at most 65535 vertices per mesh: split big ones
                Map<String, Integer> remap = new LinkedHashMap<>();
                List<int[]> keys = new ArrayList<>();
                List<Integer> idx = new ArrayList<>();
                int i = start;
                for (; i < part.tris.size(); i += 3) {
                    int fresh = 0;
                    for (int k = 0; k < 3; k++) if (!remap.containsKey(key(part.tris.get(i + k)))) fresh++;
                    if (keys.size() + fresh > 65535) break;
                    for (int k = 0; k < 3; k++) {
                        int[] c = part.tris.get(i + k);
                        String ky = key(c);
                        Integer at = remap.get(ky);
                        if (at == null) { at = keys.size(); remap.put(ky, at); keys.add(c); }
                        idx.add(at);
                    }
                }
                if (i == start) break; // cannot happen with triangles, but never loop forever
                String base = part.name + (part.material != null && parts.size() > 1 && sameNameOtherMaterial(parts, part) ? "#" + part.material : "");
                int n = used.merge(base, 1, Integer::sum);
                String name = n == 1 ? base : base + "#" + n;
                meshes.add(mesh(name, part.material, mats.get(part.material), keys, idx, V, VT, VN));
                start = i;
            }
        }
        if (meshes.isEmpty()) throw new IOException(obj.getName() + " has no faces");

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeInt(out, meshes.size());
        for (byte[] m : meshes) out.write(m);
        writeInt(out, 0);                                   // no joints
        for (int i = 0; i < meshes.size(); i++) out.write(0); // no skinning
        return out.toByteArray();
    }

    private static boolean sameNameOtherMaterial(List<Part> parts, Part p) {
        for (Part o : parts) if (o != p && o.name.equals(p.name) && !eq(o.material, p.material)) return true;
        return false;
    }

    private static boolean eq(String a, String b) { return a == null ? b == null : a.equals(b); }

    private static String key(int[] c) { return c[0] + "/" + c[1] + "/" + c[2]; }

    private static byte[] mesh(String name, String matName, Mat mat, List<int[]> keys, List<Integer> idx,
                               List<float[]> V, List<float[]> VT, List<float[]> VN) throws IOException {
        int nv = keys.size();
        float[][] pos = new float[nv][], nrm = new float[nv][], uv = new float[nv][];
        boolean allNormals = true;
        for (int i = 0; i < nv; i++) {
            int[] c = keys.get(i);
            pos[i] = V.get(c[0]);
            uv[i] = c[1] >= 0 ? new float[]{VT.get(c[1])[0], 1f - VT.get(c[1])[1]} : new float[]{0f, 0f};
            if (c[2] >= 0) nrm[i] = VN.get(c[2]); else allNormals = false;
        }
        if (!allNormals) nrm = smoothNormals(pos, idx);

        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.write(0); b.write(0); b.write(0);                  // no tangents, binormals or vertex colours (like the game's own models)
        writeStr(b, name);
        writeInt(b, nv);
        for (int i = 0; i < nv; i++) {
            writeFloats(b, pos[i]); writeFloats(b, nrm[i]); writeFloats(b, uv[i]);
        }
        writeInt(b, idx.size());
        ByteBuffer bb = ByteBuffer.allocate(idx.size() * 2).order(ByteOrder.LITTLE_ENDIAN);
        for (int i : idx) bb.putShort((short) i);
        b.write(bb.array());
        writeInt(b, 1);                                      // one material
        Mat m = mat != null ? mat : new Mat();
        writeStr(b, m.texture);
        writeStr(b, matName != null ? matName : "material");
        b.write(1);                                          // enabled
        b.write(1); writeFloats(b, m.emissive);
        b.write(1); writeFloats(b, new float[]{m.shininess});
        b.write(1); writeFloats(b, m.specular);
        b.write(1); writeFloats(b, new float[]{0f, 0f, 0f, 1f}); // transparency
        return b.toByteArray();
    }

    /** normals from the faces, smoothed over vertices at the same place (for .obj files without vn lines) */
    private static float[][] smoothNormals(float[][] pos, List<Integer> idx) {
        Map<String, float[]> acc = new HashMap<>();
        String[] at = new String[pos.length];
        for (int i = 0; i < pos.length; i++) {
            at[i] = Math.round(pos[i][0] * 1e5) + "," + Math.round(pos[i][1] * 1e5) + "," + Math.round(pos[i][2] * 1e5);
            acc.putIfAbsent(at[i], new float[3]);
        }
        for (int t = 0; t + 2 < idx.size(); t += 3) {
            float[] a = pos[idx.get(t)], b = pos[idx.get(t + 1)], c = pos[idx.get(t + 2)];
            float ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2];
            float vx = c[0] - a[0], vy = c[1] - a[1], vz = c[2] - a[2];
            float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
            for (int k = 0; k < 3; k++) {
                float[] s = acc.get(at[idx.get(t + k)]);
                s[0] += nx; s[1] += ny; s[2] += nz;
            }
        }
        float[][] out = new float[pos.length][];
        for (int i = 0; i < pos.length; i++) {
            float[] s = acc.get(at[i]);
            float l = (float) Math.sqrt(s[0] * s[0] + s[1] * s[1] + s[2] * s[2]);
            out[i] = l > 0 ? new float[]{s[0] / l, s[1] / l, s[2] / l} : new float[]{0f, 1f, 0f};
        }
        return out;
    }

    private static void readMtl(File f, Map<String, Mat> mats) {
        if (!f.isFile()) return;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            String line;
            Mat cur = null;
            while ((line = r.readLine()) != null) {
                String t = line.trim();
                if (t.isEmpty() || t.startsWith("#")) continue;
                String[] p = t.split("\\s+");
                if (p[0].equals("newmtl")) { cur = new Mat(); mats.put(t.substring(6).trim(), cur); continue; }
                if (cur == null) continue;
                switch (p[0]) {
                    case "map_Kd": cur.texture = Swaps.bare(p[p.length - 1]); break;
                    case "Ns": cur.shininess = f(p, 1); break;
                    case "Ks": cur.specular = new float[]{f(p, 1), f(p, 2), f(p, 3), 1f}; break;
                    case "Ke": cur.emissive = new float[]{f(p, 1), f(p, 2), f(p, 3), 1f}; break;
                    default: break;
                }
            }
        } catch (Throwable e) {
            Swaps.log("reading " + f.getPath() + " FAILED : " + e);
        }
    }

    private static int[] corner(String tok, int nv, int nt, int nn) {
        String[] s = tok.split("/");
        int v = idx(s[0], nv);
        int t = s.length > 1 && !s[1].isEmpty() ? idx(s[1], nt) : -1;
        int n = s.length > 2 && !s[2].isEmpty() ? idx(s[2], nn) : -1;
        return new int[]{v, t, n};
    }

    private static int idx(String s, int count) {
        int i = Integer.parseInt(s);
        return i > 0 ? i - 1 : count + i;
    }

    private static float f(String[] p, int i) {
        return i < p.length ? Float.parseFloat(p[i]) : 0f;
    }

    private static void writeInt(ByteArrayOutputStream o, int v) {
        o.write(v & 0xff); o.write((v >>> 8) & 0xff); o.write((v >>> 16) & 0xff); o.write((v >>> 24) & 0xff);
    }

    private static void writeFloats(ByteArrayOutputStream o, float[] fs) {
        for (float x : fs) writeInt(o, Float.floatToIntBits(x));
    }

    private static void writeStr(ByteArrayOutputStream o, String s) throws IOException {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        writeInt(o, b.length);
        o.write(b);
    }
}
