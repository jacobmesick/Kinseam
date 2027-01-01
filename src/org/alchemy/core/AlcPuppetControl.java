/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.geom.Point2D;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.alchemy.mcp.Json;

/** Kinseam puppets for Claude (and the live checks): the puppet tool of the MCP server */
final class AlcPuppetControl {

    private AlcPuppetControl() {
    }

    private static AlcControl.Oops no(String why) {
        return new AlcControl.Oops(why);
    }

    private static AlcPuppet.Node node(Map<String, Object> a, String key) {
        String s = AlcControl.str(a, key, null);
        AlcPuppet p = AlcPuppets.get().puppet();
        AlcPuppet.Node n = p.named(s);
        if (n == null && s.matches("#?[0-9]{1,9}")) {
            n = p.node(Integer.parseInt(s.replace("#", "")));
        }
        if (n == null) {
            throw no("The puppet has no node \"" + s + "\". See action nodes.");
        }
        return n;
    }

    private static AlcPuppet.Setting setting(AlcPuppet.Node n, String s) {
        for (AlcPuppet.Setting q : n.t.set) {
            if (q.key.equalsIgnoreCase(s) || q.label.equalsIgnoreCase(s)) {
                return q;
            }
        }
        return null;
    }

    /** the name of an input: a setting by its key or label, or a socket */
    private static String input(AlcPuppet.Node n, String s) {
        AlcPuppet.Setting q = setting(n, s);
        if (q != null) {
            return q.key;
        }
        for (String[] i : n.t.ins) {
            if (i[0].equalsIgnoreCase(s) || i[1].equalsIgnoreCase(s)) {
                return i[0];
            }
        }
        throw no(n.title() + " has no input \"" + s + "\".");
    }

