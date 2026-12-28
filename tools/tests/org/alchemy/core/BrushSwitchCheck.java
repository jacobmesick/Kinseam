// needs module: brushLab
package org.alchemy.core;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import javax.swing.SwingUtilities;
import org.alchemy.create.BrushLab;

/**
 * Switching brushes stays quick: a hidden copy of the Brush Lab (a brush picture, a preview, a cost check)
 * that has closed no longer answers "the brush changed", and a brush file is read once, not at every switch.
 */
public class BrushSwitchCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static int listeners(Class<?> c) throws Exception {
        Field f = c.getDeclaredField("LISTENERS");
        f.setAccessible(true);
        return ((List<?>) f.get(null)).size();
    }

    /** ms a switch takes, the middle of several */
    static double switches(String a, String b) {
        double[] t = new double[21];
        for (int i = 0; i < t.length; i++) {
            long t0 = System.nanoTime();
            AlcRecipes.setCurrent(i % 2 == 0 ? a : b);
            t[i] = (System.nanoTime() - t0) / 1e6;
        }
        java.util.Arrays.sort(t);
        return t[t.length / 2];
    }

    static void write(File dir, String name, String width, long when) throws Exception {
        File f = new File(dir, name + ".brush");
        Files.write(f.toPath(), ("name = " + name + "\nlayer = ribbon\nL1.width = " + width + "\npins = L1.width\nvariation = Wide\n").getBytes(StandardCharsets.UTF_8));
        f.setLastModified(when);
    }

    public static void main(String[] a) throws Exception {
        File dir = Files.createTempDirectory("switch").toFile();
        System.setProperty("kinseam.brushesDir", dir.getPath());
        long old = System.currentTimeMillis() - 60000;
        for (int i = 0; i < 40; i++) {
            write(dir, "Mine " + i, "" + (4 + i), old);
        }
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                try {
                    test(dir, old);
                } catch (Throwable t) {
                    t.printStackTrace();
                    fails++;
                }
            }
        });
        System.out.println(fails == 0 ? "BRUSH SWITCH OK" : "BRUSH SWITCH FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }

    static void test(File dir, long old) throws Exception {
        if (Alchemy.preferences == null) {
            Alchemy.preferences = new AlcPreferences();
        }
        BrushLab lab = new BrushLab();
        int recipes = listeners(AlcRecipes.class);
        AlcPreviewSandbox open = AlcPreviewSandbox.create(lab, 320, 200);
        double before = switches("Mine 1", "Mine 2");
        for (int i = 0; i < 60; i++) {
            AlcPreviewSandbox.create(lab, 320, 200).dispose();
        }
        double after = switches("Mine 1", "Mine 2");
        System.out.printf("a switch with one Brush Lab: %.2f ms; after 60 hidden ones came and went: %.2f ms%n", before, after);
        need(listeners(AlcRecipes.class) <= recipes + 1, "closed copies no longer hear that the brush changed: " + listeners(AlcRecipes.class) + " listeners");
        open.dispose();
        need(listeners(AlcRecipes.class) == recipes, "none is left when the last closes");

        // files (their folder has been as it is for a while)
        dir.setLastModified(old);
        AlcRecipes.names();
        AlcRecipes.get("Mine 3");
        AlcRecipes.get("Mine 4");
        AlcRecipes.looks = 0;
        AlcRecipes.reads = 0;
        for (int i = 0; i < 10; i++) {
            AlcRecipes.setCurrent(i % 2 == 0 ? "Mine 3" : "Mine 4");
            AlcRecipes.variationNames("Mine 3");
            AlcRecipes.forDrawing();
        }
        need(AlcRecipes.reads == 0 && AlcRecipes.looks == 0, "ten switches between brushes already read touch no files: "
                + AlcRecipes.reads + " files and the folder " + AlcRecipes.looks + " times");
        AlcRecipe one = AlcRecipes.get("Mine 3");
        one.set("L1.width", 99);
        need(AlcRecipes.get("Mine 3").get("L1.width") == 7, "a copy that is changed leaves the brush as it is");

        for (String n : AlcRecipes.exampleNames()) {
            AlcRecipe k = AlcRecipes.get(n);
            if (!k.write().equals(AlcRecipes.get(n).copy().write()) || !k.write().equals(AlcRecipe.parse(k.write()).write())) {
                need(false, n + ": a copy is the same brush");
            }
        }

        // a file changed from outside, added or taken away is seen
        write(dir, "Mine 3", "50", old + 5000);
        need(AlcRecipes.get("Mine 3").get("L1.width") == 50, "a file changed outside Kinseam is read again");
        write(dir, "New one", "5", old);
        need(AlcRecipes.names().contains("New one") && AlcRecipes.get("New one") != null, "a file put in the folder is there");
        new File(dir, "New one.brush").delete();
        need(!AlcRecipes.names().contains("New one") && AlcRecipes.get("New one") == null, "one taken away is gone");
        AlcRecipe r = AlcRecipes.get("Mine 5");
        r.set("L1.width", 33);
        AlcRecipes.save(r);
        need(AlcRecipes.get("Mine 5").get("L1.width") == 33, "a saved brush is the new one at once");
        r.set("L1.width", 34);
        AlcRecipes.save(r);
        need(AlcRecipes.get("Mine 5").get("L1.width") == 34, "also saved twice within a moment");
        need(AlcRecipes.delete("Mine 5") && AlcRecipes.get("Mine 5") == null, "a deleted one is gone");
    }
}
