/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Kinseam: what may connect in a node brush, and the words for why not. The editor, the file reader
 * and Claude's brush tools all ask here, so they refuse the same things in the same words. Open by
 * default: only what would break the brush is refused.
 */
final class AlcGraphRules {

    static final String ONLY_BRUSH = "A layer plugs only into the Brush.";
    static final String LOOP = "That would make a loop: this node already feeds the other one.";
    static final String BOTH_OUT = "Those are both outputs. Drag to a socket on the left of a node.";
    static final String BOTH_IN = "Those are both inputs. Drag from a socket on the right of a node.";
    static final String PINS = "A brush can have " + AlcRecipe.MAX_PINS + " pins. Take one away first.";
    static final String NODES = "A brush can have " + AlcGraph.MAX_NODES + " nodes.";
    static final String LAYERS = "A brush can have " + AlcGraph.MAX_LAYERS + " layers.";
    static final String BRUSH_STAYS = "The Brush is where every layer ends, so it stays.";
    static final String PEN_STAYS = "A brush needs a line to draw, so the last Pen path stays.";
    static final String ONE_BRUSH = "A brush ends in one place, so there is one Brush node.";

    static final class Answer {

        final boolean ok;
        /** why not, or null */
        final String why;
        /** the nodes to add between, first to last (empty: straight in) */
        final List<String> between;

        private Answer(String why, List<String> between) {
            ok = why == null;
            this.why = why;
            this.between = between;
        }
    }

    private AlcGraphRules() {
    }

    private static Answer no(String why) {
        return new Answer(why, Collections.<String>emptyList());
    }

    /** May this output go into this socket or setting (taking the place of the wire there now)? */
    static Answer connect(AlcGraph g, String from, String out, String to, String in) {
        AlcGraph.Node a = g.node(from), b = g.node(to);
        if (a == null || b == null) {
            return no("That node is gone.");
        }
        if (a.unknown || b.unknown) {
            return no(AlcGraph.NEWER);
        }
        AlcNodes.Socket o = AlcNodes.get(a.type).socket(out, true);
        AlcNodes.Type t = AlcNodes.get(b.type);
        AlcNodes.Kind needs = t.takes(in);
        if (o == null || needs == null) {
            return no("That socket is gone.");
        }
        List<String> between = between(o.kind, b.type, in);
        if (between == null) {
            return no(mismatch(o.kind, needs, t.setting(in) != null));
        }
        boolean layer = needs == AlcNodes.Kind.LAYER;
        if (layer) {
            int others = 0;
            for (AlcGraph.Wire w : g.connected()) {
                others += w.from.equals(from) || w.broken != null ? 0 : 1;
            }
            if (others >= AlcGraph.MAX_LAYERS) {
                return no(LAYERS);
            }
        }
        if (feeds(g.wires, to, from, layer ? null : g.into(to, in))) {
            return no(LOOP);
        }
        if (g.nodes.size() + between.size() > AlcGraph.MAX_NODES) {
            return no(NODES);
        }
        return new Answer(null, between);
    }

    /** Does this kind go straight in? */
    static boolean direct(AlcNodes.Kind out, String toType, String in) {
        List<String> b = between(out, toType, in);
        return b != null && b.isEmpty();
    }

    /** The nodes that make one kind into what a socket takes (empty: it goes straight in; null: nothing does) */
    private static List<String> between(AlcNodes.Kind out, String toType, String in) {
        AlcNodes.Kind needs = AlcNodes.get(toType).takes(in);
        if (out == needs || out == AlcNodes.Kind.SIGNAL && AlcNodes.LAYER.equals(toType) && "c".equals(in)) {
            return Collections.emptyList();
        }
        switch (out) {
            case SIGNAL:
                return needs == AlcNodes.Kind.COLOUR ? Arrays.asList("gradient") : null;
            case COLOUR:
                return needs == AlcNodes.Kind.SIGNAL ? Arrays.asList("readcolour") : null;
            case PATH:
                return needs == AlcNodes.Kind.POINTS ? Arrays.asList("along") : needs == AlcNodes.Kind.MARKS ? Arrays.asList("ribbon")
                        : needs == AlcNodes.Kind.LAYER ? Arrays.asList("ribbon", AlcNodes.LAYER) : null;
            case POINTS:
                return needs == AlcNodes.Kind.MARKS ? Arrays.asList("stamps") : needs == AlcNodes.Kind.LAYER ? Arrays.asList("stamps", AlcNodes.LAYER) : null;
            case MARKS:
                return needs == AlcNodes.Kind.LAYER ? Arrays.asList(AlcNodes.LAYER) : null;
            default:
                return null;
        }
    }

