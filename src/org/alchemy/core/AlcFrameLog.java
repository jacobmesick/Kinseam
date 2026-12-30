/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.AWTEvent;
import java.awt.EventQueue;
import java.awt.Toolkit;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Kinseam frame report: where each second of the Swing thread goes (brush animation, music
 * movement, drawing, screen, Spout, input, everything else), written every two seconds to
 * kinseam-perf.txt in the Kinseam folder, with a one-line history in kinseam-perf-log.txt.
 *
 * Everything here is cheap: a few nanoTime calls per frame and one small file write every
 * two seconds. Start Kinseam with -Dkinseam.noFrameLog=true to turn it off.
 */
public final class AlcFrameLog {

    public static final boolean ON = !Boolean.getBoolean("kinseam.noFrameLog");
    private static final long WINDOW_MS = 2000;
    private static final long LOG_MAX_BYTES = 2L * 1024 * 1024;

    // accumulated in the current window (Swing thread, except where noted)
    private static final Map<String, long[]> parts = new HashMap<String, long[]>();   // name -> {nanos, count}
    private static long edtNanos, ticks, tickMaxNanos, queueNanos, queueMaxNanos;
    private static final Map<String, long[]> events = new HashMap<String, long[]>();
    /** Swing tasks by what posted them (the runnable's class), so "other tasks" can be told apart */
    private static final Map<String, long[]> taskKinds = new HashMap<String, long[]>();
    /** Pieces inside measured parts (not added to the totals: they are already counted) */
    private static final Map<String, long[]> details = new HashMap<String, long[]>();
    /** Swing repaints: who asked (component class -> requests), and the time spent repainting windows */
    private static final Map<String, long[]> repaintAsks = new HashMap<String, long[]>();
    private static long repaintNanos, repaintRuns;
    private static long windowStart = AlcTime.ms();
    private static long gcStart = gcMillis(), cpuStart = cpuNanos();
    private static boolean installed;
    private static final File DIR = new File(System.getProperty("user.dir", "."));

    private AlcFrameLog() {
    }

    /** Hook the Swing event queue (once, at start up) */
    static synchronized void install() {
        if (!ON || installed) {
            return;
        }
        installed = true;
        try {
            Toolkit.getDefaultToolkit().getSystemEventQueue().push(new EventQueue() {

                @Override
                protected void dispatchEvent(AWTEvent e) {
                    long t0 = System.nanoTime();
                    int depth = ++dispatchDepth;
                    if (depth == 1) {
                        edt = Thread.currentThread();
                        eventStart = t0;
                        sampled = false;
                    }
                    try {
                        AlcInputLog.event(e);
                    } catch (RuntimeException ignored) {
                        // a log must never get in the way
                    }
                    try {
                        super.dispatchEvent(e);
                    } finally {
                        long took = System.nanoTime() - t0;
                        dispatchDepth--;
                        if (depth == 1) {
                            eventStart = 0;
                            if (took >= STALL_NANOS) {
                                stall(e, took);
                                if (took >= SHOW_PAUSE_NANOS) {
                                    AlcBusy.paused(took / 1000000L, null);   // a hitch you could see: say so
                                }
                            }
                        }
                        event(e, took);
                    }
                }
            });
            Thread watch = new Thread(new Runnable() {

                public void run() {
                    watchStalls();
                }
            }, "Kinseam stall watch");
            watch.setDaemon(true);
            watch.start();
        } catch (Throwable t) {
            System.err.println("Kinseam frame report: event timing unavailable - " + t);
        }
        try {
            javax.swing.RepaintManager.setCurrentManager(new javax.swing.RepaintManager() {

                @Override
                public void addDirtyRegion(javax.swing.JComponent c, int x, int y, int w, int h) {
                    if (javax.swing.SwingUtilities.isEventDispatchThread()) {
                        count(repaintAsks, ownerName(c), 0);
                    }
                    super.addDirtyRegion(c, x, y, w, h);
                }

                @Override
                public void paintDirtyRegions() {
                    long t0 = System.nanoTime();
                    try {
                        super.paintDirtyRegions();
                    } finally {
                        repaintNanos += System.nanoTime() - t0;
                        repaintRuns++;
                    }
                }
            });
        } catch (Throwable t) {
            System.err.println("Kinseam frame report: repaint timing unavailable - " + t);
        }
        javax.swing.Timer writer = new javax.swing.Timer((int) WINDOW_MS, new java.awt.event.ActionListener() {

            public void actionPerformed(java.awt.event.ActionEvent e) {
                write();
                AlcInputLog.tick();
            }
        });
        writer.setRepeats(true);
        writer.start();
    }

