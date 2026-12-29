package org.alchemy.core;

import javax.swing.JLabel;
import javax.swing.JSlider;
import javax.swing.SwingUtilities;

/** The stroke limit: up to 1000, 50 at a time, and a limit saved between two steps stays until the slider is moved */
public class LayerLimitCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        fails += ok ? 0 : 1;
    }

    public static void main(String[] a) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                AlcLayerLimit lim = AlcLayerLimit.get();
                need(AlcLayerLimit.step(20) == 50 && AlcLayerLimit.step(374) == 350 && AlcLayerLimit.step(376) == 400 && AlcLayerLimit.step(5000) == 1000, "steps of 50, from 50 to 1000");
                lim.setLimit(1000);
                need(lim.getLimit() == 1000, "1000 is allowed");
                for (int kept : new int[]{35, 175}) {
                    lim.setLimit(kept);
                    JLabel l = new JLabel();
                    JSlider s = AlcLayersPanel.limitSlider(lim, l);
                    s.setSize(300, 40);
                    s.doLayout();
                    s.paint(new java.awt.image.BufferedImage(300, 40, 2).createGraphics());
                    need(lim.getLimit() == kept && l.getText().equals(kept + " strokes"), "opening the window keeps a limit of " + kept);
                    s.setValue(362);
                    need(lim.getLimit() == 350 && l.getText().equals("350 strokes"), "moved to 362 it is 350");
                    s.setValue(1000);
                    need(lim.getLimit() == 1000, "the far end is 1000");
                }
            }
        });
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