    static String run(final Map<String, Object> a) {
        final AlcPuppets u = AlcPuppets.get();
        final AlcPuppet p = u.puppet();
        String act = AlcControl.str(a, "action", "status");
        final AlcCanvas c = Alchemy.canvas;
        try {
            if (act.equals("sample")) {
                AlcPuppet q = AlcPuppetMaker.sample(AlcControl.str(a, "name", null), c.getWidth(), c.getHeight());
                if (q == null) {
                    throw no("Ready-made puppets: " + java.util.Arrays.asList(AlcPuppetMaker.SAMPLES));
                }
                bring(q, AlcControl.str(a, "name", null), AlcControl.bool(a, "add", false));
            } else if (act.equals("clear")) {
                u.replace("Remove the puppet", new AlcPuppet());
            } else if (act.equals("nodes")) {
                return nodes(p);
            } else if (act.equals("set")) {
                AlcPuppet.Node n = node(a, "node");
                String what = AlcControl.str(a, "setting", null);
                AlcPuppet.Setting s = setting(n, what);
                if (s == null) {
                    throw no(n.title() + " has no setting \"" + what + "\".");
                }
                Object v = a.get("value");
                int i = s.choices == null || v == null ? -1 : AlcRecipe.indexOf(s.choices, v.toString());
                if (s.choices != null && v instanceof String && i < 0) {
                    throw no(s.label + " is one of " + java.util.Arrays.asList(s.choices) + ".");
                }
                double d = i >= 0 || v == null ? 0 : AlcControl.num(a, "value", 0);
                u.set(n, s, i >= 0 ? i : v == null ? s.def : (int) Math.round(Math.max(-1e6, Math.min(1e6, d)) * s.per));
            } else if (act.equals("add")) {
                final String type = AlcControl.str(a, "type", null).toLowerCase(), name = AlcControl.str(a, "name", "");
                if (!AlcPuppet.TYPES.containsKey(type) || type.equals(AlcPuppet.PART)) {
                    throw no("A part is drawn or imported (draw_part, import). Other nodes: " + AlcPuppet.TYPES.keySet());
                }
                if (type.equals("signal") && !java.util.Arrays.asList(AlcPuppetRig.SIGNALS).contains(name)) {
                    throw no("Signals: " + java.util.Arrays.asList(AlcPuppetRig.SIGNALS));
                }
                final AlcPuppet.Node[] made = {null};
                u.edit("Add " + type, null, new Runnable() {

                    public void run() {
                        made[0] = p.add(type, name, 40, 40);
                        p.free(made[0]);
                    }
                });
                return "Added #" + made[0].id + " " + made[0].title() + ".";
            } else if (act.equals("remove") || act.equals("rename")) {
                final AlcPuppet.Node n = node(a, "node");
                final String to = act.equals("rename") ? AlcControl.str(a, "name", null) : null;
                u.edit(to == null ? "Remove " + n.title() : "Rename " + n.title(), null, new Runnable() {

                    public void run() {
                        if (to == null) {
                            p.remove(n);
                        } else {
                            n.name = p.unique(to, n);
                        }
                    }
                });
            } else if (act.equals("wire") || act.equals("unwire")) {
                final AlcPuppet.Node to = node(a, "to"), from = act.equals("wire") ? node(a, "from") : null;
                final String in = input(to, AlcControl.str(a, "input", null));
                String why = from == null ? null : p.why(from, to, in);
                if (why != null) {
                    throw no(why);
                }
                u.edit(from == null ? "Unplug" : "Plug in", null, new Runnable() {

                    public void run() {
                        if (from == null) {
                            p.unwire(to, in);
                        } else {
                            p.wire(from, to, in);
                        }
                    }
                });
            } else if (act.equals("draw_part")) {
                final List<Point2D.Float> l = new ArrayList<Point2D.Float>();
                Object pts = a.get("points");
                for (Object o : pts instanceof List ? (List<?>) pts : new ArrayList<Object>()) {
                    List<?> q = (List<?>) o;
                    l.add(new Point2D.Float(((Number) q.get(0)).floatValue() * c.getWidth(), ((Number) q.get(1)).floatValue() * c.getHeight()));
                }
                final AlcPuppet.Node parent = a.get("parent") == null ? null : node(a, "parent");
                final AlcPuppet.Node[] made = {null};
                u.edit("Draw a part", null, new Runnable() {

                    public void run() {
                        made[0] = AlcPuppetMaker.drawn(p, dense(l), parent, c.getColor(), 24);
                    }
                });
                if (made[0] == null) {
                    throw no("That outline is too small: give points (fractions of the canvas) round a shape, or along a limb.");
                }
                if (a.get("name") != null) {
                    made[0].name = p.unique(AlcControl.str(a, "name", null), made[0]);
                    u.changed();
                }
                return "Drew \"" + made[0].title() + "\".";
            } else if (act.equals("open") || act.equals("import")) {
                String path = AlcControl.str(a, "path", "");
                File f = path.length() > 0 ? new File(path) : AlcControl.str(a, "name", "").length() == 0 ? AlcPuppetFiles.last() : AlcPuppetFiles.named(AlcControl.str(a, "name", null));
                bring(AlcPuppetFiles.open(f, AlcControl.bool(a, "split", true)), f.getName(), AlcControl.bool(a, "add", act.equals("import")));
            } else if (act.equals("save")) {
                String path = AlcControl.str(a, "path", "");
                File f = path.length() > 0 ? new File(path) : AlcPuppetFiles.named(AlcControl.str(a, "name", null));
                if (f.exists() && !AlcControl.bool(a, "overwrite", false)) {
                    throw no(f.getName() + " is there already. Pass overwrite true to replace it.");
                }
                AlcPuppetFiles.save(f, u.snap());
                return "Saved " + f.getPath() + ".";
            } else if (act.equals("list")) {
                return Json.write(Json.obj("puppets", AlcPuppetFiles.names(), "last", AlcPuppetFiles.last().isFile()));
            } else if (act.equals("pen")) {
                String m = AlcControl.str(a, "mode", null);
                int i = java.util.Arrays.asList("brush", "puppeteer", "draw", "pivot").indexOf(m.toLowerCase());
                if (i < 0) {
                    throw no("mode: brush, puppeteer, draw or pivot.");
                }
                u.setMode(i);
            } else if (act.equals("paint_on")) {
                String s = AlcControl.str(a, "node", "whole");
                u.paintOn(s.equalsIgnoreCase("whole") ? AlcPuppets.WHOLE : s.equalsIgnoreCase("background") ? AlcPuppets.BACKGROUND : part(a).uid);
            } else if (act.equals("hide_layers")) {
                u.setHidden(AlcControl.bool(a, "on", true));
            } else if (act.equals("hold_still")) {
                u.setHoldStill(AlcControl.bool(a, "on", true));
            } else if (act.equals("audience") || act.equals("strokes_stay")) {
                final AlcPuppet.Node n = part(a);
                final boolean on = AlcControl.bool(a, "on", true), seen = act.equals("audience");
                u.edit(n.title(), null, new Runnable() {

                    public void run() {
                        if (seen) {
                            n.seen = on;
                        } else {
                            n.hold = on;
                        }
                    }
                });
            } else if (act.equals("pivot")) {
                final AlcPuppet.Node n = part(a);
                final float x = (float) AlcControl.num(a, "x", 0.5) * c.getWidth(), y = (float) AlcControl.num(a, "y", 0.5) * c.getHeight();
                u.edit("Pivot of " + n.title(), null, new Runnable() {

                    public void run() {
                        n.px = x;
                        n.py = y;
                    }
                });
            } else if (act.equals("clear_part")) {
                int n = u.clear(layer(a));
                return "Cleared " + n + " shapes from " + u.layerName(layer(a)) + ". Undo brings them back.";
            } else if (act.equals("order")) {
                String to = AlcControl.str(a, "to", "front").toLowerCase(), l = layer(a);
                int i = java.util.Arrays.asList("front", "forward", "backward", "back").indexOf(to);
                if (i >= 0) {
                    u.layer(i, l);
                } else if (to.matches("[0-9]{1,3}(\\.0+)?")) {
                    u.stackAt(l, Math.min(p.layers().size() - 1, (int) Double.parseDouble(to)));
                } else {
                    throw no("to: front, forward, backward, back, or a place counted from the back (0).");
                }
            } else if (act.equals("flip")) {
                AlcPuppet.Node n = part(a);
                boolean across = !AlcControl.str(a, "axis", "across").toLowerCase().startsWith("u");
                if (AlcControl.bool(a, "on", !(across ? n.flipX : n.flipY)) != (across ? n.flipX : n.flipY)) {
                    u.flipPart(n.uid, across);
                }
            } else if (act.equals("flutter")) {
                AlcPuppet.Node n = part(a), j = p.joint(n);
                if (j == null) {
                    throw no(n.title() + " hangs on nothing: only parts on a Joint flutter.");
                }
                if (AlcControl.bool(a, "on", j.get("flutter") == 0) != j.get("flutter") > 0) {
                    u.flutter(n.uid);
                }
            } else if (act.equals("symmetry")) {
                u.setSymmetry(AlcControl.bool(a, "on", true));
            } else if (act.equals("other_side")) {
                AlcPuppet.Node n = part(a);
                String to = AlcControl.str(a, "to", "auto");
                u.setMate(n, to.equalsIgnoreCase("auto") ? null : to.equalsIgnoreCase("itself") ? AlcPuppet.SELF : to.equalsIgnoreCase("none") ? AlcPuppet.NONE : part(a, "to").uid);
            } else if (act.equals("copy_across") || act.equals("make_other_side")) {
                u.across(part(a).uid, act.startsWith("make"));
            } else if (act.equals("movement")) {
                u.setMovement((int) AlcControl.num(a, "value", 100));
            } else if (act.equals("surprise")) {
                u.surprise();
            } else if (act.equals("press")) {
                String s = AlcControl.str(a, "name", null);
                if (!u.press(s)) {
                    throw no("No puppet button called \"" + s + "\". list_controls shows them.");
                }
            } else if (act.equals("play")) {
                String s = AlcControl.str(a, "name", null);
                if (a.get("value") == null) {
                    u.played.remove(s);
                } else {
                    u.played.put(s, Float.valueOf((float) AlcControl.num(a, "value", 0)));
                }
            } else if (!act.equals("status")) {
                throw no("Unknown action " + act);
            }
        } catch (IOException e) {
            throw no("That didn't work: " + e.getMessage());
        }
        return status();
    }

