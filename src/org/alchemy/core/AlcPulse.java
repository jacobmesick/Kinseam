/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Copyright (c) 2007-2010 Karl D.D. Willis
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 *
 *  Alchemy is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  You should have received a copy of the GNU General Public License
 *  along with Alchemy.  If not, see <http://www.gnu.org/licenses/>.
 */
package org.alchemy.core;

import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.PathIterator;
import java.awt.image.BufferedImage;
import java.util.List;

/**
 * Pulse (Brush Lab): a stroke breathes the canvas fluid out (a source) or in (a sink). Its map,
 * on the canvas fluid's grid, is the divergence for each cell per px/s of outflow at the stroke's
 * edge: positive in the open cells in and round the stroke, so the fluid's flux out of them is
 * the stroke's outline length times the speed, and the same amount negative where it is taken
 * back: evenly over a ring Reach px out from the stroke, or over the whole canvas (Reach 0). It
 * adds up to nothing, so a closed canvas or container neither fills nor drains. The fluid uses it
 * as AlcFluid.setSource(pulse / 100 x SPEED x map). No Swing.
 */
public final class AlcPulse {

    /** Pulse 100: the outflow at the stroke's edge, px/s (before Thickness slows it) */
    public static final float SPEED = 400;

    private AlcPulse() {
    }

    /**
     * The map, nx * ny by i + nx * j (0-based), or null when there are no shapes. solid (the same
     * layout, or null) are wall cells: they carry nothing, the source goes round them. reachPx 0
     * (or past the canvas): taken back everywhere; under 2 cells: 2 cells.
     */
    public static float[] map(List<Shape> shapes, boolean[] solid, int nx, int ny, float cell, float reachPx) {
        if (shapes == null || shapes.isEmpty() || nx <= 0 || ny <= 0) {
            return null;
        }
        int n = nx * ny;
        // the cells the stroke covers (a sliver thinner than a cell still counts: its outline is drawn too)
        BufferedImage img = new BufferedImage(nx, ny, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D g = img.createGraphics();
        g.scale(1 / cell, 1 / cell);
        g.setColor(java.awt.Color.WHITE);
        g.setStroke(new BasicStroke(0));
        double outline = 0;
        for (Shape s : shapes) {
            g.fill(s);
            g.draw(s);
            outline += length(s);
        }
        g.dispose();
        byte[] px = ((java.awt.image.DataBufferByte) img.getRaster().getDataBuffer()).getData();
        boolean[] band = new boolean[n];
        for (int c = 0; c < n; c++) {
            band[c] = px[c] != 0;
        }
        // and one cell round it; more while every cell of it is a wall (the stroke is one)
        int open = 0;
        for (int grow = 0; grow < 4 && (grow == 0 || open == 0); grow++) {
            band = dilate(band, nx, ny);
            open = 0;
            for (int c = 0; c < n; c++) {
                if (band[c] && (solid == null || !solid[c])) {
                    open++;
                }
            }
        }
        if (open == 0 || outline <= 0) {
            return null;
        }
        float[] m = new float[n];
        float out = (float) (outline / (open * (double) cell * cell));
        for (int c = 0; c < n; c++) {
            if (band[c] && (solid == null || !solid[c])) {
                m[c] = out;
            }
        }
        // where it is taken back: a ring at Reach from the source, else every other open cell
        boolean[] sink = new boolean[n];
        int back = 0;
        if (reachPx > 0) {
            float r = Math.max(reachPx, 2 * cell);
            float[] d = distance(band, nx, ny, cell);
            for (int c = 0; c < n; c++) {
                if (!band[c] && (solid == null || !solid[c]) && Math.abs(d[c] - r) <= cell) {
                    sink[c] = true;
                    back++;
                }
            }
        }
        if (back == 0) {
            for (int c = 0; c < n; c++) {
                if (!band[c] && (solid == null || !solid[c])) {
                    sink[c] = true;
                    back++;
                }
            }
        }
        if (back == 0) {
            return null;
        }
        float in = -out * open / back;
        for (int c = 0; c < n; c++) {
            if (sink[c]) {
                m[c] = in;
            }
        }
        return m;
    }

    /** the length of a shape's outlines, px */
    static double length(Shape s) {
        double len = 0, sx = 0, sy = 0, x = 0, y = 0;
        double[] p = new double[6];
        for (PathIterator it = s.getPathIterator(null, 0.5); !it.isDone(); it.next()) {
            int t = it.currentSegment(p);
            if (t == PathIterator.SEG_MOVETO) {
                sx = x = p[0];
                sy = y = p[1];
            } else if (t == PathIterator.SEG_LINETO) {
                len += Math.hypot(p[0] - x, p[1] - y);
                x = p[0];
                y = p[1];
            } else if (t == PathIterator.SEG_CLOSE) {
                len += Math.hypot(sx - x, sy - y);
                x = sx;
                y = sy;
            }
        }
        return len;
    }

    private static boolean[] dilate(boolean[] b, int nx, int ny) {
        boolean[] o = new boolean[b.length];
        for (int j = 0; j < ny; j++) {
            for (int i = 0; i < nx; i++) {
                boolean v = false;
                for (int dj = -1; dj <= 1 && !v; dj++) {
                    for (int di = -1; di <= 1 && !v; di++) {
                        int a = i + di, c = j + dj;
                        v = a >= 0 && a < nx && c >= 0 && c < ny && b[a + nx * c];
                    }
                }
                o[i + nx * j] = v;
            }
        }
        return o;
    }

    /** each cell's distance to the nearest marked cell, px (a two-pass chamfer) */
    private static float[] distance(boolean[] from, int nx, int ny, float cell) {
        float big = 1e9f, d1 = cell, d2 = cell * 1.41421356f;
        float[] d = new float[from.length];
        for (int c = 0; c < d.length; c++) {
            d[c] = from[c] ? 0 : big;
        }
        for (int j = 0; j < ny; j++) {
            for (int i = 0; i < nx; i++) {
                int c = i + nx * j;
                if (i > 0) {
                    d[c] = Math.min(d[c], d[c - 1] + d1);
                }
                if (j > 0) {
                    d[c] = Math.min(d[c], d[c - nx] + d1);
                    if (i > 0) {
                        d[c] = Math.min(d[c], d[c - nx - 1] + d2);
                    }
                    if (i < nx - 1) {
                        d[c] = Math.min(d[c], d[c - nx + 1] + d2);
                    }
                }
            }
        }
        for (int j = ny - 1; j >= 0; j--) {
            for (int i = nx - 1; i >= 0; i--) {
                int c = i + nx * j;
                if (i < nx - 1) {
                    d[c] = Math.min(d[c], d[c + 1] + d1);
                }
                if (j < ny - 1) {
                    d[c] = Math.min(d[c], d[c + nx] + d1);
                    if (i < nx - 1) {
                        d[c] = Math.min(d[c], d[c + nx + 1] + d2);
                    }
                    if (i > 0) {
                        d[c] = Math.min(d[c], d[c + nx - 1] + d2);
                    }
                }
            }
        }
        return d;
    }
}
