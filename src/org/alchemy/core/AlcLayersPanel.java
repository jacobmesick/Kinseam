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
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;

/** Window for the stroke limit (toolbar > Layers). */
final class AlcLayersPanel extends AlcPanelDialog {

    private final JLabel count = new JLabel();
    private final JLabel perf = new JLabel();
    private final JLabel gpuStatus = new JLabel();
    private final javax.swing.JComboBox engineBox;
    private final JLabel roomText = new JLabel(" ");
    private final javax.swing.JProgressBar roomBar = new javax.swing.JProgressBar(0, 100);
    private final JCheckBox letGo = new JCheckBox("When it is full, let the oldest strokes fade out");

    /** The stroke limit: a slider that stops at every 50 when dragged, and the number to type */
    static JPanel limitRow(final AlcLayerLimit lim) {
        final JSlider slider = new JSlider(AlcLayerLimit.MIN, AlcLayerLimit.MAX, lim.getLimit());
        slider.setMajorTickSpacing(193);
        slider.setPaintTicks(true);
        final JSpinner number = new JSpinner(new SpinnerNumberModel(lim.getLimit(), AlcLayerLimit.MIN, AlcLayerLimit.MAX, 5) {

            @Override
            public Object getNextValue() {
                int v = getNumber().intValue();
                return v >= AlcLayerLimit.MAX ? null : (Object) Math.min(AlcLayerLimit.MAX, (v / AlcLayerLimit.STEP + 1) * AlcLayerLimit.STEP);
            }

            @Override
            public Object getPreviousValue() {
                int v = getNumber().intValue();
                return v <= AlcLayerLimit.MIN ? null : (Object) Math.max(AlcLayerLimit.MIN, (v - 1) / AlcLayerLimit.STEP * AlcLayerLimit.STEP);
            }
        });
        number.setEditor(new JSpinner.NumberEditor(number, "#"));
        number.setToolTipText("Strokes to keep, " + AlcLayerLimit.MIN + " to " + AlcLayerLimit.MAX);
        number.getAccessibleContext().setAccessibleName("Strokes to keep");
        slider.addChangeListener(new ChangeListener() {

            private boolean dragged;

            public void stateChanged(ChangeEvent e) {
                int step = AlcLayerLimit.step(slider.getValue());
                dragged |= slider.getValueIsAdjusting();
                if (dragged && slider.getValue() != step) {
                    slider.setValue(step);   // (and here again with that)
                    return;
                }
                if (!slider.getValueIsAdjusting()) {
                    dragged = false;
                    lim.setLimit(slider.getValue());
                }
                if (!number.getValue().equals(slider.getValue())) {
                    number.setValue(slider.getValue());
                }
            }
        });
        number.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                if (!number.getValue().equals(slider.getValue())) {
                    slider.setValue((Integer) number.getValue());
                }
            }
        });
        JPanel right = new JPanel(new BorderLayout(6, 0)), row = new JPanel(new BorderLayout(8, 0));
        right.add(number, BorderLayout.CENTER);
        right.add(new JLabel("strokes"), BorderLayout.EAST);
        row.add(slider, BorderLayout.CENTER);
        row.add(right, BorderLayout.EAST);
        enable(row, lim.isEnabled());
        return row;
    }

    private static void enable(java.awt.Container c, boolean on) {
        for (java.awt.Component k : c.getComponents()) {
            k.setEnabled(on);
            if (k instanceof JPanel) {
                enable((JPanel) k, on);
            }
        }
    }

    AlcLayersPanel(java.awt.Frame owner) {
        super(owner, "Visual Performance", "layers");
        AlcWindowMemory.remember(this, "layers");
        final AlcLayerLimit lim = AlcLayerLimit.get();

        final JCheckBox on = new JCheckBox("Keep only the newest strokes", lim.isEnabled());
        final JPanel row = limitRow(lim);
        on.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                lim.setEnabled(on.isSelected());
                enable(row, on.isSelected());
            }
        });

        JPanel text = new JPanel();
        text.setLayout(new BoxLayout(text, BoxLayout.PAGE_AXIS));
        JLabel limitTitle = new JLabel("Stroke limit");
        limitTitle.setFont(limitTitle.getFont().deriveFont(java.awt.Font.BOLD));
        text.add(limitTitle);
        text.add(Box.createVerticalStrut(4));
        text.add(new JLabel("<html>When the canvas holds more strokes than this, the oldest<br>"
                + "(lowest) ones are deleted as you draw - an endless canvas<br>"
                + "for live shows that keeps the computer running smoothly.<br>"
                + "A stroke is everything one pen-down to pen-up made.</html>"));
        text.add(Box.createVerticalStrut(10));
        text.add(on);
        text.add(row);
        text.add(Box.createVerticalStrut(6));
        text.add(count);

        // Performance
        text.add(Box.createVerticalStrut(12));
        JLabel perfTitle = new JLabel("Performance");
        perfTitle.setFont(perfTitle.getFont().deriveFont(java.awt.Font.BOLD));
        text.add(perfTitle);
        text.add(perf);
        // Kinseam brush cost: what is costing now, by brush
        text.add(Box.createVerticalStrut(6));
        JLabel nowTitle = new JLabel("What is costing now");
        nowTitle.setToolTipText("<html>The strokes drawn every frame, by the brush that drew them. Strokes that have stopped moving<br>"
                + "are cached and cost almost nothing; moving ones (music, Live wires, growing brushes) cost every frame.</html>");
        text.add(nowTitle);
        text.add(costNow);
        final JButton measure = new JButton("Measure every brush...");
        measure.setToolTipText("Draws a test stroke of every brush in a private copy, scores it on this computer and saves a table (CSV)");
        AlcWhy.when(measure, "Measuring now: see the progress beside this button");
        measure.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                measure.setEnabled(false);
                AlcBrushCosts.measureAll(new AlcBrushCosts.Progress() {

                    public void step(int done, int of) {
                        measure.setText("Measuring " + done + " of " + of + "...");
                    }
                }, null, new Runnable() {

                    public void run() {
                        measure.setText("Measure every brush...");
                        measure.setEnabled(true);
                        saveCosts();
                    }
                });
            }
        });
        text.add(measure);
        // Kinseam: draw on the graphics card or the processor
        text.add(Box.createVerticalStrut(6));
        engineBox = new javax.swing.JComboBox(new String[]{"Processor", "Graphics card", "Graphics card, new engine"});
        engineBox.setSelectedIndex(!AlcGpu.isWanted() ? 0 : AlcGpuInk.isWanted() ? 2 : 1);
        engineBox.setToolTipText("Graphics card: strokes are drawn with OpenGL on the graphics card and handed back,\n"
                + "so the screen and Spout work as before. Falls back to the processor by itself if the card can't.\n"
                + "New engine: the card shapes Brush Lab's lines, dots, stamps and sparks itself, shaded ones too, so many\n"
                + "more strokes move at full speed. Everything it can't shape yet is drawn as with Graphics card.");
        final int[] sampleSteps = {0, 2, 4, 8, 16};
        final javax.swing.JComboBox smoothBox = new javax.swing.JComboBox(new String[]{"Off", "2x", "4x", "8x", "16x"});
        int si = 3;
        for (int i = 0; i < sampleSteps.length; i++) {
            if (sampleSteps[i] == AlcGpu.getSamplesWanted()) {
                si = i;
            }
        }
        smoothBox.setSelectedIndex(si);
        smoothBox.setToolTipText("Edge smoothing on the graphics card (multisampling). 8x looks closest to the processor;\n"
                + "4x is lighter for smaller cards. Cards that can't do the level asked for use their best.");
        smoothBox.setEnabled(AlcGpu.isWanted());
        engineBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                AlcGpu.setWanted(engineBox.getSelectedIndex() > 0);
                AlcGpuInk.setWanted(engineBox.getSelectedIndex() == 2);
                letGo.setEnabled(AlcGpuInk.isWanted());
                smoothBox.setEnabled(AlcGpu.isWanted());
                Alchemy.canvas.requestRedraw();
                refresh();
            }
        });
        smoothBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                AlcGpu.setSamplesWanted(sampleSteps[smoothBox.getSelectedIndex()]);
                Alchemy.canvas.requestRedraw();
            }
        });
        JPanel engineRow = new JPanel(new BorderLayout(8, 0));
        engineRow.add(new JLabel("Draw with"), BorderLayout.WEST);
        engineRow.add(engineBox, BorderLayout.CENTER);
        JPanel smoothRow = new JPanel(new BorderLayout(4, 0));
        smoothRow.add(new JLabel("Smoothing"), BorderLayout.WEST);
        smoothRow.add(smoothBox, BorderLayout.CENTER);
        engineRow.add(smoothRow, BorderLayout.EAST);
        text.add(engineRow);
        text.add(gpuStatus);
        // Kinseam's new engine: how many strokes fit, and what happens when no more do
        text.add(Box.createVerticalStrut(4));
        text.add(roomText);
        roomBar.setToolTipText("<html>How full the new engine is: strokes drawn now, against how many like them this computer can move<br>"
                + "at the frame rate cap below. It is worked out from what each frame really takes, so it changes<br>"
                + "with the brush, the canvas size, effects and Spout.</html>");
        text.add(roomBar);
        letGo.setSelected(AlcStrokeRoom.get().isLettingGo());
        letGo.setEnabled(AlcGpuInk.isWanted());
        letGo.setToolTipText("<html>Strokes completely covered by solid ones stop being drawn first: nobody can see the difference.<br>"
                + "If that isn't enough, the oldest fade out and leave the canvas. A recording and a living SVG keep them all.<br>"
                + "Off: nothing leaves, and the drawing gets slower instead.</html>");
        letGo.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                AlcStrokeRoom.get().setLettingGo(letGo.isSelected());
            }
        });
        text.add(letGo);
        // Kinseam: Performance mode and auto resolution
        text.add(Box.createVerticalStrut(6));
        final javax.swing.JComboBox modeBox = new javax.swing.JComboBox(AlcPerfGuard.MODES);
        modeBox.setSelectedIndex(AlcPerfGuard.get().getMode());
        modeBox.setToolTipText("Laptop: 30 fps, live resolution may drop to 50%. Standard: 60 fps, may drop to 75%. Beast: 60 fps, all but 2 cores, always full resolution.");
        final javax.swing.JComboBox autoBox = new javax.swing.JComboBox(AlcPerfGuard.AUTO);
        autoBox.setSelectedIndex(AlcPerfGuard.get().getAuto());
        autoBox.setToolTipText("When a frame takes too long to draw, draw live frames at a lower resolution\n(the screen and Spout scale them up), and go back up when there is room again.");
        JPanel modeRow = new JPanel(new BorderLayout(8, 0));
        modeRow.add(new JLabel("Mode"), BorderLayout.WEST);
        modeRow.add(modeBox, BorderLayout.CENTER);
        text.add(modeRow);
        text.add(Box.createVerticalStrut(4));
        JPanel autoRow = new JPanel(new BorderLayout(8, 0));
        autoRow.add(new JLabel("Live resolution"), BorderLayout.WEST);
        autoRow.add(autoBox, BorderLayout.CENTER);
        text.add(autoRow);
        text.add(new JLabel("<html><small>If frames get slow, live strokes are drawn at a lower resolution until there<br>"
                + "is room again. Saved pictures and the stroke you are drawing stay sharp.</small></html>"));
        text.add(Box.createVerticalStrut(6));
        final JLabel fpsValue = new JLabel(Alchemy.canvas.getMaxFps() + " fps");
        final JSlider fps = new JSlider(20, 60, Alchemy.canvas.getMaxFps());
        fps.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                fpsValue.setText(fps.getValue() + " fps");
                if (!fps.getValueIsAdjusting()) {
                    Alchemy.canvas.setMaxFps(fps.getValue());
                }
            }
        });
        JPanel fpsRow = new JPanel(new BorderLayout(8, 0));
        fpsRow.add(new JLabel("Live frame rate cap"), BorderLayout.WEST);
        fpsRow.add(fps, BorderLayout.CENTER);
        fpsRow.add(fpsValue, BorderLayout.EAST);
        text.add(fpsRow);
        text.add(new JLabel("<html><small>Lower the cap (e.g. 30) to leave more of the computer for Resolume.</small></html>"));
        // Kinseam: how long a Brush Lab stroke may run before it stops drawing
        text.add(Box.createVerticalStrut(8));
        final JLabel longValue = new JLabel(AlcPerfGuard.get().getLongestStroke() + "x");
        final JSlider longest = new JSlider(1, AlcPerfGuard.LONGEST_MAX, AlcPerfGuard.get().getLongestStroke());
        longest.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                longValue.setText(longest.getValue() + "x");
                if (!longest.getValueIsAdjusting()) {
                    AlcPerfGuard.get().setLongestStroke(longest.getValue());
                }
            }
        });
        JPanel longRow = new JPanel(new BorderLayout(8, 0));
        longRow.add(new JLabel("Longest Brush Lab stroke"), BorderLayout.WEST);
        longRow.add(longest, BorderLayout.CENTER);
        longRow.add(longValue, BorderLayout.EAST);
        text.add(longRow);
        text.add(new JLabel("<html><small>How far one Brush Lab stroke draws before it stops (applies to the next strokes).<br>"
                + "Very long strokes that move with the music can make the motion choppier.</small></html>"));
        // Kinseam: how many CPU cores draw the strokes and move flowing ones
        text.add(Box.createVerticalStrut(8));
        final int maxCores = AlcParallel.maxCores();
        final JLabel coresValue = new JLabel(AlcParallel.getCores() + " of " + maxCores);
        final JSlider cores = new JSlider(1, Math.max(2, maxCores), AlcParallel.getCores());
        AlcWhy.when(cores, "This computer has one core: there is nothing to share");
        cores.setEnabled(maxCores > 1);
        cores.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                coresValue.setText(cores.getValue() + " of " + maxCores);
                if (!cores.getValueIsAdjusting()) {
                    AlcParallel.setCores(cores.getValue());
                    Alchemy.canvas.redraw(true);
                }
            }
        });
        modeBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                AlcPerfGuard.get().setMode(modeBox.getSelectedIndex());
                // show what the mode set
                fps.setValue(Alchemy.canvas.getMaxFps());
                cores.setValue(AlcParallel.getCores());
                autoBox.setSelectedIndex(AlcPerfGuard.get().getAuto());
            }
        });
        autoBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                AlcPerfGuard.get().setAuto(autoBox.getSelectedIndex());
            }
        });
        JPanel coresRow = new JPanel(new BorderLayout(8, 0));
        coresRow.add(new JLabel("CPU cores"), BorderLayout.WEST);
        coresRow.add(cores, BorderLayout.CENTER);
        coresRow.add(coresValue, BorderLayout.EAST);
        text.add(coresRow);
        text.add(new JLabel("<html><small>More cores draw many strokes faster, and work out moving Brush Lab strokes<br>"
                + "(Live wires, Flow) side by side. Leave a few free for Resolume,<br>"
                + "OBS or Blender (default: half of this computer's cores, at most 8).</small></html>"));
        // Kinseam: Driftwood pieces going fast bump with every other particle
        text.add(Box.createVerticalStrut(8));
        final JCheckBox quick = new JCheckBox("Quick bumps for moving Driftwood", AlcDrift.quickBumps());
        quick.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                AlcDrift.setQuickBumps(quick.isSelected());
            }
        });
        text.add(quick);
        text.add(new JLabel("<html><small>Floating pieces going fast bump with half their points: twice as quick, and nobody<br>"
                + "can see the difference while they move. Once they slow down they use all of them.</small></html>"));
        for (java.awt.Component c : text.getComponents()) {
            if (c instanceof javax.swing.JComponent) {
                ((javax.swing.JComponent) c).setAlignmentX(LEFT_ALIGNMENT);
            }
        }

        JButton close = new JButton("Close");
        close.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                setVisible(false);
            }
        });
        JPanel buttons = new JPanel();
        buttons.add(close);

        JPanel root = new JPanel(new BorderLayout(0, 8));
        root.setBorder(BorderFactory.createEmptyBorder(12, 12, 8, 12));
        root.add(text, BorderLayout.CENTER);
        root.add(buttons, BorderLayout.SOUTH);
        setContentPane(root);

        new Timer(400, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (isUp()) {
                    refresh();
                }
            }
        }).start();
        refresh();
        pack();
    }

    private void refresh() {
        gpuStatus.setText("<html><small>" + AlcGpu.status() + "</small></html>");
        int engine = !AlcGpu.isWanted() ? 0 : AlcGpuInk.isWanted() ? 2 : 1;
        if (engineBox.getSelectedIndex() != engine && !engineBox.isPopupVisible()) {
            engineBox.setSelectedIndex(engine);   // (switched somewhere else)
        }
        AlcStrokeRoom sr = AlcStrokeRoom.get();
        roomText.setText("<html><small>" + sr.describe() + "</small></html>");
        int fits = sr.getRoom();
        roomBar.setVisible(AlcInk.wanted());
        roomBar.setValue(fits <= 0 ? 0 : Math.min(100, Math.round(100f * sr.getShown() / fits)));
        costNow.setText(costNowText());
        count.setText("On the canvas now: " + AlcLayerLimit.get().getStrokeCount() + " strokes");
        float r = AlcPerf.getRendersPerSecond(), ms = AlcPerf.getMsPerRender();
        int shapes = Alchemy.canvas.shapes.size(), cachedN = Math.min(shapes, Alchemy.canvas.getCachedCount());
        String load = ms * r < 250 ? "light" : ms * r < 500 ? "moderate" : "heavy";
        perf.setText(String.format("<html>Live drawing: %.0f frames/s, %.1f ms each (%s load) - %d shapes, %d cached<br>"
                + "%d cores (%d in use), live resolution %d%%</html>",
                r, ms, load, shapes, cachedN, AlcParallel.getCores(), Math.min(AlcParallel.getCores(), AlcParallel.getTunedThreads()),
                Math.round(Alchemy.canvas.getRenderScale() * 100)));
        if (isVisible() && getPreferredSize().height > getHeight()) {
            pack();   // (a line more than there was room for)
        }
    }

    private final JLabel costNow = new JLabel(" ");

    private void saveCosts() {
        javax.swing.JFileChooser fc = new javax.swing.JFileChooser();
        fc.setSelectedFile(new java.io.File("Kinseam brush costs.csv"));
        if (fc.showSaveDialog(this) != javax.swing.JFileChooser.APPROVE_OPTION) {
            return;
        }
        java.io.File f = fc.getSelectedFile();
        if (!f.getName().toLowerCase().endsWith(".csv")) {
            f = new java.io.File(f.getParentFile(), f.getName() + ".csv");
        }
        try {
            java.io.Writer out = new java.io.OutputStreamWriter(new java.io.FileOutputStream(f), "UTF-8");
            try {
                out.write(AlcBrushCosts.csv());
            } finally {
                out.close();
            }
        } catch (java.io.IOException ex) {
            AlcProblem.note("Could not save the table", f, ex, "Choose another folder");
        }
    }

    /** the live split as a few lines */
    static String costNowText() {
        java.util.List<java.util.Map.Entry<String, float[]>> by = Alchemy.canvas.costByBrush();
        float total = 0;
        int settled = 0;
        for (java.util.Map.Entry<String, float[]> e : by) {
            total += e.getValue()[0];
            settled += (int) e.getValue()[2];
        }
        float each = AlcCost.msPerUnitNow(total, AlcPerf.getMsPerRender());
        StringBuilder b = new StringBuilder("<html><small>");
        int n = 0;
        for (java.util.Map.Entry<String, float[]> e : by) {
            float[] v = e.getValue();
            if (v[1] == 0 && v[3] == 0) {
                continue;
            }
            if (n++ == 4) {
                break;
            }
            b.append(String.format("%s: %d%% (about %.1f ms a frame to draw), %d moving", esc(e.getKey()), total > 0 ? Math.round(v[0] / total * 100) : 0,
                    v[0] * each, (int) v[1]));
            if (v[3] > 0) {
                b.append(" - <b>its blend mode sends the frame to the processor</b>");
            }
            b.append("<br>");
        }
        if (n == 0) {
            b.append("Nothing is moving: ");
        }
        b.append(settled).append(" settled strokes are cached (almost free)<br>");
        long now = System.currentTimeMillis();
        String fx = AlcFxCost.summary(now);
        float rest = AlcFxCost.restMs(AlcPerf.getMsPerRender(), total * each, now);
        if (fx.length() > 0) {
            int cut = fx.indexOf(" (");
            b.append(esc(cut > 0 ? fx.substring(0, cut) : fx)).append(" on the graphics card");
            if (AlcFxCost.totalMs() > AlcCost.FRAME_MS) {
                b.append(" - <b>slower than 60 FPS by themselves</b>");
            }
            b.append("<br>");
            if (cut > 0) {
                b.append("&nbsp;&nbsp;").append(esc(fx.substring(cut + 2, fx.length() - 1))).append("<br>");
            }
        }
        if (fx.length() > 0 && rest < 0.05f) {
            b.append("The card's effects and the processor's work overlap: the slower of the two sets the frame rate");
        } else {
            b.append(String.format("Everything else (copying the picture back, Spout): about %.1f ms", rest));
        }
        b.append("</small></html>");
        return b.toString();
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;");
    }

    void open() {
        refresh();
        AlcWindowMemory.place(this, "layers", false);   // Kinseam: where it was last time
        setVisible(true);
    }
}
