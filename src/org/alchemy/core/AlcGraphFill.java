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
import java.awt.TexturePaint;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
import org.alchemy.core.AlcGraphParts.At;

/**
 * Kinseam: what the Texture Fill brush is painted with, as a node: a layer's marks show two pictures at once. One says how
 * solid the paint is, the other blends two colours. They bounce, jump, flash and slide with the music.
 *
 * What is painted is a tile that repeats. Strokes that would paint the same tile in a frame share it; where each one's
 * tile lies is its own.
 */
final class AlcGraphFill extends AlcGraphNodes.Col {

    static final String[] FROM = {"my two", "my first", "own"};
    private static final int T = AlcFillTexture.T;
    /** the biggest tile made; bigger ones are drawn from it scaled up */
    private static final int LARGEST = 1536;

    private String holesName, tonesName;
    private AlcFillTexture holes, tones;
    private long kicks = Long.MIN_VALUE, hops;
    private float kickEnv, toX, toY, atX, atY, bounce = 1, envelope, slideX, slideY, shiver;
    private int slidKey = Integer.MIN_VALUE, inkN;
    private float cx, cy;
    private String key = "";
    /** the tiles its layers show, and what they were asked to be */
    private final Map<String, Tile> shown = new HashMap<String, Tile>();

    // what the tile is like
    private int size, holesRepeat, tonesRepeat;
    private float tileSize;

    @Override
    void begin(AlcGraph g, AlcGraph.Node n) {
        holesName = g.choice(n, "holes");
        tonesName = g.choice(n, "tones");
        live = true;
        plain = true;
    }

    /** its first colour, for whatever can't show a picture */
    @Override
    Color calc(At p) {
        return set("from").index(p) == 2 ? set("c1").colour(p) : run.ink.c1;
    }

    private Color second() {
        int from = set("from").index(run.mid);
        return from == 0 ? run.ink.c2 : from == 1 ? run.ink.c1 : set("c2").colour(run.mid);
    }

    private float share(String key) {
        return set(key).at(run.mid) / 100;
    }

    private float hop(float by) {
        return (AlcGraphParts.chance(run.ink.seed, hops++) * 2 - 1) * by;
    }

    @Override
    void advance() {
        super.advance();
        if (step(Math.min(0.1f, (float) run.dt / 1000))) {
            own = stamp = run.change();
            run.grew = true;
        }
    }

    private boolean step(float dt) {
        count();
        long k = run.music.hits("Kick random");
        boolean kick = kicks != Long.MIN_VALUE && k != kicks;
        kicks = k;
        kickEnv = kick ? 1 : kickEnv * (float) Math.exp(-dt / 0.14);
        float react = share("react"), drive = (1.5f * Math.min(1, run.music.bass()) + 1.2f * kickEnv) / 2.7f;
        envelope = hundredth(react * Math.min(1, Math.max(kickEnv, drive * 0.7f)));
        float wasBounce = bounce, wasX = atX, wasY = atY;
        bounce = 1 + hundredth(share("bounce") * 0.6f * react * drive);
        float far = T * share("size") * 0.5f * share("jump");
        if (kick && far > 0) {
            toX = hop(far);
            toY = hop(far);
        }
        float f = Math.min(1, dt * 18);
        atX = Math.abs(toX - atX) < 0.2f ? toX : atX + (toX - atX) * f;
        atY = Math.abs(toY - atY) < 0.2f ? toY : atY + (toY - atY) * f;
        slide();
        float[] wave = share("shiver") > 0 ? run.music.wave() : null;
        shiver = wave == null || wave.length == 0 ? 0 : Math.round(wave[wave.length - 1] * (0.4f + run.music.level()) * 80 * share("shiver") * 4) / 4f;
        holes = AlcFillTexture.named(holesName);
        tones = AlcFillTexture.named(tonesName);
        if (inkN != run.ink.n) {
            middle();
        }
        String was = key;
        key = key();
        boolean lost = false;
        for (Map.Entry<String, Tile> e : shown.entrySet()) {
            lost |= !e.getValue().mine(e.getKey());
        }
        if (!key.equals(was) || lost) {
            shown.clear();
            return true;
        }
        return bounce != wasBounce || atX != wasX || atY != wasY;
    }

    private static float hundredth(float f) {
        return Math.round(f * 100) / 100f;
    }

    /** the middle of the line's bounds: it bounces from there */
    private void middle() {
        AlcGraphParts.Ink k = run.ink;
        float x0 = k.xs[0], x1 = x0, y0 = k.ys[0], y1 = y0;
        for (int i = 1; i < k.n; i++) {
            x0 = Math.min(x0, k.xs[i]);
            x1 = Math.max(x1, k.xs[i]);
            y0 = Math.min(y0, k.ys[i]);
            y1 = Math.max(y1, k.ys[i]);
        }
        cx = (x0 + x1) / 2;
        cy = (y0 + y1) / 2;
        inkN = k.n;
    }