    // ---------------------------------------------------------------- stalls

    /** a single Swing task this long holds the drawing up: note it, and what the Swing thread was doing */
    static final long STALL_NANOS = 120000000L;
    /** a pause this long shows in the status ("Paused 0.3 s"); shorter ones are only logged */
    static final long SHOW_PAUSE_NANOS = 250000000L;
    private static volatile long eventStart;
    private static volatile Thread edt;
    private static volatile boolean sampled;
    private static volatile String sample;
    private static int dispatchDepth;
    private static final long STALL_FILE_MAX = 400000;

    /** while a Swing task runs past the stall time, keep where the Swing thread was in it */
    private static void watchStalls() {
        while (true) {
            try {
                Thread.sleep(25);
            } catch (InterruptedException ex) {
                return;
            }
            long s0 = eventStart;
            Thread t = edt;
            if (s0 != 0 && t != null && !sampled && System.nanoTime() - s0 > STALL_NANOS * 3 / 4) {
                sample = where(t.getStackTrace());
                sampled = true;
            }
        }
    }

    /** the Kinseam lines of a stack (the rest only where Kinseam's run out), innermost first */
    static String where(StackTraceElement[] st) {
        StringBuilder b = new StringBuilder();
        int kept = 0;
        for (StackTraceElement e : st) {
            boolean ours = e.getClassName().startsWith("org.alchemy");
            if (ours || kept == 0 && b.length() < 400) {
                b.append("      at ").append(e).append('\n');
                if (ours && ++kept >= 14) {
                    break;
                }
            }
        }
        return b.toString();
    }

