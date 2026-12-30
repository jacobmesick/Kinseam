/*
 * Inchworm - a module for Kinseam
 *
 * Draw a line or a shape and evenly spaced copies of it sit beside it, like
 * ripples (a line gets parallel lines on one side, a shape gets rings around it).
 * On the beat the copies roll out from the stroke's edge and pull back again,
 * stretching and bunching like an inchworm.
 *   Copies    - how many copies
 *   Gap       - the space between them
 *   Direction - Out: away from the stroke (around a shape / the left of a line)
 *               In: into the shape (the right of a line)   Both: both sides
 *   Motion    - Roll: a wave rolls out from the stroke to the last copy
 *               Inchworm: the far copy reaches out first and the rest catch up
 *               Breathe: all the copies expand and contract together
 *   On        - Hits (detected kicks) or the tempo clock: 1/1 (a bar) .. 1/16
 *   Reach     - how far a beat pushes the copies
 *   Stagger   - how far behind each other the copies move
 *   Level     - the copies also spread with the loudness
 *   Rest      - how far apart outline copies sit between beats (0: tucked into the stroke)
 * Outlines: every copy is an outline (thinner with Thin). Solid fills (the toolbar's
 * Style): the fill rolls out in fainter layers on the beat and contracts back to the
 * main shape.
 * Colours use your two colours, Start (the colour square) and End (the second colour):
 *   Solid  - the stroke colour
 *   Steps  - the stroke is Start, the last copy is End, the copies between step evenly
 *            (e.g. green stroke, 3 in-between shades, blue 4th copy)
 *   Along  - every line and shape blends Start to End across itself (Angle sets the
 *            direction for shapes; lines blend from where you started to where you ended)
 *   Both   - Along, with each copy's blend shifted a step, so the colours ripple outward
 * Rainbow travels round the colour wheel instead of blending straight.
 *
 * Audio and the tempo clock come from Kinseam's shared engine (Audio panel). The
 * shared Reactions, Freeze, MIDI learn and Spout work as with every other brush.
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import javax.swing.ImageIcon;
import javax.swing.Timer;
import org.alchemy.core.*;

public class Inchworm extends AlcModule implements AlcConstants {

    // ------------------------------------------------------------ Settings
    private int copies = 3;            // copies beside the stroke
    private int gap = 16;              // px between copies
    private int direction = 0;         // OUT, IN, BOTH
    static final String[] DIRECTIONS = {"Out", "In", "Both"};
    private static final int OUT = 0, IN = 1, BOTH = 2;
    private int motion = 0;            // ROLL, WORM, BREATHE
    static final String[] MOTIONS = {"Roll", "Inchworm", "Breathe"};
    private static final int ROLL = 0, WORM = 1, BREATHE = 2;
    private int division = 0;          // index into AlcAudioClock.DIVISIONS (0: on detected kicks)
    private int reach = 60;            // how far a beat pushes, 0..100
    private int stagger = 50;          // lag between copies, 0..100
    private int levelAmount = 20;      // spread with loudness, 0..100
    private int rest = 100;            // outline copies' gap between beats, % of Gap
    private int thin = 50;             // outline copies' width, % of the stroke's
    private int fade = 40;             // copies fainter outward, 0..100
    private boolean showMain = true;   // draw the stroke itself
    private int colours = 1;           // SOLID, STEPS, ALONG, BOTH_COLOURS
    static final String[] COLOURS = {"Solid", "Steps", "Along", "Both"};
    private static final int SOLID = 0, STEPS = 1, ALONG = 2, BOTH_COLOURS = 3;
    private int angle = 90;            // gradient direction across shapes, degrees (90: top to bottom)
    private boolean rainbow = false;
    private Color startColor = new Color(255, 0, 0);
    private Color endColor = new Color(0, 60, 255);

    // ------------------------------------------------------------ Strokes
    private static final float STEP = 4f;   // resampling, px

    private static class Stroke {
        float[] xs, ys;                // resampled path
        float[] tx, ty;                // prefix sums of unit tangents (for smoothed normals)
        boolean closed;
        float cx, cy, inCap, minR;     // centre, how far copies can go into a shape, nearest edge to the centre
        int style;
        float lineWidth;
        Color base;
        Color start, end;              // its own Start/End, kept when the colours change later
        boolean rainbow;
        int colours;
        int baseAlpha;
        AlcShape main;
        AlcShape[] echoes;             // copy k has side sides[k] and number nums[k] (1 = nearest)
        int[] sides, nums;
        int copies;                    // copies per side when drawn
        long pulse = -1, prevPulse = -1;
        double pulseMs = 400;
        float shown = 0;               // smoothed level spread
    }
    private final List<Stroke> strokes = new ArrayList<Stroke>();
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Stroke> undone = new AlcUndone<Stroke>() {

        @Override
        protected AlcShape anchor(Stroke s) {
            return s.main;
        }
    };
    private final List<Point2D.Float> drawing = new ArrayList<Point2D.Float>();
    private AlcShape preview;

    private int lastKick = 0;
    private final long[] lastTick = {Long.MAX_VALUE};

    // ----------------------------------------------------------------- UI
    private AlcToolBarSubSection subToolBarSection;
    private AlcSubButton startButton, endButton;
    private Timer animator;

    public Inchworm() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        canvas.addColourListener(new Runnable() {

            public void run() {
                followColours();
            }
        });
        followColours();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastKick = audio.getKickCount();
        // Freeze (Enter / MIDI / toolbar): the strokes keep their look and stop moving
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                strokes.clear();
                undone.clear();
            }
        });
        animator = new AlcClockTimer(33, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                animate();
            }
        });
        animator.start();
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
        // keeps moving while other brushes are used
    }

    @Override
    protected void cleared() {
        undone.cleared(strokes);
    }

    // ------------------------------------------------------------ Toolbar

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

    /** Start is the colour square, End is the second colour beside it (W swaps them) */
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

    private AlcSubComboBox combo(String name, String tip, String[] items, int selected, final AlcSubControls.Setter setter) {
        final AlcSubComboBox box = new AlcSubComboBox(name);
        for (String n : items) {
            box.addItem(n);
        }
        box.setSelectedIndex(selected);
        box.setToolTipText(tip);
        box.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                setter.set(Math.max(0, box.getSelectedIndex()));
            }
        });
        return box;
    }

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);

        subToolBarSection.add(AlcSubControls.slider("Copies", "How many copies sit beside the stroke", 1, 12, copies, new AlcSubControls.Setter() {

            public void set(int v) {
                copies = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Gap", "Space between the copies", 3, 80, gap, new AlcSubControls.Setter() {

            public void set(int v) {
                gap = v;
            }
        }));
        subToolBarSection.add(combo("Direction", "Out: away from the stroke (around a shape, the left side of a line). In: into the shape (the right side of a line). Both: both sides",
                DIRECTIONS, direction, new AlcSubControls.Setter() {

            public void set(int v) {
                direction = v;
            }
        }));
        subToolBarSection.add(combo("Motion", "Roll: a wave rolls out from the stroke. Inchworm: the far copy reaches out first and the rest catch up. Breathe: all expand and contract together",
                MOTIONS, motion, new AlcSubControls.Setter() {

            public void set(int v) {
                motion = v;
            }
        }));
        subToolBarSection.add(combo("On", "When the copies roll out: Hits (each detected kick) or on the tempo clock - 1/1 a bar, 1/4 a beat, 1/16 a sixteenth",
                AlcAudioClock.DIVISIONS, division, new AlcSubControls.Setter() {

            public void set(int v) {
                division = v;
                lastTick[0] = Long.MAX_VALUE;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Reach", "How far a beat pushes the copies out", 0, 100, reach, new AlcSubControls.Setter() {

            public void set(int v) {
                reach = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Stagger", "How far behind each other the copies move (0: all at once)", 0, 100, stagger, new AlcSubControls.Setter() {

            public void set(int v) {
                stagger = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Level", "The copies also spread with the loudness", 0, 100, levelAmount, new AlcSubControls.Setter() {

            public void set(int v) {
                levelAmount = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Rest", "How far apart outline copies sit between beats, % of Gap (0: tucked into the stroke). Solid fills always contract back to the shape", 0, 100, rest, new AlcSubControls.Setter() {

            public void set(int v) {
                rest = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Thin", "Width of the outline copies, % of the stroke's line width", 10, 100, thin, new AlcSubControls.Setter() {

            public void set(int v) {
                thin = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Fade", "Copies get fainter the further out they are", 0, 100, fade, new AlcSubControls.Setter() {

            public void set(int v) {
                fade = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.toggle("Main", "Draw the stroke itself (off: only the copies)", showMain, new AlcSubControls.Setter() {

            public void set(int v) {
                showMain = v == 1;
            }
        }));
        subToolBarSection.add(combo("Colours", "Using Start (the colour square) and End (the second colour). Solid: the stroke colour. Steps: the stroke is Start, the last copy is End, the copies between step evenly. Along: every line and shape blends Start to End. Both: Along, shifted a step per copy",
                COLOURS, colours, new AlcSubControls.Setter() {

            public void set(int v) {
                colours = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Angle", "Direction of the Start-to-End blend across shapes (lines blend from where you started to where you ended)", 0, 360, angle, new AlcSubControls.Setter() {

            public void set(int v) {
                angle = v;
            }
        }));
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
        subToolBarSection.add(AlcSubControls.toggle("Rainbow", "Steps and Both travel around the colour wheel instead of blending straight (Along always blends straight)", rainbow, new AlcSubControls.Setter() {

            public void set(int v) {
                rainbow = v == 1;
            }
        }));
    }

    // ------------------------------------------------------------ Drawing

    @Override
    public void mousePressed(MouseEvent e) {
        drawing.clear();
        drawing.add(new Point2D.Float(e.getX(), e.getY()));
        preview = new AlcShape(new Point2D.Float(e.getX(), e.getY()));
        preview.setStyle(STYLE_STROKE);
        preview.setLineWidth(1);
        preview.setAlpha(90);
        canvas.guideShapes.add(preview);
        canvas.redraw();
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        Point2D.Float p = new Point2D.Float(e.getX(), e.getY());
        if (p.distance(drawing.get(drawing.size() - 1)) >= 2) {
            drawing.add(p);
            if (preview != null) {
                preview.curveTo(p);
            }
            canvas.redraw();
        }
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        if (preview != null) {
            canvas.guideShapes.remove(preview);
            preview = null;
        }
        Stroke s = buildStroke(drawing);
        drawing.clear();
        if (s == null) {
            canvas.redraw();
            return;
        }
        strokes.add(s);
        // outward copies behind the stroke (outermost first), inward ones on top of it (nearest first),
        // so solid fills layer up like a glow either way
        for (int k = s.echoes.length - 1; k >= 0; k--) {
            if (s.sides[k] > 0) {
                canvas.shapes.add(s.echoes[k]);
            }
        }
        canvas.shapes.add(s.main);
        for (int k = 0; k < s.echoes.length; k++) {
            if (s.sides[k] < 0) {
                canvas.shapes.add(s.echoes[k]);
            }
        }
        updateStroke(s, AlcTime.ms(), 0);
        canvas.requestRedraw();
    }

    private Stroke buildStroke(List<Point2D.Float> raw) {
        if (raw.size() < 2) {
            return null;
        }
        float len = 0;
        for (int i = 1; i < raw.size(); i++) {
            len += raw.get(i).distance(raw.get(i - 1));
        }
        if (len < 12) {
            return null;
        }
        // a stroke that ends near where it started is a shape
        Point2D.Float a = raw.get(0), b = raw.get(raw.size() - 1);
        boolean closed = a.distance(b) < Math.max(24, len * 0.12f) && len > 60;
        List<Point2D.Float> pts = new ArrayList<Point2D.Float>(raw);
        if (closed) {
            pts.add(new Point2D.Float(a.x, a.y));
        }
        pts = AlcStrokeRecorder.resample(pts, STEP);
        if (closed && pts.size() > 2 && pts.get(0).distance(pts.get(pts.size() - 1)) < STEP * 0.6f) {
            pts.remove(pts.size() - 1);   // the loop closes itself
        }
        int n = pts.size();
        if (n < 3) {
            return null;
        }
        Stroke s = new Stroke();
        s.closed = closed;
        s.xs = new float[n];
        s.ys = new float[n];
        for (int i = 0; i < n; i++) {
            s.xs[i] = pts.get(i).x;
            s.ys[i] = pts.get(i).y;
        }
        // unit tangents, and their running sums so a smoothed normal over any window is two lookups
        s.tx = new float[n + 1];
        s.ty = new float[n + 1];
        for (int i = 0; i < n; i++) {
            int i0 = closed ? (i - 1 + n) % n : Math.max(0, i - 1);
            int i1 = closed ? (i + 1) % n : Math.min(n - 1, i + 1);
            float dx = s.xs[i1] - s.xs[i0], dy = s.ys[i1] - s.ys[i0];
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            if (d > 0) {
                dx /= d;
                dy /= d;
            }
            s.tx[i + 1] = s.tx[i] + dx;
            s.ty[i + 1] = s.ty[i] + dy;
        }
        // centre, and which way "out" is: for a shape, away from the middle
        float sx = 0, sy = 0;
        for (int i = 0; i < n; i++) {
            sx += s.xs[i];
            sy += s.ys[i];
        }
        s.cx = sx / n;
        s.cy = sy / n;
        if (closed) {
            float dot = 0, minR = Float.MAX_VALUE;
            for (int i = 0; i < n; i++) {
                float[] nm = normal(s, i, 1);
                dot += nm[0] * (s.xs[i] - s.cx) + nm[1] * (s.ys[i] - s.cy);
                minR = Math.min(minR, (float) Math.hypot(s.xs[i] - s.cx, s.ys[i] - s.cy));
            }
            if (dot < 0) {
                // the normals point inward: walk the loop the other way
                reverse(s.xs);
                reverse(s.ys);
                return rebuild(s);
            }
            s.minR = Math.max(4f, minR);
            s.inCap = s.minR * 0.85f;
        } else {
            s.inCap = Float.MAX_VALUE;
        }
        return finish(s);
    }

    /** The loop was reversed: recompute the tangents (same as above) */
    private Stroke rebuild(Stroke s) {
        List<Point2D.Float> pts = new ArrayList<Point2D.Float>();
        for (int i = 0; i < s.xs.length; i++) {
            pts.add(new Point2D.Float(s.xs[i], s.ys[i]));
        }
        // the end is one step from the start, so buildStroke sees a shape again
        return buildStroke(pts);
    }

    private Stroke finish(Stroke s) {
        Color c = canvas.getColor();
        s.base = new Color(c.getRed(), c.getGreen(), c.getBlue());
        followColours();
        s.start = startColor;
        s.end = endColor;
        s.rainbow = rainbow;
        s.colours = colours;
        s.style = canvas.getStyle();
        s.lineWidth = Math.max(1f, canvas.getLineWidth());
        s.copies = copies;
        int sides = direction == BOTH ? 2 : 1;
        int total = copies * sides;
        s.echoes = new AlcShape[total];
        s.sides = new int[total];
        s.nums = new int[total];
        int k = 0;
        // ordered nearest first, so drawing outermost first puts the near ones on top
        for (int i = 1; i <= copies; i++) {
            for (int side = 0; side < sides; side++) {
                s.sides[k] = direction == IN ? -1 : (side == 0 ? 1 : -1);
                s.nums[k] = i;
                s.echoes[k] = newShape(s, false);
                k++;
            }
        }
        s.main = newShape(s, true);
        s.baseAlpha = s.main.getAlpha();
        return s;
    }

    private AlcShape newShape(Stroke s, boolean main) {
        AlcShape d = new AlcShape(new GeneralPath());
        boolean fill = s.style != STYLE_STROKE;
        d.setStyle(fill ? STYLE_FILL : STYLE_STROKE);
        if (!fill) {
            d.setLineWidth(main ? s.lineWidth : Math.max(1f, s.lineWidth * thin / 100f));
        }
        return d;
    }

    private static void reverse(float[] a) {
        for (int i = 0, j = a.length - 1; i < j; i++, j--) {
            float t = a[i];
            a[i] = a[j];
            a[j] = t;
        }
    }

    /** Unit normal at point i, from the tangents averaged over +-w points (bigger w: rounder offsets) */
    private static float[] normal(Stroke s, int i, int w) {
        int n = s.xs.length;
        float tx, ty;
        if (s.closed) {
            w = Math.min(w, n / 2 - 1);
            tx = sumRange(s.tx, i - w, i + w, n);
            ty = sumRange(s.ty, i - w, i + w, n);
        } else {
            int lo = Math.max(0, i - w), hi = Math.min(n - 1, i + w);
            tx = s.tx[hi + 1] - s.tx[lo];
            ty = s.ty[hi + 1] - s.ty[lo];
        }
        float d = (float) Math.sqrt(tx * tx + ty * ty);
        if (d < 1e-6f) {
            return new float[]{0, 0};
        }
        // left of the direction of travel (y down)
        return new float[]{ty / d, -tx / d};
    }

    /** Sum of prefix-summed values over [a, b] (b - a < n) on a loop of n */
    private static float sumRange(float[] pre, int a, int b, int n) {
        int len = b - a + 1;
        int s0 = ((a % n) + n) % n;
        if (s0 + len <= n) {
            return pre[s0 + len] - pre[s0];
        }
        return (pre[n] - pre[s0]) + pre[s0 + len - n];
    }

    // ---------------------------------------------------------- Animation

    private void animate() {
        if (undone.none(strokes)) {
            lastKick = audio.getKickCount();
            return;
        }
        long now = AlcTime.ms();
        // a new pulse? on detected kicks, or on the clock's division
        boolean hit;
        double period;
        AlcAudioClock clock = AlcAudioClock.get();
        if (division == 0) {
            int k = audio.getKickCount();
            hit = k != lastKick;
            lastKick = k;
            period = 60000.0 / Math.max(40f, clock.getBpm());
        } else {
            hit = clock.ticked(division, lastTick);
            period = clock.periodMs(division);
        }
        // the roll-out lasts most of a beat, at least long enough to be seen
        double pulseMs = Math.max(180, Math.min(1600, period * 0.9));
        float level = audio.getLevel();

        IdentityHashMap<AlcShape, Boolean> onCanvas = AlcStrokeRecorder.onCanvas();
        List<AlcShape> remove = new ArrayList<AlcShape>();
        Iterator<Stroke> it = strokes.iterator();
        while (it.hasNext()) {
            Stroke s = it.next();
            // undo / clear took it off the canvas
            if (!onCanvas.containsKey(s.main)) {
                undone.keep(s);
                for (AlcShape d : s.echoes) {
                    remove.add(d);
                }
                it.remove();
                continue;
            }
            if (hit) {
                s.prevPulse = s.pulse;
                s.pulse = now;
                s.pulseMs = pulseMs;
            }
            s.shown += (level - s.shown) * 0.3f;
            updateStroke(s, now, s.shown);
        }
        if (!remove.isEmpty()) {
            AlcStrokeRecorder.removeShapes(remove);
        }
        canvas.requestRedraw();
    }

    /** 0 -> 1 -> 0 over a pulse: quick out, eased back (the inchworm's reach and pull) */
    private static float bump(float t) {
        if (t <= 0 || t >= 1) {
            return 0;
        }
        if (t < 0.35f) {
            float u = t / 0.35f;
            return u * u * (3 - 2 * u);
        }
        float u = (t - 0.35f) / 0.65f;
        return 1 - u * u * (3 - 2 * u);
    }

    /** How far out copy i of n is pushed right now, 0..1 */
    private float envelope(Stroke s, long now, int i, int n) {
        float st = stagger / 100f * 0.6f;
        float span = 1 - st;
        float order;
        if (motion == BREATHE || n <= 1) {
            order = 0;
        } else if (motion == WORM) {
            order = (n - i) / (float) (n - 1);   // the far copy leads
        } else {
            order = (i - 1) / (float) (n - 1);   // the near copy leads
        }
        float lag = st * order;
        float e = 0;
        if (s.pulse >= 0) {
            e = bump(((now - s.pulse) / (float) s.pulseMs - lag) / span);
        }
        if (s.prevPulse >= 0) {
            e = Math.max(e, bump(((now - s.prevPulse) / (float) s.pulseMs - lag) / span));
        }
        return e;
    }

    private void updateStroke(Stroke s, long now, float level) {
        boolean fill = s.style != STYLE_STROKE;
        int n = s.copies;
        float r = reach / 100f;
        float restFrac = fill ? 0f : rest / 100f;
        float lv = levelAmount / 100f * level;

        // the stroke itself
        s.main.setColor(s.colours == STEPS ? blend(s, 0) : s.base);
        s.main.setAlpha(showMain ? s.baseAlpha : 0);
        s.main.setPath(path(s, 0, 0));
        boolean along = s.colours == ALONG || s.colours == BOTH_COLOURS;
        paint(s, s.main, along ? blend(s, 0) : null, blend(s, 1), showMain ? s.baseAlpha : 0);

        for (int k = 0; k < s.echoes.length; k++) {
            int i = s.nums[k], side = s.sides[k];
            float e = envelope(s, now, i, n);
            float d;
            if (motion == WORM) {
                // the whole body shifts out: the lead copy first, the others catch up
                d = gap * (i * restFrac + r * n * 0.6f * e + lv * i);
            } else {
                // each copy goes further the further out it is, so the gaps stretch and close
                d = gap * i * (restFrac + r * 1.5f * e + lv);
            }
            if (fill) {
                // fills tuck inside the shape at rest and roll out from its edge
                d = Math.max(d, 0);
            }
            if (side < 0 && s.closed) {
                d = Math.min(d, s.inCap * i / n);
            }
            AlcShape c = s.echoes[k];
            c.setPath(path(s, side * d, d));
            float t = i / (float) n;   // the stroke is step 0, the last copy step n
            Color col = s.colours == STEPS ? blend(s, t) : s.base;
            c.setColor(col);
            float a = 1f - fade / 100f * i / (n + 1f);
            if (fill) {
                // stacked fills: each layer fainter so the roll-out reads as a glow,
                // and gone once tucked back into the shape
                a *= 0.55f * Math.min(1f, d / (gap * 0.5f + 0.01f));
            }
            int al = Math.max(0, Math.min(255, Math.round(s.baseAlpha * a)));
            c.setAlpha(al);
            if (s.colours == ALONG) {
                paint(s, c, blend(s, 0), blend(s, 1), al);
            } else if (s.colours == BOTH_COLOURS) {
                // each copy's blend starts a step further along, wrapping back to Start
                float u = (i / (float) (n + 1));
                paint(s, c, blend(s, u), blend(s, 1 - u), al);
            } else {
                paint(s, c, null, null, al);
            }
        }
    }

    /** The stroke moved off sideways by off px (positive: left / out), smoothed more the further out */
    private GeneralPath path(Stroke s, float off, float dist) {
        int n = s.xs.length;
        GeneralPath p = new GeneralPath();
        int w = Math.max(1, Math.min(n / 3, Math.round(dist / (STEP * 1.5f))));
        // into a shape: shrink towards its centre, so corners stay sharp and copies never cross
        float k = off < 0 && s.closed ? Math.max(0.03f, 1f - dist / s.minR) : -1f;
        float px = 0, py = 0;
        for (int i = 0; i < n; i++) {
            float x = s.xs[i], y = s.ys[i];
            if (k >= 0) {
                x = s.cx + (x - s.cx) * k;
                y = s.cy + (y - s.cy) * k;
            } else if (off != 0) {
                float[] nm = normal(s, i, w);
                x += nm[0] * off;
                y += nm[1] * off;
                // inside a bend tighter than the offset the copy would run backwards and loop: skip those points
                if (i > 0 && i < n - 1 && ((x - px) * (s.tx[i + 1] - s.tx[i]) + (y - py) * (s.ty[i + 1] - s.ty[i])) <= 0) {
                    continue;
                }
            }
            if (i == 0) {
                p.moveTo(x, y);
                fx0 = x;
                fy0 = y;
            } else {
                p.lineTo(x, y);
            }
            px = x;
            py = y;
        }
        if (s.closed) {
            p.closePath();
        }
        fx1 = px;
        fy1 = py;
        return p;
    }

    /** First and last points of the path just made (where a line's blend runs from and to) */
    private float fx0, fy0, fx1, fy1;

    /**
     * Paint a shape with a Start-to-End blend (call right after its path was made), or with
     * its plain colour when from is null. Lines blend from end to end, shapes across at Angle.
     */
    private void paint(Stroke s, AlcShape shape, Color from, Color to, int alpha) {
        if (from == null) {
            if (shape.getGradientPaint() != null) {
                shape.setGradientPaint(null);
            }
            return;
        }
        float x0, y0, x1, y1;
        if (s.closed || Math.hypot(fx1 - fx0, fy1 - fy0) < 8) {
            java.awt.geom.Rectangle2D b = shape.getPath().getBounds2D();
            double a = Math.toRadians(angle);
            float ax = (float) Math.cos(a), ay = (float) Math.sin(a);
            // half the shape's width along the blend direction
            float h = (float) (Math.abs(ax) * b.getWidth() + Math.abs(ay) * b.getHeight()) / 2f;
            h = Math.max(h, 1f);
            x0 = (float) b.getCenterX() - ax * h;
            y0 = (float) b.getCenterY() - ay * h;
            x1 = (float) b.getCenterX() + ax * h;
            y1 = (float) b.getCenterY() + ay * h;
        } else {
            x0 = fx0;
            y0 = fy0;
            x1 = fx1;
            y1 = fy1;
        }
        shape.setGradientPaint(new java.awt.GradientPaint(x0, y0,
                new Color(from.getRed(), from.getGreen(), from.getBlue(), alpha), x1, y1,
                new Color(to.getRed(), to.getGreen(), to.getBlue(), alpha)));
    }

    private Color blend(Stroke s, float t) {
        return blend(s.start, s.end, s.rainbow, t);
    }

    private static Color blend(Color startColor, Color endColor, boolean rainbow, float t) {
        if (!rainbow) {
            return new Color(
                    Math.round(startColor.getRed() + (endColor.getRed() - startColor.getRed()) * t),
                    Math.round(startColor.getGreen() + (endColor.getGreen() - startColor.getGreen()) * t),
                    Math.round(startColor.getBlue() + (endColor.getBlue() - startColor.getBlue()) * t));
        }
        float[] a = Color.RGBtoHSB(startColor.getRed(), startColor.getGreen(), startColor.getBlue(), null);
        float[] b = Color.RGBtoHSB(endColor.getRed(), endColor.getGreen(), endColor.getBlue(), null);
        float hb = b[0] < a[0] ? b[0] + 1f : b[0];
        float h = a[0] + (hb - a[0]) * t;
        return Color.getHSBColor(h - (float) Math.floor(h),
                a[1] + (b[1] - a[1]) * t,
                a[2] + (b[2] - a[2]) * t);
    }
}
