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
import java.awt.Point;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Kinseam: what the Brush Lab's side says about the nodes on a canvas: the selected one's words, wires and settings,
 * or the whole brush's.
 */
final class AlcNodeBrushSide {

    /** the most wires told about */
    private static final int WAYS = 6;
    /** the foldaway sections that are open here (on a node they fold on their own) */
    private static final Set<String> OPEN = new HashSet<String>();

    private final AlcNodeCanvas canvas;
    /** the side should be filled again */
    private final Runnable again;

    AlcNodeBrushSide(AlcNodeCanvas canvas, Runnable again) {
        this.canvas = canvas;
        this.again = again;
    }

    private AlcGraph g() {
        return canvas.edit().graph();
    }

    /** The one node to tell about, or null: none is selected, several are, or it is the Brush, and then it is the whole brush */
    AlcGraph.Node one() {
        AlcGraph.Node n = canvas.chosen().size() == 1 ? g().node(canvas.selected()) : null;
        return n == null || AlcNodes.BRUSH.equals(n.type) || canvas.chosenGroup() != null ? null : n;
    }

    // ---------------------------------------------------------------- one node

    /** as a node's title has it; Layers have their number, when there are several */
    String name(AlcGraph.Node n) {
        if (AlcNodes.LAYER.equals(n.type)) {
            List<AlcGraph.Wire> l = g().connected();
            for (int i = 0; l.size() > 1 && i < l.size(); i++) {
                if (l.get(i).from.equals(n.id)) {
                    return "Layer " + (i + 1);
                }
            }
        }
        return new AlcNodeBox(g(), n).title;
    }

    AlcNodeSide.Head head(AlcGraph.Node n) {
        AlcNodeSide.Head h = new AlcNodeSide.Head();
        AlcNodes.Type t = AlcNodes.get(n.type);
        h.title = name(n);
        h.colour = AlcNodeSkin.of(t);
        if (t == null) {
            h.what = AlcGraph.NEWER + " It is kept as it is.";
            return h;
        }
        String tag = new AlcNodeBox(g(), n).tag;
        h.tag = tag.length() > 0 ? tag : t.group;
        String failed = canvas.run() == null ? null : canvas.run().failed(n.id);
        h.what = failed != null ? failed : AlcNodeWords.about(t);
        h.tryIt = AlcNodeWords.tryIt(t.id);
        ways(h, java.util.Collections.singleton(n.id));
        return h;
    }

    /** the wires over the edge of these nodes */
    private void ways(AlcNodeSide.Head h, java.util.Collection<String> in) {
        for (int out = 0; out < 2; out++) {
            for (AlcGraph.Wire w : g().wires) {
                boolean from = in.contains(w.from), to = in.contains(w.to);
                if (w.broken != null || from == to || from != (out == 1) || h.links.size() == WAYS) {
                    continue;
                }
                final AlcGraph.Node o = g().node(out == 1 ? w.to : w.from);
                AlcGraph.Node b = g().node(w.to);
                AlcNodes.Setting s = AlcNodes.get(b.type) == null ? null : AlcNodes.get(b.type).setting(w.in);
                String port = s == null ? "" : s.label;
                h.links.add(new AlcNodeSide.Link(out == 1 ? "to " + (s == null ? "" : port + " of ") + name(o) : "from " + name(o) + (s == null ? "" : ", into " + port), canvas.kindOf(w), new Runnable() {

                    public void run() {
                        if (g().node(o.id) != null) {
                            canvas.setSelected(o.id);
                            canvas.show(o.id);
                        }
                    }
                }));
            }
        }
    }

    List<AlcNodeSide.Item> items(final AlcGraph.Node n) {
        List<AlcNodeSide.Item> l = new ArrayList<AlcNodeSide.Item>();
        AlcNodes.Type t = AlcNodes.get(n.type);
        if (t == null) {
            return l;
        }
        if (AlcNodes.SVG.equals(n.type)) {
            l.add(new AlcNodeSide.Item(AlcNodeSide.What.BUTTON, "file", n.drawing == null ? "Choose SVG file..." : n.drawing.name.length() == 0 ? "A drawing" : n.drawing.name) {

                String text() {
                    return "";
                }

                String about() {
                    return "The drawing it stamps. Click for another, or drop an SVG file on the node.";
                }

                @Override
                void press(Component on, Point at) {
                    canvas.choose(n.id);
                }
            });
        }
        AlcGraph.Wire colour = AlcNodes.LAYER.equals(n.type) ? g().into(n.id, "c") : null;
        boolean coloured = colour != null && colour.broken == null && canvas.kindOf(colour) == AlcNodes.Kind.COLOUR;
        String at = null;
        for (AlcNodes.Setting s : t.settings) {
            if (s.section != null && !s.section.equals(at)) {
                l.add(section(n.id, at = s.section));
            }
            if ((s.section == null || OPEN.contains(s.section)) && AlcNodes.shown(g(), n, s) && !(coloured && ("c1".equals(s.key) || "c2".equals(s.key)))) {
                l.add(item(n.id, s, s.label));
            }
        }
        return l;
    }

    /** A folded group: what its box shows */
    AlcNodeSide.Head head(AlcGraph.Group q) {
        AlcNodeSide.Head h = new AlcNodeSide.Head();
        h.title = q.name;
        h.tag = q.in.size() == 1 ? "1 node" : q.in.size() + " nodes";
        h.colour = AlcNodeSkin.of(AlcNodeBox.GROUP);
        StringBuilder b = new StringBuilder("Several nodes in one box. Double-click it to open it. Inside: ");
        String by = "";
        for (String id : q.in) {
            b.append(by).append(name(g().node(id)));
            by = ", ";
        }
        h.what = b.append('.').toString();
        ways(h, q.in);
        return h;
    }

