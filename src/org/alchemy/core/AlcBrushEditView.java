/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.ItemEvent;
import java.awt.event.ItemListener;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;

/**
 * The Brush Lab window's view of a brush that comes with Kinseam: its settings, each slider
 * with "+ wire" to tie it to the music (the same wires as the Modulation panel), Save as
 * preset (keeps the settings and the wires) and New brush (a recipe of your own).
 */
final class AlcBrushEditView extends JPanel {

    private final AlcBrushLabWindow owner;
    private final JLabel heading = new JLabel(" ");
    private final JPanel settings = new JPanel(new GridBagLayout());
    private AlcModule module;
    private int row;
    /** Set while a control is copied across, so the copy does not echo back */
    private boolean syncing;
    /** Listeners on the brush's own controls, taken off when the view changes brush */
    private final List<Runnable> detach = new ArrayList<Runnable>();
    private final List<String> sliderNames = new ArrayList<String>();

    AlcBrushEditView(AlcBrushLabWindow owner) {
        super(new BorderLayout(6, 6));
        this.owner = owner;
        setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
        heading.setFont(heading.getFont().deriveFont(java.awt.Font.BOLD, 14f));
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        top.add(heading);
        top.add(Box.createHorizontalStrut(12));
        top.add(owner.button("Save as preset...", "Keep these settings and their music wires as a preset of this brush", new Runnable() {

            public void run() {
                savePreset();
            }
        }));
        top.add(owner.button("New brush...", "Start a brush of your own in the Brush Lab: it joins the brush list", new Runnable() {

            public void run() {
                AlcBrushEditView.this.owner.newRecipe();
            }
        }));
        JScrollPane scroll = new JScrollPane(settings);
        scroll.setPreferredSize(new Dimension(640, 420));
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        JLabel hint = new JLabel("Changes are live. + wire ties a setting to the music (it moves around where you leave it); Save as preset keeps the settings and the wires.");
        hint.setFont(hint.getFont().deriveFont(11f));
        add(top, BorderLayout.NORTH);
        add(scroll, BorderLayout.CENTER);
        add(hint, BorderLayout.SOUTH);
    }

    AlcModule module() {
        return module;
    }

    /** The names of the brush's sliders, in order (the keys after "Brush/" in Modulation) */
    List<String> sliderNames() {
        return new ArrayList<String>(sliderNames);
    }

    static String key(AlcModule m, String slider) {
        return m.getName() + "/" + slider;
    }

    /** Show this brush's settings (Swing thread) */
    void show(AlcModule m) {
        for (Runnable r : detach) {
            r.run();
        }
        detach.clear();
        sliderNames.clear();
        settings.removeAll();
        row = 0;
        module = m;
        heading.setText(m == null ? " " : "Edit: " + m.getName());
        AlcToolBarSubSection sec = m == null ? null : AlcToolBarSubSection.forModule(m);
        if (sec == null) {
            if (m != null) {
                note(m.getName() + " has no settings to change.");
            }
        } else {
            for (Component c : sec.getControls()) {
                if (!c.isVisible()) {
                    continue;   // music settings kept out of sight (the Audio panel has them)
                }
                if (c instanceof AlcSubSlider) {
                    slider((AlcSubSlider) c);
                } else if (c instanceof AlcSubToggleButton) {
                    toggle((AlcSubToggleButton) c);
                } else if (c instanceof AlcSubComboBox) {
                    list((AlcSubComboBox) c);
                }
            }
            if (row == 0) {
                note(m.getName() + " has no settings to change.");
            }
        }
        GridBagConstraints g = new GridBagConstraints();
        g.gridy = row++;
        g.gridx = 4;
        g.weighty = 1;
        g.weightx = 1;   // the settings keep to the left
        settings.add(Box.createGlue(), g);
        settings.revalidate();
        settings.repaint();
    }

    /** Show the brush again (wires changed from outside) */
    void refresh() {
        if (module != null) {
            show(module);
        }
    }

