/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Waveform Calligraphy brush
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.Color;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

/**
 * Waveform Calligraphy: a broad-nib pen. The line is thick moving across the nib and a
 * hairline along it, and the waveform playing while you write is recorded into the ink's two
 * edges, so every stroke keeps the texture of its moment. While the ink is wet the note turns
 * the nib (the brightness stands in with no clear note), the live waveform pulses the
 * thickness along the stroke, kicks and the bass swell the ink and hats flick droplets off
 * its edge in your second colour; in silence the nib sways a little. With Dry set, the ink
 * dries still after that many seconds.
 * <p>
 * A stroke is one filled outline plus one shape for its droplets; dry strokes are left alone.
 */
public class WaveformCalligraphy extends AlcModule implements AlcConstants {

    // ---- Settings
    private int width = 18;      // px, the nib
    private int angle = 35;      // degrees, the nib
    private int hairline = 12;   // % of the width
    private int ink = 50;
    private int wave = 40;
    private int swell = 50;
    private int tilt = 40;
    private int splash = 40;
    private int dry = 0;         // seconds, 0 = never (new strokes)

    private static final float SAMPLE = 3f;        // px between pen samples
    private static final int MAX_POINTS = 4000;    // per stroke
    private static final int STRIDE = 24;          // waveform samples averaged into each recorded ink point
    private static final float FOLLOW = 0.3f;      // how fast the recorded edge follows the music, per point
    private static final double LIVE_PX = 2;       // px of stroke per live waveform sample
    private static final double RAMP = 18;         // px of taper at each end
    private static final int MAX_DROPS = 40;       // per stroke
    private static final long DROP_MS = 650;
    private static final int PARKED = 32;          // undone strokes kept, so a redo brings them back moving

    private static final class Drop {

        double x, y, r;
        long born;
    }

    /** One stroke */
    private final class Stroke {

        final List<float[]> pts = new ArrayList<float[]>();   // x, y, pressure, arc length, rec left, rec right
        final List<Drop> drops = new ArrayList<Drop>();
        final double nibW = width, dryS = dry;
        final long born = System.currentTimeMillis();
        final Color inkCol = canvas.getColor(), dropCol = canvas.getSecondColor();
        final Random random;
        AlcShape inkShape, dropShape;

        Stroke(long seed) {
            random = new Random(seed);
        }
    }

    private Stroke drawing;
    private final List<Stroke> live = new ArrayList<Stroke>();
    private final List<Stroke> parked = new ArrayList<Stroke>();
    private long lastFrame;
    private float[] waveBuf;
    private float peakEnv = 0.05f, kickEnv, bassEnv;
    private double note = 0.5, swayT;
    private int lastKick, lastHat;
    private boolean hatNow;
    private AlcToolBarSubSection subToolBarSection;

