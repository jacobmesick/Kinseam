/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;

/** Kinseam: how nodes look. A colour and a socket shape for each kind of wire, so they differ without colour too */
final class AlcNodeSkin {

    static final Color SIGNAL = new Color(0xE3B341), COLOUR = new Color(0xA98BE0), PATH = new Color(0x7FC9C2), POINTS = new Color(0x58B98A),
            MARKS = new Color(0xD98A5B), PIN = new Color(0xF08CB4), GROUP = new Color(0xB9C7D6);
    static final Color LAYER = AlcTheme.CELADON ? new Color(0xE6ECE8) : new Color(0xFFFFFF);
    /** words on a node's coloured title */
    static final Color ON_TITLE = new Color(0x0F1613);
    static final Color WELL = AlcTheme.CELADON ? new Color(0x111A16) : new Color(0xC4C8C6);
    static final Color BOX = AlcTheme.CELADON ? new Color(0x2A3D35) : new Color(0xF2F2F2);
    /** round a node */
    static final Color EDGE = AlcTheme.CELADON ? new Color(0x3F5A4E) : AlcTheme.line();
    /** what an open group's nodes lie on */
    static final Color TRAY = AlcTheme.CELADON ? new Color(0x1A2622) : new Color(0xD9DEE2);
    static final Color CONTROL = AlcTheme.CELADON ? new Color(0x0F1613) : new Color(0xD5D8D6);
    static final Font TEXT = AlcTheme.font(Font.PLAIN, 12), BOLD = AlcTheme.font(Font.BOLD, 12), SMALL = AlcTheme.font(Font.PLAIN, 11);
    /** a socket's size */
    static final double SOCKET = 11;
    /** one with nothing plugged in, until the pointer is near */
    static final double SMALL_SOCKET = 7;

    /** the grid behind the nodes, which they snap to; every fifth line is a little stronger */
    static final int GRID = 20;
    private static final Color LINE = AlcTheme.CELADON ? new Color(0xDC, 0xEA, 0xE2, 15) : new Color(0, 0, 0, 16),
            FIFTH = AlcTheme.CELADON ? new Color(0xDC, 0xEA, 0xE2, 34) : new Color(0, 0, 0, 34);

    private AlcNodeSkin() {
    }

    /** The grid on a canvas this big, whose 0, 0 is at x, y. From afar only every fifth line */
    static void grid(java.awt.Graphics g, double x, double y, double zoom, int wide, int high) {
        double step = GRID * zoom;
        int by = step < 9 ? 5 : 1;
        for (int pass = 0; pass < 2; pass++) {
            double from = pass == 0 ? x : y;
            int size = pass == 0 ? wide : high;
            for (long i = (long) Math.ceil(-from / step / by) * by; from + i * step < size; i += by) {
                int at = (int) Math.floor(from + i * step);
                g.setColor(i % 5 == 0 ? FIFTH : LINE);
                if (pass == 0) {
                    g.fillRect(at, 0, 1, high);
                } else {
                    g.fillRect(0, at, wide, 1);
                }
            }
        }
    }

    /** Do nodes snap to it? In both windows */
    static boolean snaps() {
        return AlcNodeBrowser.PREFS.getBoolean("snap", true);
    }

    static void snaps(boolean on) {
        AlcNodeBrowser.PREFS.putBoolean("snap", on);
    }

    /** the nearest line of the grid, for a node let go there. free: Alt is held */
    static double snap(double v, boolean free) {
        return free || !snaps() ? v : Math.round(v / GRID) * GRID;
    }

    /** its line in a canvas's menu */
    static javax.swing.JMenuItem snapItem() {
        final javax.swing.JCheckBoxMenuItem i = new javax.swing.JCheckBoxMenuItem("Snap to grid", snaps());
        i.setToolTipText("Nodes you move line up with the grid. Hold Alt to place one freely");
        i.addActionListener(new java.awt.event.ActionListener() {

            public void actionPerformed(java.awt.event.ActionEvent e) {
                snaps(i.isSelected());
            }
        });
        return i;
    }

