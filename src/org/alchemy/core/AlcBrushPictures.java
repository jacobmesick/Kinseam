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
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashMap;
import java.util.Map;

/**
 * Pictures of the artist's Brush Lab brushes, for the brush list: the brush drawn along the same
 * sine-wave stroke as the built-in brushes' pictures, on the dark background, in the colours and the
 * palette strip as they are then. Kept in
 * Brushes/Pictures as "Name.png" and "Name [Variation].png". A brush gets one the first time it is
 * saved; after that only when asked (Update picture in the Brush Lab), so a quick tweak during a
 * show never stops to draw one.
 */
public final class AlcBrushPictures {

    /** the picture's size (twice the list's, for sharp screens) */
    static final int W = 240, H = 80;
    static final Color BG = new Color(0x0F1613), INK = new Color(232, 226, 212), INK2 = new Color(0xE0, 0xB0, 0x50);
    private static final Map<String, Object[]> CACHE = new HashMap<String, Object[]>();

    /** told when new pictures are made (the brush list repaints) */
    static Runnable onMade;

    private AlcBrushPictures() {
    }

    static File folder() {
        return new File(AlcRecipes.folder(), "Pictures");
    }

    /** a brush's picture file ("" or null: its Base) */
    static File file(String brush, String variation) {
        String n = AlcRecipes.safe(brush);
        return new File(folder(), variation == null || variation.length() == 0 ? n + ".png" : n + " [" + variation + "].png");
    }

    static boolean has(String brush, String variation) {
        return file(brush, variation).isFile();
    }

    /** the picture, or null (read once, again when the file changes) */
    public static BufferedImage get(String brush, String variation) {
        return get(file(brush, variation));
    }

    private static BufferedImage get(File f) {
        String k = f.getPath();
        long t = f.isFile() ? f.lastModified() : -1;
        Object[] c = CACHE.get(k);
        if (c != null && ((Long) c[0]) == t) {
            return (BufferedImage) c[1];
        }
        BufferedImage im = null;
        if (t >= 0) {
            try {
                im = javax.imageio.ImageIO.read(f);
            } catch (Exception ex) {
                im = null;
            }
        }
        CACHE.put(k, new Object[]{t, im});
        return im;
    }

    /** a variation was renamed: its picture follows */
    static void renamed(String brush, String from, String to) {
        File a = file(brush, from), b = file(brush, to);
        if (a.isFile()) {
            b.delete();
            a.renameTo(b);
        }
    }

    /** a variation was deleted (variation null: the whole brush) - its pictures go too */
    static void deleted(String brush, String variation) {
        if (variation != null) {
            file(brush, variation).delete();
            return;
        }
        file(brush, "").delete();
        String n = AlcRecipes.safe(brush) + " [";
        File[] all = folder().listFiles();
        for (File f : all == null ? new File[0] : all) {
            if (f.getName().startsWith(n) && f.getName().endsWith("].png")) {
                f.delete();
            }
        }
    }

