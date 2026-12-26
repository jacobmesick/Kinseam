// needs module: brushLab
package org.alchemy.core;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;

/** Update picture draws a brush in the colours and the palette it is drawing with now, so two brushes don't look alike */
public class PictureColoursCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static BufferedImage picture(AlcModule lab, String text) {
        return AlcBrushPictures.render(lab, AlcRecipe.parse(text));
    }

    static boolean has(BufferedImage im, Color c) {
        int n = 0;
        for (int y = 0; y < im.getHeight(); y++) {
            for (int x = 0; x < im.getWidth(); x++) {
                Color p = new Color(im.getRGB(x, y));
                if (Math.abs(p.getRed() - c.getRed()) + Math.abs(p.getGreen() - c.getGreen()) + Math.abs(p.getBlue() - c.getBlue()) < 12) {
                    n++;
                }
            }
        }
        return n > 40;
    }

    static void check(AlcModule lab) {
        Color red = new Color(0xE03020), blue = new Color(0x3060E0), green = new Color(0x30C050);
        AlcCanvas c = Alchemy.canvas = new AlcCanvas(true);
        c.setColor(red);
        AlcTwoColour.setSecond(blue);
        c.swatch = new ArrayList<Color>(Arrays.asList(green));
        c.setAlpha(40);
        String mine = "name = Mine\nlayer = shape\nL1.style = fill\n", leaf = "name = Leaf\nlayer = shape\nL1.style = fill\nL1.colour = palette\nL1.pick = random\n";
        need(has(picture(lab, mine), red), "it has your Primary colour, solid however see-through you draw");
        need(has(picture(lab, leaf), green), "a palette brush has your palette");
        need(has(picture(lab, "name = Two\nlayer = ribbon\nL1.width = 20\nL1.colour = second\n"), blue), "Secondary too");
        BufferedImage nodes = AlcBrushPictures.render(lab, AlcRecipe.ofGraph("N", AlcGraph.read("nodebrush = 1\nnode pen pen 0 0\nnode r ribbon 0 0\nset r.width = 20\nwire pen.o -> r.a\n"
                + "node l layer 0 0\nwire r.o -> l.a\nnode m mine 0 0\nwire m.o -> l.c\nnode out brush 0 0\nwire l.o -> out.1\n")));
        need(has(nodes, red), "node brushes as well");
        c.setColor(new Color(0x101010));
        need(has(picture(lab, mine), AlcBrushPictures.INK), "ink too dark for the dark list is drawn light");
        need(c.getColor().getRed() == 0x10 && c.getSecondColor().equals(blue) && c.getAlpha() == 40, "your own colours stay as they were");
    }

    public static void main(String[] args) throws Exception {
        final AlcModule lab = ListShapesCheck.lab();
        javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                try {
                    check(lab);
                } catch (Throwable t) {
                    t.printStackTrace(System.out);
                    fails++;
                }
            }
        });
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
