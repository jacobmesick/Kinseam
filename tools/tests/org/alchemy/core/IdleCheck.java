package org.alchemy.core;

/** Background work (brush pictures) waits until the mouse, pen and keys have been still for a while */
public class IdleCheck {

    static int bad;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            bad++;
        }
    }

    public static void main(String[] args) throws Exception {
        AlcIdle.touched(10000);
        need(!AlcIdle.quiet(10000 + 500), "not quiet half a second after input");
        need(!AlcIdle.quiet(10000 + AlcIdle.WAIT_MS - 1), "not quiet just before the wait ends");
        need(AlcIdle.quiet(10000 + AlcIdle.WAIT_MS), "quiet once the wait is over");
        need(AlcIdle.WAIT_MS >= 1000 && AlcIdle.WAIT_MS <= 3000, "the wait is 1-3 s");
        // a real mouse event counts as input
        AlcIdle.watch();
        javax.swing.JPanel p = new javax.swing.JPanel();
        final long now = System.currentTimeMillis();
        java.awt.event.MouseEvent ev = new java.awt.event.MouseEvent(p, java.awt.event.MouseEvent.MOUSE_MOVED, now, 0, 1, 1, 0, false);
        java.awt.Toolkit.getDefaultToolkit().getSystemEventQueue().postEvent(ev);
        javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
            }
        });
        Thread.sleep(100);
        need(!AlcIdle.quiet(System.currentTimeMillis()), "a mouse move counts as input");
        System.exit(bad == 0 ? 0 : 1);
    }
}
