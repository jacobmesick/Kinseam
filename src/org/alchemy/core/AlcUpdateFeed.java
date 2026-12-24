/*
 *  This file is part of the Kinseam project, a fork of Alchemy (GPL v3 or later).
 */
package org.alchemy.core;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLConnection;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.alchemy.mcp.Json;

/**
 * Kinseam in-app updates from GitHub Releases: the latest release's version and notes, its update
 * zip (Kinseam.jar, modules/, lib/) and that zip's SHA-256. The download is checked against the
 * checksum before anything is unpacked, and only what Kinseam itself is made of is unpacked, into
 * the update folder, where Help > Install update and restart (AlcUpdater) takes over. No Swing here.
 */
final class AlcUpdateFeed {

    /** the project's releases (public: no login) */
    static final String FEED = "https://api.github.com/repos/jacobmesick/Kinseam/releases/latest";

    private AlcUpdateFeed() {
    }

    /** the feed to ask: GitHub, or a test's own (-Dkinseam.updateFeed) */
    static String feed() {
        String f = System.getProperty("kinseam.updateFeed");
        return f == null || f.isEmpty() ? FEED : f;
    }

    /** a release, as far as updating cares */
    static final class Release {
        String tag, version, notes = "", page, updateUrl, shaUrl, name;
    }

    /** the version Kinseam is running (its build stamp), or "" */
    static String current() {
        try {
            InputStream in = AlcUpdateFeed.class.getResourceAsStream("/org/alchemy/data/version.txt");
            if (in == null) {
                return "";
            }
            try {
                return new String(readAll(in, 4096), "UTF-8").trim();
            } finally {
                in.close();
            }
        } catch (IOException ex) {
            return "";
        }
    }

    /** the numbers of a version: v2026.12.21.32 -> 2026, 12, 21, 32 (a dev build's -commit is left off) */
    private static long[] parts(String v) {
        String s = v == null ? "" : v.trim();
        if (s.startsWith("v") || s.startsWith("V")) {
            s = s.substring(1);
        }
        int dash = s.indexOf('-');
        if (dash >= 0) {
            s = s.substring(0, dash);
        }
        String[] p = s.split("\\.");
        List<Long> out = new ArrayList<Long>();
        for (String x : p) {
            try {
                out.add(Long.parseLong(x.trim()));
            } catch (NumberFormatException ex) {
                break;
            }
        }
        long[] r = new long[out.size()];
        for (int i = 0; i < r.length; i++) {
            r[i] = out.get(i);
        }
        return r;
    }

