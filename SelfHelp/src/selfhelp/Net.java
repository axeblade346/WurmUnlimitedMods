/*
 * Self Help - a client mod for Wurm Unlimited, by Axeblade (axeblade346 on the Sklotopolis forums).
 */
package selfhelp;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManagerFactory;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.util.logging.Level;

/**
 * Web downloads for the mod only. The game's Java (1.8.0_172) has none of Google Trust Services' root
 * certificates, so the mod carries them (and Let's Encrypt's) in its jar and trusts them for its own
 * connections, together with the game's own list. The game's other connections are not changed.
 */
final class Net {

    private Net() { }

    private static final String[] ROOTS = {"GTS_Root_R1", "GTS_Root_R3", "GTS_Root_R4", "ISRG_Root_X1", "ISRG_Root_X2"};
    private static final String AGENT = "SelfHelp-WU-client-mod/" + SelfHelpMod.VERSION;
    private static SSLSocketFactory factory;

    private static synchronized SSLSocketFactory factory() {
        if (factory != null) return factory;
        try {
            KeyStore ks = KeyStore.getInstance(KeyStore.getDefaultType());
            File cacerts = new File(System.getProperty("java.home"), "lib/security/cacerts");
            if (cacerts.isFile()) {
                try (InputStream in = new FileInputStream(cacerts)) { ks.load(in, null); }
            } else {
                ks.load(null, null);
            }
            CertificateFactory cf = CertificateFactory.getInstance("X.509");
            for (String r : ROOTS) {
                try (InputStream in = Net.class.getResourceAsStream("/selfhelp/roots/" + r + ".pem")) {
                    if (in == null) continue;
                    Certificate c = cf.generateCertificate(in);
                    ks.setCertificateEntry("selfhelp-" + r.toLowerCase(), c);
                }
            }
            TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tmf.init(ks);
            SSLContext ctx = SSLContext.getInstance("TLSv1.2");
            ctx.init(null, tmf.getTrustManagers(), null);
            factory = ctx.getSocketFactory();
        } catch (Exception e) {
            SelfHelpMod.logger.log(Level.WARNING, "Could not set up the mod's certificates; using the game's own", e);
            factory = HttpsURLConnection.getDefaultSSLSocketFactory();
        }
        return factory;
    }

    /** GET a web page as text (UTF-8); follows up to 5 redirects. Throws with a short reason on failure. */
    static String get(String address) throws IOException {
        String at = address;
        for (int hop = 0; hop < 6; hop++) {
            HttpURLConnection c = (HttpURLConnection) new URL(at).openConnection();
            if (c instanceof HttpsURLConnection) ((HttpsURLConnection) c).setSSLSocketFactory(factory());
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(10000);
            c.setReadTimeout(15000);
            c.setRequestProperty("User-Agent", AGENT);
            int code = c.getResponseCode();
            if (code >= 300 && code < 400 && c.getHeaderField("Location") != null) {
                at = new URL(new URL(at), c.getHeaderField("Location")).toString();
                c.disconnect();
                continue;
            }
            if (code != 200) {
                c.disconnect();
                throw new IOException("the web site answered " + code);
            }
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] b = new byte[16384];
                int n;
                while ((n = in.read(b)) > 0) {
                    out.write(b, 0, n);
                    if (out.size() > 8 * 1024 * 1024) throw new IOException("the file is over 8 MB");
                }
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            } finally {
                c.disconnect();
            }
        }
        throw new IOException("too many redirects");
    }
}
