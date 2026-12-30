/*
 * Transient Stamp - a module for Kinseam (http://al.chemy.org)
 *
 * Every drum hit stamps a shape. Kick, snare and hi-hat each have their own
 * toggle; a harder hit makes a bigger stamp (Punch).
 *   Pen down - hits stamp where the pen is
 *   Pen up   - with Walk on, hits step along the last stroke you drew
 *   Click    - stamps once, so it also works without music
 * Music (React, Swell, Ripple): stamps already down swell and ripple with the audio,
 * like the Shapes brushes.
 * Stamps come from Alchemy's "shapes" folder (PDF paths and SVG files) and use
 * Alchemy's colour, opacity and fill/line style. With Fade on, stamps fade out
 * (Performance); press Freeze (Enter / MIDI) to bake the ones on screen.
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
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedQueue;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

public class TransientStamp extends AlcModule implements AlcConstants {

    // ----------------------------------------------------------- Settings
    private boolean onKick = true, onSnare = true, onHat = false;
    private int size = 60;          // px
    private int punch = 60;         // how much hit strength scales the size
    private int scatter = 20;       // random offset, px
    private int spin = 30;          // random rotation, degrees
    private int fade = 0;           // 0 = permanent, else seconds*10 to fade out
    private boolean walk = true;    // pen up: walk along the last stroke
    private boolean randomShape = true;
    /** Kinseam: the one shapes file to stamp from ("" = every file in the shapes folder) */
    private String shapeFile = java.util.prefs.Preferences.userRoot().node("org/alchemy/transientStamp").get("file", "");
    private AlcSubComboBox fileBox;
    private boolean fillingBox;
    private boolean drumColours = false;
    private boolean alongPath = true;   // rotate to follow the stroke direction
    private boolean onPen = true;       // also stamp steadily along the pen while drawing
    private int spacing = 50;           // px between pen stamps
    private float sincePenStamp = 0;

    // -------------------------------------------------------------- State
    private static class Hit {

        final int type;
        final float strength;

        Hit(int type, float strength) {
            this.type = type;
            this.strength = strength;
        }
    }
    private final ConcurrentLinkedQueue<Hit> hits = new ConcurrentLinkedQueue<Hit>();

    private static class Live {

        final AlcShape shape;
        final int startAlpha;
        float age;

        Live(AlcShape s) {
            shape = s;
            startAlpha = s.getAlpha();
        }
    }
    private final List<Live> live = new ArrayList<Live>();
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Live> undone = new AlcUndone<Live>() {

        @Override
        protected AlcShape anchor(Live l) {
            return l.shape;
        }
    };
    /** Kinseam: the shared music settings - stamps swell and ripple with the audio (React, Swell, Ripple) */
    private final AlcMusic music = new AlcMusic(this);

    private final List<Point2D.Float> path = new ArrayList<Point2D.Float>();   // last stroke
    private float walkPos = 0;
    private Point2D.Float pen;      // non-null while the pen is down
    private Point2D.Float lastPen;
    private float penAngle = 0;
    private int shapeIndex = 0;
    private final Random random = new Random();

    private AlcToolBarSubSection subToolBarSection;
    private Timer timer;
    private long lastFrame;
    private final AlcAudio.TransientListener listener = new AlcAudio.TransientListener() {

        public void hit(int type, float strength) {
            if (hits.size() < 32) {
                hits.add(new Hit(type, strength));
            }
        }
    };

    public TransientStamp() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                live.clear();
                undone.clear();
            }
        });
        timer = new AlcClockTimer(16, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                tick();
            }
        });
        lastFrame = AlcTime.ms();
        start();
    }

    private boolean active = false;

    private void start() {
        active = true;
        hits.clear();
        audio.addTransientListener(listener);
        timer.start();
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
        start();
    }

    @Override
    protected void deselect() {
        active = false;
        audio.removeTransientListener(listener);
        // keep fading what is on screen, but stop stamping
        if (live.isEmpty() && undone.isEmpty()) {
            timer.stop();
        }
        pen = null;
    }

    @Override
    protected void cleared() {
        undone.cleared(live);
        path.clear();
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

    /** The files behind the Shapes list's items (item 0, "All shapes", is "") */
    private final List<String> files = new ArrayList<String>();

    /** A short name for the list: "Tangram", or "Bones-1 (Bones)" when two files share a name */
    private static String label(String path, List<String> all) {
        String name = path.substring(path.lastIndexOf('/') + 1);
        String bare = name.replaceAll("(?i)\\.(pdf|svg)$", "");
        int same = 0;
        for (String o : all) {
            if (o.substring(o.lastIndexOf('/') + 1).equalsIgnoreCase(name)) {
                same++;
            }
        }
        if (same > 1 && path.indexOf('/') > 0) {
            bare += " (" + path.substring(0, path.lastIndexOf('/')) + ")";
        }
        return bare;
    }

    private void setShapeFile(String f) {
        shapeFile = f == null ? "" : f;
        shapeIndex = 0;
        java.util.prefs.Preferences.userRoot().node("org/alchemy/transientStamp").put("file", shapeFile);
    }

    /** "All shapes" then every PDF / SVG in the shapes folder, with the chosen one selected */
    private void fillFileBox() {
        if (fileBox == null) {
            return;
        }
        fillingBox = true;
        try {
            javax.swing.JComboBox box = fileBox.getComboBox();
            box.removeAllItems();
            box.addItem("All shapes");
            files.clear();
            files.add("");
            int sel = 0;
            List<String> all = AlcStamps.files();
            for (String f : all) {
                box.addItem(label(f, all));
                files.add(f);
                if (f.equals(shapeFile)) {
                    sel = box.getItemCount() - 1;
                }
            }
            box.setSelectedIndex(sel);
        } finally {
            fillingBox = false;
        }
    }

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);
        // the shapes file to stamp from, and Add Shapes... which picks the file it adds
        fileBox = new AlcSubComboBox("Shapes");
        fileBox.setToolTipText("Which file the stamps come from: one PDF or SVG, or all of the shapes folder");
        fillFileBox();
        fileBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (fillingBox || fileBox.getSelectedIndex() < 0) {
                    return;
                }
                int i = fileBox.getSelectedIndex();
                setShapeFile(i < files.size() ? files.get(i) : "");
            }
        });
        // the list follows the folder: new files appear when it opens
        fileBox.getComboBox().addPopupMenuListener(new javax.swing.event.PopupMenuListener() {

            public void popupMenuWillBecomeVisible(javax.swing.event.PopupMenuEvent e) {
                fillFileBox();
            }

            public void popupMenuWillBecomeInvisible(javax.swing.event.PopupMenuEvent e) {
            }

            public void popupMenuCanceled(javax.swing.event.PopupMenuEvent e) {
            }
        });
        subToolBarSection.add(fileBox);
        final AlcSubButton add = new AlcSubButton("Add Shapes...");
        add.setToolTipText("Add a PDF or SVG of shapes - it becomes the file this brush stamps from");
        add.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (org.alchemy.core.AlcFolders.addShapes(add) > 0) {
                    AlcStamps.reload();
                    if (AlcStamps.lastPicked != null) {
                        setShapeFile(AlcStamps.lastPicked);
                    }
                    fillFileBox();
                }
            }
        });
        subToolBarSection.add(add);
        subToolBarSection.add(toggle("Kick", "Stamp on kick drums", onKick, new IntSetter() {

            public void set(int v) {
                onKick = v == 1;
            }
        }));
        subToolBarSection.add(toggle("Snare", "Stamp on snares and claps", onSnare, new IntSetter() {

            public void set(int v) {
                onSnare = v == 1;
            }
        }));
        subToolBarSection.add(toggle("Hat", "Stamp on hi-hats", onHat, new IntSetter() {

            public void set(int v) {
                onHat = v == 1;
            }
        }));
        subToolBarSection.add(toggle("Pen", "Stamp along the pen as you draw (drum hits still add bigger stamps)", onPen, new IntSetter() {

            public void set(int v) {
                onPen = v == 1;
            }
        }));
        subToolBarSection.add(slider("Spacing", "Pixels between stamps along the pen", 10, 300, spacing, new IntSetter() {

            public void set(int v) {
                spacing = v;
            }
        }));
        subToolBarSection.add(slider("Size", "Stamp size in pixels", 5, 400, size, new IntSetter() {

            public void set(int v) {
                size = v;
            }
        }));
        subToolBarSection.add(slider("Punch", "How much harder hits make bigger stamps", 0, 100, punch, new IntSetter() {

            public void set(int v) {
                punch = v;
            }
        }));
        subToolBarSection.add(slider("Scatter", "Random distance from the pen or path", 0, 200, scatter, new IntSetter() {

            public void set(int v) {
                scatter = v;
            }
        }));
        subToolBarSection.add(slider("Spin", "Random rotation in degrees", 0, 180, spin, new IntSetter() {

            public void set(int v) {
                spin = v;
            }
        }));
        subToolBarSection.add(slider("Fade", "Live: seconds (x0.1) until a stamp fades away. 0 keeps stamps", 0, 100, fade, new IntSetter() {

            public void set(int v) {
                fade = v;
            }
        }));
        subToolBarSection.add(toggle("Walk", "Pen up: hits step along the last stroke you drew", walk, new IntSetter() {

            public void set(int v) {
                walk = v == 1;
            }
        }));
        subToolBarSection.add(toggle("Follow", "Turn stamps to follow the stroke direction", alongPath, new IntSetter() {

            public void set(int v) {
                alongPath = v == 1;
            }
        }));
        subToolBarSection.add(toggle("Random", "Random shape each hit (off: go through the shapes in order)", randomShape, new IntSetter() {

            public void set(int v) {
                randomShape = v == 1;
            }
        }));
        subToolBarSection.add(toggle("Drum Colours", "Kick uses Alchemy's colour; snare and hat shift around the colour wheel", drumColours, new IntSetter() {

            public void set(int v) {
                drumColours = v == 1;
            }
        }));
        music.addTo(subToolBarSection);
    }

    // ------------------------------------------------------------ Drawing

    @Override
    public void mousePressed(MouseEvent e) {
        pen = new Point2D.Float(e.getX(), e.getY());
        lastPen = pen;
        path.clear();
        path.add(pen);
        walkPos = 0;
        sincePenStamp = 0;
        stamp(pen, penAngle, AlcAudio.KICK, 0.8f);
        canvas.requestRedraw();
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        Point2D.Float p = new Point2D.Float(e.getX(), e.getY());
        if (lastPen != null && p.distance(lastPen) >= 3) {
            penAngle = (float) Math.atan2(p.y - lastPen.y, p.x - lastPen.x);
            // Pen: a steady stamp every Spacing pixels, a little smaller than a drum hit
            if (onPen) {
                sincePenStamp += (float) p.distance(lastPen);
                if (sincePenStamp >= spacing) {
                    sincePenStamp = 0;
                    stamp(p, penAngle, AlcAudio.KICK, 0.45f);
                    canvas.requestRedraw();
                }
            }
            lastPen = p;
            path.add(p);
        }
        pen = p;
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        pen = null;
    }

    private void tick() {
        long now = AlcTime.ms();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        boolean changed = false;

        Hit h;
        while ((h = hits.poll()) != null) {
            if ((h.type == AlcAudio.KICK && !onKick) || (h.type == AlcAudio.SNARE && !onSnare)
                    || (h.type == AlcAudio.HAT && !onHat)) {
                continue;
            }
            if (pen != null) {
                stamp(pen, penAngle, h.type, h.strength);
                changed = true;
            } else if (walk && path.size() > 1) {
                float[] pa = walkStep();
                stamp(new Point2D.Float(pa[0], pa[1]), pa[2], h.type, h.strength);
                changed = true;
            }
        }

        if (!undone.none(live)) {
            changed |= fadeLive(dt);
        } else if (!active && undone.isEmpty()) {
            timer.stop();
        }
        if (changed) {
            canvas.requestRedraw();
        }
    }

    /** Next point along the last stroke: x, y, angle */
    private float[] walkStep() {
        // stroke length
        float total = 0;
        for (int i = 1; i < path.size(); i++) {
            total += path.get(i).distance(path.get(i - 1));
        }
        float step = Math.max(8f, size * 0.6f);
        walkPos += step;
        if (walkPos > total) {
            walkPos = walkPos % Math.max(1f, total);
        }
        float d = 0;
        for (int i = 1; i < path.size(); i++) {
            Point2D.Float a = path.get(i - 1), b = path.get(i);
            float seg = (float) a.distance(b);
            if (d + seg >= walkPos) {
                float t = seg > 0 ? (walkPos - d) / seg : 0;
                return new float[]{a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t,
                            (float) Math.atan2(b.y - a.y, b.x - a.x)};
            }
            d += seg;
        }
        Point2D.Float l = path.get(path.size() - 1);
        return new float[]{l.x, l.y, 0};
    }

    private void stamp(Point2D.Float at, float angle, int type, float strength) {
        List<GeneralPath> stamps = AlcStamps.get(shapeFile);
        if (stamps.isEmpty()) {
            return;
        }
        GeneralPath src;
        if (randomShape) {
            src = stamps.get(random.nextInt(stamps.size()));
        } else {
            src = stamps.get(shapeIndex++ % stamps.size());
        }
        float s = Math.max(0, Math.min(1.5f, strength));
        float scale = size * (1f - punch / 100f + (punch / 100f) * (0.4f + s));
        if (type == AlcAudio.HAT) {
            scale *= 0.6f;     // hats are small by nature
        }
        double rot = (alongPath ? angle : 0) + Math.toRadians((random.nextFloat() * 2 - 1) * spin);
        double r = scatter * Math.sqrt(random.nextFloat());
        double a = random.nextFloat() * Math.PI * 2;
        AffineTransform t = new AffineTransform();
        t.translate(at.x + Math.cos(a) * r, at.y + Math.sin(a) * r);
        t.rotate(rot);
        t.scale(scale, scale);
        GeneralPath p = new GeneralPath(src);
        p.transform(t);
        int rule = src.getWindingRule();
        AlcShape shape = new AlcShape(p);
        shape.getPath().setWindingRule(rule);
        if (drumColours && type != AlcAudio.KICK) {
            Color c = canvas.getColor();
            float[] hsb = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
            float shift = type == AlcAudio.SNARE ? 1f / 3f : 2f / 3f;
            shape.setColor(Color.getHSBColor((hsb[0] + shift) % 1f, Math.max(0.5f, hsb[1]), Math.max(0.6f, hsb[2])));
            shape.setAlpha(canvas.getAlpha());
        }
        canvas.shapes.add(shape);
        if (fade > 0) {
            live.add(new Live(shape));
            if (!timer.isRunning()) {
                timer.start();
            }
        }
    }

    private boolean fadeLive(float dt) {
        float life = fade / 10f;
        IdentityHashMap<AlcShape, Boolean> onCanvas = AlcStrokeRecorder.onCanvas();
        IdentityHashMap<AlcShape, Boolean> gone = new IdentityHashMap<AlcShape, Boolean>();
        Iterator<Live> it = live.iterator();
        while (it.hasNext()) {
            Live l = it.next();
            if (!onCanvas.containsKey(l.shape)) {
                undone.keep(l);
                it.remove();
                continue;
            }
            l.age += dt;
            if (life <= 0) {
                // Fade switched off: keep the stamp as it is
                it.remove();
                continue;
            }
            float k = 1f - l.age / life;
            if (k <= 0) {
                gone.put(l.shape, Boolean.TRUE);
                it.remove();
            } else {
                l.shape.setAlpha(Math.max(1, Math.round(l.startAlpha * k)));
            }
        }
        if (!gone.isEmpty()) {
            Iterator<AlcShape> si = canvas.shapes.iterator();
            while (si.hasNext()) {
                if (gone.containsKey(si.next())) {
                    si.remove();
                }
            }
        }
        return true;
    }
}
