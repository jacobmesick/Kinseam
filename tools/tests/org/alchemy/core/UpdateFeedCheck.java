package org.alchemy.core;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** The in-app updater's feed logic (AlcUpdateFeed): versions, the release JSON, checksums, unpacking. Headless. */
public class UpdateFeedCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static File zip(File f, String... namesAndTexts) throws Exception {
        ZipOutputStream z = new ZipOutputStream(new FileOutputStream(f));
        for (int i = 0; i < namesAndTexts.length; i += 2) {
            z.putNextEntry(new ZipEntry(namesAndTexts[i]));
            z.write(namesAndTexts[i + 1].getBytes("UTF-8"));
            z.closeEntry();
        }
        z.close();
        return f;
    }

    static final String JSON = "{\"tag_name\": \"v2026.12.21.32\", \"name\": \"Kinseam 2026.12.21.32\", "
            + "\"html_url\": \"https://github.com/jacobmesick/Kinseam/releases/tag/v2026.12.21.32\", "
            + "\"body\": \"Driftwood got faster.\\n- still pieces cost nothing\", \"assets\": ["
            + "{\"name\": \"Kinseam-Setup-2026.12.21.32-exe.zip\", \"browser_download_url\": \"https://github.com/jacobmesick/Kinseam/releases/download/v2026.12.21.32/Kinseam-Setup-2026.12.21.32-exe.zip\"},"
            + "{\"name\": \"Kinseam-update-2026.12.21.32.zip\", \"browser_download_url\": \"https://github.com/jacobmesick/Kinseam/releases/download/v2026.12.21.32/Kinseam-update-2026.12.21.32.zip\"},"
            + "{\"name\": \"Kinseam-update-2026.12.21.32.zip.sha256\", \"browser_download_url\": \"https://github.com/jacobmesick/Kinseam/releases/download/v2026.12.21.32/Kinseam-update-2026.12.21.32.zip.sha256\"}]}";

    public static void main(String[] a) throws Exception {
        // versions
        need(AlcUpdateFeed.compare("2026.12.21.32", "2026.12.21.31") > 0, "2026.12.21.32 is newer than .31");
        need(AlcUpdateFeed.compare("2026.12.21.9", "2026.12.21.10") < 0, "numbers, not text: .9 is older than .10");
        need(AlcUpdateFeed.compare("v2026.12.21.32", "2026.12.21.32") == 0, "a leading v doesn't count");
        need(AlcUpdateFeed.compare("2026.12.23-abc123", "2026.12.21.32") > 0, "a dev build (date-commit) counts by its date");
        need(AlcUpdateFeed.compare("2026.12.21", "2026.12.21.1") < 0, "fewer parts: older");
        // the release
        AlcUpdateFeed.Release r = AlcUpdateFeed.parse(JSON);
        need(r != null && "2026.12.21.32".equals(r.version), "the release's version from its tag: " + (r == null ? null : r.version));
        need(r.notes.startsWith("Driftwood got faster.") && r.notes.contains("still pieces"), "its notes");
        need(r.updateUrl.endsWith("/Kinseam-update-2026.12.21.32.zip") && r.shaUrl.endsWith(".zip.sha256"), "the update zip and its checksum are found");
        need(r.page.contains("/releases/tag/"), "its page");
        need(AlcUpdateFeed.newer(r, "2026.12.21.31") && !AlcUpdateFeed.newer(r, "2026.12.21.32"),
                "offered to older versions, not the same one");
        // a dev stamp (date-commit) is not a release number: releases keep their first date
        // (2026.12.21.N), so a build stamped 2026.12.24-8b02cb3 would look newer than every release
        // and never be offered one (what .40-.42 shipped with); a dev-stamped Kinseam is offered the latest
        need(AlcUpdateFeed.newer(r, "2026.12.24-8b02cb3") && AlcUpdateFeed.newer(r, "2026.12.23-abc123"),
                "a dev-stamped build is offered the latest release, whatever its date");
        AlcUpdateFeed.Release plain = AlcUpdateFeed.parse(JSON.replace("Kinseam-update-", "Other-"));
        need(plain != null && plain.updateUrl == null, "a release with no update zip: needs the full installer");
        need(AlcUpdateFeed.parse("{\"message\": \"API rate limit exceeded\"}") == null && AlcUpdateFeed.parse("not json") == null,
                "a rate-limit answer or nonsense: no release");
        need(AlcUpdateFeed.allowed("https://github.com/jacobmesick/Kinseam/releases/download/x.zip")
                && !AlcUpdateFeed.allowed("http://github.com/x.zip") && !AlcUpdateFeed.allowed("https://example.com/x.zip"),
                "downloads only over https from GitHub");
        need(!AlcUpdateFeed.allowed("https://github.com.evil.example/x.zip") && !AlcUpdateFeed.allowed("https://evilgithub.com/x.zip"),
                "look-alike hosts are refused");
        // checksums
        File dir = Files.createTempDirectory("upd").toFile();
        File z = zip(new File(dir, "u.zip"), "Kinseam.jar", "JAR2", "modules/b.zip", "MOD", "lib/x.dll", "LIB");
        String sha = AlcUpdateFeed.sha256(z);
        need(sha.matches("[0-9a-f]{64}"), "SHA-256 in hex: " + sha);
        need(AlcUpdateFeed.shaOf(sha + "  Kinseam-update-2026.12.21.32.zip\n").equals(sha) && AlcUpdateFeed.shaOf(sha.toUpperCase()).equals(sha),
                "a .sha256 file's checksum is read (sha256sum format, any case)");
        // unpacking
        File up = new File(dir, "update");
        new File(up, "modules").mkdirs();
        Files.write(new File(up, "modules/stale.zip").toPath(), "OLD".getBytes());
        new File(up, "backups").mkdirs();
        Files.write(new File(up, "backups/keep.txt").toPath(), "KEEP".getBytes());
        List<String> got = AlcUpdateFeed.unpack(z, up);
        need(got.size() == 3 && new File(up, "Kinseam.jar").isFile() && new File(up, "lib/x.dll").isFile(), "unpacked into update/: " + got);
        need(!new File(up, "modules/stale.zip").exists(), "stale files from an earlier update are cleared first");
        need(new File(up, "backups/keep.txt").exists(), "but the backups are kept");
        for (String bad : new String[]{"../evil.txt", "modules/../../evil.txt", "/tmp/evil.txt", "C:\\evil.txt", "notes/x.txt"}) {
            File bz = zip(new File(dir, "bad.zip"), "Kinseam.jar", "OK", bad, "EVIL");
            File up2 = new File(dir, "update2");
            boolean refused = false;
            try {
                AlcUpdateFeed.unpack(bz, up2);
            } catch (Exception ex) {
                refused = true;
            }
            need(refused && !new File(up2, "Kinseam.jar").exists() && !new File(dir, "evil.txt").exists(),
                    "a zip with \"" + bad + "\" is refused before anything is written");
        }
        // a mismatching or cut-off download leaves things alone
        File target = new File(dir, "dl.zip");
        boolean threw = false;
        try {
            AlcUpdateFeed.fetch(z.toURI().toString(), target, "0000000000000000000000000000000000000000000000000000000000000000", null);
        } catch (Exception ex) {
            threw = ex.getMessage() != null && ex.getMessage().toLowerCase().contains("checksum");
        }
        need(threw && !target.exists(), "a download whose checksum doesn't match is refused and deleted");
        File ok = AlcUpdateFeed.fetch(z.toURI().toString(), target, sha, null);
        need(ok.isFile() && AlcUpdateFeed.sha256(ok).equals(sha), "a matching download is kept");
        boolean dead = false;
        try {
            AlcUpdateFeed.latest("http://127.0.0.1:9/nothing");
        } catch (Exception ex) {
            dead = true;
        }
        need(dead, "no network: an error the menu can show (start-up stays quiet)");
        com.sun.net.httpserver.HttpServer hs = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        final byte[] body = JSON.getBytes("UTF-8");
        final String[] accept = {null};
        hs.createContext("/latest", new com.sun.net.httpserver.HttpHandler() {

            public void handle(com.sun.net.httpserver.HttpExchange x) throws java.io.IOException {
                accept[0] = x.getRequestHeaders().getFirst("Accept");
                x.sendResponseHeaders(200, body.length);
                x.getResponseBody().write(body);
                x.close();
            }
        });
        hs.start();
        AlcUpdateFeed.Release live = null;
        try {
            live = AlcUpdateFeed.latest("http://127.0.0.1:" + hs.getAddress().getPort() + "/latest");
        } catch (Exception ex) {
            System.out.println("     " + ex);
        }
        hs.stop(0);
        need(live != null && "2026.12.21.32".equals(live.version), "a release is read from a feed over HTTP");
        need("application/vnd.github+json".equals(accept[0]), "and GitHub is asked for its JSON: " + accept[0]);
        System.out.println(fails == 0 ? "UPDATEFEED OK" : "UPDATEFEED FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
