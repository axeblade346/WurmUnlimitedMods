package textureswap;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

import com.wurmonline.client.renderer.gui.HeadsUpDisplay;
import com.wurmonline.client.resources.FakeResourceUrl;
import com.wurmonline.client.resources.ResourceUrl;

/** The swap list and everything the hooks in TextureSwapMod call. */
public class Swaps {
    static final File MOD_DIR = new File("mods", "textureswap");
    static final File LIST = new File(MOD_DIR, "textureswap-mappings.txt");
    static final File FILES = new File(MOD_DIR, "files");
    static final File PROPS = new File("mods", "textureswap.properties");
    static final File LOG = new File(MOD_DIR, "textureswap.log");
    static final String[] FILE_ENDINGS = {".dds", ".png", ".jpg", ".jpeg", ".gif", ".tga", ".bmp", ".wom", ".dae", ".obj"};

    /** set by the hooks */
    public static volatile Object resources;
    public static volatile HeadsUpDisplay hud;

    static volatile boolean enabled = true;
    static volatile boolean logSwaps = true;

    /** resource name -> value */
    static volatile Map<String, String> names = Collections.emptyMap();
    /** file path in a pack, lower case, e.g. creatures/horse/hellhorse_mat.dds -> value */
    static volatile Map<String, String> paths = Collections.emptyMap();
    /** bare file name, lower case, e.g. hellhorse_mat.dds -> value */
    static volatile Map<String, String> bareNames = Collections.emptyMap();
    /** the lines as read, for "textureswap list" */
    static volatile List<String> lines = Collections.emptyList();

    private static final Object NONE = new Object();
    private static volatile int noneAtPacks = -1;
    /** value -> ResourceUrl (or NONE when it can't be found) */
    private static final Map<String, Object> resolved = new ConcurrentHashMap<>();
    /** ResourceUrl the game found -> the one that replaces it (or NONE) */
    private static final Map<ResourceUrl, Object> afterCache = new ConcurrentHashMap<>();
    /** url of a converted .obj (ends in .obj.wom) -> .wom bytes */
    private static final Map<String, byte[]> converted = new ConcurrentHashMap<>();
    private static final Map<String, Long> convertedStamp = new ConcurrentHashMap<>();
    /** url of a loose file -> the overrides written after its ? (horseMat.texture=...) */
    private static final Map<String, Map<String, String>> looseOverrides = new ConcurrentHashMap<>();
    private static final Set<String> logged = ConcurrentHashMap.newKeySet();

    // ------------------------------------------------------------------ settings and the list

    static void configure(Properties p) {
        enabled = !"false".equalsIgnoreCase(p.getProperty("enabled", "true").trim());
        logSwaps = !"false".equalsIgnoreCase(p.getProperty("log", "true").trim());
    }

