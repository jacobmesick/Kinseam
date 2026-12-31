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
import java.awt.GradientPaint;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Kinseam living SVG. While you draw, every stroke remembers how it was made (AlcLivingDrawing.Stroke, held by
 * its own shapes, so it goes when they go). Exporting an SVG writes the picture as always and tucks that
 * recording inside it; opening one draws it again - stroke by stroke, or finished at once - with the
 * brushes hearing whatever plays now. No audio is ever kept. Swing thread only.
 */
public final class AlcLiving {

    static final String NS = "urn:kinseam:living";
    /** the longest wait between two strokes when a drawing is drawn again, ms */
    static final long MAX_PAUSE = 2000;
    private static final int MAX_TEXT = 256 << 20;
    private static final AlcLiving INSTANCE = new AlcLiving();

    public static AlcLiving get() {
        return INSTANCE;
    }

    private AlcLiving() {
    }

    // ---------------------------------------------------------------- remembering strokes

    /** each brush's stroke being drawn, and its latest one (shapes it grows later belong to that) */
    private final Map<AlcModule, AlcLivingDrawing.Stroke> open = new IdentityHashMap<AlcModule, AlcLivingDrawing.Stroke>();
    private final Map<String, java.lang.ref.WeakReference<AlcLivingDrawing.Stroke>> latest = new HashMap<String, java.lang.ref.WeakReference<AlcLivingDrawing.Stroke>>();
    /** the stroke whose pen event a brush is handling now */
    private AlcLivingDrawing.Stroke at;

    /** A brush on the real canvas is about to get this pen event (the brush in use, or an echo brush) */
    void before(AlcModule m, MouseEvent e, char kind) {
        at = null;
        try {
            AlcLivingDrawing.Stroke s = kind == 'P' ? begin(m) : open.get(m);
            if (s == null) {
                return;
            }
            AlcCanvas c = Alchemy.canvas;
            boolean song = AlcSongs.get().isFeeding();
            Point2D.Float t = song ? null : c.getPenTilt();
            s.add(kind, AlcTime.ms() - s.start, e.getX(), e.getY(), c.getPenPressure(), c.getPenType(), t == null ? 0 : t.x, t == null ? 0 : t.y, -1);
            at = s;
            AlcShape.newDrawn = s;
            if (kind == 'R') {
                open.remove(m);
            }
        } catch (RuntimeException ex) {
            // remembering must never get in the way of drawing
            open.remove(m);
        }
    }

    void after() {
        at = null;
        AlcShape.newDrawn = null;
    }

    private AlcLivingDrawing.Stroke begin(AlcModule m) {
        AlcCanvas c = Alchemy.canvas;
        AlcLivingDrawing.Stroke s = new AlcLivingDrawing.Stroke();
        s.brush = m.getName();
        s.fields.putAll(AlcPreviewSandbox.snapshot(m));
        s.color = c.getColor().getRGB();
        s.color2 = c.getSecondColor().getRGB();
        s.alpha = c.getAlpha();
        s.style = c.getStyle();
        s.blend = c.getBlend();
        s.lineWidth = c.getLineWidth();
        if (c.swatch != null) {
            for (Color q : c.swatch) {
                s.strip.add(q.getRGB());
            }
        }
        s.w = Math.max(1, c.getWidth());
        s.h = Math.max(1, c.getHeight());
        s.start = AlcTime.ms();
        s.stillOnly = !AlcPreviewSandbox.canPreview(m);
        s.part = AlcPuppets.get().penPart();
        if (s.part != null) {
            AlcPuppets.get().pair(s);
            AlcPuppets.get().place(s);
        }
        AlcPlugins p = Alchemy.plugins;
        if (p != null && p.hasCurrentAffects()) {
            for (int i = 0; i < p.currentAffects.length; i++) {
                if (p.currentAffects[i]) {
                    s.affects += (s.affects.length() == 0 ? "" : ", ") + p.affects[i].getName();
                }
            }
        }
        open.put(m, s);
        java.lang.ref.WeakReference<AlcLivingDrawing.Stroke> w = new java.lang.ref.WeakReference<AlcLivingDrawing.Stroke>(s);
        latest.put(m.getClass().getName(), w);
        latest.put(m.getName(), w);
        return s;
    }

