/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Component;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.JToggleButton;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;

/**
 * Kinseam puppets on the canvas. Once a frame the music moves the puppet (AlcPuppetRig) and every stroke drawn on a
 * part is carried along with it (AlcShape's carry: the brush keeps drawing it where it was drawn, at rest). The pen is
 * brought back to rest the same way, so a stroke lands where the pen is however the part is turned. Swing thread only.
 */
final class AlcPuppets {

    static final String[] MODES = {"Brush", "Puppeteer", "Draw a part", "Pivot"};
    /** what the buttons under the Layers list do, to the layer chosen there; each part has its own of them too */
    static final String[] LAYER = {"To front", "Forward", "Back", "To back", "Clear strokes", "Copy across", "Make other side"};
    private static final AlcPuppets INSTANCE = new AlcPuppets();

    static AlcPuppets get() {
        return INSTANCE;
    }

    /** what the pen does on the canvas */
    static final int BRUSH = 0, MOVE = 1, DRAW = 2, PIVOT = 3;
    /** the MIDI keys: "Puppet/Left wing: Turn" */
    static final String MODULE = "Puppet";
    /** paint on the whole puppet, as it moves; or on the background alone; otherwise on the part of this uid */
    static final String WHOLE = null, BACKGROUND = "";

    private AlcPuppet p = new AlcPuppet();
    final AlcPuppetRig rig = new AlcPuppetRig();
    private int mode = BRUSH;
    private String only = WHOLE;
    private boolean hideLayers, holdStill;
    /** the part chosen in the node view or with the pen (its uid) */
    private String chosen;
    private final List<Runnable> listeners = new ArrayList<Runnable>();
    private long last;
    /** a signal somebody plays by hand (the checks do) */
    final Map<String, Float> played = new HashMap<String, Float>();

    private final AlcClockTimer awake = new AlcClockTimer(16, new ActionListener() {

        public void actionPerformed(ActionEvent e) {
            // the frame clock runs while there is a puppet: frame() does the work
        }
    });

    private AlcPuppets() {
        syncControls();   // knobs learned in an earlier show find the general ones at once
    }

    AlcPuppet puppet() {
        return p;
    }

    boolean active() {
        return p.hasParts();
    }

    // ---------------------------------------------------------------- changing it

    /** Called after the puppet, or how it is worked with, changed */
    void addListener(Runnable r) {
        listeners.add(r);
    }

    void removeListener(Runnable r) {
        listeners.remove(r);
    }

    /** The puppet as the artist set it: settings the music is moving (Modulate) are where they were left */
    AlcPuppet snap() {
        AlcPuppet q = p.copy();
        for (Map.Entry<String, Component> e : controls.entrySet()) {
            if (e.getValue() instanceof AlcSubSlider && AlcModulation.get().isModulated(e.getKey())) {
                int v = AlcModulation.get().homeValue(e.getKey(), (AlcSubSlider) e.getValue());
                Object[] of = drives.get(e.getKey());
                if (of == null) {
                    q.movement = v;
                } else {
                    AlcPuppet.Node n = q.node(((Integer) of[0]).intValue());
                    if (n != null) {
                        n.set((String) of[1], v);
                    }
                }
            }
        }
        return q;
    }

    /** One thing the artist did to the puppet: it can be undone. merge: many of these in a row are one step */
    void edit(String name, Object merge, Runnable change) {
        final AlcPuppet before = snap();
        change.run();
        final AlcPuppet after = snap();
        AlcHistory.record(name, merge, new Runnable() {

            public void run() {
                put(before.copy());
            }
        }, new Runnable() {

            public void run() {
                put(after.copy());
            }
        });
        changed();
    }

    /** Another puppet takes its place, as one step */
    void replace(String name, final AlcPuppet q) {
        edit(name, null, new Runnable() {

            public void run() {
                p = q;
                rig.rest();
                only = WHOLE;
                chosen = null;
            }
        });
    }

    /** A file brings its own puppet: beside the one there is (parts it has already stay as they are) */
    void bringIn(final AlcPuppet q, String name) {
        edit("Puppet of " + name, null, new Runnable() {

            public void run() {
                if (active()) {
                    p.merge(q);
                    p.tidy();
                } else {
                    p = q;
                    rig.rest();
                }
            }
        });
    }

    /** For a shape on a part whose drawing isn't known: it stays as it is, on its part */
    static AlcLivingDrawing.Stroke standing(String part, java.awt.geom.GeneralPath p) {
        AlcLivingDrawing.Stroke s = new AlcLivingDrawing.Stroke();
        s.stillOnly = true;
        String[] v = part.split("\\|");   // see onPart()
        s.part = v[0];
        try {
            s.turn = v.length < 2 ? null : AlcLivingDrawing.matrix(v[1]);
            s.turn = s.turn != null && s.turn.isIdentity() ? null : s.turn;
            s.twinBy = v.length < 4 ? null : AlcLivingDrawing.matrix(v[3]);
            s.twin = s.twinBy == null ? null : v[2];
        } catch (RuntimeException e) {
            // damaged: without its reverse
        }
        s.middle(p.getBounds2D());
        return s;
    }

    private void put(AlcPuppet q) {
        p = q;
        changed();
    }

    /** One setting of one node, turned by hand (a run of these is one step) */
    void set(final AlcPuppet.Node n, final AlcPuppet.Setting s, final int v) {
        if (n.get(s.key) != s.clamp(v)) {
            p.touch(n, s.key);
            edit(n.title() + ": " + s.label, key(n, s.key), new Runnable() {

                public void run() {
                    n.set(s.key, v);
                }
            });
        }
    }

    /** the same object for the same setting, as AlcHistory wants it */
    private final Map<String, Object> keys = new HashMap<String, Object>();

    private Object key(AlcPuppet.Node n, String what) {
        String k = n.id + " " + what;
        Object o = keys.get(k);
        if (o == null) {
            keys.put(k, o = new Object());
        }
        return o;
    }

    void setMovement(final int v) {
        final int to = Math.max(0, Math.min(200, v));
        if (to != p.movement) {
            edit("Puppet movement", keys, new Runnable() {

                public void run() {
                    p.movement = to;
                }
            });
        }
    }

    void surprise() {
        if (active()) {
            edit("Surprise wiring", null, new Runnable() {

                public void run() {
                    AlcPuppetMaker.surprise(p, new java.util.Random());
                }
            });
        }
    }

