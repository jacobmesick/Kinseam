package org.alchemy.core;

import java.awt.Component;
import java.awt.Container;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.SwingUtilities;

/** The stroke limit: 35 to 1000, by slider or typed */
public final class StrokeLimitCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        fails += ok ? 0 : 1;
    }

    static <T> T find(Container c, Class<T> t) {
        for (Component k : c.getComponents()) {
            T f = t.isInstance(k) ? t.cast(k) : k instanceof Container ? find((Container) k, t) : null;
            if (f != null) {
                return f;
            }
        }
        return null;
    }

    public static void main(String[] a) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                AlcLayerLimit l = AlcLayerLimit.get();
                int was = l.getLimit();
                try {
                    for (int[] v : new int[][]{{1000, 1000}, {2000, 1000}, {10, 35}, {350, 350}}) {
                        l.setLimit(v[0]);
                        need(l.getLimit() == v[1], v[0] + " gives " + l.getLimit());
                    }
                    java.awt.Container row = AlcLayersPanel.limitRow(l);
                    JSlider s = find(row, JSlider.class);
                    JSpinner n = find(row, JSpinner.class);
                    s.setValue(1000);
                    need(l.getLimit() == 1000 && n.getValue().equals(1000), "the slider goes to 1000, and the number with it");
                    n.setValue(640);
                    need(l.getLimit() == 640 && s.getValue() == 640, "a typed number, and the slider with it: " + l.getLimit() + " " + s.getValue());
                    s.setValueIsAdjusting(true);
                    s.setValue(362);
                    need(s.getValue() == 350 && n.getValue().equals(350) && l.getLimit() == 640, "dragged, it stops at every 50, and sets nothing yet");
                    s.setValue(38);
                    s.setValueIsAdjusting(false);
                    need(l.getLimit() == 50, "let go: " + l.getLimit());
                    n.setValue(362);
                    need(l.getLimit() == 362 && s.getValue() == 362, "any number can still be typed");
                    n.setValue(n.getNextValue());
                    need(l.getLimit() == 400, "the arrow up goes to the next 50");
                    n.setValue(n.getPreviousValue());
                    need(l.getLimit() == 350, "the arrow down to the one before");
                    n.setValue(1000);
                    need(n.getNextValue() == null, "and no further than 1000");
                } catch (Throwable t) {
                    t.printStackTrace(System.out);
                    need(false, "no error");
                } finally {
                    l.setLimit(was);
                }
            }
        });
        System.exit(fails == 0 ? 0 : 1);
    }
}
