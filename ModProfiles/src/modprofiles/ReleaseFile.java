package modprofiles;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * [Mod Profiles] The settings file as a SkloGraphics release ships it, kept as
 *   mods\modprofiles\release\skloGraphics-<version>.properties
 *
 * Why: when SkloGraphics updates itself it only adds settings that are switched on in the release. Nearly all of its
 * settings are shipped as "#name=value" lines, and those never reach mods\skloGraphics.properties. The release's own
 * file is only there for a moment, in mods/skloGraphics/update/staging, so it is copied when the game closes for the
 * update (the installer can't go on before the game has closed: the game holds SkloGraphics.jar).
 *
 * Only java.* here: this class is used before the mods are set up, when no game class may be loaded.
 */
final class ReleaseFile {
    static final String MOD = "skloGraphics";
    static final File MOD_DIR = new File("mods", MOD);
    static final File JAR = new File(MOD_DIR, "SkloGraphics.jar");
    static final File STAGING = new File(new File(MOD_DIR, "update"), "staging");
    static final File DIR = new File(new File("mods", "modprofiles"), "release");
    private static boolean watching;

    private ReleaseFile() {
    }

    /** from now on a downloaded update's settings file is kept when the game closes */
    static synchronized void watch() {
        if (watching) return;
        watching = true;
        try {
            capture();
            Runtime.getRuntime().addShutdownHook(new Thread(ReleaseFile::capture, "ModProfiles-ReleaseSettings"));
        } catch (Throwable t) {
            Logger.getLogger("ModProfiles").log(Level.WARNING, "[ModProfiles] can't watch for SkloGraphics updates", t);
        }
    }

    static void capture() {
        try {
            File props = new File(STAGING, MOD + ".properties"), jar = new File(STAGING, "SkloGraphics.jar");
            if (!props.isFile() || !jar.isFile()) return;
            String v = version(jar);
            if (v.isEmpty()) return;
            byte[] b = Files.readAllBytes(props.toPath());
            if (!new String(b, StandardCharsets.ISO_8859_1).contains("classname=")) return;
            File to = file(v);
            if (to.isFile() && java.util.Arrays.equals(b, Files.readAllBytes(to.toPath()))) return;
            DIR.mkdirs();
            File tmp = File.createTempFile(MOD, ".part", DIR);
            try {
                Files.write(tmp.toPath(), b);
                Files.move(tmp.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(tmp.toPath());
            }
        } catch (Throwable t) {
            Logger.getLogger("ModProfiles").log(Level.WARNING, "[ModProfiles] could not keep the settings file of the SkloGraphics update", t);
        }
    }

    static File file(String version) {
        return new File(DIR, MOD + "-" + version + ".properties");
    }

    /** the version in a SkloGraphics.jar, "" if it can't be read */
    static String version(File jar) {
        if (!jar.isFile()) return "";
        try (ZipFile z = new ZipFile(jar)) {
            ZipEntry e = z.getEntry("skloGraphics/version.properties");
            if (e == null) return "";
            Properties p = new Properties();
            try (InputStream in = z.getInputStream(e)) {
                p.load(in);
            }
            String v = p.getProperty("version", "").trim();
            return v.matches("[0-9A-Za-z][0-9A-Za-z._-]*") ? v : "";
        } catch (IOException | RuntimeException e) {
            return "";
        }
    }
}
