package org.alchemy.core;

import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** A fast pen stroke keeps its pressure though the pointer runs ahead of the tablet; the mouse still takes over from an idle pen */
public class PenOrMouseCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static AlcCanvas c;
    static Method at;

    static Field field(String name) throws Exception {
        Field f = AlcCanvas.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    /** the tablet reports: where, how hard */
    static void tablet(float x, float y, float pressure) throws Exception {
        field("penType").setInt(c, AlcConstants.PEN_STYLUS);
        ((Point2D.Float) field("penLocation").get(c)).setLocation(x, y);
        field("penPressure").setFloat(c, pressure);
        ((AlcPenSense) field("penSense").get(c)).report(pressure, true, System.nanoTime() / 1000000);
    }

    static void pointer(int x, int y) throws Exception {
        at.invoke(c, new MouseEvent(c, MouseEvent.MOUSE_DRAGGED, 0, 0, x, y, 0, false));
    }

    public static void main(String[] args) throws Exception {
        AlcPenSense s = new AlcPenSense();
        need(s.mouse(400, 0, 5000) && s.hardest() == 0, "no tablet: the mouse");
        s.report(0, false, 5000);
        need(!s.mouse(5, -9, 5001), "near the pen: the pen");
        need(s.mouse(60, 0, 5001), "a pen held over the tablet, the pointer elsewhere: the mouse");
        s.press(6000);
        s.report(0, true, 6000);
        need(!s.mouse(60, 0, 6004), "a pen touching down fast, before its first pressure: the pen");
        s.report(0.4f, true, 6010);
        need(!s.mouse(60, 0, 6012) && !s.mouse(-900, 700, 6300), "a pressed tip is the pen, however far off the pointer is");
        need(!s.mouse(60, 0, 7100) && !s.mouse(60, 0, 60000), "a pen held still in a stroke, saying nothing, is still the pen");
        s.release();
        s.report(0.4f, false, 7110);
        need(!s.mouse(60, 0, 7112) && s.mouse(60, 0, 8200), "between strokes, a pen taken away without a word is forgotten in a second");
        s.press(7150);
        s.report(0.7f, true, 7200);
        s.report(0.2f, true, 7210);
        s.release();
        need(s.mouse(60, 0, 7220), "a lifted pen is not pressed");
        need(s.hardest() == 0.7f, "and it knows how hard it was pressed");
        s = new AlcPenSense();
        s.report(0, false, 9000);
        s.press(9100);
        need(s.mouse(300, 0, 9300), "a mouse stroke beside an idle pen: the mouse, once it is clear no pressure is coming");
        s.report(0.5f, false, 9400);
        need(s.hardest() == 0, "only strokes count for how hard it was pressed");

        // as the canvas does it, as a recorded clip showed it: 12 to 16 px between two reports
        if (Alchemy.preferences == null) {
            Alchemy.preferences = new AlcPreferences();
        }
        c = new AlcCanvas(true);
        field("sandbox").setBoolean(c, false);
        at = AlcCanvas.class.getDeclaredMethod("setPenLocation", MouseEvent.class);
        at.setAccessible(true);
        AlcStrokePressure p = new AlcStrokePressure();
        p.start();
        boolean held = true, there = true;
        for (int i = 1; i <= 40; i++) {
            float press = 0.3f + 0.01f * i;
            tablet(i * 30, 100, press);
            pointer(i * 30 + 25, 104);
            held &= Math.abs(p.next(c.getPenType() == AlcConstants.PEN_STYLUS, c.getPenPressure()) - press) < 1e-5;
            there &= c.getPenLocation().x == i * 30 + 25;
        }
        need(held, "a fast stroke has the pen's pressure at every point");
        need(there, "and goes where the pointer is");
        ((AlcPenSense) field("penSense").get(c)).release();
        pointer(20, 20);
        need(c.getPenType() == AlcConstants.PEN_CURSOR && c.getPenPressure() == 0, "after it lifts the mouse takes over at once");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
