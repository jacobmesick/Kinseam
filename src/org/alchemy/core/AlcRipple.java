/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - the skin of the canvas fluid (Brush Lab Ripple)
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;

/**
 * Ripple: a springy sheet over the canvas fluid. Strokes push it up with the music, the pen as it
 * draws; rings run out from there, it swings back and settles flat. Ink is drawn moved down its
 * slope, on top of where the fluid has carried it: the flow goes on underneath, so when the sheet is
 * flat again the ink is exactly where the flow alone would have it. It sleeps when it is flat.
 */
public final class AlcRipple {

    /** seconds a step */
    public static final float STEP = 1 / 120f;
    /** the furthest it moves ink, px */
    public static final float MOST = 70;
    /** how far past a stroke's edge its push reaches, px */
    private static final float SOFT = 46;
    private static final float PUSH = 2000, GAIN = 80;
    /** ahead of the rings the sheet moves by next to nothing: the processor is slow with numbers that small, so 0 */
    private static final float NOTHING = 1e-12f;
    /** the tightest it squeezes ink: 1 would put neighbouring points on top of each other */
    private static final float SQUEEZE = 0.9f;

    /**
     * The music as the water feels it: what the bass and the kick have just done, not how loud they are.
     * A bass that never stops would otherwise hold the water up, and no beat would show.
     */
    public static final class Beat {

        private static final float FORGET = 0.6f;
        private float bass, kick, slowBass, slowKick;

        /** dt seconds on: the bass and the last kick, 0..1 */
        public void hear(float dt, float bassNow, float kickNow) {
            float k = 1 - (float) Math.exp(-Math.max(0, Math.min(0.1f, dt)) / FORGET);
            slowBass += (bassNow - slowBass) * k;
            slowKick += (kickNow - slowKick) * k;
            bass = bassNow - slowBass;
            kick = kickNow - slowKick;
        }

        public float bass() {
            return bass;
        }

        public float kick() {
            return kick;
        }
    }

    public final int nx, ny;
    public final float cell;
    private final float w, h;
    private float[] up, speed, next;
    private final float[] force;
    private boolean pushed, awake;
    /** how much of the push is shown: 1, less while a wave is steep enough to fold lines over each other */
    private float held = 1;
    private float pull = 25, calm = 0.99f, run = 90000;

    public AlcRipple(float w, float h) {
        this.w = w;
        this.h = h;
        cell = Math.max(8, Math.max(w, h) / 240);
        nx = Math.max(4, (int) Math.ceil(w / cell) + 1);
        ny = Math.max(4, (int) Math.ceil(h / cell) + 1);
        up = new float[nx * ny];
        speed = new float[nx * ny];
        next = new float[nx * ny];
        force = new float[nx * ny];
        settings(50, 75, 300);
    }

    public boolean fits(float w, float h) {
        return this.w == w && this.h == h;
    }

    /** Return 0..100, Rings 0..100 and Spread px a second, as on their sliders */
    public void settings(float back, float rings, float spread) {
        float b = 1.5f + 0.07f * Math.max(0, Math.min(100, back));
        pull = b * b;
        calm = (float) Math.exp(-2.2 * Math.exp(-0.0227 * Math.max(0, Math.min(100, rings))) * b * STEP);
        float c = Math.max(0, Math.min(600, spread));
        run = c * c / (cell * cell);
    }

    /** Where a stroke pushes: the cells round it, 0..1 */
    public static final class Mask {
        final int nx, ny, i0, j0, w, h;
        final float[] m;

        Mask(int nx, int ny, int i0, int j0, int w, int h) {
            this.nx = nx;
            this.ny = ny;
            this.i0 = i0;
            this.j0 = j0;
            this.w = w;
            this.h = h;
            m = new float[w * h];
        }
    }

