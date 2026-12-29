/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.locks.LockSupport;
import javax.swing.SwingUtilities;

/**
 * Kinseam's one clock. Every frame, in this order, on the Swing thread:
 * <ol>
 * <li>live brushes and affects take their animation step (AlcClockTimer),</li>
 * <li>the canvas draws the frame if anything changed,</li>
 * <li>Spout sends that frame.</li>
 * </ol>
 * Before, each brush, the canvas and Spout ran on their own timers, so a brush could
 * move twice between two drawn frames (wasted work) or just miss one (a stutter), and
 * Spout could send a frame from before the last step. Now every drawn frame shows every
 * brush's latest step, and Spout always sends the frame that was just drawn.
 * <p>
 * The clock runs at the canvas's Max FPS. When the computer can't keep up, frames are
 * dropped evenly instead of piling up, and when nothing moves the clock sleeps.
 * Start Kinseam with -Dkinseam.noFrameClock=true to go back to separate timers.
 */
public final class AlcFrameClock {

    static final boolean DISABLED = Boolean.getBoolean("kinseam.noFrameClock");
    private static final AlcFrameClock INSTANCE = new AlcFrameClock();

    public static AlcFrameClock get() {
        return INSTANCE;
    }

    private final CopyOnWriteArrayList<AlcClockTimer> timers = new CopyOnWriteArrayList<AlcClockTimer>();
    private volatile boolean outputOn = false;     // Spout is sending: keep ticking
    private volatile Thread thread;
    private volatile boolean canvasWaiting = false;

    // measurements (AlcPerf / Performance modes read these)
    private volatile float tickMs = 0, ticksPerSec = 0;
    private long tickCount = 0, windowStart = AlcTime.ms();
    private double tickMsSum = 0;

    private AlcFrameClock() {
    }

    // ------------------------------------------------------------ who needs ticks

    void add(AlcClockTimer t) {
        t.last = 0;
        if (!timers.contains(t)) {
            timers.add(t);
        }
        wake();
    }

    void remove(AlcClockTimer t) {
        timers.remove(t);
    }

    boolean has(AlcClockTimer t) {
        return timers.contains(t);
    }

    /** Spout (or another output) wants a tick every frame while it is on */
    void setOutputOn(boolean on) {
        outputOn = on;
        if (on) {
            wake();
        }
    }

    /** The canvas has a frame to draw */
    void canvasNeedsFrame() {
        canvasWaiting = true;
        wake();
    }

    private boolean busy() {
        return !rendering && (!timers.isEmpty() || outputOn || canvasWaiting);
    }

    /** Kinseam: a video render (AlcRender) drives the frames itself; the clock's own loop rests */
    private volatile boolean rendering = false;

    void setRendering(boolean on) {
        rendering = on;
        if (!on) {
            wake();
        }
    }

    /** One frame for a render, on the Swing thread, at AlcTime's (virtual) now */
    void renderTick() {
        canvasWaiting = true;
        tick();
    }

    // ------------------------------------------------------------ the loop

    private synchronized void wake() {
        if (thread == null) {
            thread = new Thread(new Runnable() {

                public void run() {
                    loop();
                }
            }, "Kinseam frame clock");
            thread.setDaemon(true);
            thread.setPriority(Thread.NORM_PRIORITY + 1);
            thread.start();
        } else {
            LockSupport.unpark(thread);
        }
    }

    private final Runnable tick = new Runnable() {

        public void run() {
            tick();
        }
    };

    private void loop() {
        long next = System.nanoTime();
        while (true) {
            if (!busy()) {
                // nothing moves: sleep until someone needs a frame
                LockSupport.park(this);
                next = System.nanoTime();
                continue;
            }
            long period = 1000000000L / Math.max(10, fps());
            long wait = next - System.nanoTime();
            while (wait > 0) {
                LockSupport.parkNanos(this, wait);
                wait = next - System.nanoTime();
            }
            try {
                // run the frame on the Swing thread and wait for it: a slow frame delays the
                // next one instead of queueing a pile of them
                submitted = System.nanoTime();
                SwingUtilities.invokeAndWait(tick);
            } catch (InterruptedException e) {
                return;
            } catch (Exception e) {
                e.printStackTrace();
            }
            next += period;
            long now = System.nanoTime();
            if (now - next > period) {
                next = now;   // fell behind: drop the missed frames rather than rush to catch up
            }
        }
    }

