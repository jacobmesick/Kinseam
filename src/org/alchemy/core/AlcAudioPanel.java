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
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;

/** Settings and live meters for the shared audio engine (Kinseam). */
class AlcAudioPanel extends JDialog {

    private final AlcAudio audio = AlcAudio.get();
    private final Meter meter = new Meter();
    private final JLabel status = new JLabel(" ");
    private final JComboBox inputBox = new JComboBox();
    private boolean filling;
    private final Timer refresh;
    private final int[] lastHits = new int[3];
    private final long[] flashUntil = new long[3];

    AlcAudioPanel(java.awt.Frame owner) {
        super(owner, "Audio", false);
        AlcWindowMemory.remember(this, "audio");
        setResizable(false);

        JPanel p = new JPanel(new GridBagLayout());
        p.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(3, 3, 3, 3);
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;
        int row = 0;

        // Input
        c.gridx = 0;
        c.gridy = row;
        p.add(new JLabel("Input"), c);
        c.gridx = 1;
        c.weightx = 1;
        p.add(inputBox, c);
        c.weightx = 0;
        row++;
        inputBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                Object sel = inputBox.getSelectedItem();
                if (!filling && sel != null && !sel.equals(audio.getInputName())) {
                    audio.setInputName(sel.toString());
                }
            }
        });

        // Meters
        c.gridx = 0;
        c.gridy = row++;
        c.gridwidth = 2;
        p.add(meter, c);
        c.gridy = row++;
        status.setFont(status.getFont().deriveFont(Font.PLAIN, 11f));
        p.add(status, c);
        c.gridwidth = 1;

        row = addSlider(p, c, row, "Beat sensitivity", "Higher catches more beats (also bassline hits); lower only strong kicks",
                0, 100, audio.getSensitivity(), new Setter() {

            public void set(int v) {
                audio.setSensitivity(v);
            }
        });
        row = addSlider(p, c, row, "Beat gap (ms)", "Shortest time between two beats, stops double triggers",
                60, 600, audio.getBeatGap(), new Setter() {

            public void set(int v) {
                audio.setBeatGap(v);
            }
        });
        row = addSlider(p, c, row, "Gain (%)", "Input boost before analysis",
                25, 400, audio.getGain(), new Setter() {

            public void set(int v) {
                audio.setGain(v);
            }
        });
        final JCheckBox auto = new JCheckBox("Auto-gain (adapts to quiet and loud tracks)", audio.isAutoGain());
        auto.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                audio.setAutoGain(auto.isSelected());
            }
        });
        c.gridx = 1;
        c.gridy = row++;
        p.add(auto, c);
        row = addSlider(p, c, row, "Bass range (Hz)", "What counts as bass: lower = kick only, higher = kick and bassline",
                40, 400, audio.getBassHz(), new Setter() {

            public void set(int v) {
                audio.setBassHz(v);
            }
        });
        row = addSlider(p, c, row, "Smoothing", "0 = snappy, 100 = slow and flowing",
                0, 100, audio.getSmoothing(), new Setter() {

            public void set(int v) {
                audio.setSmoothing(v);
            }
        });

        getContentPane().add(p, BorderLayout.CENTER);
        pack();

        refresh = new Timer(33, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                int[] now = {audio.getKickCount(), audio.getSnareCount(), audio.getHatCount()};
                long t = AlcTime.ms();
                for (int i = 0; i < 3; i++) {
                    if (now[i] != lastHits[i]) {
                        lastHits[i] = now[i];
                        flashUntil[i] = t + 90;
                    }
                }
                float bpm = audio.getBpm();
                String note = noteName(audio.getPitch(), audio.getPitchConfidence());
                status.setText(audio.getStatus() + (bpm > 0 ? String.format("   ~%.0f BPM", bpm) : "")
                        + (note != null ? "   pitch " + note : ""));
                meter.repaint();
            }
        });
        addWindowListener(new WindowAdapter() {

            @Override
            public void windowClosing(WindowEvent e) {
                refresh.stop();
            }
        });
    }

    /** Show the panel, starting the engine if needed */
    void open() {
        audio.use();
        // Kinseam: filling the list must not count as picking an input (it used to
        // select the first device and overwrite the saved choice)
        filling = true;
        try {
            inputBox.removeAllItems();
            List<String> names = audio.getInputNames();
            for (String n : names) {
                inputBox.addItem(n);
            }
            String saved = audio.getSavedInputName();
            if (saved != null && !names.contains(saved)) {
                inputBox.addItem(saved);   // keep showing it even while it is unplugged
            }
            if (saved != null) {
                inputBox.setSelectedItem(saved);
            } else if (audio.getInputName() != null) {
                inputBox.setSelectedItem(audio.getInputName());
            }
        } finally {
            filling = false;
        }
        AlcWindowMemory.place(this, "audio", false);   // Kinseam: where it was last time
        setVisible(true);
        refresh.start();
    }

    private interface Setter {

        void set(int v);
    }

    private int addSlider(JPanel p, GridBagConstraints c, int row, String name, String tip,
            int min, int max, int value, final Setter setter) {
        c.gridx = 0;
        c.gridy = row;
        final JLabel l = new JLabel(name + "  " + value);
        l.setToolTipText(tip);
        l.setPreferredSize(new Dimension(140, l.getPreferredSize().height));
        p.add(l, c);
        final String label = name;
        final JSlider s = new JSlider(min, max, Math.max(min, Math.min(max, value)));
        s.setToolTipText(tip);
        s.setPreferredSize(new Dimension(220, s.getPreferredSize().height));
        s.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                setter.set(s.getValue());
                l.setText(label + "  " + s.getValue());
            }
        });
        c.gridx = 1;
        p.add(s, c);
        return row + 1;
    }

    private static final String[] NOTES = {"C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"};

    private static String noteName(float hz, float confidence) {
        if (hz <= 0 || confidence < 0.6f) {
            return null;
        }
        int midi = Math.round(69 + 12 * (float) (Math.log(hz / 440.0) / Math.log(2)));
        return NOTES[((midi % 12) + 12) % 12] + (midi / 12 - 1) + String.format(" (%.0f Hz)", hz);
    }

    /** Eight EQ band bars, an overall level bar and Kick / Snare / Hat lights */
    private class Meter extends JComponent {

        Meter() {
            setPreferredSize(new Dimension(340, 92));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0;
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int bands = audio.getBandCount();
            int areaW = getWidth() - 62, top = 4, h = 62;
            int bw = areaW / bands;
            g.setFont(getFont().deriveFont(Font.PLAIN, 9f));
            String[] shortNames = {"Sub", "Bass", "LoMid", "Mid", "HiMid", "Pres", "Brill", "Air"};
            for (int i = 0; i < bands; i++) {
                int x = i * bw;
                g.setColor(AlcTheme.CELADON ? AlcTheme.field() : new Color(228, 228, 228));
                g.fillRoundRect(x + 2, top, bw - 4, h, 5, 5);
                int vh = Math.round(h * audio.getBand(i));
                g.setColor(AlcTheme.CELADON ? (i < 2 ? AlcTheme.GOLD : AlcTheme.CRACKLE) : (i < 2 ? new Color(60, 60, 60) : new Color(125, 125, 125)));
                g.fillRoundRect(x + 2, top + h - vh, bw - 4, vh, 5, 5);
                g.setColor(AlcTheme.CELADON ? AlcTheme.MUTED : Color.DARK_GRAY);
                g.drawString(shortNames[i], x + 3, top + h + 12);
            }
            // overall level as a thin bar along the bottom
            g.setColor(AlcTheme.CELADON ? AlcTheme.field() : new Color(228, 228, 228));
            g.fillRect(2, top + h + 16, areaW - 4, 4);
            g.setColor(AlcTheme.CELADON ? AlcTheme.GOLD : new Color(90, 90, 90));
            g.fillRect(2, top + h + 16, Math.round((areaW - 4) * audio.getLevel()), 4);
            // hit lights
            String[] labels = {"KICK", "SNARE", "HAT"};
            long t = AlcTime.ms();
            for (int i = 0; i < 3; i++) {
                boolean on = t < flashUntil[i];
                int y = top + i * 27;
                g.setColor(AlcTheme.CELADON ? (on ? AlcTheme.GOLD : AlcTheme.field()) : (on ? new Color(40, 40, 40) : new Color(222, 222, 222)));
                g.fillRoundRect(areaW + 6, y, 52, 22, 10, 10);
                g.setColor(AlcTheme.CELADON ? (on ? AlcTheme.LACQUER : AlcTheme.MUTED) : (on ? Color.WHITE : Color.GRAY));
                g.setFont(getFont().deriveFont(Font.BOLD, 9f));
                g.drawString(labels[i], areaW + 13, y + 15);
            }
        }
    }
}
