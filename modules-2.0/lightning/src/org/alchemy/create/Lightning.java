/*
 * Lightning - a module for Kinseam (http://al.chemy.org)
 *
 * Draw a stroke and lightning strikes along it on the beat: a jagged, forking
 * bolt from where you started to where you finished, with a bright core and a
 * coloured halo. Just click (no drag) and the bolt comes down from the top of
 * the canvas to that point.
 *   Kick / Snare / Hat - which drums make it strike
 *   Hold   - the last bolt stays on screen (Dendrite look) instead of fading
 *   Flicker - the bolt re-strikes a few times as it fades, like real lightning
 *   Electric - blue-white core with a violet halo (off: Alchemy's colour)
 * Every stroke keeps striking until Freeze (Enter / MIDI / toolbar), which
 * bakes the bolts that are on screen at that moment.
 * Glow: Resolume's Bloom on the Spout layer makes the halo sing.
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.prefs.Preferences;
import javax.swing.ImageIcon;
import javax.swing.JColorChooser;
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

public class Lightning extends AlcModule implements AlcConstants {

    // ----------------------------------------------------------- Settings
    private boolean onKick = true, onSnare = true, onHat = false;
    private int chaos = 45;         // how wild the bolt wanders
    private int branches = 40;      // how much it forks
    private int width = 3;          // core width, px
    private int fade = 35;          // fade time, x10 ms
    private boolean hold = false;
    private boolean flicker = true;
    private boolean electric = true;
    private boolean halo = true;
    // Colours (recovered from the Dec 2 build): Electric uses Core and Glow, both remembered
    private final Preferences prefs = Preferences.userRoot().node("org/alchemy/lightning");
    private Color coreCol = new Color(prefs.getInt("core", new Color(235, 245, 255).getRGB()));
    private Color glowCol = new Color(prefs.getInt("glow", new Color(120, 90, 255).getRGB()));
    private int hue = 0;             // shift round the colour wheel, degrees
    private boolean cycle = false;   // a little further round on every strike
    private float cycleHue = 0;
    private AlcSubToggleButton electricButton;

    // -------------------------------------------------------------- State
    private static class Bolt {

        final List<AlcShape> shapes = new ArrayList<AlcShape>();
        final List<Integer> alphas = new ArrayList<Integer>();
        float age;
    }

    private static class Arc {

        float[] gx, gy;            // guide line
        Bolt bolt;                 // the bolt on screen, if any
        boolean hold, flicker, electric, halo;
        Color color;
        int fade, width, chaos, branches;
        AlcShape anchor;           // invisible marker to notice undo / clear
    }
    private final List<Arc> arcs = new ArrayList<Arc>();
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Arc> undone = new AlcUndone<Arc>() {

        @Override
        protected AlcShape anchor(Arc a) {
            return a.anchor;
        }

        /** its old bolt goes; the next hit strikes a new one */
        @Override
        protected void back(Arc a) {
            if (a.bolt != null) {
                canvas.shapes.removeAll(a.bolt.shapes);
                a.bolt = null;
            }
        }
    };
    private final List<Point2D.Float> drawing = new ArrayList<Point2D.Float>();
    private AlcShape preview;
    private final Random random = new Random();
    private int lastKick, lastSnare, lastHat;
    private long lastFrame;
    private AlcToolBarSubSection subToolBarSection;
    private Timer timer;

    public Lightning() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastKick = audio.getKickCount();
        lastSnare = audio.getSnareCount();
        lastHat = audio.getHatCount();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                // Keep visible bolts exactly as they are; drop ones that have faded out
                IdentityHashMap<AlcShape, Boolean> gone = new IdentityHashMap<AlcShape, Boolean>();
                for (Arc a : arcs) {
                    gone.put(a.anchor, Boolean.TRUE);
                    if (a.bolt != null) {
                        for (AlcShape s : a.bolt.shapes) {
                            if (s.getAlpha() < 10) {
                                gone.put(s, Boolean.TRUE);
                            }
                        }
                    }
                }
                removeShapes(gone);
                arcs.clear();
                undone.clear();
            }
        });
        timer = new AlcClockTimer(16, new ActionListener() {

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
        undone.cleared(arcs);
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
        subToolBarSection.add(toggle("Kick", "Strike on kick drums", onKick, new IntSetter() {

            public void set(int v) {
                onKick = v == 1;
            }
        }));
        subToolBarSection.add(toggle("Snare", "Strike on snares and claps", onSnare, new IntSetter() {

            public void set(int v) {
                onSnare = v == 1;
            }
        }));
        subToolBarSection.add(toggle("Hat", "Strike on hi-hats", onHat, new IntSetter() {

            public void set(int v) {
                onHat = v == 1;
            }
        }));
        subToolBarSection.add(slider("Chaos", "How wildly the bolt wanders from your stroke", 0, 100, chaos, new IntSetter() {

            public void set(int v) {
                chaos = v;
            }
        }));
        subToolBarSection.add(slider("Forks", "How much the bolt branches", 0, 100, branches, new IntSetter() {

            public void set(int v) {
                branches = v;
            }
        }));
        subToolBarSection.add(slider("Width", "Width of the bolt core, px", 1, 15, width, new IntSetter() {

            public void set(int v) {
                width = v;
            }
        }));
        subToolBarSection.add(slider("Fade", "How long a bolt stays lit (x10 ms)", 5, 200, fade, new IntSetter() {

            public void set(int v) {
                fade = v;
            }
        }));
        subToolBarSection.add(toggle("Hold", "Keep the last bolt on screen instead of fading (new strokes)", hold, new IntSetter() {

            public void set(int v) {
                hold = v == 1;
            }
        }));
        subToolBarSection.add(toggle("Flicker", "Re-strike a few times while fading, like real lightning", flicker, new IntSetter() {

            public void set(int v) {
                flicker = v == 1;
            }
        }));
        electricButton = toggle("Electric", "Use the Core and Glow colours (off: Kinseam's colour)", electric, new IntSetter() {

            public void set(int v) {
                electric = v == 1;
                recolourLive();
            }
        });
        subToolBarSection.add(electricButton);
        subToolBarSection.add(colourButton("Core", "Colour of the bolt's bright core (turns Electric on)", true));
        subToolBarSection.add(colourButton("Glow", "Colour of the halo around the bolt (turns Electric on)", false));
        subToolBarSection.add(slider("Hue", "Shift the bolt colour round the colour wheel (0 = no shift)", 0, 360, hue, new IntSetter() {

            public void set(int v) {
                hue = v;
                recolourLive();
            }
        }));
        subToolBarSection.add(toggle("Cycle", "Change colour a little on every strike", cycle, new IntSetter() {

            public void set(int v) {
                cycle = v == 1;
            }
        }));
        subToolBarSection.add(toggle("Halo", "Soft wide glow around the bolt", halo, new IntSetter() {

            public void set(int v) {
                halo = v == 1;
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
        List<Point2D.Float> line = new ArrayList<Point2D.Float>(drawing);
        drawing.clear();
        if (line.isEmpty()) {
            return;
        }
        float len = 0;
        for (int i = 1; i < line.size(); i++) {
            len += line.get(i).distance(line.get(i - 1));
        }
        if (len < 15) {
            // A click: strike down from the top of the canvas
            Point2D.Float target = line.get(0);
            line.clear();
            line.add(new Point2D.Float(target.x + (random.nextFloat() - 0.5f) * 200, 0));
            line.add(target);
        }
        Arc a = new Arc();
        List<Point2D.Float> g = resample(line, 5);
        a.gx = new float[g.size()];
        a.gy = new float[g.size()];
        for (int i = 0; i < g.size(); i++) {
            a.gx[i] = g.get(i).x;
            a.gy[i] = g.get(i).y;
        }
        a.hold = hold;
        a.flicker = flicker;
        a.electric = electric;
        a.halo = halo;
        a.color = canvas.getColor();
        a.fade = fade;
        a.width = width;
        a.chaos = chaos;
        a.branches = branches;
        a.anchor = new AlcShape(new GeneralPath());
        a.anchor.setAlpha(0);
        canvas.shapes.add(a.anchor);
        arcs.add(a);
        strike(a, 1f);
        canvas.requestRedraw();
    }

    private List<Point2D.Float> resample(List<Point2D.Float> pts, float step) {
        List<Point2D.Float> out = new ArrayList<Point2D.Float>();
        out.add(pts.get(0));
        float carry = 0;
        for (int i = 1; i < pts.size(); i++) {
            Point2D.Float a = pts.get(i - 1), b = pts.get(i);
            float d = (float) a.distance(b);
            if (d <= 0) {
                continue;
            }
            float pos = step - carry;
            while (pos <= d) {
                float t = pos / d;
                out.add(new Point2D.Float(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t));
                pos += step;
            }
            carry = d - (pos - step);
        }
        Point2D.Float last = pts.get(pts.size() - 1);
        if (out.get(out.size() - 1).distance(last) > 0.5) {
            out.add(last);
        }
        return out;
    }

    // ----------------------------------------------------------- The bolt

    /** Replace the arc's bolt with a fresh one. */
    private void strike(Arc a, float strength) {
        IdentityHashMap<AlcShape, Boolean> gone = new IdentityHashMap<AlcShape, Boolean>();
        if (a.bolt != null) {
            for (AlcShape s : a.bolt.shapes) {
                gone.put(s, Boolean.TRUE);
            }
        }
        removeShapes(gone);

        Bolt b = new Bolt();
        GeneralPath[] core = {new GeneralPath(), new GeneralPath(), new GeneralPath()};
        float[] xs = a.gx.clone(), ys = a.gy.clone();
        displace(xs, ys, a.chaos);
        add(core[0], xs, ys);
        fork(a, core, xs, ys, 1);

        if (cycle) {
            cycleHue = (cycleHue + 29) % 360;
        }
        Color[] cols = colours(a);
        Color coreColor = cols[0], haloColor = cols[1];
        int baseAlpha = Math.min(255, Math.round(255 * Math.min(1f, 0.6f + 0.4f * strength)));
        float w = a.width * (0.7f + 0.5f * Math.min(1.5f, strength));
        for (int d = 2; d >= 0; d--) {
            float dw = w * (d == 0 ? 1f : d == 1 ? 0.55f : 0.32f);
            if (a.halo) {
                b.shapes.add(stroke(core[d], haloColor, 40, dw * 5));
                b.alphas.add(40);
                b.shapes.add(stroke(core[d], haloColor, 90, dw * 2.4f));
                b.alphas.add(90);
            }
            b.shapes.add(stroke(core[d], coreColor, baseAlpha, dw));
            b.alphas.add(baseAlpha);
        }
        // Insert the bolt just above the arc's anchor, so newer strokes stay on top
        int idx = canvas.shapes.indexOf(a.anchor);
        canvas.shapes.addAll(idx < 0 ? canvas.shapes.size() : idx + 1, b.shapes);
        a.bolt = b;
    }

    // ------------------------------------------------------------ colours

    /** Core and halo colours for an arc: Electric's own pair or the drawing colour, then the hue shift */
    private Color[] colours(Arc a) {
        Color core, glow;
        if (electric) {
            core = coreCol;
            glow = glowCol;
        } else {
            core = brighter(a.color);
            glow = a.color;
        }
        float shift = (hue + cycleHue) / 360f;
        if (shift % 1f != 0f) {
            core = shiftHue(core, shift);
            glow = shiftHue(glow, shift);
        }
        return new Color[]{core, glow};
    }

    private static Color shiftHue(Color c, float by) {
        float[] hsb = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
        float h = (hsb[0] + by) % 1f;
        return Color.getHSBColor(h < 0 ? h + 1 : h, hsb[1], hsb[2]);
    }

    /** Recolour the bolts already on screen after a colour change */
    private void recolourLive() {
        for (Arc a : arcs) {
            if (a.bolt == null) {
                continue;
            }
            Color[] cols = colours(a);
            for (int i = 0; i < a.bolt.shapes.size(); i++) {
                AlcShape s = a.bolt.shapes.get(i);
                int alpha = s.getAlpha();
                boolean isCore = a.bolt.alphas.get(i) > 90 || !a.halo;
                s.setColor(isCore ? cols[0] : cols[1]);
                s.setAlpha(alpha);
            }
        }
        canvas.requestRedraw();
    }

    /** A small square of colour for the Core / Glow buttons */
    private static ImageIcon swatch(Color c) {
        BufferedImage im = new BufferedImage(14, 14, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = im.createGraphics();
        g.setColor(new Color(90, 90, 100));
        g.fillRect(0, 0, 14, 14);
        g.setColor(c);
        g.fillRect(1, 1, 12, 12);
        g.dispose();
        return new ImageIcon(im);
    }

    private AlcSubButton colourButton(final String name, String tip, final boolean core) {
        final AlcSubButton b = new AlcSubButton(name);
        b.setIcon(swatch(core ? coreCol : glowCol));
        b.setToolTipText(tip);
        b.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                Color c = JColorChooser.showDialog(b, "Lightning " + name + " colour", core ? coreCol : glowCol);
                if (c == null) {
                    return;
                }
                if (core) {
                    coreCol = c;
                    prefs.putInt("core", c.getRGB());
                } else {
                    glowCol = c;
                    prefs.putInt("glow", c.getRGB());
                }
                b.setIcon(swatch(c));
                if (!electric && electricButton != null) {
                    electricButton.doClick();   // choosing a colour means using it
                }
                recolourLive();
            }
        });
        return b;
    }

    private AlcShape stroke(GeneralPath p, Color c, int alpha, float w) {
        AlcShape s = new AlcShape(new GeneralPath(p));
        s.setStyle(STYLE_STROKE);
        s.setLineWidth(Math.max(0.5f, w));
        s.setColor(c);
        s.setAlpha(alpha);
        return s;
    }

    private static Color brighter(Color c) {
        float[] hsb = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
        return Color.getHSBColor(hsb[0], hsb[1] * 0.35f, Math.min(1f, hsb[2] * 0.4f + 0.7f));
    }

    private static void add(GeneralPath p, float[] xs, float[] ys) {
        p.moveTo(xs[0], ys[0]);
        for (int i = 1; i < xs.length; i++) {
            p.lineTo(xs[i], ys[i]);
        }
    }

    /** Fractal (midpoint displacement) jaggedness across the line; the ends stay put. */
    private void displace(float[] xs, float[] ys, int chaosAmount) {
        int n = xs.length;
        if (n < 3) {
            return;
        }
        float[] off = new float[n];
        float total = 0;
        for (int i = 1; i < n; i++) {
            total += Math.hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1]);
        }
        float rough = chaosAmount / 100f * 0.3f;
        subdivide(off, 0, n - 1, total * rough);
        // a little extra per-point crackle
        for (int i = 1; i < n - 1; i++) {
            off[i] += (random.nextFloat() - 0.5f) * chaosAmount * 0.12f;
        }
        float[] ox = xs.clone(), oy = ys.clone();
        for (int i = 0; i < n; i++) {
            int i0 = Math.max(0, i - 1), i1 = Math.min(n - 1, i + 1);
            float dx = ox[i1] - ox[i0], dy = oy[i1] - oy[i0];
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            if (len < 1e-3f) {
                continue;
            }
            xs[i] = ox[i] - dy / len * off[i];
            ys[i] = oy[i] + dx / len * off[i];
        }
    }

    private void subdivide(float[] off, int a, int b, float scale) {
        if (b - a < 2) {
            return;
        }
        int m = (a + b) / 2;
        off[m] = (off[a] + off[b]) / 2 + (random.nextFloat() * 2 - 1) * scale;
        subdivide(off, a, m, scale * 0.62f);
        subdivide(off, m, b, scale * 0.62f);
        // linear fill between computed points happens through recursion down to 1 apart
    }

    private void fork(Arc a, GeneralPath[] layers, float[] xs, float[] ys, int depth) {
        if (depth > 2 || a.branches == 0) {
            return;
        }
        int n = xs.length;
        float chance = a.branches / 100f * (depth == 1 ? 0.09f : 0.05f);
        for (int i = 2; i < n - 3; i++) {
            if (random.nextFloat() >= chance) {
                continue;
            }
            // head roughly the way the bolt travels, turned off to one side
            int j = Math.min(n - 1, i + 6);
            double dir = Math.atan2(ys[j] - ys[i], xs[j] - xs[i])
                    + (random.nextBoolean() ? 1 : -1) * Math.toRadians(20 + random.nextFloat() * 40);
            float remaining = (n - i) * 5f;
            float len = Math.max(15f, remaining * (0.15f + random.nextFloat() * 0.3f) / depth);
            int m = Math.max(3, (int) (len / 5));
            float[] bx = new float[m], by = new float[m];
            for (int k = 0; k < m; k++) {
                bx[k] = xs[i] + (float) Math.cos(dir) * k * 5;
                by[k] = ys[i] + (float) Math.sin(dir) * k * 5;
            }
            displace(bx, by, Math.min(100, a.chaos + 20));
            // keep the fork joined to the bolt at its root (displace pins both ends; free the tip)
            add(layers[depth], bx, by);
            fork(a, layers, bx, by, depth + 1);
        }
    }

    // ---------------------------------------------------------- Animation

    private void animate() {
        long now = AlcTime.ms();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;

        int k = audio.getKickCount(), s = audio.getSnareCount(), h = audio.getHatCount();
        boolean hit = (onKick && k != lastKick) || (onSnare && s != lastSnare) || (onHat && h != lastHat);
        float strength = (k != lastKick || s != lastSnare) ? 1f : 0.6f;
        lastKick = k;
        lastSnare = s;
        lastHat = h;
        if (undone.none(arcs)) {
            return;
        }

        IdentityHashMap<AlcShape, Boolean> onCanvas = AlcStrokeRecorder.onCanvas();
        boolean changed = false;
        if (hit) {
            // Kinseam: the old bolts leave the canvas together (one at a time took far too long with many arcs)
            IdentityHashMap<AlcShape, Boolean> old = new IdentityHashMap<AlcShape, Boolean>();
            for (Arc a : arcs) {
                if (a.bolt != null) {
                    for (AlcShape sh : a.bolt.shapes) {
                        old.put(sh, Boolean.TRUE);
                    }
                    a.bolt = null;
                }
            }
            removeShapes(old);
        }
        Iterator<Arc> it = arcs.iterator();
        while (it.hasNext()) {
            Arc a = it.next();
            if (!onCanvas.containsKey(a.anchor)) {
                undone.keep(a);
                // undone or cleared: take its bolt with it
                if (a.bolt != null) {
                    IdentityHashMap<AlcShape, Boolean> gone = new IdentityHashMap<AlcShape, Boolean>();
                    for (AlcShape sh : a.bolt.shapes) {
                        gone.put(sh, Boolean.TRUE);
                    }
                    removeShapes(gone);
                }
                it.remove();
                changed = true;
                continue;
            }
            if (hit) {
                strike(a, strength);
                changed = true;
                continue;
            }
            Bolt b = a.bolt;
            if (b == null || a.hold) {
                continue;
            }
            b.age += dt;
            float life = a.fade / 100f;
            float t = b.age / life;
            float alpha = (float) Math.max(0, Math.exp(-3.2f * t));
            if (a.flicker && t < 0.6f) {
                // a couple of quick re-strikes
                float f = (float) Math.sin(t * 40);
                alpha *= f > 0.3f ? 1f : 0.35f;
            }
            if (t >= 1f) {
                alpha = 0;
            }
            for (int i = 0; i < b.shapes.size(); i++) {
                b.shapes.get(i).setAlpha(Math.round(b.alphas.get(i) * alpha));
            }
            changed = true;
        }
        if (changed) {
            canvas.requestRedraw();
        }
    }

    private void removeShapes(IdentityHashMap<AlcShape, Boolean> gone) {
        if (gone.isEmpty()) {
            return;
        }
        Iterator<AlcShape> si = canvas.shapes.iterator();
        while (si.hasNext()) {
            if (gone.containsKey(si.next())) {
                si.remove();
            }
        }
    }
}
