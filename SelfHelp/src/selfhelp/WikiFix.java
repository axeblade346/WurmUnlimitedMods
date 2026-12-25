/*
 * Self Help - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package selfhelp;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Wurmpedia look-ups with the right page names. The game sends names like "Item:Altar_gold" (crafting window:
 * "Item:" + name up to the first comma) to the wiki's search, and most of those pages do not exist. Order:
 * the sheet's Wiki names tab, the answers remembered in mods/selfhelp/wiki-cache.properties, then the wiki itself
 * is asked which of a few spellings exists (Large anvil, Gold altar, ...), redirects followed. Nothing found: the
 * wiki's search, with the cleaned-up name.
 */
public final class WikiFix {

    private WikiFix() { }

    private static final File CACHE = new File("mods/selfhelp/wiki-cache.properties");
    private static final Properties cache = new Properties();
    private static boolean cacheRead;

    /** from the game's showHelpFor and the Wiki search window: true = the mod opens the page instead */
    public static boolean intercept(String topic) {
        if (!Settings.enabled || !Settings.wikiFix || topic == null || topic.trim().isEmpty()) return false;
        resolve(topic, r -> open(r[1]));
        return true;
    }

    public static void open(String url) {
        try { com.wurmonline.client.util.Computer.openURL(url); }
        catch (Throwable t) { SelfHelp.say("Could not open the web page : " + url); }
    }

    /** "Item:Altar_gold" to "altar gold": the form the Wiki names tab is matched in */
    static String key(String s) {
        if (s == null) return "";
        s = s.trim().replaceFirst("(?i)^item:", "").replace('_', ' ');
        return Ascii.plain(s).toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    /** answers {title, url} on the game thread (a search address when nothing was found) */
    public static void resolve(String topic, Consumer<String[]> done) {
        String k = key(topic);
        if (k.isEmpty()) return;
        Sheet s = SelfHelp.sheet();
        String fixed = s == null ? null : s.wikiNames.get(k);
        if (fixed != null) {
            done.accept(fixed.startsWith("http") ? new String[]{k, fixed} : new String[]{fixed, pageUrl(fixed)});
            return;
        }
        readCache();
        String hit = cache.getProperty(k);
        if (hit != null) {
            done.accept(new String[]{hit, pageUrl(hit)});
            return;
        }
        Thread t = new Thread(() -> {
            String title = null;
            try {
                for (String c : candidates(k)) {
                    title = exists(c);
                    if (title != null) break;
                }
            } catch (Exception e) {
                SelfHelpMod.logger.info("Wiki check failed for " + k + " : " + e.getMessage());
            }
            final String found = title;
            if (found != null) {
                synchronized (cache) {
                    cache.setProperty(k, found);
                    saveCache();
                }
            }
            SelfHelp.later(() -> done.accept(found != null ? new String[]{found, pageUrl(found)} : new String[]{null, searchUrl(cap(k))}));
        }, "SelfHelp wiki");
        t.setDaemon(true);
        t.start();
    }

    /** a few spellings, most likely first */
    static List<String> candidates(String k) {
        List<String> c = new ArrayList<>();
        String base = k;
        int comma = base.indexOf(',');
        if (comma > 0) {
            String a = base.substring(0, comma).trim(), b = base.substring(comma + 1).trim();
            if (!b.isEmpty()) add(c, b + " " + a);
            base = a;
        }
        add(c, base);
        String[] w = base.split(" ");
        if (w.length >= 2) {
            StringBuilder last = new StringBuilder(w[w.length - 1]);
            for (int i = 0; i < w.length - 1; i++) last.append(' ').append(w[i]);
            add(c, last.toString());
            StringBuilder first = new StringBuilder();
            for (int i = 1; i < w.length; i++) first.append(w[i]).append(' ');
            add(c, first.append(w[0]).toString());
        }
        return c;
    }

    private static void add(List<String> c, String s) {
        s = cap(s.trim());
        if (!s.isEmpty() && !c.contains(s)) c.add(s);
    }

    static String cap(String s) { return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1); }

    private static final Pattern TITLE = Pattern.compile("\"title\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");

    /** the page's real title (after redirects), or null when the wiki has no such page */
    static String exists(String title) throws Exception {
        String url = Settings.wikiSite + "/api.php?action=query&format=json&redirects=1&titles=" + enc(title);
        String json = Net.get(url);
        int pages = json.indexOf("\"pages\"");
        if (pages < 0) return null;
        String p = json.substring(pages);
        if (p.contains("\"missing\"") || p.contains("\"invalid\"")) return null;
        Matcher m = TITLE.matcher(p);
        return m.find() ? unescape(m.group(1)) : null;
    }

    static String pageUrl(String title) {
        return Settings.wikiSite + "/index.php/" + enc(title.replace(' ', '_')).replace("%2F", "/").replace("%3A", ":");
    }

    static String searchUrl(String text) { return Settings.wikiSite + "/index.php?search=" + enc(text); }

    private static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8").replace("+", "%20"); } catch (Exception e) { return s; }
    }

    private static String unescape(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '\\' || i + 1 >= s.length()) { b.append(c); continue; }
            char n = s.charAt(++i);
            if (n == 'u' && i + 4 < s.length()) { b.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16)); i += 4; }
            else b.append(n == 'n' ? '\n' : n == 't' ? '\t' : n);
        }
        return b.toString();
    }

    private static void readCache() {
        synchronized (cache) {
            if (cacheRead) return;
            cacheRead = true;
            if (!CACHE.isFile()) return;
            try (InputStream in = new FileInputStream(CACHE)) { cache.load(in); } catch (Exception e) { /* start empty */ }
        }
    }

    private static void saveCache() {
        try {
            File d = CACHE.getParentFile();
            if (d != null && !d.isDirectory()) d.mkdirs();
            try (OutputStream out = new FileOutputStream(CACHE)) {
                cache.store(out, "Self Help: game name -> Wurmpedia page found for it. Delete this file to check them again.");
            }
        } catch (Exception e) {
            SelfHelpMod.logger.info("Could not save " + CACHE + " : " + e.getMessage());
        }
    }

    static void clearCache() {
        synchronized (cache) {
            cache.clear();
            cacheRead = true;
            if (CACHE.isFile()) CACHE.delete();
        }
    }
}
