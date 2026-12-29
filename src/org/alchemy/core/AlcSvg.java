/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Minimal SVG reader for Kinseam: the shapes of path, rect, circle, ellipse, line, polyline and
 * polygon elements, including group and element transforms. read() gives their outlines alone, for
 * stamps and nibs; doc() gives them with their colours and outlines, for a drawing. Text, gradients
 * and pictures are never read, and nothing outside the file is ever fetched.
 */
public final class AlcSvg {

    private AlcSvg() {
    }

    /** Every drawable element of the file as its own outline (in document coordinates). */
    public static List<GeneralPath> read(File file) {
        List<GeneralPath> out = new ArrayList<GeneralPath>();
        try {
            Document doc = builder().parse(file);
            walk(doc.getDocumentElement(), new AffineTransform(), out);
        } catch (Exception ex) {
            System.out.println("SVG: could not read " + file.getName() + " - " + ex.getMessage());
        }
        return out;
    }

    private static DocumentBuilder builder() throws ParserConfigurationException {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(false);
        f.setValidating(false);
        trySet(f, XMLConstants.FEATURE_SECURE_PROCESSING, true);
        // Never fetch DTDs or external entities
        trySet(f, "http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        trySet(f, "http://xml.org/sax/features/external-general-entities", false);
        trySet(f, "http://xml.org/sax/features/external-parameter-entities", false);
        f.setExpandEntityReferences(false);
        return f.newDocumentBuilder();
    }

    private static void trySet(DocumentBuilderFactory f, String feature, boolean v) {
        try {
            f.setFeature(feature, v);
        } catch (Exception ex) {
        }
    }

    private static void walk(Element e, AffineTransform parent, List<GeneralPath> out) {
        String tag = local(e.getTagName());
        if (tag.equals("defs") || tag.equals("clipPath") || tag.equals("mask") || tag.equals("symbol")
                || tag.equals("pattern") || tag.equals("marker") || tag.equals("style") || tag.equals("metadata")) {
            return;
        }
        if ("none".equals(e.getAttribute("display"))) {
            return;
        }
        AffineTransform t = new AffineTransform(parent);
        String tr = e.getAttribute("transform");
        if (tr.length() > 0) {
            t.concatenate(parseTransform(tr));
        }
        Shape s = shape(e, tag, 100, 100);
        if (s != null) {
            GeneralPath gp = new GeneralPath(s);
            gp.transform(t);
            if (gp.getBounds2D().getWidth() > 0 || gp.getBounds2D().getHeight() > 0) {
                out.add(gp);
            }
        }
        NodeList kids = e.getChildNodes();
        for (int i = 0; i < kids.getLength(); i++) {
            Node n = kids.item(i);
            if (n instanceof Element) {
                walk((Element) n, t, out);
            }
        }
    }

    /** An element's outline where it stands, or null. Percentages are of across and down */
    private static Shape shape(Element e, String tag, float across, float down) {
        Shape s = null;
        try {
            if (tag.equals("path")) {
                s = parsePath(e.getAttribute("d"));
            } else if (tag.equals("rect")) {
                float w = num(e, "width", across), h = num(e, "height", down);
                float rx = num(e, "rx", across), ry = num(e, "ry", down);
                if (rx == 0) {
                    rx = ry;
                }
                if (ry == 0) {
                    ry = rx;
                }
                s = rx > 0 ? new RoundRectangle2D.Float(num(e, "x", across), num(e, "y", down), w, h, rx * 2, ry * 2)
                        : new Rectangle2D.Float(num(e, "x", across), num(e, "y", down), w, h);
            } else if (tag.equals("circle")) {
                float r = num(e, "r", (across + down) / 2);
                s = new Ellipse2D.Float(num(e, "cx", across) - r, num(e, "cy", down) - r, r * 2, r * 2);
            } else if (tag.equals("ellipse")) {
                float rx = num(e, "rx", across), ry = num(e, "ry", down);
                s = new Ellipse2D.Float(num(e, "cx", across) - rx, num(e, "cy", down) - ry, rx * 2, ry * 2);
            } else if (tag.equals("line")) {
                GeneralPath p = new GeneralPath();
                p.moveTo(num(e, "x1", across), num(e, "y1", down));
                p.lineTo(num(e, "x2", across), num(e, "y2", down));
                s = p;
            } else if (tag.equals("polyline") || tag.equals("polygon")) {
                float[] v = numbers(e.getAttribute("points"));
                if (v.length >= 4) {
                    GeneralPath p = new GeneralPath();
                    p.moveTo(v[0], v[1]);
                    for (int i = 2; i + 1 < v.length; i += 2) {
                        p.lineTo(v[i], v[i + 1]);
                    }
                    if (tag.equals("polygon")) {
                        p.closePath();
                    }
                    s = p;
                }
            }
        } catch (Exception ex) {
            s = null;
        }
        return s;
    }

    private static String local(String tag) {
        int c = tag.indexOf(':');
        return c >= 0 ? tag.substring(c + 1) : tag;
    }

    private static float num(Element e, String attr, float all) {
        String v = e.getAttribute(attr).trim();
        return v.length() == 0 ? 0 : number(v, 0) * (v.endsWith("%") ? all / 100 : 1);
    }

    /** The first number in a text */
    static float number(String v, float none) {
        Matcher m = NUMBER.matcher(v == null ? "" : v);
        return m.find() ? Float.parseFloat(m.group()) : none;
    }
    private static final Pattern NUMBER = Pattern.compile("[-+]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?");

    private static float[] numbers(String s) {
        Matcher m = NUMBER.matcher(s);
        List<Float> l = new ArrayList<Float>();
        while (m.find()) {
            l.add(Float.parseFloat(m.group()));
        }
        float[] a = new float[l.size()];
        for (int i = 0; i < a.length; i++) {
            a[i] = l.get(i);
        }
        return a;
    }

    static AffineTransform parseTransform(String s) {
        AffineTransform t = new AffineTransform();
        int at = 0;
        while (true) {
            int open = s.indexOf('(', at), close = open < 0 ? -1 : s.indexOf(')', open);
            if (close < 0) {
                break;
            }
            int end = open;
            while (end > at && Character.isWhitespace(s.charAt(end - 1))) {
                end--;
            }
            int start = end;
            while (start > at && Character.isLetter(s.charAt(start - 1))) {
                start--;
            }
            String op = s.substring(start, end);
            float[] v = numbers(s.substring(open + 1, close));
            at = close + 1;
            if (op.equals("matrix") && v.length == 6) {
                t.concatenate(new AffineTransform(v[0], v[1], v[2], v[3], v[4], v[5]));
            } else if (op.equals("translate") && v.length >= 1) {
                t.translate(v[0], v.length > 1 ? v[1] : 0);
            } else if (op.equals("scale") && v.length >= 1) {
                t.scale(v[0], v.length > 1 ? v[1] : v[0]);
            } else if (op.equals("rotate") && v.length >= 1) {
                if (v.length >= 3) {
                    t.rotate(Math.toRadians(v[0]), v[1], v[2]);
                } else {
                    t.rotate(Math.toRadians(v[0]));
                }
            } else if (op.equals("skewX") && v.length >= 1) {
                t.shear(Math.tan(Math.toRadians(v[0])), 0);
            } else if (op.equals("skewY") && v.length >= 1) {
                t.shear(0, Math.tan(Math.toRadians(v[0])));
            }
        }
        return t;
    }

    // ------------------------------------------------------------- a drawing, with its colours

    public static final int MAX_BYTES = 2000000, MAX_SHAPES = 600, MAX_POINTS = 20000;

    /** Why a file can't be used, in words for the artist */
    public static final class Refused extends Exception {

        Refused(String why) {
            super(why);
        }
    }

    /** A filled shape. An outline is one too */
    static final class Item {

        /** in the file's own places, and with its own winding */
        final GeneralPath path;
        /** null: the Layer's */
        final Color colour;
        /** 1..255 */
        final int alpha;
        /** which of the file's own pieces it is part of: a place in Doc.names */
        int piece;

        Item(GeneralPath path, Color colour, int alpha) {
            this.path = path;
            this.colour = colour;
            this.alpha = alpha;
        }
    }

    static final class Doc {

        /** back to front */
        final List<Item> items = new ArrayList<Item>();
        /** what was left out: text, pictures, linked shapes, clipping, gradients */
        final Set<String> left = new LinkedHashSet<String>();
        /** the file's pieces: what lies side by side at its top, by the names the drawing app gave them ("": none) */
        final List<String> names = new ArrayList<String>();
        private int points, piece;

        private void add(GeneralPath p, Color colour, float alpha) throws Refused {
            int a = Math.round(Math.min(1, alpha) * 255), n = 0;
            if (a < 1) {
                return;
            }
            float[] c = new float[6];
            for (PathIterator it = p.getPathIterator(null); !it.isDone(); it.next(), n++) {
                int k = it.currentSegment(c);
                for (int i = 0; i < (k == PathIterator.SEG_CLOSE ? 0 : k == PathIterator.SEG_CUBICTO ? 6 : k == PathIterator.SEG_QUADTO ? 4 : 2); i++) {
                    if (!(Math.abs(c[i]) < 1e7f)) {
                        return;   // nonsense
                    }
                }
            }
            points += n;
            if (points > MAX_POINTS) {
                throw new Refused("This drawing has more than 20,000 points.");
            }
            if (items.size() >= MAX_SHAPES) {
                throw new Refused("This drawing has more than 600 shapes.");
            }
            Item it = new Item(p, colour, a);
            it.piece = piece;
            items.add(it);
        }
    }

    /** An element still to be read, and what it takes from its group */
    private static final class Todo {

        final Element e;
        final AffineTransform t;
        final Map<String, String> group;
        final float opacity;
        final int piece;

        Todo(Element e, AffineTransform t, Map<String, String> group, float opacity, int piece) {
            this.piece = piece;
            this.e = e;
            this.t = t;
            this.group = group;
            this.opacity = opacity;
        }
    }

    private static final List<String> TEXTS = Arrays.asList("text", "tspan", "textPath", "foreignObject", "flowRoot");
    private static final List<String> HIDDEN = Arrays.asList("defs", "clipPath", "mask", "symbol", "pattern", "marker", "style", "metadata", "script",
            "linearGradient", "radialGradient", "filter", "title", "desc");

    /** A drawing's shapes with their colours, back to front. bytes: the file's size, if known (0: not) */
    static Doc doc(InputStream in, long bytes) throws Refused, IOException {
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        byte[] part = new byte[65536];
        for (int n; bytes <= MAX_BYTES && all.size() <= MAX_BYTES && (n = in.read(part)) > 0;) {
            all.write(part, 0, n);
        }
        if (bytes > MAX_BYTES || all.size() > MAX_BYTES) {
            throw new Refused("This file is over 2 MB.");
        }
        Element root;
        try {
            DocumentBuilder b = builder();
            b.setErrorHandler(null);
            root = b.parse(new ByteArrayInputStream(all.toByteArray())).getDocumentElement();
        } catch (Exception ex) {
            root = null;
        }
        if (root == null || !local(root.getTagName()).equals("svg")) {
            throw new Refused("This isn't an SVG file.");
        }
        AlcSvgStyle style = new AlcSvgStyle();
        for (Element e : in(root)) {
            if (local(e.getTagName()).equals("style")) {
                style.add(e.getTextContent());
            }
        }
        float[] box = numbers(root.getAttribute("viewBox"));
        float across = box.length == 4 ? box[2] : number(root.getAttribute("width"), 100), down = box.length == 4 ? box[3] : number(root.getAttribute("height"), 100);
        Doc d = new Doc();
        Element top = root;
        for (List<Element> k = drawn(top); k.size() == 1 && local(k.get(0).getTagName()).equals("g") && !drawn(k.get(0)).isEmpty(); k = drawn(top)) {
            top = k.get(0);   // groups round everything
        }
        List<Element> pieces = drawn(top);
        for (Element e : pieces) {
            String n = e.getAttribute("inkscape:label");
            n = n.length() > 0 ? n : e.getAttribute("data-name").length() > 0 ? e.getAttribute("data-name") : e.getAttribute("id");
            d.names.add(n.replaceAll("[_\\-]+", " ").trim());
        }
        if (d.names.isEmpty()) {
            d.names.add("");
        }
        Deque<Todo> todo = new ArrayDeque<Todo>();
        todo.push(new Todo(root, new AffineTransform(), new HashMap<String, String>(), 1, 0));
        while (!todo.isEmpty()) {
            Todo q = todo.pop();
            d.piece = q.piece;
            String tag = local(q.e.getTagName());
            if (HIDDEN.contains(tag)) {
                continue;
            }
            Map<String, String> look = style.of(q.e, tag, q.group);
            if ("none".equals(look.get("display"))) {
                continue;
            }
            String no = TEXTS.contains(tag) ? "text" : tag.equals("image") ? "pictures" : tag.equals("use") ? "linked shapes" : null;
            if (no != null) {
                d.left.add(no);
                continue;
            }
            if (clips(look.get("clip-path")) || clips(look.get("mask"))) {
                d.left.add("clipping");
            }
            if (clips(look.get("filter"))) {
                d.left.add("filters");
            }
            float opacity = q.opacity * fraction(look.get("opacity"));
            AffineTransform t = new AffineTransform(q.t);
            t.concatenate(parseTransform(q.e.getAttribute("transform")));
            String v = look.get("visibility");
            Shape s = "hidden".equals(v) || "collapse".equals(v) ? null : shape(q.e, tag, across, down);
            if (s != null) {
                paint(d, s, tag, look, t, opacity);
            }
            for (Node n = q.e.getLastChild(); n != null; n = n.getPreviousSibling()) {
                if (n instanceof Element) {
                    todo.push(new Todo((Element) n, t, look, opacity, q.e == top ? Math.max(0, pieces.indexOf(n)) : q.piece));
                }
            }
        }
        if (d.items.isEmpty()) {
            StringBuilder b = new StringBuilder("There are no shapes in this file.");
            if (!d.left.isEmpty()) {
                b.append(" Kinseam can't use its ").append(words(d.left)).append('.');
            }
            throw new Refused(b.toString());
        }
        return d;
    }

    /** The elements in this one that can be drawn */
    private static List<Element> drawn(Element e) {
        List<Element> l = new ArrayList<Element>();
        for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element && !HIDDEN.contains(local(((Element) n).getTagName())) && !local(((Element) n).getTagName()).equals("namedview")
                    && !"none".equals(((Element) n).getAttribute("display"))) {
                l.add((Element) n);
            }
        }
        return l;
    }

    /** "text, pictures and clipping" */
    static String words(Collection<String> l) {
        StringBuilder b = new StringBuilder();
        int k = 0;
        for (String s : l) {
            b.append(k == 0 ? "" : k == l.size() - 1 ? " and " : ", ").append(s);
            k++;
        }
        return b.toString();
    }

    /** Every element under one, without calling itself (a file can be thousands deep) */
    private static List<Element> in(Element root) {
        List<Element> l = new ArrayList<Element>();
        Node n = root;
        while (n != null) {
            if (n instanceof Element) {
                l.add((Element) n);
            }
            Node next = n.getFirstChild();
            while (next == null && n != null && n != root) {
                next = n.getNextSibling();
                n = next == null ? n.getParentNode() : n;
            }
            n = next;
        }
        return l;
    }

    private static boolean clips(String v) {
        return v != null && !v.equals("none") && v.length() > 0;
    }

    private static float fraction(String v) {
        return v == null ? 1 : AlcSvgStyle.part(v, 1);
    }

    /** A shape's inside and its outline, as filled shapes */
    private static void paint(Doc d, Shape s, String tag, Map<String, String> look, AffineTransform t, float opacity) throws Refused {
        Rectangle2D r = s.getBounds2D();
        AlcSvgStyle.Paint fill = AlcSvgStyle.paint(look.get("fill"), look.get("color"));
        if (!fill.none && !tag.equals("line") && r.getWidth() > 0 && r.getHeight() > 0) {
            GeneralPath p = new GeneralPath("evenodd".equals(look.get("fill-rule")) ? GeneralPath.WIND_EVEN_ODD : GeneralPath.WIND_NON_ZERO);
            p.append(s, false);
            p.transform(t);
            if (fill.gradient) {
                d.left.add("gradients");
            }
            d.add(p, fill.colour, opacity * fill.alpha * fraction(look.get("fill-opacity")));
        }
        AlcSvgStyle.Paint line = AlcSvgStyle.paint(look.get("stroke"), look.get("color"));
        float wide = look.containsKey("stroke-width") ? number(look.get("stroke-width"), 1) : 1;
        double size = Math.max(Math.max(r.getWidth(), r.getHeight()), wide);
        if (!look.containsKey("stroke") || line.none || !(wide > 0) || !(size < 1e7)) {
            return;
        }
        if (line.gradient) {
            d.left.add("gradients");
        }
        if (clips(look.get("stroke-dasharray"))) {
            d.left.add("dashes");
        }
        // outlined at a size where the curves come out exact, however small the drawing is
        double up = 1000 / size;
        String cap = look.get("stroke-linecap"), join = look.get("stroke-linejoin");
        Shape o = new BasicStroke((float) (wide * up),
                "round".equals(cap) ? BasicStroke.CAP_ROUND : "square".equals(cap) ? BasicStroke.CAP_SQUARE : BasicStroke.CAP_BUTT,
                "round".equals(join) ? BasicStroke.JOIN_ROUND : "bevel".equals(join) ? BasicStroke.JOIN_BEVEL : BasicStroke.JOIN_MITER,
                Math.max(1, number(look.get("stroke-miterlimit"), 4)))
                .createStrokedShape(AffineTransform.getScaleInstance(up, up).createTransformedShape(s));
        AffineTransform back = new AffineTransform(t);
        back.scale(1 / up, 1 / up);
        GeneralPath p = new GeneralPath(GeneralPath.WIND_NON_ZERO);
        p.append(o.getPathIterator(back), false);
        d.add(p, line.colour, opacity * line.alpha * fraction(look.get("stroke-opacity")));
    }

    // ------------------------------------------------------------- path data
    /** Path data, one command letter or number at a time; anything else is passed over */
    private static final class Cursor {

        private final String d;
        private final Matcher number;
        private int i;

        Cursor(String d) {
            this.d = d;
            number = NUMBER.matcher(d);
            skip();
        }

        private static boolean command(char c) {
            return "MmZzLlHhVvCcSsQqTtAa".indexOf(c) >= 0;
        }

        private void skip() {
            while (i < d.length() && !command(d.charAt(i))) {
                char c = d.charAt(i);
                if ((c >= '0' && c <= '9' || c == '.' || c == '-' || c == '+') && number.region(i, d.length()).lookingAt()) {
                    return;
                }
                i++;
            }
        }

        boolean more() {
            return i < d.length();
        }

        boolean letter() {
            return command(d.charAt(i));
        }

        char next() {
            char c = d.charAt(i++);
            skip();
            return c;
        }

        /** the next number (0 at the end) */
        float num() {
            if (!more()) {
                return 0;
            }
            if (letter()) {
                throw new NumberFormatException("a number is missing");
            }
            number.region(i, d.length()).lookingAt();
            float f = Float.parseFloat(number.group());
            i = number.end();
            skip();
            return f;
        }

        /** an arc's flag: one character, which many programs run into what follows */
        boolean flag() {
            if (more() && (d.charAt(i) == '0' || d.charAt(i) == '1')) {
                boolean on = d.charAt(i++) == '1';
                skip();
                return on;
            }
            return num() != 0;
        }
    }

    /** Parse SVG path data ("d" attribute) into a GeneralPath. */
    public static GeneralPath parsePath(String d) {
        Cursor in = new Cursor(d);
        GeneralPath p = new GeneralPath();
        float x = 0, y = 0, sx = 0, sy = 0;     // current and subpath start
        float cx = 0, cy = 0;                   // last control point
        char cmd = 0, prev = 0;
        while (in.more()) {
            if (in.letter()) {
                cmd = in.next();
                if (cmd == 'Z' || cmd == 'z') {
                    p.closePath();
                    x = sx;
                    y = sy;
                    prev = cmd;
                    continue;
                }
            } else if (cmd == 0) {
                break;
            }
            boolean rel = Character.isLowerCase(cmd);
            float ox = rel ? x : 0, oy = rel ? y : 0;
            switch (Character.toUpperCase(cmd)) {
                case 'M':
                    x = ox + in.num();
                    y = oy + in.num();
                    p.moveTo(x, y);
                    sx = x;
                    sy = y;
                    cmd = rel ? 'l' : 'L';    // following pairs are lines
                    break;
                case 'L':
                    x = ox + in.num();
                    y = oy + in.num();
                    p.lineTo(x, y);
                    break;
                case 'H':
                    x = ox + in.num();
                    p.lineTo(x, y);
                    break;
                case 'V':
                    y = oy + in.num();
                    p.lineTo(x, y);
                    break;
                case 'C': {
                    float x1 = ox + in.num(), y1 = oy + in.num();
                    cx = ox + in.num();
                    cy = oy + in.num();
                    x = ox + in.num();
                    y = oy + in.num();
                    p.curveTo(x1, y1, cx, cy, x, y);
                    break;
                }
                case 'S': {
                    boolean smooth = "CcSs".indexOf(prev) >= 0;
                    float x1 = smooth ? 2 * x - cx : x, y1 = smooth ? 2 * y - cy : y;
                    cx = ox + in.num();
                    cy = oy + in.num();
                    x = ox + in.num();
                    y = oy + in.num();
                    p.curveTo(x1, y1, cx, cy, x, y);
                    break;
                }
                case 'Q':
                    cx = ox + in.num();
                    cy = oy + in.num();
                    x = ox + in.num();
                    y = oy + in.num();
                    p.quadTo(cx, cy, x, y);
                    break;
                case 'T': {
                    boolean smooth = "QqTt".indexOf(prev) >= 0;
                    cx = smooth ? 2 * x - cx : x;
                    cy = smooth ? 2 * y - cy : y;
                    x = ox + in.num();
                    y = oy + in.num();
                    p.quadTo(cx, cy, x, y);
                    break;
                }
                case 'A': {
                    float rx = in.num(), ry = in.num(), rot = in.num();
                    boolean large = in.flag(), sweep = in.flag();
                    float nx = ox + in.num(), ny = oy + in.num();
                    arcTo(p, x, y, rx, ry, rot, large, sweep, nx, ny);
                    x = nx;
                    y = ny;
                    break;
                }
                default:
                    in.num();
            }
            prev = cmd;
        }
        return p;
    }

    /** SVG elliptical arc to Java (endpoint -> centre parameterisation). */
    private static void arcTo(GeneralPath p, float x0, float y0, float rx, float ry, float angle,
            boolean large, boolean sweep, float x, float y) {
        if (rx == 0 || ry == 0) {
            p.lineTo(x, y);
            return;
        }
        double dx2 = (x0 - x) / 2.0, dy2 = (y0 - y) / 2.0;
        double a = Math.toRadians(angle % 360.0), cos = Math.cos(a), sin = Math.sin(a);
        double x1 = cos * dx2 + sin * dy2, y1 = -sin * dx2 + cos * dy2;
        rx = Math.abs(rx);
        ry = Math.abs(ry);
        double Prx = rx * rx, Pry = ry * ry, Px1 = x1 * x1, Py1 = y1 * y1;
        double check = Px1 / Prx + Py1 / Pry;
        if (check > 1) {
            rx = (float) (Math.sqrt(check) * rx);
            ry = (float) (Math.sqrt(check) * ry);
            Prx = rx * rx;
            Pry = ry * ry;
        }
        double sign = (large == sweep) ? -1 : 1;
        double sq = ((Prx * Pry) - (Prx * Py1) - (Pry * Px1)) / ((Prx * Py1) + (Pry * Px1));
        sq = sq < 0 ? 0 : sq;
        double coef = sign * Math.sqrt(sq);
        double cx1 = coef * ((rx * y1) / ry), cy1 = coef * -((ry * x1) / rx);
        double cx = (x0 + x) / 2.0 + (cos * cx1 - sin * cy1);
        double cy = (y0 + y) / 2.0 + (sin * cx1 + cos * cy1);
        double ux = (x1 - cx1) / rx, uy = (y1 - cy1) / ry, vx = (-x1 - cx1) / rx, vy = (-y1 - cy1) / ry;
        double n = Math.sqrt(ux * ux + uy * uy);
        double start = Math.toDegrees((uy < 0 ? -1 : 1) * Math.acos(ux / n));
        n = Math.sqrt((ux * ux + uy * uy) * (vx * vx + vy * vy));
        double extent = Math.toDegrees((ux * vy - uy * vx < 0 ? -1 : 1) * Math.acos(Math.max(-1, Math.min(1, (ux * vx + uy * vy) / n))));
        if (!sweep && extent > 0) {
            extent -= 360;
        } else if (sweep && extent < 0) {
            extent += 360;
        }
        Arc2D.Double arc = new Arc2D.Double(cx - rx, cy - ry, rx * 2, ry * 2, -start, -extent, Arc2D.OPEN);
        GeneralPath gp = new GeneralPath(AffineTransform.getRotateInstance(a, cx, cy).createTransformedShape(arc));
        p.append(gp, true);
    }
}
