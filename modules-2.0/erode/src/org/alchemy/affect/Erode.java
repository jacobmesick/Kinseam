/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Erode (affect)
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.affect;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.GeneralPath;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Random;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

/**
 * Erode (Affect): strokes wear away over a number of bars, in time with the tempo. Bites
 * start on a filled stroke's edges and grow, its edges wear in, and lines break into dashes
 * that get thinner. Each kick chips a little more off. Over the last quarter of its life a
 * stroke fades out, then it leaves the canvas (between strokes, so Undo stays in step).
 * "Everything" erodes what is already on the canvas too: a slow way to clear it.
 * Turning Erode off gives back every stroke that hasn't gone yet, whole.
 * Strokes a brush is still moving only fade; they start to crumble once they are still.
 */
public class Erode extends AlcModule implements AlcConstants {

    static final String[] TAKES = {"New strokes", "Everything"};
    static final int STAGES = 16;
    /** Outlines above this many points are too heavy to cut each step: they only fade */
    static final int MAX_POINTS = 3000;
    /** Outline rebuilds per frame, so a crowd of strokes doesn't stall a frame */
    static final int REBUILDS_PER_FRAME = 3;

    // ---- Settings
    private int life = 8;       // bars
    private int crumble = 60;   // %
    private int thin = 50;      // %
    private int kick = 30;      // %
    private int takes = 0;

    private static final class Wear {

        final AlcShape shape;
        GeneralPath original;
        GeneralPath lastSet;
        final boolean line;
        final float width;
        final long seed;
        float[] seeds;          // fills: the bites
        boolean heavy;          // too many points to cut
        double age;
        int stage = 0;
        long moved;             // when a brush last changed its outline

        Wear(AlcShape s, long seed) {
            shape = s;
            line = s.getStyle() == STYLE_STROKE;
            width = s.getLineWidth();
            this.seed = seed;
            rebase(s.getPath(), 0);
        }

        void rebase(GeneralPath p, long now) {
            original = new GeneralPath(p);
            lastSet = p;
            moved = now;
            seeds = null;
            List<float[]> lines = ErodeMath.flatten(original);
            int pts = 0;
            for (float[] l : lines) {
                pts += l.length / 2;
            }
            heavy = pts > MAX_POINTS;
            if (!line && !heavy) {
                java.awt.Rectangle b = original.getBounds();
                float size = (float) Math.max(3, Math.min(40, Math.sqrt(b.getWidth() * b.getHeight()) / 6));
                Random r = new Random(seed);
                int n = 18 + Math.min(30, pts / 40);
                seeds = ErodeMath.mix(r, ErodeMath.seeds(r, lines, n, size), ErodeMath.pits(r, original, n / 3, size));
            }
            stage = -1;
        }
    }
    private final List<Wear> wears = new ArrayList<Wear>();
    private IdentityHashMap<AlcShape, Boolean> before;
    private boolean penDown;
    private int lastKick;
    private long lastFrame;
    private long nextSeed = 1;
    private AlcToolBarSubSection subToolBarSection;
    private Timer timer;

