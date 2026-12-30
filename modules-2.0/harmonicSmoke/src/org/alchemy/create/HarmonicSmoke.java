/*
 * Harmonic Smoke - a particle emitter for Kinseam (http://al.chemy.org)
 *
 * Draw a line (or click a point) and it becomes a smoke vent: puffs pour out
 * with the music, curl through drifting Perlin turbulence, grow and fade.
 * Louder music means more smoke; every kick sends out a burst.
 *   Harmonic - the colour of each puff follows the pitch of the music
 *              (low notes warm, high notes cool) around Alchemy's colour
 *   Rise     - which way the smoke drifts (negative sinks)
 *   Swirl    - how much the turbulence curls it
 * Vents keep smoking until Freeze (Enter / MIDI / toolbar), which leaves the
 * puffs exactly where they hang.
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
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import javax.swing.Timer;
import org.alchemy.core.*;

public class HarmonicSmoke extends AlcModule implements AlcConstants {

    // ----------------------------------------------------------- Settings
    private int amount = 50;        // particles per second at full level
    private int size = 14;          // starting puff radius
    private int life = 40;          // x0.1 s
    private int rise = 40;
    private int swirl = 50;
    private int opacity = 60;
    private boolean harmonic = true;
    private boolean bursts = true;
    /** puffs shared by all the vents ... */
    private static final int MAX_PARTICLES = 1400;
    /** ... and past eight vents, each vent's own share, so the newest never go without */
    private static final int VENT_SHARE = MAX_PARTICLES / 8;
    private static final int ALPHA_STEPS = 6, HUE_STEPS = 8;

    // -------------------------------------------------------------- State
    private static class Puff {

        float x, y, vx, vy, age, life, r0, hue;
    }

    private static class Vent {

        float[] ex, ey;            // emitter points
        final List<Puff> puffs = new ArrayList<Puff>();
        AlcShape[][] buckets = new AlcShape[HUE_STEPS][ALPHA_STEPS];
        AlcShape anchor;
        float carry;               // fractional particles to emit
        float hue, sat, bri;       // base colour
        boolean harmonic;
    }
    private final List<Vent> vents = new ArrayList<Vent>();
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Vent> undone = new AlcUndone<Vent>() {

        @Override
        protected AlcShape anchor(Vent v) {
            return v.anchor;
        }
    };
    private final AlcStrokeRecorder recorder = new AlcStrokeRecorder(3);
    private final Random random = new Random();
    private int lastKick;
    private float time;
    private long lastFrame;
    private AlcToolBarSubSection subToolBarSection;
    private Timer timer;

    public HarmonicSmoke() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastKick = audio.getKickCount();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                List<AlcShape> gone = new ArrayList<AlcShape>();
                for (Vent v : vents) {
                    gone.add(v.anchor);
                }
                AlcStrokeRecorder.removeShapes(gone);
                vents.clear();
                undone.clear();
            }
        });
        timer = new AlcClockTimer(33, new ActionListener() {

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
        undone.cleared(vents);
    }

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);
        subToolBarSection.add(AlcSubControls.slider("Amount", "How much smoke pours out with the music", 0, 100, amount, new AlcSubControls.Setter() {

            public void set(int v) {
                amount = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Size", "Puff size, px", 2, 80, size, new AlcSubControls.Setter() {

            public void set(int v) {
                size = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Life", "How long a puff lasts (x0.1 s)", 5, 150, life, new AlcSubControls.Setter() {

            public void set(int v) {
                life = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Rise", "Drift up (negative: sink)", -100, 100, rise, new AlcSubControls.Setter() {

            public void set(int v) {
                rise = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Swirl", "How much the turbulence curls the smoke", 0, 100, swirl, new AlcSubControls.Setter() {

            public void set(int v) {
                swirl = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Opacity", "How dense each puff is", 5, 255, opacity, new AlcSubControls.Setter() {

            public void set(int v) {
                opacity = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.toggle("Harmonic", "Puff colours follow the pitch of the music (new vents)", harmonic, new AlcSubControls.Setter() {

            public void set(int v) {
                harmonic = v == 1;
            }
        }));
        subToolBarSection.add(AlcSubControls.toggle("Bursts", "A burst of smoke on every kick", bursts, new AlcSubControls.Setter() {

            public void set(int v) {
                bursts = v == 1;
            }
        }));
    }

    // ------------------------------------------------------------ Drawing

    @Override
    public void mousePressed(MouseEvent e) {
        recorder.press(e);
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        recorder.drag(e);
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        List<Point2D.Float> pts = AlcStrokeRecorder.resample(recorder.release(e), 4);
        Vent v = new Vent();
        v.ex = new float[pts.size()];
        v.ey = new float[pts.size()];
        for (int i = 0; i < pts.size(); i++) {
            v.ex[i] = pts.get(i).x;
            v.ey[i] = pts.get(i).y;
        }
        Color c = canvas.getColor();
        float[] hsb = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
        v.hue = hsb[0];
        v.sat = hsb[1];
        v.bri = hsb[2];
        v.harmonic = harmonic;
        v.anchor = new AlcShape(new GeneralPath());
        v.anchor.setAlpha(0);
        canvas.shapes.add(v.anchor);
        for (int h = 0; h < HUE_STEPS; h++) {
            for (int a = 0; a < ALPHA_STEPS; a++) {
                AlcShape s = new AlcShape(new GeneralPath());
                s.setStyle(STYLE_FILL);
                s.setColor(bucketColor(v, h));
                s.setAlpha(Math.max(1, Math.round(opacity * (a + 1) / (float) ALPHA_STEPS)));
                v.buckets[h][a] = s;
                canvas.shapes.add(s);
            }
        }
        vents.add(v);
        emit(v, 6);
        canvas.requestRedraw();
    }

    /** Colour of a hue bucket: buckets spread around the base colour (Harmonic) or all the same. */
    private Color bucketColor(Vent v, int h) {
        if (!v.harmonic) {
            return Color.getHSBColor(v.hue, v.sat, v.bri);
        }
        // low pitch (bucket 0) warmer, high pitch cooler: a 120 degree sweep centred on the base hue
        float off = (h / (float) (HUE_STEPS - 1) - 0.5f) * (1f / 3f);
        float sat = Math.max(0.45f, v.sat);
        float bri = Math.max(0.65f, v.bri);
        return Color.getHSBColor(v.hue + off, sat, bri);
    }

    private void emit(Vent v, int count) {
        float pitch = audio.getPitchConfidence() > 0.4f ? audio.getPitchNormalized() : 0.5f;
        int total = 0;
        for (Vent w : vents) {
            total += w.puffs.size();
        }
        for (int i = 0; i < count; i++, total++) {
            if (vents.size() <= 8 ? total >= MAX_PARTICLES : v.puffs.size() >= VENT_SHARE) {
                return;
            }
            int k = random.nextInt(v.ex.length);
            Puff p = new Puff();
            p.x = v.ex[k] + (random.nextFloat() - 0.5f) * 4;
            p.y = v.ey[k] + (random.nextFloat() - 0.5f) * 4;
            double a = random.nextFloat() * Math.PI * 2;
            float sp = 10 + random.nextFloat() * 30;
            p.vx = (float) Math.cos(a) * sp;
            p.vy = (float) Math.sin(a) * sp - rise * 0.6f;
            p.life = life / 10f * (0.6f + 0.8f * random.nextFloat());
            p.r0 = size * (0.6f + 0.7f * random.nextFloat()) * (1.2f - 0.5f * pitch);
            p.hue = Math.max(0, Math.min(1, pitch + (random.nextFloat() - 0.5f) * 0.15f));
            v.puffs.add(p);
        }
    }

    // ---------------------------------------------------------- Animation

    private void animate() {
        long now = AlcTime.ms();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        time += dt;
        int kc = audio.getKickCount();
        boolean kick = kc != lastKick;
        lastKick = kc;
        if (undone.none(vents)) {
            return;
        }
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        float level = audio.getLevel();
        float rate = amount * 1.2f * (0.1f + 1.4f * level);   // particles per second per vent
        final float turb = 30 + swirl * 2.2f;
        final List<Vent> todo = new ArrayList<Vent>();
        Iterator<Vent> it = vents.iterator();
        while (it.hasNext()) {
            Vent v = it.next();
            if (!on.containsKey(v.anchor)) {
                undone.keep(v);
                List<AlcShape> gone = new ArrayList<AlcShape>();
                for (AlcShape[] row : v.buckets) {
                    for (AlcShape s : row) {
                        gone.add(s);
                    }
                }
                AlcStrokeRecorder.removeShapes(gone);
                it.remove();
                continue;
            }
            v.carry += rate * dt;
            int n = (int) v.carry;
            v.carry -= n;
            if (bursts && kick) {
                n += 4 + amount / 8;
            }
            emit(v, n);

            todo.add(v);
        }
        // Kinseam: every stroke stays alive, however many there are, so they are worked out side by side on all cores
        final float step = dt;
        AlcParallel.forEach(todo.size(), new java.util.function.IntConsumer() {

            public void accept(int i) {
                smoke(todo.get(i), step, turb);
            }
        });
        canvas.requestRedraw();
    }

    /** Move one vent's puffs on by a frame (any thread: touches only this vent) */
    private void smoke(Vent v, float dt, float turb) {
        GeneralPath[][] paths = new GeneralPath[HUE_STEPS][ALPHA_STEPS];
        Iterator<Puff> pi = v.puffs.iterator();
        while (pi.hasNext()) {
            Puff p = pi.next();
            p.age += dt;
            float t = p.age / p.life;
            if (t >= 1) {
                pi.remove();
                continue;
            }
            // curl-like turbulence: rotate through noise angles
            double ang = AlcNoise.noise(p.x * 0.006, p.y * 0.006, time * 0.35) * Math.PI * 2;
            p.vx += (float) Math.cos(ang) * turb * dt;
            p.vy += (float) Math.sin(ang) * turb * dt - rise * 0.9f * dt;
            p.vx *= (float) Math.exp(-dt * 0.9);
            p.vy *= (float) Math.exp(-dt * 0.9);
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            float r = p.r0 * (0.5f + 2.2f * t);
            // fade in quickly, out slowly
            float alpha = t < 0.1f ? t / 0.1f : (1 - t) / 0.9f;
            int a = Math.min(ALPHA_STEPS - 1, (int) (alpha * ALPHA_STEPS));
            int h = v.harmonic ? Math.min(HUE_STEPS - 1, (int) (p.hue * HUE_STEPS)) : 0;
            if (paths[h][a] == null) {
                paths[h][a] = new GeneralPath();
            }
            paths[h][a].append(new Ellipse2D.Float(p.x - r, p.y - r, r * 2, r * 2), false);
        }
        for (int h = 0; h < HUE_STEPS; h++) {
            for (int a = 0; a < ALPHA_STEPS; a++) {
                v.buckets[h][a].setPath(paths[h][a] != null ? paths[h][a] : new GeneralPath());
            }
        }
    }
}