    /** how often it changed (the canvas is saved again when it did) */
    int edits;

    /** The puppet is another one now, or stands differently */
    void changed() {
        edits++;
        if (only != WHOLE && only.length() > 0 && p.part(only) == null) {
            only = WHOLE;
        }
        look(Alchemy.canvas);
        if (chosen != null && chosen.length() > 0 && p.part(chosen) == null) {
            chosen = null;
        }
        if (active()) {
            if (!awake.isRunning()) {
                last = 0;
                awake.start();
            }
        } else {
            awake.stop();
            if (mode == MOVE || mode == PIVOT) {
                mode = BRUSH;
            }
            only = WHOLE;
        }
        syncControls();
        tell();
        if (Alchemy.canvas != null) {
            Alchemy.canvas.requestRedraw();
            Alchemy.canvas.repaint();
        }
        AlcPuppetFiles.keepSoon();
    }

    private void tell() {
        for (Runnable r : new ArrayList<Runnable>(listeners)) {
            r.run();
        }
    }

    private void look() {
        syncControls();
        tell();
        if (Alchemy.canvas != null) {
            Alchemy.canvas.repaint();
        }
    }

    int mode() {
        return mode;
    }

    void setMode(int m) {
        if ((m == MOVE || m == PIVOT) && !active()) {
            m = BRUSH;
        }
        if (m != mode) {
            drop();
            mode = m;
            look();
        }
    }

    boolean isHidden() {
        return hideLayers;
    }

    void setHidden(boolean on) {
        hideLayers = on;
        look();
    }

    boolean holdsStill() {
        return holdStill;
    }

    void setHoldStill(boolean on) {
        holdStill = on;
        look();
    }

    /** What is painted on: WHOLE, BACKGROUND, or a part's uid */
    String only() {
        return only;
    }

    void paintOn(String uid) {
        only = uid == null || uid.length() > 0 && p.part(uid) == null || !active() ? WHOLE : uid;
        if (only != null) {
            chosen = only;
        }
        AlcPuppetView.forget();
        look();
    }

    String onlyName() {
        return only == null ? "Whole puppet" : only.length() == 0 ? "Background" : p.part(only).title();
    }

    AlcPuppet.Node chosen() {
        return chosen == null ? null : p.part(chosen);
    }

    void choose(AlcPuppet.Node n) {
        String u = n == null ? null : n.uid;
        if (u == null ? chosen != null : !u.equals(chosen)) {
            chosen = u;
            tell();
            Alchemy.canvas.repaint();
        }
    }

    /** Jacob's own view shows one layer, lying still (the audience sees everything) */
    boolean layerView() {
        return only != WHOLE && mode != MOVE && active();
    }

    /** Where the layer lies in that view: as big as it goes */
    AffineTransform layerPlace(AlcCanvas c) {
        AlcPuppet.Node n = only == null || only.length() == 0 ? null : p.part(only);
        if (n == null) {
            return new AffineTransform();
        }
        double w = Math.max(1, c.getWidth()), h = Math.max(1, c.getHeight());
        Rectangle2D b = n.box();
        double k = Math.max(0.2, Math.min(4, Math.min(w * 0.66 / b.getWidth(), h * 0.78 / b.getHeight())));
        AffineTransform a = AffineTransform.getTranslateInstance(w * 0.39, h * 0.47);   // what the audience sees is in the corner on the right
        a.scale(k, k);
        a.translate(-b.getCenterX(), -b.getCenterY());
        return a;
    }

    // ---------------------------------------------------------------- the frame

    private final AlcPuppetRig.Source music = new AlcPuppetRig.Source() {

        public float signal(String name) {
            Float v = played.get(name);
            return v != null ? v.floatValue() : name.equals(AlcPuppetRig.INTENSITY) ? intensity.now() : AlcModulation.get().signal(name, AlcAudio.get(), AlcTime.ms());
        }
    };
    private final AlcIntensity intensity = new AlcIntensity();
    private long frameNo;

    /** Once a frame, after the brushes took their step and before the canvas draws */
    void frame(long now) {
        if (!active()) {
            last = 0;
            return;
        }
        float dt = last == 0 ? 0.016f : Math.max(0.001f, Math.min(0.1f, (now - last) / 1000f));
        last = now;
        AlcAudio au = AlcAudio.get();
        intensity.step(dt, au.getLevel(), au.getKickCount(), au.getSnareCount(), au.getHatCount());
        boolean still = holdStill && Alchemy.canvas != null && Alchemy.canvas.isPenDownNow() && open && !openLayer || gesture != null && (mode == DRAW || mode == PIVOT) && !layerView();
        if (!still) {
            AlcAudio.get().use();
            AlcModulation.get().countBars();
            rig.step(p, music, now / 1000.0, dt);
        }
        carry();
    }

    /** Every stroke goes where its part is now */
    void carry() {
        frameNo++;
        AlcCanvas c = Alchemy.canvas;
        if (c == null) {
            return;
        }
        boolean any = false;
        for (List<AlcShape> l : Arrays.asList(c.shapes, c.createShapes, c.affectShapes)) {
            for (int i = 0; i < l.size(); i++) {
                AlcShape s = l.get(i);
                if (s.drawn != null && s.drawn.part != null) {
                    any |= carry(s);
                }
            }
        }
        boolean moved = false, seen = false;
        for (AlcPuppet.Node n : p.nodes) {
            if (n.isPart()) {
                AffineTransform m = rig.state(n.id).m;
                seen |= n.seen;
                moved |= were.put(n.uid, m) != m;
            }
        }
        if (any || moved && seen) {
            c.requestRedraw();
        } else if (moved && !hideLayers) {
            c.repaint();
        }
    }

    private final Map<String, AffineTransform> were = new HashMap<String, AffineTransform>();

    private boolean carry(AlcShape s) {
        AlcLivingDrawing.Stroke d = s.drawn;
        if (d.carryFrame != frameNo) {
            d.carryFrame = frameNo;
            place(d);
        }
        AlcShape r = d.twinOn == null ? null : s.reverse();
        boolean moved = r != null && r.carryOn(d.twinCarry, d.twinShow);
        // (its part gone, it stays where it stands)
        return d.on != null && s.carryOn(d.carry, d.show) || moved;
    }

