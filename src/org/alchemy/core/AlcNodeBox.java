/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.font.FontRenderContext;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Kinseam: one node as it stands on the node canvas: its rows, where each control and socket is, and
 * how it is drawn. Made again whenever the brush changes.
 */
final class AlcNodeBox {

    static final int TITLE = 24, ROW = 23, WIDTH = 184, PAD = 12, TRACK = 54, VALUE = 34, CHOICE = 92, SWATCH = 32;
    private static final int WIDEST = 300;

    enum Part {
        OUT, IN, SETTING, ORDER, LAYER, NEXT, METER, STRIP, FILE, SECTION
    }

    /** what a folded group's box is */
    static final AlcNodes.Type GROUP = new AlcNodes.Type("group", "Group", "", "", "Several nodes in one box");

    static final class Row {

        /** the node it belongs to: in a group's box, one of those inside */
        AlcGraph.Node of;
        final Part part;
        /** the socket's name, or null */
        final String port;
        final String label;
        final AlcNodes.Kind kind;
        AlcNodes.Setting setting;
        /** a Layer's Colour row holds both its swatches */
        AlcNodes.Setting second;
        /** of a layer in the Brush: 0 the first */
        int layer = -1;
        String end = "";
        /** of a foldaway section's header: which */
        String section;
        /** the way through the node: its socket is on the title line, and has no words */
        boolean main;
        int y, h = ROW;

        Row(Part part, String port, String label, AlcNodes.Kind kind) {
            this.part = part;
            this.port = port;
            this.label = label;
            this.kind = kind;
        }
    }

    final AlcGraph g;
    final AlcGraph.Node n;
    final AlcNodes.Type t;
    /** the folded group it stands for (null: a node). n is then only its place */
    final AlcGraph.Group group;
    /** 1: in the open group, above the others */
    int tier;
    final List<Row> rows = new ArrayList<Row>();
    final int w, h;
    /** how high it is without what can be folded away: nodes below were put with that in mind */
    final int bare;
    final String title, tag;
    /** where it is shown: lower than where it was put (n.y) while an open preview needs the room */
    double y;

    AlcNodeBox(AlcGraph g, AlcGraph.Node n) {
        this(g, n, null);
    }

    /** A folded group, standing at the top left of its nodes */
    AlcNodeBox(AlcGraph g, AlcGraph.Group q) {
        this(g, place(g, q), q);
    }

    private static AlcGraph.Node place(AlcGraph g, AlcGraph.Group q) {
        float x = Float.MAX_VALUE, y = x;
        for (String id : q.in) {
            x = Math.min(x, g.node(id).x);
            y = Math.min(y, g.node(id).y);
        }
        AlcGraph.Node n = new AlcGraph.Node(q.id, GROUP.id, x, y);
        n.preview = main(g, q).preview;
        return n;
    }

    /** the node whose preview is a group's: what comes out of it first */
    static AlcGraph.Node main(AlcGraph g, AlcGraph.Group q) {
        AlcGraph.Node last = null;
        for (String s : q.front) {
            if (s.startsWith(">")) {
                return g.node(s.substring(1, s.indexOf('.')));
            }
        }
        for (String id : q.in) {
            last = g.node(id);
        }
        return last;
    }

    private AlcNodeBox(AlcGraph g, AlcGraph.Node n, AlcGraph.Group q) {
        this.g = g;
        this.n = n;
        group = q;
        y = n.y;
        t = q != null ? GROUP : AlcNodes.get(n.type);
        String source = AlcNodes.source(n.type);
        title = q != null ? q.name : t == null ? n.type : AlcNodes.isPin(n.type) ? g.pinName(n) : t.name;
        tag = q != null ? q.in.size() == 1 ? "1 node" : q.in.size() + " nodes" : t == null ? "newer" : AlcNodes.isPin(n.type) ? "200%" + affects(n) : AlcNodes.BRUSH.equals(n.type) ? "the end"
                : AlcNodes.PEN.equals(n.type) || AlcNodes.isPenSignal(n.type) ? "as you draw" : source != null ? g.choice(n, "when") : "";
        if (q != null) {
            front();
        } else if (t == null) {
            unknown();
        } else if (AlcNodes.BRUSH.equals(n.type)) {
            brush();
        } else {
            plain();
        }
        if (t != null) {
            through();
        }
        int y = TITLE + 4, more = 0;
        for (Row r : rows) {
            r.of = r.of == null ? n : r.of;
            if (r.main) {
                r.y = 0;
                r.h = TITLE;
                continue;
            }
            r.y = y;
            y += r.h;
            more += q != null ? 0 : r.section != null && !AlcNodes.MORE.equals(r.section) || r.setting != null && (!AlcNodes.main(t, r.setting) || r.setting.section != null || r.setting.late || "follow".equals(r.setting.key)) ? r.h : 0;
        }
        h = y == TITLE + 4 ? TITLE : y + 6;   // nothing under it: just the title
        bare = h - more;
        FontRenderContext f = new FontRenderContext(null, true, true);
        double need = width(title, AlcNodeSkin.BOLD, f) + (tag.length() > 0 ? 14 + width(tag, AlcNodeSkin.SMALL, f) : 0) + 20;
        for (Row r : rows) {
            need = r.main ? need : Math.max(need, PAD + width(r.label, AlcNodeSkin.TEXT, f) + 8 + control(r) + PAD);
        }
        w = (int) Math.min(WIDEST, Math.max(rows.size() == 2 && AlcNodes.isPin(n.type) ? 90 : WIDTH, Math.ceil(need)));
    }

