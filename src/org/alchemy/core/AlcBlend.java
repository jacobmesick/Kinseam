/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.AlphaComposite;
import java.awt.Composite;
import java.awt.CompositeContext;
import java.awt.RenderingHints;
import java.awt.image.ColorModel;
import java.awt.image.DirectColorModel;
import java.awt.image.Raster;
import java.awt.image.WritableRaster;

/**
 * Kinseam: blend modes - how a stroke mixes with what is under it.
 *
 * Each stroke keeps the mode it was drawn with (AlcShape.blend). Normal is plain source-over and
 * never comes here. The others are separable blends (W3C Compositing and Blending), worked with
 * the backdrop's alpha so a stroke on a see-through canvas (Spout with transparency) shows as
 * itself: mixed = (1 - ab) * Cs + ab * B(Cb, Cs), then source-over with the stroke's alpha.
 * Add is not separable: it is true plus on premultiplied colour, clamped (CSS "plus-lighter"),
 * the same as the graphics card's ONE, ONE.
 */
public final class AlcBlend implements Composite, AlcConstants {

    public static final String[] KEYS = {"normal", "add", "screen", "multiply", "lighten", "darken", "difference"};
    public static final String[] NAMES = {"Normal", "Add", "Screen", "Multiply", "Lighten", "Darken", "Difference"};
    /** One line each, for tooltips and the manual */
    public static final String[] TIPS = {
        "Lays the stroke over what is under it",
        "Adds light: overlaps glow brighter (best on black)",
        "Brightens like two projectors on one wall (best on black)",
        "Darkens like inks on paper (best on light colours)",
        "Keeps whichever is lighter",
        "Keeps whichever is darker",
        "Subtracts: overlaps turn to opposite colours"};

    private static final AlcBlend[] ALL = new AlcBlend[KEYS.length];

    static {
        for (int i = 1; i < ALL.length; i++) {
            ALL[i] = new AlcBlend(i);
        }
    }

    private final int mode;

    private AlcBlend(int mode) {
        this.mode = mode;
    }

    /** A mode by its key ("screen"), case ignored; -1 if unknown */
    public static int byKey(String key) {
        if (key != null) {
            for (int i = 0; i < KEYS.length; i++) {
                if (KEYS[i].equalsIgnoreCase(key.trim()) || NAMES[i].equalsIgnoreCase(key.trim())) {
                    return i;
                }
            }
        }
        return -1;
    }

    /** The Java2D composite for a mode: plain source-over for Normal */
    public static Composite composite(int blend) {
        return blend > 0 && blend < ALL.length ? ALL[blend] : AlphaComposite.SrcOver;
    }

    /** CSS mix-blend-mode names, for SVG export (Add is CSS's plus-lighter) */
    public static final String[] CSS = {"normal", "plus-lighter", "screen", "multiply", "lighten", "darken", "difference"};
    /** PDF blend mode names (PDF has no Add: Screen is the nearest) */
    public static final String[] PDF = {"Normal", "Screen", "Screen", "Multiply", "Lighten", "Darken", "Difference"};

    /** This composite's mode */
    public int getMode() {
        return mode;
    }

    /**
     * A note for when a mode costs something with the graphics card drawing, or null.
     * cardOn: the card draws the canvas; effectsOn: its screen effects are on; blackBack: the
     * background colour is black.
     */
    public static String cardNote(int blend, boolean cardOn, boolean effectsOn, boolean blackBack) {
        if (!cardOn || blend <= BLEND_NORMAL || blend >= KEYS.length) {
            return null;
        }
        String n = NAMES[blend];
        if (!onCard(blend) || (effectsOn && blend == BLEND_MULTIPLY)) {
            return n + " is drawn by the processor: slower" + (effectsOn
                    ? ", and screen effects pause while a " + n + " stroke is on the canvas" : "");
        }
        if (effectsOn && !blackBack) {
            return "With effects on, " + n + " strokes mix with each other but not with the background colour";
        }
        return null;
    }

    /** Can the graphics card's blend unit do this mode exactly? */
    public static boolean onCard(int blend) {
        return blend >= BLEND_NORMAL && blend <= BLEND_MULTIPLY;
    }

    /** One channel's blend, 0..1 */
    private static float b(int mode, float cb, float cs) {
        switch (mode) {
            case BLEND_ADD:
                return Math.min(1f, cb + cs);
            case BLEND_SCREEN:
                return cb + cs - cb * cs;
            case BLEND_MULTIPLY:
                return cb * cs;
            case BLEND_LIGHTEN:
                return Math.max(cb, cs);
            case BLEND_DARKEN:
                return Math.min(cb, cs);
            case BLEND_DIFFERENCE:
                return Math.abs(cb - cs);
            default:
                return cs;
        }
    }

