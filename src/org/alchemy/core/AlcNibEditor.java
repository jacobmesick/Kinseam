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
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.JToggleButton;
import javax.swing.SpinnerNumberModel;

/**
 * Kinseam: the nib editor of a Brush Lab Dots layer. Draw up to five shapes - points joined by
 * straight lines or curves - start from a circle or a polygon (or a star), make varied copies
 * with Randomize, and bring SVGs in or out. Every change goes straight into the layer.
 */
public final class AlcNibEditor extends JDialog {

    /** told of every change: the nib's new text ("" = round dots) */
    public interface Listener {

        void nibChanged(String nib);
    }

    private static final int BOX = 240, PAD = 30, HIT = 7;
    private final List<AlcNib.Shape> shapes = new ArrayList<AlcNib.Shape>();
    private final Listener listener;
    private int cur, sel = -1;
    private final Canvas canvas = new Canvas();
    private final JPanel slotBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 3, 0));
    private final JButton addSlot, removeSlot, randomize;
    private final JSpinner sides = new JSpinner(new SpinnerNumberModel(5, 3, 12, 1));
    private final JSlider depth = new JSlider(0, 90, 0), amount = new JSlider(0, 100, 40);
    private long seed = System.nanoTime();

    public AlcNibEditor(Window owner, String title, String nib, Listener listener) {
        super(owner, title, ModalityType.MODELESS);
        this.listener = listener;
        shapes.addAll(AlcNib.parse(nib));
        if (shapes.isEmpty()) {
            shapes.add(AlcNib.circle());
        }
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        JPanel root = new JPanel(new BorderLayout(8, 8));
        root.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        setContentPane(root);

        // top: the shapes 1-5
        JPanel top = new JPanel(new BorderLayout());
        top.add(slotBar, BorderLayout.WEST);
        JPanel slotButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 3, 0));
        addSlot = small("+ Shape", "Another shape (five at most): a circle to start from. Dots take the shapes in turn, or at random (Pick)", new Runnable() {

            public void run() {
                addSlot();
            }
        });
        removeSlot = small("Remove", "Take the shape shown away", new Runnable() {

            public void run() {
                removeSlot();
            }
        });
        slotButtons.add(addSlot);
        slotButtons.add(removeSlot);
        top.add(slotButtons, BorderLayout.EAST);
        root.add(top, BorderLayout.NORTH);

        // middle: the drawing
        root.add(canvas, BorderLayout.CENTER);

        // right: start from, randomize, files
        JPanel side = new JPanel();
        side.setLayout(new BoxLayout(side, BoxLayout.Y_AXIS));
        side.add(caption("Start from"));
        side.add(small("Circle", "Replace the shape shown with a circle (four smooth points)", new Runnable() {

            public void run() {
                replace(AlcNib.circle());
            }
        }));
        JPanel poly = row();
        poly.add(new JLabel("Sides"));
        sides.setToolTipText("How many sides (3-12)");
        poly.add(sides);
        side.add(poly);
        JPanel star = row();
        star.add(new JLabel("Star"));
        depth.setToolTipText("0: a polygon. Up: every other corner pulled in, a star");
        depth.setPreferredSize(new Dimension(110, depth.getPreferredSize().height));
        star.add(depth);
        side.add(star);
        side.add(small("Polygon", "Replace the shape shown with a polygon of these sides (a star with Star up)", new Runnable() {

            public void run() {
                makePolygon((Integer) sides.getValue(), depth.getValue() / 100f);
            }
        }));
        side.add(Box.createVerticalStrut(10));
        side.add(caption("Randomize"));
        JPanel am = row();
        am.add(new JLabel("Amount"));
        amount.setToolTipText("How far the copy's points move");
        amount.setPreferredSize(new Dimension(110, amount.getPreferredSize().height));
        am.add(amount);
        side.add(am);
        randomize = small("Randomize", "Add a copy of the shape shown with its points moved a little: a new shape for the dots to take turns with", new Runnable() {

            public void run() {
                randomize(amount.getValue() / 100f);
            }
        });
        side.add(randomize);
        side.add(Box.createVerticalStrut(10));
        side.add(caption("SVG"));
        side.add(small("Import SVG...", "Shapes from an SVG file (the first outline of each path, five at most), fitted to the box", new Runnable() {

            public void run() {
                importSvg();
            }
        }));
        side.add(small("Export SVG...", "Save the nib as an SVG file, one path per shape", new Runnable() {

            public void run() {
                exportSvg();
            }
        }));
        side.add(Box.createVerticalGlue());
        root.add(side, BorderLayout.EAST);

        // bottom: help and done
        JPanel bottom = new JPanel(new BorderLayout());
        JLabel help = new JLabel("<html><body style='width:330px'>Click to add a point after the selected one; drag from it to pull out a curve. "
                + "Drag a point or a handle to move it. Double-click a point: smooth or corner. Right-click or Delete: remove it. "
                + "The box is one dot's Size.</body></html>");
        help.setFont(help.getFont().deriveFont(11f));
        bottom.add(help, BorderLayout.CENTER);
        JPanel done = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        done.add(small("Round dots", "Go back to round dots (the drawn nib is dropped)", new Runnable() {

            public void run() {
                roundDots();
            }
        }));
        done.add(small("Done", "Close the editor (the nib is already in the layer)", new Runnable() {

            public void run() {
                dispose();
            }
        }));
        bottom.add(done, BorderLayout.EAST);
        root.add(bottom, BorderLayout.SOUTH);

        refreshSlots();
        pack();
        setLocationRelativeTo(owner);
    }

    // ------------------------------------------------------------ what the buttons do (also for tests)

    int slots() {
        return shapes.size();
    }

    int points() {
        return shape().pts.size();
    }

    int selected() {
        return sel;
    }

    AlcNib.Shape shape() {
        return shapes.get(cur);
    }

    String nib() {
        return AlcNib.write(shapes);
    }

    void makePolygon(int n, float star) {
        replace(AlcNib.polygon(n, star));
    }

    void addSlot() {
        if (shapes.size() >= AlcNib.MAX_SLOTS) {
            return;
        }
        shapes.add(AlcNib.circle());
        cur = shapes.size() - 1;
        sel = -1;
        changed(true);
    }

    void removeSlot() {
        if (shapes.size() <= 1) {
            return;
        }
        shapes.remove(cur);
        cur = Math.min(cur, shapes.size() - 1);
        sel = -1;
        changed(true);
    }

    void randomize(float amt) {
        if (shapes.size() >= AlcNib.MAX_SLOTS) {
            return;
        }
        shapes.add(AlcNib.randomized(shape(), amt, seed++));
        cur = shapes.size() - 1;
        sel = -1;
        changed(true);
    }

    void deleteSelected() {
        if (sel < 0 || shape().pts.size() <= 3) {
            return;
        }
        shape().pts.remove(sel);
        sel = Math.min(sel, shape().pts.size() - 1);
        changed(false);
    }

    void roundDots() {
        listener.nibChanged("");
        dispose();
    }

    private void replace(AlcNib.Shape s) {
        shapes.set(cur, s);
        sel = -1;
        changed(false);
    }

    /** a change: into the layer, and the shape buttons redrawn */
    private void changed(boolean slotsChanged) {
        if (slotsChanged) {
            refreshSlots();
        } else {
            slotBar.repaint();
        }
        canvas.repaint();
        listener.nibChanged(nib());
    }

    /** a click on the drawing at a point of the box (-0.5..0.5), as a person would (for tests) */
    void click(float x, float y, int count) {
        int px = canvas.px(x), py = canvas.py(y);
        canvas.dispatchEvent(new MouseEvent(canvas, MouseEvent.MOUSE_PRESSED, 0, MouseEvent.BUTTON1_DOWN_MASK, px, py, count, false, MouseEvent.BUTTON1));
        canvas.dispatchEvent(new MouseEvent(canvas, MouseEvent.MOUSE_RELEASED, 0, 0, px, py, count, false, MouseEvent.BUTTON1));
    }

    /** a drag on the drawing (for tests) */
    void drag(float x0, float y0, float x1, float y1) {
        canvas.dispatchEvent(new MouseEvent(canvas, MouseEvent.MOUSE_PRESSED, 0, MouseEvent.BUTTON1_DOWN_MASK, canvas.px(x0), canvas.py(y0), 1, false, MouseEvent.BUTTON1));
        canvas.dispatchEvent(new MouseEvent(canvas, MouseEvent.MOUSE_DRAGGED, 0, MouseEvent.BUTTON1_DOWN_MASK, canvas.px(x1), canvas.py(y1), 1, false, MouseEvent.BUTTON1));
        canvas.dispatchEvent(new MouseEvent(canvas, MouseEvent.MOUSE_RELEASED, 0, 0, canvas.px(x1), canvas.py(y1), 1, false, MouseEvent.BUTTON1));
    }

    private void importSvg() {
        if (!AlcFileChooser.ready()) {
            return;
        }
        JFileChooser fc = new AlcFileChooser.Plain(null);
        fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("SVG", "svg"));
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        List<AlcNib.Shape> in = AlcNib.importSvg(fc.getSelectedFile());
        if (in.isEmpty()) {
            AlcNote.warn(this, "No shapes found in " + fc.getSelectedFile().getName() + ": the nib needs closed paths (an SVG with filled shapes)");
            return;
        }
        shapes.clear();
        shapes.addAll(in);
        cur = 0;
        sel = -1;
        changed(true);
    }

    private void exportSvg() {
        if (!AlcFileChooser.ready()) {
            return;
        }
        JFileChooser fc = new AlcFileChooser.Plain(null);
        fc.setSelectedFile(new File("nib.svg"));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File f = fc.getSelectedFile();
        if (!f.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".svg")) {
            f = new File(f.getParentFile(), f.getName() + ".svg");
        }
        try {
            AlcNib.exportSvg(shapes, f);
        } catch (java.io.IOException ex) {
            AlcNote.problem(this, AlcProblem.text("Could not save the nib", f, ex, "Choose another folder").replace("\n", " "));
        }
    }

    // ------------------------------------------------------------ the shape buttons

    private void refreshSlots() {
        slotBar.removeAll();
        for (int i = 0; i < shapes.size(); i++) {
            final int k = i;
            JToggleButton b = new JToggleButton(String.valueOf(i + 1), new Thumb(k), k == cur);
            b.setToolTipText("Shape " + (i + 1));
            b.setFocusable(false);
            b.setMargin(new java.awt.Insets(2, 4, 2, 4));
            b.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    cur = k;
                    sel = -1;
                    refreshSlots();
                    canvas.repaint();
                }
            });
            slotBar.add(b);
        }
        AlcWhy.set(addSlot, shapes.size() < AlcNib.MAX_SLOTS, "A nib holds at most " + AlcNib.MAX_SLOTS + " shapes");
        AlcWhy.set(randomize, shapes.size() < AlcNib.MAX_SLOTS, "A nib holds at most " + AlcNib.MAX_SLOTS + " shapes: remove one first");
        AlcWhy.set(removeSlot, shapes.size() > 1, "A nib needs at least one shape");
        slotBar.revalidate();
        slotBar.repaint();
    }

    /** a small picture of a shape, for its button */
    private final class Thumb implements Icon {

        private final int k;

        Thumb(int k) {
            this.k = k;
        }

        public int getIconWidth() {
            return 20;
        }

        public int getIconHeight() {
            return 20;
        }

        public void paintIcon(java.awt.Component c, Graphics g0, int x, int y) {
            if (k >= shapes.size()) {
                return;
            }
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            AffineTransform t = new AffineTransform();
            t.translate(x + 10, y + 10);
            t.scale(18, 18);
            g.setColor(k == cur ? AlcTheme.accent() : AlcTheme.text());
            g.fill(t.createTransformedShape(AlcNib.path(shapes.get(k))));
            g.dispose();
        }
    }

    // ------------------------------------------------------------ the drawing

    private final class Canvas extends JComponent {

        /** what a drag moves: the point (0), its in handle (1) or out handle (2), or pulls a new point's curve (3) */
        private int dragWhat = -1;
        private boolean moved;

        Canvas() {
            setPreferredSize(new Dimension(BOX + 2 * PAD, BOX + 2 * PAD));
            setFocusable(true);
            MouseAdapter m = new MouseAdapter() {

                @Override
                public void mousePressed(MouseEvent e) {
                    requestFocusInWindow();
                    press(e);
                }

                @Override
                public void mouseDragged(MouseEvent e) {
                    drag(e);
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    if (moved) {
                        changed(false);
                    }
                    dragWhat = -1;
                    moved = false;
                }
            };
            addMouseListener(m);
            addMouseMotionListener(m);
            addKeyListener(new KeyAdapter() {

                @Override
                public void keyPressed(KeyEvent e) {
                    if (e.getKeyCode() == KeyEvent.VK_DELETE || e.getKeyCode() == KeyEvent.VK_BACK_SPACE) {
                        deleteSelected();
                    }
                }
            });
        }

        int px(float x) {
            return Math.round(ox() + (x + 0.5f) * BOX);
        }

        int py(float y) {
            return Math.round(oy() + (y + 0.5f) * BOX);
        }

        private int ox() {
            return (getWidth() - BOX) / 2;
        }

        private int oy() {
            return (getHeight() - BOX) / 2;
        }

        private float ux(int x) {
            return AlcNib.round(Math.max(-0.5f, Math.min(0.5f, (x - ox()) / (float) BOX - 0.5f)));
        }

        private float uy(int y) {
            return AlcNib.round(Math.max(-0.5f, Math.min(0.5f, (y - oy()) / (float) BOX - 0.5f)));
        }

        private boolean near(int x, int y, float ux, float uy) {
            return Math.abs(px(ux) - x) <= HIT && Math.abs(py(uy) - y) <= HIT;
        }

        private void press(MouseEvent e) {
            AlcNib.Shape s = shape();
            int x = e.getX(), y = e.getY();
            moved = false;
            // a handle of the selected point
            if (sel >= 0 && sel < s.pts.size() && s.pts.get(sel).smooth()) {
                AlcNib.Point p = s.pts.get(sel);
                if (near(x, y, p.ix, p.iy) && !near(x, y, p.x, p.y)) {
                    dragWhat = 1;
                    return;
                }
                if (near(x, y, p.ox, p.oy) && !near(x, y, p.x, p.y)) {
                    dragWhat = 2;
                    return;
                }
            }
            // a point
            for (int i = s.pts.size() - 1; i >= 0; i--) {
                AlcNib.Point p = s.pts.get(i);
                if (near(x, y, p.x, p.y)) {
                    sel = i;
                    if (javax.swing.SwingUtilities.isRightMouseButton(e)) {
                        deleteSelected();
                        return;
                    }
                    if (e.getClickCount() >= 2) {
                        AlcNib.toggleSmooth(s, i);
                        changed(false);
                        return;
                    }
                    dragWhat = 0;
                    repaint();
                    return;
                }
            }
            // empty space: a new point after the selected one
            if (javax.swing.SwingUtilities.isRightMouseButton(e) || s.pts.size() >= AlcNib.MAX_POINTS) {
                return;
            }
            int at = sel >= 0 ? sel + 1 : s.pts.size();
            s.pts.add(at, new AlcNib.Point(ux(x), uy(y)));
            sel = at;
            dragWhat = 3;
            changed(false);
        }

        private void drag(MouseEvent e) {
            if (dragWhat < 0 || sel < 0 || sel >= shape().pts.size()) {
                return;
            }
            AlcNib.Point p = shape().pts.get(sel);
            float x = ux(e.getX()), y = uy(e.getY());
            if (dragWhat == 0) {
                p.moveBy(x - p.x, y - p.y);
            } else if (dragWhat == 1 || dragWhat == 2) {
                // the other handle mirrors it (hold Alt to move one alone)
                boolean alone = e.isAltDown();
                if (dragWhat == 1) {
                    p.ix = x;
                    p.iy = y;
                    if (!alone) {
                        p.ox = AlcNib.round(2 * p.x - x);
                        p.oy = AlcNib.round(2 * p.y - y);
                    }
                } else {
                    p.ox = x;
                    p.oy = y;
                    if (!alone) {
                        p.ix = AlcNib.round(2 * p.x - x);
                        p.iy = AlcNib.round(2 * p.y - y);
                    }
                }
            } else if (dragWhat == 3) {
                p.ox = x;
                p.oy = y;
                p.ix = AlcNib.round(2 * p.x - x);
                p.iy = AlcNib.round(2 * p.y - y);
            }
            moved = true;
            repaint();
            slotBar.repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(0x0F1613));
            g.fillRect(0, 0, getWidth(), getHeight());
            int x0 = ox(), y0 = oy();
            // the grid and the box (one dot's Size)
            g.setColor(new Color(255, 255, 255, 18));
            for (int i = 1; i < 8; i++) {
                g.drawLine(x0 + i * BOX / 8, y0, x0 + i * BOX / 8, y0 + BOX);
                g.drawLine(x0, y0 + i * BOX / 8, x0 + BOX, y0 + i * BOX / 8);
            }
            g.setColor(new Color(255, 255, 255, 60));
            g.drawRect(x0, y0, BOX, BOX);
            g.drawLine(x0 + BOX / 2 - 5, y0 + BOX / 2, x0 + BOX / 2 + 5, y0 + BOX / 2);
            g.drawLine(x0 + BOX / 2, y0 + BOX / 2 - 5, x0 + BOX / 2, y0 + BOX / 2 + 5);
            // the stroke runs left to right through the middle
            g.setFont(g.getFont().deriveFont(10f));
            g.drawString("stroke ->", x0 + BOX - 52, y0 + BOX / 2 - 6);
            AffineTransform t = new AffineTransform();
            t.translate(x0 + BOX / 2f, y0 + BOX / 2f);
            t.scale(BOX, BOX);
            // the other shapes, faint
            g.setStroke(new BasicStroke(1f));
            for (int i = 0; i < shapes.size(); i++) {
                if (i != cur) {
                    g.setColor(new Color(255, 255, 255, 30));
                    g.draw(t.createTransformedShape(AlcNib.path(shapes.get(i))));
                }
            }
            AlcNib.Shape s = shape();
            java.awt.Shape p = t.createTransformedShape(AlcNib.path(s));
            Color acc = AlcTheme.accent();
            g.setColor(new Color(acc.getRed(), acc.getGreen(), acc.getBlue(), 70));
            g.fill(p);
            g.setColor(acc);
            g.setStroke(new BasicStroke(1.5f));
            g.draw(p);
            // points: squares are corners, circles smooth; the selected one shows its handles
            for (int i = 0; i < s.pts.size(); i++) {
                AlcNib.Point q = s.pts.get(i);
                int qx = px(q.x), qy = py(q.y);
                if (i == sel && q.smooth()) {
                    g.setColor(new Color(255, 255, 255, 140));
                    g.drawLine(px(q.ix), py(q.iy), px(q.ox), py(q.oy));
                    g.fillOval(px(q.ix) - 3, py(q.iy) - 3, 7, 7);
                    g.fillOval(px(q.ox) - 3, py(q.oy) - 3, 7, 7);
                }
                g.setColor(i == sel ? Color.WHITE : new Color(0x0F1613));
                if (q.smooth()) {
                    g.fillOval(qx - 4, qy - 4, 9, 9);
                } else {
                    g.fillRect(qx - 4, qy - 4, 9, 9);
                }
                g.setColor(i == sel ? acc : Color.WHITE);
                if (q.smooth()) {
                    g.drawOval(qx - 4, qy - 4, 8, 8);
                } else {
                    g.drawRect(qx - 4, qy - 4, 8, 8);
                }
            }
            g.dispose();
        }
    }

    // ------------------------------------------------------------ small parts

    private static JButton small(String text, String tip, final Runnable r) {
        JButton b = new JButton(text);
        b.setToolTipText(tip);
        b.setAlignmentX(LEFT_ALIGNMENT);
        b.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                r.run();
            }
        });
        return b;
    }

    private static JLabel caption(String text) {
        JLabel l = new JLabel(text.toUpperCase(java.util.Locale.ROOT));
        l.setFont(l.getFont().deriveFont(java.awt.Font.BOLD, 10.5f));
        l.setForeground(AlcTheme.accent());
        l.setAlignmentX(LEFT_ALIGNMENT);
        l.setBorder(BorderFactory.createEmptyBorder(2, 0, 3, 0));
        return l;
    }

    private static JPanel row() {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        p.setAlignmentX(LEFT_ALIGNMENT);
        return p;
    }
}
