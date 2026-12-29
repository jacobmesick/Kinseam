package org.alchemy.core;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.image.BufferedImage;
import java.lang.reflect.Method;

/** The parts' outlines, kept as small pictures, look as they do drawn straight onto the window; and follow a part that moves. */
public class PuppetViewCheck {

    static BufferedImage page() {
        BufferedImage b = new BufferedImage(640, 480, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = b.createGraphics();
        g.setColor(new Color(40, 90, 160));
        g.fillRect(0, 0, 640, 480);
        g.dispose();
        return b;
    }

    static Graphics2D pen(BufferedImage b, double scale) {
        Graphics2D g = b.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.scale(scale, scale);
        return g;
    }

    public static void main(String[] a) throws Exception {
        AlcPuppet.Node n = new AlcPuppet.Node();
        GeneralPath p = new GeneralPath(new Ellipse2D.Double(60, 50, 180, 120));
        p.append(new java.awt.Rectangle(200, 90, 120, 30), false);
        n.art = new java.util.ArrayList<AlcPuppet.Art>(java.util.Collections.singletonList(new AlcPuppet.Art(p, Color.WHITE, 255)));
        Shape whole = n.mask().whole;
        Method m = AlcPuppetView.class.getDeclaredMethod("outline", Graphics2D.class, AlcPuppet.Node.class, AffineTransform.class, float.class, boolean.class);
        m.setAccessible(true);
        int worst = 0, drawn = 0;
        for (double scale : new double[]{1, 1.5}) {
            for (int i = 0; i < 12; i++) {
                AffineTransform t = AffineTransform.getRotateInstance(i / 2 * 0.31, 170, 110);   // every place twice: made, then kept
                t.preConcatenate(AffineTransform.getTranslateInstance(i / 2 * 23.3 - 60, i / 2 * 11.7));
                float strong = i % 4 < 2 ? 1f : 0.55f;
                boolean seen = i % 8 < 4;
                BufferedImage want = page(), got = page();
                Graphics2D g = pen(want, scale);
                Shape s = t.createTransformedShape(whole);
                if (!seen) {
                    g.setColor(AlcPuppetView.tint(AlcTheme.SEAFOAM, 0.05f));
                    g.fill(s);
                }
                g.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.setColor(new Color(0, 0, 0, Math.round(70 * strong)));
                g.draw(s);
                g.setStroke(new BasicStroke(strong == 1 ? 1.7f : 1.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.setColor(AlcPuppetView.tint(strong == 1 ? AlcTheme.GOLD : AlcTheme.SEAFOAM, strong));
                g.draw(s);
                g.dispose();
                g = pen(got, scale);
                m.invoke(null, g, n, t, strong, seen);
                g.dispose();
                for (int y = 0; y < 480; y++) {
                    for (int x = 0; x < 640; x++) {
                        int c = want.getRGB(x, y), d = got.getRGB(x, y);
                        drawn += c != page0 ? 1 : 0;
                        for (int k = 0; k < 24; k += 8) {
                            worst = Math.max(worst, Math.abs((c >> k & 255) - (d >> k & 255)));
                        }
                    }
                }
            }
        }
        System.out.println("PuppetViewCheck: furthest apart " + worst + " of 255, " + drawn + " pixels drawn");
        if (worst > 4 || drawn < 10000) {
            throw new AssertionError("the outlines look different");
        }
        System.out.println("ALL OK");
    }

    private static final int page0 = new Color(40, 90, 160).getRGB();
}
