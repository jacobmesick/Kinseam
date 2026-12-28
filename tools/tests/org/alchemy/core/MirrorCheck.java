// needs module: mirror
package org.alchemy.core;

import java.awt.Dimension;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.alchemy.affect.Mirror;

/** Mirror's centre follows the canvas's size; Move left half done never leaves the canvas taking no strokes. */
public class MirrorCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static Object field(Class<?> c, Object of, String name) throws Exception {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(of);
    }

    static void set(Object of, String name, boolean v) throws Exception {
        Field f = of.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.setBoolean(of, v);
    }

    static void run(Object of, String name) throws Exception {
        Method m = of.getClass().getDeclaredMethod(name);
        m.setAccessible(true);
        m.invoke(of);
    }

    /** where a point at (100, 100) is reflected to */
    static double across() {
        return AlcCanvas.liveMirror[0].transform(new Point2D.Double(100, 100), null).getX();
    }

    public static void main(String[] a) throws Exception {
        Alchemy.preferences = new AlcPreferences();
        AlcCanvas c = new AlcCanvas(true);
        c.setSize(new Dimension(1000, 600));
        Mirror m = new Mirror();
        AlcModule.canvas = c;
        set(m, "on", true);
        run(m, "resetAxis");
        need(across() == 900, "a 1000 px canvas: 100 is reflected to " + across());
        c.setSize(new Dimension(1600, 1000));
        run(m, "affect");
        need(across() == 1500, "1600 px: to " + across());

        // Move: the centre at a quarter
        set(m, "selectAxis", true);
        c.setCreateEvents(false);
        m.mouseReleased(new MouseEvent(c, MouseEvent.MOUSE_RELEASED, 0, 0, 400, 500, 1, false));
        need(across() == 700, "moved to 400: to " + across());
        c.setSize(new Dimension(800, 500));
        run(m, "affect");
        need(across() == 300, "half the size: the centre is still a quarter along, to " + across());

        set(m, "selectAxis", true);
        c.setCreateEvents(false);
        run(m, "deselect");
        need((Boolean) field(AlcCanvas.class, c, "createEvents"), "switched off half way through Move: the canvas takes strokes");
        need(!(Boolean) field(Mirror.class, m, "selectAxis"), "and Move is over");
        c.setSize(new Dimension(1200, 500));
        run(m, "followSize");
        need(AlcCanvas.liveMirror == null, "off, a new size brings no reflection back");
        System.out.println(fails == 0 ? "MIRROR OK" : "MIRROR FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
