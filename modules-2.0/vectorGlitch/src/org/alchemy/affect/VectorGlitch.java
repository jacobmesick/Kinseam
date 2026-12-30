/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.affect;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

/**
 * Kinseam Vector Glitch (Affect): every stroke drawn while it is on glitches with the
 * music - not the pixels, the lines themselves.
 * <ul>
 * <li><b>Tear</b> - the stroke breaks at a few points and the pieces jump apart</li>
 * <li><b>Slice</b> - horizontal bands of the stroke slide sideways, like a bad video signal</li>
 * <li><b>Crunch</b> - the line snaps onto a coarse grid, gone digital</li>
 * <li><b>Stutter</b> - the whole stroke skips back and forth like a stuck frame</li>
 * <li><b>Mix</b> - a different one each time</li>
 * </ul>
 * Each hit of the trigger glitches some of the strokes (Amount); they snap back over Hold.
 * Strokes that aren't glitching are left exactly as they are, so they stay cached.
 * Freeze keeps them as they are at that moment.
 */
public class VectorGlitch extends AlcModule implements AlcConstants {

    static final String[] MODES = {"Tear", "Slice", "Crunch", "Stutter", "Mix"};
    static final int TEAR = 0, SLICE = 1, CRUNCH = 2, STUTTER = 3, MIX = 4;
    static final String[] TRIGGERS = {"Snare", "Kick", "Hat", "Change", "Clock 1/4", "Clock 1/8"};

    // ----------------------------------------------------------- Settings
    private int mode = TEAR;
    private int trigger = 0;
    private int amount = 60;    // % of strokes hit each time
    private int size = 25;      // how far, px
    private int hold = 250;     // ms to snap back
    private int pieces = 3;     // tears / bands

    // -------------------------------------------------------------- State
    private static final class Glitch {

        final AlcShape shape;
        /** the outline as polylines (curves flattened), one float[] {x0,y0,x1,y1...} per subpath */
        List<float[]> lines;
        final boolean closed;
        float x0, w, y0, h;
        GeneralPath original;
        GeneralPath lastSet;
        // the current glitch
        int kind = -1;
        float energy;           // 1 at the hit, falls to 0 over Hold
        long started;
        float[] offsets;        // per piece / band: x, y pairs
        int[] cuts;             // Tear: where each piece starts, as a share (0..999) of the width
        float hopX, hopY;       // Stutter

        Glitch(AlcShape s) {
            shape = s;
            closed = s.getStyle() == STYLE_FILL;
            rebase(s.getPath());
        }

        /** Take the stroke as it is now as the shape to glitch (another brush may still move it) */
        void rebase(GeneralPath p) {
            original = new GeneralPath(p);
            lastSet = p;
            lines = flatten(original);
            Rectangle2D b = original.getBounds2D();
            x0 = (float) b.getX();
            w = (float) Math.max(1, b.getWidth());
            y0 = (float) b.getY();
            h = (float) Math.max(1, b.getHeight());
        }
    }
    private final List<Glitch> glitches = new ArrayList<Glitch>();
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Glitch> undone = new AlcUndone<Glitch>() {

        @Override
        protected AlcShape anchor(Glitch g) {
            return g.shape;
        }
    };
    private IdentityHashMap<AlcShape, Boolean> before;
    private final Random random = new Random(0x61173C);
    private static final int MAX_STROKES = 100000;   // every stroke stays alive; this only stops a runaway
    private boolean penDown = false;

    private int lastKick, lastSnare, lastHat;
    private final long[] lastTick = {Long.MAX_VALUE};
    private float lastChange;
    private long lastChangeHit;

    private AlcToolBarSubSection subToolBarSection;
    private Timer timer;