    /** A stroke's push: full on it, softly gone a little way out (null: none of it is on the canvas) */
    public Mask mask(List<Shape> parts) {
        Rectangle2D b = null;
        for (Shape s : parts) {
            Rectangle2D q = s.getBounds2D();
            b = b == null ? q : b.createUnion(q);
        }
        if (b == null || Double.isNaN(b.getX() + b.getY() + b.getWidth() + b.getHeight())) {
            return null;
        }
        float room = 3 * SOFT;
        Rectangle r = new Rectangle2D.Double((b.getX() - room) / cell, (b.getY() - room) / cell, (b.getWidth() + 2 * room) / cell, (b.getHeight() + 2 * room) / cell).getBounds()
                .intersection(new Rectangle(0, 0, nx, ny));
        if (r.isEmpty()) {
            return null;
        }
        Mask k = new Mask(nx, ny, r.x, r.y, r.width, r.height);
        BufferedImage im = new BufferedImage(k.w, k.h, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D g = im.createGraphics();
        g.translate(-k.i0 + 0.5, -k.j0 + 0.5);
        g.scale(1 / cell, 1 / cell);
        g.setColor(java.awt.Color.WHITE);
        g.setStroke(new BasicStroke(0));
        for (Shape s : parts) {
            g.fill(s);
            g.draw(s);
        }
        g.dispose();
        byte[] px = ((java.awt.image.DataBufferByte) im.getRaster().getDataBuffer()).getData();
        boolean[] on = new boolean[px.length];
        boolean any = false;
        for (int c = 0; c < px.length; c++) {
            on[c] = px[c] != 0;
            any |= on[c];
        }
        if (!any) {
            return null;
        }
        float[] d = AlcPulse.distance(on, k.w, k.h, cell);
        for (int c = 0; c < d.length; c++) {
            k.m[c] = (float) Math.exp(-d[c] * d[c] / (2 * SOFT * SOFT));
        }
        return k;
    }

    /** Push for the next step: 1 is Ripple 100 at full music, below 0 pulls */
    public void push(Mask k, float amount) {
        if (k == null || k.nx != nx || k.ny != ny || !(Math.abs(amount) > 0.0005f)) {
            return;
        }
        float a = PUSH * amount;
        for (int j = 0; j < k.h; j++) {
            for (int i = 0, c = k.i0 + nx * (k.j0 + j), q = j * k.w; i < k.w; i++, c++, q++) {
                force[c] += a * k.m[q];
            }
        }
        pushed = true;
        awake = true;
    }

    /** The pen at (x, y): amount is how hard (0..1) times how far it has come, px */
    public void drop(float x, float y, float amount) {
        if (Float.isNaN(x + y + amount) || amount == 0) {
            return;
        }
        float r = 34, v = 5 * amount;
        // the outermost cells stay at 0: a step never works them out, so a push there would never end
        int reach = (int) Math.ceil(3 * r / cell), ci = Math.round(x / cell), cj = Math.round(y / cell);
        for (int j = Math.max(1, cj - reach); j <= Math.min(ny - 2, cj + reach); j++) {
            for (int i = Math.max(1, ci - reach); i <= Math.min(nx - 2, ci + reach); i++) {
                float dx = i * cell - x, dy = j * cell - y;
                speed[i + nx * j] += v * (float) Math.exp(-(dx * dx + dy * dy) / (2 * r * r));
                awake = true;
            }
        }
    }

    float held() {
        return held;
    }

    public boolean awake() {
        return awake;
    }

    public void clear() {
        java.util.Arrays.fill(up, 0);
        java.util.Arrays.fill(speed, 0);
        java.util.Arrays.fill(force, 0);
        pushed = false;
        awake = false;
    }

    /** One STEP on; what was pushed is used up */
    public void step() {
        if (!awake) {
            return;
        }
        for (int j = 1; j < ny - 1; j++) {
            int rim = Math.min(j, ny - 1 - j);
            for (int i = 1, c = 1 + nx * j; i < nx - 1; i++, c++) {
                float round = up[c - 1] + up[c + 1] + up[c - nx] + up[c + nx] - 4 * up[c];
                float v = (speed[c] + STEP * (run * round - pull * up[c] + force[c])) * calm;
                int e = Math.min(rim, Math.min(i, nx - 1 - i));
                v = e < 6 ? v * (0.8f + 0.03f * e) : v;   // the rim lets rings out instead of throwing them back
                next[c] = Math.abs(v) < NOTHING ? 0 : v;
            }
        }
        float[] t = speed;
        speed = next;
        next = t;
        float high = 0, steep = 0;
        for (int c = 0; c < up.length; c++) {
            up[c] += STEP * speed[c];
            high = Math.max(high, Math.max(Math.abs(up[c]), 0.1f * Math.abs(speed[c])));
        }
        for (int j = 1; j < ny - 1; j++) {
            for (int i = 1, c = 1 + nx * j; i < nx - 1; i++, c++) {
                steep = Math.max(steep, Math.max(up[c - 1] + up[c + 1], up[c - nx] + up[c + nx]) - 2 * up[c]);
            }
        }
        steep *= GAIN * 8 / (cell * cell);
        held = steep > SQUEEZE ? SQUEEZE / steep : 1;
        if (pushed) {
            java.util.Arrays.fill(force, 0);
            pushed = false;
        } else if (high * GAIN < 0.2f * cell / 8) {
            clear();   // flat, to a small part of a pixel
        }
    }

    /** How far ink at (x, y) is moved, px */
    public void move(float x, float y, float[] out) {
        out[0] = 0;
        out[1] = 0;
        if (!awake || Float.isNaN(x + y)) {
            return;
        }
        float gx = Math.max(1, Math.min(nx - 2.01f, x / cell)), gy = Math.max(1, Math.min(ny - 2.01f, y / cell));
        int i = (int) gx, j = (int) gy, c = i + nx * j;
        float a = gx - i, b = gy - j;
        float dx = lean(c, 1, a, b), dy = lean(c, nx, a, b);
        float k = -held * GAIN * 8 / cell;
        dx *= k;
        dy *= k;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len > 1e-4f) {
            float soft = MOST * (float) Math.tanh(len / MOST) / len;   // gently held, so lines don't fold over themselves
            out[0] = dx * soft;
            out[1] = dy * soft;
        }
    }

    private float lean(int c, int d, float a, float b) {
        return ((1 - b) * ((1 - a) * slope(c, d) + a * slope(c + 1, d)) + b * ((1 - a) * slope(c + nx, d) + a * slope(c + nx + 1, d))) / 2;
    }

    private float slope(int c, int d) {
        return (c + d < up.length ? up[c + d] : 0) - (c - d >= 0 ? up[c - d] : 0);
    }
}
