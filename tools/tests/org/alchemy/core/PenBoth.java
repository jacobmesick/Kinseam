package org.alchemy.core;

import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.util.*;
import javax.swing.*;
import jpen.PenManager;

/** By hand, with the real pen: Windows Ink alone, then with the tablet's driver connected too, then with it let go. */
public class PenBoth extends JPanel implements AlcPenInk.Pen {

    static final String[] PARTS = {"1 of 3: Windows Ink alone", "2 of 3: the tablet's driver connected too", "3 of 3: the driver let go again"};
    static final int EACH = 4;
    static PrintWriter log;
    static int part, strokes, reports, touching;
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
        g.drawString(part < 3 ? "Part " + PARTS[part] : "Done, thank you. You can close this window.", 40, 60);
        g.setFont(new Font("SansSerif", Font.PLAIN, 19));
        if (part < 3) {
            g.drawString(waiting ? "One moment..." : "Draw " + (EACH - strokes) + " more lines with the pen, light then hard.", 40, 100);
        }
    }

    void next() {
        say(PARTS[part] + ": strokes " + strokes + ", Windows Ink reports " + reports + ", while touching " + touching + ", hardest " + Math.round(hard * 100) + "%");
        part++;
        strokes = reports = touching = 0;
        hard = 0;
        waiting = true;
        if (part == 1) {
            pm = new PenManager(this);
            pm.pen.setFrequencyLater(200);
            AlcPenDriver.entered(this);
        } else if (part == 2) {
            AlcPenDriver.letGo(pm, this);
        }
        javax.swing.Timer t = new javax.swing.Timer(1500, e -> {
            waiting = false;
            strokes = reports = touching = 0;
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
                    if (part < 3 && !waiting && ++strokes >= EACH) {
                        c.next();
                    }
                    p = 0;
                    c.repaint();
                }
            };
            c.addMouseListener(m);
            c.addMouseMotionListener(m);
            f = new JFrame("Kinseam pen test 3");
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
        while (part < 3 && System.currentTimeMillis() < end) {
            Thread.sleep(200);
        }
        say(part < 3 ? "STOPPED in part " + (part + 1) : "FINISHED");
        Thread.sleep(3000);
        System.exit(0);
    }
}
