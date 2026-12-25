// needs module: brushLab
package org.alchemy.core;

/** Kinseam: a brush's own Fill settings (Angle, Rows, Gap, Outline, Steps) on the Brush Lab's Path page */
public class LabFillCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static String shown(AlcBrushLabWindow w) {
        String s = "";
        for (String k : AlcRecipe.FILL_KEYS) {
            s += w.hasFill(k) ? k + " " : "";
        }
        return s.trim();
    }

    static void test() throws Exception {
        AlcRecipe r = AlcRecipe.parse("name = Fill Lab\nlayer = lines\n");
        AlcRecipes.save(r);
        AlcBrushLabWindow w = AlcBrushLabWindow.forTest();
        w.load("Fill Lab");
        w.selectItem("Path");
        String plain = w.working().write();
        need("angle rows gap outline steps".equals(shown(w)), "(toolbar): all five can be set: " + shown(w));
        need(w.working().toolbar.isEmpty() && !plain.contains("toolbar."), "none is set by itself");
        w.ownFill("angle", true);
        need(w.working().toolbar.get("angle") == 0f && w.working().write().contains("toolbar.angle = 0"), "ticked, it is the brush's own, and saved with it");
        w.fillValue("angle", 45);
        w.ownFill("rows", true);
        w.fillValue("rows", 999);
        need(w.working().toolbar.get("angle") == 45f && w.working().toolbar.get("rows") == 120f, "a number too big stops at the top: " + w.working().toolbar);
        need(AlcRecipes.forDrawing().toolbar.get("angle") == 45f, "the next stroke has it before saving");
        w.fillValue("gap", 9);
        need(!w.working().toolbar.containsKey("gap"), "one that isn't ticked stays the toolbar's");
        w.ownFill("outline", true);
        need(w.working().toolbar.get("outline") == 1f, "Outline ticked is on");
        w.ownFill("angle", false);
        w.ownFill("rows", false);
        w.ownFill("outline", false);
        need(w.working().write().equals(plain), "unticked, the brush is as it was");
        w.choose("Fill", "loop");
        need("angle rows outline steps".equals(shown(w)), "a loop needs no Gap: " + shown(w));
        w.choose("Fill", "tap");
        need("angle rows gap steps".equals(shown(w)), "a tap has no Outline: " + shown(w));
        w.ownFill("gap", true);
        w.choose("Fill", "off");
        need("gap steps".equals(shown(w)), "off: Steps still counts for gradients, and one that is set can be seen: " + shown(w));
        w.choose("Fill", "loop");
        w.ownFill("gap", false);
        w.ownFill("rows", true);
        w.fillValue("rows", 30);
        w.save();
        w.newVariation("Fine");
        w.selectItem("Path");
        w.fillValue("rows", 8);
        need(w.hasDot("toolbar.rows") && w.working().toolbar.get("rows") == 8f, "changes it, with a dot");
        w.useBase("toolbar.rows");
        need(!w.hasDot("toolbar.rows") && w.working().toolbar.get("rows") == 30f, "and can go back to the base's");
        w.dispose();
        AlcRecipes.delete("Fill Lab");
    }

    /** the toolbar shows what the brush says, as it is changed, and gets its own values back */
    static void toolbar(AlcModule lab) throws Exception {
        AlcRecipes.save(AlcRecipe.parse("name = Rowy\nlayer = lines\n"));
        AlcRecipes.save(AlcRecipe.parse("name = Other\nlayer = lines\n"));
        AlcRecipes.setCurrent("Rowy");
        AlcPreviewSandbox box = AlcPreviewSandbox.create(lab, 640, 400);
        AlcSubSlider rows = (AlcSubSlider) GraphPinsCheck.get(box.module, "rowsSlider");
        rows.setValue(17);
        AlcBrushLabWindow w = AlcBrushLabWindow.forTest();
        w.load("Rowy");
        w.selectItem("Path");
        w.ownFill("rows", true);
        w.fillValue("rows", 40);
        AlcRecipes.changed();
        need(rows.getValue() == 40, "the toolbar's Rows follows the Lab: " + rows.getValue());
        w.fillValue("rows", 50);
        AlcRecipes.changed();
        need(rows.getValue() == 50, "and again: " + rows.getValue());
        rows.setValue(60);
        AlcRecipes.changed();
        need(rows.getValue() == 60, "moved on the toolbar it stays there: " + rows.getValue());
        w.ownFill("rows", false);
        AlcRecipes.changed();
        need(rows.getValue() == 17, "unticked, the toolbar has its own back: " + rows.getValue());
        w.dispose();
        box.dispose();
    }

    public static void main(String[] args) throws Exception {
        System.setProperty("kinseam.brushesDir", java.nio.file.Files.createTempDirectory("brushes").toFile().getPath());
        final AlcModule lab = ListShapesCheck.lab();
        javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                try {
                    test();
                    toolbar(lab);
                } catch (Exception ex) {
                    ex.printStackTrace();
                    fails++;
                }
            }
        });
        System.out.println(fails == 0 ? "LAB FILL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
