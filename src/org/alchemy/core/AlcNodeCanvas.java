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
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.datatransfer.DataFlavor;
import java.awt.dnd.DropTargetAdapter;
import java.awt.dnd.DropTargetDropEvent;
import java.awt.dnd.DropTargetEvent;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.HierarchyEvent;
import java.awt.event.HierarchyListener;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.CubicCurve2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Comparator;
import java.util.Collections;
import java.util.HashMap;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.prefs.Preferences;
import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.swing.JButton;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.TransferHandler;
import javax.swing.filechooser.FileNameExtensionFilter;

/**
 * Kinseam: where a node brush is put together. Draws the nodes and wires and turns the mouse and the
 * keyboard into edits; every change goes through AlcGraphEdit, which decides whether it may be.
 */
final class AlcNodeCanvas extends JComponent {

    static final double SMALLEST = 0.15, LARGEST = 2;   // (Pulse Shapes nodes with every preview open needs 0.15)
    /** how a socket stands while a wire is being dragged */
    static final int PLAIN = 0, FITS = 1, FADED = 2, REFUSED = 3;
    private static final int NONE = 0, PAN = 1, NODE = 2, WIRE = 3, SLIDE = 4, BOX = 5;
    /** a hand on a pen shakes this many pixels without meaning to drag */
    private static final int SHAKE = 4;

    /** What is under the pointer */
    static final class Hit {

        /** in, out, slider, choice, swatch, second, file, section, up, down, title, preview, node, frame (the open group's title), wire or "" */
        final String what;
        final AlcNodeBox box;
        final AlcNodeBox.Row row;
        final int wire;

        Hit(String what, AlcNodeBox box, AlcNodeBox.Row row, int wire) {
            this.what = what;
            this.box = box;
            this.row = row;
            this.wire = wire;
        }

        /** the node it is about: in a group's box, the one the row belongs to */
        String id() {
            return row == null ? box.n.id : row.of.id;
        }

        boolean is(String... any) {
            return AlcRecipe.indexOf(any, what) >= 0;
        }
    }

    private AlcGraphEdit edit;
    private double zoom = 1, px, py;
    private boolean fitSoon = true;
    /** the size the whole brush was last fitted to (null: the artist has moved the view since) */
    private java.awt.Dimension fitted;
    /** the nodes as drawn, the last on top; measured again when the brush changes */
    private final List<AlcNodeBox> boxes = new ArrayList<AlcNodeBox>();
    private int measured = -1, counted;
    /** the selected nodes in the order picked, and the last of them: the one the menu and the single-node keys are for */
    private final LinkedHashSet<String> chosen = new LinkedHashSet<String>();
    private String selected;
    /** a box being drawn: to here, whether it switches (Ctrl), and the nodes that would be selected */
    private Point boxTo;
    private boolean switching;
    private Collection<String> boxed = Collections.emptyList();
    /** where copied nodes go (null: the computer's own), and where the mouse is (null: elsewhere) */
    Clipboard clipboard;
    private Point mouse;
    /** Space is down: a drag moves the view */
    private boolean space;
    private AlcGraphRun run;
    private Map<String, String> notes = new HashMap<String, String>();
    private final Map<String, Float> levels = new HashMap<String, Float>();

    // a drag
    private int drag = NONE;
    private Point pressed;
    private double startX, startY;
    /** while a node is dragged: where every node was shown when it began (null: none is), and whether it has moved */
    private Map<String, Double> held;
    private boolean moved;
    /** where the dragged nodes stood: x, where put, where shown */
    private Map<String, double[]> stood = new HashMap<String, double[]>();
    private final AlcNodePreview.All previews = new AlcNodePreview.All();
    private AlcNodeBox.Row slideRow;
    /** where a number without a slider was, and the pointer, when the drag began (NaN: it has one) */
    private float slideFrom = Float.NaN;
    private int slideAt;
    /** the box the pointer is on: its sockets are all full */
    private String near;
    private String slideNode;
    /** the wire being dragged: from this socket to the pointer */
    private String pullNode, pullPort;
    private boolean pullOut, pullOff;
    private AlcNodes.Kind pullKind;
    private Point pullTo;
    private final Map<String, Boolean> takes = new HashMap<String, Boolean>();
    /** the socket that said no, and the words beside the pointer */
    private String refused;
    private String no;
    private Point noAt;
    private final Timer hush, still;
    private int hint = -1;
    /** a node on its way in from the browser */
    private String ghost;
    private Color ghostSkin;
    private Point ghostAt;
    /** the My SVG node a file is being dragged over, and which reading of a file is the latest */
    private String lit;
    private int reading;

    private AlcNodeFinder finder;
    private JTextField field;
    private Runnable fieldDone;
    private final JButton out = button("\u2212", "Zoom out"), in = button("+", "Zoom in"), all = button("Fit", "Show the whole brush (F)");

    /** the selection moved; something was said */
    Runnable onSelect, onSay, onGroups;

    /** The pointer is on a setting's row, or on a foldaway section's header (s null) */
    interface Pointed {

        void at(String id, AlcNodes.Setting s, String section);
    }

    Pointed onPoint;

