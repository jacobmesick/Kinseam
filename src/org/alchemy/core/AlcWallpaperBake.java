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
import java.awt.Paint;
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import javax.swing.SwingUtilities;

/**
 * Kinseam wallpaper: how a living SVG moves, written down. The drawing is opened by the real brushes on a clock of its
 * own, once in silence and once dancing to AlcWallpaperSong, and every shape's outline and colour is written down frame
 * by frame. AlcWallpaperPack learns from the two how each shape answers what it hears. No brush, setting, pen point or
 * sound is in the result.
 * Runs in a Kinseam of its own without a window (-Dkinseam.helper=true), started by AlcWallpaper: drawing.svg out seconds
 * frames-a-second key (0 silence, 1 the song)
 */
public final class AlcWallpaperBake {

    static final int RATE = 44100, STEP = 60;
    static final String[] KEYS = {"quiet", "song"};
    static final double WARM = 2, SETTLE = 5;   // s before the drawing opens; s from there to the first frame kept

    /** one shape in one frame */
    static final class Look {
        String ops;
        float[] xy, extra;   // extra: r g b a, line width, then a gradient's x1 y1 x2 y2 and two colours
        int blend, fill, order;
        double[] mirror = {};   // Mirror's copies: six numbers each
    }

    /** a moment of everything, before the drawing opens, so that Kinseam's gain has settled the same way in both runs */
    private static float chord(long i) {
        double t = i / (double) RATE, v = 0;
        for (double[] f : new double[][]{{62, .5}, {90, .25}, {440, .16}, {700, .16}, {1150, .16}, {5200, .16}, {8300, .16}, {11000, .16}}) {
            v += f[1] * Math.sin(2 * Math.PI * f[0] * t);
        }
        return (float) (v * .6);
    }

    /** the training song, or for the checks another one: -Dkinseam.wallpaperSong=a file of big-endian floats */
    private static float[] song() throws Exception {
        String other = System.getProperty("kinseam.wallpaperSong");
        if (other == null) {
            return AlcWallpaperSong.make();
        }
        byte[] b = java.nio.file.Files.readAllBytes(new File(other).toPath());
        float[] v = new float[b.length / 4];
        java.nio.ByteBuffer.wrap(b).asFloatBuffer().get(v);
        return v;
    }

    static void reseed() {
        try {
            Class<?> h = Class.forName("java.lang.Math$RandomNumberGeneratorHolder");
            java.lang.reflect.Field f = h.getDeclaredField("randomNumberGenerator");
            f.setAccessible(true);
            ((Random) f.get(null)).setSeed(42);
        } catch (Exception e) {
            System.err.println("chance not repeatable: " + e);
        }
    }

    static boolean onPart(AlcShape s) {
        return s.drawn != null && s.drawn.part != null && s.getCarry() != null;
    }

