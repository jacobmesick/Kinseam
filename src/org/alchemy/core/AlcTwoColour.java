/*
 * This file is part of the Alchemy project - http://al.chemy.org
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.*;
import java.awt.event.*;
import java.util.prefs.Preferences;
import javax.swing.*;

/**
 * Kinseam: a second colour next to the colour square, like a foreground/background pair.
 * Click it (or press W) to swap the two. Right-click to pick the second colour.
 */
class AlcTwoColour extends JComponent {

    private static final Preferences P = Preferences.userRoot().node("org/alchemy/twocolour");
    private static Color second = new Color(P.getInt("rgba", 0xffffffff), true);
    private static AlcTwoColour instance;
    private int h = 54;

    AlcTwoColour() {
        instance = this;
        setOpaque(false);
        setToolTipText("Second colour - click or press W to swap with the colour square, right-click to choose it");
        setBarHeight(60);
        addMouseListener(new MouseAdapter() {

            @Override
            public void mousePressed(MouseEvent e) {
                if (isSecondClick(e) || e.isControlDown()) {
                    chooseSecond(AlcTwoColour.this);
                } else if (SwingUtilities.isLeftMouseButton(e)) {
                    swap();
                }
            }
        });
    }

    /** Right-click everywhere, and control-click too on the Mac (its usual right-click) */
    static boolean isSecondClick(MouseEvent e) {
        return isSecondClick(e, Alchemy.OS == AlcConstants.OS_MAC);
    }

    static boolean isSecondClick(MouseEvent e, boolean mac) {
        return SwingUtilities.isRightMouseButton(e) || (mac && e.isControlDown());
    }

    /** Opens a colour chooser for the second colour */
    static void chooseSecond(Component over) {
        Color c = JColorChooser.showDialog(over, "Second colour", second());
        if (c != null) {
            setSecond(c);
        }
    }

    static boolean isShown() {
        return P.getBoolean("on", true);
    }

    static void setShown(boolean on) {
        P.putBoolean("on", on);
        AlcWindowMemory.flushSoon();
    }

    void setBarHeight(int barH) {
        h = Math.max(24, barH - 6);
        Dimension d = new Dimension(barH < 58 ? 22 + h / 3 : 32, h);
        setPreferredSize(d);
        setMinimumSize(d);
        revalidate();
        repaint();
    }

    /** The drawing colour and the second colour trade places */
    void swap() {
        AlcCanvas c = Alchemy.canvas;
        Color now = c.getColor();
        int alpha = c.getAlpha();
        c.setColor(new Color(second.getRed(), second.getGreen(), second.getBlue()));
        if (!c.isAlphaLocked()) {
            c.setAlpha(second.getAlpha());
            Alchemy.toolBar.refreshTransparencySlider();
        }
        second = new Color(now.getRed(), now.getGreen(), now.getBlue(), alpha);
        save();
        repaint();
        Alchemy.toolBar.refreshColorButton();
        c.fireColourListeners();
    }

    /** a private canvas's own second colour while its brush runs (brush pictures); null: the artist's */
    static Color sandboxSecond;

    static Color second() {
        AlcPreviewSandbox p = AlcPreviewSandbox.current;
        if (p != null && p.second != null) {
            return p.second;
        }
        Color s = sandboxSecond;
        if (s != null && AlcPreviewSandbox.current != null) {
            return s;
        }
        return new Color(second.getRed(), second.getGreen(), second.getBlue());
    }

    /** Set the second colour (keeps its transparency) */
    static void setSecond(Color c) {
        second = new Color(c.getRed(), c.getGreen(), c.getBlue(), second.getAlpha());
        save();
        if (instance != null) {
            instance.repaint();
        }
        if (Alchemy.canvas != null) {
            Alchemy.canvas.fireColourListeners();
        }
    }

    private static void save() {
        P.putInt("rgba", second.getRGB());
        AlcWindowMemory.flushSoon();
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int w = getWidth(), hh = getHeight();
        int s = Math.max(10, Math.min(24, (int) ((hh - 4) * 0.58)));
        int x = (w - s) / 2, y = Math.max(1, (hh - s - Math.max(8, s / 2) - 3) / 2);
        g.setColor(new Color(second.getRed(), second.getGreen(), second.getBlue()));
        g.fillRect(x, y, s, s);
        g.setColor(AlcTheme.textDim());
        g.drawRect(x, y, s - 1, s - 1);
        // swap arrows underneath
        int ay = y + s + 3, aw = Math.max(10, s - 4), ax = (w - aw) / 2, ah = Math.max(8, s / 2);
        g.setStroke(new BasicStroke(1.4f));
        int y1 = ay + ah / 3, y2 = ay + ah * 2 / 3;
        g.drawLine(ax, y1, ax + aw, y1);
        g.drawLine(ax + aw, y1, ax + aw - 3, y1 - 3);
        g.drawLine(ax, y2, ax + aw, y2);
        g.drawLine(ax, y2, ax + 3, y2 + 3);
        g.dispose();
    }
}
