/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Brush Lab brush
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

/**
 * Brush Lab: draws with a recipe made in the Brush Lab window (or one of the six built in).
 * <p>
 * What you draw (the points, the pen, the colours and the Ink wires) is kept apart from how
 * it moves with the music (the Live wires): every frame each stroke is laid out again from
 * its points and a copy of the recipe taken when the pen went down. Everything is vector
 * shapes, one per layer and colour.
 */
public class BrushLab extends AlcModule implements AlcConstants {

    private static final double STEP = 2;           // px between points
    private static final int MAX_POINTS = 4000;     // per stroke
    private static final int MAX_MARKS = 1500;      // per layer per stroke
    private static final int BUDGET = 30000;        // marks laid out per frame, all strokes
    private static final int SLOTS = 8;             // shapes per layer (lines or colour steps)
    private static final int PARKED = 32;
    private static final String[] LENGTHS = {"jitter", "wave", "wavelength", "width", "gap", "spacing", "size", "scatter"};

    // ---- Settings
    private int sizePct = 100, reaction = 100;

    /** One stroke: what was drawn, and its shapes */
    private final class Stroke {

        final AlcRecipe recipe;
        final long seed = System.nanoTime(), born = AlcTime.ms();
        final Color c1, c2;
        final float hue;
        final List<Color> palette;
        /** per layer: the colours its rule runs through (taken at pen-down, like your colours) */
        final List<List<Color>> stops = new ArrayList<List<Color>>();
        final float scale = sizePct / 100f;
        /** the blend mode at pen-down: the whole stroke keeps it, whatever the toolbar says later */
        final int blend = canvas.getBlend();
        float[] xs = new float[64], ys = new float[64], ps = new float[64], sp = new float[64], tilt = new float[64], ts = new float[64];
        int n;
        float speed;
        /** Ink wires on music: the value as each point was drawn */
        final Map<AlcRecipe.Wire, float[]> inked = new IdentityHashMap<AlcRecipe.Wire, float[]>();
        /** Live wires on music: their decaying value now */
        final Map<AlcRecipe.Wire, Float> env = new IdentityHashMap<AlcRecipe.Wire, Float>();
        final AlcShape[] shapes;
        int cost;

        Stroke(AlcRecipe r) {
            recipe = r;
            c1 = canvas.getColor();
            c2 = canvas.getSecondColor();
            hue = (float) Math.random();
            List<Color> pal = null;
            for (AlcRecipe.Layer l : r.layers) {
                if (l.colour.startsWith("palette:")) {
                    pal = AlcPalettes.colours(l.colour.substring(8));
                }
            }
            palette = pal;
            for (AlcRecipe.Layer l : r.layers) {
                stops.add(AlcLab.stops(l.gradient, c1, c2));
            }
            shapes = new AlcShape[r.layers.length * SLOTS];
            for (AlcRecipe.Wire w : r.wires) {
                if (!AlcLab.isPen(w.source) && isMusic(w.source) && !w.live) {
                    inked.put(w, new float[64]);
                }
            }
        }

        void add(float x, float y, float p, float tl, long now) {
            if (n >= MAX_POINTS) {
                return;
            }
            if (n == xs.length) {
                int m = n * 2;
                xs = java.util.Arrays.copyOf(xs, m);
                ys = java.util.Arrays.copyOf(ys, m);
                ps = java.util.Arrays.copyOf(ps, m);
                sp = java.util.Arrays.copyOf(sp, m);
                tilt = java.util.Arrays.copyOf(tilt, m);
                ts = java.util.Arrays.copyOf(ts, m);
                for (Map.Entry<AlcRecipe.Wire, float[]> e : inked.entrySet()) {
                    e.setValue(java.util.Arrays.copyOf(e.getValue(), m));
                }
            }
            float t = now - born;
            if (n > 0) {
                float dt = Math.max(1, t - ts[n - 1]);
                float v = (float) Math.hypot(x - xs[n - 1], y - ys[n - 1]) / dt;   // px per ms
                speed += (v - speed) * 0.25f;
            }
            xs[n] = x;
            ys[n] = y;
            ps[n] = p;
            sp[n] = Math.min(1, speed / 3f);
            tilt[n] = tl;
            ts[n] = t;
            for (Map.Entry<AlcRecipe.Wire, float[]> e : inked.entrySet()) {
                e.getValue()[n] = AlcLab.music(e.getKey().source, now);
            }
            n++;
        }

