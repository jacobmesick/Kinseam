package org.alchemy.core;

import java.awt.Color;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;

/** Puppets: the parts and their joints, the signals between them, text and back, an SVG taken apart */
public class PuppetCheck {

    static int fails = 0;

    static void ok(boolean b, String what) {
        System.out.println((b ? "ok   " : "FAIL ") + what);
        fails += b ? 0 : 1;
    }

    static boolean near(double a, double b, double e) {
        return Math.abs(a - b) < e;
    }

    static final float[] LEVEL = {0};
    static final AlcPuppetRig.Source SRC = new AlcPuppetRig.Source() {

        public float signal(String name) {
            return LEVEL[0];
        }
    };

    static AlcPuppet.Node box(AlcPuppet p, String name, int x, int y, int w, int h, float px, float py) {
        List<AlcPuppet.Art> l = new ArrayList<AlcPuppet.Art>();
        l.add(new AlcPuppet.Art(AlcSvg.parsePath("M" + x + " " + y + "h" + w + "v" + h + "h" + -w + "z"), Color.RED, 255));
        return p.addPart(name, l, px, py);
    }

    static double t = 0;

    static void run(AlcPuppetRig r, AlcPuppet p, int frames) {
        for (int i = 0; i < frames; i++) {
            r.step(p, SRC, t += 1 / 60.0, 1 / 60f);
        }
    }

    static Point2D at(AlcPuppetRig r, AlcPuppet.Node n, double x, double y) {
        return r.state(n.id).m.transform(new Point2D.Double(x, y), null);
    }

