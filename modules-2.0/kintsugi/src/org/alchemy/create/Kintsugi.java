/*
 * Kintsugi - a module for Kinseam (http://al.chemy.org)
 *
 * Draw a stroke and it becomes a crack repaired with gold, the Japanese art of
 * mending broken pottery: a jagged seam that swells and thins, with smaller
 * cracks branching off it and a dark shadow line underneath.
 *   Grow   - the crack spreads from where you started instead of appearing at once;
 *            Hits makes it jump forward on every kick and snare
 *   Shine  - light runs along the gold, brighter with the hi-hats
 *   Gold   - gold tones (off: Alchemy's current colour)
 * Growing / shining cracks are live until Freeze (Enter / MIDI / toolbar).
 * Looks best on a dark texture (View > Textures > Dark Stone or Slate).
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.Color;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

public class Kintsugi extends AlcModule implements AlcConstants {

    // ----------------------------------------------------------- Settings
    private int width = 6;          // widest part of the main seam, px
    private int jag = 14;           // how jagged, px
    private int branches = 50;      // how many side cracks
    private boolean shadow = true;
    private boolean gold = true;
    private boolean grow = true;
    private int speed = 30;         // growth speed
    private boolean hits = true;    // jump on kick / snare
    private int shine = 50;

    private static final Color[] GOLDS = {
        new Color(212, 175, 55), new Color(232, 196, 90), new Color(191, 149, 40),
        new Color(240, 210, 120), new Color(201, 160, 48)
    };

    // -------------------------------------------------------------- State
    private static class Piece {

        float[] x, y, w;            // centre line and half widths
        float[] cum;                // cumulative length
        float length;
        Piece parent;
        float startAt;              // distance along the parent where this branch starts
        float revealed;             // px revealed
        Color base;
        AlcShape gold, shadow;
        float phase;
    }

    private static class Crack {

        final List<Piece> pieces = new ArrayList<Piece>();
        boolean grow;
        float shine;
        int baseAlpha;
    }
    private final List<Crack> cracks = new ArrayList<Crack>();
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Crack> undone = new AlcUndone<Crack>() {

        @Override
        protected AlcShape anchor(Crack c) {
            return c.pieces.isEmpty() ? null : c.pieces.get(0).gold;
        }
    };
    private final List<Point2D.Float> drawing = new ArrayList<Point2D.Float>();
    private AlcShape preview;
    private final Random random = new Random();

    private int lastKick, lastSnare;
    private float burst;
    private float time;
    private long lastFrame;
    private AlcToolBarSubSection subToolBarSection;
    private Timer timer;

    public Kintsugi() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastKick = audio.getKickCount();
        lastSnare = audio.getSnareCount();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                // Bake: finished as far as each crack has grown, shine stops
                cracks.clear();
                undone.clear();
            }
        });
        timer = new AlcClockTimer(33, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                animate();
            }
        });
        lastFrame = AlcTime.ms();
        timer.start();
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
    }

    @Override
    protected void cleared() {
        undone.cleared(cracks);
    }

    // ----------------------------------------------------------------- UI
    private interface IntSetter {

        void set(int v);
    }

    private AlcSubSlider slider(String name, String tip, int min, int max, int v, final IntSetter setter) {
        final AlcSubSlider s = new AlcSubSlider(name, min, max, v);
        s.setToolTipText(tip);
        s.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                setter.set(s.getValue());
            }
        });
        return s;
    }

    private AlcSubToggleButton toggle(String name, String tip, boolean on, final IntSetter setter) {
        final AlcSubToggleButton b = new AlcSubToggleButton(name, null);
        b.setSelected(on);
        b.setToolTipText(tip);
        b.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                setter.set(b.isSelected() ? 1 : 0);
            }
        });
        return b;
    }

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);
        subToolBarSection.add(slider("Width", "Widest part of the gold seam, px", 1, 30, width, new IntSetter() {

            public void set(int v) {
                width = v;
            }
        }));
        subToolBarSection.add(slider("Jagged", "How sharply the crack zig-zags", 0, 50, jag, new IntSetter() {

            public void set(int v) {
                jag = v;
            }
        }));
        subToolBarSection.add(slider("Branches", "How many smaller cracks split off", 0, 100, branches, new IntSetter() {

            public void set(int v) {
                branches = v;
            }
        }));
        subToolBarSection.add(toggle("Gold", "Gold tones (off: Alchemy's current colour)", gold, new IntSetter() {

            public void set(int v) {
                gold = v == 1;
            }
        }));
        subToolBarSection.add(toggle("Shadow", "Dark crack line under the gold", shadow, new IntSetter() {

            public void set(int v) {
                shadow = v == 1;
            }
        }));
        subToolBarSection.add(toggle("Grow", "The crack spreads out instead of appearing at once", grow, new IntSetter() {

            public void set(int v) {
                grow = v == 1;
            }
        }));
        subToolBarSection.add(slider("Speed", "How fast cracks grow", 1, 100, speed, new IntSetter() {

            public void set(int v) {
                speed = v;
            }
        }));
        subToolBarSection.add(toggle("Hits", "Cracks jump forward on every kick and snare", hits, new IntSetter() {

            public void set(int v) {
                hits = v == 1;
            }
        }));
        subToolBarSection.add(slider("Shine", "Light running along the gold with the music (0: none)", 0, 100, shine, new IntSetter() {

            public void set(int v) {
                shine = v;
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
        preview.setAlpha(70);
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
        Crack c = build();
        drawing.clear();
        if (c != null) {
            for (Piece p : c.pieces) {
                if (p.shadow != null) {
                    canvas.shapes.add(p.shadow);
                }
            }
            for (Piece p : c.pieces) {
                canvas.shapes.add(p.gold);
            }
            if (!c.grow) {
                for (Piece p : c.pieces) {
                    p.revealed = p.length;
                }
            }
            for (Piece p : c.pieces) {
                render(c, p);
            }
            if (c.grow || c.shine > 0) {
                cracks.add(c);
            }
        }
        canvas.requestRedraw();
    }

    // ------------------------------------------------------------- Shapes

    private Crack build() {
        if (drawing.size() < 2) {
            return null;
        }
        // Resample the stroke
        List<Point2D.Float> line = resample(drawing, 6);
        if (line.size() < 3) {
            return null;
        }
        Crack c = new Crack();
        c.grow = grow;
        c.shine = shine;
        AlcShape probe = new AlcShape(new GeneralPath());
        c.baseAlpha = probe.getAlpha();
        Piece main = piece(line, width, jag);
        c.pieces.add(main);
        spawnBranches(c, main, 1);
        for (Piece p : c.pieces) {
            p.base = gold ? GOLDS[random.nextInt(GOLDS.length)] : canvas.getColor();
            p.phase = random.nextFloat();
            p.gold = new AlcShape(new GeneralPath());
            p.gold.setStyle(STYLE_FILL);
            p.gold.setColor(p.base);
            p.gold.setAlpha(c.baseAlpha);
            if (shadow) {
                p.shadow = new AlcShape(new GeneralPath());
                p.shadow.setStyle(STYLE_FILL);
                p.shadow.setColor(new Color(10, 8, 6));
                p.shadow.setAlpha(Math.min(255, c.baseAlpha * 2 / 3));
            }
        }
        return c;
    }

    private List<Point2D.Float> resample(List<Point2D.Float> pts, float step) {
        List<Point2D.Float> out = new ArrayList<Point2D.Float>();
        out.add(pts.get(0));
        float carry = 0;
        for (int i = 1; i < pts.size(); i++) {
            Point2D.Float a = pts.get(i - 1), b = pts.get(i);
            float d = (float) a.distance(b);
            float pos = step - carry;
            while (pos <= d) {
                float t = pos / d;
                out.add(new Point2D.Float(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t));
                pos += step;
            }
            carry = d - (pos - step);
        }
        Point2D.Float last = pts.get(pts.size() - 1);
        if (out.get(out.size() - 1).distance(last) > 1) {
            out.add(last);
        }
        return out;
    }

    /** A jagged seam along a line, with a width that swells and thins. */
    private Piece piece(List<Point2D.Float> line, float maxWidth, float jagged) {
        int n = line.size();
        Piece p = new Piece();
        p.x = new float[n];
        p.y = new float[n];
        p.w = new float[n];
        p.cum = new float[n];
        // Zig-zag: random walk across the line, pulled back towards it
        float off = 0;
        float swell = random.nextFloat() * 6.283f;
        for (int i = 0; i < n; i++) {
            Point2D.Float a = line.get(Math.max(0, i - 1)), b = line.get(Math.min(n - 1, i + 1));
            float dx = b.x - a.x, dy = b.y - a.y;
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            if (len < 1e-3f) {
                len = 1;
            }
            float nx = -dy / len, ny = dx / len;
            if (random.nextFloat() < 0.45f) {
                off += (random.nextFloat() * 2 - 1) * jagged;
            }
            off *= 0.7f;
            float t = n > 1 ? i / (float) (n - 1) : 0;
            float ends = (float) Math.pow(Math.sin(Math.PI * Math.min(1, Math.max(0, t))), 0.6);
            float o = (i == 0 || i == n - 1) ? 0 : off;
            p.x[i] = line.get(i).x + nx * o;
            p.y[i] = line.get(i).y + ny * o;
            float wobble = 0.65f + 0.35f * (float) Math.sin(swell + i * 0.35f) + (random.nextFloat() - 0.5f) * 0.3f;
            p.w[i] = Math.max(0.3f, maxWidth * 0.5f * ends * wobble);
            if (i > 0) {
                p.cum[i] = p.cum[i - 1] + (float) Math.hypot(p.x[i] - p.x[i - 1], p.y[i] - p.y[i - 1]);
            }
        }
        p.length = p.cum[n - 1];
        return p;
    }

    private void spawnBranches(Crack c, Piece parent, int depth) {
        if (depth > 2 || branches == 0) {
            return;
        }
        int n = parent.x.length;
        float chance = branches / 100f * (depth == 1 ? 0.06f : 0.035f);
        for (int i = 2; i < n - 2; i++) {
            if (random.nextFloat() >= chance) {
                continue;
            }
            float dx = parent.x[i + 1] - parent.x[i - 1], dy = parent.y[i + 1] - parent.y[i - 1];
            double dir = Math.atan2(dy, dx) + (random.nextBoolean() ? 1 : -1) * Math.toRadians(25 + random.nextFloat() * 45);
            float len = Math.min(220f, parent.length * (0.07f + random.nextFloat() * 0.18f)) / depth;
            if (len < 12) {
                continue;
            }
            // a slightly curving line for the branch
            List<Point2D.Float> line = new ArrayList<Point2D.Float>();
            float x = parent.x[i], y = parent.y[i];
            double bend = (random.nextFloat() * 2 - 1) * 0.04;
            for (float d = 0; d <= len; d += 6) {
                line.add(new Point2D.Float(x, y));
                x += (float) Math.cos(dir) * 6;
                y += (float) Math.sin(dir) * 6;
                dir += bend;
            }
            if (line.size() < 3) {
                continue;
            }
            Piece b = piece(line, Math.max(1, parent.w[i] * 2 * 0.6f), jag * 0.6f);
            // branches start at full parent width and taper to a point
            for (int k = 0; k < b.w.length; k++) {
                float t = k / (float) (b.w.length - 1);
                b.w[k] = Math.max(0.25f, parent.w[i] * 0.8f * (1 - t) + 0.25f);
            }
            b.parent = parent;
            b.startAt = parent.cum[i];
            c.pieces.add(b);
            spawnBranches(c, b, depth + 1);
        }
    }

    /** Rebuild the gold (and shadow) outline up to how far the piece has grown. */
    private void render(Crack c, Piece p) {
        int n = p.x.length;
        if (p.revealed <= 0) {
            p.gold.setPath(new GeneralPath());
            if (p.shadow != null) {
                p.shadow.setPath(new GeneralPath());
            }
            return;
        }
        // how many points are revealed, and the growing tip
        int last = 0;
        while (last < n - 1 && p.cum[last + 1] <= p.revealed) {
            last++;
        }
        float tipX = p.x[last], tipY = p.y[last];
        if (last < n - 1) {
            float seg = p.cum[last + 1] - p.cum[last];
            float t = seg > 0 ? (p.revealed - p.cum[last]) / seg : 0;
            tipX += (p.x[last + 1] - tipX) * t;
            tipY += (p.y[last + 1] - tipY) * t;
        }
        boolean growing = p.revealed < p.length;
        p.gold.setPath(outline(p, last, tipX, tipY, growing, 1f, 0, 0));
        if (p.shadow != null) {
            p.shadow.setPath(outline(p, last, tipX, tipY, growing, 1.6f, 1.2f, 1.6f));
        }
    }

    private GeneralPath outline(Piece p, int last, float tipX, float tipY, boolean growing, float widthScale, float ox, float oy) {
        int n = last + 1;
        float[] lx = new float[n], ly = new float[n], rx = new float[n], ry = new float[n];
        for (int i = 0; i < n; i++) {
            int i0 = Math.max(0, i - 1), i1 = Math.min(p.x.length - 1, i + 1);
            float dx = p.x[i1] - p.x[i0], dy = p.y[i1] - p.y[i0];
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            if (len < 1e-3f) {
                len = 1;
            }
            float w = p.w[i] * widthScale;
            if (growing) {
                // taper towards the growing tip
                w *= Math.min(1f, (last - i + 1) / 4f);
            }
            float nx = -dy / len * w, ny = dx / len * w;
            lx[i] = p.x[i] + nx + ox;
            ly[i] = p.y[i] + ny + oy;
            rx[i] = p.x[i] - nx + ox;
            ry[i] = p.y[i] - ny + oy;
        }
        GeneralPath g = new GeneralPath();
        g.moveTo(lx[0], ly[0]);
        for (int i = 1; i < n; i++) {
            g.lineTo(lx[i], ly[i]);
        }
        g.lineTo(tipX + ox, tipY + oy);
        for (int i = n - 1; i >= 0; i--) {
            g.lineTo(rx[i], ry[i]);
        }
        g.closePath();
        return g;
    }

    // ---------------------------------------------------------- Animation

    private void animate() {
        long now = AlcTime.ms();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        time += dt;
        int k = audio.getKickCount(), s = audio.getSnareCount();
        if (hits && (k != lastKick || s != lastSnare)) {
            burst += 1f;
        }
        lastKick = k;
        lastSnare = s;
        if (undone.none(cracks)) {
            burst = 0;
            return;
        }
        float jump = Math.min(burst, 2f);
        burst = 0;

        IdentityHashMap<AlcShape, Boolean> onCanvas = AlcStrokeRecorder.onCanvas();
        float high = audio.getHigh();
        Iterator<Crack> it = cracks.iterator();
        while (it.hasNext()) {
            Crack c = it.next();
            if (!onCanvas.containsKey(c.pieces.get(0).gold)) {
                undone.keep(c);
                it.remove();
                continue;
            }
            boolean busy = false;
            for (Piece p : c.pieces) {
                if (c.grow && p.revealed < p.length) {
                    boolean started = p.parent == null || p.parent.revealed >= p.startAt;
                    if (started) {
                        float step = dt * (10 + speed * 4f) + jump * (8 + speed * 0.8f);
                        p.revealed = Math.min(p.length, p.revealed + step);
                        render(c, p);
                    }
                    busy = true;
                }
                if (c.shine > 0) {
                    float wave = (float) Math.sin((time * 2.5f - p.phase * 6.283f));
                    float lift = (c.shine / 100f) * (0.25f * wave + 0.6f * high);
                    p.gold.setColor(brighten(p.base, lift));
                    busy = true;
                }
            }
            if (!busy) {
                it.remove();  // fully grown and no shine: nothing more to animate
            }
        }
        canvas.requestRedraw();
    }

    private static Color brighten(Color c, float amount) {
        float[] hsb = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
        float b = Math.max(0, Math.min(1, hsb[2] + amount * 0.5f));
        float s = Math.max(0, Math.min(1, hsb[1] - Math.max(0, amount) * 0.35f));
        return Color.getHSBColor(hsb[0], s, b);
    }
}
