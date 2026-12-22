/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - the Player window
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
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.Timer;

/**
 * Session > Player...: the songs in the VJ's order (drag to arrange), a pad for each, the
 * switches (Auto-play, Clear between with Fade or Cut on the beat, Loop), Next / Stop / Clear
 * and Spout. Everything here is the Player engine's; this window only shows it.
 */
final class AlcPlayerWindow extends JDialog {

    private static AlcPlayerWindow window;

    static void open() {
        if (window == null) {
            window = new AlcPlayerWindow();
        }
        window.refresh(true);
        window.setVisible(true);
        window.toFront();
    }

    static void close() {
        if (window != null) {
            window.setVisible(false);
        }
    }

    static boolean isOpen() {
        return window != null && window.isVisible();
    }

    private static final int[] BARS = {1, 2, 4};

    private final AlcPlayer player = AlcPlayer.get();
    private final DefaultListModel model = new DefaultListModel();
    private final JList list = new JList(model);
    private final JLabel status = new JLabel(" ");
    private final JCheckBox clearBetween = new JCheckBox("Clear between songs");
    private final JComboBox style = new JComboBox(new String[]{"Fade", "Cut on the beat"});
    private final JComboBox bars = new JComboBox(new String[]{"1 bar", "2 bars", "4 bars"});
    private final JCheckBox loop = new JCheckBox("Loop");
    private final Map<String, AlcSongs.Song> songs = new HashMap<String, AlcSongs.Song>();
    private boolean filling;
    private int dragFrom = -1, pressY;

