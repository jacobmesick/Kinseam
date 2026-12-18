/*
 * Chromatic Aberration - an Affect for Kinseam (http://al.chemy.org)
 *
 * Turn it on in the Affect menu and every stroke you draw - with any brush -
 * gets two coloured ghosts that split away from it like a misaligned lens.
 * The split widens with the music and snaps out on each snare; the angle of
 * the split turns slowly; with Pitch on, the fringe colours follow the pitch
 * of the music around the colour wheel (otherwise classic red / cyan).
 * Works on live brushes too - the ghosts follow the moving strokes.
 * Strokes keep splitting until Freeze (Enter / MIDI / toolbar).
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.affect;

import java.awt.Color;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import javax.swing.Timer;
import org.alchemy.core.*;

public class ChromaticAberration extends AlcModule implements AlcConstants {

    // ----------------------------------------------------------- Settings
    private int split = 30;         // px at full level
    private int snap = 50;          // extra kick on snares
    private int turn = 20;          // how fast the split angle turns
    private int fringe = 60;        // ghost opacity (% of the stroke's)
    private boolean pitch = true;
    private static final int MAX = 300;

    // -------------------------------------------------------------- State
    private static class Ghost {

        final AlcShape source, a, b;
        final int alpha;

        Ghost(AlcShape source, AlcShape a, AlcShape b) {
            this.source = source;
            this.a = a;
            this.b = b;
            alpha = source.getAlpha();
        }
    }
    private final List<Ghost> ghosts = new ArrayList<Ghost>();
    private IdentityHashMap<AlcShape, Boolean> known = new IdentityHashMap<AlcShape, Boolean>();
    private boolean penDown = false;
    private float amount, snapBump, angle, hueSmooth = 0.5f;
    private int lastSnare;
    private long lastFrame;
    private AlcToolBarSubSection subToolBarSection;
    private Timer timer;

    public ChromaticAberration() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastSnare = audio.getSnareCount();
        refreshKnown();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                ghosts.clear();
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
        refreshKnown();
    }

    @Override
    protected void cleared() {
        ghosts.clear();
    }

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);
        subToolBarSection.add(AlcSubControls.slider("Split", "How far the colours pull apart with the music, px", 0, 150, split, new AlcSubControls.Setter() {

            public void set(int v) {
                split = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Snap", "Extra split on every snare", 0, 100, snap, new AlcSubControls.Setter() {

            public void set(int v) {
                snap = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Turn", "How fast the direction of the split rotates", 0, 100, turn, new AlcSubControls.Setter() {

            public void set(int v) {
                turn = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Fringe", "Strength of the coloured ghosts", 5, 100, fringe, new AlcSubControls.Setter() {

            public void set(int v) {
                fringe = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.toggle("Pitch", "Fringe colours follow the pitch of the music (off: red / cyan)", pitch, new AlcSubControls.Setter() {

            public void set(int v) {
                pitch = v == 1;
            }
        }));
    }

    // ------------------------------------------------------------ Strokes

    @Override
    public void mousePressed(MouseEvent e) {
        // The Create brush has already added its new shape; "known" was taken with the pen up
        penDown = true;
    }

    @Override
    public void mouseReleased(MouseEvent e) {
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

    private void refreshKnown() {
        known = AlcStrokeRecorder.onCanvas();
    }

    private void adopt() {
        IdentityHashMap<AlcShape, Boolean> mine = new IdentityHashMap<AlcShape, Boolean>();
        for (Ghost g : ghosts) {
            mine.put(g.a, Boolean.TRUE);
            mine.put(g.b, Boolean.TRUE);
        }
        List<AlcShape> fresh = new ArrayList<AlcShape>();
        List<List<AlcShape>> lists = new ArrayList<List<AlcShape>>();
        lists.add(canvas.shapes);
        lists.add(canvas.createShapes);
        lists.add(canvas.affectShapes);
        for (List<AlcShape> list : lists) {
            for (AlcShape s : list) {
                if (!known.containsKey(s) && !mine.containsKey(s) && s.getPath() != null && s.getAlpha() > 0) {
                    fresh.add(s);
                }
            }
        }
        // commit what the brush left in its temporary lists so the ghosts can sit behind it
        canvas.commitShapes();
        for (AlcShape s : fresh) {
            AlcShape a = ghost(s), b = ghost(s);
            int idx = canvas.shapes.indexOf(s);
            if (idx < 0) {
                continue;
            }
            canvas.shapes.add(idx, b);
            canvas.shapes.add(idx, a);
            ghosts.add(new Ghost(s, a, b));
        }
        while (ghosts.size() > MAX) {
            ghosts.remove(0);
        }
        canvas.requestRedraw();
    }

    private AlcShape ghost(AlcShape s) {
        AlcShape g = s.customClone(new GeneralPath(s.getPath()));
        g.setAlpha(0);
        return g;
    }

    // ---------------------------------------------------------- Animation

    private void animate() {
        long now = AlcTime.ms();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        if (!penDown) {
            refreshKnown();
        }
        int sn = audio.getSnareCount();
        if (sn != lastSnare) {
            lastSnare = sn;
            snapBump = 1f;
        }
        snapBump *= (float) Math.exp(-dt * 8);
        float k = 1f - (float) Math.exp(-dt * 12);
        amount += (audio.getLevel() - amount) * k;
        angle += dt * (turn / 100f) * 1.5f;
        if (audio.getPitchConfidence() > 0.5f) {
            hueSmooth += (audio.getPitchNormalized() - hueSmooth) * (1f - (float) Math.exp(-dt * 4));
        }
        if (ghosts.isEmpty()) {
            return;
        }
        float d = split * (0.15f + amount) + snap * 0.6f * snapBump;
        float ox = (float) Math.cos(angle) * d, oy = (float) Math.sin(angle) * d;
        Color ca, cb;
        if (pitch) {
            ca = Color.getHSBColor(hueSmooth, 0.9f, 1f);
            cb = Color.getHSBColor(hueSmooth + 0.5f, 0.9f, 1f);
        } else {
            ca = new Color(255, 30, 40);
            cb = new Color(0, 230, 255);
        }
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        List<AlcShape> gone = new ArrayList<AlcShape>();
        Iterator<Ghost> it = ghosts.iterator();
        while (it.hasNext()) {
            Ghost g = it.next();
            if (!on.containsKey(g.source)) {
                gone.add(g.a);
                gone.add(g.b);
                it.remove();
                continue;
            }
            // follow the source (it may be animated by a live brush)
            GeneralPath src = g.source.getPath();
            GeneralPath pa = new GeneralPath(src), pb = new GeneralPath(src);
            pa.transform(AffineTransform.getTranslateInstance(ox, oy));
            pb.transform(AffineTransform.getTranslateInstance(-ox, -oy));
            g.a.setPath(pa);
            g.b.setPath(pb);
            int alpha = Math.max(1, Math.round(g.alpha * fringe / 100f));
            g.a.setColor(ca);
            g.b.setColor(cb);
            g.a.setAlpha(alpha);
            g.b.setAlpha(alpha);
            g.a.setLineWidth(g.source.getLineWidth());
            g.b.setLineWidth(g.source.getLineWidth());
        }
        AlcStrokeRecorder.removeShapes(gone);
        canvas.requestRedraw();
    }
}