    /** The Brush Lab starts a stroke with this recipe (pins and all). taps: it fills what is already there */
    public static void recipe(AlcRecipe r, boolean taps) {
        AlcLivingDrawing.Stroke s = INSTANCE.at;
        if (s == null || AlcPreviewSandbox.current != null) {
            return;
        }
        try {
            AlcRecipe q = r.copy();
            if (q.graph != null) {
                r.pinsNow().keepIn(q.graph);
            }
            q.toolbar.clear();   // the toolbar as it stood is in the stroke's settings
            s.recipe = q.write();
            s.stillOnly |= taps;
            for (AlcRecipe.Layer l : r.layers) {
                if (l.colour.startsWith("palette:")) {
                    List<Color> cs = AlcPalettes.colours(l.colour.substring(8));
                    if (cs != null) {
                        s.palettes.put(l.colour.substring(8), hexes(cs));
                    }
                }
            }
        } catch (RuntimeException ex) {
            s.stillOnly = true;   // it can't be told: its shapes are kept as they are
        }
    }

    /**
     * Where a slider stands for the stroke that is being drawn, if it stands at this. A stroke of a living drawing gets
     * the turns it was drawn with
     */
    static float turned(String pin, float now) {
        AlcPreviewSandbox copy = AlcPreviewSandbox.current;
        if (copy != null) {
            Float v = copy.turned.get(pin);
            return v == null ? now : v;
        }
        AlcLivingDrawing.Stroke s = INSTANCE.at;
        if (s != null) {
            s.turned(pin, now);
        }
        return now;
    }

    /** A stroke of the Brush Lab took this seed */
    static void seeded(long seed) {
        AlcLivingDrawing.Stroke s = INSTANCE.at;
        if (s != null) {
            s.seed = seed;
        }
    }

    /**
     * The number everything a brush does by chance in the stroke it begins now follows from. Drawn again (a living SVG,
     * a saved canvas) the stroke gets the same one, so it comes out the same. Ask once a stroke
     */
    public static long seed() {
        AlcPreviewSandbox copy = AlcPreviewSandbox.current;
        if (copy != null && copy.seed != null) {
            return copy.seed;
        }
        long seed = System.nanoTime();
        if (copy == null) {
            seeded(seed);
        }
        return seed;
    }

    /** Brushes that leave nothing to chance: their strokes come out the same without a seed */
    private static final java.util.Set<String> SURE = new java.util.HashSet<String>(java.util.Arrays.asList(
            "Topography", "Inchworm", "Frequency Comb", "Oscilloscope Ribbon", "Line", "Moire"));

    /** Drawn again, does it look as it did? */
    private static boolean same(AlcLivingDrawing.Stroke s) {
        return s.recipe != null || s.seed != null || SURE.contains(AlcRenames.current(s.brush));
    }

    /** A brush asked how suddenly the pen was pressed (it can be asked once) */
    static void attack(float a) {
        AlcLivingDrawing.Stroke s = INSTANCE.at;
        if (s != null && s.n > 0) {
            s.v[(s.n - 1) * AlcLivingDrawing.Stroke.WIDE + 5] = a;
        }
    }

    /** A brush's own timer is about to run: what it makes belongs to its latest stroke. Null: not a brush's */
    static AlcLivingDrawing.Stroke latest(String listenerClass) {
        if (!listenerClass.startsWith("org.alchemy.create.")) {
            return null;
        }
        int d = listenerClass.indexOf('$');
        java.lang.ref.WeakReference<AlcLivingDrawing.Stroke> w = INSTANCE.latest.get(d < 0 ? listenerClass : listenerClass.substring(0, d));
        return w == null ? null : w.get();
    }

    /** The latest stroke of the brush of this name, or null */
    static AlcLivingDrawing.Stroke latestOf(String brush) {
        java.lang.ref.WeakReference<AlcLivingDrawing.Stroke> w = brush == null ? null : INSTANCE.latest.get(brush);
        return w == null ? null : w.get();
    }

    /** The whole canvas was flipped: strokes stand mirrored from here on */
    void moved(AffineTransform a) {
        for (AlcLivingDrawing.Stroke s : past) {
            if (s.part != null) {
                continue;
            }
            s.place.preConcatenate(a);
        }
        Map<AlcLivingDrawing.Stroke, Boolean> seen = new IdentityHashMap<AlcLivingDrawing.Stroke, Boolean>();
        for (AlcShape s : Alchemy.canvas.shapes) {
            if (s.drawn != null && s.drawn.part == null && seen.put(s.drawn, Boolean.TRUE) == null) {
                s.drawn.place.preConcatenate(a);
            }
        }
    }

    // ---------------------------------------------------------------- saving

    /** The canvas as it was drawn. Strokes no longer on it (undone, erased, cleared) are not in it */
    AlcLivingDrawing drawing() {
        return drawing(false);
    }