    /** Where a stroke's part puts it now, and its reverse on the other side */
    void place(AlcLivingDrawing.Stroke d) {
        AlcPuppet.Node n = p.part(d.part), t = d.twin == null ? null : p.part(d.twin);
        if (n == null) {
            d.on = null;
        } else {
            AlcPuppetRig.State st = rig.state(n.id);
            float ink = ink(st);
            if (d.on != st.m || d.ink != ink) {
                d.on = st.m;
                d.ink = ink;
                d.carry = stand(st.m, ink, d, null);
            }
            d.show = st.show;
        }
        if (t == null) {
            d.twinOn = null;
        } else {
            AlcPuppetRig.State st = rig.state(t.id);
            float ink = ink(st);
            if (d.twinOn != st.m || d.twinInk != ink) {
                d.twinOn = st.m;
                d.twinInk = ink;
                d.twinCarry = stand(st.m, ink, d, d.twinBy);
            }
            d.twinShow = st.show;
        }
    }

    private static float ink(AlcPuppetRig.State st) {
        return Math.abs(st.ink - 1) < 0.004f ? 1 : Math.round(st.ink * 256) / 256f;
    }

    private static AffineTransform stand(AffineTransform m, float ink, AlcLivingDrawing.Stroke d, AffineTransform across) {
        Point2D.Float mid = ink == 1 ? null : d.middle();
        if (mid == null && d.turn == null && across == null) {
            return m;
        }
        m = new AffineTransform(m);
        if (across != null) {
            m.concatenate(across);
        }
        if (d.turn != null) {
            m.concatenate(d.turn);
        }
        if (mid != null) {
            m.translate(mid.x, mid.y);
            m.scale(ink, ink);
            m.translate(-mid.x, -mid.y);
        }
        return m;
    }

    // ---------------------------------------------------------------- the other side

    private boolean symmetry;

    boolean symmetry() {
        return symmetry;
    }

    void setSymmetry(boolean on) {
        symmetry = on;
        look();
    }

    /** A stroke begins on a part: with Symmetry on, the part on the other side has the reverse of it */
    void pair(AlcLivingDrawing.Stroke d) {
        AlcPuppet.Node n = symmetry ? p.part(d.part) : null, q = n == null ? null : p.mate(n);
        if (q != null) {
            d.twin = q.uid;
            d.twinBy = AlcPuppet.across(n, q);
        }
    }

    /** The reverse of this shape where it is now, or null */
    private AlcShape reverse(AlcShape s) {
        AlcLivingDrawing.Stroke d = s.drawn;
        if (d == null || d.twin == null) {
            return null;
        }
        if (d.twinOn == null) {
            place(d);   // new
            if (d.twinOn == null) {
                return null;
            }
        }
        AlcShape r = s.reverse();
        r.carryOn(d.twinCarry, d.twinShow);
        return r;
    }

    /** the part a kept shape is on, with its reverse: what standing() reads */
    static String onPart(AlcLivingDrawing.Stroke d) {
        return d.turn == null && d.twin == null ? d.part : d.part + "|" + AlcLivingDrawing.matrix(d.turn == null ? new AffineTransform() : d.turn)
                + (d.twin == null ? "" : "|" + d.twin + "|" + AlcLivingDrawing.matrix(d.twinBy));
    }

    // ---------------------------------------------------------------- the layers

    /** The stroke being drawn lies under something: it is drawn in its place among the others, not on top of the picture */
    private boolean under;

    boolean under() {
        return under && active();
    }

    /** Is there anything in front of the layer the pen is on, or of its reverse? */
    private void look(AlcCanvas c) {
        under = false;
        if (!active() || !open || c == null) {
            return;
        }
        List<String> l = p.layers();
        AlcPuppet.Node n = penPart == null ? null : p.part(penPart), q = symmetry && n != null ? p.mate(n) : null;
        int at = l.indexOf(n == null ? BACKGROUND : n.uid);
        if (q != null) {
            at = Math.min(at, l.indexOf(q.uid));
        }
        Map<String, Boolean> above = new HashMap<String, Boolean>();
        for (int i = at + 1; i < l.size(); i++) {
            AlcPuppet.Node o = p.part(l.get(i));
            under |= o != null && o.seen || q != null && l.get(i).equals(q.uid);
            above.put(l.get(i), Boolean.TRUE);
        }
        for (int i = 0; !under && i < c.shapes.size(); i++) {
            AlcLivingDrawing.Stroke d = c.shapes.get(i).drawn;
            under = above.containsKey(layerOf(d)) || d != null && d.twin != null && above.containsKey(d.twin);
        }
    }

    private String layerOf(AlcLivingDrawing.Stroke d) {
        return d == null || d.part == null || p.part(d.part) == null ? BACKGROUND : d.part;
    }

    /**
     * The canvas as it is drawn: every layer's picture (if the audience sees it) with its strokes on it, from the back to
     * the front, and the reverses where they belong. live: the strokes being drawn are among them.
     */
    ArrayList<AlcShape> arranged(AlcCanvas c, boolean live) {
        List<String> l = p.layers();
        Map<String, ArrayList<AlcShape>> of = new HashMap<String, ArrayList<AlcShape>>();
        for (String s : l) {
            of.put(s, new ArrayList<AlcShape>());
        }
        int all = 0;
        List<List<AlcShape>> from = new ArrayList<List<AlcShape>>();
        from.add(c.shapes);
        if (live) {
            from.add(c.createShapes);
            from.add(c.affectShapes);
        }
        for (List<AlcShape> f : from) {
            for (int i = 0; i < f.size(); i++) {
                AlcShape s = f.get(i), r = reverse(s);
                ArrayList<AlcShape> in = s.drawn == null || s.drawn.part == null ? null : of.get(s.drawn.part);
                (in == null ? of.get(BACKGROUND) : in).add(s);
                all++;
                if (r != null) {
                    of.get(s.drawn.twin).add(r);
                    all++;
                }
            }
        }
        ArrayList<AlcShape> out = new ArrayList<AlcShape>(all + 16);
        for (String s : l) {
            AlcPuppet.Node n = s.length() == 0 ? null : p.part(s);
            if (n != null && n.seen) {
                art(n, out);
            }
            out.addAll(of.get(s));
        }
        return out;
    }