    /** a part by its name, or the background */
    private static String layer(Map<String, Object> a) {
        return AlcControl.str(a, "node", "").equalsIgnoreCase("background") ? AlcPuppets.BACKGROUND : part(a).uid;
    }

    private static AlcPuppet.Node part(Map<String, Object> a) {
        return part(a, "node");
    }

    private static AlcPuppet.Node part(Map<String, Object> a, String key) {
        AlcPuppet.Node n = node(a, key);
        if (!n.isPart()) {
            throw no(n.title() + " is not a part.");
        }
        return n;
    }

    private static List<Point2D.Float> dense(List<Point2D.Float> l) {
        List<Point2D.Float> out = new ArrayList<Point2D.Float>();
        for (int i = 0; i < l.size(); i++) {
            Point2D.Float b = l.get(i), a = i == 0 ? b : l.get(i - 1);
            int n = Math.max(1, (int) (a.distance(b) / 6));
            for (int k = 1; k <= n; k++) {
                out.add(new Point2D.Float(a.x + (b.x - a.x) * k / n, a.y + (b.y - a.y) * k / n));
            }
        }
        return out;
    }

    static void bring(final AlcPuppet q, String name, boolean add) {
        final AlcPuppets u = AlcPuppets.get();
        if (!add || !u.active()) {
            u.replace("Puppet: " + name, q);
        } else {
            u.edit("Add puppet: " + name, null, new Runnable() {

                public void run() {
                    u.puppet().merge(q);
                    u.puppet().tidy();
                }
            });
        }
    }

