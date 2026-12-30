/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.awt.geom.Point2D;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.prefs.Preferences;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Kinseam: keep the canvas. The strokes on the canvas (outlines, colours, gradients, widths
 * and which shapes make up each stroke) are saved to a .kcanvas file and can be opened again
 * as editable strokes - unlike a PDF page, which comes back as a flat picture.
 *
 * The canvas is also kept between restarts: saved when Kinseam closes (and every half minute
 * while it changes) to canvas-last.kcanvas, and put back at the next start.
 *
 * Restored strokes are still pictures of the moment they were saved: brush animations
 * (Christmas Lights blinking, music movement) start again only on new strokes.
 */
public final class AlcCanvasStore {

    private static final int MAGIC = 0x4B43564E; // "KCVN"
    /** 7: it has a puppet (a canvas without one is still written as 6, for an older Kinseam) */
    private static final int VERSION = 7;
    /** 'KLIV': the strokes as they were drawn, after the end of the canvas */
    private static final int LIVING = 0x4b4c4956;
    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/canvasstore");
    private static final File DIR = new File(System.getProperty("user.dir", "."));
    public static final File LAST = new File(DIR, "canvas-last.kcanvas");
    public static final File FOLDER = new File(DIR, "Canvases");
    private static javax.swing.Timer autosave;
    /** Kinseam: knows whether the last run closed properly, and keeps a safety copy while Keep is off */
    static final AlcCrashGuard GUARD = new AlcCrashGuard(DIR);
    private static long lastSavedSignature;
    private static volatile long lastPen;
    /** How long the last snapshot took on the Swing thread, ms */
    static volatile float lastSnapshotMs;

    private AlcCanvasStore() {
    }

    public static boolean isKeepBetweenRestarts() {
        return PREFS.getBoolean("keep", true);
    }

    public static void setKeepBetweenRestarts(boolean on) {
        PREFS.putBoolean("keep", on);
        try {
            PREFS.flush();   // written now: after a crash it must still be what was chosen
        } catch (java.util.prefs.BackingStoreException e) {
            System.err.println("Kinseam: could not save Keep Canvas Between Restarts - " + e);
        }
    }

    //////////////////////////////////////////////////////////////
    // START / EXIT
    //////////////////////////////////////////////////////////////
    /** At start up: put back the canvas from last time, then keep it saved while it changes */
    static void startUp() {
        final boolean crashed = GUARD.start();
        if (crashed) {
            System.out.println("Kinseam: the last run did not close properly");
        }
        if (isKeepBetweenRestarts() && LAST.isFile()) {
            try {
                int n = open(LAST);
                System.out.println("Kinseam: put back " + n + " strokes from last time");
                if (crashed && n > 0) {
                    final String when = new java.text.SimpleDateFormat("HH:mm").format(new java.util.Date(LAST.lastModified()));
                    later(new Runnable() {

                        public void run() {
                            AlcNote.say("Kinseam closed unexpectedly last time: the canvas from " + when + " is back");
                        }
                    });
                }
            } catch (Exception e) {
                System.err.println("Kinseam: could not put back the last canvas - " + e);
            }
        } else if (crashed && GUARD.offerable() != null) {
            final File copy = GUARD.offerable();
            later(new Runnable() {

                public void run() {
                    AlcRestoreOffer.show(AlcCrashGuard.offerText(copy.lastModified(), System.currentTimeMillis()), new Runnable() {

                        public void run() {
                            try {
                                int n = open(copy);
                                AlcNote.say("Restored " + n + " strokes from the safety copy");
                            } catch (Exception e) {
                                AlcProblem.note("Could not restore the canvas", copy, e, "The copy is kept until Kinseam closes normally");
                            }
                        }
                    });
                }
            });
        }
        lastSavedSignature = signature();
        // Kinseam: a safety copy once a minute, only while the pen rests (it costs a moment on
        // a big canvas); the full save happens when Kinseam closes
        autosave = new javax.swing.Timer(60000, new java.awt.event.ActionListener() {

            public void actionPerformed(java.awt.event.ActionEvent e) {
                if (AlcTime.ms() - lastPen > 15000) {
                    // Keep on: the canvas for next time; off: a safety copy, offered only after a crash
                    keepNow(isKeepBetweenRestarts() ? LAST : GUARD.crashFile(), false);
                }
            }
        });
        java.awt.Toolkit.getDefaultToolkit().addAWTEventListener(new java.awt.event.AWTEventListener() {

            public void eventDispatched(java.awt.AWTEvent ev) {
                if (ev.getID() == java.awt.event.MouseEvent.MOUSE_PRESSED || ev.getID() == java.awt.event.MouseEvent.MOUSE_DRAGGED) {
                    lastPen = AlcTime.ms();
                }
            }
        }, java.awt.AWTEvent.MOUSE_EVENT_MASK | java.awt.AWTEvent.MOUSE_MOTION_EVENT_MASK);
        autosave.start();
    }

