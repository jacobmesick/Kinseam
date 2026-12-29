/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Brush Lab
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JTextField;
import javax.swing.JSpinner;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;

/**
 * The Brush Lab window: make and change recipes for the Brush Lab brush. Every change is
 * used by the next stroke at once (try it on the canvas with the window open); Save keeps it
 * in the Brushes folder.
 */
public final class AlcBrushLabWindow extends JDialog {

    private static AlcBrushLabWindow window;
    private static final int STEPS = 1000;

    private AlcRecipe w;
    private boolean dirty, quiet;
    private final JComboBox recipeBox = new JComboBox();
    private final DefaultListModel items = new DefaultListModel();
    private final JList itemList = new JList(items);
    private final JPanel settings = new JPanel(new GridBagLayout());
    private final Map<String, JSlider> sliders = new HashMap<String, JSlider>();
    private final Map<String, JButton> wireButtons = new HashMap<String, JButton>();
    private JComboBox typeBox;
    private JButton addLayer, removeLayer, duplicateLayer, moveUp, moveDown;
    /** the variation being changed ("" for the base), its list, the pins row and the gold dots */
    private String variation = "";
    private final JComboBox variationBox = new JComboBox();
    private final JPanel pinsRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
    private final java.util.Set<String> dots = new java.util.HashSet<String>();
    private final JLabel variationLabel = new JLabel("Variation");
    /** the middle of the window: a slider brush's layers and settings, or a node brush's nodes */
    private final java.awt.CardLayout kinds = new java.awt.CardLayout();
    private final JPanel kind = new JPanel(kinds);
    private AlcNodeView nodeView;
    private final javax.swing.JPopupMenu moreMenu = new javax.swing.JPopupMenu();
    private JLabel hint;
    private final Map<String, JLabel> dotLabels = new HashMap<String, JLabel>();
    private String layerPrefix = "";
    static final String NEW_VARIATION = "New variation...", RENAME_VARIATION = "Rename variation...", DELETE_VARIATION = "Delete variation";

    static boolean isOpen() {
        return window != null && window.isVisible();
    }

    /** Open (or bring forward) the window, on the brush's current recipe */
    public static void open() {
        if (window == null) {
            window = new AlcBrushLabWindow(Alchemy.window);
        }
        window.showRecipeView();
        window.setVisible(true);
        window.toFront();
    }

    /**
     * Edit a brush: Brush Lab opens on its recipe, any other brush on its own settings, with
     * music wires and Save as preset.
     */
    public static void openFor(AlcModule m) {
        if (m == null || AlcBrushEntries.LAB.equals(m.getName())) {
            open();
            return;
        }
        if (window == null) {
            window = new AlcBrushLabWindow(Alchemy.window);
        }
        window.brushView.show(m);
        window.showView(BRUSH);
        window.setVisible(true);
        window.toFront();
    }

    /** The open window, or null */
    static AlcBrushLabWindow shown() {
        return window != null && window.isVisible() ? window : null;
    }

    static final String RECIPE = "recipe", BRUSH = "brush";
    private final java.awt.CardLayout cards = new java.awt.CardLayout();
    private final JPanel views = new JPanel(cards);
    private final AlcBrushEditView brushView;
    private String view = RECIPE;

    /** "recipe" or "brush" */
    String view() {
        return view;
    }

    AlcBrushEditView brushView() {
        return brushView;
    }

    private void showView(String v) {
        view = v;
        cards.show(views, v);
        title();
    }

    /** Show the recipe view, on the brush's current recipe (loaded first if the window has none) */
    void showRecipeView() {
        if (w == null || !w.name.equals(AlcRecipes.current())) {
            load(AlcRecipes.current());
        }
        showView(RECIPE);
    }

    /** Start a new recipe of the artist's (the recipe view's New...) */
    void newRecipe() {
        showRecipeView();
        final JTextField name = new JTextField("My Brush", 24);
        javax.swing.JRadioButton plain = new javax.swing.JRadioButton(SLIDERS), nodes = new javax.swing.JRadioButton(NODES);
        javax.swing.ButtonGroup g = new javax.swing.ButtonGroup();
        g.add(plain);
        g.add(nodes);
        (w != null && w.graph != null ? nodes : plain).setSelected(true);
        JLabel l1 = new JLabel("Up to four layers and a list of settings"), l2 = new JLabel("Nodes and wires: anything can drive anything");
        JPanel p = new JPanel();
        p.setLayout(new javax.swing.BoxLayout(p, javax.swing.BoxLayout.Y_AXIS));
        JLabel ask = new JLabel("Name for the new brush");
        ask.setLabelFor(name);
        l1.setBorder(BorderFactory.createEmptyBorder(0, 24, 4, 0));
        l2.setBorder(BorderFactory.createEmptyBorder(0, 24, 4, 0));
        for (javax.swing.JComponent c : new javax.swing.JComponent[]{ask, name, new JLabel(" "), plain, l1, nodes, l2}) {
            c.setAlignmentX(0);
            p.add(c);
        }
        name.selectAll();
        String[] say = {"Create brush", "Cancel"};
        JOptionPane box = new JOptionPane(p, JOptionPane.PLAIN_MESSAGE, JOptionPane.DEFAULT_OPTION, null, say, say[0]);
        javax.swing.JDialog d = box.createDialog(this, "New brush");
        d.addWindowListener(new java.awt.event.WindowAdapter() {

            @Override
            public void windowOpened(java.awt.event.WindowEvent e) {
                name.requestFocusInWindow();
            }
        });
        d.setVisible(true);
        d.dispose();
        if (say[0].equals(box.getValue()) && name.getText().trim().length() > 0) {
            create(AlcRecipes.safe(name.getText().trim()), nodes.isSelected());
        }
    }

    static final String SLIDERS = "Sliders", NODES = "Nodes";

    /** Make a new brush of either kind, save it and draw with it */
    void create(String n, boolean nodes) {
        if (n != null) {
            AlcRecipe r = nodes ? AlcRecipe.ofGraph(n, AlcGraph.read(AlcGraphBrushes.START)) : new AlcRecipe();
            r.name = n;
            if (saveAs(r) && Alchemy.plugins != null) {
                AlcBrushEntries.Entry e = AlcBrushEntries.find(n);
                if (e != null && e.isRecipe()) {
                    AlcBrushEntries.select(e);   // the new brush is the one in use
                }
            }
        }
    }

    /** A window of its own, not shown (tests) */
    // ---------------------------------------------------------------- Kinseam brush cost: the Weight strip

    /** tests: the brush to measure with, and a count of measurements */
    static AlcModule costModule;
    static int[] costProbes;
    private JLabel weightHead, weightWhyLabel;
    private String weightWhyText = "";
    private javax.swing.Timer weighTimer;
    private int weighing;   // which measurement is current (a newer edit makes older answers stale)