    public WaveformCalligraphy() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastKick = audio.getKickCount();
        lastHat = audio.getHatCount();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                live.clear();
                parked.clear();
            }
        });
        AlcClockTimer timer = new AlcClockTimer(16, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                animate();
            }
        });
        lastFrame = System.currentTimeMillis();
        timer.start();
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
    }

    @Override
    protected void cleared() {
        park(live);   // an undone Clear brings them back
        live.clear();
    }

    private void park(List<Stroke> ss) {
        for (Stroke s : ss) {
            if (s.inkShape != null && s != drawing) {
                parked.add(s);
            }
        }
        while (parked.size() > PARKED) {
            parked.remove(0);
        }
    }

    // ---------------------------------------------------------------- UI

    private AlcSubSlider slider(String name, int min, int max, int value, String tip) {
        AlcSubSlider s = new AlcSubSlider(name, min, max, value);
        s.setToolTipText(tip);
        subToolBarSection.add(s);
        return s;
    }

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);
        final AlcSubSlider wi = slider("Width", 4, 80, width, "How wide the nib is (pen pressure too)");
        final AlcSubSlider an = slider("Angle", 0, 180, angle, "The angle the nib is held at: strokes across it are thick, along it thin");
        final AlcSubSlider ha = slider("Hairline", 2, 100, hairline, "How thin the thinnest part is, as a share of the width. 100: an even line");
        final AlcSubSlider in = slider("Ink", 0, 100, ink, "How much the music playing while you write roughens the ink's edges (kept for good)");
        final AlcSubSlider wa = slider("Wave", 0, 100, wave, "How much the live waveform pulses the thickness along the wet ink");
        final AlcSubSlider sw = slider("Swell", 0, 100, swell, "How much kicks and the bass swell the wet ink");
        final AlcSubSlider ti = slider("Tilt", 0, 100, tilt, "How far the note turns the nib (low notes one way, high the other), moving the thick and thin parts");
        final AlcSubSlider sp = slider("Splash", 0, 100, splash, "Hats flick droplets off the wet ink, in your second colour");
        final AlcSubSlider dr = slider("Dry", 0, 60, dry, "Seconds before the ink dries and holds still (new strokes). 0: stays wet");
        ChangeListener l = new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                width = wi.getValue();
                angle = an.getValue();
                hairline = ha.getValue();
                ink = in.getValue();
                wave = wa.getValue();
                swell = sw.getValue();
                tilt = ti.getValue();
                splash = sp.getValue();
                dry = dr.getValue();
            }
        };
        for (AlcSubSlider x : new AlcSubSlider[]{wi, an, ha, in, wa, sw, ti, sp, dr}) {
            x.addChangeListener(l);
        }
    }

    // ---------------------------------------------------------------- drawing

    private float pressure() {
        float p = canvas.getPenPressure();
        return p <= 0 ? 1f : Math.max(0.2f, Math.min(1f, p));
    }

    @Override
    public void mousePressed(MouseEvent e) {
        Stroke s = new Stroke(System.nanoTime());
        drawing = s;
        live.add(s);
        s.pts.add(new float[]{e.getX(), e.getY(), pressure(), 0, 0, 0});
        update(s, System.currentTimeMillis(), 1);
        canvas.redraw();
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        Stroke s = drawing;
        if (s == null || s.pts.size() >= MAX_POINTS) {
            return;
        }
        float[] last = s.pts.get(s.pts.size() - 1);
        float dx = e.getX() - last[0], dy = e.getY() - last[1];
        float d = (float) Math.hypot(dx, dy);
        if (d < SAMPLE) {
            return;
        }
        int steps = Math.min((int) (d / SAMPLE), MAX_POINTS - s.pts.size());
        float p = pressure();
        // the music playing now, written into the new ink
        waveBuf = audio.getWaveform(waveBuf);
        int n = audio.getWaveformSize();
        float[] recL = CalligMath.record(waveBuf, n, steps, STRIDE), recR = CalligMath.record(waveBuf, n - STRIDE / 2, steps, STRIDE);
        for (int i = 0; i < steps; i++) {
            recL[i] = (float) CalligMath.norm(recL[i], peakEnv);
            recR[i] = (float) CalligMath.norm(recR[i], peakEnv);
        }
        // eased on from the last point, so the edge flows on between pen moves
        recL = CalligMath.follow(last[4], recL, FOLLOW);
        recR = CalligMath.follow(last[5], recR, FOLLOW);
        for (int i = 1; i <= steps; i++) {
            s.pts.add(new float[]{last[0] + dx * i / steps, last[1] + dy * i / steps, p, last[3] + d * i / steps, recL[i - 1], recR[i - 1]});
        }
        update(s, System.currentTimeMillis(), 1);
        canvas.redraw();
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        Stroke s = drawing;
        if (s == null) {
            return;
        }
        drawing = null;
        if (s.inkShape == null) {
            live.remove(s);
        }
        canvas.commitShapes();
        canvas.redraw();
    }

    // ---------------------------------------------------------------- motion

    private void animate() {
        long now = System.currentTimeMillis();
        double dt = Math.min(0.1, (now - lastFrame) / 1000.0);
        lastFrame = now;
        listen((float) dt);
        swayT += dt;
        if (live.isEmpty() && parked.isEmpty()) {
            hatNow = false;
            return;
        }
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        // redone (or an undone Clear): back on the canvas, so back to moving
        for (Iterator<Stroke> pi = parked.iterator(); pi.hasNext();) {
            Stroke s = pi.next();
            if (on.containsKey(s.inkShape)) {
                pi.remove();
                live.add(s);
            }
        }
        boolean any = false;
        for (Iterator<Stroke> it = live.iterator(); it.hasNext();) {
            Stroke s = it.next();
            double w = CalligMath.wet(now - s.born, s.dryS);
            if (s == drawing) {
                w = 1;
            } else if (s.inkShape == null || !on.containsKey(s.inkShape)) {
                it.remove();   // undone or cleared
                if (s.inkShape != null) {
                    park(java.util.Collections.singletonList(s));
                }
                continue;
            }
            if (hatNow && w > 0 && splash > 0) {
                splash(s, now);
            }
            update(s, now, w);
            any = true;
            if (w <= 0) {
                it.remove();   // dry: still from now on
            }
        }
        hatNow = false;
        if (any) {
            canvas.requestRedraw();
        }
    }

    /** The music: the live waveform and its peak, kick, bass, hats and the note */
    private void listen(float dt) {
        waveBuf = audio.getWaveform(waveBuf);
        float m = 0;
        for (int i = 0; i < waveBuf.length; i++) {
            m = Math.max(m, Math.abs(waveBuf[i]));
        }
        peakEnv = Math.max(m, peakEnv * (float) Math.exp(-dt * 1.5));
        int kc = audio.getKickCount(), hc = audio.getHatCount();
        kickEnv = kc != lastKick ? 1f : kickEnv * (float) Math.exp(-dt * 6);
        lastKick = kc;
        hatNow = hatNow || hc != lastHat;
        lastHat = hc;
        bassEnv = Math.max(audio.getBass(), bassEnv * (float) Math.exp(-dt * 4));
        boolean sure = audio.getPitch() > 0 && audio.getPitchConfidence() > 0.4f;
        double target = sure ? audio.getPitchNormalized() : audio.getBrightness();
        note += (target - note) * Math.min(1, dt * 3);
    }

    /** Hats flick a few droplets off the wet ink */
    private void splash(Stroke s, long now) {
        int count = s.pts.size();
        if (count < 3) {
            return;
        }
        int k = 1 + Math.round(splash / 100f * 3);
        for (int q = 0; q < k; q++) {
            if (s.drops.size() >= MAX_DROPS) {
                s.drops.remove(0);
            }
            int i = 1 + s.random.nextInt(count - 2);
            float[] a = s.pts.get(i - 1), b = s.pts.get(i + 1), p = s.pts.get(i);
            double dx = b[0] - a[0], dy = b[1] - a[1], len = Math.max(1e-6, Math.hypot(dx, dy));
            double side = s.random.nextBoolean() ? 1 : -1;
            double off = s.nibW * 0.5 + 2 + s.random.nextDouble() * 14 * splash / 100.0;
            Drop d = new Drop();
            d.x = p[0] - dy / len * off * side + (s.random.nextDouble() - 0.5) * 4;
            d.y = p[1] + dx / len * off * side + (s.random.nextDouble() - 0.5) * 4;
            d.r = (1.5 + s.random.nextDouble() * 3) * Math.sqrt(s.nibW / 18.0);
            d.born = now;
            s.drops.add(d);
        }
    }

    /** Lay out the stroke's ink and droplets; 'wet' (0..1) scales everything the live music does */
    private void update(Stroke s, long now, double wet) {
        int count = s.pts.size();
        float[][] pts = s.pts.toArray(new float[count][]);
        double len = pts[count - 1][3];
        // the note turns the nib; wet ink also sways a little, so it breathes in silence
        double nibA = Math.toRadians(angle) + wet * (tilt / 100.0 * (note - 0.5) * 1.4 + 0.08 * Math.sin(swayT * 0.9));
        double hair = hairline / 100.0;
        double inkA = ink / 100.0 * 0.5, waveA = wet * wave / 100.0 * 0.6;
        double swellF = 1 + wet * swell / 100.0 * (0.5 * kickEnv + 0.25 * bassEnv);
        int n = waveBuf == null ? 0 : waveBuf.length;
        double[] left = new double[count], right = new double[count];
        for (int i = 0; i < count; i++) {
            float[] a = pts[Math.max(0, i - 2)], b = pts[Math.min(count - 1, i + 2)];
            double dir = Math.atan2(b[1] - a[1], b[0] - a[0]);
            double half = s.nibW / 2 * CalligMath.nib(dir, nibA, hair) * pts[i][2] * CalligMath.taper(pts[i][3], len, RAMP) * swellF;
            if (waveA > 0 && n > 0) {
                int wi = n - 1 - (int) (pts[i][3] / LIVE_PX) % n;
                half *= Math.max(0.15, 1 + waveA * CalligMath.norm(waveBuf[wi], peakEnv));
            }
            left[i] = Math.max(0.3, half * (1 + inkA * pts[i][4]));
            right[i] = Math.max(0.3, half * (1 + inkA * pts[i][5]));
        }
        GeneralPath g = new GeneralPath(GeneralPath.WIND_NON_ZERO, 2 * count + 2);
        if (count == 1) {
            double r = Math.max(0.5, s.nibW / 2 * Math.max(hair, 0.35) * pts[0][2]);
            g.append(new Ellipse2D.Double(pts[0][0] - r, pts[0][1] - r, 2 * r, 2 * r), false);
        } else {
            CalligMath.outline(g, pts, count, left, right);
        }
        GeneralPath drops = new GeneralPath();
        for (Iterator<Drop> it = s.drops.iterator(); it.hasNext();) {
            Drop d = it.next();
            double age = (now - d.born) / (double) DROP_MS;
            if (age >= 1 || wet <= 0) {
                it.remove();
                continue;
            }
            double r = d.r * (1 - age * age);
            drops.append(new Ellipse2D.Double(d.x - r, d.y - r, 2 * r, 2 * r), false);
        }
        if (s.inkShape == null) {
            s.inkShape = new AlcShape(g, s.inkCol, 255, STYLE_FILL, 1);
            canvas.createShapes.add(s.inkShape);
            s.dropShape = new AlcShape(drops, s.dropCol, 255, STYLE_FILL, 1);
            canvas.createShapes.add(s.dropShape);
        } else {
            s.inkShape.setPath(g);
            s.dropShape.setPath(drops);
        }
    }
}
