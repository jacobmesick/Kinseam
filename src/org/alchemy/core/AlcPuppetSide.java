/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButtonMenuItem;

/** Kinseam: what the side of the Puppets window says: about the selected node, or the whole puppet. */
final class AlcPuppetSide {

    /** the most wires told about */
    private static final int WAYS = 6;
    private final AlcPuppets u = AlcPuppets.get();
    private final AlcPuppetNodes nodes;
    final AlcNodeSide side;
    final Whole whole = new Whole();

    AlcPuppetSide(AlcPuppetNodes nodes, AlcNodeSide side) {
        this.nodes = nodes;
        this.side = side;
    }

    void tell() {
        AlcPuppet.Node n = nodes.one();
        if (n != null) {
            side.show(u.puppet().nodes.size() + "/" + n.id + "/" + n.title(), head(n), items(n), null);
        } else {
            whole.look();
            side.show(nodes.picked().size() > 1 ? "several" : "", head(), items(), u.active() && nodes.picked().size() < 2 ? whole : null);
        }
    }

    /** the pointer is on a setting or a switch of a node on the canvas (or on none of them: key null) */
    void point(AlcPuppet.Node n, String key) {
        for (AlcNodeSide.Item i : items(n)) {
            if (i.key.equals(n.id + "." + key)) {
                side.about(i);
            }
        }
    }

    // ---------------------------------------------------------------- one node

    private AlcNodeSide.Head head(AlcPuppet.Node n) {
        AlcNodeSide.Head h = new AlcNodeSide.Head();
        h.title = n.title();
        h.tag = n.title().equals(n.t.name) ? "" : n.t.name;
        h.colour = AlcNodeSkin.of(AlcPuppetNodes.kind(n.t.out));
        h.what = AlcNodeWords.stop(n.t.id.equals("signal") ? AlcPuppetRig.describe(n.name) : n.t.tip);
        AlcPuppet p = u.puppet();
        for (int out = 0; out < 2; out++) {
            for (AlcPuppet.Wire w : p.wires) {
                final AlcPuppet.Node o = p.node(out == 1 ? w.to : w.from), to = p.node(w.to);
                if ((out == 1 ? w.from : w.to) != n.id || o == null || to == null || h.links.size() == WAYS) {
                    continue;
                }
                AlcPuppet.Setting s = to.t.setting(w.in);
                String text = out == 1 ? "to " + (s == null ? "" : s.label + " of ") + o.title() : "from " + o.title() + (s == null ? "" : ", into " + s.label);
                h.links.add(new AlcNodeSide.Link(text, AlcPuppetNodes.kind(p.node(w.from).t.out), new Runnable() {

                    public void run() {
                        nodes.select(o.id);
                    }
                }));
            }
        }
        return h;
    }

    private List<AlcNodeSide.Item> items(final AlcPuppet.Node n) {
        List<AlcNodeSide.Item> l = new ArrayList<AlcNodeSide.Item>();
        for (AlcPuppet.Setting s : n.t.set) {
            if (u.puppet().shown(n, s.key)) {
                l.add(s.choices == null ? item(n.id, s) : choice(n.id, s));
            }
        }
        if (n.isPart()) {
            for (int i = 0; i < AlcPuppetNodes.FLAGS.length; i++) {
                l.add(flag(n.id, i));
            }
            l.add(new Named(AlcNodeSide.What.BUTTON, n.id + ".paint", "Paint on this layer alone") {

                String key() {
                    return AlcPuppets.key("Paint on: " + name(n.id));
                }

                String about() {
                    return AlcPuppetNodes.PAINT_TIP + ".";
                }

                @Override
                double at() {
                    AlcPuppet.Node q = u.puppet().node(n.id);
                    return q != null && q.uid != null && q.uid.equals(u.only()) ? 1 : 0;
                }

                @Override
                void press(Component on, Point at) {
                    u.press("Paint on: " + name(n.id));
                }
            });
        } else if (n.t.id.equals("math")) {
            l.add(op(n.id));
        }
        return l;
    }

    private String name(int id) {
        AlcPuppet.Node n = u.puppet().node(id);
        return n == null ? "" : n.title();
    }