    /** How far the colours have slid, by speed: strokes with the same Drift are in the same place, so they can share a tile */
    private static final Map<Integer, double[]> SLID = new HashMap<Integer, double[]>();

    private void slide() {
        int drift = Math.round(share("drift") * 100);
        synchronized (SLID) {
            double[] s = SLID.get(drift);
            if (s == null) {
                if (SLID.size() > 300) {
                    SLID.clear();
                }
                s = new double[]{slideX, run.now};   // the speed was turned: on from where it was
                SLID.put(drift, s);
            } else if (drift != slidKey && slidKey != Integer.MIN_VALUE && run.now > s[1] + 1000) {
                s[0] = slideX;   // nobody has gone at this speed for a while
                s[1] = run.now;
            }
            slidKey = drift;
            double dt = run.now - s[1];
            if (dt != 0) {
                s[0] += dt > 0 ? Math.min(100, dt) / 1000 * drift * 0.6 : 0;
                s[1] = run.now;
            }
            slideX = Math.round(s[0] * 4) / 4f;
        }
        slideY = Math.round(slideX * 0.37f * 4) / 4f;
    }

    /** A tile holds so many repeats of the larger picture and so many of the smaller, so that both can have a size of their own */
    private void tiling() {
        float a = T * Math.max(0.05f, share("size")), b = T * Math.max(0.05f, share("tonesize")), big = Math.max(a, b), r = big / Math.min(a, b);
        int q = 1, p = Math.max(1, Math.round(r));
        float off = Math.abs(p - r) / r;
        for (int i = 2; i <= 4; i++) {
            int m = Math.max(1, Math.round(r * i));
            float e = Math.abs((float) m / i - r) / r;
            if (e < off - 0.01f) {
                off = e;
                q = i;
                p = m;
            }
        }
        tileSize = q * big;
        holesRepeat = a >= b ? q : p;
        tonesRepeat = a >= b ? p : q;
        size = Math.max(64, Math.min(LARGEST, Math.round(tileSize)));
    }

    /** everything the tile's pixels depend on */
    private String key() {
        tiling();
        return size + " " + holesRepeat + " " + tonesRepeat + " " + System.identityHashCode(holes) + " " + System.identityHashCode(tones) + " " + set("solid").index(run.mid) + set("second").index(run.mid)
                + " " + calc(run.mid).getRGB() + " " + second().getRGB() + " " + envelope + " " + slideX + " " + shiver + " " + hundredth(share("strength")) + " " + hundredth(share("glow")) + " " + hundredth(share("highlight"))
                + " " + hundredth(share("darken"));
    }

    // ---------------------------------------------------------------- the tiles

    /** One tile, and whose turn it was last used in */
    private static final class Tile {

        String key;
        final BufferedImage img;
        long used;
        boolean ready;

        Tile(int size) {
            img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        }

        /** still needed as it is, by a stroke that shows it */
        boolean mine(String k) {
            synchronized (TILES) {
                if (!k.equals(key)) {
                    return false;
                }
                used = frame;
                return true;
            }
        }
    }

    private static final List<Tile> TILES = new ArrayList<Tile>();
    /** how many frames there have been, and when the last one was; a tile nobody used for some frames is painted over, or let go */
    private static long frame, frameAt = Long.MIN_VALUE;
    private static final int REST = 4, SPARE = 90;

    /** a frame of the music, not a point under the pen: several of those come between two frames, and the canvas still shows the tiles */
    private void count() {
        synchronized (TILES) {
            if (run.dt > 0 && run.now != frameAt) {
                frameAt = run.now;
                frame++;
            }
        }
    }

    private Tile tile(String k) {
        Tile t = null;
        synchronized (TILES) {
            Tile free = null;
            for (int i = TILES.size() - 1; i >= 0; i--) {
                Tile o = TILES.get(i);
                if (k.equals(o.key)) {
                    t = o;
                } else if (o.used < frame - REST && o.img.getWidth() == size) {
                    free = o;
                } else if (o.used < frame - SPARE) {
                    TILES.remove(i);
                }
            }
            if (t == null) {
                t = free != null ? free : new Tile(size);
                if (free == null) {
                    TILES.add(t);
                }
                t.key = k;
                t.ready = false;
            }
            t.used = frame;
        }
        synchronized (t) {
            if (!t.ready) {
                draw(t.img);
                t.ready = true;
            }
        }
        return t;
    }

