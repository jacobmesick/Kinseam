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
import java.awt.Color;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.util.List;
import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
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
import javax.swing.JToggleButton;
import javax.swing.ListSelectionModel;
import javax.swing.Timer;

/**
 * The Songs panel: the set list (every song in the Songs folder) with Record, Play, Stop,
 * Previous and Next. Every button can be learned to a MIDI pad: right-click it, choose
 * Learn MIDI, press the pad. The pads work while the panel is closed too.
 */
final class AlcSongsPanel extends AlcPanelDialog {

    private static AlcSongsPanel INSTANCE;

    /** Made at startup (hidden) so the MIDI pads work before the panel is ever opened */
    static synchronized AlcSongsPanel get() {
        if (INSTANCE == null) {
            INSTANCE = new AlcSongsPanel();
        }
        return INSTANCE;
    }

    /** The panel if it has been made, else null (never makes it) */
    static AlcSongsPanel peek() {
        return INSTANCE;
    }

    private final DefaultListModel model = new DefaultListModel();
    private final JList list = new JList(model);
    private final JToggleButton record = new JToggleButton("Record");
    private final JButton play = new JButton("Play");
    private final JButton stop = new JButton("Stop");
    private final JButton prev = new JButton("Previous");
    private final JButton next = new JButton("Next");
    private final JButton go = new JButton("Go");
    private final JComboBox start = new JComboBox(AlcSongs.START_NAMES);
    private final JCheckBox stretch = new JCheckBox("Follow the tempo", true);
    private final JCheckBox keepShape = new JCheckBox("Keep the drawing's shape on a different canvas", true);
    private final JCheckBox autoNext = new JCheckBox("Play the next song when one ends", false);
    private final JLabel status = new JLabel(" ");
    private final JLabel info = new JLabel(" ");
    private boolean updatingRecord;

