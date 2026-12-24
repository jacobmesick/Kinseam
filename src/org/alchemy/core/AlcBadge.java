/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.BorderFactory;
import javax.swing.JLabel;

/**
 * Kinseam: a state badge - big bold white letters on a solid rounded pill, readable from across a
 * room. Red is kept for the states that matter on a show: LIVE and REC.
 */
class AlcBadge extends JLabel {

    static final Color LIVE = new Color(0xD8, 0x2E, 0x2E);

    AlcBadge(String text, Color fill) {
        super(text);
        setBackground(fill);
        setForeground(Color.WHITE);
        setOpaque(false);
        setFont(AlcConstants.FONT_MEDIUM.deriveFont(java.awt.Font.BOLD, 16f));
        setBorder(BorderFactory.createEmptyBorder(3, 11, 3, 11));
        setIconTextGap(6);
    }

    @Override
    public java.awt.Dimension getPreferredSize() {
        java.awt.Dimension d = super.getPreferredSize();
        return new java.awt.Dimension(d.width, Math.max(26, d.height));
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(getBackground());
        int h = getHeight();
        g.fillRoundRect(0, 0, getWidth(), h, h, h);
        g.dispose();
        super.paintComponent(g0);
    }
}