    /** for a layer: its paint, slid by dx, dy */
    TexturePaint paint(int alpha, float dx, float dy) {
        alpha = Math.min(255, Math.round(alpha / 5f) * 5);
        solid = alpha;
        Tile tile = tile(key + " " + alpha);
        shown.put(key + " " + alpha, tile);
        float w = tileSize * bounce, x = cx + atX - w / 2, y = cy + atY - w / 2;
        if (bounce == 1) {   // whole pixels: the tile's land on the screen's
            x = Math.round(x);
            y = Math.round(y);
        }
        return new TexturePaint(tile.img, new Rectangle2D.Float(x + dx, y + dy, w, w));
    }

    private int solid = 255;

    /** Freeze: a shape keeps the tile as it is now, a copy that nobody paints over */
    static void keep(AlcShape s) {
        if (s == null || !(s.getTexturePaint() instanceof TexturePaint)) {
            return;
        }
        TexturePaint p = (TexturePaint) s.getTexturePaint();
        BufferedImage from = p.getImage(), to = new BufferedImage(from.getWidth(), from.getHeight(), from.getType());
        to.setData(from.getRaster());
        s.setTexturePaint(new TexturePaint(to, p.getAnchorRect()));
    }

    private void draw(BufferedImage img) {
        final int n = size;
        final int[] a = new int[256], rgb = new int[256];
        float dark = share("darken") * (1 - envelope), power = 1 + 2.5f * dark, most = 1 - 0.6f * dark, light = share("highlight") * 0.6f + share("glow") * 1.4f * envelope, strong = share("strength");
        Color c = calc(run.mid), e = second();
        boolean flip = set("second").index(run.mid) == 1, blend = tones != null;
        for (int i = 0; i < 256; i++) {
            double v = 1 - (255 - i) / 255.0 * strong;
            a[i] = (int) Math.round(Math.min(1, Math.pow(v, power) * most) * solid) << 24;
            float t = !blend ? 0 : (flip ? 255 - i : i) / 255f, w = Math.min(1, t * light);
            rgb[i] = mix(mix(c.getRed(), e.getRed(), t), 255, w) << 16 | mix(mix(c.getGreen(), e.getGreen(), t), 255, w) << 8 | mix(mix(c.getBlue(), e.getBlue(), t), 255, w);
        }
        final boolean swap = holes != null && set("solid").index(run.mid) == 1;
        final Axis hx = holes == null ? null : new Axis(n, holesRepeat, 0), tx = tones == null ? null : new Axis(n, tonesRepeat, slideX + shiver), ty = tones == null ? null : new Axis(n, tonesRepeat, slideY + shiver * 0.6f);
        final int[] h = holes == null ? null : holes.levels[hx.level], t = tones == null ? null : tones.levels[tx.level];
        final int[] out = new int[n * n];
        AlcParallel.forEach(n, new IntConsumer() {

            public void accept(int y) {
                for (int x = 0, at = y * n; x < n; x++, at++) {
                    int v = h == null ? 255 : hx.read(h, x, hx, y);
                    out[at] = a[swap ? 255 - v : v] | rgb[t == null ? 0 : tx.read(t, x, ty, y)];
                }
            }
        });
        // (through setDataElements, not the raster's own array: Java2D can't cache a picture whose array was taken)
        img.getRaster().setDataElements(0, 0, n, n, out);
    }

    private static int mix(int a, int b, float f) {
        return Math.round(a + (b - a) * f);
    }

    /** Where each of the tile's pixels, one way, reads a picture that repeats: the copy of the picture that is small enough, the two pixels to either side, and how far between them (0..256) */
    private static final class Axis {

        final int level, size;
        private final int[] a, b, f;

        Axis(int n, int repeats, float off) {
            float step = repeats * (float) T / n;
            int l = 0;
            while (step > 1.5f && T >> (l + 1) >= 4) {
                step /= 2;
                l++;
            }
            level = l;
            size = T >> l;
            a = new int[n];
            b = new int[n];
            f = new int[n];
            for (int i = 0; i < n; i++) {
                float u = (i + 0.5f) * size * repeats / n - 0.5f + off / (1 << l);
                int k = (int) Math.floor(u);
                a[i] = Math.floorMod(k, size);
                b[i] = Math.floorMod(k + 1, size);
                f[i] = Math.round((u - k) * 256);
            }
        }

        int read(int[] from, int x, Axis down, int y) {
            int r0 = down.a[y] * size, r1 = down.b[y] * size, fx = f[x], fy = down.f[y];
            int top = from[r0 + a[x]] * (256 - fx) + from[r0 + b[x]] * fx, low = from[r1 + a[x]] * (256 - fx) + from[r1 + b[x]] * fx;
            return (top * (256 - fy) + low * fy + 32768) >> 16;
        }
    }
}