    private static String nodes(AlcPuppet p) {
        StringBuilder b = new StringBuilder();
        for (AlcPuppet.Node n : p.nodes) {
            b.append('#').append(n.id).append(' ').append(n.t.id).append(" \"").append(n.title()).append('"');
            for (AlcPuppet.Setting s : n.t.set) {
                b.append("  ").append(s.key).append(' ').append(s.choices == null ? s.plain(n.get(s.key)) : '"' + s.choices[n.get(s.key)] + '"');
            }
            for (AlcPuppet.Wire w : p.wires) {
                if (w.to == n.id) {
                    b.append("  ").append(w.in).append("<-#").append(w.from);
                }
            }
            b.append('\n');
        }
        return b.length() == 0 ? "No puppet yet." : b.toString();
    }

    private static String status() {
        AlcPuppets u = AlcPuppets.get();
        AlcPuppet p = u.puppet();
        List<Object> parts = new ArrayList<Object>();
        for (AlcPuppet.Node n : p.parts()) {
            AlcPuppetRig.State s = u.rig.state(n.id);
            int strokes = 0, reversed = 0;
            for (AlcShape q : Alchemy.canvas.shapes) {
                strokes += q.drawn != null && n.uid.equals(q.drawn.part) ? 1 : 0;
                reversed += q.drawn != null && n.uid.equals(q.drawn.twin) ? 1 : 0;
            }
            double[] m = new double[6];
            s.m.getMatrix(m);
            List<Object> l = new ArrayList<Object>();
            for (double d : m) {
                l.add(Double.valueOf(Math.round(d * 1e4) / 1e4));
            }
            AlcPuppet.Node q = p.parent(n), other = p.mate(n);
            java.awt.geom.Rectangle2D b = n.box();
            parts.add(Json.obj("name", n.title(), "parent", q == null ? null : q.title(), "shapes_on_it", strokes, "reversed_on_it", reversed, "flip", (n.flipX ? "across" : "") + (n.flipX && n.flipY ? " and " : "") + (n.flipY ? "up and down" : ""),
                    "other_side", other == null ? null : other == n ? "itself" : other.title(), "turn", Math.round(Math.toDegrees(s.r) * 10) / 10.0,
                    "matrix", l, "pivot", Json.arr(Math.round(n.px), Math.round(n.py)),
                    "box", Json.arr(Math.round(b.getX()), Math.round(b.getY()), Math.round(b.getWidth()), Math.round(b.getHeight())),
                    "audience_sees", n.seen, "strokes_stay", n.hold));
        }
        List<Object> order = new ArrayList<Object>();
        for (String s : p.layers()) {
            order.add(u.layerName(s));
        }
        return Json.write(Json.obj("parts", parts, "layers_back_to_front", order, "symmetry", u.symmetry(), "nodes", p.nodes.size(), "wires", p.wires.size(), "movement", p.movement, "pen",
                AlcPuppets.MODES[u.mode()], "paint_on", u.onlyName(), "hide_layers", u.isHidden(), "hold_still", u.holdsStill(),
                "intensity", Math.round(u.intensity() * 100) / 100.0, "chosen", u.chosen() == null ? null : u.chosen().title()));
    }
}
