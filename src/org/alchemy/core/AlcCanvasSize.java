/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.event.ActionEvent;
import java.util.prefs.Preferences;
import javax.swing.AbstractAction;
import javax.swing.ButtonGroup;
import javax.swing.JOptionPane;

/**
 * Kinseam: the canvas size. "Fit Window" (the original behaviour) or a fixed size such as
 * 1920 x 1080 to match Resolume: the canvas is then exactly that size, drawn 1:1 in the
 * middle of the window (dark around it), and Spout sends exactly that size. A smaller canvas
 * is less to draw every frame. If the window is smaller than the size, the canvas shrinks
 * to the window.
 */
final class AlcCanvasSize {

    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/canvas");
    static final int[][] SIZES = {{1280, 720}, {1920, 1080}, {2560, 1440}, {3840, 2160}};
    private static int w = PREFS.getInt("width", 0), h = PREFS.getInt("height", 0);

    private AlcCanvasSize() {
    }

    static final String[] SURROUND_NAMES = {"Dark", "Dim", "Medium", "Light"};
    private static final int[] SURROUND = {0x0B100E, 0x26302B, 0x46524C, 0x76807B};

    static int surroundLevel() {
        return Math.max(0, Math.min(SURROUND.length - 1, PREFS.getInt("surround", 0)));
    }

    /** The colour around a fixed-size canvas */
    static Color surround() {
        return new Color(SURROUND[surroundLevel()]);
    }

    /** The fixed size, or null for Fit Window */
    static Dimension fixed() {
        return w > 0 && h > 0 ? new Dimension(w, h) : null;
    }

    static void set(int width, int height) {
        w = Math.max(0, width);
        h = Math.max(0, height);
        PREFS.putInt("width", w);
        PREFS.putInt("height", h);
        apply();
    }

    /** Lay the canvas out again with the current setting */
    static void apply() {
        if (Alchemy.window == null || Alchemy.canvas == null) {
            return;
        }
        Container pane = Alchemy.window.getContentPane();
        if (pane instanceof javax.swing.JComponent) {
            javax.swing.JComponent jc = (javax.swing.JComponent) pane;
            jc.setOpaque(fixed() != null);
            jc.setBackground(surround());
        }
        Alchemy.canvas.resizeCanvas(Alchemy.window.getSize());
        Alchemy.canvas.redraw(true);
        pane.repaint();
    }

    /** Where the canvas goes for this window size: {x, y, width, height} */
    static int[] bounds(int x, int availW, int availH) {
        Dimension f = fixed();
        if (f == null) {
            return new int[]{x, 0, availW, availH};
        }
        Container pane = Alchemy.window != null ? Alchemy.window.getContentPane() : null;
        if (pane != null && pane.getWidth() > 0) {
            availW = Math.min(availW, pane.getWidth() - x);
            availH = pane.getHeight();
        }
        int cw = Math.min(f.width, availW), ch = Math.min(f.height, availH);
        return new int[]{x + (availW - cw) / 2, (availH - ch) / 2, cw, ch};
    }

    /** View > Canvas Size */
    static AlcMenu menu() {
        AlcMenu m = new AlcMenu("Canvas Size");
        m.setToolTipText("Fit Window, or a fixed size to match your output (e.g. Resolume's 1920 x 1080) - less to draw");
        ButtonGroup group = new ButtonGroup();
        final AlcRadioButtonMenuItem fit = new AlcRadioButtonMenuItem(0, "Fit Window");
        fit.setAction(new AbstractAction("Fit Window") {

            public void actionPerformed(ActionEvent e) {
                set(0, 0);
            }
        });
        fit.setSelected(fixed() == null);
        group.add(fit);
        m.add(fit);
        boolean matched = fixed() == null;
        for (final int[] s : SIZES) {
            String name = s[0] + " x " + s[1];
            AlcRadioButtonMenuItem item = new AlcRadioButtonMenuItem(0, name);
            item.setAction(new AbstractAction(name) {

                public void actionPerformed(ActionEvent e) {
                    set(s[0], s[1]);
                }
            });
            boolean sel = s[0] == w && s[1] == h;
            matched |= sel;
            item.setSelected(sel);
            group.add(item);
            m.add(item);
        }
        final AlcRadioButtonMenuItem custom = new AlcRadioButtonMenuItem(0, "Custom...");
        custom.setSelected(!matched);
        custom.setAction(new AbstractAction(matched ? "Custom..." : "Custom (" + w + " x " + h + ")...") {

            public void actionPerformed(ActionEvent e) {
                String now = fixed() != null ? w + "x" + h : "1920x1080";
                String v = JOptionPane.showInputDialog(Alchemy.window, "Canvas size (width x height):", now);
                if (v == null) {
                    return;
                }
                String[] p = v.toLowerCase().replace(" ", "").split("[x*,]");
                try {
                    int cw = Integer.parseInt(p[0]), ch = Integer.parseInt(p[1]);
                    if (cw < 160 || ch < 120 || cw > 8192 || ch > 8192) {
                        throw new NumberFormatException();
                    }
                    set(cw, ch);
                    custom.setText("Custom (" + cw + " x " + ch + ")...");
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(Alchemy.window, "Please type a size like 1920x1080 (160 to 8192 each way).");
                }
            }
        });
        group.add(custom);
        m.add(custom);
        // Kinseam: how bright the area around a fixed-size canvas is, so its edges show
        m.addSeparator();
        ButtonGroup sg = new ButtonGroup();
        for (int i = 0; i < SURROUND_NAMES.length; i++) {
            final int level = i;
            String name = "Surround: " + SURROUND_NAMES[i];
            AlcRadioButtonMenuItem item = new AlcRadioButtonMenuItem(0, name);
            item.setAction(new AbstractAction(name) {

                public void actionPerformed(ActionEvent e) {
                    PREFS.putInt("surround", level);
                    try {
                        PREFS.flush();
                    } catch (Exception ex) {
                    }
                    apply();
                }
            });
            item.setSelected(i == surroundLevel());
            sg.add(item);
            m.add(item);
        }
        return m;
    }
}
