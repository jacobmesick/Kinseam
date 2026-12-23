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
 * Graphics</i>, ch. 4 Level Set Geometry: here a chamfer distance on the grid, made sub-cell at
 * the wall's edge from how much of each cell the wall covers). Open space that can't reach the
 * canvas edge without crossing a wall is enclosed: inside a container. Built when the shapes
 * change, never for a still drawing.
 * <p>
 * Moving walls: built again after a wall moved (end(dt)), the map compares each cell's coverage
 * with the last build's. Where a wall's face moved, its speed into the water is the change in
 * coverage over the length of face nearby (a level set's speed: -d(phi)/dt / |grad phi|), so a
 * slow drift reads smoothly rather than a cell at a time. No Swing.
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
    /** which container each open cell is in (1, 2, ...); 0: a wall, or open to the canvas edge */
    private final int[] region;
    private final float[] sd;
    /** how much of each cell the walls cover, 0..1, this build and the last */
    private float[] cov, lastCov;
    /** the walls' velocity at cells near a moving face, px/s, and its speed into the water */
    private final float[] wu, wv, wn;
    /**
     * For the canvas fluid: how fast each wall face moves, px/s, at the border between a cell and
     * the next one right (fx) or down (fy), where one of the two is a wall and the other water;
     * + is right / down. Measured from that pair of cells alone, so each side of a thin line
     * gets its own face.
     */
    private final float[] fx, fy;
    private boolean moving;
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
        region = new int[nx * ny];
        sd = new float[nx * ny];
        java.util.Arrays.fill(sd, Float.MAX_VALUE);
        wu = new float[nx * ny];
        wv = new float[nx * ny];
        wn = new float[nx * ny];
        fx = new float[nx * ny];
        fy = new float[nx * ny];
    }

    /** a wall face moving more than this many cells between builds is a new wall, not a moving one */
    public static final float JUMP_CELLS = 1.5f;
    /** the fastest a wall is taken to move, px/s (a faster change is a new wall, not a moving one) */
    public static final float MAX_SPEED = 3000;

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
        // antialiased: each cell's grey is how much of it the walls cover (solid past half)
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.scale(1 / cell, 1 / cell);
        g.setColor(Color.WHITE);
    }

    /**
     * Start afresh on top of the still part: false when it is kept from the last build (the same
     * sig: nothing still changed), so only what moves is drawn on top; true when it must be drawn
     * again, then keepBase().
     */
    public boolean beginOver(long sig) {
        begin();
        if (basePx != null && sig == baseSig) {
            byte[] px = ((java.awt.image.DataBufferByte) img.getRaster().getDataBuffer()).getData();
            System.arraycopy(basePx, 0, px, 0, Math.min(px.length, basePx.length));
            return false;
        }
        baseSig = sig;
        basePx = null;
        return true;
    }

    /** what is drawn so far is the still part, kept for the next beginOver */
    public void keepBase() {
        if (img != null) {
            basePx = ((java.awt.image.DataBufferByte) img.getRaster().getDataBuffer()).getData().clone();
        }
    }

    private byte[] basePx;
    private long baseSig;

    /** a solid wall: the shape's inside (a sliver thinner than a cell still counts) */
    public void fill(Shape s) {
        if (g == null || s == null) {
            return;
        }
        fill(s, halfWidth(s));
    }

    /** a solid wall whose half thickness is known (a moving piece's: the same wherever it goes) */
    public void fill(Shape s, float half) {
        if (g == null || s == null) {
            return;
        }
        g.fill(s);
        // a thin filled shape (a ribbon stroke: its area is small for its outline) can be thinner than a
        // cell, and the grid would miss it: it is a wall line along itself instead, so it can't leak
        if (half < cell * 0.75f) {
            g.setStroke(new BasicStroke(cell * 1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(s);
        }
    }

    /** about half the shape's thickness: its area over its outline's length (a band w wide: w / 2) */
    static float halfWidth(Shape s) {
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

    /** finish a fresh map: the solid cells, the distances, the containers; no wall speed */
    public void end() {
        end(0);
    }

    /**
     * Finish, and work out how fast the walls moved since the last build, sinceLastSec ago (0 or
     * less: a fresh map, no speed).
     */
    public void end(double sinceLastSec) {
        if (g == null) {
            return;
        }
        g.dispose();
        g = null;
        byte[] px = ((java.awt.image.DataBufferByte) img.getRaster().getDataBuffer()).getData();
        boolean hadAny = any;
        lastCov = cov;
        cov = new float[solid.length];
        any = false;
        for (int c = 0; c < solid.length; c++) {
            cov[c] = (px[c] & 0xff) / 255f;
            solid[c] = cov[c] > 0.5f;
            any |= solid[c];
        }
        img = null;
        // signed distance: open cells to the nearest solid cell, solid cells to the nearest open
        // one, each less half a cell so the wall's edge (between the two) is 0
        float[] toSolid = chamfer(true), toOpen = chamfer(false);
        for (int c = 0; c < sd.length; c++) {
            sd[c] = solid[c] ? -(toOpen[c] - cell / 2) : toSolid[c] - cell / 2;
            // a cell the edge crosses: how much it covers says where in it the edge is
            if (cov[c] > 0.02f && cov[c] < 0.98f && Math.abs(sd[c]) <= cell * 0.51f) {
                sd[c] = (0.5f - cov[c]) * cell;
            }
        }
        speeds(hadAny && any && lastCov != null && sinceLastSec > 0 ? sinceLastSec : 0);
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
        // number the containers: each enclosed space a region of its own (for the fluid's water count)
        java.util.Arrays.fill(region, 0);
        int next = 0;
        for (int c0 = 0; c0 < solid.length; c0++) {
            if (!enclosed[c0] || region[c0] != 0) {
                continue;
            }
            next++;
            region[c0] = next;
            stack[top++] = c0;
            while (top > 0) {
                int c = stack[--top], i = c % nx, j = c / nx;
                int[] nb = {i > 0 ? c - 1 : -1, i < nx - 1 ? c + 1 : -1, j > 0 ? c - nx : -1, j < ny - 1 ? c + nx : -1};
                for (int e : nb) {
                    if (e >= 0 && enclosed[e] && region[e] == 0) {
                        region[e] = next;
                        stack[top++] = e;
                    }
                }
            }
        }
        builds++;
        buildMs = (System.nanoTime() - began) / 1e6;
    }

    /** how much cell (i, j) is covered, 0 off the grid */
    private static float at(float[] f, int i, int j, int nx, int ny) {
        return i < 0 || j < 0 || i >= nx || j >= ny ? 0 : f[i + nx * j];
    }

    /**
     * The length of wall face across the 3x3 cells round (i, j), cells: the coverage's steps across
     * the cell borders in and round them, each way (a straight face crossing r rows steps 1 in each).
     */
    private float faceLength(float[] f, int i, int j) {
        float lx = 0, ly = 0;
        for (int b = j - 1; b <= j + 1; b++) {
            for (int q = i - 2; q <= i + 1; q++) {
                lx += Math.abs(at(f, q + 1, b, nx, ny) - at(f, q, b, nx, ny));
            }
        }
        for (int q = i - 1; q <= i + 1; q++) {
            for (int b = j - 2; b <= j + 1; b++) {
                ly += Math.abs(at(f, q, b + 1, nx, ny) - at(f, q, b, nx, ny));
            }
        }
        return (float) Math.sqrt(lx * lx + ly * ly);
    }

    /**
     * The walls' speed at each cell near a face, from the change in coverage since the last build:
     * over the 3x3 cells round it, the area the walls gained over the length of their face there
     * is how far the face moved. Only where the last build had a face nearby too: a wall that
     * turned up from nowhere (a new stroke, an undo, a jump) is new, not moving. Then spread two
     * cells, so the cells of a thin moving line, and the water by it, carry its face's speed.
     */
    private void speeds(double dt) {
        java.util.Arrays.fill(wu, 0);
        java.util.Arrays.fill(wv, 0);
        java.util.Arrays.fill(wn, 0);
        moving = false;
        java.util.Arrays.fill(fx, 0);
        java.util.Arrays.fill(fy, 0);
        if (dt <= 0) {
            return;
        }
        boolean changed = false;
        for (int c = 0; c < cov.length && !changed; c++) {
            changed = cov[c] != lastCov[c];
        }
        if (!changed) {
            return;
        }
        float k = (float) (cell / dt);
        // the faces between water and wall: the pair's coverage gained is how far the face came on
        for (int j = 0; j < ny; j++) {
            for (int i = 0; i < nx; i++) {
                int c = i + nx * j;
                if (i < nx - 1 && solid[c] != solid[c + 1]) {
                    float g = faceGain(c, c + 1);
                    fx[c] = (solid[c] ? g : -g) * k;   // a wall on the left comes on rightwards
                }
                if (j < ny - 1 && solid[c] != solid[c + nx]) {
                    float g = faceGain(c, c + nx);
                    fy[c] = (solid[c] ? g : -g) * k;
                }
            }
        }
        boolean[] has = new boolean[cov.length];
        for (int j = 0; j < ny; j++) {
            for (int i = 0; i < nx; i++) {
                float gain = 0;
                for (int b = Math.max(0, j - 1); b <= Math.min(ny - 1, j + 1); b++) {
                    for (int q = Math.max(0, i - 1); q <= Math.min(nx - 1, i + 1); q++) {
                        int e = q + nx * b;
                        gain += cov[e] - lastCov[e];
                    }
                }
                if (Math.abs(gain) < 0.02f) {
                    continue;
                }
                float len = faceLength(cov, i, j), lenLast = faceLength(lastCov, i, j);
                if (len < 0.3f || lenLast < 0.3f) {
                    continue;
                }
                // the face's length now and then, so it is counted at its average place
                float vn = gain / ((len + lenLast) * 0.5f) * k;
                if (Math.abs(vn) > MAX_SPEED) {
                    continue;
                }
                // out of the wall: down the coverage (now and then together)
                float nxv = -(at(cov, i + 1, j, nx, ny) - at(cov, i - 1, j, nx, ny))
                        - (at(lastCov, i + 1, j, nx, ny) - at(lastCov, i - 1, j, nx, ny));
                float nyv = -(at(cov, i, j + 1, nx, ny) - at(cov, i, j - 1, nx, ny))
                        - (at(lastCov, i, j + 1, nx, ny) - at(lastCov, i, j - 1, nx, ny));
                float nl = (float) Math.sqrt(nxv * nxv + nyv * nyv);
                if (nl < 1e-4f) {
                    continue;
                }
                int c = i + nx * j;
                wn[c] = vn;
                wu[c] = vn * nxv / nl;
                wv[c] = vn * nyv / nl;
                has[c] = true;
                moving = true;
            }
        }
        for (int pass = 0; pass < 2 && moving; pass++) {
            boolean[] next = has.clone();
            for (int j = 0; j < ny; j++) {
                for (int i = 0; i < nx; i++) {
                    int c = i + nx * j;
                    if (has[c]) {
                        continue;
                    }
                    int best = -1;
                    int[] nb = {i > 0 ? c - 1 : -1, i < nx - 1 ? c + 1 : -1, j > 0 ? c - nx : -1, j < ny - 1 ? c + nx : -1};
                    for (int e : nb) {
                        if (e >= 0 && has[e] && (best < 0 || Math.abs(wn[e]) > Math.abs(wn[best]))) {
                            best = e;
                        }
                    }
                    if (best >= 0) {
                        wn[c] = wn[best];
                        wu[c] = wu[best];
                        wv[c] = wv[best];
                        next[c] = true;
                    }
                }
            }
            has = next;
        }
    }

    /** the walls stopped moving (nothing changed since the last build): no speed, same place */
    public void settle() {
        if (moving) {
            java.util.Arrays.fill(wu, 0);
            java.util.Arrays.fill(wv, 0);
            java.util.Arrays.fill(wn, 0);
            moving = false;
        }
    }

    /**
     * How many cells the face between cells a and b (one water, one wall) came on towards the
     * water: the coverage the pair gained. 0 for a jump beyond JUMP_CELLS: a new wall.
     */
    private float faceGain(int a, int b) {
        float g = cov[a] + cov[b] - lastCov[a] - lastCov[b];
        return Math.abs(g) <= JUMP_CELLS ? g : 0;
    }

    /** did a wall move between the last build and this one */
    public boolean moving() {
        return moving;
    }

    /** px/s that the nearest wall's face moves into the water here (negative: away); 0 away from moving walls */
    public float speed(float x, float y) {
        return moving ? lerp(wn, x, y) : 0;
    }

    /** the walls' velocity here, px/s (its speed along the way out of the wall); 0, 0 away from moving walls */
    public void velocity(float x, float y, float[] out) {
        out[0] = moving ? lerp(wu, x, y) : 0;
        out[1] = moving ? lerp(wv, x, y) : 0;
    }

    /** bilinear between cell middles */
    private float lerp(float[] f, float x, float y) {
        float gx = Math.max(0, Math.min(nx - 1, x / cell - 0.5f));
        float gy = Math.max(0, Math.min(ny - 1, y / cell - 0.5f));
        if (Float.isNaN(gx) || Float.isNaN(gy)) {
            return 0;
        }
        int i0 = Math.min(nx - 2, (int) gx), j0 = Math.min(ny - 2, (int) gy);
        float s = gx - i0, t = gy - j0;
        int c = i0 + nx * j0;
        return (1 - s) * ((1 - t) * f[c] + t * f[c + nx]) + s * ((1 - t) * f[c + 1] + t * f[c + nx + 1]);
    }

    /** the wall faces' speeds at the borders right of / below each cell, px/s, for the canvas fluid */
    float[] faceX() {
        return fx;
    }

    float[] faceY() {
        return fy;
    }

    /** the walls' velocity at each cell, px/s (same grid) */
    float[] cellU() {
        return wu;
    }

    float[] cellV() {
        return wv;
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

    /** each cell's container (0: none), for the canvas fluid (same grid) */
    int[] regions() {
        return region;
    }

    /** cell (i, j)'s wall, i + nx * j, for the canvas fluid and Pulse (same grid; do not change it) */
    public boolean[] cells() {
        return solid;
    }
}