    private static int fps() {
        return Alchemy.canvas != null ? Alchemy.canvas.getMaxFps() : 60;
    }

    /** One frame: animation steps, then the drawing, then the outputs */
    private volatile long submitted;

    /** Kinseam: counts frames (Swing thread) */
    static volatile long tickNo;

    private void tick() {
        tickNo++;
        long t0 = System.nanoTime();
        long queued = submitted == 0 ? 0 : t0 - submitted;
        boolean log = AlcFrameLog.ON;
        long now = AlcTime.ms();
        // 0. Kinseam modulation: the music moves modulated sliders, so the brushes' step sees them
        long m0 = log ? System.nanoTime() : 0;
        try {
            AlcModulation.get().frame(now);
        } catch (RuntimeException e) {
            e.printStackTrace();
        }
        if (log) {
            AlcFrameLog.part("modulation", System.nanoTime() - m0);
        }
        // 1. animation
        for (AlcClockTimer t : timers) {
            if (AlcStill.held(t)) {
                continue;   // Kinseam stillness (Hush): this brush holds where it is
            }
            if (now - t.last >= t.getDelay() - 3) {
                t.last = now;
                if (!t.isRepeats()) {
                    timers.remove(t);
                }
                long f0 = log ? System.nanoTime() : 0;
                try {
                    t.fireNow(now);
                } catch (RuntimeException e) {
                    e.printStackTrace();
                }
                if (log) {
                    AlcFrameLog.part(AlcFrameLog.nameOf(t), System.nanoTime() - f0);
                }
            }
        }
        // 1b. Kinseam: the shared audio reactions, on top of what the brushes did
        long r0 = log ? System.nanoTime() : 0;
        try {
            AlcReactions.get().frame(now);
        } catch (RuntimeException e) {
            e.printStackTrace();
        }
        if (log) {
            AlcFrameLog.part("audio reactions", System.nanoTime() - r0);
        }
        // 1c. Kinseam puppets: the parts move, and their strokes with them
        long u0 = log ? System.nanoTime() : 0;
        try {
            AlcPuppets.get().frame(now);
        } catch (RuntimeException e) {
            e.printStackTrace();
        }
        if (log) {
            AlcFrameLog.part("puppet", System.nanoTime() - u0);
        }
        // 2. drawing
        canvasWaiting = false;
        long d0 = System.nanoTime();
        if (Alchemy.canvas != null) {
            Alchemy.canvas.frameTick();
        }
        long d1 = System.nanoTime();
        // 3. outputs
        if (outputOn) {
            AlcSpout.get().clockTick(now);
        }
        AlcReplay.clockTick(now);   // Kinseam: the replay buffer copies the frame when one is due
        if (log) {
            AlcFrameLog.part("drawing the frame", d1 - d0);
            if (outputOn) {
                AlcFrameLog.part("Spout output", System.nanoTime() - d1);
            }
            AlcFrameLog.tick(queued, System.nanoTime() - t0);
        }
        // measure
        double ms = (System.nanoTime() - t0) / 1e6;
        tickMsSum += ms;
        tickCount++;
        long dt = now - windowStart;
        if (dt >= 1000) {
            tickMs = (float) (tickMsSum / tickCount);
            ticksPerSec = tickCount * 1000f / dt;
            tickMsSum = 0;
            tickCount = 0;
            windowStart = now;
            if (!rendering) {   // a render's frames have no deadline: don't lower the quality for them
                AlcPerfGuard.get().second(tickMs, ticksPerSec);
            }
        }
    }

    /** Average time a frame took last second (animation + drawing + Spout), ms */
    public float getFrameMs() {
        return tickMs;
    }

    /** Frames the clock ran last second */
    public float getFramesPerSecond() {
        return ticksPerSec;
    }
}
