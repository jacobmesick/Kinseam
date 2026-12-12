package org.alchemy.create;

import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Headless check of the Roots brush's maths.
 * <pre>
 * javac -cp dist/Kinseam.jar -d /tmp/rm modules-2.0/roots/src/org/alchemy/create/RootMath.java tools/tests/org/alchemy/create/RootMathCheck.java
 * java -Djava.awt.headless=true -cp /tmp/rm:dist/Kinseam.jar org.alchemy.create.RootMathCheck
 * </pre>
 */
public class RootMathCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        if (!ok) {
            System.out.println("FAIL " + what);
            fails++;
        }
    }

    public static void main(String[] args) {
        List<RootMath.Root> out = new ArrayList<RootMath.Root>();
        RootMath.plan(out, new Random(3), 200, 100, Math.PI / 2, 200, 6, 2, 0.5, 0, 300);
        need(out.size() > 3, "a root system with branches: " + out.size());
        RootMath.Root main = out.get(0);
        need(main.depth == 0 && main.parent == -1 && main.start == 0, "the main root first");
        // it goes down
        float[] end = main.path[main.path.length - 1];
        need(end[1] > 100 + 120, "the main root goes down: ends at y " + end[1]);
        // steps of about STEP px, and the arc length adds up
        double s = 0;
        for (int i = 1; i < main.path.length; i++) {
            double d = Math.hypot(main.path[i][0] - main.path[i - 1][0], main.path[i][1] - main.path[i - 1][1]);
            need(Math.abs(d - RootMath.STEP) < 1e-3, "step length " + d);
            s += d;
        }
        need(Math.abs(s - main.len) < 1e-3 && Math.abs(main.len - 200) <= RootMath.STEP, "length " + main.len);
        // branches start on their parent, while it grows, and are thinner
        int kids = 0;
        for (RootMath.Root r : out) {
            if (r.parent >= 0) {
                RootMath.Root p = out.get(r.parent);
                need(r.start > p.start && r.start < p.start + p.len, "a branch starts while its parent grows");
                need(r.width < p.width && r.len < p.len, "a branch is thinner and shorter");
                int at = (int) Math.round((r.start - p.start) / RootMath.STEP);
                need(Math.hypot(r.path[0][0] - p.path[at][0], r.path[0][1] - p.path[at][1]) < 1e-3, "a branch leaves from its parent");
                if (r.parent == 0) {
                    kids++;
                }
            }
        }
        need(kids >= 1, "the main root branches");
        // seeded
        List<RootMath.Root> again = new ArrayList<RootMath.Root>();
        RootMath.plan(again, new Random(3), 200, 100, Math.PI / 2, 200, 6, 2, 0.5, 0, 300);
        need(again.size() == out.size() && again.get(again.size() - 1).path[2][0] == out.get(out.size() - 1).path[2][0], "same seed, same roots");
        // the cap
        List<RootMath.Root> capped = new ArrayList<RootMath.Root>();
        RootMath.plan(capped, new Random(3), 0, 0, Math.PI / 2, 400, 6, 3, 0.5, 0, 4);
        need(capped.size() == 4, "the cap: " + capped.size());
        // the outline: nothing before it grows; as wide as the root at its base, tapering
        GeneralPath g = new GeneralPath();
        need(!RootMath.outline(main, 0, g), "no outline before it grows");
        RootMath.Root straight = RootMath.line(0, 0, 100, 0, 8);
        g = new GeneralPath();
        need(RootMath.outline(straight, 100, g), "outline of a grown root");
        Rectangle2D b = g.getBounds2D();
        need(Math.abs(b.getHeight() - 8) < 0.01 && b.getMaxX() > 99, "outline width at the base and length: " + b);
        need(g.contains(5, 3.5) && !g.contains(90, 3.5), "the outline tapers towards the tip");
        // the sap: a stretch of the root
        g = new GeneralPath();
        need(RootMath.stretch(straight, 40, 60, 1.0, g), "sap stretch");
        b = g.getBounds2D();
        need(b.getMinX() >= 39 && b.getMaxX() <= 61, "sap stretch spans 40..60: " + b);
        if (fails > 0) {
            System.exit(1);
        }
        System.out.println("RootMathCheck OK");
    }
}