    static Look look(AlcShape s, int order) {
        Look l = new Look();
        l.order = order;
        GeneralPath p = onPart(s) ? s.getPath() : s.drawPath();
        StringBuilder ops = new StringBuilder();
        float[] c = new float[6];
        float[] xy = new float[256];
        int n = 0;
        if (p != null) {
            for (PathIterator it = p.getPathIterator(null); !it.isDone(); it.next()) {
                int k = it.currentSegment(c), m = k == PathIterator.SEG_CLOSE ? 0 : k == PathIterator.SEG_QUADTO ? 4 : k == PathIterator.SEG_CUBICTO ? 6 : 2;
                ops.append("MLQCZ".charAt(k));
                if (n + m > xy.length) {
                    xy = java.util.Arrays.copyOf(xy, xy.length * 2);
                }
                System.arraycopy(c, 0, xy, n, m);
                n += m;
            }
        }
        l.ops = ops.toString() + (p != null && p.getWindingRule() == PathIterator.WIND_EVEN_ODD ? "E" : "");
        l.xy = java.util.Arrays.copyOf(xy, n);
        l.blend = s.getBlend();
        AffineTransform[] mir = s.getMirror();
        if (mir != null) {
            l.mirror = new double[mir.length * 6];
            for (int i = 0; i < mir.length; i++) {
                double[] m = new double[6];
                mir[i].getMatrix(m);
                System.arraycopy(m, 0, l.mirror, i * 6, 6);
            }
        }
        l.fill = s.getStyle() == AlcConstants.STYLE_FILL ? 1 : 0;
        float a = s.isHidden() ? 0 : s.drawAlpha() / 255f;
        Color col = s.getColor() == null ? Color.BLACK : s.getColor();
        Paint pt = s.getPaint();
        List<Float> x = new ArrayList<Float>();
        float ca = pt instanceof Color ? ((Color) pt).getAlpha() / 255f : a;
        if (pt instanceof Color) {
            col = (Color) pt;
        }
        for (float f : new float[]{col.getRed(), col.getGreen(), col.getBlue(), s.isHidden() ? 0 : ca * 255, s.drawWidth()}) {
            x.add(f);
        }
        if (pt instanceof GradientPaint) {
            GradientPaint g = onPart(s) && s.getGradientPaint() != null ? s.getGradientPaint() : (GradientPaint) pt;
            for (double d : new double[]{g.getPoint1().getX(), g.getPoint1().getY(), g.getPoint2().getX(), g.getPoint2().getY()}) {
                x.add((float) d);
            }
            for (Color q : new Color[]{g.getColor1(), g.getColor2()}) {
                x.add((float) q.getRed());
                x.add((float) q.getGreen());
                x.add((float) q.getBlue());
                x.add((float) q.getAlpha());
            }
            l.fill |= g.isCyclic() ? 2 : 0;
        }
        l.extra = new float[x.size()];
        for (int i = 0; i < l.extra.length; i++) {
            l.extra[i] = x.get(i);
        }
        return l;
    }

    static void str(DataOutputStream o, String s) throws Exception {
        byte[] b = s.getBytes("UTF-8");
        o.writeInt(b.length);
        o.write(b);
    }

    public static void main(String[] a) {
        try {
            bake(a);
        } catch (Throwable t) {
            t.printStackTrace();
            Runtime.getRuntime().halt(1);   // never left running where nobody can see it
        }
    }