    public VectorGlitch() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastKick = audio.getKickCount();
        lastSnare = audio.getSnareCount();
        lastHat = audio.getHatCount();
        refreshKnown();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                glitches.clear();
                undone.clear();
            }
        });
        timer = new AlcClockTimer(16, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                animate();
            }
        });
        timer.start();
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
        refreshKnown();
        if (!timer.isRunning()) {
            timer.start();
        }
    }

    /** Turned off: every stroke goes back to how it was drawn */
    @Override
    protected void deselect() {
        for (Glitch g : glitches) {
            if (g.shape.getPath() == g.lastSet) {
                g.shape.setPath(new GeneralPath(g.original));
            }
        }
        glitches.clear();
        undone.clear();
        timer.stop();
        canvas.requestRedraw();
    }

    @Override
    protected void cleared() {
        undone.cleared(glitches);
    }

    // ----------------------------------------------------------------- UI
    private interface IntSetter {

        void set(int v);
    }

    private AlcSubSlider slider(String name, String tip, int min, int max, int v, final IntSetter setter) {
        final AlcSubSlider s = new AlcSubSlider(name, min, max, v);
        s.setToolTipText(tip);
        s.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                setter.set(s.getValue());
            }
        });
        return s;
    }

    private AlcSubComboBox list(String name, String tip, String[] items, int v, final IntSetter setter) {
        final AlcSubComboBox b = new AlcSubComboBox(name);
        for (String i : items) {
            b.addItem(i);
        }
        b.setSelectedIndex(v);
        b.setToolTipText(tip);
        b.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (b.getSelectedIndex() >= 0) {
                    setter.set(b.getSelectedIndex());
                }
            }
        });
        return b;
    }

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);
        subToolBarSection.add(list("Glitch", "Tear: the line breaks apart. Slice: bands slide sideways. "
                + "Crunch: snaps onto a grid. Stutter: skips like a stuck frame. Mix: any of them", MODES, mode, new IntSetter() {

            public void set(int v) {
                mode = v;
            }
        }));
        subToolBarSection.add(list("On", "What sets the glitch off: a drum, Change (the sound suddenly getting busier) or the tempo clock",
                TRIGGERS, trigger, new IntSetter() {

            public void set(int v) {
                trigger = v;
            }
        }));
        subToolBarSection.add(slider("Amount", "How many of the strokes glitch on each hit", 0, 100, amount, new IntSetter() {

            public void set(int v) {
                amount = v;
            }
        }));
        subToolBarSection.add(slider("Size", "How far the pieces jump, in pixels", 1, 120, size, new IntSetter() {

            public void set(int v) {
                size = v;
            }
        }));
        subToolBarSection.add(slider("Pieces", "How many tears or bands", 1, 12, pieces, new IntSetter() {

            public void set(int v) {
                pieces = v;
            }
        }));
        subToolBarSection.add(slider("Hold", "How long a glitch lasts before it snaps back, ms", 30, 1500, hold, new IntSetter() {

            public void set(int v) {
                hold = v;
            }
        }));
    }

    // ------------------------------------------------------------ Strokes

    @Override
    public void mousePressed(MouseEvent e) {
        penDown = true;
    }

    private void refreshKnown() {
        before = AlcStrokeRecorder.onCanvas();
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        // let the brush finish its stroke first
        Timer t = new Timer(80, new ActionListener() {

            public void actionPerformed(ActionEvent ev) {
                adopt();
                penDown = false;
                refreshKnown();
            }
        });
        t.setRepeats(false);
        t.start();
    }

    /** Every shape that appeared during the stroke can glitch from now on */
    private void adopt() {
        if (before == null) {
            return;
        }
        IdentityHashMap<AlcShape, Boolean> seen = new IdentityHashMap<AlcShape, Boolean>();
        for (Glitch g : glitches) {
            seen.put(g.shape, Boolean.TRUE);
        }
        List<List<AlcShape>> lists = new ArrayList<List<AlcShape>>();
        lists.add(canvas.shapes);
        lists.add(canvas.createShapes);
        lists.add(canvas.affectShapes);
        for (List<AlcShape> list : lists) {
            for (AlcShape s : list) {
                if (!before.containsKey(s) && !seen.containsKey(s) && s.getPath() != null) {
                    AlcMusic.release(s);
                    glitches.add(new Glitch(s));
                    seen.put(s, Boolean.TRUE);
                }
            }
        }
        while (glitches.size() > MAX_STROKES) {
            glitches.remove(0);
        }
    }

    // ---------------------------------------------------------- Animation

    /** Did the trigger fire since the last frame? */
    private boolean fired(long now) {
        int k = audio.getKickCount(), s = audio.getSnareCount(), h = audio.getHatCount();
        boolean kick = k != lastKick, snare = s != lastSnare, hat = h != lastHat;
        lastKick = k;
        lastSnare = s;
        lastHat = h;
        float ch = audio.getFlux();
        boolean change = ch > 0.6f && ch > lastChange + 0.08f && now - lastChangeHit > 120;
        lastChange = ch;
        if (change) {
            lastChangeHit = now;
        }
        switch (trigger) {
            case 1: return kick;
            case 2: return hat;
            case 3: return change;
            case 4: return AlcAudioClock.get().ticked(3, lastTick);
            case 5: return AlcAudioClock.get().ticked(5, lastTick);
            default: return snare;
        }
    }

    private void animate() {
        long now = AlcTime.ms();
        boolean hit = fired(now);
        if (!penDown) {
            refreshKnown();
        }
        if (undone.none(glitches)) {
            return;
        }
        IdentityHashMap<AlcShape, Boolean> onCanvas = AlcStrokeRecorder.onCanvas();
        boolean changed = false;
        Iterator<Glitch> it = glitches.iterator();
        while (it.hasNext()) {
            Glitch g = it.next();
            // gone (undo, clear, stroke limit): let go
            if (!onCanvas.containsKey(g.shape) || g.shape.getPath() == null) {
                undone.keep(g);
                it.remove();
                continue;
            }
            // a live brush (Circuit Trace, Music...) moved it: glitch on top of its new shape
            if (g.shape.getPath() != g.lastSet) {
                g.rebase(g.shape.getPath());
            }
            if (hit && random.nextInt(100) < amount) {
                start(g, now);
            }
            if (g.kind < 0) {
                continue;   // resting: untouched, so the renderer keeps it cached
            }
            float t = (now - g.started) / (float) Math.max(30, hold);
            if (t >= 1) {
                g.kind = -1;
                g.energy = 0;
                set(g, new GeneralPath(g.original));
                changed = true;
                continue;
            }
            // a glitch doesn't ease: it holds hard, then drops away at the end
            g.energy = t < 0.7f ? 1f : 1f - (t - 0.7f) / 0.3f;
            set(g, shape(g, now));
            changed = true;
        }
        if (changed) {
            canvas.requestRedraw();
        }
    }

    private void set(Glitch g, GeneralPath p) {
        g.shape.setPath(p);
        g.lastSet = g.shape.getPath();
    }

    /** A new glitch on a stroke: pick what happens to it */
    private void start(Glitch g, long now) {
        g.kind = mode == MIX ? random.nextInt(4) : mode;
        g.started = now;
        g.energy = 1;
        int n = Math.max(1, pieces);
        g.offsets = new float[(n + 1) * 2];
        for (int i = 0; i < g.offsets.length; i += 2) {
            // mostly sideways: that's what reads as "signal" rather than "explosion"
            g.offsets[i] = (random.nextFloat() * 2 - 1) * size;
            g.offsets[i + 1] = (random.nextFloat() * 2 - 1) * size * 0.35f;
        }
        if (g.kind == TEAR) {
            g.cuts = new int[n];
            for (int i = 0; i < n; i++) {
                g.cuts[i] = random.nextInt(1000);   // a share of the width, 0..999
            }
            java.util.Arrays.sort(g.cuts);
        }
        if (g.kind == SLICE) {
            // some bands stay put, which makes the moving ones read as slices
            for (int i = 0; i < g.offsets.length; i += 2) {
                if (random.nextInt(3) == 0) {
                    g.offsets[i] = 0;
                }
                g.offsets[i + 1] = 0;
            }
        }
        g.hopX = (random.nextFloat() * 2 - 1) * size;
        g.hopY = (random.nextFloat() * 2 - 1) * size * 0.5f;
    }

    /** The stroke as it looks this frame */
    private GeneralPath shape(Glitch g, long now) {
        float e = g.energy;
        GeneralPath p = new GeneralPath(GeneralPath.WIND_NON_ZERO);
        switch (g.kind) {
            case TEAR:
                // vertical rips across the width, so both sides of a filled trace move together
                for (float[] l : g.lines) {
                    int last = -1;
                    for (int i = 0; i < l.length; i += 2) {
                        long share = (long) ((l[i] - g.x0) / g.w * 1000);
                        int piece = 0;
                        while (piece < g.cuts.length && share >= g.cuts[piece]) {
                            piece++;
                        }
                        float x = l[i] + g.offsets[piece * 2] * e, y = l[i + 1] + g.offsets[piece * 2 + 1] * e;
                        if (i == 0 || (piece != last && !g.closed)) {
                            p.moveTo(x, y);   // a line breaks cleanly; a filled outline shears instead
                        } else {
                            p.lineTo(x, y);
                        }
                        last = piece;
                    }
                    if (g.closed) {
                        p.closePath();
                    }
                }
                return p;
            case SLICE: {
                int bands = Math.max(1, pieces) + 1;
                float bh = g.h / bands;
                for (float[] l : g.lines) {
                    int lastBand = -1;
                    for (int i = 0; i < l.length; i += 2) {
                        int band = Math.max(0, Math.min(bands - 1, (int) ((l[i + 1] - g.y0) / bh)));
                        float x = l[i] + g.offsets[band * 2] * e, y = l[i + 1];
                        if (lastBand < 0 || (band != lastBand && !g.closed)) {
                            p.moveTo(x, y);   // a clean cut at every band edge (filled outlines shear)
                        } else {
                            p.lineTo(x, y);
                        }
                        lastBand = band;
                    }
                    if (g.closed) {
                        p.closePath();
                    }
                }
                return p;
            }
            case CRUNCH: {
                float grid = 2 + size * 0.5f * e;
                for (float[] l : g.lines) {
                    float px = Float.NaN, py = Float.NaN;
                    for (int i = 0; i < l.length; i += 2) {
                        float x = Math.round(l[i] / grid) * grid, y = Math.round(l[i + 1] / grid) * grid;
                        if (i == 0) {
                            p.moveTo(x, y);
                        } else if (x != px || y != py) {
                            // stair-step: go across, then down, like pixels
                            p.lineTo(x, py);
                            p.lineTo(x, y);
                        }
                        px = x;
                        py = y;
                    }
                    if (g.closed) {
                        p.closePath();
                    }
                }
                return p;
            }
            default: {   // STUTTER: skip between here and there every 45 ms
                boolean away = ((now - g.started) / 45) % 2 == 0;
                java.awt.geom.AffineTransform t = java.awt.geom.AffineTransform.getTranslateInstance(
                        away ? g.hopX * e : 0, away ? g.hopY * e : 0);
                GeneralPath s = new GeneralPath(g.original);
                s.transform(t);
                return s;
            }
        }
    }

    /** The outline as polylines, curves flattened to about half a pixel */
    static List<float[]> flatten(GeneralPath path) {
        List<float[]> out = new ArrayList<float[]>();
        PathIterator pi = path.getPathIterator(null, 0.5);
        float[] c = new float[6];
        float[] buf = new float[64];
        int n = 0;
        while (!pi.isDone()) {
            int type = pi.currentSegment(c);
            if (type == PathIterator.SEG_MOVETO && n > 0) {
                out.add(java.util.Arrays.copyOf(buf, n));
                n = 0;
            }
            if (type == PathIterator.SEG_MOVETO || type == PathIterator.SEG_LINETO) {
                if (n + 2 > buf.length) {
                    buf = java.util.Arrays.copyOf(buf, buf.length * 2);
                }
                buf[n++] = c[0];
                buf[n++] = c[1];
            }
            pi.next();
        }
        if (n > 0) {
            out.add(java.util.Arrays.copyOf(buf, n));
        }
        return out;
    }
}
