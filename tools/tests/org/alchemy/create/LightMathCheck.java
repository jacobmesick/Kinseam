package org.alchemy.create;

import java.awt.Color;
import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Headless check of the Light Painting brush's maths.
 * <pre>
 * javac -cp dist/Kinseam.jar -d /tmp/lm modules-2.0/lightPainting/src/org/alchemy/create/LightMath.java tools/tests/org/alchemy/create/LightMathCheck.java
 * java -Djava.awt.headless=true -cp /tmp/lm:dist/Kinseam.jar org.alchemy.create.LightMathCheck
 * </pre>
 */
public class LightMathCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        if (!ok) {
            System.out.println("FAIL " + what);
            fails++;
        }
    }

    public static void main(String[] args) {
        // resample: a 100 px line at step 10 gives 11 evenly spaced points
        List<float[]> line = new ArrayList<float[]>();
        line.add(new float[]{0, 0});
        line.add(new float[]{100, 0});
        float[][] r = LightMath.resample(line, 10);
        need(r.length == 11, "resample count " + r.length);
        need(Math.abs(r[5][0] - 50) < 0.01, "resample spacing");
        List<float[]> one = new ArrayList<float[]>();
        one.add(new float[]{3, 4});
        need(LightMath.resample(one, 10).length == 1, "resample one point");
        // normals of a horizontal line point straight up or down
        float[][] n = LightMath.normals(r);
        need(Math.abs(Math.abs(n[3][1]) - 1) < 1e-6 && Math.abs(n[3][0]) < 1e-6, "normal of a horizontal line");
        // a strip 5 px each side covers x 0..100, y -5..5
        double[] hw = new double[r.length];
        java.util.Arrays.fill(hw, 5);
        GeneralPath p = new GeneralPath();
        LightMath.strip(p, r, n, hw, 0, r.length - 1);
        Rectangle2D b = p.getBounds2D();
        need(Math.abs(b.getMinX()) < 1e-3 && Math.abs(b.getMaxX() - 100) < 1e-3, "strip length " + b);
        need(Math.abs(b.getHeight() - 10) < 1e-3, "strip width " + b.getHeight());
        need(p.contains(50, 4) && !p.contains(50, 6), "strip inside and out");
        // a spark under gravity: x moves evenly, y follows the parabola
        double[] s = LightMath.sparkAt(10, 20, 100, -200, 400, 0.5);
        need(Math.abs(s[0] - 60) < 1e-9, "spark x " + s[0]);
        need(Math.abs(s[1] - (20 - 100 + 50)) < 1e-9, "spark y " + s[1]);
        need(Math.abs(s[3] - 0) < 1e-9, "spark vy at the top " + s[3]);
        // palette
        Color[] rb = {Color.RED, Color.BLUE};
        need(LightMath.paletteAt(rb, 0).equals(Color.RED) && LightMath.paletteAt(rb, 0.5).equals(Color.BLUE), "palette");
        need(LightMath.paletteAt(new Color[0], 0).equals(Color.WHITE), "empty palette");
        // the core runs hot: towards white
        Color h = LightMath.hot(Color.RED, 0.6f);
        need(h.getRed() == 255 && h.getGreen() > 100 && h.getGreen() < 200, "hot core " + h);
        if (fails > 0) {
            System.exit(1);
        }
        System.out.println("LightMathCheck OK");
    }
}
