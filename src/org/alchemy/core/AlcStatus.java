/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.*;

/**
 * Kinseam: the status readout at the right of the menu bar (recovered from the Dec 2 build).
 * Tempo, frame rate, time per frame, strokes and memory - amber when getting close to a
 * limit, red at it, so trouble shows during a show before it is visible on the projection.
 */
final class AlcStatus extends JPanel {

    private static final Color WARN = AlcTheme.warn();
    private static final Color BAD = AlcTheme.bad();
    private final JLabel bpm = item("BPM --", "Tempo heard by Audio (turn Audio on to follow the music)");
    private final JLabel fps = item("FPS --", "Frames drawn per second on screen");
    private final JLabel ms = item("-- ms", "Time to draw one frame. 16.7 ms is the budget for 60 frames/s");
    private final JLabel strokes = item("Strokes --", "Strokes on the canvas, and the stroke limit (Performance) when it is on");
    private final JLabel mem = item("Mem --", "Memory Kinseam is using, out of what Java allows it");
    /** Kinseam: LOCKED while Stage Lock is on - a mode must always be visible */
    private final JLabel locked = item("LOCKED", "Stage Lock is on: New, Exit, Restart, updates, Unload Session and Open Set are blocked. Click (or File > Stage Lock, Ctrl+Shift+L) to turn it off.");

    private static AlcStatus instance;
    private java.awt.Container home;
    private int homeIndex;
    private boolean floating;

    /**
     * Kinseam: while Tab hides the menu bar, the readout floats at the window's top right (a mode such
     * as LOCKED, the tempo and the frame rate stay in sight); back in the menu bar after.
     */
    static void floatOver(boolean on) {
        AlcStatus s = instance;
        if (s == null || Alchemy.window == null || on == s.floating) {
            return;
        }
        javax.swing.JLayeredPane lp = Alchemy.window.getLayeredPane();
        if (on) {
            s.home = s.getParent();
            if (s.home == null) {
                return;
            }
            s.homeIndex = java.util.Arrays.asList(s.home.getComponents()).indexOf(s);
            s.home.remove(s);
            s.floating = true;
            s.setBorder(BorderFactory.createEmptyBorder(5, 4, 5, 10));
            lp.add(s, javax.swing.JLayeredPane.PALETTE_LAYER);
            s.place();
        } else {
            lp.remove(s);
            s.floating = false;
            s.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 10));
            s.home.add(s, s.homeIndex < 0 ? s.home.getComponentCount() : Math.min(s.homeIndex, s.home.getComponentCount()));
            s.home.revalidate();
            s.home.repaint();
        }
        lp.repaint();
    }

    /** floating over the canvas (Tab) */
    static boolean isFloating() {
        return instance != null && instance.floating;
    }

    private void place() {
        if (!floating || getParent() == null) {
            return;
        }
        Dimension d = getPreferredSize();
        int x = getParent().getWidth() - d.width - 8;
        if (getX() != x || getWidth() != d.width || getHeight() != d.height) {
            getParent().repaint(getX(), getY(), getWidth(), getHeight());
            setBounds(x, 6, d.width, d.height);
            validate();
        }
    }

    @Override
    protected void paintComponent(java.awt.Graphics g0) {
        super.paintComponent(g0);
        if (floating) {
            java.awt.Graphics2D g = (java.awt.Graphics2D) g0.create();
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            Color b = AlcTheme.bg();
            g.setColor(new Color(b.getRed(), b.getGreen(), b.getBlue(), 215));
            g.fillRoundRect(0, 0, getWidth(), getHeight(), 10, 10);
            g.setColor(AlcTheme.line());
            g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
            g.dispose();
        }
    }

    AlcStatus() {
        super(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        instance = this;
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 10));
        locked.setForeground(AlcTheme.GOLD);
        locked.setFont(locked.getFont().deriveFont(java.awt.Font.BOLD));
        locked.setVisible(AlcStageLock.isOn());
        locked.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        locked.addMouseListener(new java.awt.event.MouseAdapter() {

            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                AlcStageLock.set(false);
            }
        });
        AlcStageLock.onChange(new Runnable() {

            public void run() {
                locked.setVisible(AlcStageLock.isOn());
                revalidate();
                repaint();
            }
        });
        add(locked);
        add(AlcBusy.indicator());   // what Kinseam is busy with: a long job's progress, or a pause just now
        add(AlcOnAir.live());   // LIVE while the picture goes out
        add(AlcReplayUi.indicator());   // the replay buffer's REC dot, while it is on
        add(bpm);
        add(fps);
        add(ms);
        add(strokes);
        add(mem);
        new Timer(500, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                refresh();
            }
        }).start();
        refresh();
    }

    private static Color ok() {
        return AlcTheme.textDim();
    }

    private JLabel item(String text, String tip) {
        JLabel l = new JLabel(text);
        l.setFont(AlcConstants.FONT_MEDIUM);
        l.setForeground(ok());
        l.setToolTipText(tip);
        return l;
    }

    /** amber from 80 % of a limit, red from 95 % */
    private static void level(JLabel l, float share) {
        l.setForeground(share >= 0.95f ? BAD : share >= 0.8f ? WARN : ok());
    }

    private void refresh() {
        AlcAudio a = AlcAudio.get();
        float tempo = a.isRunning() ? a.getBpm() : 0;
        bpm.setText(tempo > 0 ? String.format("BPM %.0f", tempo) : "BPM --");
        float repaints = AlcPerf.getRepaintsPerSecond();
        float renders = AlcPerf.getRendersPerSecond(), msEach = AlcPerf.getMsPerRender();
        fps.setText(String.format("FPS %.0f", repaints));
        ms.setText(renders > 0.5f ? String.format("%.1f ms", msEach) : "-- ms");
        level(ms, renders > 0.5f ? msEach / 16.7f : 0);
        AlcLayerLimit lim = AlcLayerLimit.get();
        int n = lim.getStrokeCount();
        if (lim.isEnabled()) {
            strokes.setText("Strokes " + n + "/" + lim.getLimit());
            level(strokes, Math.min(0.9f, n / (float) lim.getLimit()));
        } else {
            strokes.setText("Strokes " + n);
            strokes.setForeground(ok());
        }
        Runtime rt = Runtime.getRuntime();
        long used = rt.totalMemory() - rt.freeMemory(), max = rt.maxMemory();
        mem.setText(String.format("Mem %d%%", Math.round(100.0 * used / max)));
        level(mem, used / (float) max);
        place();
    }

    @Override
    public Dimension getMaximumSize() {
        return getPreferredSize();
    }
}
