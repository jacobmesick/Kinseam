package org.alchemy.core;

import java.awt.Color;
import java.awt.geom.GeneralPath;
import java.util.List;
import javax.swing.SwingUtilities;

/** A layer a brush adds after the pen has lifted belongs to its own stroke, also when the next stroke is already on its way */
public class LateLayerCheck {

    static int fails;
    static final AlcShape[] S = new AlcShape[8];

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        fails += ok ? 0 : 1;
    }

    static boolean same(List<AlcShape> stroke, int... which) {
        boolean ok = stroke.size() == which.length;
        for (int w : which) {
            boolean here = false;
            for (AlcShape s : stroke) {
                here |= s == S[w];
            }
            ok &= here;
        }
        return ok;
    }

    public static void main(String[] a) throws Exception {
        Alchemy.preferences = new AlcPreferences();
        final AlcCanvas c = new AlcCanvas(true);
        AlcModule.canvas = c;
        for (int i = 0; i < S.length; i++) {
            S[i] = new AlcShape(new GeneralPath(), Color.RED, 255, 0, 1f);
        }
        final AlcLayerLimit l = AlcLayerLimit.get();
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                l.strokeStarted();
                c.shapes.add(S[0]);
                l.strokeFinished();
                // the next stroke starts at once, and only then the first one's layers come
                l.strokeStarted();
                c.shapes.add(S[1]);
                c.shapes.add(S[2]);
                l.joined(S[0], S[2]);
                c.shapes.add(S[3]);
                l.joined(S[2], S[3]);
                l.strokeFinished();
            }
        });
        Thread.sleep(600);
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                List<List<AlcShape>> st = l.snapshot();
                need(st.size() == 2, "two strokes (" + st.size() + ")");
                need(same(st.get(0), 0, 2, 3), "the first has its late layer, and the one beside that");
                need(same(st.get(1), 1), "the second has only its own");
                c.shapes.add(S[4]);
                l.joined(S[1], S[4]);
                need(same(l.snapshot().get(1), 1, 4), "a layer that comes much later joins its stroke too");
            }
        });
        System.exit(fails == 0 ? 0 : 1);
    }
}
