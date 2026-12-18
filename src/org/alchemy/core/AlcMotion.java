/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.GradientPaint;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.prefs.Preferences;
import javax.swing.Timer;

/**
 * Canvas motion for Kinseam (toolbar > Motion): everything already drawn
 * slowly turns, zooms and drifts around the motion centre. The movement adds up
 * frame after frame, so older strokes have travelled further than new ones -
 * zoom in for a feedback tunnel, out for a vortex. The music speeds it up and
 * each kick gives it a push. Strokes a live brush is animating are left alone.
 * Freeze can also stop the motion (option), locking everything in place.
 */
public final class AlcMotion {

    private static final AlcMotion INSTANCE = new AlcMotion();

    public static AlcMotion get() {
        return INSTANCE;
    }

    private final Preferences prefs = Preferences.userRoot().node("org/alchemy/motion");
    private boolean enabled = false;
    int spin, zoom, driftX, driftY, react, kick;
    /** AlcMotionMath style, Breathe in bars (0 off), and what it moves around */
    int style, breathe, centreMode;
    /** the middle of the newest stroke, when it was drawn (centre "Last stroke") */
    private Point2D.Float lastStroke;
    boolean freezeStops, cull;
    private Timer timer;
    private long lastFrame;
    private int lastKick;
    private float kickBump;
    /** path each shape had after our last move: if a brush replaced it, the shape is live */
    private IdentityHashMap<AlcShape, GeneralPath> seen = new IdentityHashMap<AlcShape, GeneralPath>();
    private Runnable onChange;