    private String affects(AlcGraph.Node n) {
        return "new".equals(g.choice(n, "affects")) ? ", new" : "drawn".equals(g.choice(n, "affects")) ? ", drawn" : "";
    }

    /** its only output, and the input that is worked on, go on the title line, so a chain of nodes runs straight */
    private void through() {
        Row in = null, out = null;
        int ins = 0, outs = 0;
        for (Row r : rows) {
            if (r.part == Part.OUT) {
                out = r;
                outs++;
            } else if (r.part == Part.IN && (group == null ? "a".equals(r.port) : AlcNodeSkin.route(r.kind))) {
                in = r;
                ins++;
            }
        }
        if (out != null && outs == 1) {
            out.main = true;
        }
        if (in != null && ins == 1) {
            in.main = AlcNodeSkin.route(in.kind) || t.in.size() == 1 && t.out.size() == 1 && t.out.get(0).kind == in.kind;
        }
    }

    /** the room a preview takes above a node this wide */
    static int above(double w) {
        return high(w) + 6;
    }

    /** how high its picture is */
    static int high(double w) {
        return (int) (w * 10 / 16);
    }

    /** the top of it all, its preview too */
    double top() {
        return n.preview ? y - above(w) : y;
    }

    static double width(String s, Font f, FontRenderContext c) {
        return s.length() == 0 ? 0 : f.getStringBounds(s, c).getWidth();
    }

    private void unknown() {
        for (AlcGraph.Wire q : g.wires) {
            if (q.from.equals(n.id) && row(q.out, true) == null) {
                rows.add(new Row(Part.OUT, q.out, q.out, AlcNodes.Kind.SIGNAL));
            }
            if (q.to.equals(n.id) && row(q.in, false) == null) {
                rows.add(new Row(Part.IN, q.in, q.in, AlcNodes.Kind.SIGNAL));
            }
        }
    }

    private void plain() {
        boolean layer = AlcNodes.LAYER.equals(n.type), pin = AlcNodes.isPin(n.type);
        for (AlcNodes.Socket s : t.out) {
            rows.add(new Row(Part.OUT, s.id, s.label, s.kind));
        }
        for (AlcNodes.Socket s : t.in) {
            rows.add(in(t, s));
        }
        if (AlcNodes.SVG.equals(n.type)) {
            Row r = new Row(Part.FILE, null, "", null);
            r.h = 36;
            rows.add(r);
        }
        List<AlcNodes.Setting> rest = new ArrayList<AlcNodes.Setting>();
        for (AlcNodes.Setting s : t.settings) {
            if (s.section == null && (!layer || s.colour == null || g.into(n.id, s.key) != null) && AlcNodes.shown(g, n, s)) {
                if (pin ? g.into(n.id, s.key) != null : AlcNodes.above(g, n, s)) {
                    setting(s);
                } else if (!pin) {   // a pin is a tag on its wire, with its value on it: the panel at the side sets it
                    rest.add(s);
                }
            }
        }
        boolean open = n.open.contains(AlcNodes.MORE);
        if (rest.size() > 1 || open && rest.size() > 0) {   // one alone takes no more room than its header would
            Row r = new Row(Part.SECTION, null, open ? AlcNodes.sectionName(AlcNodes.MORE) : rest.size() + " more settings", null);
            r.section = AlcNodes.MORE;
            rows.add(r);
        }
        for (AlcNodes.Setting s : rest) {
            if (open || rest.size() == 1) {
                setting(s);
            }
        }
        sections();
        if (pin) {
            return;
        }
        if ("Signals".equals(t.group)) {
            Row r = new Row(Part.METER, null, "", null);
            r.h = 9;
            rows.add(r);
        } else if ("Colours".equals(t.group)) {
            Row r = new Row(Part.STRIP, null, "", null);
            r.h = 17;
            rows.add(r);
        }
    }

