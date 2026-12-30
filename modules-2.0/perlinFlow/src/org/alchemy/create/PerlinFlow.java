/*
 * Perlin Flow - an audio-driven flow field for Kinseam (http://al.chemy.org)
 *
 * Draw a stroke and it seeds a field of streamlines - like wind, hair or
 * marbled paper - that follow invisible Perlin-noise currents. The current
 * drifts faster with the music, each kick swings the whole field, and the
 * bass makes the lines reach further.
 *   Lines   - how many streamlines
 *   Length  - how far each one runs
 *   Scale   - big lazy currents or tight eddies
 *   Drift   - how fast the field changes with the music
 *   Turn    - how hard a kick swings the field
 *   Spread  - how far from your stroke the lines start
 * Strokes stay live until Freeze (Enter / MIDI / toolbar) bakes them.
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import javax.swing.Timer;
import org.alchemy.core.*;

public class PerlinFlow extends AlcModule implements AlcConstants {

    // ----------------------------------------------------------- Settings
    private int lines = 80;
    private int length = 120;       // px
    private int scale = 40;         // noise scale
    private int drift = 40;
    private int turn = 40;
    private int spread = 40;        // px

    // -------------------------------------------------------------- State
    private static class Field {

        float[] sx, sy;            // seeds
        float z;                   // its own time
        float angle, angleVel;     // whole-field swing
        int length;
        float scale;
        AlcShape shape;
    }
    private final List<Field> fields = new ArrayList<Field>();
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Field> undone = new AlcUndone<Field>() {

        @Override
        protected AlcShape anchor(Field f) {
            return f.shape;
        }
    };
    private final AlcStrokeRecorder recorder = new AlcStrokeRecorder(3);
    private final Random random = new Random();
    private int lastKick;
    private long lastFrame;
    private AlcToolBarSubSection subToolBarSection;
    private Timer timer;

    public PerlinFlow() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastKick = audio.getKickCount();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                fields.clear();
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
        undone.cleared(fields);
    }

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);
        subToolBarSection.add(AlcSubControls.slider("Lines", "How many streamlines (new strokes)", 5, 400, lines, new AlcSubControls.Setter() {

            public void set(int v) {
                lines = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Length", "How far each line runs, px", 10, 600, length, new AlcSubControls.Setter() {

            public void set(int v) {
                length = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Scale", "Big lazy currents (high) or tight eddies (low)", 5, 100, scale, new AlcSubControls.Setter() {

            public void set(int v) {
                scale = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Drift", "How fast the currents change with the music", 0, 100, drift, new AlcSubControls.Setter() {

            public void set(int v) {
                drift = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Turn", "How hard each kick swings the field", 0, 100, turn, new AlcSubControls.Setter() {

            public void set(int v) {
                turn = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Spread", "How far from your stroke lines start, px (new strokes)", 0, 300, spread, new AlcSubControls.Setter() {

            public void set(int v) {
                spread = v;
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
        List<Point2D.Float> pts = AlcStrokeRecorder.resample(recorder.release(e), 2);
        Field f = new Field();
        f.sx = new float[lines];
        f.sy = new float[lines];
        for (int i = 0; i < lines; i++) {
            Point2D.Float p = pts.get(random.nextInt(pts.size()));
            double a = random.nextFloat() * Math.PI * 2;
            float r = spread * (float) Math.sqrt(random.nextFloat());
            f.sx[i] = p.x + (float) Math.cos(a) * r;
            f.sy[i] = p.y + (float) Math.sin(a) * r;
        }
        f.z = random.nextFloat() * 100;
        f.shape = new AlcShape(new GeneralPath());
        f.shape.setStyle(STYLE_STROKE);
        canvas.shapes.add(f.shape);
        update(f);
        fields.add(f);
        canvas.requestRedraw();
    }

    // ---------------------------------------------------------- Animation

    private void animate() {
        long now = AlcTime.ms();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        int k = audio.getKickCount();
        boolean kick = k != lastKick;
        lastKick = k;
        if (undone.none(fields)) {
            return;
        }
        float level = audio.getLevel();
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        final List<Field> todo = new ArrayList<Field>();
        Iterator<Field> it = fields.iterator();
        while (it.hasNext()) {
            Field f = it.next();
            if (!on.containsKey(f.shape)) {
                undone.keep(f);
                it.remove();
                continue;
            }
            f.z += dt * (drift / 100f) * (0.08f + 0.9f * level);
            if (kick) {
                f.angleVel += (random.nextBoolean() ? 1 : -1) * (turn / 100f) * 6f;
            }
            // the swing springs back so the field rocks rather than spins away
            f.angleVel += (-8f * f.angle - 3f * f.angleVel) * dt;
            f.angle += f.angleVel * dt;
            todo.add(f);
        }
        // Kinseam: every stroke stays alive, however many there are, so they are worked out side by side on all cores
        AlcParallel.forEach(todo.size(), new java.util.function.IntConsumer() {

            public void accept(int i) {
                update(todo.get(i));
            }
        });
        canvas.requestRedraw();
    }

    private void update(Field f) {
        float bass = audio.getBass();
        double freq = 0.0005 + (100 - scale) * 0.00012;
        float step = 4f;
        int steps = Math.max(2, (int) (length * (0.6f + 0.8f * bass) / step));
        GeneralPath p = new GeneralPath();
        for (int i = 0; i < f.sx.length; i++) {
            float x = f.sx[i], y = f.sy[i];
            p.moveTo(x, y);
            for (int s = 0; s < steps; s++) {
                double a = AlcNoise.fbm(x * freq, y * freq, f.z, 2) * Math.PI * 2.5 + f.angle;
                x += (float) Math.cos(a) * step;
                y += (float) Math.sin(a) * step;
                p.lineTo(x, y);
            }
        }
        f.shape.setPath(p);
    }
}
