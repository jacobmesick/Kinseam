/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

/** Kinseam performance counters (shown in the Layers window). */
public final class AlcPerf {

    private static long renders, renderNanos, paints, sends, sendNanos, windowStart = AlcTime.ms();
    private static volatile float rendersPerSec, msPerRender, paintsPerSec, sendsPerSec, msPerSend;

    private AlcPerf() {
    }

    static void render(long nanos) {
        renders++;
        renderNanos += nanos;
        roll();
    }

    /** One Spout frame sent (time spent preparing and sending it) */
    static synchronized void spout(long nanos) {
        sends++;
        sendNanos += nanos;
        roll();
    }

    static void paint() {
        paints++;
        roll();
    }

    private static void roll() {
        long now = AlcTime.ms();
        long dt = now - windowStart;
        if (dt >= 1000) {
            rendersPerSec = renders * 1000f / dt;
            msPerRender = renders == 0 ? 0 : renderNanos / 1e6f / renders;
            paintsPerSec = paints * 1000f / dt;
            sendsPerSec = sends * 1000f / dt;
            msPerSend = sends == 0 ? 0 : sendNanos / 1e6f / sends;
            renders = renderNanos = paints = sends = sendNanos = 0;
            windowStart = now;
            if (System.getProperty("alchemy.perf") != null) {
                System.out.println(String.format("perf: %.0f full renders/s, %.1f ms each, %.0f repaints/s, %.0f spout sends/s, %.2f ms each, %d shapes, %d cached",
                        rendersPerSec, msPerRender, paintsPerSec, sendsPerSec, msPerSend, Alchemy.canvas == null ? 0 : Alchemy.canvas.shapes.size(),
                        Alchemy.canvas == null ? 0 : Alchemy.canvas.getCachedCount()));
            }
        }
    }

    public static float getRendersPerSecond() {
        return rendersPerSec;
    }

    public static float getMsPerRender() {
        return msPerRender;
    }

    public static float getSpoutSendsPerSecond() {
        return sendsPerSec;
    }

    public static float getMsPerSpoutSend() {
        return msPerSend;
    }

    public static float getRepaintsPerSecond() {
        return paintsPerSec;
    }

    // Brush Lab strokes laid out again (their shapes recomputed), and the ones a frame left as they were
    private static long labLayouts, labKept, labStart = AlcTime.ms(), labLast;
    private static volatile float labLayoutsPerSec, labKeptPerSec;

    /** Brush Lab laid out this many strokes again, and kept this many that had not changed */
    public static synchronized void lab(int laidOut, int kept) {
        labLayouts += laidOut;
        labKept += kept;
        labLast = AlcTime.ms();
        rollLab();
    }

    private static void rollLab() {
        long now = AlcTime.ms(), dt = now - labStart;
        if (dt >= 1000) {
            labLayoutsPerSec = labLayouts * 1000f / dt;
            labKeptPerSec = labKept * 1000f / dt;
            labLayouts = labKept = 0;
            labStart = now;
        }
    }

    /** Brush Lab strokes laid out again per second (0 once it stops being told) */
    public static synchronized float getLabLayoutsPerSecond() {
        rollLab();
        return AlcTime.ms() - labLast > 2000 ? 0 : labLayoutsPerSec;
    }

    /** Brush Lab strokes with Live wires a second that were left as they were: nothing they show had changed */
    public static synchronized float getLabKeptPerSecond() {
        rollLab();
        return AlcTime.ms() - labLast > 2000 ? 0 : labKeptPerSec;
    }
}
