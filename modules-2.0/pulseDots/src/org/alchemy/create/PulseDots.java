/*
 * Pulse Shapes (was Pulse Dots) - a module for Kinseam
 *
 * Draw a stroke and it becomes a path of shapes - dots, dashes, triangles,
 * squares, rhombuses, hexagons, stars with 2 to 6 points, vesicas, hearts... -
 * that march along it to the music. Each one is its own variation of the
 * stroke colour.
 *   Shape  - the shape for new strokes (Mixed: a different one each time)
 *   Follow - shapes turn to point along the stroke
 *   Spin   - shapes turn round, faster when the music is loud
 *   Flow  - dots glide faster the louder the music is
 *   Beat  - dots jump forward on every detected kick/beat
 *   Swell - dots grow with the bass
 * With Trail on, strokes age like Gradient Trail: older strokes step from the
 * Start colour to the End colour, the oldest fade out and are removed.
 *
 * Audio comes from Kinseam's shared engine (toolbar > Audio), where the
 * input, beat sensitivity and other audio settings are set once for all brushes.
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
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import javax.swing.ImageIcon;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

public class PulseDots extends AlcModule implements AlcConstants {

    // ------------------------------------------------------------ Settings
    private int spacing = 18;          // px between dots along the path
    private int dotSize = 8;           // px
    private int shape = 0;             // index into SHAPES, for new strokes
    private boolean follow = true;     // shapes point along the stroke
    private int spin = 0;              // shapes turn round with the music
    private float spinPhase = 0;
    static final String[] SHAPES = {"Dot", "Dash", "Triangle", "Square", "Rectangle", "Rhombus", "Pentagon",
        "Hexagon", "Octagon", "Star 2", "Star 3", "Star 4", "Star 5", "Star 6", "Vesica", "Heart", "Cross", "Mixed"};
    private static final int DOT = 0, DASH = 1, MIXED = SHAPES.length - 1;
    private int variation = 35;        // 0 subtle .. 100 wild colour variation
    private boolean flow = true;       // speed follows loudness
    private boolean beat = true;       // jump forward on beats
    private int speed = 40;            // flow speed scale
    private int swell = 50;            // dot growth with bass
    private boolean trail = false;     // Gradient Trail style ageing
    private int trailLength = 25;
    private int fadeLength = 5;
    private boolean rainbow = false;
    private boolean pressure = true;   // pen pressure sets the dot size along the stroke
    private Color startColor = new Color(255, 0, 0);
    private Color endColor = new Color(0, 60, 255);

    // ------------------------------------------------------------ Strokes
    private static class Stroke {
        float[] xs, ys, cum;           // resampled path and cumulative length
        float[] ps;                    // pen pressure at each point (1 with a mouse)
        float length;
        float phase = 0;               // how far the dots have travelled
        float age = 0;
        Color base;                    // colour when Trail is off
        Color start, end;              // its own Start/End, kept when the colours change later
        boolean rainbow;
        int baseAlpha;
        float[] dh, ds, db;            // per-dot colour variation
        float[] dr;                    // per-shape turn, so spinning shapes don't all line up
        int[] kind;                    // the shape of each one
        int style;                     // filled or outlined (the toolbar's Style when drawn)
        float lineWidth;
        AlcShape[] dots;
    }
    private final List<Stroke> strokes = new ArrayList<Stroke>();   // newest first
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Stroke> undone = new AlcUndone<Stroke>() {

        @Override
        protected AlcShape anchor(Stroke s) {
            return s.dots.length == 0 ? null : s.dots[0];
        }
    };
    private final List<Point2D.Float> drawing = new ArrayList<Point2D.Float>();
    private final List<Float> drawingP = new ArrayList<Float>();

    /** The pen's pressure now, or -1 for a mouse */
    private float penPressure() {
        return canvas.getPenType() == PEN_STYLUS ? Math.max(0f, Math.min(1f, canvas.getPenPressure())) : -1f;
    }
    private AlcShape preview;
    private final Random random = new Random();

    private int lastBeatSeen = 0;

    // ----------------------------------------------------------------- UI
    private AlcToolBarSubSection subToolBarSection;
    private AlcSubButton startButton, endButton;
    private Timer animator;
    private long lastFrame;

    public PulseDots() {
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
        audio.use();   // start the shared audio engine
        // Freeze (Enter / MIDI / toolbar): bake current strokes - they keep their look and stop moving
        org.alchemy.core.AlcLive.get().addListener(new org.alchemy.core.AlcLive.Listener() {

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
        lastFrame = AlcTime.ms();
        animator.start();
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
        // Audio and animation keep running so the dots dance while you use other brushes
    }

    @Override
    protected void cleared() {
        undone.cleared(strokes);
    }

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

        subToolBarSection.add(toggle("Flow", "Shapes glide faster the louder the music", flow, new IntSetter() {

            public void set(int v) {
                flow = v == 1;
            }
        }));
        subToolBarSection.add(toggle("Beat", "Shapes jump forward on every beat", beat, new IntSetter() {

            public void set(int v) {
                beat = v == 1;
            }
        }));
        subToolBarSection.add(slider("Speed", "How fast the shapes travel", 0, 100, speed, new IntSetter() {

            public void set(int v) {
                speed = v;
            }
        }));
        subToolBarSection.add(slider("Swell", "How much the shapes grow with the bass", 0, 100, swell, new IntSetter() {

            public void set(int v) {
                swell = v;
            }
        }));
        subToolBarSection.add(slider("Variation", "Colour variation between the shapes: subtle to wild", 0, 100, variation, new IntSetter() {

            public void set(int v) {
                variation = v;
            }
        }));
        subToolBarSection.add(slider("Size", "Shape size", 2, 40, dotSize, new IntSetter() {

            public void set(int v) {
                dotSize = v;
            }
        }));
        subToolBarSection.add(toggle("Pressure", "Pen pressure sets the dot size along the stroke: light small, firm big", pressure, new IntSetter() {

            public void set(int v) {
                pressure = v == 1;
            }
        }));
        subToolBarSection.add(slider("Spacing", "Distance between the shapes (applies to new strokes)", 4, 80, spacing, new IntSetter() {

            public void set(int v) {
                spacing = v;
            }
        }));
        final AlcSubComboBox shapeBox = new AlcSubComboBox("Shape");
        for (String n : SHAPES) {
            shapeBox.addItem(n);
        }
        shapeBox.setSelectedIndex(shape);
        shapeBox.setToolTipText("The shape along new strokes. Mixed: every one different. The toolbar's Style makes them outlines.");
        shapeBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                shape = Math.max(0, shapeBox.getSelectedIndex());
            }
        });
        subToolBarSection.add(shapeBox);
        subToolBarSection.add(toggle("Follow", "Shapes turn to point along the stroke (off: they stay upright)", follow, new IntSetter() {

            public void set(int v) {
                follow = v == 1;
            }
        }));
        subToolBarSection.add(slider("Spin", "Shapes turn round, faster when the music is loud (0 = still)", 0, 100, spin, new IntSetter() {

            public void set(int v) {
                spin = v;
            }
        }));

        subToolBarSection.add(toggle("Trail", "Age strokes along the Start-End gradient and fade the oldest out", trail, new IntSetter() {

            public void set(int v) {
                trail = v == 1;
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
        subToolBarSection.add(toggle("Rainbow", "Trail travels around the colour wheel instead of blending straight", rainbow, new IntSetter() {

            public void set(int v) {
                rainbow = v == 1;
            }
        }));
        subToolBarSection.add(slider("Trail", "Strokes kept in the trail", 3, 60, trailLength, new IntSetter() {

            public void set(int v) {
                trailLength = v;
            }
        }));
        subToolBarSection.add(slider("Fade", "How many of the oldest strokes fade out", 0, 30, fadeLength, new IntSetter() {

            public void set(int v) {
                fadeLength = v;
            }
        }));
    }

    // ------------------------------------------------------------ Drawing

    @Override
    public void mousePressed(MouseEvent e) {
        drawing.clear();
        drawingP.clear();
        drawing.add(new Point2D.Float(e.getX(), e.getY()));
        drawingP.add(penPressure());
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
        Point2D.Float last = drawing.get(drawing.size() - 1);
        if (p.distance(last) >= 2) {
            drawing.add(p);
            drawingP.add(penPressure());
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
        Stroke s = buildStroke();
        drawing.clear();
        if (s == null) {
            canvas.redraw();
            return;
        }
        for (Stroke old : strokes) {
            old.age += 1;
        }
        strokes.add(0, s);
        for (AlcShape d : s.dots) {
            canvas.shapes.add(d);
        }
        updateStroke(s, 0, 0);
        canvas.requestRedraw();
    }

    private Stroke buildStroke() {
        int n = drawing.size();
        if (n < 2) {
            return null;
        }
        Stroke s = new Stroke();
        followColours();
        s.start = startColor;
        s.end = endColor;
        s.rainbow = rainbow;
        s.xs = new float[n];
        s.ys = new float[n];
        s.cum = new float[n];
        s.ps = new float[n];
        for (int i = 0; i < n; i++) {
            float pr = i < drawingP.size() ? drawingP.get(i) : -1f;
            s.ps[i] = pr < 0 ? 1f : pr;   // a mouse draws at full size
            s.xs[i] = drawing.get(i).x;
            s.ys[i] = drawing.get(i).y;
            s.cum[i] = i == 0 ? 0 : s.cum[i - 1] + (float) drawing.get(i).distance(drawing.get(i - 1));
        }
        s.length = s.cum[n - 1];
        if (s.length < spacing) {
            return null;
        }
        Color c = canvas.getColor();
        s.base = new Color(c.getRed(), c.getGreen(), c.getBlue());
        int count = Math.max(1, (int) (s.length / spacing));
        s.dh = new float[count];
        s.ds = new float[count];
        s.db = new float[count];
        s.dots = new AlcShape[count];
        s.dr = new float[count];
        s.kind = new int[count];
        s.style = canvas.getStyle();
        s.lineWidth = Math.max(1f, canvas.getLineWidth());
        for (int i = 0; i < count; i++) {
            s.dr[i] = random.nextFloat() * 6.283f;
            s.kind[i] = shape == MIXED ? random.nextInt(MIXED) : shape;
            // Fixed per-dot random offsets, scaled by Variation when drawn
            s.dh[i] = random.nextFloat() * 2 - 1;
            s.ds[i] = random.nextFloat() * 2 - 1;
            s.db[i] = random.nextFloat() * 2 - 1;
            AlcShape d = new AlcShape(new GeneralPath());
            d.setStyle(s.style == STYLE_STROKE ? STYLE_STROKE : STYLE_FILL);
            if (s.style == STYLE_STROKE) {
                d.setLineWidth(s.lineWidth);
            }
            s.dots[i] = d;
        }
        // Alchemy's current opacity setting, as applied to new shapes
        s.baseAlpha = s.dots[0].getAlpha();
        return s;
    }

    // ---------------------------------------------------------- Animation

    private void animate() {
        long now = AlcTime.ms();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;

        if (undone.none(strokes)) {
            return;
        }
        // Distance travelled this frame
        float move = 0;
        if (flow) {
            move += dt * speed * 4f * audio.getLevel();
        }
        int beatNow = audio.getBeatCount();
        int beats = Math.min(4, beatNow - lastBeatSeen);
        lastBeatSeen = beatNow;
        if (beat && beats > 0) {
            move += beats * spacing * (0.5f + speed / 100f);
        }
        float grow = 1f + (swell / 100f) * 1.5f * audio.getBass();
        if (spin > 0) {
            spinPhase += dt * spin / 100f * (0.6f + 6f * audio.getLevel());
        }

        // Drop strokes that undo/clear removed from the canvas
        IdentityHashMap<AlcShape, Boolean> onCanvas = AlcStrokeRecorder.onCanvas();
        List<AlcShape> remove = new ArrayList<AlcShape>();
        Iterator<Stroke> it = strokes.iterator();
        while (it.hasNext()) {
            Stroke s = it.next();
            boolean complete = true;
            for (AlcShape d : s.dots) {
                if (!onCanvas.containsKey(d)) {
                    complete = false;
                    break;
                }
            }
            if (!complete || (trail && s.age >= trailLength)) {
                if (!complete) {
                    undone.keep(s);
                }
                for (AlcShape d : s.dots) {
                    remove.add(d);
                }
                it.remove();
                continue;
            }
            updateStroke(s, move, grow);
        }
        if (!remove.isEmpty()) {
            IdentityHashMap<AlcShape, Boolean> gone = new IdentityHashMap<AlcShape, Boolean>();
            for (AlcShape d : remove) {
                gone.put(d, Boolean.TRUE);
            }
            Iterator<AlcShape> si = canvas.shapes.iterator();
            while (si.hasNext()) {
                if (gone.containsKey(si.next())) {
                    si.remove();
                }
            }
        }
        canvas.requestRedraw();
    }

    /** Dot size at a point of the stroke: light pressure small, firm pressure big */
    private float size(Stroke s, int k, float f, float base) {
        if (!pressure || s.ps == null) {
            return base;
        }
        float p = s.ps[k] + (s.ps[Math.min(k + 1, s.ps.length - 1)] - s.ps[k]) * f;
        return base * (0.3f + 1.4f * p);
    }

    /** Position, size and colour every dot of a stroke. */
    private void updateStroke(Stroke s, float move, float grow) {
        s.phase = (s.phase + move) % s.length;
        int count = s.dots.length;
        float gap = s.length / count;

        Color base = s.base;
        float fade = 1f;
        if (trail) {
            float t = trailLength > 1 ? Math.min(1f, s.age / (trailLength - 1)) : 1f;
            base = blend(s, t);
            fade = fadeLength > 0 ? Math.max(0f, Math.min(1f, (trailLength - s.age) / fadeLength)) : 1f;
        }
        float[] hsb = Color.RGBtoHSB(base.getRed(), base.getGreen(), base.getBlue(), null);
        float v = variation / 100f;
        int alpha = Math.round(s.baseAlpha * fade);
        float baseSize = dotSize * (grow <= 0 ? 1f : grow);

        for (int i = 0; i < count; i++) {
            float dist = (i * gap + s.phase) % s.length;
            int k = locate(s.cum, dist);
            float seg = s.cum[k + 1] - s.cum[k];
            float f = seg > 0 ? (dist - s.cum[k]) / seg : 0;
            float x = s.xs[k] + (s.xs[k + 1] - s.xs[k]) * f;
            float y = s.ys[k] + (s.ys[k + 1] - s.ys[k]) * f;
            double angle = Math.atan2(s.ys[k + 1] - s.ys[k], s.xs[k + 1] - s.xs[k]);
            float size = this.size(s, k, f, baseSize);

            GeneralPath path;
            int kind = s.kind == null ? DOT : s.kind[i];
            AlcShape d = s.dots[i];
            if (kind == DOT) {
                path = new GeneralPath(new Ellipse2D.Float(x - size / 2, y - size / 2, size, size));
                d.setPath(path);
                if (s.style != STYLE_STROKE) {
                    // stamped from a ready-made sprite (fast); the path stays for export
                    d.setDots(new float[]{x}, new float[]{y}, new float[]{size / 2}, new byte[]{AlcDotSprites.ELLIPSE}, 1, false);
                }
            } else {
                AffineTransform at = new AffineTransform();
                at.translate(x, y);
                // the shapes are drawn pointing right; upright ones point up
                at.rotate((follow ? angle : -Math.PI / 2) + (spin > 0 ? spinPhase + s.dr[i] : 0));
                at.scale(size, size);
                path = new GeneralPath(at.createTransformedShape(unit(kind)));
                d.setPath(path);
            }

            // Subtle: shades (brightness/saturation). Wild: neighbouring hues too.
            float h = hsb[0] + s.dh[i] * 0.12f * v * v;
            float sat = clamp(hsb[1] + s.ds[i] * 0.45f * v);
            float bri = clamp(hsb[2] + s.db[i] * 0.45f * v);
            d.setAlpha(alpha);
            d.setColor(Color.getHSBColor(h - (float) Math.floor(h), sat, bri));
        }
    }

    private static final GeneralPath[] UNITS = new GeneralPath[SHAPES.length];

    /** Each shape about 1 across, centred on 0,0, pointing right (+x) */
    private static GeneralPath unit(int kind) {
        GeneralPath p = UNITS[kind];
        if (p != null) {
            return p;
        }
        p = new GeneralPath(GeneralPath.WIND_NON_ZERO);
        String name = SHAPES[kind];
        if (name.equals("Dash")) {
            p.append(new RoundRectangle2D.Float(-1.1f, -0.3f, 2.2f, 0.6f, 0.6f, 0.6f), false);
        } else if (name.equals("Triangle")) {
            polygon(p, 3, 0.62f, 0);
        } else if (name.equals("Square")) {
            p.append(new java.awt.geom.Rectangle2D.Float(-0.45f, -0.45f, 0.9f, 0.9f), false);
        } else if (name.equals("Rectangle")) {
            p.append(new java.awt.geom.Rectangle2D.Float(-0.65f, -0.38f, 1.3f, 0.76f), false);
        } else if (name.equals("Rhombus")) {
            p.moveTo(0.7f, 0);
            p.lineTo(0, 0.42f);
            p.lineTo(-0.7f, 0);
            p.lineTo(0, -0.42f);
            p.closePath();
        } else if (name.equals("Pentagon")) {
            polygon(p, 5, 0.55f, 0);
        } else if (name.equals("Hexagon")) {
            polygon(p, 6, 0.55f, 0);
        } else if (name.equals("Octagon")) {
            polygon(p, 8, 0.55f, (float) (Math.PI / 8));
        } else if (name.startsWith("Star")) {
            int n = Integer.parseInt(name.substring(5).trim());
            // fewer points need a thinner waist to still read as a star
            float inner = n == 2 ? 0.12f : n == 3 ? 0.2f : n == 4 ? 0.22f : 0.26f;
            float outer = n == 2 ? 0.75f : 0.62f;
            for (int k = 0; k < n * 2; k++) {
                double a = Math.PI * k / n;
                float r = k % 2 == 0 ? outer : inner;
                float px = (float) (Math.cos(a) * r), py = (float) (Math.sin(a) * r);
                if (k == 0) {
                    p.moveTo(px, py);
                } else {
                    p.lineTo(px, py);
                }
            }
            p.closePath();
        } else if (name.equals("Vesica")) {
            // the lens where two equal circles overlap, its points along the stroke
            float a = 0.7f, b = 0.4f;
            float r = (a * a + b * b) / (2 * b), cy = b - r;
            double half = Math.asin(a / r);
            int steps = 16;
            for (int k = 0; k <= steps; k++) {
                double t = -half + 2 * half * k / steps;
                float px = (float) (r * Math.sin(t)), py = (float) (cy + r * Math.cos(t));
                if (k == 0) {
                    p.moveTo(px, py);
                } else {
                    p.lineTo(px, py);
                }
            }
            for (int k = 0; k <= steps; k++) {
                double t = half - 2 * half * k / steps;
                p.lineTo((float) (r * Math.sin(t)), (float) (-cy - r * Math.cos(t)));
            }
            p.closePath();
        } else if (name.equals("Heart")) {
            int steps = 40;
            for (int k = 0; k <= steps; k++) {
                double t = 2 * Math.PI * k / steps;
                float hx = (float) (16 * Math.pow(Math.sin(t), 3)) / 32f;
                float hy = (float) (13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t)) / 32f;
                // the heart's tip points right (along the stroke)
                float px = -hy, py = hx;
                if (k == 0) {
                    p.moveTo(px, py);
                } else {
                    p.lineTo(px, py);
                }
            }
            p.closePath();
        } else if (name.equals("Cross")) {
            float w = 0.17f, l = 0.5f;
            p.moveTo(-w, -l);
            p.lineTo(w, -l);
            p.lineTo(w, -w);
            p.lineTo(l, -w);
            p.lineTo(l, w);
            p.lineTo(w, w);
            p.lineTo(w, l);
            p.lineTo(-w, l);
            p.lineTo(-w, w);
            p.lineTo(-l, w);
            p.lineTo(-l, -w);
            p.lineTo(-w, -w);
            p.closePath();
        } else {
            p.append(new Ellipse2D.Float(-0.5f, -0.5f, 1, 1), false);
        }
        UNITS[kind] = p;
        return p;
    }

    /** A regular polygon with a corner pointing right (turned by rot) */
    private static void polygon(GeneralPath p, int n, float r, float rot) {
        for (int k = 0; k < n; k++) {
            double a = rot + 2 * Math.PI * k / n;
            float px = (float) (Math.cos(a) * r), py = (float) (Math.sin(a) * r);
            if (k == 0) {
                p.moveTo(px, py);
            } else {
                p.lineTo(px, py);
            }
        }
        p.closePath();
    }

    private static int locate(float[] cum, float dist) {
        int lo = 0, hi = cum.length - 2;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (cum[mid] <= dist) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return lo;
    }

    private static float clamp(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    /** A stroke's own Start/End, captured when it was drawn */
    private static Color blend(Stroke s, float t) {
        return blend(s.start, s.end, s.rainbow, t);
    }

    private Color blend(float t) {
        return blend(startColor, endColor, rainbow, t);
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