    public Erode() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastKick = audio.getKickCount();
        timer = new AlcClockTimer(16, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                animate();
            }
        });
        timer.start();
        if (takes == 1) {
            adoptAll();
        }
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
        lastKick = audio.getKickCount();
        lastFrame = 0;
        if (!timer.isRunning()) {
            timer.start();
        }
        if (takes == 1) {
            adoptAll();
        }
    }

    /** Turned off: every stroke that hasn't gone comes back whole */
    @Override
    protected void deselect() {
        for (Wear w : wears) {
            restore(w);
        }
        wears.clear();
        timer.stop();
        canvas.requestRedraw();
    }

    @Override
    protected void cleared() {
        wears.clear();
    }

    private void restore(Wear w) {
        if (w.shape.getPath() == w.lastSet) {
            w.shape.setPath(new GeneralPath(w.original));
        }
        if (w.line) {
            w.shape.setLineWidth(w.width);
        }
        AlcTint.fade(w.shape, 1f);
    }

    // ----------------------------------------------------------------- UI

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);
        final AlcSubSlider l = new AlcSubSlider("Life", 1, 32, life);
        l.setToolTipText("How many bars a stroke lasts, from drawn to gone");
        final AlcSubSlider c = new AlcSubSlider("Crumble", 0, 100, crumble);
        c.setToolTipText("How big the bites get: 0 wears it smoothly, 100 breaks it into crumbs");
        final AlcSubSlider t = new AlcSubSlider("Thin", 0, 100, thin);
        t.setToolTipText("How much the edges wear in and lines get thinner");
        final AlcSubSlider k = new AlcSubSlider("Kick", 0, 100, kick);
        k.setToolTipText("How much each kick chips off");
        ChangeListener cl = new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                life = l.getValue();
                crumble = c.getValue();
                thin = t.getValue();
                kick = k.getValue();
            }
        };
        l.addChangeListener(cl);
        c.addChangeListener(cl);
        t.addChangeListener(cl);
        k.addChangeListener(cl);
        final AlcSubComboBox tk = new AlcSubComboBox("Erode");
        for (String n : TAKES) {
            tk.addItem(n);
        }
        tk.setSelectedIndex(takes);
        tk.setToolTipText("Only strokes drawn from now on, or everything on the canvas too");
        tk.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                takes = Math.max(0, tk.getSelectedIndex());
                if (takes == 1) {
                    adoptAll();
                }
            }
        });
        subToolBarSection.add(l);
        subToolBarSection.add(c);
        subToolBarSection.add(t);
        subToolBarSection.add(k);
        subToolBarSection.add(tk);
    }

    // ------------------------------------------------------------ Strokes

    @Override
    public void mousePressed(MouseEvent e) {
        penDown = true;
        before = new IdentityHashMap<AlcShape, Boolean>();
        for (AlcShape s : canvas.shapes) {
            before.put(s, Boolean.TRUE);
        }
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        final IdentityHashMap<AlcShape, Boolean> snap = before;
        before = null;
        penDown = false;
        if (snap == null) {
            return;
        }
        // the brush (and delayed echoes) may still add shapes for a moment
        Timer t = new Timer(200, new ActionListener() {

            public void actionPerformed(ActionEvent ev) {
                adopt(snap);
            }
        });
        t.setRepeats(false);
        t.start();
    }

    /** Everything on the canvas that isn't wearing yet starts to */
    private void adoptAll() {
        adopt(new IdentityHashMap<AlcShape, Boolean>());
    }

    private void adopt(IdentityHashMap<AlcShape, Boolean> skip) {
        IdentityHashMap<AlcShape, Boolean> taken = new IdentityHashMap<AlcShape, Boolean>();
        for (Wear w : wears) {
            taken.put(w.shape, Boolean.TRUE);
        }
        for (AlcShape s : AlcStrokeRecorder.onCanvas().keySet()) {
            if (!skip.containsKey(s) && !taken.containsKey(s) && s.getPath() != null) {
                AlcMusic.release(s);
                wears.add(new Wear(s, nextSeed++ * 7919L));
            }
        }
    }

    // ---------------------------------------------------------- Animation

    private void animate() {
        long now = System.currentTimeMillis();
        long dt = lastFrame == 0 ? 16 : Math.min(200, now - lastFrame);
        lastFrame = now;
        int k = audio.getKickCount();
        boolean hit = k != lastKick;
        lastKick = k;
        if (wears.isEmpty()) {
            return;
        }
        double bar = AlcAudioClock.get().periodMs(1);
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        IdentityHashMap<AlcShape, Boolean> gone = null;
        int rebuilds = 0;
        boolean changed = false;
        for (int i = wears.size() - 1; i >= 0; i--) {
            Wear w = wears.get(i);
            if (!on.containsKey(w.shape) || w.shape.getPath() == null) {
                wears.remove(i);    // undone, cleared or frozen away
                continue;
            }
            if (w.shape.getPath() != w.lastSet) {
                w.rebase(w.shape.getPath(), now);   // a brush is still moving it
            }
            w.age = ErodeMath.step(w.age, dt, bar, life);
            if (hit) {
                w.age = ErodeMath.chip(w.age, kick);
            }
            if (w.age >= 1) {
                if (penDown) {
                    continue;   // leave the canvas between strokes, so Undo stays in step
                }
                if (gone == null) {
                    gone = new IdentityHashMap<AlcShape, Boolean>();
                }
                gone.put(w.shape, Boolean.TRUE);
                wears.remove(i);
                continue;
            }
            AlcTint.fade(w.shape, (float) ErodeMath.fade(w.age));
            changed = true;
            boolean still = now - w.moved > 300;
            int st = ErodeMath.stage(w.age, STAGES);
            if (still && st != w.stage && rebuilds < REBUILDS_PER_FRAME) {
                rebuilds++;
                w.stage = st;
                build(w);
            }
        }
        if (gone != null) {
            AlcLayerLimit.removeShapes(gone);
        } else if (changed) {
            canvas.requestRedraw();
        }
    }

    /** The stroke's outline for its current step */
    private void build(Wear w) {
        double age = w.stage / (double) STAGES;
        GeneralPath p;
        if (w.line) {
            w.shape.setLineWidth((float) ErodeMath.width(w.width, age, thin));
            List<float[]> out = new ArrayList<float[]>();
            Random r = new Random(w.seed);
            for (float[] l : ErodeMath.flatten(w.original)) {
                out.addAll(ErodeMath.dash(l, r, age, crumble));
            }
            p = ErodeMath.toPath(out);
        } else if (w.heavy || w.seeds == null) {
            return;
        } else {
            p = ErodeMath.erode(w.original, w.seeds, age, crumble, ErodeMath.wear(age, thin));
        }
        w.shape.setPath(p);
        w.lastSet = w.shape.getPath();
    }
}