        /** A setting at point i (mark m, along 0..1), with its wires; Size scales lengths */
        float value(String key, int i, int m, float along, long now) {
            float v = recipe.get(key);
            if (AlcRecipe.indexOf(LENGTHS, base(key)) >= 0) {
                v *= scale;
            }
            for (AlcRecipe.Wire w : recipe.wiresFor(key)) {
                float f = input(w, i, m, along, now);
                float k = AlcLab.mult(w, f);
                if (w.live && !AlcLab.isPen(w.source)) {
                    k = 1 + (k - 1) * reaction / 100f;
                }
                v *= k;
            }
            return v;
        }

        float input(AlcRecipe.Wire w, int i, int m, float along, long now) {
            String s = w.source;
            i = Math.max(0, Math.min(n - 1, i));
            if ("Pressure".equals(s)) {
                return ps[i];
            } else if ("Speed".equals(s)) {
                return sp[i];
            } else if ("Tilt".equals(s)) {
                return tilt[i];
            } else if ("Along".equals(s)) {
                return along;
            } else if ("Random".equals(s)) {
                long k = seed * 31 + w.target.hashCode();
                return w.live ? 0.5f + 0.5f * AlcLab.noise(k + m * 7919L, now / 400.0)
                        : 0.5f + 0.5f * (float) hash(k, m);
            } else if ("Noise".equals(s)) {
                return 0.5f + 0.5f * AlcLab.noise(seed + w.target.hashCode(), along * 6 + (w.live ? now / 1500.0 : 0));
            } else if ("Age".equals(s)) {
                return Math.min(1, (w.live ? now - born : ts[i]) / 8000f);
            }
            if (!w.live) {
                float[] a = inked.get(w);
                return a == null ? 0 : a[i];
            }
            Float e = env.get(w);
            return e == null ? 0 : e;
        }
    }

    private static String base(String key) {
        int d = key.indexOf('.');
        return d < 0 ? key : key.substring(d + 1);
    }

    private static double hash(long seed, long k) {
        long h = seed * 0x9E3779B97F4A7C15L + k * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31;
        h *= 0x94D049BB133111EBL;
        h ^= h >>> 29;
        return ((h >>> 11) / (double) (1L << 53)) * 2 - 1;
    }

    private static boolean isMusic(String s) {
        return AlcRecipe.indexOf(AlcLab.CHANCE, s) < 0 && AlcRecipe.indexOf(AlcLab.TIME, s) < 0 && !AlcLab.isPen(s);
    }

    private Stroke drawing;
    private final List<Stroke> live = new ArrayList<Stroke>();
    private final List<Stroke> parked = new ArrayList<Stroke>();
    private final Map<String, GeneralPath> unitCache = new HashMap<String, GeneralPath>();
    private long lastFrame;
    private int rotate;
    private AlcToolBarSubSection subToolBarSection;
    private AlcSubComboBox recipeBox;
    private boolean fillingList;

