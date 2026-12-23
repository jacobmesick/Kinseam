package org.alchemy.core;

import java.awt.Color;
import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;

/** Kinseam test: stroke shading (Metal, Glass, Travel) in the recipe, on the stroke, in copies and Clips. */
public class ShadingCheck {

    static int failed;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            failed++;
        }
    }

    public static void main(String[] a) throws Exception {
        String text = "name = Shiny\nlayer = ribbon\nL1.width = 12\nL1.shading = metal\nL1.depth = 70\nL1.travel = 40\n"
                + "wire = L1.travel <- Kick, straight, 0.3 .. 1, live\n";
        AlcRecipe r = AlcRecipe.parse(text);
        need("metal".equals(r.layers[0].shading), "L1.shading = metal reads");
        need(r.get("L1.depth") == 70 && r.get("L1.travel") == 40, "Depth and Travel read");
        need(r.wiresFor("L1.travel").size() == 1, "a wire on Travel is kept");
        need(AlcRecipe.parse(r.write()).write().equals(r.write()), "a shaded brush round-trips");
        need(r.copy().write().equals(r.write()), "and copies whole");

        AlcRecipe plain = AlcRecipe.parse("name = Plain\nlayer = ribbon\nL1.width = 12\n");
        String pw = plain.write();
        need(pw.indexOf("shading") < 0 && pw.indexOf("depth") < 0 && pw.indexOf("travel") < 0,
                "a layer at its defaults writes no shading, depth or travel");
        AlcRecipe tr = AlcRecipe.parse("name = T\nlayer = lines\nL1.travel = 40\nL1.depth = 80\n");
        String tw = tr.write();
        need(tw.indexOf("travel = 40") >= 0 && tw.indexOf("shading") < 0 && tw.indexOf("depth") < 0,
                "a Flat layer with Travel writes only travel");
        need("flat".equals(AlcRecipe.parse("name = B\nlayer = ribbon\nL1.shading = chrome\n").layers[0].shading),
                "an unknown shading reads as flat");
        need("glass".equals(AlcRecipe.parse("name = G\nlayer = dots\nL1.shading = Glass\n").layers[0].shading),
                "shading reads in any case, on any layer type");
        AlcRecipe.Range d = AlcRecipe.range("L1.depth"), t = AlcRecipe.range("L1.travel");
        need(d.min == 0 && d.max == 100 && d.def == 50 && t.min == 0 && t.max == 100 && t.def == 0,
                "Depth 0..100 (50), Travel 0..100 (0)");
        for (String type : AlcRecipe.TYPES) {
            String[] keys = AlcRecipe.keysFor(type);
            need(java.util.Arrays.asList(keys).contains("depth") && java.util.Arrays.asList(keys).contains("travel"),
                    type + " layers have Depth and Travel");
        }
        AlcRecipe two = AlcRecipe.parse("name = Two\nlayer = ribbon\nL1.shading = glass\nlayer = dots\n");
        two.moveLayer(0, 1);
        need("glass".equals(two.layers[1].shading) && "flat".equals(two.layers[0].shading), "moving a layer takes its shading");
        two.duplicateLayer(1);
        need("glass".equals(two.layers[2].shading), "a copied layer keeps its shading");
        two.setType(2, "lines");
        need("glass".equals(two.layers[2].shading), "changing the layer's type keeps its shading");
        need("glass".equals(two.canonical().get("L2.shading")), "shading is in canonical()");

        // the stroke
        AlcShape s = new AlcShape(new GeneralPath(new Rectangle2D.Float(0, 0, 40, 10)), Color.RED, 255, AlcShape.STYLE_FILL, 1);
        need(s.getShading() == AlcShape.SHADE_FLAT && !s.isShaded(), "a new stroke is flat");
        s.setShading(AlcShape.SHADE_GLASS, 0.7f, 0.4f);
        need(s.getShading() == AlcShape.SHADE_GLASS && s.getShadeDepth() == 0.7f && s.getTravel() == 0.4f && s.isShaded(),
                "setShading keeps kind, depth and travel");
        AlcShape c = (AlcShape) s.clone();
        need(c.getShading() == AlcShape.SHADE_GLASS && c.getShadeDepth() == 0.7f && c.getTravel() == 0.4f, "a copy keeps its shading");
        s.setShading(AlcShape.SHADE_OIL, 0.5f, 0);
        need(s.getShading() == 3 && s.isShaded(), "Oil slick is kind 3 and shaded");
        need("oil".equals(AlcRecipe.parse("name = O\nlayer = ribbon\nL1.shading = oil\n").layers[0].shading)
                && AlcRecipe.parse("name = O\nlayer = ribbon\nL1.shading = oil\n").write().contains("L1.shading = oil"),
                "oil round-trips through the brush file");
        s.setShading(4, 0.5f, 0);
        need(s.getShading() == AlcShape.SHADE_FLAT, "an unknown kind is Flat");
        s.setShading(9, 3, -1);
        need(s.getShading() == AlcShape.SHADE_FLAT && s.getShadeDepth() == 1 && s.getTravel() == 0, "bad values are clamped");
        AlcShape f = new AlcShape(new GeneralPath(new Rectangle2D.Float(0, 0, 40, 10)), Color.RED, 255, AlcShape.STYLE_FILL, 1);
        f.setShading(AlcShape.SHADE_FLAT, 0.5f, 0.3f);
        need(f.isShaded(), "a flat stroke with Travel is shaded");

        // Clips keep a still's shading
        AlcClip clip = new AlcClip();
        clip.name = "ShadingCheck clip";
        AlcClip.Still st = new AlcClip.Still();
        st.path = new GeneralPath(new Rectangle2D.Float(0, 0, 10, 10));
        st.shading = AlcShape.SHADE_METAL;
        st.shadeDepth = 0.8f;
        st.travel = 0.25f;
        clip.stills.add(st);
        AlcClip.Still plainStill = new AlcClip.Still();
        plainStill.path = new GeneralPath(new Rectangle2D.Float(0, 0, 5, 5));
        clip.stills.add(plainStill);
        AlcClip.save(clip);
        AlcClip back = AlcClip.load(clip.name);
        AlcClip.delete(clip.name);
        need(back.stills.size() == 2 && back.stills.get(0).shading == AlcShape.SHADE_METAL && back.stills.get(0).shadeDepth == 0.8f
                && back.stills.get(0).travel == 0.25f, "a Clip keeps a still's shading");
        need(back.stills.get(1).shading == AlcShape.SHADE_FLAT && back.stills.get(1).travel == 0, "and a flat still stays flat");

        System.out.println(failed == 0 ? "SHADING OK" : "SHADING FAILED " + failed);
        System.exit(failed == 0 ? 0 : 1);
    }
}