    /** reads textureswap-mappings.txt; returns the number of swap lines */
    static synchronized int load() {
        Map<String, String> n = new LinkedHashMap<>(), pa = new LinkedHashMap<>(), bn = new LinkedHashMap<>();
        List<String> ls = new ArrayList<>();
        try {
            if (LOG.length() > 2_000_000L) LOG.delete();
            if (!FILES.isDirectory()) FILES.mkdirs();
            if (LIST.isFile()) {
                try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(LIST), StandardCharsets.UTF_8))) {
                    String line;
                    int no = 0;
                    while ((line = r.readLine()) != null) {
                        no++;
                        String t = line.trim();
                        if (t.startsWith("﻿")) t = t.substring(1).trim();
                        if (t.isEmpty() || t.startsWith("#") || t.startsWith("//")) continue;
                        int eq = t.indexOf('=');
                        if (eq <= 0) { log("line " + no + " : no = sign (write it as  name = file)"); continue; }
                        String left = t.substring(0, eq).trim(), right = t.substring(eq + 1).trim();
                        if (left.isEmpty() || right.isEmpty()) { log("line " + no + " : empty name or file"); continue; }
                        if (isFileName(left)) {
                            String k = norm(left).toLowerCase(Locale.ROOT);
                            if (k.indexOf('/') >= 0) pa.put(k, right); else bn.put(k, right);
                        } else {
                            n.put(left, right);
                        }
                        ls.add(left + " = " + right);
                    }
                }
            } else {
                log("no list yet : " + LIST.getPath());
            }
        } catch (Throwable e) {
            log("reading " + LIST.getPath() + " FAILED : " + e);
        }
        names = n; paths = pa; bareNames = bn; lines = ls;
        clearCaches();
        log("list read : " + n.size() + " resource names, " + (pa.size() + bn.size()) + " files" + (enabled ? "" : " (switched off)"));
        return ls.size();
    }

    static void clearCaches() {
        resolved.clear();
        afterCache.clear();
        logged.clear();
        packIndex = null;
        // so the game asks again for names it already looked up
        try {
            Object r = resources;
            if (r != null) {
                Object m = field(r.getClass(), "resolvedResources").get(r);
                if (m instanceof Map) ((Map<?, ?>) m).clear();
                Object u = field(r.getClass(), "unresolvedResources").get(r);
                if (u instanceof Set) synchronized (u) { ((Set<?>) u).clear(); }
            }
        } catch (Throwable e) {
            log("clearing the game's resource cache FAILED : " + e);
        }
    }

    static boolean isFileName(String s) {
        String l = s.toLowerCase(Locale.ROOT);
        int q = l.indexOf('?');
        if (q >= 0) l = l.substring(0, q);
        for (String e : FILE_ENDINGS) if (l.endsWith(e)) return true;
        return false;
    }

    static String norm(String p) {
        String s = p.replace('\\', '/').trim();
        while (s.startsWith("./")) s = s.substring(2);
        return s;
    }

    static String bare(String p) {
        String s = norm(p);
        int i = s.lastIndexOf('/');
        return i >= 0 ? s.substring(i + 1) : s;
    }

    // ------------------------------------------------------------------ hooks

    /** Resources.getResource, before the game looks: a swapped resource name */
    public static ResourceUrl byName(String name) {
        if (!enabled || name == null) return null;
        String v = names.get(name);
        if (v == null) return null;
        ResourceUrl r = resolve(v);
        if (r != null) once("name " + name + " -> " + v);
        return r;
    }

    /** Resources.getResource, after the game found it: a swapped file */
    public static ResourceUrl afterName(String name, ResourceUrl found) {
        if (found == null || !enabled || (paths.isEmpty() && bareNames.isEmpty())) return found;
        Object c = afterCache.get(found);
        if (c != null) return c == NONE ? found : (ResourceUrl) c;
        ResourceUrl out = null;
        try {
            if (!(found instanceof FakeResourceUrl)) {
                String fp = norm(found.getFilePath());
                String v = fileSwap(fp);
                if (v != null) {
                    String q = query(found.getOverrides());
                    out = resolve(v.indexOf('?') < 0 && q != null ? v + "?" + q : v);
                    if (out != null && sameFile(out, fp)) out = null;
                    if (out != null) once("file " + fp + " -> " + v + " (for " + name + ")");
                }
            }
        } catch (Throwable e) {
            log("swap for " + name + " FAILED : " + e);
        }
        afterCache.put(found, out == null ? NONE : out);
        return out == null ? found : out;
    }

    /** PackResourceUrl.derive / changeFilePath: a model asks for a texture (or other file) by its file name */
    public static ResourceUrl derived(ResourceUrl self, String name, boolean change) {
        if (name == null) return null;
        if (isAbsolute(name)) return resolve(decodePath(name));   // a picture given with its full path in a ?Mat.texture=
        if (!enabled || (paths.isEmpty() && bareNames.isEmpty())) return null;
        try {
            String full;
            if (change) {
                full = norm(name);
            } else {
                String fp = norm(self.getFilePath());
                int i = fp.lastIndexOf('/');
                full = (i >= 0 ? fp.substring(0, i + 1) : "") + norm(name);
            }
            String v = fileSwap(full);
            if (v == null) return null;
            ResourceUrl r = resolve(v);
            if (r == null || sameFile(r, full)) return null;
            once("file " + full + " -> " + v);
            return r;
        } catch (Throwable e) {
            log("swap for " + name + " FAILED : " + e);
            return null;
        }
    }

    /** FakeResourceUrl.derive / changeFilePath: a loose model asks for a texture by name */
    public static ResourceUrl derivedLoose(URL base, String name, boolean change) {
        if (name == null || base == null) return null;
        if (isAbsolute(name)) return resolve(decodePath(name));
        try {
            if (enabled) {
                String v = fileSwap(norm(name));
                if (v != null) {
                    ResourceUrl r = resolve(v);
                    if (r != null) { once("file " + name + " -> " + v + " (loose model)"); return r; }
                }
            }
            URL u = new URL(base, name);
            if (!"file".equalsIgnoreCase(u.getProtocol())) return null;
            if (converted.containsKey(key(u))) return null;
            File f = new File(u.toURI());
            if (f.isFile()) return new FakeResourceUrl(withStamp(u, Long.toString(f.lastModified())));
            if (f.exists()) return null;
            // not next to the loose model: use the game's own file of that name
            ResourceUrl r = inPacks(norm(name));
            if (r == null) r = inPacksByName(bare(name));
            if (r != null) once("loose model " + base.getPath() + " uses the game's " + r.getFilePath());
            else once("loose model " + base.getPath() + " : " + name + " is not next to it and not in the game's files");
            return r;
        } catch (Throwable e) {
            return null;
        }
    }

    /** FakeResourceUrl.openStream: a converted .obj */
    public static InputStream open(URL url) {
        byte[] b = url == null ? null : converted.get(key(url));
        return b == null ? null : new ByteArrayInputStream(b);
    }

    public static long size(URL url) {
        byte[] b = url == null ? null : converted.get(key(url));
        return b == null ? -1L : b.length;
    }

    public static Map<String, String> overrides(URL url) {
        return url == null ? null : looseOverrides.get(url.toExternalForm());
    }

    // ------------------------------------------------------------------ finding files

    static String fileSwap(String path) {
        String l = norm(path).toLowerCase(Locale.ROOT);
        String v = paths.get(l);
        if (v == null) v = bareNames.get(bare(l));
        return v;
    }

    static boolean sameFile(ResourceUrl r, String path) {
        try {
            return !(r instanceof FakeResourceUrl) && norm(r.getFilePath()).equalsIgnoreCase(norm(path));
        } catch (Throwable e) {
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    static Map<String, String> castMap(Object m) { return (Map<String, String>) m; }

    static String query(Map<String, String> o) {
        if (o == null || o.isEmpty()) return null;
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : o.entrySet()) {
            if (sb.length() > 0) sb.append('&');
            sb.append(e.getKey());
            if (e.getValue() != null && !e.getValue().equals(e.getKey())) sb.append('=').append(e.getValue());
        }
        return sb.toString();
    }

    /** a value from the list -> a ResourceUrl the game can load (null if not found) */
    static ResourceUrl resolve(String value) {
        Object c = resolved.get(value);
        if (c != null && c != NONE) return (ResourceUrl) c;
        // not found before: look again only when a pack was added since (a server pack when connecting)
        if (c == NONE && packs().size() == noneAtPacks) return null;
        ResourceUrl r = null;
        try {
            r = resolveNow(value);
        } catch (Throwable e) {
            log(value + " : FAILED " + e);
        }
        if (r == null) once("not found : " + value + " (not a loose file, nor in the game's jars or packs)");
        if (r == null) noneAtPacks = packs().size();
        resolved.put(value, r == null ? NONE : r);
        return r;
    }

    private static ResourceUrl resolveNow(String value) throws Exception {
        String path = value, q = null;
        int qi = value.indexOf('?');
        if (qi >= 0) { path = value.substring(0, qi).trim(); q = value.substring(qi + 1).trim(); }
        if (q != null && !q.isEmpty()) q = stamped(q);
        path = norm(path);
        if (path.startsWith("\"") && path.endsWith("\"") && path.length() > 1) path = path.substring(1, path.length() - 1);

        File f = new File(path);
        boolean absolute = f.isAbsolute() || path.matches("^[A-Za-z]:/.*");
        if (absolute) return loose(f, q, value);
        File inFiles = new File(FILES, path);
        if (inFiles.isFile()) return loose(inFiles, q, value);

        String withQ = q == null || q.isEmpty() ? "" : "?" + q;
        ResourceUrl r = inPacks(path, withQ);
        if (r == null && path.indexOf('/') < 0) r = inPacksByName(path, withQ);
        if (r != null) return r;

        File inGame = new File(path);
        if (inGame.isFile()) return loose(inGame, q, value);
        return null;
    }

    /**
     * url#stamp:/name. The game keeps what it loaded by url, so the stamp changes when the file does. The game also
     * finds a model's animations in properties.xml by the text after the url's last : and last / (it must be the
     * model's file name), so the stamp ends in :/ and the file name.
     */
    static URL withStamp(URL u, String stamp) throws java.net.MalformedURLException {
        String s = key(u), path = u.getPath();
        return new URL(s + "#" + stamp + ":" + path.substring(path.lastIndexOf('/')));
    }

    /** D:/folder/x.png, or /folder/x.dds for a file in the game's jars */
    static boolean isAbsolute(String s) {
        return s.startsWith("/") || s.startsWith("\\") || s.matches("^[A-Za-z](:|%3A)[/\\\\].*");
    }

    /** url without the #... that loose() adds */
    static String key(URL u) {
        String s = u.toExternalForm();
        int i = s.indexOf('#');
        return i < 0 ? s : s.substring(0, i);
    }

    /** the file behind a loose url (the .obj for a converted one); null for a file in the game's jars */
    static File looseFile(ResourceUrl r) {
        if (!(r instanceof FakeResourceUrl)) return null;
        try {
            String k = key(new URL(r.toString().substring("null:".length())));
            File f = new File(new java.net.URI(k));
            return converted.containsKey(k) ? new File(f.getPath().substring(0, f.getPath().length() - 4)) : f;
        } catch (Exception e) { return null; }
    }

    /** the game splits overrides on & and =, and makes the bump map's name by changing .png to _n.png (with another
     *  ending it would use the picture itself as its bump map) */
    static String encodePath(String p) {
        String s = p.replace("%", "%25").replace("&", "%26").replace("=", "%3D").replace(":", "%3A");
        return s.endsWith(".dds") || s.endsWith(".png") || s.endsWith(".jpg") ? s : s + "|.png";
    }

    static String decodePath(String p) {
        String s = p.endsWith("|.png") ? p.substring(0, p.length() - 5) : p;
        if (s.indexOf('%') < 0 || new File(s).isFile()) return s;   // (a path written by hand)
        return s.replace("%26", "&").replace("%3D", "=").replace("%3A", ":").replace("%25", "%");
    }

    static final String STAMP = "ts.stamp";

    /**
     * The stamp changes when a loose picture named in the overrides was changed, so the game loads the model again.
     * A : in a picture's path is written as %3A: the game takes the model's name for its animations from the text
     * after the url's last :, so a : there left the creature without animations (T-pose).
     */
    private static String stamped(String q) {
        long n = 0;
        boolean colon = false;
        Map<String, String> m = parseQuery(q);
        for (Map.Entry<String, String> e : m.entrySet()) {
            if (!e.getKey().endsWith(".texture") || !isAbsolute(e.getValue())) continue;
            n = n * 31 + new File(decodePath(e.getValue())).lastModified();
            if (e.getValue().indexOf(':') >= 0) { e.setValue(e.getValue().replace("%", "%25").replace(":", "%3A")); colon = true; }
        }
        String out = colon ? query(m) : q;
        return n == 0 ? out : out + "&" + STAMP + "=" + Long.toHexString(n);
    }

    private static ResourceUrl loose(File f, String q, String value) throws Exception {
        if (!f.isFile()) { once("loose file missing : " + f.getPath()); return null; }
        f = f.getAbsoluteFile();
        URL url;
        if (f.getName().toLowerCase(Locale.ROOT).endsWith(".obj")) {
            url = new File(f.getPath() + ".wom").toURI().toURL();
            String key = url.toExternalForm();
            Long st = convertedStamp.get(key);
            if (st == null || st != f.lastModified() || !converted.containsKey(key)) {
                byte[] b = ObjToWom.convert(f);
                converted.put(key, b);
                convertedStamp.put(key, f.lastModified());
                log("converted " + f.getPath() + " to .wom (" + b.length + " bytes)");
            }
        } else {
            url = f.toURI().toURL();
        }
        // the #... changes with the file and its overrides: the game keeps what it loaded by url
        boolean over = q != null && !q.isEmpty();
        url = withStamp(url, f.lastModified() + (over ? "-" + Integer.toHexString(q.hashCode()) : ""));
        if (over) looseOverrides.put(url.toExternalForm(), parseQuery(q));
        return new FakeResourceUrl(url);
    }

    /** the same splitting the game does for mappings.txt (name=value pairs after ?, joined by &) */
    static Map<String, String> parseQuery(String q) {
        Map<String, String> m = new HashMap<>();
        for (String part : q.split("&")) {
            if (part.isEmpty()) continue;
            int e = part.indexOf('=');
            if (e < 0) m.put(part, part);
            else m.put(part.substring(0, e), part.substring(e + 1));
        }
        return m;
    }

    // ------------------------------------------------------------------ the game's packs (jars)

    private static Class<?> packClass;
    private static Method containsMethod;
    private static Constructor<?> packUrlConstructor;

    private static void initReflection(Object pack) throws Exception {
        if (packUrlConstructor != null) return;
        ClassLoader cl = pack.getClass().getClassLoader();
        packClass = Class.forName("com.wurmonline.client.resources.Pack", false, cl);
        containsMethod = packClass.getDeclaredMethod("contains", String.class);
        containsMethod.setAccessible(true);
        Class<?> pru = Class.forName("com.wurmonline.client.resources.PackResourceUrl", false, cl);
        Constructor<?> c = pru.getDeclaredConstructor(packClass, String.class);
        c.setAccessible(true);
        packUrlConstructor = c;
    }

    static ResourceUrl packUrl(Object pack, String pathAndQuery) throws Exception {
        initReflection(pack);
        return (ResourceUrl) packUrlConstructor.newInstance(pack, pathAndQuery);
    }

    /** the game's packs, first one wins: server packs and user packs, then the game's own jars */
    static List<Object> packs() {
        List<Object> out = new ArrayList<>();
        Object r = resources;
        if (r == null) return out;
        try {
            Object l = field(r.getClass(), "packs").get(r);
            if (l instanceof List) {
                for (int tries = 0; tries < 3; tries++) {
                    try { out.addAll(new ArrayList<Object>((List<?>) l)); break; } catch (java.util.ConcurrentModificationException e) { out.clear(); }
                }
            }
            Object root = field(r.getClass(), "rootPack").get(r);
            if (root != null) out.add(root);
        } catch (Throwable e) {
            once("reading the game's packs FAILED : " + e);
        }
        return out;
    }

    static ResourceUrl inPacks(String path) { return inPacks(path, ""); }

    static ResourceUrl inPacks(String path, String withQ) {
        String p = path.startsWith("/") ? path.substring(1) : path;
        try {
            for (Object pack : packs()) {
                initReflection(pack);
                if ((Boolean) containsMethod.invoke(pack, p)) return packUrl(pack, p + withQ);
            }
            // the same path with other upper/lower case letters
            Hit h = index().paths.get(p.toLowerCase(Locale.ROOT));
            if (h != null) return packUrl(h.pack, h.name + withQ);
        } catch (Throwable e) {
            once("looking for " + path + " FAILED : " + e);
        }
        return null;
    }

    static ResourceUrl inPacksByName(String name) { return inPacksByName(name, ""); }

    static ResourceUrl inPacksByName(String name, String withQ) {
        try {
            Index ix = index();
            String l = name.toLowerCase(Locale.ROOT);
            Hit h = ix.names.get(l);
            if (h == null) return null;
            Integer n = ix.nameCount.get(l);
            if (n != null && n > 1) once(name + " : " + n + " files have this name, using " + h.name + " (write the folder too to pick another)");
            return packUrl(h.pack, h.name + withQ);
        } catch (Throwable e) {
            once("looking for " + name + " FAILED : " + e);
            return null;
        }
    }

    static final class Hit {
        final Object pack; final String name;
        Hit(Object pack, String name) { this.pack = pack; this.name = name; }
    }

    static final class Index {
        final Map<String, Hit> paths = new HashMap<>();
        final Map<String, Hit> names = new HashMap<>();
        final Map<String, Integer> nameCount = new HashMap<>();
        int packCount;
    }

    private static volatile Index packIndex;

    /** every file in the game's jars by lower case path and by file name (rebuilt when a pack is added) */
    static Index index() {
        List<Object> ps = packs();
        Index ix = packIndex;
        if (ix != null && ix.packCount == ps.size()) return ix;
        synchronized (Swaps.class) {
            ix = packIndex;
            if (ix != null && ix.packCount == ps.size()) return ix;
            Index n = new Index();
            n.packCount = ps.size();
            for (Object pack : ps) {
                try {
                    Field jf = field(pack.getClass(), "jarFile");
                    JarFile jar = (JarFile) jf.get(pack);
                    for (Enumeration<JarEntry> en = jar.entries(); en.hasMoreElements(); ) {
                        JarEntry e = en.nextElement();
                        if (e.isDirectory()) continue;
                        String nm = e.getName();
                        if (nm.startsWith("META-INF/")) continue;
                        String l = nm.toLowerCase(Locale.ROOT);
                        n.paths.putIfAbsent(l, new Hit(pack, nm));
                        String b = bare(l);
                        if (n.names.putIfAbsent(b, new Hit(pack, nm)) != null) n.nameCount.merge(b, 1, Integer::sum);
                        else n.nameCount.put(b, 1);
                    }
                } catch (NoSuchFieldException notAJar) {
                    // the client's own built-in pack: nothing to list
                } catch (Throwable e) {
                    once("listing a pack FAILED : " + e);
                }
            }
            packIndex = n;
            return n;
        }
    }

    static Field field(Class<?> c, String name) throws NoSuchFieldException {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            try {
                Field f = k.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e) { /* try the parent class */ }
        }
        throw new NoSuchFieldException(name);
    }

    // ------------------------------------------------------------------ console

    static boolean consoleLine(String line) {
        if (line == null) return false;
        String[] a = line.trim().split("\\s+", 3);
        if (a.length == 0 || !a[0].equalsIgnoreCase("textureswap")) return false;
        String cmd = a.length > 1 ? a[1].toLowerCase(Locale.ROOT) : "";
        switch (cmd) {
            case "reload": {
                int n = load();
                int seen = Retexture.refresh();
                say("textureswap : " + n + " swap lines read (mods/textureswap/textureswap-mappings.txt). "
                        + seen + " creatures in view changed. Other things loaded from now on use them; log out and in to see them on everything.");
                return true;
            }
            case "on":
            case "off": {
                enabled = cmd.equals("on");
                clearCaches();
                Retexture.refresh();
                boolean saved = saveEnabled();
                say("enabled : " + enabled + (saved ? " (saved in mods/textureswap.properties)" : " (not saved yet)")
                        + ". Log out and in to see it on everything already loaded.");
                return true;
            }
            case "list": {
                List<String> ls = lines;
                if (ls.isEmpty()) say("textureswap : no swap lines (add them to mods/textureswap/textureswap-mappings.txt, then textureswap reload)");
                for (String s : ls) say("  " + s);
                return true;
            }
            case "find": {
                if (a.length < 3) { say("find : what to look for is missing (textureswap find hellhorse)"); return true; }
                String what = a[2].toLowerCase(Locale.ROOT).replace('\\', '/');
                Set<String> hits = new TreeSet<>();
                for (Hit h : index().paths.values()) {
                    if (h.name.toLowerCase(Locale.ROOT).contains(what)) hits.add(h.name);
                }
                int shown = 0;
                for (String s : hits) { if (shown++ >= 40) break; say("  " + s); }
                say("textureswap : " + hits.size() + " files contain \"" + a[2] + "\"" + (hits.size() > 40 ? " (first 40 shown)" : ""));
                return true;
            }
            default:
                say("textureswap " + TextureSwapMod.VERSION + " : " + (enabled ? "on" : "off") + ", " + names.size() + " resource names, "
                        + (paths.size() + bareNames.size()) + " files swapped. "
                        + "Commands : textureswap reload | on | off | list | find <part of a file name>");
                return true;
        }
    }

    /** writes enabled=... into mods/textureswap.properties, keeping every other line */
    static boolean saveEnabled() {
        try {
            if (!PROPS.isFile()) return false;
            List<String> in = Files.readAllLines(PROPS.toPath(), StandardCharsets.UTF_8);
            List<String> out = new ArrayList<>();
            boolean done = false;
            for (String s : in) {
                if (s.trim().startsWith("enabled") && s.contains("=") && s.substring(0, s.indexOf('=')).trim().equals("enabled")) {
                    out.add("enabled=" + enabled); done = true;
                } else out.add(s);
            }
            if (!done) out.add("enabled=" + enabled);
            Files.write(PROPS.toPath(), out, StandardCharsets.UTF_8);
            return true;
        } catch (Throwable e) {
            log("saving enabled FAILED : " + e);
            return false;
        }
    }

    /**
     * Writes "name = value" into the list, keeping every other line and all comments; an older line for the same
     * name is replaced. value null = the line becomes a comment. Then reads the list again.
     */
    static synchronized void saveLine(String name, String value) throws java.io.IOException {
        List<String> in = LIST.isFile() ? new ArrayList<>(Files.readAllLines(LIST.toPath(), StandardCharsets.UTF_8)) : new ArrayList<>();
        boolean done = value == null;
        for (int i = in.size() - 1; i >= 0; i--) {
            String t = in.get(i).trim();
            if (t.startsWith("\uFEFF")) t = t.substring(1).trim();
            int eq = t.indexOf('=');
            if (t.startsWith("#") || t.startsWith("//") || eq <= 0 || !t.substring(0, eq).trim().equals(name)) continue;
            in.set(i, done ? "# " + t : name + " = " + value);
            done = true;
        }
        if (!done) in.add(name + " = " + value);
        MOD_DIR.mkdirs();
        File tmp = new File(MOD_DIR, LIST.getName() + ".part");
        Files.write(tmp.toPath(), String.join("\r\n", in).concat("\r\n").getBytes(StandardCharsets.UTF_8));
        Files.move(tmp.toPath(), LIST.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        load();
    }

    static void say(String s) {
        try { if (hud != null) hud.consoleOutput(s); } catch (Throwable e) { /* ignore */ }
        log(s);
    }

    static void once(String s) {
        if (logSwaps && logged.add(s)) log(s);
    }

    public static synchronized void log(String s) {
        try {
            MOD_DIR.mkdirs();
            try (PrintWriter out = new PrintWriter(new OutputStreamWriter(new FileOutputStream(LOG, true), StandardCharsets.UTF_8))) {
                out.println(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()) + " " + s);
            }
        } catch (Throwable e) { /* ignore */ }
    }
}