    /** The strokes being drawn, as they are laid over the picture: with their reverses, or none if the picture has them */
    ArrayList<AlcShape> over(AlcCanvas c) {
        ArrayList<AlcShape> out = new ArrayList<AlcShape>();
        if (under()) {
            return out;
        }
        for (List<AlcShape> f : Arrays.asList(c.createShapes, c.affectShapes)) {
            for (int i = 0; i < f.size(); i++) {
                AlcShape s = f.get(i), r = active() ? reverse(s) : null;
                if (r != null) {
                    out.add(r);
                }
                out.add(s);
            }
        }
        return out;
    }

    /** The layer the buttons work on: the one painted on, or else the one chosen (BACKGROUND too); null: none */
    String layer() {
        return !active() ? null : only != WHOLE ? only : chosen;
    }

    String layerName(String layer) {
        return layer == null ? "No layer" : layer.length() == 0 ? "Background" : p.part(layer).title();
    }

    void chooseLayer(String layer) {
        if (layer == null ? chosen != null : !layer.equals(chosen)) {
            chosen = layer;
            if (only != WHOLE && layer != null && !only.equals(layer)) {
                paintOn(layer);   // one layer is painted on alone: now this one
                return;
            }
            look();
        }
    }

    private static boolean none(String layer) {
        if (layer == null) {
            AlcNote.say("Choose a layer first: tap it in the Layers list, or paint on it");
        }
        return layer == null;
    }

    /** by: how many places towards the front */
    void stack(final String layer, int by) {
        if (none(layer)) {
            return;
        }
        int at = p.layers().indexOf(layer), last = p.layers().size() - 1;
        final int to = Math.max(0, Math.min(last, by <= -last ? 0 : by >= last ? last : at + by));
        stackAt(layer, to);
    }

    void stackAt(final String layer, final int to) {
        if (p.layers().indexOf(layer) != to) {
            edit("Order of " + layerName(layer), null, new Runnable() {

                public void run() {
                    p.stack(layer, to);
                }
            });
        }
    }

    float intensity() {
        return intensity.now();
    }

    /** The parts on this one's joint beat like wings, faster as the music gets more intense; or no longer */
    void flutter(String layer) {
        if (none(layer)) {
            return;
        }
        final AlcPuppet.Node n = p.part(layer), j = n == null ? null : p.joint(n);
        if (j == null) {
            AlcNote.say("Choose a part that hangs on another, such as a wing");
            return;
        }
        final boolean on = j.get("flutter") == 0;
        edit(on ? "Flutter" : "No flutter", null, new Runnable() {

            public void run() {
                if (on) {
                    p.flutter(j, 20);
                } else {
                    j.set("flutter", 0);
                }
            }
        });
    }

    void flipPart(String layer, final boolean across) {
        final AlcPuppet.Node n = layer == null ? null : p.part(layer);
        if (none(layer)) {
            return;
        } else if (n == null) {
            AlcNote.say("The background can't be flipped");
            return;
        }
        edit("Flip " + n.title(), null, new Runnable() {

            public void run() {
                if (across) {
                    n.flipX = !n.flipX;
                } else {
                    n.flipY = !n.flipY;
                }
            }
        });
    }

    /** The puppet and its strokes changed together, as one step to undo. taken: shapes that go from the canvas */
    private void both(String name, final Runnable change) {
        final AlcCanvas c = Alchemy.canvas;
        final AlcPuppet before = snap();
        final ArrayList<AlcShape> shapes = new ArrayList<AlcShape>(c.shapes);
        final ArrayList<Integer> groups = new ArrayList<Integer>(c.shapeGroups), sizes = new ArrayList<Integer>(c.shapeGroupsSize);
        final List<AlcLivingDrawing.Stroke> past = AlcLiving.get().past();
        final IdentityHashMap<AlcLivingDrawing.Stroke, Object[]> was = sides(shapes);
        change.run();
        final AlcPuppet after = snap();
        final IdentityHashMap<AlcShape, Boolean> gone = new IdentityHashMap<AlcShape, Boolean>();
        for (AlcShape s : shapes) {
            gone.put(s, Boolean.TRUE);
        }
        for (AlcShape s : c.shapes) {
            gone.remove(s);
        }
        final List<AlcLivingDrawing.Stroke> pastAfter = AlcLiving.get().past();
        final IdentityHashMap<AlcLivingDrawing.Stroke, Object[]> now = sides(shapes);
        AlcHistory.record(name, null, new Runnable() {

            public void run() {
                sides(was);
                if (!gone.isEmpty()) {
                    // what brushes made since stays, on top
                    IdentityHashMap<AlcShape, Boolean> had = new IdentityHashMap<AlcShape, Boolean>();
                    for (AlcShape s : shapes) {
                        had.put(s, Boolean.TRUE);
                    }
                    ArrayList<AlcShape> all = new ArrayList<AlcShape>(shapes);
                    for (AlcShape s : c.shapes) {
                        if (!had.containsKey(s)) {
                            all.add(s);
                        }
                    }
                    c.shapes.clear();
                    c.shapes.addAll(all);
                    c.shapeGroups.clear();
                    c.shapeGroups.addAll(groups);
                    c.shapeGroupsSize.clear();
                    c.shapeGroupsSize.addAll(sizes);
                    AlcLiving.get().past(past);
                }
                put(before.copy());
                carry();
                c.redraw(true);
            }
        }, new Runnable() {

            public void run() {
                sides(now);
                if (!gone.isEmpty()) {
                    AlcLayerLimit.clear(gone);
                    AlcLiving.get().past(pastAfter);
                }
                put(after.copy());
                carry();
                c.redraw(true);
            }
        });
        changed();
        carry();
        c.redraw(true);
    }

    /** which part every stroke is on, and which its reverse */
    private static IdentityHashMap<AlcLivingDrawing.Stroke, Object[]> sides(List<AlcShape> shapes) {
        IdentityHashMap<AlcLivingDrawing.Stroke, Object[]> m = new IdentityHashMap<AlcLivingDrawing.Stroke, Object[]>();
        for (AlcShape s : shapes) {
            AlcLivingDrawing.Stroke d = s.drawn;
            if (d != null && !m.containsKey(d)) {
                m.put(d, new Object[]{d.part, d.turn, d.twin, d.twinBy});
            }
        }
        return m;
    }

