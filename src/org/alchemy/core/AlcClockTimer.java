/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.Timer;

/**
 * Kinseam: an animation timer that runs on the frame clock (AlcFrameClock) instead of its
 * own thread. Use it exactly like javax.swing.Timer: the delay is the most often the
 * listener runs (16 = every frame at 60 fps, 33 = every other frame), always on the Swing
 * thread, always just before the canvas draws, so every step a brush takes is shown.
 */
public class AlcClockTimer extends Timer {

    /** When the clock last fired this timer (ms) */
    long last = 0;

    /** Kinseam stillness: what this timer animates (AlcStill), worked out on first use */
    private int kind = -1;

    /** the class of what this timer calls, found on first use */
    private String listens;

    /** Kinseam live preview: the sandbox this timer's brush runs in, or null */
    private final AlcPreviewSandbox sandbox;

    public AlcClockTimer(int delay, ActionListener listener) {
        super(delay, listener);
        sandbox = AlcPreviewSandbox.current;
        if (sandbox != null) {
            sandbox.timers.add(this);
        }
    }

    /** A preview brush's timer runs with the preview's canvas in place */
    @Override
    protected void fireActionPerformed(ActionEvent e) {
        if (sandbox == null) {
            if (listens == null) {
                ActionListener[] l = getActionListeners();
                listens = l.length == 0 ? "" : l[0].getClass().getName();
            }
            // shapes a brush grows by itself belong to its latest stroke (living SVG)
            AlcLivingDrawing.Stroke before = AlcShape.newDrawn;
            AlcShape.newDrawn = AlcLiving.latest(listens);
            try {
                super.fireActionPerformed(e);
            } finally {
                AlcShape.newDrawn = before;
            }
            return;
        }
        if (sandbox.isDisposed()) {
            stop();
            return;
        }
        if (sandbox.resting) {
            return;
        }
        long t0 = System.nanoTime();
        sandbox.enter();
        try {
            super.fireActionPerformed(e);
        } catch (Throwable t) {
            // a preview must never disturb the show
        } finally {
            sandbox.workNanos += System.nanoTime() - t0;
            sandbox.workRuns++;
            sandbox.exit();
        }
    }

    @Override
    public void start() {
        if (AlcFrameClock.DISABLED) {
            super.start();
        } else {
            AlcFrameClock.get().add(this);
        }
    }

    @Override
    public void restart() {
        if (AlcFrameClock.DISABLED) {
            super.restart();
        } else {
            stop();
            start();
        }
    }

    @Override
    public void stop() {
        if (AlcFrameClock.DISABLED) {
            super.stop();
        } else {
            AlcFrameClock.get().remove(this);
        }
    }

    @Override
    public boolean isRunning() {
        return AlcFrameClock.DISABLED ? super.isRunning() : AlcFrameClock.get().has(this);
    }

    /** What this timer animates, for AlcStill: a brush, Motion, or something else */
    int kind() {
        if (kind < 0) {
            java.awt.event.ActionListener[] l = getActionListeners();
            kind = sandbox != null || l.length == 0 ? AlcStill.NONE : AlcStill.kind(l[0].getClass().getName());
        }
        return kind;
    }

    void fireNow(long when) {
        fireActionPerformed(new ActionEvent(this, ActionEvent.ACTION_PERFORMED, null, when, 0));
    }
}
