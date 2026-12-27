package org.alchemy.core;

import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.io.File;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.swing.JButton;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/** A file window never freezes the drawing while Windows wakes a sleeping or network drive. */
public class FileWindowCheck {

    static int fails, ticks;
    static long lastTick, longest;
    static boolean sawWindow;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        fails += ok ? 0 : 1;
    }

    static JButton button(Container c) {
        for (Component k : c.getComponents()) {
            JButton b = k instanceof JButton ? (JButton) k : k instanceof Container ? button((Container) k) : null;
            if (b != null) {
                return b;
            }
        }
        return null;
    }

    static Runnable slow(final AtomicInteger asked, final int... ms) {
        return () -> {
            int n = asked.getAndIncrement();
            try {
                Thread.sleep(ms[Math.min(n, ms.length - 1)]);
            } catch (InterruptedException e) {
            }
        };
    }

    /** ready() on the Swing thread: what it said, and how long it took */
    static long[] ready(final boolean cancel) throws Exception {
        final long[] out = new long[2];
        SwingUtilities.invokeAndWait(() -> {
            ticks = 0;
            longest = 0;
            sawWindow = false;
            lastTick = System.nanoTime();
            Timer t = new Timer(16, e -> {
                long now = System.nanoTime();
                longest = Math.max(longest, (now - lastTick) / 1000000);
                lastTick = now;
                ticks++;
                for (Window w : Window.getWindows()) {
                    if (w.isShowing()) {
                        sawWindow = true;
                        if (cancel && ticks > 20) {
                            button(w).doClick();
                        }
                    }
                }
            });
            t.start();
            long t0 = System.nanoTime();
            out[0] = AlcFileChooser.ready() ? 1 : 0;
            out[1] = (System.nanoTime() - t0) / 1000000;
            t.stop();
        });
        return out;
    }

    static Object folders() throws Exception {
        final Object[] o = new Object[1];
        SwingUtilities.invokeAndWait(() -> o[0] = new AlcFileChooser(new File(".")).getClientProperty("FileChooser.useShellFolder"));
        return o[0];
    }

    public static void main(String[] a) throws Exception {
        long[] r = ready(false);
        need(r[0] == 1 && r[1] < 5000, "the real question to the system is answered (" + r[1] + " ms)");
        AlcFileChooser.slowMs = 300;
        AtomicInteger n = new AtomicInteger();
        AlcFileChooser.asking = slow(n, 5);
        r = ready(false);
        need(r[0] == 1 && r[1] < 150 && !sawWindow && n.get() == 1, "drives awake: straight on, no waiting window (" + r[1] + " ms)");
        need(folders() == null, "and the file window lists the drives as always");

        n = new AtomicInteger();
        AlcFileChooser.asking = slow(n, 1500, 5);
        r = ready(false);
        need(r[0] == 1 && r[1] >= 1400 && r[1] < 2500, "a drive that takes 1.5 s to wake is waited for (" + r[1] + " ms)");
        need(sawWindow && ticks > 50 && longest < 800, "with a window saying so, and the drawing going on (" + ticks + " ticks, longest gap " + longest + " ms)");
        need(folders() == null, "awake again: the file window lists the drives as always");

        n = new AtomicInteger();
        AlcFileChooser.asking = slow(n, 1200, 5);
        r = ready(true);
        need(r[0] == 0 && r[1] < 1000, "Cancel gives up at once (" + r[1] + " ms)");
        r = ready(false);
        need(r[0] == 1 && n.get() == 2, "trying again joins the question already asked");

        n = new AtomicInteger();
        AlcFileChooser.asking = slow(n, 700);
        r = ready(false);
        need(r[0] == 1 && Boolean.FALSE.equals(folders()), "a drive that stays slow: the file window opens without asking for it");
        AlcFileChooser.asking = slow(new AtomicInteger(), 5);
        ready(false);
        need(folders() == null, "and lists the drives again once it is quick");
        AlcFileChooser.asking = () -> {
            throw new IllegalStateException("the system said no");
        };
        r = ready(false);
        need(r[0] == 1, "an error while asking doesn't stop the file window");

        // every place that opens a file window asks first
        for (String root : new String[]{"src", "modules", "modules-2.0"}) {
            if (!new File(root).isDirectory()) {
                continue;
            }
            List<File> files;
            try (Stream<java.nio.file.Path> s = Files.walk(new File(root).toPath())) {
                files = s.map(p -> p.toFile()).filter(f -> f.getName().endsWith(".java")).collect(Collectors.toList());
            }
            for (File f : files) {
                String t = new String(Files.readAllBytes(f.toPath()), "ISO-8859-1");
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("new (Alc|J)FileChooser(\\.Plain)?\\(").matcher(t);
                while (m.find()) {
                    int from = Math.max(0, m.start() - 420);
                    if (!t.substring(from, m.start()).contains("AlcFileChooser.ready()") || m.group(1).equals("J")) {
                        need(false, f.getName() + " opens a file window without asking first");
                    }
                }
            }
        }
        System.out.println(fails == 0 ? "FILE WINDOW OK" : "FILE WINDOW FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
