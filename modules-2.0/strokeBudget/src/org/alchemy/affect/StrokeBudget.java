/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Stroke Budget (affect)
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
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

/**
 * Stroke Budget (Affect): only the last few strokes drawn while it is on stay. When a new one
 * goes over the budget, the oldest dissolves - it fades out over Dissolve and then leaves the
 * canvas - instead of popping. With "On the beat" the dissolves start on the next beat, so the
 * canvas breathes with the music. Undo still works for the strokes that are left.
 * (The canvas-wide stroke limit in Settings still applies on top, for performance.)
 */
public class StrokeBudget extends AlcModule implements AlcConstants {

    static final String[] STARTS = {"At once", "On the beat", "On the bar"};

    // ---- Settings
    private int keep = 8;
    private int dissolve = 1500;   // ms
    private int start = 0;

    private static final class Gesture {

        final List<AlcShape> shapes = new ArrayList<AlcShape>();
        long fading = -1;   // when the dissolve started
    }
    private final List<Gesture> gestures = new ArrayList<Gesture>();   // oldest first
    private IdentityHashMap<AlcShape, Boolean> before;
    private boolean penDown;
    private final long[] lastTick = {Long.MAX_VALUE};
    private AlcToolBarSubSection subToolBarSection;
    private Timer timer;

    public StrokeBudget() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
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
        if (!timer.isRunning()) {
            timer.start();
        }
    }

    /** Turned off: strokes halfway through dissolving come back; nothing more dissolves */
    @Override
    protected void deselect() {
        for (Gesture g : gestures) {
            if (g.fading >= 0) {
                for (AlcShape s : g.shapes) {
                    AlcTint.fade(s, 1f);
                }
            }
        }
        gestures.clear();
        timer.stop();
        canvas.requestRedraw();
    }

    @Override
    protected void cleared() {
        gestures.clear();
    }

    // ----------------------------------------------------------------- UI

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);
        final AlcSubSlider k = new AlcSubSlider("Keep", 1, 60, keep);
        k.setToolTipText("How many strokes stay; drawing one more dissolves the oldest");
        final AlcSubSlider d = new AlcSubSlider("Dissolve", 100, 8000, dissolve);
        d.setToolTipText("How long a stroke takes to fade away, ms");
        ChangeListener l = new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                keep = k.getValue();
                dissolve = d.getValue();
            }
        };
        k.addChangeListener(l);
        d.addChangeListener(l);
        final AlcSubComboBox st = new AlcSubComboBox("Start");
        for (String n : STARTS) {
            st.addItem(n);
        }
        st.setSelectedIndex(start);
        st.setToolTipText("When a stroke over the budget starts to dissolve: at once, or on the next beat or bar");
        st.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                start = Math.max(0, st.getSelectedIndex());
            }
        });
        subToolBarSection.add(k);
        subToolBarSection.add(d);
        subToolBarSection.add(st);
    }

    // ------------------------------------------------------------ Strokes

    @Override
    public void mousePressed(MouseEvent e) {
        penDown = true;
        before = committed();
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
                IdentityHashMap<AlcShape, Boolean> taken = new IdentityHashMap<AlcShape, Boolean>();
                for (Gesture g : gestures) {
                    for (AlcShape s : g.shapes) {
                        taken.put(s, Boolean.TRUE);
                    }
                }
                Gesture g = new Gesture();
                for (AlcShape s : AlcStrokeRecorder.onCanvas().keySet()) {
                    if (!snap.containsKey(s) && !taken.containsKey(s)) {
                        g.shapes.add(s);
                    }
                }
                if (!g.shapes.isEmpty()) {
                    gestures.add(g);
                }
            }
        });
        t.setRepeats(false);
        t.start();
    }

    /**
     * What was on the canvas before this stroke. Affects hear the pen go down after the brush,
     * which may already have made the stroke's first shape (in createShapes): that one is new.
     */
    private IdentityHashMap<AlcShape, Boolean> committed() {
        IdentityHashMap<AlcShape, Boolean> m = new IdentityHashMap<AlcShape, Boolean>();
        for (AlcShape s : canvas.shapes) {
            m.put(s, Boolean.TRUE);
        }
        return m;
    }

    // ---------------------------------------------------------- Animation

    private void animate() {
        int clock = start == 1 ? 3 : 1;
        boolean tick = start > 0 && AlcAudioClock.get().ticked(clock, lastTick);
        if (gestures.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        // undone (completely) or cleared elsewhere: forget it
        for (int i = gestures.size() - 1; i >= 0; i--) {
            boolean any = false;
            for (AlcShape s : gestures.get(i).shapes) {
                if (on.containsKey(s)) {
                    any = true;
                    break;
                }
            }
            if (!any) {
                gestures.remove(i);
            }
        }
        // over budget: the oldest that aren't dissolving yet start to
        int alive = 0;
        for (Gesture g : gestures) {
            if (g.fading < 0) {
                alive++;
            }
        }
        if (alive > keep && (start == 0 || tick)) {
            for (Gesture g : gestures) {
                if (alive <= keep) {
                    break;
                }
                if (g.fading < 0) {
                    g.fading = now;
                    alive--;
                }
            }
        }
        boolean changed = false;
        IdentityHashMap<AlcShape, Boolean> gone = null;
        for (int i = gestures.size() - 1; i >= 0; i--) {
            Gesture g = gestures.get(i);
            if (g.fading < 0) {
                continue;
            }
            float t = (now - g.fading) / (float) Math.max(100, dissolve);
            if (t >= 1f) {
                if (penDown) {
                    continue;   // leave the canvas between strokes, so Undo stays in step
                }
                if (gone == null) {
                    gone = new IdentityHashMap<AlcShape, Boolean>();
                }
                for (AlcShape s : g.shapes) {
                    gone.put(s, Boolean.TRUE);
                }
                gestures.remove(i);
                continue;
            }
            // ease out: it lingers, then goes
            float f = 1f - t * t * (3 - 2 * t);
            for (AlcShape s : g.shapes) {
                AlcTint.fade(s, f);
            }
            changed = true;
        }
        if (gone != null) {
            AlcLayerLimit.removeShapes(gone);
        } else if (changed) {
            canvas.requestRedraw();
        }
    }
}
