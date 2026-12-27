package org.alchemy.core;

import java.awt.Color;
import java.awt.Graphics;
import java.awt.Rectangle;
import java.awt.Robot;
import java.util.Arrays;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/** A strip of the window gone black on the screen (Properties, the colours) is seen, painted again and noted. */
public class EdgeWatchCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        fails += ok ? 0 : 1;
    }

    public static void main(String[] a) throws Exception {
        java.io.File log = new java.io.File("kinseam-input.txt");
        boolean hadLog = log.exists();
        final JFrame f = new JFrame("edges");
        final JPanel p = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                g.setColor(new Color(0x16221E));
                g.fillRect(0, 0, getWidth(), getHeight());
            }
        };
        SwingUtilities.invokeAndWait(new Runnable() {
            public void run() {
                f.setContentPane(p);
                f.setBounds(100, 100, 400, 300);
                f.setVisible(true);
            }
        });
        Thread.sleep(900);
        Robot r = new Robot();
        need(!AlcEdgeWatch.black(r, p), "a dark panel as it should be isn't black");
        need(!AlcEdgeWatch.look(r, Arrays.asList(p), "test"), "nothing to do");
        SwingUtilities.invokeAndWait(new Runnable() {
            public void run() {
                Graphics g = p.getGraphics();   // what shows when a redraw is missed
                g.setColor(Color.BLACK);
                g.fillRect(0, 0, p.getWidth(), p.getHeight());
                g.dispose();
            }
        });
        java.awt.Toolkit.getDefaultToolkit().sync();
        Thread.sleep(300);
        need(AlcEdgeWatch.black(r, p), "gone black: seen");
        need(AlcEdgeWatch.look(r, Arrays.asList(p), "test"), "and painted again");
        Thread.sleep(500);
        need(!AlcEdgeWatch.black(r, p), "it shows again");
        need(AlcEdgeWatch.found == 1, "counted once: " + AlcEdgeWatch.found);
        SwingUtilities.invokeAndWait(new Runnable() {
            public void run() {
                f.setVisible(false);
            }
        });
        need(!AlcEdgeWatch.black(r, p), "a panel that isn't showing is left alone");
        Thread.sleep(300);
        need(new String(java.nio.file.Files.readAllBytes(log.toPath()), "UTF-8").contains("WENT BLACK"), "kinseam-input.txt says so");
        if (!hadLog) {
            log.delete();
        }
        System.out.println(fails == 0 ? "EDGE WATCH OK" : "EDGE WATCH FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