    private AlcPlayerWindow() {
        super(Alchemy.window, "Player", false);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setToolTipText("Double-click (or Enter) plays a song. Drag to change the order. Right-click: MIDI pad, skip");
        list.setCellRenderer(new Row());
        list.addMouseListener(new MouseAdapter() {

            @Override
            public void mousePressed(MouseEvent e) {
                int i = list.locationToIndex(e.getPoint());
                if (javax.swing.SwingUtilities.isRightMouseButton(e) || e.isPopupTrigger()) {
                    if (i >= 0) {
                        list.setSelectedIndex(i);
                        menu((String) model.get(i), e);
                    }
                    return;
                }
                dragFrom = i;
                pressY = e.getY();
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                int to = list.locationToIndex(e.getPoint());
                // (a pen's tap wobbles a pixel or two: only a real drag moves a song)
                boolean drag = Math.abs(e.getY() - pressY) > AlcTap.SLOP;
                if (drag && dragFrom >= 0 && to >= 0 && to != dragFrom && javax.swing.SwingUtilities.isLeftMouseButton(e)) {
                    player.move(dragFrom, to);
                    list.setSelectedIndex(to);
                } else if (!drag && AlcTap.doubleTap(e)) {   // (on release: a pen's tap sends no click)
                    playSelected();
                }
                dragFrom = -1;
            }
        });
        list.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "play");
        list.getActionMap().put("play", new javax.swing.AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                playSelected();
            }
        });
        JScrollPane scroll = new JScrollPane(list);
        scroll.setPreferredSize(new java.awt.Dimension(460, 260));

        // the switches
        clearBetween.setToolTipText("When the song changes, clear the screen first (on the next bar line)");
        style.setToolTipText("Fade: the old picture dissolves while the next song draws. Cut on the beat: wait for the bar line, cut there");
        bars.setToolTipText("How long the fade takes");
        loop.setToolTipText("After the last song, auto-play starts again from the top");
        ActionListener switches = new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (filling) {
                    return;
                }
                player.setClearBetween(clearBetween.isSelected());
                player.setStyle(style.getSelectedIndex() == 1 ? AlcPlayer.STYLE_CUT : AlcPlayer.STYLE_FADE);
                player.setFadeBars(BARS[Math.max(0, bars.getSelectedIndex())]);
                player.setLoop(loop.isSelected());
            }
        };
        clearBetween.addActionListener(switches);
        style.addActionListener(switches);
        bars.addActionListener(switches);
        loop.addActionListener(switches);
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        top.add(player.autoPlayButton);
        top.add(clearBetween);
        top.add(style);
        top.add(bars);
        top.add(loop);

        // arrange
        JButton up = new JButton("Up"), down = new JButton("Down");
        up.setToolTipText("Move the selected song up the order");
        down.setToolTipText("Move the selected song down the order");
        up.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                nudge(-1);
            }
        });
        down.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                nudge(1);
            }
        });
        JPanel side = new JPanel();
        side.setLayout(new javax.swing.BoxLayout(side, javax.swing.BoxLayout.Y_AXIS));
        side.add(up);
        side.add(down);

        // the pads and Spout
        JButton spoutOptions = new JButton(AlcSpout.outputName() + " options...");
        spoutOptions.setToolTipText("Transparent, premultiplied alpha, 1920x1080, frame rate, NDI - the same options as the toolbar's " + AlcSpout.outputName() + " button");
        spoutOptions.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                player.openSpoutOptions();
            }
        });
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        bottom.add(player.nextButton);
        bottom.add(player.stopButton);
        bottom.add(player.clearButton);
        bottom.add(new JLabel("    "));
        bottom.add(player.spoutButton);
        bottom.add(spoutOptions);
        JLabel hint = new JLabel("Right-click any button or song to learn a MIDI pad for it");
        hint.setForeground(Color.GRAY);
        JPanel south = new JPanel(new BorderLayout());
        south.add(bottom, BorderLayout.NORTH);
        south.add(status, BorderLayout.CENTER);
        south.add(hint, BorderLayout.SOUTH);

        JPanel p = new JPanel(new BorderLayout(6, 6));
        p.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        p.add(top, BorderLayout.NORTH);
        p.add(scroll, BorderLayout.CENTER);
        p.add(side, BorderLayout.EAST);
        p.add(south, BorderLayout.SOUTH);
        setContentPane(p);
        pack();
        setLocationRelativeTo(Alchemy.window);

        player.addListener(new Runnable() {

            public void run() {
                if (isVisible()) {
                    refresh(false);
                }
            }
        });
        new Timer(250, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (isVisible()) {
                    status.setText(player.status());
                    list.repaint();
                }
            }
        }).start();
    }

    /** Show the engine's state; all = also re-read the Songs folder (titles, lengths) */
    private void refresh(boolean all) {
        List<String> order = player.order();
        if (all || songs.size() != order.size()) {
            songs.clear();
            for (AlcSongs.Song s : AlcSongs.library()) {
                String n = s.file.getName();
                songs.put(n.substring(0, n.length() - AlcSongs.EXT.length()), s);
            }
        }
        filling = true;
        try {
            Object sel = list.getSelectedValue();
            model.clear();
            for (String f : order) {
                model.addElement(f);
            }
            if (sel != null) {
                list.setSelectedValue(sel, false);
            }
            clearBetween.setSelected(player.isClearBetween());
            style.setSelectedIndex(AlcPlayer.STYLE_CUT.equals(player.getStyle()) ? 1 : 0);
            int b = player.getFadeBars();
            bars.setSelectedIndex(b == 1 ? 0 : b == 4 ? 2 : 1);
            bars.setEnabled(!AlcPlayer.STYLE_CUT.equals(player.getStyle()));
            loop.setSelected(player.isLoop());
        } finally {
            filling = false;
        }
        status.setText(player.status());
    }

    private void playSelected() {
        Object f = list.getSelectedValue();
        if (f != null) {
            player.play((String) f);
        }
    }

    private void nudge(int by) {
        int i = list.getSelectedIndex();
        if (i < 0 || i + by < 0 || i + by >= model.size()) {
            return;
        }
        player.move(i, i + by);
        list.setSelectedIndex(i + by);
    }

    private void menu(final String file, MouseEvent e) {
        JPopupMenu m = new JPopupMenu();
        JMenuItem play = new JMenuItem("Play \"" + file + "\"");
        play.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent ev) {
                player.play(file);
            }
        });
        m.add(play);
        Integer id = AlcMidiMap.get().getBinding(AlcPlayer.padKey(file));
        JMenuItem learn = new JMenuItem(id == null ? "Learn MIDI pad..." : "Learn MIDI pad again... (now " + AlcMidi.describe(id) + ")");
        learn.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent ev) {
                AlcMidiMap.get().learn(AlcPlayer.padKey(file), list);
            }
        });
        m.add(learn);
        final JCheckBoxMenuItem skip = new JCheckBoxMenuItem("Skip in auto-play", player.skipped().contains(file));
        skip.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent ev) {
                player.setSkipped(file, skip.isSelected());
            }
        });
        m.add(skip);
        m.show(list, e.getX(), e.getY());
    }

    /** One song: number, title, length, its pad; the playing one marked, the next one noted */
    private final class Row extends DefaultListCellRenderer {

        @Override
        public Component getListCellRendererComponent(JList l, Object value, int index, boolean sel, boolean focus) {
            String f = (String) value;
            AlcSongs.Song s = songs.get(f);
            Integer id = AlcMidiMap.get().getBinding(AlcPlayer.padKey(f));
            String playing = player.playing(), next = player.upNext();
            Set<String> skipped = player.skipped();
            StringBuilder b = new StringBuilder();
            b.append(f.equals(playing) ? "> " : "   ").append(index + 1).append("   ").append(s == null ? f : s.title);
            if (s != null) {
                b.append("   ").append(s.lengthText());
            }
            if (id != null) {
                b.append("   [").append(AlcMidi.describe(id)).append(']');
            }
            if (f.equals(next) && !f.equals(playing)) {
                b.append("   (up next)");
            }
            if (skipped.contains(f)) {
                b.append("   (skipped)");
            }
            super.getListCellRendererComponent(l, b.toString(), index, sel, focus);
            if (skipped.contains(f) && !sel) {
                setForeground(Color.GRAY);
            }
            if (f.equals(playing)) {
                setFont(getFont().deriveFont(java.awt.Font.BOLD));
            }
            return this;
        }
    }
}
