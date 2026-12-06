/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.prefs.Preferences;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;

/**
 * Kinseam GPU effects: Feedback (trails that zoom, spin, drift and shift colour), Glow and Blur,
 * pumped by the music. They work on the picture the graphics card draws, so they need
 * Draw with: Graphics card (Performance). Every control can be learned by MIDI (right-click).
 */
public final class AlcGpuFx {

    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/gpufx");
    static final String MODULE = "Effects";

    // settings, 0..100 (or -50..50 for directions)
    static volatile boolean on = PREFS.getBoolean("on", false);
    static volatile int trails = PREFS.getInt("trails", 70);
    static volatile int zoom = PREFS.getInt("zoom", 6);
    static volatile int spin = PREFS.getInt("spin", 0);
    static volatile int driftX = PREFS.getInt("driftX", 0);
    static volatile int driftY = PREFS.getInt("driftY", 0);
    static volatile int hue = PREFS.getInt("hue", 0);
    static volatile int glow = PREFS.getInt("glow", 40);
    static volatile int glowSize = PREFS.getInt("glowSize", 50);
    static volatile int blur = PREFS.getInt("blur", 0);
    static volatile int pump = PREFS.getInt("pump", 50);

    /** Strokes being drawn went through the effects in the last frame (the screen must not add them again) */
    static volatile boolean liveDrawnByGpu;

    private static float pumpNow;
    private static int lastKick = -1;
    private static long lastTime;
    private static AlcClockTimer timer;
    private static JDialog panel;

    private AlcGpuFx() {
    }

    /** The effects are on and something would show */
    static boolean active() {
        return on && (trails > 0 || glow > 0 || blur > 0);
    }

    /** Values for one frame, worked out on the Swing thread */
    static final class FxFrame {

        float keep, zoom, spin, dx, dy, hue, glow, glowSpread, blur;
        boolean trails;
    }

    static FxFrame frame() {
        long now = System.nanoTime();
        float dt = lastTime == 0 ? 1 / 60f : Math.min(0.1f, (now - lastTime) / 1e9f);
        lastTime = now;
        // a kick swells the zoom and the glow for a moment
        AlcAudio a = AlcAudio.get();
        int k = a.getKickCount();
        if (lastKick >= 0 && k != lastKick) {
            pumpNow = 1;
        }
        lastKick = k;
        pumpNow *= (float) Math.exp(-dt * 8);
        float p = pumpNow * pump / 100f;
        float f60 = dt * 60;   // the same look at any frame rate
        FxFrame fr = new FxFrame();
        fr.trails = trails > 0;
        // trails 1..100: how much of the last frame stays, per 60th of a second
        float keep60 = trails <= 0 ? 0 : 0.80f + 0.195f * (trails / 100f);
        fr.keep = (float) Math.pow(keep60, f60);
        fr.zoom = (float) Math.pow(1 + zoom / 50f * 0.03f + p * 0.03f, f60);
        fr.spin = (float) Math.toRadians(spin / 50f * 2f * f60);
        fr.dx = driftX / 50f * 8f * f60;
        fr.dy = driftY / 50f * 8f * f60;
        fr.hue = (float) Math.toRadians(hue / 100f * 8f * f60);
        fr.glow = glow / 100f * 1.6f * (1 + p * 1.5f);
        fr.glowSpread = 0.6f + glowSize / 100f * 3.4f;
        fr.blur = blur / 100f;
        return fr;
    }