    private static void sides(IdentityHashMap<AlcLivingDrawing.Stroke, Object[]> m) {
        for (Map.Entry<AlcLivingDrawing.Stroke, Object[]> e : m.entrySet()) {
            Object[] v = e.getValue();
            side(e.getKey(), (String) v[0], (AffineTransform) v[1], (String) v[2], (AffineTransform) v[3]);
        }
    }

    private static void side(AlcLivingDrawing.Stroke d, String part, AffineTransform turn, String twin, AffineTransform by) {
        d.part = part;
        d.turn = turn;
        d.twin = twin;
        d.twinBy = by;
        d.on = d.twinOn = null;   // worked out anew
        d.carryFrame = -1;
    }

    /** Clear one layer: the strokes on it go, those on the others stay. A stroke whose reverse is on another part leaves that there */
    int clear(final String layer) {
        final AlcCanvas c = Alchemy.canvas;
        if (none(layer)) {
            return 0;
        }
        final IdentityHashMap<AlcShape, Boolean> gone = new IdentityHashMap<AlcShape, Boolean>();
        final IdentityHashMap<AlcLivingDrawing.Stroke, Boolean> over = new IdentityHashMap<AlcLivingDrawing.Stroke, Boolean>(), off = new IdentityHashMap<AlcLivingDrawing.Stroke, Boolean>();
        int n = 0;
        for (AlcShape s : c.shapes) {
            AlcLivingDrawing.Stroke d = s.drawn;
            boolean here = layerOf(d).equals(layer), there = d != null && d.twin != null && d.twin.equals(layer);
            boolean other = d != null && d.twin != null && !there && p.part(d.twin) != null;
            if (here && other) {
                over.put(d, Boolean.TRUE);
            } else if (here) {
                gone.put(s, Boolean.TRUE);
            } else if (there) {
                off.put(d, Boolean.TRUE);
            }
            n += here || there ? 1 : 0;
        }
        final List<AlcLivingDrawing.Stroke> past = new ArrayList<AlcLivingDrawing.Stroke>();
        for (AlcLivingDrawing.Stroke d : AlcLiving.get().past()) {
            if (!layerOf(d).equals(layer)) {
                past.add(d);
            }
        }
        if (n == 0) {
            AlcNote.say(layerName(layer) + " has no strokes on it");
            return 0;
        }
        AlcShowLog.note("Clear " + layerName(layer) + " (" + n + " shapes)");
        AlcEchoes.get().forget();
        both("Clear " + layerName(layer), new Runnable() {

            public void run() {
                for (AlcLivingDrawing.Stroke d : over.keySet()) {
                    AffineTransform a = new AffineTransform(d.twinBy);
                    if (d.turn != null) {
                        a.concatenate(d.turn);
                    }
                    side(d, d.twin, a, null, null);
                }
                for (AlcLivingDrawing.Stroke d : off.keySet()) {
                    side(d, d.part, d.turn, null, null);
                }
                if (!gone.isEmpty()) {
                    AlcLayerLimit.clear(gone);
                }
                AlcLiving.get().past(past);
            }
        });
        AlcNote.say("Cleared " + layerName(layer) + ". Undo brings its strokes back");
        return n;
    }

    /** The Clear button: while one layer is painted on, that one alone. False: the whole canvas is meant */
    boolean clearOne() {
        if (only == WHOLE || !active()) {
            return false;
        }
        clear(only);
        return true;
    }

    /** The strokes that are on this part already get their reverse on the other side. make: the other side is made first */
    void across(final String layer, final boolean make) {
        final AlcPuppet.Node n = layer == null ? null : p.part(layer);
        if (none(layer)) {
            return;
        } else if (n == null) {
            AlcNote.say("The background has no other side");
            return;
        }
        final AlcPuppet.Node q = make ? null : p.mate(n);
        if (!make && q == null) {
            AlcNote.say(n.title() + " has no other side: choose one from its menu");
            return;
        }
        int k = 0;
        for (AlcShape s : Alchemy.canvas.shapes) {
            k += s.drawn != null && n.uid.equals(s.drawn.part) && s.drawn.twin == null ? 1 : 0;
        }
        if (!make && k == 0) {
            AlcNote.say("Every stroke on " + n.title() + " is on the other side already");
            return;
        }
        both(make ? "Other side of " + n.title() : "Copy across from " + n.title(), new Runnable() {

            public void run() {
                AlcPuppet.Node to = make ? p.otherSide(n) : q;
                AffineTransform by = AlcPuppet.across(n, to);
                for (AlcShape s : Alchemy.canvas.shapes) {
                    AlcLivingDrawing.Stroke d = s.drawn;
                    if (d != null && n.uid.equals(d.part) && d.twin == null) {
                        side(d, d.part, d.turn, to.uid, by);
                    }
                }
            }
        });
        if (!make) {
            AlcNote.say("The strokes of " + n.title() + " are on " + (q == n ? "both sides of its pivot" : q.title()) + " too");
        }
    }

    void setMate(final AlcPuppet.Node n, final String mate) {
        edit("Other side of " + n.title(), null, new Runnable() {

            public void run() {
                n.mate = mate;
            }
        });
    }

    // ---------------------------------------------------------------- the pen

    /** a stroke is being drawn (or was the last thing drawn): on this part (null: on none) */
    private String penPart;
    private boolean open, openLayer;

    /** The part the stroke being drawn belongs to, or null */
    String penPart() {
        return penPart;
    }

    private static boolean live() {
        return !AlcSongs.get().isFeeding() && !AlcAutoDraw.get().isReplaying();
    }

    /** The topmost part here on the canvas, or null */
    AlcPuppet.Node at(double x, double y) {
        double reach = hideLayers ? 45 : 14;   // nothing to aim at: be generous
        List<AlcPuppet.Node> l = p.parts();
        for (double pad : new double[]{0, reach}) {
            for (int i = l.size() - 1; i >= 0; i--) {
                AlcPuppetRig.State s = rig.state(l.get(i).id);
                Point2D q = back(s.m, x, y);
                if (q != null && l.get(i).mask().near(q.getX(), q.getY(), pad / Math.max(0.05, s.scale))) {
                    return l.get(i);
                }
            }
        }
        return null;
    }

    private static Point2D back(AffineTransform m, double x, double y) {
        try {
            return m.inverseTransform(new Point2D.Double(x, y), null);
        } catch (java.awt.geom.NoninvertibleTransformException e) {
            return null;
        }
    }