    private AlcMotion() {
        load();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                if (freezeStops && enabled) {
                    setEnabled(false);
                }
            }
        });
    }

    private void load() {
        spin = prefs.getInt("spin", 5);
        zoom = prefs.getInt("zoom", 5);
        driftX = prefs.getInt("driftX", 0);
        driftY = prefs.getInt("driftY", 0);
        react = prefs.getInt("react", 50);
        kick = prefs.getInt("kick", 30);
        style = AlcMotionMath.clamp(prefs.getInt("style", AlcMotionMath.TOGETHER), 0, AlcMotionMath.STYLES.length - 1);
        breathe = AlcMotionMath.clamp(prefs.getInt("breathe", 0), 0, 8);
        centreMode = AlcMotionMath.clamp(prefs.getInt("centre", AlcMotionMath.CENTRE_MIDDLE), 0, AlcMotionMath.CENTRES.length - 1);
        freezeStops = prefs.getBoolean("freezeStops", true);
        cull = prefs.getBoolean("cull", true);
    }

    /** A set was opened: take its Motion settings (on/off stays as it is) */
    void reload() {
        load();
        AlcMotionControls.sync();
        if (onChange != null) {
            onChange.run();
        }
    }

    void save() {
        // a slider the music is moving is saved at its home, not where the music has it now
        prefs.putInt("spin", AlcMotionControls.home("Spin", spin));
        prefs.putInt("zoom", AlcMotionControls.home("Zoom", zoom));
        prefs.putInt("driftX", AlcMotionControls.home("Drift X", driftX));
        prefs.putInt("driftY", AlcMotionControls.home("Drift Y", driftY));
        prefs.putInt("react", AlcMotionControls.home("Music", react));
        prefs.putInt("kick", AlcMotionControls.home("Kick push", kick));
        prefs.putInt("style", style);
        prefs.putInt("breathe", breathe);
        prefs.putInt("centre", centreMode);
        prefs.putBoolean("freezeStops", freezeStops);
        prefs.putBoolean("cull", cull);
        AlcMotionControls.sync();
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean on) {
        enabled = on;
        AlcMotionControls.sync();
        if (on) {
            AlcAudio.get().use();
            lastKick = AlcAudio.get().getKickCount();
            seen.clear();
            if (timer == null) {
                timer = new AlcClockTimer(33, new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        step();
                    }
                });
            }
            lastFrame = System.currentTimeMillis();
            timer.start();
        } else if (timer != null) {
            timer.stop();
        }
        if (onChange != null) {
            onChange.run();
        }
    }

    void setOnChange(Runnable r) {
        onChange = r;
    }

    private void step() {
        AlcCanvas c = Alchemy.canvas;
        if (c == null) {
            return;
        }
        long now = System.currentTimeMillis();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        AlcAudio audio = AlcAudio.get();
        int k = audio.getKickCount();
        if (k != lastKick) {
            lastKick = k;
            kickBump = 1f;
        }
        kickBump *= (float) Math.exp(-dt * 6);
        // music makes it faster: 1x when quiet, up to 1 + 2*react when loud, plus kick pushes
        float boost = 1f + (react / 100f) * 2f * audio.getLevel() + (kick / 100f) * 4f * kickBump;
        double angle = Math.toRadians(spin * 0.25 * dt * boost);          // spin 100 = 25 deg/s
        // zoom 100 = x1.5 per second (before the music boost); negative zooms out; Breathe swings it in and out
        double z = zoom * AlcMotionMath.breathe(AlcAudioClock.get().beatsNow(), breathe);
        double perSecond = z >= 0 ? 1 + z / 200.0 : 1 / (1 - z / 200.0);
        double factor = Math.pow(perSecond, dt * boost);
        float dx = driftX * 0.8f * dt * boost, dy = driftY * 0.8f * dt * boost;
        if (angle == 0 && factor == 1 && dx == 0 && dy == 0) {
            return;
        }
        Point2D.Float centre = centre(c);
        java.awt.Dimension size = c.getSize();
        Rectangle2D view = new Rectangle2D.Double(0, 0, size.width, size.height);
        // Together moves every stroke the same way: one transform for all
        AffineTransform together = style == AlcMotionMath.TOGETHER
                ? AlcMotionMath.transform(AlcMotionMath.TOGETHER, centre, view, view, angle, factor, dx, dy) : null;

        Rectangle2D keep = new Rectangle2D.Double(-size.width * 3, -size.height * 3, size.width * 7, size.height * 7);
        IdentityHashMap<AlcShape, GeneralPath> next = new IdentityHashMap<AlcShape, GeneralPath>();
        List<AlcShape> gone = new ArrayList<AlcShape>();
        for (AlcShape s : c.shapes) {
            GeneralPath p = s.getPath();
            if (p == null) {
                continue;
            }
            GeneralPath before = seen.get(s);
            // a live brush gave this shape a new path since the last frame: leave it to the brush
            if (before != null && before != p) {
                next.put(s, p);
                continue;
            }
            // new shapes wait one frame, to see whether a brush animates them
            if (before == null && !seen.isEmpty()) {
                Rectangle2D nb = p.getBounds2D();
                lastStroke = new Point2D.Float((float) nb.getCenterX(), (float) nb.getCenterY());
                next.put(s, p);
                continue;
            }
            AffineTransform t = together != null ? together
                    : AlcMotionMath.transform(style, centre, p.getBounds2D(), view, angle, factor, dx, dy);
            p.transform(t);
            if (s.hasSpine()) {
                for (Point2D.Float q : s.getSpine()) {
                    t.transform(q, q);
                }
            }
            GradientPaint gp = s.getGradientPaint();
            if (gp != null) {
                Point2D a = t.transform(gp.getPoint1(), null), b = t.transform(gp.getPoint2(), null);
                s.setGradientPaint(new GradientPaint((float) a.getX(), (float) a.getY(), gp.getColor1(),
                        (float) b.getX(), (float) b.getY(), gp.getColor2()));
            }
            // keep the same path object so brushes that hold it still see "their" shape
            s.setPath(p);
            next.put(s, s.getPath());
            if (cull) {
                Rectangle2D b = p.getBounds2D();
                if (!b.intersects(keep) || (b.getWidth() < 0.4 && b.getHeight() < 0.4 && factor < 1)) {
                    gone.add(s);
                }
            }
        }
        seen = next;
        if (!gone.isEmpty()) {
            AlcStrokeRecorder.removeShapes(gone);
        }
        c.requestRedraw();
    }

    private Point2D.Float centre(AlcCanvas c) {
        if (centreMode == AlcMotionMath.CENTRE_LAST && lastStroke != null) {
            return lastStroke;
        }
        if (centreMode == AlcMotionMath.CENTRE_PEN) {
            Point2D.Float pen = c.getPenLocation();
            if (pen != null) {
                return new Point2D.Float(pen.x, pen.y);
            }
        }
        java.awt.Dimension size = c.getSize();
        return new Point2D.Float(size.width / 2f, size.height / 2f);
    }

    /** Everything, as one line for Scenes and the MCP tool */
    AlcMotionMath.Settings settings() {
        AlcMotionMath.Settings s = new AlcMotionMath.Settings();
        s.on = enabled;
        s.style = style;
        s.spin = AlcMotionControls.home("Spin", spin);
        s.zoom = AlcMotionControls.home("Zoom", zoom);
        s.driftX = AlcMotionControls.home("Drift X", driftX);
        s.driftY = AlcMotionControls.home("Drift Y", driftY);
        s.react = AlcMotionControls.home("Music", react);
        s.kick = AlcMotionControls.home("Kick push", kick);
        s.breathe = breathe;
        s.centre = centreMode;
        return s;
    }

    /** Take every setting from s (and turn Motion on or off to match), then save */
    void apply(AlcMotionMath.Settings s) {
        style = s.style;
        spin = s.spin;
        zoom = s.zoom;
        driftX = s.driftX;
        driftY = s.driftY;
        react = s.react;
        kick = s.kick;
        breathe = s.breathe;
        centreMode = s.centre;
        save();
        if (s.on != enabled) {
            setEnabled(s.on);
        } else if (onChange != null) {
            onChange.run();
        }
    }
}
