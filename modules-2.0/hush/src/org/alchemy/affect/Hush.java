/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Hush (affect)
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.affect;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.List;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

/**
 * Hush (Affect): while it is on, the whole canvas listens. When the music thins out - a quiet
 * passage, or a breakdown found by the drop detector - every stroke greys and dims, and the
 * colour comes back with the music. The change eases in and out (Ease). With no music at all
 * nothing is hushed, so the canvas doesn't go grey at home.
 * Colours go through AlcTint, so Stroke Budget's fades and the brushes' own colour changes
 * still work on top. Still also holds the live brushes (and Motion, if chosen) where they are
 * while it is hushed (AlcStill); drawing still works, and they move again with the music.
 */
public class Hush extends AlcModule implements AlcConstants {

    static final String[] FOLLOWS = {"Quiet parts", "Breakdowns", "Both"};

    // ---- Settings
    private int follow = 2;
    private int grey = 85;     // % of the colour that goes
    private int dim = 40;      // % of the brightness (alpha) that goes
    private int ease = 20;     // tenths of a second
    private int when = 50;     // how quiet counts as quiet
    private int still = AlcStill.OFF;
    private boolean holding;

    private float hush, applied = -1, lvl, ref;
    private int lastCount = -1;
    private long lastFrame;
    private AlcToolBarSubSection subToolBarSection;
    private Timer timer;

    public Hush() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        timer = new AlcClockTimer(33, new ActionListener() {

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
        applied = -1;
        if (!timer.isRunning()) {
            lastFrame = System.currentTimeMillis();
            timer.start();
        }
    }

    /** Turned off: every stroke gets its colour back */
    @Override
    protected void deselect() {
        timer.stop();
        hold(false);
        hush = 0;
        apply(0, true);
        applied = -1;
    }

    @Override
    protected void cleared() {
        lastCount = -1;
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
                applied = -1;
            }
        });
        return s;
    }

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);
        final AlcSubComboBox f = new AlcSubComboBox("Listen");
        for (String n : FOLLOWS) {
            f.addItem(n);
        }
        f.setSelectedIndex(follow);
        f.setToolTipText("Quiet parts: hush when the music gets quieter than it has been. Breakdowns: when the drop detector finds a breakdown");
        f.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                follow = Math.max(0, f.getSelectedIndex());
            }
        });
        subToolBarSection.add(f);
        final AlcSubComboBox st = new AlcSubComboBox("Still");
        for (String n : AlcStill.LEVELS) {
            st.addItem(n);
        }
        st.setSelectedIndex(still);
        st.setToolTipText("While it is hushed, the live brushes (and Motion) stop moving and hold where they are");
        st.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                still = Math.max(0, st.getSelectedIndex());
                if (holding) {
                    AlcStill.set(still);
                }
            }
        });
        subToolBarSection.add(st);
        subToolBarSection.add(slider("Grey", "How much colour goes when it hushes, %", 0, 100, grey, new IntSetter() {

            public void set(int v) {
                grey = v;
            }
        }));
        subToolBarSection.add(slider("Dim", "How much the strokes fade when it hushes, %", 0, 100, dim, new IntSetter() {

            public void set(int v) {
                dim = v;
            }
        }));
        subToolBarSection.add(slider("Ease", "How slowly it hushes and comes back, tenths of a second", 1, 80, ease, new IntSetter() {

            public void set(int v) {
                ease = v;
            }
        }));
        subToolBarSection.add(slider("When", "How quiet counts as quiet: higher hushes sooner", 0, 100, when, new IntSetter() {

            public void set(int v) {
                when = v;
            }
        }));
    }

    // ---------------------------------------------------------- Animation

    private void animate() {
        long now = System.currentTimeMillis();
        float dt = Math.min(0.2f, (now - lastFrame) / 1000f);
        lastFrame = now;
        // how loud now (fast) against how loud it has been (slow, falls over ~20 s)
        float level = audio.getLevel();
        lvl += (level - lvl) * Math.min(1f, dt * (level > lvl ? 12f : 2.5f));
        ref = Math.max(lvl, ref * (float) Math.exp(-dt / 20f));
        float quiet = 0;
        if (ref > 0.03f) {
            float thr = 0.2f + when / 100f * 0.5f;   // the share of "loud" below which it hushes
            quiet = Math.max(0f, Math.min(1f, (thr - lvl / ref) / (thr * 0.6f)));
        }
        float breakdown = AlcAudioSections.get().getSection() == AlcAudioSections.BREAKDOWN ? 1f : 0f;
        float target = follow == 0 ? quiet : follow == 1 ? breakdown : Math.max(quiet, breakdown);
        hush += (target - hush) * Math.min(1f, dt / Math.max(0.1f, ease / 10f) * 2.5f);
        if (hush < 0.003f && target == 0) {
            hush = 0;
        }
        apply(hush, false);
        // stillness: hold once it is more than half hushed, let go a little below that
        if (!holding && hush > 0.5f) {
            hold(true);
        } else if (holding && hush < 0.35f) {
            hold(false);
        }
    }

    private void hold(boolean on) {
        holding = on;
        AlcStill.set(on ? still : AlcStill.OFF);
    }

    /** Tint every stroke when the hush has moved enough (or new strokes appeared) */
    private void apply(float h, boolean force) {
        List<AlcShape> all = new ArrayList<AlcShape>(canvas.shapes);
        all.addAll(canvas.createShapes);
        all.addAll(canvas.affectShapes);
        boolean moved = Math.abs(h - applied) >= 0.015f || (h == 0 && applied != 0);
        if (!force && !moved && all.size() == lastCount) {
            return;
        }
        if (!force && applied <= 0 && h == 0 && all.size() == lastCount) {
            return;
        }
        for (AlcShape s : all) {
            AlcTint.hush(s, h * grey / 100f, h * dim / 100f);
        }
        applied = h;
        lastCount = all.size();
        canvas.requestRedraw();
    }
}
