package org.alchemy.core;

import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.util.*;
import javax.swing.*;
import jpen.PButtonEvent;
import jpen.PKindEvent;
import jpen.PLevel;
import jpen.PLevelEvent;
import jpen.PScrollEvent;
import jpen.PenManager;
import jpen.PenProvider;
import jpen.event.PenListener;

/**
 * By hand, with the real pen, in Kinseam's own order: the tablet's driver connected before the window shows, drawn
 * with at once and after another app was in front, then the driver let go, and the same two again.
 */
public class PenBoth extends JPanel implements AlcPenInk.Pen {

    static final String[] PARTS = {"1 of 4: the driver connected first, as .53 does", "2 of 4: the same, back from another app",
        "3 of 4: the driver let go", "4 of 4: the same, back from another app"};
    static final int EACH = 4;
    static PrintWriter log;
    static int part, strokes, reports, touching, driver, away;
    static volatile boolean left;
    static float hard;
    static boolean waiting;
    static PenManager pm;
    static JFrame f;
    static java.util.List<int[]> ink = new ArrayList<int[]>();
    static float p;

    static void say(String s) {
        log.println(s);
        log.flush();
    }

    public void inkPen(float x, float y, float pressure, float tx, float ty, boolean eraser) {
        reports++;
        p = pressure;
        if (pressure > 0) {
            touching++;
            hard = Math.max(hard, pressure);
        }
    }

    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D) g0;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0x7BD0A8));
        for (int[] q : ink) {
            g.fillOval(q[0] - q[2] / 2, q[1] - q[2] / 2, q[2], q[2]);
        }
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 26));
        g.drawString(part < PARTS.length ? "Part " + PARTS[part] : "Done, thank you. You can close this window.", 40, 60);
        g.setFont(new Font("SansSerif", Font.PLAIN, 19));
        if (part < PARTS.length) {
            g.drawString(waiting ? "One moment..." : mustLeave() ? "Click any other window (or the taskbar), then click back on this one."
                    : "Draw " + (EACH - strokes) + " more lines with the pen, light then hard.", 40, 100);
        }
    }

    static boolean mustLeave() {
        return (part == 1 || part == 3) && !left;
    }

    static String state() {
        StringBuilder b = new StringBuilder(pm.getPaused() ? "paused" : "listening");
        for (PenProvider.Constructor c : pm.getConstructors()) {
            PenProvider p = c.getConstructed();
            if (p != null && p.getClass().getName().contains("Wintab")) {
                try {
                    java.lang.reflect.Field f = p.getClass().getDeclaredField("wintabAccess");
                    f.setAccessible(true);
                    b.append(f.get(p) == null ? ", Wintab closed" : ", Wintab open");
                } catch (Exception e) {
                    b.append(", Wintab there");
                }
            }
        }
        return b.toString();
    }

    static void watch(PenManager m) {
        m.pen.addListener(new PenListener() {
            public void penKindEvent(PKindEvent e) {
            }

            public void penLevelEvent(PLevelEvent e) {
                for (jpen.PLevel l : e.levels) {
                    if (l.getType() == PLevel.Type.PRESSURE) {
                        driver++;
                    }
                }
            }

            public void penButtonEvent(PButtonEvent e) {
            }

            public void penScrollEvent(PScrollEvent e) {
            }

            public void penTock(long t) {
            }
        });
    }

    void next() {
        say(PARTS[part] + ": strokes " + strokes + ", Windows Ink reports " + reports + ", while touching " + touching + ", hardest " + Math.round(hard * 100) + "%, from the driver " + driver
                + ", driver " + state());
        part++;
        strokes = reports = touching = driver = 0;
        hard = 0;
        waiting = true;
        left = false;
        if (part == 2) {
            AlcPenDriver.letGo(pm, this);
        }
        javax.swing.Timer t = new javax.swing.Timer(1500, e -> {
            waiting = false;
            strokes = reports = touching = driver = 0;
            hard = 0;
            ink.clear();
            repaint();
        });
        t.setRepeats(false);
        t.start();
        repaint();
    }

    public static void main(String[] a) throws Exception {
        log = new PrintWriter(new OutputStreamWriter(new FileOutputStream(a[0]), "UTF-8"), true);
        SwingUtilities.invokeAndWait(() -> {
            PenBoth c = new PenBoth();
            c.setBackground(new Color(0x16221E));
            MouseAdapter m = new MouseAdapter() {
                public void mouseDragged(MouseEvent e) {
                    ink.add(new int[]{e.getX(), e.getY(), Math.round(2 + 26 * p)});
                    c.repaint();
                }

                public void mouseReleased(MouseEvent e) {
                    if (part < PARTS.length && !waiting && !mustLeave() && ++strokes >= EACH) {
                        c.next();
                    }
                    p = 0;
                    c.repaint();
                }
            };
            c.addMouseListener(m);
            c.addMouseMotionListener(m);
            pm = new PenManager(c);   // before the window shows, as AlcCanvas did
            pm.pen.setFrequencyLater(200);
            watch(pm);
            f = new JFrame("Kinseam pen test 4");
            f.addWindowListener(new WindowAdapter() {
                public void windowDeactivated(WindowEvent e) {
                    away++;
                }

                public void windowActivated(WindowEvent e) {
                    if (away > 0 && !waiting) {
                        javax.swing.Timer t = new javax.swing.Timer(700, x -> {   // (the click that came back isn't a stroke)
                            left = true;
                            c.repaint();
                        });
                        t.setRepeats(false);
                        t.start();
                    }
                }
            });
            f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            f.setContentPane(c);
            Rectangle r = null;
            for (GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
                Rectangle q = d.getDefaultConfiguration().getBounds();
                if (r == null || q.y > r.y) {
                    r = q;
                }
            }
            f.setBounds(r.x + Math.max(0, (r.width - 1000) / 2), r.y + Math.max(0, (r.height - 750) / 2), 1000, 750);
            f.setVisible(true);
            f.toFront();
            AlcPenInk.start(f, c, c);
        });
        long end = System.currentTimeMillis() + Long.parseLong(a[1]) * 1000;
        while (part < PARTS.length && System.currentTimeMillis() < end) {
            Thread.sleep(200);
        }
        say(part < PARTS.length ? "STOPPED in part " + (part + 1) : "FINISHED");
        Thread.sleep(3000);
        System.exit(0);
    }
}
