package org.alchemy.core;

import java.awt.event.MouseEvent;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import jpen.PKind;

/** The pen as Windows Ink reports it, and a stroke that stays the pen's to its end */
public class PenInkCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static AlcCanvas c;

    static Field field(String name) throws Exception {
        Field f = AlcCanvas.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    static void pointer(int x, int y) throws Exception {
        Method at = AlcCanvas.class.getDeclaredMethod("setPenLocation", MouseEvent.class);
        at.setAccessible(true);
        at.invoke(c, new MouseEvent(c, MouseEvent.MOUSE_DRAGGED, 0, 0, x, y, 0, false));
    }

    static void down(boolean d) throws Exception {
        field("penDown").setBoolean(c, d);
        AlcPenSense s = (AlcPenSense) field("penSense").get(c);
        if (d) {
            s.press(System.nanoTime() / 1000000);
        } else {
            s.release();
        }
    }

    static boolean near(double a, double b) {
        return Math.abs(a - b) < 0.001;
    }

    public static void main(String[] args) throws Exception {
        if (Alchemy.preferences == null) {
            Alchemy.preferences = new AlcPreferences();
        }
        c = Alchemy.canvas = new AlcCanvas(true);
        field("sandbox").setBoolean(c, false);

        // ---- light, hard, light, hard, eight times in one stroke
        c.inkPen(100.25f, 50.5f, 0, 0, 0, false);
        need(c.getPenType() == AlcConstants.PEN_STYLUS, "a pen over the canvas is the pen");
        need(near(c.getPenLocation().x, 100.25) && near(c.getPenLocation().y, 50.5), "it is where it says, between the pixels too");
        need(c.hardestPress() == 0, "hovering is not pressing");
        down(true);
        boolean all = true;
        for (int i = 0; i < 800; i++) {
            float p = (float) (0.5 - 0.45 * Math.cos(i * Math.PI / 50));
            c.inkPen(100 + i, 50, p, 0.3f, -0.2f, false);
            pointer(100 + i + (i % 7) * 9, 50);   // the pointer runs ahead
            all &= near(c.getPenPressure(), p * p) && c.getPenType() == AlcConstants.PEN_STYLUS;
        }
        need(all, "its pressure is followed at every point");
        need(near(c.getPenTilt().x, 0.3) && near(c.getPenTilt().y, -0.2), "and its tilt");
        need(c.hardestPress() > 0.94f && c.hardestTilt() > 0.35f, "both are kept for Check My Setup: " + c.hardestPress() + " " + c.hardestTilt());

        // ---- the tablet library calls it the mouse in the middle of a stroke
        float was = c.getPenPressure();
        c.kindSays(PKind.Type.CURSOR);
        need(c.getPenType() == AlcConstants.PEN_STYLUS && c.getPenPressure() == was, "a stroke the pen began stays the pen's");
        c.inkPen(900, 50, 0, 0, 0, false);
        down(false);
        c.kindSays(PKind.Type.CURSOR);
        need(c.getPenType() == AlcConstants.PEN_CURSOR, "after it lifts, the mouse is the mouse");

        c.inkPen(10, 10, 0, 0, 0, true);
        need(c.getPenType() == AlcConstants.PEN_ERASER, "the other end rubs out");
        c.inkPen(10, 10, 0, 0, 0, false);
        need(c.getPenType() == AlcConstants.PEN_STYLUS, "and back");
        pointer(300, 300);
        need(c.getPenType() == AlcConstants.PEN_CURSOR, "the mouse takes over from a pen that isn't pressed");

        // ---- a mouse stroke with the pen lying on the tablet
        c.inkPen(10, 10, 0, 0, 0, false);
        pointer(400, 400);
        down(true);
        boolean mouse = true;
        for (int i = 0; i < 50; i++) {
            c.inkPen(10, 10, 0, 0, 0, false);
            mouse &= c.getPenType() == AlcConstants.PEN_CURSOR && c.getPenLocation().x == 400 + i;
            pointer(401 + i, 400);
        }
        need(mouse, "the mouse keeps its stroke while a pen hovers");
        down(false);
        c.inkPen(10, 10, 0.2f, 0, 0, false);
        need(c.getPenType() == AlcConstants.PEN_STYLUS, "and the pen has the next one");
        ((AlcPenSense) field("penSense").get(c)).release();

        // ---- where a report is on the screen: finer than a pixel, unless the two don't agree
        float[] at = AlcPenInk.fine(1000, 500, 10005, 5002, new int[]{0, 0, 20000, 10000}, new int[]{0, 0, 2000, 1000});
        need(near(at[0], 1000.5) && near(at[1], 500.2), "between the pixels: " + at[0] + "," + at[1]);
        at = AlcPenInk.fine(1000, 1940, 5000, 5000, new int[]{0, 0, 10000, 10000}, new int[]{434, 1440, 2994, 2880});
        need(at[0] == 1000 && at[1] == 1940, "a tablet mapped some other way: the pixel Windows gives");
        at = AlcPenInk.fine(7, 8, 5000, 5000, new int[]{0, 0, 0, 0}, new int[]{0, 0, 0, 0});
        need(at[0] == 7 && at[1] == 8, "a tablet that doesn't say its size: the pixel");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
