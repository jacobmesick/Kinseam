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

    /** a canvas with the outline of one long line of glass on it */
    static BufferedImage glass(boolean shared, double zoom, double[] ms) {
        GeneralPath p = new GeneralPath();
        for (int i = 0; i < 700; i++) {
            double x = 40 + i % 35 * 52, y = 40 + i / 35 * 50;
            for (int k = 0; k < 9; k++) {
                double t = k * Math.PI * 2 / 9 + i, r = 20 + (i * 7 + k * 5) % 9;
                if (k == 0) {
                    p.moveTo(x + r * Math.cos(t), y + r * Math.sin(t));
                } else {
                    p.lineTo(x + r * Math.cos(t), y + r * Math.sin(t));
                }
            }
            p.closePath();
        }
        AlcShape s = new AlcShape(p, Color.RED, 255, AlcConstants.STYLE_FILL, 1);
        s.mirror = new java.awt.geom.AffineTransform[]{java.awt.geom.AffineTransform.getTranslateInstance(11, 7)};
        List<AlcShape> one = new ArrayList<AlcShape>();
        one.add(s);
        BufferedImage img = new BufferedImage(1900, 1060, BufferedImage.TYPE_INT_RGB);
        AlcOutline.shared = shared;
        for (int i = 0; i < 12; i++) {
            Graphics2D g = img.createGraphics();
            g.setColor(new Color(90, 60, 120));
            g.fillRect(0, 0, 1900, 1060);
            g.setClip(5, 9, 1880, 1040);
            g.translate(13, 4);
            g.scale(zoom, zoom);
            long t = System.nanoTime();
            AlcOutline.paint(g, one, AlcOutline.ALL, 1000);
            ms[0] = (System.nanoTime() - t) / 1e6;
            g.dispose();
        }
        AlcOutline.shared = true;
        return img;
    }

    static boolean same(BufferedImage[] img) {
        return img[1] == null || java.util.Arrays.equals(img[0].getRGB(0, 0, 1900, 1060, null, 0, 1900), img[1].getRGB(0, 0, 1900, 1060, null, 0, 1900));
    }

    /** drawn behind the scenes: a line that grows is followed, and ends as it is */
    static void behind() {
        BufferedImage[] img = new BufferedImage[2];
        GeneralPath p = new GeneralPath();
        long most = 0;
        for (int way = 0; way < 2; way++) {
            AlcOutline.behind = way == 1;
            img[way] = new BufferedImage(1900, 1060, BufferedImage.TYPE_INT_RGB);
            p.reset();
            for (int i = 0; i < 630; i++) {
                for (int k = 0; k < 60 && i < 130; k++) {
                    double x = 60 + (i * 60 + k) % 900 * 1.9, y = 60 + (i * 60 + k) / 900 * 100;
                    p.append(new java.awt.geom.Ellipse2D.Double(x, y, 40, 40), false);
                }
                AlcShape s = new AlcShape(p, Color.RED, 255, AlcConstants.STYLE_FILL, 1);
                List<AlcShape> one = new ArrayList<AlcShape>();
                one.add(s);
                Graphics2D g = img[way].createGraphics();
                g.setColor(Color.GRAY);
                g.fillRect(0, 0, 1900, 1060);
                g.setClip(0, 0, 1900, 1060);
                long t = System.nanoTime();
                AlcOutline.paint(g, one, AlcOutline.ALL, 1000);
                most = way == 1 && i > 60 ? Math.max(most, System.nanoTime() - t) : most;
                g.dispose();
                try {
                    Thread.sleep(way == 0 ? 0 : i < 130 ? 5 : 40);
                } catch (InterruptedException ex) {
                    return;
                }
                if (i >= 130 && same(img)) {
                    break;   // (on a busy computer it takes longer)
                }
            }
        }
        AlcOutline.behind = true;
        int differ = 0;
        for (int i = 0; i < 1900 * 1060; i++) {
            differ += Math.abs((img[0].getRGB(i % 1900, i / 1900) & 255) - (img[1].getRGB(i % 1900, i / 1900) & 255)) > 3 ? 1 : 0;
        }
        System.out.printf("behind the scenes: at most %.1f ms of the canvas's time, %d pixels differ at the end%n", most / 1e6, differ);
        check(differ == 0, "behind the scenes it ends the same");
    }

    public static void main(String[] a) {
        long now = 100000;
        for (double zoom : new double[]{1, 0.63, 1.5}) {
            double[] x = {0}, y = {0};
            BufferedImage was = glass(false, zoom, x), is = glass(true, zoom, y);
            int most = 0, differ = 0;
            for (int i = 0; i < 1900 * 1060; i++) {
                int p = was.getRGB(i % 1900, i / 1900), q = is.getRGB(i % 1900, i / 1900), d = 0;
                for (int k = 0; k < 24; k += 8) {
                    d = Math.max(d, Math.abs((p >> k & 255) - (q >> k & 255)));
                }
                most = Math.max(most, d);
                differ += d > 3 ? 1 : 0;
            }
            System.out.printf("a long line at zoom %.2f: %.1f ms at once, %.1f in strips; furthest off %d of 255, %d pixels off by more than 3%n", zoom, x[0], y[0], most, differ);
            check(most <= 24 && differ < 200, "in strips it looks the same");
        }
        behind();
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
