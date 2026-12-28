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
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.image.BufferedImage;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Kinseam: fast dots. Brushes made of many small dots (Particle Burst, Glitter,
 * Christmas Lights, Stipple) hand their dots to the shape with
 * {@link AlcShape#setDots}. Instead of filling thousands of tiny anti-aliased
 * polygons every frame, each dot is drawn once into a small picture (a sprite)
 * per colour, size and eighth-of-a-pixel position, and from then on simply stamped.
 * The sprites are drawn with the very same outline the brush uses, so the result
 * looks the same; the path is still kept for export, affects and undo.
 */
public final class AlcDotSprites {

    /** Dot outlines. Each matches the outline the brushes draw themselves. */
    public static final byte POLY = 0;      // polygon disc: 6 sides under r 2, 8 under 5, else 12 (Particle Burst)
    public static final byte ELLIPSE = 1;   // true circle (Stipple)
    public static final byte STAR = 2;      // four-point star with a pinched waist (Glitter)
    public static final byte SPECK = 3;     // eight-sided speck (Glitter)
    public static final byte POLY16 = 4;    // 16-sided polygon disc (Christmas Lights)
    private static final int KINDS = 5;

    /** Sizes and positions are rounded to an eighth of a pixel */
    private static final int SUB = 8;
    /** Larger dots are filled as paths: few of them, and big sprites cost memory */
    static final float MAX_R = 40f;
    private static final int RQ = (int) (MAX_R * SUB) + 1;
    /** Colour sets kept before the cache is emptied (brushes that recolour every frame) */
    private static final int MAX_SETS = 384;

    /** On unless Kinseam is started with -Dkinseam.noDotSprites=true (to compare) */
    public static volatile boolean enabled = !Boolean.getBoolean("kinseam.noDotSprites");

    private static final ConcurrentHashMap<Long, BufferedImage[]> cache = new ConcurrentHashMap<Long, BufferedImage[]>();

    private AlcDotSprites() {
    }

    /** The outline of one dot, in the same coordinates the brush would use */
    public static void outline(GeneralPath p, byte kind, float x, float y, float r) {
        switch (kind) {
            case POLY: {
                int sides = r < 2 ? 6 : r < 5 ? 8 : 12;
                polygon(p, x, y, r, sides);
                break;
            }
            case POLY16:
                polygon(p, x, y, r, 16);
                break;
            case ELLIPSE:
                p.append(new Ellipse2D.Float(x - r, y - r, r * 2, r * 2), false);
                break;
            case STAR: {
                float w = r * 0.18f;
                p.moveTo(x, y - r);
                p.lineTo(x + w, y - w);
                p.lineTo(x + r, y);
                p.lineTo(x + w, y + w);
                p.lineTo(x, y + r);
                p.lineTo(x - w, y + w);
                p.lineTo(x - r, y);
                p.lineTo(x - w, y - w);
                p.closePath();
                break;
            }
            default: {
                p.moveTo(x, y - r);
                p.lineTo(x + r * 0.7f, y - r * 0.7f);
                p.lineTo(x + r, y);
                p.lineTo(x + r * 0.7f, y + r * 0.7f);
                p.lineTo(x, y + r);
                p.lineTo(x - r * 0.7f, y + r * 0.7f);
                p.lineTo(x - r, y);
                p.lineTo(x - r * 0.7f, y - r * 0.7f);
                p.closePath();
            }
        }
    }

    private static final float[][] COS = new float[17][], SIN = new float[17][];

    static {
        for (int sides : new int[]{6, 8, 12, 16}) {
            COS[sides] = new float[sides];
            SIN[sides] = new float[sides];
            for (int k = 0; k < sides; k++) {
                double a = k * Math.PI * 2 / sides;
                COS[sides][k] = (float) Math.cos(a);
                SIN[sides][k] = (float) Math.sin(a);
            }
        }
    }

    private static void polygon(GeneralPath p, float x, float y, float r, int sides) {
        float[] c = COS[sides], s = SIN[sides];
        p.moveTo(x + r, y);
        for (int k = 1; k < sides; k++) {
            p.lineTo(x + r * c[k], y + r * s[k]);
        }
        p.closePath();
    }

    /**
     * Stamp a shape's dots. Returns false when they can't be stamped exactly
     * (gradient, rotated/scaled drawing, no smoothing...) - then the caller fills the path.
     */
    /** Dots stamped so far (for the performance readout) */
    public static volatile long stamped, refused;

    static boolean draw(Graphics2D g, AlcShape s) {
        boolean ok = draw0(g, s);
        if (ok) {
            stamped++;
        } else {
            refused++;
        }
        return ok;
    }

    private static boolean draw0(Graphics2D g, AlcShape s) {
        AlcShape.Dots d = s.dots;
        if (!enabled || d == null || d.path != s.path() || d.n == 0 || s.getGradientPaint() != null) {
            return false;
        }
        if (g.getRenderingHint(RenderingHints.KEY_ANTIALIASING) != RenderingHints.VALUE_ANTIALIAS_ON) {
            return false;
        }
        AffineTransform t = g.getTransform();
        int type = t.getType();
        // dev: a uniform scale (live resolution below 100%) - stamp in device pixels instead
        AffineTransform dev = null;
        if (type == AffineTransform.TYPE_IDENTITY || type == AffineTransform.TYPE_TRANSLATION) {
            // whole-pixel offsets only, so a stamped dot lands exactly where the filled one would
            if (t.getTranslateX() != Math.rint(t.getTranslateX()) || t.getTranslateY() != Math.rint(t.getTranslateY())) {
                dev = t;
            }
        } else if ((type & ~(AffineTransform.TYPE_TRANSLATION | AffineTransform.TYPE_UNIFORM_SCALE)) == 0
                && t.getScaleX() > 0 && Math.abs(t.getScaleX() - t.getScaleY()) < 1e-9) {
            dev = t;
        } else {
            return false;
        }
        int alpha = s.drawAlpha();   // Kinseam Motion: the stroke's alpha, faded by any fog
        // Kinseam Motion: dots are stamped where any carry puts them
        AffineTransform carry = s.getCarry();
        // translucent dots that may overlap must keep the path's "overlaps merge" look
        // (fog only dims an opaque stroke: its dots may still be stamped)
        if (s.alpha < 255 && d.mayOverlap) {
            return false;
        }
        if (alpha <= 0) {
            return true;
        }
        int rgb = s.color.getRGB() & 0xFFFFFF;
        Composite saved = null;
        if (alpha < 255) {
            saved = g.getComposite();
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha / 255f));
        }
        if (dev != null) {
            g.setTransform(new AffineTransform());
        }
        try {
            AffineTransform main = dev;
            if (carry != null) {
                main = dev != null ? new AffineTransform(dev) : new AffineTransform();
                main.concatenate(carry);
            }
            if (!stamp(g, rgb, d, main)) {
                // a turned star: draw the carried outline instead
                Composite c = g.getComposite();
                if (saved != null) {
                    g.setComposite(saved);
                }
                g.setPaint(s.getPaint());
                AffineTransform saved2 = g.getTransform();
                g.setTransform(t);
                g.fill(s.drawPath());
                g.setTransform(saved2);
                g.setComposite(c);
            }
            AffineTransform[] m = s.mirror;
            if (m != null) {
                for (AffineTransform mt0 : m) {
                    AffineTransform mt = mt0;
                    if (dev != null || carry != null) {
                        mt = dev != null ? new AffineTransform(dev) : new AffineTransform();
                        mt.concatenate(mt0);
                        if (carry != null) {
                            mt.concatenate(carry);
                        }
                    }
                    if (!stamp(g, rgb, d, mt)) {
                        // a turned star: draw this copy as a path, exactly as before
                        Composite c = g.getComposite();
                        if (saved != null) {
                            g.setComposite(saved);
                        }
                        g.setPaint(s.getPaint());
                        AffineTransform saved2 = g.getTransform();
                        g.setTransform(t);
                        g.transform(mt0);
                        g.fill(s.drawPath());
                        g.setTransform(saved2);
                        g.setComposite(c);
                    }
                }
            }
        } finally {
            if (saved != null) {
                g.setComposite(saved);
            }
            if (dev != null) {
                g.setTransform(t);
            }
        }
        return true;
    }

    private static boolean stamp(Graphics2D g, int rgb, AlcShape.Dots d, AffineTransform m) {
        float scale = 1;
        if (m != null) {
            int mt = m.getType();
            boolean round = (mt & (AffineTransform.TYPE_GENERAL_SCALE | AffineTransform.TYPE_GENERAL_TRANSFORM)) == 0;
            if (!round) {
                return false;
            }
            boolean turned = (mt & (AffineTransform.TYPE_GENERAL_ROTATION | AffineTransform.TYPE_QUADRANT_ROTATION | AffineTransform.TYPE_FLIP)) != 0;
            scale = (float) Math.sqrt(Math.abs(m.getDeterminant()));
            if (turned) {
                // only circles look the same turned or flipped
                for (int i = 0; i < d.n; i++) {
                    if (d.kind[i] != ELLIPSE && d.kind[i] != POLY && d.kind[i] != POLY16) {
                        return false;
                    }
                }
                if (Math.abs(m.getShearX()) > 1e-9 || Math.abs(m.getShearY()) > 1e-9) {
                    // general rotation: polygons would turn, only true circles stay the same
                    for (int i = 0; i < d.n; i++) {
                        if (d.kind[i] != ELLIPSE) {
                            return false;
                        }
                    }
                }
            }
        }
        float[] pt = m != null ? new float[2] : null;
        byte lastKind = -1;
        BufferedImage[] set = null;
        for (int i = 0; i < d.n; i++) {
            float x = d.x[i], y = d.y[i], r = d.r[i] * scale;
            if (m != null) {
                pt[0] = x;
                pt[1] = y;
                m.transform(pt, 0, pt, 0, 1);
                x = pt[0];
                y = pt[1];
            }
            byte kind = d.kind[i];
            if (r > MAX_R) {
                GeneralPath p = new GeneralPath();
                outline(p, kind, x, y, r);
                g.setColor(new java.awt.Color(rgb));
                g.fill(p);
                continue;
            }
            if (kind != lastKind || set == null) {
                set = set(rgb, kind);
                lastKind = kind;
            }
            int rq = Math.round(r * SUB);
            if (rq <= 0) {
                continue;
            }
            int fx = (int) Math.floor(x), fy = (int) Math.floor(y);
            int sx = Math.min(SUB - 1, (int) ((x - fx) * SUB + 0.5f)), sy = Math.min(SUB - 1, (int) ((y - fy) * SUB + 0.5f));
            // rounding up past the pixel edge moves to the next pixel
            if ((x - fx) * SUB + 0.5f >= SUB) {
                fx++;
                sx = 0;
            }
            if ((y - fy) * SUB + 0.5f >= SUB) {
                fy++;
                sy = 0;
            }
            int idx = (rq * SUB + sx) * SUB + sy;
            BufferedImage img = set[idx];
            if (img == null) {
                img = render(rgb, kind, rq / (float) SUB, sx / (float) SUB, sy / (float) SUB);
                set[idx] = img;
            }
            int pad = pad(rq / (float) SUB);
            g.drawImage(img, fx - pad, fy - pad, null);
        }
        return true;
    }

    private static int pad(float r) {
        return (int) Math.ceil(r) + 2;
    }

    private static BufferedImage[] set(int rgb, byte kind) {
        long key = ((long) rgb << 8) | kind;
        BufferedImage[] set = cache.get(key);
        if (set == null) {
            if (cache.size() >= MAX_SETS) {
                cache.clear();
            }
            set = new BufferedImage[RQ * SUB * SUB];
            BufferedImage[] had = cache.putIfAbsent(key, set);
            if (had != null) {
                set = had;
            }
        }
        return set;
    }

    private static BufferedImage render(int rgb, byte kind, float r, float ox, float oy) {
        int pad = pad(r);
        int size = pad * 2 + 1;
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new java.awt.Color(rgb));
        GeneralPath p = new GeneralPath();
        outline(p, kind, pad + ox, pad + oy, r);
        g.fill(p);
        g.dispose();
        return img;
    }
}
