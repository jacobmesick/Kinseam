package org.alchemy.core;

import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * The picture of a part's outline that shows is never the one being drawn, also right after a zoom:
 * when the two were one, half drawn outlines showed with straight cuts through them.
 */
public class PuppetOutlineCheck {

    static Object field(Object o, String n) throws Exception {
        Field f = o.getClass().getDeclaredField(n);
        f.setAccessible(true);
        return f.get(o);
    }

    public static void main(String[] args) throws Exception {
        AlcPuppet p = AlcPuppetMaker.sample("Moth", 1024, 640);
        Method ready = null, draw = null;
        for (Method m : AlcPuppetView.class.getDeclaredMethods()) {
            ready = m.getName().equals("ready") ? m : ready;
            draw = m.getName().equals("draw") && m.getParameterTypes().length == 2 ? m : draw;
        }
        ready.setAccessible(true);
        draw.setAccessible(true);
        Graphics2D g = new BufferedImage(1024, 640, BufferedImage.TYPE_INT_ARGB).createGraphics();
        int shared = 0, looked = 0;
        for (int frame = 0; frame < 60; frame++) {
            double k = frame < 20 ? 1 : frame < 40 ? 1.5 : 0.8;   // zoomed twice
            g.setTransform(AffineTransform.getScaleInstance(k, k));
            List<Object> l = new ArrayList<Object>();
            for (AlcPuppet.Node n : p.parts()) {
                l.add(ready.invoke(null, g, n, AffineTransform.getTranslateInstance(frame, 0), 0.55f, true));
            }
            draw.invoke(null, g, l);
            for (Object o : l) {
                Object next = field(o, "next"), im = field(o, "im");
                if (field(o, "job") != null) {
                    ((java.util.concurrent.Future<?>) field(o, "job")).get();
                }
                looked++;
                shared += im != null && next != null && field(next, "im") == im ? 1 : 0;
            }
        }
        boolean ok = looked > 100 && shared == 0;
        System.out.println((ok ? "ok   " : "FAIL ") + "the outline that shows is never the one being drawn: " + shared + " of " + looked);
        System.exit(ok ? 0 : 1);
    }
}
