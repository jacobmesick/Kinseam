/*
 * Living Pulse - an Affect for Kinseam (http://al.chemy.org)
 *
 * Turn it on in the Affect menu and every stroke you draw - with any brush -
 * breathes with the music: it swells with the bass, kicks outward on each beat,
 * can wobble with the level and flicker with the hi-hats. Each stroke pulses
 * around its own centre. Strokes stay alive (even after you turn the Affect
 * off) until Freeze (Enter / MIDI / toolbar) bakes them as they look right then.
 *
 * Strokes that another live brush is already animating are left alone.
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.affect;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

public class LivingPulse extends AlcModule implements AlcConstants {

    // ----------------------------------------------------------- Settings
    private int swell = 30;     // % growth at full bass
    private int kick = 25;      // % jump on each beat
    private int wobble = 0;     // degrees of rotation with the level
    private int flicker = 0;    // % opacity drop with the hi-hats
    private int stagger = 30;   // how out of step strokes are with each other

    // -------------------------------------------------------------- State
    private static class Pulse {

        final AlcShape shape;
        final GeneralPath original;
        GeneralPath lastSet;
        final float cx, cy;
        final int alpha;
        final float lineWidth;
        final float phase;          // 0..1, for stagger

        Pulse(AlcShape s, float phase) {
            shape = s;
            original = new GeneralPath(s.getPath());
            lastSet = s.getPath();
            Rectangle2D b = original.getBounds2D();
            cx = (float) b.getCenterX();
            cy = (float) b.getCenterY();
            alpha = s.getAlpha();
            lineWidth = s.getLineWidth();
            this.phase = phase;
        }
    }
    private final List<Pulse> pulses = new ArrayList<Pulse>();
    private IdentityHashMap<AlcShape, Boolean> before;
    private final Random random = new Random();
    private static final int MAX_PULSES = 400;

    private float bass, level, high;
    private float beatBump;
    private int lastKick;
    private long lastFrame;
    private float time;

    private AlcToolBarSubSection subToolBarSection;
    private Timer timer;

    public LivingPulse() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastKick = audio.getKickCount();
        refreshKnown();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                pulses.clear();
            }
        });
        timer = new AlcClockTimer(33, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                animate();
            }
        });
        lastFrame = System.currentTimeMillis();
        timer.start();
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
        refreshKnown();
    }

    @Override
    protected void cleared() {
        pulses.clear();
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

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);
        subToolBarSection.add(slider("Swell", "How much strokes grow with the bass", 0, 100, swell, new IntSetter() {

            public void set(int v) {
                swell = v;
            }
        }));
        subToolBarSection.add(slider("Kick", "How far strokes jump out on each beat", 0, 100, kick, new IntSetter() {

            public void set(int v) {
                kick = v;
            }
        }));
        subToolBarSection.add(slider("Wobble", "Rotation with the music, in degrees", 0, 45, wobble, new IntSetter() {

            public void set(int v) {
                wobble = v;
            }
        }));
        subToolBarSection.add(slider("Flicker", "Opacity flickers with the hi-hats", 0, 100, flicker, new IntSetter() {

            public void set(int v) {
                flicker = v;
            }
        }));
        subToolBarSection.add(slider("Stagger", "Strokes pulse out of step with each other", 0, 100, stagger, new IntSetter() {

            public void set(int v) {
                stagger = v;
            }
        }));
    }

    // ------------------------------------------------------------ Strokes

    @Override
    public void mousePressed(MouseEvent e) {
        // The Create brush has already added its new shape by now, so the
        // snapshot of "old" shapes is the one kept up to date while the pen is up.
        penDown = true;
    }

    /** Remember every shape on the canvas as not-new. */
    private void refreshKnown() {
        IdentityHashMap<AlcShape, Boolean> k = AlcStrokeRecorder.onCanvas();
        before = k;
    }
    private boolean penDown = false;

    @Override
    public void mouseReleased(MouseEvent e) {
        // Let the brush finish its stroke first
        Timer t = new Timer(80, new ActionListener() {

            public void actionPerformed(ActionEvent ev) {
                adopt();
                penDown = false;
                refreshKnown();
            }
        });
        t.setRepeats(false);
        t.start();
    }

    /** Every shape that appeared during the stroke starts to pulse. */
    private void adopt() {
        if (before == null) {
            return;
        }
        IdentityHashMap<AlcShape, Boolean> seen = new IdentityHashMap<AlcShape, Boolean>();
        for (Pulse p : pulses) {
            seen.put(p.shape, Boolean.TRUE);
        }
        float phase = random.nextFloat();
        List<List<AlcShape>> lists = new ArrayList<List<AlcShape>>();
        lists.add(canvas.shapes);
        lists.add(canvas.createShapes);
        lists.add(canvas.affectShapes);
        for (List<AlcShape> list : lists) {
            for (AlcShape s : list) {
                if (!before.containsKey(s) && !seen.containsKey(s) && s.getPath() != null) {
                    // Kinseam: a stroke the music is moving is handed over to the pulse
                    AlcMusic.release(s);
                    pulses.add(new Pulse(s, phase));
                    seen.put(s, Boolean.TRUE);
                }
            }
        }
        while (pulses.size() > MAX_PULSES) {
            pulses.remove(0);   // oldest is baked as it is
        }
    }

    // ---------------------------------------------------------- Animation

    private void animate() {
        long now = System.currentTimeMillis();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        time += dt;

        // Smooth the audio a little so shapes breathe instead of shiver
        float k = 1f - (float) Math.exp(-dt * 18);
        bass += (audio.getBass() - bass) * k;
        level += (audio.getLevel() - level) * k;
        high += (audio.getHigh() - high) * k;
        int kc = audio.getKickCount();
        if (kc != lastKick) {
            lastKick = kc;
            beatBump = 1f;
        }
        beatBump *= (float) Math.exp(-dt * 7);

        if (!penDown) {
            refreshKnown();
        }
        if (pulses.isEmpty()) {
            return;
        }
        IdentityHashMap<AlcShape, Boolean> onCanvas = AlcStrokeRecorder.onCanvas();
        Iterator<Pulse> it = pulses.iterator();
        while (it.hasNext()) {
            Pulse p = it.next();
            // Gone (undo/clear), or another live brush is moving it: let go
            if (!onCanvas.containsKey(p.shape) || p.shape.getPath() != p.lastSet) {
                it.remove();
                continue;
            }
            // Stagger: each stroke hears the music a little late or early
            float lag = (stagger / 100f) * (float) Math.sin((time * 2.2f + p.phase * 6.283f));
            float b = Math.max(0, bass * (1 + 0.5f * lag));
            float scale = 1f + (swell / 100f) * 0.6f * b + (kick / 100f) * 0.35f * beatBump * (1 - 0.5f * p.phase * stagger / 100f);
            double rot = Math.toRadians(wobble * level * Math.sin(time * 3 + p.phase * 6.283));
            AffineTransform t = new AffineTransform();
            t.translate(p.cx, p.cy);
            t.rotate(rot);
            t.scale(scale, scale);
            t.translate(-p.cx, -p.cy);
            GeneralPath gp = new GeneralPath(p.original);
            gp.transform(t);
            p.shape.setPath(gp);
            p.lastSet = p.shape.getPath();
            if (p.lineWidth > 0) {
                p.shape.setLineWidth(p.lineWidth * (float) Math.sqrt(scale));
            }
            if (flicker > 0) {
                float f = 1f - (flicker / 100f) * Math.min(1f, high * 1.5f) * (0.5f + 0.5f * random.nextFloat());
                p.shape.setAlpha(Math.max(1, Math.round(p.alpha * f)));
            }
        }
        canvas.requestRedraw();
    }
}