    /**
     * light: for the middle of a show. Outlines are only kept for strokes that can't be drawn again (copying them all,
     * or building them where the new engine has none, is what takes the time)
     */
    AlcLivingDrawing drawing(boolean light) {
        Map<String, Boolean> plays = new HashMap<String, Boolean>();
        AlcCanvas c = Alchemy.canvas;
        AlcLivingDrawing d = new AlcLivingDrawing();
        d.w = Math.max(1, c.getWidth());
        d.h = Math.max(1, c.getHeight());
        d.background = c.getBackgroundColor().getRGB();
        Map<AlcLivingDrawing.Stroke, AlcLivingDrawing.Stroke> made = new IdentityHashMap<AlcLivingDrawing.Stroke, AlcLivingDrawing.Stroke>();
        Map<AlcLivingDrawing.Stroke, AlcLivingDrawing.Stroke> reverses = new IdentityHashMap<AlcLivingDrawing.Stroke, AlcLivingDrawing.Stroke>();
        AlcPuppet puppet = AlcPuppets.get().active() ? AlcPuppets.get().snap() : null;
        d.puppet = puppet == null ? null : puppet.write();
        for (AlcLivingDrawing.Stroke s : past) {
            if (s.part != null && (puppet == null || puppet.part(s.part) == null)) {
                s = copy(s);   // its part is no more: where it was drawn is all there is to say
                s.part = null;
            }
            d.items.add(s);
        }
        for (AlcShape sh : c.shapes) {
            AlcLivingDrawing.Stroke s = sh.drawn;
            AlcLivingDrawing.Still still = light && s != null && !s.stillOnly && s.n > 0 && plays(s.brush, plays) ? null : still(sh);
            if (s == null || s.stillOnly || s.n == 0) {
                if (still != null) {
                    d.items.add(still);
                    if (paired(s)) {
                        d.items.add(reverse(still(sh), s));
                    }
                }
                continue;
            }
            AlcLivingDrawing.Stroke out = made.get(s);
            if (out == null) {
                out = asItStands(s, sh);
                made.put(s, out);
                d.items.add(out);
                if (paired(s)) {
                    AlcLivingDrawing.Stroke r = reverse(s, sh);
                    reverses.put(s, r);
                    d.items.add(r);
                }
            }
            if (still != null) {
                out.stills.add(still);
                if (paired(s)) {
                    reverses.get(s).stills.add(reverse(still(sh), s));
                }
            }
        }
        pack(d);
        return d;
    }

    /** Is it on a part of the puppet there is now? */
    private static boolean held(AlcShape s) {
        return s.drawn != null && s.drawn.part != null && AlcPuppets.get().puppet().part(s.drawn.part) != null;
    }

    /** Symmetry: has it a reverse on a part there is? In a drawing that is a stroke of its own */
    private static boolean paired(AlcLivingDrawing.Stroke s) {
        return s != null && s.twin != null && AlcPuppets.get().puppet().part(s.twin) != null;
    }

    private static AffineTransform across(AlcLivingDrawing.Stroke s) {
        AffineTransform a = new AffineTransform(s.twinBy);
        if (s.turn != null) {
            a.concatenate(s.turn);
        }
        return a;
    }

    private static AlcLivingDrawing.Stroke reverse(AlcLivingDrawing.Stroke s, AlcShape sh) {
        AlcLivingDrawing.Stroke out = copy(s);
        out.part = s.twin;
        out.place.preConcatenate(across(s));
        AffineTransform[] m = sh.getMirror();
        out.mirror = m != null && m.length > 0 ? m.clone() : null;
        return out;
    }

    /** o: the shape as still() gives it */
    private static AlcLivingDrawing.Still reverse(AlcLivingDrawing.Still o, AlcLivingDrawing.Stroke s) {
        AffineTransform a = new AffineTransform(s.twinBy);
        if (AlcPuppets.get().puppet().part(s.part) == null) {   // (its own part is gone: it is where that was last)
            try {
                a = across(s);
                a.concatenate(s.carry == null ? new AffineTransform() : s.carry.createInverse());
            } catch (java.awt.geom.NoninvertibleTransformException e) {
                a = across(s);
            }
        }
        o.part = s.twin;
        o.path.transform(a);
        if (o.gradient != null) {
            a.transform(o.gradient, 0, o.gradient, 0, 2);
        }
        return o;
    }

    /** A stroke with where one of its shapes stands now: Motion's carry and Mirror's copies */
    private static AlcLivingDrawing.Stroke asItStands(AlcLivingDrawing.Stroke s, AlcShape sh) {
        AlcLivingDrawing.Stroke out = copy(s);
        AffineTransform carry = held(sh) ? s.turn : sh.getCarry();   // (a puppet's part puts its strokes in their place itself)
        if (s.part != null && !held(sh)) {
            out.part = null;
        }
        if (carry != null) {
            out.place.preConcatenate(carry);
        }
        AffineTransform[] m = sh.getMirror();
        out.mirror = m != null && m.length > 0 ? m.clone() : null;
        return out;
    }

