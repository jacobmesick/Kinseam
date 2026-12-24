package org.alchemy.core;

/** Brush Lab with More closed: the key options, plus anything changed, wired or pinned; More shows the rest */
public class LabMoreCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) throws Exception {
        final java.io.File dir = java.nio.file.Files.createTempDirectory("brushes").toFile();
        System.setProperty("kinseam.brushesDir", dir.getPath());
        javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                try {
                    test();
                } catch (Exception ex) {
                    ex.printStackTrace();
                    fails++;
                }
            }
        });
        if (fails > 0) {
            System.out.println(fails + " FAILED");
            System.exit(1);
        }
        System.out.println("LAB MORE OK");
        System.exit(0);
    }

    static void test() throws Exception {
        AlcRecipe b = AlcRecipe.parse("name = More Lab\nlayer = dots\nL1.movex = 40\nlayer = emit\n");
        AlcRecipes.save(b);
        AlcBrushLabWindow w = AlcBrushLabWindow.forTest();
        w.load("More Lab");
        w.setMore(false);
        w.selectItem("Layer 1");
        need(w.hasSlider("L1.spacing") && w.hasSlider("L1.size") && w.hasSlider("L1.opacity"), "dots show their key options");
        need(!w.hasSlider("L1.stretch") && !w.hasSlider("L1.travel"), "the rest wait under More");
        need(w.hiddenCount() > 0, "and the More button counts them: " + w.hiddenCount());
        need(w.hasSlider("L1.movex"), "a changed option always shows (Move X is 40)");
        w.pin("L1.rough");
        w.selectItem("Layer 1");
        need(w.hasSlider("L1.rough"), "so does a pinned one");
        w.setMore(true);
        need(w.hasSlider("L1.stretch") && w.hasSlider("L1.travel") && w.hiddenCount() == 0, "More shows every option");
        w.setMore(false);
        w.selectItem("Layer 2");
        need(w.hasSlider("L2.speed") && w.hasSlider("L2.gravity") && !w.hasSlider("L2.twinkle"), "emit: Speed and Gravity to hand, Twinkle under More");
        w.selectItem("Path");
        need(w.hasSlider("path.smooth") && w.hasSlider("path.taper") && !w.hasSlider("path.glitch"), "the path: Smooth and Taper, Glitch under More");
        w.setMore(true);
        need(w.hasSlider("path.glitch"), "More shows Glitch");
        w.dispose();
        AlcRecipes.delete("More Lab");
    }
}
