package org.alchemy.core;

import com.sun.net.httpserver.HttpServer;
import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

/**
 * Kinseam test: Help > Install update and restart with nothing in the update folder asks the release
 * feed (as Check for updates does) instead of saying "up to date"; and release notes saved with a
 * byte order mark (PowerShell's utf8) show without it. Run from an empty folder (no update/) on a display.
 */
public class UpdateMenuCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static String text(Container c) {
        StringBuilder b = new StringBuilder();
        for (Component k : c.getComponents()) {
            if (k instanceof javax.swing.JLabel) {
                b.append(((javax.swing.JLabel) k).getText()).append('\n');
            } else if (k instanceof javax.swing.text.JTextComponent) {
                b.append(((javax.swing.text.JTextComponent) k).getText()).append('\n');
            }
            if (k instanceof Container) {
                b.append(text((Container) k));
            }
        }
        return b.toString();
    }

    /** The text of the first dialog that shows up within 10 s (closed after reading), or "" */
    static String dialog() throws Exception {
        for (int i = 0; i < 100; i++) {
            Thread.sleep(100);
            final String[] got = {null};
            SwingUtilities.invokeAndWait(new Runnable() {

                public void run() {
                    for (Window w : Window.getWindows()) {
                        if (w instanceof JDialog && w.isShowing()) {
                            got[0] = ((JDialog) w).getTitle() + "\n" + text(((JDialog) w).getContentPane());
                            w.dispose();
                            return;
                        }
                    }
                }
            });
            if (got[0] != null) {
                return got[0];
            }
        }
        return "";
    }

    public static void main(String[] a) throws Exception {
        need(!AlcUpdater.dir().exists(), "runs with no update folder");
        final String body = "\uFEFFMenu test release";
        HttpServer srv = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        srv.createContext("/latest", ex -> {
            byte[] b = ("{\"tag_name\": \"v2099.1.1\", \"name\": \"Kinseam 2099.1.1\", \"body\": \""
                    + body + "\", \"assets\": []}").getBytes("UTF-8");
            ex.sendResponseHeaders(200, b.length);
            try (OutputStream o = ex.getResponseBody()) {
                o.write(b);
            }
        });
        srv.start();
        System.setProperty("kinseam.updateFeed", "http://127.0.0.1:" + srv.getAddress().getPort() + "/latest");

        AlcUpdateFeed.Release r = AlcUpdateFeed.latest(AlcUpdateFeed.feed());
        need(r != null && r.notes.equals("Menu test release"), "notes lose PowerShell's byte order mark (" + (r == null ? null : r.notes.length()) + " chars)");

        new Thread(() -> {
            try {
                SwingUtilities.invokeAndWait(AlcUpdater::installFromMenu);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }).start();
        String d = dialog();
        need(!d.contains("New versions go in"), "an empty update folder doesn't just say \"up to date\"");
        need(d.contains("2099.1.1"), "it asks the release feed and shows what it found: " + d.replace('\n', ' ').trim());
        srv.stop(0);
        System.out.println(fails == 0 ? "UPDATE MENU CHECKS OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
