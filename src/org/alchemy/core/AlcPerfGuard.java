/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.prefs.Preferences;

/**
 * Kinseam Performance modes, and the guard that keeps live drawing smooth.
 * <p>
 * Laptop, Standard and Beast set the frame rate cap, the cores used for drawing and how
 * far the live resolution may drop. While you play, the guard watches how long each
 * frame takes (once a second, from the frame clock): when drawing a frame takes most of
 * the frame's time it lowers the live resolution a step, and when there is plenty of
 * room again it raises it back. Saved pictures, exports and the strokes you are drawing
 * right now are always full resolution.
 */
public final class AlcPerfGuard {

    public static final String[] MODES = {"Laptop", "Standard", "Beast"};
    public static final int LAPTOP = 0, STANDARD = 1, BEAST = 2;
    /** Auto resolution choices: lowest live resolution allowed */
    public static final String[] AUTO = {"Off (always full)", "Down to 75%", "Down to 50%"};
    private static final float[] AUTO_MIN = {1f, 0.75f, 0.5f};
    private static final float[] STEPS = {1f, 0.85f, 0.75f, 0.62f, 0.5f};

    private static final AlcPerfGuard INSTANCE = new AlcPerfGuard();
    private final Preferences prefs = Preferences.userRoot().node("org/alchemy/perf");
    private int mode = prefs.getInt("mode", STANDARD);
    private int auto = prefs.getInt("auto", 1);
    private int step = 0;            // index into STEPS
    private int slowSeconds = 0, easySeconds = 0;
    private float renderEma = 0;

    public static AlcPerfGuard get() {
        return INSTANCE;
    }

    private AlcPerfGuard() {
    }

    /** Longest Brush Lab stroke: how many times its built-in length a stroke may run (1x: 8000 px of path, 1500 marks a layer) */
    public static final int LONGEST_MAX = 8;
    private int longest = Math.max(1, Math.min(LONGEST_MAX, prefs.getInt("longestStroke", 2)));

    public int getLongestStroke() {
        return longest;
    }

    public void setLongestStroke(int k) {
        longest = Math.max(1, Math.min(LONGEST_MAX, k));
        prefs.putInt("longestStroke", longest);
    }

    public int getMode() {
        return mode;
    }

    /** Pick a mode: sets the frame rate cap, cores and auto resolution to suit it */
    public void setMode(int m) {
        mode = Math.max(0, Math.min(MODES.length - 1, m));
        prefs.putInt("mode", mode);
        int all = AlcParallel.maxCores();
        switch (mode) {
            case LAPTOP:
                Alchemy.canvas.setMaxFps(30);
                AlcParallel.setCores(Math.max(1, Math.min(6, all - 1)));
                setAuto(2);
                break;
            case BEAST:
                Alchemy.canvas.setMaxFps(60);
                AlcParallel.setCores(Math.max(1, all - 2));
                setAuto(0);
                break;
            default:
                Alchemy.canvas.setMaxFps(60);
                AlcParallel.setCores(AlcParallel.defaultCores());
                setAuto(1);
        }
        Alchemy.canvas.redraw(true);
    }

    public int getAuto() {
        return auto;
    }

    public void setAuto(int a) {
        auto = Math.max(0, Math.min(AUTO.length - 1, a));
        prefs.putInt("auto", auto);
        if (STEPS[step] < AUTO_MIN[auto]) {
            // the new limit is above where we are: go straight back up to it
            while (step > 0 && STEPS[step] < AUTO_MIN[auto]) {
                step--;
            }
            apply();
        }
    }

    /** Current live resolution, 0.5 .. 1 */
    public float getScale() {
        return STEPS[step];
    }

    /**
     * Once a second from the frame clock. Drawing (not animation) is what a lower
     * resolution makes cheaper, so the decision uses the canvas's render time.
     */
    void second(float frameMs, float fps) {
        if (Alchemy.canvas == null) {
            return;
        }
        float render = Alchemy.canvas.getLastRenderMs();
        renderEma = renderEma == 0 ? render : renderEma * 0.6f + render * 0.4f;
        float period = 1000f / Math.max(10, Alchemy.canvas.getMaxFps());
        float budget = period * 0.7f;
        if (auto == 0) {
            if (step != 0) {
                step = 0;
                apply();
            }
            return;
        }
        if (renderEma > budget && step + 1 < STEPS.length && STEPS[step + 1] >= AUTO_MIN[auto] - 1e-3f) {
            easySeconds = 0;
            if (++slowSeconds >= 2) {
                slowSeconds = 0;
                step++;
                apply();
            }
        } else if (step > 0) {
            // would the next step up still fit? (render time grows with the pixel count)
            float up = STEPS[step - 1] / STEPS[step];
            float predicted = renderEma * up * up;
            slowSeconds = 0;
            if (predicted < budget * 0.75f) {
                if (++easySeconds >= 4) {
                    easySeconds = 0;
                    step--;
                    apply();
                }
            } else {
                easySeconds = 0;
            }
        } else {
            slowSeconds = 0;
            easySeconds = 0;
        }
    }

    private void apply() {
        renderEma = 0;
        if (Alchemy.canvas != null) {
            Alchemy.canvas.setRenderScale(STEPS[step]);
        }
    }
}