    private void note(String text) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row++;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(8, 4, 8, 4);
        settings.add(new JLabel(text), c);
    }

    private void slider(final AlcSubSlider real) {
        final String name = AlcMidiMap.name(real);
        if (name == null) {
            return;
        }
        sliderNames.add(name);
        final String key = key(module, name);
        final JSlider s = new JSlider(real.getMin(), real.getMax(), real.getValue());
        s.setPreferredSize(new Dimension(260, s.getPreferredSize().height));
        s.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                if (!syncing && s.getValue() != real.getValue()) {
                    // a move by hand: while wired, the music moves round this new place
                    real.setValue(s.getValue());
                }
            }
        });
        final ChangeListener back = new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                if (s.getValue() != real.getValue() && !s.getValueIsAdjusting()) {
                    syncing = true;
                    try {
                        s.setValue(real.getValue());
                    } finally {
                        syncing = false;
                    }
                }
            }
        };
        final javax.swing.JTextField value = AlcSliderBox.attach(s, real.getMin(), real.getMax(), real.getDefault(), true, new AlcSliderBox.Value() {

            public float get() {
                return s.getValue();
            }

            public void set(float v) {
                s.setValue(Math.round(v));
            }
        });
        real.addChangeListener(back);
        detach.add(new Runnable() {

            public void run() {
                real.removeChangeListener(back);
            }
        });
        AlcModulation.Binding b = AlcModulation.get().get(key);
        JButton plus = owner.button("+ wire", "Tie " + name + " to the music, time or chance (as in the Modulation panel)", new Runnable() {

            public void run() {
                AlcModulation.get().set(key, "Bass", 40, 20);
                refresh();
            }
        });
        if (b != null) {
            plus.setText("wired");
            plus.setEnabled(false);
        }
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(4, 4, 0, 4);
        settings.add(new JLabel(name), c);
        c.gridx = 1;
        settings.add(s, c);
        c.gridx = 2;
        settings.add(value, c);
        c.gridx = 3;
        settings.add(plus, c);
        row++;
        if (b != null) {
            wireRow(key, b);
        }
    }

    private void wireRow(final String key, AlcModulation.Binding b) {
        final JComboBox source = new JComboBox(AlcModulation.sources());
        source.setSelectedItem(b.source);
        source.setToolTipText(AlcModulation.describe(b.source));
        source.setMaximumRowCount(24);
        final JSpinner depth = new JSpinner(new SpinnerNumberModel(b.depth, -100, 100, 5));
        depth.setToolTipText("How far the music pushes, as a share of the slider (negative: down)");
        final JSpinner smooth = new JSpinner(new SpinnerNumberModel(b.smooth, 0, 100, 5));
        smooth.setToolTipText("0 follows the music at once; 100 takes about half a second");
        for (JSpinner sp : new JSpinner[]{depth, smooth}) {
            ((JSpinner.DefaultEditor) sp.getEditor()).getTextField().setColumns(3);
            sp.setMaximumSize(sp.getPreferredSize());
        }
        final Runnable apply = new Runnable() {

            public void run() {
                AlcModulation.get().set(key, (String) source.getSelectedItem(),
                        ((Number) depth.getValue()).intValue(), ((Number) smooth.getValue()).intValue());
                source.setToolTipText(AlcModulation.describe((String) source.getSelectedItem()));
            }
        };
        source.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                apply.run();
            }
        });
        ChangeListener ch = new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                apply.run();
            }
        };
        depth.addChangeListener(ch);
        smooth.addChangeListener(ch);
        JButton remove = owner.button("x", "Remove this wire: the slider goes back to where you left it", new Runnable() {

            public void run() {
                AlcModulation.get().remove(key);
                refresh();
            }
        });
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.X_AXIS));
        p.add(new JLabel("    wire  "));
        p.add(source);
        p.add(new JLabel("  depth "));
        p.add(depth);
        p.add(new JLabel("  smooth "));
        p.add(smooth);
        p.add(Box.createHorizontalStrut(6));
        p.add(remove);
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row++;
        c.gridwidth = 4;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(0, 4, 2, 4);
        settings.add(p, c);
    }

    private void toggle(final AlcSubToggleButton real) {
        String name = AlcMidiMap.name(real);
        if (name == null) {
            return;
        }
        final JCheckBox box = new JCheckBox(name, real.isSelected());
        box.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (!syncing && box.isSelected() != real.isSelected()) {
                    real.doClick();   // as a click on the brush's own switch: the brush hears it
                }
            }
        });
        final ItemListener back = new ItemListener() {

            public void itemStateChanged(ItemEvent e) {
                if (box.isSelected() != real.isSelected()) {
                    syncing = true;
                    try {
                        box.setSelected(real.isSelected());
                    } finally {
                        syncing = false;
                    }
                }
            }
        };
        real.addItemListener(back);
        detach.add(new Runnable() {

            public void run() {
                real.removeItemListener(back);
            }
        });
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row++;
        c.gridx = 1;
        c.gridwidth = 3;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(4, 4, 0, 4);
        settings.add(box, c);
    }

    private void list(AlcSubComboBox real) {
        // the same list underneath: a choice here is a choice in the brush's own list
        JComboBox box = new JComboBox(real.getComboBox().getModel());
        box.setMaximumRowCount(20);
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(4, 4, 0, 4);
        settings.add(new JLabel(real.getTitle()), c);
        c.gridx = 1;
        c.gridwidth = 3;
        settings.add(box, c);
        row++;
    }

    private void savePreset() {
        if (module == null) {
            return;
        }
        Object o = javax.swing.JOptionPane.showInputDialog(this, "Name for the preset of " + module.getName(),
                "Brush Lab", javax.swing.JOptionPane.PLAIN_MESSAGE, null, null, "My " + module.getName());
        String n = o == null ? "" : o.toString().trim();
        if (n.length() > 0) {
            AlcPresets.save(module, n);
        }
    }
}
