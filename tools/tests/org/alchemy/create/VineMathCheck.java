/*
 * Kinseam test: the Vine brush's maths.
 * Run from the repo root after ./build.sh:
 *   javac -cp dist/Kinseam.jar -d /tmp/vm modules-2.0/vine/src/org/alchemy/create/VineMath.java tools/tests/org/alchemy/create/VineMathCheck.java
 *   java -Djava.awt.headless=true -cp /tmp/vm:dist/Kinseam.jar org.alchemy.create.VineMathCheck
 */
package org.alchemy.create;

import java.awt.Color;
import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;
import org.alchemy.core.AlcAudioSections;

public class VineMathCheck {

    static int fails;

    static void check(boolean ok, String what) {
        if (!ok) {
            fails++;
            System.out.println("FAIL: " + what);
        }
    }

    public static void main(String[] a) {
        // easing towards a target
        double v = 0;
        for (int i = 0; i < 10; i++) {
            double n = VineMath.approach(v, 1, 0.1, 1);
            check(n > v && n <= 1, "approach moves towards the target");
            v = n;
        }
        check(VineMath.approach(0, 1, 100, 1) > 0.99, "approach arrives in the end");
        check(VineMath.approach(1, 0, 0.1, 1) < 1, "approach goes down too");

        // the flowers open through a build and fully on the drop
        double b1 = VineMath.bloomTarget(AlcAudioSections.BUILD, 1, 0.5f, true);
        double b4 = VineMath.bloomTarget(AlcAudioSections.BUILD, 4, 0.5f, true);
        check(b4 > b1, "a longer build opens the flowers further (" + b1 + " -> " + b4 + ")");
        check(VineMath.bloomTarget(AlcAudioSections.DROP, 0, 0.5f, true) == 1, "the drop opens them fully");
        check(VineMath.bloomTarget(AlcAudioSections.BREAKDOWN, 2, 0.3f, true) < 0.35, "a breakdown closes them to buds");
        check(VineMath.bloomTarget(AlcAudioSections.FULL, 0, 0.9f, false) > VineMath.bloomTarget(AlcAudioSections.FULL, 0, 0.1f, false),
                "before sections are known, they follow the loudness");

        // vigour: green and perky with music, wilting in the quiet
        check(VineMath.vigorTarget(0.5f, 0, AlcAudioSections.FULL) == 1, "music: full vigour");
        check(VineMath.vigorTarget(0f, 0.5, AlcAudioSections.FULL) == 1, "a short gap is not silence");
        check(VineMath.vigorTarget(0f, 6, AlcAudioSections.FULL) <= 0.1, "in silence it wilts");
        check(VineMath.vigorTarget(0.02f, 6, AlcAudioSections.FULL) <= 0.1, "almost silent counts as quiet");
        check(VineMath.isQuiet(0.02f) && !VineMath.isQuiet(0.05f), "quiet is under 0.03");
        double bd = VineMath.vigorTarget(0.3f, 0, AlcAudioSections.BREAKDOWN);
        check(bd > 0.3 && bd < 0.9, "a breakdown droops it a little (" + bd + ")");

        // growing
        check(VineMath.growSpeed(80, 0.5f) > VineMath.growSpeed(20, 0.5f), "Grow speeds it up");
        check(VineMath.growSpeed(50, 1f) > VineMath.growSpeed(50, 0f), "the music speeds it up");
        check(VineMath.growSpeed(0, 0f) > 0, "it always grows a little");

        // the stem tapers from the root to the tip
        check(Math.abs(VineMath.width(0, 200, 10) - 10) < 1e-9, "full width at the root");
        check(Math.abs(VineMath.width(200, 200, 10) - 1.5) < 1e-9, "thin at the tip");
        check(VineMath.width(50, 200, 10) > VineMath.width(150, 200, 10), "it narrows along the way");

        // leaf nodes along the stem
        double[] n = VineMath.nodes(100, 30);
        check(n.length == 3 && n[0] == 15 && n[1] == 45 && n[2] == 75, "nodes every Leaves px, half a gap in");
        check(VineMath.nodes(100, 0).length == 0 && VineMath.nodes(0, 30).length == 0, "no nodes for nothing");

        // leaves stand off the stem and droop when wilting
        double stem = 0;   // the stem goes to the right
        double up = VineMath.leafAngle(stem, -1, 0, 0), down = VineMath.leafAngle(stem, -1, 1, 0);
        check(Math.abs(up - (stem - 0.9)) < 1e-9, "a fresh leaf stands 0.9 rad off the stem");
        check(Math.abs(VineMath.angleDiff(down, Math.PI / 2)) < Math.abs(VineMath.angleDiff(up, Math.PI / 2)), "a wilted leaf hangs down");
        check(Math.abs(VineMath.angleDiff(VineMath.lerpAngle(3.0, -3.0, 0.5), Math.PI)) < 1e-6, "angles blend the short way round");

        // shapes
        GeneralPath leaf = VineMath.leaf(100, 100, 0, 40, 12);
        Rectangle2D lb = leaf.getBounds2D();
        check(lb.getMinX() >= 99 && lb.getMaxX() <= 141 && lb.getMaxX() > 138, "a leaf reaches its length (" + lb + ")");
        check(lb.getHeight() > 8 && lb.getHeight() < 16, "and has its width");
        check(VineMath.flower(0, 0, 20, 5, 1, 0, 0).getBounds2D().isEmpty(), "a flower with no petals left is empty");
        double shut = VineMath.flower(0, 0, 20, 5, 0, 0, 5).getBounds2D().getWidth();
        double wide = VineMath.flower(0, 0, 20, 5, 1, 0, 5).getBounds2D().getWidth();
        check(wide > shut * 1.5, "an open flower is wider than a bud (" + shut + " -> " + wide + ")");
        GeneralPath curl = VineMath.tendril(0, 0, 0, 1, 20, 1);
        check(!curl.getBounds2D().isEmpty() && curl.getBounds2D().getWidth() < 30, "a tendril curls near its node");

        // wilting colour
        Color g = new Color(60, 150, 70);
        check(VineMath.tint(g, 1, 1).equals(g), "full vigour keeps the colour");
        check(VineMath.tint(g, 0, 1).equals(VineMath.BROWN), "no vigour turns it brown");
        check(VineMath.tint(g, 0, 0).equals(g), "Wilt 0 never browns");

        // falling petals and leaves
        VineMath.Bit bit = new VineMath.Bit(100, 100, 0.3, 7);
        double y0 = bit.y;
        bit.step(0.5);
        check(bit.y > y0, "a falling bit falls");
        check(bit.life < 1 && bit.alive(), "and fades");
        for (int i = 0; i < 100; i++) {
            bit.step(0.1);
        }
        check(!bit.alive(), "and is gone in the end");

        // shedding on the drop
        check(VineMath.shedCount(5, 0) == 0, "Shed 0 drops nothing");
        check(VineMath.shedCount(5, 100) == 5, "Shed 100 drops every petal");
        check(VineMath.shedCount(5, 10) == 1, "a little Shed drops at least one");
        check(VineMath.shedCount(0, 100) == 0, "no petals, nothing to drop");
        check(VineMath.leafFalls(0.1, 100) && !VineMath.leafFalls(0.9, 100) && !VineMath.leafFalls(0.0, 0), "some leaves fall with Shed");

        if (fails == 0) {
            System.out.println("VINE MATH OK");
        } else {
            System.out.println(fails + " FAILED");
            System.exit(1);
        }
    }
}