    private AlcSongsPanel() {
        super(Alchemy.window, "Songs", "songs");
        final AlcSongs songs = AlcSongs.get();

        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setVisibleRowCount(10);
        list.setCellRenderer(new DefaultListCellRenderer() {

            @Override
            public Component getListCellRendererComponent(JList l, Object v, int i, boolean sel, boolean focus) {
                super.getListCellRendererComponent(l, v, i, sel, focus);
                if (v instanceof AlcSongs.Song) {
                    AlcSongs.Song s = (AlcSongs.Song) v;
                    Integer pad = s.file == null ? null : AlcMidiMap.get().getBinding(padKey(s));
                    String extra = s.lengthText() + (s.bpm > 40 ? "  " + Math.round(s.bpm) + " BPM" : "")
                            + (s.osc.length() > 0 ? "  OSC" : "") + (pad != null ? "  MIDI " + AlcMidi.describe(pad) : "");
                    setText((i + 1) + ".  " + s.title + "    " + extra);
                    if (s == songs.getPlaying()) {
                        setFont(getFont().deriveFont(Font.BOLD));
                    }
                }
                return this;
            }
        });
        list.addListSelectionListener(new javax.swing.event.ListSelectionListener() {

            public void valueChanged(javax.swing.event.ListSelectionEvent e) {
                showInfo();
            }
        });
        list.addMouseListener(new MouseAdapter() {

            @Override
            public void mouseReleased(MouseEvent e) {
                if (AlcTap.doubleTap(e)) {   // (on release: a pen's tap sends no click)
                    playSelected();
                }
            }

            @Override
            public void mousePressed(MouseEvent e) {
                if (javax.swing.SwingUtilities.isRightMouseButton(e)) {
                    int i = list.locationToIndex(e.getPoint());
                    if (i >= 0) {
                        list.setSelectedIndex(i);
                        songMenu((AlcSongs.Song) model.get(i), e);
                    }
                }
            }
        });

        // transport
        JPanel transport = new JPanel(new GridLayout(1, 6, 4, 0));
        for (AbstractButton b : new AbstractButton[]{record, play, go, stop, prev, next}) {
            b.setFocusable(false);
            transport.add(b);
        }
        record.setToolTipText("Record what you draw, brush changes and settings - right-click to learn a MIDI pad");
        play.setToolTipText("Play the selected song (it waits for its start) - right-click to learn a MIDI pad");
        go.setToolTipText("Start the waiting song now - right-click to learn a MIDI pad");
        stop.setToolTipText("Stop playing or recording - right-click to learn a MIDI pad");
        prev.setToolTipText("Play the song before - right-click to learn a MIDI pad");
        next.setToolTipText("Play the next song - right-click to learn a MIDI pad");
        for (AbstractButton b : new AbstractButton[]{record, play, go, stop, prev, next}) {
            AlcMidiMap.get().register("Songs", b);
        }

        record.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (updatingRecord) {
                    return;
                }
                if (record.isSelected()) {
                    songs.startRecording();
                } else {
                    finishRecording();
                }
            }
        });
        play.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                playSelected();
            }
        });
        go.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (songs.isArmed()) {
                    songs.go();
                } else if (!songs.isPlaying()) {
                    // nothing waiting: play the selected song right away
                    int keep = songs.getStartMode();
                    songs.setStartMode(AlcSongs.START_GO);
                    playSelected();
                    songs.setStartMode(keep);
                    start.setSelectedIndex(keep);
                }
            }
        });
        stop.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (songs.isRecording()) {
                    record.setSelected(false);
                    finishRecording();
                }
                songs.stopPlaying();
            }
        });
        prev.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                step(-1);
            }
        });
        next.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                step(1);
            }
        });

        // options
        start.setSelectedIndex(songs.getStartMode());
        start.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                songs.setStartMode(start.getSelectedIndex());
            }
        });
        stretch.setSelected(songs.isStretch());
        stretch.setToolTipText("If the DJ plays the song a little faster or slower than when you recorded it, the drawing follows");
        stretch.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                songs.setStretch(stretch.isSelected());
            }
        });
        keepShape.setSelected(songs.isKeepShape());
        keepShape.setToolTipText("On: a song recorded on a wide canvas is centred, not stretched. Off: it fills the whole canvas.");
        keepShape.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                songs.setKeepShape(keepShape.isSelected());
            }
        });
        autoNext.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                songs.setAutoNext(autoNext.isSelected());
            }
        });
        songs.setOnFinished(new Runnable() {

            public void run() {
                step(1);
            }
        });

        JPanel startRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        startRow.add(new JLabel("Start:"));
        startRow.add(start);
        JButton learnOsc = new JButton("Learn Resolume trigger");
        learnOsc.setToolTipText("Select a song, click this, then start its clip in Resolume - that clip will start this song");
        learnOsc.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                final AlcSongs.Song s = (AlcSongs.Song) list.getSelectedValue();
                if (s == null) {
                    status.setText("Select a song first");
                    return;
                }
                status.setText("Waiting for an OSC message from Resolume (port " + AlcOscSync.get().getPort() + ")...");
                songs.learnOsc(s, new Runnable() {

                    public void run() {
                        status.setText("\"" + s.title + "\" now starts on " + s.osc);
                        list.repaint();
                        showInfo();
                    }
                });
            }
        });
        startRow.add(learnOsc);

        JPanel options = new JPanel(new GridLayout(0, 1));
        options.add(startRow);
        options.add(stretch);
        options.add(keepShape);
        options.add(autoNext);

        // files
        JPanel files = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        JButton folder = new JButton("Open Songs folder");
        folder.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                try {
                    Desktop.getDesktop().open(AlcSongs.folder().getAbsoluteFile());
                } catch (Exception ex) {
                    status.setText("The Songs folder is " + AlcSongs.folder().getAbsolutePath());
                }
            }
        });
        JButton refresh = new JButton("Refresh");
        refresh.setToolTipText("Read the Songs folder again (after copying in songs from a friend)");
        refresh.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                reload();
            }
        });
        JButton edit = new JButton("Edit...");
        edit.setToolTipText("Open the song as a timeline: delete strokes, play from any point, record new parts in");
        edit.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                AlcSongs.Song s = (AlcSongs.Song) list.getSelectedValue();
                if (s == null) {
                    status.setText("Select a song first");
                    return;
                }
                songs.stopPlaying();
                new AlcSongEditor(s, new Runnable() {

                    public void run() {
                        reload();
                    }
                }).setVisible(true);
            }
        });
        JButton rename = new JButton("Rename");
        rename.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                AlcSongs.Song s = (AlcSongs.Song) list.getSelectedValue();
                if (s == null) {
                    return;
                }
                String t = JOptionPane.showInputDialog(AlcSongsPanel.this, "Song name:", s.title);
                if (t != null && t.trim().length() > 0) {
                    s.title = t.trim();
                    try {
                        AlcSongs.save(s, s.file);
                    } catch (Exception ex) {
                        status.setText("Could not save: " + ex.getMessage());
                    }
                    list.repaint();
                }
            }
        });
        JButton delete = new JButton("Delete");
        delete.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                AlcSongs.Song s = (AlcSongs.Song) list.getSelectedValue();
                if (s == null) {
                    return;
                }
                if (JOptionPane.showConfirmDialog(AlcSongsPanel.this, "Delete \"" + s.title + "\"? It is kept in the Songs folder, under Deleted.",
                        "Delete song", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                    if (s == songs.getPlaying()) {
                        songs.stopPlaying();
                    }
                    AlcDeleted.away(s.file);
                    reload();
                }
            }
        });
        files.add(folder);
        files.add(refresh);
        files.add(edit);
        files.add(rename);
        files.add(delete);

        status.setFont(status.getFont().deriveFont(Font.BOLD));
        info.setForeground(AlcTheme.textDim());

        JPanel top = new JPanel(new BorderLayout(0, 6));
        top.add(transport, BorderLayout.NORTH);
        top.add(status, BorderLayout.CENTER);
        JPanel bottom = new JPanel(new BorderLayout(0, 4));
        bottom.add(info, BorderLayout.NORTH);
        bottom.add(options, BorderLayout.CENTER);
        bottom.add(files, BorderLayout.SOUTH);

        JPanel root = new JPanel(new BorderLayout(0, 8));
        root.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        root.add(top, BorderLayout.NORTH);
        root.add(new JScrollPane(list), BorderLayout.CENTER);
        root.add(bottom, BorderLayout.SOUTH);
        setContentPane(root);
        pack();
        setSize(Math.max(getWidth(), 560), Math.max(getHeight(), 460));
        setLocationRelativeTo(Alchemy.window);

        addComponentListener(new java.awt.event.ComponentAdapter() {

            @Override
            public void componentHidden(java.awt.event.ComponentEvent e) {
                updateStatus();
            }
        });
        songs.setOnChange(new Runnable() {

            public void run() {
                updateStatus();
                list.repaint();
            }
        });
        new Timer(200, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (songs.isRecording() || songs.isPlaying() || songs.isArmed()) {
                    updateStatus();
                }
            }
        }).start();
        reload();
        updateStatus();
    }

    // ------------------------------------------------------------ a MIDI pad per song

    /** One invisible button per song file: MIDI learning binds a pad to it, pressing plays the song */
    private final java.util.Map<String, JButton> songPads = new java.util.HashMap<String, JButton>();

    private static String padKey(AlcSongs.Song s) {
        return "Songs/" + padName(s);
    }

    private static String padName(AlcSongs.Song s) {
        String f = s.file.getName();
        return "Play " + (f.toLowerCase().endsWith(AlcSongs.EXT) ? f.substring(0, f.length() - AlcSongs.EXT.length()) : f);
    }

    /** Make sure every song in the folder answers its MIDI pad */
    private void registerPads() {
        for (int i = 0; i < model.size(); i++) {
            final AlcSongs.Song s = (AlcSongs.Song) model.get(i);
            final String file = s.file.getName();
            if (songPads.containsKey(file)) {
                continue;
            }
            JButton pad = new JButton(padName(s));
            pad.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    // the song as it is in the folder now (it may have been edited)
                    for (int k = 0; k < model.size(); k++) {
                        AlcSongs.Song now = (AlcSongs.Song) model.get(k);
                        if (now.file.getName().equals(file)) {
                            list.setSelectedIndex(k);
                            if (AlcSongs.get().isRecording()) {
                                setRecord(false);
                                finishRecording();
                            }
                            AlcSongs.get().cue(now);
                            return;
                        }
                    }
                }
            });
            songPads.put(file, pad);
            AlcMidiMap.get().register("Songs", pad);
        }
    }

    private void songMenu(final AlcSongs.Song s, MouseEvent e) {
        javax.swing.JPopupMenu menu = new javax.swing.JPopupMenu();
        javax.swing.JMenuItem play = new javax.swing.JMenuItem("Play \"" + s.title + "\"");
        play.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent ev) {
                playSelected();
            }
        });
        menu.add(play);
        menu.addSeparator();
        final String key = padKey(s);
        Integer id = AlcMidiMap.get().getBinding(key);
        javax.swing.JMenuItem learn = new javax.swing.JMenuItem(id == null ? "Learn MIDI pad for this song..."
                : "Learn MIDI pad again... (now " + AlcMidi.describe(id) + ")");
        learn.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent ev) {
                AlcMidiMap.get().learn(key, list);
                // show the pad in the list once it is learned
                new javax.swing.Timer(600, new ActionListener() {

                    private int n;

                    public void actionPerformed(ActionEvent t) {
                        list.repaint();
                        if (++n > 20) {
                            ((javax.swing.Timer) t.getSource()).stop();
                        }
                    }
                }).start();
            }
        });
        menu.add(learn);
        if (id != null) {
            javax.swing.JMenuItem forget = new javax.swing.JMenuItem("Forget MIDI pad");
            forget.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent ev) {
                    AlcMidiMap.get().unbind(key);
                    list.repaint();
                }
            });
            menu.add(forget);
        }
        menu.show(list, e.getX(), e.getY());
    }

    void toggle() {
        if (isUp()) {
            setVisible(false);
        } else {
            reload();
            setVisible(true);
        }
        updateStatus();   // lights the toolbar button while the panel is open
    }

    private void reload() {
        Object sel = list.getSelectedValue();
        String selName = sel instanceof AlcSongs.Song && ((AlcSongs.Song) sel).file != null ? ((AlcSongs.Song) sel).file.getName() : null;
        model.clear();
        List<AlcSongs.Song> lib = AlcSongs.library();
        for (AlcSongs.Song s : lib) {
            model.addElement(s);
        }
        registerPads();
        for (int i = 0; i < model.size(); i++) {
            if (((AlcSongs.Song) model.get(i)).file.getName().equals(selName)) {
                list.setSelectedIndex(i);
            }
        }
        if (list.getSelectedIndex() < 0 && model.size() > 0) {
            list.setSelectedIndex(0);
        }
        showInfo();
    }

    private void showInfo() {
        AlcSongs.Song s = (AlcSongs.Song) list.getSelectedValue();
        if (s == null) {
            info.setText(model.size() == 0 ? "No songs yet - press Record, draw, then Stop" : " ");
            return;
        }
        List<String> missing = AlcSongs.missing(s);
        String t = "<html>Brushes: " + (s.brushes.length() == 0 ? "-" : s.brushes);
        String scenes = AlcSongs.scenes(s);
        if (scenes.length() > 0) {
            t += "<br>Scenes: " + scenes;
        }
        if (!missing.isEmpty()) {
            t += "<br><font color='#D0583F'>Not in this Kinseam: " + missing + "</font>";
        }
        if (s.osc.length() > 0) {
            t += "<br>Resolume trigger: " + s.osc;
        }
        info.setText(t + "</html>");
    }

    private void playSelected() {
        AlcSongs.Song s = (AlcSongs.Song) list.getSelectedValue();
        if (s == null && model.size() > 0) {
            list.setSelectedIndex(0);
            s = (AlcSongs.Song) list.getSelectedValue();
        }
        if (s == null) {
            status.setText("No song selected");
            return;
        }
        if (AlcSongs.get().isRecording()) {
            setRecord(false);
            finishRecording();
        }
        AlcSongs.get().cue(s);
    }

    /** Previous / Next: select and play */
    private void step(int dir) {
        if (model.size() == 0) {
            return;
        }
        int i = list.getSelectedIndex();
        AlcSongs.Song playing = AlcSongs.get().getPlaying();
        if (playing != null) {
            i = model.indexOf(playing);
        }
        i = Math.max(0, Math.min(model.size() - 1, i + dir));
        list.setSelectedIndex(i);
        list.ensureIndexIsVisible(i);
        playSelected();
    }

    private void setRecord(boolean on) {
        updatingRecord = true;
        record.setSelected(on);
        updatingRecord = false;
    }

    private void finishRecording() {
        AlcSongs.Song s = AlcSongs.get().stopRecording();
        if (s == null || s.acts.isEmpty()) {
            return;
        }
        String title = JOptionPane.showInputDialog(isVisible() ? this : Alchemy.window,
                "Name this song (" + s.lengthText() + "):", "Song " + (model.size() + 1));
        if (title == null) {
            status.setText("Recording thrown away");
            return;
        }
        s.title = title.trim().length() == 0 ? "Song" : title.trim();
        try {
            File f = AlcSongs.fileFor(s.title);
            AlcSongs.save(s, f);
            reload();
            for (int i = 0; i < model.size(); i++) {
                if (((AlcSongs.Song) model.get(i)).file.getName().equals(f.getName())) {
                    list.setSelectedIndex(i);
                }
            }
            status.setText("Saved \"" + s.title + "\" in the Songs folder");
        } catch (Exception ex) {
            status.setText("Could not save: " + ex.getMessage());
        }
    }

    private void updateStatus() {
        AlcSongs songs = AlcSongs.get();
        if (record.isSelected() != songs.isRecording()) {
            setRecord(songs.isRecording());
        }
        long pos = songs.position();
        if (songs.isRecording()) {
            status.setForeground(AlcTheme.bad());
            status.setText("Recording  " + time(pos));
        } else if (songs.isArmed()) {
            status.setForeground(AlcTheme.SEAFOAM);
            String why = songs.getStartMode() == AlcSongs.START_SOUND ? "the first sound" : "Resolume";
            status.setText("\"" + songs.getPlaying().title + "\" is waiting for " + why + " (or press Go)");
        } else if (songs.isPlaying()) {
            status.setForeground(AlcTheme.accent());
            AlcSongs.Song s = songs.getPlaying();
            status.setText("Playing \"" + s.title + "\"  " + time(pos) + " / " + s.lengthText());
        } else {
            status.setForeground(AlcTheme.textDim());
            if (status.getText().startsWith("Playing") || status.getText().startsWith("Recording") || status.getText().contains("waiting")) {
                status.setText("Stopped");
            }
        }
        if (Alchemy.toolBar instanceof AlcToolBar) {
            ((AlcToolBar) Alchemy.toolBar).songsActive(songs.isRecording() || songs.isPlaying() || songs.isArmed());
        }
    }

    private static String time(long ms) {
        long s = Math.max(0, ms) / 1000;
        return String.format("%d:%02d", s / 60, s % 60);
    }
}