    /** below 0: a is older than b; 0 the same; above 0 newer */
    static int compare(String a, String b) {
        long[] x = parts(a), y = parts(b);
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            long u = i < x.length ? x[i] : -1, w = i < y.length ? y[i] : -1;
            if (u != w) {
                return u < w ? -1 : 1;
            }
        }
        return 0;
    }

    /** the release is newer than what's running; a dev stamp (date-commit) is no release number, so it
     *  is always offered the latest (releases keep their first date, 2026.12.21.N, so by date a dev
     *  build would look newer than every release - what .40 to .42 shipped with) */
    static boolean newer(Release r, String current) {
        if (r == null || r.version == null) {
            return false;
        }
        if (current == null || current.indexOf('-') >= 0 || "dev".equals(current)) {
            return true;
        }
        return compare(r.version, current) > 0;
    }

    /** the release from GitHub's JSON; null for anything else (an error, a rate limit) */
    @SuppressWarnings("unchecked")
    static Release parse(String json) {
        Object o;
        try {
            o = Json.parse(json);
        } catch (RuntimeException ex) {
            return null;
        }
        if (!(o instanceof Map)) {
            return null;
        }
        Map<String, Object> m = (Map<String, Object>) o;
        Object tag = m.get("tag_name");
        if (!(tag instanceof String) || parts((String) tag).length == 0) {
            return null;
        }
        Release r = new Release();
        r.tag = (String) tag;
        r.version = r.tag.startsWith("v") || r.tag.startsWith("V") ? r.tag.substring(1) : r.tag;
        r.name = m.get("name") instanceof String ? (String) m.get("name") : "Kinseam " + r.version;
        r.notes = m.get("body") instanceof String ? ((String) m.get("body")).replace("\uFEFF", "").trim() : "";
        r.page = m.get("html_url") instanceof String ? (String) m.get("html_url") : null;
        Object assets = m.get("assets");
        if (assets instanceof List) {
            String zipName = "Kinseam-update-" + r.version + ".zip";
            for (Object a : (List<Object>) assets) {
                if (!(a instanceof Map)) {
                    continue;
                }
                Map<String, Object> am = (Map<String, Object>) a;
                Object n = am.get("name"), u = am.get("browser_download_url");
                if (!(n instanceof String) || !(u instanceof String)) {
                    continue;
                }
                if (n.equals(zipName)) {
                    r.updateUrl = (String) u;
                } else if (n.equals(zipName + ".sha256")) {
                    r.shaUrl = (String) u;
                }
            }
        }
        if (r.updateUrl == null || r.shaUrl == null) {
            r.updateUrl = null;   // no update zip (or no checksum for it): this one needs the full installer
            r.shaUrl = null;
        }
        return r;
    }

    /** a download Kinseam will take: https from GitHub (or the test feed's own host) */
    static boolean allowed(String url) {
        try {
            URI u = new URI(url);
            String host = u.getHost() == null ? "" : u.getHost().toLowerCase();
            String feed = System.getProperty("kinseam.updateFeed");
            if (feed != null && !feed.isEmpty()) {
                URI f = new URI(feed);
                if (f.getHost() != null && f.getHost().equalsIgnoreCase(host) && eq(f.getScheme(), u.getScheme())) {
                    return true;   // a test's own server
                }
            }
            return "https".equalsIgnoreCase(u.getScheme()) && (host.equals("github.com") || host.equals("api.github.com"));
        } catch (Exception ex) {
            return false;
        }
    }

    private static boolean eq(String a, String b) {
        return a != null && a.equalsIgnoreCase(b);
    }

    /** the latest release from the feed (throws when it can't be asked: no network, GitHub down) */
    static Release latest(String feedUrl) throws IOException {
        URLConnection c = open(feedUrl, "application/vnd.github+json");
        InputStream in = c.getInputStream();
        try {
            Release r = parse(new String(readAll(in, 1 << 20), "UTF-8"));
            if (r == null) {
                throw new IOException("GitHub didn't say which release is the latest");
            }
            return r;
        } finally {
            in.close();
        }
    }

    /**
     * Use the computer's own proxy settings (on Windows: Settings > Network > Proxy) for the update
     * check, unless Kinseam was started with its own java.net.useSystemProxies. Must run before
     * anything opens a network connection: Alchemy calls it first thing.
     */
    static void useSystemProxies() {
        if (System.getProperty("java.net.useSystemProxies") == null) {
            System.setProperty("java.net.useSystemProxies", "true");
        }
    }

    private static URLConnection open(String url) throws IOException {
        return open(url, null);
    }

    private static URLConnection open(String url, String accept) throws IOException {
        URLConnection c = new URL(url).openConnection();
        if (accept != null) {
            c.setRequestProperty("Accept", accept);
        }
        c.setConnectTimeout(8000);
        c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", "Kinseam-updater");
        if (c instanceof HttpURLConnection) {
            HttpURLConnection h = (HttpURLConnection) c;
            h.setInstanceFollowRedirects(true);   // GitHub hands downloads to its file hosts (https to https)
            int code = h.getResponseCode();
            if (code >= 400) {
                throw new IOException("the server answered " + code);
            }
        }
        return c;
    }

    /** the text of a small file at url (a .sha256) */
    static String text(String url) throws IOException {
        InputStream in = open(url).getInputStream();
        try {
            return new String(readAll(in, 4096), "UTF-8");
        } finally {
            in.close();
        }
    }

    /** the checksum in a .sha256 file (sha256sum's format, or the bare hex), lower case; "" if none */
    static String shaOf(String text) {
        String t = text == null ? "" : text.trim();
        int sp = 0;
        while (sp < t.length() && !Character.isWhitespace(t.charAt(sp))) {
            sp++;
        }
        String h = t.substring(0, sp).toLowerCase();
        return h.matches("[0-9a-f]{64}") ? h : "";
    }

    /** how far a download has got */
    interface Progress {
        /** false: stop */
        boolean at(long done, long total);
    }

    /**
     * Download url to the file `to` (via to.part), and keep it only if its SHA-256 is sha. A
     * mismatch, a cut-off download or a stop leaves nothing behind.
     */
    static File fetch(String url, File to, String sha, Progress p) throws IOException {
        File part = new File(to.getPath() + ".part");
        to.delete();
        part.delete();
        if (to.getParentFile() != null) {
            to.getParentFile().mkdirs();
        }
        try {
            URLConnection c = open(url);
            long total = c.getContentLengthLong();
            InputStream in = c.getInputStream();
            OutputStream out = new FileOutputStream(part);
            try {
                byte[] buf = new byte[1 << 16];
                long done = 0;
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    done += n;
                    if (p != null && !p.at(done, total)) {
                        throw new IOException("stopped");
                    }
                }
                if (total > 0 && done != total) {
                    throw new IOException("the download was cut off");
                }
            } finally {
                in.close();
                out.close();
            }
            String got = sha256(part);
            if (sha == null || !got.equals(sha.toLowerCase())) {
                throw new IOException("the download's checksum doesn't match: it was not installed");
            }
            if (!part.renameTo(to)) {
                throw new IOException("couldn't keep the download");
            }
            return to;
        } finally {
            part.delete();
        }
    }

    static String sha256(File f) throws IOException {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            InputStream in = new FileInputStream(f);
            try {
                byte[] buf = new byte[1 << 16];
                int n;
                while ((n = in.read(buf)) > 0) {
                    md.update(buf, 0, n);
                }
            } finally {
                in.close();
            }
            StringBuilder b = new StringBuilder();
            for (byte x : md.digest()) {
                b.append(String.format("%02x", x & 0xff));
            }
            return b.toString();
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IOException(ex);
        }
    }

    /** a zip entry Kinseam takes: Kinseam.jar, or something under modules/ or lib/, with no way out */
    static boolean wanted(String name) {
        if (name == null || name.isEmpty() || name.indexOf('\\') >= 0 || name.indexOf(':') >= 0 || name.startsWith("/")) {
            return false;
        }
        for (String seg : name.split("/")) {
            if (seg.equals("..") || seg.equals(".")) {
                return false;
            }
        }
        return name.equals("Kinseam.jar") || name.startsWith("modules/") || name.startsWith("lib/");
    }

    /**
     * Unpack an update zip into the update folder dir. Every entry is checked first: one that isn't
     * Kinseam's own (or tries to get out of the folder) refuses the whole zip before anything is
     * written. What an earlier update left there (Kinseam.jar, modules/, lib/) is cleared first;
     * backups and logs are kept. Returns the files unpacked.
     */
    static List<String> unpack(File zip, File dir) throws IOException {
        ZipFile z = new ZipFile(zip);
        try {
            List<ZipEntry> files = new ArrayList<ZipEntry>();
            for (java.util.Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements();) {
                ZipEntry en = e.nextElement();
                if (en.isDirectory()) {
                    if (!(en.getName().equals("modules/") || en.getName().equals("lib/") || wanted(en.getName().replaceAll("/$", "")))) {
                        throw new IOException("the update has something Kinseam won't install: " + en.getName());
                    }
                    continue;
                }
                if (!wanted(en.getName())) {
                    throw new IOException("the update has something Kinseam won't install: " + en.getName());
                }
                files.add(en);
            }
            dir.mkdirs();
            new File(dir, "Kinseam.jar").delete();
            clear(new File(dir, "modules"));
            clear(new File(dir, "lib"));
            String root = dir.getCanonicalPath() + File.separator;
            List<String> out = new ArrayList<String>();
            for (ZipEntry en : files) {
                File f = new File(dir, en.getName().replace('/', File.separatorChar));
                if (!f.getCanonicalPath().startsWith(root)) {
                    throw new IOException("the update has something Kinseam won't install: " + en.getName());
                }
                f.getParentFile().mkdirs();
                InputStream in = z.getInputStream(en);
                OutputStream o = new FileOutputStream(f);
                try {
                    byte[] buf = new byte[1 << 16];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        o.write(buf, 0, n);
                    }
                } finally {
                    in.close();
                    o.close();
                }
                out.add(en.getName());
            }
            return out;
        } finally {
            z.close();
        }
    }

    private static void clear(File d) {
        File[] fs = d.listFiles();
        if (fs != null) {
            for (File f : fs) {
                if (f.isDirectory()) {
                    clear(f);
                }
                f.delete();
            }
        }
        d.delete();
    }

    private static byte[] readAll(InputStream in, int max) throws IOException {
        java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            b.write(buf, 0, n);
            if (b.size() > max) {
                throw new IOException("too much");
            }
        }
        return b.toByteArray();
    }
}
