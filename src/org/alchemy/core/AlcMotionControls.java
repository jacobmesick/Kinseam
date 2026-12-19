/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.JButton;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;

/**
 * Kinseam: Motion as controls, so it can be learned on MIDI, modulated by the music and set by
 * key like any brush slider. Registered once at start-up under "Motion/...": the sliders Spin,
 * Zoom, Drift X, Drift Y, Music, Kick push and Fog (Tunnel); the lists Style, Breathe and Centre; the switch On;
 * and a pad per style (Motion/Together, Motion/Each stroke, ...) that picks the style and turns
 * Motion on. They are kept in step with the Motion options window and the MCP motion tool.
 */
final class AlcMotionControls {

    static final String MODULE = "Motion";
    private static AlcMotionControls instance;

    private final AlcSubSlider spin, zoom, driftX, driftY, react, kick, fog;
    private final AlcSubComboBox style, breathe, centre;
    private final AlcSubToggleButton on;
    private final JButton[] pads = new JButton[AlcMotionMath.STYLES.length];
    private boolean syncing;

    /** Make and register them (on the Swing thread, once) */
    static void install() {
        if (instance == null) {
            instance = new AlcMotionControls();
        }
    }

    /** Motion changed somewhere else: show it */
    static void sync() {
        if (instance == null) {
            return;
        }
        if (SwingUtilities.isEventDispatchThread()) {
            instance.refresh();
        } else {
            SwingUtilities.invokeLater(new Runnable() {

                public void run() {
                    instance.refresh();
                }
            });
        }
    }

    /** A slider's own setting (its home while the music moves it), or the value given if there is none */
    static int home(String name, int now) {
        if (instance == null) {
            return now;
        }
        AlcSubSlider s = instance.slider(name);
        return s == null ? now : AlcModulation.get().homeValue(MODULE + "/" + name, s);
    }

    /** The Motion window's own copy of a control: right-click it to learn MIDI or modulate the real one */
    static void learnFrom(String name, java.awt.Component standIn) {
        install();
        java.awt.Component real = instance.control(name);
        if (real != null) {
            AlcMidiMap.get().menuFor(standIn, real);
        }
    }

