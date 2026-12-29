package org.alchemy.core;

import java.awt.Point;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import javax.swing.SwingUtilities;

/** The Puppets window's nodes in the Brush Lab's look: the main road, sockets on the title line, wired settings in words. */
public class PuppetLookCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        fails += ok ? 0 : 1;
    }

    static void mouse(AlcPuppetNodes v, int id, Point p) {
        boolean down = id != MouseEvent.MOUSE_MOVED;
        v.dispatchEvent(new MouseEvent(v, id, System.currentTimeMillis(), down ? InputEvent.BUTTON1_DOWN_MASK : 0, p.x, p.y, 1, false, down ? MouseEvent.BUTTON1 : 0));
    }

    static void drag(AlcPuppetNodes v, Point a, Point b) {
        mouse(v, MouseEvent.MOUSE_PRESSED, a);
        for (int i = 1; i <= 6; i++) {
            mouse(v, MouseEvent.MOUSE_DRAGGED, new Point(a.x + (b.x - a.x) * i / 6, a.y + (b.y - a.y) * i / 6));
        }
        mouse(v, MouseEvent.MOUSE_RELEASED, b);
    }

    static AlcPuppet.Node named(AlcPuppet p, String name) {
        for (AlcPuppet.Node n : p.nodes) {
            if (n.title().equals(name)) {
                return n;
            }
        }
        return null;
    }

    static void check() {
        AlcPuppets u = AlcPuppets.get();
        AlcPuppet moth = AlcPuppetMaker.sample("Moth", 1920, 1080);
        String text = moth.write();
        Map<Integer, float[]> at = new HashMap<Integer, float[]>();
        for (AlcPuppet.Node n : moth.nodes) {
            at.put(n.id, new float[]{n.x, n.y});
        }
        u.replace("Test", moth);
        AlcPuppetNodes v = new AlcPuppetNodes();
        v.setSize(1500, 900);
        BufferedImage im = new BufferedImage(1500, 900, BufferedImage.TYPE_INT_RGB);
        v.paint(im.getGraphics());
        AlcPuppet p = u.puppet();
        need(p.write().equals(text), "looking at a puppet changes nothing in it");
        for (AlcPuppet.Node n : p.nodes) {
            for (AlcPuppet.Node o : p.nodes) {
                if (o.id > n.id && Math.abs(o.x - n.x) < AlcPuppet.WIDE && n.y < o.y + u.puppet().high(o) && o.y < n.y + u.puppet().high(n)) {
                    need(false, n.title() + " and " + o.title() + " lie on each other");
                }
            }
        }

        need(AlcPuppetNodes.kind(AlcPuppet.PART) != AlcPuppetNodes.kind(AlcPuppet.JOINT) && AlcPuppetNodes.kind(AlcPuppet.SIGNAL) == AlcNodes.Kind.SIGNAL, "a kind each for parts, joints and signals");
        need(AlcNodeSkin.wide(AlcPuppetNodes.kind(AlcPuppet.PART)) > 2 * AlcNodeSkin.wide(AlcPuppetNodes.kind(AlcPuppet.SIGNAL)), "what holds the puppet together is the thick road");

        AlcPuppet.Node wing = named(p, "Left lower wing"), joint = p.source(wing, "joint"), bass = named(p, "Bass");
        need(AlcPuppetNodes.words(p, wing, wing.t.setting("turn")).equals(wing.get("turn") + "\u00b0 \u00d7 Bass"), "a wired setting in words: " + AlcPuppetNodes.words(p, wing, wing.t.setting("turn")));
        need(AlcPuppetNodes.words(p, wing, wing.t.setting("grow")).equals("0%"), "one that isn't: its value");

        // the pointer on the title line's sockets
        Point in = v.socketAt(wing, "joint"), out = v.socketAt(joint, null);
        need(Math.abs(in.y - v.socketAt(wing, null).y) < 2 && in.y < v.socketAt(wing, "turn").y, "the main in and out stand on the title line");
        drag(v, in, new Point(in.x - 20, in.y));
        need(p.source(wing, "joint") == null, "pulled off by its end");
        drag(v, out, v.socketAt(wing, "joint"));
        need(p.source(wing, "joint") == joint, "and plugged in again");
        wing.open = true;
        drag(v, v.socketAt(bass, null), v.socketAt(wing, "grow"));
        need(p.source(wing, "grow") == bass, "a signal into a setting");
        float x = wing.x;
        Point title = v.socketAt(wing, "joint");
        drag(v, new Point(title.x + 60, title.y), new Point(title.x + 90, title.y));
        need(wing.x > x, "the title still moves the node");
        v.paint(im.getGraphics());
    }

    public static void main(String[] a) throws Exception {
        System.setProperty("kinseam.puppetsDir", java.nio.file.Files.createTempDirectory("puppets").toString());
        Alchemy.preferences = new AlcPreferences();
        Alchemy.canvas = new AlcCanvas(true);
        try {
            SwingUtilities.invokeAndWait(() -> check());
        } catch (Throwable t) {
            t.printStackTrace();
            need(false, "it runs through");
        }
        System.out.println(fails == 0 ? "PUPPET LOOK OK" : "PUPPET LOOK FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
