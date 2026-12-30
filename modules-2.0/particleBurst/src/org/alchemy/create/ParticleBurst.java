/*
 * Particle Burst - a module for Kinseam (http://al.chemy.org)
 *
 * Draw and the stroke is laid down as a line of particles.
 * Kick mode (default): the stroke stays put and explodes outward on every
 * kick drum, then springs back together - a drawing that breathes with the beat.
 * Once mode: lift the pen and the stroke bursts apart, scatters and fades away.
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

public class ParticleBurst extends AlcModule implements AlcConstants {

    // ---- Settings
    private int density = 8;     // particles per 20 px of stroke
    private int size = 3;        // particle radius
    private int spread = 6;      // scatter around the line while drawing
    private int force = 50;      // how hard it bursts
    private int life = 3;        // Once mode: seconds until gone
    private boolean onKick = true;

    private static final class Stroke {

        float[] hx = new float[64], hy = new float[64];   // home
        float[] x = new float[64], y = new float[64];     // now
        float[] vx = new float[64], vy = new float[64];
        float[] r = new float[64];
        boolean[] light = new boolean[64];
        int n;
        float cx, cy;          // centre the burst flies away from
        boolean kick;          // Kick mode stroke (else Once)
        boolean burst;         // Once mode: has burst
        float age;
        float force;
        boolean moving = true;
        boolean dirty;         // moved since its outline was last rebuilt
        AlcShape main, spark;
        int baseAlpha;
    }
    private final List<Stroke> live = new ArrayList<Stroke>();
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Stroke> undone = new AlcUndone<Stroke>() {

        @Override
        protected AlcShape anchor(Stroke s) {
            return s.main;
        }
    };
    private Stroke drawing;
    private float lastX, lastY, carry;
    private final Random rnd = new Random();
    private Timer timer;
    private long lastFrame;
    private int lastKick;
    private AlcToolBarSubSection subToolBarSection;

    public ParticleBurst() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastKick = audio.getKickCount();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                // settle every stroke back home and keep it
                for (Stroke s : live) {
                    for (int i = 0; i < s.n; i++) {
                        s.x[i] = s.hx[i];
                        s.y[i] = s.hy[i];
                    }
                    rebuild(s);
                }
                live.clear();
                undone.clear();
                canvas.requestRedraw();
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
        subToolBarSection.add(AlcSubControls.toggle("On Kick", "On: strokes stay and burst on every kick, then pull back together.\nOff: a stroke bursts once when you lift the pen and fades away.", onKick, new AlcSubControls.Setter() {

            public void set(int v) {
                onKick = v == 1;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Density", "Particles per 20 px of stroke", 1, 30, density, new AlcSubControls.Setter() {

            public void set(int v) {
                density = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Size", "Particle size, px", 1, 20, size, new AlcSubControls.Setter() {

            public void set(int v) {
                size = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Spread", "How far particles scatter around the line as you draw", 0, 60, spread, new AlcSubControls.Setter() {

            public void set(int v) {
                spread = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Force", "How hard the burst is", 0, 100, force, new AlcSubControls.Setter() {

            public void set(int v) {
                force = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Life", "Once mode: seconds until a burst stroke is gone", 1, 10, life, new AlcSubControls.Setter() {

            public void set(int v) {
                life = v;
            }
        }));
    }

    // ------------------------------------------------------------ drawing

    @Override
    public void mousePressed(MouseEvent e) {
        Stroke s = new Stroke();
        s.kick = onKick;
        s.force = force;
        Color c = canvas.getColor();
        s.baseAlpha = canvas.getAlpha();
        s.main = new AlcShape(new GeneralPath(), c, s.baseAlpha, STYLE_FILL, 1);
        float[] hsb = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
        Color lightC = Color.getHSBColor(hsb[0], hsb[1] * 0.45f, Math.min(1, hsb[2] * 0.4f + 0.6f));
        s.spark = new AlcShape(new GeneralPath(), lightC, s.baseAlpha, STYLE_FILL, 1);
        canvas.createShapes.add(s.main);
        canvas.createShapes.add(s.spark);
        drawing = s;
        lastX = e.getX();
        lastY = e.getY();
        carry = 0;
        emit(s, lastX, lastY, 0, 0, 1);
        rebuild(s);
        canvas.redraw();
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        if (drawing == null) {
            return;
        }
        float x = e.getX(), y = e.getY();
        float dx = x - lastX, dy = y - lastY, d = (float) Math.hypot(dx, dy);
        if (d < 1) {
            return;
        }
        // particles evenly along the stroke
        float step = 20f / density;
        float t = step - carry;
        while (t <= d) {
            emit(drawing, lastX + dx * t / d, lastY + dy * t / d, -dy / d, dx / d, 1);
            t += step;
        }
        carry = d - (t - step);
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
        Stroke s = drawing;
        drawing = null;
        float sx = 0, sy = 0;
        for (int i = 0; i < s.n; i++) {
            sx += s.hx[i];
            sy += s.hy[i];
        }
        s.cx = s.n > 0 ? sx / s.n : 0;
        s.cy = s.n > 0 ? sy / s.n : 0;
        if (!s.kick) {
            burst(s, 1.4f);
            s.burst = true;
        }
        live.add(s);
        canvas.commitShapes();
        canvas.redraw();
    }

    private void emit(Stroke s, float x, float y, float nx, float ny, int count) {
        for (int c = 0; c < count; c++) {
            if (s.n == s.hx.length) {
                int m = s.n * 2;
                s.hx = java.util.Arrays.copyOf(s.hx, m);
                s.hy = java.util.Arrays.copyOf(s.hy, m);
                s.x = java.util.Arrays.copyOf(s.x, m);
                s.y = java.util.Arrays.copyOf(s.y, m);
                s.vx = java.util.Arrays.copyOf(s.vx, m);
                s.vy = java.util.Arrays.copyOf(s.vy, m);
                s.r = java.util.Arrays.copyOf(s.r, m);
                s.light = java.util.Arrays.copyOf(s.light, m);
            }
            float off = (float) rnd.nextGaussian() * spread * 0.5f;
            float jx = (rnd.nextFloat() - 0.5f) * spread * 0.3f, jy = (rnd.nextFloat() - 0.5f) * spread * 0.3f;
            int i = s.n++;
            s.hx[i] = s.x[i] = x + nx * off + jx;
            s.hy[i] = s.y[i] = y + ny * off + jy;
            s.vx[i] = s.vy[i] = 0;
            s.r[i] = size * (0.5f + rnd.nextFloat());
            s.light[i] = rnd.nextFloat() < 0.3f;
        }
    }

    /** Throw every particle outward from the stroke's centre, each a little differently */
    private void burst(Stroke s, float strength) {
        float f = (80 + s.force * 12) * strength;
        for (int i = 0; i < s.n; i++) {
            float dx = s.x[i] - s.cx, dy = s.y[i] - s.cy, d = (float) Math.hypot(dx, dy);
            if (d < 1e-3f) {
                double a = rnd.nextDouble() * Math.PI * 2;
                dx = (float) Math.cos(a);
                dy = (float) Math.sin(a);
                d = 1;
            }
            double a = Math.atan2(dy, dx) + rnd.nextGaussian() * 0.6;
            float sp = f * (0.4f + rnd.nextFloat() * 0.9f);
            s.vx[i] += (float) Math.cos(a) * sp;
            s.vy[i] += (float) Math.sin(a) * sp;
        }
        s.moving = true;
    }

    private void settle(Stroke s) {
        for (int i = 0; i < s.n; i++) {
            s.x[i] = s.hx[i];
            s.y[i] = s.hy[i];
        }
        rebuild(s);
    }

    // ------------------------------------------------------------ motion

    private void animate() {
        long now = AlcTime.ms();
        float dt = Math.min(0.05f, (now - lastFrame) / 1000f);
        lastFrame = now;
        int k = audio.getKickCount();
        boolean kicked = k != lastKick;
        lastKick = k;
        if (undone.none(live)) {
            return;
        }
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        float level = 0.7f + audio.getBass() * 0.8f;
        boolean changed = false;
        List<AlcShape> gone = new ArrayList<AlcShape>();
        Iterator<Stroke> it = live.iterator();
        while (it.hasNext()) {
            Stroke s = it.next();
            if (!on.containsKey(s.main)) {
                undone.keep(s);
                it.remove();
                continue;
            }
            if (s.kick) {
                if (kicked) {
                    burst(s, 0.6f * level);
                }
                if (!s.moving) {
                    continue;
                }
                // spring back home, with damping: a quick pop and a soft return
                float kSpring = 30, damp = 6.5f, maxMove = 0;
                for (int i = 0; i < s.n; i++) {
                    float ax = (s.hx[i] - s.x[i]) * kSpring - s.vx[i] * damp;
                    float ay = (s.hy[i] - s.y[i]) * kSpring - s.vy[i] * damp;
                    s.vx[i] += ax * dt;
                    s.vy[i] += ay * dt;
                    s.x[i] += s.vx[i] * dt;
                    s.y[i] += s.vy[i] * dt;
                    maxMove = Math.max(maxMove, Math.abs(s.x[i] - s.hx[i]) + Math.abs(s.y[i] - s.hy[i]) + Math.abs(s.vx[i]) * 0.02f + Math.abs(s.vy[i]) * 0.02f);
                }
                if (maxMove < 0.2f) {
                    settle(s);
                    s.moving = false;
                }
                s.dirty = true;
                changed = true;
            } else {
                s.age += dt;
                float t = s.age / life;
                if (t >= 1) {
                    gone.add(s.main);
                    gone.add(s.spark);
                    it.remove();
                    changed = true;
                    continue;
                }
                float drag = (float) Math.exp(-dt * 2.2f);
                for (int i = 0; i < s.n; i++) {
                    s.vx[i] *= drag;
                    s.vy[i] = s.vy[i] * drag + 60 * dt;   // a little gravity
                    s.x[i] += s.vx[i] * dt;
                    s.y[i] += s.vy[i] * dt;
                }
                int a = Math.max(0, Math.round(s.baseAlpha * (1 - t) * (1 - t)));
                s.main.setAlpha(a);
                s.spark.setAlpha(a);
                s.dirty = true;
                changed = true;
            }
        }
        if (!gone.isEmpty()) {
            AlcStrokeRecorder.removeShapes(gone);
        }
        // Kinseam: rebuild outlines only when the last frame has been drawn - the motion
        // itself never skips, but nobody pays for outlines that are replaced unseen
        if (!canvas.isFramePending()) {
            final List<Stroke> todo = new ArrayList<Stroke>();
            for (Stroke s : live) {
                if (s.dirty) {
                    todo.add(s);
                }
            }
            // Kinseam: every stroke stays alive, however many there are, so they are worked out side by side on all cores
            AlcParallel.forEach(todo.size(), new java.util.function.IntConsumer() {

                public void accept(int i) {
                    rebuild(todo.get(i));
                }
            });
        }
        if (changed) {
            canvas.requestRedraw();
        }
    }

    private void rebuild(Stroke s) {
        s.dirty = false;
        int nb = 0;
        for (int i = 0; i < s.n; i++) {
            if (s.light[i]) {
                nb++;
            }
        }
        int na = s.n - nb;
        GeneralPath a = new GeneralPath(GeneralPath.WIND_NON_ZERO, s.n * 9);
        GeneralPath b = new GeneralPath(GeneralPath.WIND_NON_ZERO, s.n * 4);
        // Kinseam fast dots: the same discs, also handed over as dots so the canvas can stamp them
        float[] ax = new float[na], ay = new float[na], ar = new float[na];
        float[] bx = new float[nb], by = new float[nb], br = new float[nb];
        int ia = 0, ib = 0;
        for (int i = 0; i < s.n; i++) {
            if (s.light[i]) {
                AlcDotSprites.outline(b, AlcDotSprites.POLY, s.x[i], s.y[i], s.r[i]);
                bx[ib] = s.x[i];
                by[ib] = s.y[i];
                br[ib++] = s.r[i];
            } else {
                AlcDotSprites.outline(a, AlcDotSprites.POLY, s.x[i], s.y[i], s.r[i]);
                ax[ia] = s.x[i];
                ay[ia] = s.y[i];
                ar[ia++] = s.r[i];
            }
        }
        s.main.setPath(a);
        s.main.setDots(ax, ay, ar, kinds(na), na, true);
        s.spark.setPath(b);
        s.spark.setDots(bx, by, br, kinds(nb), nb, true);
    }

    private static byte[] polyKinds = new byte[0];

    /** All-POLY kind array (shared, never changed: every entry is AlcDotSprites.POLY = 0) */
    private static byte[] kinds(int n) {
        if (polyKinds.length < n) {
            polyKinds = new byte[Math.max(n, polyKinds.length * 2)];
        }
        return polyKinds;
    }

}