    private static MouseEvent at(MouseEvent e, Point2D q) {
        return new MouseEvent(e.getComponent(), e.getID(), e.getWhen(), e.getModifiersEx(), (int) Math.round(q.getX()), (int) Math.round(q.getY()),
                e.getClickCount(), e.isPopupTrigger(), e.getButton());
    }

    /** The pen touches down for the brush: which part is it on? */
    void penDown(MouseEvent e) {
        penPart = null;
        open = openLayer = false;
        if (!active()) {
            return;
        }
        if (layerView() && live()) {
            openLayer = true;
            penPart = only.length() == 0 ? null : only;
        } else {
            AlcPuppet.Node n = p.holder(at(e.getX(), e.getY()));
            penPart = n == null ? null : n.uid;
        }
        open = true;
        look(Alchemy.canvas);
    }

    void penUp() {
        open = false;
    }

    /** From rest to where the brush's canvas is on the screen, while a stroke is being drawn; null: as it is */
    private AffineTransform penPlace() {
        AlcPuppet.Node n = open && penPart != null ? p.part(penPart) : null;
        return n == null ? null : openLayer ? layerPlace(Alchemy.canvas) : rig.state(n.id).m;
    }

    /** The pen event as the brush sees it: on its part, at rest */
    MouseEvent toPart(MouseEvent e) {
        AffineTransform m = penPlace();
        Point2D q = m == null ? null : back(m, e.getX(), e.getY());
        return q == null ? e : at(e, q);
    }

    /** ... and the pen's exact place */
    Point2D.Float toPart(float x, float y) {
        AffineTransform m = penPlace();
        Point2D q = m == null ? null : back(m, x, y);
        return q == null ? new Point2D.Float(x, y) : new Point2D.Float((float) q.getX(), (float) q.getY());
    }

    /** Where the audience sees the pen: while one layer lies still in front of the artist, on that part as it moves */
    Point2D.Float shown(float x, float y) {
        AlcPuppet.Node n = layerView() && only.length() > 0 && live() ? p.part(only) : null;
        Point2D q = n == null ? null : back(layerPlace(Alchemy.canvas), x, y);
        if (q == null) {
            return new Point2D.Float(x, y);
        }
        q = rig.state(n.id).m.transform(q, null);
        return new Point2D.Float((float) q.getX(), (float) q.getY());
    }

    MouseEvent shown(MouseEvent e) {
        if (!layerView() || only.length() == 0 || !live()) {
            return e;
        }
        return at(e, shown((float) e.getX(), (float) e.getY()));
    }

    // ---------------------------------------------------------------- the pen as a hand: Puppeteer, Draw a part, Pivot

    /** what is being done, from pen down to pen up */
    static final class Gesture {

        AlcPuppet.Node part;
        /** on the screen, and the outline at rest */
        final List<Point2D.Float> line = new ArrayList<Point2D.Float>();
        AffineTransform place = new AffineTransform();
        double x, y, angle, hand;
    }

    private Gesture gesture;

    Gesture gesture() {
        return gesture;
    }

    private void drop() {
        gesture = null;
        rig.grabbed = 0;
    }

    /** True: the pen is not for the brush now */
    boolean takes(AlcCanvas c, MouseEvent e, char kind) {
        if (mode == BRUSH || !live() || AlcGeometry.replaying) {
            return false;
        }
        if (kind == 'P') {
            if (!c.takesPresses()) {
                return false;
            }
            begin(c, e);
        } else if (kind == 'D') {
            drag(e);
        } else {
            end(c, e);
        }
        c.repaint();
        return true;
    }

    private void begin(AlcCanvas c, MouseEvent e) {
        drop();
        Gesture g = new Gesture();
        boolean layer = layerView();
        g.x = e.getX();
        g.y = e.getY();
        AlcPuppet.Node n = layer ? only.length() == 0 ? null : p.part(only) : at(g.x, g.y);
        g.part = n;
        g.place = n == null ? new AffineTransform() : layer ? layerPlace(c) : rig.state(n.id).m;
        if (mode == PIVOT && !layer && chosen() != null) {
            // near the chosen part's pivot, or on it: that one is meant, whatever lies over it
            AlcPuppet.Node q = chosen();
            AffineTransform m = rig.state(q.id).m;
            Point2D dot = m.transform(new Point2D.Float(q.px, q.py), null), r = back(m, g.x, g.y);
            if (dot.distance(g.x, g.y) < 26 || r != null && q.mask().near(r.getX(), r.getY(), 0)) {
                g.part = n = q;
                g.place = m;
            }
        }
        if (n != null) {
            choose(n);
        }
        if (mode == DRAW) {
            g.line.add(new Point2D.Float((float) g.x, (float) g.y));
        } else if (n == null) {
            return;
        } else if (mode == MOVE) {
            AlcPuppetRig.State s = rig.state(n.id);
            rig.grabbed = n.id;
            g.angle = Math.atan2(g.y - s.y, g.x - s.x);
            g.hand = s.handR;
            g.x -= s.handX;
            g.y -= s.handY;
        }
        gesture = g;
        if (mode == PIVOT) {
            before = snap();
            drag(e);
        }
    }

    private AlcPuppet before;

    private void drag(MouseEvent e) {
        Gesture g = gesture;
        if (g == null) {
            return;
        }
        if (mode == DRAW) {
            g.line.add(new Point2D.Float(e.getX(), e.getY()));
        } else if (mode == PIVOT) {
            Point2D q = back(g.place, e.getX(), e.getY());
            if (q != null) {
                g.part.px = (float) q.getX();
                g.part.py = (float) q.getY();
            }
        } else if (mode == MOVE) {
            AlcPuppetRig.State s = rig.state(g.part.id);
            if (p.parent(g.part) == null) {
                s.handX = e.getX() - g.x;
                s.handY = e.getY() - g.y;
            } else {
                double a = Math.atan2(e.getY() - s.y, e.getX() - s.x), d = a - g.angle;
                g.angle = a;
                g.hand += Math.atan2(Math.sin(d), Math.cos(d));
                s.handR = g.hand;
            }
        }
    }