    /** When Kinseam closes */
    static void exiting() {
        if (isKeepBetweenRestarts()) {
            keepNow(LAST, true);
        }
        AlcPuppetFiles.keepNow();
        GUARD.cleanExit();   // closed properly: nothing to offer next time
    }

    /** run once the window is up (an offer or a note needs it showing) */
    private static void later(final Runnable r) {
        javax.swing.Timer t = new javax.swing.Timer(2500, new java.awt.event.ActionListener() {

            public void actionPerformed(java.awt.event.ActionEvent e) {
                r.run();
            }
        });
        t.setRepeats(false);
        t.start();
    }

    /** Save canvas-last.kcanvas if the canvas changed (in the background unless waiting) */
    private static void keepNow(final File to, boolean wait) {
        long sig = signature();
        if (sig == lastSavedSignature) {
            return;
        }
        lastSavedSignature = sig;
        try {
            long t0 = System.nanoTime();
            final Snapshot snap = snapshot();
            lastSnapshotMs = (System.nanoTime() - t0) / 1e6f;
            AlcFrameLog.part("keeping the canvas (safety copy)", System.nanoTime() - t0);
            Runnable w = new Runnable() {

                public void run() {
                    try {
                        writeFile(to, gzip(snap.bytes()));
                    } catch (IOException e) {
                        System.err.println("Kinseam: could not keep the canvas - " + e);
                    }
                }
            };
            if (wait) {
                w.run();
            } else {
                new Thread(w, "Kinseam keep canvas").start();
            }
        } catch (Exception e) {
            System.err.println("Kinseam: could not keep the canvas - " + e);
        }
    }

    /** Cheap fingerprint of the canvas: which shapes and how often each changed */
    private static long signature() {
        List<AlcShape> shapes = Alchemy.canvas.shapes;
        long h = shapes.size() + 1000003L * AlcPuppets.get().edits;
        for (int i = 0; i < shapes.size(); i++) {
            AlcShape s = shapes.get(i);
            h = h * 31 + System.identityHashCode(s);
            h = h * 31 + s.changes;
        }
        return h;
    }

    //////////////////////////////////////////////////////////////
    // SAVE / OPEN
    //////////////////////////////////////////////////////////////
    /** Save the canvas to a file */
    public static void save(File f) throws IOException {
        AlcLabPace.full();
        writeFile(f, gzip(encode()));
    }

    private static void writeFile(File f, byte[] data) throws IOException {
        File parent = f.getAbsoluteFile().getParentFile();
        if (parent != null) {
            parent.mkdirs();
        }
        File tmp = new File(f.getPath() + ".tmp");
        FileOutputStream out = new FileOutputStream(tmp);
        try {
            out.write(data);
        } finally {
            out.close();
        }
        if (f.exists() && !f.delete()) {
            throw new IOException("could not replace " + f);
        }
        if (!tmp.renameTo(f)) {
            throw new IOException("could not write " + f);
        }
    }

    /** The canvas as bytes (Swing thread: takes a quick copy, then writes it out) */
    private static byte[] encode() throws IOException {
        return snapshot().bytes();
    }

    /** A quick copy of the canvas taken on the Swing thread; turned into bytes on any thread */
    private static final class Snapshot {