    public BrushLab() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                live.clear();
                parked.clear();
            }
        });
        AlcRecipes.addListener(new Runnable() {

            public void run() {
                if (SwingUtilities.isEventDispatchThread()) {
                    fillRecipeList();
                } else {
                    SwingUtilities.invokeLater(new Runnable() {

                        public void run() {
                            fillRecipeList();
                        }
                    });
                }
            }
        });
        AlcClockTimer timer = new AlcClockTimer(16, new ActionListener() {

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
        park(live);
        live.clear();
    }

    private void park(List<Stroke> ss) {
        for (Stroke s : ss) {
            if (s.shapes.length > 0 && s.shapes[0] != null && s != drawing) {
                parked.add(s);
            }
        }
        while (parked.size() > PARKED) {
            parked.remove(0);
        }
    }

    // ---------------------------------------------------------------- UI

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);
        recipeBox = new AlcSubComboBox("Recipe");
        recipeBox.setToolTipText("Which recipe to draw with: a dozen come built in (Straw, Shoal, Crepe, Wet Ink and Broad Fill paint wide); make your own in the Brush Lab window (Edit...)");
        fillRecipeList();
        recipeBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (!fillingList) {
                    Object o = recipeBox.getComboBox().getSelectedItem();
                    if (o != null) {
                        AlcRecipes.setCurrent(o.toString());
                    }
                }
            }
        });
        subToolBarSection.add(recipeBox);
        final AlcSubSlider si = new AlcSubSlider("Size", 10, 300, sizePct);
        si.setToolTipText("Scales the whole recipe: widths, sizes, gaps, spacing, waves (new strokes; percent)");
        subToolBarSection.add(si);
        final AlcSubSlider re = new AlcSubSlider("Reaction", 0, 200, reaction);
        re.setToolTipText("How strongly the Live wires move strokes with the music (all strokes). 0: still; 200: double");
        subToolBarSection.add(re);
        ChangeListener l = new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                sizePct = si.getValue();
                reaction = re.getValue();
            }
        };
        si.addChangeListener(l);
        re.addChangeListener(l);
        AlcSubButton edit = new AlcSubButton("Edit...", null);
        edit.setToolTipText("Open the Brush Lab window: change this recipe or make your own (also in the Session menu)");
        edit.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                AlcBrushLabWindow.open();
            }
        });
        subToolBarSection.add(edit);
    }

    private void fillRecipeList() {
        if (recipeBox == null) {
            return;
        }
        fillingList = true;
        try {
            List<String> names = AlcRecipes.names();
            boolean same = recipeBox.getComboBox().getItemCount() == names.size();
            for (int i = 0; same && i < names.size(); i++) {
                same = names.get(i).equals(recipeBox.getComboBox().getItemAt(i));
            }
            if (!same) {
                recipeBox.removeAllItems();
                for (String n : names) {
                    recipeBox.addItem(n);
                }
            }
            recipeBox.getComboBox().setSelectedItem(AlcRecipes.current());
        } finally {
            fillingList = false;
        }
    }

    // ---------------------------------------------------------------- drawing

    private float pressure() {
        float p = canvas.getPenPressure();
        return p <= 0 ? 1f : Math.min(1f, p);
    }

    private float tilt() {
        Point2D.Float t = canvas.getPenTilt();
        return t == null ? 0 : (float) Math.min(1, Math.hypot(t.x, t.y));
    }

    @Override
    public void mousePressed(MouseEvent e) {
        AlcRecipe r = AlcRecipes.forDrawing();
        if (r == null) {
            return;
        }
        Stroke s = new Stroke(r);
        drawing = s;
        live.add(s);
        s.add(e.getX(), e.getY(), pressure(), tilt(), AlcTime.ms());
        layout(s, AlcTime.ms());
        canvas.redraw();
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        Stroke s = drawing;
        if (s == null) {
            return;
        }
        float lx = s.xs[s.n - 1], ly = s.ys[s.n - 1], lp = s.ps[s.n - 1];
        double d = Math.hypot(e.getX() - lx, e.getY() - ly);
        if (d < STEP) {
            return;
        }
        long now = AlcTime.ms();
        float p = pressure(), tl = tilt();
        int k = (int) (d / STEP);
        for (int i = 1; i <= k; i++) {
            float f = (float) (i * STEP / d);
            s.add(lx + (e.getX() - lx) * f, ly + (e.getY() - ly) * f, lp + (p - lp) * f, tl, now);
        }
        layout(s, now);
        canvas.redraw();
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        Stroke s = drawing;
        if (s == null) {
            return;
        }
        drawing = null;
        layout(s, AlcTime.ms());
        canvas.commitShapes();
        canvas.redraw();
    }

    // ---------------------------------------------------------------- motion

    private void animate() {
        long now = AlcTime.ms();
        double dt = Math.min(100, now - lastFrame);
        lastFrame = now;
        if (live.isEmpty() && parked.isEmpty()) {
            return;
        }
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        for (Iterator<Stroke> pi = parked.iterator(); pi.hasNext();) {
            Stroke s = pi.next();
            if (on.containsKey(s.shapes[0])) {
                pi.remove();
                live.add(s);
            }
        }
        Map<String, Float> music = new HashMap<String, Float>();
        int budget = BUDGET, count = live.size();
        boolean any = false;
        if (count > 0) {
            rotate = (rotate + 1) % count;
        }
        List<Stroke> order = new ArrayList<Stroke>(live);
        for (int j = 0; j < order.size(); j++) {
            Stroke s = order.get((j + rotate) % order.size());
            if (s != drawing && (s.shapes[0] == null || !on.containsKey(s.shapes[0]))) {
                live.remove(s);
                if (s.shapes[0] != null) {
                    park(java.util.Collections.singletonList(s));
                }
                continue;
            }
            boolean moves = false;
            for (AlcRecipe.Wire w : s.recipe.wires) {
                if (w.live && !AlcLab.isPen(w.source)) {
                    moves = true;
                    if (isMusic(w.source)) {
                        Float m = music.get(w.source);
                        if (m == null) {
                            m = AlcLab.music(w.source, now);
                            music.put(w.source, m);
                        }
                        Float prev = s.env.get(w);
                        s.env.put(w, AlcLab.envelope(prev == null ? 0 : prev, m, dt, w.decay));
                    }
                }
            }
            if (!moves || s == drawing) {
                continue;
            }
            if (budget <= 0) {
                continue;   // too much this frame: it keeps last frame's shape
            }
            layout(s, now);
            budget -= s.cost;
            any = true;
        }
        if (any) {
            canvas.requestRedraw();
        }
    }

    private GeneralPath unit(String shape) {
        GeneralPath g = unitCache.get(shape);
        if (g != null) {
            return g;
        }
        List<GeneralPath> l;
        if (shape.startsWith("file:")) {
            l = AlcStamps.get(shape.substring(5));
        } else {
            l = AlcStamps.labShapes();
            int i = Math.max(0, AlcRecipe.indexOf(AlcRecipe.STAMPS, shape));
            l = l.subList(Math.min(i, l.size() - 1), Math.min(i, l.size() - 1) + 1);
        }
        g = l.isEmpty() ? AlcStamps.builtIn().get(1) : l.get(0);
        if (!shape.startsWith("file:")) {
            unitCache.put(shape, g);
        }
        return g;
    }

    private static Color mix(Color a, Color b, float t) {
        return AlcLab.mix(a, b, t);
    }

    /** The colour of slot k (of count) for a layer's colour rule */
    private Color colour(Stroke s, AlcRecipe.Layer l, List<Color> g, int k, int count) {
        float t = count <= 1 ? 0 : k / (float) (count - 1);
        String c = l.colour;
        if ("second".equals(c)) {
            return s.c2;
        } else if ("along".equals(c) || "random".equals(c)) {
            return AlcLab.gradient(g, t);
        } else if ("across".equals(c)) {
            return AlcLab.gradient(g, count <= 1 ? 0 : Math.abs(2 * t - 1));
        } else if ("spectrum".equals(c)) {
            return Color.getHSBColor(s.hue + t * 0.6f, 0.7f, 1f);
        } else if (c.startsWith("palette:") && s.palette != null && !s.palette.isEmpty()) {
            return s.palette.get(k % s.palette.size());
        }
        return s.c1;
    }

    /** Lay out the whole stroke for now */
    private void layout(Stroke s, long now) {
        AlcRecipe r = s.recipe;
        int n = s.n;
        if (n < 1) {
            return;
        }
        float[] jit = new float[n], wav = new float[n];
        boolean anyPathWire = !r.wiresFor("path.jitter").isEmpty() || !r.wiresFor("path.wave").isEmpty();
        float jh = s.value("path.jitter", n / 2, 0, 0.5f, now), wh = s.value("path.wave", n / 2, 0, 0.5f, now);
        for (int i = 0; i < n; i++) {
            float along = n < 2 ? 0.5f : i / (float) (n - 1);
            jit[i] = anyPathWire ? s.value("path.jitter", i, i, along, now) : jh;
            wav[i] = anyPathWire ? s.value("path.wave", i, i, along, now) : wh;
        }
        float smooth = s.value("path.smooth", n / 2, 0, 0.5f, now);
        float wl = s.value("path.wavelength", n / 2, 0, 0.5f, now);
        float taper = s.value("path.taper", n / 2, 0, 0.5f, now);
        float[][] p = AlcLab.modifyPath(s.xs, s.ys, n, smooth, jit, wav, wl, s.seed);
        float[] px = p[0], py = p[1];
        float[] arc = AlcLab.arc(px, py, n);
        float total = arc[n - 1];
        int cost = 0;
        for (int li = 0; li < r.layers.length; li++) {
            AlcRecipe.Layer l = r.layers[li];
            String pre = "L" + (li + 1) + ".";
            List<Color> gs = s.stops.get(li);
            GeneralPath[] paths = new GeneralPath[SLOTS];
            Color[] cols = new Color[SLOTS];
            int used = 1;
            GradientPaint grad = null;
            if ("ribbon".equals(l.type) || "lines".equals(l.type)) {
                float[] half = new float[n];
                for (int i = 0; i < n; i++) {
                    float along = n < 2 ? 0.5f : arc[i] / Math.max(1e-3f, total);
                    half[i] = s.value(pre + "width", i, i, along, now) / 2 * AlcLab.taper(along, taper);
                }
                Color tinted = "tint".equals(l.colour)
                        ? AlcLab.gradient(gs, s.value(pre + "tint", n / 2, 0, 0.5f, now) / 100f)
                        : "random".equals(l.colour) ? AlcLab.gradient(gs, (float) (hash(s.seed, 7 + li) + 1) / 2) : null;
                boolean bands = "along".equals(l.colour) && gs.size() > 2 && "ribbon".equals(l.type) && n > 1;
                if (bands) {
                    // three or more colours along a ribbon: SLOTS bands, each a colour of the gradient
                    used = SLOTS;
                    for (int k = 0; k < SLOTS; k++) {
                        int a = Math.round(k * (n - 1) / (float) SLOTS), b = Math.min(n - 1, Math.round((k + 1) * (n - 1) / (float) SLOTS) + 1);
                        int m = b - a + 1;
                        paths[k] = new GeneralPath(GeneralPath.WIND_NON_ZERO, m * 2 + 2);
                        AlcLab.ribbon(paths[k], java.util.Arrays.copyOfRange(px, a, b + 1), java.util.Arrays.copyOfRange(py, a, b + 1), m,
                                java.util.Arrays.copyOfRange(half, a, b + 1));
                        cols[k] = AlcLab.gradient(gs, k / (float) (SLOTS - 1));
                    }
                } else if ("ribbon".equals(l.type)) {
                    paths[0] = new GeneralPath(GeneralPath.WIND_NON_ZERO, n * 2 + 2);
                    AlcLab.ribbon(paths[0], px, py, n, half);
                    cols[0] = tinted != null ? tinted : "along".equals(l.colour) ? gs.get(0) : colour(s, l, gs, 0, 1);
                } else {
                    used = Math.max(1, Math.min(SLOTS, Math.round(s.value(pre + "count", n / 2, 0, 0.5f, now))));
                    float gap = s.value(pre + "gap", n / 2, 0, 0.5f, now);
                    for (int k = 0; k < used; k++) {
                        paths[k] = new GeneralPath(GeneralPath.WIND_NON_ZERO, n * 2 + 2);
                        cols[k] = tinted != null ? tinted : "along".equals(l.colour) ? gs.get(0) : colour(s, l, gs, k, used);
                    }
                    AlcLab.lines(paths, px, py, n, used, gap, half);
                }
                if ("along".equals(l.colour) && n > 1 && !bands) {
                    grad = new GradientPaint(px[0], py[0], gs.get(0), px[n - 1], py[n - 1], gs.get(gs.size() - 1));
                }
                cost += n * used / 8;
            } else {
                float spacing = s.value(pre + "spacing", n / 2, 0, 0.5f, now);
                float[] where = new float[MAX_MARKS];
                int m = AlcLab.marks(px, py, n, spacing, where, MAX_MARKS);
                boolean stamps = "stamps".equals(l.type);
                GeneralPath u = stamps ? unit(l.shape) : null;
                boolean steps = !"mine".equals(l.colour) && !"second".equals(l.colour);
                used = steps ? SLOTS : 1;
                boolean alternate = "across".equals(l.colour);   // marks: your two colours in turn
                boolean tint = "tint".equals(l.colour);           // marks: each where its Tint says
                boolean random = "random".equals(l.colour);       // marks: each a random place on the gradient
                for (int k = 0; k < used; k++) {
                    paths[k] = new GeneralPath();
                    cols[k] = alternate ? AlcLab.gradient(gs, k % 2)
                            : tint ? AlcLab.gradient(gs, k / (float) (SLOTS - 1)) : colour(s, l, gs, k, used);
                }
                for (int j = 0; j < m; j++) {
                    float along = total <= 0 ? 0.5f : where[j] / total;
                    int i = Math.round(along * (n - 1));
                    float[] at = AlcLab.at(px, py, arc, n, where[j]);
                    float size = s.value(pre + "size", i, j, along, now) * AlcLab.taper(along, taper);
                    float sc = s.value(pre + "scatter", i, j, along, now);
                    float stretch = s.value(pre + "stretch", i, j, along, now);
                    float rough = s.value(pre + "rough", i, j, along, now);
                    long markSeed = s.seed * 31 + li * 1000003L + j;
                    float x = at[0], y = at[1];
                    if (sc > 0) {
                        x += (float) hash(s.seed, j * 3 + 1) * sc;
                        y += (float) hash(s.seed, j * 3 + 2) * sc;
                    }
                    int slot = 0;
                    if (steps) {
                        slot = alternate ? j % 2
                                : tint ? AlcLab.tintSlot(s.value(pre + "tint", i, j, along, now), SLOTS)
                                : random ? Math.min(SLOTS - 1, (int) ((hash(s.seed, j * 3 + 5) + 1) / 2 * SLOTS))
                                : l.colour.startsWith("palette:") ? j % SLOTS
                                : Math.min(SLOTS - 1, (int) (along * SLOTS));
                    }
                    if (stamps) {
                        float spin = s.value(pre + "spin", i, j, along, now);
                        float a = at[2] + (float) Math.toRadians(spin * hash(s.seed, j * 3 + 3));
                        AlcLab.mark(paths[slot], u, x, y, size, stretch, a, rough, markSeed);
                    } else if (stretch != 1 || rough > 0) {
                        AlcLab.mark(paths[slot], AlcLab.circleUnit(), x, y, size, stretch, at[2], rough, markSeed);
                    } else {
                        AlcLab.dot(paths[slot], x, y, size / 2);
                    }
                }
                cost += m;
            }
            int alpha = Math.round(Math.max(0, Math.min(255, s.value(pre + "opacity", n / 2, 0, 0.5f, now))));
            for (int k = 0; k < SLOTS; k++) {
                int idx = li * SLOTS + k;
                GeneralPath g = k < used && paths[k] != null ? paths[k] : null;
                if (s.shapes[idx] == null) {
                    if (g == null) {
                        continue;
                    }
                    s.shapes[idx] = new AlcShape(g, cols[k], alpha, STYLE_FILL, 1);
                    s.shapes[idx].setBlend(s.blend);
                    canvas.createShapes.add(s.shapes[idx]);
                } else {
                    s.shapes[idx].setPath(g == null ? new GeneralPath() : g);
                    if (g != null) {
                        s.shapes[idx].setColor(cols[k]);
                        s.shapes[idx].setAlpha(alpha);
                    }
                }
                if (g != null) {
                    s.shapes[idx].setGradientPaint(grad);
                }
            }
        }
        s.cost = Math.max(1, cost);
    }
}
