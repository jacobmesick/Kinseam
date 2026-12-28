package org.alchemy.core;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;

/**
 * Which way the pen comes in: Windows Ink alone, for a tablet's driver that is asked too stops Ink while Kinseam is in
 * front (every stroke is then the mouse's). The driver only when Ink never comes, or when it is chosen. And Clear
 * leaves the tidying of memory to another thread.
 */
public class PenRouteCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static long collections() {
        long n = 0;
        for (GarbageCollectorMXBean b : ManagementFactory.getGarbageCollectorMXBeans()) {
            n += Math.max(0, b.getCollectionCount());
        }
        return n;
    }

    static void point(java.awt.Component c, int id) {
        java.awt.event.MouseEvent e = new java.awt.event.MouseEvent(c, id, System.currentTimeMillis(), 0, 5, 5, 0, false);
        if (id == java.awt.event.MouseEvent.MOUSE_MOVED) {
            for (java.awt.event.MouseMotionListener l : c.getMouseMotionListeners()) {
                l.mouseMoved(e);
            }
        } else {
            for (java.awt.event.MouseListener l : c.getMouseListeners()) {
                l.mouseEntered(e);
            }
        }
    }

    /** what JPen hears when another app comes in front */
    static void otherWindow(jpen.PenManager pm) throws Exception {
        java.lang.reflect.Field f = pm.penOwner.getClass().getDeclaredField("activeWindowPL");
        f.setAccessible(true);
        Object l = f.get(pm.penOwner);
        java.lang.reflect.Method m = l.getClass().getMethod("activeWindowChanged", java.awt.Window.class);
        m.setAccessible(true);
        m.invoke(l, (Object) null);
    }

    static int jpens(java.awt.Component c) {
        int n = 0;
        for (Object l : c.getMouseListeners()) {
            n += l.getClass().getName().startsWith("jpen.") ? 1 : 0;
        }
        for (Object l : c.getMouseMotionListeners()) {
            n += l.getClass().getName().startsWith("jpen.") ? 1 : 0;
        }
        return n;
    }

    public static void main(String[] a) throws Exception {
        AlcPenRoute r = new AlcPenRoute(true, AlcPenRoute.AUTO, false);
        need(!r.wantsDriver(), "Windows: Kinseam opens without the tablet's driver");
        r.ink();
        need(r.inkKnown() && !r.wantsDriver(), "the pen came through Windows Ink: the driver isn't needed, and that is remembered");
        for (int i = 0; i < 50; i++) {
            r.stroke(true);
        }
        need(!r.wantsDriver(), "however much the mouse draws after that");

        r = new AlcPenRoute(true, AlcPenRoute.AUTO, true);
        for (int i = 0; i < 50; i++) {
            r.stroke(true);
        }
        need(!r.wantsDriver(), "another day, the mouse first: still Windows Ink alone");

        r = new AlcPenRoute(true, AlcPenRoute.AUTO, false);
        r.stroke(true);
        r.stroke(true);
        need(!r.wantsDriver(), "two strokes without a pen: wait");
        r.stroke(true);
        need(r.wantsDriver(), "three, and Windows Ink never came: the tablet's driver is asked");
        r.ink();
        need(!r.wantsDriver(), "Windows Ink comes after all: the driver is let go");

        r = new AlcPenRoute(true, AlcPenRoute.DRIVER, true);
        need(r.wantsDriver(), "chosen: the driver");
        r.ink();
        need(r.wantsDriver(), "and it stays");
        r.choose(AlcPenRoute.INK);
        for (int i = 0; i < 9; i++) {
            r.stroke(true);
        }
        need(!r.wantsDriver(), "chosen: Windows Ink, never the driver");
        r = new AlcPenRoute(false, AlcPenRoute.AUTO, false);
        need(r.wantsDriver(), "not Windows: the library is asked, as before");

        // ---- the driver let go stays let go, also when Kinseam comes back from behind another app
        java.awt.Component c = new java.awt.Canvas();
        jpen.PenManager pm = new jpen.PenManager(c);
        point(c, java.awt.event.MouseEvent.MOUSE_ENTERED);
        point(c, java.awt.event.MouseEvent.MOUSE_MOVED);
        need(!pm.getPaused(), "the library listens once the pointer is over the canvas");
        AlcPenDriver.letGo(pm, c);
        otherWindow(pm);
        point(c, java.awt.event.MouseEvent.MOUSE_MOVED);
        need(pm.getPaused() && jpens(c) == 0, "let go, another app in front and back: it doesn't wake (listeners left: " + jpens(c) + ")");
        jpen.PenManager p2 = new jpen.PenManager(c);
        point(c, java.awt.event.MouseEvent.MOUSE_ENTERED);
        point(c, java.awt.event.MouseEvent.MOUSE_MOVED);
        otherWindow(p2);   // behind another app at the moment it is let go
        AlcPenDriver.letGo(p2, c);
        point(c, java.awt.event.MouseEvent.MOUSE_MOVED);
        need(p2.getPaused() && jpens(c) == 0, "let go while another app is in front: the same");

        // ---- the memory tidied after Clear
        long n = collections();
        for (int i = 0; i < 20; i++) {
            AlcTidy.soon();   // twenty Clears in a row
        }
        for (int i = 0; i < 200 && collections() == n; i++) {
            Thread.sleep(20);
        }
        Thread.sleep(300);
        need(collections() > n, "memory is tidied after Clear");
        need(AlcTidy.runs <= 3, "Clear pressed again and again: tidied once or twice, not each time: " + AlcTidy.runs);
        need(!Thread.currentThread().getName().equals(AlcTidy.lastBy) && AlcTidy.lastBy != null, "by a thread of its own: " + AlcTidy.lastBy);
        System.out.println(fails == 0 ? "PEN ROUTE OK" : "PEN ROUTE FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