    /** Strokes the stroke limit (or Stroke Budget) took off since the last Clear, oldest first: the drawing had them */
    private final java.util.ArrayDeque<AlcLivingDrawing.Stroke> past = new java.util.ArrayDeque<AlcLivingDrawing.Stroke>();
    private int pastPoints;
    /** pen points kept of strokes that left (about 60 MB): a whole night of drawing; past that the oldest are let go */
    private static final int MAX_PAST = 2000000;

    /** These shapes are about to be taken off to make room. Undo and Clear don't come here: what they take is not in the drawing */
    void trimmed(java.util.Collection<AlcShape> gone) {
        Map<AlcShape, Boolean> going = new IdentityHashMap<AlcShape, Boolean>();
        Map<AlcLivingDrawing.Stroke, Boolean> stays = new IdentityHashMap<AlcLivingDrawing.Stroke, Boolean>();
        for (AlcShape s : gone) {
            going.put(s, Boolean.TRUE);
        }
        for (AlcShape s : Alchemy.canvas.shapes) {
            if (s.drawn != null && !going.containsKey(s)) {
                stays.put(s.drawn, Boolean.TRUE);
            }
        }
        for (AlcShape s : Alchemy.canvas.shapes) {   // in their order on the canvas
            if (s.drawn != null && going.containsKey(s) && !s.drawn.stillOnly && s.drawn.n > 0 && stays.put(s.drawn, Boolean.TRUE) == null) {
                AlcLivingDrawing.Stroke o = asItStands(s.drawn, s);
                o.gone = AlcTime.ms();
                past.add(o);
                pastPoints += o.n;
                if (paired(s.drawn)) {
                    AlcLivingDrawing.Stroke r = reverse(s.drawn, s);
                    r.gone = o.gone;
                    past.add(r);
                    pastPoints += r.n;
                }
            }
        }
        while (pastPoints > MAX_PAST) {
            pastPoints -= past.removeFirst().n;
        }
    }

    /** The strokes that left one layer are cleared too. The rest of them, to put back with Undo */
    List<AlcLivingDrawing.Stroke> past() {
        return new ArrayList<AlcLivingDrawing.Stroke>(past);
    }

    void past(List<AlcLivingDrawing.Stroke> l) {
        past.clear();
        pastPoints = 0;
        for (AlcLivingDrawing.Stroke s : l) {
            past.add(s);
            pastPoints += s.n;
        }
    }

    static AlcLivingDrawing.Stroke copy(AlcLivingDrawing.Stroke s) {
        AlcLivingDrawing.Stroke o = new AlcLivingDrawing.Stroke();
        o.brush = s.brush;
        o.fields.putAll(s.fields);
        o.recipe = s.recipe;
        o.seed = s.seed;
        o.turns.addAll(s.turns);
        o.color = s.color;
        o.color2 = s.color2;
        o.alpha = s.alpha;
        o.style = s.style;
        o.blend = s.blend;
        o.lineWidth = s.lineWidth;
        o.strip.addAll(s.strip);
        o.palettes.putAll(s.palettes);
        o.w = s.w;
        o.h = s.h;
        o.start = s.start;
        o.gone = s.gone;
        o.affects = s.affects;
        o.place = new AffineTransform(s.place);
        o.part = s.part;
        o.n = s.n;
        o.kind = s.kind;
        o.type = s.type;
        o.t = s.t;
        o.v = s.v;
        return o;
    }

    /** shape files and grains that came with drawings opened here (saved again, they go along) */
    private static final Map<String, List<GeneralPath>> lentStamps = new HashMap<String, List<GeneralPath>>();
    private static final Map<String, float[]> lentGrains = new HashMap<String, float[]>();

    /** The palettes, shape files and grains its brushes ask for by name: another computer won't have the artist's own */
    private static void pack(AlcLivingDrawing d) {
        java.util.Set<String> recipes = new java.util.HashSet<String>(), values = new java.util.HashSet<String>();
        List<String> palettes = AlcPalettes.names();
        for (AlcLivingDrawing.Stroke s : d.strokes()) {
            if (s.recipe != null) {
                recipes.add(s.recipe);
            }
            for (String v : s.fields.values()) {
                values.add(v);
                if (palettes.contains(v) && !s.palettes.containsKey(v)) {
                    s.palettes.put(v, hexes(AlcPalettes.colours(v)));
                }
            }
        }
        java.util.Set<String> stamps = new java.util.TreeSet<String>(AlcStamps.files()), grains = new java.util.TreeSet<String>(AlcGrain.names());
        stamps.addAll(lentStamps.keySet());
        grains.addAll(lentGrains.keySet());
        for (String f : stamps) {
            if (asked(f, recipes, values)) {
                d.stamps.put(f, AlcStamps.get(f));
            }
        }
        for (String g : grains) {
            float[] grey = asked(g, recipes, values) ? AlcGrain.grey(g) : null;
            if (grey != null) {
                d.grains.put(g, grey);
            }
        }
    }

