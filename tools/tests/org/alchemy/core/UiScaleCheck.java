package org.alchemy.core;

import java.awt.GraphicsEnvironment;
import java.util.prefs.Preferences;

/** Settings > Interface Size: the saved size is set before the graphics start, and really scales them */
public class UiScaleCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) throws Exception {
        AlcUiScale.prefs = Preferences.userRoot().node("org/alchemy/test-uiscale");
        AlcUiScale.prefs.clear();
        need(AlcUiScale.get() == 0, "nothing saved: automatic (0)");
        need(AlcUiScale.property(0) == null, "automatic leaves Java's own choice alone");
        need("1.5".equals(AlcUiScale.property(150)), "150% is a scale of 1.5");
        need("2.0".equals(AlcUiScale.property(200)), "200% is a scale of 2.0");
        need(AlcUiScale.property(37) == null && AlcUiScale.property(900) == null, "nonsense sizes are ignored");

        AlcUiScale.set(200);   // a whole number: Linux scales only by those
        need(AlcUiScale.get() == 200, "the size is kept");
        AlcUiScale.applyEarly();
        need("2.0".equals(System.getProperty("sun.java2d.uiScale")), "set before the graphics start");
        double sx = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration()
                .getDefaultTransform().getScaleX();
        need(Math.abs(sx - 2) < 0.01, "and the screen really draws at 2x: " + sx);
        boolean linux = System.getProperty("os.name").toLowerCase().contains("linux");
        boolean offersHalf = false;
        for (int pc : AlcUiScale.SIZES) {
            offersHalf |= pc % 100 != 0;
        }
        need(!linux || !offersHalf, "on Linux only sizes it can show are offered");

        AlcUiScale.prefs.removeNode();
        if (fails > 0) {
            System.out.println(fails + " FAILED");
            System.exit(1);
        }
        System.out.println("UI SCALE OK");
    }
}
