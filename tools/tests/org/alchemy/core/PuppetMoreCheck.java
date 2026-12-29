package org.alchemy.core;

import java.awt.BorderLayout;
import java.awt.Point;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;

/** Puppet Layers: settings folded away behind "N more settings", what is never folded, and that nothing jumps while one is changed */
public class PuppetMoreCheck {

    static void need(boolean ok, String what) {
        PuppetLookCheck.need(ok, what);
    }

    static AlcPuppet.Node node(String name) {
        return PuppetSideCheck.node(name);
    }

    static String rows(String name) {
        StringBuilder b = new StringBuilder();
        AlcPuppet p = AlcPuppets.get().puppet();
        for (AlcPuppet.Row r : p.rows(node(name))) {
            b.append(r.key != null ? r.key : r.what).append(r.n > 0 ? " " + r.n : "").append(' ');
        }
        return b.toString().trim();
    }

    static void click(AlcPuppetNodes v, Point p) {
        PuppetAddCheck.drag(v, p, p, 0);
    }

    static void check() throws Exception {
        AlcPuppets u = AlcPuppets.get();
        u.replace("Test", AlcPuppetMaker.sample("Moth", 1920, 1080));
        AlcPuppetNodes v = new AlcPuppetNodes();
        JFrame f = new JFrame();
        f.add(v, BorderLayout.CENTER);
        f.setSize(1500, 950);
        f.setVisible(true);
        f.validate();
        v.fit();
        need(rows("Left upper wing").equals("top turn more 9"), "a part folded: " + rows("Left upper wing"));
        need(rows("Body").equals("top turn up more 8"), "a wired one is in sight: " + rows("Body"));
        need(rows("Upper joint").startsWith("top follow reach swing"), "a joint: " + rows("Upper joint"));
        need(rows("Bass").equals("top"), "a signal has none");
        String was = u.puppet().write();
        AlcPuppet.Node w = node("Left upper wing"), under = null;
        for (AlcPuppet.Node n : u.puppet().nodes) {
            under = n != w && n.x == w.x && n.y > w.y && (under == null || n.y < under.y) ? n : under;
        }
        Point more = v.rowAt(w, "more");
        float low = under == null ? 0 : under.at;
        click(v, more);
        need(rows("Left upper wing").equals("top turn more 9 across up grow ink show seen hold flipX flipY"), "open: " + rows("Left upper wing"));
        need(v.rowAt(w, "more").equals(more), "its line stayed where it was");
        need(under == null || under.at >= w.at + w.high && under.y == low, "the one below makes way, and keeps its place");
        need(u.puppet().write().equals(was.replaceFirst("(node=" + w.id + "\\|[^\\n]*\\n(set=[^\\n]*\\n)*)", "$1open=true\n")), "only that is saved");
        need(AlcPuppet.read(u.puppet().write()).node(w.id).open, "and read again");

        Point g = v.rowAt(w, "grow");
        PuppetAddCheck.drag(v, new Point(g.x - 20, g.y), new Point(g.x + 30, g.y), 0);
        w = node("Left upper wing");
        need(w.get("grow") != 0 && v.rowAt(w, "grow").equals(g), "a slider stays put while it is dragged: " + w.get("grow"));
        click(v, v.rowAt(w, "more"));
        need(rows("Left upper wing").equals("top turn grow more 8"), "folded, the changed one stays in sight: " + rows("Left upper wing"));
        w = node("Left upper wing");
        u.set(w, w.t.setting("grow"), 0);
        need(rows("Left upper wing").equals("top turn grow more 8"), "put back it doesn't vanish under the pointer");
        w = node("Left upper wing");
        click(v, v.rowAt(w, "more"));
        click(v, v.rowAt(w, "more"));
        need(rows("Left upper wing").equals("top turn more 9"), "it does the next time");

        // a wire held over the line opens it, and goes in
        AlcPuppet.Node bass = node("Bass");
        Point a = v.socketAt(bass, null), m = v.rowAt(w, "more");
        PuppetAddCheck.mouse(v, java.awt.event.MouseEvent.MOUSE_PRESSED, a, 0);
        PuppetAddCheck.mouse(v, java.awt.event.MouseEvent.MOUSE_DRAGGED, m, 0);
        need(w.open, "a wire held over it opens it");
        Point to = v.socketAt(w, "up");
        PuppetAddCheck.mouse(v, java.awt.event.MouseEvent.MOUSE_DRAGGED, to, 0);
        PuppetAddCheck.mouse(v, java.awt.event.MouseEvent.MOUSE_RELEASED, to, 0);
        w = node("Left upper wing");
        need(u.puppet().source(w, "up") != null && u.puppet().source(w, "up").title().equals("Bass"), "and can be plugged in there");
        click(v, v.rowAt(w, "more"));
        need(rows("Left upper wing").equals("top turn up more 8"), "then it is in sight: " + rows("Left upper wing"));

        // one it only passed over folds away again
        w = node("Right upper wing");
        a = v.socketAt(node("Bass"), null);
        PuppetAddCheck.mouse(v, java.awt.event.MouseEvent.MOUSE_PRESSED, a, 0);
        PuppetAddCheck.mouse(v, java.awt.event.MouseEvent.MOUSE_DRAGGED, v.rowAt(w, "more"), 0);
        need(w.open, "passing over it opens it");
        to = v.socketAt(w, "turn");
        PuppetAddCheck.mouse(v, java.awt.event.MouseEvent.MOUSE_DRAGGED, to, 0);
        PuppetAddCheck.mouse(v, java.awt.event.MouseEvent.MOUSE_RELEASED, to, 0);
        w = node("Right upper wing");
        need(u.puppet().source(w, "turn").title().equals("Bass") && !w.open, "what it only passed over folds away again");

        // every sample: nothing lies on anything
        for (String s : new String[]{"Moth"}) {
            for (AlcPuppet.Node q : u.puppet().nodes) {
                q.open = true;
            }
            u.puppet().place();
            for (AlcPuppet.Node q : u.puppet().nodes) {
                for (AlcPuppet.Node o : u.puppet().nodes) {
                    if (o.id > q.id && Math.abs(o.x - q.x) < AlcPuppet.WIDE && q.at < o.at + o.high && o.at < q.at + q.high) {
                        need(false, "all open, " + q.title() + " lies on " + o.title());
                    }
                }
            }
        }
        f.dispose();
    }

    public static void main(String[] a) throws Exception {
        System.setProperty("kinseam.puppetsDir", java.nio.file.Files.createTempDirectory("puppets").toString());
        new java.awt.event.MouseEvent(new javax.swing.JLabel(), 0, 0, 0, 0, 0, 0, false);   // loaded before a window opens: on Linux the two can wait for each other
        Alchemy.preferences = new AlcPreferences();
        Alchemy.canvas = new AlcCanvas(true);
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                try {
                    check();
                } catch (Throwable t) {
                    t.printStackTrace(System.out);
                    need(false, "it runs through");
                }
            }
        });
        System.out.println(PuppetLookCheck.fails == 0 ? "PUPPET MORE OK" : "PUPPET MORE FAILED " + PuppetLookCheck.fails);
        System.exit(PuppetLookCheck.fails == 0 ? 0 : 1);
    }
}
