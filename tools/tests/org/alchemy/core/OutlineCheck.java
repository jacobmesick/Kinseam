/*
 * Kinseam test: the stroke outline only the artist sees - which strokes it draws, and how it fades.
 * Run from the repo root after ./build.sh:
 *   javac -cp dist/Kinseam.jar -d /tmp/oc tools/tests/org/alchemy/core/OutlineCheck.java
 *   java -Djava.awt.headless=true -cp /tmp/oc:dist/Kinseam.jar org.alchemy.core.OutlineCheck
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.GeneralPath;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

public class OutlineCheck {

    static int fails;

    static void check(boolean ok, String what) {
        if (!ok) {
            fails++;
            System.out.println("FAIL: " + what);
        }
    }

    static AlcShape shape(long born) {
        GeneralPath p = new GeneralPath();
        p.moveTo(10, 10);
        p.lineTo(90, 90);
        AlcShape s = new AlcShape(p, Color.BLACK, 255, AlcConstants.STYLE_STROKE, 4);
        s.born = born;
        return s;
    }

    static AlcShape thin(long born) {
        AlcShape s = shape(born);
        s.lineWidth = 1f;
        return s;
    }

    /** the brightest green value the outline leaves on black */
    static int brightest(AlcShape s) {
        BufferedImage img = new BufferedImage(100, 100, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        List<AlcShape> one = new ArrayList<AlcShape>();
        one.add(s);
        AlcOutline.paint(g, one, AlcOutline.ALL, s.born);
        g.dispose();
        int best = 0;
        for (int y = 0; y < 100; y++) {
            for (int x = 0; x < 100; x++) {
                best = Math.max(best, (img.getRGB(x, y) >> 8) & 0xff);
            }
        }
        return best;
    }

    public static void main(String[] a) {
        long now = 100000;
        // start from the default Recent time, whatever an earlier run (one cut short, say) left saved
        long was = AlcOutline.recentMs();
        AlcOutline.setRecentMs(AlcOutline.DEFAULT_RECENT_MS);
        // a new shape is stamped with the time it was made
        AlcShape fresh = new AlcShape(new GeneralPath(), Color.BLACK, 255, AlcConstants.STYLE_STROKE, 1);
        check(Math.abs(fresh.born - AlcTime.ms()) < 2000, "a new stroke knows when it was made");

        List<AlcShape> done = new ArrayList<AlcShape>();
        AlcShape old = shape(now - 60000), recent = shape(now - 1000), loaded = shape(0);
        done.add(loaded);
        done.add(old);
        done.add(recent);
        List<AlcShape> live = new ArrayList<AlcShape>();
        AlcShape drawing = shape(now);
        live.add(drawing);

        // which strokes are outlined
        check(AlcOutline.pick(AlcOutline.OFF, done, live, now).isEmpty(), "Off outlines nothing");
        List<AlcShape> r = AlcOutline.pick(AlcOutline.RECENT, done, live, now);
        check(r.contains(drawing) && r.contains(recent), "Recent: the stroke being drawn and the last few seconds");
        check(!r.contains(old) && !r.contains(loaded), "Recent: not older strokes, nor ones opened from a file");
        List<AlcShape> all = AlcOutline.pick(AlcOutline.ALL, done, live, now);
        check(all.size() == 4, "All: every stroke (" + all.size() + ")");

        // All has a cap, keeping the newest
        List<AlcShape> many = new ArrayList<AlcShape>();
        for (int i = 0; i < AlcOutline.MAX + 50; i++) {
            many.add(shape(now - 50000));
        }
        AlcShape last = shape(now - 50000);
        many.add(last);
        List<AlcShape> capped = AlcOutline.pick(AlcOutline.ALL, many, new ArrayList<AlcShape>(), now);
        check(capped.size() == AlcOutline.MAX && capped.contains(last), "All keeps the newest " + AlcOutline.MAX);

        // fading
        check(AlcOutline.fade(AlcOutline.ALL, old.born, now) == 1f, "All does not fade");
        check(AlcOutline.fade(AlcOutline.RECENT, now, now) == 1f, "Recent: full while new");
        float half = AlcOutline.fade(AlcOutline.RECENT, now - AlcOutline.recentMs() + 500, now);
        check(half > 0f && half < 1f, "Recent: fades near the end (" + half + ")");
        check(AlcOutline.fade(AlcOutline.RECENT, now - AlcOutline.recentMs() - 1, now) == 0f, "Recent: gone after");

        // how long Recent lasts: a setting (Preferences), kept between runs
        AlcOutline.setRecentMs(10000);
        check(AlcOutline.recentMs() == 10000, "Recent can last 10 s");
        check(AlcOutline.fade(AlcOutline.RECENT, now - 8000, now) == 1f && AlcOutline.fade(AlcOutline.RECENT, now - 10001, now) == 0f,
                "Recent at 10 s: full at 8 s, gone after 10 s");
        List<AlcShape> eight = new ArrayList<AlcShape>();
        eight.add(shape(now - 8000));
        check(AlcOutline.pick(AlcOutline.RECENT, eight, new ArrayList<AlcShape>(), now).size() == 1, "a stroke 8 s old is still outlined");
        check(AlcOutline.loadRecentMs() == 10000, "kept for next time");
        AlcOutline.setRecentMs(100);
        check(AlcOutline.recentMs() == 1000, "at least 1 s");
        AlcOutline.setRecentMs(999999);
        check(AlcOutline.recentMs() == 60000, "at most 60 s");
        AlcOutline.setRecentMs(1000);
        float early = AlcOutline.fade(AlcOutline.RECENT, now - 200, now);
        check(early == 1f, "a short Recent still shows a new stroke fully (" + early + ")");
        // the Preferences row: a slider in seconds
        javax.swing.JPanel prow = AlcPreferences.recentOutlineRow();
        javax.swing.JSlider ps = null;
        for (java.awt.Component c : prow.getComponents()) {
            if (c instanceof javax.swing.JSlider) {
                ps = (javax.swing.JSlider) c;
            }
        }
        check(ps != null && ps.getMinimum() == 1 && ps.getMaximum() == 60, "Preferences has a 1-60 s slider for Recent");
        if (ps != null) {
            ps.setValue(12);
            check(AlcOutline.recentMs() == 12000, "the slider sets how long Recent lasts: " + AlcOutline.recentMs());
        }
        AlcOutline.setRecentMs(was);

        // cycling: Off -> Recent -> All -> Off
        AlcOutline.set(AlcOutline.OFF);
        AlcOutline.cycle();
        check(AlcOutline.mode() == AlcOutline.RECENT, "cycle to Recent");
        AlcOutline.cycle();
        check(AlcOutline.mode() == AlcOutline.ALL, "cycle to All");
        AlcOutline.cycle();
        check(AlcOutline.mode() == AlcOutline.OFF, "cycle back to Off");
        check(AlcOutline.name(AlcOutline.RECENT).equals("Recent"), "names");

        // it draws: a dark and a light line, visible on black and on white
        for (Color bg : new Color[]{Color.BLACK, Color.WHITE}) {
            BufferedImage img = new BufferedImage(100, 100, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = img.createGraphics();
            g.setColor(bg);
            g.fillRect(0, 0, 100, 100);
            List<AlcShape> one = new ArrayList<AlcShape>();
            one.add(shape(now));
            AlcOutline.paint(g, one, AlcOutline.ALL, now);
            g.dispose();
            int changed = 0;
            for (int y = 0; y < 100; y++) {
                for (int x = 0; x < 100; x++) {
                    if ((img.getRGB(x, y) & 0xffffff) != (bg.getRGB() & 0xffffff)) {
                        changed++;
                    }
                }
            }
            check(changed > 80, "the outline shows on " + (bg == Color.BLACK ? "black" : "white") + " (" + changed + " px)");
        }

        // thin lines (brushes made of many filaments) get a fainter outline than wide strokes
        check(brightest(shape(now)) > brightest(thin(now)) && brightest(thin(now)) > 0, "thin lines are outlined fainter");

        if (fails == 0) {
            System.out.println("OUTLINE CHECK OK");
        } else {
            System.out.println(fails + " FAILED");
            System.exit(1);
        }
    }
}
