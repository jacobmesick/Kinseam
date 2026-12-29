/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Insets;

/**
 * Kinseam: a FlowLayout that asks for the height of every row it needs, so a row of buttons in a
 * narrow window wraps onto the next line instead of running off the edge.
 */
final class AlcWrapLayout extends FlowLayout {

    AlcWrapLayout(int align, int hgap, int vgap) {
        super(align, hgap, vgap);
    }

    @Override
    public Dimension preferredLayoutSize(Container target) {
        return size(target, true);
    }

    @Override
    public Dimension minimumLayoutSize(Container target) {
        Dimension d = size(target, false);
        d.width -= getHgap() + 1;
        return d;
    }

    /** Ask for the height its rows need whenever this bar gets another width */
    static void follow(final Container bar) {
        bar.addComponentListener(new java.awt.event.ComponentAdapter() {

            private int wide = -1;

            @Override
            public void componentResized(java.awt.event.ComponentEvent e) {
                if (bar.getWidth() != wide) {   // what holds it still has the height its old width needed
                    wide = bar.getWidth();
                    ((javax.swing.JComponent) bar).revalidate();
                }
            }
        });
    }

    private Dimension size(Container target, boolean preferred) {
        synchronized (target.getTreeLock()) {
            // the width to fit: the container's, or (not laid out yet) its parent's
            int width = target.getSize().width;
            Container p = target;
            while (width == 0 && p.getParent() != null) {
                p = p.getParent();
                width = p.getSize().width;
            }
            if (width == 0) {
                width = Integer.MAX_VALUE;
            }
            Insets in = target.getInsets();
            int hg = getHgap(), vg = getVgap();
            int max = width - (in.left + in.right + hg * 2);
            Dimension d = new Dimension(0, 0);
            int rowW = 0, rowH = 0;
            for (Component c : target.getComponents()) {
                if (!c.isVisible()) {
                    continue;
                }
                Dimension cd = preferred ? c.getPreferredSize() : c.getMinimumSize();
                if (rowW + cd.width > max && rowW > 0) {
                    d.width = Math.max(d.width, rowW);
                    d.height += rowH + vg;
                    rowW = 0;
                    rowH = 0;
                }
                rowW += cd.width + (rowW > 0 ? hg : 0);
                rowH = Math.max(rowH, cd.height);
            }
            d.width = Math.max(d.width, rowW);
            d.height += rowH;
            d.width += in.left + in.right + hg * 2;
            d.height += in.top + in.bottom + vg * 2;
            return d;
        }
    }
}
