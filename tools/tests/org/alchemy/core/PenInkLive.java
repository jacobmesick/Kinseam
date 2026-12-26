package org.alchemy.core;

import java.awt.Color;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.SharedLibrary;
import org.lwjgl.system.windows.User32;

/**
 * Windows only, by hand: a made-up pen (Windows makes one for tests) draws over a window AlcPenInk listens to, then over
 * the same window made again without its frame, as full screen does. Needs AlcPenInk and LWJGL alone. Hands off the mouse meanwhile.
 */
public class PenInkLive {

    static int fails, reports, drags, presses;
    static float px, py, pp, worstPlace, worstPressure, worstTilt, hard, light = 1;
    static long touched, pressedAt;
    static JPanel on;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static double pressure(double k) {
        return 0.5 - 0.45 * Math.cos(k * 16 * Math.PI);
    }

    static void stroke() throws Exception {
        reports = drags = presses = 0;
        worstPlace = worstPressure = worstTilt = hard = 0;
        light = 1;
        pressedAt = touched = 0;
        SharedLibrary u = User32.getLibrary();
        long dev = JNI.callPP(3, 1, 3L, u.getFunctionAddress("CreateSyntheticPointerDevice"));
        long put = u.getFunctionAddress("InjectSyntheticPointerInput"), s = MemoryUtil.nmemCalloc(1, 256), q = s + 8;
        Point at = on.getLocationOnScreen();
        for (int i = -10; i <= 401; i++) {
            double k = Math.max(0, Math.min(1, i / 400.0));
            boolean touch = i >= 0 && i <= 400;
            MemoryUtil.memSet(s, 0, 256);
            MemoryUtil.memPutInt(s, 3);
            MemoryUtil.memPutInt(q, 3);
            MemoryUtil.memPutInt(q + 12, touch ? 0x2 | 0x4 | (i == 0 ? 0x10000 : 0x20000) : i > 400 ? 0x40000 | 0x2 : 0x2 | 0x20000);
            MemoryUtil.memPutInt(q + 32, at.x + 80 + (int) Math.round(800 * k));
            MemoryUtil.memPutInt(q + 36, at.y + 300);
            MemoryUtil.memPutInt(q + 100, 1 | 4 | 8);
            MemoryUtil.memPutInt(q + 104, touch ? (int) (1024 * pressure(k)) : 0);
            MemoryUtil.memPutInt(q + 112, 30);
            MemoryUtil.memPutInt(q + 116, -20);
            if (i == 0) {
                touched = System.nanoTime();
            }
            if (JNI.callPPI(dev, s, 1, put) == 0) {
                System.out.println("Windows refused the made-up pen at " + i);
                break;
            }
            Thread.sleep(8);
        }
        Thread.sleep(300);
        JNI.callPV(dev, u.getFunctionAddress("DestroySyntheticPointerDevice"));
    }

    static void told(String where) {
        need(reports > 300, where + ": every report came: " + reports);
        need(worstPlace <= 2.5f, where + ": where the pen is: at most " + worstPlace + " px off");
        need(worstPressure < 0.02f && light < 0.06f && hard > 0.94f, where + ": how hard, " + light + " to " + hard + ", at most " + worstPressure + " off");
        need(worstTilt < 0.01f, where + ": and its tilt");
        need(presses == 1 && drags > 150, where + ": one stroke for the mouse too: " + presses + " press, " + drags + " drags");
        need(pressedAt != 0 && (pressedAt - touched) / 1000000 < 60, where + ": it starts at once: " + (pressedAt - touched) / 1000000 + " ms after the touch");
    }

    public static void main(String[] args) throws Exception {
        final JFrame f = new JFrame("Kinseam pen, made up");
        on = new JPanel();
        on.setBackground(new Color(0x16221E));
        MouseAdapter m = new MouseAdapter() {

            @Override
            public void mousePressed(MouseEvent e) {
                presses++;
                if (pressedAt == 0) {
                    pressedAt = System.nanoTime();
                }
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                drags++;
                if (drags > 1) {
                    worstPlace = Math.max(worstPlace, (float) Math.hypot(e.getX() - px, e.getY() - py) - 2);   // it moves 2 px a report
                }
            }
        };
        on.addMouseListener(m);
        on.addMouseMotionListener(m);
        Rectangle r = null;
        for (GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
            Rectangle b = d.getDefaultConfiguration().getBounds();
            r = r == null || b.y > r.y ? b : r;
        }
        final Rectangle screen = r;
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                f.setContentPane(on);
                f.setAlwaysOnTop(true);
                f.setBounds(screen.x + 200, screen.y + 200, 1000, 600);
                f.setVisible(true);
            }
        });
        AlcPenInk.start(f, on, new AlcPenInk.Pen() {

            public void inkPen(float x, float y, float p, float tx, float ty, boolean eraser) {
                reports++;
                px = x;
                py = y;
                pp = p;
                if (p > 0) {
                    worstPressure = Math.max(worstPressure, (float) Math.abs(p - pressure((x - 80) / 800)));
                    worstTilt = Math.max(worstTilt, (float) Math.max(Math.abs(tx - Math.toRadians(30)), Math.abs(ty + Math.toRadians(20))));
                    light = Math.min(light, p);
                    hard = Math.max(hard, p);
                }
            }
        });
        Thread.sleep(1200);
        stroke();
        told("in a window");
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                f.setVisible(false);
                f.dispose();
                f.setUndecorated(true);
                f.setBounds(screen);
                f.setVisible(true);
            }
        });
        Thread.sleep(1200);
        stroke();
        told("full screen");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