    private void end(AlcCanvas c, MouseEvent e) {
        final Gesture g = gesture;
        drag(e);
        drop();
        if (g == null) {
            return;
        }
        if (mode == PIVOT) {
            final AlcPuppet was = before, now = snap();
            AlcHistory.record("Pivot of " + g.part.title(), null, new Runnable() {

                public void run() {
                    put(was.copy());
                }
            }, new Runnable() {

                public void run() {
                    put(now.copy());
                }
            });
            changed();
        } else if (mode == DRAW) {
            final List<Point2D.Float> l = new ArrayList<Point2D.Float>();
            for (Point2D.Float q : g.line) {
                Point2D r = back(g.place, q.x, q.y);
                if (r != null) {
                    l.add(new Point2D.Float((float) r.getX(), (float) r.getY()));
                }
            }
            final double k = Math.sqrt(Math.abs(g.place.getDeterminant()));
            final float thick = (float) (30 * Math.min(c.getWidth() / 960.0, c.getHeight() / 860.0) / Math.max(0.05, k));
            final AlcPuppet.Node[] made = {null};
            if (AlcPuppetMaker.drawn(new AlcPuppet(), l, null, c.getColor(), thick) == null) {
                AlcNote.say("Draw a loop for a shape, or a line for a limb");
                return;
            }
            edit("Draw a part", null, new Runnable() {

                public void run() {
                    made[0] = AlcPuppetMaker.drawn(p, l, g.part, c().getColor(), thick);
                }
            });
            choose(made[0]);
        }
    }

    private static AlcCanvas c() {
        return Alchemy.canvas;
    }

    // ---------------------------------------------------------------- what the audience sees of the parts

    private final Map<List<AlcPuppet.Art>, List<AlcShape>> pictures = new IdentityHashMap<List<AlcPuppet.Art>, List<AlcShape>>();

    /** A part the audience sees, as shapes to lie under its strokes */
    private void art(AlcPuppet.Node n, List<AlcShape> out) {
        List<AlcShape> l = pictures.get(n.art);
        if (l == null) {
            if (pictures.size() > 400) {
                pictures.clear();
            }
            l = new ArrayList<AlcShape>();
            for (AlcPuppet.Art a : n.art) {
                AlcShape s = new AlcShape(new java.awt.geom.GeneralPath(a.path), a.colour, a.alpha, AlcConstants.STYLE_FILL, 1);
                s.drawn = null;
                s.setBlend(AlcConstants.BLEND_NORMAL);
                s.mirrorChecked = true;
                l.add(s);
            }
            pictures.put(n.art, l);
        }
        AffineTransform m = rig.state(n.id).m;
        for (AlcShape s : l) {
            s.carryOn(m, 1);
        }
        out.addAll(l);
    }

    // ---------------------------------------------------------------- MIDI: every control, by name

    /** key -> its control, never shown: what MIDI learn, Modulate and a knob work on. The puppet window's own controls stand in for them */
    private final Map<String, Component> controls = new LinkedHashMap<String, Component>();
    /** a slider's {node id, setting} */
    private final Map<String, Object[]> drives = new HashMap<String, Object[]>();
    /** what the node of this id was called, to keep its mappings when it gets another name */
    private final Map<String, String> called = new HashMap<String, String>();
    private boolean syncing;

    static String key(String control) {
        return MODULE + "/" + control;
    }

    /** Does a MIDI knob or a modulation have it? */
    static boolean driven(String key) {
        return AlcMidiMap.get().has(key) || AlcModulation.get().isModulated(key);
    }

    static String keyOf(AlcPuppet.Node n, AlcPuppet.Setting s) {
        return key(n.title() + ": " + s.label);
    }

    Component control(String key) {
        return controls.get(key);
    }

    private void syncControls() {
        if (syncing) {
            return;
        }
        syncing = true;
        try {
            Map<String, Boolean> want = new HashMap<String, Boolean>();
            for (AlcPuppet.Node n : p.nodes) {
                // (a joint is known by its number in this puppet: another puppet has the same numbers)
                String was = called.put(n.isPart() ? n.uid : n.id + " " + (active() ? first() : ""), n.title());
                if (was != null && !was.equals(n.title()) && p.named(was) == null) {
                    renamed(was, n.title());
                }
            }
            for (AlcPuppet.Node n : p.nodes) {
                for (AlcPuppet.Setting s : n.t.set) {
                    slider(want, keyOf(n, s), new Object[]{Integer.valueOf(n.id), s.key}, s.lo, s.hi, n.get(s.key));
                }
                if (n.isPart()) {
                    final String uid = n.uid;
                    toggle(want, n.title() + ": Audience sees", n.seen, new Runnable() {

                        public void run() {
                            flip(uid, true);
                        }
                    });
                    toggle(want, n.title() + ": Strokes stay", n.hold, new Runnable() {

                        public void run() {
                            flip(uid, false);
                        }
                    });
                    AlcPuppet.Node j = p.joint(n);
                    if (j != null) {
                        toggle(want, n.title() + ": " + FLUTTER, j.get("flutter") > 0, new Runnable() {

                            public void run() {
                                flutter(uid);
                            }
                        });
                    }
                    for (int i = 0; i < 2; i++) {
                        final boolean across = i == 0;
                        toggle(want, n.title() + ": " + (across ? FLIP_X : FLIP_Y), across ? n.flipX : n.flipY, new Runnable() {

                            public void run() {
                                flipPart(uid, across);
                            }
                        });
                    }
                    for (int i = 0; i < LAYER.length; i++) {
                        final int what = i;
                        button(want, n.title() + ": " + LAYER[i], new Runnable() {

                            public void run() {
                                layer(what, uid);
                            }
                        });
                    }
                    button(want, "Paint on: " + n.title(), new Runnable() {

                        public void run() {
                            paintOn(uid.equals(only) ? WHOLE : uid);   // again: back to the whole puppet
                        }
                    });
                }
            }
            slider(want, key("Movement"), null, 0, 200, p.movement);
            for (int i = 0; i < MODES.length; i++) {
                final int m = i;
                button(want, MODES[i], new Runnable() {

                    public void run() {
                        setMode(m == mode ? BRUSH : m);
                    }
                });
            }
            button(want, "Paint on: Whole puppet", new Runnable() {

                public void run() {
                    paintOn(WHOLE);
                }
            });
            button(want, "Paint on: Background", new Runnable() {

                public void run() {
                    paintOn(BACKGROUND.equals(only) ? WHOLE : BACKGROUND);
                }
            });
            button(want, "Surprise wiring", new Runnable() {

                public void run() {
                    surprise();
                }
            });
            for (int i = 0; i < LAYER.length; i++) {
                final int what = i;
                button(want, LAYER[i], new Runnable() {

                    public void run() {
                        layer(what, layer());
                    }
                });
            }
            for (int i = 0; i < 2; i++) {
                final boolean across = i == 0;
                button(want, across ? FLIP_X : FLIP_Y, new Runnable() {

                    public void run() {
                        flipPart(layer(), across);
                    }
                });
            }
            button(want, FLUTTER, new Runnable() {

                public void run() {
                    flutter(layer());
                }
            });
            button(want, "Clear: Background", new Runnable() {

                public void run() {
                    clear(BACKGROUND);
                }
            });
            toggle(want, "Symmetry", symmetry, new Runnable() {

                public void run() {
                    setSymmetry(!symmetry);
                }
            });
            toggle(want, "Hide layers", hideLayers, new Runnable() {

                public void run() {
                    setHidden(!hideLayers);
                }
            });
            toggle(want, "Hold still", holdStill, new Runnable() {

                public void run() {
                    setHoldStill(!holdStill);
                }
            });
            for (String k : new ArrayList<String>(controls.keySet())) {
                if (!want.containsKey(k)) {
                    List<Component> l = AlcMidiMap.get().components().get(k);
                    Component c = controls.remove(k);
                    drives.remove(k);
                    if (l != null) {
                        l.remove(c);
                        if (l.isEmpty()) {
                            AlcMidiMap.get().components().remove(k);
                        }
                    }
                }
            }
        } finally {
            syncing = false;
        }
    }

