package org.alchemy.create;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Headless check of the Frost brush's maths.
 * <pre>
 * javac -cp dist/Kinseam.jar -d /tmp/fm modules-2.0/frost/src/org/alchemy/create/FrostMath.java tools/tests/org/alchemy/create/FrostMathCheck.java
 * java -Djava.awt.headless=true -cp /tmp/fm:dist/Kinseam.jar org.alchemy.create.FrostMathCheck
 * </pre>
 */
public class FrostMathCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        if (!ok) {
            System.out.println("FAIL " + what);
            fails++;
        }
    }

    public static void main(String[] args) {
        double sixty = Math.PI / 3;
        // snapping to the six-fold lattice
        need(Math.abs(FrostMath.snap(0.9, 0) - sixty) < 1e-9, "0.9 rad snaps to 60 degrees");
        need(Math.abs(FrostMath.snap(-0.2, 0)) < 1e-9, "-0.2 rad snaps to 0");
        need(Math.abs(FrostMath.snap(3.0, 0) - Math.PI) < 1e-9, "3.0 rad snaps to 180 degrees");
        // a needle: base half width out to each side, tip at its length along its angle
        double[][] t = FrostMath.needle(10, 20, 0, 50, 2);
        need(t.length == 3, "a needle is a triangle");
        need(Math.abs(t[2][0] - 60) < 1e-9 && Math.abs(t[2][1] - 20) < 1e-9, "tip at the length");
        need(Math.abs(Math.abs(t[0][1] - t[1][1]) - 4) < 1e-9 && Math.abs(t[0][0] - 10) < 1e-9, "base is 2 x half width");
        // planning: one main needle, two levels of branches = 1 + 4 + 8 (the main branches at
        // two points, every other needle at one)
        List<FrostMath.Needle> out = new ArrayList<FrostMath.Needle>();
        FrostMath.plan(out, new Random(7), 100, 100, sixty, 80, 1.6, 2, 0, 800);
        need(out.size() == 13, "main + 4 + 8 needles: " + out.size());
        FrostMath.Needle main = out.get(0);
        need(main.depth == 0 && main.start == 0, "main first, starting at once");
        int kids = 0;
        for (FrostMath.Needle n : out) {
            if (n.parent == 0) {
                kids++;
                double d = Math.abs(Math.abs(n.angle - main.angle) - sixty);
                need(d < 0.12, "child at +-60 degrees (" + Math.toDegrees(n.angle - main.angle) + ")");
                need(n.start > main.start && n.start < main.start + main.maxLen, "child starts while its parent grows");
                need(n.maxLen < main.maxLen, "child shorter than its parent");
                // the child's base lies on its parent
                double along = Math.hypot(n.x - main.x, n.y - main.y);
                need(Math.abs(along - (n.start - main.start)) < 1e-6, "child base where the parent is at its start");
            }
        }
        need(kids == 4, "four children of the main needle: " + kids);
        // seeded: the same plan twice
        List<FrostMath.Needle> again = new ArrayList<FrostMath.Needle>();
        FrostMath.plan(again, new Random(7), 100, 100, sixty, 80, 1.6, 2, 0, 800);
        need(again.get(12).maxLen == out.get(12).maxLen && again.get(11).angle == out.get(11).angle, "same seed, same frost");
        // the cap
        List<FrostMath.Needle> capped = new ArrayList<FrostMath.Needle>();
        FrostMath.plan(capped, new Random(7), 0, 0, 0, 80, 1.6, 3, 0, 20);
        need(capped.size() == 20, "plan stops at the cap: " + capped.size());
        // growth
        need(FrostMath.grown(main, -5) == 0 && FrostMath.grown(main, main.maxLen + 10) == main.maxLen
                && Math.abs(FrostMath.grown(main, 12) - 12) < 1e-9, "growth clamps to 0..length");
        if (fails > 0) {
            System.exit(1);
        }
        System.out.println("FrostMathCheck OK");
    }
}