    /** The style pads for the Motion window: click to play, right-click to learn MIDI */
    static javax.swing.JPanel padRow() {
        install();
        javax.swing.JPanel row = new javax.swing.JPanel(new java.awt.GridLayout(1, 0, 4, 0));
        for (int i = 0; i < AlcMotionMath.STYLES.length; i++) {
            final JButton real = instance.pads[i];
            JButton b = new JButton(AlcMotionMath.STYLES[i]);
            b.setToolTipText(real.getToolTipText());
            b.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    real.doClick(0);
                }
            });
            AlcMidiMap.get().menuFor(b, real);
            row.add(b);
        }
        return row;
    }

    private java.awt.Component control(String name) {
        AlcSubSlider s = slider(name);
        if (s != null) {
            return s;
        }
        for (AlcSubComboBox c : new AlcSubComboBox[]{style, breathe, centre}) {
            if (c.getTitle().equals(name)) {
                return c;
            }
        }
        return null;
    }

    private AlcSubSlider slider(String name) {
        for (AlcSubSlider s : new AlcSubSlider[]{spin, zoom, driftX, driftY, react, kick, fog}) {
            if (s.getTitle().equals(name)) {
                return s;
            }
        }
        return null;
    }

    private interface Set {

        void set(AlcMotion m, int v);
    }

    private AlcMotionControls() {
        final AlcMotion m = AlcMotion.get();
        spin = slider("Spin", -100, 100, m.spin, new Set() {

            public void set(AlcMotion m, int v) {
                m.spin = v;
            }
        });
        zoom = slider("Zoom", -100, 100, m.zoom, new Set() {

            public void set(AlcMotion m, int v) {
                m.zoom = v;
            }
        });
        driftX = slider("Drift X", -100, 100, m.driftX, new Set() {

            public void set(AlcMotion m, int v) {
                m.driftX = v;
            }
        });
        driftY = slider("Drift Y", -100, 100, m.driftY, new Set() {

            public void set(AlcMotion m, int v) {
                m.driftY = v;
            }
        });
        react = slider("Music", 0, 100, m.react, new Set() {

            public void set(AlcMotion m, int v) {
                m.react = v;
            }
        });
        kick = slider("Kick push", 0, 100, m.kick, new Set() {

            public void set(AlcMotion m, int v) {
                m.kick = v;
            }
        });
        fog = slider("Fog", 0, 100, m.fog, new Set() {

            public void set(AlcMotion m, int v) {
                m.fog = v;
            }
        });
        style = combo("Style", AlcMotionMath.STYLES, m.style, new Set() {

            public void set(AlcMotion m, int v) {
                m.style = v;
            }
        });
        String[] bars = new String[AlcMotionMath.BREATHE_BARS.length];
        for (int i = 0; i < bars.length; i++) {
            int n = AlcMotionMath.BREATHE_BARS[i];
            bars[i] = n == 0 ? "Off" : n == 1 ? "Every bar" : "Every " + n + " bars";
        }
        breathe = combo("Breathe", bars, breatheIndex(m.breathe), new Set() {

            public void set(AlcMotion m, int v) {
                m.breathe = AlcMotionMath.BREATHE_BARS[v];
            }
        });
        centre = combo("Centre", AlcMotionMath.CENTRES, m.centreMode, new Set() {

            public void set(AlcMotion m, int v) {
                m.centreMode = v;
            }
        });
        on = new AlcSubToggleButton("On", null);
        on.setSelected(m.isEnabled());
        on.setToolTipText("Motion on or off");
        on.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (!syncing && AlcMotion.get().isEnabled() != on.isSelected()) {
                    AlcMotion.get().setEnabled(on.isSelected());
                }
            }
        });
        AlcMidiMap.get().register(MODULE, on);
        // a pad per style: pick it and start moving
        for (int i = 0; i < AlcMotionMath.STYLES.length; i++) {
            final int st = i;
            JButton pad = new JButton(AlcMotionMath.STYLES[i]);
            pad.setToolTipText("Motion in the " + AlcMotionMath.STYLES[i] + " style (turns Motion on)");
            pad.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    AlcMotion mm = AlcMotion.get();
                    mm.style = st;
                    mm.save();
                    if (!mm.isEnabled()) {
                        mm.setEnabled(true);
                    }
                }
            });
            AlcMidiMap.get().register(MODULE, pad);
            pads[i] = pad;
        }
    }

    private static int breatheIndex(int bars) {
        for (int i = 0; i < AlcMotionMath.BREATHE_BARS.length; i++) {
            if (AlcMotionMath.BREATHE_BARS[i] == bars) {
                return i;
            }
        }
        return 0;
    }

    private AlcSubSlider slider(String name, int min, int max, int value, final Set set) {
        final AlcSubSlider s = new AlcSubSlider(name, min, max, value);
        s.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                if (syncing) {
                    return;
                }
                AlcMotion m = AlcMotion.get();
                set.set(m, s.getValue());
                if (!AlcModulation.isApplying()) {
                    m.save();   // the music moving it is not a new setting
                }
            }
        });
        AlcMidiMap.get().register(MODULE, s);
        return s;
    }

    private AlcSubComboBox combo(String name, String[] items, int selected, final Set set) {
        final AlcSubComboBox c = new AlcSubComboBox(name);
        for (String it : items) {
            c.addItem(it);
        }
        c.setSelectedIndex(selected);
        c.putClientProperty(AlcMidiMap.NAME_PROPERTY, name);
        c.getComboBox().addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                int i = c.getComboBox().getSelectedIndex();
                if (syncing || i < 0) {
                    return;
                }
                AlcMotion m = AlcMotion.get();
                set.set(m, i);
                m.save();
            }
        });
        AlcMidiMap.get().register(MODULE, c);
        return c;
    }

    private void refresh() {
        AlcMotion m = AlcMotion.get();
        syncing = true;
        try {
            put(spin, m.spin);
            put(zoom, m.zoom);
            put(driftX, m.driftX);
            put(driftY, m.driftY);
            put(react, m.react);
            put(kick, m.kick);
            put(fog, m.fog);
            put(style, m.style);
            put(breathe, breatheIndex(m.breathe));
            put(centre, m.centreMode);
            if (on.isSelected() != m.isEnabled()) {
                on.setSelected(m.isEnabled());
            }
        } finally {
            syncing = false;
        }
    }

    private static void put(AlcSubSlider s, int v) {
        if (s.getValue() != v) {
            s.setValue(v);
        }
    }

    private static void put(AlcSubComboBox c, int i) {
        if (c.getComboBox().getSelectedIndex() != i) {
            c.setSelectedIndex(i);
        }
    }
}