    private JPanel weightStrip() {
        weightHead = new JLabel(" ");
        weightHead.setFont(weightHead.getFont().deriveFont(java.awt.Font.BOLD, 12f));
        weightHead.setToolTipText("<html>What this brush costs to draw on this computer, measured with a test stroke in a private copy.<br>"
                + "A stroke that stops moving is cached and costs almost nothing; one that keeps moving is drawn every frame.</html>");
        weightWhyLabel = new JLabel(" ");
        weightWhyLabel.setFont(weightWhyLabel.getFont().deriveFont(11f));
        weightWhyLabel.setVerticalAlignment(javax.swing.SwingConstants.TOP);
        JPanel p = new JPanel(new BorderLayout(2, 2));
        p.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createTitledBorder("Weight"),
                BorderFactory.createEmptyBorder(0, 4, 2, 4)));
        p.add(weightHead, BorderLayout.NORTH);
        p.add(weightWhyLabel, BorderLayout.CENTER);
        weighTimer = new javax.swing.Timer(500, new java.awt.event.ActionListener() {

            public void actionPerformed(java.awt.event.ActionEvent e) {
                weighNow();
            }
        });
        weighTimer.setRepeats(false);
        return p;
    }

    /** measure again once the edits stop for half a second */
    void weighSoon() {
        if (weightHead == null || w == null) {
            return;
        }
        weighing++;
        weightHead.setForeground(java.awt.Color.GRAY);
        weightHead.setText("Measuring...");
        weighTimer.restart();
    }

    private void weighNow() {
        AlcModule lab = costModule != null ? costModule
                : Alchemy.plugins == null ? null : AlcBrushEntries.lab(Alchemy.plugins.creates);
        if (w == null || !isDisplayable() && costModule == null) {
            return;
        }
        final int mine = weighing;
        if (costProbes != null) {
            costProbes[0]++;
        }
        AlcCostProbe.probeRecipe(lab, w.copy(), new AlcCostProbe.Done() {

            public void done(AlcCostProbe.Result r) {
                if (mine == weighing) {
                    showWeight(r);
                }
            }
        });
    }

    private void showWeight(AlcCostProbe.Result r) {
        java.awt.Color c = AlcBrushCosts.colour(r.level());
        weightHead.setForeground(c == null ? java.awt.Color.GRAY : c.darker());
        weightHead.setText(r.summary());
        if (nodes() != null) {
            nodes().canvas.notes(AlcGraphCost.notes(r.nodes));
        }
        StringBuilder b = new StringBuilder();
        StringBuilder plain = new StringBuilder();
        int n = 0;
        for (AlcCostProbe.Part p : r.causes) {
            if (n++ == 5) {
                break;
            }
            String share = p.moving ? "" : p.flow ? (p.ms > 0 ? String.format(java.util.Locale.ROOT, " (%.2f ms a frame)", p.ms) : "")
                    : " (" + Math.round(p.share * 100) + "%)";
            b.append("&bull; ").append(esc(p.what)).append(share).append(" &mdash; <i>").append(esc(p.fix)).append("</i><br>");
            plain.append(p.what).append(share).append(" - ").append(p.fix).append('\n');
        }
        weightWhyText = plain.toString();
        weightWhyLabel.setText(b.length() == 0 ? " " : "<html>" + b + "</html>");
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    String weightText() {
        return weightHead == null ? "" : weightHead.getText();
    }

    String weightWhy() {
        return weightWhyText;
    }

    static AlcBrushLabWindow forTest() {
        return new AlcBrushLabWindow(null);
    }

    private AlcBrushLabWindow(Frame owner) {
        super(owner, "Brush Lab", false);
        // top: the recipe and what to do with it
        JPanel top = new JPanel(new AlcWrapLayout(FlowLayout.LEFT, 4, 2));   // wraps in a narrow window
        topBar = top;
        AlcWrapLayout.follow(top);
        top.add(new JLabel("Brush"));
        recipeBox.setToolTipText("The Brush Lab brush you are changing (it is also the one you draw with)");
        recipeBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                Object o = recipeBox.getSelectedItem();
                if (!quiet && o != null && (w == null || !o.toString().equals(w.name))) {
                    if (dirty && isShowing() && JOptionPane.showConfirmDialog(AlcBrushLabWindow.this,
                            "Leave " + w.name + " without saving your changes?", "Brush Lab", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) {
                        fillRecipes();
                        return;
                    }
                    load(o.toString());
                }
            }
        });
        top.add(recipeBox);
        top.add(variationLabel);
        variationBox.setToolTipText("Change the base brush, or one of its variations: a variation keeps only what it changes "
                + "(gold dots), so changes to the base reach every variation. Switch them on the toolbar, a MIDI pad, a Scene or a Song");
        variationBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                Object o = variationBox.getSelectedItem();
                if (quiet || o == null || w == null) {
                    return;
                }
                String sel = o.toString();
                if (NEW_VARIATION.equals(sel)) {
                    String n = askVariation("Name for the new variation (it starts as what you see now)", "Variation " + (w.variations.size() + 1));
                    if (n != null) {
                        newVariation(n);
                    }
                } else if (RENAME_VARIATION.equals(sel)) {
                    if (variation.length() == 0) {
                        message("Choose a variation to rename (Base keeps its name).");
                    } else {
                        String n = askVariation("New name for " + variation, variation);
                        if (n != null) {
                            renameVariation(n);
                        }
                    }
                } else if (DELETE_VARIATION.equals(sel)) {
                    if (variation.length() == 0) {
                        message("Choose a variation to delete (Base is the brush itself).");
                    } else if (JOptionPane.showConfirmDialog(AlcBrushLabWindow.this, "Delete the variation " + variation + "?", "Brush Lab",
                            JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                        deleteVariation();
                    }
                } else if (!sel.equals(variation.length() == 0 ? "Base" : variation)) {
                    if (dirty && isShowing() && JOptionPane.showConfirmDialog(AlcBrushLabWindow.this,
                            "Leave " + (variation.length() == 0 ? "Base" : variation) + " without saving your changes?", "Brush Lab",
                            JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) {
                        fillVariations();
                        return;
                    }
                    chooseVariation(sel);
                }
                fillVariations();
            }
        });
        top.add(variationBox);
        top.add(button("New...", "Start a new brush from a plain ribbon: it joins the brush list", new Runnable() {

            public void run() {
                newRecipe();
            }
        }));
        convert = button("Convert to Nodes", CONVERT, new Runnable() {

            public void run() {
                convertToNodes();
            }
        });
        top.add(convert);
        final JButton moreButton = new JButton("More");
        moreMenu.add(item("Duplicate...", "Save a copy of this brush under a new name", new Runnable() {

            public void run() {
                String n = ask("Name for the copy", w.name + " copy");
                if (n != null) {
                    saveAs(named(n));
                }
            }
        }));
        moreMenu.add(item("Rename...", "Give this brush a new name", new Runnable() {

            public void run() {
                String old = w.name;
                String n = ask("New name", old);
                if (n != null && !n.equals(old)) {
                    AlcRecipe renamed = named(n);
                    if (saveAs(renamed)) {
                        AlcBrushList.renamedBrush(old, renamed.name, AlcRecipes.variationNames(renamed.name));
                        AlcRecipes.delete(old);
                    }
                }
            }
        }));
        moreMenu.add(item("Delete", "Delete this brush from the Brushes folder (a built-in you changed goes back to how it came)", new Runnable() {

            public void run() {
                if (AlcRecipes.isBuiltIn(w.name)) {
                    message("The built-in Brush Lab brushes can't be deleted. Change one and Save to keep your version.");
                    return;
                }
                if (JOptionPane.showConfirmDialog(AlcBrushLabWindow.this, "Delete " + w.name + "?", "Brush Lab",
                        JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                    String n = w.name;
                    AlcRecipes.delete(n);
                    load(AlcRecipes.hasBuiltIn(n) ? n : AlcRecipes.names().get(0));
                }
            }
        }));
        moreMenu.addSeparator();
        moreMenu.add(item("Update picture", "Draw this brush's picture for the brush list again, in your colours and palette as they are now, and one for each of its variations "
                + "(from the brush as saved). A brush gets one the first time it's saved; after that, only when you ask", new Runnable() {

            public void run() {
                updatePicture();
            }
        }));
        moreButton.setToolTipText("Copy, rename or delete this brush, draw its picture again, and what the window shows");
        moreButton.setIcon(new Down());
        moreButton.setHorizontalTextPosition(javax.swing.SwingConstants.LEFT);
        moreButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                moreMenu.show(moreButton, 0, moreButton.getHeight());
            }
        });
        top.add(moreButton);
        save = button("Save", "Keep the changes in the Brushes folder (a changed built-in keeps your version)", new Runnable() {

            public void run() {
                save();
            }
        });
        plain = new java.awt.Color[]{save.getBackground(), save.getForeground()};
        save.setFont(save.getFont().deriveFont(java.awt.Font.BOLD));
        top.add(save);

        // left: the path and the layers
        itemList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        itemList.addListSelectionListener(new ListSelectionListener() {

            public void valueChanged(ListSelectionEvent e) {
                if (!e.getValueIsAdjusting() && !quiet) {
                    showItem();
                }
            }
        });
        // a light bulb on each layer row: click it to switch the layer off or on (saved with the brush)
        itemList.setCellRenderer(new javax.swing.DefaultListCellRenderer() {

            @Override
            public Component getListCellRendererComponent(JList list, Object value, int index, boolean sel, boolean focus) {
                JLabel c = (JLabel) super.getListCellRendererComponent(list, value, index, sel, focus);
                int li = w == null ? -1 : layerAt(index);
                if (li >= 0) {
                    boolean on = w.layers[li].on;
                    c.setIcon(new Bulb(on));
                    c.setIconTextGap(4);
                    if (!on && !sel) {
                        c.setForeground(AlcTheme.textDim());
                    }
                    c.setToolTipText(on ? "Click the bulb to switch this layer off" : "This layer is off: click the bulb to switch it on");
                } else {
                    c.setIcon(null);
                    c.setToolTipText(null);
                }
                return c;
            }
        });
        itemList.addMouseListener(new java.awt.event.MouseAdapter() {

            @Override
            public void mousePressed(java.awt.event.MouseEvent e) {
                int row = itemList.locationToIndex(e.getPoint());
                java.awt.Rectangle b = row < 0 ? null : itemList.getCellBounds(row, row);
                if (b != null && b.contains(e.getPoint()) && e.getX() - b.x < BULB + 6 && layerAt(row) >= 0) {
                    toggleLayer(layerAt(row));
                }
            }
        });
        JScrollPane itemScroll = new JScrollPane(itemList);
        itemScroll.setPreferredSize(new Dimension(150, 200));
        addLayer = button("Add layer", "Another layer of marks on the same stroke (four at most)", new Runnable() {

            public void run() {
                addLayer();
            }
        });
        removeLayer = button("Remove layer", "Take the selected layer away", new Runnable() {

            public void run() {
                int i = layerAt(itemList.getSelectedIndex());
                if (i >= 0) {
                    w.removeLayer(i);
                    changed();
                    fillItems(rowOf(Math.min(i, w.layers.length - 1)));
                }
            }
        });
        duplicateLayer = button("Duplicate layer", "Copy the selected layer, its settings and wires, just above it", new Runnable() {

            public void run() {
                int i = layerAt(itemList.getSelectedIndex());
                if (i >= 0 && w.duplicateLayer(i) != null) {
                    changed();
                    fillItems(rowOf(i + 1));
                }
            }
        });
        moveUp = button("Move up", "Move the selected layer up the stack: drawn later, over the layers below it", new Runnable() {

            public void run() {
                moveSelected(1);
            }
        });
        moveDown = button("Move down", "Move the selected layer down the stack: drawn earlier, under the layers above it", new Runnable() {

            public void run() {
                moveSelected(-1);
            }
        });
        JPanel left = new JPanel(new BorderLayout(0, 4));
        left.add(itemScroll, BorderLayout.CENTER);
        JPanel lb = new JPanel(new java.awt.GridLayout(0, 1, 0, 2));
        lb.add(addLayer);
        lb.add(duplicateLayer);
        JPanel ud = new JPanel(new java.awt.GridLayout(1, 2, 2, 0));
        ud.add(moveUp);
        ud.add(moveDown);
        lb.add(ud);
        lb.add(removeLayer);
        left.add(lb, BorderLayout.SOUTH);

        JScrollPane right = new JScrollPane(settings);
        right.setPreferredSize(new Dimension(640, 420));
        right.getVerticalScrollBar().setUnitIncrement(16);

        hint = new JLabel("Changes are used by your next stroke: draw on the canvas with this window open. Wires: Ink is decided as you draw; Live keeps moving with the music.");
        hint.setFont(hint.getFont().deriveFont(11f));

        JPanel root = new JPanel(new BorderLayout(6, 6));
        root.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
        JPanel north = new JPanel(new BorderLayout());
        north.add(top, BorderLayout.NORTH);
        north.add(pinsRow, BorderLayout.SOUTH);
        root.add(north, BorderLayout.NORTH);
        JPanel sliderSide = new JPanel(new BorderLayout(6, 6));
        sliderSide.add(left, BorderLayout.WEST);
        sliderSide.add(right, BorderLayout.CENTER);
        kind.add(sliderSide, SLIDERS);
        root.add(kind, BorderLayout.CENTER);
        JPanel south = new JPanel(new BorderLayout(2, 2));
        south.add(weightStrip(), BorderLayout.CENTER);
        south.add(hint, BorderLayout.SOUTH);
        root.add(south, BorderLayout.SOUTH);
        brushView = new AlcBrushEditView(this);
        views.add(root, RECIPE);
        views.add(brushView, BRUSH);
        setContentPane(views);
        pack();
        setLocationRelativeTo(owner);
        AlcRecipes.addListener(new Runnable() {

            public void run() {
                if (javax.swing.SwingUtilities.isEventDispatchThread() && !quiet) {
                    AlcRecipe saved = w == null || dirty ? null : AlcRecipes.get(w.name);
                    if (saved != null && variation.length() > 0) {
                        saved = saved.resolve(variation);
                    }
                    if (saved != null && (saved.graph != null || w.graph != null) && (variation.length() == 0 ? !saved.write().equals(w.write())
                            : !AlcRecipe.sameLayers(saved, w) || !AlcRecipe.diff(saved, w).isEmpty())) {
                        load(w.name);   // Claude saved over it
                    }
                    if (w != null && !dirty && !w.name.equals(AlcRecipes.current())) {
                        load(AlcRecipes.current());   // the brush's Recipe list moved: follow it
                    } else if (w != null && !dirty && !variation.equals(AlcRecipes.variation())) {
                        chooseVariation(AlcRecipes.variation());   // the toolbar (or a Scene) switched variation: follow it
                    } else {
                        fillRecipes();
                    }
                }
            }
        });
    }

    JButton button(String text, String tip, final Runnable r) {
        JButton b = new JButton(text);
        b.setToolTipText(tip);
        b.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                r.run();
            }
        });
        return b;
    }

    private String ask(String what, String start) {
        Object o = JOptionPane.showInputDialog(this, what, "Brush Lab", JOptionPane.PLAIN_MESSAGE, null, null, start);
        String s = o == null ? null : o.toString().trim();
        return s == null || s.length() == 0 ? null : AlcRecipes.safe(s);
    }

    /** a note in the Lab: no box to click away while drawing (a failed save is a problem, the rest warnings) */
    private void message(String m) {
        AlcNote.show(this, m.startsWith("Couldn't") ? AlcNote.Kind.PROBLEM : AlcNote.Kind.WARNING, m);
    }

    /** The brush as it is now, under another name: its pins where they stand */
    private AlcRecipe named(String n) {
        AlcRecipe r = w.copy();
        r.name = n;
        if (r.graph != null) {
            w.pinsNow().keepIn(r.graph);
        }
        return r;
    }

    private JButton convert;
    private static final String CONVERT = "Make a copy of this brush out of nodes, that draws the same and that you can take apart and wire up. This brush stays; nodes can't be turned back into sliders";

    /** Convert to Nodes, for the checks: null if it can be clicked, or why it can't */
    String convertWhy() {
        return !convert.isVisible() ? "hidden" : AlcWhy.reason(convert);
    }

    /** What to ask before a brush takes the place of the one of its name */
    static String replaceQuestion(AlcRecipe r) {
        AlcRecipe was = AlcRecipes.get(r.name);
        if (was == null || (was.graph != null) == (r.graph != null)) {
            return "There is already a brush called " + r.name + ". Replace it?";
        }
        return "There is a " + (was.graph != null ? "node" : "slider") + " brush called " + r.name + ". Replace it?";
    }

    private boolean saveAs(AlcRecipe r) {
        if (AlcRecipes.names().contains(r.name) && isShowing() && JOptionPane.showConfirmDialog(this,
                replaceQuestion(r), "Brush Lab", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) {
            return false;
        }
        try {
            AlcRecipes.save(r);
        } catch (java.io.IOException ex) {
            message("Couldn't save: " + ex.getMessage());
            return false;
        }
        load(r.name);
        return true;
    }

    // ---------------------------------------------------------------- state

    AlcRecipe working() {
        return w;
    }

    /** Edit this recipe: it becomes the brush's recipe */
    void load(String name) {
        AlcRecipe r = AlcRecipes.get(name);
        if (r == null) {
            return;
        }
        quiet = true;
        try {
            AlcRecipes.setCurrent(name);
            variation = AlcRecipes.variation();
            closeNib();
            w = variation.length() == 0 ? r : r.resolve(variation);
            dirty = false;
            AlcRecipes.setWorking(w);
        } finally {
            quiet = false;
        }
        showKind();
        fillRecipes();
        fillVariations();
        fillItems(FIRST_LAYER_ROW);
        title();
        weighSoon();
    }

    /** the arrow of a button that opens a menu */
    private static final class Down implements javax.swing.Icon {

        public int getIconWidth() {
            return 8;
        }

        public int getIconHeight() {
            return 5;
        }

        public void paintIcon(Component c, java.awt.Graphics g, int x, int y) {
            g.setColor(c.getForeground());
            g.fillPolygon(new int[]{x, x + 8, x + 4}, new int[]{y, y, y + 5}, 3);
        }
    }

    private static javax.swing.JMenuItem item(String text, String tip, final Runnable r) {
        javax.swing.JMenuItem i = new javax.swing.JMenuItem(text);
        i.setToolTipText(tip);
        i.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                r.run();
            }
        });
        return i;
    }

    // ---------------------------------------------------------------- brushes made of nodes

    /** The nodes, or null for a slider brush */
    AlcNodeView nodes() {
        return w != null && w.graph != null ? nodeView : null;
    }

    /** Where things are on the screen, for the live tests: buttons by their words, and the node view's parts */
    Map<String, Object> where() {
        Map<String, Object> m = new java.util.LinkedHashMap<String, Object>(), b = new java.util.LinkedHashMap<String, Object>();
        for (java.awt.Window o : getOwnedWindows()) {
            if (o.isShowing()) {
                buttons(o, b);
            }
        }
        buttons(this, b);
        m.put("buttons", b);
        if (nodes() != null && nodeView.isShowing()) {
            nodeView.where(m);
        }
        return m;
    }

    static List<Object> onScreen(Component c, java.awt.Point p) {
        java.awt.Point q = new java.awt.Point(p);
        javax.swing.SwingUtilities.convertPointToScreen(q, c);
        return new ArrayList<Object>(java.util.Arrays.<Object>asList(q.x, q.y));
    }

    private static void buttons(java.awt.Container c, Map<String, Object> to) {
        for (Component k : c.getComponents()) {
            if (k instanceof javax.swing.AbstractButton && k.isShowing() && ((javax.swing.AbstractButton) k).getText() != null
                    && !to.containsKey(((javax.swing.AbstractButton) k).getText())) {
                to.put(((javax.swing.AbstractButton) k).getText(), onScreen(k, new java.awt.Point(Math.min(20, k.getWidth() / 2), k.getHeight() / 2)));
            } else if (k instanceof java.awt.Container) {
                buttons((java.awt.Container) k, to);
            }
        }
    }

    /** Sliders or nodes, whichever this brush is made with */
    /** Convert to Nodes is for slider brushes, whole ones, that nodes can draw: or it says why not */
    private void refreshConvert() {
        convert.setVisible(canConvert());
        if (canConvert()) {
            String why = variation.length() > 0 ? "Choose Base first: it converts the brush, and its variations with it" : AlcGraphConvert.why(w);
            AlcWhy.set(convert, why.length() == 0, why);
        }
    }

    /** a slider brush is open (none is while one of Kinseam's other brushes is edited) */
    boolean canConvert() {
        return w != null && w.graph == null;
    }

    /** a node brush that draws the same, beside this one, which stays as it is saved */
    void convertToNodes() {
        if (w.graph != null || variation.length() > 0) {
            return;
        }
        String why = AlcGraphConvert.why(w);
        if (why.length() > 0) {
            message("Couldn't convert " + w.name + ". " + why);
            return;
        }
        String old = w.name;
        AlcGraphConvert.Result r = AlcGraphConvert.convert(w, AlcGraphConvert.nameFor(old, AlcRecipes.names()));
        if (saveAs(r.recipe)) {
            AlcNote.show(this, r.left.isEmpty() ? AlcNote.Kind.INFO : AlcNote.Kind.WARNING, "Made " + r.recipe.name + ". " + old + " is still there, as it was saved."
                    + (r.left.isEmpty() ? "" : " Left behind, because they change which parts or wires there are: " + r.left.toString().replaceAll("[\\[\\]]", "") + "."));
        }
    }

    private void showKind() {
        boolean nodes = w.graph != null;
        if (nodes) {
            if (nodeView == null) {
                nodeView = new AlcNodeView();
                nodeView.picture.of(new AlcNodePicture.Of() {

                    public AlcRecipe brush() {
                        return w;
                    }

                    public String variation() {
                        return variation;
                    }

                    public void update() {
                        updatePicture();
                    }
                });
                int at = topBar.getComponentZOrder(convert);
                topBar.add(nodeView.tidy, at);
                topBar.add(nodeView.redo, at);
                topBar.add(nodeView.undo, at);
                topBar.add(nodeView.add, 0);
                kind.add(nodeView, NODES);
            }
            final AlcRecipe r = w;
            nodeView.open(r.name, variation, r.graph, variation.length() == 0 ? null : base().graph, new Runnable() {

                public void run() {
                    if (w == r) {
                        nodesChanged();
                    }
                }
            });
            weighed = nodeView.canvas.edit().looks();
        } else if (nodeView != null) {
            nodeView.shut();
        }
        if (nodeView != null) {   // a slider brush has no undo of its own
            nodeView.undo.setVisible(nodes);
            nodeView.redo.setVisible(nodes);
            nodeView.tidy.setVisible(nodes);
            nodeView.add.setVisible(nodes);
        }
        pinsRow.setVisible(!nodes);
        hint.setVisible(!nodes);
        kinds.show(kind, nodes ? NODES : SLIDERS);
        if (nodes && isShowing()) {
            roomForNodes();
        }
    }

    private int weighed;

    private void nodesChanged() {
        dirty = true;
        quiet = true;
        try {
            AlcRecipes.setWorking(w);
        } finally {
            quiet = false;
        }
        title();
        int looks = nodeView.canvas.edit().looks();
        if (looks != weighed) {
            weighed = looks;
            weighSoon();
        }
    }

    /** nodes want more room than sliders: grow a small window once, inside its screen */
    private void roomForNodes() {
        if (getWidth() >= 1000 && getHeight() >= 600 || getGraphicsConfiguration() == null) {
            return;
        }
        java.awt.Rectangle s = getGraphicsConfiguration().getBounds();
        java.awt.Insets in = java.awt.Toolkit.getDefaultToolkit().getScreenInsets(getGraphicsConfiguration());
        int sx = s.x + in.left, sy = s.y + in.top, sw = s.width - in.left - in.right, sh = s.height - in.top - in.bottom;
        int nw = Math.min(sw, Math.max(getWidth(), 1240)), nh = Math.min(sh, Math.max(getHeight(), 760));
        setBounds(Math.max(sx, Math.min(getX(), sx + sw - nw)), Math.max(sy, Math.min(getY(), sy + sh - nh)), nw, nh);
        validate();
    }

    @Override
    public void setVisible(boolean on) {
        super.setVisible(on);
        if (on && RECIPE.equals(view) && nodes() != null) {
            roomForNodes();
        }
    }

    // ---------------------------------------------------------------- variations and pins

    /** the brush as saved (the base and its variations) */
    private AlcRecipe base() {
        AlcRecipe b = w == null ? null : AlcRecipes.get(w.name);
        return b != null ? b : w;
    }

    private String askVariation(String what, String start) {
        Object o = JOptionPane.showInputDialog(this, what, "Brush Lab", JOptionPane.PLAIN_MESSAGE, null, null, start);
        return o == null ? null : o.toString();
    }

    /** the variation being changed ("" for Base) */
    String variation() {
        return variation;
    }

    /** the Variation list's items (for tests) */
    List<String> variationItems() {
        List<String> out = new ArrayList<String>();
        for (int i = 0; i < variationBox.getItemCount(); i++) {
            out.add(variationBox.getItemAt(i).toString());
        }
        return out;
    }

    private void fillVariations() {
        quiet = true;
        try {
            variationBox.removeAllItems();
            variationBox.addItem("Base");
            AlcRecipe b = base();
            if (b != null) {
                for (AlcRecipe.Variation v : b.variations) {
                    variationBox.addItem(v.name);
                }
            }
            variationBox.addItem(NEW_VARIATION);
            variationBox.addItem(RENAME_VARIATION);
            variationBox.addItem(DELETE_VARIATION);
            variationBox.setSelectedItem(variation.length() == 0 ? "Base" : variation);
        } finally {
            quiet = false;
        }
    }

    /** Change Base or a variation of the brush (unsaved changes are dropped); it is also the one you draw */
    void chooseVariation(String name) {
        AlcRecipe b = base();
        String v = name == null || "Base".equals(name) || b == null || b.variation(name) == null ? "" : name;
        quiet = true;
        try {
            variation = v;
            AlcRecipes.setVariation(v);
            closeNib();
            w = v.length() == 0 ? b : b.resolve(v);
            dirty = false;
            AlcRecipes.setWorking(w);
        } finally {
            quiet = false;
        }
        if (w.graph != null) {
            showKind();
        }
        fillVariations();
        fillItems(Math.max(FIRST_LAYER_ROW, itemList.getSelectedIndex()));
        title();
        weighSoon();
    }

    /** Save what the Lab shows as a new variation of the brush, and change it */
    void newVariation(String name) {
        String n = AlcRecipe.cleanVariationName(name);
        AlcRecipe b = base();
        if (n == null) {
            message("A variation needs a name (not Base, and without [ ] = # ;).");
            return;
        }
        if (b.variation(n) != null) {
            message("This brush already has a variation called " + n + ".");
            return;
        }
        if (!AlcRecipe.sameLayers(b, w)) {
            message(w.graph != null ? "Save your changes to the nodes in Base first: every variation has the same nodes and wires."
                    : "Save your layer changes in Base first: every variation has the same layers.");
            return;
        }
        if (w.graph != null) {
            w.pinsNow().keepIn(w.graph);
            b.graph.placeLike(w.graph);
        }
        b.putVariation(n, AlcRecipe.diff(b, w));
        if (keep(b)) {
            chooseVariation(n);
        }
    }

    void renameVariation(String to) {
        AlcRecipe b = base();
        String n = AlcRecipe.cleanVariationName(to);
        String from = variation;
        if (n == null || !b.renameVariation(from, n)) {
            message("Couldn't rename it to " + to + " (the name is taken, empty, Base, or has [ ] = # ;).");
            return;
        }
        if (keep(b)) {
            AlcMidiMap.get().move(AlcBrushList.variationKey(b.name, from), AlcBrushList.variationKey(b.name, n));
            AlcShowList.get().renamed(AlcBrushList.variationKey(b.name, from), AlcBrushList.variationKey(b.name, n));
            AlcBrushPictures.renamed(b.name, from, n);
            chooseVariation(n);
        }
    }

    void deleteVariation() {
        AlcRecipe b = base();
        String gone = variation;
        if (b.deleteVariation(gone) && keep(b)) {
            AlcMidiMap.get().unbind(AlcBrushList.variationKey(b.name, gone));
            AlcBrushPictures.deleted(b.name, gone);
            chooseVariation("Base");
        }
    }

    /** save the brush file (the base and its variations) */
    private boolean keep(AlcRecipe b) {
        quiet = true;
        try {
            AlcRecipes.save(b);
            return true;
        } catch (java.io.IOException ex) {
            message("Couldn't save: " + ex.getMessage());
            return false;
        } finally {
            quiet = false;
        }
    }

    /** does a setting (or its wires, colour, gradient...) differ from the base in this variation (for tests) */
    boolean hasDot(String key) {
        return dots.contains(key) || dots.contains("wires " + key);
    }

    private void updateDots() {
        dots.clear();
        AlcRecipe b = base();
        if (variation.length() > 0 && b != null && AlcRecipe.sameLayers(b, w)) {
            dots.addAll(AlcRecipe.diff(b, w).keySet());
        }
        for (Map.Entry<String, JLabel> e : dotLabels.entrySet()) {
            e.getValue().setIcon(hasDot(e.getKey()) ? DOT : null);
        }
    }

    /** a small gold dot: this variation changes it */
    private static final javax.swing.Icon DOT = new javax.swing.Icon() {

        public void paintIcon(Component c, java.awt.Graphics g, int x, int y) {
            java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
            g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(new Color(214, 170, 60));
            g2.fillOval(x + 1, y + 2, 7, 7);
            g2.dispose();
        }

        public int getIconWidth() {
            return 10;
        }

        public int getIconHeight() {
            return 11;
        }
    };

    /** Put the base's value back for a setting (and its wires) or a colour, gradient... */
    void useBase(String key) {
        AlcRecipe b = base();
        Map<String, String> canon = b.canonical();
        w.applyOver(key, canon.containsKey(key) ? canon.get(key) : "");
        if (AlcRecipe.range(key) != null) {
            String wk = "wires " + key;
            w.applyOver(wk, canon.containsKey(wk) ? canon.get(wk) : "");
        }
        changed();
        showItem();
    }

    /** right-click on a setting's name: Use the base value, Pin / Unpin */
    private void nameMenu(final JLabel l, final String key) {
        dotLabels.put(key, l);
        l.setIcon(hasDot(key) ? DOT : null);
        l.addMouseListener(new java.awt.event.MouseAdapter() {

            @Override
            public void mousePressed(java.awt.event.MouseEvent e) {
                if (!e.isPopupTrigger() && !javax.swing.SwingUtilities.isRightMouseButton(e)) {
                    return;
                }
                javax.swing.JPopupMenu m = new javax.swing.JPopupMenu();
                javax.swing.JMenuItem ub = new javax.swing.JMenuItem("Use the base value");
                ub.setEnabled(hasDot(key));
                ub.addActionListener(new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        useBase(key);
                    }
                });
                m.add(ub);
                if (w.isSetting(key)) {
                    final boolean on = w.pins.contains(key);
                    javax.swing.JMenuItem pi = new javax.swing.JMenuItem(on ? "Unpin from the toolbar" : "Pin to the toolbar");
                    pi.addActionListener(new ActionListener() {

                        public void actionPerformed(ActionEvent e) {
                            if (on) {
                                unpin(key);
                            } else {
                                pin(key);
                            }
                        }
                    });
                    m.add(pi);
                }
                m.show(l, e.getX(), e.getY());
            }
        });
    }

    /** the pins in order (for tests) */
    List<String> pinRow() {
        return new ArrayList<String>(w.pins);
    }

    void pin(String key) {
        if (w.pins.contains(key) || !w.isSetting(key)) {
            return;
        }
        if (w.pins.size() >= AlcRecipe.MAX_PINS) {
            if (isShowing()) {
                message(AlcRecipe.MAX_PINS + " pins at most: unpin one first.");
            }
            return;
        }
        List<String> p = new ArrayList<String>(w.pins);
        p.add(key);
        w.setPins(p);
        changed();
    }

    void unpin(String key) {
        List<String> p = new ArrayList<String>(w.pins);
        if (p.remove(key)) {
            w.setPins(p);
            changed();
        }
    }

    /** move a pin one place earlier (-1) or later (+1) on the toolbar */
    void movePin(String key, int dir) {
        List<String> p = new ArrayList<String>(w.pins);
        int i = p.indexOf(key), j = i + dir;
        if (i >= 0 && j >= 0 && j < p.size()) {
            p.set(i, p.get(j));
            p.set(j, key);
            w.setPins(p);
            changed();
        }
    }

    private String pinName(String key) {
        AlcRecipe.Range g = AlcRecipe.range(key);
        String n = g == null ? key : g.label;
        return key.startsWith("L") ? key.substring(0, key.indexOf('.')) + " " + n : n;
    }

    private void refreshPins() {
        pinsRow.removeAll();
        JLabel t = new JLabel(w == null || w.pins.isEmpty() ? "Pins: none yet (right-click a setting's name > Pin to the toolbar)" : "Pins on the toolbar:");
        t.setFont(t.getFont().deriveFont(11f));
        pinsRow.add(t);
        if (w != null) {
            for (final String k : w.pins) {
                JPanel chip = new JPanel(new FlowLayout(FlowLayout.LEFT, 1, 0));
                chip.setBorder(BorderFactory.createEtchedBorder());
                chip.add(small("<", "Earlier on the toolbar", new Runnable() {

                    public void run() {
                        movePin(k, -1);
                    }
                }));
                chip.add(new JLabel(pinName(k)));
                chip.add(small(">", "Later on the toolbar", new Runnable() {

                    public void run() {
                        movePin(k, 1);
                    }
                }));
                chip.add(small("x", "Unpin", new Runnable() {

                    public void run() {
                        unpin(k);
                    }
                }));
                pinsRow.add(chip);
            }
        }
        pinsRow.revalidate();
        pinsRow.repaint();
    }

    private JButton small(String text, String tip, Runnable r) {
        JButton b = button(text, tip, r);
        b.setMargin(new Insets(0, 3, 0, 3));
        b.setFont(b.getFont().deriveFont(10f));
        return b;
    }

    /** are the layer buttons usable (not in a variation) (for tests) */
    boolean layerButtonsEnabled() {
        return addLayer.isEnabled();
    }

    private AlcNibEditor nibEditor;
    private JPanel topBar;
    /** gold while there is something to save */
    private JButton save;
    private java.awt.Color[] plain;

    /** open the nib editor on a Dots layer (one at a time); returns it */
    AlcNibEditor openNib(final int li) {
        closeNib();
        if (li < 0 || li >= w.layers.length) {
            return null;
        }
        final AlcRecipe target = w;
        nibEditor = new AlcNibEditor(this, "Nib: " + w.name + ", Layer " + (li + 1), w.layers[li].nib, new AlcNibEditor.Listener() {

            public void nibChanged(String nib) {
                if (w != target || li >= w.layers.length) {
                    return;   // another brush or variation since: this editor is stale
                }
                w.layers[li].nib = nib;
                changed();
                if (layerAt(itemList.getSelectedIndex()) == li) {
                    showItem();   // the layer's page: the Nib picture and Pick follow
                }
            }
        });
        nibEditor.setVisible(true);
        return nibEditor;
    }

    @Override
    public void dispose() {
        weighing++;
        if (weighTimer != null) {
            weighTimer.stop();
        }
        closeNib();
        super.dispose();
    }

    private void closeNib() {
        if (nibEditor != null) {
            nibEditor.dispose();
            nibEditor = null;
        }
    }

    /** is the top button with this text inside the window, fully visible (for tests) */
    boolean topButtonFits(String text) {
        for (Component k : topBar.getComponents()) {
            if (k instanceof JButton && text.equals(((JButton) k).getText())) {
                java.awt.Rectangle b = k.getBounds(), bar = new java.awt.Rectangle(0, 0, topBar.getWidth(), topBar.getHeight());
                java.awt.Rectangle onWindow = javax.swing.SwingUtilities.convertRectangle(topBar, b, getContentPane());
                return k.isVisible() && bar.contains(b) && onWindow.x + onWindow.width <= getContentPane().getWidth();
            }
        }
        return false;
    }

    /** is this under More (for tests) */
    boolean moreHas(String text) {
        for (Component k : moreMenu.getComponents()) {
            if (k instanceof javax.swing.JMenuItem && text.equals(((javax.swing.JMenuItem) k).getText())) {
                return true;
            }
        }
        return false;
    }

    /** is there a button with this text on the settings page (for tests) */
    boolean hasButton(String text) {
        return findButton(settings, text);
    }

    private static boolean findButton(java.awt.Container c, String text) {
        for (Component k : c.getComponents()) {
            if (k instanceof JButton && text.equals(((JButton) k).getText())) {
                return true;
            }
            if (k instanceof java.awt.Container && findButton((java.awt.Container) k, text)) {
                return true;
            }
        }
        return false;
    }

    /** a small picture of a Dots layer's nib (a round dot when it has none) */
    private static final class NibIcon implements javax.swing.Icon {

        private final java.util.List<java.awt.geom.GeneralPath> shapes;

        NibIcon(String nib) {
            shapes = AlcNib.units(nib);
        }

        public int getIconWidth() {
            return Math.max(1, shapes.size()) * 22;
        }

        public int getIconHeight() {
            return 20;
        }

        public void paintIcon(Component c, java.awt.Graphics g0, int x, int y) {
            java.awt.Graphics2D g = (java.awt.Graphics2D) g0.create();
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new java.awt.Color(0x0F1613));
            g.fillRoundRect(x, y, getIconWidth(), getIconHeight(), 6, 6);
            g.setColor(new java.awt.Color(232, 226, 212));
            if (shapes.isEmpty()) {
                g.fillOval(x + 4, y + 3, 14, 14);
            }
            for (int i = 0; i < shapes.size(); i++) {
                java.awt.geom.AffineTransform t = new java.awt.geom.AffineTransform();
                t.translate(x + 11 + i * 22, y + 10);
                t.scale(15, 15);
                g.fill(t.createTransformedShape(shapes.get(i)));
            }
            g.dispose();
        }
    }

    /** redraw the saved brush's pictures (Base and each variation); how many were drawn */
    int updatePicture() {
        int n = AlcBrushPictures.make(w.name, true);
        if (n == 0) {
            message("Save the brush first: the picture is drawn from the brush as saved.");
        } else if (dirty) {
            message("Drew " + n + (n == 1 ? " picture" : " pictures") + " from the brush as saved. Your unsaved changes aren't in "
                    + (n == 1 ? "it" : "them") + " yet: Save, then Update picture again.");
        } else {
            AlcNote.show(this, AlcNote.Kind.INFO, "Drew " + n + (n == 1 ? " picture" : " pictures") + " for the brush list, in your colours and palette as they are now.");
        }
        return n;
    }

    void save() {
        try {
            quiet = true;
            AlcRecipe b = base();
            if (b != null && (b.graph != null) != (w.graph != null) && isShowing() && JOptionPane.showConfirmDialog(this,
                    replaceQuestion(w), "Brush Lab", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) {
                return;   // a brush of the other kind was saved under this name since
            }
            if (w.graph != null) {
                w.pinsNow().keepIn(w.graph);
            }
            if (variation.length() > 0) {
                // a variation keeps only what it changes from the base
                if (b == null || !AlcRecipe.sameLayers(b, w)) {
                    message(w.graph != null ? "Every variation has Base's nodes and wires: change them in Base." : "Every variation has the base's layers: change layers in Base.");
                    return;
                }
                if (w.graph != null) {
                    b.graph.placeLike(w.graph);   // where the nodes stand is the same for all
                }
                b.putVariation(variation, AlcRecipe.diff(b, w));
                AlcRecipes.save(b);
            } else {
                if (b != null && b != w && b.graph != null && w.graph != null) {
                    w.variations.clear();
                    w.variations.addAll(b.variations);
                } else if (b != null && b != w && b.graph == null && w.graph == null) {
                    // variations saved since (the brush list) stay, following any layer moved here
                    b.relayerLike(w);
                    w.variations.clear();
                    for (AlcRecipe.Variation v : b.variations) {
                        w.variations.add(v);
                    }
                }
                AlcRecipes.save(w);
                w.savedNow();
            }
            AlcRecipes.setCurrent(w.name);
            AlcRecipes.setWorking(w);
        } catch (java.io.IOException ex) {
            message("Couldn't save: " + ex.getMessage());
            return;
        } finally {
            quiet = false;
        }
        dirty = false;
        fillRecipes();
        title();
    }

    private void changed() {
        refreshLabels();
        refreshPins();
        updateDots();
        dirty = true;
        quiet = true;
        try {
            AlcRecipes.setWorking(w);
        } finally {
            quiet = false;
        }
        title();
        weighSoon();
    }

    void title() {
        refreshConvert();
        if (BRUSH.equals(view) && brushView != null && brushView.module() != null) {
            setTitle("Brush Lab: edit " + brushView.module().getName());
            return;
        }
        setTitle("Brush Lab: " + (w == null ? "" : w.name) + (dirty ? " *" : ""));
        save.setBackground(dirty ? AlcTheme.accent() : plain[0]);
        save.setForeground(dirty ? AlcNodeSkin.ON_TITLE : plain[1]);
    }

    private void fillRecipes() {
        quiet = true;
        try {
            recipeBox.removeAllItems();
            for (String n : AlcRecipes.names()) {
                recipeBox.addItem(n);
            }
            if (w != null) {
                recipeBox.setSelectedItem(w.name);
            }
        } finally {
            quiet = false;
        }
    }

    private void fillItems(int select) {
        quiet = true;
        try {
            items.clear();
            items.addElement("Path");
            items.addElement(flowLabel());
            items.addElement(lifeLabel());
            // like a layers panel: the top row is drawn last, over the others (Layer 1 is at the bottom)
            for (int r = FIRST_LAYER_ROW; r < FIRST_LAYER_ROW + w.layers.length; r++) {
                items.addElement(layerLabel(layerAt(r)));
            }
            itemList.setSelectedIndex(Math.max(0, Math.min(select, items.size() - 1)));
        } finally {
            quiet = false;
        }
        AlcWhy.set(addLayer, w.layers.length < AlcRecipe.MAX_LAYERS && variation.length() == 0, variation.length() != 0
                ? "Layers are the same in every variation: change them in Base"
                : "A brush has at most " + AlcRecipe.MAX_LAYERS + " layers");
        refreshPins();
        showItem();
    }

    /** the list row of a layer: the top row (1, under Path) is the last layer, drawn over the others */
    /** the list: Path, Flow, Life, then the layers (top row drawn last) */
    private static final int FLOW_ROW = 1, LIFE_ROW = 2, FIRST_LAYER_ROW = 3;

    /** Life's row: what happens to the strokes over time */
    private String lifeLabel() {
        return lifeLabel(w);
    }

    static String lifeLabel(AlcRecipe w) {
        int k = AlcRecipe.keepCount(w.get("life.keep"));
        List<String> on = new ArrayList<String>();
        if (k > 0 || !w.wiresFor("life.keep").isEmpty()) {
            on.add("Keep " + (k == 0 ? "wired" : String.valueOf(k)));
        }
        if (AlcRecipe.hushes(w)) {
            on.add("Hush");
        }
        if (AlcRecipe.breathes(w)) {
            on.add("Breathe");
        }
        if (AlcRecipe.ripples(w) || AlcRecipe.penRipples(w)) {
            on.add("Ripple");
        }
        if (AlcRecipe.ages(w)) {
            on.add("Age colour");
        }
        if (AlcRecipe.ghosts(w)) {
            on.add("Ghosts");
        }
        if (AlcRecipe.wears(w)) {
            on.add("Wear");
        }
        if (on.isEmpty()) {
            return "Life: Off";
        }
        StringBuilder b = new StringBuilder("Life: ");
        for (int i = 0; i < on.size(); i++) {
            b.append(i == 0 ? "" : ", ").append(on.get(i));
        }
        return b.toString();
    }

    private int rowOf(int layer) {
        return w.layers.length - layer + FIRST_LAYER_ROW - 1;
    }

    /** Flow's row: what the stroke flows with after the pen lifts */
    private String flowLabel() {
        int i = Math.max(0, AlcRecipe.indexOf(AlcFlow.SOURCES, w.flowSource));
        return "Flow: " + FLOW_NAMES[i];
    }

    private static final String[] FLOW_NAMES = {"Off", "Turbulence", "Whirlpool", "Rise", "Canvas fluid", "Driftwood", "Flag"};
    private static final String[] WALL_NAMES = {"Off", "Canvas edge", "Shapes", "Edge and shapes"};

    /** the layer in a list row, or -1 for the Path */
    private int layerAt(int row) {
        return row < FIRST_LAYER_ROW || row >= FIRST_LAYER_ROW + w.layers.length ? -1 : w.layers.length - (row - FIRST_LAYER_ROW + 1);
    }

    /** a layer's row: its number (1 = drawn first, at the bottom), its marks and its colour (and "(off)") */
    private String layerLabel(int i) {
        AlcRecipe.Layer l = w.layers[i];
        String c = l.colour.startsWith("palette:") ? "palette " + l.colour.substring(8) : colourLabel(l.colour);
        return "Layer " + (i + 1) + ": " + l.type + ", " + c + (l.on ? "" : " (off)");
    }

    /** the light bulb: switch a layer off or on (the next strokes; saved with the brush, or the variation) */
    private void toggleLayer(int i) {
        if (w == null || i < 0 || i >= w.layers.length) {
            return;
        }
        w.layers[i].on = !w.layers[i].on;
        changed();
        itemList.repaint();
    }

    /** is a layer on (for tests) */
    boolean layerOn(int i) {
        return w.layers[i].on;
    }

    /** clicks a layer's light bulb (for tests) */
    void clickBulb(int i) {
        toggleLayer(i);
    }

    private static final int BULB = 14;

    /** a small light bulb: lit (gold) when the layer is on, an outline when it is off */
    private static final class Bulb implements javax.swing.Icon {

        private final boolean on;

        Bulb(boolean on) {
            this.on = on;
        }

        public int getIconWidth() {
            return BULB;
        }

        public int getIconHeight() {
            return BULB;
        }

        public void paintIcon(Component c, java.awt.Graphics g, int x, int y) {
            java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
            g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            g2.translate(x, y);
            java.awt.geom.Ellipse2D glass = new java.awt.geom.Ellipse2D.Float(2.5f, 0.5f, 9, 9);
            if (on) {
                g2.setColor(new Color(255, 200, 60, 70));
                g2.fill(new java.awt.geom.Ellipse2D.Float(0.5f, -1.5f, 13, 13));   // the glow
                g2.setColor(AlcTheme.accent());
                g2.fill(glass);
            } else {
                g2.setColor(AlcTheme.textDim());
                g2.setStroke(new java.awt.BasicStroke(1.2f));
                g2.draw(glass);
            }
            g2.setColor(on ? AlcTheme.accent().darker() : AlcTheme.textDim());
            g2.fillRect(5, 10, 4, 3);   // the base
            g2.dispose();
        }
    }

    /** a layer's colour or marks changed: its row says so (without moving the selection) */
    private void refreshLabels() {
        if (w == null || items.size() != w.layers.length + FIRST_LAYER_ROW) {
            return;
        }
        if (!flowLabel().equals(items.get(FLOW_ROW))) {
            boolean q = quiet;
            quiet = true;
            try {
                items.set(FLOW_ROW, flowLabel());
            } finally {
                quiet = q;
            }
        }
        if (!lifeLabel().equals(items.get(LIFE_ROW))) {
            boolean q = quiet;
            quiet = true;
            try {
                items.set(LIFE_ROW, lifeLabel());
            } finally {
                quiet = q;
            }
        }
        for (int r = FIRST_LAYER_ROW; r < FIRST_LAYER_ROW + w.layers.length; r++) {
            String t = layerLabel(layerAt(r));
            if (!t.equals(items.get(r))) {
                boolean q = quiet;
                quiet = true;
                try {
                    items.set(r, t);
                } finally {
                    quiet = q;
                }
            }
        }
    }

    boolean hasItem(String prefix) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).toString().startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    void selectItem(String prefix) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).toString().startsWith(prefix)) {
                itemList.setSelectedIndex(i);
                showItem();
                return;
            }
        }
    }

    /** by +1: up the list (drawn later, on top); -1: down (drawn earlier, under) */
    private void moveSelected(int by) {
        int i = layerAt(itemList.getSelectedIndex());
        if (i >= 0 && w.moveLayer(i, by)) {
            changed();
            fillItems(rowOf(i + by));
        }
    }

    private JButton layerButton(String label) {
        for (JButton b : new JButton[]{addLayer, duplicateLayer, moveUp, moveDown, removeLayer}) {
            if (b.getText().equals(label)) {
                return b;
            }
        }
        return null;
    }

    /** is a button under the list on (for tests) */
    boolean layerButtonEnabled(String label) {
        JButton b = layerButton(label);
        return b != null && b.isEnabled();
    }

    /** presses a button under the list (for tests) */
    void clickLayerButton(String label) {
        JButton b = layerButton(label);
        if (b != null && b.isEnabled()) {
            b.doClick(0);
        }
    }

    /** the list item selected (for tests) */
    /** the list's rows, top to bottom (for tests) */
    List<String> rows() {
        List<String> r = new ArrayList<String>();
        for (int i = 0; i < items.size(); i++) {
            r.add(items.get(i).toString());
        }
        return r;
    }

    String selectedItem() {
        Object o = itemList.getSelectedValue();
        return o == null ? "" : o.toString();
    }

    void addLayer() {
        if (w.addLayer("dots") != null) {
            changed();
            fillItems(rowOf(w.layers.length - 1));
        }
    }

    void setType(int layer, String type) {
        selectItem("Layer " + (layer + 1));
        if (typeBox != null) {
            typeBox.setSelectedItem(type);
        }
    }

    boolean hasSlider(String key) {
        return sliders.containsKey(key);
    }

    boolean hasCombo(String label) {
        return combos.containsKey(label);
    }

    List<String> comboItems(String label) {
        List<String> l = new ArrayList<String>();
        JComboBox b = combos.get(label);
        for (int i = 0; b != null && i < b.getItemCount(); i++) {
            l.add(String.valueOf(b.getItemAt(i)));
        }
        return l;
    }

    String comboValue(String label) {
        JComboBox b = combos.get(label);
        return b == null || b.getSelectedItem() == null ? null : b.getSelectedItem().toString();
    }

        void choose(String label, String item) {
        JComboBox b = combos.get(label);
        if (b != null) {
            b.setSelectedItem(item);
        }
    }

    /** the drop-down lists now showing, by label (for tests) */
    private final Map<String, JComboBox> combos = new HashMap<String, JComboBox>();

    /** the Two colours squares now showing */
    private final List<AlcColourSwatch> swatches = new ArrayList<AlcColourSwatch>();

    /** are the Two colours squares showing (for tests) */
    boolean hasSwatches() {
        return !swatches.isEmpty();
    }

    /** picks a colour for one of the Two colours squares (for tests) */
    void setSwatch(int i, Color c) {
        if (i >= 0 && i < swatches.size()) {
            swatches.get(i).pick(c);
        }
    }

    /** the number boxes beside the sliders, by setting */
    private final Map<String, JTextField> boxes = new HashMap<String, JTextField>();

    /** types into a setting's number box and presses Enter (for tests) */
    void typeValue(String key, String text) {
        JTextField f = boxes.get(key);
        if (f != null) {
            f.setText(text);
            f.postActionEvent();
        }
    }

    /** what a setting's number box shows (for tests) */
    String sliderValueText(String key) {
        JTextField f = boxes.get(key);
        return f == null ? null : f.getText();
    }

    /** right-clicks a setting's slider (for tests) */
    void rightClickSlider(String key) {
        JSlider s = sliders.get(key);
        if (s != null) {
            s.dispatchEvent(new java.awt.event.MouseEvent(s, java.awt.event.MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(),
                    java.awt.event.InputEvent.BUTTON3_DOWN_MASK, 5, 5, 1, true, java.awt.event.MouseEvent.BUTTON3));
        }
    }

    void setValue(String key, float v) {
        JSlider s = sliders.get(key);
        if (s != null) {
            AlcRecipe.Range g = AlcRecipe.range(key);
            s.setValue(Math.round((v - g.min) / (g.max - g.min) * STEPS));
            if (w.get(key) != v) {
                w.set(key, v);   // between two slider steps: set it exactly
                changed();
                showItem();
            }
        }
    }

    void addWire(String key) {
        JButton b = wireButtons.get(key);
        if (b != null && b.isEnabled()) {
            b.doClick();
        }
    }

    // ---------------------------------------------------------------- the settings panel

    private int row;
    /** Kinseam: More open (every option) or closed (each family's key options, plus any changed, wired or pinned) */
    private static final java.util.prefs.Preferences LAB_PREFS = java.util.prefs.Preferences.userRoot().node("org/alchemy/lab");
    private boolean more = LAB_PREFS.getBoolean("more", false);
    /** this item's options waiting under More, and those that could (to offer Fewer) */
    private int hidden, hideable;

    void setMore(boolean on) {
        more = on;
        LAB_PREFS.putBoolean("more", on);
        if (w != null) {   // nothing loaded yet: it applies when a brush is
            showItem();
        }
    }

    boolean isMore() {
        return more;
    }

    int hiddenCount() {
        return hidden;
    }

    /** the family a slider's key belongs to ("path", a layer's type), or null for one that always shows */
    private String familyOf(String key) {
        if (key.startsWith("path.")) {
            return "path";
        }
        if (key.startsWith("L") && key.indexOf('.') > 1) {
            try {
                int li = Integer.parseInt(key.substring(1, key.indexOf('.'))) - 1;
                return li >= 0 && li < w.layers.length ? w.layers[li].type : null;
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    /** a More / Fewer row under the options */
    private void moreRow() {
        if (hidden == 0 && !(more && hideable > 0)) {
            return;
        }
        final JButton b = new JButton(more ? "Fewer Options" : "More Options (" + hidden + ")");
        b.setToolTipText(more ? "Show only the options most brushes of this kind use (changed, wired and pinned ones stay)"
                : "Show every option this layer has. Ones you have changed, wired or pinned always show");
        b.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                setMore(!more);
            }
        });
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row++;
        c.gridx = 1;
        c.gridwidth = 3;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(8, 4, 2, 4);
        settings.add(b, c);
    }

    private void showItem() {
        settings.removeAll();
        hidden = 0;
        hideable = 0;
        sliders.clear();
        wireButtons.clear();
        boxes.clear();
        swatches.clear();
        combos.clear();
        fillOwn.clear();
        fillSliders.clear();
        typeBox = null;
        dotLabels.clear();
        row = 0;
        int sel = itemList.getSelectedIndex();
        int selLayer = layerAt(sel);
        layerPrefix = selLayer >= 0 ? "L" + (selLayer + 1) + "." : "";
        boolean base = variation.length() == 0;   // layers are the same in every variation
        String lockTip = "Layers are the same in every variation: change them in Base";
        // Kinseam: each greyed-out button says why on hover (AlcWhy)
        String full = "A brush has at most " + AlcRecipe.MAX_LAYERS + " layers";
        String pick = "Pick a layer in the list first";
        AlcWhy.set(removeLayer, base && sel > 0 && w.layers.length > 1,
                !base ? lockTip : selLayer < 0 ? pick : "A brush needs at least one layer");
        AlcWhy.set(duplicateLayer, base && sel > 0 && w.layers.length < AlcRecipe.MAX_LAYERS,
                !base ? lockTip : selLayer < 0 ? pick : full);
        AlcWhy.set(moveUp, base && selLayer >= 0 && selLayer < w.layers.length - 1,
                !base ? lockTip : selLayer < 0 ? pick : "This is already the top layer");
        AlcWhy.set(moveDown, base && selLayer > 0,
                !base ? lockTip : selLayer < 0 ? pick : "This is already the bottom layer");
        AlcWhy.set(addLayer, base && w.layers.length < AlcRecipe.MAX_LAYERS, !base ? lockTip : full);
        updateDots();
        if (sel <= 0) {
            heading("Path: how the stroke's line is shaped before marks go on it");
            final String toolbar = "(toolbar)";
            List<String> fs = new ArrayList<String>();
            fs.add(toolbar);
            fs.addAll(java.util.Arrays.asList(AlcRecipe.FILLS));
            final JComboBox fillBox = new JComboBox(fs.toArray());
            fillBox.setSelectedItem(w.fill.length() == 0 ? toolbar : w.fill);
            fillBox.setToolTipText("The brush's Fill, saved with it: off draws strokes, loop fills inside the stroke when the pen lifts, "
                    + "tap fills the area the lines around the tap enclose. (toolbar): whatever the toolbar's Fill says");
            fillBox.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    Object o = fillBox.getSelectedItem();
                    w.fill = o == null || toolbar.equals(o) ? "" : o.toString();
                    changed();
                    showItem();   // (each way to fill has settings of its own)
                }
            });
            labelled("Fill", fillBox);
            for (String k : AlcRecipe.FILL_KEYS) {
                boolean used = "steps".equals(k) || !"off".equals(w.fill) && !("gap".equals(k) && "loop".equals(w.fill)) && !("outline".equals(k) && "tap".equals(w.fill));
                if (used || w.toolbar.containsKey(k)) {
                    fillRow(k);
                }
            }
            for (String k : AlcRecipe.PATH_KEYS) {
                setting("path." + k);
            }
            final JComboBox routeBox = new JComboBox(AlcPathShape.ROUTES);
            routeBox.setSelectedItem(w.route);
            routeBox.setToolTipText("free: the path as you draw it. 45 and 90: straight runs at 45 or 90 degrees, like circuit traces "
                    + "(with Grid, on a grid)");
            routeBox.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    w.route = (String) routeBox.getSelectedItem();
                    changed();
                }
            });
            labelled("Route", routeBox);
            final JComboBox copyBox = new JComboBox(AlcCopies.KINDS);
            copyBox.setSelectedItem(w.copyKind);
            copyBox.setToolTipText("Copies of the whole stroke. mirror: across the canvas middle (1 to 3 ways). kaleido: turned round "
                    + "the canvas centre. spin: round the stroke's own centre, turning (Turn, Kick turn). row: stepping on (Row step, angle, scale)");
            copyBox.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    w.copyKind = (String) copyBox.getSelectedItem();
                    changed();
                    fillItems(0);   // the Path row: show the copy kind's own settings
                }
            });
            labelled("Copy kind", copyBox);
            for (String k : AlcRecipe.SHAPER_KEYS) {
                boolean spinKey = k.equals("turn") || k.equals("kickturn"), rowKey = k.startsWith("row");
                if (k.equals("copies") && "off".equals(w.copyKind) || spinKey && !"spin".equals(w.copyKind) || rowKey && !"row".equals(w.copyKind)
                        || k.equals("inch") && w.get("path.crawl") <= 0 && w.wiresFor("path.crawl").isEmpty()) {
                    continue;   // only the settings the copies (and Crawl) use
                }
                if (k.equals("inch")) {
                    final JComboBox crawlBox = new JComboBox(AlcCopies.CRAWL_MODES);
                    crawlBox.setSelectedItem(w.crawlMode);
                    crawlBox.setToolTipText("How Crawl moves. inch: on each kick. glide: on steadily, Inch a beat. "
                            + "bounce: glides to the end and back. comet: glides, thin at the tail and full at the head");
                    crawlBox.addActionListener(new ActionListener() {

                        public void actionPerformed(ActionEvent e) {
                            w.crawlMode = (String) crawlBox.getSelectedItem();
                            changed();
                        }
                    });
                    labelled("Crawl as", crawlBox);
                }
                setting("path." + k);
            }
        } else if (sel == FLOW_ROW) {
            showFlow();
        } else if (sel == LIFE_ROW) {
            showLife();
        } else {
            final int li = selLayer;
            final AlcRecipe.Layer l = w.layers[li];
            heading("Layer " + (li + 1) + ": what the stroke lays down");
            typeBox = new JComboBox(AlcRecipe.TYPES);
            AlcWhy.set(typeBox, variation.length() == 0, "A variation keeps its base's layers: change the type in Base");
            typeBox.setSelectedItem(l.type);
            typeBox.setToolTipText("Ribbon: a filled band. Lines: 1-8 lines side by side. Dots: dots along the stroke. Stamps: a shape repeated along it. "
                    + "Shape: the stroke's own outline, closed and filled. Grow: branches grown out of the stroke. "
                    + "Cells: the stroke's band cut into cells. Contours: lines traced over it. Emit: particles thrown off it");
            typeBox.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    String t = (String) typeBox.getSelectedItem();
                    if (!t.equals(w.layers[li].type)) {
                        w.setType(li, t);
                        changed();
                        fillItems(rowOf(li));
                    }
                }
            });
            labelled("Marks", typeBox);
            List<String> cs = new ArrayList<String>(java.util.Arrays.asList(AlcRecipe.COLOURS));
            for (String p : AlcPalettes.names()) {
                cs.add("palette:" + p);
            }
            if (!cs.contains(l.colour)) {
                cs.add(l.colour);
            }
            final JComboBox colourBox = new JComboBox(cs.toArray());
            colourBox.setRenderer(new javax.swing.DefaultListCellRenderer() {

                @Override
                public Component getListCellRendererComponent(javax.swing.JList list, Object value, int index, boolean sel, boolean focus) {
                    return super.getListCellRendererComponent(list, value == null ? null : colourLabel(value.toString()), index, sel, focus);
                }
            });
            colourBox.setSelectedItem(l.colour);
            colourBox.setToolTipText("Primary: your colour. Secondary: your second colour. Colour alternate 1 / 2: two colours of this layer's own "
                    + "(the squares below; also the Two colours gradient). across: centre to edge (lines), or the two in turn (marks). "
                    + "along: start to end. Follow shape: rings from the edge to the middle that follow the outline (shapes, ribbons and fills; Steps sets how many). spectrum: a rainbow, new for each stroke. tint: between your two colours, where the Tint setting says. random: each mark anywhere between them. palette strip: the colours in the bottom colour bar, as they are when you draw. palette <name>: a palette from the Colour Palette window. With a palette, Pick says whether they come in turn or at random");
            colourBox.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    String before = l.colour;
                    l.colour = (String) colourBox.getSelectedItem();
                    if (isAlt(l.colour) && l.alts.length() == 0) {
                        // first time: start from your two colours
                        Color a = Alchemy.canvas != null ? Alchemy.canvas.getColor() : Color.BLACK;
                        Color b = Alchemy.canvas != null ? Alchemy.canvas.getSecondColor() : Color.WHITE;
                        l.alts = AlcRecipe.altsOf(a, b);
                    }
                    changed();
                    if (isAlt(before) != isAlt(l.colour) || usesGradient(before) != usesGradient(l.colour)
                            || AlcRecipe.isPalette(before) != AlcRecipe.isPalette(l.colour) || swapsColours(before) != swapsColours(l.colour)) {
                        showItem();   // the colour squares, the Gradient start slider or the palette Pick come or go
                    }
                }
            });
            labelled("Colour", colourBox);
            if (AlcRecipe.isPalette(l.colour) && !("dots".equals(l.type) && AlcNib.parse(l.nib).size() > 1)) {
                // a palette's colours in turn or at random (a dots layer with a drawn nib shares its Pick below)
                final JComboBox palPick = new JComboBox(AlcNib.PICKS);
                palPick.setSelectedItem(l.pick);
                palPick.setToolTipText("order: the palette's colours in turn (a shape or ribbon takes the first). random: each stroke, or each mark, a colour from the palette at random");
                palPick.addActionListener(new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        l.pick = (String) palPick.getSelectedItem();
                        changed();
                    }
                });
                labelled("Pick", palPick);
            }
            final String two = "Primary + Secondary", own = "Two colours";
            List<String> gs = new ArrayList<String>();
            gs.add(two);
            gs.add(own);
            gs.addAll(AlcPalettes.names());
            final boolean isOwn = l.gradient.startsWith("two:");
            if (l.gradient.length() > 0 && !isOwn && !gs.contains(l.gradient)) {
                gs.add(l.gradient);
            }
            final JComboBox gradBox = new JComboBox(gs.toArray());
            gradBox.setSelectedItem(l.gradient.length() == 0 ? two : isOwn ? own : l.gradient);
            gradBox.setToolTipText("<html>The colours along, across, tint and random run through:<br>"
                    + "Primary + Secondary: your two colours. Two colours: two of this brush's own, saved with it.<br>"
                    + "Or a palette from the Colour Palette window (a missing palette uses your two colours)</html>");
            gradBox.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    Object o = gradBox.getSelectedItem();
                    String before = l.gradient;
                    if (own.equals(o)) {
                        if (!l.gradient.startsWith("two:")) {
                            // the layer's alternates, or (none yet) your two colours
                            Color a = l.alt(0, Alchemy.canvas != null ? Alchemy.canvas.getColor() : Color.BLACK);
                            Color b = l.alt(1, Alchemy.canvas != null ? Alchemy.canvas.getSecondColor() : Color.WHITE);
                            l.gradient = AlcRecipe.twoGradient(a, b);
                            l.alts = AlcRecipe.altsOf(a, b);
                        }
                    } else {
                        l.gradient = o == null || two.equals(o) ? "" : o.toString();
                    }
                    if (!before.equals(l.gradient)) {
                        changed();
                        if (before.startsWith("two:") != l.gradient.startsWith("two:")) {
                            showItem();   // the colour squares come or go
                        }
                    }
                }
            });
            labelled("Gradient", gradBox);
            if (usesGradient(l.colour)) {
                final JComboBox pong = new JComboBox(AlcRecipe.PONGS);
                pong.setSelectedItem(l.pingpong);
                pong.setToolTipText("The gradient runs there and back: first colour, last colour, first again, as many times as you say. "
                        + "More of the toolbar's Steps make it smoother. (Marks that take the colours in turn don't change)");
                pong.addActionListener(new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        boolean was = l.pongs() > 0;
                        l.pingpong = (String) pong.getSelectedItem();
                        changed();
                        if (was != l.pongs() > 0) {
                            showItem();   // Slide comes or goes
                        }
                    }
                });
                labelled("Ping pong", pong);
                if (l.pongs() > 0) {
                    slide(l, "L" + (li + 1) + ".");
                }
            }
            if (swapsColours(l.colour)) {
                final JComboBox swap = new JComboBox(AlcLab.SWAPS);
                swap.setSelectedItem(l.swap);
                swap.setToolTipText("The layer's colours change places on every beat, bar, kick or snare, on finished strokes too: Primary and Secondary, "
                        + "Colour alternate 1 and 2, or a gradient's two ends");
                swap.addActionListener(new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        boolean was = !"off".equals(l.swap);
                        l.swap = (String) swap.getSelectedItem();
                        changed();
                        if (was == "off".equals(l.swap)) {
                            showItem();   // Swap fade comes or goes
                        }
                    }
                });
                labelled("Swap on", swap);
                if (l.swapSource() != null) {
                    setting("L" + (li + 1) + ".swapfade");
                }
            }
            if (isOwn || isAlt(l.colour)) {
                JPanel sq = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 4, 0));
                swatches.clear();
                for (int i = 0; i < 2; i++) {
                    final int which = i;
                    AlcColourSwatch sw = new AlcColourSwatch(i == 0 ? "Colour alternate 1 (and the Two colours gradient's first colour)"
                            : "Colour alternate 2 (and the Two colours gradient's second colour)",
                            new AlcColourSwatch.Value() {

                        public Color get() {
                            return l.alt(which, Color.GRAY);
                        }

                        public void set(Color c) {
                            Color[] cs = AlcRecipe.altColours(l.alts);
                            if (cs == null) {
                                cs = AlcRecipe.twoColours(l.gradient);
                            }
                            if (cs == null) {
                                cs = new Color[]{Color.BLACK, Color.WHITE};
                            }
                            cs[which] = c;
                            l.alts = AlcRecipe.altsOf(cs[0], cs[1]);
                            if (l.gradient.startsWith("two:")) {
                                l.gradient = AlcRecipe.twoGradient(cs[0], cs[1]);   // one pair of squares for both
                            }
                            changed();
                        }
                    });
                    swatches.add(sw);
                    sq.add(sw);
                }
                labelled("Colours", sq);
            }
            if ("dots".equals(l.type)) {
                JPanel np = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0));
                np.setOpaque(false);
                JLabel pic = new JLabel(new NibIcon(l.nib));
                pic.setToolTipText(l.nib.length() == 0 ? "Round dots" : "The drawn nib's shapes");
                np.add(pic);
                np.add(button("Draw nib...", "Draw the dots' shape: up to five shapes the dots take in turn or at random, "
                        + "made of points, lines and curves, polygons or stars, with Randomize for varied copies", new Runnable() {

                    public void run() {
                        openNib(li);
                    }
                }));
                labelled("Nib", np);
                if (AlcNib.parse(l.nib).size() > 1) {
                    final JComboBox pickBox = new JComboBox(AlcNib.PICKS);
                    pickBox.setSelectedItem(l.pick);
                    pickBox.setToolTipText(AlcRecipe.isPalette(l.colour)
                            ? "order: the dots take the nib's shapes and the palette's colours in turn. random: each dot a shape and a colour at random"
                            : "order: the dots take the nib's shapes in turn. random: each dot a shape at random");
                    pickBox.addActionListener(new ActionListener() {

                        public void actionPerformed(ActionEvent e) {
                            l.pick = (String) pickBox.getSelectedItem();
                            changed();
                        }
                    });
                    labelled("Pick", pickBox);
                }
            }
            if ("stamps".equals(l.type) || "emit".equals(l.type) && "stamps".equals(l.particle)) {
                List<String> ss = new ArrayList<String>(java.util.Arrays.asList(AlcRecipe.STAMPS));
                for (String f : AlcStamps.files()) {
                    ss.add("file:" + f);
                }
                if (!ss.contains(l.shape)) {
                    ss.add(l.shape);
                }
                final JComboBox shapeBox = new JComboBox(ss.toArray());
                shapeBox.setSelectedItem(l.shape);
                shapeBox.setToolTipText("The stamp's shape. file: an SVG or PDF from the shapes folder (Add Shapes...)");
                shapeBox.addActionListener(new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        l.shape = (String) shapeBox.getSelectedItem();
                        changed();
                    }
                });
                labelled("Shape", shapeBox);
            }
            if ("shape".equals(l.type)) {
                final JComboBox styleBox = new JComboBox(AlcRecipe.STYLES);
                styleBox.setSelectedItem(l.style);
                styleBox.setToolTipText("fill: filled solid. outline: only its edge, Width wide. both: filled with the edge on top. "
                        + "sketch: the edge while you draw, filled when the pen lifts");
                styleBox.addActionListener(new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        l.style = (String) styleBox.getSelectedItem();
                        changed();
                    }
                });
                labelled("Style", styleBox);
            }
            if ("grow".equals(l.type)) {
                final JComboBox formBox = new JComboBox(AlcGrow.FORMS);
                formBox.setSelectedItem(l.form);
                formBox.setToolTipText("How the branches grow. needles: straight, on a 60-degree lattice, like frost. roots: they wander, "
                        + "pulled towards Toward. threads: fine and branching; with Seek they find other strokes and join them. "
                        + "bolts: jagged forks, like lightning. traces: runs at 0, 45 and 90 degrees with pads, like a circuit. "
                        + "cracks: a jagged seam along the stroke with side cracks");
                formBox.addActionListener(new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        l.form = (String) formBox.getSelectedItem();
                        changed();
                    }
                });
                labelled("Form", formBox);
                final JComboBox towardBox = new JComboBox(AlcGrow.TOWARDS);
                towardBox.setSelectedItem(l.toward);
                towardBox.setToolTipText("Which way the branches head: out from either side of the stroke, down, up, along it, or anywhere");
                towardBox.addActionListener(new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        l.toward = (String) towardBox.getSelectedItem();
                        changed();
                    }
                });
                labelled("Toward", towardBox);
            }
            if ("cells".equals(l.type)) {
                final JComboBox patBox = new JComboBox(AlcCells.PATTERNS);
                patBox.setSelectedItem(l.pattern);
                patBox.setToolTipText("How the cells are cut. voronoi: random cells, like shards of glass or cells under a microscope. "
                        + "The others are regular tilings: triangles, squares, hexagons, diamonds, bricks, basketweave, herringbone, "
                        + "octagons (with squares), trihex (hexagons with triangles), snub (squares with triangles), cairo, kites");
                patBox.addActionListener(new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        l.pattern = (String) patBox.getSelectedItem();
                        changed();
                    }
                });
                labelled("Pattern", patBox);
                final JComboBox asBox = new JComboBox(AlcCells.STYLES);
                asBox.setSelectedItem(l.cellStyle);
                asBox.setToolTipText("fill: solid cells. mesh: only their edges, Width wide. "
                        + "strings: the edges as strings that vibrate with the music (Wobble), a point at each corner");
                asBox.addActionListener(new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        l.cellStyle = (String) asBox.getSelectedItem();
                        changed();
                    }
                });
                labelled("Cells as", asBox);
            }
            if ("emit".equals(l.type)) {
                final JComboBox onBox = new JComboBox(AlcEmit.TRIGGERS);
                onBox.setSelectedItem(l.emitOn);
                onBox.setToolTipText("What throws the particles: a kick, a snare, the hi-hats, any of them (beat), the pen while you draw, "
                        + "or steadily (more when the music is loud)");
                onBox.addActionListener(new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        l.emitOn = (String) onBox.getSelectedItem();
                        changed();
                        fillItems(rowOf(li));
                    }
                });
                labelled("Emit on", onBox);
                final JComboBox partBox = new JComboBox(AlcEmit.PARTICLES);
                partBox.setSelectedItem(l.particle);
                partBox.setToolTipText("What they are: dots, sparks (streaks along their flight), stamps (the Shape) or puffs (soft clouds that overlap into smoke)");
                partBox.addActionListener(new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        l.particle = (String) partBox.getSelectedItem();
                        changed();
                        fillItems(rowOf(li));
                    }
                });
                labelled("Particles", partBox);
                final JComboBox aimBox = new JComboBox(AlcEmit.AIMS);
                aimBox.setSelectedItem(l.aim);
                aimBox.setToolTipText("Where they head: out from the stroke (both sides), up, down, along the way you drew, or any way");
                aimBox.addActionListener(new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        l.aim = (String) aimBox.getSelectedItem();
                        changed();
                    }
                });
                labelled("Aim", aimBox);
            }
            if ("contours".equals(l.type)) {
                final JComboBox fieldBox = new JComboBox(AlcContours.FIELDS);
                fieldBox.setSelectedItem(l.field);
                fieldBox.setToolTipText("What the lines trace. lines: straight lines across the band, at Angle. rings: rings round the stroke's middle. "
                        + "follow: lines that follow the stroke. ridge: a hill along the stroke (or in a loop) drawn like a survey map. "
                        + "Moire lays a second, turned set on top");
                fieldBox.addActionListener(new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        l.field = (String) fieldBox.getSelectedItem();
                        changed();
                    }
                });
                labelled("Field", fieldBox);
            }
            final String none = "(none)";
            List<String> ts = new ArrayList<String>();
            ts.add(none);
            ts.addAll(AlcGrain.names());
            if (l.texture.length() > 0 && !ts.contains(l.texture)) {
                ts.add(l.texture);
            }
            final JComboBox texBox = new JComboBox(ts.toArray());
            texBox.setSelectedItem(l.texture.length() == 0 ? none : l.texture);
            texBox.setToolTipText("A greyscale grain the layer is painted through, pinned to the canvas. Pictures from textures/grain, "
                    + "and Texture Fill's pictures (fill/). A missing picture draws plain colour");
            texBox.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    Object o = texBox.getSelectedItem();
                    String t = o == null || none.equals(o) ? "" : o.toString();
                    if (!t.equals(l.texture)) {
                        l.texture = t;
                        changed();
                        showItem();
                    }
                }
            });
            JButton addTex = new JButton("Add texture...");
            addTex.setToolTipText("Copy pictures into textures/grain (centre square, 256 px, used as greyscale)");
            addTex.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    java.io.File[] added = AlcGrain.add(AlcBrushLabWindow.this);
                    if (added != null && added.length > 0) {
                        l.texture = added[0].getName();
                        changed();
                    }
                    showItem();
                }
            });
            JPanel texRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 0, 0));
            texRow.add(texBox);
            texRow.add(Box.createHorizontalStrut(6));
            texRow.add(addTex);
            combos.put("Texture", texBox);
            labelled("Texture", texRow);
            final JComboBox shadeBox = new JComboBox(AlcRecipe.SHADINGS);
            shadeBox.setRenderer(new javax.swing.DefaultListCellRenderer() {

                @Override
                public java.awt.Component getListCellRendererComponent(javax.swing.JList list, Object value, int index, boolean sel, boolean focus) {
                    return super.getListCellRendererComponent(list, "oil".equals(value) ? "oil slick" : value, index, sel, focus);
                }
            });
            shadeBox.setSelectedItem(l.shading);
            shadeBox.setToolTipText("flat: plain colour. metal: a chrome bevel, lit by the Stroke light (Effects), the light moving with the music. "
                    + "glass: see-through, bending what's under it, rippling on the kick. "
                    + "oil slick: a bevel with the rainbow of oil on a wet street, swirling with the bass (Film in Effects). Drawn by the graphics card: "
                    + "Flat on the processor, in saved pictures and in SVG");
            shadeBox.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    String v = (String) shadeBox.getSelectedItem();
                    if (v != null && !v.equals(l.shading)) {
                        l.shading = v;
                        changed();
                        showItem();
                    }
                }
            });
            labelled("Shading", shadeBox);
            if (!AlcGpu.isWanted()) {
                labelled("", new JLabel("<html><small>Shading shows with Draw with: Graphics card</small></html>"));
            }
            for (String k : AlcRecipe.labOrder(l.type)) {   // the family's own options, then the shared ones in one order
                if ("seek".equals(k) && !"threads".equals(l.form)) {
                    continue;   // only Threads seek other strokes
                }
                if ("cells".equals(l.type) && ("focus".equals(k) && !"voronoi".equals(l.pattern)
                        || "width".equals(k) && "fill".equals(l.cellStyle) || "angle".equals(k) && "voronoi".equals(l.pattern))) {
                    continue;   // Focus only for voronoi, Width only for lines, Angle only for tilings
                }
                if ("contours".equals(l.type) && "angle".equals(k) && !"lines".equals(l.field)) {
                    continue;   // only straight lines have an angle
                }
                if ("emit".equals(l.type)) {
                    boolean flowing = "drawing".equals(l.emitOn) || "steady".equals(l.emitOn);
                    if ("rate".equals(k) && !flowing || "amount".equals(k) && flowing || "stretch".equals(k) && !"sparks".equals(l.particle)
                            || "spin".equals(k) && !"stamps".equals(l.particle)) {
                        continue;   // Rate for a flow, Amount for hits, Stretch for sparks, Spin for stamps
                    }
                }
                if ("depth".equals(k) && "flat".equals(l.shading)) {
                    continue;   // only for Metal and Glass
                }
                if (l.texture.length() == 0 && ("grain".equals(k) || "strength".equals(k) || "grainx".equals(k) || "grainy".equals(k))) {
                    continue;   // only with a texture
                }
                if ("swapfade".equals(k) || "slidespeed".equals(k)) {
                    continue;   // they are under Swap on and Slide
                }
                if ("gradstart".equals(k) && !usesGradient(l.colour)) {
                    continue;   // only when the colour runs along or across the gradient
                }
                setting("L" + (li + 1) + "." + k);
            }
        }
        moreRow();
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row++;
        c.weighty = 1;
        settings.add(Box.createGlue(), c);
        settings.revalidate();
        settings.repaint();
    }

    /** A colour rule as the Lab shows it: mine and second are Primary and Secondary */
    /** Colour alternate 1 or 2 */
    static boolean isAlt(String rule) {
        return "alt1".equals(rule) || "alt2".equals(rule);
    }

    /** Slide, and once it is on its way and speed: they move a gradient that runs there and back */
    private void slide(final AlcRecipe.Layer l, String pre) {
        final JComboBox by = new JComboBox(AlcLab.SLIDES);
        by.setSelectedItem(l.slide);
        by.setToolTipText("The gradient travels along the layer, on finished strokes too: steadily with time, a step on every beat, or pushed by the bass or the kick");
        by.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                boolean was = l.slides();
                l.slide = (String) by.getSelectedItem();
                changed();
                if (was != l.slides()) {
                    showItem();   // its way and speed come or go
                }
            }
        });
        labelled("Slide", by);
        if (l.slides()) {
            final JComboBox way = new JComboBox(AlcLab.SLIDE_WAYS);
            way.setSelectedItem(l.slideWay);
            way.setToolTipText("One way: like light running along the line. Back and forth: it turns round after each there-and-back");
            way.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    l.slideWay = (String) way.getSelectedItem();
                    changed();
                }
            });
            labelled("Slide way", way);
            final JComboBox sync = new JComboBox(AlcLab.SLIDE_SYNCS);
            sync.setSelectedItem(l.slideSync);
            sync.setToolTipText("In step: every stroke that slides this way at this speed shows the same place at the same time. Each its own: it starts when you draw it");
            sync.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    l.slideSync = (String) sync.getSelectedItem();
                    changed();
                }
            });
            labelled("Slide sync", sync);
            setting(pre + "slidespeed");
        }
    }

    /** a colour rule with two ends that Swap on can swap */
    static boolean swapsColours(String rule) {
        return !AlcRecipe.isPalette(rule) && !"spectrum".equals(rule);
    }

    /** a colour rule Gradient start moves: along, across or Follow shape */
    static boolean usesGradient(String rule) {
        return "along".equals(rule) || "across".equals(rule) || "inward".equals(rule);
    }

    static String colourLabel(String rule) {
        if ("mine".equals(rule)) {
            return "Primary";
        } else if ("second".equals(rule)) {
            return "Secondary";
        } else if ("alt1".equals(rule)) {
            return "Colour alternate 1";
        } else if ("alt2".equals(rule)) {
            return "Colour alternate 2";
        } else if ("inward".equals(rule)) {
            return "Follow shape";
        } else if ("palette".equals(rule)) {
            return "palette strip";
        }
        return rule;
    }

    private static final String[] START_NAMES = {"At once", "On the beat", "On the bar"};
    /** Keep's note: what it keeps, and a warning past KEEP_HEAVY */
    private JLabel lifeNote;

    /** Life (Over time): Keep - the brush keeps its last strokes, one more dissolves its oldest (AlcStrokeKeep) */
    private void showLife() {
        heading("Life: what happens to this brush's strokes over time");
        setting("life.keep");
        lifeNote = new JLabel();
        labelled("", lifeNote);
        final JSlider ks = sliders.get("life.keep");
        if (ks != null) {
            ks.addChangeListener(new ChangeListener() {

                public void stateChanged(ChangeEvent e) {
                    // after the slider's own listener has set the value
                    javax.swing.SwingUtilities.invokeLater(new Runnable() {

                        public void run() {
                            updateLifeNote();
                        }
                    });
                }
            });
        }
        setting("life.dissolve");
        final JComboBox start = new JComboBox(START_NAMES);
        start.setSelectedIndex(Math.max(0, AlcRecipe.indexOf(AlcRecipe.LIFE_STARTS, w.lifeStart)));
        start.setToolTipText("When a stroke over Keep starts to dissolve: at once, or on the next beat or bar, "
                + "so the canvas lets go in time with the music");
        start.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (quiet) {
                    return;
                }
                w.lifeStart = AlcRecipe.LIFE_STARTS[Math.max(0, start.getSelectedIndex())];
                changed();
            }
        });
        labelled("Start", start);
        updateLifeNote();

        heading("Hush: this brush's strokes grey and dim when the music thins");
        setting("life.grey");
        setting("life.dim");
        final JComboBox listen = new JComboBox(LISTEN_NAMES);
        listen.setSelectedIndex(Math.max(0, AlcRecipe.indexOf(AlcRecipe.LIFE_LISTENS, w.lifeListen)));
        listen.setToolTipText("Quiet parts: when the music gets quieter than it has been lately. "
                + "Breakdowns: when the drop detector finds a breakdown. Both: either");
        listen.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (quiet) {
                    return;
                }
                w.lifeListen = AlcRecipe.LIFE_LISTENS[Math.max(0, listen.getSelectedIndex())];
                changed();
            }
        });
        labelled("Listen", listen);
        setting("life.when");
        setting("life.ease");
        final JCheckBox hold = new JCheckBox("Hold still while hushed");
        hold.setSelected(w.lifeHold);
        hold.setToolTipText("While the music is hushed, this brush's strokes stop moving with their Live wires and Flow, "
                + "and pick up again when it comes back. Only this brush: the rest of the canvas keeps moving");
        hold.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (quiet) {
                    return;
                }
                w.lifeHold = hold.isSelected();
                changed();
            }
        });
        labelled("Hold", hold);

        heading("Breathe: this brush's strokes pulse with the music, each round its own centre");
        setting("life.swell");
        setting("life.kick");
        setting("life.wobble");
        setting("life.flicker");
        setting("life.stagger");

        heading("Ripple: this brush's strokes push the ink floating in the canvas fluid, and it swings back");
        setting("life.ripbass");
        setting("life.ripkick");
        setting("life.rippen");
        setting("life.ripback");
        setting("life.riprings");
        setting("life.ripspread");
        setting("life.ripstir");

        heading("Age colour: older strokes move to their end colour as newer ones arrive");
        setting("life.trail");
        setting("life.agefade");
        final JComboBox path = new JComboBox(new String[]{"Straight across", "Round the colour wheel"});
        path.setSelectedIndex(Math.max(0, AlcRecipe.indexOf(AlcRecipe.AGE_PATHS, w.agePath)));
        path.setToolTipText("How the colour travels from the one drawn to the end colour (the Secondary colour at the time): "
                + "straight across, or forward round the colour wheel - red, yellow, green, blue");
        path.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (quiet) {
                    return;
                }
                w.agePath = AlcRecipe.AGE_PATHS[Math.max(0, path.getSelectedIndex())];
                changed();
            }
        });
        labelled("Age path", path);
        final JComboBox clock = new JComboBox(new String[]{"Only when you draw", "Also every beat", "Also every bar"});
        clock.setSelectedIndex(Math.max(0, AlcRecipe.indexOf(AlcRecipe.AGE_CLOCKS, w.ageClock)));
        clock.setToolTipText("Strokes age a step each time you draw another with this brush; with a beat or bar they also age "
                + "a step on every beat or bar, so the colours drift with the music while you aren't drawing");
        clock.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (quiet) {
                    return;
                }
                w.ageClock = AlcRecipe.AGE_CLOCKS[Math.max(0, clock.getSelectedIndex())];
                changed();
            }
        });
        labelled("Age clock", clock);

        heading("Ghosts: two coloured copies of each shape pull apart with the music");
        setting("life.split");
        setting("life.snap");
        setting("life.turn");
        setting("life.fringe");
        final JCheckBox pitch = new JCheckBox("Colours follow the pitch");
        pitch.setSelected(w.ghostPitch);
        pitch.setToolTipText("The copies take the hue of the music's pitch and its opposite. Off: red and cyan");
        pitch.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (quiet) {
                    return;
                }
                w.ghostPitch = pitch.isSelected();
                changed();
            }
        });
        labelled("Ghost pitch", pitch);

        heading("Wear: this brush's strokes crumble, thin and fade away over some bars");
        setting("life.wear");
        setting("life.crumble");
        setting("life.thin");
        setting("life.chip");
    }

    private static final String[] LISTEN_NAMES = {"Quiet parts", "Breakdowns", "Both"};

    private void updateLifeNote() {
        if (lifeNote == null) {
            return;
        }
        lifeNote.setText(lifeNote(w.get("life.keep"), !w.wiresFor("life.keep").isEmpty()));
        lifeNote.setForeground(w.get("life.keep") > AlcRecipe.KEEP_HEAVY ? new java.awt.Color(0xB0, 0x60, 0x00) : java.awt.Color.GRAY);
    }

    /** what Keep does at this value (shown under it) */
    static String lifeNote(float keep, boolean wired) {
        int k = AlcRecipe.keepCount(keep);
        if (k == 0) {
            return wired ? "Keep is wired: each stroke's wire says how many stay (0 keeps them all)"
                    : "Keep is off: every stroke of this brush stays. Only this brush's strokes ever count";
        }
        String s = "The last " + k + " strokes of this brush stay; one more dissolves the oldest. Other brushes are never touched";
        if (Math.round(keep) < AlcRecipe.KEEP_MIN) {
            s = "Keeps 3 (the fewest). " + s;
        }
        if (keep > AlcRecipe.KEEP_HEAVY) {
            s = "<html>" + s + "<br><b>More than " + AlcRecipe.KEEP_HEAVY + " kept: overkill for most sets.</b> "
                    + "Every kept stroke is drawn each frame, and moving ones (Live wires, Flow) are worked out each frame,<br>"
                    + "so " + k + " of them cost up to " + k + " times one. Fine if this is the only brush on the canvas</html>";
        }
        return s;
    }

    String lifeNoteText() {
        return lifeNote == null ? "" : lifeNote.getText();
    }

    /** Flow: after the pen lifts the stroke drifts in a flow field, then eases to a stop (AlcFlow) */
    private void showFlow() {
        heading("Flow: after the pen lifts, the stroke drifts, then eases to a stop");
        final JComboBox source = new JComboBox(FLOW_NAMES);
        source.setSelectedIndex(Math.max(0, AlcRecipe.indexOf(AlcFlow.SOURCES, w.flowSource)));
        source.setToolTipText("Turbulence: swirls that never bunch up. Whirlpool: a spinning eddy round the stroke. "
                + "Rise: lifts like smoke. Canvas fluid: one fluid shared by the whole canvas; your pen stirs it, and strokes "
                + "already drawn swirl in the wake of new ones. Driftwood: the stroke floats in the canvas fluid as one solid piece - "
                + "carried and turned, never bent - that the ink flows round and other pieces bump into. Flag: held at one end, the stroke bends and waves in its own wind and the canvas fluid, keeping its length. Every layer flows with it (its Follow says how much)");
        source.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (quiet) {
                    return;
                }
                w.flowSource = AlcFlow.SOURCES[Math.max(0, source.getSelectedIndex())];
                changed();
                showItem();
            }
        });
        labelled("Source", source);
        int src = Math.max(0, AlcRecipe.indexOf(AlcFlow.SOURCES, w.flowSource));
        if (src == AlcFlow.OFF) {
            JLabel off = new JLabel("No flow: the stroke stays where you draw it. Pick a Source to make it drift.");
            labelled("", off);
            return;
        }
        final JComboBox walls = new JComboBox(WALL_NAMES);
        walls.setSelectedIndex(Math.max(0, AlcRecipe.indexOf(AlcFlow.WALLS, w.walls)));
        walls.setToolTipText("Canvas edge: the stroke can't flow off the canvas, it slides along the edge or bounces off it. "
                + "Shapes: what's already drawn is a wall - a filled shape is solid, an outline is a wall line, so a drawn box is a "
                + "container. Draw a box, then draw inside it. A gap in the box lets it leak out");
        walls.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (quiet) {
                    return;
                }
                w.walls = AlcFlow.WALLS[Math.max(0, walls.getSelectedIndex())];
                changed();
                showItem();
            }
        });
        labelled("Walls", walls);
        boolean drift = src == AlcFlow.DRIFT;
        if (src == AlcFlow.FLAG) {
            showFlag();
            return;
        }
        if (drift) {
            // a solid piece: it doesn't swirl itself, the fluid carries it
            setting("flow.weight");
            setting("flow.spin");
        } else {
            setting("flow.strength");
            setting("flow.size");
        }
        if (src == AlcFlow.TURBULENCE || src == AlcFlow.RISE) {
            setting("flow.detail");
        }
        if (src != AlcFlow.WHIRLPOOL && !drift) {
            setting("flow.change");
        }
        if (AlcFlow.fluid(src)) {
            setting("flow.curl");
            setting("flow.thickness");
            setting("flow.stir");
        }
        setting("flow.time");
        setting("flow.easeout");
        if (drift) {
            // pieces always bump each other; Push: how hard a floating piece shoves the water
            setting("flow.bounce");
            setting("flow.push");
        } else {
            if (!"off".equals(w.walls)) {
                setting("flow.bounce");
                setting("flow.gap");
            }
            if ("shapes".equals(w.walls) || "both".equals(w.walls)) {
                setting("flow.push");
            }
        }
    }

    /** Flag: which end is held, its own wind, how it bends; the canvas fluid it sits in; how long it waves */
    private void showFlag() {
        final JComboBox pin = new JComboBox(PIN_NAMES);
        pin.setSelectedIndex(Math.max(0, AlcRecipe.indexOf(AlcFlag.PINS, w.pin)));
        pin.setToolTipText("Start: held where you started the stroke, the rest waves. End: held where you lifted the pen. "
                + "Both ends: held at both, it swings and bows between them like a rope or a banner");
        pin.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (quiet) {
                    return;
                }
                w.pin = AlcFlag.PINS[Math.max(0, pin.getSelectedIndex())];
                changed();
            }
        });
        labelled("Pinned at", pin);
        setting("flow.wind");
        setting("flow.angle");
        setting("flow.flutter");
        setting("flow.stiffness");
        setting("flow.droop");
        setting("flow.weight");
        setting("flow.curl");
        setting("flow.thickness");
        setting("flow.stir");
        setting("flow.time");
        setting("flow.easeout");
    }

    private static final String[] PIN_NAMES = {"Start", "End", "Both ends"};

    private void heading(String text) {
        JLabel h = new JLabel(text);
        h.setFont(h.getFont().deriveFont(java.awt.Font.BOLD));
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row++;
        c.gridwidth = 4;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(2, 4, 6, 4);
        settings.add(h, c);
    }

    private static String fillKey(String label) {
        for (String[] r : FILL_ROWS) {
            if (r[1].equals(label)) {
                return r[0];
            }
        }
        return null;
    }

    private void labelled(String label, Component comp) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(2, 4, 2, 4);
        JLabel name = new JLabel(label);
        String key = "Fill".equals(label) ? "fill" : layerPrefix.length() == 0 && fillKey(label) != null ? "toolbar." + fillKey(label) : layerPrefix.length() == 0 ? null
                : "Colour".equals(label) ? layerPrefix + "colour" : "Gradient".equals(label) ? layerPrefix + "gradient"
                : "Colours".equals(label) ? layerPrefix + "alts" : "Shape".equals(label) ? layerPrefix + "shape"
                : "Style".equals(label) ? layerPrefix + "style" : "Form".equals(label) ? layerPrefix + "form"
                : "Toward".equals(label) ? layerPrefix + "toward"
                : "Pattern".equals(label) ? layerPrefix + "pattern" : "Cells as".equals(label) ? layerPrefix + "cellstyle"
                : "Field".equals(label) ? layerPrefix + "field"
                : "Emit on".equals(label) ? layerPrefix + "emiton" : "Particles".equals(label) ? layerPrefix + "particle"
                : "Aim".equals(label) ? layerPrefix + "aim" : "Texture".equals(label) ? layerPrefix + "texture"
                : "Nib".equals(label) ? layerPrefix + "nib" : "Pick".equals(label) ? layerPrefix + "pick" : "Ping pong".equals(label) ? layerPrefix + "pingpong" : "Slide".equals(label) ? layerPrefix + "slide" : "Slide way".equals(label) ? layerPrefix + "slideway" : "Slide sync".equals(label) ? layerPrefix + "slidesync" : "Swap on".equals(label) ? layerPrefix + "swap"
                : "Shading".equals(label) ? layerPrefix + "shading" : null;
        if (key != null) {
            nameMenu(name, key);
        }
        settings.add(name, c);
        if (comp instanceof JComboBox) {
            combos.put(label, (JComboBox) comp);
        }
        c.gridx = 1;
        c.gridwidth = 3;
        settings.add(comp, c);
        row++;
    }

    private static final String[][] FILL_ROWS = {{"angle", "Fill angle", "Fills: the direction marks are laid in rows, and gradients run (degrees; 0 = left to right)"},
        {"rows", "Rows", "Fills: how far apart the rows of lines, dots and stamps are (px)"},
        {"gap", "Gap", "Tap fills: openings in your lines up to about twice this wide still count as closed (px)"},
        {"outline", "Outline", "Loop fills: also draw the brush along the loop's edge"},
        {"steps", "Steps", "Colour steps in gradients: marks' colours, bands of three or more colours, fills"}};

    /** the ticks and sliders of the brush's own Fill settings now showing */
    private final Map<String, JCheckBox> fillOwn = new HashMap<String, JCheckBox>();
    private final Map<String, JSlider> fillSliders = new HashMap<String, JSlider>();

    /** One of the toolbar's Fill settings: ticked, this brush has its own */
    private void fillRow(final String k) {
        String[] t = null;
        for (String[] r : FILL_ROWS) {
            t = r[0].equals(k) ? r : t;
        }
        final float[] g = AlcRecipe.toolbarRange(k);
        final boolean outline = "outline".equals(k);
        boolean own = w.toolbar.containsKey(k);
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.X_AXIS));
        final JCheckBox tick = new JCheckBox("own", own);
        tick.setToolTipText("<html>Ticked: this brush has its own " + t[1] + ", saved with it.<br>Not ticked: whatever the toolbar's " + t[1] + " says.</html>");
        tick.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (tick.isSelected()) {
                    w.toolbar.put(k, outline ? 1 : g[2]);
                } else {
                    w.toolbar.remove(k);
                }
                changed();
                showItem();
            }
        });
        fillOwn.put(k, tick);
        p.add(tick);
        if (outline) {
            final JCheckBox on = new JCheckBox("on", own && w.toolbar.get(k) > 0);
            on.setToolTipText(t[2]);
            on.setEnabled(own);
            on.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    w.toolbar.put(k, on.isSelected() ? 1f : 0f);
                    changed();
                }
            });
            p.add(on);
        } else {
            final JSlider s = new JSlider((int) g[0], (int) g[1], Math.round(own ? w.toolbar.get(k) : g[2]));
            s.setToolTipText(t[2]);
            s.setPreferredSize(new Dimension(240, s.getPreferredSize().height));
            s.addChangeListener(new ChangeListener() {

                public void stateChanged(ChangeEvent e) {
                    if (tick.isSelected() && w.toolbar.get(k) != s.getValue()) {
                        w.toolbar.put(k, (float) s.getValue());
                        changed();
                    }
                }
            });
            JTextField value = AlcSliderBox.attach(s, g[0], g[1], g[2], true, new AlcSliderBox.Value() {

                public float get() {
                    return s.getValue();
                }

                public void set(float v) {
                    s.setValue(Math.round(v));
                }
            });
            fillSliders.put(k, s);
            s.setEnabled(own);
            value.setEnabled(own);
            p.add(s);
            p.add(value);
            if (!own) {
                JLabel l = new JLabel("  (toolbar)");
                l.setEnabled(false);
                p.add(l);
            }
        }
        labelled(t[1], p);
    }

    boolean hasFill(String k) {
        return fillOwn.containsKey(k);
    }

    void ownFill(String k, boolean on) {
        if (fillOwn.get(k).isSelected() != on) {
            fillOwn.get(k).doClick();
        }
    }

    void fillValue(String k, int v) {
        fillSliders.get(k).setValue(v);
    }

    private void setting(final String key) {
        final AlcRecipe.Range g = AlcRecipe.range(key);
        String family = familyOf(key);
        if (family != null && !key.endsWith(".swapfade") && !key.endsWith(".slidespeed") && !AlcRecipe.isKeyOption(family, AlcRecipe.base(key))) {
            boolean inUse = Math.abs(w.get(key) - g.def) > 1e-4f || !w.wiresFor(key).isEmpty() || w.pins.contains(key);
            if (!inUse) {
                hideable++;
                if (!more) {
                    hidden++;   // waits under More
                    return;
                }
            }
        }
        final JSlider s = new JSlider(0, STEPS, Math.round((w.get(key) - g.min) / (g.max - g.min) * STEPS));
        s.setToolTipText(g.tip);
        s.setPreferredSize(new Dimension(260, s.getPreferredSize().height));
        s.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                float v = g.min + (g.max - g.min) * s.getValue() / STEPS;
                if (g.max - g.min >= 20) {
                    v = Math.round(v);
                } else {
                    v = Math.round(v * 10) / 10f;
                }
                w.set(key, v);
                changed();
            }
        });
        sliders.put(key, s);
        final JTextField value = AlcSliderBox.attach(s, g.min, g.max, g.def, g.max - g.min >= 20, new AlcSliderBox.Value() {

            public float get() {
                return w.get(key);
            }

            public void set(float v) {
                setValue(key, v);
            }
        });
        boxes.put(key, value);
        final JButton plus = new JButton("+ wire");
        plus.setToolTipText("<html>A wire lets something move " + g.label + " while you draw: the pen (pressure, speed), "
                + "the music (Bass makes it jump on every kick), time or chance.<br>Four wires at most.</html>");
        AlcWhy.set(plus, w.wiresFor(key).size() < AlcRecipe.MAX_WIRES,
                AlcRecipe.MAX_WIRES + " wires at most: remove one to tie this to something else");
        plus.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                AlcRecipe.Wire wire = w.addWire(key, "Bass");
                if (wire != null) {
                    wire.from = 1;
                    wire.to = 2;
                    wire.live = true;
                    wire.decay = 150;
                    changed();
                    showItem();
                }
            }
        });
        wireButtons.put(key, plus);
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(4, 4, 0, 4);
        JLabel l = new JLabel(AlcRecipe.labelWithUnit(key));   // "Jitter (px)"
        l.setToolTipText(g.tip + " (right-click: pin it to the toolbar" + (variation.length() > 0 ? ", or use the base value)" : ")"));
        nameMenu(l, key);
        settings.add(l, c);
        c.gridx = 1;
        settings.add(s, c);
        c.gridx = 2;
        settings.add(value, c);
        c.gridx = 3;
        settings.add(plus, c);
        row++;
        for (AlcRecipe.Wire wire : w.wiresFor(key)) {
            wireRow(wire);
        }
    }

    private void wireRow(final AlcRecipe.Wire wire) {
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.X_AXIS));
        final JComboBox source = new JComboBox(AlcLab.sources());
        source.setSelectedItem(wire.source);
        source.setToolTipText(AlcLab.describe(wire.source));
        source.setMaximumRowCount(24);
        final JComboBox shape = new JComboBox(AlcRecipe.SHAPES);
        shape.setSelectedItem(wire.shape);
        shape.setToolTipText("How the input bends on its way: straight, ease in (slow start), ease out, smooth, step (off or on), invert");
        final JSpinner from = new JSpinner(new SpinnerNumberModel((double) wire.from, -4, 8, 0.1));
        from.setToolTipText("Times the setting when the input is at 0");
        final JSpinner to = new JSpinner(new SpinnerNumberModel((double) wire.to, -4, 8, 0.1));
        to.setToolTipText("Times the setting when the input is at 1");
        final JCheckBox live = new JCheckBox("Live", wire.live);
        live.setToolTipText("Live: keeps moving with the music after you draw. Off (Ink): decided as you draw, then fixed");
        final JSpinner decay = new JSpinner(new SpinnerNumberModel(wire.decay, 0, 2000, 50));
        decay.setToolTipText("Live hits fall away over this many milliseconds (0: follow exactly)");
        for (JSpinner sp : new JSpinner[]{from, to, decay}) {
            ((JSpinner.DefaultEditor) sp.getEditor()).getTextField().setColumns(sp == decay ? 4 : 3);
            sp.setMaximumSize(sp.getPreferredSize());
        }
        JButton remove = new JButton("x");
        remove.setToolTipText("Remove this wire");
        ActionListener a = new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                wire.source = (String) source.getSelectedItem();
                wire.shape = (String) shape.getSelectedItem();
                wire.live = live.isSelected();
                source.setToolTipText(AlcLab.describe(wire.source));
                changed();
            }
        };
        source.addActionListener(a);
        shape.addActionListener(a);
        live.addActionListener(a);
        ChangeListener ch = new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                wire.from = ((Number) from.getValue()).floatValue();
                wire.to = ((Number) to.getValue()).floatValue();
                wire.decay = ((Number) decay.getValue()).intValue();
                changed();
            }
        };
        from.addChangeListener(ch);
        to.addChangeListener(ch);
        decay.addChangeListener(ch);
        remove.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                w.wires.remove(wire);
                changed();
                showItem();
            }
        });
        p.add(new JLabel("    wire  "));
        p.add(source);
        p.add(Box.createHorizontalStrut(4));
        p.add(shape);
        p.add(new JLabel("  x "));
        p.add(from);
        p.add(new JLabel(" to "));
        p.add(to);
        p.add(Box.createHorizontalStrut(6));
        p.add(live);
        p.add(new JLabel(" fall ms "));
        p.add(decay);
        p.add(Box.createHorizontalStrut(4));
        p.add(remove);
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row++;
        c.gridwidth = 4;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(0, 4, 2, 4);
        settings.add(p, c);
    }
}
