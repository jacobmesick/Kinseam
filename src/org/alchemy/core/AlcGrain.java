/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Brush Lab grain
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.TexturePaint;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * Grain for Brush Lab layers: a small greyscale picture that repeats, pinned to the canvas.
 * Light parts show the layer's colour, dark parts let the background through. Each colour
 * (and opacity) is one tinted tile, drawn as the shape's paint; tiles are cached, with
 * colours and opacity rounded so Live wires reuse them instead of making one per frame.
 */
public final class AlcGrain {

    /** a grain's size in pixels at Grain size 100 */
    public static final int T = 256;
    static final int MAX_TILES = 96;
    private static final String[] EXTS = {".png", ".jpg", ".jpeg", ".gif", ".bmp"};

    /** grey pictures by name (null when missing or not a picture) */
    private static final Map<String, float[]> GREYS = new HashMap<String, float[]>();
    /** tinted pictures, least recently used first (lock for both maps) */
    private static final LinkedHashMap<String, BufferedImage> TILES = new LinkedHashMap<String, BufferedImage>(128, 0.75f, true) {

        @Override
        protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> e) {
            return size() > MAX_TILES;
        }
    };
    /** paints (a picture at a grain size), least recently used first */
    private static final LinkedHashMap<String, TexturePaint> PAINTS = new LinkedHashMap<String, TexturePaint>(256, 0.75f, true) {

        @Override
        protected boolean removeEldestEntry(Map.Entry<String, TexturePaint> e) {
            return size() > MAX_TILES * 2;
        }
    };

    private AlcGrain() {
    }

    /** The grain folder (textures/grain), made if missing */
    public static File folder() {
        File f = new File(System.getProperty("kinseam.grainDir", "textures" + File.separator + "grain"));
        if (!f.exists()) {
            f.mkdirs();
        }
        return f;
    }

    /** Texture Fill's folder: its pictures can be grain too (as fill/name) */
    static File fillFolder() {
        return new File(System.getProperty("kinseam.fillDir", "textures" + File.separator + "fill"));
    }

    /** The grains to choose from: the grain folder's pictures, then Texture Fill's as fill/name */
    public static List<String> names() {
        List<String> out = pictures(folder(), "");
        out.addAll(pictures(fillFolder(), "fill/"));
        return out;
    }

    private static List<String> pictures(File dir, String prefix) {
        List<String> out = new ArrayList<String>();
        File[] fs = dir.listFiles();
        if (fs != null) {
            for (File f : fs) {
                if (f.isFile() && !f.getName().startsWith(".") && picture(f.getName())) {
                    out.add(prefix + f.getName());
                }
            }
        }
        Collections.sort(out, String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    private static boolean picture(String name) {
        String n = name.toLowerCase(java.util.Locale.ROOT);
        for (String e : EXTS) {
            if (n.endsWith(e)) {
                return true;
            }
        }
        return false;
    }

    /** The file for a name, or null if it would leave the folders */
    static File file(String name) {
        if (name == null || name.length() == 0 || name.contains("..") || name.contains("\\") || name.startsWith("/")) {
            return null;
        }
        if (name.startsWith("fill/")) {
            String rest = name.substring(5);
            return rest.contains("/") ? null : new File(fillFolder(), rest);
        }
        return name.contains("/") ? null : new File(folder(), name);
    }

    /** Kinseam living SVG: a drawing brings a grain this computer doesn't have */
    static void lend(String name, float[] grey) {
        File f = file(name);
        if (f != null && !f.exists() && grey.length == T * T) {
            synchronized (GREYS) {
                GREYS.put(f.getAbsolutePath() + "|0", grey);
            }
        }
    }

    /** A grain as 256 x 256 grey values 0..1 (cached), or null if missing or not a picture */
    public static float[] grey(String name) {
        File f = file(name);
        if (f == null) {
            return null;
        }
        String key = f.getAbsolutePath() + "|" + f.lastModified();
        synchronized (GREYS) {
            if (GREYS.containsKey(key)) {
                return GREYS.get(key);
            }
        }
        float[] g = null;
        try {
            BufferedImage src = f.isFile() ? ImageIO.read(f) : null;
            if (src != null && src.getWidth() > 0 && src.getHeight() > 0) {
                // the middle square, scaled to 256
                int s = Math.min(src.getWidth(), src.getHeight());
                int x0 = (src.getWidth() - s) / 2;
                int y0 = (src.getHeight() - s) / 2;
                BufferedImage img = new BufferedImage(T, T, BufferedImage.TYPE_INT_RGB);
                Graphics2D gr = img.createGraphics();
                gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                gr.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                gr.drawImage(src, 0, 0, T, T, x0, y0, x0 + s, y0 + s, null);
                gr.dispose();
                int[] px = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
                g = new float[T * T];
                for (int i = 0; i < g.length; i++) {
                    int n = px[i];
                    g[i] = ((n >> 16 & 0xFF) * 77 + (n >> 8 & 0xFF) * 150 + (n & 0xFF) * 29) / (256f * 255f);
                }
            }
        } catch (Exception e) {
            g = null;   // not a picture: plain colour
        }
        synchronized (GREYS) {
            GREYS.put(key, g);
        }
        return g;
    }

    /**
     * The grain tinted with a colour: each pixel the colour, its opacity alpha x (1 - strength x
     * (1 - grey)). Pinned to the canvas, repeating every 256 x grainPct / 100 px. The same
     * (rounded) settings give the same paint. Null if there is no such grain.
     */
    public static TexturePaint paint(String name, Color c, int alpha, float strength, float grainPct) {
        return paint(name, c, alpha, strength, grainPct, 0, 0);
    }

    /**
     * The same, slid by ox, oy px (Grain X / Grain Y): the texture moves inside the shape, the picture is
     * the same one. Offsets are whole pixels, taken within one tile, so a tile further is the same paint.
     */
    public static TexturePaint paint(String name, Color c, int alpha, float strength, float grainPct, float ox, float oy) {
        if (name == null || name.length() == 0 || c == null) {
            return null;
        }
        // rounded so Live wires and the fog reuse a few pictures: 17 opacities (full stays full),
        // 32 levels a colour channel, 21 strengths; grain size only moves the anchor
        int r = Math.min(255, Math.round(c.getRed() / 8f) * 8);
        int gc = Math.min(255, Math.round(c.getGreen() / 8f) * 8);
        int b = Math.min(255, Math.round(c.getBlue() / 8f) * 8);
        int a = Math.min(255, Math.round(Math.max(0, Math.min(255, alpha)) / 16f) * 16);
        int st = Math.round(Math.max(0, Math.min(1, strength)) * 20);
        int gp = Math.round(Math.max(10, Math.min(400, grainPct)));
        String picKey = name + "|" + r + "," + gc + "," + b + "|" + a + "|" + st;
        float size = T * gp / 100f;
        int tile0 = Math.max(1, Math.round(size));
        int dx = wrap(ox, tile0), dy = wrap(oy, tile0);
        String key = picKey + "|" + gp + (dx != 0 || dy != 0 ? "|" + dx + "," + dy : "");
        synchronized (TILES) {
            TexturePaint p = PAINTS.get(key);
            if (p != null) {
                return p;
            }
        }
        BufferedImage tile;
        synchronized (TILES) {
            tile = TILES.get(picKey);
        }
        if (tile == null) {
            float[] g = grey(name);
            if (g == null) {
                return null;
            }
            tile = new BufferedImage(T, T, BufferedImage.TYPE_INT_ARGB);
            // filled through setRGB, not the raster's own array: an image whose array was taken can't be
            // cached by the screen pipelines (XRender throws on it as a texture)
            int[] px = new int[T * T];
            float sf = st / 20f;
            int rgb = (r << 16) | (gc << 8) | b;
            for (int i = 0; i < px.length; i++) {
                int pa = Math.round(a * (1 - sf * (1 - g[i])));
                px[i] = (Math.max(0, Math.min(255, pa)) << 24) | rgb;
            }
            tile.setRGB(0, 0, T, T, px, 0, T);
            synchronized (TILES) {
                TILES.put(picKey, tile);
            }
        }
        TexturePaint p = new TexturePaint(tile, new Rectangle2D.Float(dx, dy, size, size));
        synchronized (TILES) {
            PAINTS.put(key, p);
        }
        return p;
    }

    /** An offset in whole pixels within one tile (-tile < result < tile, the sign kept); NaN reads as 0 */
    private static int wrap(float o, int tile) {
        if (!(Math.abs(o) < 1e7f)) {
            return 0;
        }
        return Math.round(o) % tile;
    }

    /** How many tinted pictures are cached */
    public static int cached() {
        synchronized (TILES) {
            return TILES.size();
        }
    }

    /** Ask for pictures and copy them into the grain folder; the ones added */
    public static File[] add(Component parent) {
        File[] fs = AlcFolders.pick("Add Grain Textures", "grainTextures", folder(), "Images (PNG, JPG)",
                new String[] {"png", "jpg", "jpeg", "gif", "bmp"}, true, parent);
        if (fs != null && fs.length > 0) {
            AlcFolders.copyInto(fs, folder());
        }
        return fs;
    }
}
