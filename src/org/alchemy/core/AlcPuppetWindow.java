/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import javax.swing.TransferHandler;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;

/** Session > Puppet Layers...: SVG parts to draw on, how they hang together, and what the music does with them */
final class AlcPuppetWindow extends AlcPanelDialog {

    private static AlcPuppetWindow window;
    private final AlcPuppets u = AlcPuppets.get();
    private final AlcPuppetNodes nodes = new AlcPuppetNodes();
    private final JToggleButton[] modes = new JToggleButton[AlcPuppets.MODES.length];
    private final JComboBox paintOn = new JComboBox();
    private final JToggleButton hide = new JToggleButton("Hide layers"), still = new JToggleButton("Hold still"), symmetry = new JToggleButton("Symmetry");
    private final AlcPuppetLayers layers = new AlcPuppetLayers();
    private final AlcNodeSide side = new AlcNodeSide();
    private final AlcPuppetSide about = new AlcPuppetSide(nodes, side);
    private AlcSubSlider movement;
    private AlcPuppet shown;
    /** the list of nodes, at the left end of the bar */
    private final AlcNodeAdd add;
    private boolean filling;

    static boolean isOpen() {
        return window != null && window.isPresent();
    }

    static void open() {
        if (window == null) {
            window = new AlcPuppetWindow();
        }
        window.refresh();
        window.setVisible(true);
        window.toFront();
    }

