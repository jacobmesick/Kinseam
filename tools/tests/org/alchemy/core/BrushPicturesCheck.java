package org.alchemy.core;

import java.io.File;

/** Brush pictures: where they are kept, and that they follow a brush's or a variation's rename and delete */
public class BrushPicturesCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static void touch(File f) throws Exception {
        f.getParentFile().mkdirs();
        java.nio.file.Files.write(f.toPath(), new byte[]{1});
    }

    public static void main(String[] args) throws Exception {
        File dir = java.nio.file.Files.createTempDirectory("pictures").toFile();
        System.setProperty("kinseam.brushesDir", dir.getPath());
        File base = AlcBrushPictures.file("Ink Wash", ""), calm = AlcBrushPictures.file("Ink Wash", "Calm");
        need(base.getParentFile().equals(new File(dir, "Pictures")), "pictures live in Brushes/Pictures: " + base);
        need(base.getName().equals("Ink Wash.png") && calm.getName().equals("Ink Wash [Calm].png"),
                "one per brush, one per variation: " + base.getName() + ", " + calm.getName());
        need(!AlcBrushPictures.has("Ink Wash", ""), "no picture yet");
        touch(base);
        touch(calm);
        need(AlcBrushPictures.has("Ink Wash", "") && AlcBrushPictures.has("Ink Wash", "Calm"), "has() sees them");
        AlcBrushPictures.renamed("Ink Wash", "Calm", "Still");
        need(!calm.isFile() && AlcBrushPictures.file("Ink Wash", "Still").isFile(), "renaming a variation moves its picture");
        AlcBrushPictures.deleted("Ink Wash", "Still");
        need(!AlcBrushPictures.file("Ink Wash", "Still").isFile() && base.isFile(), "deleting a variation deletes only its picture");
        touch(AlcBrushPictures.file("Ink Wash", "Up"));
        AlcBrushPictures.deleted("Ink Wash", null);
        need(!base.isFile() && !AlcBrushPictures.file("Ink Wash", "Up").isFile(), "deleting the brush deletes all its pictures");
        touch(AlcBrushPictures.file("Ink", ""));
        touch(AlcBrushPictures.file("Ink Wash", ""));
        AlcBrushPictures.deleted("Ink", null);
        need(AlcBrushPictures.file("Ink Wash", "").isFile(), "a brush whose name starts the same keeps its pictures");

        // cost: each Brush Lab brush is measured on its own
        need(!AlcBrushCost.recipeKey("Ink Wash").equals(AlcBrushCost.recipeKey("Swath")), "each Lab brush has its own cost");
        need(AlcBrushCost.recipeLevel("Never Drawn") < 0, "a Lab brush not drawn yet has no cost reading");
        System.out.println(fails == 0 ? "BrushPicturesCheck OK" : "BrushPicturesCheck FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