    private static boolean asked(String name, java.util.Set<String> recipes, java.util.Set<String> values) {
        if (values.contains(name)) {
            return true;
        }
        for (String r : recipes) {
            if (r.contains(name)) {
                return true;
            }
        }
        return false;
    }

    private static String hexes(List<Color> cs) {
        StringBuilder b = new StringBuilder();
        for (Color c : cs) {
            b.append(b.length() == 0 ? "" : ",").append(String.format("#%06x", c.getRGB() & 0xffffff));
        }
        return b.toString();
    }

    private static AlcLivingDrawing.Still still(AlcShape s) {
        GeneralPath p = AlcCanvasStore.savedPath(s);
        if (p == null || p.getCurrentPoint() == null) {
            return null;
        }
        AlcLivingDrawing.Still o = new AlcLivingDrawing.Still();
        AffineTransform carry = held(s) ? s.drawn.turn : s.getCarry();
        o.part = held(s) ? s.drawn.part : null;
        if (carry != null) {
            p.transform(carry);
        }
        o.path = p;
        o.brush = s.brush == null ? "" : s.brush;
        o.color = (s.getColor() == null ? Color.BLACK : s.getColor()).getRGB();
        o.alpha = s.getAlpha();
        o.style = s.getStyle();
        o.blend = s.getBlend();
        o.lineWidth = held(s) ? s.getLineWidth() : s.drawWidth();
        o.shading = s.getShading();
        o.shadeDepth = s.getShadeDepth();
        o.travel = s.getTravel();
        GradientPaint g = s.getGradientPaint();
        if (g != null) {
            Point2D a = g.getPoint1(), b = g.getPoint2();
            if (carry != null) {
                a = carry.transform(a, null);
                b = carry.transform(b, null);
            }
            o.gradient = new float[]{(float) a.getX(), (float) a.getY(), (float) b.getX(), (float) b.getY()};
            o.g1 = g.getColor1().getRGB();
            o.g2 = g.getColor2().getRGB();
            o.cyclic = g.isCyclic();
        }
        AffineTransform[] m = s.getMirror();
        o.mirror = m != null && m.length > 0 ? m.clone() : null;
        return o;
    }

    /** A brush that can draw a recorded stroke again here */
    private static boolean plays(String brush, Map<String, Boolean> known) {
        Boolean b = known.get(brush);
        if (b == null) {
            b = AlcPreviewSandbox.canPreview(AlcClipRun.find(AlcRenames.current(brush)));
            known.put(brush, b);
        }
        return b;
    }

    /**
     * Mark This: an SVG of the recording, with a photo of the canvas as what other apps show (drawing it as vectors
     * would hold up a show). False: nothing in it could be drawn again. Any thread; a half-written file never has the name
     */
    static boolean write(AlcLivingDrawing d, byte[] jpg, File f) throws IOException {
        if (d.strokes().isEmpty() && d.puppet == null) {
            return false;
        }
        String size = "width=\"" + d.w + "\" height=\"" + d.h + "\"";
        File part = new File(f.getPath() + ".part");
        java.io.Writer w = new java.io.OutputStreamWriter(new java.io.BufferedOutputStream(new java.io.FileOutputStream(part), 1 << 16), "UTF-8");
        try {
            w.write("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<svg xmlns=\"http://www.w3.org/2000/svg\" xmlns:xlink=\"http://www.w3.org/1999/xlink\" "
                    + size + " viewBox=\"0 0 " + d.w + " " + d.h + "\">\n<image " + size + " xlink:href=\"data:image/jpeg;base64,");
            w.write(java.util.Base64.getEncoder().encodeToString(jpg));
            w.write("\"/>\n<metadata><kinseam:drawing xmlns:kinseam=\"" + NS + "\" version=\"" + AlcLivingDrawing.VERSION + "\">");
            w.write(pack(d.write()));
            w.write("</kinseam:drawing></metadata>\n</svg>\n");
        } finally {
            w.close();
        }
        java.nio.file.Files.move(part.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        return true;
    }

    /** Put the recording into an SVG about to be written. Other apps keep to the picture and pass over it */
    static void embed(org.w3c.dom.Element root) throws IOException {
        AlcLivingDrawing d = INSTANCE.drawing();
        if (d.strokes().isEmpty() && d.puppet == null) {
            return;   // nothing in it could be drawn again
        }
        org.w3c.dom.Document doc = root.getOwnerDocument();
        org.w3c.dom.Element meta = doc.createElementNS("http://www.w3.org/2000/svg", "metadata");
        org.w3c.dom.Element e = doc.createElementNS(NS, "kinseam:drawing");
        e.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:kinseam", NS);
        e.setAttributeNS(null, "version", String.valueOf(AlcLivingDrawing.VERSION));
        e.appendChild(doc.createTextNode(pack(d.write())));
        meta.appendChild(e);
        root.appendChild(meta);
    }

    static String pack(String text) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        GZIPOutputStream z = new GZIPOutputStream(b, 1 << 16);
        z.write(text.getBytes("UTF-8"));
        z.close();
        return java.util.Base64.getMimeEncoder(120, new byte[]{'\n'}).encodeToString(b.toByteArray());
    }