    /** a Swing task held the drawing up: one entry in kinseam-stalls.txt */
    private static void stall(AWTEvent e, long nanos) {
        String what = e instanceof java.awt.event.InvocationEvent ? "task " + taskName((java.awt.event.InvocationEvent) e)
                : e.getClass().getSimpleName() + " on " + e.getSource().getClass().getSimpleName();
        if (nanos >= 300 * 1000000L) {
            AlcShowLog.note("The drawing was held up for " + nanos / 1000000L + " ms: " + what);
        }
        String brush = "";
        try {
            brush = "  brush: " + AlcRecipes.current();
        } catch (Throwable ignored) {
        }
        final String entry = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new java.util.Date()) + "  held the drawing "
                + nanos / 1000000L + " ms: " + what + brush + "\n" + (sampled && sample != null ? sample : "");
        sample = null;
        Thread w = new Thread(new Runnable() {

            public void run() {
                writeStall(entry);
            }
        }, "Kinseam stall note");
        w.setDaemon(true);
        w.start();
    }

    private static synchronized void writeStall(String entry) {
        try {
            java.io.File f = new java.io.File(DIR, "kinseam-stalls.txt");
            if (f.length() > STALL_FILE_MAX) {
                java.io.File old = new java.io.File(DIR, "kinseam-stalls.old.txt");
                old.delete();
                f.renameTo(old);
            }
            java.nio.file.Files.write(f.toPath(), entry.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        } catch (Exception ignored) {
        }
    }

    private static void event(AWTEvent e, long nanos) {
        edtNanos += nanos;
        String kind;
        int id = e.getID();
        if (e instanceof java.awt.event.InvocationEvent) {
            kind = "tasks";
            count(taskKinds, taskName((java.awt.event.InvocationEvent) e), nanos);
        } else if (e instanceof java.awt.event.PaintEvent) {
            kind = "screen paint (window)";
        } else if (e instanceof java.awt.event.MouseEvent) {
            kind = "pen / mouse input";
        } else if (e instanceof java.awt.event.KeyEvent) {
            kind = "keyboard";
        } else if (e instanceof java.awt.event.ActionEvent) {
            kind = "menus / buttons";
        } else {
            kind = "window events";
        }
        long[] a = events.get(kind);
        if (a == null) {
            events.put(kind, a = new long[2]);
        }
        a[0] += nanos;
        a[1]++;
    }

    private static void count(Map<String, long[]> m, String name, long nanos) {
        long[] a = m.get(name);
        if (a == null) {
            m.put(name, a = new long[2]);
        }
        a[0] += nanos;
        a[1]++;
    }

    /** What posted a Swing task: the class of its runnable, read from the event's description */
    static String taskName(java.awt.event.InvocationEvent e) {
        String p = e.paramString();
        int i = p.indexOf("runnable=");
        if (i < 0) {
            return "other";
        }
        int end = p.indexOf(',', i);
        String r = p.substring(i + 9, end < 0 ? p.length() : end);
        int at = r.indexOf('@');
        if (at > 0) {
            r = r.substring(0, at);
        }
        return shortName(r);
    }

    /** A class name without its package, anonymous parts named by their outer class */
    static String shortName(String n) {
        if (n.startsWith("javax.swing.RepaintManager")) {
            return "Swing repainting";
        }
        if (n.startsWith("javax.swing.Timer") || n.startsWith("javax.swing.TimerQueue")) {
            return "Swing timers";
        }
        int lambda = n.indexOf("$$Lambda");
        if (lambda > 0) {
            n = n.substring(0, lambda) + " (lambda)";
        }
        int dot = n.lastIndexOf('.', n.indexOf(' ') > 0 ? n.indexOf(' ') : n.length());
        return dot >= 0 ? n.substring(dot + 1) : n;
    }

    /** The Kinseam window part a component belongs to (its nearest named panel), for repaint counts */
    private static String ownerName(java.awt.Component c) {
        String own = c.getClass().getName();
        java.awt.Component k = c;
        while (k != null) {
            String n = k.getClass().getName();
            if (n.startsWith("org.alchemy")) {
                own = n;
                break;
            }
            k = k.getParent();
        }
        String s = shortName(own);
        return s.equals(c.getClass().getSimpleName()) ? s : s + " / " + c.getClass().getSimpleName();
    }

    /** Time a piece inside a measured part (shown on its own, not added to the totals) */
    static void detail(String name, long nanos) {
        if (!ON) {
            return;
        }
        count(details, name, nanos);
    }

    /** Time one named part of a frame (Swing thread) */
    static void part(String name, long nanos) {
        AlcStrokeRoom.part(name, nanos);
        if (!ON) {
            return;
        }
        long[] a = parts.get(name);
        if (a == null) {
            parts.put(name, a = new long[2]);
        }
        a[0] += nanos;
        a[1]++;
    }

    /** A frame clock tick: how long it waited for the Swing thread, and how long it took */
    static void tick(long queuedNanos, long tickNanos) {
        if (!ON) {
            return;
        }
        ticks++;
        queueNanos += queuedNanos;
        queueMaxNanos = Math.max(queueMaxNanos, queuedNanos);
        tickMaxNanos = Math.max(tickMaxNanos, tickNanos);
    }

    /** A readable name for a timer: the brush or class it belongs to */
    static String nameOf(javax.swing.Timer t) {
        java.awt.event.ActionListener[] l = t.getActionListeners();
        if (l.length == 0) {
            return "timer";
        }
        String n = l[0].getClass().getName();
        int dollar = n.indexOf('$');
        if (dollar > 0) {
            n = n.substring(0, dollar);
        }
        String pkg = n.substring(0, Math.max(0, n.lastIndexOf('.')));
        String cls = n.substring(n.lastIndexOf('.') + 1);
        if (pkg.startsWith("org.alchemy.create") || pkg.startsWith("org.alchemy.affect")) {
            return "brush: " + cls;
        }
        if (cls.equals("AlcMusic")) {
            return "music movement (AlcMusic)";
        }
        return cls;
    }

    // ------------------------------------------------------------ the report

    private static void write() {
        long now = AlcTime.ms();
        double secs = Math.max(0.001, (now - windowStart) / 1000.0);
        long gc = gcMillis(), cpu = cpuNanos();
        double gcMsPerSec = (gc - gcStart) / secs;
        double cpuPct = cpu < 0 || cpuStart < 0 ? -1 : (cpu - cpuStart) / 1e7 / secs / Runtime.getRuntime().availableProcessors();
        gcStart = gc;
        cpuStart = cpu;

        StringBuilder r = new StringBuilder();
        String stamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date(now));
        AlcFrameClock clock = AlcFrameClock.get();
        double fps = ticks / secs;
        AlcCanvas c = Alchemy.canvas;
        int shapes = c == null ? 0 : c.shapes.size();
        r.append("Kinseam frame report  ").append(stamp).append("  (last ").append(String.format("%.1f", secs)).append(" s)\n\n");
        r.append(String.format("Frame clock: %.1f ticks per second (cap %d) - slowest frame %.1f ms%n", fps, c == null ? 0 : c.getMaxFps(), tickMaxNanos / 1e6));
        r.append(String.format("Canvas frames drawn: %.1f per second, %.1f ms each.  Screen repaints: %.1f per second%n",
                AlcPerf.getRendersPerSecond(), AlcPerf.getMsPerRender(), AlcPerf.getRepaintsPerSecond()));
        r.append(String.format("Swing thread busy: %.0f%% of the time (%.0f ms per second)%n", edtNanos / 1e7 / secs, edtNanos / 1e6 / secs));
        r.append(String.format("Waiting for the Swing thread before a frame: %.1f ms average, %.1f ms worst%n",
                ticks == 0 ? 0 : queueNanos / 1e6 / ticks, queueMaxNanos / 1e6));
        r.append(String.format("Garbage collection: %.0f ms per second.  Processor: %s%n", gcMsPerSec,
                cpuPct < 0 ? "n/a" : String.format("%.0f%% of all cores", cpuPct)));
        r.append(String.format("Canvas: %d shapes, %d strokes, live resolution %d%%%n", shapes,
                AlcLayerLimit.get().getStrokeCount(), c == null ? 100 : Math.round(c.getRenderScale() * 100)));
        r.append(String.format("New engine: %s; %d shapes from points, %d from outlines (%d packed), %d outlines built in all%n",
                AlcInk.wanted() ? "on" : "off", AlcGpuInk.inks, AlcGpuInk.outlines, AlcGpuInk.packed, AlcInk.OUTLINES.get()));
        r.append(String.format("Stroke room: %d drawn, %d covered, room for %d%n",
                AlcStrokeRoom.get().getShown(), AlcStrokeRoom.get().getHidden(), AlcStrokeRoom.get().getRoom()));
        r.append(String.format("Brush Lab: %.0f strokes recomputed a second, %.0f left as they were (nothing they show changed)%n",
                AlcPerf.getLabLayoutsPerSecond(), AlcPerf.getLabKeptPerSecond()));
        r.append("Drawing: ").append(AlcGpu.status().replace("<br>", "\n         ")).append("\n");

        r.append("\nPer second, by part of the frame (ms total / times / ms each):\n");
        List<Map.Entry<String, long[]>> list = new ArrayList<Map.Entry<String, long[]>>(parts.entrySet());
        sort(list);
        long tickParts = 0;
        for (Map.Entry<String, long[]> e : list) {
            long[] a = e.getValue();
            tickParts += a[0];
            r.append(String.format("  %-40s %7.1f  %5.0f  %6.2f%n", e.getKey(), a[0] / 1e6 / secs, a[1] / secs, a[1] == 0 ? 0 : a[0] / 1e6 / a[1]));
        }
        r.append("\nSwing thread, by kind of work (ms per second):\n");
        List<Map.Entry<String, long[]>> ev = new ArrayList<Map.Entry<String, long[]>>(events.entrySet());
        sort(ev);
        for (Map.Entry<String, long[]> e : ev) {
            long[] a = e.getValue();
            long ns = a[0];
            String name = e.getKey();
            if (name.equals("tasks")) {
                ns = Math.max(0, ns - tickParts);
                name = "other tasks (not the frame clock)";
            }
            r.append(String.format("  %-40s %7.1f  %5.0f%n", name, ns / 1e6 / secs, a[1] / secs));
        }
        r.append(String.format("  %-40s %7.1f%n", "measured parts (listed above)", tickParts / 1e6 / secs));
        r.append("\nSwing tasks by what posted them (ms per second / times):\n");
        appendTop(r, taskKinds, secs, 12);
        r.append(String.format("%nRepainting windows: %.1f ms per second over %.0f runs (includes the canvas paint)%n",
                repaintNanos / 1e6 / secs, repaintRuns / secs));
        r.append("Repaint requests by window part (per second):\n");
        List<Map.Entry<String, long[]>> asks = new ArrayList<Map.Entry<String, long[]>>(repaintAsks.entrySet());
        Collections.sort(asks, new Comparator<Map.Entry<String, long[]>>() {

            public int compare(Map.Entry<String, long[]> a, Map.Entry<String, long[]> b) {
                return Long.compare(b.getValue()[1], a.getValue()[1]);
            }
        });
        for (int i = 0; i < asks.size() && i < 12; i++) {
            r.append(String.format("  %-56s %6.0f%n", asks.get(i).getKey(), asks.get(i).getValue()[1] / secs));
        }
        if (!details.isEmpty()) {
            r.append("\nPieces inside the parts above (ms per second / times / ms each):\n");
            List<Map.Entry<String, long[]>> dl = new ArrayList<Map.Entry<String, long[]>>(details.entrySet());
            sort(dl);
            for (Map.Entry<String, long[]> e : dl) {
                long[] a = e.getValue();
                r.append(String.format("  %-40s %7.1f  %5.0f  %6.2f%n", e.getKey(), a[0] / 1e6 / secs, a[1] / secs, a[1] == 0 ? 0 : a[0] / 1e6 / a[1]));
            }
        }

        // one line for the history
        String top = list.isEmpty() ? "-" : list.get(0).getKey() + " " + String.format("%.0f", list.get(0).getValue()[0] / 1e6 / secs);
        String line = String.format("%s fps=%.1f busy=%.0f%% gc=%.0f shapes=%d res=%d%% gpu=%s top=%s",
                stamp, fps, edtNanos / 1e7 / secs, gcMsPerSec, shapes, c == null ? 100 : Math.round(c.getRenderScale() * 100),
                AlcGpu.isActive() ? "on" : "off", top);

        parts.clear();
        events.clear();
        taskKinds.clear();
        details.clear();
        repaintAsks.clear();
        repaintNanos = repaintRuns = 0;
        edtNanos = ticks = tickMaxNanos = queueNanos = queueMaxNanos = 0;
        windowStart = now;
        save(r.toString(), line);
    }

    private static void appendTop(StringBuilder r, Map<String, long[]> m, double secs, int max) {
        List<Map.Entry<String, long[]>> l = new ArrayList<Map.Entry<String, long[]>>(m.entrySet());
        sort(l);
        for (int i = 0; i < l.size() && i < max; i++) {
            long[] a = l.get(i).getValue();
            r.append(String.format("  %-40s %7.1f  %5.0f%n", l.get(i).getKey(), a[0] / 1e6 / secs, a[1] / secs));
        }
    }

    private static void sort(List<Map.Entry<String, long[]>> l) {
        Collections.sort(l, new Comparator<Map.Entry<String, long[]>>() {

            public int compare(Map.Entry<String, long[]> a, Map.Entry<String, long[]> b) {
                return Long.compare(b.getValue()[0], a.getValue()[0]);
            }
        });
    }

    private static void save(final String report, final String line) {
        // off the Swing thread
        new Thread(new Runnable() {

            public void run() {
                try {
                    File f = new File(DIR, "kinseam-perf.txt");
                    File tmp = new File(DIR, "kinseam-perf.tmp");
                    PrintWriter w = new PrintWriter(new OutputStreamWriter(new FileOutputStream(tmp), "UTF-8"));
                    w.print(report);
                    w.close();
                    if (!tmp.renameTo(f)) {
                        f.delete();
                        tmp.renameTo(f);
                    }
                    File log = new File(DIR, "kinseam-perf-log.txt");
                    if (log.length() > LOG_MAX_BYTES) {
                        File old = new File(DIR, "kinseam-perf-log.old.txt");
                        old.delete();
                        log.renameTo(old);
                    }
                    PrintWriter lw = new PrintWriter(new OutputStreamWriter(new FileOutputStream(log, true), "UTF-8"));
                    lw.println(line);
                    lw.close();
                } catch (Exception e) {
                    // a report must never disturb the show
                }
            }
        }, "Kinseam frame report").start();
    }

    private static long gcMillis() {
        long t = 0;
        for (GarbageCollectorMXBean b : ManagementFactory.getGarbageCollectorMXBeans()) {
            t += Math.max(0, b.getCollectionTime());
        }
        return t;
    }

    private static long cpuNanos() {
        try {
            java.lang.management.OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean();
            if (os instanceof com.sun.management.OperatingSystemMXBean) {
                return ((com.sun.management.OperatingSystemMXBean) os).getProcessCpuTime();
            }
        } catch (Throwable t) {
        }
        return -1;
    }
}