    private static Row in(AlcNodes.Type t, AlcNodes.Socket s) {
        Row r = new Row(Part.IN, s.id, s.label, s.kind);
        if (AlcNodes.LAYER.equals(t.id) && "c".equals(s.id)) {
            r.setting = t.setting("c1");
            r.second = t.setting("c2");
        }
        return r;
    }

    private Row setting(AlcNodes.Setting s) {
        Row r = new Row(Part.SETTING, s.fixed ? null : s.key, s.label, s.fixed ? null : s.takes());
        r.setting = s;
        rows.add(r);
        return r;
    }

    /** a group's box: what comes out, what goes in, then its settings. Two of a name say whose they are */
    private void front() {
        for (int pass = 0; pass < 3; pass++) {
            for (String f : group.front) {
                boolean out = f.startsWith(">");
                int dot = f.indexOf('.');
                AlcGraph.Node a = g.node(f.substring(out ? 1 : 0, dot));
                String port = f.substring(dot + 1);
                AlcNodes.Type k = AlcNodes.get(a.type);
                AlcNodes.Setting s = k == null || out ? null : k.setting(port);
                AlcNodes.Socket o = k == null ? null : k.socket(port, out);
                if (pass != (out ? 0 : s == null ? 1 : 2)) {
                    continue;
                }
                Row r;
                if (s != null) {
                    if (!AlcNodes.shown(g, a, s) && g.into(a.id, port) == null) {
                        continue;   // it does nothing as that node is set now
                    }
                    r = setting(s);
                } else {
                    r = o == null ? new Row(out ? Part.OUT : Part.IN, port, port, AlcNodes.Kind.SIGNAL) : out ? new Row(Part.OUT, port, o.label, o.kind) : in(k, o);
                    rows.add(r);
                }
                r.of = a;
            }
        }
        java.util.Map<Integer, Row> named = new java.util.HashMap<Integer, Row>();
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            boolean twice = false;
            for (Row q : rows) {
                twice |= q != r && q.label.equals(r.label) && (q.part == Part.OUT) == (r.part == Part.OUT);
            }
            if (twice) {
                AlcNodes.Type k = AlcNodes.get(r.of.type);
                Row q = new Row(r.part, r.port, (AlcNodes.isPin(r.of.type) ? g.pinName(r.of) : k == null ? r.of.type : k.name) + " " + r.label.toLowerCase(java.util.Locale.ROOT), r.kind);
                q.of = r.of;
                q.setting = r.setting;
                q.second = r.second;
                named.put(i, q);
            }
        }
        for (java.util.Map.Entry<Integer, Row> e : named.entrySet()) {
            rows.set(e.getKey(), e.getValue());
        }
    }

    /** The nodes it stands for: itself, or all in its group */
    java.util.Collection<String> ids() {
        return group != null ? group.in : java.util.Collections.singleton(n.id);
    }

    /** Is one of these in it? */
    boolean holds(java.util.Collection<String> ids) {
        for (String id : ids()) {
            if (ids.contains(id)) {
                return true;
            }
        }
        return false;
    }

    /** The row of a node's socket or setting */
    Row row(String node, String port, boolean out) {
        if (group == null) {
            return row(port, out);
        }
        for (Row r : rows) {
            if (r.of.id.equals(node) && port.equals(r.port) && out == (r.part == Part.OUT)) {
                return r;
            }
        }
        return null;
    }

    /** its foldaway sections: a header, and when open the settings that matter now */
    private void sections() {
        String at = null;
        for (AlcNodes.Setting s : t.settings) {
            if (s.section == null) {
                continue;
            }
            if (!s.section.equals(at)) {
                at = s.section;
                Row r = new Row(Part.SECTION, null, AlcNodes.sectionName(at), null);
                r.section = at;
                r.end = AlcNodes.summary(g, n, at);
                rows.add(r);
            }
            if (n.open.contains(at) && AlcNodes.shown(g, n, s)) {
                setting(s);
            }
        }
    }

    private void brush() {
        rows.add(new Row(Part.ORDER, null, "Order", null));
        List<AlcGraph.Wire> l = g.connected();
        for (int k = 0; k < l.size(); k++) {
            AlcGraph.Wire in = g.into(l.get(k).from, "a");
            AlcNodes.Type d = in == null ? null : AlcNodes.get(g.node(in.from).type);
            Row r = new Row(Part.LAYER, String.valueOf(k + 1), (k + 1) + " " + (d == null ? "Empty" : d.name), AlcNodes.Kind.LAYER);
            r.layer = k;
            int back = "front".equals(g.order) ? l.size() - 1 : 0;
            r.end = l.size() < 2 ? "" : k == back ? "back" : k == l.size() - 1 - back ? "front" : "";
            rows.add(r);
        }
        if (l.size() < AlcGraph.MAX_LAYERS) {
            rows.add(new Row(Part.NEXT, String.valueOf(l.size() + 1), "Next layer", AlcNodes.Kind.LAYER));
        }
        sections();
    }

    boolean hand() {
        return "hand".equals(g.order);
    }

    /** how much room a row's control takes at its right */
    private int control(Row r) {
        switch (r.part) {
            case ORDER:
                return CHOICE + 18;
            case LAYER:
                return 18 + 34 + (hand() ? 48 : 0);
            case IN:
            case SETTING:
                return r.setting == null ? 0 : r.second != null ? SWATCH * 2 + 5 : r.setting.colour != null ? SWATCH : r.setting.choices != null ? CHOICE : TRACK + 6 + VALUE;
            default:
                return 0;
        }
    }

    Row row(String port, boolean out) {
        for (Row r : rows) {
            if (port.equals(r.port) && out == (r.part == Part.OUT)) {
                return r;
            }
        }
        AlcNodes.Setting s = out || t == null ? null : t.setting(port);
        return s == null ? null : header(s.section == null ? AlcNodes.MORE : s.section);   // folded away: its wire ends at the header
    }

    Row header(String section) {
        for (Row r : rows) {
            if (section.equals(r.section)) {
                return r;
            }
        }
        return null;
    }

    /** the middle of a socket, on the canvas's own scale */
    Point2D.Double socket(Row r) {
        return new Point2D.Double(n.x + (r.part == Part.OUT ? w : 0), y + r.y + r.h / 2.0);
    }

    /** where a row's control is, within the node (null: it has none) */
    Rectangle2D.Double control(Row r, boolean second) {
        double y = r.y + 3, high = r.h - 6;
        if (r.part == Part.ORDER) {
            return new Rectangle2D.Double(w - PAD - CHOICE - 18, y, CHOICE + 18, high);
        } else if (r.part == Part.FILE) {
            return new Rectangle2D.Double(PAD, y, w - 2 * PAD, high);
        } else if (r.setting == null) {
            return null;
        } else if (r.setting.colour != null) {
            return new Rectangle2D.Double(w - PAD - SWATCH - (r.second != null && !second ? SWATCH + 5 : 0), y, SWATCH, high);
        } else if (r.setting.choices != null) {
            return new Rectangle2D.Double(w - PAD - CHOICE, y, CHOICE, high);
        }
        return new Rectangle2D.Double(w - PAD - VALUE - 6 - TRACK, y, TRACK, high);
    }

    /** the arrows of a layer arranged by hand */
    Rectangle2D.Double arrow(Row r, boolean down) {
        return new Rectangle2D.Double(w - PAD - (down ? 21 : 44), r.y + 2, 21, r.h - 4);
    }

    // ---------------------------------------------------------------- drawing

    private static void text(Graphics2D g, String s, double x, double y, Font f, Color c) {
        g.setFont(f);
        g.setColor(c);
        g.drawString(s, (float) x, (float) y);
    }

    static String fit(String s, double room, Font f, FontRenderContext c) {
        if (width(s, f, c) <= room) {
            return s;
        }
        while (s.length() > 1 && width(s + "...", f, c) > room) {
            s = s.substring(0, s.length() - 1);
        }
        return s.trim() + "...";
    }

    /** its words, with their places in the node: so a check can see that none meet */
    List<Rectangle2D> words(FontRenderContext f) {
        List<Rectangle2D> l = new ArrayList<Rectangle2D>();
        for (Row r : rows) {
            if (r.main || r.part == Part.FILE) {   // it has none, or they are inside its control, cut to fit
                l.add(new Rectangle2D.Double(PAD - 2, r.y, 0, r.h));
                continue;
            }
            double wide = width(r.label, AlcNodeSkin.TEXT, f);
            l.add(new Rectangle2D.Double(r.part == Part.OUT ? w - PAD - wide : PAD + (r.layer >= 0 ? 18 : r.section != null ? 14 : 0), r.y, wide, r.h));
        }
        return l;
    }

    void paint(Graphics2D g2, AlcNodeCanvas c, boolean chosen) {
        g2.translate(n.x, y);
        FontRenderContext f = g2.getFontRenderContext();
        AlcGraphRun run = c.run();
        String failed = t == null || run == null ? null : c.failed(this);
        RoundRectangle2D.Double all = new RoundRectangle2D.Double(0, 0, w, h, 12, 12);
        for (int k = group == null ? 0 : 2; k > 0; k--) {   // a small pile: there are more under it
            g2.setColor(AlcNodeSkin.BOX);
            g2.fill(new RoundRectangle2D.Double(k * 4, k * 4, w, h, 12, 12));
            g2.setStroke(new BasicStroke(1f));
            g2.setColor(AlcNodeSkin.EDGE);
            g2.draw(new RoundRectangle2D.Double(k * 4, k * 4, w, h, 12, 12));
        }
        g2.setColor(new Color(0, 0, 0, 60));
        g2.fill(new RoundRectangle2D.Double(1, 3, w, h, 12, 12));
        g2.setColor(AlcNodeSkin.BOX);
        g2.fill(all);
        java.awt.Shape clip = g2.getClip();
        g2.clip(new Rectangle2D.Double(0, 0, w, TITLE));
        g2.setColor(AlcNodeSkin.title(t, chosen));
        g2.fill(new RoundRectangle2D.Double(0, 0, w, Math.min(h, TITLE + 12), 12, 12));
        g2.setClip(clip);
        g2.setStroke(new BasicStroke(chosen || failed != null ? 2f : 1f));
        g2.setColor(failed != null ? AlcTheme.bad() : chosen ? AlcTheme.accent() : AlcNodeSkin.EDGE);
        g2.draw(all);
        if (n.id.equals(c.lit())) {
            g2.setStroke(new BasicStroke(3f));
            g2.setColor(Color.WHITE);
            g2.draw(all);
        }
        String tag = this.tag;
        if (group == null && AlcNodes.PIN.equals(n.type)) {
            tag = c.text(n, t.setting("v")) + affects(n);
        } else if (group == null && AlcNodes.CPIN.equals(n.type)) {
            tag = affects(n).length() > 0 ? "new" : "";
        }
        double tw = width(tag, AlcNodeSkin.SMALL, f);
        if (group == null && AlcNodes.CPIN.equals(n.type)) {   // the colour that comes out of it
            Color[] l = c.strip(n.id);
            for (int i = 0; i < l.length; i++) {
                g2.setColor(l[i]);
                g2.fill(new Rectangle2D.Double(w - 34 + 24.0 * i / l.length, 6, 24.0 / l.length + 0.5, 12));
            }
            g2.setStroke(new BasicStroke(1f));
            g2.setColor(AlcNodeSkin.ON_TITLE);
            g2.draw(new Rectangle2D.Double(w - 34, 6, 24, 12));
            tw += tw > 0 ? 34 : 24;
        }
        text(g2, fit(title, w - 20 - (tw > 0 ? tw + 10 : 0), AlcNodeSkin.BOLD, f), 10, 16.5, AlcNodeSkin.BOLD, AlcNodeSkin.ON_TITLE);
        text(g2, tag, w - 10 - tw, 16, AlcNodeSkin.SMALL, AlcNodeSkin.ON_TITLE);
        for (Row r : rows) {
            paint(g2, c, r, f);
        }
        String below = t == null ? "From a newer Kinseam" : failed != null ? failed : c.note(this);
        if (below != null) {
            text(g2, fit(below, w + 40, AlcNodeSkin.SMALL, f), 4, h + (group == null ? 14 : 22), AlcNodeSkin.SMALL, failed != null ? AlcTheme.bad() : t == null ? AlcTheme.textDim() : AlcTheme.warn());
        }
        if (n.preview) {
            picture(g2, c.preview(group != null ? main(g, group).id : n.id), chosen, f);
        }
        g2.translate(-n.x, -y);
    }

    /** what the brush has made up to here, above the node (p null: not drawn yet) */
    private void picture(Graphics2D g2, AlcNodePreview p, boolean chosen, FontRenderContext f) {
        int high = high(w), top = -above(w);
        String words = p == null ? "" : p.words();
        g2.setColor(AlcNodeSkin.WELL);
        g2.fillRect(0, top, w, high);
        if (p != null && p.image() != null && words.length() == 0) {
            java.awt.Image i = p.image();
            Object was = g2.getRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION);
            g2.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2.drawImage(i, 0, top, w, high, null);
            if (was != null) {
                g2.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, was);
            }
        }
        text(g2, words, (w - width(words, AlcNodeSkin.SMALL, f)) / 2, top + high / 2.0 + 4, AlcNodeSkin.SMALL, AlcTheme.textDim());
        g2.setStroke(new BasicStroke(chosen ? 2f : 1f));
        g2.setColor(chosen ? AlcTheme.accent() : AlcTheme.line());
        g2.draw(new Rectangle2D.Double(0, top, w, high));
    }

    private void paint(Graphics2D g2, AlcNodeCanvas c, Row r, FontRenderContext f) {
        double base = r.y + r.h / 2.0 + 4;
        Color words = AlcTheme.text(), dim = AlcTheme.textDim();
        AlcGraph.Wire in = r.port == null || r.part == Part.OUT ? null : r.part == Part.LAYER ? g.connected().get(r.layer) : g.into(r.of.id, r.port);
        switch (r.part) {
            case OUT:
                if (r.main) {
                    break;
                }
                text(g2, r.label, w - PAD - width(r.label, AlcNodeSkin.TEXT, f), base, AlcNodeSkin.TEXT, words);
                break;
            case ORDER:
                text(g2, r.label, PAD, base, AlcNodeSkin.TEXT, words);
                choice(g2, control(r, false), order(g.order), false, f);
                if (c.orderDiffers()) {
                    dot(g2, r);
                }
                break;
            case LAYER:
                Rectangle2D.Double sw = new Rectangle2D.Double(PAD, r.y + r.h / 2.0 - 5.5, 11, 11);
                g2.setColor(c.layerColour(in));
                g2.fill(sw);
                g2.setStroke(new BasicStroke(1f));
                g2.setColor(AlcTheme.line());
                g2.draw(sw);
                text(g2, r.label, PAD + 18, base, AlcNodeSkin.TEXT, words);
                double right = w - PAD - (hand() ? 50 : 0);
                text(g2, r.end, right - width(r.end, AlcNodeSkin.SMALL, f), base, AlcNodeSkin.SMALL, dim);
                if (hand()) {
                    arrow(g2, arrow(r, false), false, r.layer > 0);
                    arrow(g2, arrow(r, true), true, r.layer < g.connected().size() - 1);
                }
                break;
            case SECTION:
                boolean open = n.open.contains(r.section);
                g2.setStroke(new BasicStroke(1f));
                g2.setColor(AlcTheme.lineAlpha());
                g2.draw(new java.awt.geom.Line2D.Double(1, r.y, w - 1, r.y));
                if (open) {
                    triangle(g2, PAD + 4, r.y + r.h / 2.0, true, dim);
                } else {
                    java.awt.geom.AffineTransform was2 = g2.getTransform();
                    g2.rotate(-Math.PI / 2, PAD + 4, r.y + r.h / 2.0);
                    triangle(g2, PAD + 4, r.y + r.h / 2.0, true, dim);
                    g2.setTransform(was2);
                }
                double name = width(r.label, AlcNodeSkin.BOLD, f);
                text(g2, r.label, PAD + 14, base, AlcNodeSkin.BOLD, words);
                String end = fit(r.end, w - 2 * PAD - 14 - name - 10, AlcNodeSkin.SMALL, f);
                text(g2, end, w - PAD - width(end, AlcNodeSkin.SMALL, f), base, AlcNodeSkin.SMALL, dim);
                if (!open && c.differsIn(n.id, r.section)) {
                    dot(g2, r);
                }
                break;
            case METER:
                g2.setColor(AlcNodeSkin.CONTROL);
                g2.fill(new RoundRectangle2D.Double(PAD, r.y + 2, w - 2 * PAD, 4, 4, 4));
                float v = c.level(n.id);
                if (v > 0) {
                    g2.setColor(AlcNodeSkin.of(t));
                    g2.fill(new RoundRectangle2D.Double(PAD, r.y + 2, (w - 2 * PAD) * Math.min(1, v), 4, 4, 4));
                }
                break;
            case FILE:
                file(g2, control(r, false), f);
                break;
            case STRIP:
                Color[] l = c.strip(n.id);
                for (int i = 0; i < l.length; i++) {
                    g2.setColor(l[i]);
                    g2.fill(new Rectangle2D.Double(PAD + (w - 2.0 * PAD) * i / l.length, r.y + 3, (w - 2.0 * PAD) / l.length + 0.5, 10));
                }
                g2.setStroke(new BasicStroke(1f));
                g2.setColor(AlcTheme.line());
                g2.draw(new Rectangle2D.Double(PAD, r.y + 3, w - 2 * PAD, 10));
                break;
            default:
                if (r.main) {
                    break;
                }
                text(g2, group == null ? r.label : fit(r.label, w - 2 * PAD - 8 - control(r), AlcNodeSkin.TEXT, f), PAD, base, AlcNodeSkin.TEXT, r.part == Part.NEXT ? dim : words);
                if (r.setting != null && c.differs(r.of.id, r.setting.key)) {
                    dot(g2, r);
                }
                if (r.setting != null) {
                    setting(g2, c, r, in, base, f);
                }
        }
        if (r.port != null) {
            Point2D.Double p = socket(r);
            int state = c.state(this, r);
            Composite was = g2.getComposite();
            if (state == AlcNodeCanvas.FADED) {
                g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.22f));
            }
            if (c.small(this, r)) {
                AlcNodeSkin.hollow(g2, r.kind, p.x - n.x, p.y - y, AlcNodeSkin.of(r.kind));
                return;
            }
            AlcNodeSkin.socket(g2, r.kind, p.x - n.x, p.y - y, AlcNodeSkin.SOCKET * (state == AlcNodeCanvas.FITS || state == AlcNodeCanvas.REFUSED ? 1.5 : 1),
                    state == AlcNodeCanvas.REFUSED ? AlcTheme.bad() : t == null ? AlcTheme.textDim() : AlcNodeSkin.of(r.kind));
            g2.setComposite(was);
        }
    }

    /** the gold dot: this variation changes it */
    private void dot(Graphics2D g2, Row r) {
        g2.setColor(new Color(214, 170, 60));
        g2.fill(new java.awt.geom.Ellipse2D.Double(PAD - 6.5, r.y + r.h / 2.0 - 9, 5, 5));
    }

    /** the drawing, small, and its file; or where to choose one */
    private void file(Graphics2D g2, Rectangle2D.Double b, FontRenderContext f) {
        RoundRectangle2D.Double all = new RoundRectangle2D.Double(b.x, b.y, b.width, b.height, 5, 5);
        g2.setColor(AlcNodeSkin.CONTROL);
        g2.fill(all);
        g2.setStroke(new BasicStroke(1f));
        g2.setColor(AlcTheme.line());
        g2.draw(all);
        String s = "Choose SVG file...";
        double left = b.x + 10;
        if (n.drawing != null) {
            double side = b.height - 4;
            int px = (int) Math.max(8, Math.min(256, Math.ceil(side * g2.getTransform().getScaleX())));
            g2.drawImage(n.drawing.picture(px, AlcTheme.text()), new java.awt.geom.AffineTransform(side / px, 0, 0, side / px, b.x + 3, b.y + 2), null);
            left = b.x + side + 12;
            s = n.drawing.name.length() == 0 ? "A drawing" : n.drawing.name;
        }
        text(g2, fit(s, b.x + b.width - 6 - left, AlcNodeSkin.TEXT, f), left, b.getCenterY() + 4, AlcNodeSkin.TEXT, AlcTheme.text());
    }

    static String order(String o) {
        return "hand".equals(o) ? "By hand" : "front".equals(o) ? "First in front" : "First at back";
    }

    private void setting(Graphics2D g2, AlcNodeCanvas c, Row r, AlcGraph.Wire in, double base, FontRenderContext f) {
        AlcNodes.Setting s = r.setting;
        Rectangle2D.Double b = control(r, false);
        if (s.colour != null) {
            boolean wire = in != null && in.broken == null && (r.second == null || c.kindOf(in) == AlcNodes.Kind.COLOUR);
            if (wire) {
                String from = "from the wire";
                text(g2, from, w - PAD - width(from, AlcNodeSkin.SMALL, f), base, AlcNodeSkin.SMALL, AlcTheme.textDim());
                return;
            }
            swatch(g2, b, c.colour(r.of, s));
            if (r.second != null) {
                swatch(g2, control(r, true), c.colour(r.of, r.second));
            }
        } else if (s.choices != null) {
            choice(g2, b, in == null ? s.names ? picture(g.choice(r.of, s.key)) : cap(g.choice(r.of, s.key)) : "by the wire", in != null, f);
        } else {
            String fed = fed(c, r, in);
            if (fed != null) {
                fed = fit(fed, w - 2 * PAD - width(r.label, AlcNodeSkin.TEXT, f) - 8, AlcNodeSkin.SMALL, f);
                text(g2, fed, w - PAD - width(fed, AlcNodeSkin.SMALL, f), base, AlcNodeSkin.SMALL, AlcNodes.isPin(g.node(in.from).type) ? AlcNodeSkin.PIN : AlcNodeSkin.of(AlcNodes.Kind.SIGNAL));
                return;
            }
            float v = c.value(r.of, s), at = s.max > s.min ? (v - s.min) / (s.max - s.min) : 0;
            double mid = r.y + r.h / 2.0;
            Color on = AlcNodes.isPin(r.of.type) ? AlcNodeSkin.PIN : AlcTheme.accent();
            g2.setColor(AlcNodeSkin.CONTROL);
            g2.fill(new RoundRectangle2D.Double(b.x, mid - 2.5, b.width, 5, 5, 5));
            g2.setColor(on);
            g2.fill(new RoundRectangle2D.Double(b.x, mid - 2.5, b.width * at, 5, 5, 5));
            g2.fill(new java.awt.geom.Ellipse2D.Double(b.x + b.width * at - 5, mid - 5, 10, 10));
            String shown = c.text(r.of, s);
            text(g2, shown, w - PAD - width(shown, AlcNodeSkin.SMALL, f), base, AlcNodeSkin.SMALL, AlcTheme.text());
        }
    }

    /** "40 x Pressure": a number that a signal is plugged into, in words (null: nothing is, so it has its slider) */
    String fed(AlcNodeCanvas c, Row r, AlcGraph.Wire in) {
        if (in == null || in.broken != null || r.setting == null || r.setting.colour != null || r.setting.choices != null) {
            return null;
        }
        AlcGraph.Node a = g.node(in.from);
        AlcNodes.Type k = AlcNodes.get(a.type);
        return c.text(r.of, r.setting) + " \u00d7 " + (AlcNodes.isPin(a.type) ? g.pinName(a) : k == null ? a.type : k.name);
    }

    /** a texture's name as it is shown */
    static String picture(String s) {
        if ("all".equals(s)) {
            return "All shapes";
        }
        int dot = s.lastIndexOf('.');
        return cap(s.substring(s.lastIndexOf('/') + 1, dot > s.lastIndexOf('/') ? dot : s.length()));
    }

    static String cap(String s) {
        if ("all".equals(s) || "new".equals(s)) {
            return "all".equals(s) ? "All strokes" : "New strokes";   // what a pin affects
        }
        if ("follow the line".equals(s)) {
            return "Follow line";
        }
        if ("drawn".equals(s)) {
            return "As drawn";
        }
        return s.length() == 0 ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static void swatch(Graphics2D g2, Rectangle2D.Double b, Color c) {
        g2.setColor(c);
        g2.fill(b);
        g2.setStroke(new BasicStroke(1f));
        g2.setColor(AlcTheme.line());
        g2.draw(b);
    }

    private static void choice(Graphics2D g2, Rectangle2D.Double b, String s, boolean dim, FontRenderContext f) {
        g2.setColor(AlcNodeSkin.CONTROL);
        g2.fill(new RoundRectangle2D.Double(b.x, b.y, b.width, b.height, 5, 5));
        g2.setStroke(new BasicStroke(1f));
        g2.setColor(AlcTheme.line());
        g2.draw(new RoundRectangle2D.Double(b.x, b.y, b.width, b.height, 5, 5));
        text(g2, fit(s, b.width - 20, AlcNodeSkin.SMALL, f), b.x + 6, b.y + b.height / 2 + 4, AlcNodeSkin.SMALL, dim ? AlcTheme.textDim() : AlcTheme.text());
        triangle(g2, b.x + b.width - 9, b.y + b.height / 2, true, AlcTheme.textDim());
    }

    private static void arrow(Graphics2D g2, Rectangle2D.Double b, boolean down, boolean can) {
        g2.setStroke(new BasicStroke(1f));
        g2.setColor(AlcTheme.lineAlpha());
        g2.draw(new RoundRectangle2D.Double(b.x, b.y, b.width, b.height, 5, 5));
        triangle(g2, b.x + b.width / 2, b.y + b.height / 2, down, can ? AlcTheme.text() : AlcTheme.lineAlpha());
    }

    private static void triangle(Graphics2D g2, double x, double y, boolean down, Color c) {
        java.awt.geom.Path2D p = new java.awt.geom.Path2D.Double();
        double s = down ? 1 : -1;
        p.moveTo(x - 4, y - 2 * s);
        p.lineTo(x + 4, y - 2 * s);
        p.lineTo(x, y + 3 * s);
        p.closePath();
        g2.setColor(c);
        g2.fill(p);
    }
}