    /** what tells this puppet from another, however its layers lie */
    private String first() {
        String s = null;
        for (AlcPuppet.Node n : p.parts()) {
            s = s == null || n.uid.compareTo(s) < 0 ? n.uid : s;
        }
        return s;
    }

    /** its knobs, pads and modulation go with it */
    private void renamed(String from, String to) {
        List<String> all = new ArrayList<String>(AlcMidiMap.get().allBindings().keySet());
        all.addAll(AlcModulation.get().describeAll().keySet());
        for (String k : all) {
            String t = k.startsWith(key(from + ": ")) ? key(to + k.substring(key(from).length())) : k.equals(key("Paint on: " + from)) ? key("Paint on: " + to) : null;
            if (t == null) {
                continue;
            }
            AlcMidiMap.get().move(k, t);
            AlcModulation.Binding b = AlcModulation.get().get(k);
            if (b != null) {
                AlcModulation.get().remove(k);
                AlcModulation.get().set(t, b.source, b.depth, b.smooth);
            }
        }
    }

    private void flip(String uid, final boolean seen) {
        final AlcPuppet.Node n = p.part(uid);
        if (n != null) {
            edit(n.title() + (seen ? ": Audience sees" : ": Strokes stay"), null, new Runnable() {

                public void run() {
                    if (seen) {
                        n.seen = !n.seen;
                    } else {
                        n.hold = !n.hold;
                    }
                }
            });
        }
    }

    private void slider(Map<String, Boolean> want, final String key, Object[] of, int lo, int hi, int v) {
        want.put(key, Boolean.TRUE);
        if (of != null) {
            drives.put(key, of);
        }
        AlcSubSlider s = (AlcSubSlider) controls.get(key);
        if (s != null && (s.getMin() != lo || s.getMax() != hi)) {
            AlcMidiMap.get().components().remove(key);   // another kind of node has the name now
            s = null;
        }
        if (s == null) {
            final AlcSubSlider q = new AlcSubSlider(key.substring(MODULE.length() + 1), lo, hi, v);
            q.putClientProperty(AlcMidiPickup.PROPERTY, Boolean.TRUE);
            q.addChangeListener(new ChangeListener() {

                public void stateChanged(ChangeEvent e) {
                    if (!syncing) {
                        turned(key, q.getValue());
                    }
                }
            });
            controls.put(key, q);
            AlcMidiMap.get().register(MODULE, q);
            s = q;
        }
        if (s.getValue() != v) {
            s.setValue(v);
        }
    }

    /** A knob, or the music, turned one */
    private void turned(String key, int v) {
        Object[] of = drives.get(key);
        if (of == null) {
            p.movement = v;
        } else {
            AlcPuppet.Node n = p.node(((Integer) of[0]).intValue());
            if (n == null) {
                return;
            }
            n.set((String) of[1], v);
        }
        if (!AlcModulation.isApplying()) {
            AlcPuppetFiles.keepSoon();
        }
        tell();
    }

    private void toggle(Map<String, Boolean> want, String name, boolean on, Runnable does) {
        AbstractButton b = button(want, name, new JToggleButton(name), does);
        if (b.isSelected() != on) {
            b.setSelected(on);
        }
    }

    private void button(Map<String, Boolean> want, String name, Runnable does) {
        button(want, name, new JButton(name), does);
    }

    private AbstractButton button(Map<String, Boolean> want, String name, AbstractButton made, final Runnable does) {
        String k = key(name);
        want.put(k, Boolean.TRUE);
        AbstractButton had = (AbstractButton) controls.get(k);
        if (had != null && had.getClientProperty("puppet") != null && !name.startsWith("Paint on: ") && name.indexOf(": ") < 0) {
            return had;   // the general ones never change what they do
        }
        if (had == null) {
            had = made;
            controls.put(k, had);
            AlcMidiMap.get().register(MODULE, had);
        }
        for (ActionListener l : had.getActionListeners()) {
            had.removeActionListener(l);
        }
        had.putClientProperty("puppet", Boolean.TRUE);
        had.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (!syncing) {
                    does.run();
                }
            }
        });
        return had;
    }

    static final String FLIP_X = "Flip across", FLIP_Y = "Flip up and down", FLUTTER = "Flutter with the music";

    void layer(int what, String layer) {
        if (what < 4) {
            stack(layer, what == 0 ? 100000 : what == 1 ? 1 : what == 2 ? -1 : -100000);
        } else if (what == 4) {
            clear(layer);
        } else {
            across(layer, what == 6);
        }
    }

    /** Press one of the buttons or switches by its name, as a pad would */
    boolean press(String name) {
        Component c = controls.get(key(name));
        if (!(c instanceof AbstractButton)) {
            return false;
        }
        ((AbstractButton) c).doClick(0);
        return true;
    }
}