    static String unpack(String packed) throws IOException {
        byte[] z;
        try {
            z = java.util.Base64.getMimeDecoder().decode(packed);
        } catch (IllegalArgumentException ex) {
            throw new IOException("the recording in it is damaged");
        }
        InputStream in = new GZIPInputStream(new ByteArrayInputStream(z), 1 << 16);
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[1 << 16];
        for (int n; (n = in.read(buf)) > 0;) {
            b.write(buf, 0, n);
            if (b.size() > MAX_TEXT) {
                throw new IOException("the recording in it is too big");
            }
        }
        return b.toString("UTF-8");
    }

    /** The drawing inside an SVG; null if it holds only the picture. Nothing outside the file is ever fetched */
    static AlcLivingDrawing read(File f) throws IOException {
        InputStream in = new BufferedInputStream(new FileInputStream(f), 1 << 16);
        try {
            javax.xml.stream.XMLInputFactory x = javax.xml.stream.XMLInputFactory.newInstance();
            x.setProperty(javax.xml.stream.XMLInputFactory.SUPPORT_DTD, Boolean.FALSE);
            x.setProperty(javax.xml.stream.XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
            javax.xml.stream.XMLStreamReader r = x.createXMLStreamReader(in);
            while (r.hasNext()) {
                if (r.next() == javax.xml.stream.XMLStreamConstants.START_ELEMENT && NS.equals(r.getNamespaceURI())
                        && "drawing".equals(r.getLocalName())) {
                    return AlcLivingDrawing.read(unpack(r.getElementText()));
                }
            }
            return null;
        } catch (javax.xml.stream.XMLStreamException ex) {
            throw new IOException("not an SVG Kinseam can read");
        } finally {
            in.close();
        }
    }

    // ---------------------------------------------------------------- opening

    private final List<AlcLivingRun> runs = new ArrayList<AlcLivingRun>();
    private AlcClockTimer timer;

    /** Add a living SVG's drawing to the canvas: finished at once, or drawn again as it was made. Its strokes; 0: only a picture */
    int open(File f, boolean finished) throws IOException {
        AlcLivingDrawing d = read(f);
        if (d == null) {
            return 0;
        }
        play(d, finished, f.getName());
        return d.items.size();
    }

    AlcLivingRun play(AlcLivingDrawing d, boolean finished, String name) {
        lend(d);
        AlcLivingRun run = new AlcLivingRun(d, finished, name);
        runs.add(run);
        run.tick();
        undoStep(run);
        if (d.puppet != null) {
            try {
                AlcPuppet q = AlcPuppet.read(d.puppet);
                q.fit(run.fit());
                if (q.hasParts()) {
                    AlcPuppets.get().bringIn(q, name);
                }
            } catch (IOException e) {
                System.err.println("Kinseam living SVG: its puppet can't be read - " + e.getMessage());
            }
        }
        startTimer();
        return run;
    }

    private void startTimer() {
        if (timer == null) {
            timer = new AlcClockTimer(16, new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    tickAll();
                }
            });
        }
        timer.start();
    }

    private static void lend(AlcLivingDrawing d) {
        for (Map.Entry<String, List<GeneralPath>> e : d.stamps.entrySet()) {
            lentStamps.put(e.getKey(), e.getValue());
            AlcStamps.lend(e.getKey(), e.getValue());
        }
        for (Map.Entry<String, float[]> e : d.grains.entrySet()) {
            lentGrains.put(e.getKey(), e.getValue());
            AlcGrain.lend(e.getKey(), e.getValue());
        }
    }

    // ---------------------------------------------------------------- a saved canvas

    /**
     * How these shapes were drawn, to keep beside a saved canvas; which: for each shape, its stroke's place in it, or -1.
     * Null: none of them could be drawn again. Quick (Swing thread): the pen's points are shared, not copied
     */
    static AlcLivingDrawing recording(List<AlcShape> shapes, int[] which) {
        AlcCanvas c = Alchemy.canvas;
        AlcLivingDrawing d = new AlcLivingDrawing();
        d.w = Math.max(1, c.getWidth());
        d.h = Math.max(1, c.getHeight());
        Map<String, Boolean> plays = new HashMap<String, Boolean>();
        IdentityHashMap<AlcLivingDrawing.Stroke, Integer> made = new IdentityHashMap<AlcLivingDrawing.Stroke, Integer>();
        for (int i = 0; i < which.length; i++) {
            AlcLivingDrawing.Stroke s = shapes.get(i).drawn;
            which[i] = -1;
            if (s == null || s.stillOnly || s.held || s.n == 0 || !plays(s.brush, plays)) {
                continue;
            }
            Integer at = made.get(s);
            if (at == null) {
                AlcLivingDrawing.Stroke o = copy(s);
                o.part = null;   // the canvas file says that, with its turn and its reverse
                o.gone = -1;
                at = d.items.size();
                made.put(s, at);
                d.items.add(o);
            }
            which[i] = at;
        }
        if (d.items.isEmpty()) {
            return null;
        }
        pack(d);
        return d;
    }

    /**
     * A canvas was opened: byIndex are its shapes, which says whose stroke each is, moving those a brush moves by itself
     * already. The other strokes are drawn again, and take their shapes' places (in groups too: the stroke limit's lists)
     */
    void wake(AlcLivingDrawing d, AlcShape[] byIndex, int[] which, java.util.BitSet moving, List<List<AlcShape>> groups, String name) {
        lend(d);
        List<AlcLivingDrawing.Stroke> strokes = d.strokes();
        long last = 0;
        for (AlcLivingDrawing.Stroke s : strokes) {
            last = Math.max(last, s.start + s.length());
        }
        for (AlcLivingDrawing.Stroke s : strokes) {
            s.start += AlcTime.ms() - last;   // on this run's clock, before anything drawn from here on
        }
        java.util.BitSet alive = new java.util.BitSet();
        Map<AlcLivingDrawing.Stroke, List<AlcShape>> old = new java.util.LinkedHashMap<AlcLivingDrawing.Stroke, List<AlcShape>>();
        for (int i = 0; i < which.length; i++) {
            AlcShape sh = byIndex[i];
            if (sh == null || which[i] < 0 || which[i] >= strokes.size()) {
                continue;
            }
            AlcLivingDrawing.Stroke s = strokes.get(which[i]), on = sh.drawn;
            if (on != null) {   // where it is on the puppet (AlcPuppets.standing)
                s.part = on.part;
                s.turn = on.turn;
                s.twin = on.twin;
                s.twinBy = on.twinBy;
            }
            sh.drawn = s;   // saved again, as a canvas or a living SVG, it is still known how it was drawn
            if (moving.get(i)) {
                alive.set(which[i]);
            }
            List<AlcShape> l = old.get(s);
            if (l == null) {
                old.put(s, l = new ArrayList<AlcShape>());
            }
            l.add(sh);
        }
        IdentityHashMap<AlcShape, List<AlcShape>> groupOf = new IdentityHashMap<AlcShape, List<AlcShape>>();
        for (List<AlcShape> g : groups) {
            for (AlcShape s : g) {
                groupOf.put(s, g);
            }
        }
        AlcLivingRun run = new AlcLivingRun(name);
        for (Map.Entry<AlcLivingDrawing.Stroke, List<AlcShape>> e : old.entrySet()) {
            AlcLivingDrawing.Stroke s = e.getKey();
            // (drawn again it would lack what an affect did to it, or look different: that one stays as it is)
            if (!alive.get(strokes.indexOf(s)) && s.affects.length() == 0 && same(s)) {
                AlcShape first = e.getValue().get(0);
                AlcLivingDrawing.Stroke w = asItStands(s, first);
                w.twin = s.twin;
                w.twinBy = s.twinBy;
                run.replace(w, e.getValue(), groupOf.get(first));
            }
        }
        run.around(byIndex);
        if (run.total() > 0) {
            runs.add(run);
            startTimer();
        }
    }

    /** drawings a Clear took off, oldest first: Undo brings them back moving, as it does any other stroke */
    private final List<AlcLivingRun> resting = new ArrayList<AlcLivingRun>();
    private static final int RESTING = 6;

    private void lookForBack() {
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        for (Iterator<AlcLivingRun> it = resting.iterator(); it.hasNext();) {
            AlcLivingRun r = it.next();
            if (r.wakes(on)) {
                it.remove();
                runs.add(r);
            }
        }
    }

    private void tickAll() {
        if (!resting.isEmpty()) {
            lookForBack();
        }
        for (int i = runs.size() - 1; i >= 0; i--) {
            AlcLivingRun r = runs.get(i);
            try {
                r.tick();
            } catch (Throwable t) {
                // a drawing must never stop the show
                System.err.println("Kinseam living SVG: " + r.name + " stopped - " + t);
                r.freeze();
            }
            if (r.done()) {
                runs.remove(i);
            }
        }
        if (runs.isEmpty() && resting.isEmpty() && timer != null) {
            timer.stop();
        }
    }

    /** Freeze: the strokes on the canvas stay as they are, in a canvas saved from now on too */
    void frozen() {
        for (AlcShape s : AlcStrokeRecorder.onCanvas().keySet()) {
            if (s.drawn != null) {
                s.drawn.held = true;
            }
        }
        for (AlcLivingRun r : runs) {
            if (r.ofCanvas) {
                r.freeze();   // (what hasn't been drawn again yet stays as it was saved)
            }
        }
    }

    /** The canvas was cleared: every drawing stops */
    void cleared() {
        for (AlcLivingRun r : runs) {
            if (r.rest()) {
                resting.add(r);
            } else {
                r.freeze();
            }
        }
        runs.clear();
        while (resting.size() > RESTING) {
            resting.remove(0).freeze();
        }
        past.clear();
        pastPoints = 0;
        open.clear();
        if (timer != null && resting.isEmpty()) {
            timer.stop();
        }
    }

    /** What is playing: name, strokes drawn so far and in all, shapes, and a fingerprint of them */
    List<Object> describe() {
        List<Object> out = new ArrayList<Object>();
        for (AlcLivingRun r : runs) {
            double sig = 0;
            List<AlcShape> sh = r.shapes();
            for (AlcShape s : sh) {
                java.awt.geom.Rectangle2D b = s.getPath().getBounds2D();
                sig += b.getX() * 3 + b.getY() * 7 + b.getWidth() * 11 + b.getHeight() * 13 + s.getAlpha();
            }
            out.add(org.alchemy.mcp.Json.obj("name", r.name, "strokes", r.drawn(), "of", r.total(), "shapes", sh.size(), "waiting", r.waiting(),
                    "fingerprint", Math.round(sig)));
        }
        return out;
    }

    private void undoStep(final AlcLivingRun run) {
        final List<AlcShape> taken = new ArrayList<AlcShape>();
        AlcHistory.record("Living SVG " + run.name, null, new Runnable() {

            public void run() {
                run.freeze();
                AlcCanvas c = Alchemy.canvas;
                IdentityHashMap<AlcShape, Boolean> mine = new IdentityHashMap<AlcShape, Boolean>();
                for (AlcShape s : run.shapes()) {
                    mine.put(s, Boolean.TRUE);
                }
                taken.clear();
                for (AlcShape s : c.shapes) {
                    if (mine.containsKey(s)) {
                        taken.add(s);
                    }
                }
                for (AlcShape s : taken) {
                    c.removeOutsideStroke(s);
                }
                c.redraw(true);
            }
        }, new Runnable() {

            public void run() {
                AlcCanvas c = Alchemy.canvas;
                for (AlcShape s : taken) {
                    c.addOutsideStroke(s);
                }
                c.redraw(true);
            }
        });
    }

    /** File > Open Living SVG... */
    static void openFile() {
        if (!AlcFileChooser.ready()) {
            return;
        }
        AlcFileChooser fc = new AlcFileChooser(Alchemy.preferences.exportDirectory);
        fc.setDialogTitle("Open living SVG (adds its drawing to the canvas)");
        fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("SVG (*.svg)", "svg"));
        if (fc.showOpenDialog(Alchemy.window) != AlcFileChooser.APPROVE_OPTION) {
            return;
        }
        File f = fc.getSelectedFile();
        try {
            AlcLivingDrawing d = read(f);
            if (d == null) {
                AlcNote.say("This SVG holds only the picture, not how it was drawn");
                return;
            }
            Object[] ways = {"Watch it draw", "Show it finished", "Cancel"};
            int way = javax.swing.JOptionPane.showOptionDialog(Alchemy.window,
                    "Watch it draw: every stroke again, as it was made.\nShow it finished: the whole drawing at once.\n\n"
                    + "Either way it moves to the music playing now.", "Living SVG",
                    javax.swing.JOptionPane.DEFAULT_OPTION, javax.swing.JOptionPane.PLAIN_MESSAGE, null, ways, ways[0]);
            if (way == 0 || way == 1) {
                AlcLivingRun run = get().play(d, way == 1, f.getName());
                if (run.withAffects > 0) {
                    AlcNote.say("Affects aren't played again: " + run.withAffects + (run.withAffects == 1 ? " stroke was" : " strokes were") + " drawn with some");
                }
            }
        } catch (Exception e) {
            AlcProblem.note("Could not open the living SVG", f, e, "The canvas is as it was");
        }
    }
}
