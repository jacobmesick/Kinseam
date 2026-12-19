/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;

/** Small settings windows for Auto-draw and Motion (right-click their toolbar buttons). */
final class AlcSettingsWindow extends JDialog {

    private final JPanel grid = new JPanel(new GridBagLayout());
    private final JPanel buttons = new JPanel();
    private int row = 0;

    AlcSettingsWindow(String title, String help) {
        super(Alchemy.window, title, false);
        AlcWindowMemory.remember(this, "settings." + title);
        JPanel root = new JPanel(new BorderLayout(0, 10));
        root.setBorder(BorderFactory.createEmptyBorder(12, 12, 8, 12));
        root.add(new JLabel("<html>" + help + "</html>"), BorderLayout.NORTH);
        root.add(grid, BorderLayout.CENTER);
        JButton close = new JButton("Close");
        close.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                setVisible(false);
            }
        });
        buttons.add(close);
        root.add(buttons, BorderLayout.SOUTH);
        setContentPane(root);
    }

    JSlider slider(String name, String unit, int min, int max, int value, final AlcSubControls.Setter setter) {
        final JLabel v = new JLabel(value + unit);
        final String u = unit;
        final JSlider s = new JSlider(min, max, value);
        s.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                v.setText(s.getValue() + u);
                setter.set(s.getValue());
            }
        });
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row++;
        c.insets = new Insets(2, 0, 2, 8);
        c.anchor = GridBagConstraints.WEST;
        grid.add(new JLabel(name), c);
        c.gridx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        grid.add(s, c);
        c.gridx = 2;
        c.fill = GridBagConstraints.NONE;
        c.weightx = 0;
        grid.add(v, c);
        return s;
    }

    void check(String name, boolean value, final AlcSubControls.Setter setter) {
        final JCheckBox b = new JCheckBox(name, value);
        b.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                setter.set(b.isSelected() ? 1 : 0);
            }
        });
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row++;
        c.gridwidth = 3;
        c.anchor = GridBagConstraints.WEST;
        grid.add(b, c);
    }

    /** A list; the setter gets the chosen index */
    javax.swing.JComboBox combo(String name, String[] items, int selected, String tip, final AlcSubControls.Setter setter) {
        final javax.swing.JComboBox box = new javax.swing.JComboBox(items);
        box.setSelectedIndex(selected);
        box.setToolTipText(tip);
        box.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (box.getSelectedIndex() >= 0) {
                    setter.set(box.getSelectedIndex());
                }
            }
        });
        row(name, box);
        return box;
    }

    /** Any component on its own row, with a name */
    void row(String name, javax.swing.JComponent comp) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row++;
        c.insets = new Insets(2, 0, 2, 8);
        c.anchor = GridBagConstraints.WEST;
        grid.add(new JLabel(name), c);
        c.gridx = 1;
        c.gridwidth = 2;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        grid.add(comp, c);
    }

    /** An extra button before Close */
    void button(String text, ActionListener action) {
        JButton b = new JButton(text);
        b.addActionListener(action);
        buttons.add(b, buttons.getComponentCount() - 1);
    }

    void open() {
        pack();
        AlcWindowMemory.place(this, "settings." + getTitle(), false);   // Kinseam: where it was last time
        setVisible(true);
    }

    // ------------------------------------------------------------------

    static AlcSettingsWindow auto() {
        final AlcAutoDraw a = AlcAutoDraw.get();
        AlcSettingsWindow w = new AlcSettingsWindow("Auto-draw",
                "Draws your last stroke again on the beat, through the current brush,<br>"
                + "a little different each time. Draw a new stroke to change what it repeats.");
        w.slider("Every", " kicks", 1, 16, a.every, new AlcSubControls.Setter() {

            public void set(int v) {
                a.every = v;
                a.save();
            }
        });
        w.slider("Jitter", " px", 0, 200, a.jitter, new AlcSubControls.Setter() {

            public void set(int v) {
                a.jitter = v;
                a.save();
            }
        });
        w.slider("Drift", " px", 0, 200, a.drift, new AlcSubControls.Setter() {

            public void set(int v) {
                a.drift = v;
                a.save();
            }
        });
        w.slider("Rotate", "", 0, 100, a.rotate, new AlcSubControls.Setter() {

            public void set(int v) {
                a.rotate = v;
                a.save();
            }
        });
        w.slider("Scale", " %", 0, 80, a.scale, new AlcSubControls.Setter() {

            public void set(int v) {
                a.scale = v;
                a.save();
            }
        });
        w.slider("Speed", " %", 25, 400, a.speed, new AlcSubControls.Setter() {

            public void set(int v) {
                a.speed = v;
                a.save();
            }
        });
        w.check("Evolve - each repeat becomes the next one's starting point", a.evolve, new AlcSubControls.Setter() {

            public void set(int v) {
                a.evolve = v == 1;
                a.save();
            }
        });
        return w;
    }

    static AlcSettingsWindow motion() {
        final AlcMotion m = AlcMotion.get();
        AlcSettingsWindow w = new AlcSettingsWindow("Motion",
                "Everything already drawn slowly turns, zooms and drifts. Older strokes<br>"
                + "have moved further, so zoom in for a tunnel, out for a vortex.<br>"
                + "Style: all together, each stroke on its own, scatter or whirlpool.<br>"
                + "Strokes a live brush is animating are left alone.<br>"
                + "Right-click a setting or a style pad to learn MIDI, or to let the music move it (Modulate...).");
        StringBuilder tip = new StringBuilder("<html>");
        for (int i = 0; i < AlcMotionMath.STYLES.length; i++) {
            tip.append(i > 0 ? "<br>" : "").append("<b>").append(AlcMotionMath.STYLES[i]).append("</b>: ")
                    .append(AlcMotionMath.STYLE_TIPS[i]);
        }
        AlcMotionControls.learnFrom("Style", w.combo("Style", AlcMotionMath.STYLES, m.style, tip.toString(), new AlcSubControls.Setter() {

            public void set(int v) {
                m.style = v;
                m.save();
            }
        }));
        String[] bars = new String[AlcMotionMath.BREATHE_BARS.length];
        int at = 0;
        for (int i = 0; i < bars.length; i++) {
            int n = AlcMotionMath.BREATHE_BARS[i];
            bars[i] = n == 0 ? "Off" : n == 1 ? "Every bar" : "Every " + n + " bars";
            if (n == m.breathe) {
                at = i;
            }
        }
        AlcMotionControls.learnFrom("Breathe", w.combo("Breathe", bars, at, "Zoom eases in, then back out, in time with the tempo (Zoom sets how far)",
                new AlcSubControls.Setter() {

            public void set(int v) {
                m.breathe = AlcMotionMath.BREATHE_BARS[v];
                m.save();
            }
        }));
        AlcMotionControls.learnFrom("Centre", w.combo("Centre", AlcMotionMath.CENTRES, m.centreMode,
                "What it all moves around: the middle of the canvas, your newest stroke, or wherever the pen is",
                new AlcSubControls.Setter() {

            public void set(int v) {
                m.centreMode = v;
                m.save();
            }
        }));
        AlcMotionControls.learnFrom("Spin", w.slider("Spin", "", -100, 100, m.spin, new AlcSubControls.Setter() {

            public void set(int v) {
                m.spin = v;
                m.save();
            }
        }));
        AlcMotionControls.learnFrom("Zoom", w.slider("Zoom", "", -100, 100, m.zoom, new AlcSubControls.Setter() {

            public void set(int v) {
                m.zoom = v;
                m.save();
            }
        }));
        AlcMotionControls.learnFrom("Drift X", w.slider("Drift X", "", -100, 100, m.driftX, new AlcSubControls.Setter() {

            public void set(int v) {
                m.driftX = v;
                m.save();
            }
        }));
        AlcMotionControls.learnFrom("Drift Y", w.slider("Drift Y", "", -100, 100, m.driftY, new AlcSubControls.Setter() {

            public void set(int v) {
                m.driftY = v;
                m.save();
            }
        }));
        AlcMotionControls.learnFrom("Music", w.slider("Music", "", 0, 100, m.react, new AlcSubControls.Setter() {

            public void set(int v) {
                m.react = v;
                m.save();
            }
        }));
        AlcMotionControls.learnFrom("Kick push", w.slider("Kick push", "", 0, 100, m.kick, new AlcSubControls.Setter() {

            public void set(int v) {
                m.kick = v;
                m.save();
            }
        }));
        AlcMotionControls.learnFrom("Fog", w.slider("Fog", "", 0, 100, m.fog, new AlcSubControls.Setter() {

            public void set(int v) {
                m.fog = v;
                m.save();
            }
        }));
        w.row("Pads", AlcMotionControls.padRow());
        w.check("Freeze also stops the motion (locks everything in place)", m.freezeStops, new AlcSubControls.Setter() {

            public void set(int v) {
                m.freezeStops = v == 1;
                m.save();
            }
        });
        w.check("Delete strokes that move far off the canvas or shrink to nothing", m.cull, new AlcSubControls.Setter() {

            public void set(int v) {
                m.cull = v == 1;
                m.save();
            }
        });
        return w;
    }
    /** Kinseam modulation: what moves one slider (right-click a slider, Modulate...) */
    static AlcSettingsWindow modulate(final String key) {
        final AlcModulation mod = AlcModulation.get();
        final String[] sources = AlcModulation.sources();
        AlcModulation.Binding b = mod.get(key);
        int start = 0;
        for (int i = 0; i < sources.length; i++) {
            if (sources[i].equals(b != null ? b.source : "Bass")) {
                start = i;
            }
        }
        final int[] src = {start}, depth = {b != null ? b.depth : 40}, smooth = {b != null ? b.smooth : 30};
        final Runnable apply = new Runnable() {

            public void run() {
                mod.set(key, sources[src[0]], depth[0], smooth[0]);
                AlcMidiMap.get().refreshTips(key);
            }
        };
        String name = key.replace("&", "&amp;").replace("<", "&lt;");
        final AlcSettingsWindow w = new AlcSettingsWindow("Modulate",
                "<b>" + name + "</b><br>"
                + "The music moves this slider around your own setting (the gold tick).<br>"
                + "Drag the slider, turn its MIDI knob or load a preset to change your setting;<br>"
                + "the music keeps moving it from there. Not recorded into songs or presets.");
        final javax.swing.JProgressBar meter = new javax.swing.JProgressBar(0, 100);
        meter.setToolTipText("The source right now");
        w.combo("Source", sources, start, AlcModulation.describe(sources[start]), new AlcSubControls.Setter() {

            public void set(int v) {
                src[0] = v;
                apply.run();
            }
        });
        w.row("Now", meter);
        w.slider("Depth", " %", -100, 100, depth[0], new AlcSubControls.Setter() {

            public void set(int v) {
                depth[0] = v;
                apply.run();
            }
        });
        w.slider("Smooth", "", 0, 100, smooth[0], new AlcSubControls.Setter() {

            public void set(int v) {
                smooth[0] = v;
                apply.run();
            }
        });
        w.button("Stop modulating", new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                mod.remove(key);
                AlcMidiMap.get().refreshTips(key);
                w.setVisible(false);
            }
        });
        final javax.swing.Timer t = new javax.swing.Timer(50, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                meter.setValue(Math.round(100 * mod.signal(sources[src[0]], AlcAudio.get(), AlcTime.ms())));
            }
        });
        w.addComponentListener(new java.awt.event.ComponentAdapter() {

            @Override
            public void componentShown(java.awt.event.ComponentEvent e) {
                t.start();
            }

            @Override
            public void componentHidden(java.awt.event.ComponentEvent e) {
                t.stop();
            }
        });
        // opening it starts the modulation, so you see it work straight away
        apply.run();
        return w;
    }
}
