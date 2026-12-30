/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.BasicStroke;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.GeneralPath;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Random;
import javax.swing.ImageIcon;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

/**
 * Kinseam: Spin Shapes. Draw a stroke; when the pen lifts it takes one colour from a
 * Start-End gradient and starts spinning around a pivot (set with Set Pivot, or each
 * stroke's own centre) at a random speed between Min and Max. A brighter outline sits on
 * top. With Music on (Audio panel > This brush) the music drives the spin speed and the
 * outline's lightness and thickness.
 */
public class SpinShapes extends AlcModule implements AlcConstants {

    private final AlcMusic music = new AlcMusic(this).ownMotion();
    private final Random random = new Random();

    // settings
    private Color startColor = new Color(255, 0, 77);
    private Color endColor = new Color(0, 162, 255);
    private boolean rainbow = false;
    private boolean step = false;
    private float stepAt = 0;
    private int minSpin = 0, maxSpin = 120;     // degrees per second
    private boolean bothWays = true;
    private boolean ownCentre = false;
    private int lightness = 40;                  // outline: % of the way to white
    private int thickness = 3;                   // outline width, px
    private int straighten = 0;                  // 0 = as drawn .. 100 = straight runs at 0/45/90 degrees
    private int corner = 24;                     // how far the hand strays before a straight run turns
    private final List<float[]> raw = new ArrayList<float[]>();
    private boolean cut = false;                 // new strokes cut holes in the earlier ones
    private boolean cutOutline = true;           // show a cutter's outline
    private boolean settingPivot = false;
    private Point pivot;                         // null = centre of the canvas

    /** One finished stroke and its outline, spinning */
    private static final class Spinner {

        final List<AlcShape> fills = new ArrayList<AlcShape>();
        final List<GeneralPath> fillBase = new ArrayList<GeneralPath>();
        final List<AlcShape> lines = new ArrayList<AlcShape>();
        final List<GeneralPath> lineBase = new ArrayList<GeneralPath>();
        final Color colour;
        /** a cutter: invisible itself, it cuts holes in the strokes drawn before it */
        boolean cutter;
        int style;
        float strokeW;
        final List<GeneralPath> cur = new ArrayList<GeneralPath>();
        float px, py;
        /** the stroke's own centre and ripple seed, for the music's swell and ripple */
        float cx, cy, seed;
        double angle;
        final double speed;                      // degrees per second, signed

        Spinner(Color colour, double speed) {
            this.colour = colour;
            this.speed = speed;
        }
    }
    private final List<Spinner> spinners = new ArrayList<Spinner>();
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Spinner> undone = new AlcUndone<Spinner>() {

        @Override
        protected AlcShape anchor(Spinner s) {
            return s.fills.isEmpty() ? null : s.fills.get(0);
        }
    };
    private Timer timer;
    private long lastTick;
    private Point oldP;
    private AlcToolBarSubSection subToolBarSection;
    private AlcSubButton startButton, endButton, pivotButton;

    public SpinShapes() {
    }