        int bg;
        int[] stroke, rgb;
        byte[] style;
        float[] lw;
        short[] alpha;
        GradientPaint[] grad;
        GeneralPath[] path;
        java.awt.geom.AffineTransform[][] mirror;
        /** Motion's carry per stroke (null for none; carries are never changed in place) */
        java.awt.geom.AffineTransform[] carry;
        String[] brush;
        byte[] blend;
        byte[] brushes;
        /** how it was drawn (null: nothing in it could be drawn again), and which of its strokes each shape is of (-1: none) */
        AlcLivingDrawing drawing;
        int[] drawn;
        /** the puppet, and the part each stroke is on (null: none of it) */
        String puppet;
        String[] part;

        byte[] bytes() throws IOException {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(1 << 20);
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(MAGIC);
            out.writeInt(puppet == null ? 6 : VERSION);
            out.writeInt(bg);
            int n = path.length;
            out.writeInt(n);
            for (int i = 0; i < n; i++) {
                out.writeInt(stroke[i]);
                out.writeByte(style[i]);
                out.writeFloat(lw[i]);
                out.writeShort(alpha[i]);
                out.writeInt(rgb[i]);
                GradientPaint g = grad[i];
                out.writeBoolean(g != null);
                if (g != null) {
                    Point2D p1 = g.getPoint1(), p2 = g.getPoint2();
                    out.writeFloat((float) p1.getX());
                    out.writeFloat((float) p1.getY());
                    out.writeFloat((float) p2.getX());
                    out.writeFloat((float) p2.getY());
                    out.writeInt(g.getColor1().getRGB());
                    out.writeInt(g.getColor2().getRGB());
                    out.writeBoolean(g.isCyclic());
                }
                if (path[i] == null) {
                    out.writeByte(-1);
                    continue;
                }
                writePath(out, path[i]);
            }
            out.write(brushes);
            // version 3: Mirror's copies (each stroke drawn again through these transforms)
            int withMirror = 0;
            for (java.awt.geom.AffineTransform[] m : mirror) {
                if (m != null && m.length > 0) {
                    withMirror++;
                }
            }
            out.writeInt(withMirror);
            double[] mx = new double[6];
            for (int i = 0; i < n; i++) {
                java.awt.geom.AffineTransform[] m = mirror[i];
                if (m == null || m.length == 0) {
                    continue;
                }
                out.writeInt(i);
                out.writeInt(m.length);
                for (java.awt.geom.AffineTransform t : m) {
                    t.getMatrix(mx);
                    for (double d : mx) {
                        out.writeDouble(d);
                    }
                }
            }
            // version 4: which brush drew each stroke (brushes can be set to skip the effects)
            for (int i = 0; i < n; i++) {
                out.writeUTF(brush[i] == null ? "" : brush[i]);
            }
            // version 5: each stroke's blend mode (older files are all Normal)
            for (int i = 0; i < n; i++) {
                out.writeByte(blend[i]);
            }
            // version 6: Motion's carry (the brush's own outline is saved; the carry moves it)
            writeCarryArray(out, carry);
            if (puppet != null) {
                byte[] t = puppet.getBytes("UTF-8");
                out.writeInt(t.length);
                out.write(t);
                for (int i = 0; i < n; i++) {
                    out.writeUTF(part[i] == null ? "" : part[i]);
                }
            }
            // after the end, where a Kinseam that doesn't know it never looks: the strokes as they were drawn
            if (drawing != null) {
                byte[] t = drawing.write().getBytes("UTF-8");
                out.writeInt(LIVING);
                out.writeInt(t.length);
                out.write(t);
                for (int i = 0; i < n; i++) {
                    out.writeInt(drawn[i]);
                }
            }
            out.close();
            return bytes.toByteArray();
        }
    }

    /** The outline a snapshot keeps for s: where it rests (a stroke moving with the audio
     *  reactions is saved where it rests), in the brush's own coordinates - any Motion carry
     *  is saved beside it (writeCarries), so a brush brought back animates on from there */
    static GeneralPath savedPath(AlcShape s) {
        GeneralPath rest = AlcReactions.get().restingPath(s);
        return rest == null ? null : new GeneralPath(rest);
    }

    /** Version 6 block: the strokes' Motion carries (only those that have one) */
    static void writeCarries(DataOutputStream out, List<AlcShape> shapes) throws IOException {
        java.awt.geom.AffineTransform[] c = new java.awt.geom.AffineTransform[shapes.size()];
        for (int i = 0; i < c.length; i++) {
            c[i] = shapes.get(i).getCarry();
        }
        writeCarryArray(out, c);
    }

