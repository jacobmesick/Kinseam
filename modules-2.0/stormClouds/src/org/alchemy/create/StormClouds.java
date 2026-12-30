/*
 * Storm Clouds - a module for Kinseam (http://al.chemy.org)
 *
 * Draw and a bank of cumulus clouds billows up along your stroke: lumpy,
 * cauliflower-topped towers on flat dark bases, with paler tops. When the music plays,
 * lightning flickers inside them - a kick lights up one part of a cloud from
 * within, a snare another - with a quick double flicker like the real thing.
 * Now and then (Bolts) a jagged fork drops out of the cloud's belly.
 * The clouds slowly churn (Boil) while the music plays.
 * Freeze bakes the clouds as they are.
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.GeneralPath;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import javax.swing.Timer;
import org.alchemy.core.*;

public class StormClouds extends AlcModule implements AlcConstants {

    // ---- Settings
    private int size = 55;       // cloud puff size
    private int storm = 50;      // how often clouds flash with the music
    private int flash = 70;      // how bright the flashes are
    private int bolts = 25;      // chance a flash drops a bolt, %
    private int boil = 30;       // slow churning of the billows
    private int depth = 60;      // how strongly near billows stand out from far ones
    private int puffy = 60;      // cauliflower detail on the tops
    private int rough = 35;      // noise on the billow edges
    private boolean flatBase = true;
    // layers, back to front: belly shadow, haze, then three depth bands (far, middle, near) each with
    // a contact-shadow rim, a top-lit body and a highlight; then the lightning glow and the bolt
    private static final int SHADOW = 0, HAZE = 1, BANDS = 3, GLOWOUT = 2 + BANDS * 3, GLOW = GLOWOUT + 1, BOLT = GLOW + 1, LAYERS = BOLT + 1;
    private static final int BODY = body(1);   // the layer used to tell whether a cloud is still on the canvas

    private static int rim(int band) {
        return 2 + band * 3;
    }

    private static int body(int band) {
        return 3 + band * 3;
    }

    private static int light(int band) {
        return 4 + band * 3;
    }

    private static final class Billow {

        /** what its edges' noise is made of, kept while it holds (Edge) */
        final Edge[] edges = new Edge[EDGES];
        float x, y, r, phase, base, seed, depth;
        int puff;
        boolean sub;
    }

    private static final class Cloud {

        final List<Billow> billows = new ArrayList<Billow>();
        final List<float[]> puffs = new ArrayList<float[]>();   // centre x, y, size
        final AlcShape[] shapes = new AlcShape[LAYERS];
        final int[] baseAlpha = new int[LAYERS];
        // the flash going on now
        float flashT = 99, flashStrength;
        int flashPuff = -1;
        float boltT = 99;
        float time;
        float[] hsb;
        int alpha;
        boolean dirty = true;
    }
    private final List<Cloud> live = new ArrayList<Cloud>();
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Cloud> undone = new AlcUndone<Cloud>() {

        @Override
        protected AlcShape anchor(Cloud c) {
            return c.shapes[BODY];
        }
    };
    private Cloud drawing;
    private float lastX, lastY, carry;
    private final Random rnd = new Random();
    private Timer timer;
    private long lastFrame;
    private int lastKick, lastSnare;
    private AlcToolBarSubSection subToolBarSection;

    public StormClouds() {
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
                for (Cloud c : live) {
                    c.flashT = 99;
                    c.boltT = 99;
                    rebuild(c);
                }
                live.clear();
                undone.clear();
                canvas.requestRedraw();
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
        undone.cleared(live);
    }

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);
        subToolBarSection.add(AlcSubControls.slider("Size", "Size of the cloud puffs, px", 8, 160, size, new AlcSubControls.Setter() {

            public void set(int v) {
                size = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Storm", "How often the clouds flash with the music", 0, 100, storm, new AlcSubControls.Setter() {

            public void set(int v) {
                storm = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Flash", "How bright the lightning inside the clouds is", 0, 100, flash, new AlcSubControls.Setter() {

            public void set(int v) {
                flash = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Bolts", "Chance a flash drops a bolt from the cloud, %", 0, 100, bolts, new AlcSubControls.Setter() {

            public void set(int v) {
                bolts = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Puffy", "Cauliflower billows on the cloud tops", 0, 100, puffy, new AlcSubControls.Setter() {

            public void set(int v) {
                puffy = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Rough", "Noise on the cloud edges", 0, 100, rough, new AlcSubControls.Setter() {

            public void set(int v) {
                rough = v;
                for (Cloud c : live) {
                    c.dirty = true;
                }
            }
        }));
        subToolBarSection.add(AlcSubControls.toggle("Flat Base", "Cumulus clouds sit on a flat, darker base", flatBase, new AlcSubControls.Setter() {

            public void set(int v) {
                flatBase = v == 1;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Depth", "How much near billows stand out from far ones - shading, contact shadows and highlights", 0, 100, depth, new AlcSubControls.Setter() {

            public void set(int v) {
                depth = v;
                for (Cloud c : live) {
                    c.dirty = true;
                }
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Boil", "How much the billows roll and breathe - slow on its own, faster with the music", 0, 100, boil, new AlcSubControls.Setter() {

            public void set(int v) {
                boil = v;
            }
        }));
    }

    // ------------------------------------------------------------ drawing

    @Override
    public void mousePressed(MouseEvent e) {
        Cloud c = new Cloud();
        Color base = canvas.getColor();
        int a = canvas.getAlpha();
        float[] hsb = Color.RGBtoHSB(base.getRed(), base.getGreen(), base.getBlue(), null);
        c.hsb = hsb;
        c.alpha = a;
        for (int k = 0; k < LAYERS; k++) {
            Color col = k == SHADOW ? Color.getHSBColor(hsb[0], hsb[1], hsb[2] * 0.35f)
                    : k == HAZE ? Color.getHSBColor(hsb[0], hsb[1], hsb[2] * 0.8f)
                    : k == GLOWOUT ? new Color(190, 186, 255)   // lightning light spreading through the cloud
                    : k == GLOW ? new Color(240, 238, 255)
                    : k == BOLT ? new Color(246, 244, 255) : base;
            float al = k == SHADOW ? 0.6f : k == HAZE ? 0.12f : k < GLOWOUT ? 1f : 0f;
            c.baseAlpha[k] = Math.round(a * al);
            int style = k == BOLT ? STYLE_STROKE : STYLE_FILL;
            c.shapes[k] = new AlcShape(new GeneralPath(), col, c.baseAlpha[k], style, k == BOLT ? 2.2f : 1);
            canvas.createShapes.add(c.shapes[k]);
        }
        drawing = c;
        lastX = e.getX();
        lastY = e.getY();
        carry = 0;
        addPuff(c, lastX, lastY);
        rebuild(c);
        canvas.redraw();
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        if (drawing == null) {
            return;
        }
        float x = e.getX(), y = e.getY();
        float dx = x - lastX, dy = y - lastY, d = (float) Math.hypot(dx, dy);
        if (d < 1) {
            return;
        }
        float step = Math.max(4, size * 0.55f);
        float t = step - carry;
        while (t <= d) {
            addPuff(drawing, lastX + dx * t / d, lastY + dy * t / d);
            t += step;
        }
        carry = d - (t - step);
        lastX = x;
        lastY = y;
        rebuild(drawing);
        canvas.redraw();
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        if (drawing == null) {
            return;
        }
        live.add(drawing);
        drawing = null;
        canvas.commitShapes();
        canvas.redraw();
    }

    /** One puff: a cumulus cluster - billows heaped up from a flat base, more and more piled on top */
    private void addPuff(Cloud c, float x, float y) {
        int idx = c.puffs.size();
        float s = size * (0.7f + rnd.nextFloat() * 0.6f);
        c.puffs.add(new float[]{x, y, s});
        float base = flatBase ? y + s * 0.3f : Float.MAX_VALUE;
        // congestus towers are common in cumulus: piles that grow up and get narrower
        boolean tower = rnd.nextFloat() < 0.3f;
        int n = tower ? 5 + rnd.nextInt(3) : 3 + rnd.nextInt(3);
        float lift = 0;
        List<Billow> mains = new ArrayList<Billow>();
        for (int i = 0; i < n; i++) {
            Billow b = new Billow();
            float ang = (float) (Math.PI + rnd.nextFloat() * Math.PI);
            float dist = s * (0.15f + rnd.nextFloat() * 0.6f);
            if (tower) {
                lift += s * (0.12f + rnd.nextFloat() * 0.14f);
            }
            b.x = x + (float) Math.cos(ang) * dist * 1.3f * (tower ? 1 - 0.04f * i : 1);
            b.y = y + (float) Math.sin(ang) * dist * 0.85f - lift;
            b.r = s * (0.34f + rnd.nextFloat() * 0.4f) * (tower ? 1.1f - 0.05f * i : 1);
            b.phase = rnd.nextFloat() * 6.283f;
            b.seed = rnd.nextFloat() * 500;
            // each billow's own underside is flattened, so the base stays smooth along the stroke
            b.base = flatBase ? Math.min(base, b.y + b.r * 0.55f) : base;
            b.puff = idx;
            // towers lean towards you as they climb, so their tops overlap the billows behind
            b.depth = tower ? Math.min(1, 0.25f + 0.12f * i + rnd.nextFloat() * 0.3f) : rnd.nextFloat();
            c.billows.add(b);
            mains.add(b);
        }
        Billow belly = new Billow();
        belly.x = x + (rnd.nextFloat() - 0.5f) * s * 0.3f;
        belly.y = y + s * 0.1f;
        belly.r = s * 0.55f;
        belly.phase = rnd.nextFloat() * 6.283f;
        belly.seed = rnd.nextFloat() * 500;
        belly.base = base;
        belly.puff = idx;
        belly.depth = 0;
        c.billows.add(belly);
        // cauliflower: small billows bubbling up round the top edge of each big one
        int subs = Math.round(puffy / 100f * 3);
        for (Billow m : mains) {
            for (int k = 0; k < subs; k++) {
                Billow sb = new Billow();
                float ang = (float) (Math.PI * (1.2 + rnd.nextFloat() * 0.6));   // the top of the dome
                float rr = m.r * (0.32f + rnd.nextFloat() * 0.22f);
                sb.x = m.x + (float) Math.cos(ang) * (m.r - rr * 0.6f);
                sb.y = m.y + (float) Math.sin(ang) * (m.r - rr * 0.6f);
                sb.r = rr;
                sb.phase = rnd.nextFloat() * 6.283f;
                sb.seed = rnd.nextFloat() * 500;
                sb.base = Float.MAX_VALUE;   // the cauliflower tops stay round
                sb.puff = idx;
                sb.sub = true;
                // cauliflower bubbles sit just in front of the billow they grow from
                sb.depth = Math.min(1, m.depth + 0.2f + rnd.nextFloat() * 0.25f);
                c.billows.add(sb);
            }
        }
        c.dirty = true;
    }

    // ------------------------------------------------------------ storm

    private long frameNo;

    private void animate() {
        long now = AlcTime.ms();
        float dt = Math.min(0.05f, (now - lastFrame) / 1000f);
        lastFrame = now;
        int k = audio.getKickCount(), sn = audio.getSnareCount();
        boolean kick = k != lastKick, snare = sn != lastSnare;
        lastKick = k;
        lastSnare = sn;
        if (undone.none(live)) {
            return;
        }
        float level = audio.getLevel();
        boolean playing = level > 0.02f || kick || snare;
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        float p = storm / 100f;
        boolean changed = false;
        final List<Cloud> todo = new ArrayList<Cloud>();
        // Kinseam: billowing is slow - a cloud that is only boiling is rebuilt every other frame,
        // half the clouds on even frames and half on odd, so each frame does half the work
        frameNo++;
        int idx = 0;
        Iterator<Cloud> it = live.iterator();
        while (it.hasNext()) {
            Cloud c = it.next();
            boolean myTurn = ((frameNo + idx++) & 1) == 0;
            if (!on.containsKey(c.shapes[BODY])) {
                undone.keep(c);
                it.remove();
                continue;
            }
            // which hits light this cloud: kicks strongly, snares softer, loud passages flicker
            if (kick && rnd.nextFloat() < 0.25f + 0.75f * p) {
                strike(c, 1f);
            } else if (snare && rnd.nextFloat() < 0.15f + 0.6f * p) {
                strike(c, 0.65f);
            } else if (level > 0.5f && rnd.nextFloat() < p * 0.02f) {
                strike(c, 0.4f);
            }
            boolean active = c.flashT < 0.6f || c.boltT < 0.3f;
            c.flashT += dt;
            c.boltT += dt;
            if (boil > 0) {
                c.time += dt * (0.35f + (playing ? 0.4f + level * 1.5f : 0));
                c.dirty = true;
            }
            // Kinseam: while the last frame is still waiting to be drawn, keep the clock running
            // but don't rebuild the outlines yet (they would be replaced unseen)
            if ((active || c.dirty && myTurn) && !canvas.isFramePending()) {
                todo.add(c);
                changed = true;
            } else if (active || c.dirty) {
                c.dirty = true;
                changed = true;
            }
        }
        // Kinseam: the billows of every cloud are worked out at once, shared between the cores,
        // then handed to the canvas here on the Swing thread
        if (!todo.isEmpty()) {
            Built[] built = compute(todo);
            for (int i = 0; i < built.length; i++) {
                apply(todo.get(i), built[i]);
            }
        }
        if (changed) {
            canvas.requestRedraw();
        }
    }

    private void strike(Cloud c, float strength) {
        if (c.puffs.isEmpty()) {
            return;
        }
        c.flashT = 0;
        c.flashStrength = strength;
        c.flashPuff = rnd.nextInt(c.puffs.size());
        if (rnd.nextFloat() * 100 < bolts * strength) {
            c.boltT = 0;
            buildBolt(c);
        }
    }

    /** Lightning's double flicker: a bright strike, a dip, a second smaller flash, then gone */
    private static float envelope(float t) {
        if (t < 0 || t > 0.6f) {
            return 0;
        }
        float a = (float) Math.exp(-t * 14);
        float b = t > 0.09f ? 0.6f * (float) Math.exp(-(t - 0.09f) * 10) : 0;
        return Math.min(1, a + b);
    }

    private void buildBolt(Cloud c) {
        float[] p = c.puffs.get(c.flashPuff);
        float x = p[0] + (rnd.nextFloat() - 0.5f) * p[2] * 0.4f, y = p[1] + p[2] * 0.45f;
        float len = p[2] * (1.5f + rnd.nextFloat() * 2.5f);
        GeneralPath g = new GeneralPath();
        g.moveTo(x, y);
        float cx = x, cy = y, drift = (rnd.nextFloat() - 0.5f) * 0.8f;
        int seg = 7 + rnd.nextInt(5);
        for (int i = 1; i <= seg; i++) {
            cx += (drift + (rnd.nextFloat() - 0.5f) * 1.6f) * len / seg;
            cy += len / seg * (0.7f + rnd.nextFloat() * 0.6f);
            g.lineTo(cx, cy);
            if (rnd.nextFloat() < 0.25f) {
                // a short fork
                float fx = cx, fy = cy;
                g.moveTo(fx, fy);
                for (int j = 0; j < 3; j++) {
                    fx += (rnd.nextFloat() - 0.3f) * len / seg * (rnd.nextBoolean() ? 1 : -1);
                    fy += len / seg * 0.6f;
                    g.lineTo(fx, fy);
                }
                g.moveTo(cx, cy);
            }
        }
        c.shapes[BOLT].setPath(g);
    }

    /** The outlines of one cloud, worked out away from the canvas */
    private static final class Built {

        GeneralPath[] p;
        float top, bottom, env;
    }

    private void rebuild(Cloud c) {
        apply(c, compute(java.util.Collections.singletonList(c))[0]);
    }

    /** billows worked out in one go by one core */
    private static final int RUN = 48;

    /** One layer's outlines from one run of billows: x, y pairs, and how many corners each blob has */
    private static final class Blobs {

        float[] xy = new float[256];
        int[] sides = new int[64];
        int n, count;

        void room(int corners) {
            if (n + corners * 2 > xy.length) {
                xy = java.util.Arrays.copyOf(xy, Math.max(xy.length * 2, n + corners * 2));
            }
            if (count == sides.length) {
                sides = java.util.Arrays.copyOf(sides, count * 2);
            }
        }
    }

    /** the runs' rooms, used again each time (a big sky made and dropped 30 MB of them a frame) */
    private final List<Blobs[]> rooms = new ArrayList<Blobs[]>();

    /** A run of one cloud's billows */
    private static final class Run {

        final int cloud, from, to;
        Blobs[] p;
        float top = Float.MAX_VALUE, bottom = -Float.MAX_VALUE;

        Run(int cloud, int from, int to) {
            this.cloud = cloud;
            this.from = from;
            this.to = to;
        }
    }

    /**
     * Work out clouds' outlines. Kinseam: a cloud used to be one core's work, so a single big cloud
     * held up the frame. Its billows are now shared out in runs, and the runs put back in their
     * order, so the outlines are exactly the same.
     */
    private Built[] compute(final List<Cloud> clouds) {
        final List<Run> runs = new ArrayList<Run>();
        final int[] first = new int[clouds.size() + 1];
        for (int i = 0; i < clouds.size(); i++) {
            first[i] = runs.size();
            int n = clouds.get(i).billows.size();
            for (int from = 0; from < n; from += RUN) {
                runs.add(new Run(i, from, Math.min(n, from + RUN)));
            }
        }
        first[clouds.size()] = runs.size();
        while (rooms.size() < runs.size()) {
            rooms.add(new Blobs[BOLT]);
        }
        for (int i = 0; i < runs.size(); i++) {
            runs.get(i).p = rooms.get(i);
        }
        AlcParallel.forEach(runs.size(), new java.util.function.IntConsumer() {

            public void accept(int i) {
                billows(clouds.get(runs.get(i).cloud), runs.get(i));
            }
        });
        final Built[] out = new Built[clouds.size()];
        for (int i = 0; i < out.length; i++) {
            Built b = new Built();
            b.p = new GeneralPath[LAYERS];
            b.top = Float.MAX_VALUE;
            b.bottom = -Float.MAX_VALUE;
            for (int k = first[i]; k < first[i + 1]; k++) {
                b.top = Math.min(b.top, runs.get(k).top);
                b.bottom = Math.max(b.bottom, runs.get(k).bottom);
            }
            if (b.top > b.bottom) {
                b.top = b.bottom - 1;
            }
            b.env = envelope(clouds.get(i).flashT) * clouds.get(i).flashStrength;
            out[i] = b;
        }
        AlcParallel.forEach(out.length * BOLT, new java.util.function.IntConsumer() {

            public void accept(int i) {
                int c = i / BOLT, k = i % BOLT;
                out[c].p[k] = join(runs, first[c], first[c + 1], k);
            }
        });
        return out;
    }

    /** One layer of a cloud from its runs, in their order */
    private static GeneralPath join(List<Run> runs, int from, int to, int layer) {
        int segments = 0;
        for (int i = from; i < to; i++) {
            Blobs b = runs.get(i).p[layer];
            segments += b == null ? 0 : b.n / 2 + b.count;
        }
        GeneralPath p = new GeneralPath(GeneralPath.WIND_NON_ZERO, Math.max(1, segments));
        for (int i = from; i < to; i++) {
            Blobs b = runs.get(i).p[layer];
            if (b == null) {
                continue;
            }
            int at = 0;
            for (int s = 0; s < b.count; s++) {
                p.moveTo(b.xy[at], b.xy[at + 1]);
                at += 2;
                for (int k = 1; k < b.sides[s]; k++, at += 2) {
                    p.lineTo(b.xy[at], b.xy[at + 1]);
                }
                p.closePath();
            }
        }
        return p;
    }

    /** Work out one run of a cloud's billows (safe on any thread: only reads the cloud) */
    private void billows(Cloud c, Run run) {
        float boilAmt = boil / 100f;
        Blobs[] p = run.p;
        for (int k = 0; k < BOLT; k++) {
            if (p[k] == null) {
                p[k] = new Blobs();
            }
            p[k].n = p[k].count = 0;
        }
        float env = envelope(c.flashT) * c.flashStrength;
        float[] fp = c.flashPuff >= 0 && c.flashPuff < c.puffs.size() ? c.puffs.get(c.flashPuff) : null;
        float top = Float.MAX_VALUE, bottom = -Float.MAX_VALUE;
        float rg = rough / 100f * 0.22f, t = c.time;
        for (int n = run.from; n < run.to; n++) {
            Billow b = c.billows.get(n);
            // billows breathe in and out and drift a little, each on its own slow noise
            float breathe = 1 + boilAmt * 0.16f * noise(t * 0.35f, b.seed, 1.7f);
            float bx = b.x + boilAmt * 5 * noise(t * 0.3f, b.seed + 40, 3.1f);
            float by = b.y + boilAmt * 3 * noise(t * 0.3f, b.seed + 80, 4.3f);
            float r = b.r * breathe, sd = b.seed;
            // the edges roll: the noise slides through time
            float z = t * 0.22f;
            top = Math.min(top, by - r);
            bottom = Math.max(bottom, Math.min(b.base, by + r));
            int band = Math.min(BANDS - 1, (int) (b.depth * BANDS));
            if (!b.sub) {
                blob(edge(b, 0), p[SHADOW], bx + r * 0.06f, by + r * 0.3f, r * 0.9f, rg, sd, b.base + r * 0.12f, z);
                blob(edge(b, 1), p[HAZE], bx, by, r * 1.2f, rg * 1.3f, sd + 7, b.base + r * 0.08f, z);
            }
            // contact shadow: a darker rim just below and right, falling on whatever is behind
            blob(edge(b, 2), p[rim(band)], bx + r * 0.06f, by + r * 0.03f, r * 1.06f, rg, sd + 3, b.base, z);
            blob(edge(b, 2), p[body(band)], bx, by, r, rg, sd + 3, b.base, z);
            // sunlit side: a smaller blob towards the top left
            blob(edge(b, 3), p[light(band)], bx - r * 0.16f, by - r * 0.2f, r * (b.sub ? 0.7f : 0.62f), rg, sd + 19, b.base - r * 0.25f, z);
            if (env > 0.01f && fp != null) {
                // light spreads through the billows near where it struck
                float d = (float) Math.hypot(bx - fp[0], by - fp[1]);
                float reach = fp[2] * (1.6f + 1.2f * c.flashStrength);
                if (d < reach) {
                    float k = 1 - d / reach;
                    blob(edge(b, 2), p[GLOWOUT], bx, by, r * (0.8f + 0.4f * k), rg, b.seed + 3, b.base, z);
                    if (k > 0.35f) {
                        blob(edge(b, 4), p[GLOW], bx, by - r * 0.1f, r * (0.3f + 0.5f * k), rg, b.seed + 5, b.base, z);
                    }
                }
            }
        }
        run.top = top;
        run.bottom = bottom;
    }

    /** Hand a cloud's outlines and colours to its shapes (Swing thread) */
    private void apply(Cloud c, Built bt) {
        c.dirty = false;
        float dep = depth / 100f;
        GeneralPath[] p = bt.p;
        float top = bt.top, bottom = bt.bottom, env = bt.env;
        for (int k = 0; k < BOLT; k++) {
            c.shapes[k].setPath(p[k]);
        }
        float bright = flash / 100f;
        float[] h = c.hsb;
        int a = c.alpha;
        for (int band = 0; band < BANDS; band++) {
            // far billows are darker and a little hazier, near ones brighter
            float f = 1 + dep * (band - 1) * 0.2f;
            float shade = 1 - dep * 0.75f;   // how dark the underside gets
            Color topC = hsbA(h[0], h[1] * 0.6f, Math.min(1, h[2] * f * 1.15f + 0.08f), a * 0.96f);
            Color botC = hsbA(h[0], h[1], h[2] * f * shade, a * 0.96f);
            c.shapes[body(band)].setGradientPaint(new GradientPaint(0, top + (bottom - top) * 0.25f, topC, 0, bottom, botC));
            c.shapes[rim(band)].setAlphaColor(hsbA(h[0], h[1], h[2] * f * 0.35f, a * dep * (band == 0 ? 0.25f : 0.5f)));
            float glow = 1 + 2.5f * env * bright;
            Color hl = hsbA(h[0], h[1] * 0.25f, Math.min(1, h[2] * 0.4f + 0.62f), Math.min(255, a * (0.3f + 0.6f * dep) * f * glow));
            c.shapes[light(band)].setGradientPaint(new GradientPaint(0, top, hl, 0, top + (bottom - top) * 0.75f, new Color(hl.getRed(), hl.getGreen(), hl.getBlue(), 0)));
        }
        c.shapes[GLOWOUT].setAlpha(Math.max(0, Math.min(255, Math.round(255 * bright * env * 0.35f))));
        c.shapes[GLOW].setAlpha(Math.max(0, Math.min(255, Math.round(255 * bright * env * 0.8f))));
        float be = c.boltT < 0.3f ? envelope(c.boltT) : 0;
        c.shapes[BOLT].setAlpha(Math.max(0, Math.min(255, Math.round(255 * be))));
        if (be <= 0) {
            c.shapes[BOLT].setPath(new GeneralPath());
        }
    }

    private static Color hsbA(float hu, float sa, float br, float alpha) {
        Color c = Color.getHSBColor(hu, Math.max(0, Math.min(1, sa)), Math.max(0, Math.min(1, br)));
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, Math.round(alpha))));
    }

    /** a billow's edges: shadow, haze, body (its rim and glow too), sunlit side, inner glow */
    private static final int EDGES = 5;

    /**
     * Kinseam: one edge's noise. It slides so slowly through time that each point stays between the same two layers
     * of the noise for seconds, and between them the noise is a short sum. The sum's parts are kept and only the
     * sum is worked out each frame: the same edges, for a fraction of the work.
     */
    private static final class Edge {

        int sides, cell1, cell2;
        final float[] k = new float[22 * 8], out = new float[22];
        float z = Float.NaN;

        float[] at(int sides, float seed, float z) {
            if (sides == this.sides && z == this.z) {
                return out;
            }
            float z1 = 0.5f + z, z2 = 2.5f + z * 1.6f;
            int f1 = ffloor(z1), f2 = ffloor(z2);
            float[] cs = COS[sides], sn = SIN[sides];
            if (sides != this.sides || f1 != cell1) {
                for (int i = 0; i < sides; i++) {
                    parts(cs[i] * 1.7f + seed, sn[i] * 1.7f + seed * 0.37f, f1, k, i * 8);
                }
                cell1 = f1;
            }
            if (sides != this.sides || f2 != cell2) {
                for (int i = 0; i < sides; i++) {
                    parts(cs[i] * 4f + seed, sn[i] * 4f, f2, k, i * 8 + 4);
                }
                cell2 = f2;
            }
            this.sides = sides;
            this.z = z;
            float d1 = z1 - f1, d2 = z2 - f2, w1 = fade(d1), w2 = fade(d2);
            for (int i = 0, o = 0; i < sides; i++, o += 8) {
                float a = k[o] + k[o + 1] * d1, b = k[o + 2] + k[o + 3] * (d1 - 1);
                float c = k[o + 4] + k[o + 5] * d2, d = k[o + 6] + k[o + 7] * (d2 - 1);
                out[i] = a + w1 * (b - a) + 0.5f * (c + w2 * (d - c));
            }
            return out;
        }
    }

    private static Edge edge(Billow b, int which) {
        Edge e = b.edges[which];
        return e != null ? e : (b.edges[which] = new Edge());
    }

    /**
     * A lumpy billow: a circle whose edge is pushed in and out by noise, flattened
     * underneath at the cloud's base. All wound the same way so overlaps merge.
     */
    private static void blob(Edge edge, Blobs p, float x, float y, float r, float rough, float seed, float base, float z) {
        if (y - r > base) {
            return;
        }
        int sides = r < 8 ? 10 : r < 30 ? 16 : 22;
        float[] cs = COS[sides], sn = SIN[sides];
        float[] nz = edge.at(sides, seed, z);
        p.room(sides);
        for (int k = 0; k < sides; k++) {
            float ca = cs[k], sa = sn[k];
            float rr = r * (1 + rough * nz[k]);
            float px = x + rr * ca, py = Math.min(base, y + rr * sa);
            p.xy[p.n++] = px;
            p.xy[p.n++] = py;
        }
        p.sides[p.count++] = sides;
    }

    // Kinseam: the angles are always the same few, so their cos/sin are worked out once
    private static final float[][] COS = new float[23][], SIN = new float[23][];

    static {
        for (int sides : new int[]{10, 16, 22}) {
            COS[sides] = new float[sides];
            SIN[sides] = new float[sides];
            for (int k = 0; k < sides; k++) {
                double a = k * Math.PI * 2 / sides;
                COS[sides][k] = (float) Math.cos(a);
                SIN[sides][k] = (float) Math.sin(a);
            }
        }
    }

    /** A many-sided polygon circle; all wound the same way so overlaps merge */
    private static void circle(GeneralPath p, float x, float y, float r) {
        int sides = r < 8 ? 12 : r < 30 ? 18 : 24;
        p.moveTo(x + r, y);
        for (int k = 1; k < sides; k++) {
            double a = k * Math.PI * 2 / sides;
            p.lineTo(x + r * (float) Math.cos(a), y + r * (float) Math.sin(a));
        }
        p.closePath();
    }
    // ---------------------------------------------------- Perlin noise (3D)
    private static final int[] P = new int[512];

    static {
        Random r = new Random(1234);
        int[] p = new int[256];
        for (int i = 0; i < 256; i++) {
            p[i] = i;
        }
        for (int i = 255; i > 0; i--) {
            int j = r.nextInt(i + 1), t = p[i];
            p[i] = p[j];
            p[j] = t;
        }
        for (int i = 0; i < 512; i++) {
            P[i] = p[i & 255];
        }
    }

    private static float fade(float t) {
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    private static float lerp(float t, float a, float b) {
        return a + t * (b - a);
    }

    private static float grad(int h, float x, float y, float z) {
        h &= 15;
        float u = h < 8 ? x : y, v = h < 4 ? y : (h == 12 || h == 14 ? x : z);
        return ((h & 1) == 0 ? u : -u) + ((h & 2) == 0 ? v : -v);
    }

    /** floor for floats, without the trip through double (same results) */
    private static int ffloor(float v) {
        int i = (int) v;
        return v < i ? i - 1 : i;
    }

    /** The noise at x, y between layers fz and fz + 1, as parts: k0 + k1 dz on the lower, k2 + k3 (dz - 1) on the upper */
    private static void parts(float x, float y, int fz, float[] k, int o) {
        int fx = ffloor(x), fy = ffloor(y);
        int X = fx & 255, Y = fy & 255, Z = fz & 255;
        x -= fx;
        y -= fy;
        float u = fade(x), v = fade(y);
        int A = P[X] + Y, AA = P[A] + Z, AB = P[A + 1] + Z, B = P[X + 1] + Y, BA = P[B] + Z, BB = P[B + 1] + Z;
        for (int up = 0; up < 2; up++) {
            int a = P[AA + up], b = P[BA + up], c = P[AB + up], d = P[BB + up];
            k[o + up * 2] = lerp(v, lerp(u, grad(a, x, y, 0), grad(b, x - 1, y, 0)), lerp(u, grad(c, x, y - 1, 0), grad(d, x - 1, y - 1, 0)));
            k[o + up * 2 + 1] = lerp(v, lerp(u, grad(a, 0, 0, 1), grad(b, 0, 0, 1)), lerp(u, grad(c, 0, 0, 1), grad(d, 0, 0, 1)));
        }
    }

    static float noise(float x, float y, float z) {
        int fx = ffloor(x), fy = ffloor(y), fz = ffloor(z);
        int X = fx & 255, Y = fy & 255, Z = fz & 255;
        x -= fx;
        y -= fy;
        z -= fz;
        float u = fade(x), v = fade(y), w = fade(z);
        int A = P[X] + Y, AA = P[A] + Z, AB = P[A + 1] + Z, B = P[X + 1] + Y, BA = P[B] + Z, BB = P[B + 1] + Z;
        return lerp(w, lerp(v, lerp(u, grad(P[AA], x, y, z), grad(P[BA], x - 1, y, z)),
                lerp(u, grad(P[AB], x, y - 1, z), grad(P[BB], x - 1, y - 1, z))),
                lerp(v, lerp(u, grad(P[AA + 1], x, y, z - 1), grad(P[BA + 1], x - 1, y, z - 1)),
                lerp(u, grad(P[AB + 1], x, y - 1, z - 1), grad(P[BB + 1], x - 1, y - 1, z - 1))));
    }
}