    /** Keep frames coming while trails or the music pump move the picture */
    static void startClock() {
        if (timer != null) {
            return;
        }
        timer = new AlcClockTimer(16, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (active() && AlcGpu.isActive() && Alchemy.canvas != null) {
                    Alchemy.canvas.requestRedraw();
                }
            }
        });
        timer.start();
    }

    private static void save() {
        PREFS.putBoolean("on", on);
        PREFS.putInt("trails", trails);
        PREFS.putInt("zoom", zoom);
        PREFS.putInt("spin", spin);
        PREFS.putInt("driftX", driftX);
        PREFS.putInt("driftY", driftY);
        PREFS.putInt("hue", hue);
        PREFS.putInt("glow", glow);
        PREFS.putInt("glowSize", glowSize);
        PREFS.putInt("blur", blur);
        PREFS.putInt("pump", pump);
    }

    private static void changed() {
        save();
        startClock();
        if (Alchemy.canvas != null) {
            Alchemy.canvas.requestRedraw();
        }
    }

    //////////////////////////////////////////////////////////////
    // PANEL
    //////////////////////////////////////////////////////////////
    static boolean isPanelVisible() {
        return panel != null && panel.isVisible();
    }

    static void togglePanel(Frame owner) {
        if (panel == null) {
            panel = build(owner);
        }
        if (panel.isVisible()) {
            panel.setVisible(false);
        } else {
            AlcWindowMemory.place(panel, "effects", false);
            panel.setVisible(true);
        }
    }

    private interface Set {

        void set(int v);
    }

    private static JDialog build(Frame owner) {
        final JDialog d = new JDialog(owner, "Effects", false);
        AlcWindowMemory.remember(d, "effects");
        JPanel col = new JPanel();
        col.setLayout(new BoxLayout(col, BoxLayout.PAGE_AXIS));
        col.setBorder(BorderFactory.createEmptyBorder(10, 12, 8, 12));

        final JLabel note = new JLabel();
        col.add(row(AlcSubControls.toggle("Effects On", "Run the effects (needs Draw with: Graphics card in Performance)", on,
                new AlcSubControls.Setter() {

                    public void set(int v) {
                        on = v == 1;
                        changed();
                    }
                })));
        col.add(note);
        col.add(title("Feedback"));
        col.add(row(slider("Trails", "How long the picture lingers - 0 is off", 0, 100, trails, new Set() {

            public void set(int v) {
                trails = v;
            }
        }), slider("Zoom", "Trails grow outwards (right) or shrink inwards (left)", -50, 50, zoom, new Set() {

            public void set(int v) {
                zoom = v;
            }
        }), slider("Spin", "Trails turn clockwise (right) or anticlockwise (left)", -50, 50, spin, new Set() {

            public void set(int v) {
                spin = v;
            }
        })));
        col.add(row(slider("Drift X", "Trails slide sideways", -50, 50, driftX, new Set() {

            public void set(int v) {
                driftX = v;
            }
        }), slider("Drift Y", "Trails slide up (left) or down (right)", -50, 50, driftY, new Set() {

            public void set(int v) {
                driftY = v;
            }
        }), slider("Hue Shift", "Trails change colour as they fade", 0, 100, hue, new Set() {

            public void set(int v) {
                hue = v;
            }
        })));
        col.add(title("Glow and blur"));
        col.add(row(slider("Glow", "Light bleeding round bright strokes", 0, 100, glow, new Set() {

            public void set(int v) {
                glow = v;
            }
        }), slider("Glow Size", "How far the glow spreads", 0, 100, glowSize, new Set() {

            public void set(int v) {
                glowSize = v;
            }
        }), slider("Blur", "Soften the whole picture", 0, 100, blur, new Set() {

            public void set(int v) {
                blur = v;
            }
        })));
        col.add(title("Music"));
        col.add(row(slider("Pump", "Kicks swell the zoom and the glow", 0, 100, pump, new Set() {

            public void set(int v) {
                pump = v;
            }
        })));
        col.add(Box.createVerticalStrut(6));
        col.add(new JLabel("<html><small>Right-click any control to learn a MIDI knob or button for it.</small></html>"));
        for (Component c : col.getComponents()) {
            if (c instanceof javax.swing.JComponent) {
                ((javax.swing.JComponent) c).setAlignmentX(Component.LEFT_ALIGNMENT);
            }
        }
        JButton close = new JButton("Close");
        close.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                d.setVisible(false);
            }
        });
        JPanel buttons = new JPanel();
        buttons.add(close);
        JPanel root = new JPanel(new BorderLayout());
        root.add(col, BorderLayout.CENTER);
        root.add(buttons, BorderLayout.SOUTH);
        d.setContentPane(root);
        javax.swing.Timer t = new javax.swing.Timer(500, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (!d.isVisible()) {
                    return;
                }
                note.setText(!AlcGpu.isWanted()
                        ? "<html><small><font color='#e0a050'>Effects need Draw with: Graphics card (Performance window).</font></small></html>"
                        : !AlcGpu.isActive() && AlcGpu.status().contains("not available")
                        ? "<html><small><font color='#e0a050'>The graphics card is not available - effects are off.</font></small></html>"
                        : "<html><small>Effects run on the graphics card.</small></html>");
            }
        });
        t.start();
        d.pack();
        return d;
    }

    private static JLabel title(String s) {
        JLabel l = new JLabel(s);
        l.setFont(l.getFont().deriveFont(java.awt.Font.BOLD));
        l.setBorder(BorderFactory.createEmptyBorder(10, 0, 2, 0));
        return l;
    }

    private static JPanel row(Component... cs) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        for (Component c : cs) {
            p.add(c);
            AlcMidiMap.get().register(MODULE, c);
        }
        return p;
    }

    private static AlcSubSlider slider(String name, String tip, int min, int max, int v, final Set s) {
        return AlcSubControls.slider(name, tip, min, max, v, new AlcSubControls.Setter() {

            public void set(int val) {
                s.set(val);
                changed();
            }
        });
    }
}
