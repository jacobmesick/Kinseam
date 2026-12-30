package org.alchemy.core;

import java.awt.geom.GeneralPath;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Strokes that left the canvas are held by their own shape: as long as it is held, and no longer (no window) */
public class UndoneCheck {

    static final class Stroke {

        final AlcShape shape = new AlcShape(new GeneralPath(), java.awt.Color.RED, 255, 0, 1f);
        final byte[] big = new byte[100000];
    }

    static AlcUndone<Stroke> keeper() {
        return new AlcUndone<Stroke>() {

            @Override
            protected AlcShape anchor(Stroke s) {
                return s.shape;
            }
        };
    }

    static int bad;

    static void check(boolean ok, String what) {
        System.out.println((ok ? "ok    " : "WRONG ") + what);
        bad += ok ? 0 : 1;
    }

    public static void main(String[] args) throws Exception {
        AlcUndone<Stroke> brush = keeper(), effect = keeper();
        List<AlcShape> history = new ArrayList<AlcShape>();
        List<WeakReference<Stroke>> all = new ArrayList<WeakReference<Stroke>>();
        List<Stroke> live = new ArrayList<Stroke>();
        for (int i = 0; i < 500; i++) {
            Stroke s = new Stroke();
            history.add(s.shape);
            all.add(new WeakReference<Stroke>(s));
            live.add(s);
        }
        Stroke first = live.get(0);
        effect.keep(first);
        brush.cleared(live);
        check(live.isEmpty() && brush.has(first) && effect.has(first), "a brush and an effect both keep the same stroke");
        effect.clear();
        check(brush.has(first) && !effect.has(first), "one forgets it, the other doesn't");
        first = null;
        System.gc();
        Thread.sleep(200);
        System.gc();
        int here = 0;
        for (WeakReference<Stroke> r : all) {
            here += r.get() == null ? 0 : 1;
        }
        check(here == 500, "all 500 wait while the history holds their shapes (" + here + ")");
        history.clear();
        here = 500;
        for (int i = 0; i < 20 && here > 0; i++) {
            System.gc();
            Thread.sleep(100);
            here = 0;
            for (WeakReference<Stroke> r : all) {
                here += r.get() == null ? 0 : 1;
            }
        }
        check(here == 0, "and none once it lets go (" + here + ")");
        System.exit(bad == 0 ? 0 : 1);
    }
}