    /** A source pixel over a backdrop pixel, both ARGB (not premultiplied); the result likewise */
    public static int blendPixel(int mode, int src, int dst) {
        int sa = src >>> 24;
        if (sa == 0) {
            return dst;
        }
        float as = sa / 255f, ab = (dst >>> 24) / 255f;
        if (mode == BLEND_ADD) {
            // true plus on premultiplied colour, clamped: what the graphics card (ONE, ONE) and
            // CSS plus-lighter do, so Add looks the same however the frame is drawn
            float ap = Math.min(1f, as + ab);
            int o = Math.round(ap * 255) << 24;
            for (int sh = 16; sh >= 0; sh -= 8) {
                float cp = Math.min(1f, as * (((src >> sh) & 0xff) / 255f) + ab * (((dst >> sh) & 0xff) / 255f));
                o |= Math.max(0, Math.min(255, Math.round(cp / ap * 255))) << sh;
            }
            return o;
        }
        float ao = as + ab * (1 - as);
        int out = Math.round(ao * 255) << 24;
        for (int sh = 16; sh >= 0; sh -= 8) {
            float cs = ((src >> sh) & 0xff) / 255f, cb = ((dst >> sh) & 0xff) / 255f;
            float mixed = (1 - ab) * cs + ab * b(mode, cb, cs);
            float co = as * mixed + (1 - as) * ab * cb;
            int c = Math.round(co / ao * 255);
            out |= Math.max(0, Math.min(255, c)) << sh;
        }
        return out;
    }

    public CompositeContext createContext(ColorModel srcCM, ColorModel dstCM, RenderingHints hints) {
        return new Context(mode, srcCM, dstCM);
    }

    private static final class Context implements CompositeContext {

        private final int mode;
        private final ColorModel srcCM, dstCM;
        private final boolean fastSrc, fastDst;

        Context(int mode, ColorModel srcCM, ColorModel dstCM) {
            this.mode = mode;
            this.srcCM = srcCM;
            this.dstCM = dstCM;
            fastSrc = plain(srcCM);
            fastDst = plain(dstCM);
        }

        /** 32-bit ARGB or RGB in the usual order: pixels can be read as ints directly */
        private static boolean plain(ColorModel cm) {
            if (!(cm instanceof DirectColorModel) || cm.getTransferType() != java.awt.image.DataBuffer.TYPE_INT) {
                return false;
            }
            DirectColorModel d = (DirectColorModel) cm;
            return d.getRedMask() == 0xff0000 && d.getGreenMask() == 0xff00 && d.getBlueMask() == 0xff
                    && (d.getAlphaMask() == 0xff000000 || d.getAlphaMask() == 0);
        }

        private static int toArgb(int p, ColorModel cm) {
            if (!cm.hasAlpha()) {
                return p | 0xff000000;
            }
            if (cm.isAlphaPremultiplied()) {
                int a = p >>> 24;
                if (a == 0) {
                    return 0;
                }
                if (a < 255) {
                    int r = Math.min(255, (((p >> 16) & 0xff) * 255 + a / 2) / a);
                    int g = Math.min(255, (((p >> 8) & 0xff) * 255 + a / 2) / a);
                    int b = Math.min(255, ((p & 0xff) * 255 + a / 2) / a);
                    return (a << 24) | (r << 16) | (g << 8) | b;
                }
            }
            return p;
        }

        private static int fromArgb(int p, ColorModel cm) {
            if (!cm.hasAlpha()) {
                return p & 0xffffff;
            }
            if (cm.isAlphaPremultiplied()) {
                int a = p >>> 24;
                if (a < 255) {
                    int r = (((p >> 16) & 0xff) * a + 127) / 255;
                    int g = (((p >> 8) & 0xff) * a + 127) / 255;
                    int b = ((p & 0xff) * a + 127) / 255;
                    return (a << 24) | (r << 16) | (g << 8) | b;
                }
            }
            return p;
        }

        public void compose(Raster src, Raster dstIn, WritableRaster dstOut) {
            int w = Math.min(src.getWidth(), dstIn.getWidth()), h = Math.min(src.getHeight(), dstIn.getHeight());
            int[] s = new int[w], d = new int[w];
            Object sp = null, dp = null;
            for (int y = 0; y < h; y++) {
                if (fastSrc) {
                    src.getDataElements(src.getMinX(), src.getMinY() + y, w, 1, s);
                } else {
                    for (int x = 0; x < w; x++) {
                        sp = src.getDataElements(src.getMinX() + x, src.getMinY() + y, sp);
                        s[x] = srcCM.getRGB(sp);
                    }
                }
                if (fastDst) {
                    dstIn.getDataElements(dstIn.getMinX(), dstIn.getMinY() + y, w, 1, d);
                } else {
                    for (int x = 0; x < w; x++) {
                        dp = dstIn.getDataElements(dstIn.getMinX() + x, dstIn.getMinY() + y, dp);
                        d[x] = dstCM.getRGB(dp);
                    }
                }
                for (int x = 0; x < w; x++) {
                    int sv = fastSrc ? toArgb(s[x], srcCM) : s[x];
                    int dv = fastDst ? toArgb(d[x], dstCM) : d[x];
                    int o = blendPixel(mode, sv, dv);
                    d[x] = fastDst ? fromArgb(o, dstCM) : o;
                }
                if (fastDst) {
                    dstOut.setDataElements(dstOut.getMinX(), dstOut.getMinY() + y, w, 1, d);
                } else {
                    for (int x = 0; x < w; x++) {
                        dp = dstCM.getDataElements(d[x], dp);
                        dstOut.setDataElements(dstOut.getMinX() + x, dstOut.getMinY() + y, dp);
                    }
                }
            }
        }

        public void dispose() {
        }
    }
}