    @Override
    protected void setup() {
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                // Freeze: the strokes stay where they are and stop spinning
                spinners.clear();
                undone.clear();
            }
        });
        createSubToolBarSection();
        canvas.addColourListener(new Runnable() {

            public void run() {
                followColours();
            }
        });
        followColours();
        toolBar.addSubToolBarSection(subToolBarSection);
        showPivot();
        timer = new AlcClockTimer(16, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                try {
                    tick();
                } catch (Throwable t) {
                    // never let the animation take the app down
                }
            }
        });
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
        showPivot();
    }

    @Override
    protected void deselect() {
        hidePivot();
    }

    // ------------------------------------------------------------ the pivot marker (on screen only, never in Spout)

    private AlcShape pivotMark;
    private boolean pivotHidden = java.util.prefs.Preferences.userRoot().node("org/alchemy/spinshapes").getBoolean("hidePivot", false);

    private void showPivot() {
        showPivot(false);
    }

    /** force: show it even when hidden (a quick flash after placing it) */
    private void showPivot(boolean force) {
        hidePivot();
        if (ownCentre || (pivotHidden && !force) || canvas == null) {
            return;
        }
        Point p = pivot();
        GeneralPath g = new GeneralPath();
        g.append(new java.awt.geom.Ellipse2D.Float(p.x - 9, p.y - 9, 18, 18), false);
        g.moveTo(p.x - 16, p.y);
        g.lineTo(p.x - 4, p.y);
        g.moveTo(p.x + 4, p.y);
        g.lineTo(p.x + 16, p.y);
        g.moveTo(p.x, p.y - 16);
        g.lineTo(p.x, p.y - 4);
        g.moveTo(p.x, p.y + 4);
        g.lineTo(p.x, p.y + 16);
        pivotMark = new AlcShape(g, new Color(221, 182, 92), 220, STYLE_STROKE, 2f);
        canvas.guideShapes.add(pivotMark);
        canvas.redraw();
    }

    private void hidePivot() {
        if (pivotMark != null && canvas != null) {
            canvas.guideShapes.remove(pivotMark);
            pivotMark = null;
            canvas.redraw();
        }
    }

    private void setPivot(Point p) {
        pivot = p;
        settingPivot = false;
        if (pivotButton != null) {
            pivotButton.setText(p == null ? "Set Pivot" : "Set Pivot (" + p.x + ", " + p.y + ")");
        }
        if (pivotHidden) {
            // hidden: flash it for a moment so you can see where it landed
            showPivot(true);
            Timer t = new Timer(1200, new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    showPivot();
                }
            });
            t.setRepeats(false);
            t.start();
        } else {
            showPivot();
        }
    }

    @Override
    protected void cleared() {
        undone.cleared(spinners);
        if (pivotMark != null) {
            // Clear also wipes the guides: put the pivot cross back
            pivotMark = null;
            javax.swing.SwingUtilities.invokeLater(new Runnable() {

                public void run() {
                    showPivot();
                }
            });
        }
    }

    // ------------------------------------------------------------ drawing

    @Override
    public void mousePressed(MouseEvent e) {
        Point p = e.getPoint();
        if (settingPivot) {
            setPivot(p);
            return;
        }
        AlcShape shape = new AlcShape(p);
        canvas.createShapes.add(shape);
        canvas.redraw();
        oldP = p;
        raw.clear();
        raw.add(new float[]{p.x, p.y});
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        if (oldP != null && canvas.hasCreateShapes()) {
            Point p = e.getPoint();
            raw.add(new float[]{p.x, p.y});
            if (straighten > 0) {
                canvas.getCurrentCreateShape().setPath(straightened());
            } else {
                canvas.getCurrentCreateShape().curveTo(p);
            }
            canvas.redraw();
            oldP = p;
        }
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        if (oldP == null) {
            return;
        }
        oldP = null;
        List<AlcShape> made = new ArrayList<AlcShape>(canvas.createShapes);
        made.addAll(canvas.affectShapes);
        canvas.commitShapes();
        if (made.isEmpty()) {
            return;
        }
        // the whole stroke takes one colour from the gradient
        Color c = pickColour();
        double speed = minSpin + random.nextDouble() * Math.max(0, maxSpin - minSpin);
        if (bothWays && random.nextBoolean()) {
            speed = -speed;
        }
        Spinner s = new Spinner(c, speed);
        s.cutter = cut;
        Rectangle box = null;
        for (AlcShape sh : made) {
            if (sh.getPath() == null) {
                continue;
            }
            sh.setColor(c);
            s.style = sh.getStyle();
            s.strokeW = Math.max(1f, sh.getLineWidth());
            if (s.cutter) {
                sh.setAlpha(0);   // the cutter itself is a hole, not paint
            }
            s.fills.add(sh);
            s.cur.add(sh.getPath());
            s.fillBase.add(new GeneralPath(sh.getPath()));
            Rectangle b = sh.getPath().getBounds();
            box = box == null ? b : box.union(b);
            // the brighter outline, on top
            AlcShape line = new AlcShape(new GeneralPath(sh.getPath()), outlineColour(c, lightness), canvas.getAlpha(), STYLE_STROKE, Math.max(0.5f, thickness));
            if (thickness <= 0) {
                line.setAlpha(0);
            }
            int at = canvas.shapes.indexOf(sh);
            canvas.shapes.add(at < 0 ? canvas.shapes.size() : at + 1, line);
            s.lines.add(line);
            s.lineBase.add(new GeneralPath(line.getPath()));
        }
        if (s.fills.isEmpty()) {
            return;
        }
        Rectangle sb = box == null ? new Rectangle(0, 0, 1, 1) : box;
        s.cx = (float) sb.getCenterX();
        s.cy = (float) sb.getCenterY();
        s.seed = random.nextFloat() * 6.283f;
        if (ownCentre || box == null) {
            Rectangle b = box == null ? new Rectangle(0, 0, 1, 1) : box;
            s.px = (float) b.getCenterX();
            s.py = (float) b.getCenterY();
        } else {
            Point pv = pivot();
            s.px = pv.x;
            s.py = pv.y;
        }
        spinners.add(s);
        if (!timer.isRunning()) {
            lastTick = AlcTime.ms();
            timer.start();
        }
        canvas.redraw();
    }

    // ------------------------------------------------------------ straighten

    /** The hand line blended toward straight runs at 0/45/90 degrees by the Straighten amount */
    private GeneralPath straightened() {
        List<float[]> pts = resample(raw, 3f);
        GeneralPath out = new GeneralPath();
        if (pts.size() < 2) {
            float[] a = raw.get(0);
            out.moveTo(a[0], a[1]);
            return out;
        }
        List<float[]> runs = octilinear(pts, corner);
        float k = straighten / 100f;
        float[] lenA = lengths(pts), lenB = lengths(runs);
        float totA = lenA[lenA.length - 1], totB = lenB[lenB.length - 1];
        int j = 0;
        for (int i = 0; i < pts.size(); i++) {
            float[] a = pts.get(i);
            // the point the same share of the way along the straight runs
            float want = totA <= 0 ? 0 : lenA[i] / totA * totB;
            while (j < runs.size() - 2 && lenB[j + 1] < want) {
                j++;
            }
            float[] b0 = runs.get(j), b1 = runs.get(Math.min(j + 1, runs.size() - 1));
            float seg = lenB[Math.min(j + 1, runs.size() - 1)] - lenB[j];
            float u = seg <= 0 ? 0 : Math.max(0, Math.min(1, (want - lenB[j]) / seg));
            float bx = b0[0] + (b1[0] - b0[0]) * u, by = b0[1] + (b1[1] - b0[1]) * u;
            float x = a[0] + (bx - a[0]) * k, y = a[1] + (by - a[1]) * k;
            if (i == 0) {
                out.moveTo(x, y);
            } else {
                out.lineTo(x, y);
            }
        }
        return out;
    }

    private static float[] lengths(List<float[]> pts) {
        float[] l = new float[pts.size()];
        for (int i = 1; i < pts.size(); i++) {
            float[] a = pts.get(i - 1), b = pts.get(i);
            l[i] = l[i - 1] + (float) Math.hypot(b[0] - a[0], b[1] - a[1]);
        }
        return l;
    }

    /** Evenly spaced points along the hand line */
    private static List<float[]> resample(List<float[]> in, float step) {
        List<float[]> out = new ArrayList<float[]>();
        float[] prev = in.get(0);
        out.add(prev);
        float carry = 0;
        for (int i = 1; i < in.size(); i++) {
            float[] b = in.get(i);
            float dx = b[0] - prev[0], dy = b[1] - prev[1];
            float d = (float) Math.hypot(dx, dy);
            float t = step - carry;
            while (t <= d) {
                out.add(new float[]{prev[0] + dx * t / d, prev[1] + dy * t / d});
                t += step;
            }
            carry = d - (t - step);
            prev = b;
        }
        float[] last = in.get(in.size() - 1);
        float[] o = out.get(out.size() - 1);
        if (o[0] != last[0] || o[1] != last[1]) {
            out.add(last);
        }
        return out;
    }

    private static final double[][] DIRS = new double[8][];

    static {
        for (int d = 0; d < 8; d++) {
            double a = d * Math.PI / 4;
            DIRS[d] = new double[]{Math.cos(a), Math.sin(a)};
        }
    }

    private static int dirOf(double dx, double dy) {
        int d = (int) Math.round(Math.atan2(dy, dx) / (Math.PI / 4));
        return ((d % 8) + 8) % 8;
    }

    /**
     * The hand line as straight runs at 0/45/90 degrees. A run turns when the hand strays more
     * than snap to the side, or doubles back (like the arms of an E) by more than a third of it.
     */
    private static List<float[]> octilinear(List<float[]> pts, float snap) {
        List<float[]> out = new ArrayList<float[]>();
        float[] anchor = pts.get(0);
        out.add(anchor);
        int dir = -1;
        double far = 0;                                   // furthest the hand got along this run
        float minRun = Math.max(3, snap * 0.3f);
        float back = Math.max(4, snap / 3f);
        for (int i = 1; i < pts.size(); i++) {
            float[] p = pts.get(i);
            double vx = p[0] - anchor[0], vy = p[1] - anchor[1];
            if (dir < 0) {
                if (Math.hypot(vx, vy) >= minRun) {
                    dir = dirOf(vx, vy);
                    far = 0;
                }
                continue;
            }
            double along = vx * DIRS[dir][0] + vy * DIRS[dir][1];
            double side = Math.abs(vx * DIRS[dir][1] - vy * DIRS[dir][0]);
            far = Math.max(far, along);
            boolean strayed = side > snap;
            boolean doubledBack = along < far - back;
            if (strayed || doubledBack) {
                // end this run at the furthest point reached, then head toward the hand
                float[] c = new float[]{(float) (anchor[0] + DIRS[dir][0] * far), (float) (anchor[1] + DIRS[dir][1] * far)};
                if (far > 0.5) {
                    out.add(c);
                    anchor = c;
                }
                double nx = p[0] - anchor[0], ny = p[1] - anchor[1];
                dir = Math.hypot(nx, ny) < 0.5 ? (dir + 4) % 8 : dirOf(nx, ny);
                far = Math.max(0, nx * DIRS[dir][0] + ny * DIRS[dir][1]);
            }
        }
        float[] p = pts.get(pts.size() - 1);
        if (dir < 0) {
            dir = dirOf(p[0] - anchor[0], p[1] - anchor[1]);
        }
        double along = Math.max(0, (p[0] - anchor[0]) * DIRS[dir][0] + (p[1] - anchor[1]) * DIRS[dir][1]);
        out.add(new float[]{(float) (anchor[0] + DIRS[dir][0] * along), (float) (anchor[1] + DIRS[dir][1] * along)});
        if (out.size() < 2) {
            out.add(p);
        }
        return out;
    }

    private Point pivot() {
        if (pivot != null) {
            return pivot;
        }
        return new Point(canvas.getWidth() / 2, canvas.getHeight() / 2);
    }

    // ------------------------------------------------------------ colour

    private Color pickColour() {
        float t;
        if (step) {
            t = stepAt;
            stepAt += 0.125f;
            if (stepAt > 1.0001f) {
                stepAt = 0;
            }
        } else {
            t = random.nextFloat();
        }
        return gradient(t);
    }

    private Color gradient(float t) {
        if (rainbow) {
            float[] a = Color.RGBtoHSB(startColor.getRed(), startColor.getGreen(), startColor.getBlue(), null);
            float[] b = Color.RGBtoHSB(endColor.getRed(), endColor.getGreen(), endColor.getBlue(), null);
            float h = a[0] + (b[0] - a[0]) * t;
            return Color.getHSBColor((h % 1f + 1f) % 1f, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t);
        }
        return new Color(
                Math.round(startColor.getRed() + (endColor.getRed() - startColor.getRed()) * t),
                Math.round(startColor.getGreen() + (endColor.getGreen() - startColor.getGreen()) * t),
                Math.round(startColor.getBlue() + (endColor.getBlue() - startColor.getBlue()) * t));
    }

    /** The colour moved a percentage of the way to white */
    private static Color outlineColour(Color c, float pct) {
        float k = Math.max(0, Math.min(100, pct)) / 100f;
        return new Color(
                Math.round(c.getRed() + (255 - c.getRed()) * k),
                Math.round(c.getGreen() + (255 - c.getGreen()) * k),
                Math.round(c.getBlue() + (255 - c.getBlue()) * k));
    }

    // ------------------------------------------------------------ spinning

    private void tick() {
        long now = AlcTime.ms();
        double dt = Math.min(0.1, (now - lastTick) / 1000.0);
        lastTick = now;
        if (undone.none(spinners)) {
            if (!undone.isEmpty()) {
                return;   // an Undo can still bring some back: keep looking
            }
            timer.stop();
            return;
        }
        // forget strokes that were undone or cleared
        IdentityHashMap<AlcShape, Boolean> on = new IdentityHashMap<AlcShape, Boolean>(canvas.shapes.size() * 2 + 16);
        for (AlcShape s : canvas.shapes) {
            on.put(s, Boolean.TRUE);
        }
        for (int i = spinners.size() - 1; i >= 0; i--) {
            if (!on.containsKey(spinners.get(i).fills.get(0))) {
                undone.keep(spinners.remove(i));
            }
        }
        // the music: React blends from a steady spin (0) to one driven by the music (100)
        // The music: React blends from a steady spin (0) to one the music drives (100).
        // e = how hard the music hits right now: the listened band, or a hit's flash, whichever is bigger.
        // Quiet: the strokes stop (at React 100). Each hit: a burst up to ~5x the speed, a bright flash
        // and a thicker outline.
        float r = music.amount();
        float e = Math.max(music.drive(), music.kickPulse());
        double speedFactor = 1 + r * ((5.0 * e) - 1);   // React 100 and silence: still
        float light = Math.min(100f, lightness + r * e * 100f);
        float width = thickness * (1 + r * e * 3f) + r * e * 6f;
        music.frame();   // this frame's swell and ripple (the jump and bump)
        for (Spinner s : spinners) {
            s.angle += s.speed * dt * speedFactor;
            AffineTransform t = AffineTransform.getRotateInstance(Math.toRadians(s.angle), s.px, s.py);
            Color oc = outlineColour(s.colour, light);
            for (int i = 0; i < s.fills.size(); i++) {
                GeneralPath p = music.dance(s.fillBase.get(i), s.cx, s.cy, s.seed);
                p.transform(t);
                s.cur.set(i, p);
                AlcShape fill = s.fills.get(i);
                fill.setPath(p);
                if (!s.cutter && fill.getStyle() != s.style) {
                    fill.setStyle(s.style);   // not cut this frame: back to how it was drawn
                }
                if (i < s.lines.size()) {
                    AlcShape line = s.lines.get(i);
                    line.setPath(new GeneralPath(p));
                    line.setColor(oc);
                    line.setLineWidth(Math.max(0.5f, width));
                    boolean show = thickness > 0 && (!s.cutter || cutOutline);
                    line.setAlpha(show ? canvas.getAlpha() : 0);
                }
            }
        }
        cutHoles();
        canvas.requestRedraw();
    }

    /** Each cutter cuts its current shape out of every stroke drawn before it, this frame */
    private void cutHoles() {
        int n = spinners.size();
        Area[] cutArea = null;
        Rectangle[] cutBox = null;
        for (int ci = 0; ci < n; ci++) {
            Spinner c = spinners.get(ci);
            if (!c.cutter) {
                continue;
            }
            if (cutArea == null) {
                cutArea = new Area[n];
                cutBox = new Rectangle[n];
            }
            Area a = new Area();
            for (GeneralPath p : c.cur) {
                a.add(areaOf(p, c.style, c.strokeW));
            }
            cutArea[ci] = a;
            cutBox[ci] = a.getBounds();
        }
        if (cutArea == null) {
            return;
        }
        for (int vi = 0; vi < n; vi++) {
            Spinner v = spinners.get(vi);
            if (v.cutter) {
                continue;
            }
            for (int i = 0; i < v.cur.size(); i++) {
                GeneralPath p = v.cur.get(i);
                Rectangle vb = p.getBounds();
                if (v.style == STYLE_STROKE) {
                    vb.grow((int) v.strokeW, (int) v.strokeW);
                }
                Area a = null;
                for (int ci = vi + 1; ci < n; ci++) {
                    if (cutArea[ci] == null || !cutBox[ci].intersects(vb)) {
                        continue;
                    }
                    if (a == null) {
                        a = areaOf(p, v.style, v.strokeW);
                    }
                    a.subtract(cutArea[ci]);
                }
                if (a == null) {
                    continue;   // no cutter touches it
                }
                GeneralPath gp = new GeneralPath(a);
                AlcShape fill = v.fills.get(i);
                fill.setPath(gp);
                fill.setStyle(STYLE_FILL);   // a cut line becomes the filled shape of the line
                if (i < v.lines.size()) {
                    v.lines.get(i).setPath(edges(a));
                }
            }
        }
    }

    private static long key(float x, float y) {
        return (((long) Math.round(x * 64)) << 32) ^ (Math.round(y * 64) & 0xffffffffL);
    }

    private static String edgeKey(float x0, float y0, float x1, float y1) {
        long a = key(x0, y0), b = key(x1, y1);
        return a < b ? a + ":" + b : b + ":" + a;
    }

    /**
     * The outline of a cut shape. Java splits a cut area into pieces that share edges; drawing
     * every piece's outline would leave stripes across the shape, so edges that two pieces
     * share are left out and only the real edges are drawn.
     */
    private static GeneralPath edges(Area a) {
        List<float[]> segs = new ArrayList<float[]>();
        java.util.HashMap<String, Integer> count = new java.util.HashMap<String, Integer>();
        float[] c = new float[6];
        float sx = 0, sy = 0, lx = 0, ly = 0;
        for (java.awt.geom.PathIterator it = a.getPathIterator(null, 0.5); !it.isDone(); it.next()) {
            int t = it.currentSegment(c);
            if (t == java.awt.geom.PathIterator.SEG_MOVETO) {
                sx = lx = c[0];
                sy = ly = c[1];
            } else {
                float x = t == java.awt.geom.PathIterator.SEG_CLOSE ? sx : c[0];
                float y = t == java.awt.geom.PathIterator.SEG_CLOSE ? sy : c[1];
                if (x != lx || y != ly) {
                    segs.add(new float[]{lx, ly, x, y});
                    String k = edgeKey(lx, ly, x, y);
                    Integer n = count.get(k);
                    count.put(k, n == null ? 1 : n + 1);
                }
                lx = x;
                ly = y;
            }
        }
        GeneralPath out = new GeneralPath();
        float px = Float.NaN, py = Float.NaN;
        for (float[] sg : segs) {
            if (count.get(edgeKey(sg[0], sg[1], sg[2], sg[3])) > 1) {
                px = Float.NaN;
                continue;
            }
            if (sg[0] != px || sg[1] != py) {
                out.moveTo(sg[0], sg[1]);
            }
            out.lineTo(sg[2], sg[3]);
            px = sg[2];
            py = sg[3];
        }
        return out;
    }

    /** The area a stroke covers: its inside if filled, the line itself if a line */
    private static Area areaOf(GeneralPath p, int style, float width) {
        if (style == STYLE_STROKE) {
            return new Area(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND).createStrokedShape(p));
        }
        return new Area(p);
    }

    // ------------------------------------------------------------ settings

    private ImageIcon swatch(Color c) {
        BufferedImage img = new BufferedImage(14, 14, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(c);
        g.fillRect(0, 0, 14, 14);
        g.setColor(Color.DARK_GRAY);
        g.drawRect(0, 0, 13, 13);
        g.dispose();
        return new ImageIcon(img);
    }

    private static Color opaque(Color c) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue());
    }

    /** Kinseam: Start is the colour square, End is the second colour beside it (W swaps them) */
    private void followColours() {
        Color s = canvas.getColor(), e = canvas.getSecondColor();
        s = new Color(s.getRed(), s.getGreen(), s.getBlue());
        e = new Color(e.getRed(), e.getGreen(), e.getBlue());
        if (s.equals(startColor) && e.equals(endColor)) {
            return;
        }
        startColor = s;
        endColor = e;
        if (startButton != null) {
            startButton.setIcon(swatch(startColor));
            endButton.setIcon(swatch(endColor));
        }
        
    }

    private void chooseColour(final boolean start) {
        Color c = javax.swing.JColorChooser.showDialog(null, start ? "Start colour (the colour square)" : "End colour (the second colour)",
                start ? startColor : endColor);
        if (c == null) {
            return;
        }
        if (start) {
            canvas.setColor(c);
            canvas.refreshColorButtonRelay();
        } else {
            canvas.setSecondColor(c);
        }
    }

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);

        startButton = new AlcSubButton("Start", null);
        startButton.setIcon(swatch(startColor));
        startButton.setToolTipText("Start: your colour square - click to choose it");
        startButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                chooseColour(true);
            }
        });
        subToolBarSection.add(startButton);

        endButton = new AlcSubButton("End", null);
        endButton.setIcon(swatch(endColor));
        endButton.setToolTipText("End: the second colour beside the colour square (W swaps) - click to choose it");
        endButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                chooseColour(false);
            }
        });
        subToolBarSection.add(endButton);

        final AlcSubToggleButton rainbowButton = new AlcSubToggleButton("Rainbow", null);
        rainbowButton.setToolTipText("Off: blend straight between the colours. On: travel around the colour wheel");
        rainbowButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                rainbow = rainbowButton.isSelected();
            }
        });
        subToolBarSection.add(rainbowButton);

        final AlcSubToggleButton stepButton = new AlcSubToggleButton("Step", null);
        stepButton.setToolTipText("Off: each stroke takes a random colour from the gradient. On: strokes step along it in order");
        stepButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                step = stepButton.isSelected();
                stepAt = 0;
            }
        });
        subToolBarSection.add(stepButton);

        final AlcSubSlider straightSlider = new AlcSubSlider("Straighten", 0, 100, straighten);
        straightSlider.setToolTipText("0: your line as drawn. 100: straight runs at 0, 45 and 90 degrees with crisp corners. In between: a blend");
        straightSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                straighten = straightSlider.getValue();
            }
        });
        subToolBarSection.add(straightSlider);

        final AlcSubSlider cornerSlider = new AlcSubSlider("Corner", 6, 100, corner);
        cornerSlider.setToolTipText("How far your hand strays before a straight run turns: low = many short runs, high = long clean runs");
        cornerSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                corner = cornerSlider.getValue();
            }
        });
        subToolBarSection.add(cornerSlider);

        final AlcSubToggleButton cutButton = new AlcSubToggleButton("Cut", null);
        cutButton.setToolTipText("On: each new stroke becomes a cutter - when you lift the pen it cuts its shape out of the strokes drawn before it, and the holes spin and dance with it");
        cutButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                cut = cutButton.isSelected();
            }
        });
        subToolBarSection.add(cutButton);

        final AlcSubToggleButton cutLineButton = new AlcSubToggleButton("Cut Outline", null);
        cutLineButton.setSelected(cutOutline);
        cutLineButton.setToolTipText("Show the cutters' bright outlines (off: just the holes)");
        cutLineButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                cutOutline = cutLineButton.isSelected();
            }
        });
        subToolBarSection.add(cutLineButton);

        final AlcSubSlider minSlider = new AlcSubSlider("Min Spin", 0, 360, minSpin);
        final AlcSubSlider maxSlider = new AlcSubSlider("Max Spin", 0, 720, maxSpin);
        minSlider.setToolTipText("The slowest a stroke spins (degrees per second)");
        maxSlider.setToolTipText("The fastest a stroke spins (degrees per second)");
        minSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                minSpin = minSlider.getValue();
                if (maxSpin < minSpin) {
                    maxSpin = minSpin;
                    maxSlider.setValue(minSpin);
                }
            }
        });
        maxSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                maxSpin = maxSlider.getValue();
                if (minSpin > maxSpin) {
                    minSpin = maxSpin;
                    minSlider.setValue(maxSpin);
                }
            }
        });
        subToolBarSection.add(minSlider);
        subToolBarSection.add(maxSlider);

        final AlcSubToggleButton bothButton = new AlcSubToggleButton("Both Ways", null);
        bothButton.setSelected(bothWays);
        bothButton.setToolTipText("On: strokes spin either way at random. Off: all clockwise");
        bothButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                bothWays = bothButton.isSelected();
            }
        });
        subToolBarSection.add(bothButton);

        pivotButton = new AlcSubButton("Set Pivot", null);
        pivotButton.setToolTipText("Press, then click on the canvas: the strokes you draw next spin around that point (the gold cross; it only shows on screen, not in Spout)");
        pivotButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                settingPivot = true;
                pivotButton.setText("Click the pivot...");
            }
        });
        subToolBarSection.add(pivotButton);

        AlcSubButton centreButton = new AlcSubButton("Centre Pivot", null);
        centreButton.setToolTipText("Put the pivot back in the middle of the canvas");
        centreButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                setPivot(null);
            }
        });
        subToolBarSection.add(centreButton);

        final AlcSubToggleButton hideButton = new AlcSubToggleButton("Hide Pivot", null);
        hideButton.setSelected(pivotHidden);
        hideButton.setToolTipText("Hide the gold pivot cross (when you set a new pivot it flashes for a moment so you can see where it landed)");
        hideButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                pivotHidden = hideButton.isSelected();
                java.util.prefs.Preferences.userRoot().node("org/alchemy/spinshapes").putBoolean("hidePivot", pivotHidden);
                showPivot();
            }
        });
        subToolBarSection.add(hideButton);

        final AlcSubToggleButton ownButton = new AlcSubToggleButton("Own Centre", null);
        ownButton.setToolTipText("On: each stroke spins around its own centre instead of the pivot");
        ownButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                ownCentre = ownButton.isSelected();
                showPivot();
            }
        });
        subToolBarSection.add(ownButton);

        final AlcSubSlider lightSlider = new AlcSubSlider("Outline Light", 0, 100, lightness);
        lightSlider.setToolTipText("How much brighter the outline is than the stroke (the music adds more)");
        lightSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                lightness = lightSlider.getValue();
            }
        });
        subToolBarSection.add(lightSlider);

        final AlcSubSlider widthSlider = new AlcSubSlider("Outline Width", 0, 20, thickness);
        widthSlider.setToolTipText("The outline's thickness - 0 for none (the music makes it thicker)");
        widthSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                thickness = widthSlider.getValue();
            }
        });
        subToolBarSection.add(widthSlider);

        music.addTo(subToolBarSection);
    }
}
