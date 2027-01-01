// needs module: brushLab
package org.alchemy.core;

import java.awt.Color;
import java.awt.event.MouseEvent;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** A node brush under the pen: it draws, moves, undoes, clears and keeps to what it was when the pen went down */
public class GraphStrokeCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static final Color MINE = new Color(0x3090C0);
    /** a ribbon that swells with the kick, on a layer of its own */
    static final String SWELL = "nodebrush = 1\nnode k src-kick 0 0\nnode c curve 0 0\nset c.lo = 0.5\nset c.hi = 1.5\nwire k.o -> c.a\nnode pen pen 0 0\nnode r ribbon 0 0\nset r.width = 20\n"
            + "wire c.o -> r.width\nwire pen.o -> r.a\nnode l layer 0 0\nwire r.o -> l.a\nnode m mine 0 0\nwire m.o -> l.c\nnode out brush 0 0\nwire l.o -> out.1\n";
    /** a ribbon that never moves by itself; %s: more */
    static final String STILL = "nodebrush = 1\nnode pen pen 0 0\nnode r ribbon 0 0\nset r.width = 20\nwire pen.o -> r.a\nnode l layer 0 0\nwire r.o -> l.a\nnode out brush 0 0\nwire l.o -> out.1\n";

    static Field field(Object o, String name) throws Exception {
        Field f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    /** a private canvas with the brush on it, a clock and music the check sets */
    static final class Bench {

        final AlcPreviewSandbox box;
        final GraphRunCheck.Fake music = new GraphRunCheck.Fake();
        final Method animate;
        static long now = 1000000;

        Bench(AlcModule lab, String name, String text) throws Exception {
            AlcTime.setVirtual(now += 16);
            box = AlcPreviewSandbox.create(lab, 640, 400);
            box.canvas.setColor(MINE);
            box.canvas.setSecondColor(new Color(0xF0A040));
            box.canvas.setAlpha(255);
            brush(name, text);
            field(box.module, "heard").set(box.module, music);
            animate = box.module.getClass().getDeclaredMethod("animate");
            animate.setAccessible(true);
        }

        static void brush(String name, String text) {
            AlcRecipes.sandboxRecipe = AlcRecipe.ofGraph(name, AlcGraph.read(text));
        }

        void pen(int k, float pressure) {
            float t = k / 40f;
            AlcTime.setVirtual(now += 16);
            unpaced();   // a busy machine must not decide which points are drawn as they come
            box.pen(k == 0 ? MouseEvent.MOUSE_PRESSED : MouseEvent.MOUSE_DRAGGED, 96 + 448 * t, 200 - 100 * (float) Math.sin(t * Math.PI * 2), pressure);
        }

        private void unpaced() {
            try {
                ListShapesCheck.unpaced(box.module);
            } catch (Exception ex) {
                throw new IllegalStateException(ex);
            }
        }

        void lift() {
            AlcTime.setVirtual(now += 16);
            box.pen(MouseEvent.MOUSE_RELEASED, 544, 200, 1);
        }

        void stroke() {
            for (int k = 0; k <= 40; k++) {
                pen(k, 1);
            }
            lift();
        }

        void frame() throws Exception {
            AlcTime.setVirtual(now += 100);
            ListShapesCheck.unpaced(box.module);
            box.enter();
            try {
                animate.invoke(box.module);
            } finally {
                box.exit();
            }
        }

        void frames(int k) throws Exception {
            for (int i = 0; i < k; i++) {
                frame();
            }
        }

        List<AlcShape> shapes() {
            return box.canvas.shapes;
        }

        String print() throws Exception {
            return ListShapesCheck.print(box.canvas);
        }

        List<?> strokes(String which) throws Exception {
            return (List<?>) field(box.module, which).get(box.module);
        }

        void close() {
            AlcRecipes.sandboxRecipe = null;
            box.dispose();
            AlcTime.setVirtual(-1);
        }
    }

    /** how much of a shape there is on an upright line */
    static double thick(Bench b, int i, double x) {
        java.awt.geom.Area a = new java.awt.geom.Area(b.shapes().get(i).getPath());
        a.intersect(new java.awt.geom.Area(new java.awt.geom.Rectangle2D.Double(x, 0, 0.5, 400)));
        return a.getBounds2D().getHeight();
    }

    static double tall(AlcShape s) {
        return s.getPath().getBounds2D().getHeight();
    }

    static void check(AlcModule lab) throws Exception {
        // ---- drawing, moving, taking away
        Bench b = new Bench(lab, "Swell", SWELL);
        b.pen(0, 1);
        for (int k = 1; k < 20; k++) {
            b.pen(k, 1);
        }
        int half = b.box.canvas.createShapes.size();
        double w = half == 0 ? 0 : b.box.canvas.createShapes.get(0).getPath().getBounds2D().getWidth();
        need(half == 1 && w > 180 && w < 260, "it draws while the pen is down (" + half + " shape, " + w + " wide)");
        for (int k = 20; k <= 40; k++) {
            b.pen(k, 1);
        }
        b.lift();
        need(b.shapes().size() == 1 && b.box.canvas.createShapes.isEmpty(), "the pen lifts: one shape on the canvas");
        AlcShape s = b.shapes().get(0);
        need(MINE.getRGB() == s.getColor().getRGB() && s.getAlpha() == 255 && s.getStyle() == AlcConstants.STYLE_FILL && s.getGradientPaint() == null, "a plain filled shape in your colour (" + s.getColor() + ")");
        b.frame();
        double quiet = tall(s);
        b.music.set("Kick", 1);
        b.frames(3);
        double loud = tall(s);
        need(loud > quiet + 8, "it swells with the kick (" + quiet + " > " + loud + ")");
        List<AlcShape> undone = new ArrayList<AlcShape>(b.shapes());
        b.shapes().clear();
        b.frame();
        need(b.strokes("live").isEmpty() && !((AlcUndone<?>) field(b.box.module, "undone").get(b.box.module)).isEmpty(), "undone: it stops, and waits for a Redo");
        b.music.set("Kick", 0);
        b.shapes().addAll(undone);
        b.frames(20);
        need(tall(s) < quiet + 1 && b.strokes("live").size() == 1, "redone: it moves again (" + tall(s) + ")");
        b.stroke();
        b.box.clear();
        b.music.set("Kick", 1);
        b.frames(3);
        need(b.shapes().isEmpty() && b.strokes("live").isEmpty(), "Clear leaves nothing running");
        b.close();

        // ---- edited while the pen is down
        b = new Bench(lab, "Edited", STILL);
        for (int k = 0; k < 20; k++) {
            b.pen(k, 1);
        }
        Bench.brush("Edited", STILL + "node r2 ribbon 0 0\nset r2.width = 60\nwire pen.o -> r2.a\nnode l2 layer 0 0\nwire r2.o -> l2.a\nwire l2.o -> out.2\n");
        for (int k = 20; k <= 40; k++) {
            b.pen(k, 1);
        }
        b.lift();
        need(b.shapes().size() == 1, "a layer added while the pen is down waits for the next stroke");
        b.stroke();
        need(b.shapes().size() == 3, "the next stroke has it");
        // ---- a quiet room
        b.frame();
        Object one = b.strokes("live").get(0);
        long laid = field(one, "laidAt").getLong(one);
        b.music.set("Kick", 1);
        b.frames(5);
        need(field(one, "laidAt").getLong(one) == laid, "nothing in it moves: it is never laid out again");
        b.close();

        // ---- shapes a lower layer needs later go under the ones above
        b = new Bench(lab, "Late", "nodebrush = 1\nnode k src-kick 0 0\nnode pen pen 0 0\nnode r ribbon 0 0\nset r.width = 60\nwire pen.o -> r.a\nnode sp spectrum 0 0\nwire k.o -> sp.spread\nnode l layer 0 0\n"
                + "wire r.o -> l.a\nwire sp.o -> l.c\nnode r2 ribbon 0 0\nset r2.width = 10\nwire pen.o -> r2.a\nnode l2 layer 0 0\nwire r2.o -> l2.a\nnode out brush 0 0\nwire l.o -> out.1\nwire l2.o -> out.2\n");
        b.stroke();
        b.stroke();
        need(b.shapes().size() == 4, "no spread: one shape a layer (" + b.shapes().size() + ")");
        AlcShape top1 = b.shapes().get(1), top2 = b.shapes().get(3);
        b.music.set("Kick", 1);
        b.frames(3);
        List<AlcShape> all = b.shapes();
        need(all.size() > 10 && all.indexOf(top1) == all.size() / 2 - 1 && all.indexOf(top2) == all.size() - 1 && b.box.canvas.createShapes.isEmpty(),
                "new colours in the back layer go under the front layer, in their own stroke (" + all.size() + ", front at " + all.indexOf(top1) + " and " + all.indexOf(top2) + ")");
        b.music.set("Kick", 0);
        b.frames(20);
        int shown = 0;
        for (AlcShape q : b.shapes()) {
            shown += q.getPath().getCurrentPoint() == null ? 0 : 1;
        }
        need(shown == 4, "they empty when the colours go (" + shown + " still show)");
        b.close();

        // ---- a layer with nothing to show yet
        b = new Bench(lab, "Hidden", "nodebrush = 1\nnode k src-kick 0 0\nnode pen pen 0 0\nnode r ribbon 0 0\nset r.width = 30\nwire k.o -> r.width\nwire pen.o -> r.a\nnode l layer 0 0\nwire r.o -> l.a\nnode out brush 0 0\nwire l.o -> out.1\n");
        b.stroke();
        b.frames(3);
        b.music.set("Kick", 1);
        b.frames(3);
        need(b.shapes().size() == 1 && tall(b.shapes().get(0)) > 200, "drawn in silence with nothing to show, it appears with the music");
        b.close();

        // ---- pins
        String pinned = STILL + "node p pin 0 0\nset p.v = 1\nset p.affects = %s\nwire p.o -> r.width\n";
        b = new Bench(lab, "Pinned", String.format(pinned, "all"));
        b.stroke();
        b.frame();
        double was = tall(b.shapes().get(0));
        AlcGraphPins.of("Pinned").set("p", 2);
        b.frame();
        need(tall(b.shapes().get(0)) > was + 10, "a pin for all strokes moves the ones already drawn (" + was + " > " + tall(b.shapes().get(0)) + ")");
        // renamed: the next strokes are another brush's
        Bench.brush("Renamed", String.format(pinned, "all"));
        b.stroke();
        b.frame();
        String before = ListShapesCheck.print(b.box.canvas);
        double first = tall(b.shapes().get(0));
        AlcGraphPins.of("Renamed").set("p", 0.5f);
        b.frame();
        need(tall(b.shapes().get(0)) == first && !before.equals(b.print()), "renamed, then its pin moved: old strokes stay, new ones follow");
        b.close();
        b = new Bench(lab, "New only", String.format(pinned, "new"));
        b.stroke();
        AlcGraphPins.of("New only").set("p", 2);
        b.frames(2);
        need(Math.abs(tall(b.shapes().get(0)) - was) < 0.01, "a pin for new strokes leaves drawn ones alone");
        b.stroke();
        need(tall(b.shapes().get(1)) > was + 10, "and the next stroke has it");
        b.close();

        // ---- a pin turned while the line is drawn
        String turned = String.format(pinned, "drawn");
        b = new Bench(lab, "As drawn", turned);
        for (int k = 0; k <= 40; k++) {
            if (k == 20) {
                AlcGraphPins.of("As drawn").set("p", 2);
            }
            b.pen(k, 1);
        }
        b.lift();
        b.frames(2);
        double thin = thick(b, 0, 115), wide = thick(b, 0, 525);
        need(thin > 5 && Math.abs(wide / thin - 2) < 0.1, "a pin turned while you draw changes the line from there on (" + thin + ", " + wide + ")");
        AlcGraphPins.of("As drawn").set("p", 0.5f);
        b.frames(2);
        need(thick(b, 0, 525) == wide && thick(b, 0, 115) == thin, "and leaves it alone once it is drawn");
        b.close();
        // a living drawing gives the brush the turns the stroke was drawn with, wherever the pin stands now
        b = new Bench(lab, "As drawn", turned);
        b.box.turned.put("p", 1f);
        for (int k = 0; k <= 40; k++) {
            if (k == 20) {
                b.box.turned.put("p", 2f);
            }
            b.pen(k, 1);
        }
        b.lift();
        need(thick(b, 0, 525) == wide && thick(b, 0, 115) == thin, "drawn again from a living drawing, it comes out the same");
        b.close();

        // ---- a pen that reports its pressure late
        b = new Bench(lab, "Pressure", STILL + "node pr src-pressure 0 0\nwire pr.o -> r.width\n");
        field(b.box.canvas, "penType").setInt(b.box.canvas, AlcConstants.PEN_STYLUS);
        for (int k = 0; k < 6; k++) {
            b.pen(k, 0);
        }
        need(b.box.canvas.createShapes.isEmpty(), "no pressure yet: nothing is drawn");
        for (int k = 6; k <= 40; k++) {
            b.pen(k, 0.25f);
        }
        b.lift();
        float[] ps = (float[]) field(b.strokes("live").get(0), "ps").get(b.strokes("live").get(0));
        need(b.shapes().size() == 1 && ps[0] == 0.25f && b.shapes().get(0).getPath().getBounds2D().getMinX() > 92, "the first points take the first real pressure (" + ps[0] + ")");
        b.close();

        // ---- the pen's own nodes, with frames between its reports
        b = new Bench(lab, "Own pressure", STILL + "node pc pencurve 0 0\nwire pc.o -> r.width\n");
        Field type = field(b.box.canvas, "penType");
        type.setInt(b.box.canvas, AlcConstants.PEN_STYLUS);
        for (int k = 0; k <= 20; k++) {
            b.pen(k, 0.25f);
            type.setInt(b.box.canvas, AlcConstants.PEN_CURSOR);   // between two reports it can say mouse
            b.frame();
            type.setInt(b.box.canvas, AlcConstants.PEN_STYLUS);
        }
        Object own = b.strokes("live").get(0);
        float[] raw = (float[]) field(own, "raw").get(own);
        int n = field(own, "n").getInt(own);
        float top = 0;
        for (int i = 0; i < n; i++) {
            top = Math.max(top, raw[i]);
        }
        need(n > 20 && raw[0] == 0.5f && top == 0.5f, "the pen's own pressure, no spikes between its reports: " + raw[0] + " to " + top);
        b.box.canvas.sandboxPressure = 0.81f;
        b.frame();
        need(field(own, "n").getInt(own) == n && Math.abs(raw[n - 1] - 0.9f) < 1e-3 && raw[n - 2] == 0.5f, "pressing harder without moving counts there: " + raw[n - 1]);
        b.lift();
        b.close();
        b = new Bench(lab, "Rest", STILL + "node dw dwell 0 0\nset dw.spread = 40\nwire dw.o -> r.width\n");
        for (int k = 0; k <= 20; k++) {
            b.pen(k, 1);
        }
        b.frame();
        double still = b.box.canvas.createShapes.get(0).getPath().getBounds2D().getMaxX();
        b.frames(12);
        double after = b.box.canvas.createShapes.get(0).getPath().getBounds2D().getMaxX();
        b.lift();
        String rested = ListShapesCheck.print(b.box.canvas);
        b.frames(5);
        need(after > still + 3, "Dwell grows on the canvas while the pen is held still: " + still + " > " + after);
        need(rested.equals(b.print()) && b.shapes().size() == 1, "and stays as it was when the pen lifted");
        b.close();

        // ---- Fill on the toolbar is for list brushes
        b = new Bench(lab, "No fill", STILL);
        field(b.box.module, "fillMode").setInt(b.box.module, 1);
        b.stroke();
        need(b.shapes().size() == 1, "the toolbar's Loop fill leaves a node brush alone");
        b.close();
        // ---- as drawn
        b = new Bench(lab, "As drawn", STILL + "node k src-kick 0 0\nset k.when = drawn\nwire k.o -> r.width\n");
        for (int k = 0; k <= 40; k++) {
            b.music.set("Kick", k < 20 ? 0.1f : 1);
            b.pen(k, 1);
        }
        b.lift();
        b.music.set("Kick", 0);
        String then = b.print();
        b.frames(4);
        AlcShape d = b.shapes().get(0);
        double l = d.getPath().createTransformedShape(null).getBounds2D().getMinX(), r = d.getPath().getBounds2D().getMaxX();
        need(then.equals(b.print()) && 96 - l < 3 && d.getPath().contains(432, 306) && !d.getPath().contains(208, 106), "music kept as it was drawn: thin then wide, and it stays (" + l + " to " + r + ")");
        b.close();
    }

    static int points(AlcCanvas c) {
        int n = 0;
        for (AlcShape s : c.shapes) {
            for (java.awt.geom.PathIterator it = s.getPath().getPathIterator(null); !it.isDone(); it.next()) {
                n++;
            }
        }
        return n;
    }

    /** frames come late: old strokes give up lines, and what is saved has all of them */
    static void guard(AlcModule lab) throws Exception {
        String text = "nodebrush = 1\nnode pen pen 0 0\nnode k src-level 0 0\nnode x rays 0 0\nset x.spacing = 4\nset x.length = 40\nnode l layer 0 0\nnode out brush 0 0\nwire pen.o -> x.a\nwire k.o -> x.length\nwire x.o -> l.a\nwire l.o -> out.1\n";
        Bench b = new Bench(lab, "guard", text);
        try {
            b.music.set("Level", 0.8f);
            for (int i = 0; i < 4; i++) {
                b.stroke();
            }
            b.frames(3);
            int whole = points(b.box.canvas);
            field(b.box.module, "easeAlways").set(b.box.module, true);
            AlcLabPace.Ease e = (AlcLabPace.Ease) field(b.box.module, "ease").get(b.box.module);
            for (int i = 0; i < 40; i++) {
                b.music.set("Level", 0.7f + 0.1f * (i % 2));
                b.frame();   // 100 ms apart: far too late
            }
            int less = points(b.box.canvas);
            need(whole > 1000 && less < whole * 0.6 && less > whole * 0.2, "late frames thin the old strokes out: " + whole + " points, then " + less);
            need(e.part(3, 4) == 1, "...the newest keeps all of its lines");
            b.box.enter();
            try {
                AlcLabPace.full();
            } finally {
                b.box.exit();
            }
            need(Math.abs(points(b.box.canvas) - whole) < whole * 0.02, "what is saved has all of it: " + points(b.box.canvas));
            field(b.box.module, "easeAlways").set(b.box.module, false);
            b.frames(12);
            need(Math.abs(points(b.box.canvas) - whole) < whole * 0.02, "and with nothing late it is all there: " + points(b.box.canvas));
            field(b.box.module, "easeAlways").set(b.box.module, true);
            for (int i = 0; i < 40; i++) {
                b.music.set("Level", 0.7f + 0.1f * (i % 2));
                b.frame();
            }
            less = points(b.box.canvas);
            b.box.enter();
            try {
                java.lang.reflect.Method m = b.box.module.getClass().getDeclaredMethod("bake");
                m.setAccessible(true);
                m.invoke(b.box.module);
            } finally {
                b.box.exit();
            }
            need(less < whole * 0.6 && Math.abs(points(b.box.canvas) - whole) < whole * 0.02, "frozen strokes keep all of their lines for good: " + less + ", then " + points(b.box.canvas));
        } finally {
            b.close();
        }
    }

    public static void main(String[] args) throws Exception {
        final AlcModule lab = ListShapesCheck.lab();
        javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                try {
                    check(lab);
                    guard(lab);
                } catch (Throwable ex) {
                    ex.printStackTrace(System.out);
                    need(false, "it ran to the end");
                }
            }
        });
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
