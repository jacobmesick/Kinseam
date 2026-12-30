package org.alchemy.core;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;

/** A slider whose range was narrowed still takes saved values from the old one; the shared set of shapes follows the canvas */
public class SavedRangeCheck {

    private static int bad;

    private static AlcShape shape() {
        return new AlcShape(new java.awt.geom.GeneralPath(), java.awt.Color.WHITE, 255, AlcConstants.STYLE_FILL, 1);
    }

    private static void is(String what, Object got, Object want) {
        boolean ok = got.equals(want);
        bad += ok ? 0 : 1;
        System.out.println((ok ? "ok    " : "WRONG ") + what + ": " + got + (ok ? "" : ", not " + want));
    }

    public static void main(String[] args) {
        final AlcSubSlider s = new AlcSubSlider("Density", 0, 50, 50);
        final int[] heard = {-1};
        s.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                heard[0] = s.getValue();
            }
        });
        s.setValue(80);
        is("before it is told of the old range, 80 is refused", s.getValue(), 50);
        s.setSavedRange(0, 100);
        s.setValue(80);
        is("a saved 80 is kept", s.getValue(), 80);
        is("the brush hears it", heard[0], 80);
        is("copies of the slider show the end", s.shown(), 50);
        is("the range is still the new one", s.getMin() + " to " + s.getMax(), "0 to 50");
        is("a scene's 80 fits", s.fit(80), 80);
        is("a scene's 400 is held", s.fit(400), 100);
        s.setValue(101);
        is("past the old range is refused", s.getValue(), 80);
        s.setValue(20);
        is("back within the new range", s.getValue(), 20);

        List<AlcShape> a = new ArrayList<AlcShape>(), b = new ArrayList<AlcShape>();
        for (int i = 0; i < 700; i++) {
            a.add(shape());
        }
        AlcStrokeRecorder.Listed l = new AlcStrokeRecorder.Listed();
        IdentityHashMap<AlcShape, Boolean> one = l.of(a, b);
        is("all are in the set", one.size(), 700);
        is("nothing changed: the same set", l.of(a, b) == one, true);
        AlcShape old = a.get(300), fresh = shape();
        a.set(300, fresh);   // the same number of shapes, the same last one
        IdentityHashMap<AlcShape, Boolean> two = l.of(a, b);
        is("one swapped in the middle is noticed", two != one && two.containsKey(fresh) && !two.containsKey(old), true);
        b.add(old);
        is("one in the other list is noticed", l.of(a, b).containsKey(old), true);
        a.clear();
        b.clear();
        is("cleared", l.of(a, b).size(), 0);
        System.out.println(bad == 0 ? "PASS" : "FAIL");
        System.exit(bad == 0 ? 0 : 1);
    }
}
