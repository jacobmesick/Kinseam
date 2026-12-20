package org.alchemy.core;

import java.awt.Color;
import java.awt.TexturePaint;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.List;

/** Grain textures: the starter set, loading, tinting into tiles, the bounded cache. */
public class GrainCheck {

    static int fails;

    static int maxAlpha(java.awt.image.BufferedImage im) {
        int m = 0;
        for (int y = 0; y < im.getHeight(); y += 4) {
            for (int x = 0; x < im.getWidth(); x += 4) {
                m = Math.max(m, im.getRGB(x, y) >>> 24);
            }
        }
        return m;
    }

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) throws Exception {
        List<String> names = AlcGrain.names();
        for (String n : new String[] {"paper.png", "canvas.png", "charcoal.png", "bristle.png", "sponge.png", "speckle.png"}) {
            need(names.contains(n), "starter grain " + n);
        }
        float[] g = AlcGrain.grey("charcoal.png");
        need(g != null && g.length == 256 * 256, "a grain is 256 x 256");
        float lo = 1;
        float hi = 0;
        for (float v : g) {
            lo = Math.min(lo, v);
            hi = Math.max(hi, v);
        }
        need(lo >= 0 && hi <= 1 && hi - lo > 0.3f, "grey values 0..1 and not flat (" + lo + ".." + hi + ")");

        TexturePaint p = AlcGrain.paint("charcoal.png", new Color(240, 122, 174), 200, 0.8f, 100);
        need(p != null && p.getImage().getWidth() == 256, "a tinted tile");
        BufferedImage im = p.getImage();
        int bright = 0;
        int dark = 0;
        for (int i = 0; i < g.length; i++) {
            if (g[i] == hi) {
                bright = i;
            }
            if (g[i] == lo) {
                dark = i;
            }
        }
        int ab = im.getRGB(bright % 256, bright / 256) >>> 24;
        int ad = im.getRGB(dark % 256, dark / 256) >>> 24;
        float wantD = 200 * (1 - 0.8f * (1 - lo));
        float wantB = 200 * (1 - 0.8f * (1 - hi));
        need(Math.abs(ab - wantB) <= 10 && Math.abs(ad - wantD) <= 10, "light parts keep the opacity, dark parts clear (" + ab + ", " + ad + ")");
        int rgb = im.getRGB(bright % 256, bright / 256) & 0xFFFFFF;
        need(Math.abs((rgb >> 16) - 240) <= 8 && Math.abs((rgb >> 8 & 255) - 122) <= 8, "the tile is your colour");
        need(AlcGrain.paint("charcoal.png", new Color(240, 122, 174), 200, 0.8f, 100) == p, "same settings -> the same tile");
        need(AlcGrain.paint("charcoal.png", new Color(241, 122, 174), 201, 0.8f, 100) == p, "nearly the same -> the same tile");
        need(Math.abs(AlcGrain.paint("charcoal.png", Color.RED, 255, 1, 50).getAnchorRect().getWidth() - 128) < 0.01, "grain 50 repeats every 128 px");
        // review I1: grain size only moves the anchor; the tinted picture is shared, and alphas round coarsely
        java.awt.TexturePaint g50 = AlcGrain.paint("canvas.png", Color.BLUE, 255, 1, 50), g60 = AlcGrain.paint("canvas.png", Color.BLUE, 255, 1, 60);
        need(g50 != null && g60 != null && g50.getImage() == g60.getImage(), "grain sizes share one tinted picture");
        need(AlcGrain.paint("canvas.png", Color.BLUE, 249, 1, 50).getImage() == g50.getImage(), "alpha 249 and 255 share a picture");
        java.util.Set<Object> pics = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Object, Boolean>());
        for (int a = 0; a <= 255; a++) {
            pics.add(AlcGrain.paint("canvas.png", Color.BLUE, a, 1, 100).getImage());
        }
        need(pics.size() <= 17, "a Live opacity wire sweeping 0..255 makes at most 17 pictures (" + pics.size() + ")");
        need(maxAlpha(AlcGrain.paint("canvas.png", Color.BLUE, 255, 0, 100).getImage()) == 255, "full opacity stays full");
        // review I4: a grained stroke fades with Motion's fog
        AlcShape sh = new AlcShape(new java.awt.geom.GeneralPath(new java.awt.Rectangle(0, 0, 10, 10)), Color.BLUE, 255, AlcConstants.STYLE_FILL, 1);
        sh.setGrain("canvas.png", 0, 100);
        java.awt.Paint full = sh.getPaint();
        need(full instanceof java.awt.TexturePaint && maxAlpha(((java.awt.TexturePaint) full).getImage()) == 255, "a grained stroke paints its grain");
        sh.setFade(0.5f);
        java.awt.Paint half = sh.getPaint();
        int ha = half instanceof java.awt.TexturePaint ? maxAlpha(((java.awt.TexturePaint) half).getImage()) : -1;
        need(Math.abs(ha - 128) <= 10, "the fog fades the grain (" + ha + ")");
        AlcShape copy = (AlcShape) sh.clone();
        need(copy.getPaint() instanceof java.awt.TexturePaint, "a copy of a grained stroke keeps its grain");
        // Grain X / Y: the texture slides inside the shape, the picture stays the same
        java.awt.TexturePaint o0 = AlcGrain.paint("canvas.png", Color.BLUE, 255, 1, 100, 0, 0);
        java.awt.TexturePaint o1 = AlcGrain.paint("canvas.png", Color.BLUE, 255, 1, 100, 40, -25);
        need(o1.getAnchorRect().getX() == 40 && o1.getAnchorRect().getY() == -25, "Grain X/Y move the texture's anchor ("
                + o1.getAnchorRect() + ")");
        need(o1.getImage() == o0.getImage(), "a moved grain reuses the same picture");
        need(AlcGrain.paint("canvas.png", Color.BLUE, 255, 1, 100, 256 + 40, -25) == o1, "a whole tile further is the same paint");
        need(AlcGrain.paint("canvas.png", Color.BLUE, 255, 1, 100) == o0, "no offset is the plain paint");
        AlcShape mv = new AlcShape(new java.awt.geom.GeneralPath(new java.awt.Rectangle(0, 0, 10, 10)), Color.BLUE, 255, AlcConstants.STYLE_FILL, 1);
        mv.setGrain("canvas.png", 1, 100, 40, -25);
        java.awt.Paint mp = mv.getPaint();
        need(mp instanceof java.awt.TexturePaint && ((java.awt.TexturePaint) mp).getAnchorRect().getX() == 40, "a shape's grain is moved by its offset");
        need(((java.awt.TexturePaint) ((AlcShape) mv.clone()).getPaint()).getAnchorRect().getY() == -25, "a copy keeps the grain's offset");
        sh.setGrain("no-such.png", 1, 100);
        need(sh.getPaint() instanceof Color, "a missing grain paints plain colour");
        for (int i = 0; i < 300; i++) {
            AlcGrain.paint("paper.png", new Color(i * 7 % 256, i * 13 % 256, i * 29 % 256), 255, 1, 100);
        }
        need(AlcGrain.cached() <= 100, "the tile cache stays small (" + AlcGrain.cached() + ")");
        need(AlcGrain.paint("no-such.png", Color.RED, 255, 1, 100) == null && AlcGrain.grey("no-such.png") == null, "a missing grain -> null");
        need(AlcGrain.paint("", Color.RED, 255, 1, 100) == null, "no grain -> null");

        File tmp = Files.createTempDirectory("grain").toFile();
        Files.write(new File(tmp, "broken.png").toPath(), "not a picture".getBytes("US-ASCII"));
        System.setProperty("kinseam.grainDir", tmp.getPath());
        need(AlcGrain.names().contains("broken.png"), "a picture file in the folder is listed");
        need(AlcGrain.paint("broken.png", Color.RED, 255, 1, 100) == null, "a file that is not a picture -> null");
        need(AlcGrain.paint("../../etc/passwd", Color.RED, 255, 1, 100) == null, "names cannot leave the folders");
        System.clearProperty("kinseam.grainDir");

        System.out.println(fails == 0 ? "GrainCheck OK" : "GrainCheck FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