    /** One a MIDI control can work, by its key */
    private abstract static class Named extends AlcNodeSide.Item {

        Named(AlcNodeSide.What what, String key, String label) {
            super(what, key, label);
        }

        abstract String key();

        String text() {
            return "";
        }

        @Override
        String hint() {
            return what == AlcNodeSide.What.NUMBER ? super.hint() : "Right-click: learn a MIDI pad";
        }

        @Override
        String badge() {
            return AlcMidiMap.get().allBindings().containsKey(key()) ? "M" : AlcModulation.get().isModulated(key()) ? "~" : "";
        }

        @Override
        void menu(Component on, MouseEvent e) {
            if (AlcPuppets.get().control(key()) != null) {
                AlcMidiMap.get().showMenu(key(), on, e);
            }
        }
    }

    /** a whole number, from lo to hi */
    private abstract static class Number extends Named {

        final int lo, hi;
        final String unit;

        Number(String key, String label, int lo, int hi, String unit) {
            super(AlcNodeSide.What.NUMBER, key, label);
            this.lo = lo;
            this.hi = hi;
            this.unit = unit;
        }

        abstract int get();

        abstract void set(int v);

        @Override
        String text() {
            return get() + unit;
        }

        @Override
        String range() {
            return lo + " to " + hi + unit;
        }

        @Override
        double at() {
            return (get() - lo) / (double) (hi - lo);
        }

        @Override
        void put(double at) {
            set((int) Math.round(lo + (hi - lo) * at));
        }

        @Override
        void step(int by) {
            set(Math.max(lo, Math.min(hi, get() + by * Math.max(1, (hi - lo) / 100))));
        }

        @Override
        String typing() {
            return String.valueOf(get());
        }

        @Override
        void typed(String x) {
            float v = AlcGraph.number(x.replaceAll("[^0-9.,-]", "").replace(',', '.'));
            if (!Float.isNaN(v)) {
                set(Math.max(lo, Math.min(hi, Math.round(v))));
            }
        }
    }

    private AlcNodeSide.Item item(final int id, final AlcPuppet.Setting s) {
        return new Number(id + "." + s.key, s.label, s.lo, s.hi, s.unit) {

            private AlcPuppet.Node n() {
                return u.puppet().node(id);
            }

            private AlcPuppet.Node by() {
                AlcPuppet.Node n = n();
                return n == null ? null : u.puppet().source(n, s.key);
            }

            String key() {
                return n() == null ? "" : AlcPuppets.keyOf(n(), s);
            }

            int get() {
                return n() == null ? s.def : n().get(s.key);
            }

            void set(int v) {
                if (n() != null) {
                    u.set(n(), s, v);
                }
            }

            @Override
            void put(double at) {
                set(s.at(at, 0.006));
            }

            @Override
            String range() {
                return s.plain(s.lo) + " to " + s.say(s.hi);
            }

            @Override
            String typing() {
                return s.plain(get());
            }

            @Override
            void step(int by) {
                if (n() != null) {
                    u.set(n(), s, s.clamp(get() + by * s.step()));
                }
            }

            @Override
            void typed(String x) {
                Integer v = s.typed(x);
                if (v != null && n() != null) {
                    u.set(n(), s, v.intValue());
                }
            }

            @Override
            String text() {
                return n() == null ? "" : AlcPuppetNodes.words(u.puppet(), n(), s);
            }

            String about() {
                AlcPuppet.Node by = by();
                return AlcNodeWords.stop(s.tip) + (by == null ? "" : " " + by.title() + " is plugged in and multiplies it.");
            }

            @Override
            double live() {
                return by() == null ? Double.NaN : Math.max(0, Math.min(1, (u.rig.live(n(), s.key) - s.lo) / (double) (s.hi - s.lo)));
            }

            @Override
            Color wire() {
                return by() == null ? null : AlcNodeSkin.SIGNAL;
            }
        };
    }

