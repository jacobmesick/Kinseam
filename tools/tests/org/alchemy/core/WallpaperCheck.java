/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  GPL v3 or later, like Kinseam.
 */
package org.alchemy.core;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Map;
import java.util.TreeMap;
import javax.swing.SwingUtilities;

/**
 * File > Add to Wallpaper Engine, from a Kinseam with a drawing on its canvas to the folder in a pretend Steam.
 * In a Kinseam folder nobody is using: java -Dkinseam.steamDir=<empty folder> -cp <classes>:Kinseam.jar
 * org.alchemy.core.WallpaperCheck drawing.svg [signature.png]
 * (tools/tests/wallpaper.sh). Without a drawing it only checks how Wallpaper Engine's folder is found.
 */
public final class WallpaperCheck {

    static int fails;

    static void ok(boolean b, String what) {
        System.out.println((b ? "ok   " : "FAIL ") + what);
        fails += b ? 0 : 1;
    }

    static Map<String, String> files() throws Exception {
        final Map<String, String> m = new TreeMap<String, String>();
        try (java.util.stream.Stream<java.nio.file.Path> s = Files.walk(new File(".").toPath())) {
            for (Object o : s.toArray()) {
                File f = ((java.nio.file.Path) o).toFile();
                if (f.isFile() && !f.getName().matches("(kinseam-(perf|stalls)|canvas-last|Costs\\.properties).*")) {   // the open Kinseam's own reports, autosave and brush costs
                    m.put(f.getPath(), f.length() + " " + f.lastModified());
                }
            }
        }
        return m;
    }

    static String read(File f) throws Exception {
        return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
    }

    static boolean await(int seconds) throws Exception {
        for (int i = 0; i < seconds * 2; i++) {
            if (AlcWallpaper.last != null && AlcWallpaper.progress == null) {
                return true;
            }
            Thread.sleep(500);
        }
        return false;
    }

    public static void main(String[] a) throws Exception {
        boolean quick = a.length == 0;   // no drawing: only what takes no Kinseam. tools/tests/wallpaper.sh does it all
        if (quick) {
            System.setProperty("kinseam.steamDir", Files.createTempDirectory("kinseam-steam").toString());
        }
        File steam = new File(System.getProperty("kinseam.steamDir"));
        ok(AlcWallpaper.libraries("\"0\"\n{\n\t\"path\"\t\t\"C:\\\\Program Files (x86)\\\\Steam\"\n}\n\"1\"\n{\"path\" \"D:\\\\Games\"}").toString()
                .equals("[C:\\Program Files (x86)\\Steam, D:\\Games]"), "Steam's list of folders is read");
        ok(AlcWallpaper.projects() == null, "no Wallpaper Engine, no folder");
        new File(steam, "two/steamapps/common/wallpaper_engine/projects").mkdirs();
        new File(steam, "steamapps").mkdirs();
        Files.write(new File(steam, "steamapps/libraryfolders.vdf").toPath(), ("\"path\" \"" + new File(steam, "two").getPath() + "\"").getBytes("UTF-8"));
        final File we = AlcWallpaper.projects();
        ok(we != null && we.getPath().replace('\\', '/').endsWith("two/steamapps/common/wallpaper_engine/projects/myprojects"), "found on another drive of Steam's");
        ok(AlcWallpaper.helpers(2) == 1 && AlcWallpaper.helpers(8) == 1 && AlcWallpaper.helpers(24) == 3, "few helpers on a small computer");

        if (quick) {
            System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
            System.exit(fails == 0 ? 0 : 1);
        }
        Alchemy.main(new String[0]);
        Thread.sleep(6000);
        final AlcLivingDrawing d = AlcLiving.read(new File(a[0]));
        SwingUtilities.invokeAndWait(new Runnable() {
            public void run() {
                Alchemy.canvas.clear();   // (a canvas kept from last time)
                AlcLiving.get().play(d, true, "test");
            }
        });
        int shapes = -1;
        for (int i = 0; i < 30 && shapes != Alchemy.canvas.shapes.size(); i++) {
            shapes = Alchemy.canvas.shapes.size();   // (a big drawing lands over several frames)
            Thread.sleep(4000);
        }
        final File sign = a.length > 1 ? new File(a[1]) : null;
        final String title = "L\u00f6we \"\u9f8d\" <1/2>";
        Map<String, String> before = files();
        for (int i = 0; i < 2; i++) {
            final boolean stop = i == 0;
            AlcWallpaper.last = null;
            long t0 = System.currentTimeMillis();
            SwingUtilities.invokeAndWait(new Runnable() {
                public void run() {
                    AlcWallpaper.start(null, title, .45, sign, we, true);
                }
            });
            if (stop) {
                Thread.sleep(5000);
                ok(AlcWallpaper.progress != null, "the menu says it is being made: " + AlcWallpaper.progress);
                AlcWallpaper.cancel();
                ok(await(30) && "stopped".equals(AlcWallpaper.last), "stopped when asked: " + AlcWallpaper.last);
                ok(we.list() == null || we.list().length == 0, "and nothing is left in Wallpaper Engine");
                continue;
            }
            ok(await(3000), "made in " + (System.currentTimeMillis() - t0) / 1000 + " s: " + AlcWallpaper.last);
        }
        File out = new File(we, "Kinseam L\u00f6we _\u9f8d_ _1_2_");
        ok(out.isDirectory() && out.list().length == 3, "a folder of three files: " + (we.list() == null ? "none" : java.util.Arrays.toString(we.list())));
        String page = read(new File(out, "index.html")), project = read(new File(out, "project.json"));
        ok(project.contains("\"title\" : \"Kinseam - L\\u00f6we \\\"\\u9f8d\\\" \\u003c1/2\\u003e\""), "its title, quotes and all");
        ok(page.contains("window.KINSEAM={\"title\":\"L\\u00f6we") && !page.contains("src=\"data.js\"") && !page.contains("src=\"viewer.js\"") && !page.contains("src=\"kinseam.svg\""), "one page with everything in it");
        ok(sign == null ? !page.contains("<img id=\"signature\"") : page.contains("id=\"signature\" src=\"data:image/png"), sign == null ? "no signature" : "the signature is in it");
        ok(!page.contains("recipe") && !page.contains("pen="), "no brush and no pen in it");
        java.awt.image.BufferedImage p = javax.imageio.ImageIO.read(new File(out, "preview.jpg"));
        ok(p.getWidth() == 512 && p.getHeight() == 512, "a square picture");
        ok(AlcWallpaper.fresh(we, title).getName().endsWith(" 2"), "the next one gets a folder of its own");
        ok(Alchemy.canvas.shapes.size() == shapes, "the canvas is as it was (" + shapes + " shapes)");
        Map<String, String> after = files();
        ok(after.equals(before), "the helpers wrote nothing in Kinseam's folder");
        if (!after.equals(before)) {
            for (String k : after.keySet()) {
                if (!after.get(k).equals(before.get(k))) {
                    System.out.println("     " + k);
                }
            }
        }
        System.out.println(fails == 0 ? "WALLPAPER PASS" : "WALLPAPER FAIL " + fails);
        Runtime.getRuntime().halt(fails == 0 ? 0 : 1);
    }
}
