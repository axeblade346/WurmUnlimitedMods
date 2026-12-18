package roadplanner;

import com.wurmonline.client.game.CaveDataBuffer;
import com.wurmonline.client.game.NearTerrainDataBuffer;
import com.wurmonline.client.game.TerrainChangeListener;
import com.wurmonline.client.game.World;
import com.wurmonline.client.plugins.deedexport.DeedExportUtils;
import com.wurmonline.client.plugins.deedexport.DeedPlannerExporter;
import com.wurmonline.client.renderer.structures.StructureData;
import com.wurmonline.client.renderer.cave.CaveBufferChangeListener;
import com.wurmonline.client.renderer.gui.HeadsUpDisplay;
import com.wurmonline.mesh.Tiles;
import com.wurmonline.shared.util.MulticolorLineSegment;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Properties;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/** All the work: terrain memory, reading recorder, console commands. */
public final class RoadPlanner {
    /** WurmLauncher\\RoadPlanner: the folder the client runs in (WurmLauncher), next to its mods folder */
    static final File DIR = new File(new File(System.getProperty("user.dir", ".")).getAbsoluteFile(), "RoadPlanner");
    private static World world;
    private static HeadsUpDisplay hud;
    private static boolean listening;

    // ---------------------------------------------------------------- terrain memory
    // world corner (x, y) -> height in dirt units (0.1 m, the same as "Height above water"), and tile type
    private static final Map<Long, Short> HEIGHT = new HashMap<>();
    private static final Map<Long, Byte> TYPE = new HashMap<>();
    // cave layer: floor height (same units) and tile type of open cave tiles (solid rock is not kept)
    private static final Map<Long, Short> CFLOOR = new HashMap<>();
    private static final Map<Long, Byte> CTYPE = new HashMap<>();
    // buildings, trees, bushes, walls, fences, floors, roofs: world tile -> its <level> lines, as the game's
    // deed exporter wrote them the last time that tile was near you (newest capture wins; plain tiles not kept)
    private static final Map<Long, String> OBJ = new HashMap<>();
    private static final String LEVEL0 = "    <level value=\"0\"/>\n";
    private static int objX = Integer.MIN_VALUE, objY;
    private static long objAt;
    private static volatile boolean objBusy;
    private static int tokX = Integer.MIN_VALUE, tokY;

    // ---------------------------------------------------------------- settings (RoadPlanner\\settings.properties)
    /** remember terrain, buildings and trees as you travel (rp record on|off) */
    private static volatile boolean remember = true;
    /** save the area around you each this many tiles you move, 0 = off (rp autosave <tiles>|off) */
    private static volatile int autosave = 40;
    /** the interval autosave goes back to when turned on again */
    private static volatile int lastAutosave = 40;
    private static int saveX = Integer.MIN_VALUE, saveY, saveSeq;
    private static File saveDir;
    private static final File SETTINGS = new File(DIR, "settings.properties");
    static { loadSettings(); }

    static void loadSettings() {
        try (java.io.FileInputStream in = new java.io.FileInputStream(SETTINGS)) {
            Properties p = new Properties(); p.load(in);
            remember = !"false".equalsIgnoreCase(p.getProperty("record", "true").trim());
            autosave = Math.max(0, Integer.parseInt(p.getProperty("autosave", "40").trim()));
            if (autosave > 0 && autosave < 10) autosave = 10;
            lastAutosave = autosave > 0 ? autosave : Math.max(10, Integer.parseInt(p.getProperty("autosaveTiles", "40").trim()));
        } catch (Throwable e) { /* first start: defaults */ }
    }

    private static void saveSettings() {
        try {
            if (!DIR.exists()) DIR.mkdirs();
            Properties p = new Properties(); p.setProperty("record", String.valueOf(remember)); p.setProperty("autosave", String.valueOf(autosave)); p.setProperty("autosaveTiles", String.valueOf(lastAutosave));
            try (FileOutputStream out = new FileOutputStream(SETTINGS)) { p.store(out, "Road Planner: rp record on|off, rp autosave <tiles>|off"); }
        } catch (Throwable e) { diag("could not save settings: " + e); }
    }

    private static String serverName() {
        try { String n = world.getServerName(); return n == null || n.trim().isEmpty() ? "server" : n.trim(); } catch (Throwable e) { return "server"; }
    }

