/*
 * Kinseam test: blend modes - the maths per mode, see-through backdrops, antialiased edges,
 * copies, and Normal drawing exactly as before.
 * Run from the repo root after ./build.sh:
 *   javac -cp dist/Kinseam.jar -d /tmp/bc tools/tests/org/alchemy/core/BlendCheck.java
 *   java -Djava.awt.headless=true -cp /tmp/bc:dist/Kinseam.jar org.alchemy.core.BlendCheck
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

public class BlendCheck implements AlcConstants {

    static int fails;

    static void need(boolean ok, String what) {
        if (!ok) {
            fails++;
        }
        System.out.println((ok ? "ok   " : "FAIL ") + what);
    }

    static boolean near(int a, int b, int tol) {
        for (int s = 0; s < 32; s += 8) {
            if (Math.abs(((a >>> s) & 0xff) - ((b >>> s) & 0xff)) > tol) {
                return false;
            }
        }
        return true;
    }

    static String hex(int c) {
        return String.format("%08X", c);
    }

    static void px(int mode, int src, int dst, int want, String what) {
        int got = AlcBlend.blendPixel(mode, src, dst);
        need(near(got, want, 1), AlcBlend.KEYS[mode] + ": " + what + " = " + hex(got) + " (want " + hex(want) + ")");
    }

    static AlcShape fill(java.awt.Shape sh, Color c, int alpha, int blend) {
        AlcShape s = new AlcShape(new GeneralPath(sh), c, alpha, STYLE_FILL, 1);
        s.setBlend(blend);
        return s;
    }

    static BufferedImage canvas(int argb, int type) {
        BufferedImage img = new BufferedImage(100, 100, type);
        Graphics2D g = img.createGraphics();
        g.setComposite(java.awt.AlphaComposite.Src);
        g.setColor(new Color(argb, true));
        g.fillRect(0, 0, 100, 100);
        g.dispose();
        return img;
    }

    static void draw(BufferedImage img, AlcShape s) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        AlcParallel.drawShape(g, s);
        g.dispose();
    }

    public static void main(String[] a) {
        // names
        need(AlcBlend.KEYS.length == 7 && AlcBlend.NAMES.length == 7 && "normal".equals(AlcBlend.KEYS[BLEND_NORMAL])
                && "difference".equals(AlcBlend.KEYS[BLEND_DIFFERENCE]), "seven modes, Normal first");
        need(AlcBlend.byKey("screen") == BLEND_SCREEN && AlcBlend.byKey("Screen") == BLEND_SCREEN && AlcBlend.byKey("nope") == -1, "byKey");
        need(AlcBlend.onCard(BLEND_MULTIPLY) && !AlcBlend.onCard(BLEND_LIGHTEN), "Add/Screen/Multiply on the card, the rest not");
        need(AlcBlend.composite(BLEND_NORMAL) == java.awt.AlphaComposite.SrcOver, "Normal is plain source-over");

        // the maths: opaque red over opaque green
        int R = 0xFFFF0000, G = 0xFF00FF00, W = 0xFFFFFFFF, K = 0xFF000000, T = 0x00000000;
        px(BLEND_NORMAL, R, G, R, "red over green");
        px(BLEND_ADD, R, G, 0xFFFFFF00, "red over green");
        px(BLEND_SCREEN, R, G, 0xFFFFFF00, "red over green");
        px(BLEND_MULTIPLY, R, G, K, "red over green");
        px(BLEND_LIGHTEN, R, G, 0xFFFFFF00, "red over green");
        px(BLEND_DARKEN, R, G, K, "red over green");
        px(BLEND_DIFFERENCE, R, G, 0xFFFFFF00, "red over green");
        px(BLEND_MULTIPLY, R, W, R, "red over white");
        px(BLEND_ADD, R, K, R, "red over black");
        px(BLEND_SCREEN, R, K, R, "red over black");
        px(BLEND_LIGHTEN, R, K, R, "red over black");
        px(BLEND_DARKEN, R, K, K, "red over black");
        // see-through backdrop: the stroke shows as itself
        for (int m = 0; m < 7; m++) {
            px(m, R, T, R, "red over see-through");
            int got = AlcBlend.blendPixel(m, 0x80FF0000, T);
            need((got >>> 24) >= 0x7F && (got >>> 24) <= 0x81 && ((got >> 16) & 0xff) >= 0xFE && (got & 0xffff) == 0,
                    AlcBlend.KEYS[m] + ": half red over see-through stays half red (" + hex(got) + ")");
        }
        px(BLEND_ADD, 0x80FF0000, G, 0xFF80FF00, "half red over green");
        // Add is true plus on premultiplied colour, as the graphics card and CSS plus-lighter do it
        px(BLEND_ADD, 0x80FFFFFF, 0xFF808080, 0xFFFFFFFF, "half white over grey saturates to white, as on the card");
        px(BLEND_ADD, 0x80FF0000, 0x80FF0000, 0xFFFF0000, "two half reds on a see-through canvas add up to full, as on the card");
        px(BLEND_SCREEN, 0x80FF0000, G, 0xFF80FF00, "half red over green");
        px(BLEND_NORMAL, 0x80FF0000, G, 0xFF807F00, "half red over green");

        // drawn through the canvas's own stroke drawing, on the canvas's pixel types
        for (int type : new int[]{BufferedImage.TYPE_INT_ARGB_PRE, BufferedImage.TYPE_INT_ARGB, BufferedImage.TYPE_INT_RGB}) {
            BufferedImage img = canvas(G, type);
            draw(img, fill(new Rectangle2D.Float(20, 20, 60, 60), Color.RED, 255, BLEND_ADD));
            need(near(img.getRGB(50, 50), 0xFFFFFF00, 2), "type " + type + ": an Add square over green is yellow (" + hex(img.getRGB(50, 50)) + ")");
            need(near(img.getRGB(5, 5), G, 0), "type " + type + ": outside the square stays green");
        }
        // antialiased edge: blends partway, no hard rim
        BufferedImage ci = canvas(G, BufferedImage.TYPE_INT_ARGB_PRE);
        draw(ci, fill(new Ellipse2D.Float(10.3f, 10.3f, 79.4f, 79.4f), Color.RED, 255, BLEND_ADD));
        boolean partial = false;
        for (int x = 0; x < 50 && !partial; x++) {
            int p = ci.getRGB(x, 50), r = (p >> 16) & 0xff, g = (p >> 8) & 0xff;
            partial = r > 10 && r < 245 && g >= 250;
        }
        need(partial, "an antialiased Add edge blends partway");
        // see-through canvas (Spout with transparency): an Add stroke shows its own colour, no dark halo
        BufferedImage ti = canvas(T, BufferedImage.TYPE_INT_ARGB_PRE);
        draw(ti, fill(new Rectangle2D.Float(20, 20, 60, 60), Color.RED, 128, BLEND_ADD));
        int tp = ti.getRGB(50, 50);
        need(near(tp, 0x80FF0000, 3), "half Add red on a see-through canvas is half red (" + hex(tp) + ")");
        // Multiply on white keeps the colour
        BufferedImage wi = canvas(W, BufferedImage.TYPE_INT_RGB);
        draw(wi, fill(new Rectangle2D.Float(20, 20, 60, 60), new Color(40, 120, 200), 255, BLEND_MULTIPLY));
        need(near(wi.getRGB(50, 50), 0xFF2878C8, 2), "Multiply on white keeps the colour (" + hex(wi.getRGB(50, 50)) + ")");

        // Normal draws exactly as before (plain setPaint/fill)
        BufferedImage n1 = canvas(G, BufferedImage.TYPE_INT_ARGB_PRE), n2 = canvas(G, BufferedImage.TYPE_INT_ARGB_PRE);
        AlcShape ns = fill(new Ellipse2D.Float(13.1f, 17.7f, 61, 53), new Color(200, 30, 90), 150, BLEND_NORMAL);
        draw(n1, ns);
        Graphics2D g2 = n2.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setPaint(ns.getPaint());
        g2.fill(ns.getPath());
        g2.dispose();
        boolean same = true;
        for (int y = 0; y < 100 && same; y++) {
            for (int x = 0; x < 100 && same; x++) {
                same = n1.getRGB(x, y) == n2.getRGB(x, y);
            }
        }
        need(same, "Normal is pixel-identical to the old drawing");

        // several cores: the strip drawing honours it too
        BufferedImage pi = canvas(G, BufferedImage.TYPE_INT_ARGB_PRE);
        List<Object> items = new ArrayList<Object>();
        items.add(fill(new Rectangle2D.Float(0, 0, 100, 100), Color.RED, 255, BLEND_SCREEN));
        AlcParallel.paint(pi, items, true, 0, 0);
        need(near(pi.getRGB(50, 90), 0xFFFFFF00, 2), "strip drawing: Screen over green is yellow (" + hex(pi.getRGB(50, 90)) + ")");

        // the stroke keeps its blend: copies, default
        AlcShape add = fill(new Rectangle2D.Float(0, 0, 10, 10), Color.RED, 255, BLEND_ADD);
        need(add.getBlend() == BLEND_ADD && ((AlcShape) add.clone()).getBlend() == BLEND_ADD, "a copy keeps the blend");
        need(new AlcShape(new GeneralPath(), Color.RED, 255, STYLE_FILL, 1).getBlend() == BLEND_NORMAL, "a new shape with no canvas is Normal");
        int ch = add.changes;
        add.setBlend(BLEND_SCREEN);
        need(add.changes != ch, "changing the blend redraws the stroke");

        System.out.println(fails == 0 ? "BlendCheck OK" : "BlendCheck FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
