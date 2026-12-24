/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.util.prefs.Preferences;
import javax.swing.JComponent;
import javax.swing.JWindow;

/**
 * Kinseam pucks (after Sketchbook Pro): small round floating controls.
 *
 * Brush Puck: drag across - size (line weight, or the brush's own Size, as Brush Lab has); drag up and down - transparency; tap - Brushes panel.
 * Color Puck: drag across - saturation; drag up and down - brightness; drag round the ring -
 * hue; tap - the colour picker.
 * Drag the rim to move a puck; the dot at the top right closes it (View menu brings it back).
 * Changes go through the canvas like the toolbar's, so Songs record them.
 */
public final class AlcPuck extends JComponent {

    static final int BRUSH = 0, COLOR = 1;
    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/pucks");
    private static final int SIZE = 96;
    private static final int RIM = 11;          // the outer band: move the puck (brush) / turn the hue (colour)
    private static final AlcPuck[] PUCKS = new AlcPuck[2];

    private final int kind;
    private final JWindow window;
    // drag state
    private int mode;                            // 0 none, 1 adjust, 2 move, 3 hue, 4 close
    private Point pressScreen;
    private Point windowAt;
    private float startA, startB;
    private boolean dragged;
    private String readout;
    private float hueNow = -1;

    private AlcPuck(int kind) {
        this.kind = kind;
        window = new JWindow(Alchemy.window);
        window.setAlwaysOnTop(false);
        window.setFocusableWindowState(false);
        try {
            window.setBackground(new Color(0, 0, 0, 0));
        } catch (Exception e) {
            // no see-through windows here: the corners show
        }
        window.setContentPane(this);
        setOpaque(false);
        window.setSize(SIZE, SIZE);
        int x = PREFS.getInt("x" + kind, Integer.MIN_VALUE), y = PREFS.getInt("y" + kind, 0);
        if (x == Integer.MIN_VALUE) {
            Point w = Alchemy.window.getLocationOnScreen();
            x = w.x + 30;
            y = w.y + 180 + kind * (SIZE + 16);
        }
        window.setLocation(onScreen(x, y));
        setToolTipText(kind == BRUSH
                ? "Brush Puck - drag across: size (line weight, or a Brush Lab brush's Size), up and down: transparency, tap: Brushes. Drag the rim to move it."
                : "Colour Puck - drag across: saturation, up and down: brightness, round the ring: hue, tap: colour picker.");
        MouseAdapter m = new MouseAdapter() {

            @Override
            public void mousePressed(MouseEvent e) {
                pressed(e);
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                drag(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                released(e);
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                int z = zone(e.getX(), e.getY());
                setCursor(Cursor.getPredefinedCursor(z == 2 ? Cursor.MOVE_CURSOR : z == 4 ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
            }
        };
        addMouseListener(m);
        addMouseMotionListener(m);
        // follow changes made elsewhere (toolbar, MIDI, songs)
        javax.swing.Timer t = new javax.swing.Timer(150, new java.awt.event.ActionListener() {

            public void actionPerformed(java.awt.event.ActionEvent e) {
                if (window.isVisible() && mode == 0) {
                    repaint();
                }
            }
        });
        t.start();
    }

    /** The current brush's own size slider (Brush Lab's Size), or null: Line Weight sizes it */
    static AlcSubSlider sizeSlider() {
        AlcPlugins p = Alchemy.plugins;
        if (p == null || p.creates == null || p.currentCreate < 0 || p.currentCreate >= p.creates.length) {
            return null;
        }
        return p.creates[p.currentCreate].sizeSlider();
    }

    /** Keep a saved position on some screen (a monitor may have been unplugged) */
    private static Point onScreen(int x, int y) {
        for (java.awt.GraphicsDevice d : java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
            java.awt.Rectangle b = d.getDefaultConfiguration().getBounds();
            if (b.contains(x + SIZE / 2, y + SIZE / 2)) {
                return new Point(x, y);
            }
        }
        java.awt.Rectangle b = Alchemy.window.getGraphicsConfiguration().getBounds();
        return new Point(b.x + 40, b.y + 200);
    }

    //////////////////////////////////////////////////////////////
    // SHOW / HIDE
    //////////////////////////////////////////////////////////////
    static boolean isShown(int kind) {
        return PUCKS[kind] != null && PUCKS[kind].window.isVisible();
    }

    static void setShown(int kind, boolean show) {
        if (show && PUCKS[kind] == null) {
            PUCKS[kind] = new AlcPuck(kind);
        }
        if (PUCKS[kind] != null) {
            PUCKS[kind].window.setVisible(show);
        }
        PREFS.putBoolean("shown" + kind, show);
    }

    /** At start up: the pucks that were open last time */
    static void startUp() {
        for (int k = 0; k < 2; k++) {
            if (PREFS.getBoolean("shown" + k, false)) {
                setShown(k, true);
            }
        }
    }

    //////////////////////////////////////////////////////////////
    // INPUT
    //////////////////////////////////////////////////////////////
    /** 1 inside (adjust), 2 rim of the brush puck (move), 3 colour ring (hue), 4 close dot */
    private int zone(int x, int y) {
        float c = SIZE / 2f;
        float dx = x - c, dy = y - c;
        float r = (float) Math.sqrt(dx * dx + dy * dy);
        float cx = SIZE - 15, cy = 15;
        if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= 49) {
            return 4;
        }
        if (r > c) {
            return 0;
        }
        if (r > c - RIM) {
            return kind == COLOR ? 3 : 2;
        }
        return 1;
    }

    private void pressed(MouseEvent e) {
        pressScreen = e.getLocationOnScreen();
        windowAt = window.getLocation();
        dragged = false;
        mode = zone(e.getX(), e.getY());
        // the colour ring moves with the right button too (or with Shift), so both pucks can be moved
        if (kind == COLOR && (e.isShiftDown() || javax.swing.SwingUtilities.isRightMouseButton(e))) {
            mode = 2;
        } else if (javax.swing.SwingUtilities.isRightMouseButton(e)) {
            mode = 2;
        }
        AlcCanvas cv = Alchemy.canvas;
        if (kind == BRUSH) {
            AlcSubSlider size = sizeSlider();
            startA = size != null ? size.getValue() : cv.getLineWidth();
            startB = cv.getAlpha();
        } else {
            float[] hsb = hsb();
            startA = hsb[1];
            startB = hsb[2];
            hueNow = hsb[0];
        }
        if (mode == 3) {
            hue(e);
        }
    }

    private void drag(MouseEvent e) {
        Point p = e.getLocationOnScreen();
        int dx = p.x - pressScreen.x, dy = p.y - pressScreen.y;
        if (Math.abs(dx) + Math.abs(dy) > 3) {
            dragged = true;
        }
        AlcCanvas cv = Alchemy.canvas;
        switch (mode) {
            case 2:
                window.setLocation(windowAt.x + dx, windowAt.y + dy);
                break;
            case 3:
                hue(e);
                break;
            case 1:
                if (!dragged) {
                    return;
                }
                if (kind == BRUSH) {
                    // across: size - the brush's own Size if it has one, else line weight (bigger steps as
                    // it grows); up and down: transparency
                    AlcSubSlider size = sizeSlider();
                    String sized;
                    if (size != null) {
                        int v = Math.max(size.getMin(), Math.min(size.getMax(), Math.round(startA * (float) Math.pow(1.012, dx))));
                        if (v != size.getValue()) {
                            size.setValue(v);
                        }
                        sized = "Size " + size.getValue() + "%";
                    } else {
                        float w = Math.max(1, Math.min(75, startA * (float) Math.pow(1.012, dx)));
                        if (Math.round(w) != Math.round(cv.getLineWidth())) {
                            cv.setLineWidth(Math.round(w));
                            Alchemy.toolBar.refreshStroke();
                        }
                        sized = "Weight " + Math.round(cv.getLineWidth());
                    }
                    int a = Math.max(0, Math.min(255, Math.round(startB - dy * 1.2f)));
                    if (a != cv.getAlpha()) {
                        cv.setAlpha(a);
                    }
                    readout = sized + "   " + Math.round(cv.getAlpha() / 2.55f) + "%";
                } else {
                    float s = Math.max(0, Math.min(1, startA + dx / 220f));
                    float b = Math.max(0, Math.min(1, startB - dy / 220f));
                    setColor(hueNow, s, b);
                    readout = "Sat " + Math.round(s * 100) + "   Bright " + Math.round(b * 100);
                }
                break;
            default:
                break;
        }
        repaint();
    }

    private void released(MouseEvent e) {
        if (mode == 2) {
            PREFS.putInt("x" + kind, window.getX());
            PREFS.putInt("y" + kind, window.getY());
        } else if (mode == 4 && !dragged) {
            setShown(kind, false);
            AlcMenuBar.refreshPuckItems();
        } else if (mode == 1 && !dragged && !javax.swing.SwingUtilities.isRightMouseButton(e)) {
            if (kind == BRUSH) {
                Alchemy.toolBar.toggleBrushPanel();
            } else {
                Alchemy.toolBar.showColorPickerBeside(this);
            }
        }
        mode = 0;
        readout = null;
        repaint();
    }

    private void hue(MouseEvent e) {
        float c = SIZE / 2f;
        double a = Math.atan2(e.getY() - c, e.getX() - c);
        hueNow = (float) ((a / (Math.PI * 2) + 1.25) % 1.0);   // red at the top, round clockwise
        float[] hsb = hsb();
        setColor(hueNow, Math.max(hsb[1], 0.05f), Math.max(hsb[2], 0.05f));
        readout = "Hue " + Math.round(hueNow * 360) + "\u00b0";
    }

    private static float[] hsb() {
        Color c = Alchemy.canvas.getColor();
        return Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
    }

    private static void setColor(float h, float s, float b) {
        Color c = new Color(Color.HSBtoRGB(h, s, b));
        if (!c.equals(Alchemy.canvas.getColor())) {
            Alchemy.canvas.setColor(c);
            Alchemy.toolBar.refreshColorButton();
        }
    }

    //////////////////////////////////////////////////////////////
    // DRAWING
    //////////////////////////////////////////////////////////////
    @Override
    public Dimension getPreferredSize() {
        return new Dimension(SIZE, SIZE);
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        float s = SIZE;
        Color panel = AlcTheme.box(), edge = AlcTheme.accent();
        // shadow and body
        g.setColor(new Color(0, 0, 0, 70));
        g.fill(new Ellipse2D.Float(2, 3, s - 4, s - 4));
        g.setColor(panel);
        g.fill(new Ellipse2D.Float(1, 1, s - 4, s - 4));
        AlcCanvas cv = Alchemy.canvas;
        float c = (s - 3) / 2f;
        if (kind == COLOR) {
            // hue ring
            int steps = 72;
            for (int i = 0; i < steps; i++) {
                g.setColor(Color.getHSBColor(i / (float) steps, 0.85f, 0.95f));
                g.fill(new java.awt.geom.Arc2D.Float(1, 1, s - 4, s - 4, 90 - i * 360f / steps, -360f / steps - 1.2f, java.awt.geom.Arc2D.PIE));
            }
            g.setColor(panel);
            g.fill(new Ellipse2D.Float(1 + RIM, 1 + RIM, s - 4 - RIM * 2, s - 4 - RIM * 2));
            // the colour itself
            Color col = cv.getColor();
            float in = RIM + 4;
            g.setColor(col);
            g.fill(new Ellipse2D.Float(1 + in, 1 + in, s - 4 - in * 2, s - 4 - in * 2));
            // where the hue sits on the ring
            float h = hsb()[0];
            double a = h * Math.PI * 2 - Math.PI / 2;
            float rr = c - RIM / 2f - 1;
            float mx = (float) (c + 1 + Math.cos(a) * rr), my = (float) (c + 1 + Math.sin(a) * rr);
            g.setColor(Color.WHITE);
            g.setStroke(new BasicStroke(2f));
            g.draw(new Ellipse2D.Float(mx - 4.5f, my - 4.5f, 9, 9));
        } else {
            // rim
            g.setColor(edge.darker());
            g.setStroke(new BasicStroke(RIM - 3));
            g.draw(new Ellipse2D.Float(1 + RIM / 2f, 1 + RIM / 2f, s - 4 - RIM, s - 4 - RIM));
            // the brush as a dot: its size (to scale, up to the puck) and transparency
            AlcSubSlider size = sizeSlider();
            float w = Math.min(s - RIM * 2 - 14, Math.max(3, size != null ? size.getValue() / 6f : cv.getLineWidth()));
            Color col = cv.getColor();
            g.setColor(new Color(col.getRed(), col.getGreen(), col.getBlue(), Math.max(20, cv.getAlpha())));
            g.fill(new Ellipse2D.Float(c + 1 - w / 2, c + 1 - w / 2, w, w));
            // brush name
            String name = AlcGpuFx.currentBrush();
            if (name != null && readout == null) {
                g.setFont(getFont().deriveFont(Font.PLAIN, 9f));
                FontMetrics fm = g.getFontMetrics();
                if (fm.stringWidth(name) > s - RIM * 2 - 6) {
                    name = name.substring(0, Math.min(name.length(), 10)) + "\u2026";
                }
                g.setColor(AlcTheme.text());
                g.drawString(name, c + 1 - fm.stringWidth(name) / 2f, s - RIM - 8);
            }
        }
        // outline
        g.setColor(edge);
        g.setStroke(new BasicStroke(1.2f));
        g.draw(new Ellipse2D.Float(1, 1, s - 4, s - 4));
        // close dot
        g.setColor(AlcTheme.text());
        g.fill(new Ellipse2D.Float(s - 20, 10, 10, 10));
        g.setColor(panel);
        g.fill(new Ellipse2D.Float(s - 18, 12, 6, 6));
        // the value while dragging
        if (readout != null) {
            g.setFont(getFont().deriveFont(Font.BOLD, 10f));
            FontMetrics fm = g.getFontMetrics();
            int tw = fm.stringWidth(readout) + 10;
            float tx = c + 1 - tw / 2f, ty = s / 2f + 18;
            g.setColor(new Color(0, 0, 0, 170));
            g.fill(new java.awt.geom.RoundRectangle2D.Float(tx, ty - 11, tw, 15, 8, 8));
            g.setColor(Color.WHITE);
            g.drawString(readout, tx + 5, ty);
        }
        g.dispose();
    }
}
