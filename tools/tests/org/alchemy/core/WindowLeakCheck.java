package org.alchemy.core;

import java.awt.Window;
import java.util.Locale;
import java.util.ResourceBundle;
import javax.swing.JDialog;
import javax.swing.SwingUtilities;

/**
 * Windows lets one program hold 10,000 window-manager objects. Every slider and number box used to
 * build a hidden min/max dialog the moment it was made, and never let it go: the Brush Lab, the
 * weight check and the brush pictures make sliders all the time, so after a while Kinseam ran out
 * ("used all of its system allowance of handles for Window Manager objects"). Sliders must cost no
 * window until the dialog is actually asked for, and the dialog must let its window go when closed.
 */
public class WindowLeakCheck {
    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static int liveWindows() {
        int n = 0;
        for (Window w : Window.getWindows()) {
            if (w.isDisplayable()) {
                n++;
            }
        }
        return n;
    }

    static java.awt.Component find(java.awt.Container c, String text) {
        for (java.awt.Component k : c.getComponents()) {
            if (k instanceof javax.swing.AbstractButton && text.equals(((javax.swing.AbstractButton) k).getText())) {
                return k;
            }
            if (k instanceof java.awt.Container) {
                java.awt.Component f = find((java.awt.Container) k, text);
                if (f != null) {
                    return f;
                }
            }
        }
        return null;
    }

    public static void main(String[] a) throws Exception {
        Alchemy.bundle = ResourceBundle.getBundle("org/alchemy/core/AlcResourceBundle", Locale.ENGLISH);
        Alchemy.preferences = new AlcPreferences();
        try {
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                int before = liveWindows();
                AlcSliderCustom last = null;
                for (int i = 0; i < 40; i++) {
                    last = new AlcSliderCustom("Size", 100, 20, 0, 100, 50);
                    new AlcSpinnerCustom("Count", false, 5, 0, 10, 1);
                }
                int after = liveWindows();
                need(after == before, "80 sliders and number boxes make no windows (" + (after - before) + " made)");

                last.openNumberDialog();
                JDialog d = last.numberDialog();
                need(d != null && d.isShowing(), "Ctrl-tap still opens the minimum / maximum dialog");
                ((javax.swing.JButton) find(d, "Cancel")).doClick();
                need(!d.isDisplayable(), "Cancel lets its window go");
                last.openNumberDialog();
                need(last.numberDialog() != null && last.numberDialog().isShowing(), "and it opens again after that");
                last.numberDialog().dispose();
            }
        });
        } catch (Exception e) {
            e.printStackTrace();
            fails++;
        }
        System.out.println(fails == 0 ? "WINDOWLEAK OK" : "WINDOWLEAK FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
