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
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.image.BufferedImage;

/**
 * The wall map: shapes already on the canvas as walls for Flow (Brush Lab, Walls: Shapes). A
 * filled shape is solid; an outline is a wall line, thickened to the grid so it can't leak, and
 * its inside stays open, so a drawn box is a container.
 * <p>
 * The walls are drawn into a grid at the canvas fluid's size (the same cells, so the fluid can
 * use them as they are), and each cell gets its signed distance to the nearest wall edge
 * (negative inside a wall) and so the way out of it (Bridson, <i>Fluid Simulation for Computer
 * Graphics</i>, ch. 4 Level Set Geometry: here a chamfer distance on the grid). Open space that
 * can't reach the canvas edge without crossing a wall is enclosed: inside a container. Built
 * when the shapes change, never every frame. No Swing.
 */
public final class AlcWalls {

    /** the map in use, and whether any brush is using it (for the performance report) */
    public static volatile AlcWalls current;
    public static volatile boolean inUse;

    public final int nx, ny;
    /** the size of a cell, px (the canvas fluid's) */
    public final float cell;
    /** times built (for tests and the performance report) */
    public int builds;
    /** ms the last build took */
    public double buildMs;

    private final float width, height;
    private final boolean[] solid, enclosed;
    private final float[] sd;
    private BufferedImage img;
    private Graphics2D g;
    private boolean any;
    private long began;

    public AlcWalls(int width, int height, int across) {
        this.width = Math.max(1, width);
        this.height = Math.max(1, height);
        nx = Math.max(8, across);
        cell = this.width / nx;
        ny = Math.max(8, Math.round(this.height / cell));
        solid = new boolean[nx * ny];
        enclosed = new boolean[nx * ny];
        sd = new float[nx * ny];
        java.util.Arrays.fill(sd, Float.MAX_VALUE);
    }

    public float width() {
        return width;
    }

    public float height() {
        return height;
    }

    /** start drawing the walls afresh */
    public void begin() {
        began = System.nanoTime();
        img = new BufferedImage(nx, ny, BufferedImage.TYPE_BYTE_GRAY);
        g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.scale(1 / cell, 1 / cell);
        g.setColor(Color.WHITE);
    }

