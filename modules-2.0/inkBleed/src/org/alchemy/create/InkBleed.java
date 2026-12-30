/*
 * Ink Bleed - a watercolour / ink module for Kinseam (http://al.chemy.org)
 *
 * Every stroke is a wash of paint made from many faint, slightly different
 * layers (the way real watercolour builds up). While it is wet the pigment
 * bleeds outward - faster with the bass and in pulses on each kick - and then
 * dries where it stopped.
 *   Size     - brush width
 *   Wetness  - how far the paint can bleed
 *   Layers / Opacity - how many glazes, and how strong each is
 *   Ink      - spiky capillary bleeding like ink on wet paper
 *   Edge     - the darker rim where watercolour dries
 * Freeze (Enter / MIDI / toolbar) dries everything instantly.
 * Looks lovely on View > Textures > Paper.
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
import org.alchemy.core.*;

public class InkBleed extends AlcModule implements AlcConstants {

    // ----------------------------------------------------------- Settings
    private int size = 40;
    private int wetness = 40;       // px of bleed
    private int layers = 24;
    private int opacity = 8;        // per layer, 0..255
    private boolean ink = false;
    private boolean edge = true;
    private int dry = 40;           // how quickly it dries

    // -------------------------------------------------------------- State
    private static class Layer {

        float[] x, y, nx, ny, f;   // vertices, outward normals, bleed factor
        float reach;               // this layer's share of the bleed
        AlcShape shape;
    }

    private static class Blot {

        final List<Layer> layers = new ArrayList<Layer>();
        AlcShape rim;
        float spread, target, wetTime;
    }
    private final List<Blot> blots = new ArrayList<Blot>();
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Blot> undone = new AlcUndone<Blot>() {

        @Override
        protected AlcShape anchor(Blot b) {
            return b.layers.isEmpty() ? null : b.layers.get(0).shape;
        }
    };
    private final AlcStrokeRecorder recorder = new AlcStrokeRecorder(3);
    private final Random random = new Random();
    private int lastKick;
    private float kickPush;
    private long lastFrame;
    private AlcToolBarSubSection subToolBarSection;
    private Timer timer;

    public InkBleed() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastKick = audio.getKickCount();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                for (Blot b : blots) {
                    render(b, true);
                }
                blots.clear();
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
        undone.cleared(blots);
    }

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);
        subToolBarSection.add(AlcSubControls.slider("Size", "Brush width, px", 4, 300, size, new AlcSubControls.Setter() {

            public void set(int v) {
                size = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Wetness", "How far the paint bleeds, px", 0, 200, wetness, new AlcSubControls.Setter() {

            public void set(int v) {
                wetness = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Dry", "How quickly the paint dries", 1, 100, dry, new AlcSubControls.Setter() {

            public void set(int v) {
                dry = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Layers", "Number of glazes in each stroke", 4, 60, layers, new AlcSubControls.Setter() {

            public void set(int v) {
                layers = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Opacity", "Strength of each glaze", 1, 60, opacity, new AlcSubControls.Setter() {

            public void set(int v) {
                opacity = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.toggle("Ink", "Spiky capillary bleeding, like ink on wet paper", ink, new AlcSubControls.Setter() {

            public void set(int v) {
                ink = v == 1;
            }
        }));
        subToolBarSection.add(AlcSubControls.toggle("Edge", "The darker rim watercolour leaves as it dries", edge, new AlcSubControls.Setter() {

            public void set(int v) {
                edge = v == 1;
            }
        }));
    }

    // ------------------------------------------------------------ Drawing

    @Override
    public void mousePressed(MouseEvent e) {
        recorder.press(e);
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        recorder.drag(e);
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        List<Point2D.Float> pts = recorder.release(e);
        Blot b = build(pts);
        if (b != null) {
            if (b.rim != null) {
                canvas.shapes.add(b.rim);
            }
            for (Layer l : b.layers) {
                canvas.shapes.add(l.shape);
            }
            render(b, b.target <= 0);
            if (b.target > 0) {
                blots.add(b);
            }
        }
        canvas.requestRedraw();
    }

    private Blot build(List<Point2D.Float> pts) {
        float[][] base = outline(pts);
        if (base == null) {
            return null;
        }
        base = deform(base[0], base[1], 1, 0.35f);
        Color c = canvas.getColor();
        Blot b = new Blot();
        b.target = wetness;
        for (int i = 0; i < layers; i++) {
            float[][] p = deform(base[0], base[1], 2, ink ? 0.22f : 0.32f);
            Layer l = new Layer();
            l.x = p[0];
            l.y = p[1];
            normals(l);
            int n = l.x.length;
            l.f = new float[n];
            float a = random.nextFloat() * 6.283f;
            for (int k = 0; k < n; k++) {
                // smooth-ish random reach per vertex: low-frequency wave + noise
                float v = 0.55f + 0.35f * (float) Math.sin(a + k * 0.05f) + 0.25f * random.nextFloat();
                l.f[k] = ink ? (float) Math.pow(Math.max(0, v), 4) * 2.2f : v;
            }
            l.reach = 0.25f + 0.75f * random.nextFloat();
            l.shape = new AlcShape(new GeneralPath());
            l.shape.setStyle(STYLE_FILL);
            l.shape.setColor(c);
            l.shape.setAlpha(opacity);
            b.layers.add(l);
        }
        if (edge) {
            b.rim = new AlcShape(new GeneralPath());
            b.rim.setStyle(STYLE_STROKE);
            b.rim.setLineWidth(Math.max(1f, size / 25f));
            b.rim.setColor(c.darker());
            b.rim.setAlpha(Math.min(255, opacity * 3));
        }
        return b;
    }

    /** Closed outline of the stroke as a band of the brush size (or a circle for a dab). */
    private float[][] outline(List<Point2D.Float> pts) {
        float r = size / 2f;
        List<Point2D.Float> line = AlcStrokeRecorder.resample(pts, Math.max(4, size / 6f));
        List<float[]> poly = new ArrayList<float[]>();
        if (line.size() < 2) {
            Point2D.Float p = pts.get(0);
            int steps = 24;
            for (int i = 0; i < steps; i++) {
                double a = i * Math.PI * 2 / steps;
                poly.add(new float[]{p.x + (float) Math.cos(a) * r, p.y + (float) Math.sin(a) * r});
            }
        } else {
            int n = line.size();
            float[] nx = new float[n], ny = new float[n], w = new float[n];
            for (int i = 0; i < n; i++) {
                Point2D.Float a = line.get(Math.max(0, i - 1)), b = line.get(Math.min(n - 1, i + 1));
                float dx = b.x - a.x, dy = b.y - a.y;
                float len = (float) Math.sqrt(dx * dx + dy * dy);
                if (len < 1e-3f) {
                    len = 1;
                    dx = 1;
                }
                nx[i] = -dy / len;
                ny[i] = dx / len;
                float t = i / (float) (n - 1);
                w[i] = r * (0.55f + 0.45f * (float) Math.sin(Math.PI * Math.min(1, t * 1.3f + 0.15f)));
            }
            for (int i = 0; i < n; i++) {
                poly.add(new float[]{line.get(i).x + nx[i] * w[i], line.get(i).y + ny[i] * w[i]});
            }
            // round end cap
            addCap(poly, line.get(n - 1), nx[n - 1], ny[n - 1], w[n - 1]);
            for (int i = n - 1; i >= 0; i--) {
                poly.add(new float[]{line.get(i).x - nx[i] * w[i], line.get(i).y - ny[i] * w[i]});
            }
            addCap(poly, line.get(0), -nx[0], -ny[0], w[0]);
        }
        float[] xs = new float[poly.size()], ys = new float[poly.size()];
        for (int i = 0; i < xs.length; i++) {
            xs[i] = poly.get(i)[0];
            ys[i] = poly.get(i)[1];
        }
        return new float[][]{xs, ys};
    }

    /** Half circle from the +normal side round to the -normal side. */
    private void addCap(List<float[]> poly, Point2D.Float c, float nx, float ny, float r) {
        int steps = 6;
        for (int k = 1; k < steps; k++) {
            double a = Math.PI * k / steps;
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
            // rotate the normal by -a (towards the forward direction)
            float vx = nx * ca + ny * sa, vy = -nx * sa + ny * ca;
            poly.add(new float[]{c.x + vx * r, c.y + vy * r});
        }
    }

    /** Recursive midpoint displacement of a closed polygon. */
    private float[][] deform(float[] xs, float[] ys, int depth, float variance) {
        for (int d = 0; d < depth; d++) {
            int n = xs.length;
            float[] ox = new float[n * 2], oy = new float[n * 2];
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                float ax = xs[i], ay = ys[i], bx = xs[j], by = ys[j];
                float len = (float) Math.hypot(bx - ax, by - ay);
                // push the midpoint sideways from the edge, so the outline stays clean
                float g = (float) random.nextGaussian() * len * variance;
                float ex = len > 1e-3f ? -(by - ay) / len : 0, ey = len > 1e-3f ? (bx - ax) / len : 0;
                ox[i * 2] = ax;
                oy[i * 2] = ay;
                ox[i * 2 + 1] = (ax + bx) / 2 + ex * g;
                oy[i * 2 + 1] = (ay + by) / 2 + ey * g;
            }
            xs = ox;
            ys = oy;
            variance *= 0.6f;
        }
        return new float[][]{xs, ys};
    }

    private void normals(Layer l) {
        int n = l.x.length;
        l.nx = new float[n];
        l.ny = new float[n];
        // orientation: outward depends on winding
        double area = 0;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            area += l.x[i] * l.y[j] - l.x[j] * l.y[i];
        }
        float s = area > 0 ? 1 : -1;
        for (int i = 0; i < n; i++) {
            int a = (i - 2 + n) % n, b = (i + 2) % n;
            float dx = l.x[b] - l.x[a], dy = l.y[b] - l.y[a];
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            if (len < 1e-3f) {
                len = 1;
            }
            l.nx[i] = s * dy / len;
            l.ny[i] = s * -dx / len;
        }
    }

    /**
     * @param done  the blot has stopped bleeding: only then is the rim cleaned up with a
     *              (slow) shape union; while it bleeds the rim simply follows the widest layer
     */
    private void render(Blot b, boolean done) {
        for (Layer l : b.layers) {
            float s = b.spread * l.reach;
            GeneralPath p = new GeneralPath();
            int n = l.x.length;
            for (int i = 0; i < n; i++) {
                float x = l.x[i] + l.nx[i] * s * l.f[i], y = l.y[i] + l.ny[i] * s * l.f[i];
                if (i == 0) {
                    p.moveTo(x, y);
                } else {
                    p.lineTo(x, y);
                }
            }
            p.closePath();
            l.shape.setPath(p);
        }
        if (b.rim != null && !b.layers.isEmpty()) {
            // the rim follows the widest layer
            Layer best = b.layers.get(0);
            for (Layer l : b.layers) {
                if (l.reach > best.reach) {
                    best = l;
                }
            }
            if (done) {
                // outer boundary only: the union drops any folds inside the wash
                GeneralPath src = new GeneralPath(GeneralPath.WIND_NON_ZERO);
                src.append(best.shape.getPath(), false);
                b.rim.setPath(new GeneralPath(new java.awt.geom.Area(src)));
            } else {
                // Kinseam: the union cost more than drawing the whole blot; while the paint is
                // still moving nobody can see the odd fold, so share the layer's outline
                b.rim.setPath(best.shape.getPath());
            }
        }
    }

    // ---------------------------------------------------------- Animation

    private void animate() {
        long now = AlcTime.ms();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        int k = audio.getKickCount();
        if (k != lastKick) {
            lastKick = k;
            kickPush = 1f;
        }
        if (undone.none(blots)) {
            kickPush = 0;
            return;
        }
        float bass = audio.getBass();
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        final List<Blot> todo = new ArrayList<Blot>();
        final List<Boolean> dried = new ArrayList<Boolean>();
        Iterator<Blot> it = blots.iterator();
        while (it.hasNext()) {
            Blot b = it.next();
            if (b.layers.isEmpty() || !on.containsKey(b.layers.get(0).shape)) {
                undone.keep(b);
                it.remove();
                continue;
            }
            b.wetTime += dt;
            // the paper slowly takes the water: bleeding slows as it dries
            float wet = (float) Math.exp(-b.wetTime * (0.1f + dry / 40f));
            float push = dt * b.target * (0.25f + 1.6f * bass) * wet + kickPush * b.target * 0.12f * wet;
            b.spread = Math.min(b.target, b.spread + push);
            boolean dry = wet < 0.02f || b.spread >= b.target;
            todo.add(b);
            dried.add(dry);
            if (dry) {
                it.remove();
            }
        }
        // Kinseam: every stroke stays alive, however many there are, so they are worked out side by side on all cores
        AlcParallel.forEach(todo.size(), new java.util.function.IntConsumer() {

            public void accept(int i) {
                render(todo.get(i), dried.get(i));
            }
        });
        kickPush = 0;
        canvas.requestRedraw();
    }
}
