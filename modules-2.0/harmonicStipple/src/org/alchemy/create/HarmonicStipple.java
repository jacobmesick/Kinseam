/*
 * Harmonic Stipple & Grain - a module for Kinseam (http://al.chemy.org)
 *
 * Shade with dots, like pen-and-ink stippling. Draw a stroke and dots gather
 * around it - thickest along your line and thinning out to the edges - as the
 * music plays: the louder it is, the faster the shading builds up.
 * The music picks the dots: bass lays down big round dots, the mids medium
 * ones and the hi-hats a fine grain.
 *   Width   - how wide the shading is
 *   Density - how many dots it builds up to
 *   Dot     - dot size
 *   Grain   - part of the grain keeps twinkling with the hi-hats
 *   Instant - shade the full amount at once (no build-up)
 * Shading builds until Freeze (Enter / MIDI / toolbar) bakes it as it is.
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import javax.swing.Timer;
import org.alchemy.core.*;

public class HarmonicStipple extends AlcModule implements AlcConstants {

    // ----------------------------------------------------------- Settings
    private int width = 80;
    private int density = 50;
    private int dot = 30;           // overall dot size
    private int grain = 30;
    private boolean instant = false;

    // -------------------------------------------------------------- State
    private static class Patch {

        float[] px, py, nx, ny;    // stroke points + normals
        int target, made;
        float carry;
        float half, dotScale;
        GeneralPath settled = new GeneralPath();
        AlcShape settledShape, grainShape;
        float[] gx, gy, gr;        // twinkling grain
        int grains;
        // Kinseam fast dots: the settled dots, also kept as numbers
        float[] sx = new float[256], sy = new float[256], sr = new float[256];
        byte[] sk = new byte[256];
        int settledN;
    }
    private final List<Patch> patches = new ArrayList<Patch>();
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Patch> undone = new AlcUndone<Patch>() {

        @Override
        protected AlcShape anchor(Patch p) {
            return p.settledShape;
        }
    };
    private final AlcStrokeRecorder recorder = new AlcStrokeRecorder(3);
    private final Random random = new Random();
    private long lastFrame;
    private AlcToolBarSubSection subToolBarSection;
    private Timer timer;

    public HarmonicStipple() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                patches.clear();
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
        undone.cleared(patches);
    }

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);
        subToolBarSection.add(AlcSubControls.slider("Width", "How wide the shading is, px (new strokes)", 4, 400, width, new AlcSubControls.Setter() {

            public void set(int v) {
                width = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Density", "How dark the shading gets (new strokes)", 1, 100, density, new AlcSubControls.Setter() {

            public void set(int v) {
                density = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Dot", "Dot size (new strokes)", 1, 100, dot, new AlcSubControls.Setter() {

            public void set(int v) {
                dot = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Grain", "How much of the fine grain twinkles with the hi-hats (new strokes)", 0, 100, grain, new AlcSubControls.Setter() {

            public void set(int v) {
                grain = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.toggle("Instant", "Shade the full amount at once instead of building up with the music", instant, new AlcSubControls.Setter() {

            public void set(int v) {
                instant = v == 1;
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
        List<Point2D.Float> pts = AlcStrokeRecorder.resample(recorder.release(e), 3);
        int n = pts.size();
        Patch p = new Patch();
        p.px = new float[n];
        p.py = new float[n];
        p.nx = new float[n];
        p.ny = new float[n];
        for (int i = 0; i < n; i++) {
            p.px[i] = pts.get(i).x;
            p.py[i] = pts.get(i).y;
            Point2D.Float a = pts.get(Math.max(0, i - 2)), b = pts.get(Math.min(n - 1, i + 2));
            float dx = b.x - a.x, dy = b.y - a.y;
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            if (len < 1e-3f) {
                // a dab: random directions handled in placeDot
                p.nx[i] = 0;
                p.ny[i] = 0;
            } else {
                p.nx[i] = -dy / len;
                p.ny[i] = dx / len;
            }
        }
        p.half = width / 2f;
        p.dotScale = 0.4f + dot / 25f;
        // dots: density per area of the band
        float area = Math.max(1, n * 3f) * width + width * width * 0.8f;
        p.target = Math.min(9000, (int) (area * density / 100f * 0.02f / (p.dotScale * p.dotScale) + 10));
        p.settledShape = new AlcShape(new GeneralPath());
        p.settledShape.setStyle(STYLE_FILL);
        p.grainShape = new AlcShape(new GeneralPath());
        p.grainShape.setStyle(STYLE_FILL);
        p.gx = new float[600];
        p.gy = new float[600];
        p.gr = new float[600];
        canvas.shapes.add(p.settledShape);
        canvas.shapes.add(p.grainShape);
        if (instant) {
            for (int i = 0; i < p.target; i++) {
                placeDot(p, 0.4f, 0.35f, 0.4f);
            }
            p.made = p.target;
            p.settledShape.setPath(p.settled);
            settledDots(p);
        }
        patches.add(p);
        canvas.requestRedraw();
    }

    /** Place one dot; its size depends on the balance of bass, mids and highs. */
    private void placeDot(Patch p, float bass, float mid, float high) {
        int i = random.nextInt(p.px.length);
        // Gaussian falloff away from the stroke = shading
        float off = (float) (random.nextGaussian() * p.half * 0.45f);
        off = Math.max(-p.half, Math.min(p.half, off));
        float along = (random.nextFloat() - 0.5f) * 3f;
        float nx = p.nx[i], ny = p.ny[i];
        float x, y;
        if (nx == 0 && ny == 0) {
            double a = random.nextFloat() * Math.PI * 2;
            x = p.px[i] + (float) Math.cos(a) * Math.abs(off);
            y = p.py[i] + (float) Math.sin(a) * Math.abs(off);
        } else {
            x = p.px[i] + nx * off + ny * along;
            y = p.py[i] + ny * off - nx * along;
        }
        // pick the dot type by the music's balance
        float total = bass + mid + high + 1e-4f;
        float pick = random.nextFloat() * total;
        float r;
        boolean isGrain = false;
        if (pick < bass) {
            r = 1.6f + random.nextFloat() * 1.4f;      // big round dot
        } else if (pick < bass + mid) {
            r = 0.9f + random.nextFloat() * 0.7f;
        } else {
            r = 0.4f + random.nextFloat() * 0.35f;     // fine grain
            isGrain = true;
        }
        r *= p.dotScale;
        if (isGrain && p.grains < p.gx.length && random.nextFloat() < grain / 100f) {
            p.gx[p.grains] = x;
            p.gy[p.grains] = y;
            p.gr[p.grains] = r;
            p.grains++;
        } else {
            p.settled.append(new Ellipse2D.Float(x - r, y - r, r * 2, r * 2), false);
            if (p.settledN == p.sx.length) {
                int m = p.settledN * 2;
                p.sx = java.util.Arrays.copyOf(p.sx, m);
                p.sy = java.util.Arrays.copyOf(p.sy, m);
                p.sr = java.util.Arrays.copyOf(p.sr, m);
                p.sk = new byte[m];   // all ELLIPSE (1)
                java.util.Arrays.fill(p.sk, AlcDotSprites.ELLIPSE);
            }
            int k = p.settledN++;
            p.sx[k] = x;
            p.sy[k] = y;
            p.sr[k] = r;
            p.sk[k] = AlcDotSprites.ELLIPSE;
        }
    }

    /** Kinseam fast dots: hand the settled dots to the shape (after its path changed) */
    private static void settledDots(Patch p) {
        p.settledShape.setDots(p.sx, p.sy, p.sr, p.sk, p.settledN, true);
    }

    // ---------------------------------------------------------- Animation

    private void animate() {
        long now = AlcTime.ms();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        if (undone.none(patches)) {
            return;
        }
        float level = audio.getLevel();
        float bass = audio.getBass(), high = audio.getHigh();
        float mid = audio.getRange(400, 2500);
        float hat = audio.msSinceHat() < 120 ? 1f : 0f;
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        Iterator<Patch> it = patches.iterator();
        while (it.hasNext()) {
            Patch p = it.next();
            if (!on.containsKey(p.settledShape)) {
                undone.keep(p);
                it.remove();
                continue;
            }
            if (p.made < p.target) {
                // a full patch builds in about 8 s of loud music
                p.carry += dt * p.target / 8f * (0.05f + 1.4f * level);
                int n = Math.min(p.target - p.made, (int) p.carry);
                p.carry -= n;
                for (int i = 0; i < n; i++) {
                    placeDot(p, bass + 0.05f, mid + 0.05f, high + 0.05f);
                }
                p.made += n;
                if (n > 0) {
                    // the shape draws the growing path itself: just tell the canvas it changed
                    if (p.settledShape.getPath() != p.settled) {
                        p.settledShape.setPath(p.settled);
                    } else {
                        p.settledShape.touch();
                    }
                    settledDots(p);
                }
            }
            if (p.grains > 0) {
                // twinkle: each grain shows or hides, more of them light on hats
                float show = 0.25f + 0.6f * high + 0.4f * hat;
                GeneralPath g = new GeneralPath();
                float[] dx = new float[p.grains], dy = new float[p.grains], dr = new float[p.grains];
                int n = 0;
                for (int i = 0; i < p.grains; i++) {
                    if (random.nextFloat() < show) {
                        float r = p.gr[i];
                        g.append(new Ellipse2D.Float(p.gx[i] - r, p.gy[i] - r, r * 2, r * 2), false);
                        dx[n] = p.gx[i];
                        dy[n] = p.gy[i];
                        dr[n++] = r;
                    }
                }
                p.grainShape.setPath(g);
                byte[] dk = new byte[n];
                java.util.Arrays.fill(dk, AlcDotSprites.ELLIPSE);
                p.grainShape.setDots(dx, dy, dr, dk, n, true);
            } else if (p.made >= p.target) {
                it.remove();   // finished and nothing twinkles
            }
        }
        canvas.requestRedraw();
    }
}