    public static void main(String[] a) throws Exception {
        AlcPuppet p = new AlcPuppet();
        AlcPuppet.Node arm = box(p, "Arm", 100, 90, 200, 20, 100, 100), hand = box(p, "Hand", 300, 90, 60, 20, 300, 100);
        AlcPuppet.Node j = p.join(hand, arm, 0);
        AlcPuppetRig r = new AlcPuppetRig();
        run(r, p, 5);
        ok(r.state(arm.id).m.isIdentity() && at(r, hand, 330, 100).distance(330, 100) < 0.01, "at rest every part is where it was drawn");

        arm.set("turn", 90);
        run(r, p, 60);
        ok(at(r, arm, 300, 100).distance(100, 300) < 0.5, "a part turns round its pivot");
        ok(at(r, hand, 360, 100).distance(100, 360) < 0.5, "the part on it goes along and turns with it");
        j.set("follow", 0);
        run(r, p, 60);
        ok(at(r, hand, 360, 100).distance(160, 300) < 0.5, "Follow 0: it hangs on but keeps its own turn");
        j.set("follow", 100);
        j.set("reach", 40);
        run(r, p, 60);
        ok(at(r, hand, 300, 100).distance(100, 340) < 0.5, "Reach pushes it away from its parent");
        j.set("reach", 0);
        arm.set("grow", 100);
        run(r, p, 60);
        ok(at(r, hand, 360, 100).distance(100, 620) < 1, "Grow takes the parts on it along");
        p.movement = 0;
        run(r, p, 90);
        ok(at(r, hand, 360, 100).distance(360, 100) < 0.5, "Movement 0: all at rest");
        p.movement = 100;
        arm.set("grow", 0);
        arm.set("turn", 0);

        AlcPuppet.Node kick = p.add("signal", "Kick", 0, 0);
        p.wire(kick, hand, "turn");
        ok(hand.get("turn") == 30, "plugged into a setting at 0, it gets a range to move in");
        LEVEL[0] = 0;
        run(r, p, 60);
        double quiet = r.state(hand.id).r;
        LEVEL[0] = 1;
        run(r, p, 60);
        ok(near(quiet, 0, 1e-3) && near(r.state(hand.id).r, Math.toRadians(30), 1e-2), "the setting is its slider times the signal");
        AlcPuppet.Node curve = p.add("curve", "", 0, 0), fall = p.add("fall", "", 0, 0), delay = p.add("delay", "", 0, 0), math = p.add("math", "", 0, 0);
        curve.set("lo", 50);
        curve.set("hi", -100);
        fall.set("ms", 1000);
        delay.set("ms", 200);
        p.wire(kick, curve, "a");
        p.wire(kick, fall, "a");
        p.wire(kick, delay, "a");
        p.wire(fall, math, "a");
        p.wire(curve, math, "b");
        math.op = "subtract";
        LEVEL[0] = 0;
        run(r, p, 1);
        ok(near(r.value(curve.id), 0.5, 1e-6), "Curve at rest");
        run(r, p, 200);
        LEVEL[0] = 1;
        run(r, p, 1);
        ok(near(r.value(curve.id), -1, 1e-6) && near(r.value(math.id), 2, 1e-6) && r.value(delay.id) == 0, "Curve at full, Math, and Delay waits");
        LEVEL[0] = 0;
        run(r, p, 6);
        ok(r.value(fall.id) > 0.6 && r.value(fall.id) < 1, "Fall falls slowly");
        run(r, p, 7);
        ok(r.value(delay.id) == 0, "Delay is as short as the hit was");
        boolean came = false;
        LEVEL[0] = 1;
        for (int i = 0; i < 20; i++) {
            run(r, p, 1);
            came |= r.value(delay.id) == 1 && i >= 10 && i <= 13;
        }
        ok(came, "Delay gives it on 200 ms later");
        LEVEL[0] = 0;

        // loose: it overshoots, then settles; and never flies off
        j.set("swing", 90);
        p.unwire(hand, "turn");
        hand.set("turn", 0);
        run(r, p, 300);
        arm.set("up", 300);
        double most = 0;
        for (int i = 0; i < 60; i++) {
            run(r, p, 1);
            most = Math.max(most, Math.abs(r.state(hand.id).r));
        }
        run(r, p, 900);
        ok(most > 0.1 && most <= 2.41 && Math.abs(r.state(hand.id).r) < 0.02, "Swing: a loose part lags, swings and settles (" + most + ")");
        AffineTransform same = r.state(hand.id).m;
        run(r, p, 3);
        ok(same == r.state(hand.id).m, "standing still, nothing has to be drawn again");

        // rules
        ok(p.why(hand, j, "parent") != null && p.why(kick, hand, "joint") != null && p.why(arm, hand, "joint") != null, "loops and wrong plugs are refused");
        ok(p.unique("arm", null).equals("arm 2") && p.unique("a|b/c", null).equals("a b c"), "names are one of a kind, and safe");
        ok(p.holder(hand) == hand, "strokes stay on their part");
        hand.hold = false;
        ok(p.holder(hand) == arm, "or go to its parent");
        ok(arm.mask().near(200, 100, 0) && !arm.mask().near(200, 130, 0) && arm.mask().near(200, 130, 30), "the pen finds a part, a little beside it too");

        // text
        hand.seen = true;
        String s = p.write();
        AlcPuppet q = AlcPuppet.read(s);
        ok(q.write().equals(s), "written and read back, the same");
        ok(q.part(hand.uid) != null && q.part(hand.uid).seen && !q.part(hand.uid).hold, "parts keep who they are");
        AlcPuppet bad = AlcPuppet.read("puppet=1\nnode=1|nonsense|x|0|0\nnode=2|part|A|NaN|0\nnode=3|part|B|0|0\npart=zz|1|1|true|true\nart=ff|300|1|M 0 0 L 9 9 L 0 9 Z\n"
                + "node=4|joint|J|0|0\nwire=3|4|parent\nwire=4|3|joint\nwire=9|9|a\nset=swing|9999\nnode=5|part|C|0|0\n<script>\n");
        ok(bad.nodes.size() == 2 && bad.wires.size() == 1 && bad.named("J").get("swing") == 100, "a damaged puppet: what can be read is kept, loops never");
        boolean no = false;
        try {
            AlcPuppet.read("hello");
        } catch (java.io.IOException e) {
            no = true;
        }
        ok(no, "something else is not a puppet");
        int n = p.nodes.size();
        p.merge(q);
        ok(p.parts().size() == 2, "the same puppet brought in again has the same parts");
        AlcPuppet moth = AlcPuppetMaker.sample("Moth", 1920, 1080);
        p.merge(moth);
        ok(p.parts().size() == 9 && p.nodes.size() >= n + moth.nodes.size() && AlcPuppet.read(p.write()).nodes.size() == p.nodes.size(), "two puppets side by side");

        // the ready-made ones and new dances hold together under any music
        java.util.Random rnd = new java.util.Random(7);
        for (String name : AlcPuppetMaker.SAMPLES) {
            AlcPuppet z = AlcPuppetMaker.sample(name, 1280, 720);
            boolean fine = z.box().getWidth() < 1000 && z.box().getHeight() < 720;
            for (int d = 0; d < 12; d++) {
                AlcPuppetRig y = new AlcPuppetRig();
                for (int i = 0; i < 400; i++) {
                    LEVEL[0] = rnd.nextInt(20) == 0 ? 1 : LEVEL[0] * 0.85f;
                    y.step(z, SRC, t += 1 / 60.0, rnd.nextInt(50) == 0 ? 0.4f : 1 / 60f);
                    for (AlcPuppet.Node q1 : z.parts()) {
                        double[] m = new double[6];
                        y.state(q1.id).m.getMatrix(m);
                        for (double v : m) {
                            fine &= Math.abs(v) < 1e4;
                        }
                    }
                }
                AlcPuppetMaker.surprise(z, rnd);
                fine &= AlcPuppet.read(z.write()).wires.size() == z.wires.size();
            }
            ok(fine, name + " and 12 new dances for it");
        }

        // an SVG, taken apart
        String svg = "<svg xmlns='http://www.w3.org/2000/svg' xmlns:inkscape='http://www.inkscape.org/namespaces/inkscape'><defs><rect width='9' height='9'/></defs><g><g id='Body_main'>"
                + "<rect x='100' y='100' width='200' height='300' fill='#336699'/><rect x='120' y='120' width='20' height='20'/></g>"
                + "<path inkscape:label='Left-arm' d='M280 150h150v40h-150z' fill='red'/><circle id='eye' cx='200' cy='150' r='10' fill='#fff'/></g></svg>";
        AlcSvg.Doc d = AlcSvg.doc(new ByteArrayInputStream(svg.getBytes("UTF-8")), 0);
        AlcPuppet v = AlcPuppetMaker.fromSvg(d, true, "file", 800, 600);
        AlcPuppet.Node body = v.named("Body main"), left = v.named("Left arm"), eye = v.named("eye");
        ok(v.parts().size() == 3 && body != null && left != null && eye != null, "each piece of the file is a part, by its name");
        ok(body.art.size() == 2 && v.parent(left) == body && v.parent(eye) == body && v.parent(body) == null, "the smaller ones hang on the biggest");
        ok(!eye.hold && left.hold, "strokes over an eye belong to the body");
        ok(body.mask().near(left.px, left.py, 1) && left.mask().near(left.px, left.py, 1), "the pivot is where they touch");
        ok(AlcPuppetMaker.fromSvg(d, false, "file", 800, 600).parts().size() == 1, "or the whole file is one part");

        // drawn with the pen
        List<Point2D.Float> loop = new ArrayList<Point2D.Float>(), line = new ArrayList<Point2D.Float>();
        for (int i = 0; i < 40; i++) {
            loop.add(new Point2D.Float((float) (500 + 60 * Math.cos(i * Math.PI / 20)), (float) (300 + 60 * Math.sin(i * Math.PI / 20))));
            line.add(new Point2D.Float(550 + i * 5, 300));
        }
        AlcPuppet w = new AlcPuppet();
        AlcPuppet.Node o = AlcPuppetMaker.drawn(w, loop, null, Color.BLUE, 20), i = AlcPuppetMaker.drawn(w, line, o, Color.BLUE, 20);
        ok(o != null && o.mask().near(500, 300, 0) && near(o.px, 500, 3), "a loop is a shape");
        ok(i != null && w.parent(i) == o && near(i.px, 550, 1) && i.mask().near(700, 305, 0), "a line is a limb, hung on by its end");
        ok(AlcPuppetMaker.drawn(w, loop.subList(0, 2), null, Color.BLUE, 20) == null, "a dot is nothing");

        // a MIDI knob takes a setting over where it stands, and a pad works the switches
        AlcPuppets u = AlcPuppets.get();
        u.replace("test", AlcPuppetMaker.sample("Moth", 1024, 640));
        AlcPuppet.Node wing = u.puppet().named("Left upper wing");
        AlcPuppet.Setting grow = wing.t.setting("grow");
        AlcMidiMap map = AlcMidiMap.get();
        int knob = AlcMidi.CC + 21;
        map.bind(AlcPuppets.keyOf(wing, grow), knob);
        map.bind(AlcPuppets.key("Paint on: Left upper wing"), 40);
        map.bind(AlcPuppets.key("Hide layers"), 41);
        map.bind(AlcPuppets.key("Left upper wing: Audience sees"), 42);
        map.handle(knob, 127, 0, "test");
        map.handle(knob, 120, 0, "test");
        ok(u.puppet().named("Left upper wing").get("grow") == 0, "a knob far from the setting doesn't make it jump");
        for (int k = 115; k > 20; k -= 9) {
            map.handle(knob, k, 0, "test");
        }
        int had = u.puppet().named("Left upper wing").get("grow");
        ok(had < 0, "once it has passed it, it has it (" + had + ")");
        map.handle(40, 100, 0, "test");
        map.handle(41, 100, 0, "test");
        map.handle(42, 100, 0, "test");
        ok("Left upper wing".equals(u.onlyName()) && u.isHidden() && u.puppet().named("Left upper wing").seen, "pads: paint on a layer, hide the layers, show one to the audience");
        map.handle(40, 0, 0, "test");
        map.handle(40, 100, 0, "test");
        ok(u.only() == AlcPuppets.WHOLE, "the same pad again: the whole puppet");
        // the order, flips and symmetry, on pads too
        String[] pads = {"Left upper wing: To front", "Left upper wing: To back", "Left upper wing: Flip across", "Symmetry", "To front", "Left upper wing: Forward"};
        for (int k = 0; k < pads.length; k++) {
            map.bind(AlcPuppets.key(pads[k]), 50 + k);
        }
        String id = wing.uid;
        int all = u.puppet().layers().size(), px = Math.round(u.puppet().part(id).px);
        map.handle(50, 100, 0, "test");
        ok(u.puppet().layers().indexOf(id) == all - 1 && u.puppet().parent(u.puppet().part(id)) == u.puppet().named("Body"), "pads: to the front, still hung on the body");
        map.handle(51, 100, 0, "test");
        ok(u.puppet().layers().indexOf(id) == 0, "to the back, under the background's strokes");
        map.handle(55, 100, 0, "test");
        ok(u.puppet().layers().indexOf(id) == 1, "one place forward");
        u.chooseLayer(u.puppet().named("Left feeler").uid);
        map.handle(54, 100, 0, "test");
        ok(u.puppet().layers().get(all - 1).equals(u.puppet().named("Left feeler").uid), "To front: the layer chosen");
        map.handle(52, 100, 0, "test");
        ok(u.puppet().part(id).flipX && Math.round(u.puppet().part(id).px) == px, "flipped, on the same pivot");
        map.handle(52, 0, 0, "test");
        map.handle(52, 100, 0, "test");
        ok(!u.puppet().part(id).flipX, "the same pad again: as it was");
        map.handle(53, 100, 0, "test");
        ok(u.symmetry(), "symmetry on");
        map.handle(53, 0, 0, "test");
        map.handle(53, 100, 0, "test");
        ok(!u.symmetry(), "and off");
        map.bind(AlcPuppets.key("Left upper wing: Flutter with the music"), 57);
        AlcPuppet.Node jt = u.puppet().joint(u.puppet().part(id));
        int beats = jt.get("flutter");
        map.handle(57, 100, 0, "test");
        map.handle(57, 0, 0, "test");
        ok(beats > 0 && u.puppet().node(jt.id).get("flutter") == 0, "a pad stops the flutter");
        map.handle(57, 100, 0, "test");
        ok(u.puppet().node(jt.id).get("flutter") > 0 && u.puppet().source(u.puppet().node(jt.id), "speed") != null, "and starts it, led by the music");
        AlcPuppet p2 = u.puppet();
        ok(p2.mate(p2.part(id)) == p2.named("Right upper wing") && p2.mate(p2.named("Body")) == p2.named("Body"), "the other wing is found, a part in the middle is its own other side");
        u.edit("Rename", null, new Runnable() {

            public void run() {
                AlcPuppets.get().puppet().named("Left upper wing").name = "Big wing";
            }
        });
        ok(map.allBindings().containsKey(AlcPuppets.key("Big wing: Grow")) && !map.allBindings().containsKey(AlcPuppets.key("Left upper wing: Grow")), "a new name keeps its knobs");
        u.replace("test", new AlcPuppet());
        u.replace("test", AlcPuppetMaker.sample("Eel", 1024, 640));
        ok(u.active() && map.allBindings().containsKey(AlcPuppets.key("Big wing: Grow")), "another puppet leaves them in peace");
        System.exit(fails == 0 ? 0 : 1);
    }
}