    List<AlcNodeSide.Item> items(AlcGraph.Group q) {
        List<AlcNodeSide.Item> l = new ArrayList<AlcNodeSide.Item>();
        for (AlcNodeBox.Row r : new AlcNodeBox(g(), q).rows) {
            if (r.setting != null) {
                l.add(item(r.of.id, r.setting, r.label));
            }
        }
        return l;
    }

    /** the Brush's own: what moves the strokes after they are drawn */
    List<AlcNodeSide.Item> brush() {
        List<AlcNodeSide.Item> l = new ArrayList<AlcNodeSide.Item>();
        AlcGraph.Node b = g().brush();
        if (b != null) {
            l.addAll(items(b));
        }
        return l;
    }

    // ---------------------------------------------------------------- one setting

    AlcNodeSide.Item section(final String id, final String section) {
        return new AlcNodeSide.Item(AlcNodeSide.What.SECTION, id + "/" + section, AlcNodes.sectionName(section)) {

            String text() {
                AlcGraph.Node n = g().node(id);
                return n == null ? "" : AlcNodes.summary(g(), n, section);
            }

            String about() {
                return AlcNodeWords.stop(AlcNodes.sectionTip(section));
            }

            @Override
            String hint() {
                return "Click to open it or fold it away";
            }

            @Override
            double at() {
                return OPEN.contains(section) ? 1 : 0;
            }

            @Override
            boolean changed() {
                return canvas.differsIn(id, section);
            }

            @Override
            void press(Component on, Point p) {
                if (!OPEN.remove(section)) {
                    OPEN.add(section);
                }
                again.run();
            }
        };
    }

    AlcNodeSide.Item item(final String id, final AlcNodes.Setting s, String label) {
        final AlcNodes.Type t = AlcNodes.get(g().node(id).type);
        final boolean pin = AlcNodes.isPin(t.id);
        return new AlcNodeSide.Item(s.colour != null ? AlcNodeSide.What.COLOUR : s.choices != null ? AlcNodeSide.What.CHOICE : AlcNodeSide.What.NUMBER, id + "." + s.key, label) {

            private AlcGraph.Node n() {
                return g().node(id);
            }

            /** the node whose wire has it, or null */
            private AlcGraph.Node by() {
                AlcGraph.Wire w = g().into(id, s.key);
                return w == null || w.broken != null ? null : g().node(w.from);
            }

            String text() {
                AlcGraph.Node n = n(), by = by();
                if (n == null) {
                    return "";
                } else if (s.choices != null) {
                    return by != null ? "by " + name(by) : s.names ? AlcNodeBox.picture(g().choice(n, s.key)) : AlcNodeBox.cap(g().choice(n, s.key));
                } else if (s.colour != null) {
                    return AlcGraph.hex(canvas.colour(n, s));
                }
                return canvas.text(n, s) + (by == null ? "" : " \u00d7 " + name(by));
            }

            String about() {
                String a = AlcNodeWords.about(t, s);
                AlcGraph.Node by = by();
                return by == null ? a : a + " " + name(by) + (s.choices != null || s.colour != null ? " is plugged in and picks it." : " is plugged in and multiplies it.");
            }

            @Override
            String range() {
                return what != AlcNodeSide.What.NUMBER ? "" : pin && "v".equals(s.key) ? Math.round(s.min * 100) + " to " + Math.round(s.max * 100) + "%"
                        : AlcRecipe.num(s.min) + " to " + AlcRecipe.num(s.max);
            }

            @Override
            double at() {
                AlcGraph.Node n = n();
                return n == null || s.max <= s.min ? 0 : (canvas.value(n, s) - s.min) / (s.max - s.min);
            }

            @Override
            Color wire() {
                AlcGraph.Node by = by();
                return pin || by != null && AlcNodes.isPin(by.type) ? AlcNodeSkin.PIN : by == null ? null : AlcNodeSkin.of(s.takes());
            }

            @Override
            Color colour() {
                AlcGraph.Node n = n();
                return n == null ? null : canvas.colour(n, s);
            }

            @Override
            boolean changed() {
                return n() != null && canvas.differs(id, s.key);
            }

            @Override
            String badge() {
                AlcGraph.Node n = n();
                if (!pin || n == null || !"v".equals(s.key)) {
                    return "";
                }
                String k = AlcNodeCanvas.midiKey(n);
                return AlcMidiMap.get().allBindings().containsKey(k) ? "M" : AlcModulation.get().isModulated(k) ? "~" : "";
            }

            @Override
            void begin() {
                canvas.edit().begin();
            }

            @Override
            void end() {
                canvas.edit().end();
            }

            @Override
            void put(double at) {
                if (n() != null) {
                    canvas.put(n(), s, (float) (s.min + (s.max - s.min) * at));
                }
            }

            @Override
            void step(int by) {
                if (n() != null) {
                    canvas.more();
                    canvas.put(n(), s, canvas.value(n(), s) + by * AlcNodeCanvas.nudge(s));
                }
            }

            @Override
            String typing() {
                return n() == null ? "" : canvas.typing(n(), s);
            }

            @Override
            void typed(String x) {
                canvas.typed(id, s, x);
            }

            @Override
            void press(Component on, Point p) {
                if (n() == null) {
                    return;
                } else if (s.colour != null) {
                    canvas.pick(id, s, on, p);
                } else {
                    canvas.choices(n(), s).show(on, p.x, p.y);
                }
            }

            @Override
            void menu(Component on, MouseEvent e) {
                if (n() != null) {
                    canvas.menu(id, s).show(on, e.getX(), e.getY());
                }
            }
        };
    }
}
