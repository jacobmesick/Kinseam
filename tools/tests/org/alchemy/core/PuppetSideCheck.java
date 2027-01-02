package org.alchemy.core;

import java.awt.Point;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import javax.swing.SwingUtilities;

/** The Puppets window's side: the selected node with its settings and wires, the whole puppet when none is, and the box about a setting */
public class PuppetSideCheck {

    static void need(boolean ok, String what) {
        PuppetLookCheck.need(ok, what);
    }

    static AlcPuppet.Node node(String name) {
        return PuppetLookCheck.named(AlcPuppets.get().puppet(), name);
    }

    static void click(AlcPuppetNodes v, Point p) {
        PuppetLookCheck.mouse(v, MouseEvent.MOUSE_PRESSED, p);
        PuppetLookCheck.mouse(v, MouseEvent.MOUSE_RELEASED, p);
    }

    static void check() {
        AlcPuppets u = AlcPuppets.get();
        final AlcPuppetNodes v = new AlcPuppetNodes();
        v.setSize(1500, 900);
        final AlcNodeSide side = new AlcNodeSide();
        side.setSize(320, 500);
        final AlcPuppetSide about = new AlcPuppetSide(v, side);
        v.onSelect = about::tell;
        v.onPoint = about::point;
        u.addListener(() -> {
            v.follow();
            about.tell();
        });
        about.tell();
        need(side.title().equals("No puppet yet") && side.lines().isEmpty(), "no puppet: what to do about it");
        u.replace("Test", AlcPuppetMaker.sample("Moth", 1920, 1080));
        BufferedImage im = new BufferedImage(1500, 900, BufferedImage.TYPE_INT_RGB);
        v.paint(im.getGraphics());
        need(side.title().equals("Puppet") && side.line("Movement") != null, "nothing selected: the whole puppet");
        BufferedImage w = new BufferedImage(300, 130, BufferedImage.TYPE_INT_RGB);
        about.whole.setSize(300, 130);
        about.whole.paint(w.getGraphics());
        int other = 0;
        for (int x = 20; x < 280; x++) {
            other += w.getRGB(x, 65) != w.getRGB(8, 65) ? 1 : 0;
        }
        need(other > 20, "with its picture");

        AlcPuppet.Node wing = node("Left lower wing"), bass = node("Bass");
        Point t = v.socketAt(wing, "joint");
        click(v, new Point(t.x + 60, t.y));
        need(side.title().equals("Left lower wing") && u.chosen() == wing, "a click on a part: that part, and its layer");
        need(side.lines().size() == wing.t.set.length + 5, "all of its settings and switches: " + side.lines().size());
        AlcNodeSide.Item turn = side.line(wing.id + ".turn").item;
        need(turn.text().endsWith("\u00d7 Bass") && turn.about().endsWith("Bass is plugged in and multiplies it.") && !Double.isNaN(turn.live()), "a wired one says so: " + turn.text());
        need(Double.isNaN(side.line(wing.id + ".grow").item.live()), "one that isn't stands still");
        turn.put(0.75);
        need(node("Left lower wing").get("turn") == 90, "its slider: " + node("Left lower wing").get("turn"));
        turn.typed("-12\u00b0");
        need(node("Left lower wing").get("turn") == -12, "a typed number");
        turn.typed("hello");
        need(node("Left lower wing").get("turn") == -12, "words change nothing");
        turn.typed("999");
        need(node("Left lower wing").get("turn") == 180, "no further than it goes");
        boolean seen = node("Left lower wing").seen;
        side.line(wing.id + ".seen").item.press(side, new Point());
        need(node("Left lower wing").seen != seen && side.line(wing.id + ".seen").item.at() == (seen ? 0 : 1), "a switch");

        node("Left lower wing").open = true;
        PuppetLookCheck.mouse(v, MouseEvent.MOUSE_MOVED, new Point(v.socketAt(node("Left lower wing"), "grow").x + 80, v.socketAt(node("Left lower wing"), "grow").y));
        need(side.told().startsWith("Grow. Grows, or shrinks below 0."), "the box tells about a setting on a node: " + side.told());

        v.select(bass.id);
        need(side.title().equals("Bass") && u.chosen() == null, "a signal: no layer is chosen");
        u.chooseLayer(node("Body").uid);
        need(side.title().equals("Body"), "a layer chosen in the list is the node here");
        Point empty = new Point(4, 4);
        for (int id : new int[]{MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_DRAGGED, MouseEvent.MOUSE_RELEASED}) {
            v.dispatchEvent(new MouseEvent(v, id, System.currentTimeMillis(), java.awt.event.InputEvent.BUTTON2_DOWN_MASK, id == MouseEvent.MOUSE_PRESSED ? 4 : 20, 4, 1, false, MouseEvent.BUTTON2));
        }
        need(side.title().equals("Body"), "moving the view leaves it");
        for (int id : new int[]{MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_DRAGGED, MouseEvent.MOUSE_RELEASED}) {
            v.dispatchEvent(new MouseEvent(v, id, System.currentTimeMillis(), java.awt.event.InputEvent.BUTTON2_DOWN_MASK, id == MouseEvent.MOUSE_PRESSED ? 20 : 4, 4, 1, false, MouseEvent.BUTTON2));
        }
        click(v, empty);
        need(side.title().equals("Puppet") && u.chosen() == null, "a click on nothing: the whole puppet");
        for (AlcPuppet.Node n : new java.util.ArrayList<>(u.puppet().nodes)) {
            v.select(n.id);
            if (side.title().length() == 0 || side.lines().stream().anyMatch(l -> l.item.about().length() < 8)) {
                need(false, n.title() + " has words for everything");
            }
        }
        u.replace("Gone", new AlcPuppet());
        v.follow();
        about.tell();
        need(v.one() == null && side.title().equals("No puppet yet"), "the puppet taken away");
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
        System.out.println(PuppetLookCheck.fails == 0 ? "PUPPET SIDE OK" : "PUPPET SIDE FAILED " + PuppetLookCheck.fails);
        System.exit(PuppetLookCheck.fails == 0 ? 0 : 1);
    }
}