    private static void writeCarryArray(DataOutputStream out, java.awt.geom.AffineTransform[] c) throws IOException {
        int k = 0;
        for (java.awt.geom.AffineTransform t : c) {
            if (t != null) {
                k++;
            }
        }
        out.writeInt(k);
        double[] mx = new double[6];
        for (int i = 0; i < c.length; i++) {
            if (c[i] == null) {
                continue;
            }
            out.writeInt(i);
            c[i].getMatrix(mx);
            for (double d : mx) {
                out.writeDouble(d);
            }
        }
    }

    /** Read a version 6 carry block onto the strokes read back (by index; missing ones skipped) */
    static void readCarries(DataInputStream in, AlcShape[] byIndex) throws IOException {
        int k = in.readInt();
        double[] mx = new double[6];
        for (int j = 0; j < k; j++) {
            int idx = in.readInt();
            for (int q = 0; q < 6; q++) {
                mx[q] = in.readDouble();
            }
            if (idx >= 0 && idx < byIndex.length && byIndex[idx] != null) {
                byIndex[idx].setCarry(new java.awt.geom.AffineTransform(mx));
            }
        }
    }

    private static Snapshot snapshot() throws IOException {
        List<AlcShape> shapes = new ArrayList<AlcShape>(Alchemy.canvas.shapes);
        // which stroke each shape belongs to
        IdentityHashMap<AlcShape, Integer> strokeOf = new IdentityHashMap<AlcShape, Integer>();
        List<List<AlcShape>> strokes = AlcLayerLimit.get().snapshot();
        for (int i = 0; i < strokes.size(); i++) {
            for (AlcShape s : strokes.get(i)) {
                strokeOf.put(s, i);
            }
        }
        Snapshot sn = new Snapshot();
        int n = shapes.size();
        sn.bg = Alchemy.canvas.getBackgroundColor().getRGB();
        sn.stroke = new int[n];
        sn.rgb = new int[n];
        sn.style = new byte[n];
        sn.lw = new float[n];
        sn.alpha = new short[n];
        sn.grad = new GradientPaint[n];
        sn.path = new GeneralPath[n];
        sn.mirror = new java.awt.geom.AffineTransform[n][];
        sn.carry = new java.awt.geom.AffineTransform[n];
        sn.brush = new String[n];
        sn.blend = new byte[n];
        AlcPuppet puppet = AlcPuppets.get().active() ? AlcPuppets.get().snap() : null;
        sn.puppet = puppet == null ? null : puppet.write();
        sn.part = new String[n];
        for (int i = 0; i < n; i++) {
            AlcShape s = shapes.get(i);
            Integer st = strokeOf.get(s);
            sn.stroke[i] = st == null ? -1 : st;
            sn.style[i] = (byte) s.style;
            sn.lw[i] = s.lineWidth;
            sn.alpha[i] = (short) s.getAlpha();
            sn.rgb[i] = (s.getColor() == null ? Color.WHITE : s.getColor()).getRGB();
            sn.grad[i] = s.getGradientPaint();
            // copying an outline is one array copy; reading it out point by point waits till later
            // (a stroke moving with the audio reactions is saved where it rests)
            sn.path[i] = savedPath(s);
            sn.carry[i] = s.getCarry();
            sn.brush[i] = s.brush;
            sn.part[i] = s.drawn == null || puppet == null || puppet.part(s.drawn.part) == null ? null : AlcPuppets.onPart(s.drawn);
            sn.blend[i] = (byte) s.blend;
            java.awt.geom.AffineTransform[] m = s.mirror;
            if (m != null) {
                sn.mirror[i] = new java.awt.geom.AffineTransform[m.length];
                for (int k = 0; k < m.length; k++) {
                    sn.mirror[i][k] = new java.awt.geom.AffineTransform(m[k]);
                }
            }
        }
        ByteArrayOutputStream bb = new ByteArrayOutputStream(1 << 16);
        DataOutputStream bo = new DataOutputStream(bb);
        writeBrushes(bo, shapes);
        bo.close();
        sn.brushes = bb.toByteArray();
        sn.drawn = new int[n];
        try {
            sn.drawing = AlcLiving.recording(shapes, sn.drawn);
        } catch (RuntimeException e) {
            System.err.println("Kinseam: the canvas is kept without how it was drawn - " + e);
        }
        return sn;
    }