    private static void bake(String[] a) throws Exception {
        final File in = new File(a[0]);
        double secs = a.length > 2 ? Double.parseDouble(a[2]) : 8;
        final int one = Integer.parseInt(a[4]);
        int fps = Integer.parseInt(a[3]);   // each key in a run of its own: the clock only ever goes on
        float[] song = one == 0 ? new float[0] : song();
        final AlcLivingDrawing d = AlcLiving.read(in);
        if (d == null) {
            System.err.println("That SVG holds only the picture: save it from Kinseam 2026.12.21.55 or newer.");
            Runtime.getRuntime().halt(2);
        }
        Alchemy.main(new String[0]);
        Thread.sleep(1000);
        SwingUtilities.invokeAndWait(new Runnable() {
            public void run() {
                Alchemy.canvas.setSize(d.w, d.h);
            }
        });
        AlcAudio.get().pauseForRender();
        AlcFrameClock.get().setRendering(true);
        final long base = 2000000000000L;
        int frames = (int) Math.round(secs * fps);
        DataOutputStream o = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(a[1])));
        o.writeInt(d.w); o.writeInt(d.h); o.writeInt(d.background); o.writeInt(fps); o.writeInt(frames); o.writeInt(1);
        final java.io.PrintWriter parts = new java.io.PrintWriter(a[1] + ".parts");
        for (int key = one; key <= one; key++) {
            float[] buf = new float[RATE / STEP];
            final Map<AlcShape, Integer> ids = new IdentityHashMap<AlcShape, Integer>();
            final Map<Object, Integer> strokeNo = new IdentityHashMap<Object, Integer>();
            final Map<Integer, Integer> count = new HashMap<Integer, Integer>();
            final List<String> names = new ArrayList<String>();
            long n = 0;
            int total = (int) ((WARM + SETTLE + secs) * STEP), kept = 0, every = STEP / fps, first = (int) ((WARM + SETTLE) * STEP);
            for (int f = 0; f < total; f++) {
                double t = f / (double) STEP;
                final long now = base + Math.round(t * 1000);
                AlcTime.setVirtual(now);
                boolean all = t < .8;
                for (int i = 0; i < buf.length; i++, n++) {
                    int at = (f - first) * buf.length + i;
                    buf[i] = all ? chord(n) : at >= 0 && at < song.length ? song[at] : 0;
                }
                AlcAudio.get().process(buf, buf.length, now);
                final boolean open = f == (int) (WARM * STEP);
                final int since = f - first;
                final boolean keep = f >= first && (f - first) % every == 0 && kept < frames;
                final List<Look> looks = new ArrayList<Look>();
                final List<Integer> who = new ArrayList<Integer>();
                SwingUtilities.invokeAndWait(new Runnable() {
                    public void run() {
                        if (open) {
                            reseed();
                            Alchemy.canvas.clear();
                            ids.clear();
                            strokeNo.clear();
                            count.clear();
                            names.clear();
                            AlcLiving.get().play(d, true, in.getName());
                        }
                        AlcFrameClock.get().renderTick();
                        int k = 0;
                        java.util.Set<String> told = new java.util.HashSet<String>();
                        for (AlcShape s : Alchemy.canvas.shapes) {
                            if (since >= 0 && onPart(s) && told.add(s.drawn.part)) {
                                double[] m = new double[6];
                                s.getCarry().getMatrix(m);
                                parts.printf(java.util.Locale.ROOT, "%d %s %.6f %.6f %.6f %.6f %.4f %.4f%n", since, s.drawn.part, m[0], m[1], m[2], m[3], m[4], m[5]);
                            }
                        }
                        for (List<AlcShape> l : new List[]{Alchemy.canvas.shapes, Alchemy.canvas.affectShapes, Alchemy.canvas.createShapes}) {
                            for (AlcShape s : l) {
                                Integer id = ids.get(s);
                                if (id == null) {
                                    Object w = s.drawn == null ? "x" : s.drawn;
                                    if (!strokeNo.containsKey(w)) {
                                        strokeNo.put(w, strokeNo.size());
                                    }
                                    int sn = strokeNo.get(w), c = count.containsKey(sn) ? count.get(sn) : 0;
                                    count.put(sn, c + 1);
                                    id = names.size();
                                    ids.put(s, id);
                                    names.add(sn + ":" + c + ":" + (s.brush == null ? "" : s.brush) + ":" + s.getShading() + ":" + (s.getGrain() == null ? "" : "grain") + ":" + (s.drawn == null || s.drawn.part == null ? "" : s.drawn.part));
                                }
                                if (keep) {
                                    looks.add(look(s, k));
                                    who.add(id);
                                }
                                k++;
                            }
                        }
                    }
                });
                if (keep) {
                    kept++;
                    o.writeInt(looks.size());
                    for (int i = 0; i < looks.size(); i++) {
                        Look l = looks.get(i);
                        str(o, names.get(who.get(i)));
                        str(o, l.ops);
                        o.writeInt(l.blend); o.writeInt(l.fill); o.writeInt(l.order);
                        o.writeInt(l.mirror.length);
                        for (double v : l.mirror) { o.writeFloat((float) v); }
                        o.writeInt(l.extra.length);
                        for (float v : l.extra) { o.writeFloat(v); }
                        o.writeInt(l.xy.length);
                        for (float v : l.xy) { o.writeFloat(v); }
                    }
                }
            }
            System.out.printf("%s: %d shapes, level %.2f bass %.2f high %.2f%n", KEYS[key], names.size(), AlcAudio.get().getLevel(), AlcAudio.get().getBass(), AlcAudio.get().getHigh());
        }
        parts.close();
        o.close();
        System.out.println("done");
        System.out.flush();
        Runtime.getRuntime().halt(0);   // nothing of this Kinseam is kept: no settings, no canvas
    }
}
