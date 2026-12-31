/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.JPanel;

/**
 * Kinseam: a stroke of the brush being built, beside the node canvas. It is worked out by the same
 * code as a stroke on the canvas, but it is never on the canvas or in Undo. Draw on it to try your own.
 */
final class AlcNodeStroke extends JPanel {

    static final int WIDE = 640, MAX = 400;

    private AlcGraphParts.Ink ink;
    private AlcGraph graph;
    private AlcGraphPins pins = new AlcGraphPins();
    private AlcGraphRun run;
    private List<String> also = new ArrayList<String>();
    private Set<String> heardAsDrawn;
    private AlcGraphParts.Music music = new AlcGraphHeard();
    private List<AlcGraphRun.Piece> shown = new ArrayList<AlcGraphRun.Piece>();
    private long last;
    private boolean own, drawing;
    /** what it is up to one node: that node's preview, as big as this (null: the whole brush is shown) */
    private AlcNodePreview upTo;
    /** a stroke was drawn, or put back */
    Runnable onStroke;

    AlcNodeStroke() {
        setToolTipText("Draw here to try your own stroke. It never goes on the canvas");
        getAccessibleContext().setAccessibleName("Test stroke");
        setPreferredSize(new Dimension(320, 200));
        setMinimumSize(new Dimension(120, 80));
        MouseAdapter m = new MouseAdapter() {

            @Override
            public void mousePressed(MouseEvent e) {
                own = drawing = true;
                begin();
                point(e);
                restart();
                if (onStroke != null) {
                    onStroke.run();
                }
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (drawing) {
                    point(e);
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                drawing = ink.down = false;
                if (graph != null) {
                    AlcGraphCost.fills(graph, ink);
                }
            }
        };
        addMouseListener(m);
        addMouseMotionListener(m);
        sample();
    }

    /** tests: other music */
    void hear(AlcGraphParts.Music m) {
        music = m;
    }

    boolean isOwn() {
        return own;
    }

    AlcGraphRun run() {
        return run;
    }

    AlcGraphParts.Ink ink() {
        return ink;
    }

    List<AlcGraphRun.Piece> shown() {
        return shown;
    }

    /** Try this brush. also: nodes whose previews are open, worked out even if they don't reach the Brush */
    void brush(AlcGraph g, AlcGraphPins p, Collection<String> also) {
        graph = g.copy();
        pins = p;
        this.also = new ArrayList<String>(also);
        restart();
    }

    /** Which previews are open. The stroke goes on, unless one of them needs a node it doesn't work out */
    void also(Collection<String> l) {
        also = new ArrayList<String>(l);
        for (String id : l) {
            if (run != null && !id.equals(run.brush) && run.op(id) == null) {
                restart();
                return;
            }
        }
    }

    /** Show what the brush has made up to this node (null: the whole brush) */
    void upTo(String id) {
        if (id == null ? upTo != null : upTo == null || !id.equals(upTo.id)) {
            upTo = id == null ? null : new AlcNodePreview(id);
            repaint();
        }
    }

    String upTo() {
        return upTo == null ? null : upTo.id;
    }

    /** the size it is on the screen, in the screen's own pixels */
    private double sharp() {
        java.awt.GraphicsConfiguration c = getGraphicsConfiguration();
        return c == null ? 1 : c.getDefaultTransform().getScaleX();
    }

    private void restart() {
        if (graph == null) {
            return;
        }
        heardAsDrawn = AlcGraphRun.drawnSources(graph);
        if (!drawing || ink.drawn.isEmpty()) {
            for (String s : heardAsDrawn) {
                if (!ink.drawn.containsKey(s)) {
                    ink.drawn.put(s, AlcLab.isHit(s) ? hits(s.length()) : pretend());   // this stroke was drawn before the brush listened to it
                }
            }
        }
        ink.down = drawing;
        if (!drawing) {
            AlcGraphCost.fills(graph, ink);
        }
        run = new AlcGraphRun(graph, ink, pins, also);
        shown = new ArrayList<AlcGraphRun.Piece>();
    }

    /** beats along the stroke, for a source that wasn't heard while it was drawn */
    private float[] pretend() {
        float[] v = new float[MAX];
        for (int i = 0; i < MAX; i++) {
            v[i] = (float) Math.exp(-(i % 18) / 6.0);
        }
        return v;
    }

    private void begin() {
        ink = new AlcGraphParts.Ink();
        ink.xs = new float[MAX];
        ink.ys = new float[MAX];
        ink.ps = new float[MAX];
        ink.sp = new float[MAX];
        ink.tilt = new float[MAX];
        ink.ts = new float[MAX];
        ink.lean = new float[MAX];
        ink.seed = 5;
        ink.born = AlcTime.ms();
        ink.cx = WIDE / 2f;
        ink.cy = high() / 2f;
        if (Alchemy.canvas != null) {
            ink.c1 = Alchemy.canvas.getColor();
            ink.c2 = Alchemy.canvas.getSecondColor();
            if (Alchemy.canvas.swatch != null) {
                ink.strip = new ArrayList<Color>(Alchemy.canvas.swatch);
            }
        } else {
            ink.c1 = Color.WHITE;
        }
    }

    private float high() {
        return getWidth() < 1 ? 400 : WIDE * (float) getHeight() / getWidth();
    }

    /** The colour behind it: the canvas's own */
    Color canvas() {
        return Alchemy.canvas != null ? Alchemy.canvas.getBackgroundColor() : Color.BLACK;
    }

    /** The part of the stroke's space it shows */
    Rectangle2D view() {
        return new Rectangle2D.Double(0, own ? 0 : (400 - high()) / 2, WIDE, high());
    }

    private void point(MouseEvent e) {
        float k = WIDE / (float) Math.max(1, getWidth());
        float x = e.getX() * k, y = e.getY() * k;
        int n = ink.n;
        if (n >= MAX || n > 0 && Math.hypot(x - ink.xs[n - 1], y - ink.ys[n - 1]) < 5) {
            return;
        }
        put(x, y, 0, AlcTime.ms() - ink.born);
        // a mouse has no pressure: slow is heavy, fast is light
        float speed = n == 0 ? 0 : Math.min(1, (float) (Math.hypot(x - ink.xs[n - 1], y - ink.ys[n - 1]) / Math.max(4, ink.ts[n] - ink.ts[n - 1]) / 2));
        ink.sp[n] = n == 0 ? 0 : ink.sp[n - 1] * 0.7f + speed * 0.3f;
        ink.ps[n] = Math.min(1, 0.25f + n / 12f) * (1 - 0.6f * ink.sp[n]);
        if (graph != null) {
            Map<String, Float> l = AlcGraphRun.drawnPins(graph);
            for (String pin : l.keySet()) {
                if (!ink.drawn.containsKey(pin)) {
                    ink.drawn.put(pin, new float[MAX]);
                }
                ink.drawn.get(pin)[n] = pins.value(pin.substring(AlcGraphRun.PIN.length()), l.get(pin));
            }
        }
        if (heardAsDrawn != null) {
            for (String s : heardAsDrawn) {
                if (!ink.drawn.containsKey(s)) {
                    ink.drawn.put(s, new float[MAX]);
                }
                ink.drawn.get(s)[n] = AlcLab.isHit(s) ? music.hits(s) : music.now(s);
            }
        }
    }

    /** a hit every so often, not all at once */
    private static float[] hits(int from) {
        float[] f = new float[MAX];
        for (int i = 0; i < MAX; i++) {
            f[i] = (i + from * 4) / 22;
        }
        return f;
    }

    private void put(float x, float y, float p, float t) {
        int n = ink.n;
        ink.xs[n] = x;
        ink.ys[n] = y;
        ink.ps[n] = p;
        ink.tilt[n] = 0.5f;
        ink.lean[n] = n * 0.1f;   // a pen that turns as it goes: the node has something to show
        ink.ts[n] = t;
        ink.n++;
    }

    /** The stroke it starts with: a wave, pressed harder in the middle */
    void sample() {
        own = drawing = false;
        begin();
        ink.cy = 200;
        for (int k = 0; k <= 90; k++) {
            float u = k / 90f;
            put(50 + 540 * u, (float) (200 + Math.sin(u * Math.PI * 1.9 + 0.4) * 88), (float) (0.35 + 0.65 * Math.sin(u * Math.PI)), k * 11 + (k > 30 ? 900 : 0));   // it rests a moment on the way
            ink.sp[k] = 0.3f + 0.3f * (float) Math.sin(u * 9);
        }
        restart();
        repaint();
        if (onStroke != null) {
            onStroke.run();
        }
    }

    /** A frame. True if it drew something new */
    boolean step(long now) {
        if (run == null) {
            return false;
        }
        run.advance(last == 0 ? 16 : Math.min(200, now - last), music, now, 100);
        last = now;
        if (upTo != null) {
            upTo.tick(run, now);
        }
        if (!run.changed()) {
            if (upTo != null && upTo.stale(run, view(), canvas(), (int) (getWidth() * sharp()), (int) (getHeight() * sharp()))) {
                repaint();
            }
            return false;
        }
        shown = run.layout(now);
        repaint();
        return true;
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        if (upTo != null && getWidth() > 0 && getHeight() > 0) {
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2.drawImage(upTo.picture(run, view(), canvas(), (int) (getWidth() * sharp()), (int) (getHeight() * sharp()), AlcTime.ms()), 0, 0, getWidth(), getHeight(), null);
            if (upTo.words().length() > 0) {
                g2.setFont(AlcNodeSkin.TEXT);
                g2.setColor(AlcTheme.textDim());
                g2.drawString(upTo.words(), (getWidth() - g2.getFontMetrics().stringWidth(upTo.words())) / 2, getHeight() / 2);
            }
            g2.dispose();
            return;
        }
        g2.setColor(canvas());
        g2.fillRect(0, 0, getWidth(), getHeight());
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        double k = getWidth() / (double) WIDE;
        g2.scale(k, k);
        if (!own) {
            g2.translate(0, (high() - 400) / 2);   // the sample stays in the middle
        }
        for (AlcGraphRun.Piece p : shown) {
            p.paint(g2);
        }
        g2.dispose();
    }
}