    /** Squeeze the raw canvas for the file (any thread) */
    private static byte[] gzip(byte[] raw) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(raw.length / 3 + 1024);
        GZIPOutputStream z = new GZIPOutputStream(b, 1 << 16);
        z.write(raw);
        z.close();
        return b.toByteArray();
    }

    /** Version 2: each animated brush's own state, so its strokes keep moving when opened */
    private static void writeBrushes(DataOutputStream out, List<AlcShape> shapes) throws IOException {
        IdentityHashMap<AlcShape, Integer> index = new IdentityHashMap<AlcShape, Integer>();
        for (int i = 0; i < shapes.size(); i++) {
            index.put(shapes.get(i), i);
        }
        List<AlcModule> mods = new ArrayList<AlcModule>();
        AlcPlugins pl = Alchemy.plugins;
        if (pl != null) {
            if (pl.creates != null) {
                mods.addAll(java.util.Arrays.asList(pl.creates));
            }
            if (pl.affects != null) {
                mods.addAll(java.util.Arrays.asList(pl.affects));
            }
        }
        ByteArrayOutputStream blocks = new ByteArrayOutputStream();
        DataOutputStream bo = new DataOutputStream(blocks);
        int count = 0;
        for (AlcModule m : mods) {
            String[] names = AlcKeep.FIELDS.get(m.getClass().getName());
            if (names == null || !m.getLoaded()) {
                continue;
            }
            try {
                AlcKeep.Writer w = new AlcKeep.Writer(m, index);
                for (String n : names) {
                    w.write(AlcKeep.getField(m, n));
                }
                byte[] b = w.bytes();
                bo.writeUTF(m.getClass().getName());
                bo.writeInt(names.length);
                for (String n : names) {
                    bo.writeUTF(n);
                }
                bo.writeInt(b.length);
                bo.write(b);
                count++;
            } catch (Exception e) {
                System.err.println("Kinseam: could not keep " + m.getName() + "'s animation - " + e);
            }
        }
        out.writeInt(count);
        blocks.writeTo(out);
        // music movement
        List<AlcMusic> music = AlcMusic.all();
        out.writeInt(music.size());
        for (AlcMusic mu : music) {
            List<Object[]> st = mu.liveState();
            out.writeUTF(mu.savedAs());
            List<Object[]> keep = new ArrayList<Object[]>();
            for (Object[] e : st) {
                if (index.containsKey(e[0])) {
                    keep.add(e);
                }
            }
            out.writeInt(keep.size());
            for (Object[] e : keep) {
                out.writeInt(index.get(e[0]));
                writePath(out, (GeneralPath) e[1]);
                out.writeFloat((Float) e[4]);
            }
        }
    }

    private static void writePath(DataOutputStream out, GeneralPath path) throws IOException {
        PathIterator it = path.getPathIterator(null);
        out.writeByte(it.getWindingRule());
        ByteArrayOutputStream pb = new ByteArrayOutputStream();
        DataOutputStream po = new DataOutputStream(pb);
        float[] c = new float[6];
        int segs = 0;
        for (; !it.isDone(); it.next()) {
            int type = it.currentSegment(c);
            po.writeByte(type);
            int n = type == PathIterator.SEG_CUBICTO ? 6 : type == PathIterator.SEG_QUADTO ? 4 : type == PathIterator.SEG_CLOSE ? 0 : 2;
            for (int k = 0; k < n; k++) {
                po.writeFloat(c[k]);
            }
            segs++;
        }
        po.flush();
        out.writeInt(segs);
        pb.writeTo(out);
    }

    private static GeneralPath readPath(DataInputStream in) throws IOException {
        int wind = in.readByte();
        int segs = in.readInt();
        GeneralPath path = new GeneralPath(wind < 0 ? GeneralPath.WIND_NON_ZERO : wind, Math.max(8, segs));
        for (int k = 0; k < segs; k++) {
            switch (in.readByte()) {
                case PathIterator.SEG_MOVETO:
                    path.moveTo(in.readFloat(), in.readFloat());
                    break;
                case PathIterator.SEG_LINETO:
                    path.lineTo(in.readFloat(), in.readFloat());
                    break;
                case PathIterator.SEG_QUADTO:
                    path.quadTo(in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat());
                    break;
                case PathIterator.SEG_CUBICTO:
                    path.curveTo(in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat());
                    break;
                default:
                    path.closePath();
            }
        }
        return path;
    }

    /** Version 2: give each animated brush its strokes back (Swing thread). Which shapes a brush moves again */
    private static java.util.BitSet readBrushes(DataInputStream in, AlcShape[] byIndex, List<AlcShape> added) throws IOException {
        java.util.BitSet moving = new java.util.BitSet();
        AlcPlugins pl = Alchemy.plugins;
        int count = in.readInt();
        boolean setUp = false;
        for (int b = 0; b < count; b++) {
            String cls = in.readUTF();
            int nf = in.readInt();
            String[] names = new String[nf];
            for (int i = 0; i < nf; i++) {
                names[i] = in.readUTF();
            }
            byte[] data = new byte[in.readInt()];
            in.readFully(data);
            AlcModule m = find(pl, cls);
            if (m == null) {
                continue;
            }
            try {
                if (!m.getLoaded()) {
                    m.setLoaded(true);
                    m.setup();
                    if (isAffect(pl, m)) {
                        // an affect that is off: its strokes move again, its controls stay hidden
                        int ai = java.util.Arrays.asList(pl.affects).indexOf(m);
                        if (Alchemy.toolBar != null && !pl.currentAffects[ai]) {
                            Alchemy.toolBar.removeSubToolBarSection(ai + 1);
                        }
                    } else {
                        setUp = true;
                    }
                }
                AlcKeep.Reader r = new AlcKeep.Reader(data, m, byIndex);
                Object[] values = new Object[nf];
                for (int i = 0; i < nf; i++) {
                    values[i] = r.read();
                }
                for (int i = 0; i < nf; i++) {
                    AlcKeep.putField(m, names[i], values[i]);
                }
                if (!isAffect(pl, m)) {
                    moving.or(r.found);
                }
            } catch (Throwable t) {
                System.err.println("Kinseam: " + cls + " strokes come back still - " + t);
            }
        }
        if (setUp && pl != null && Alchemy.toolBar != null) {
            // setting a brush up shows its controls: put the chosen brush's back
            int cur = pl.currentCreate;
            pl.setCurrentCreate(cur);
        }
        List<AlcMusic> music = AlcMusic.all();
        int nm = in.readInt();
        for (int k = 0; k < nm; k++) {
            String cls = in.readUTF();
            int n = in.readInt();
            AlcMusic target = null;
            for (AlcMusic mu : music) {
                if (mu.savedAs().equals(cls)) {
                    target = mu;
                }
            }
            if (target == null && AlcPlugins.isRetiredClass(cls)) {
                // a stroke of one of Alchemy's old brushes goes on moving with the music
                target = AlcMusic.retired();
            }
            for (int i = 0; i < n; i++) {
                int idx = in.readInt();
                GeneralPath base = readPath(in);
                float seed = in.readFloat();
                if (target != null && idx >= 0 && idx < byIndex.length && byIndex[idx] != null) {
                    target.restoreLive(byIndex[idx], base, seed);
                    moving.set(idx);
                }
            }
        }
        return moving;
    }

    private static AlcModule find(AlcPlugins pl, String cls) {
        if (pl == null) {
            return null;
        }
        for (AlcModule[] list : new AlcModule[][]{pl.creates, pl.affects}) {
            if (list != null) {
                for (AlcModule m : list) {
                    if (m.getClass().getName().equals(cls)) {
                        return m;
                    }
                }
            }
        }
        return null;
    }

    private static boolean isAffect(AlcPlugins pl, AlcModule m) {
        return pl.affects != null && java.util.Arrays.asList(pl.affects).contains(m);
    }

    /**
     * Open a canvas file: its strokes are added on top of what is on the canvas now.
     * @return  the number of strokes added
     */
    public static int open(File f) throws IOException {
        DataInputStream in = new DataInputStream(new GZIPInputStream(new BufferedInputStream(new FileInputStream(f))));
        try {
            if (in.readInt() != MAGIC) {
                throw new IOException("not a Kinseam canvas file");
            }
            int version = in.readInt();
            if (version > VERSION) {
                throw new IOException("made by a newer Kinseam");
            }
            in.readInt(); // background colour when saved (kept for later use)
            int n = in.readInt();
            List<AlcShape> added = new ArrayList<AlcShape>(n);
            AlcShape[] byIndex = new AlcShape[n];
            List<List<AlcShape>> strokes = new ArrayList<List<AlcShape>>();
            java.util.HashMap<Integer, List<AlcShape>> byStroke = new java.util.HashMap<Integer, List<AlcShape>>();
            for (int i = 0; i < n; i++) {
                int stroke = in.readInt();
                int style = in.readByte();
                float lw = in.readFloat();
                int alpha = in.readShort();
                Color col = new Color(in.readInt(), true);
                GradientPaint g = null;
                if (in.readBoolean()) {
                    float x1 = in.readFloat(), y1 = in.readFloat(), x2 = in.readFloat(), y2 = in.readFloat();
                    Color c1 = new Color(in.readInt(), true), c2 = new Color(in.readInt(), true);
                    g = new GradientPaint(x1, y1, c1, x2, y2, c2, in.readBoolean());
                }
                int wind = in.readByte();
                if (wind < 0) {
                    continue;
                }
                int segs = in.readInt();
                GeneralPath path = new GeneralPath(GeneralPath.WIND_NON_ZERO, Math.max(8, segs));
                for (int k = 0; k < segs; k++) {
                    int type = in.readByte();
                    switch (type) {
                        case PathIterator.SEG_MOVETO:
                            path.moveTo(in.readFloat(), in.readFloat());
                            break;
                        case PathIterator.SEG_LINETO:
                            path.lineTo(in.readFloat(), in.readFloat());
                            break;
                        case PathIterator.SEG_QUADTO:
                            path.quadTo(in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat());
                            break;
                        case PathIterator.SEG_CUBICTO:
                            path.curveTo(in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat());
                            break;
                        default:
                            path.closePath();
                    }
                }
                AlcShape s = new AlcShape(path, new Color(col.getRed(), col.getGreen(), col.getBlue()), alpha, style, lw);
                s.getPath().setWindingRule(wind);
                if (g != null) {
                    s.setGradientPaint(g);
                }
                if (col.getAlpha() != alpha) {
                    s.setAlphaColor(col);   // brushes that fade the colour itself (Storm Clouds' rims)
                }
                s.mirrorChecked = true;
                s.blend = AlcConstants.BLEND_NORMAL;   // not the toolbar's blend: version 5 says, older files are Normal
                added.add(s);
                byIndex[i] = s;
                List<AlcShape> group = stroke < 0 ? null : byStroke.get(stroke);
                if (group == null) {
                    group = new ArrayList<AlcShape>();
                    strokes.add(group);
                    if (stroke >= 0) {
                        byStroke.put(stroke, group);
                    }
                }
                group.add(s);
            }
            AlcCanvas c = Alchemy.canvas;
            c.shapes.addAll(added);
            // music movement: no brush adopts the strokes put back, except those that were moving
            for (AlcMusic mu : AlcMusic.all()) {
                mu.keepOut(added);
            }
            java.util.BitSet moving = new java.util.BitSet();
            if (version >= 2) {
                moving = readBrushes(in, byIndex, added);
            }
            if (version >= 3) {
                int nm = in.readInt();
                double[] mx = new double[6];
                for (int k = 0; k < nm; k++) {
                    int idx = in.readInt();
                    int cnt = in.readInt();
                    java.awt.geom.AffineTransform[] m = new java.awt.geom.AffineTransform[cnt];
                    for (int j = 0; j < cnt; j++) {
                        for (int q = 0; q < 6; q++) {
                            mx[q] = in.readDouble();
                        }
                        m[j] = new java.awt.geom.AffineTransform(mx);
                    }
                    if (idx >= 0 && idx < byIndex.length && byIndex[idx] != null) {
                        byIndex[idx].setMirror(m);
                    }
                }
            }
            if (version >= 4) {
                for (int i = 0; i < n; i++) {
                    String b = in.readUTF();
                    if (byIndex[i] != null && b.length() > 0) {
                        byIndex[i].brush = b;
                    }
                }
            }
            if (version >= 5) {
                for (int i = 0; i < n; i++) {
                    int bl = in.readByte();
                    if (byIndex[i] != null && bl > 0 && bl < AlcBlend.KEYS.length) {
                        byIndex[i].blend = bl;
                    }
                }
            }
            if (version >= 6) {
                readCarries(in, byIndex);
            }
            if (version >= 7) {
                byte[] t = new byte[in.readInt()];
                in.readFully(t);
                for (int i = 0; i < n; i++) {
                    String part = in.readUTF();
                    if (part.length() > 0 && byIndex[i] != null) {
                        byIndex[i].drawn = AlcPuppets.standing(part, byIndex[i].getPath());
                    }
                }
                AlcPuppet q = AlcPuppet.read(new String(t, "UTF-8"));
                if (q.hasParts()) {
                    AlcPuppets.get().bringIn(q, f.getName());
                }
            }
            AlcLayerLimit.get().restored(strokes);
            try {
                wake(in, byIndex, moving, strokes, f.getName());
            } catch (Exception e) {
                System.err.println("Kinseam: some strokes come back still - " + e);
            }
            c.redraw(true);
            c.requestRedraw();
            lastSavedSignature = signature();
            return strokes.size();
        } finally {
            in.close();
        }
    }

    /**
     * What follows the canvas in the file: how its strokes were drawn. Those no brush moves by itself are drawn again
     * by a copy of their brush, out of sight, and take the place of the saved shapes once they look like them.
     */
    private static void wake(DataInputStream in, AlcShape[] byIndex, java.util.BitSet moving, List<List<AlcShape>> groups, String name)
            throws IOException {
        int mark;
        try {
            mark = in.readInt();
        } catch (java.io.EOFException e) {
            return;   // saved before this was kept
        }
        if (mark != LIVING) {
            return;
        }
        byte[] t = new byte[in.readInt()];
        in.readFully(t);
        int[] drawn = new int[byIndex.length];
        for (int i = 0; i < drawn.length; i++) {
            drawn[i] = in.readInt();
        }
        AlcLiving.get().wake(AlcLivingDrawing.read(new String(t, "UTF-8")), byIndex, drawn, moving, groups, name);
    }

    //////////////////////////////////////////////////////////////
    // MENU ACTIONS
    //////////////////////////////////////////////////////////////
    static void saveAs() {
        if (Alchemy.canvas.shapes.isEmpty()) {
            AlcNote.say("The canvas is empty - nothing to save");
            return;
        }
        FOLDER.mkdirs();
        javax.swing.JFileChooser fc = new javax.swing.JFileChooser(FOLDER);
        fc.setDialogTitle("Save canvas");
        fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("Kinseam canvas (*.kcanvas)", "kcanvas"));
        fc.setSelectedFile(new File(FOLDER, "Canvas " + new java.text.SimpleDateFormat("yyyy-MM-dd HH-mm").format(new java.util.Date()) + ".kcanvas"));
        if (fc.showSaveDialog(Alchemy.window) != javax.swing.JFileChooser.APPROVE_OPTION) {
            return;
        }
        File f = fc.getSelectedFile();
        if (!f.getName().toLowerCase().endsWith(".kcanvas")) {
            f = new File(f.getPath() + ".kcanvas");
        }
        try {
            save(f);
        } catch (Exception e) {
            if (AlcProblem.offerAnother("Could not save the canvas", f, e)) {
                saveAs();
            }
        }
    }

    static void openFile() {
        FOLDER.mkdirs();
        javax.swing.JFileChooser fc = new javax.swing.JFileChooser(FOLDER);
        fc.setDialogTitle("Open canvas (adds its strokes to the canvas)");
        fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("Kinseam canvas (*.kcanvas)", "kcanvas"));
        if (fc.showOpenDialog(Alchemy.window) != javax.swing.JFileChooser.APPROVE_OPTION) {
            return;
        }
        try {
            open(fc.getSelectedFile());
        } catch (Exception e) {
            if (AlcProblem.offerAnother("Could not open the canvas", fc.getSelectedFile(), e)) {
                openFile();
            }
        }
    }
}
