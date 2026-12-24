/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

/**
 * Kinseam: how long the Swing thread (which draws) was held up. A small timer ticks every
 * few milliseconds; the longest gap between two ticks since the last read is the worst stall.
 * Costs one timer event per tick.
 */
public final class AlcStallMeter {

    private static long last, worst;
    private static javax.swing.Timer timer;

    private AlcStallMeter() {
    }

    /** start ticking (once) */
    static synchronized void start() {
        if (timer != null) {
            return;
        }
        last = System.nanoTime();
        timer = new javax.swing.Timer(4, new java.awt.event.ActionListener() {

            public void actionPerformed(java.awt.event.ActionEvent e) {
                tick(System.nanoTime());
            }
        });
        timer.setCoalesce(true);
        timer.start();
    }

    /** a tick at this time (nanoseconds) */
    static synchronized void tick(long now) {
        long gap = now - last;
        if (gap > worst) {
            worst = gap;
        }
        last = now;
    }

    /** the longest stall since the last read, in milliseconds, and start again */
    static synchronized long takeWorstMs() {
        long w = Math.max(worst, System.nanoTime() - last);
        worst = 0;
        return w / 1000000L;
    }
}