    /** a solid wall: the shape's inside (a sliver thinner than a cell still counts) */
    public void fill(Shape s) {
        if (g == null || s == null) {
            return;
        }
        g.fill(s);
        // a thin filled shape (a ribbon stroke: its area is small for its outline) can be thinner than a
        // cell, and the grid would miss it: it is a wall line along itself instead, so it can't leak
        float half = halfWidth(s);
        if (half < cell * 0.75f) {
            g.setStroke(new BasicStroke(cell * 1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(s);
        }
    }

    /** about half the shape's thickness: its area over its outline's length (a band w wide: w / 2) */
    private static float halfWidth(Shape s) {
        // the signed area of all its outlines together (a hole counts against the shape round it)
        double area = 0, len = 0, sx = 0, sy = 0, px = 0, py = 0;
        double[] c = new double[6];
        for (java.awt.geom.PathIterator it = s.getPathIterator(null, 1); !it.isDone(); it.next()) {
            int t = it.currentSegment(c);
            if (t == java.awt.geom.PathIterator.SEG_MOVETO) {
                area += px * sy - sx * py;   // close the last outline
                sx = px = c[0];
                sy = py = c[1];
            } else if (t == java.awt.geom.PathIterator.SEG_LINETO) {
                area += px * c[1] - c[0] * py;
                len += Math.hypot(c[0] - px, c[1] - py);
                px = c[0];
                py = c[1];
            } else if (t == java.awt.geom.PathIterator.SEG_CLOSE) {
                area += px * sy - sx * py;
                len += Math.hypot(sx - px, sy - py);
                px = sx;
                py = sy;
            }
        }
        area += px * sy - sx * py;
        return len <= 0 ? 0 : (float) (Math.abs(area) / 2 / len);
    }

    /** a wall line along the shape's outline, its line width wide but at least 1.5 cells, so it can't leak */
    public void line(Shape s, float lineWidth) {
        if (g == null || s == null) {
            return;
        }
        g.setStroke(new BasicStroke(Math.max(lineWidth, cell * 1.5f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(s);
    }

    /** finish: the solid cells, the distances, the containers */
    public void end() {
        if (g == null) {
            return;
        }
        g.dispose();
        g = null;
        byte[] px = ((java.awt.image.DataBufferByte) img.getRaster().getDataBuffer()).getData();
        any = false;
        for (int c = 0; c < solid.length; c++) {
            solid[c] = (px[c] & 0xff) > 127;
            any |= solid[c];
        }
        img = null;
        // signed distance: open cells to the nearest solid cell, solid cells to the nearest open
        // one, each less half a cell so the wall's edge (between the two) is 0
        float[] toSolid = chamfer(true), toOpen = chamfer(false);
        for (int c = 0; c < sd.length; c++) {
            sd[c] = solid[c] ? -(toOpen[c] - cell / 2) : toSolid[c] - cell / 2;
        }
        // containers: open space the canvas edge can't reach without crossing a wall
        boolean[] seen = new boolean[solid.length];
        int[] stack = new int[solid.length];
        int top = 0;
        for (int i = 0; i < nx; i++) {
            top = seed(i, 0, seen, stack, top);
            top = seed(i, ny - 1, seen, stack, top);
        }
        for (int j = 0; j < ny; j++) {
            top = seed(0, j, seen, stack, top);
            top = seed(nx - 1, j, seen, stack, top);
        }
        while (top > 0) {
            int c = stack[--top], i = c % nx, j = c / nx;
            if (i > 0) {
                top = seed(i - 1, j, seen, stack, top);
            }
            if (i < nx - 1) {
                top = seed(i + 1, j, seen, stack, top);
            }
            if (j > 0) {
                top = seed(i, j - 1, seen, stack, top);
            }
            if (j < ny - 1) {
                top = seed(i, j + 1, seen, stack, top);
            }
        }
        for (int c = 0; c < solid.length; c++) {
            enclosed[c] = !solid[c] && !seen[c];
        }
        builds++;
        buildMs = (System.nanoTime() - began) / 1e6;
    }

    private int seed(int i, int j, boolean[] seen, int[] stack, int top) {
        int c = i + nx * j;
        if (!seen[c] && !solid[c]) {
            seen[c] = true;
            stack[top++] = c;
        }
        return top;
    }

    /** the distance from each cell's middle to the nearest cell whose solidity is `to`, px (3-4 chamfer) */
    private float[] chamfer(boolean to) {
        float big = 1e9f, a = cell, b = cell * 1.41421356f;
        float[] d = new float[nx * ny];
        for (int c = 0; c < d.length; c++) {
            d[c] = solid[c] == to ? 0 : big;
        }
        for (int j = 0; j < ny; j++) {
            for (int i = 0; i < nx; i++) {
                int c = i + nx * j;
                float v = d[c];
                if (i > 0) {
                    v = Math.min(v, d[c - 1] + a);
                }
                if (j > 0) {
                    v = Math.min(v, d[c - nx] + a);
                    if (i > 0) {
                        v = Math.min(v, d[c - nx - 1] + b);
                    }
                    if (i < nx - 1) {
                        v = Math.min(v, d[c - nx + 1] + b);
                    }
                }
                d[c] = v;
            }
        }
        for (int j = ny - 1; j >= 0; j--) {
            for (int i = nx - 1; i >= 0; i--) {
                int c = i + nx * j;
                float v = d[c];
                if (i < nx - 1) {
                    v = Math.min(v, d[c + 1] + a);
                }
                if (j < ny - 1) {
                    v = Math.min(v, d[c + nx] + a);
                    if (i < nx - 1) {
                        v = Math.min(v, d[c + nx + 1] + b);
                    }
                    if (i > 0) {
                        v = Math.min(v, d[c + nx - 1] + b);
                    }
                }
                d[c] = v;
            }
        }
        return d;
    }

    /** no walls at all */
    public boolean empty() {
        return !any;
    }

    private int cellAt(float x, float y) {
        int i = Math.max(0, Math.min(nx - 1, (int) Math.floor(x / cell)));
        int j = Math.max(0, Math.min(ny - 1, (int) Math.floor(y / cell)));
        return i + nx * j;
    }

    /** is cell (i, j) (from 0) a wall */
    public boolean solid(int i, int j) {
        return i >= 0 && j >= 0 && i < nx && j < ny && solid[i + nx * j];
    }

    public boolean solidAt(float x, float y) {
        return solid[cellAt(x, y)];
    }

    /** inside a container: open, and walled in */
    public boolean enclosed(float x, float y) {
        return enclosed[cellAt(x, y)];
    }

    /** the signed distance to the nearest wall's edge, px: negative inside a wall (bilinear between cell middles) */
    public float distance(float x, float y) {
        if (!any) {
            return Float.MAX_VALUE;
        }
        float gx = Math.max(0, Math.min(nx - 1, x / cell - 0.5f));
        float gy = Math.max(0, Math.min(ny - 1, y / cell - 0.5f));
        if (Float.isNaN(gx) || Float.isNaN(gy)) {
            return Float.MAX_VALUE;
        }
        int i0 = Math.min(nx - 2, (int) gx), j0 = Math.min(ny - 2, (int) gy);
        float s = gx - i0, t = gy - j0;
        int c = i0 + nx * j0;
        return (1 - s) * ((1 - t) * sd[c] + t * sd[c + nx]) + s * ((1 - t) * sd[c + 1] + t * sd[c + nx + 1]);
    }

    /** the way out of the nearest wall (away from it), a unit vector; 0, 0 where there's no telling */
    public void normal(float x, float y, float[] out) {
        float h = cell * 0.5f;
        float dx = distance(x + h, y) - distance(x - h, y), dy = distance(x, y + h) - distance(x, y - h);
        double len = Math.hypot(dx, dy);
        if (len < 1e-6 || Double.isNaN(len)) {
            out[0] = 0;
            out[1] = 0;
            return;
        }
        out[0] = (float) (dx / len);
        out[1] = (float) (dy / len);
    }

    /** cell (i, j)'s wall, for the canvas fluid (same grid) */
    boolean[] cells() {
        return solid;
    }
}