    private static String mismatch(AlcNodes.Kind out, AlcNodes.Kind needs, boolean setting) {
        if (out == AlcNodes.Kind.LAYER) {
            return ONLY_BRUSH;
        } else if (out == AlcNodes.Kind.SIGNAL) {
            return "A signal is a number, and that socket needs " + needs.one() + ". Plug it into any setting instead.";
        } else if (setting) {
            return "A setting needs " + (needs == AlcNodes.Kind.COLOUR ? "a colour" : "a number") + ", and this is " + out.one() + ".";
        }
        return "That socket takes " + needs.one() + ", and this is " + out.one() + ".";
    }

    /** Does a node feed another (or is it the same one), leaving out one wire and the broken ones? */
    private static boolean feeds(List<AlcGraph.Wire> wires, String a, String b, AlcGraph.Wire but) {
        Deque<String> todo = new ArrayDeque<String>();
        Set<String> seen = new HashSet<String>();
        todo.add(a);
        while (!todo.isEmpty()) {
            String n = todo.remove();
            if (n.equals(b)) {
                return true;
            }
            if (seen.add(n)) {
                for (AlcGraph.Wire w : wires) {
                    if (w != but && w.broken == null && w.from.equals(n)) {
                        todo.add(w.to);
                    }
                }
            }
        }
        return false;
    }

    /** Why a node must stay; null: it may go */
    static String cannotDelete(AlcGraph g, String id) {
        AlcGraph.Node n = g.node(id);
        return n == null ? "That node is gone." : AlcNodes.BRUSH.equals(n.type) ? BRUSH_STAYS
                : AlcNodes.PEN.equals(n.type) && g.count(AlcNodes.PEN) == 1 ? PEN_STAYS : null;
    }

    /** Why a node can't be added; null: it can */
    static String cannotAdd(AlcGraph g, String type) {
        return AlcNodes.BRUSH.equals(type) ? ONE_BRUSH : AlcNodes.isPin(type) && g.count(AlcNodes.PIN) + g.count(AlcNodes.CPIN) >= AlcRecipe.MAX_PINS ? PINS
                : g.nodes.size() >= AlcGraph.MAX_NODES ? NODES : null;
    }

    /** Mark the wires that can't be used, and why (Wire.broken). Of a loop, that is the one connected last */
    static void check(AlcGraph g) {
        List<AlcGraph.Wire> good = new ArrayList<AlcGraph.Wire>();
        int layers = 0;
        for (AlcGraph.Wire w : g.wires) {
            AlcGraph.Node a = g.node(w.from), b = g.node(w.to);
            w.broken = null;
            if (a.unknown || b.unknown) {
                w.broken = AlcGraph.NEWER;
                continue;
            }
            AlcNodes.Kind out = AlcNodes.get(a.type).socket(w.out, true).kind;
            AlcNodes.Type t = AlcNodes.get(b.type);
            if (!direct(out, b.type, w.in)) {
                w.broken = t.takes(w.in) == AlcNodes.Kind.LAYER || between(out, b.type, w.in) == null ? mismatch(out, t.takes(w.in), t.setting(w.in) != null)
                        : "That socket takes " + t.takes(w.in).one() + ", and this is " + out.one() + ".";
            } else if (feeds(good, w.to, w.from, null)) {
                w.broken = LOOP;
            } else if (t.takes(w.in) == AlcNodes.Kind.LAYER && ++layers > AlcGraph.MAX_LAYERS) {
                w.broken = LAYERS;
            } else {
                good.add(w);
            }
        }
    }
}
