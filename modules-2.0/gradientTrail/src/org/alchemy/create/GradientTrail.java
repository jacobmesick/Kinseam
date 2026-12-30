/*
 * Gradient Trail - a module for Alchemy (http://al.chemy.org)
 *
 * Speed-Shapes style strokes that age: the newest stroke is the Start colour,
 * and each older stroke steps along a gradient to the End colour. The last
 * few strokes fade out and the oldest is removed, leaving a living trail.
 * Optional Live mode keeps ageing the trail over time (in steps per minute,
 * so it can follow the BPM of the set).
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import javax.swing.ImageIcon;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

public class GradientTrail extends AlcModule implements AlcConstants {

    // ---- Settings
    private Color startColor = new Color(255, 0, 0);
    private Color endColor = new Color(0, 60, 255);
    private int trailLength = 25;       // strokes kept
    private int fadeLength = 5;         // how many of the oldest strokes fade out
    private boolean rainbow = false;    // false: straight blend, true: around the colour wheel
    private boolean live = false;       // keep ageing over time
    private int rate = 120;             // live ageing, steps per minute (= BPM for one step per beat)
    private int multiplier = 15;        // Speed Shapes stretch
    private boolean freeform = true;

    // ---- State
    private static class Stroke {
        final List<AlcShape> shapes;
        final int[] baseAlpha;
        /** the outline as drawn, so Ripple can move it and put it back */
        final java.awt.geom.GeneralPath[] base;
        final float seed = (float) (Math.random() * 6.283);
        float age = 0;
        Color start, end;      // its own Start/End, kept when the colours change later
        boolean rainbow;
        /** last colour and fade applied, so unchanged strokes are left alone */
        int lastRgb = -1, lastFade = -1;

        Stroke(List<AlcShape> shapes) {
            this.shapes = shapes;
            baseAlpha = new int[shapes.size()];
            base = new java.awt.geom.GeneralPath[shapes.size()];
            for (int i = 0; i < shapes.size(); i++) {
                baseAlpha[i] = shapes.get(i).getAlpha();
                java.awt.geom.GeneralPath gp = shapes.get(i).getPath();
                base[i] = gp == null ? null : new java.awt.geom.GeneralPath(gp);
            }
        }
    }
    private final List<Stroke> trail = new ArrayList<Stroke>();   // newest first
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Stroke> undone = new AlcUndone<Stroke>() {

        @Override
        protected AlcShape anchor(Stroke s) {
            return s.shapes.isEmpty() ? null : s.shapes.get(0);
        }
    };
    private Point oldP;
    private Timer liveTimer;
    // Music (recovered from the Dec 2 build)
    private boolean beatStep = false;   // age one step per beat
    private int pulse = 0;              // kicks flash the newest strokes
    private int shift = 0;              // the gradient drifts round the colour wheel
    private int swell = 0;              // the bass stretches the stroke being drawn
    private int react = 50;             // how strongly all the music options act (50 = as set)
    private int ripple = 0;             // the sound wave ripples along the strokes
    private boolean rippled;            // strokes are moved from their drawn outline
    private float ripplePhase;
    private float[] wave;
    private Timer audioTimer;
    private int lastBeat, lastKick;
    private float flash = 0, hueDrift = 0;
    private long lastTick;
    private AlcToolBarSubSection subToolBarSection;
    private AlcSubButton startButton, endButton;

    public GradientTrail() {
    }

    @Override
    protected void setup() {
        // Freeze (Enter / MIDI / toolbar): bake current strokes - they keep their look and stop moving
        org.alchemy.core.AlcLive.get().addListener(new org.alchemy.core.AlcLive.Listener() {

            public void freeze() {
                trail.clear();
                undone.clear();
            }
        });
        createSubToolBarSection();
        canvas.addColourListener(new Runnable() {

            public void run() {
                followColours();
            }
        });
        followColours();
        toolBar.addSubToolBarSection(subToolBarSection);
        liveTimer = new AlcClockTimer(50, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                tick();
            }
        });
        if (live) {
            startLive();
        }
        audioTimer = new AlcClockTimer(33, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                audioTick();
            }
        });
        updateAudio();
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
        if (live) {
            startLive();
        }
        updateAudio();
    }

    @Override
    protected void deselect() {
        // The trail freezes where it is while another brush is in use
        if (liveTimer != null) {
            liveTimer.stop();
        }
        if (audioTimer != null) {
            audioTimer.stop();
        }
    }

    @Override
    protected void cleared() {
        undone.cleared(trail);
    }

    // ---------------------------------------------------------------- UI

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
        restyle();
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

        final AlcSubToggleButton rainbowButton = new AlcSubToggleButton("Rainbow", null);
        rainbowButton.setToolTipText("Off: blend straight between the colours. On: travel around the colour wheel");
        rainbowButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                rainbow = rainbowButton.isSelected();
                restyle();
            }
        });
        subToolBarSection.add(rainbowButton);

        final AlcSubSlider lengthSlider = new AlcSubSlider("Trail", 3, 60, trailLength);
        lengthSlider.setToolTipText("How many strokes the trail keeps");
        lengthSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                trailLength = lengthSlider.getValue();
                restyle();
            }
        });
        subToolBarSection.add(lengthSlider);

        final AlcSubSlider fadeSlider = new AlcSubSlider("Fade", 0, 30, fadeLength);
        fadeSlider.setToolTipText("How many of the oldest strokes fade out");
        fadeSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                fadeLength = fadeSlider.getValue();
                restyle();
            }
        });
        subToolBarSection.add(fadeSlider);

        final AlcSubToggleButton liveButton = new AlcSubToggleButton("Live", null);
        liveButton.setToolTipText("Keep ageing the trail over time, even when you stop drawing");
        liveButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                live = liveButton.isSelected();
                if (live) {
                    startLive();
                } else {
                    liveTimer.stop();
                }
            }
        });
        subToolBarSection.add(liveButton);

        final AlcSubSlider rateSlider = new AlcSubSlider("BPM", 10, 300, rate);
        rateSlider.setToolTipText("Live ageing speed: steps per minute (set to the track's BPM for one step per beat)");
        rateSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                rate = rateSlider.getValue();
            }
        });
        subToolBarSection.add(rateSlider);

        final AlcSubSlider speedSlider = new AlcSubSlider("Speed", 0, 35, multiplier);
        speedSlider.setToolTipText("How much fast movement stretches the stroke (as in Speed Shapes)");
        speedSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                multiplier = speedSlider.getValue();
            }
        });
        subToolBarSection.add(speedSlider);

        final AlcSubToggleButton lineStyleButton = new AlcSubToggleButton("Straight", null);
        lineStyleButton.setToolTipText("Straight line segments instead of curves");
        lineStyleButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                freeform = !lineStyleButton.isSelected();
            }
        });
        subToolBarSection.add(lineStyleButton);

        // ---- music
        final AlcSubToggleButton beatButton = new AlcSubToggleButton("Beat", null);
        beatButton.setToolTipText("Age the trail one step on every beat the Audio input hears");
        beatButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                beatStep = beatButton.isSelected();
                updateAudio();
            }
        });
        subToolBarSection.add(beatButton);
        subToolBarSection.add(AlcSubControls.slider("React", "How strongly the strokes move with the music (Pulse, Shift, Swell and Ripple together)", 0, 100, react, new AlcSubControls.Setter() {

            public void set(int v) {
                react = v;
                updateAudio();
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Pulse", "Kick drums flash the newest strokes bright and solid", 0, 100, pulse, new AlcSubControls.Setter() {

            public void set(int v) {
                pulse = v;
                updateAudio();
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Shift", "The gradient drifts round the colour wheel, faster when the music is loud", 0, 100, shift, new AlcSubControls.Setter() {

            public void set(int v) {
                shift = v;
                updateAudio();
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Swell", "The bass stretches the stroke you are drawing", 0, 100, swell, new AlcSubControls.Setter() {

            public void set(int v) {
                swell = v;
                updateAudio();
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Ripple", "How much the sound wave ripples along the strokes", 0, 100, ripple, new AlcSubControls.Setter() {

            public void set(int v) {
                ripple = v;
                updateAudio();
            }
        }));
    }

    /** Listen to the music only while one of the music options is on */
    private void updateAudio() {
        if (audioTimer == null) {
            return;
        }
        if (beatStep || pulse > 0 || shift > 0 || swell > 0 || ripple > 0) {
            audio.use();
            if (!audioTimer.isRunning()) {
                lastBeat = audio.getBeatCount();
                lastKick = audio.getKickCount();
                audioTimer.start();
            }
        } else {
            audioTimer.stop();
            unripple();
            if (flash != 0 || hueDrift != 0) {
                flash = 0;
                hueDrift = 0;
                restyle();
            }
        }
    }

    private void audioTick() {
        boolean changed = false;
        int beats = audio.getBeatCount();
        undone.none(trail);   // (redone ones join in again)
        int newBeats = beats - lastBeat;
        lastBeat = beats;
        if (beatStep && newBeats > 0 && !trail.isEmpty()) {
            for (Stroke st : trail) {
                st.age += Math.min(4, newBeats);
            }
            changed = true;
        }
        int kicks = audio.getKickCount();
        if (pulse > 0) {
            if (kicks != lastKick) {
                flash = 1;
                changed = true;
            } else if (flash > 0.01f) {
                flash *= 0.82f;
                changed = true;
            } else if (flash != 0) {
                flash = 0;
                changed = true;
            }
        }
        lastKick = kicks;
        if (shift > 0) {
            hueDrift = (hueDrift + shift / 100f * reactAmt() * (0.0015f + 0.03f * audio.getLevel())) % 1f;
            changed = true;
        }
        if (changed && !trail.isEmpty()) {
            restyle();
        }
        rippleTick();
    }

    /** React: 0 .. 2, 1 at the middle */
    private float reactAmt() {
        return react / 50f;
    }

    /** Move every stroke in the trail along the live sound wave (Ripple) */
    private void rippleTick() {
        float amt = ripple / 50f * reactAmt();
        if (amt <= 0 || trail.isEmpty()) {
            unripple();
            return;
        }
        float lvl = audio.getLevel();
        // the kick flash adds a bump; Pulse doesn't need to be on for it
        float off = amt * (26f * lvl + 18f * kickBump());
        ripplePhase += 0.25f + 1.5f * lvl;
        wave = audio.getWaveform(wave);
        float peak = 0.0001f;
        for (float v : wave) {
            peak = Math.max(peak, Math.abs(v));
        }
        for (Stroke st : trail) {
            for (int i = 0; i < st.shapes.size(); i++) {
                if (st.base[i] != null) {
                    st.shapes.get(i).setPath(wiggle(st.base[i], off, peak, st.seed + i));
                }
            }
        }
        rippled = true;
        canvas.requestRedraw();
    }

    private float bump;
    private int bumpKick;

    private float kickBump() {
        int k = audio.getKickCount();
        if (k != bumpKick) {
            bumpKick = k;
            bump = 1;
        } else {
            bump *= 0.82f;
        }
        return bump;
    }

    /** Put the strokes back to how they were drawn */
    private void unripple() {
        if (!rippled) {
            return;
        }
        rippled = false;
        for (Stroke st : trail) {
            for (int i = 0; i < st.shapes.size(); i++) {
                if (st.base[i] != null) {
                    st.shapes.get(i).setPath(new java.awt.geom.GeneralPath(st.base[i]));
                }
            }
        }
        if (canvas != null) {
            canvas.requestRedraw();
        }
    }

    /** The outline with each point pushed sideways by the sound wave (the same ripple the other music brushes have) */
    private java.awt.geom.GeneralPath wiggle(java.awt.geom.GeneralPath base, float ripple, float peak, float seed) {
        java.awt.geom.GeneralPath out = new java.awt.geom.GeneralPath();
        float[] pt = new float[6];
        float px = Float.NaN, py = 0;
        int i = 0, n = wave == null ? 0 : wave.length;
        for (java.awt.geom.PathIterator it = base.getPathIterator(null); !it.isDone(); it.next()) {
            int type = it.currentSegment(pt);
            int count = type == java.awt.geom.PathIterator.SEG_CUBICTO ? 3 : type == java.awt.geom.PathIterator.SEG_QUADTO ? 2
                    : type == java.awt.geom.PathIterator.SEG_CLOSE ? 0 : 1;
            for (int k = 0; k < count; k++) {
                float x = pt[k * 2], y = pt[k * 2 + 1];
                float nx = 0, ny = 0;
                if (!Float.isNaN(px)) {
                    float dx = x - px, dy = y - py;
                    float len = (float) Math.hypot(dx, dy);
                    if (len > 0.001f) {
                        nx = -dy / len;
                        ny = dx / len;
                    }
                }
                px = x;
                py = y;
                float w = n > 0 ? wave[(i * 7) % n] / peak : 0;
                float off = ripple * (0.6f * w + 0.4f * (float) Math.sin(i * 0.35f + ripplePhase + seed));
                pt[k * 2] = x + nx * off;
                pt[k * 2 + 1] = y + ny * off;
                i++;
            }
            switch (type) {
                case java.awt.geom.PathIterator.SEG_MOVETO: out.moveTo(pt[0], pt[1]); break;
                case java.awt.geom.PathIterator.SEG_LINETO: out.lineTo(pt[0], pt[1]); break;
                case java.awt.geom.PathIterator.SEG_QUADTO: out.quadTo(pt[0], pt[1], pt[2], pt[3]); break;
                case java.awt.geom.PathIterator.SEG_CUBICTO: out.curveTo(pt[0], pt[1], pt[2], pt[3], pt[4], pt[5]); break;
                default: out.closePath();
            }
        }
        return out;
    }

    private static Color rotate(Color c, float by) {
        float[] hsb = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
        float h = hsb[0] + by;
        return Color.getHSBColor(h - (float) Math.floor(h), hsb[1], hsb[2]);
    }

    private static Color opaque(Color c) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue());
    }

    // ----------------------------------------------------------- Drawing

    @Override
    public void mousePressed(MouseEvent e) {
        Point p = e.getPoint();
        AlcShape shape = new AlcShape(p);
        shape.setColor(startColor);
        canvas.createShapes.add(shape);
        canvas.redraw();
        oldP = p;
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        if (canvas.hasCreateShapes() && oldP != null) {
            Point p = e.getPoint();
            int speed = (Math.abs(p.x - oldP.x) + Math.abs(p.y - oldP.y)) / 2;
            double d = speed * multiplier;
            if (swell > 0) {
                d *= 1 + 3 * swell / 100f * reactAmt() * audio.getBass();   // the bass stretches the stroke
            }
            double angle = Math.atan2(p.y - oldP.y, p.x - oldP.x);
            Point pt = new Point((int) (p.x + d * Math.cos(angle)), (int) (p.y + d * Math.sin(angle)));
            if (freeform) {
                canvas.getCurrentCreateShape().curveTo(pt);
            } else {
                canvas.getCurrentCreateShape().lineTo(pt);
            }
            canvas.redraw();
            oldP = p;
        }
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        oldP = null;
        // Everything this stroke made (including shapes from Affects like Mirror)
        List<AlcShape> made = new ArrayList<AlcShape>(canvas.createShapes);
        made.addAll(canvas.affectShapes);
        canvas.commitShapes();
        if (made.isEmpty()) {
            return;
        }
        for (Stroke s : trail) {
            s.age += 1;
        }
        Stroke made0 = new Stroke(made);
        followColours();
        made0.start = startColor;
        made0.end = endColor;
        made0.rainbow = rainbow;
        trail.add(0, made0);
        restyle();
    }

    // ------------------------------------------------------------ Ageing

    private void startLive() {
        lastTick = AlcTime.ms();
        liveTimer.start();
    }

    private void tick() {
        long now = AlcTime.ms();
        float steps = (now - lastTick) / 60000f * rate;
        lastTick = now;
        if (trail.isEmpty() || steps <= 0) {
            return;
        }
        for (Stroke s : trail) {
            s.age += steps;
        }
        restyle();
    }

    /** Recolour, fade and prune the trail, then redraw the canvas. */
    private void restyle() {
        if (canvas == null) {
            return;
        }
        // Shapes that still exist on the canvas (undo or clear may have removed some)
        IdentityHashMap<AlcShape, Boolean> onCanvas = AlcStrokeRecorder.onCanvas();
        List<AlcShape> remove = new ArrayList<AlcShape>();
        boolean changed = false;
        Iterator<Stroke> it = trail.iterator();
        while (it.hasNext()) {
            Stroke st = it.next();
            boolean present = false;
            for (AlcShape s : st.shapes) {
                if (onCanvas.containsKey(s)) {
                    present = true;
                    break;
                }
            }
            if (!present) {
                undone.keep(st);
                it.remove();
                changed = true;
                continue;
            }
            if (st.age >= trailLength) {
                remove.addAll(st.shapes);
                it.remove();
                continue;
            }
            float t = trailLength > 1 ? Math.min(1f, st.age / (trailLength - 1)) : 1f;
            Color c = blend(st, t);
            if (shift > 0 && hueDrift != 0) {
                c = rotate(c, hueDrift);
            }
            float fade = fadeLength > 0 ? Math.min(1f, (trailLength - st.age) / fadeLength) : 1f;
            // a kick flashes the newest strokes towards white and solid
            float fl = pulse > 0 ? Math.min(1f, flash * pulse / 100f * reactAmt()) * Math.max(0f, 1f - st.age / Math.max(3f, trailLength * 0.5f)) : 0f;
            if (fl > 0) {
                c = new Color(Math.round(c.getRed() + (255 - c.getRed()) * fl * 0.6f),
                        Math.round(c.getGreen() + (255 - c.getGreen()) * fl * 0.6f),
                        Math.round(c.getBlue() + (255 - c.getBlue()) * fl * 0.6f));
            }
            // Kinseam: only touch strokes whose look actually changes this step
            int fadeKey = Math.round(fade * 255) + 256 * Math.round(fl * 255);
            if (c.getRGB() == st.lastRgb && fadeKey == st.lastFade) {
                continue;
            }
            st.lastRgb = c.getRGB();
            st.lastFade = fadeKey;
            changed = true;
            for (int i = 0; i < st.shapes.size(); i++) {
                AlcShape s = st.shapes.get(i);
                float a = st.baseAlpha[i] * fade;
                a += (255 - a) * fl;
                s.setAlpha(Math.max(0, Math.min(255, Math.round(a))));
                s.setColor(c);
            }
        }
        if (!remove.isEmpty()) {
            changed = true;
            IdentityHashMap<AlcShape, Boolean> gone = new IdentityHashMap<AlcShape, Boolean>();
            for (AlcShape s : remove) {
                gone.put(s, Boolean.TRUE);
            }
            Iterator<AlcShape> si = canvas.shapes.iterator();
            while (si.hasNext()) {
                if (gone.containsKey(si.next())) {
                    si.remove();
                }
            }
        }
        if (changed) {
            canvas.requestRedraw();   // rebuild Alchemy's cached image with the new colours
        }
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
        // Travel forward around the wheel (red -> yellow -> green -> blue)
        float hb = b[0] < a[0] ? b[0] + 1f : b[0];
        float h = a[0] + (hb - a[0]) * t;
        return Color.getHSBColor(h - (float) Math.floor(h),
                a[1] + (b[1] - a[1]) * t,
                a[2] + (b[2] - a[2]) * t);
    }
}