    /** First save: a brush with no picture gets one (later, on the Swing thread) */
    static void firstSave(final String brush) {
        if (has(brush, "") || java.awt.GraphicsEnvironment.isHeadless()) {
            return;
        }
        javax.swing.SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                if (!has(brush, "")) {
                    make(brush, false);
                }
            }
        });
    }

    /**
     * Draw the saved brush's pictures: its Base and (all true) each of its variations.
     * Swing thread. Returns how many were made (0 if the brush or the Brush Lab isn't there).
     */
    public static int make(String brush, boolean all) {
        AlcRecipe r = AlcRecipes.get(brush);
        AlcModule lab = lab();
        if (r == null || lab == null) {
            return 0;
        }
        int n = 0;
        if (write(lab, r.resolve(""), file(brush, ""))) {
            n++;
        }
        if (all) {
            for (AlcRecipe.Variation v : r.variations) {
                if (write(lab, r.resolve(v.name), file(brush, v.name))) {
                    n++;
                }
            }
        }
        if (n > 0 && onMade != null) {
            onMade.run();
        }
        return n;
    }

    /** the running Brush Lab module, or null */
    static AlcModule lab() {
        AlcModule[] c = Alchemy.plugins == null ? null : Alchemy.plugins.creates;
        for (AlcModule m : c == null ? new AlcModule[0] : c) {
            if (m != null && m.getClass().getSimpleName().equals("BrushLab")) {
                return m;
            }
        }
        return null;
    }

    private static boolean write(AlcModule lab, AlcRecipe r, File f) {
        BufferedImage im = render(lab, r);
        return im != null && save(im, f);
    }

    private static boolean save(BufferedImage im, File f) {
        try {
            File d = f.getParentFile();
            if (!d.isDirectory() && !d.mkdirs()) {
                return false;
            }
            File tmp = new File(d, f.getName() + ".tmp");
            javax.imageio.ImageIO.write(im, "png", tmp);
            f.delete();
            return tmp.renameTo(f);
        } catch (Exception ex) {
            System.err.println("Kinseam: couldn't keep the picture " + f + " - " + ex);
            return false;
        }
    }

    /** a built-in brush's picture file (drawn once, kept) */
    static File builtInFile(AlcModule m) {
        return new File(new File(folder(), "Built-in"), m.getClass().getSimpleName() + ".png");
    }

    /** a built-in brush's picture if it has been drawn, or null */
    static BufferedImage builtIn(AlcModule m) {
        File f = builtInFile(m);
        return f.isFile() ? get(f) : null;
    }

    /** draw a built-in brush's picture if it has none yet (Swing thread); true if there is one now */
    static boolean drawBuiltIn(AlcModule m) {
        if (builtInFile(m).isFile()) {
            return true;
        }
        if (!AlcPreviewSandbox.canPreview(m) || m.getClass().getSimpleName().equals("BrushLab")) {
            return false;
        }
        BufferedImage im = render(m, null);
        return im != null && inked(im) && save(im, builtInFile(m));
    }

    /** does the picture show anything (a brush that only draws over time may leave it empty) */
    static boolean inked(BufferedImage im) {
        int n = 0;
        for (int y = 0; y < im.getHeight(); y += 2) {
            for (int x = 0; x < im.getWidth(); x += 2) {
                int c = im.getRGB(x, y);
                if (Math.max(Math.max((c >> 16) & 255, (c >> 8) & 255), c & 255) > 70) {
                    n++;
                }
            }
        }
        return n > 20;
    }

    /** a colour, solid; or another when it would be lost on the dark background */
    private static Color seen(Color c, Color other) {
        return c == null || Math.max(c.getRed(), Math.max(c.getGreen(), c.getBlue())) < 70 ? other : new Color(c.getRed(), c.getGreen(), c.getBlue());
    }

    /** The recipe drawn by a private copy of the Brush Lab along the sample stroke (r null: the brush as it is), or null */
    static BufferedImage render(AlcModule lab, AlcRecipe r) {
        AlcPreviewSandbox box = null;
        AlcRecipe before = AlcRecipes.sandboxRecipe;
        try {
            box = AlcPreviewSandbox.create(lab, W, H);
            if (r != null) {
                plain(box.module);
            }
            AlcCanvas mine = r == null ? null : Alchemy.canvas;   // (the built-in brushes' pictures all have the same ink)
            box.canvas.setColor(mine == null ? INK : seen(mine.getColor(), INK));
            box.canvas.setSecondColor(mine == null ? INK2 : seen(mine.getSecondColor(), INK2));
            if (mine != null && mine.swatch != null) {
                box.canvas.swatch = new java.util.ArrayList<Color>(mine.swatch);
            }
            box.canvas.setAlpha(255);
            AlcRecipes.sandboxRecipe = r;
            int steps = 90;
            for (int k = 0; k <= steps; k++) {
                float t = k / (float) steps;
                float x = W * (0.08f + 0.84f * t), y = H * (0.5f - 0.28f * (float) Math.sin(t * Math.PI * 2));
                box.pen(k == 0 ? MouseEvent.MOUSE_PRESSED : MouseEvent.MOUSE_DRAGGED, x, y, 0.8f);
            }
            box.pen(MouseEvent.MOUSE_RELEASED, W * 0.92f, H * 0.5f, 0.8f);
            BufferedImage im = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = im.createGraphics();
            g.setColor(BG);
            g.fillRect(0, 0, W, H);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            AlcBrushPanel.paintShapes(g, box.canvas.shapes);
            AlcBrushPanel.paintShapes(g, box.canvas.affectShapes);
            AlcBrushPanel.paintShapes(g, box.canvas.createShapes);
            g.dispose();
            return im;
        } catch (Throwable t) {
            System.err.println("Kinseam: couldn't draw a picture of " + r.name + " - " + t);
            return null;
        } finally {
            AlcRecipes.sandboxRecipe = before;
            AlcTwoColour.sandboxSecond = null;
            if (box != null) {
                box.dispose();
            }
        }
    }

    /** the copy draws the brush as saved: Size 100% (or the brush's own), no pins moved by hand */
    static void plain(AlcModule m) {
        for (Class<?> c = m.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                java.lang.reflect.Field f = c.getDeclaredField("sizePct");
                f.setAccessible(true);
                f.setInt(m, 100);
            } catch (Exception ex) {
                // not this class
            }
            try {
                java.lang.reflect.Field f = c.getDeclaredField("pinLive");
                f.setAccessible(true);
                ((Map<?, ?>) f.get(m)).clear();
            } catch (Exception ex) {
                // not this class
            }
        }
    }
}