    private AlcNodeSide.Item choice(final int id, final AlcPuppet.Setting s) {
        return new Named(AlcNodeSide.What.CHOICE, id + "." + s.key, s.label) {

            private AlcPuppet.Node n() {
                return u.puppet().node(id);
            }

            String key() {
                return n() == null ? "" : AlcPuppets.keyOf(n(), s);
            }

            @Override
            String text() {
                return n() == null ? "" : AlcPuppetNodes.words(u.puppet(), n(), s);
            }

            @Override
            String hint() {
                return "Right-click: learn a MIDI control";
            }

            String about() {
                AlcPuppet.Node by = n() == null ? null : u.puppet().source(n(), s.key);
                return AlcNodeWords.stop(s.tip) + (by == null ? "" : " " + by.title() + " is plugged in and picks one.");
            }

            @Override
            Color wire() {
                return n() == null || u.puppet().source(n(), s.key) == null ? null : AlcNodeSkin.SIGNAL;
            }

            @Override
            void press(Component on, Point at) {
                if (n() != null) {
                    AlcPuppetNodes.choices(n(), s).show(on, at.x, at.y);
                }
            }
        };
    }

    private AlcNodeSide.Item flag(final int id, final int i) {
        return new Named(AlcNodeSide.What.SWITCH, id + "." + AlcPuppetNodes.FLAGS[i], AlcPuppetNodes.FLAG_LABELS[i]) {

            String key() {
                return AlcPuppets.key(name(id) + ": " + AlcPuppetNodes.FLAG_KEYS[i]);
            }

            String about() {
                return AlcPuppetNodes.FLAG_TIPS[i] + ".";
            }

            @Override
            double at() {
                AlcPuppet.Node n = u.puppet().node(id);
                return n != null && (i == 0 ? n.seen : i == 1 ? n.hold : i == 2 ? n.flipX : n.flipY) ? 1 : 0;
            }

            @Override
            void press(Component on, Point at) {
                u.press(name(id) + ": " + AlcPuppetNodes.FLAG_KEYS[i]);
            }
        };
    }

    private AlcNodeSide.Item op(final int id) {
        return new AlcNodeSide.Item(AlcNodeSide.What.CHOICE, id + ".op", "Sum") {

            String text() {
                AlcPuppet.Node n = u.puppet().node(id);
                return n == null ? "" : AlcNodeBox.cap(n.op);
            }

            String about() {
                return "What is done with A and B. Multiply: both have to be there. Add: either will do. Subtract: A without B. Biggest and smallest: one of the two.";
            }

            @Override
            void press(Component on, Point at) {
                JPopupMenu m = new JPopupMenu();
                for (final String o : AlcPuppet.OPS) {
                    JRadioButtonMenuItem i = new JRadioButtonMenuItem(AlcNodeBox.cap(o), u.puppet().node(id) != null && o.equals(u.puppet().node(id).op));
                    i.addActionListener(new ActionListener() {

                        public void actionPerformed(ActionEvent e) {
                            u.edit("Math", null, new Runnable() {

                                public void run() {
                                    if (u.puppet().node(id) != null) {
                                        u.puppet().node(id).op = o;
                                    }
                                }
                            });
                        }
                    });
                    m.add(i);
                }
                m.show(on, at.x, at.y);
            }
        };
    }

    // ---------------------------------------------------------------- the whole puppet

    private static String many(int n, String what) {
        return n + " " + what + (n == 1 ? "" : "s");
    }

    private AlcNodeSide.Head head() {
        AlcNodeSide.Head h = new AlcNodeSide.Head();
        AlcPuppet p = u.puppet();
        if (nodes.picked().size() > 1) {
            h.title = nodes.picked().size() + " nodes";
            h.what = "Drag one and they all move. Copy, cut, duplicate and delete take them all, with the wires between them.";
            h.tryIt = "Click one of them to set it here.";
            return h;
        }
        if (!u.active()) {
            h.title = "No puppet yet";
            h.what = "Choose one from the Puppet menu, draw a part, or drop an SVG on this window.";
            return h;
        }
        int joints = 0, signals = 0;
        for (AlcPuppet.Node n : p.nodes) {
            joints += n.t.id.equals(AlcPuppet.JOINT) ? 1 : 0;
            signals += n.t.id.equals("signal") ? 1 : 0;
        }
        h.title = "Puppet";
        h.tag = "All of it";
        h.what = many(p.parts().size(), "part") + " on " + many(joints, "joint") + ", moved by " + many(signals, "signal") + ".";
        h.tryIt = "Select a node to read what it does and to set it here.";
        return h;
    }

