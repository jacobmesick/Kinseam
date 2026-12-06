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
    private static final int VERSION = 1;
    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/canvasstore");
    private static final File DIR = new File(System.getProperty("user.dir", "."));
    public static final File LAST = new File(DIR, "canvas-last.kcanvas");
    public static final File FOLDER = new File(DIR, "Canvases");
    private static javax.swing.Timer autosave;
    private static long lastSavedSignature;

    private AlcCanvasStore() {
    }

    public static boolean isKeepBetweenRestarts() {
        return PREFS.getBoolean("keep", true);
    }

    public static void setKeepBetweenRestarts(boolean on) {
        PREFS.putBoolean("keep", on);
    }

    //////////////////////////////////////////////////////////////
    // START / EXIT
    //////////////////////////////////////////////////////////////
    /** At start up: put back the canvas from last time, then keep it saved while it changes */
    static void startUp() {
        if (isKeepBetweenRestarts() && LAST.isFile()) {
            try {
                int n = open(LAST);
                System.out.println("Kinseam: put back " + n + " strokes from last time");
            } catch (Exception e) {
                System.err.println("Kinseam: could not put back the last canvas - " + e);
            }
        }
        lastSavedSignature = signature();
        autosave = new javax.swing.Timer(30000, new java.awt.event.ActionListener() {

            public void actionPerformed(java.awt.event.ActionEvent e) {
                if (isKeepBetweenRestarts()) {
                    keepNow(false);
                }
            }
        });
        autosave.start();
    }

    /** When Kinseam closes */
    static void exiting() {
        if (isKeepBetweenRestarts()) {
            keepNow(true);
        }
    }

    /** Save canvas-last.kcanvas if the canvas changed (in the background unless waiting) */
    private static void keepNow(boolean wait) {
        long sig = signature();
        if (sig == lastSavedSignature) {
            return;
        }
        lastSavedSignature = sig;
        try {
            final byte[] data = encode();
            Runnable w = new Runnable() {

                public void run() {
                    try {
                        writeFile(LAST, data);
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
        long h = shapes.size();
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
        writeFile(f, encode());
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

    /** The canvas as bytes (Swing thread) */
    private static byte[] encode() throws IOException {
        List<AlcShape> shapes = new ArrayList<AlcShape>(Alchemy.canvas.shapes);
        // which stroke each shape belongs to
        IdentityHashMap<AlcShape, Integer> strokeOf = new IdentityHashMap<AlcShape, Integer>();
        List<List<AlcShape>> strokes = AlcLayerLimit.get().snapshot();
        for (int i = 0; i < strokes.size(); i++) {
            for (AlcShape s : strokes.get(i)) {
                strokeOf.put(s, i);
            }
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(64 * 1024);
        DataOutputStream out = new DataOutputStream(new GZIPOutputStream(bytes));
        out.writeInt(MAGIC);
        out.writeInt(VERSION);
        out.writeInt(Alchemy.canvas.getBackgroundColor().getRGB());
        out.writeInt(shapes.size());
        float[] c = new float[6];
        for (AlcShape s : shapes) {
            Integer st = strokeOf.get(s);
            out.writeInt(st == null ? -1 : st);
            out.writeByte(s.style);
            out.writeFloat(s.lineWidth);
            out.writeShort(s.getAlpha());
            Color col = s.getColor() == null ? Color.WHITE : s.getColor();
            out.writeInt(col.getRGB());
            GradientPaint g = s.getGradientPaint();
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
            GeneralPath path = s.getPath();
            if (path == null) {
                out.writeByte(-1);
                continue;
            }
            PathIterator it = path.getPathIterator(null);
            out.writeByte(it.getWindingRule());
            ByteArrayOutputStream pb = new ByteArrayOutputStream();
            DataOutputStream po = new DataOutputStream(pb);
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
        out.close();
        return bytes.toByteArray();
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
                s.mirrorChecked = true;
                added.add(s);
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
            AlcLayerLimit.get().restored(strokes);
            c.redraw(true);
            c.requestRedraw();
            lastSavedSignature = signature();
            return strokes.size();
        } finally {
            in.close();
        }
    }

    //////////////////////////////////////////////////////////////
    // MENU ACTIONS
    //////////////////////////////////////////////////////////////
    static void saveAs() {
        if (Alchemy.canvas.shapes.isEmpty()) {
            javax.swing.JOptionPane.showMessageDialog(Alchemy.window, "The canvas is empty - nothing to save.");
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
            javax.swing.JOptionPane.showMessageDialog(Alchemy.window, "Could not save the canvas:\n" + e.getMessage());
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
            javax.swing.JOptionPane.showMessageDialog(Alchemy.window, "Could not open the canvas:\n" + e.getMessage());
        }
    }
}