    private AlcPuppetWindow() {
        super(Alchemy.window, "Puppet Layers", "puppets");
        JPanel bar = new JPanel(new AlcWrapLayout(FlowLayout.LEFT, 5, 4));
        add = new AlcNodeAdd(new AlcNodeBrowser(new AlcNodeBrowser.To() {

            public void over(AlcNodeBrowser.Line l, Component from, java.awt.Point p) {
                nodes.over(l, SwingUtilities.convertPoint(from, p, nodes));
            }

            public void drop(AlcNodeBrowser.Line l, Component from, java.awt.Point p) {
                nodes.drop(l, SwingUtilities.convertPoint(from, p, nodes));
            }

            public void add(AlcNodeBrowser.Line l) {
                nodes.add(l);
            }
        }, new AlcNodeBrowser.Puppet(new Runnable() {

            public void run() {
                u.setMode(AlcPuppets.DRAW);
            }
        }, new Runnable() {

            public void run() {
                importSvg();
            }
        })), nodes, "Signals, what is done to them, joints and parts: click one to add it, or drag it onto the canvas or a wire. Or double-click an empty spot");
        AlcWrapLayout.follow(bar);
        bar.add(add);
        final JButton menu = new JButton("Puppet...");
        menu.setToolTipText("Ready-made puppets, your own, and files");
        menu.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                puppets().show(menu, 0, menu.getHeight());
            }
        });
        bar.add(menu);
        bar.add(button("Import SVG...", "Bring in your own pieces: every shape or group a part, or the whole file as one part", new Runnable() {

            public void run() {
                importSvg();
            }
        }));
        String[] tips = {"The pen paints with your brush, on the part under it", "Drag a part by hand: what hangs on it swings along",
            "Draw a new part on the canvas: a loop is a shape, an open line a limb. Start on a part to hang it there",
            "Tap a part, then where it should turn. Or drag the round mark"};
        javax.swing.ButtonGroup g = new javax.swing.ButtonGroup();
        for (int i = 0; i < modes.length; i++) {
            final int m = i;
            modes[i] = new JToggleButton(AlcPuppets.MODES[i]);
            modes[i].setToolTipText(tips[i]);
            modes[i].addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    u.setMode(m);
                }
            });
            g.add(modes[i]);
            bar.add(modes[i]);
            midi(modes[i], AlcPuppets.MODES[i]);
        }
        JPanel on = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));
        on.add(new JLabel("Paint on"));
        paintOn.setToolTipText("One layer alone: you see it large and still, the audience keeps seeing everything. Right-click: learn a MIDI pad for the one shown");
        paintOn.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (!filling && paintOn.getSelectedIndex() >= 0) {
                    int i = paintOn.getSelectedIndex();
                    u.paintOn(i == 0 ? AlcPuppets.WHOLE : i == 1 ? AlcPuppets.BACKGROUND : u.puppet().parts().get(i - 2).uid);
                }
            }
        });
        MouseAdapter right = new MouseAdapter() {

            @Override
            public void mousePressed(MouseEvent e) {
                if (e.isPopupTrigger() || SwingUtilities.isRightMouseButton(e)) {
                    AlcMidiMap.get().showMenu(AlcPuppets.key("Paint on: " + paintOn.getSelectedItem()), paintOn, e);
                }
            }
        };
        paintOn.addMouseListener(right);
        for (Component c : paintOn.getComponents()) {
            c.addMouseListener(right);
        }
        on.add(paintOn);
        bar.add(on);
        toggle(bar, hide, "Hide the layers from your own view too, so only the strokes show. The audience never sees these outlines", new Runnable() {

            public void run() {
                u.setHidden(hide.isSelected());
            }
        });
        toggle(bar, still, "The puppet stands still while the pen is down", new Runnable() {

            public void run() {
                u.setHoldStill(still.isSelected());
            }
        });
        toggle(bar, symmetry, "Paint one wing and the reverse appears on the other, moving with it. A part alone in the middle gets both sides across its pivot", new Runnable() {

            public void run() {
                u.setSymmetry(symmetry.isSelected());
            }
        });
        movement = new AlcSubSlider("Movement", 0, 200, 100);
        movement.setToolTipText("How much the whole puppet moves");
        movement.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                if (!filling) {
                    u.setMovement(movement.getValue());
                }
            }
        });
        midi(movement, "Movement");
        bar.add(movement);
        JButton surprise = button("Surprise wiring", "Another dance for the same parts. Undo brings the last one back", new Runnable() {

            public void run() {
                u.surprise();
            }
        });
        midi(surprise, "Surprise wiring");
        bar.add(surprise);
        bar.add(button("Tidy", "Lay the nodes out again", new Runnable() {

            public void run() {
                u.edit("Tidy nodes", null, new Runnable() {

                    public void run() {
                        u.puppet().tidy();
                    }
                });
                nodes.refit();
            }
        }));
        bar.add(button("Fit", "Show every node", new Runnable() {

            public void run() {
                nodes.fit();
            }
        }));

        JPanel main = new JPanel(new BorderLayout(0, 6));
        main.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        main.add(bar, BorderLayout.NORTH);
        main.add(nodes, BorderLayout.CENTER);
        nodes.onSelect = new Runnable() {

            public void run() {
                about.tell();
            }
        };
        nodes.onFrame = new Runnable() {

            public void run() {
                side.live();
            }
        };
        nodes.onPoint = new AlcPuppetNodes.Pointed() {

            public void at(AlcPuppet.Node n, String key) {
                about.point(n, key);
            }
        };
        layers.setMinimumSize(new java.awt.Dimension(200, 190));
        final javax.swing.JSplitPane east = new javax.swing.JSplitPane(javax.swing.JSplitPane.VERTICAL_SPLIT, true, side, layers);
        east.setBorder(BorderFactory.createEmptyBorder());
        east.setResizeWeight(1);
        east.setDividerSize(6);
        east.setPreferredSize(new java.awt.Dimension(320, 200));
        main.add(east, BorderLayout.EAST);
        addComponentListener(new java.awt.event.ComponentAdapter() {

            @Override
            public void componentHidden(java.awt.event.ComponentEvent e) {
                side.letGo();
            }
        });
        main.setTransferHandler(new TransferHandler() {

            @Override
            public boolean canImport(TransferSupport s) {
                return s.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.javaFileListFlavor);
            }

            @Override
            public boolean importData(TransferSupport s) {
                try {
                    for (Object f : (List<?>) s.getTransferable().getTransferData(java.awt.datatransfer.DataFlavor.javaFileListFlavor)) {
                        bring((File) f, true, true);
                    }
                    return true;
                } catch (Exception e) {
                    return false;
                }
            }
        });
        setContentPane(main);
        java.awt.Rectangle room = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setSize(Math.min(1180, room.width), Math.min(780, room.height));
        setLocationRelativeTo(Alchemy.window);
        u.addListener(new Runnable() {

            public void run() {
                if (isPresent()) {
                    refresh();
                }
            }
        });
    }

    private JButton button(String name, String tip, final Runnable does) {
        JButton b = new JButton(name);
        b.setToolTipText(tip);
        b.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                does.run();
            }
        });
        return b;
    }

    private void toggle(JPanel bar, final AbstractButton b, String tip, final Runnable does) {
        b.setToolTipText(tip);
        b.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                does.run();
            }
        });
        midi(b, b.getText());
        bar.add(b);
    }

    /** right-click: MIDI learn and Modulate, for the control it stands for */
    private void midi(Component c, String control) {
        Component o = u.control(AlcPuppets.key(control));
        if (o != null) {
            AlcMidiMap.get().menuFor(c, o);
        }
    }

    private void refresh() {
        filling = true;
        try {
            modes[u.mode()].setSelected(true);
            boolean active = u.active();
            modes[AlcPuppets.MOVE].setEnabled(active);
            modes[AlcPuppets.PIVOT].setEnabled(active);
            paintOn.setEnabled(active);
            hide.setSelected(u.isHidden());
            still.setSelected(u.holdsStill());
            symmetry.setSelected(u.symmetry());
            symmetry.setEnabled(active);
            layers.refresh();
            if (movement.getValue() != u.puppet().movement) {
                movement.setValue(u.puppet().movement);
            }
            List<String> names = new ArrayList<String>();
            names.add("Whole puppet");
            names.add("Background");
            int at = u.only() == AlcPuppets.WHOLE ? 0 : 1;
            for (AlcPuppet.Node n : u.puppet().parts()) {
                if (n.uid.equals(u.only())) {
                    at = names.size();
                }
                names.add(n.title());
            }
            boolean same = names.size() == paintOn.getItemCount();
            for (int i = 0; same && i < names.size(); i++) {
                same = names.get(i).equals(paintOn.getItemAt(i));
            }
            if (!same) {
                paintOn.setModel(new javax.swing.DefaultComboBoxModel(names.toArray()));
            }
            if (paintOn.getSelectedIndex() != at) {
                paintOn.setSelectedIndex(at);
            }
            AlcPuppet p = u.puppet();
            if (shown == null || shown != p && !related(shown, p)) {
                nodes.refit();
                nodes.select(-1);
            }
            shown = p;
            nodes.follow();
            about.tell();
            nodes.repaint();
        } finally {
            filling = false;
        }
    }

    /** the same puppet, one step of undo away? */
    private static boolean related(AlcPuppet a, AlcPuppet b) {
        for (AlcPuppet.Node n : a.parts()) {
            if (b.part(n.uid) != null) {
                return true;
            }
        }
        return a.nodes.isEmpty() && b.nodes.isEmpty();
    }

    // ---------------------------------------------------------------- the puppet menu and files

    private JMenuItem item(String name, String tip, boolean on, final Runnable does) {
        JMenuItem i = new JMenuItem(name);
        i.setToolTipText(tip);
        i.setEnabled(on);
        i.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                does.run();
            }
        });
        return i;
    }

    private JPopupMenu puppets() {
        JPopupMenu m = new JPopupMenu();
        for (final String s : AlcPuppetMaker.SAMPLES) {
            m.add(item(s, "A puppet to start from. The one there now comes back with Undo", true, new Runnable() {

                public void run() {
                    AlcPuppetControl.bring(AlcPuppetMaker.sample(s, Alchemy.canvas.getWidth(), Alchemy.canvas.getHeight()), s, false);
                }
            }));
        }
        m.addSeparator();
        for (final String s : AlcPuppetFiles.names()) {
            m.add(item(s, "One you saved", true, new Runnable() {

                public void run() {
                    bring(AlcPuppetFiles.named(s), true, false);
                }
            }));
        }
        m.add(item("Last puppet", "The one worked on last, kept by itself", AlcPuppetFiles.last().isFile(), new Runnable() {

            public void run() {
                bring(AlcPuppetFiles.last(), true, false);
            }
        }));
        m.add(item("Open...", "A puppet file, or a living SVG drawn on one", true, new Runnable() {

            public void run() {
                File f = choose("Open puppet", AlcPuppetFiles.folder());
                if (f != null) {
                    bring(f, true, false);
                }
            }
        }));
        m.add(item("Save as...", "Keep it in the Puppets folder. The file is an SVG any drawing app opens", u.active(), new Runnable() {

            public void run() {
                save();
            }
        }));
        m.addSeparator();
        m.add(item("Take the puppet away", "Its strokes stay where they were drawn. Undo brings it back", !u.puppet().nodes.isEmpty(), new Runnable() {

            public void run() {
                u.replace("Remove the puppet", new AlcPuppet());
            }
        }));
        return m;
    }

    private void save() {
        String n = JOptionPane.showInputDialog(this, "Name for this puppet:", "Save puppet", JOptionPane.PLAIN_MESSAGE);
        if (n == null || n.trim().length() == 0) {
            return;
        }
        File f = AlcPuppetFiles.named(n);
        if (f.exists() && JOptionPane.showConfirmDialog(this, "There is a puppet called \"" + n.trim() + "\" already. Replace it?", "Save puppet",
                JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) {
            return;
        }
        try {
            AlcPuppetFiles.save(f, u.snap());
        } catch (IOException e) {
            say("The puppet could not be saved: " + e.getMessage());
        }
    }

    private static void say(String s) {
        JOptionPane.showMessageDialog(window == null ? (Component) Alchemy.window : window, s, "Puppet Layers", JOptionPane.WARNING_MESSAGE);
    }

    private static File choose(String title, File in) {
        if (!AlcFileChooser.ready()) {
            return null;
        }
        AlcFileChooser fc = in == null ? new AlcFileChooser() : new AlcFileChooser(in);
        fc.setDialogTitle(title);
        fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("SVG (*.svg)", "svg"));
        return fc.showOpenDialog(window == null ? (Component) Alchemy.window : window) == AlcFileChooser.APPROVE_OPTION ? fc.getSelectedFile() : null;
    }

    private static File lastFolder;

    static void importSvg() {
        File f = choose("Import SVG as parts", lastFolder);
        if (f == null) {
            return;
        }
        lastFolder = f.getParentFile();
        Object[] ways = {"A part for each piece", "All of it one part", "Cancel"};
        int i = JOptionPane.showOptionDialog(window == null ? (Component) Alchemy.window : window, "How should \"" + f.getName() + "\" come in?", "Import SVG",
                JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, ways, ways[0]);
        if (i == 0 || i == 1) {
            bring(f, i == 0, true);
        }
    }

    private static void bring(File f, boolean split, boolean add) {
        try {
            AlcPuppetControl.bring(AlcPuppetFiles.open(f, split), f.getName(), add);
        } catch (Exception e) {
            say(f.getName() + " could not be opened: " + e.getMessage());
        }
    }
}
