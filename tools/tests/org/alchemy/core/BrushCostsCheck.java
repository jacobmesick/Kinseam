package org.alchemy.core;

import java.io.File;
import java.nio.file.Files;

/** Kept brush scores: saved to Costs.properties, read back, and stale once the brush is edited */
public class BrushCostsCheck {

    static int bad;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            bad++;
        }
    }

    public static void main(String[] args) throws Exception {
        File dir = Files.createTempDirectory("brushes").toFile();
        System.setProperty("kinseam.brushesDir", dir.getPath());
        AlcRecipe r = AlcRecipe.parse("name = Heavy One\nlayer = dots\nL1.size = 30\n");
        AlcRecipes.save(r);
        AlcModule lab = new AlcModule() {
        };
        lab.setName("Brush Lab");
        AlcBrushEntries.Entry e = new AlcBrushEntries.Entry(lab, "Heavy One");
        AlcCostProbe.Result res = new AlcCostProbe.Result();
        res.measured = true;
        res.units = 1e6f;
        res.shapes = 10;
        res.settle = Float.POSITIVE_INFINITY;
        res.causes.add(new AlcCostProbe.Part("Layer 1 Dots: about 4000 points", "raise Spacing", 0.8f, false));
        need(AlcBrushCosts.level(e) == null, "a brush never measured has no kept level");
        AlcBrushCosts.remember(e, res);
        need("Very heavy".equals(AlcBrushCosts.level(e)), "the level is kept: " + AlcBrushCosts.level(e));
        need(AlcBrushCosts.firstCause(e) != null && AlcBrushCosts.firstCause(e).contains("raise Spacing"), "with its biggest cause and fix");
        need(new File(dir, "Costs.properties").isFile(), "kept in Brushes/Costs.properties");
        need(AlcBrushCosts.colour("Very heavy") == AlcTheme.CINNABAR && AlcBrushCosts.colour("Not measured") == null, "the dot's colours");
        // a score kept by an older version of the scoring is measured again
        java.util.Properties old = new java.util.Properties();
        old.load(new java.io.FileInputStream(new File(dir, "Costs.properties")));
        String now = old.getProperty("Heavy One.settings");
        need(now.startsWith(AlcBrushCosts.MODEL + "-"), "a kept score names the scoring it was made with: " + now);
        AlcBrushCosts.forget();
        old.setProperty("Heavy One.settings", now.substring(now.indexOf('-') + 1));   // as 2026.12.21.17 kept it
        old.store(new java.io.FileOutputStream(new File(dir, "Costs.properties")), null);
        need(AlcBrushCosts.level(e) == null, "a score from the old scoring is measured again");
        AlcBrushCosts.remember(e, res);
        Thread.sleep(2100);   // (the fingerprint is worked out at most every 2 s)
        AlcRecipes.save(AlcRecipe.parse("name = Heavy One\nlayer = dots\nL1.size = 8\n"));
        need(AlcBrushCosts.level(e) == null, "after an edit the kept score is stale: measure again");
        // the table: one row per brush, a quoted name, "never" for a stroke that keeps moving
        AlcBrushCosts.lastAll = java.util.Arrays.asList(new AlcBrushEntries.Entry(lab, "Say \"hi\", world"));
        AlcBrushCosts.lastResults = new AlcCostProbe.Result[]{res};
        String[] lines = AlcBrushCosts.csv().split("\n");
        need(lines.length == 2 && lines[0].startsWith("brush,level,"), "the table has a header and one row");
        need(lines[1].startsWith("\"Say \"\"hi\"\", world\",\"Very heavy\",") && lines[1].contains(",never,")
                && lines[1].contains("raise Spacing"), "the row: " + lines[1]);
        System.out.println(bad == 0 ? "BrushCostsCheck OK" : "BrushCostsCheck FAILED " + bad);
        System.exit(bad == 0 ? 0 : 1);
    }
}