    AlcNodeCanvas(AlcGraphEdit e) {
        setLayout(null);
        setFocusable(true);
        setFocusTraversalKeysEnabled(false);
        setOpaque(true);
        setToolTipText("");
        hush = new Timer(5000, new ActionListener() {

            public void actionPerformed(ActionEvent ev) {
                quiet();
            }
        });
        hush.setRepeats(false);
        // turning the wheel on a slider, or picking colours one after another, is one undo step
        still = new Timer(600, new ActionListener() {

            public void actionPerformed(ActionEvent ev) {
                settle();
            }
        });
        still.setRepeats(false);
        add(out);
        add(in);
        add(all);
        out.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent ev) {
                zoom(0.8, getWidth() / 2, getHeight() / 2);
            }
        });
        in.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent ev) {
                zoom(1.25, getWidth() / 2, getHeight() / 2);
            }
        });
        all.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent ev) {
                fit();
            }
        });
        Mouse m = new Mouse();
        addMouseListener(m);
        addMouseMotionListener(m);
        addMouseWheelListener(m);
        addKeyListener(new Keys());
        addFocusListener(new FocusAdapter() {

            @Override
            public void focusLost(FocusEvent ev) {
                cancel();
                space(false);
                repaint();
            }

            @Override
            public void focusGained(FocusEvent ev) {
                repaint();
            }
        });
        addHierarchyListener(new HierarchyListener() {

            public void hierarchyChanged(HierarchyEvent ev) {
                if (!isShowing()) {
                    cancel();
                    settle();
                    closeField(false);
                    closeFinder();
                }
            }
        });
        drops();
        open(e);
    }

    private static JButton button(String text, String tip) {
        JButton b = new JButton(text);
        b.setToolTipText(tip);
        b.getAccessibleContext().setAccessibleName(tip);
        b.setFocusable(false);
        b.setMargin(new java.awt.Insets(2, 4, 2, 4));
        return b;
    }

    /** Show another brush */
    void open(AlcGraphEdit e) {
        open(e, null, false);
    }

    /** what the variation on show is a variation of (null: Base is on show) */
    private AlcGraph base;

    /** Does the variation on show change this setting? */
    boolean differs(String id, String key) {
        AlcGraph.Node n = g().node(id), b = base == null ? null : base.node(id);
        if (n == null || b == null || n.unknown || !b.type.equals(n.type)) {
            return false;
        }
        AlcNodes.Setting s = AlcNodes.get(n.type).setting(key);
        String now = !AlcNodes.isPin(n.type) || s.choices != null ? g().text(n, s) : s.colour != null ? AlcGraph.hex(colour(n, s)) : AlcRecipe.num(value(n, s));
        return !now.equals(base.text(b, s));
    }

    /** ...and the layers' order? */
    boolean orderDiffers() {
        return base != null && !base.order.equals(g().order);
    }

    /** Put Base's value back */
    void useBase(String id, String key) {
        AlcGraph.Node b = base == null ? null : base.node(id);
        if (b != null && !b.unknown && AlcNodes.get(b.type).setting(key) != null) {
            edit.set(id, key, base.text(b, AlcNodes.get(b.type).setting(key)));
        }
    }

    /** stay: the same nodes with other settings, so the view is left where it is */
    void open(AlcGraphEdit e, AlcGraph base, boolean stay) {
        if (edit != null) {
            cancel();
            settle();
        }
        closeField(false);
        closeFinder();
        edit = e;
        this.base = base;
        reading++;   // a file still being read was for the other brush
        measured = -1;
        run = null;
        levels.clear();
        notes.clear();
        fitSoon |= !stay;
        select((String) null);
        doLayout();   // fits it, if there is room yet
        repaint();
    }

    AlcGraphEdit edit() {
        return edit;
    }

    private AlcGraph g() {
        return edit.graph();
    }

    // ---------------------------------------------------------------- places

    List<AlcNodeBox> boxes() {
        if (measured != edit.version() || counted != g().nodes.size()) {
            measured = edit.version();
            counted = g().nodes.size();
            boxes.clear();
            List<AlcNodeBox> above = new ArrayList<AlcNodeBox>();
            for (AlcGraph.Node n : g().nodes) {
                AlcGraph.Group q = g().groupOf(n.id);
                if (q == null) {
                    boxes.add(new AlcNodeBox(g(), n));
                } else if (q.open) {
                    AlcNodeBox b = new AlcNodeBox(g(), n);
                    b.tier = 1;
                    above.add(b);
                }
            }
            for (AlcGraph.Group q : g().groups) {
                if (!q.open) {
                    boxes.add(new AlcNodeBox(g(), q));
                }
            }
            boxes.addAll(above);
            place();
            choose(new ArrayList<String>(chosen));   // those that are still there
            for (String id : chosen) {
                for (int i = 0; i < boxes.size(); i++) {
                    if (boxes.get(i).ids().contains(id)) {
                        AlcNodeBox b = boxes.remove(i);
                        boxes.add(b.tier == 1 ? boxes.size() : Math.max(i, boxes.size() - above.size()), b);
                        break;
                    }
                }
            }
            measured = edit.version();
        }
        return boxes;
    }

    /** Where nodes are shown: open previews and sections push the ones below them down. Where they were put stays as it is */
    private void place() {
        if (held != null) {
            for (AlcNodeBox b : boxes) {
                if (held.containsKey(b.n.id) && !(moved && b.holds(chosen))) {
                    b.y = held.get(b.n.id);
                }
            }
            return;
        }
        List<AlcNodeBox> l = new ArrayList<AlcNodeBox>(boxes);
        Collections.sort(l, new Comparator<AlcNodeBox>() {

            public int compare(AlcNodeBox a, AlcNodeBox b) {
                return Float.compare(a.n.y, b.n.y);
            }
        });
        for (int i = 0; i < l.size(); i++) {
            AlcNodeBox b = l.get(i);
            for (int k = 0; k < i; k++) {
                AlcNodeBox a = l.get(k);   // it stands above, so its place is settled
                if (a.tier != b.tier || beside(a, b.n.x, b.w)) {
                    continue;
                }
                double gap = b.n.y - (a.n.y + a.bare);
                b.y = Math.max(b.y, b.n.preview ? a.y + a.h + 10 + AlcNodeBox.above(b.w) : gap >= 0 ? a.y + a.h + Math.min(gap, 10) : a.y + b.n.y - a.n.y);
            }
        }
    }

    private static boolean beside(AlcNodeBox a, double x, double w) {
        return a.n.x >= x + w || x >= a.n.x + a.w;
    }

    /** Where to put a node (id null: a new one) so that it is shown at y, or as near as the pushed ones below it allow */
    private float put(String id, double x, double w, double y) {
        return putOne(id == null ? Collections.<String>emptySet() : Collections.singleton(id), x, w, y);
    }

    /** the same, for one of these, which move together */
    private float putOne(Collection<String> ids, double x, double w, double y) {
        double to = y;
        for (AlcNodeBox b : boxes()) {
            if (!b.holds(ids) && b.y > y && !beside(b, x, w)) {
                to = Math.min(to, b.n.y - 1);
            }
        }
        return (float) to;
    }

    /** The box a node is shown in: its own, or its folded group's */
    AlcNodeBox box(String id) {
        for (AlcNodeBox b : boxes()) {
            if (b.n.id.equals(id) || b.group != null && b.group.in.contains(id)) {
                return b;
            }
        }
        return null;
    }

    double zoom() {
        return zoom;
    }

    private double wx(double x) {
        return (x - px) / zoom;
    }

    private double wy(double y) {
        return (y - py) / zoom;
    }

    Point screen(double x, double y) {
        return new Point((int) Math.round(x * zoom + px), (int) Math.round(y * zoom + py));
    }

    /** Where a socket is on the screen (null: there is none) */
    Point socketAt(String id, String port) {
        Point p = socketAt(id, port, true);
        return p == null ? socketAt(id, port, false) : p;
    }

    private Point socketAt(String id, String port, boolean out) {
        AlcNodeBox b = box(id);
        AlcNodeBox.Row r = b == null ? null : b.row(id, port, out);
        if (r == null) {
            return null;
        }
        Point2D.Double p = b.socket(r);
        return screen(p.x, p.y);
    }

    /** Where a setting's control is on the screen (at: 0 its left, 1 its right) */
    Point controlAt(String id, String key, double at) {
        AlcNodeBox b = box(id);
        for (AlcNodeBox.Row r : b.rows) {
            boolean second = r.second != null && r.second.key.equals(key);
            if (r.of.id.equals(id) && (second || r.setting != null && r.setting.key.equals(key))) {
                Rectangle2D.Double c = b.control(r, second);
                return screen(b.n.x + c.x + c.width * at, b.y + c.getCenterY());
            }
        }
        return null;
    }

    Point titleAt(String id) {
        AlcNodeBox b = box(id);
        return screen(b.n.x + 20, b.y + 12);
    }

    private CubicCurve2D.Double curve(AlcGraph.Wire w) {
        AlcNodeBox a = box(w.from), b = box(w.to);
        AlcNodeBox.Row o = a == null ? null : a.row(w.from, w.out, true), i = b == null || a == b && a.group != null ? null : b.row(w.to, w.in, false);
        return o == null || i == null ? null : curve(a.socket(o), b.socket(i));
    }

    private static CubicCurve2D.Double curve(Point2D a, Point2D b) {
        double h = Math.max(36, Math.abs(b.getX() - a.getX()) * 0.5);
        return new CubicCurve2D.Double(a.getX(), a.getY(), a.getX() + h, a.getY(), b.getX() - h, b.getY(), b.getX(), b.getY());
    }

    private static double away(CubicCurve2D.Double c, double x, double y) {
        double best = 1e9;
        for (int k = 0; k <= 60; k++) {
            double t = k / 60.0, u = 1 - t, a = u * u * u, b = 3 * u * u * t, d = 3 * u * t * t, e = t * t * t;
            best = Math.min(best, Math.hypot(a * c.x1 + b * c.ctrlx1 + d * c.ctrlx2 + e * c.x2 - x, a * c.y1 + b * c.ctrly1 + d * c.ctrly2 + e * c.y2 - y));
        }
        return best;
    }

    /** The nearest wire within so many screen pixels that a node of this type can sit on (null: any wire), or -1 */
    int wireNear(Point p, String type, double reach) {
        int best = -1;
        double d = reach / zoom;
        boolean covered = framed(p);
        for (int i = 0; i < g().wires.size(); i++) {
            AlcGraph.Wire w = g().wires.get(i);
            if (covered && !inOpen(w)) {
                continue;
            }
            CubicCurve2D.Double c = type != null && edit.onWire(type, w) == null ? null : curve(w);
            double a = c == null ? 1e9 : away(c, wx(p.x), wy(p.y));
            if (a < d) {
                d = a;
                best = i;
            }
        }
        return best;
    }

    /** a wire's middle, on the screen */
    Point wireAt(int wire) {
        CubicCurve2D.Double c = curve(g().wires.get(wire));
        return screen((c.x1 + 3 * c.ctrlx1 + 3 * c.ctrlx2 + c.x2) / 8, (c.y1 + 3 * c.ctrly1 + 3 * c.ctrly2 + c.y2) / 8);
    }

    Hit under(Point p) {
        double x = wx(p.x), y = wy(p.y), reach = Math.min(16, Math.max(AlcNodeSkin.SOCKET, 8 / zoom));
        List<AlcNodeBox> l = boxes();
        boolean covered = framed(p);
        for (int i = l.size() - 1; i >= 0; i--) {
            AlcNodeBox b = l.get(i);
            if (covered && b.tier == 0) {
                break;
            }
            AlcNodeBox.Row near = null;
            double best = reach;
            for (AlcNodeBox.Row r : b.rows) {
                if (r.port != null) {
                    double d = b.socket(r).distance(x, y);
                    if (d < best) {
                        best = d;
                        near = r;
                    }
                }
            }
            if (near != null) {
                return new Hit(near.part == AlcNodeBox.Part.OUT ? "out" : "in", b, near, -1);
            }
            double ix = x - b.n.x, iy = y - b.y;
            if (b.n.preview && ix >= 0 && ix <= b.w && iy < 0 && y >= b.top()) {
                return new Hit("preview", b, null, -1);
            }
            if (ix < 0 || iy < 0 || ix > b.w || iy > b.h) {
                continue;
            }
            if (iy < AlcNodeBox.TITLE) {
                return new Hit("title", b, null, -1);
            }
            for (AlcNodeBox.Row r : b.rows) {
                if (iy < r.y || iy >= r.y + r.h) {
                    continue;
                }
                if (r.layer >= 0 && b.hand()) {
                    if (b.arrow(r, false).contains(ix, iy)) {
                        return new Hit("up", b, r, -1);
                    } else if (b.arrow(r, true).contains(ix, iy)) {
                        return new Hit("down", b, r, -1);
                    }
                }
                if (r.section != null) {
                    return new Hit("section", b, r, -1);
                }
                Rectangle2D.Double c = b.control(r, false);
                if (r.second != null && b.control(r, true).contains(ix, iy)) {
                    return new Hit(coloured(b, r) ? "node" : "second", b, r, -1);
                }
                boolean slider = r.setting != null && r.setting.colour == null && r.setting.choices == null;
                if (c != null && (slider ? ix > c.x - 6 : c.contains(ix, iy))) {
                    boolean colour = r.setting != null && r.setting.colour != null;
                    return new Hit(r.part == AlcNodeBox.Part.FILE ? "file" : slider ? "slider" : !colour ? "choice" : coloured(b, r) ? "node" : "swatch", b, r, -1);
                }
                return new Hit("node", b, r, -1);
            }
            return new Hit("node", b, null, -1);
        }
        if (covered && y < frame().getY() + FRAME_TITLE) {
            return new Hit("frame", null, null, -1);
        }
        int w = wireNear(p, null, 9);
        return new Hit(w < 0 ? "" : "wire", null, null, w);
    }

    /** is this swatch replaced by the colour plugged in? */
    private boolean coloured(AlcNodeBox b, AlcNodeBox.Row r) {
        AlcGraph.Wire w = g().into(r.of.id, r.port);
        return w != null && w.broken == null && (r.second == null || kindOf(w) == AlcNodes.Kind.COLOUR);
    }

    /** What is at a point: "out k.o", "in r.width", "slider r.width", "title r", "wire 3" or "" */
    String hit(Point p) {
        Hit h = under(p);
        return h.is("frame") ? "frame " + open().id : h.box == null ? h.wire < 0 ? "" : "wire " + h.wire : h.what + " " + h.id() + (h.row == null || h.row.port == null || h.what.equals("node") ? "" : "." + h.row.port);
    }

    void zoom(double by, double x, double y) {
        double z = Math.max(SMALLEST, Math.min(LARGEST, zoom * by));
        closeField(true);
        fitted = null;
        px = x - (x - px) * z / zoom;
        py = y - (y - py) * z / zoom;
        zoom = z;
        repaint();
    }

    /** The boxes Tidy lays out (an open group: its own) and the wires between them */
    private List<AlcNodeTidy.Box> tidyBoxes(List<AlcNodeTidy.Wire> wires) {
        Map<AlcNodeBox, AlcNodeTidy.Box> l = new LinkedHashMap<AlcNodeBox, AlcNodeTidy.Box>();
        boolean inside = open() != null;
        List<AlcNodeBox> all = new ArrayList<AlcNodeBox>(boxes());
        Collections.sort(all, new Comparator<AlcNodeBox>() {   // not the order they lie in, which changes with what is chosen

            private int at(AlcNodeBox b) {
                return g().nodes.indexOf(g().node(b.ids().iterator().next()));
            }

            public int compare(AlcNodeBox a, AlcNodeBox b) {
                return at(a) - at(b);
            }
        });
        for (AlcNodeBox b : all) {
            if (!inside || b.tier == 1) {
                int pile = b.group == null ? 0 : 8;
                AlcNodeTidy.Box q = new AlcNodeTidy.Box(b, b.w + pile, b.h + pile, b.y - b.top());
                q.x = b.n.x;
                q.y = b.y;
                l.put(b, q);
            }
        }
        for (AlcGraph.Wire w : g().wires) {
            AlcNodeBox a = box(w.from), b = box(w.to);
            AlcNodeBox.Row o = a == null || !l.containsKey(a) ? null : a.row(w.from, w.out, true), i = b == null || !l.containsKey(b) ? null : b.row(w.to, w.in, false);
            if (o != null && i != null) {
                wires.add(new AlcNodeTidy.Wire(l.get(a), a.socket(o).y - a.y, l.get(b), b.socket(i).y - b.y, AlcNodeSkin.route(o.kind)));
            }
        }
        return new ArrayList<AlcNodeTidy.Box>(l.values());
    }

    /** Lay the nodes out from left to right, so wires can be followed: one Undo */
    void tidy() {
        closeField(true);
        List<AlcNodeTidy.Wire> wires = new ArrayList<AlcNodeTidy.Wire>();
        List<AlcNodeTidy.Box> l = tidyBoxes(wires);
        double left = Double.MAX_VALUE, top = left;
        for (AlcNodeTidy.Box b : l) {
            left = Math.min(left, b.x);
            top = Math.min(top, b.y - b.above);
        }
        AlcNodeTidy.lay(l, wires, false, left, top);
        Map<String, float[]> to = new HashMap<String, float[]>();
        for (AlcNodeTidy.Box q : l) {
            AlcNodeBox b = (AlcNodeBox) q.key;
            for (String id : b.ids()) {
                AlcGraph.Node n = g().node(id);
                to.put(id, new float[]{(float) (n.x + q.x - b.n.x), (float) (n.y + q.y - b.n.y)});
            }
        }
        edit.move(to);
        fit();
    }

    /** Wires that run behind a node, and nodes that lie on another (for checks) */
    int[] untidy() {
        List<AlcNodeTidy.Wire> wires = new ArrayList<AlcNodeTidy.Wire>();
        List<AlcNodeTidy.Box> l = tidyBoxes(wires);
        return new int[]{AlcNodeTidy.hidden(l, wires), AlcNodeTidy.meeting(l)};
    }

    /** Show the whole brush */
    void fit() {
        if (getWidth() < 40 || getHeight() < 40) {
            fitSoon = true;
            return;
        }
        fitSoon = false;
        fitted = getSize();
        closeField(true);
        Rectangle2D r = null;
        for (AlcNodeBox b : boxes()) {
            Rectangle2D n = new Rectangle2D.Double(b.n.x, b.top(), b.w, b.y + b.h - b.top());
            r = r == null ? n : r.createUnion(n);
        }
        r = frame() == null ? r : r.createUnion(frame());
        zoom = Math.max(SMALLEST, Math.min(1.1, Math.min((getWidth() - 44) / r.getWidth(), (getHeight() - 76) / r.getHeight())));
        px = (getWidth() - r.getWidth() * zoom) / 2 - r.getX() * zoom;
        py = Math.max(14, (getHeight() - 46 - r.getHeight() * zoom) / 2) - r.getY() * zoom;
        repaint();
    }

    @Override
    public void doLayout() {
        int h = 28, x = getWidth() - 10, y = getHeight() - 10 - h;
        for (JButton b : new JButton[]{all, in, out}) {
            int w = Math.max(32, b.getPreferredSize().width);
            b.setBounds(x -= w, y, w, h);
            x -= 6;
        }
        if (fitSoon || fitted != null && !fitted.equals(getSize())) {
            fit();
        }
    }

    @Override
    public Dimension getPreferredSize() {
        return isPreferredSizeSet() ? super.getPreferredSize() : new Dimension(760, 460);
    }

    @Override
    public Dimension getMinimumSize() {
        return new Dimension(240, 200);
    }

    // ---------------------------------------------------------------- what the nodes show

    AlcGraphRun run() {
        return run;
    }

    /** A stroke of this brush at work: its levels, colours, trimmed and failed nodes */
    void live(AlcGraphRun r) {
        boolean other = r != run;
        run = r;
        if (other) {
            repaint();
            return;
        }
        for (AlcNodeBox b : boxes()) {
            for (AlcNodeBox.Row row : b.rows) {
                if (row.part == AlcNodeBox.Part.METER) {
                    float v = level(b.n.id);
                    Float was = levels.put(b.n.id, v);
                    if (was == null || Math.abs(was - v) > 0.004f) {
                        repaintRow(b, row);
                    }
                } else if (row.part == AlcNodeBox.Part.STRIP || row.part == AlcNodeBox.Part.LAYER) {
                    AlcGraphNodes.Op o = r == null ? null : r.op(row.part == AlcNodeBox.Part.STRIP ? b.n.id : g().connected().get(row.layer).from);
                    if (o != null && o.moves) {
                        repaintRow(b, row);
                    }
                }
            }
        }
    }

    /** Nodes whose previews are open */
    List<String> previewed() {
        List<String> l = new ArrayList<String>();
        for (AlcGraph.Node n : g().nodes) {
            if (n.preview && seen(n.id)) {
                l.add(n.id);
            }
        }
        return l;
    }

    /** Does its preview have a place: in sight itself, or a folded group's main node? */
    private boolean seen(String id) {
        AlcGraph.Group q = g().groupOf(id);
        return q == null || q.open || AlcNodeBox.main(g(), q).id.equals(id);
    }

    /** the selected nodes whose previews have a place */
    private List<String> pictured() {
        List<String> l = new ArrayList<String>();
        for (String id : chosen) {
            if (seen(id)) {
                l.add(id);
            }
        }
        return l;
    }

    AlcNodePreview preview(String id) {
        return previews.get(id);
    }

    /** Where a node's preview is on the screen (null: it is closed) */
    Rectangle previewAt(String id) {
        AlcNodeBox b = box(id);
        if (b == null || !b.n.preview) {
            return null;
        }
        Point p = screen(b.n.x, b.top());
        return new Rectangle(p.x, p.y, (int) Math.round(b.w * zoom), (int) Math.round(AlcNodeBox.high(b.w) * zoom));
    }

    /** A frame for the previews: draw the ones that changed. view: the part of the test stroke's space to show */
    void previews(AlcGraphRun r, Rectangle2D view, Color canvas, long now) {
        java.awt.GraphicsConfiguration gc = getGraphicsConfiguration();
        double k = gc == null ? 1 : gc.getDefaultTransform().getScaleX();
        Map<String, Dimension> want = new LinkedHashMap<String, Dimension>();
        Rectangle all = new Rectangle(0, 0, getWidth(), getHeight());
        for (String id : previewed()) {
            Rectangle at = previewAt(id);
            want.put(id, at.intersects(all) ? new Dimension((int) Math.round(at.width * k), (int) Math.round(at.height * k)) : null);
        }
        for (String id : previews.tick(r, want, view, canvas, now)) {
            Rectangle at = previewAt(id);
            repaint(at.x - 1, at.y - 1, at.width + 3, at.height + 3);
        }
    }

    /** Open the previews of the selected nodes, or close them if all are open */
    private void previewChosen() {
        edit.preview(pictured(), !allPreviewed());
    }

    private boolean allPreviewed() {
        for (String id : pictured()) {
            AlcGraph.Node n = g().node(id);
            if (!n.preview && !n.unknown) {
                return false;
            }
        }
        return true;
    }

    private void preview(String id, boolean on) {
        edit.preview(id, on);
        if (on) {
            show(id);
        }
    }

    private void repaintRow(AlcNodeBox b, AlcNodeBox.Row r) {
        Point p = screen(b.n.x, b.y + r.y);
        repaint(p.x, p.y - 1, (int) (b.w * zoom) + 2, (int) (r.h * zoom) + 3);
    }

    /** What to write under some nodes: their share of the cost, or that they were cut short */
    void notes(Map<String, String> m) {
        if (!m.equals(notes)) {
            notes = new HashMap<String, String>(m);
            repaint();
        }
    }

    String note(String id) {
        Integer t = run == null ? null : run.trimmed().get(id);
        String cost = notes.get(id);
        return t != null ? "trimmed at " + String.format(Locale.ROOT, "%,d", t) : cost;
    }

    /** ...under a box: a group's is that of the one inside that costs most */
    String note(AlcNodeBox b) {
        String best = null;
        float most = -1;
        for (String id : b.ids()) {
            String s = note(id);
            if (s != null) {
                float v = s.startsWith("trimmed") ? 1e6f : AlcGraph.number(s.replaceAll("[^0-9.].*", ""));
                if (best == null || v > most) {
                    best = b.group == null ? s : s.startsWith("trimmed") ? "Inside: " + s : s;
                    most = v;
                }
            }
        }
        return best;
    }

    /** What went wrong in a box, or null */
    String failed(AlcNodeBox b) {
        for (String id : b.ids()) {
            if (run != null && run.failed(id) != null) {
                return run.failed(id);
            }
        }
        return null;
    }

    float level(String id) {
        AlcGraphNodes.Op o = run == null ? null : run.op(id);
        if (o instanceof AlcGraphNodes.Sig && run.ink.n > 0) {
            float v = ((AlcGraphNodes.Sig) o).at(run.mid);
            return Float.isNaN(v) ? 0 : v;
        }
        return 0;
    }

    /** the colours a colour node gives along the stroke */
    Color[] strip(String id) {
        AlcGraphNodes.Op o = run == null ? null : run.op(id);
        if (!(o instanceof AlcGraphNodes.Col) || run.ink.n < 1) {
            AlcGraph.Node n = g().node(id);
            return n != null && ("colour".equals(n.type) || AlcNodes.CPIN.equals(n.type)) ? new Color[]{colour(n, AlcNodes.get(n.type).setting("c"))} : new Color[0];
        }
        Color[] l = new Color[12];
        AlcGraphParts.At p = new AlcGraphParts.At();
        for (int i = 0; i < l.length; i++) {
            p.u = i / (l.length - 1f);
            p.ink = Math.round(p.u * (run.ink.n - 1));
            p.x = run.ink.xs[p.ink];
            p.y = run.ink.ys[p.ink];
            p.id = p.k = i;
            Color c = ((AlcGraphNodes.Col) o).at(p);
            l[i] = c == null ? AlcNodeSkin.WELL : c;
        }
        return l;
    }

    /** a layer's colour as it is drawn now */
    Color layerColour(AlcGraph.Wire w) {
        AlcGraph.Node n = g().node(w.from);
        AlcGraphNodes.Op o = run == null ? null : run.op(w.from);
        if (o != null && !o.pieces.isEmpty() && o.pieces.get(0).colour != null) {
            return o.pieces.get(o.pieces.size() / 2).colour;
        }
        return AlcNodes.LAYER.equals(n.type) ? g().colour(n, "c1") : AlcNodeSkin.WELL;
    }

    AlcNodes.Kind kindOf(AlcGraph.Wire w) {
        AlcNodes.Type t = AlcNodes.get(g().node(w.from).type);
        AlcNodes.Socket s = t == null ? null : t.socket(w.out, true);
        return s == null ? null : s.kind;
    }

    /** a slider's place: a pin's is wherever the toolbar has it */
    float value(AlcGraph.Node n, AlcNodes.Setting s) {
        float v = g().num(n, s.key);
        return edit.pins() != null && AlcNodes.isPin(n.type) && "v".equals(s.key) ? s.clamp(edit.pins().value(n.id, v)) : v;
    }

    Color colour(AlcGraph.Node n, AlcNodes.Setting s) {
        Color c = g().colour(n, s.key);
        return edit.pins() != null && AlcNodes.CPIN.equals(n.type) && "c".equals(s.key) ? edit.pins().colour(n.id, c) : c;
    }

    String text(AlcGraph.Node n, AlcNodes.Setting s) {
        float v = value(n, s);
        return AlcNodes.isPin(n.type) && "v".equals(s.key) ? Math.round(v * 100) + "%" : AlcRecipe.num(Math.round(v * 100) / 100f);
    }

    private void near(AlcNodeBox b) {
        String id = b == null ? null : b.n.id;
        if (id == null ? near != null : !id.equals(near)) {
            String was = near;
            near = id;
            for (String s : new String[]{was, id}) {
                AlcNodeBox k = s == null ? null : box(s);
                if (k != null) {
                    Point p = screen(k.n.x - 10, k.y - 10);
                    repaint(p.x, p.y, (int) ((k.w + 20) * zoom) + 2, (int) ((k.h + 20) * zoom) + 2);
                }
            }
        }
    }

    /** Is this socket only an outline? With nothing in it, until the pointer is near or a wire looks for a place */
    boolean small(AlcNodeBox b, AlcNodeBox.Row r) {
        if (drag == WIRE || b.n.id.equals(near) || r.part == AlcNodeBox.Part.LAYER || key(b, r).equals(refused)) {
            return false;
        }
        boolean out = r.part == AlcNodeBox.Part.OUT;
        for (AlcGraph.Wire w : g().wires) {
            if (out ? w.from.equals(r.of.id) && w.out.equals(r.port) : w.to.equals(r.of.id) && w.in.equals(r.port)) {
                return false;
            }
        }
        return true;
    }

    int state(AlcNodeBox b, AlcNodeBox.Row r) {
        String key = key(b, r);
        if (key.equals(refused)) {
            return REFUSED;
        } else if (drag != WIRE) {
            return PLAIN;
        } else if (r.of.id.equals(pullNode) && r.port.equals(pullPort) && pullOut == (r.part == AlcNodeBox.Part.OUT)) {
            return FITS;
        }
        return Boolean.TRUE.equals(takes.get(key)) ? FITS : FADED;
    }

    private static String key(AlcNodeBox b, AlcNodeBox.Row r) {
        return (r.part == AlcNodeBox.Part.OUT ? "o " : "i ") + r.of.id + "." + r.port;
    }

    // ---------------------------------------------------------------- drawing

    @Override
    protected void paintComponent(Graphics g1) {
        Graphics2D g2 = (Graphics2D) g1.create();
        g2.setColor(AlcNodeSkin.WELL);
        g2.fillRect(0, 0, getWidth(), getHeight());
        AlcNodeSkin.grid(g2, px, py, zoom, getWidth(), getHeight());
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        java.awt.geom.AffineTransform was = g2.getTransform();
        g2.translate(px, py);
        g2.scale(zoom, zoom);
        Rectangle2D clip = g2.getClipBounds();
        layer(g2, clip, 0);
        if (open() != null) {
            tray(g2);
            layer(g2, clip, 1);
        }
        if (drag == WIRE && pullTo != null) {
            AlcNodeBox b = box(pullNode);
            AlcNodeBox.Row r = b == null ? null : b.row(pullNode, pullPort, pullOut);
            if (r != null) {
                Point2D.Double a = b.socket(r), z = new Point2D.Double(wx(pullTo.x), wy(pullTo.y));
                g2.setColor(AlcNodeSkin.of(pullKind));
                g2.setStroke(new BasicStroke(AlcNodeSkin.wide(pullKind), BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1, new float[]{7, 6}, 0));
                g2.draw(pullOut ? curve(a, z) : curve(z, a));
            }
        }
        g2.setTransform(was);
        if (drag == BOX && moved) {
            Rectangle r = new Rectangle(pressed);
            r.add(boxTo);
            Color a = AlcTheme.accent();
            g2.setColor(new Color(a.getRed(), a.getGreen(), a.getBlue(), 36));
            g2.fill(r);
            g2.setColor(a);
            g2.setStroke(new BasicStroke(1f));
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            g2.drawRect(r.x, r.y, r.width, r.height);
        }
        if (isFocusOwner()) {
            g2.setColor(AlcTheme.accent());
            g2.setStroke(new BasicStroke(1f));
            g2.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
        }
        g2.dispose();
    }

    // ---------------------------------------------------------------- the open group

    private static final int FRAME_TITLE = 28, FRAME_EDGE = 26;

    /** The group that is open, or null */
    AlcGraph.Group open() {
        for (AlcGraph.Group q : g().groups) {
            if (q.open) {
                return q;
            }
        }
        return null;
    }

    /** The tray its nodes lie on, above the others (null: no group is open) */
    Rectangle2D frame() {
        Rectangle2D r = null;
        for (AlcNodeBox b : boxes()) {
            if (b.tier == 1) {
                Rectangle2D n = new Rectangle2D.Double(b.n.x, b.top(), b.w, b.y + b.h - b.top());
                r = r == null ? n : r.createUnion(n);
            }
        }
        return r == null ? null : new Rectangle2D.Double(r.getX() - FRAME_EDGE, r.getY() - FRAME_TITLE - 10, r.getWidth() + 2 * FRAME_EDGE, r.getHeight() + FRAME_TITLE + 10 + FRAME_EDGE);
    }

    /** where the open group's title is on the screen */
    Point frameAt() {
        return screen(frame().getX() + 20, frame().getY() + FRAME_TITLE / 2.0);
    }

    private boolean framed(Point p) {
        Rectangle2D r = frame();
        return r != null && r.contains(wx(p.x), wy(p.y));
    }

    /** a wire with an end in the open group */
    private boolean inOpen(AlcGraph.Wire w) {
        AlcGraph.Group q = open();
        return q != null && (q.in.contains(w.from) || q.in.contains(w.to));
    }

    private void tray(Graphics2D g2) {
        Rectangle2D r = frame();
        java.awt.geom.RoundRectangle2D.Double all = new java.awt.geom.RoundRectangle2D.Double(r.getX(), r.getY(), r.getWidth(), r.getHeight(), 16, 16);
        g2.setColor(new Color(0, 0, 0, 90));
        g2.fill(new java.awt.geom.RoundRectangle2D.Double(r.getX() + 2, r.getY() + 5, r.getWidth(), r.getHeight(), 16, 16));
        g2.setColor(AlcNodeSkin.TRAY);
        g2.fill(all);
        java.awt.Shape clip = g2.getClip();
        g2.clip(new Rectangle2D.Double(r.getX(), r.getY(), r.getWidth(), FRAME_TITLE));
        g2.setColor(AlcNodeSkin.GROUP);
        g2.fill(new java.awt.geom.RoundRectangle2D.Double(r.getX(), r.getY(), r.getWidth(), FRAME_TITLE + 16, 16, 16));
        g2.setClip(clip);
        g2.setStroke(new BasicStroke(1.4f));
        g2.setColor(AlcNodeSkin.GROUP);
        g2.draw(all);
        String fold = "double-click to fold";
        double wide = AlcNodeBox.width(fold, AlcNodeSkin.SMALL, g2.getFontRenderContext()), room = r.getWidth() - 28;
        boolean both = AlcNodeBox.width(open().name, AlcNodeSkin.BOLD, g2.getFontRenderContext()) + wide + 16 < room;
        g2.setColor(AlcNodeSkin.ON_TITLE);
        g2.setFont(AlcNodeSkin.BOLD);
        g2.drawString(AlcNodeBox.fit(open().name, room, AlcNodeSkin.BOLD, g2.getFontRenderContext()), (float) r.getX() + 14, (float) r.getY() + 18.5f);
        if (both) {
            g2.setFont(AlcNodeSkin.SMALL);
            g2.drawString(fold, (float) (r.getMaxX() - 14 - wide), (float) r.getY() + 18);
        }
    }

    /** New nodes that would lie under the open group's tray go in the group, or it folds if they can't */
    private void housed(Collection<String> ids, String s) {
        AlcGraph.Group q = open();
        Rectangle2D r = frame();
        boolean under = false, can = true;
        for (String id : ids) {
            AlcNodeBox b = box(id);
            under |= b != null && b.tier == 0 && r != null && r.intersects(b.n.x, b.top(), b.w, b.y + b.h - b.top());
            can &= g().groupOf(id) == null && !AlcNodes.PEN.equals(g().node(id).type) && !AlcNodes.BRUSH.equals(g().node(id).type);
        }
        if (under) {
            if (can) {
                edit.join(q.id, ids);
                edit.say(s + (ids.size() == 1 ? "It is in " : "They are in ") + q.name + ".");
            } else {
                edit.open(q.id, false);
                edit.say(s + q.name + " folded to make room.");
            }
        }
    }

    /** a node just made, put in the open group if it lies there: one undo step with the making of it (begin() came first) */
    private AlcGraph.Node housed(AlcGraph.Node n) {
        if (n != null) {
            housed(Collections.singletonList(n.id), edit.said() + " ");
        }
        edit.end();
        return n;
    }

    /** the wires and boxes under the tray (0), or on it (1) */
    private void layer(Graphics2D g2, Rectangle2D clip, int tier) {
        for (int i = 0; i < g().wires.size(); i++) {
            AlcGraph.Wire w = g().wires.get(i);
            CubicCurve2D.Double c = inOpen(w) == (tier == 1) ? curve(w) : null;
            if (c != null) {
                boolean pin = AlcNodes.isPin(g().node(w.from).type) || AlcNodes.isPin(g().node(w.to).type);
                AlcNodes.Kind k = kindOf(w);
                g2.setColor(w.broken != null ? AlcTheme.bad() : i == hint ? Color.WHITE : pin ? AlcNodeSkin.PIN : AlcNodeSkin.of(k));
                float wide = i == hint ? 6f : AlcNodeSkin.wide(k);
                g2.setStroke(w.broken == null ? new BasicStroke(wide, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                        : new BasicStroke(wide, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1, new float[]{7, 6}, 0));
                g2.draw(c);
            }
        }
        for (AlcNodeBox b : boxes()) {
            if (b.tier == tier && (clip == null || clip.intersects(b.n.x - 12, b.top() - 4, b.w + 60, b.y + b.h - b.top() + 32))) {
                b.paint(g2, this, b.holds(drag == BOX && moved ? boxed : chosen));
            }
        }
    }

    /** over the nodes and the buttons: why not */
    @Override
    protected void paintChildren(Graphics g1) {
        super.paintChildren(g1);
        if (ghost != null) {
            Graphics2D g2 = (Graphics2D) g1.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            FontMetrics m = g2.getFontMetrics(AlcNodeSkin.BOLD);
            int w = m.stringWidth(ghost) + 24;
            g2.setColor(ghostSkin);
            g2.fillRoundRect(ghostAt.x - w / 2, ghostAt.y - 13, w, 26, 10, 10);
            g2.setColor(AlcNodeSkin.ON_TITLE);
            g2.setFont(AlcNodeSkin.BOLD);
            g2.drawString(ghost, ghostAt.x - w / 2 + 12, ghostAt.y + 4);
            g2.dispose();
        }
        if (no == null) {
            return;
        }
        Graphics2D g2 = (Graphics2D) g1.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        FontMetrics m = g2.getFontMetrics(AlcNodeSkin.TEXT);
        List<String> l = wrap(no, m, 240);
        int w = m.stringWidth("Can't connect");
        for (String s : l) {
            w = Math.max(w, m.stringWidth(s));
        }
        w += 22;
        int h = (l.size() + 1) * m.getHeight() + 14;
        int x = Math.max(6, Math.min(getWidth() - w - 6, noAt.x + 18)), y = Math.max(6, Math.min(getHeight() - h - 6, noAt.y + 18));
        g2.setColor(new Color(0x4A2019));
        g2.fillRoundRect(x, y, w, h, 10, 10);
        g2.setColor(AlcTheme.CINNABAR);
        g2.drawRoundRect(x, y, w, h, 10, 10);
        g2.setColor(Color.WHITE);
        g2.setFont(AlcNodeSkin.BOLD);
        g2.drawString("Can't connect", x + 11, y + 7 + m.getAscent());
        g2.setFont(AlcNodeSkin.TEXT);
        g2.setColor(new Color(0xFFE3DA));
        for (int i = 0; i < l.size(); i++) {
            g2.drawString(l.get(i), x + 11, y + 7 + m.getAscent() + (i + 1) * m.getHeight());
        }
        g2.dispose();
    }

    private static List<String> wrap(String s, FontMetrics m, int wide) {
        List<String> l = new ArrayList<String>();
        String line = "";
        for (String w : s.split(" ")) {
            String t = line.length() == 0 ? w : line + " " + w;
            if (m.stringWidth(t) > wide && line.length() > 0) {
                l.add(line);
                t = w;
            }
            line = t;
        }
        l.add(line);
        return l;
    }

    @Override
    public String getToolTipText(MouseEvent e) {
        if (drag != NONE || no != null) {
            return null;
        }
        Hit h = under(e.getPoint());
        String s = null;
        if (h.is("wire")) {
            s = g().wires.get(h.wire).broken;
        } else if (h.is("frame")) {
            s = "An open group. Drag its title to move it, double-click to fold it";
        } else if (h.box != null && h.box.group != null && (h.row == null || h.is("node"))) {
            StringBuilder l = new StringBuilder("A group. Double-click to open it. Inside: ");
            String by = "";
            for (String id : h.box.group.in) {
                l.append(by).append(new AlcNodeBox(g(), g().node(id)).title);
                by = ", ";
            }
            s = failed(h.box) != null ? failed(h.box) : l.toString();
        } else if (h.box != null && h.box.t == null) {
            s = AlcGraph.NEWER + " It is kept as it is";
        } else if (h.box != null) {
            String failed = run == null ? null : run.failed(h.box.n.id);
            AlcNodeBox.Row r = h.row;
            AlcGraph.Wire w = r == null || r.port == null || r.part == AlcNodeBox.Part.OUT ? null : g().into(h.id(), r.port);
            if (failed != null) {
                s = failed;
            } else if (w != null && w.broken != null) {
                s = w.broken;
            } else if (onPoint != null && r != null && (r.setting != null || r.section != null)) {
                return null;   // the box at the side tells
            } else if (h.is("second")) {
                s = r.second.tip;
            } else if (r != null && r.setting != null) {
                AlcNodes.Setting q = r.setting;
                s = q.tip + (q.colour == null && q.choices == null ? ". " + AlcRecipe.num(q.min) + " to " + AlcRecipe.num(q.max) + ". " + (h.box.fed(this, r, w) != null ? "The wire multiplies it. Drag to change it, or double-click to type" : "Double-click to type") : "");
            } else if (h.is("preview")) {
                s = "What the brush has made up to this node, on the test stroke";
            } else if (h.is("in")) {
                s = (r.main ? r.label + ". " : "") + "Takes " + r.kind.one();
            } else if (h.is("out")) {
                s = (r.main ? r.label + ". " : "") + "Gives " + r.kind.one();
            } else if (h.is("section")) {
                s = AlcNodes.sectionTip(r.section) + ". Click to " + (h.box.n.open.contains(r.section) ? "fold it away" : "open it");
            } else if (r != null && r.part == AlcNodeBox.Part.ORDER) {
                s = "Whether the first layer you connect is at the back or in front, or you arrange them by hand";
            } else if (r != null && r.part == AlcNodeBox.Part.FILE) {
                AlcDrawing d = h.box.n.drawing;
                s = d == null ? "Choose an SVG file, or drop one here" : d.name + ": " + d.size() + ". " + (d.note.length() > 0 ? d.note + " " : "") + "Click, or drop a file here, for another";
            } else {
                s = h.box.t.tip;
            }
        }
        return s == null ? null : "<html><div style='width:230px'>" + s.replace("&", "&amp;").replace("<", "&lt;") + "</div></html>";
    }

    // ---------------------------------------------------------------- saying no

    private void said() {
        if (onSay != null) {
            onSay.run();
        }
    }

    private void quiet() {
        hush.stop();
        if (no != null || refused != null) {
            no = refused = null;
            repaint();
        }
    }

    private void deny(String why, String socket, Point p, boolean stay) {
        no = why;
        refused = socket;
        noAt = p;
        hush.stop();
        if (stay) {
            hush.restart();
        }
        repaint();
    }

    /** the words beside the pointer, or null */
    String denied() {
        return no;
    }

    // ---------------------------------------------------------------- selecting

    String selected() {
        return selected;
    }

    void setSelected(String id) {
        select(id);
    }

    /** the selected nodes, in the order picked */
    Set<String> chosen() {
        boxes();
        return Collections.unmodifiableSet(chosen);
    }

    private void select(String id) {
        choose(id == null ? Collections.<String>emptyList() : Collections.singletonList(id));
    }

    /** Select what a box stands for: a node, or all of a group, its main one last */
    private void select(AlcNodeBox b) {
        choose(b.ids());
    }

    /** The folded group that is selected and nothing else, or null */
    AlcGraph.Group chosenGroup() {
        AlcNodeBox b = selected == null ? null : box(selected);
        return b == null || b.group == null || !chosen.equals(b.group.in) ? null : b.group;
    }

    /** Select these and no others: the last is the main one */
    void choose(Collection<String> ids) {
        List<String> l = new ArrayList<String>();
        for (String id : ids) {
            AlcGraph.Group q = g().groupOf(id);
            for (String one : q == null || q.open ? Collections.singleton(id) : q.in) {   // a folded group goes whole
                if (g().node(one) != null && !l.contains(one)) {
                    l.add(one);
                }
            }
        }
        if (l.equals(new ArrayList<String>(chosen))) {
            return;
        }
        String was = getAccessibleContext().getAccessibleName();
        chosen.clear();
        chosen.addAll(l);
        selected = l.isEmpty() ? null : l.get(l.size() - 1);
        measured = -1;   // the selected nodes are drawn on top
        repaint();
        if (edit != null) {
            getAccessibleContext().firePropertyChange(AccessibleContext.ACCESSIBLE_NAME_PROPERTY, was, getAccessibleContext().getAccessibleName());
        }
        if (onSelect != null) {
            onSelect.run();
        }
    }

    /** Choose these, and say how many */
    private void pickAll(Collection<String> ids) {
        choose(ids);
        edit.say(chosenGroup() != null ? chosenGroup().name + " selected." : chosen.isEmpty() ? "No nodes selected." : chosen.size() == 1 ? "1 node selected." : chosen.size() + " nodes selected.");
        said();
    }

    /** the selection with these switched: in if they were out, out if they were in */
    private Collection<String> switched(Collection<String> ids) {
        LinkedHashSet<String> l = new LinkedHashSet<String>(chosen);
        for (String id : ids) {
            if (!l.remove(id)) {
                l.add(id);
            }
        }
        return l;
    }

    /** the nodes a box on the screen touches, their open previews too */
    private List<String> touched(Point a, Point z) {
        double x = Math.min(wx(a.x), wx(z.x)), y = Math.min(wy(a.y), wy(z.y)), w = Math.abs(a.x - z.x) / zoom, h = Math.abs(a.y - z.y) / zoom;
        List<String> l = new ArrayList<String>();
        boolean inside = framed(a);
        for (AlcNodeBox b : boxes()) {
            if ((!inside || b.tier == 1) && x <= b.n.x + b.w && x + w >= b.n.x && y <= b.y + b.h && y + h >= b.top()) {
                l.addAll(b.ids());
            }
        }
        return l;
    }

    private void space(boolean on) {
        if (space != on) {
            space = on;
            if (drag == NONE) {
                setCursor(Cursor.getPredefinedCursor(on ? Cursor.MOVE_CURSOR : Cursor.DEFAULT_CURSOR));
            }
        }
    }

    // ---------------------------------------------------------------- moving nodes

    /** Note where the selected nodes stand */
    private void stand() {
        stood = new HashMap<String, double[]>();
        for (String id : chosen) {
            AlcGraph.Node n = g().node(id);
            if (n != null) {
                stood.put(id, new double[]{n.x, n.y, shown(n)});
            }
        }
    }

    /** how far down a node is shown; one in a folded group, as far under its box's top as it lies */
    private double shown(AlcGraph.Node n) {
        AlcNodeBox b = box(n.id);
        return b.y + n.y - b.n.y;
    }

    /** Put the nodes that stood there this much further: from where they were put (at 1) or shown (at 2) */
    private void further(double dx, double dy, int at) {
        Map<String, float[]> to = new HashMap<String, float[]>();
        for (Map.Entry<String, double[]> e : stood.entrySet()) {
            to.put(e.getKey(), new float[]{(float) (e.getValue()[0] + dx), (float) (e.getValue()[at] + dy)});
        }
        edit.move(to);
    }

    /** are they shown this much further down than they stood? */
    private boolean arrived(double dy) {
        measured = -1;
        for (String id : stood.keySet()) {
            if (Math.abs(shown(g().node(id)) - stood.get(id)[2] - dy) > 1) {
                return false;
            }
        }
        return true;
    }

    /** Several nodes let go: shown just where they are now, as far apart as they were. Where they were put moves along if it can */
    private void land() {
        AlcGraph.Node n = g().node(selected);
        double dx = n.x - stood.get(selected)[0], dy = shown(n) - stood.get(selected)[2];
        Map<String, Double> was = held;
        held = null;
        further(dx, dy, 1);
        if (arrived(dy)) {
            return;
        }
        held = was;
        further(dx, dy, 2);
        measured = -1;
        double up = 0;
        for (AlcNodeBox q : boxes()) {
            if (q.holds(chosen)) {
                up = Math.max(up, q.n.y - putOne(chosen, q.n.x, q.w, q.n.y));
            }
        }
        further(dx, dy - up, 2);
    }

    // ---------------------------------------------------------------- dragging

    /** End a run of wheel turns or colour picks: they become one undo step */
    private void settle() {
        if (still.isRunning()) {
            still.stop();
            edit.end();
        }
    }

    void more() {
        if (!still.isRunning()) {
            edit.begin();
        }
        still.restart();
    }

    /** Give up a drag: everything as it was */
    void cancel() {
        if (drag != NONE) {
            boolean undo = drag != PAN && drag != BOX;
            endDrag();
            if (undo) {
                edit.cancel();
            }
            quiet();
        }
    }

    boolean dragging() {
        return drag != NONE;
    }

    private void endDrag() {
        drag = NONE;
        if (held != null) {
            held = null;
            measured = -1;
        }
        pullTo = null;
        takes.clear();
        boxed = Collections.emptyList();
        setCursor(space ? Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR) : Cursor.getDefaultCursor());
        repaint();
    }

    /** node and section, opened by the wire being dragged */
    private final List<String[]> letIn = new ArrayList<String[]>();

    private void pull(String id, String port, boolean fromOut, Point p) {
        pullNode = id;
        pullPort = port;
        pullOut = fromOut;
        pullTo = p;
        AlcNodes.Type t = AlcNodes.get(g().node(id).type);
        pullKind = t == null ? AlcNodes.Kind.SIGNAL : fromOut ? t.socket(port, true).kind : t.takes(port);
        drag = WIRE;
        letIn.clear();
        fitting();
        repaint();
    }

    /** The sections a wire opened in passing fold away again, but for the one it went into */
    private void foldBack(String id, AlcNodes.Setting in) {
        for (String[] l : letIn) {
            if (!l[0].equals(id) || in == null || !l[1].equals(in.section == null ? AlcNodes.MORE : in.section)) {
                edit.fold(l[0], l[1], false);
            }
        }
        letIn.clear();
    }

    /** which sockets the wire being dragged fits */
    private void fitting() {
        takes.clear();
        for (AlcNodeBox b : boxes()) {
            for (AlcNodeBox.Row r : b.rows) {
                if (r.port != null) {
                    takes.put(key(b, r), why(b, r) == null);
                }
            }
        }
    }

    /** why the wire being dragged can't go into this socket; null: it can */
    private String why(AlcNodeBox b, AlcNodeBox.Row r) {
        boolean o = r.part == AlcNodeBox.Part.OUT;
        if (o == pullOut) {
            return r.of.id.equals(pullNode) && r.port.equals(pullPort) ? null : o ? AlcGraphRules.BOTH_OUT : AlcGraphRules.BOTH_IN;
        }
        return (pullOut ? AlcGraphRules.connect(g(), pullNode, pullPort, r.of.id, r.port) : AlcGraphRules.connect(g(), r.of.id, r.port, pullNode, pullPort)).why;
    }

    /** the row a dragged wire would go to: a socket, or the row it belongs to */
    private Hit target(Point p) {
        Hit h = under(p);
        return h.row != null && h.row.port != null ? h : null;
    }

    private void drop(Point p) {
        Hit h = target(p);
        boolean inside = contains(p);
        String node = pullNode, port = pullPort;
        boolean fromOut = pullOut, off = pullOff;
        String why = h == null ? null : why(h.box, h.row);
        endDrag();
        if (why != null || !inside) {
            edit.cancel();
            if (why != null) {
                deny(why, key(h.box, h.row), p, true);
                edit.no(why);
                said();
            } else {
                quiet();
            }
            return;
        }
        quiet();
        if (h != null) {
            if (h.id().equals(node) && h.row.port.equals(port)) {
                edit.cancel();
                return;
            }
            foldBack(h.id(), h.row.setting != null && h.row.setting.section == null && AlcNodes.above(g(), g().node(h.id()), h.row.setting) ? null : h.row.setting);
            boolean ok = fromOut ? edit.connect(node, port, h.id(), h.row.port) : edit.connect(h.id(), h.row.port, node, port);
            edit.end();
            if (!ok) {
                deny(edit.said(), key(h.box, h.row), p, true);
            }
            said();
            return;
        }
        boolean space = under(p).box == null;
        foldBack(null, null);
        edit.end();
        if (!off && space) {
            find(p, node, port, fromOut);
        }
        said();
    }

    private void slide(Point p) {
        AlcNodeBox b = box(slideNode);
        if (b == null) {
            return;
        }
        Rectangle2D.Double c = b.control(slideRow, false);
        AlcNodes.Setting s = slideRow.setting;
        if (!Float.isNaN(slideFrom)) {
            put(g().node(slideNode), s, (float) (slideFrom + (s.max - s.min) * (p.x - slideAt) / zoom / c.width));
            return;
        }
        double f = Math.max(0, Math.min(1, (wx(p.x) - b.n.x - c.x) / c.width));
        put(g().node(slideNode), s, (float) (s.min + (s.max - s.min) * f));
    }

    /** a press of an arrow key: about a hundredth of the way */
    static float nudge(AlcNodes.Setting s) {
        return Math.max(step(s), Math.round((s.max - s.min) / 100 / step(s)) * step(s));
    }

    private static float step(AlcNodes.Setting s) {
        return s.counts ? 1 : s.max - s.min <= 3 ? 0.01f : s.max - s.min < 100 ? 0.5f : 1;
    }

    void put(AlcGraph.Node n, AlcNodes.Setting s, float v) {
        float k = step(s);
        v = v <= s.min ? s.min : s.clamp(Math.round(v / k) * k);
        if (v != value(n, s)) {
            edit.set(n.id, s.key, AlcRecipe.num(v));
            said();
        }
    }

    private final class Mouse extends MouseAdapter {

        @Override
        public void mousePressed(MouseEvent e) {
            requestFocusInWindow();
            if (drag != NONE) {
                cancel();   // another button during a drag gives it up
                return;
            }
            settle();
            quiet();
            closeField(true);
            closeFinder();
            Point p = e.getPoint();
            if (SwingUtilities.isRightMouseButton(e) || e.isPopupTrigger()) {
                menu(p).show(AlcNodeCanvas.this, p.x, p.y);
                return;
            }
            pressed = p;
            boolean ctrl = e.isControlDown() || e.isMetaDown();
            if (space || SwingUtilities.isMiddleMouseButton(e)) {
                startX = px;
                startY = py;
                drag = PAN;
                setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
                return;
            }
            Hit h = under(p);
            if (ctrl && h.box != null) {
                pickAll(switched(h.box.ids()));
            } else if (h.is("out", "in") && AlcNodes.get(h.row.of.type) != null) {
                AlcGraph.Wire w = h.is("out") ? null : h.row.part == AlcNodeBox.Part.LAYER ? g().connected().get(h.row.layer) : g().into(h.id(), h.row.port);
                pullOff = w != null && AlcNodes.get(g().node(w.from).type) != null;
                edit.begin();
                if (pullOff) {
                    edit.disconnect(g().wires.indexOf(w));
                    pull(w.from, w.out, true, p);
                } else {
                    pull(h.id(), h.row.port, h.is("out"), p);
                }
            } else if (h.is("slider")) {
                select(h.box);
                if (e.getClickCount() == 2) {
                    type(h.id(), h.row.setting);
                    return;
                }
                slideNode = h.id();
                slideRow = h.row;
                edit.begin();
                drag = SLIDE;
                slideFrom = h.box.fed(AlcNodeCanvas.this, h.row, g().into(h.id(), h.row.port)) == null ? Float.NaN : value(h.row.of, h.row.setting);
                slideAt = p.x;
                if (Float.isNaN(slideFrom) && b(h).contains(wx(p.x) - h.box.n.x, wy(p.y) - h.box.y)) {
                    slide(p);
                }
            } else if (h.is("choice")) {
                select(h.box);
                choices(h.box, h.row).show(AlcNodeCanvas.this, p.x, p.y);
            } else if (h.is("swatch", "second")) {
                select(h.box);
                pick(h.id(), h.is("second") ? h.row.second : h.row.setting, p);
            } else if (h.is("file")) {
                select(h.box.n.id);
                choose(h.box.n.id);
            } else if (h.is("section")) {
                select(h.box.n.id);
                edit.fold(h.box.n.id, h.row.section, !h.box.n.open.contains(h.row.section));
            } else if (h.is("up", "down")) {
                edit.moveLayer(h.row.layer, h.is("up") ? -1 : 1);
                said();
            } else if (h.box != null) {
                if (h.box.holds(chosen)) {   // it may be the start of moving them all
                    List<String> l = new ArrayList<String>(chosen);
                    l.removeAll(h.box.ids());
                    l.addAll(h.box.ids());
                    choose(l);
                } else {
                    select(h.box);
                }
                if (e.getClickCount() == 2 && h.box.group != null) {
                    open(h.box.group.id, true);
                    return;
                }
                if (e.getClickCount() == 2 && h.is("title") && AlcNodes.isPin(h.box.n.type)) {
                    rename(h.box.n.id);
                    return;
                }
                startX = h.box.n.x;
                startY = h.box.y;
                carry();
            } else if (h.is("frame")) {
                if (e.getClickCount() == 2) {
                    open(AlcNodeCanvas.this.open().id, false);
                    return;
                }
                choose(AlcNodeCanvas.this.open().in);
                startX = g().node(selected).x;
                startY = shown(g().node(selected));
                carry();
            } else {
                if (e.getClickCount() == 2 && !ctrl) {
                    select((String) null);
                    find(p, null, null, false);
                    return;
                }
                drag = BOX;
                moved = false;
                switching = ctrl;
                boxTo = p;
            }
        }

        /** the selected nodes are held */
        private void carry() {
            edit.begin();
            drag = NODE;
            moved = false;
            Map<String, Double> l = new HashMap<String, Double>();
            for (AlcNodeBox b : boxes()) {
                l.put(b.n.id, b.y);
            }
            held = l;
            stand();
        }

        private Rectangle2D.Double b(Hit h) {
            Rectangle2D.Double c = h.box.control(h.row, false);
            return new Rectangle2D.Double(c.x - 6, c.y - 3, c.width + 12, c.height + 6);
        }

        @Override
        public void mouseDragged(MouseEvent e) {
            Point p = e.getPoint();
            if (drag == PAN) {
                fitted = null;
                px = startX + p.x - pressed.x;
                py = startY + p.y - pressed.y;
                repaint();
            } else if (drag == BOX) {
                if (moved || p.distance(pressed) >= SHAKE) {
                    moved = true;
                    boxTo = p;
                    boxed = touched(pressed, p);
                    boxed = switching ? switched(boxed) : boxed;
                    repaint();
                }
            } else if (drag == NODE && selected != null) {
                if (!moved && p.distance(pressed) < SHAKE) {
                    return;   // a click: on one of several, just that one
                }
                // a node can't be dragged out of sight
                moved = true;
                double x = Math.max(0, Math.min(getWidth(), p.x)), y = Math.max(0, Math.min(getHeight(), p.y));
                x = AlcNodeSkin.snap(startX + (x - pressed.x) / zoom, e.isAltDown());
                y = AlcNodeSkin.snap(startY + (y - pressed.y) / zoom, e.isAltDown());
                if (chosen.size() > 1) {   // the one held snaps, the others stay as far from it as they were
                    further(x - startX, y - startY, 2);
                } else {
                    edit.move(selected, (float) x, (float) y);
                }
            } else if (drag == SLIDE) {
                slide(p);
            } else if (drag == WIRE) {
                pullTo = p;
                Hit over = pullOut ? under(p) : null;
                if (over != null && over.is("section") && !over.box.n.open.contains(over.row.section)) {
                    edit.fold(over.box.n.id, over.row.section, true);   // to let it in
                    letIn.add(new String[]{over.box.n.id, over.row.section});
                    fitting();
                }
                Hit h = target(p);
                String why = h == null ? null : why(h.box, h.row);
                if (why == null) {
                    quiet();
                } else {
                    deny(why, key(h.box, h.row), p, false);
                }
                repaint();
            }
        }

        @Override
        public void mouseReleased(MouseEvent e) {
            mouse = e.getPoint();
            if (drag == WIRE) {
                drop(e.getPoint());
            } else if (drag == BOX) {
                Collection<String> l = boxed;
                boolean box = moved;
                endDrag();
                if (box) {
                    pickAll(l);
                } else if (!switching) {
                    select((String) null);
                }
            } else if (drag != NONE) {
                boolean pan = drag == PAN;
                AlcNodeBox b = drag == NODE && moved ? box(selected) : null;
                if (drag == NODE && !moved) {
                    if (!under(e.getPoint()).is("frame")) {
                        select(box(selected));
                    }
                } else if (b != null && chosen.size() > 1) {
                    land();
                } else if (b != null) {
                    edit.move(selected, b.n.x, put(selected, b.n.x, b.w, b.n.y));
                }
                if (b != null && framed(e.getPoint())) {   // let go on the open group
                    List<String> l = new ArrayList<String>(chosen);
                    l.removeAll(AlcNodeCanvas.this.open().in);
                    housed(l, "");
                }
                endDrag();
                if (!pan) {
                    edit.end();
                }
            }
        }

        @Override
        public void mouseExited(MouseEvent e) {
            mouse = null;
            near(null);
        }

        @Override
        public void mouseMoved(MouseEvent e) {
            mouse = e.getPoint();
            if (space) {
                return;
            }
            Hit h = under(e.getPoint());
            near(h.box);
            if (onPoint != null && h.row != null && (h.row.setting != null || h.row.section != null)) {
                onPoint.at(h.id(), h.is("second") ? h.row.second : h.row.setting, h.row.section);
            }
            setCursor(Cursor.getPredefinedCursor(h.is("in", "out") ? Cursor.CROSSHAIR_CURSOR : h.is("slider", "choice", "swatch", "second", "file", "section", "up", "down") ? Cursor.HAND_CURSOR
                    : Cursor.DEFAULT_CURSOR));
        }

        @Override
        public void mouseWheelMoved(MouseWheelEvent e) {
            if (drag != NONE && drag != WIRE) {
                return;
            }
            Hit h = under(e.getPoint());
            // only the selected node's sliders take the wheel, so zooming never changes a brush
            if (drag == NONE && h.is("slider") && chosen.size() == h.box.ids().size() && h.box.holds(chosen) && !e.isControlDown()) {
                AlcNodes.Setting s = h.row.setting;
                more();
                float by = nudge(s);
                put(h.row.of, s, value(h.row.of, s) - (float) e.getPreciseWheelRotation() * by);
            } else {
                zoom(Math.exp(-e.getPreciseWheelRotation() * 0.14), e.getX(), e.getY());
            }
        }
    }

    // ---------------------------------------------------------------- adding

    AlcNodeFinder finder() {
        return finder;
    }

    /** Search for a node to add at a point; with a socket, only those that fit it */
    void find(final Point at, final String id, final String port, final boolean fromOut) {
        closeFinder();
        finder = new AlcNodeFinder(id == null ? AlcNodes.all() : edit.fits(id, port, fromOut), new AlcNodeFinder.Pick() {

            public void picked(AlcNodes.Type t) {
                closeFinder();
                requestFocusInWindow();
                if (t == null) {
                    return;
                }
                float x = (float) wx(at.x), y = (float) wy(at.y);
                float left = id == null ? x - AlcNodeBox.WIDTH / 2 : fromOut ? x : x - AlcNodeBox.WIDTH;
                y = put(null, left, AlcNodeBox.WIDTH, id == null ? y - 12 : y - AlcNodeBox.TITLE - 16);
                edit.begin();
                AlcGraph.Node n = housed(id == null ? edit.add(t.id, left, y) : edit.addFrom(t.id, id, port, fromOut, left, y));
                if (n != null) {
                    select(n.id);
                }
                said();
            }
        });
        int h = Math.min(AlcNodeFinder.HIGH, Math.max(120, getHeight() - 12));
        finder.setBounds(Math.max(6, Math.min(getWidth() - AlcNodeFinder.WIDE - 6, at.x)), Math.max(6, Math.min(getHeight() - h - 6, at.y)), AlcNodeFinder.WIDE, h);
        add(finder, 0);
        finder.validate();
        finder.field.requestFocusInWindow();
        repaint();
    }

    private void closeFinder() {
        if (finder != null) {
            remove(finder);
            finder = null;
            repaint();
        }
    }

    /** A node being dragged in from the browser: light up the wire it would slot into (null: gone) */
    void over(String type, Point p) {
        int w = type == null || !contains(p) ? -1 : wireNear(p, type, 18);
        ghost = type != null && contains(p) ? AlcNodes.get(type).name : null;
        ghostSkin = type == null ? null : AlcNodeSkin.of(AlcNodes.get(type));
        ghostAt = p;
        hint = w;
        repaint();
    }

    /** ...or one of My groups */
    void overGroup(String name, Point p) {
        over(null, p);
        ghost = contains(p) ? name : null;
        ghostSkin = AlcNodeSkin.GROUP;
    }

    /** Put one of My groups in, its top left at a point (null: the middle). False, with said(), if it can't be */
    boolean putGroup(String name, Point p) {
        settle();
        over(null, new Point());
        String s = AlcNodeGroups.text(name);
        boolean ok = false;
        if (s == null) {
            edit.no("Couldn't read the group " + name + ".");
        } else if (p == null) {
            float[] at = free("smooth", (float) wx(getWidth() / 2.0) - AlcNodeBox.WIDTH / 2, (float) wy(getHeight() / 2.0) - 40);
            ok = paste(s, at[0], at[1]);
        } else {
            ok = paste(s, (float) wx(p.x) - AlcNodeBox.WIDTH / 2, (float) wy(p.y) - 12);
        }
        if (ok) {
            show(selected);
        }
        said();
        repaint();
        return ok;
    }

    /** ...and let go. Null, with said(), if it can't be */
    AlcGraph.Node dropped(String type, Point p) {
        settle();
        int w = wireNear(p, type, 18);
        over(null, p);
        float x = (float) AlcNodeSkin.snap(wx(p.x) - AlcNodeBox.WIDTH / 2, false), y = (float) AlcNodeSkin.snap(wy(p.y) - 12, false) + 12;
        edit.begin();
        return added(housed(w >= 0 ? onWire(type, w, x, y - 40) : edit.add(type, x, put(null, x, AlcNodeBox.WIDTH, y - 12))));
    }

    /** the space left on both sides of a node that made room for itself */
    private static final int GAP = 34;

    /** Slot a node into a wire near here. Where it would cover others, it goes just after the one the wire comes from, and those that come after move along */
    private AlcGraph.Node onWire(String type, int wire, float x, float y) {
        AlcGraph.Wire w = g().wires.get(wire);
        String t = edit.onWire(type, w);
        AlcGraph.Node made = t == null ? null : new AlcGraph.Node("new", t, 0, 0);
        if (made != null && AlcNodes.isPin(t) && g().fed(w) != null) {
            made.name = g().fed(w);   // as wide as it will be
        }
        AlcNodeBox a = box(w.from), b = box(w.to), n = made == null ? null : new AlcNodeBox(g(), made);
        if (n == null || a == null || b == null || covered(x, y, n, a).isEmpty() && !meets(a, x, y, n, 0)) {
            return edit.addOnWire(type, wire, x, put(null, x, AlcNodeBox.WIDTH, y));
        } else if (b.n.x <= a.n.x) {   // it goes back: no place in between
            float[] at = free(t, x, y);
            return edit.addOnWire(type, wire, at[0], at[1]);
        }
        double least = a.n.x + a.w + GAP, to = b.n.x - GAP - n.w >= least ? Math.max(least, Math.min(b.n.x - GAP - n.w, x)) : least, from = Double.MAX_VALUE;
        List<AlcNodeBox> l = covered(to, y, n, a);
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).n.x <= a.n.x) {   // one above or below where the wire comes from, but wider
                to = l.get(i).n.x + l.get(i).w + GAP;
                l = covered(to, y, n, a);
                i = -1;
            }
        }
        for (AlcNodeBox c : l) {
            from = Math.min(from, c.n.x);
        }
        return edit.addOnWire(type, wire, (float) to, y, (float) from, l.isEmpty() ? 0 : (float) Math.ceil(to + n.w + GAP - from));
    }

    private static boolean meets(AlcNodeBox b, double x, double y, AlcNodeBox n, int gap) {
        return x < b.n.x + b.w + gap && b.n.x < x + n.w + gap && y < b.y + b.h + 10 && b.top() < y + n.h + 10;
    }

    /** those a new node would cover, but for this one */
    private List<AlcNodeBox> covered(double x, double y, AlcNodeBox n, AlcNodeBox but) {
        List<AlcNodeBox> l = new ArrayList<AlcNodeBox>();
        for (AlcNodeBox b : boxes()) {
            if (b != but && b.tier == but.tier && meets(b, x, y, n, 10)) {
                l.add(b);
            }
        }
        return l;
    }

    /** In the middle, clear of the others */
    AlcGraph.Node addMiddle(String type) {
        settle();
        float[] at = free(type, (float) wx(getWidth() / 2.0) - AlcNodeBox.WIDTH / 2, (float) wy(getHeight() / 2.0) - 40);
        edit.begin();
        return added(housed(edit.add(type, at[0], at[1])));
    }

    /** where to put a node of this type so that it is shown near here and covers no other */
    private float[] free(String type, float x, float y) {
        int high = new AlcNodeBox(g(), new AlcGraph.Node("new", type, 0, 0)).h;
        x = (float) AlcNodeSkin.snap(x, false);
        y = (float) AlcNodeSkin.snap(y, false);
        for (int k = 0; k < boxes().size(); k++) {
            AlcNodeBox b = boxes().get(k);
            if (x < b.n.x + b.w + 10 && x + AlcNodeBox.WIDTH + 10 > b.n.x && y < b.y + b.h + 10 && y + high + 10 > b.top()) {
                y = (float) AlcNodeSkin.snap(b.y + b.h + 16 + AlcNodeSkin.GRID / 2, false);
                k = -1;
            }
        }
        return new float[]{x, put(null, x, AlcNodeBox.WIDTH, y)};
    }

    private AlcGraph.Node added(AlcGraph.Node n) {
        if (n != null) {
            select(n.id);
            show(n.id);
        }
        repaint();
        said();
        return n;
    }

    /** bring a node into sight */
    void show(String id) {
        AlcNodeBox b = box(id);
        if (getWidth() < 40 || b == null) {
            return;
        }
        Point a = screen(b.n.x, b.top()), z = screen(b.n.x + b.w, b.y + b.h);
        double dx = a.x < 8 ? 8 - a.x : Math.min(0, getWidth() - 8 - z.x), dy = a.y < 8 ? 8 - a.y : Math.min(0, getHeight() - 8 - z.y);
        fitted = null;
        px += dx;
        py += dy;
        repaint();
    }

    // ---------------------------------------------------------------- SVG files

    private static final String FOLDER = "svg folder";

    private static Preferences prefs() {
        return Preferences.userRoot().node("org/alchemy/nodes");
    }

    /** the My SVG node a file is being dragged over, or null */
    String lit() {
        return lit;
    }

    private void light(String id) {
        if (id == null ? lit != null : !id.equals(lit)) {
            lit = id;
            repaint();
        }
    }

    /** where the header of a node's section is on the screen */
    Point sectionAt(String id, String section) {
        AlcNodeBox b = box(id);
        AlcNodeBox.Row r = b.header(section);
        return screen(b.n.x + b.w / 2.0, b.y + r.y + r.h / 2.0);
    }

    /** Does this variation change anything in a section? */
    boolean differsIn(String id, String section) {
        if (AlcNodes.MORE.equals(section)) {
            for (AlcNodes.Setting s : AlcNodes.get(g().node(id).type).settings) {
                if (s.section == null && differs(id, s.key) && !AlcNodes.above(g(), g().node(id), s)) {
                    return true;
                }
            }
            return false;
        }
        for (AlcNodes.Setting s : AlcNodes.get(g().node(id).type).settings) {
            if (section.equals(s.section) && differs(id, s.key)) {
                return true;
            }
        }
        return false;
    }

    /** where a My SVG node's file row is on the screen */
    Point fileAt(String id) {
        AlcNodeBox b = box(id);
        for (AlcNodeBox.Row r : b.rows) {
            if (r.part == AlcNodeBox.Part.FILE) {
                Rectangle2D.Double c = b.control(r, false);
                return screen(b.n.x + c.getCenterX(), b.y + c.getCenterY());
            }
        }
        return null;
    }

    private AlcNodeBox boxAt(Point p) {
        List<AlcNodeBox> l = boxes();
        double x = wx(p.x), y = wy(p.y);
        for (int i = l.size() - 1; i >= 0; i--) {
            AlcNodeBox b = l.get(i);
            if (x >= b.n.x && y >= b.top() && x <= b.n.x + b.w && y <= b.y + b.h) {
                return b;
            }
        }
        return null;
    }

    private void drops() {
        setTransferHandler(new TransferHandler() {

            @Override
            public boolean canImport(TransferSupport s) {
                if (!s.isDrop() || !s.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                    return false;
                }
                AlcNodeBox b = boxAt(s.getDropLocation().getDropPoint());
                light(b != null && AlcNodes.SVG.equals(b.n.type) ? b.n.id : null);
                if ((s.getSourceDropActions() & COPY) != 0) {
                    s.setDropAction(COPY);   // the file stays where it is
                }
                return true;
            }

            @Override
            @SuppressWarnings("unchecked")
            public boolean importData(TransferSupport s) {
                try {
                    return canImport(s) && dropFiles((List<File>) s.getTransferable().getTransferData(DataFlavor.javaFileListFlavor), s.getDropLocation().getDropPoint());
                } catch (java.awt.datatransfer.UnsupportedFlavorException ex) {
                    return false;
                } catch (IOException ex) {
                    return false;
                } finally {
                    light(null);
                }
            }
        });
        if (getDropTarget() != null) {   // null: no screen
            try {
                getDropTarget().addDropTargetListener(new DropTargetAdapter() {

                    @Override
                    public void dragExit(DropTargetEvent e) {
                        light(null);
                    }

                    public void drop(DropTargetDropEvent e) {
                        light(null);
                    }
                });
            } catch (java.util.TooManyListenersException ex) {
                // it stays lit after a drag that leaves: no harm
            }
        }
    }

    /** Files let go over the canvas: on a My SVG node its drawing, anywhere else a new node. False, with said(): not one it can use */
    boolean dropFiles(List<File> l, Point p) {
        if (l == null || l.isEmpty()) {
            return false;
        }
        File f = l.get(0);
        String name = f.getName();
        if (f.isDirectory() || !name.toLowerCase(Locale.ROOT).endsWith(".svg")) {
            int dot = name.lastIndexOf('.');
            edit.no("Drop an SVG file." + (f.isDirectory() ? " This is a folder." : dot < 0 ? "" : " This is a " + name.substring(dot) + "."));
            said();
            return false;
        }
        AlcNodeBox b = boxAt(p);
        read(f, b != null && AlcNodes.SVG.equals(b.n.type) ? b.n.id : null, p, l.size() > 1 ? " One drawing at a time: used " + name + "." : "");
        return true;
    }

    /** Pick a file for a node */
    void choose(String id) {
        if (!AlcFileChooser.ready()) {
            return;
        }
        String last = prefs().get(FOLDER, "");
        JFileChooser c = new AlcFileChooser.Plain(last.length() > 0 && new File(last).isDirectory() ? new File(last) : null);
        c.setDialogTitle("Choose SVG file");
        c.setFileFilter(new FileNameExtensionFilter("SVG drawing (*.svg)", "svg"));
        if (c.showOpenDialog(this) == JFileChooser.APPROVE_OPTION && c.getSelectedFile() != null) {
            prefs().put(FOLDER, c.getSelectedFile().getAbsoluteFile().getParent());
            open(c.getSelectedFile(), id, null);
        }
    }

    /** Read a file, then give it to a node (id null: a new one at a point). The window goes on meanwhile; only the latest file counts */
    void open(File f, String id, Point at) {
        read(f, id, at, "");
    }

    private void read(final File f, final String id, final Point at, final String more) {
        final int mine = ++reading;
        edit.say("Reading " + f.getName() + "...");
        said();
        Thread t = new Thread("Kinseam read SVG") {   // one each: a file that never arrives doesn't hold up the next

            @Override
            public void run() {
                AlcDrawing d = null;
                String no = "Couldn't open " + f.getName() + ".";
                try {
                    InputStream in = new BufferedInputStream(new FileInputStream(f));
                    try {
                        d = AlcDrawing.from(AlcSvg.doc(in, f.length()), f.getName());
                    } finally {
                        in.close();
                    }
                    no = f.getName() + ": There is nothing to draw in this file.";
                } catch (AlcSvg.Refused ex) {
                    no = f.getName() + ": " + ex.getMessage();
                } catch (IOException ex) {
                    // as it says already
                } catch (RuntimeException ex) {
                    no = f.getName() + ": Kinseam can't read this drawing.";
                } catch (StackOverflowError ex) {
                    no = f.getName() + ": Kinseam can't read this drawing.";
                }
                give(mine, d, no, id, at, more);
            }
        };
        t.setDaemon(true);
        t.start();
    }

    private void give(final int mine, final AlcDrawing d, final String no, final String id, final Point at, final String more) {
        SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                if (mine != reading) {
                    return;
                }
                if (drag != NONE) {   // it isn't part of what is being dragged
                    Timer t = new Timer(80, new ActionListener() {

                        public void actionPerformed(ActionEvent e) {
                            give(mine, d, no, id, at, more);
                        }
                    });
                    t.setRepeats(false);
                    t.start();
                    return;
                }
                settle();
                if (d == null) {
                    edit.no(no);
                } else if (id != null) {
                    AlcGraph.Node n = g().node(id);
                    if (n == null || !AlcNodes.SVG.equals(n.type)) {
                        return;
                    }
                    edit.draw(id, d);
                    select(id);
                } else {
                    AlcNodeBox b = boxAt(at);
                    float left = (float) wx(at.x) - AlcNodeBox.WIDTH / 2;
                    float[] p = {left, put(null, left, AlcNodeBox.WIDTH, wy(at.y) - 12)};
                    if (b != null) {
                        p = free(AlcNodes.SVG, b.n.x + b.w + 30, (float) b.y);
                    }
                    edit.begin();
                    AlcGraph.Node n = housed(edit.addDrawing(d, p[0], p[1]));
                    if (n != null) {
                        select(n.id);
                        show(n.id);
                    }
                }
                if (more.length() > 0 && !edit.refused()) {
                    edit.say(edit.said() + more);
                }
                repaint();
                said();
            }
        });
    }

    // ---------------------------------------------------------------- typing and picking

    JTextField field() {
        return field;
    }

    private void openField(String text, Point at, int wide, final Runnable done) {
        closeField(false);
        final JTextField f = field = new JTextField(text);
        fieldDone = done;
        int h = f.getPreferredSize().height;
        f.setBounds(Math.max(2, Math.min(getWidth() - wide - 2, at.x)), Math.max(2, Math.min(getHeight() - h - 2, at.y - h / 2)), wide, h);
        f.addKeyListener(new KeyAdapter() {

            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER || e.getKeyCode() == KeyEvent.VK_ESCAPE) {
                    e.consume();
                    closeField(e.getKeyCode() == KeyEvent.VK_ENTER);
                    requestFocusInWindow();
                }
            }
        });
        f.addFocusListener(new FocusAdapter() {

            @Override
            public void focusLost(FocusEvent e) {
                if (!e.isTemporary() && field == f) {
                    closeField(true);
                }
            }
        });
        add(f, 0);
        f.selectAll();
        f.requestFocusInWindow();
        repaint();
    }

    private void closeField(boolean keep) {
        if (field != null) {
            Runnable r = fieldDone;
            JTextField f = field;
            field = null;
            if (keep) {
                typed = f.getText();
                r.run();
            }
            remove(f);
            repaint();
        }
    }

    private String typed;

    /** Type a number into a slider */
    private void type(final String id, final AlcNodes.Setting s) {
        settle();
        Point p = controlAt(id, s.key, 0);
        openField(typing(g().node(id), s), p == null ? titleAt(id) : p, 74, new Runnable() {

            public void run() {
                typed(id, s, typed);
            }
        });
    }

    private static boolean percent(AlcGraph.Node n, AlcNodes.Setting s) {
        return AlcNodes.isPin(n.type) && "v".equals(s.key);
    }

    /** a setting's number as it is typed: a pin's in percent */
    String typing(AlcGraph.Node n, AlcNodes.Setting s) {
        return percent(n, s) ? String.valueOf(Math.round(value(n, s) * 100)) : AlcRecipe.num(value(n, s));
    }

    /** ...and what was typed, put in if it is a number */
    void typed(String id, AlcNodes.Setting s, String what) {
        float v = AlcGraph.number(what.replace("%", "").replace(',', '.'));
        AlcGraph.Node n = g().node(id);
        if (!Float.isNaN(v) && n != null) {
            boolean pin = percent(n, s);
            v = s.clamp(pin ? v / 100 : v);
            if (v != value(n, s)) {
                edit.set(id, s.key, AlcRecipe.num(s.counts ? Math.round(v) : v));
            }
        } else if (what.trim().length() > 0) {
            edit.say("Type a number from " + AlcRecipe.num(s.min) + " to " + AlcRecipe.num(s.max) + ".");
        }
        said();
    }

    void rename(final String id) {
        settle();
        AlcNodeBox b = box(id);
        openField(b.n.name.length() > 0 ? b.n.name : b.title, screen(b.n.x + 4, b.y + 12), 190, new Runnable() {

            public void run() {
                AlcGraph.Node n = g().node(id);
                if (n != null && !(n.name.length() == 0 && typed.trim().equals(g().pinName(n)))) {
                    edit.rename(id, typed);
                    said();
                }
            }
        });
    }

    private void renameGroup(final String id) {
        AlcGraph.Group q = g().group(id);
        Point at;
        if (q.open) {
            at = screen(frame().getX() + 8, frame().getY() + FRAME_TITLE / 2.0);
        } else {
            AlcNodeBox b = box(id);
            at = screen(b.n.x + 4, b.y + 12);
        }
        openField(q.name, at, 190, new Runnable() {

            public void run() {
                edit.nameGroup(id, typed);
                said();
            }
        });
    }

    private JPopupMenu choices(AlcNodeBox b, final AlcNodeBox.Row r) {
        JPopupMenu m = new JPopupMenu();
        if (r.part == AlcNodeBox.Part.ORDER) {
            for (final String o : AlcGraph.ORDERS) {
                m.add(tick(AlcNodeBox.order(o), o.equals(g().order), new Runnable() {

                    public void run() {
                        edit.order(o);
                    }
                }));
            }
        } else {
            return choices(r.of, r.setting);
        }
        return m;
    }

    JPopupMenu choices(final AlcGraph.Node n, final AlcNodes.Setting s) {
        JPopupMenu m = new JPopupMenu();
        for (final String o : s.choices) {
            m.add(tick(AlcNodeBox.cap(o), o.equals(g().choice(n, s.key)), new Runnable() {

                public void run() {
                    edit.set(n.id, s.key, o);
                }
            }));
        }
        if (s.names && "file".equals(s.key)) {
            files(m, n.id, s.key, g().choice(n, s.key));
        } else if (s.names) {
            pictures(m, n.id, s.key, g().choice(n, s.key));
        }
        return m;
    }

    /** the files in the shapes folder */
    private void files(JPopupMenu m, final String id, final String key, String now) {
        List<String> all = AlcStamps.files();
        if (!"all".equals(now) && !all.contains(now)) {
            all.add(now);   // it is missing: chosen all the same
        }
        for (final String o : all) {
            m.add(tick(AlcNodeBox.picture(o), o.equals(now), new Runnable() {

                public void run() {
                    edit.set(id, key, o);
                }
            }));
        }
        m.addSeparator();
        m.add(item("Add shapes...", null, "Copy PDF or SVG files into the shapes folder, and use the last one here", new Runnable() {

            public void run() {
                if (AlcFolders.addShapes(AlcNodeCanvas.this) > 0) {
                    AlcStamps.reload();
                    if (AlcStamps.lastPicked != null && g().node(id) != null) {
                        edit.set(id, key, AlcStamps.lastPicked);
                    }
                }
            }
        }));
    }

    /** the textures to choose from, Texture Fill's in a menu of their own */
    private void pictures(JPopupMenu m, final String id, final String key, String now) {
        List<String> all = AlcGrain.names();
        if (!"none".equals(now) && !all.contains(now)) {
            all.add(now);   // it is missing: chosen all the same
        }
        JMenu fill = new JMenu("From Texture Fill");
        for (final String o : all) {
            JMenuItem i = tick(AlcNodeBox.picture(o), o.equals(now), new Runnable() {

                public void run() {
                    edit.set(id, key, o);
                }
            });
            if (o.startsWith("fill/")) {
                fill.add(i);
            } else {
                m.add(i);
            }
        }
        if (fill.getItemCount() > 0) {
            m.add(fill);
        }
        m.addSeparator();
        m.add(item("Add texture...", null, "Copy pictures into textures/grain (centre square, 256 px, used as greyscale)", new Runnable() {

            public void run() {
                java.io.File[] added = AlcGrain.add(AlcNodeCanvas.this);
                if (added != null && added.length > 0 && g().node(id) != null) {
                    edit.set(id, key, added[0].getName());
                }
            }
        }));
    }

    private void pick(String id, AlcNodes.Setting s, Point p) {
        pick(id, s, this, p);
    }

    /** The colour picker, on the canvas or on a swatch elsewhere */
    void pick(final String id, final AlcNodes.Setting s, Component on, Point p) {
        final JPopupMenu pop = new JPopupMenu();
        pop.add(new AlcColorPicker(new java.util.function.Consumer<Color>() {

            public void accept(Color c) {
                if (c != null) {
                    picked(id, s.key, c);
                }
            }
        }, new java.util.function.Supplier<Color>() {

            public Color get() {
                AlcGraph.Node n = g().node(id);
                return n == null ? Color.WHITE : colour(n, s);
            }
        }, new Runnable() {

            public void run() {
                pop.setVisible(false);
            }
        }));
        pop.show(on, p.x, p.y);
    }

    /** A colour from the picker (the full selector gives several while it is dragged) */
    void picked(String id, String key, Color c) {
        if (g().node(id) != null) {
            more();
            edit.set(id, key, AlcGraph.hex(c));
            said();
        }
    }

    // ---------------------------------------------------------------- menus

    private JMenuItem item(String text, String key, String tip, final Runnable r) {
        return item(new JMenuItem(text), key, tip, r);
    }

    private JMenuItem tick(String text, boolean on, Runnable r) {
        return item(new JCheckBoxMenuItem(text, on), null, null, r);
    }

    private JMenuItem item(JMenuItem i, String key, String tip, final Runnable r) {
        if (key != null) {
            i.setAccelerator(javax.swing.KeyStroke.getKeyStroke(Alchemy.OS == AlcConstants.OS_MAC ? key.replace("ctrl", "meta") : key));
        }
        i.setToolTipText(tip);
        i.setEnabled(r != null);
        if (r != null) {
            i.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    settle();
                    r.run();
                    said();
                    repaint();
                }
            });
        }
        return i;
    }

    /** What right-click gives at a point */
    JPopupMenu menu(Point p) {
        Hit h = under(p);
        if (h.is("frame")) {
            choose(open().in);
            return foldMenu(open(), null);
        }
        if (h.box != null) {
            if (h.box.holds(chosen) ? chosen.size() > h.box.ids().size() : false) {
                return groupMenu();
            }
            select(h.box);
            if (h.box.group != null) {
                return foldMenu(h.box.group, h.row);
            }
            return menu(h.box.n.id, h.is("slider") ? h.row.setting : null, h.row == null ? null : h.row.setting);
        }
        return h.wire >= 0 ? wireMenu(h.wire, p) : emptyMenu(p);
    }

    /** The menu of several selected nodes */
    private JPopupMenu groupMenu() {
        JPopupMenu m = new JPopupMenu();
        m.add(item(chosen.size() + " nodes", null, null, null));
        m.addSeparator();
        m.add(item("Group", "ctrl G", "Fold them into one box", new Runnable() {

            public void run() {
                group();
            }
        }));
        m.add(item(allPreviewed() ? "Hide previews" : "Show previews", "P", "A tiny picture above each: what the brush has made up to there", new Runnable() {

            public void run() {
                previewChosen();
            }
        }));
        m.addSeparator();
        m.add(item("Duplicate", "ctrl D", "With the wires between them", new Runnable() {

            public void run() {
                duplicate();
            }
        }));
        m.add(item("Copy", "ctrl C", "To paste here or in another brush", new Runnable() {

            public void run() {
                copy();
            }
        }));
        m.add(item("Cut", "ctrl X", null, new Runnable() {

            public void run() {
                cut();
            }
        }));
        m.add(item("Delete", "DELETE", null, new Runnable() {

            public void run() {
                edit.delete(new ArrayList<String>(chosen));
            }
        }));
        return m;
    }

    // ---------------------------------------------------------------- groups

    /** Fold the selected nodes into a group, and ask for its name */
    void group() {
        String id = edit.group(chosen);
        if (id != null) {
            choose(g().group(id).in);
            renameGroup(id);
        }
    }

    /** Take the selected groups apart */
    void ungroup() {
        LinkedHashSet<String> l = new LinkedHashSet<String>();
        for (String id : chosen) {
            if (g().groupOf(id) != null) {
                l.add(g().groupOf(id).id);
            }
        }
        if (l.isEmpty() && chosen.isEmpty() && open() != null) {
            l.add(open().id);
        }
        if (l.isEmpty()) {
            edit.no("Select a group first.");
            return;
        }
        edit.begin();
        for (String id : l) {
            edit.ungroup(id);
        }
        edit.end();
    }

    void open(String id, boolean open) {
        settle();
        edit.open(id, open);
        choose(open ? Collections.<String>emptyList() : g().group(id).in);
        Rectangle2D r = open ? frame() : null;
        if (r != null && getWidth() >= 40 && getHeight() >= 40) {   // all of its tray in sight, its title above all: that is what folds it
            double room = Math.min((getWidth() - 16) / r.getWidth(), (getHeight() - 16) / r.getHeight());
            if (room < zoom) {
                zoom(room / zoom, getWidth() / 2.0, getHeight() / 2.0);
            }
            Point a = screen(r.getX(), r.getY()), z = screen(r.getMaxX(), r.getMaxY());
            double dx = Math.max(8 - a.x, Math.min(0, getWidth() - 8 - z.x)), dy = Math.max(8 - a.y, Math.min(0, getHeight() - 8 - z.y));
            if (dx != 0 || dy != 0) {
                fitted = null;
                px += dx;
                py += dy;
            }
        }
        said();
        repaint();
    }

    /** Keep a copy in My groups */
    void saveGroup(AlcGraph.Group q) {
        String s = edit.copy(q.in);
        if (s != null && s.equals(AlcNodeGroups.text(q.name))) {
            edit.say(q.name + " is already in My groups, just like this.");
        } else if (s != null) {
            try {
                AlcNodeGroups.save(q.name, s);
                edit.say(q.name + " is in My groups. Add node has it, for any brush.");
            } catch (IOException ex) {
                edit.no("Couldn't save the group: " + ex.getMessage() + ".");
            }
            if (onGroups != null) {
                onGroups.run();
            }
        }
    }

    /** The menu of a group, folded or open. row: the setting under the pointer */
    private JPopupMenu foldMenu(final AlcGraph.Group q, final AlcNodeBox.Row row) {
        JPopupMenu m = new JPopupMenu();
        if (row != null && row.setting != null) {
            final AlcNodes.Setting s = row.setting;
            final String id = row.of.id;
            if (base != null) {
                m.add(item(row.label + ": use the base value", null, differs(id, s.key) ? null : "This variation doesn't change it", !differs(id, s.key) ? null : new Runnable() {

                    public void run() {
                        useBase(id, s.key);
                    }
                }));
            }
            if (s.colour == null && s.choices == null) {
                String def = AlcNodes.isPin(row.of.type) ? Math.round(s.def * 100) + "%" : AlcRecipe.num(s.def);
                m.add(item(row.label + ": back to " + def, null, null, value(row.of, s) == s.def ? null : new Runnable() {

                    public void run() {
                        edit.set(id, s.key, AlcRecipe.num(s.def));
                    }
                }));
            }
        }
        if (row != null && row.setting != null || row != null && row.port != null) {
            final String what = (row.part == AlcNodeBox.Part.OUT ? ">" : "") + row.of.id + "." + (row.port == null ? row.setting.key : row.port);
            boolean wired = wiredOut(q, what);
            m.add(item(row.label + ": take off the front", null, wired ? "Its wire comes from outside: unplug it first" : null, wired ? null : new Runnable() {

                public void run() {
                    edit.front(q.id, what, false);
                }
            }));
            m.addSeparator();
        }
        final boolean open = q.open;
        m.add(item(open ? "Fold" : "Open", "ENTER", open ? "Back into one box" : "Show the nodes in it", new Runnable() {

            public void run() {
                open(q.id, !open);
            }
        }));
        m.add(item("Rename...", null, null, new Runnable() {

            public void run() {
                renameGroup(q.id);
            }
        }));
        m.add(frontMenu(q));
        Runnable save = new Runnable() {

            public void run() {
                saveGroup(q);
            }
        };
        if (AlcNodeGroups.has(q.name) && !String.valueOf(AlcNodeGroups.text(q.name)).equals(edit.copy(q.in, false))) {
            JMenu which = new JMenu("Save group");   // My groups has another one of this name
            final String free = AlcNodeGroups.free(q.name);
            which.add(item("Replace " + q.name + " in My groups", null, "The one there is gone. Brushes that use it keep theirs as it is", save));
            which.add(item("Keep both: this one is " + free, null, "The one in My groups stays; this group gets the new name", new Runnable() {

                public void run() {
                    edit.nameGroup(q.id, free);
                    saveGroup(g().group(q.id));
                }
            }));
            m.add(which);
        } else {
            m.add(item("Save group", null, "Put a copy in My groups, for any brush", save));
        }
        if (!open) {
            m.add(item(allPreviewed() ? "Hide preview" : "Show preview", "P", "A tiny picture above it: what the brush has made up to there", new Runnable() {

                public void run() {
                    previewChosen();
                }
            }));
        }
        m.addSeparator();
        m.add(item("Duplicate", "ctrl D", null, new Runnable() {

            public void run() {
                duplicate();
            }
        }));
        m.add(item("Copy", "ctrl C", "To paste here or in another brush", new Runnable() {

            public void run() {
                copy();
            }
        }));
        m.add(item("Take apart", "ctrl shift G", "Its nodes stay where they are", new Runnable() {

            public void run() {
                edit.ungroup(q.id);
            }
        }));
        m.add(item("Delete", "DELETE", "The group and the nodes in it", new Runnable() {

            public void run() {
                edit.delete(new ArrayList<String>(q.in));
            }
        }));
        return m;
    }

    /** has this socket of a group a wire over its edge? */
    private boolean wiredOut(AlcGraph.Group q, String what) {
        for (AlcGraph.Wire w : g().wires) {
            if (what.equals(w.to + "." + w.in) && !q.in.contains(w.from) || what.equals(">" + w.from + "." + w.out) && !q.in.contains(w.to)) {
                return true;
            }
        }
        return false;
    }

    /** Which settings and sockets show on a group's box */
    private JMenu frontMenu(final AlcGraph.Group q) {
        JMenu m = new JMenu("Show on the front");
        for (String id : q.in) {
            AlcGraph.Node n = g().node(id);
            AlcNodes.Type t = AlcNodes.get(n.type);
            JMenu one = new JMenu(new AlcNodeBox(g(), n).title);
            List<String[]> l = new ArrayList<String[]>();
            for (AlcNodes.Socket s : t == null ? new ArrayList<AlcNodes.Socket>() : t.out) {
                l.add(new String[]{">" + id + "." + s.id, s.label + " (out)"});
            }
            for (AlcNodes.Socket s : t == null ? new ArrayList<AlcNodes.Socket>() : t.in) {
                l.add(new String[]{id + "." + s.id, s.label + " (in)"});
            }
            for (AlcNodes.Setting s : t == null ? new ArrayList<AlcNodes.Setting>() : t.settings) {
                if (AlcNodes.shown(g(), n, s)) {
                    l.add(new String[]{id + "." + s.key, s.label});
                }
            }
            for (final String[] s : l) {
                if (g().fronts(q, s[0])) {
                    final boolean on = q.front.contains(s[0]);
                    one.add(tick(s[1], on, on && wiredOut(q, s[0]) ? null : new Runnable() {

                        public void run() {
                            edit.front(q.id, s[0], !on);
                        }
                    }));
                }
            }
            if (one.getItemCount() > 0) {
                m.add(one);
            }
        }
        return m;
    }

    private JPopupMenu emptyMenu(final Point p) {
        JPopupMenu m = new JPopupMenu();
        m.add(item("Add node...", null, "Search for a node and put it here", new Runnable() {

            public void run() {
                find(p, null, null, false);
            }
        }));
        m.add(item("Paste", "ctrl V", pastable() ? "The copied nodes, here" : AlcGraphEdit.NO_NODES, !pastable() ? null : new Runnable() {

            public void run() {
                paste(p);
            }
        }));
        m.add(item("Select all", "ctrl A", null, new Runnable() {

            public void run() {
                selectAll();
            }
        }));
        m.add(item("Tidy", null, "Lay the nodes out from left to right, on the grid, with no wire behind a node if there is a way round", new Runnable() {

            public void run() {
                tidy();
            }
        }));
        m.add(item("Fit to window", "F", "Show the whole brush", new Runnable() {

            public void run() {
                fit();
            }
        }));
        final boolean any = edit.anyPreview();
        m.add(item(any ? "Hide all previews" : "Show all previews", null, "A tiny picture above each node: what the brush has made up to there", new Runnable() {

            public void run() {
                edit.previews(!any);
                fit();
            }
        }));
        m.add(AlcNodeSkin.snapItem());
        return m;
    }

    private JPopupMenu wireMenu(int wire, final Point p) {
        JPopupMenu m = new JPopupMenu();
        final AlcGraph.Wire w = g().wires.get(wire);
        boolean pinned = AlcNodes.isPin(g().node(w.from).type) || AlcNodes.isPin(g().node(w.to).type);
        if (!pinned && edit.onWire(AlcNodes.PIN, w) != null) {
            m.add(item("Pin to properties", null, "Put a slider or a swatch for this in Properties", new Runnable() {

                public void run() {
                    float[] at = free(AlcNodes.PIN, (float) wx(p.x) - AlcNodeBox.WIDTH / 2, (float) wy(p.y) - 40);
                    edit.begin();
                    AlcGraph.Node n = housed(edit.addOnWire(AlcNodes.PIN, g().wires.indexOf(w), at[0], at[1]));
                    if (n != null) {
                        select(n.id);
                    }
                }
            }));
        }
        m.add(item("Disconnect", null, null, new Runnable() {

            public void run() {
                edit.disconnect(g().wires.indexOf(w));
            }
        }));
        return m;
    }

    /** A node's menu; on a slider it begins with that slider's default */
    JPopupMenu menu(String id, AlcNodes.Setting s) {
        return menu(id, s, s);
    }

    /** at: the setting under the pointer, whatever its kind; s: the same if it is a number */
    private JPopupMenu menu(final String id, final AlcNodes.Setting s, final AlcNodes.Setting at) {
        JPopupMenu m = new JPopupMenu();
        final AlcGraph.Node n = g().node(id);
        AlcNodes.Type t = AlcNodes.get(n.type);
        final boolean pin = AlcNodes.isPin(n.type);
        if (at != null && base != null) {
            m.add(item(at.label + ": use the base value", null, differs(id, at.key) ? null : "This variation doesn't change it", !differs(id, at.key) ? null : new Runnable() {

                public void run() {
                    useBase(id, at.key);
                }
            }));
            if (s == null) {
                m.addSeparator();
            }
        }
        if (s != null) {
            String def = pin && "v".equals(s.key) ? Math.round(s.def * 100) + "%" : AlcRecipe.num(s.def);
            m.add(item(s.label + ": back to " + def, null, null, value(n, s) == s.def ? null : new Runnable() {

                public void run() {
                    edit.set(id, s.key, AlcRecipe.num(s.def));
                }
            }));
            m.addSeparator();
        }
        final AlcGraph.Group in = g().groupOf(id);
        if (in != null && at != null) {
            final String what = id + "." + at.key;
            final boolean on = in.front.contains(what);
            m.add(item(new JCheckBoxMenuItem(at.label + " on the front of " + in.name, on), null, "Show it on the group's box when it is folded", on && wiredOut(in, what) || !g().fronts(in, what) ? null : new Runnable() {

                public void run() {
                    edit.front(in.id, what, !on);
                }
            }));
            m.addSeparator();
        }
        m.add(item(n.preview ? "Hide preview" : "Show preview", "P", t == null ? AlcGraph.NEWER : "A tiny picture above the node: what the brush has made up to here", t == null ? null : new Runnable() {

            public void run() {
                preview(id, !g().node(id).preview);
            }
        }));
        if (AlcNodes.SVG.equals(n.type)) {
            m.add(item("Choose SVG file...", null, "The drawing it puts down. You can also drop a file on the node", new Runnable() {

                public void run() {
                    choose(id);
                }
            }));
        }
        if (t != null && !t.settings.isEmpty()) {
            final JMenu all = new JMenu("Settings");
            JMenu set = all;
            String part = null;
            for (final AlcNodes.Setting q : t.settings) {
                if (!AlcNodes.shown(g(), n, q)) {
                    continue;
                }
                if (q.section != null && !q.section.equals(part)) {
                    part = q.section;
                    set = new JMenu(AlcNodes.sectionName(part));
                    all.add(set);
                }
                if (q.choices != null) {
                    JMenu c = new JMenu(q.label);
                    for (Component o : choices(n, q).getComponents()) {
                        c.add(o);
                    }
                    set.add(c);
                } else {
                    set.add(item(q.label + (q.colour != null ? "..." : ": " + text(n, q) + "..."), null, q.tip, new Runnable() {

                        public void run() {
                            if (q.section != null) {
                                edit.fold(id, q.section, true);
                            } else if (!AlcNodes.above(g(), g().node(id), q) && box(id) != null && box(id).header(AlcNodes.MORE) != null) {
                                edit.fold(id, AlcNodes.MORE, true);
                            }
                            show(id);
                            if (q.colour != null) {
                                Point p = controlAt(id, q.key, 0);
                                pick(id, q, p == null ? titleAt(id) : p);
                            } else {
                                type(id, q);
                            }
                        }
                    }));
                }
            }
            m.add(all);
            part = null;
            if (box(id) != null && box(id).header(AlcNodes.MORE) != null) {
                final boolean open = n.open.contains(AlcNodes.MORE);
                m.add(item(open ? "Fold away settings" : "Show all settings", null, AlcNodes.sectionTip(AlcNodes.MORE), new Runnable() {

                    public void run() {
                        edit.fold(id, AlcNodes.MORE, !open);
                    }
                }));
            }
            for (AlcNodes.Setting q : t.settings) {
                if (q.section != null && !q.section.equals(part)) {
                    final String section = part = q.section;
                    final boolean open = n.open.contains(section);
                    m.add(item((open ? "Fold away " : "Open ") + AlcNodes.sectionName(section), null, AlcNodes.sectionTip(section), new Runnable() {

                        public void run() {
                            edit.fold(id, section, !open);
                        }
                    }));
                }
            }
        }
        if (t != null && !t.out.isEmpty()) {
            m.add(connectMenu(n, t));
        }
        JMenu unplug = new JMenu("Disconnect");
        for (final AlcGraph.Wire w : g().wires) {
            if (w.to.equals(id) || w.from.equals(id)) {
                boolean comes = w.to.equals(id);
                AlcNodeBox other = box(comes ? w.from : w.to);
                AlcNodeBox.Row r = (comes ? box(id) : other).row(w.to, w.in, false);
                AlcNodes.Setting q = r == null || r.section == null ? null : AlcNodes.get(g().node(w.to).type).setting(w.in);
                String into = r == null ? "" : q != null ? q.label : r.label;
                unplug.add(item((comes ? into + ", from " + other.title : "To " + other.title + (r == null ? "" : ", " + into)), null, null, new Runnable() {

                    public void run() {
                        edit.disconnect(g().wires.indexOf(w));
                    }
                }));
            }
        }
        if (unplug.getItemCount() > 0) {
            m.add(unplug);
        }
        if (pin) {
            m.add(item("Rename...", null, "The name it has in Properties", new Runnable() {

                public void run() {
                    rename(id);
                }
            }));
            boolean shown = n.pin >= 1;
            m.add(item("MIDI Learn", null, "Move a knob or fader to give it this pin's slider", shown ? new Runnable() {

                public void run() {
                    AlcMidiMap.get().learn(midiKey(n), AlcNodeCanvas.this);
                }
            } : null));
        }
        if (in != null) {
            m.add(item("Take out of " + in.name, null, null, new Runnable() {

                public void run() {
                    edit.leave(Collections.singletonList(id));
                }
            }));
        } else if (!g().groups.isEmpty() && !AlcNodes.PEN.equals(n.type) && !AlcNodes.BRUSH.equals(n.type)) {
            JMenu put = new JMenu("Put in group");
            for (final AlcGraph.Group q : g().groups) {
                put.add(item(q.name, null, null, new Runnable() {

                    public void run() {
                        edit.join(q.id, Collections.singletonList(id));
                    }
                }));
            }
            m.add(put);
        }
        m.addSeparator();
        String cannotCopy = t == null ? AlcGraph.NEWER : AlcGraphRules.cannotAdd(g(), n.type), cannotGo = AlcGraphRules.cannotDelete(g(), id);
        m.add(item("Duplicate", null, cannotCopy, cannotCopy != null ? null : new Runnable() {

            public void run() {
                AlcGraph.Node c = edit.duplicate(id);
                if (c != null) {
                    select(c.id);
                }
            }
        }));
        boolean end = AlcNodes.PEN.equals(n.type) || AlcNodes.BRUSH.equals(n.type);
        m.add(item("Copy", "ctrl C", t == null ? AlcGraph.NEWER : end ? AlcGraphEdit.ENDS_STAY : "To paste here or in another brush", t == null || end ? null : new Runnable() {

            public void run() {
                copy();
            }
        }));
        m.add(item("Delete", "DELETE", cannotGo, cannotGo != null ? null : new Runnable() {

            public void run() {
                edit.delete(id);
            }
        }));
        return m;
    }

    /** what a pin's slider is called where MIDI knobs are kept: the toolbar's pin of the same place */
    static String midiKey(AlcGraph.Node pin) {
        return AlcBrushEntries.LAB + "/Pin " + pin.pin;
    }

    private JMenu connectMenu(final AlcGraph.Node n, AlcNodes.Type t) {
        JMenu m = new JMenu("Connect to...");
        for (final AlcNodes.Socket o : t.out) {
            JMenu into = t.out.size() == 1 ? m : new JMenu(o.label);
            for (final AlcNodeBox b : boxes()) {
                JMenu one = new JMenu(b.title);
                for (final AlcNodeBox.Row r : b.rows) {
                    if (r.port != null && r.part != AlcNodeBox.Part.OUT && AlcNodes.get(r.of.type) != null && AlcGraphRules.connect(g(), n.id, o.id, r.of.id, r.port).ok) {
                        one.add(item(r.label, null, null, new Runnable() {

                            public void run() {
                                edit.connect(n.id, o.id, r.of.id, r.port);
                            }
                        }));
                    }
                }
                if (one.getItemCount() > 0) {
                    into.add(one);
                }
            }
            if (into != m && into.getItemCount() > 0) {
                m.add(into);
            }
        }
        m.setEnabled(m.getItemCount() > 0);
        return m;
    }

    // ---------------------------------------------------------------- copying

    private static final String BUSY = "Another program is using the clipboard. Try again.";

    private void selectAll() {
        List<String> l = new ArrayList<String>();
        for (AlcGraph.Node n : g().nodes) {
            l.add(n.id);
        }
        pickAll(l);
    }

    private Clipboard clipboard() {
        return clipboard != null ? clipboard : getToolkit().getSystemClipboard();
    }

    /** The clipboard's text ("": it has none). Throws IllegalStateException while another program has it */
    private String copied() {
        try {
            Clipboard c = clipboard();
            Object o = c.isDataFlavorAvailable(DataFlavor.stringFlavor) ? c.getData(DataFlavor.stringFlavor) : null;
            return o == null ? "" : o.toString();
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            return "";   // it changed under us, or can't be read as text
        }
    }

    private boolean pastable() {
        try {
            String s = copied();
            return s.length() <= AlcGraphEdit.MOST_TEXT && AlcGraph.isGraph(s);
        } catch (IllegalStateException ex) {
            return true;   // busy: choosing it says so
        }
    }

    /** False, and said, when nothing was copied */
    private boolean copy() {
        String s = edit.copy(chosen);
        if (s == null) {
            return false;
        }
        try {
            clipboard().setContents(new StringSelection(s), null);
            return true;
        } catch (IllegalStateException ex) {
            edit.no(BUSY);
            return false;
        }
    }

    private void cut() {
        if (copy()) {
            List<String> l = new ArrayList<String>();
            for (String id : chosen) {
                if (!g().node(id).unknown) {   // one from a newer Kinseam wasn't copied
                    l.add(id);
                }
            }
            edit.delete(l);
            edit.say(edit.said().replace(" deleted.", " cut."));
        }
    }

    private void paste(Point p) {
        String s;
        try {
            s = copied();
        } catch (IllegalStateException ex) {
            edit.no(BUSY);
            return;
        }
        float x = (float) wx(p.x), y = put(null, wx(p.x), AlcNodeBox.WIDTH, wy(p.y));
        for (int i = 0; i < g().nodes.size(); i++) {
            AlcGraph.Node n = g().nodes.get(i);
            if (Math.abs(n.x - x) < 10 && Math.abs(n.y - y) < 10) {
                x += 30;   // pasted twice in one place: beside the first
                y += 30;
                i = -1;
            }
        }
        paste(s, x, y);
    }

    private boolean paste(String s, float x, float y) {
        edit.begin();
        List<String> l = edit.paste(s, x, y);
        housed(l, edit.said() + " ");
        edit.end();
        if (!l.isEmpty()) {
            choose(l);
        }
        return !l.isEmpty();
    }

    private void duplicate() {
        List<String> l = new ArrayList<String>();
        if (chosen.size() == 1) {
            AlcGraph.Node n = edit.duplicate(selected);
            if (n != null) {
                l.add(n.id);
            }
        } else {
            edit.begin();
            l = edit.duplicate(chosen);
            housed(l, edit.said() + " ");
            edit.end();
        }
        if (!l.isEmpty()) {
            choose(l);
        }
    }

    // ---------------------------------------------------------------- keys

    void undo() {
        cancel();
        settle();
        closeField(false);
        if (!edit.undo()) {
            edit.say("Nothing to undo.");
        }
        said();
        repaint();
    }

    void redo() {
        cancel();
        settle();
        closeField(false);
        if (!edit.redo()) {
            edit.say("Nothing to redo.");
        }
        said();
        repaint();
    }

    private final class Keys extends KeyAdapter {

        /** Every key stops here: none may reach Kinseam's own shortcuts */
        @Override
        public void keyTyped(KeyEvent e) {
            e.consume();
        }

        @Override
        public void keyReleased(KeyEvent e) {
            if (e.getKeyCode() == KeyEvent.VK_SPACE) {
                space(false);
            }
        }

        @Override
        public void keyPressed(KeyEvent e) {
            e.consume();
            int k = e.getKeyCode();
            boolean ctrl = e.isControlDown() || e.isMetaDown(), shift = e.isShiftDown();
            if (drag != NONE) {
                if (k == KeyEvent.VK_ESCAPE) {
                    cancel();
                }
                return;
            }
            AlcGraph.Node n = selected == null ? null : g().node(selected);
            if (ctrl && k == KeyEvent.VK_Z) {
                if (shift) {
                    redo();
                } else {
                    undo();
                }
            } else if (ctrl && k == KeyEvent.VK_Y) {
                redo();
            } else if (ctrl && k == KeyEvent.VK_G) {
                settle();
                if (shift) {
                    ungroup();
                } else {
                    group();
                }
                said();
            } else if (k == KeyEvent.VK_ENTER && (chosenGroup() != null || n == null && open() != null)) {
                AlcGraph.Group q = chosenGroup() != null ? chosenGroup() : open();
                open(q.id, !q.open);
            } else if (ctrl && (k == KeyEvent.VK_A || k == KeyEvent.VK_C || k == KeyEvent.VK_X || k == KeyEvent.VK_V || k == KeyEvent.VK_D)) {
                settle();
                if (k == KeyEvent.VK_A) {
                    selectAll();
                } else if (k == KeyEvent.VK_C) {
                    copy();
                } else if (k == KeyEvent.VK_X) {
                    cut();
                } else if (k == KeyEvent.VK_V) {
                    paste(mouse != null && contains(mouse) ? mouse : new Point(getWidth() / 2, getHeight() / 2));
                } else {
                    duplicate();
                }
                said();
            } else if (k == KeyEvent.VK_TAB) {
                tab(shift ? -1 : 1);
            } else if (k == KeyEvent.VK_ESCAPE) {
                if (chosen.isEmpty() && open() != null) {
                    open(open().id, false);
                } else {
                    select((String) null);
                }
                quiet();
            } else if (k == KeyEvent.VK_CONTEXT_MENU || k == KeyEvent.VK_F10 && shift) {
                Point p = n == null ? new Point(getWidth() / 2, getHeight() / 2) : titleAt(n.id);
                (n == null ? emptyMenu(p) : chosenGroup() != null ? foldMenu(chosenGroup(), null) : chosen.size() > 1 ? groupMenu() : menu(n.id, null)).show(AlcNodeCanvas.this, p.x, p.y + 10);
            } else if (k == KeyEvent.VK_ENTER && n != null && AlcNodes.SVG.equals(n.type)) {
                choose(n.id);
            } else if (k == KeyEvent.VK_SPACE && !ctrl) {
                space(true);
            } else if (k == KeyEvent.VK_P && !ctrl) {
                settle();
                if (chosen.size() > 1) {
                    previewChosen();
                } else if (n == null) {
                    edit.say("Select a node first.");
                } else if (n.unknown) {
                    edit.no(AlcGraph.NEWER);
                } else {
                    preview(n.id, !n.preview);
                }
                said();
            } else if (k == KeyEvent.VK_F && !ctrl) {
                fit();
            } else if (n != null && (k == KeyEvent.VK_DELETE || k == KeyEvent.VK_BACK_SPACE)) {
                settle();
                if (chosen.size() > 1) {
                    edit.delete(new ArrayList<String>(chosen));
                } else {
                    edit.delete(n.id);
                }
                said();
            } else if (n != null && (k == KeyEvent.VK_LEFT || k == KeyEvent.VK_RIGHT || k == KeyEvent.VK_UP || k == KeyEvent.VK_DOWN)) {
                int by = shift ? 1 : 10;
                Map<String, float[]> were = beside();
                more();
                double y = box(n.id).y;
                if (chosen.size() > 1) {
                    nudge(k == KeyEvent.VK_LEFT ? -by : k == KeyEvent.VK_RIGHT ? by : 0, k == KeyEvent.VK_UP ? -by : k == KeyEvent.VK_DOWN ? by : 0);
                } else if (k == KeyEvent.VK_LEFT || k == KeyEvent.VK_RIGHT) {
                    edit.move(n.id, n.x + (k == KeyEvent.VK_LEFT ? -by : by), n.y);
                } else if (k == KeyEvent.VK_DOWN || y == n.y) {   // one that was pushed down is as high as it goes
                    edit.move(n.id, n.x, put(n.id, n.x, box(n.id).w, k == KeyEvent.VK_UP ? y - by : y + by));
                }
                if (hidden(were.keySet())) {
                    edit.move(were);
                    edit.no("The open group is in the way. Fold it first (Esc), or drag the node onto it to put it in.");
                    said();
                }
                show(n.id);
            }
        }

        /** Where the selected nodes are that no open group's tray covers (empty: no group is open) */
        private Map<String, float[]> beside() {
            Map<String, float[]> l = new HashMap<String, float[]>();
            for (String id : AlcNodeCanvas.this.open() == null ? new ArrayList<String>() : chosen) {
                if (!hidden(java.util.Collections.singleton(id))) {
                    l.put(id, new float[]{g().node(id).x, g().node(id).y});
                }
            }
            return l;
        }

        /** Is one of these under the open group's tray? Those on it aren't */
        private boolean hidden(java.util.Collection<String> ids) {
            measured = -1;
            Rectangle2D r = frame();
            for (String id : ids) {
                AlcNodeBox b = box(id);
                if (r != null && b.tier != 1 && r.intersects(b.n.x, b.y, b.w, b.h)) {
                    return true;
                }
            }
            return false;
        }

        /** Move the selected nodes. Up stops at a preview that pushed one of them down */
        private void nudge(int dx, int dy) {
            stand();
            further(dx, dy, 1);
            if (dy != 0 && !arrived(dy)) {
                further(dx, dy, 2);
                if (dy < 0 && !arrived(dy)) {
                    further(0, 0, 1);
                }
            }
        }

        private void tab(int by) {
            List<String> l = new ArrayList<String>();   // a folded group is one stop
            int at = by > 0 ? -1 : 0;
            for (AlcGraph.Node n : g().nodes) {
                AlcNodeBox b = box(n.id);
                if (b.group == null || b.group.in.iterator().next().equals(n.id)) {
                    l.add(n.id);
                }
                if (selected != null && b.ids().contains(selected) && l.size() > 0) {
                    at = b.group == null ? l.size() - 1 : l.indexOf(b.group.in.iterator().next());
                }
            }
            at = selected == null ? by > 0 ? -1 : l.size() : at;
            at += by;
            if (at < 0 || at >= l.size()) {
                select((String) null);
                if (by > 0) {
                    transferFocus();
                } else {
                    transferFocusBackward();
                }
            } else {
                select(l.get(at));
                show(selected);
            }
        }
    }

    // ---------------------------------------------------------------- read aloud

    private String aloud() {
        AlcGraph.Node n = selected == null ? null : g().node(selected);
        if (n == null) {
            return "Node canvas, " + g().nodes.size() + " nodes";
        }
        if (chosenGroup() != null) {
            StringBuilder s = new StringBuilder("Group ").append(chosenGroup().name).append(", ").append(chosen.size()).append(" nodes");
            for (AlcNodeBox.Row r : box(selected).rows) {
                s.append(". ").append(r.label);
                if (r.setting != null && r.second == null) {
                    s.append(' ').append(r.setting.colour != null ? AlcGraph.hex(colour(r.of, r.setting)) : r.setting.choices != null ? g().choice(r.of, r.setting.key) : text(r.of, r.setting));
                }
            }
            return s.toString();
        }
        if (chosen.size() > 1) {
            StringBuilder s = new StringBuilder(chosen.size() + " nodes selected");
            String by = ": ";
            for (String id : chosen) {
                if (g().node(id) != null) {   // it was just undone
                    s.append(by).append(new AlcNodeBox(g(), g().node(id)).title);
                    by = ", ";
                }
            }
            return s.toString();
        }
        AlcNodeBox b = new AlcNodeBox(g(), n);
        StringBuilder s = new StringBuilder(b.title);
        if (AlcNodes.isPin(n.type)) {
            s.append(", pinned");
        }
        if (n.preview) {
            s.append(", preview open");
        }
        for (AlcNodeBox.Row r : b.rows) {
            AlcGraph.Wire w = r.port == null || r.part == AlcNodeBox.Part.OUT || r.part == AlcNodeBox.Part.NEXT ? null : g().into(n.id, r.port);
            if (r.part == AlcNodeBox.Part.FILE) {
                s.append(n.drawing == null ? ". No drawing yet. Enter chooses an SVG file" : ". Drawing " + n.drawing.name + ", " + n.drawing.size());
            }
            if (r.section != null) {
                s.append(". ").append(r.label).append(n.open.contains(r.section) ? " open" : " folded away").append(r.end.length() > 0 ? ", " + r.end : "");
                continue;
            }
            if (r.setting == null && w == null) {
                continue;
            }
            s.append(". ").append(r.label);
            if (r.setting != null && r.second == null) {
                s.append(' ').append(r.setting.colour != null ? AlcGraph.hex(colour(n, r.setting)) : r.setting.choices != null ? g().choice(n, r.setting.key) : text(n, r.setting));
            }
            if (w != null) {
                s.append(", from ").append(new AlcNodeBox(g(), g().node(w.from)).title);
            }
        }
        return s.toString();
    }

    @Override
    public AccessibleContext getAccessibleContext() {
        if (accessibleContext == null) {
            accessibleContext = new AccessibleJComponent() {

                @Override
                public String getAccessibleName() {
                    return edit == null ? "Node canvas" : aloud();
                }

                @Override
                public AccessibleRole getAccessibleRole() {
                    return AccessibleRole.CANVAS;
                }
            };
        }
        return accessibleContext;
    }
}
