package org.alchemy.core;

import com.sun.net.httpserver.HttpServer;
import java.awt.Window;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.JDialog;
import javax.swing.SwingUtilities;

/**
 * Kinseam test: the updater's small things. An applied update's copy in update/ is tidied away (and
 * only the newest backups kept); a second Check for updates while one is running starts nothing new;
 * Kinseam asks the system for its proxy unless told otherwise. Run from an empty folder on a display.
 */
public class UpdateMinorsCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static void put(String path, String text) throws Exception {
        File f = new File(path);
        if (f.getParentFile() != null) {
            f.getParentFile().mkdirs();
        }
        try (OutputStream o = new FileOutputStream(f)) {
            o.write(text.getBytes("UTF-8"));
        }
    }

    static int dialogs() throws Exception {
        final int[] n = {0};
        SwingUtilities.invokeAndWait(() -> {
            for (Window w : Window.getWindows()) {
                if (w instanceof JDialog && w.isShowing()) {
                    n[0]++;
                }
            }
        });
        return n[0];
    }

    static void closeDialogs() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (Window w : Window.getWindows()) {
                if (w instanceof JDialog) {
                    w.dispose();
                }
            }
        });
    }

    public static void main(String[] a) throws Exception {
        need(!AlcUpdater.dir().exists(), "runs with no update folder");

        // --- an applied update is tidied away
        put("Kinseam.jar", "jar A");
        put("modules/m.zip", "module M");
        put("update/Kinseam.jar", "jar A");
        put("update/modules/m.zip", "module M");
        put("update/notes.txt", "notes of the applied update");
        for (int i = 1; i <= 5; i++) {
            put("update/backups/2026-01-0" + i + "_000000/Kinseam.jar", "old " + i);
        }
        AlcUpdater.tidy();
        need(!new File("update/Kinseam.jar").exists() && !new File("update/modules").exists(),
                "the copy of an update that is already installed is removed");
        need(!new File("update/notes.txt").exists(), "and its notes");
        String[] kept = new File("update/backups").list();
        java.util.Arrays.sort(kept);
        need(kept.length == 3 && kept[0].startsWith("2026-01-03") && kept[2].startsWith("2026-01-05"),
                "only the 3 newest backups are kept: " + String.join(", ", kept));
        need(new File("Kinseam.jar").isFile() && new File("modules/m.zip").isFile(), "the installed files are untouched");

        // --- an update still waiting is left alone
        put("update/Kinseam.jar", "jar B");
        put("update/modules/m.zip", "module M");
        put("update/notes.txt", "notes of the waiting update");
        AlcUpdater.tidy();
        need(new File("update/Kinseam.jar").isFile() && new File("update/modules/m.zip").isFile()
                && new File("update/notes.txt").isFile(), "an update that is still waiting is left alone");
        new File("update/Kinseam.jar").delete();
        new File("update/modules/m.zip").delete();
        new File("update/modules").delete();
        new File("update/notes.txt").delete();

        // --- one check at a time
        final AtomicInteger hits = new AtomicInteger();
        HttpServer srv = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        srv.createContext("/latest", ex -> {
            hits.incrementAndGet();
            try {
                Thread.sleep(1500);
            } catch (InterruptedException e) {
            }
            byte[] b = "{\"tag_name\": \"v0.0.1\", \"name\": \"Kinseam 0.0.1\", \"body\": \"old\", \"assets\": []}".getBytes("UTF-8");
            ex.sendResponseHeaders(200, b.length);
            try (OutputStream o = ex.getResponseBody()) {
                o.write(b);
            }
        });
        srv.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        srv.start();
        System.setProperty("kinseam.updateFeed", "http://127.0.0.1:" + srv.getAddress().getPort() + "/latest");
        int notes = AlcNote.count;
        SwingUtilities.invokeAndWait(AlcUpdateCheck::checkFromMenu);
        Thread.sleep(200);
        SwingUtilities.invokeAndWait(AlcUpdateCheck::checkFromMenu);
        SwingUtilities.invokeAndWait(AlcUpdater::installFromMenu);
        Thread.sleep(3000);
        need(hits.get() == 1, "three clicks while a check runs ask the feed once (" + hits.get() + ")");
        // "up to date" is a note now (AlcNote), other answers are message boxes: one answer in all
        int answers = dialogs() + AlcNote.count - notes;
        need(answers == 1, "and give one answer (" + dialogs() + " windows, " + (AlcNote.count - notes) + " notes)");
        closeDialogs();
        SwingUtilities.invokeAndWait(AlcUpdateCheck::checkFromMenu);
        Thread.sleep(2500);
        need(hits.get() == 2, "once it has answered, Check for updates works again (" + hits.get() + ")");
        closeDialogs();
        srv.stop(0);

        // --- the system's proxy
        System.clearProperty("java.net.useSystemProxies");
        AlcUpdateFeed.useSystemProxies();
        need("true".equals(System.getProperty("java.net.useSystemProxies")), "Kinseam uses the computer's proxy settings");
        System.setProperty("java.net.useSystemProxies", "false");
        AlcUpdateFeed.useSystemProxies();
        need("false".equals(System.getProperty("java.net.useSystemProxies")), "unless it was started with useSystemProxies=false");

        System.out.println(fails == 0 ? "UPDATE MINORS CHECKS OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
