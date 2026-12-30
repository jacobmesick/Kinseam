/*
 * Glitter - a module for Kinseam (http://al.chemy.org)
 *
 * Draw a trail of glitter: tiny four-point stars and specks scattered along
 * the stroke, in the stroke colour, a paler tint and white highlights.
 * Every sparkle twinkles on its own rhythm; hi-hats and bright highs make the
 * whole stroke flash.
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
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import javax.swing.Timer;
import org.alchemy.core.*;

public class Glitter extends AlcModule implements AlcConstants {

    // ---- Settings
    private int density = 10;    // sparkles per 20 px of stroke
    private int size = 10;       // biggest sparkle radius
    private int width = 14;      // scatter around the line
    private int twinkle = 50;    // twinkle speed
    private int stars = 55;      // % four-point stars (the rest are specks)
    private int music = 50;      // how hard hats and highs make it flash
    private static final int TONES = 3;   // colour, pale tint, white

    private static final class Stroke {

        float[] x = new float[64], y = new float[64], r = new float[64], phase = new float[64], freq = new float[64];
        byte[] tone = new byte[64];
        boolean[] star = new boolean[64];
        int n;
        final AlcShape[] shapes = new AlcShape[TONES];
    }
    private final List<Stroke> live = new ArrayList<Stroke>();
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Stroke> undone = new AlcUndone<Stroke>() {

        @Override
        protected AlcShape anchor(Stroke s) {
            return s.shapes[0];
        }
    };
    private Stroke drawing;
    private float lastX, lastY, carry;
    private final Random rnd = new Random();
    private Timer timer;
    private long lastFrame;
    private float time = 0, flash = 0;
    private int lastHat;
    private AlcToolBarSubSection subToolBarSection;

    public Glitter() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastHat = audio.getHatCount();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                for (Stroke s : live) {
                    rebuild(s, -1);   // bake every sparkle at full size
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
        subToolBarSection.add(AlcSubControls.slider("Density", "Sparkles per 20 px of stroke", 1, 40, density, new AlcSubControls.Setter() {

            public void set(int v) {
                density = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Size", "Biggest sparkle, px", 2, 40, size, new AlcSubControls.Setter() {

            public void set(int v) {
                size = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Width", "How far the glitter scatters around the line, px", 0, 100, width, new AlcSubControls.Setter() {

            public void set(int v) {
                width = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Stars", "How many sparkles are four-point stars (the rest are specks), %", 0, 100, stars, new AlcSubControls.Setter() {

            public void set(int v) {
                stars = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Twinkle", "Twinkle speed (0 = still)", 0, 100, twinkle, new AlcSubControls.Setter() {

            public void set(int v) {
                twinkle = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Flash", "How hard hi-hats and highs make it flash (0 = ignore the music)", 0, 100, music, new AlcSubControls.Setter() {

            public void set(int v) {
                music = v;
            }
        }));
    }

    // ------------------------------------------------------------ drawing

    @Override
    public void mousePressed(MouseEvent e) {
        Stroke s = new Stroke();
        Color c = canvas.getColor();
        float[] hsb = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
        Color[] cols = {c, Color.getHSBColor(hsb[0], hsb[1] * 0.4f, Math.min(1, hsb[2] * 0.35f + 0.65f)), Color.WHITE};
        int a = canvas.getAlpha();
        for (int t = 0; t < TONES; t++) {
            s.shapes[t] = new AlcShape(new GeneralPath(), cols[t], a, STYLE_FILL, 1);
            canvas.createShapes.add(s.shapes[t]);
        }
        drawing = s;
        lastX = e.getX();
        lastY = e.getY();
        carry = 0;
        add(s, lastX, lastY, 0, 1);
        rebuild(s, time);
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
        float step = 20f / density;
        float t = step - carry;
        while (t <= d) {
            add(drawing, lastX + dx * t / d, lastY + dy * t / d, -dy / d, dx / d);
            t += step;
        }
        carry = d - (t - step);
        lastX = x;
        lastY = y;
        rebuild(drawing, time);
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

    private void add(Stroke s, float x, float y, float nx, float ny) {
        if (s.n == s.x.length) {
            int m = s.n * 2;
            s.x = java.util.Arrays.copyOf(s.x, m);
            s.y = java.util.Arrays.copyOf(s.y, m);
            s.r = java.util.Arrays.copyOf(s.r, m);
            s.phase = java.util.Arrays.copyOf(s.phase, m);
            s.freq = java.util.Arrays.copyOf(s.freq, m);
            s.tone = java.util.Arrays.copyOf(s.tone, m);
            s.star = java.util.Arrays.copyOf(s.star, m);
        }
        int i = s.n++;
        float off = (float) rnd.nextGaussian() * width * 0.4f;
        s.x[i] = x + nx * off + (rnd.nextFloat() - 0.5f) * width * 0.3f;
        s.y[i] = y + ny * off + (rnd.nextFloat() - 0.5f) * width * 0.3f;
        s.star[i] = rnd.nextFloat() * 100 < stars;
        // a few big sparkles, many small ones
        float k = rnd.nextFloat();
        s.r[i] = size * (s.star[i] ? 0.4f + 0.6f * k * k : 0.15f + 0.25f * k);
        s.phase[i] = rnd.nextFloat() * 6.283f;
        s.freq[i] = 0.6f + rnd.nextFloat() * 1.8f;
        float tt = rnd.nextFloat();
        s.tone[i] = (byte) (tt < 0.45f ? 0 : tt < 0.7f ? 1 : 2);
    }

    // ------------------------------------------------------------ twinkle

    private void animate() {
        long now = AlcTime.ms();
        float dt = Math.min(0.05f, (now - lastFrame) / 1000f);
        lastFrame = now;
        time += dt * (twinkle / 25f);
        int h = audio.getHatCount();
        if (h != lastHat) {
            lastHat = h;
            flash = 1;
        }
        flash *= (float) Math.exp(-dt * 9);
        if (undone.none(live) || twinkle == 0 && flash < 0.01f) {
            return;
        }
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        final List<Stroke> todo = new ArrayList<Stroke>();
        Iterator<Stroke> it = live.iterator();
        while (it.hasNext()) {
            Stroke s = it.next();
            if (!on.containsKey(s.shapes[0])) {
                undone.keep(s);
                it.remove();
                continue;
            }
            todo.add(s);
        }
        // Kinseam: every stroke stays alive, however many there are, so they are worked out side by side on all cores
        AlcParallel.forEach(todo.size(), new java.util.function.IntConsumer() {

            public void accept(int i) {
                rebuild(todo.get(i), time);
            }
        });
        canvas.requestRedraw();
    }

    /** @param t twinkle time, or -1 for every sparkle at full size */
    private void rebuild(Stroke s, float t) {
        GeneralPath[] p = new GeneralPath[TONES];
        // Kinseam fast dots: every sparkle also handed over as a dot, per tone
        int[] cnt = new int[TONES];
        for (int i = 0; i < s.n; i++) {
            cnt[s.tone[i]]++;
        }
        float[][] dx = new float[TONES][], dy = new float[TONES][], dr = new float[TONES][];
        byte[][] dk = new byte[TONES][];
        for (int k = 0; k < TONES; k++) {
            p[k] = new GeneralPath(GeneralPath.WIND_NON_ZERO, s.n * 9);
            dx[k] = new float[cnt[k]];
            dy[k] = new float[cnt[k]];
            dr[k] = new float[cnt[k]];
            dk[k] = new byte[cnt[k]];
            cnt[k] = 0;
        }
        float boost = (music / 100f) * (flash * 0.9f + audio.getHigh() * 0.6f);
        for (int i = 0; i < s.n; i++) {
            float scale;
            if (t < 0) {
                scale = 1;
            } else {
                // mostly small, with sharp bright peaks: a twinkle, not a pulse
                float w = (float) Math.sin(s.phase[i] + t * s.freq[i] * 3.0f);
                w = w > 0 ? w * w * w : 0;
                scale = 0.4f + 0.75f * w + boost * (0.4f + 0.6f * w);
            }
            float r = s.r[i] * Math.min(1.8f, scale);
            if (r < 0.3f) {
                continue;
            }
            int k = s.tone[i];
            byte kind = s.star[i] ? AlcDotSprites.STAR : AlcDotSprites.SPECK;
            AlcDotSprites.outline(p[k], kind, s.x[i], s.y[i], r);
            int j = cnt[k]++;
            dx[k][j] = s.x[i];
            dy[k][j] = s.y[i];
            dr[k][j] = r;
            dk[k][j] = kind;
        }
        for (int k = 0; k < TONES; k++) {
            s.shapes[k].setPath(p[k]);
            s.shapes[k].setDots(dx[k], dy[k], dr[k], dk[k], cnt[k], true);
        }
    }

}