    /** RoadPlanner\\autosave\\<server>_<date-time of this session>\\ */
    private static File autosaveDir() {
        if (saveDir == null) saveDir = new File(new File(DIR, "autosave"), serverName().replaceAll("[^A-Za-z0-9_-]", "_") + "_" + new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date()));
        if (!saveDir.exists()) saveDir.mkdirs();
        return saveDir;
    }
    private static final String TOKEN = "      <object id=\"token\" position=\"MIDDLE_CENTER\" rotation=\"0.0\"/>\n";

    private static String withToken(String lv) {
        if (lv == null || lv.startsWith(LEVEL0)) return "    <level value=\"0\">\n" + TOKEN + "    </level>\n" + (lv == null ? "" : lv.substring(LEVEL0.length()));
        String open = "    <level value=\"0\">\n";
        return lv.startsWith(open) ? open + TOKEN + lv.substring(open.length()) : lv;
    }
    private static int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE;

    private static long key(int x, int y) { return ((long) x << 32) | (y & 0xffffffffL); }

    public static synchronized void start(World w, HeadsUpDisplay h) {
        world = w; hud = h;
        try {   // the settings window, in the game's Options menu
            com.wurmonline.client.renderer.gui.RoadPlannerWindow.attach(h);
        } catch (Throwable e) { diag("settings window FAILED: " + e); }
        if (listening || w == null) return;
        try {
            final NearTerrainDataBuffer buf = w.getNearTerrainBuffer();
            buf.addListener(new TerrainChangeListener() {
                @Override
                public void terrainUpdated(int x, int y, int wd, int ht, boolean a, boolean b) { maybeSnapshot(); }
            });
            listening = true;
            diag("terrain listener on (game started)");
            try {
                w.getCaveBuffer().addCaveBufferListener(new CaveBufferChangeListener() {
                    @Override
                    public void caveChanged(int x, int y, int wd, int ht, boolean b) { snapshotCave(); }
                });
                diag("cave listener on");
            } catch (Throwable e) { diag("could not listen for caves: " + e); }
        } catch (Throwable e) { diag("could not listen for terrain: " + e); }
    }

    // The client keeps the terrain in a 512 x 512 ring that wraps around (index = x & 511, y & 511),
    // so a corner far from the player gives the height of some other place. Only corners within SAFE
    // tiles of the player are read, each time the player has moved a few tiles or new terrain arrived.
    private static final int SAFE = 100;
    private static int snapX = Integer.MIN_VALUE, snapY;
    private static long snapAt;

    private static int lastPX = Integer.MIN_VALUE, lastPY;
    /** a copy of the game's building list for the background job (DeedExportUtils.getStructures is hooked to use it) */
    private static final ThreadLocal<StructureData[]> OWN = new ThreadLocal<>();
    public static StructureData[] ownStructures() { return OWN.get(); }
    private static long settleUntil, waitSince;

    private static void maybeSnapshot() {
        try {
            if (world == null || world.getPlayer() == null || !remember) return;
            int px = world.getPlayer().getPos().getTileX(), py = world.getPlayer().getPos().getTileY();
            if (px < 3 && py < 3) return;                     // logging in: you are at 0,0 for a moment
            long now = System.currentTimeMillis();
            // a teleport, death or respawn: wait until the new place has arrived before saving anything from it
            if (lastPX != Integer.MIN_VALUE && (Math.abs(px - lastPX) > 120 || Math.abs(py - lastPY) > 120)) {
                settleUntil = now + 8000; saveX = Integer.MIN_VALUE; objX = Integer.MIN_VALUE; waitSince = 0;
                diag("jumped from " + lastPX + "," + lastPY + " to " + px + "," + py + ": waiting for the new area");
            }
            lastPX = px; lastPY = py;
            // checked every 4 tiles or 2 seconds, so a wagon at full speed (about 4 tiles a second) is followed too
            if (snapX != Integer.MIN_VALUE && Math.abs(px - snapX) < 4 && Math.abs(py - snapY) < 4 && now - snapAt < 2000) return;
            snapX = px; snapY = py; snapAt = now;
            snapshot(SAFE);
            if (now < settleUntil || objBusy) return;
            // a new capture of buildings and trees each interval you move (or every 2 minutes where you stay),
            // and with autosave on, the area around you saved to a file each interval you move
            int step = autosave > 0 ? autosave : 40;
            boolean moved = objX == Integer.MIN_VALUE || Math.abs(px - objX) >= step || Math.abs(py - objY) >= step;
            if (!moved && now - objAt <= 120000) return;
            // only once the client holds most of the area around you (after login or a teleport it arrives bit by bit)
            double cov = coverage(px, py);
            if (cov < 0.6) {
                if (waitSince == 0) waitSince = now;
                if (now - waitSince < 30000 || cov < 0.05) return;   // at the map's edge it never gets full: go on after 30 s
            }
            waitSince = 0;
            final boolean save = autosave > 0 && (saveX == Integer.MIN_VALUE || Math.abs(px - saveX) >= autosave || Math.abs(py - saveY) >= autosave);
            objX = px; objY = py; objAt = now; objBusy = true;
            if (save) { saveX = px; saveY = py; }
            final int fx = px, fy = py;
            // the game's list of buildings may only be read on the game's own thread (it changes while you
            // travel): copied here, and the background job uses this copy
            final StructureData[] st = DeedExportUtils.getStructures(world);
            Thread t = new Thread(() -> {
                try {
                    OWN.set(st);
                    captureObjects(fx, fy, false);
                    if (save) {
                        int r = SAFE - 2;
                        File f = new File(autosaveDir(), String.format("%04d_x%d_y%d.MAP", saveSeq + 1, fx, fy));
                        String done = writeMap(f, Math.max(0, fx - r), Math.max(0, fy - r), fx + r, fy + r, false);
                        if (done != null) { saveSeq++; log("autosaved " + f.getName() + " " + done.substring(done.indexOf('(')) + ")"); }
                    }
                } catch (Throwable e) { diag("autosave: " + e); }
                finally { OWN.remove(); objBusy = false; }
            }, "roadplanner-objects");
            t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); t.start();
        } catch (Throwable e) { /* not in the world yet */ }
    }

    /** how much of the area around (px, py) the client has given us (every 2nd corner looked at) */
    private static synchronized double coverage(int px, int py) {
        int r = SAFE - 2, have = 0, all = 0;
        for (int y = Math.max(0, py - r); y <= py + r; y += 2) for (int x = Math.max(0, px - r); x <= px + r; x += 2) {
            all++; if (HEIGHT.containsKey(key(x, y))) have++;
        }
        return all == 0 ? 0 : (double) have / all;
    }

    private static void keep(NearTerrainDataBuffer buf, int x, int y) {
        if (x < 0 || y < 0) return;
        float m = buf.getHeight(x, y);
        if (m == -1.0f) return;                       // the buffer's "no data here"
        short dirt = (short) Math.round(m * 10f);
        long k = key(x, y);
        HEIGHT.put(k, dirt);
        TYPE.put(k, buf.getRawType(x, y));
        if (x < minX) minX = x; if (x > maxX) maxX = x; if (y < minY) minY = y; if (y > maxY) maxY = y;
    }

    /** the client holds a 64 x 64 cave area around the player: keep its open tiles (floor height + type) */
    private static synchronized int snapshotCave() {
        try {
            if (world == null || world.getPlayer() == null) return 0;
            CaveDataBuffer cb = world.getCaveBuffer();
            int px = world.getPlayer().getPos().getTileX(), py = world.getPlayer().getPos().getTileY(), n = 0;
            for (int y = py - 32; y <= py + 32; y++) for (int x = px - 32; x <= px + 32; x++) {
                if (x < 0 || y < 0) continue;
                Tiles.Tile t = cb.getTileType(x, y);           // outside the cave area this says solid wall
                if (t == null || Tiles.isSolidCave(t)) continue;
                short f = cb.getRawFloor(x, y);
                if (f == -100) continue;                         // the buffer's "no data here"
                long k = key(x, y); CFLOOR.put(k, f); CTYPE.put(k, t.id); n++;
            }
            return n;
        } catch (Throwable e) { return 0; }
    }

    /** read what the client holds right now around the player */
    private static synchronized int snapshot(int radius) {
        if (world == null) return 0;
        radius = Math.min(radius, SAFE);
        NearTerrainDataBuffer buf = world.getNearTerrainBuffer();
        int px = world.getPlayer().getPos().getTileX(), py = world.getPlayer().getPos().getTileY(), n = 0;
        for (int y = py - radius; y <= py + radius; y++) for (int x = px - radius; x <= px + radius; x++) {
            int before = HEIGHT.size(); keep(buf, x, y); if (HEIGHT.size() >= before) n++;
        }
        snapshotCave();
        return n;
    }

    // ---------------------------------------------------------------- export as DeedPlanner .MAP
    // DeedPlanner's y runs the other way to the game's: local y = (top world y) - world y.
    // worldX / worldY on <map> are the world coordinates of local corner 0,0 (south-west), so the
    // Road planner page places the file by itself. Heights are the game's own: no offset needed.
    private static synchronized String export(int x0, int y0, int x1, int y1, String name) throws IOException {
        if (!DIR.exists()) DIR.mkdirs();
        // a fresh capture where you stand (with the token on your tile), then everything remembered on the way
        String objNote;
        try {
            int px = world.getPlayer().getPos().getTileX(), py = world.getPlayer().getPos().getTileY();
            tokX = px; tokY = py;
            int n = captureObjects(px, py, false);
            objNote = n < 0 ? ", buildings and trees: the game's exporter failed (see roadplanner.log)" : "";
        } catch (Throwable e) { objNote = ", buildings and trees: " + e; }
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
        File f = new File(DIR, (name == null ? "area" : name.replaceAll("[^A-Za-z0-9_-]", "_")) + "_" + stamp + ".MAP");
        String done = writeMap(f, x0, y0, x1, y1, true);
        return done == null ? "nothing: no terrain remembered there yet" : done + objNote + ")";
    }

    /** writes corners x0..x1, y0..y1 from memory; "path (n corners, …, x …, y …" without the closing bracket */
    private static synchronized String writeMap(File f, int x0, int y0, int x1, int y1, boolean token) throws IOException {
        int w = x1 - x0, h = y1 - y0, written = 0, withObj = 0;
        // written to <name>.part first and renamed when complete: a crash or power cut never leaves a broken .MAP
        File part = new File(f.getPath() + ".part");
        FileOutputStream fos = new FileOutputStream(part);
        try (PrintWriter out = new PrintWriter(new OutputStreamWriter(fos, StandardCharsets.UTF_8))) {
            out.println("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?>");
            out.printf("<map height=\"%d\" width=\"%d\" worldX=\"%d\" worldY=\"%d\" source=\"RoadPlanner\" server=\"%s\">%n", h, w, x0, y1, xml(serverName()));
            for (int lx = 0; lx <= w; lx++) for (int ly = h; ly >= 0; ly--) {
                int wx = x0 + lx, wy = y1 - ly;
                Short v = HEIGHT.get(key(wx, wy)); if (v == null) continue;
                Byte t = TYPE.get(key(wx, wy));
                Tiles.Tile tile = t == null ? null : Tiles.getTile(t);
                out.printf("  <tile height=\"%d.0\" x=\"%d\" y=\"%d\">%n", (int) v, lx, ly);
                Byte ct = CTYPE.get(key(wx, wy)); Short cf = CFLOOR.get(key(wx, wy));
                Tiles.Tile ctile = ct == null ? null : Tiles.getTile(ct);
                String cave = ctile == null || cf == null ? "" : String.format(" cave=\"%s\" caveFloor=\"%d\"", ctile.name(), (int) cf);
                out.printf("    <ground id=\"%s\" wurm=\"%s\"%s/>%n", groundId(tile), tile == null ? "" : tile.name(), cave);
                // DeedPlanner tile (lx, ly) is world tile (wx, wy - 1): its south-west corner is this height
                String lv = OBJ.get(key(wx, wy - 1));
                if (token && wx == tokX && wy - 1 == tokY) lv = withToken(lv);   // the token goes where you stand, in this file only
                out.print(lv == null ? LEVEL0 : lv);
                if (lv != null) withObj++;
                out.println("  </tile>");
                written++;
            }
            out.println("</map>");
            out.flush();
            if (out.checkError()) throw new IOException("could not write " + part);
            fos.getFD().sync();   // on the disk before it gets its real name
        }
        if (written == 0) { part.delete(); return null; }   // nothing known there: no empty file
        if (f.exists() && !f.delete()) throw new IOException("could not replace " + f);
        if (!part.renameTo(f)) throw new IOException("could not rename " + part);
        return f.getPath() + " (" + written + " corners, " + withObj + " tiles with buildings or trees, x " + x0 + "-" + x1 + ", y " + y0 + "-" + y1;
    }

    /** runs the game's exporter around (px, py) and keeps every tile's levels (newest wins); -1 if it failed */
    private static int captureObjects(int px, int py, boolean token) {
        try {
            int r = SAFE - 2;
            Map<Long, Element> got = gameObjects(Math.max(0, px - r), Math.max(0, py - r), px + r, py + r,
                    token ? px : Integer.MIN_VALUE, token ? py : Integer.MIN_VALUE);
            Map<Long, String> lines = new HashMap<>();
            for (Map.Entry<Long, Element> e : got.entrySet()) lines.put(e.getKey(), levels(e.getValue()));
            int n = 0;
            synchronized (RoadPlanner.class) {
                for (Map.Entry<Long, String> e : lines.entrySet()) {
                    if (e.getValue().equals(LEVEL0)) OBJ.remove(e.getKey());     // nothing there (any more)
                    else { OBJ.put(e.getKey(), e.getValue()); n++; }
                }
            }
            return n;
        } catch (Throwable e) { diag("game exporter: " + e); return -1; }
    }

    /** the game's DeedPlanner export of tiles x0..x1, y0..y1, by world tile. The exporter widens the area by one
     *  and numbers it from there: its tile (dx, dy) is world tile (dx + x0 - 1, y1 + 1 - dy). */
    private static Map<Long, Element> gameObjects(int x0, int y0, int x1, int y1, int tokenX, int tokenY) throws Exception {
        ByteArrayOutputStream bos = null;
        Throwable last = null;
        // the exporter's own export() hands any error to the game's crash reporter, which closes the game:
        // its inner method is called instead, so an error only skips this look (tried up to 3 times)
        java.lang.reflect.Method m = DeedPlannerExporter.class.getDeclaredMethod("tryExport", java.io.OutputStream.class, World.class,
                int.class, int.class, int.class, int.class, int.class, int.class, int.class);
        m.setAccessible(true);
        for (int attempt = 0; attempt < 3 && bos == null; attempt++) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            try { m.invoke(new DeedPlannerExporter(), b, world, x0, y0, x1, y1, tokenX, tokenY, 0); bos = b; }
            catch (java.lang.reflect.InvocationTargetException e) { last = e.getCause(); Thread.sleep(200); }
        }
        if (bos == null) throw new Exception("the game's exporter failed 3 times: " + last);
        org.w3c.dom.Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(new ByteArrayInputStream(bos.toByteArray()));
        NodeList tiles = doc.getElementsByTagName("tile");
        Map<Long, Element> out = new HashMap<>();
        for (int i = 0; i < tiles.getLength(); i++) {
            Element t = (Element) tiles.item(i);
            int wx = Integer.parseInt(t.getAttribute("x")) + x0 - 1, wy = y1 + 1 - Integer.parseInt(t.getAttribute("y"));
            if (wx < x0 || wx > x1 || wy < y0 || wy > y1) continue;   // the exporter's extra edge
            out.put(key(wx, wy), t);
        }
        return out;
    }

    /** the tile's levels as the game wrote them, without the export area's border (that is not a real deed) */
    private static String levels(Element tile) {
        StringBuilder out = new StringBuilder();
        boolean zero = false;
        for (Node n = tile.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (!(n instanceof Element) || !"level".equals(n.getNodeName())) continue;
            Element lv = (Element) n;
            List<Element> kids = new ArrayList<>();
            for (Node c = lv.getFirstChild(); c != null; c = c.getNextSibling()) {
                if (!(c instanceof Element)) continue;
                String nm = c.getNodeName();
                if (nm.equals("hBorder") || nm.equals("vBorder")) continue;
                kids.add((Element) c);
            }
            boolean isZero = "0".equals(lv.getAttribute("value"));
            if (kids.isEmpty() && !isZero) continue;
            zero |= isZero;
            if (kids.isEmpty()) { out.append(LEVEL0); continue; }
            out.append("    <level value=\"").append(xml(lv.getAttribute("value"))).append("\">\n");
            for (Element c : kids) {
                StringBuilder sb = new StringBuilder("      <").append(c.getNodeName());
                NamedNodeMap at = c.getAttributes();
                for (int i = 0; i < at.getLength(); i++) sb.append(' ').append(at.item(i).getNodeName()).append("=\"").append(xml(at.item(i).getNodeValue())).append('"');
                out.append(sb.append("/>\n"));
            }
            out.append("    </level>\n");
        }
        if (!zero) out.insert(0, LEVEL0);
        return out.toString();
    }

    private static String xml(String v) { return v == null ? "" : v.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;").replace(">", "&gt;"); }

    /** DeedPlanner ground ids (best match; the Wurm tile name is written next to it as wurm="...") */
    private static String groundId(Tiles.Tile t) {
        if (t == null) return "gr";
        String n = t.name();
        if (n.contains("TREE") || n.contains("BUSH") || n.contains("GRASS") || n.contains("LAWN")) return "gr";
        switch (n) {
            case "TILE_DIRT": return "di";
            case "TILE_DIRT_PACKED": return "pd";
            case "TILE_ROCK": case "TILE_CLIFF": return "ro";
            case "TILE_SAND": return "sa";
            case "TILE_CLAY": return "cl";
            case "TILE_FIELD": case "TILE_FIELD2": return "fi";
            case "TILE_COBBLESTONE": case "TILE_COBBLESTONE_ROUGH": case "TILE_COBBLESTONE_ROUND": return "cs";
            case "TILE_STONE_SLABS": return "st";
            case "TILE_GRAVEL": return "gv";
            case "TILE_TAR": return "ta";
            case "TILE_PLANKS": case "TILE_PLANKS_TARRED": return "pl";
            case "TILE_MARBLE_SLABS": return "msl";
            case "TILE_SANDSTONE_SLABS": return "ssl";
            case "TILE_SLATE_SLABS": return "sl";
            default: return t.isRoad() ? "cs" : "di";
        }
    }

    // ---------------------------------------------------------------- reading recorder
    private static final Pattern COORD = Pattern.compile("coordinates are:\\s*x:\\s*(-?\\d+)\\s+y:\\s*(-?\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern DIRT = Pattern.compile("Dirt above rock:\\s*(-?\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern HGT = Pattern.compile("Height above water:\\s*(-?\\d+)", Pattern.CASE_INSENSITIVE);
    private static boolean record = true;
    private static String track = "";
    private static int rx = Integer.MIN_VALUE, ry, rd = Integer.MIN_VALUE, lastX = Integer.MIN_VALUE, lastY, lastH;
    private static String lastLine = ""; private static long lastLineAt;
    private static int saved;
    private static boolean inCave;   // after "You enter the cave." until "You leave the cave."

    public static void chatSegments(String a, List<?> segs) {
        StringBuilder sb = new StringBuilder();
        if (segs != null) for (Object o : segs) if (o instanceof MulticolorLineSegment) sb.append(((MulticolorLineSegment) o).getText());
        line(sb.toString());
    }

    public static void chatText(String a, String b) { line(b); if (a != null && b == null) line(a); }

    private static synchronized void line(String s) {
        if (!record || s == null || s.isEmpty()) return;
        long now = System.currentTimeMillis();
        if (s.equals(lastLine) && now - lastLineAt < 300) return;   // the same line shown in two tabs
        lastLine = s; lastLineAt = now;
        String low = s.toLowerCase();
        if (low.contains("you enter the cave")) inCave = true;
        if (low.contains("you leave the cave") || low.contains("you exit the cave")) inCave = false;
        Matcher m = COORD.matcher(s);
        if (m.find()) { rx = Integer.parseInt(m.group(1)); ry = Integer.parseInt(m.group(2)); rd = Integer.MIN_VALUE; return; }
        m = DIRT.matcher(s);
        if (m.find() && rx != Integer.MIN_VALUE) { rd = Integer.parseInt(m.group(1)); return; }
        m = HGT.matcher(s);
        if (m.find() && rx != Integer.MIN_VALUE) {
            int h = Integer.parseInt(m.group(1));
            if (rx == lastX && ry == lastY && h == lastH) return;     // same spot read twice in a row
            lastX = rx; lastY = ry; lastH = h;
            maybeSnapshot();
            write(rx, ry, h, rd);
        }
    }

    private static void write(int x, int y, int h, int d) {
        try {
            if (!DIR.exists()) DIR.mkdirs();
            File f = new File(DIR, "readings_" + new SimpleDateFormat("yyyy-MM-dd").format(new Date()) + ".csv");
            boolean head = !f.exists();
            try (PrintWriter out = new PrintWriter(new OutputStreamWriter(new FileOutputStream(f, true), StandardCharsets.UTF_8))) {
                if (head) out.println("x,y,height,dirt,time,track,where,tile");
                boolean cave = d == Integer.MIN_VALUE || inCave;   // no "Dirt above rock" line: the reading is a cave floor
                if (cave) snapshotCave();
                Byte tb = (cave ? CTYPE : TYPE).get(key(x, y));    // the type of tile x,y (the tile south-east of the corner read)
                Tiles.Tile tt = tb == null ? null : Tiles.getTile(tb);
                out.printf("%d,%d,%d,%s,%s,%s,%s,%s%n", x, y, h, d == Integer.MIN_VALUE ? "" : String.valueOf(d),
                        new SimpleDateFormat("HH:mm:ss").format(new Date()), track.isEmpty() ? "" : "\"" + track.replace("\"", "") + "\"", cave ? "cave" : "surface", tt == null ? "" : tt.name());
            }
            saved++;
            Short c = HEIGHT.get(key(x, y));   // the client's own corner height there, to check units against the reading
            log("reading " + saved + " saved: " + x + "," + y + " height " + h + (d == Integer.MIN_VALUE ? " (cave floor)" : " dirt " + d)
                    + (c != null ? " (client terrain says " + c + ")" : ""));
        } catch (IOException e) { log("could not save the reading: " + e.getMessage()); }
    }

    // ---------------------------------------------------------------- console: roadplanner ... / rp ...
    /** a whole console line from the mod loader's console support */
    public static boolean consoleLine(String line) {
        if (line == null) return false;
        String[] args = line.trim().split("\\s+");
        if (args.length == 0 || !isCmd(args[0])) return false;
        return command(args[0], args);
    }

    /** "roadplanner" or the short "rp" */
    static boolean isCmd(String c) { return c != null && (c.equalsIgnoreCase("roadplanner") || c.equalsIgnoreCase("rp")); }

    public static boolean command(String cmd, String[] args) {
        if (!isCmd(cmd)) return false;
        String sub = args.length > 1 ? args[1].toLowerCase() : "help";
        try {
            switch (sub) {
                case "export": {
                    String a = args.length > 2 ? args[2] : "64";
                    String name = args.length > 3 ? args[3] : null;
                    if (a.equalsIgnoreCase("all")) {
                        snapshot(SAFE);
                        if (HEIGHT.isEmpty()) { log("nothing recorded yet"); return true; }
                        if (maxX - minX > 2048 || maxY - minY > 2048) { log("the recorded area is over 2048 tiles across: use 'rp export <radius>' or 'rp clear'"); return true; }
                        log("saved " + export(minX, minY, maxX, maxY, name));
                    } else {
                        int r = Math.max(4, Math.min(1024, Integer.parseInt(a)));
                        snapshot(SAFE);
                        int px = world.getPlayer().getPos().getTileX(), py = world.getPlayer().getPos().getTileY();
                        log("saved " + export(px - r, py - r, px + r, py + r, name));
                    }
                    return true;
                }
                case "readings": {
                    if (args.length > 2) record = args[2].equalsIgnoreCase("on");
                    log("recording readings is " + (record ? "on" : "off") + " (" + DIR + "\\readings_<date>.csv)");
                    return true;
                }
                case "record": {
                    if (args.length > 2) { remember = args[2].equalsIgnoreCase("on"); saveSettings(); }
                    log("remembering terrain, buildings and trees as you travel is " + (remember ? "on" : "off") + (remember ? "" : " (autosave pauses too)"));
                    return true;
                }
                case "autosave": {
                    if (args.length > 2) {
                        if (args[2].equalsIgnoreCase("off") || args[2].equals("0")) autosave = 0;
                        else if (args[2].equalsIgnoreCase("on")) autosave = autosave > 0 ? autosave : lastAutosave;
                        else autosave = Math.max(10, Math.min(500, Integer.parseInt(args[2])));
                        if (autosave > 0) lastAutosave = autosave;
                        saveX = Integer.MIN_VALUE; saveSettings();
                    }
                    log(autosave > 0 ? "autosave: the " + (2 * SAFE - 3) + " x " + (2 * SAFE - 3) + " tiles around you are saved every " + autosave + " tiles you move, to " + (saveDir != null ? saveDir : new File(DIR, "autosave")) + (remember ? "" : " (paused: rp record is off)") : "autosave is off");
                    return true;
                }
                case "track": {
                    StringBuilder sb = new StringBuilder(); for (int i = 2; i < args.length; i++) sb.append(i > 2 ? " " : "").append(args[i]);
                    track = sb.toString(); log(track.isEmpty() ? "readings go in without a track name" : "next readings go in track \"" + track + "\"");
                    return true;
                }
                case "clear": { synchronized (RoadPlanner.class) { HEIGHT.clear(); TYPE.clear(); CFLOOR.clear(); CTYPE.clear(); OBJ.clear(); objX = Integer.MIN_VALUE; minX = minY = Integer.MAX_VALUE; maxX = maxY = Integer.MIN_VALUE; } log("terrain memory cleared"); return true; }
                case "status": {
                    snapshot(SAFE);
                    log(HEIGHT.size() + " corners remembered, " + OBJ.size() + " tiles with buildings or trees, " + CFLOOR.size() + " cave tiles" + (HEIGHT.isEmpty() ? "" : ", x " + minX + "-" + maxX + ", y " + minY + "-" + maxY)
                            + "; record " + (remember ? "on" : "off") + ", autosave " + (autosave > 0 ? "every " + autosave + " tiles (" + saveSeq + " files this session)" : "off")
                            + "; readings " + (record ? "on" : "off") + ", " + saved + " saved this session" + (track.isEmpty() ? "" : ", track \"" + track + "\"") + "; files go to " + DIR);
                    return true;
                }
                default:
                    log("roadplanner (or rp for short):");
                    log("rp export <radius> [name]  - .MAP of the area around you (e.g. rp export 40 roadplan)");
                    log("rp export all [name]       - .MAP of everything remembered since you logged in");
                    log("rp record on|off           - remember terrain, buildings and trees as you travel (on)");
                    log("rp autosave <tiles>|off    - save the area around you each <tiles> you move (40)");
                    log("rp readings on|off         - save your coordinates/dirt/height readings to a CSV (on)");
                    log("rp track <name>            - name the track the next readings go in");
                    log("rp status | rp clear");
                    log("tip: bind a key to your reading command, e.g.  bind g \"say /gps\"");
                    return true;
            }
        } catch (Throwable e) { log("roadplanner: " + e); return true; }
    }

    /** start-up notes, written to WurmLauncher/RoadPlanner/roadplanner.log (the game's log isn't open yet at start-up) */
    // ---------------------------------------------------------------- for the settings window
    public static boolean uiRecord() { return remember; }
    public static boolean uiAutosaveOn() { return autosave > 0; }
    public static int uiAutosaveTiles() { return autosave > 0 ? autosave : lastAutosave; }
    public static boolean uiReadings() { return record; }
    public static String uiTrack() { return track; }
    public static String uiLastMessage() { return lastMessage; }
    public static synchronized String uiMemory() {
        if (HEIGHT.isEmpty()) return "Nothing remembered yet";
        return String.format("Remembered: %,d corners, %,d with buildings or trees, x %d-%d, y %d-%d%s",
                HEIGHT.size(), OBJ.size(), minX, maxX, minY, maxY, saveSeq > 0 ? ", " + saveSeq + " autosaves" : "");
    }
    public static void uiCommand(String line) { consoleLine(line); }

    public static synchronized void diag(String s) {
        try {
            if (!DIR.exists()) DIR.mkdirs();
            try (PrintWriter out = new PrintWriter(new OutputStreamWriter(new FileOutputStream(new File(DIR, "roadplanner.log"), true), StandardCharsets.UTF_8))) {
                out.println(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()) + "  " + s);
            }
        } catch (Throwable e) { /* nowhere to write */ }
        System.out.println("[roadplanner] " + s);
    }

    private static volatile String lastMessage = "";

    private static void log(String s) {
        lastMessage = s;
        try { if (hud != null) hud.consoleOutput("[roadplanner] " + s); else System.out.println("[roadplanner] " + s); }
        catch (Throwable e) { System.out.println("[roadplanner] " + s); }
    }
}
