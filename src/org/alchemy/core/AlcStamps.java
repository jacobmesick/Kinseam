/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * Stamp shapes for Kinseam brushes, read from the "shapes" folder:
 * every path in a PDF is its own stamp (Alchemy's usual rule) and every SVG
 * file is one stamp (all of its elements together). Stamps are centred on 0,0
 * and scaled so their larger side is 1, ready to be transformed into place.
 * Built-in shapes are used when the folder is empty.
 */
public final class AlcStamps {

    /** The file picked last with Add Shapes (relative to the shapes folder), or null */
    public static volatile String lastPicked;
    /** Stamps of single files, by relative path */
    private static final java.util.Map<String, Object[]> ONE = new java.util.HashMap<String, Object[]>();

    private static List<GeneralPath> cache;
    private static long cacheStamp = -1;
    /** Kinseam: when the folder was last looked at - not on every single stamp */
    private static long lastCheck = 0;

    private AlcStamps() {
    }

    /** Kinseam: read the folder again on the next stamp (after shapes were added) */
    public static synchronized void reload() {
        lastCheck = 0;
        cache = null;
    }

    /** Path of a file relative to the shapes folder ("Bones/Bones-1.pdf"), or null if it isn't in it */
    public static String relative(File f) {
        try {
            String root = new File("shapes").getCanonicalPath() + File.separator;
            String p = f.getCanonicalPath();
            return p.startsWith(root) ? p.substring(root.length()).replace(File.separatorChar, '/') : null;
        } catch (Exception ex) {
            return null;
        }
    }

    /** The PDF and SVG files in the shapes folder, as relative paths, sorted */
    public static List<String> files() {
        List<String> out = new ArrayList<String>();
        File dir = new File("shapes");
        File[] files = dir.exists() ? AlcUtil.listFilesAsArray(dir, null, true) : null;
        if (files != null) {
            for (File f : files) {
                String n = f.getName().toLowerCase();
                if (n.endsWith(".pdf") || n.endsWith(".svg")) {
                    String r = relative(f);
                    if (r != null) {
                        out.add(r);
                    }
                }
            }
        }
        Collections.sort(out, String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    /** The stamps of one file in the shapes folder (all stamps if file is null or empty) */
    public static synchronized List<GeneralPath> get(String file) {
        if (file == null || file.length() == 0) {
            return get();
        }
        File f = new File("shapes", file.replace('/', File.separatorChar));
        Object[] c = ONE.get(file);
        if (c != null && ((Long) c[0]) == f.lastModified()) {
            @SuppressWarnings("unchecked")
            List<GeneralPath> l = (List<GeneralPath>) c[1];
            return l;
        }
        List<GeneralPath> out = new ArrayList<GeneralPath>();
        if (f.isFile()) {
            loadFile(f, out);
        }
        if (out.isEmpty()) {
            return get();   // the file is gone or empty: fall back to all the shapes
        }
        List<GeneralPath> l = Collections.unmodifiableList(out);
        ONE.put(file, new Object[]{f.lastModified(), l});
        return l;
    }

    /** Kinseam living SVG: a drawing brings a shape file this computer doesn't have */
    static synchronized void lend(String file, List<GeneralPath> shapes) {
        if (!shapes.isEmpty() && !new File("shapes", file.replace('/', File.separatorChar)).exists()) {
            ONE.put(file, new Object[]{0L, Collections.unmodifiableList(shapes)});   // (a missing file's time is 0)
        }
    }

    /** All stamps (cached; re-read when the folder changes). */
    public static synchronized List<GeneralPath> get() {
        File dir = new File("shapes");
        long now = AlcTime.ms();
        if (cache != null && now - lastCheck < 2000) {
            return cache;
        }
        lastCheck = now;
        long stamp = folderStamp(dir);
        if (cache == null || stamp != cacheStamp) {
            cache = Collections.unmodifiableList(load(dir));
            cacheStamp = stamp;
        }
        return cache;
    }

    private static long folderStamp(File dir) {
        long s = 17;
        if (!dir.isDirectory()) {
            return s;
        }
        File[] files = AlcUtil.listFilesAsArray(dir, null, true);
        if (files != null) {
            for (File f : files) {
                s = s * 31 + f.lastModified() + f.getName().hashCode();
            }
        }
        return s;
    }

    private static List<GeneralPath> load(File dir) {
        List<GeneralPath> out = new ArrayList<GeneralPath>();
        File[] files = dir.exists() ? AlcUtil.listFilesAsArray(dir, null, true) : null;
        if (files != null) {
            Arrays.sort(files);
            for (File f : files) {
                loadFile(f, out);
            }
        }
        if (out.isEmpty()) {
            out.addAll(builtIn());
        }
        return out;
    }

    private static void loadFile(File f, List<GeneralPath> out) {
        {
            {
                String n = f.getName().toLowerCase();
                try {
                    if (n.endsWith(".pdf")) {
                        Collection<AlcShape> shapes = AlcUtil.getPDFShapes(f, true, 0);
                        if (shapes != null) {
                            for (AlcShape s : shapes) {
                                add(out, new GeneralPath(s.getPath()));
                            }
                        }
                    } else if (n.endsWith(".svg")) {
                        List<GeneralPath> parts = AlcSvg.read(f);
                        if (!parts.isEmpty()) {
                            GeneralPath all = new GeneralPath(GeneralPath.WIND_EVEN_ODD);
                            for (GeneralPath p : parts) {
                                all.append(p, false);
                            }
                            add(out, all);
                        }
                    }
                } catch (Exception ex) {
                    System.out.println("Stamps: skipped " + f.getName() + " - " + ex);
                }
            }
        }
    }

    /** Centre on 0,0 and scale to unit size. Tiny or empty shapes are skipped. */
    private static void add(List<GeneralPath> out, GeneralPath p) {
        Rectangle2D b = p.getBounds2D();
        double size = Math.max(b.getWidth(), b.getHeight());
        if (size < 0.5) {
            return;
        }
        AffineTransform t = new AffineTransform();
        t.scale(1 / size, 1 / size);
        t.translate(-b.getCenterX(), -b.getCenterY());
        p.transform(t);
        out.add(p);
    }

    /** Star, circle, triangle, diamond and a 4-point spark. */
    public static List<GeneralPath> builtIn() {
        List<GeneralPath> l = new ArrayList<GeneralPath>();
        l.add(star(5, 0.5, 0.2));
        l.add(new GeneralPath(new java.awt.geom.Ellipse2D.Double(-0.5, -0.5, 1, 1)));
        l.add(star(3, 0.5, 0.25));
        l.add(star(2, 0.5, 0.3));
        l.add(star(4, 0.5, 0.08));
        return l;
    }

    /** The Brush Lab's shapes, in AlcRecipe.STAMPS order: the built-ins, then bar and square */
    public static List<GeneralPath> labShapes() {
        List<GeneralPath> l = builtIn();
        // bar: thin along the stroke (x), long across it (y) - overlapping bars build a swath
        l.add(new GeneralPath(new java.awt.geom.Rectangle2D.Double(-1 / 6.0, -0.5, 1 / 3.0, 1)));
        l.add(new GeneralPath(new java.awt.geom.Rectangle2D.Double(-0.5, -0.5, 1, 1)));
        return l;
    }

    private static GeneralPath star(int points, double outer, double inner) {
        GeneralPath p = new GeneralPath();
        for (int i = 0; i < points * 2; i++) {
            double r = i % 2 == 0 ? outer : inner;
            double a = -Math.PI / 2 + i * Math.PI / points;
            double x = Math.cos(a) * r, y = Math.sin(a) * r;
            if (i == 0) {
                p.moveTo((float) x, (float) y);
            } else {
                p.lineTo((float) x, (float) y);
            }
        }
        p.closePath();
        return p;
    }
}