    private abstract class Bar extends Named {

        private final String about;

        Bar(String label, String about) {
            super(AlcNodeSide.What.SWITCH, label, label);
            this.about = about;
        }

        String key() {
            return AlcPuppets.key(label);
        }

        String about() {
            return about;
        }
    }

    private List<AlcNodeSide.Item> items() {
        List<AlcNodeSide.Item> l = new ArrayList<AlcNodeSide.Item>();
        if (!u.active() || nodes.picked().size() > 1) {
            return l;
        }
        l.add(new Number("Movement", "Movement", 0, 200, "%") {

            String key() {
                return AlcPuppets.key("Movement");
            }

            int get() {
                return u.puppet().movement;
            }

            void set(int v) {
                u.setMovement(Math.abs(v - 100) < 3 ? 100 : v);
            }

            @Override
            void step(int by) {
                u.setMovement(get() + 2 * by);
            }

            String about() {
                return "How much the whole puppet moves. At 0 it stands still.";
            }
        });
        l.add(new Bar("Symmetry", "Paint one wing and the reverse appears on the other, moving with it. A part alone in the middle gets both sides across its pivot.") {

            @Override
            double at() {
                return u.symmetry() ? 1 : 0;
            }

            @Override
            void press(Component on, Point at) {
                u.setSymmetry(!u.symmetry());
            }
        });
        l.add(new Bar("Hold still", "The puppet stands still while the pen is down.") {

            @Override
            double at() {
                return u.holdsStill() ? 1 : 0;
            }

            @Override
            void press(Component on, Point at) {
                u.setHoldStill(!u.holdsStill());
            }
        });
        l.add(new Bar("Hide layers", "Hides the layers from your own view too, so only the strokes show. The audience never sees these outlines.") {

            @Override
            double at() {
                return u.isHidden() ? 1 : 0;
            }

            @Override
            void press(Component on, Point at) {
                u.setHidden(!u.isHidden());
            }
        });
        return l;
    }

    /** The puppet's parts, as they are at rest. Drawn once, and again when a part is another one */
    final class Whole extends JComponent {

        private final List<Object> of = new ArrayList<Object>();
        private BufferedImage im;

        Whole() {
            setPreferredSize(new Dimension(200, 130));
        }

        /** Has the puppet other parts now? */
        void look() {
            List<Object> now = new ArrayList<Object>();
            for (AlcPuppet.Node n : u.puppet().parts()) {
                now.add(n.uid);
                now.add(Integer.valueOf(System.identityHashCode(n.art)));
            }
            if (!now.equals(of)) {
                of.clear();
                of.addAll(now);
                im = null;
                repaint();
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            double k = Math.max(1, g2.getTransform().getScaleX());
            int w = (int) (getWidth() * k), h = (int) (getHeight() * k);
            if (w > 0 && h > 0 && (im == null || im.getWidth() != w || im.getHeight() != h)) {
                im = draw(w, h, k);
            }
            g2.drawImage(im, 0, 0, getWidth(), getHeight(), null);
            g2.dispose();
        }

        private BufferedImage draw(int w, int h, double k) {
            BufferedImage i = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = i.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(AlcNodeSkin.WELL);
            g.fill(new RoundRectangle2D.Double(0, 0, w, h, 10 * k, 10 * k));
            Rectangle2D b = null;
            for (AlcPuppet.Node n : u.puppet().parts()) {
                b = b == null ? n.box() : b.createUnion(n.box());
            }
            if (b != null) {
                double z = Math.min((w - 16 * k) / b.getWidth(), (h - 16 * k) / b.getHeight());
                g.translate(w / 2.0, h / 2.0);
                g.scale(z, z);
                g.translate(-b.getCenterX(), -b.getCenterY());
                for (AlcPuppet.Node n : u.puppet().parts()) {
                    for (AlcPuppet.Art a : n.art) {
                        g.setColor(new Color(a.colour.getRed(), a.colour.getGreen(), a.colour.getBlue(), Math.max(0, Math.min(255, a.alpha))));
                        g.fill(a.path);
                    }
                }
            }
            g.dispose();
            return i;
        }
    }
}
