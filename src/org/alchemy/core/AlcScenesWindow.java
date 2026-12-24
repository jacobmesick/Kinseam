/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - the Scenes window
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ListSelectionModel;
import javax.swing.Timer;

/** Session > Scenes...: save the look, recall it live (double-click or Go), learn a MIDI pad */
final class AlcScenesWindow extends AlcPanelDialog {

    private static AlcScenesWindow window;
    private final DefaultListModel model = new DefaultListModel();
    private final JList list = new JList(model);
    private final JLabel status = new JLabel(" "), section = new JLabel(" ");
    private final JComboBox dropScene = new JComboBox();
    private final javax.swing.JToggleButton arm = new javax.swing.JToggleButton("Arm");

    static void open() {
        if (window == null) {
            window = new AlcScenesWindow();
        }
        window.refresh(null);
        window.setVisible(true);
        window.toFront();
    }

    /** The scene list changed somewhere else (a set was opened) */
    static void refreshIfOpen() {
        if (window != null) {
            window.refresh(null);
        }
    }

    private AlcScenesWindow() {
        super(Alchemy.window, "Scenes", "scenes");
        final AlcScenes sc = AlcScenes.get();
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setToolTipText("Double-click a scene to go to it");
        list.addMouseListener(new MouseAdapter() {

            @Override
            public void mouseReleased(MouseEvent e) {
                if (AlcTap.doubleTap(e)) {   // (on release: a pen's tap sends no click)
                    go();
                }
            }
        });
        JScrollPane scroll = new JScrollPane(list);
        scroll.setPreferredSize(new java.awt.Dimension(260, 220));

        // how a recall moves
        String[] barNames = new String[AlcScenes.BAR_CHOICES.length];
        int barSel = 0;
        for (int i = 0; i < barNames.length; i++) {
            int b = AlcScenes.BAR_CHOICES[i];
            barNames[i] = b == 0 ? "At once" : b + (b == 1 ? " bar" : " bars");
            if (b == sc.getDefaultBars()) {
                barSel = i;
            }
        }
        final JComboBox bars = new JComboBox(barNames);
        bars.setSelectedIndex(barSel);
        bars.setToolTipText("How long the morph takes: sliders and colours glide over this many bars");
        bars.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                sc.setDefaultBars(AlcScenes.BAR_CHOICES[bars.getSelectedIndex()]);
            }
        });
        final JComboBox sw = new JComboBox(AlcScenes.SWITCH_NAMES);
        sw.setSelectedIndex(sc.getDefaultSwitch());
        sw.setToolTipText("When the brush, affects, lists and toggles change during the morph");
        sw.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                sc.setDefaultSwitch(sw.getSelectedIndex());
            }
        });
        final JCheckBox onBar = new JCheckBox("Start on the next bar", sc.getDefaultOnBar());
        onBar.setToolTipText("Wait for the next bar line (from the tempo clock) before the morph starts");
        onBar.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                sc.setDefaultOnBar(onBar.isSelected());
            }
        });
        JPanel how = new JPanel(new GridLayout(0, 2, 6, 4));
        how.add(new JLabel("Morph"));
        how.add(bars);
        how.add(new JLabel("Switch brush at"));
        how.add(sw);
        how.add(onBar);
        how.add(new JLabel(""));

        // the drop: one shot, armed by hand (or a MIDI pad)
        final AlcAudioSections sections = AlcAudioSections.get();
        dropScene.setToolTipText("The scene to go to, at once, on the next drop");
        arm.setToolTipText("On the next drop the music makes, go to this scene at once. One shot: it disarms itself");
        arm.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                Object o = dropScene.getSelectedItem();
                sections.arm(arm.isSelected() && o != null ? String.valueOf(o) : null);
            }
        });
        dropScene.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (arm.isSelected() && dropScene.getSelectedItem() != null) {
                    sections.arm(String.valueOf(dropScene.getSelectedItem()));
                }
            }
        });
        final JCheckBox fast = new JCheckBox("Fast drop", sections.isFast());
        fast.setToolTipText("<html>Off (Sure): waits for kick and bass together, about a quarter of a bar after the drop.<br>"
                + "On (Fast): fires on the first hard kick, about 40 ms, but a build that brings the kick back early can fool it.</html>");
        fast.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                sections.setFast(fast.isSelected());
            }
        });
        how.add(new JLabel("On the next drop"));
        how.add(dropScene);
        how.add(arm);
        how.add(fast);

        JPanel buttons = new JPanel(new GridLayout(0, 1, 4, 4));
        buttons.add(button("Go", "Go to the selected scene (double-click works too)", new Runnable() {

            public void run() {
                go();
            }
        }));
        buttons.add(button("Save New...", "Save the look on screen now - brush, affects, colours, settings, modulation", new Runnable() {

            public void run() {
                String n = JOptionPane.showInputDialog(AlcScenesWindow.this, "Name for this scene:", "Save scene", JOptionPane.PLAIN_MESSAGE);
                if (n != null && n.trim().length() > 0) {
                    save(AlcScenes.safe(n));
                }
            }
        }));
        buttons.add(button("Update", "Replace the selected scene with the look on screen now", new Runnable() {

            public void run() {
                String n = selected();
                if (n != null) {
                    save(n);
                }
            }
        }));
        buttons.add(button("Learn MIDI", "Press a pad or key on your controller to recall the selected scene", new Runnable() {

            public void run() {
                String n = selected();
                if (n != null) {
                    AlcMidiMap.get().learn(AlcScenes.MIDI_PREFIX + n, list);
                }
            }
        }));
        buttons.add(button("Delete", "Delete the selected scene file", new Runnable() {

            public void run() {
                String n = selected();
                if (n != null && JOptionPane.showConfirmDialog(AlcScenesWindow.this, "Delete the scene \"" + n + "\"?",
                        "Delete scene", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                    AlcScenes.delete(n);
                    refresh(null);
                }
            }
        }));
        buttons.add(button("Stop Morph", "Stop a morph where it is", new Runnable() {

            public void run() {
                sc.stop();
            }
        }));
        JPanel right = new JPanel(new BorderLayout());
        right.add(buttons, BorderLayout.NORTH);

        JPanel main = new JPanel(new BorderLayout(8, 8));
        main.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        main.add(scroll, BorderLayout.CENTER);
        main.add(right, BorderLayout.EAST);
        JPanel south = new JPanel(new BorderLayout(4, 6));
        south.add(how, BorderLayout.CENTER);
        JPanel st = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        JPanel st2 = new JPanel(new GridLayout(0, 1, 0, 2));
        st2.add(status);
        st2.add(section);
        st.add(st2);
        south.add(st, BorderLayout.SOUTH);
        main.add(south, BorderLayout.SOUTH);
        setContentPane(main);
        pack();
        setLocationRelativeTo(Alchemy.window);
        new Timer(200, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (isUp()) {
                    status.setText(sc.status());
                    section.setText("Music: " + AlcAudioSections.get().status());
                    boolean armed = AlcAudioSections.get().getArmed() != null;
                    if (arm.isSelected() != armed) {
                        arm.setSelected(armed);   // it fired (one shot), or a MIDI pad changed it
                    }
                    arm.setText(armed ? "Armed" : "Arm");
                    String armedName = AlcAudioSections.get().getArmed();
                    if (armedName != null && !armedName.equals(dropScene.getSelectedItem())) {
                        dropScene.setSelectedItem(armedName);   // armed elsewhere (MIDI pad, Claude)
                    }
                }
            }
        }).start();
    }

    private JButton button(String name, String tip, final Runnable r) {
        JButton b = new JButton(name);
        b.setToolTipText(tip);
        b.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                r.run();
            }
        });
        return b;
    }

    private String selected() {
        Object o = list.getSelectedValue();
        return o == null ? null : String.valueOf(o);
    }

    private void go() {
        String n = selected();
        if (n == null) {
            return;
        }
        try {
            AlcScenes.get().go(n);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Scene", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void save(String name) {
        try {
            AlcScenes.save(AlcScenes.capture(name));
            refresh(name);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Couldn't save: " + ex.getMessage(), "Scene", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void refresh(String select) {
        Object keep = select != null ? select : list.getSelectedValue();
        model.clear();
        Object drop = dropScene.getSelectedItem();
        dropScene.removeAllItems();
        for (String n : AlcScenes.names()) {
            model.addElement(n);
            dropScene.addItem(n);
        }
        if (drop != null) {
            dropScene.setSelectedItem(drop);
        }
        if (keep != null) {
            list.setSelectedValue(keep, true);
        }
    }
}
