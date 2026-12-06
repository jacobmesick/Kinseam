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
    private static long windowStart = System.currentTimeMillis();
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
                    try {
                        super.dispatchEvent(e);
                    } finally {
                        event(e, System.nanoTime() - t0);
                    }
                }
            });
        } catch (Throwable t) {
            System.err.println("Kinseam frame report: event timing unavailable - " + t);
        }
        javax.swing.Timer writer = new javax.swing.Timer((int) WINDOW_MS, new java.awt.event.ActionListener() {

            public void actionPerformed(java.awt.event.ActionEvent e) {
                write();
            }
        });
        writer.setRepeats(true);
        writer.start();
    }

    private static void event(AWTEvent e, long nanos) {
        edtNanos += nanos;
        String kind;
        int id = e.getID();
        if (e instanceof java.awt.event.InvocationEvent) {
            kind = "tasks";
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

    /** Time one named part of a frame (Swing thread) */
    static void part(String name, long nanos) {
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
        long now = System.currentTimeMillis();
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

        // one line for the history
        String top = list.isEmpty() ? "-" : list.get(0).getKey() + " " + String.format("%.0f", list.get(0).getValue()[0] / 1e6 / secs);
        String line = String.format("%s fps=%.1f busy=%.0f%% gc=%.0f shapes=%d res=%d%% gpu=%s top=%s",
                stamp, fps, edtNanos / 1e7 / secs, gcMsPerSec, shapes, c == null ? 100 : Math.round(c.getRenderScale() * 100),
                AlcGpu.isActive() ? "on" : "off", top);

        parts.clear();
        events.clear();
        edtNanos = ticks = tickMaxNanos = queueNanos = queueMaxNanos = 0;
        windowStart = now;
        save(r.toString(), line);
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
