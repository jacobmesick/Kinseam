/*
 * Smoke Drift - a module for Kinseam (http://al.chemy.org)
 *
 * Draw with soft charcoal: each stroke is a bundle of fine, grainy wisps.
 * Lift the pen and the stroke turns to smoke - the wisps curl apart on a
 * slowly turning breeze, rise, thin out and fade away. Kicks send a gust
 * through every stroke that is still drifting.
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.Color;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.GeneralPath;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import javax.swing.Timer;
import org.alchemy.core.*;

public class SmokeDrift extends AlcModule implements AlcConstants {

    // ---- Settings
    private int width = 18;      // how far apart the wisps spread while drawing
    private int wisps = 14;      // wisps per stroke
    private int drift = 30;      // how fast the smoke curls
    private int rise = 35;       // how fast it rises
    private int life = 8;        // seconds until it has faded away
    private int gust = 50;       // how hard the music pushes it

    private static final class Wisp {

        float[] x, y;
        int n;
        float offset, wobble;
        AlcShape shape;
        int baseAlpha;
        float baseWidth;
    }

    private static final class Stroke {

        final List<Wisp> wisps = new ArrayList<Wisp>();
        float age = 0;
        boolean drifting = false;
        float seed;
    }
    private final List<Stroke> live = new ArrayList<Stroke>();
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Stroke> undone = new AlcUndone<Stroke>() {

        @Override
        protected AlcShape anchor(Stroke s) {
            return s.wisps.isEmpty() ? null : s.wisps.get(0).shape;
        }
    };
    private Stroke drawing;
    private float lastX, lastY, dist;
    private final Random rnd = new Random();
    private Timer timer;
    private long lastFrame;
    private float time = 0, gustEnv = 0;
    private int lastKick;
    private AlcToolBarSubSection subToolBarSection;

    public SmokeDrift() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastKick = audio.getKickCount();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                live.clear();
                undone.clear();   // keep the smoke exactly where it is
            }
        });
        timer = new AlcClockTimer(16, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                animate();
            }
        });
        lastFrame = AlcTime.ms();
        timer.start();
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
    }

    @Override
    protected void cleared() {
        undone.cleared(live);
    }

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);
        subToolBarSection.add(AlcSubControls.slider("Width", "How wide the bundle of wisps is, px", 2, 120, width, new AlcSubControls.Setter() {

            public void set(int v) {
                width = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Wisps", "Fine charcoal lines per stroke", 1, 14, wisps, new AlcSubControls.Setter() {

            public void set(int v) {
                wisps = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Drift", "How fast the smoke curls apart", 0, 100, drift, new AlcSubControls.Setter() {

            public void set(int v) {
                drift = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Rise", "How fast the smoke rises", 0, 100, rise, new AlcSubControls.Setter() {

            public void set(int v) {
                rise = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Life", "Seconds until a stroke has faded away", 1, 30, life, new AlcSubControls.Setter() {

            public void set(int v) {
                life = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Gust", "How hard kicks and bass push the smoke (0 = ignore the music)", 0, 100, gust, new AlcSubControls.Setter() {

            public void set(int v) {
                gust = v;
            }
        }));
    }

    // ------------------------------------------------------------ drawing

    @Override
    public void mousePressed(MouseEvent e) {
        Stroke s = new Stroke();
        s.seed = rnd.nextFloat() * 1000;
        Color c = canvas.getColor();
        int a = canvas.getAlpha();
        for (int i = 0; i < wisps; i++) {
            Wisp w = new Wisp();
            w.x = new float[256];
            w.y = new float[256];
            w.offset = (wisps == 1 ? 0 : (i / (float) (wisps - 1) - 0.5f)) * width + (rnd.nextFloat() - 0.5f) * width * 0.3f;
            w.wobble = rnd.nextFloat() * 100;
            // charcoal: each wisp a little lighter or darker, thin and see-through
            float k = 0.8f + rnd.nextFloat() * 0.4f;
            Color wc = new Color(clamp(c.getRed() * k), clamp(c.getGreen() * k), clamp(c.getBlue() * k));
            w.baseAlpha = Math.max(5, Math.round(a * (0.12f + rnd.nextFloat() * 0.25f)));
            w.baseWidth = 0.5f + rnd.nextFloat() * 1.1f;
            w.shape = new AlcShape(new GeneralPath(), wc, w.baseAlpha, STYLE_STROKE, w.baseWidth);
            s.wisps.add(w);
            canvas.createShapes.add(w.shape);
        }
        drawing = s;
        lastX = e.getX();
        lastY = e.getY();
        dist = 0;
        addPoint(e.getX(), e.getY(), 0, 1);
        canvas.redraw();
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        if (drawing == null) {
            return;
        }
        float x = e.getX(), y = e.getY();
        float dx = x - lastX, dy = y - lastY;
        float d = (float) Math.hypot(dx, dy);
        if (d < 3) {
            return;
        }
        dist += d;
        addPoint(x, y, -dy / d, dx / d);
        lastX = x;
        lastY = y;
        rebuild(drawing);
        canvas.redraw();
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        if (drawing == null) {
            return;
        }
        rebuild(drawing);
        drawing.drifting = true;
        live.add(drawing);
        drawing = null;
        canvas.commitShapes();
        canvas.redraw();
    }

    private void addPoint(float x, float y, float nx, float ny) {
        for (Wisp w : drawing.wisps) {
            if (w.n == w.x.length) {
                w.x = java.util.Arrays.copyOf(w.x, w.n * 2);
                w.y = java.util.Arrays.copyOf(w.y, w.n * 2);
            }
            // each wisp wanders a little around its lane, like a grainy charcoal edge
            float wander = (noise(dist * 0.03f, w.wobble, 0) * 0.6f) * width * 0.25f;
            float off = w.offset + wander;
            w.x[w.n] = x + nx * off + (rnd.nextFloat() - 0.5f) * 0.8f;
            w.y[w.n] = y + ny * off + (rnd.nextFloat() - 0.5f) * 0.8f;
            w.n++;
        }
    }

    private static int clamp(float v) {
        return Math.max(0, Math.min(255, Math.round(v)));
    }

    private void rebuild(Stroke s) {
        for (Wisp w : s.wisps) {
            GeneralPath p = new GeneralPath(GeneralPath.WIND_NON_ZERO, w.n + 2);
            if (w.n > 0) {
                p.moveTo(w.x[0], w.y[0]);
                for (int i = 1; i + 1 < w.n; i++) {
                    float mx = (w.x[i] + w.x[i + 1]) / 2, my = (w.y[i] + w.y[i + 1]) / 2;
                    p.quadTo(w.x[i], w.y[i], mx, my);
                }
                p.lineTo(w.x[w.n - 1], w.y[w.n - 1]);
            }
            w.shape.setPath(p);
        }
    }

    // ------------------------------------------------------------ smoke

    private void animate() {
        long now = AlcTime.ms();
        float dt = Math.min(0.05f, (now - lastFrame) / 1000f);
        lastFrame = now;
        time += dt;
        int k = audio.getKickCount();
        if (k != lastKick) {
            lastKick = k;
            gustEnv = 1;
        }
        gustEnv *= (float) Math.exp(-dt * 4);
        if (undone.none(live)) {
            return;
        }
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        float g = gust / 100f;
        float speed = (6 + drift * 0.9f) * (1 + g * (1.6f * gustEnv + 0.8f * audio.getBass()));
        final float up = rise * 0.6f;
        final float scale = 0.006f;
        List<AlcShape> gone = new ArrayList<AlcShape>();
        final List<Stroke> todo = new ArrayList<Stroke>();
        final List<float[]> how = new ArrayList<float[]>();   // age 0..1, ramp
        Iterator<Stroke> it = live.iterator();
        while (it.hasNext()) {
            Stroke s = it.next();
            if (s.wisps.isEmpty() || !on.containsKey(s.wisps.get(0).shape)) {
                undone.keep(s);
                it.remove();   // erased or undone
                continue;
            }
            s.age += dt;
            float t = s.age / life;
            if (t >= 1) {
                for (Wisp w : s.wisps) {
                    gone.add(w.shape);
                }
                it.remove();
                continue;
            }
            // the smoke speeds up as it gets going, and spreads more the older it is
            float ramp = Math.min(1, s.age * 1.5f);
            todo.add(s);
            how.add(new float[]{t, ramp});
        }
        // Kinseam: every stroke stays alive, however many there are, so they are worked out side by side on all cores
        final float dt1 = dt, speed1 = speed;
        AlcParallel.forEach(todo.size(), new java.util.function.IntConsumer() {

            public void accept(int i) {
                drift(todo.get(i), how.get(i)[0], how.get(i)[1], dt1, speed1, up, scale);
            }
        });
        if (!gone.isEmpty()) {
            AlcStrokeRecorder.removeShapes(gone);
        }
        canvas.requestRedraw();
    }

    /** Move one stroke's smoke on by a frame (any thread: touches only this stroke) */
    private void drift(Stroke s, float t, float ramp, float dt, float speed, float up, float scale) {
        java.util.concurrent.ThreadLocalRandom rnd = java.util.concurrent.ThreadLocalRandom.current();
        for (Wisp w : s.wisps) {
            float zw = s.seed + w.wobble * 0.07f;   // every wisp curls on its own breeze
            for (int i = 0; i < w.n; i++) {
                float px = w.x[i] * scale, py = w.y[i] * scale, tz = time * 0.15f + zw;
                // curl of a noise field: swirling, never bunching up
                float e = 0.5f;
                float n1 = noise(px, py + e, tz), n2 = noise(px, py - e, tz);
                float n3 = noise(px + e, py, tz), n4 = noise(px - e, py, tz);
                float cx = (n1 - n2) / (2 * e), cy = -(n3 - n4) / (2 * e);
                // plus a little diffusion that grows with age, so it frays instead of moving as one
                float fray = 4 + 30 * t;
                w.x[i] += (cx * speed + (rnd.nextFloat() - 0.5f) * fray) * dt * ramp;
                w.y[i] += (cy * speed - up * (0.4f + t) + (rnd.nextFloat() - 0.5f) * fray) * dt * ramp;
            }
            float fade = (float) Math.pow(1 - t, 1.3);
            w.shape.setAlpha(Math.max(0, Math.round(w.baseAlpha * fade)));
            w.shape.setLineWidth(w.baseWidth * (1 + 6f * t));   // smoke thickens and softens as it spreads
        }
        rebuild(s);
    }

    // ---------------------------------------------------- Perlin noise (3D)
    private static final int[] P = new int[512];

    static {
        Random r = new Random(1234);
        int[] p = new int[256];
        for (int i = 0; i < 256; i++) {
            p[i] = i;
        }
        for (int i = 255; i > 0; i--) {
            int j = r.nextInt(i + 1), t = p[i];
            p[i] = p[j];
            p[j] = t;
        }
        for (int i = 0; i < 512; i++) {
            P[i] = p[i & 255];
        }
    }

    private static float fade(float t) {
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    private static float lerp(float t, float a, float b) {
        return a + t * (b - a);
    }

    private static float grad(int h, float x, float y, float z) {
        h &= 15;
        float u = h < 8 ? x : y, v = h < 4 ? y : (h == 12 || h == 14 ? x : z);
        return ((h & 1) == 0 ? u : -u) + ((h & 2) == 0 ? v : -v);
    }

    static float noise(float x, float y, float z) {
        int X = (int) Math.floor(x) & 255, Y = (int) Math.floor(y) & 255, Z = (int) Math.floor(z) & 255;
        x -= Math.floor(x);
        y -= Math.floor(y);
        z -= Math.floor(z);
        float u = fade(x), v = fade(y), w = fade(z);
        int A = P[X] + Y, AA = P[A] + Z, AB = P[A + 1] + Z, B = P[X + 1] + Y, BA = P[B] + Z, BB = P[B + 1] + Z;
        return lerp(w, lerp(v, lerp(u, grad(P[AA], x, y, z), grad(P[BA], x - 1, y, z)),
                lerp(u, grad(P[AB], x, y - 1, z), grad(P[BB], x - 1, y - 1, z))),
                lerp(v, lerp(u, grad(P[AA + 1], x, y, z - 1), grad(P[BA + 1], x - 1, y, z - 1)),
                lerp(u, grad(P[AB + 1], x, y - 1, z - 1), grad(P[BB + 1], x - 1, y - 1, z - 1))));
    }
}