    static Color of(AlcNodes.Kind k) {
        switch (k) {
            case SIGNAL:
                return SIGNAL;
            case COLOUR:
                return COLOUR;
            case PATH:
                return PATH;
            case POINTS:
                return POINTS;
            case MARKS:
                return MARKS;
            default:
                return LAYER;
        }
    }

    /** What a group of the browser is about */
    static AlcNodes.Kind kind(String group) {
        return AlcNodes.Kind.values()[Math.max(0, AlcRecipe.indexOf(AlcNodes.GROUPS, group))];   // the groups stand in the same order
    }

    /** A node's title colour */
    static Color of(AlcNodes.Type t) {
        return t == null ? AlcTheme.textDim() : t == AlcNodeBox.GROUP ? GROUP : AlcNodes.isPin(t.id) ? PIN : of(kind(t.group));
    }

    /** ...as it is painted: a shade deeper, so the wires stand in front of it, until the node is selected */
    static Color title(AlcNodes.Type t, boolean chosen) {
        return title(of(t), chosen);
    }

    static Color title(Color c, boolean chosen) {
        return chosen ? c : new Color(mix(c.getRed(), WELL.getRed()), mix(c.getGreen(), WELL.getGreen()), mix(c.getBlue(), WELL.getBlue()));
    }

    private static int mix(int a, int b) {
        return Math.round(a * 0.8f + b * 0.2f);
    }

    /** Does the brush run along such wires, from the pen to the Brush? The others feed it */
    static boolean route(AlcNodes.Kind k) {
        return k != null && k != AlcNodes.Kind.SIGNAL && k != AlcNodes.Kind.COLOUR;
    }

    /** how thick a wire is */
    static float wide(AlcNodes.Kind k) {
        return route(k) ? 4.2f : 1.8f;
    }

    /** The shape of a socket round 0, 0 */
    private static Shape shape(AlcNodes.Kind k, double d) {
        double r = d / 2;
        Path2D p = new Path2D.Double();
        switch (k) {
            case SIGNAL:
                return new Ellipse2D.Double(-r, -r, d, d);
            case PATH:
                return new Rectangle2D.Double(-r * 0.86, -r * 0.86, d * 0.86, d * 0.86);
            case POINTS:
                p.moveTo(0, -r * 1.15);
                p.lineTo(r * 1.15, 0);
                p.lineTo(0, r * 1.15);
                p.lineTo(-r * 1.15, 0);
                break;
            case MARKS:
                p.moveTo(-r * 0.9, -r);
                p.lineTo(r * 1.1, 0);
                p.lineTo(-r * 0.9, r);
                break;
            case COLOUR:
                p.moveTo(0, -r * 1.3);
                p.curveTo(r * 0.5, -r * 0.5, r, -r * 0.1, r, r * 0.3);
                p.curveTo(r, r * 1.35, -r, r * 1.35, -r, r * 0.3);
                p.curveTo(-r, -r * 0.1, -r * 0.5, -r * 0.5, 0, -r * 1.3);
                break;
            default:
                for (int i = 0; i < 6; i++) {
                    double a = Math.PI / 6 + i * Math.PI / 3;
                    if (i == 0) {
                        p.moveTo(Math.cos(a) * r * 1.1, Math.sin(a) * r * 1.1);
                    } else {
                        p.lineTo(Math.cos(a) * r * 1.1, Math.sin(a) * r * 1.1);
                    }
                }
        }
        p.closePath();
        return p;
    }

    /** a socket with nothing in it: an outline */
    static void hollow(Graphics2D g, AlcNodes.Kind k, double x, double y, Color line) {
        Shape s = AffineTransform.getTranslateInstance(x, y).createTransformedShape(shape(k, SMALL_SOCKET));
        g.setColor(WELL);
        g.fill(s);
        g.setColor(line);
        g.setStroke(new BasicStroke(1.4f));
        g.draw(s);
    }

    static void socket(Graphics2D g, AlcNodes.Kind k, double x, double y, double size, Color fill) {
        Shape s = AffineTransform.getTranslateInstance(x, y).createTransformedShape(shape(k, size));
        g.setColor(fill);
        g.fill(s);
        g.setColor(ON_TITLE);
        g.setStroke(new BasicStroke(1.2f));
        g.draw(s);
    }
}
