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
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * Song editor: the recording as a timeline. Strokes are blocks in the colour they were drawn
 * in; brush changes, setting changes, Clear and Freeze are marks under them.
 * Click a stroke to select it, drag to select a stretch of time, Delete to remove it.
 * Play from the playhead, or record into the song there: Overdub plays the song on while you
 * add to it; Insert makes room, pushing everything after the playhead later.
 * Edits are kept in a copy until you Save.
 */
final class AlcSongEditor extends JDialog {

    private final AlcSongs.Song original;
    private final AlcSongs.Song song;          // the working copy
    private final Runnable onSaved;
    private final List<List<AlcSongs.Act>> undo = new ArrayList<List<AlcSongs.Act>>();
    private final List<Long> undoLen = new ArrayList<Long>();
    private boolean dirty;

    // timeline view
    private float pxPerSec = 60;
    private long playhead = 0, selA = -1, selB = -1;
    private final Timeline timeline = new Timeline();
    private final JScrollPane scroll;
    private final JLabel status = new JLabel(" ");
    private final JButton overdub = new JButton("Overdub here");
    private final JButton insert = new JButton("Insert here");
    private final JButton play = new JButton("Play from playhead");
    private final JCheckBox closeGap = new JCheckBox("Close the gap", false);
    private final Timer follow;

    // what the timeline shows
    private static final class Stroke {

        long t0, t1;
        int first, last;      // act indexes
        String brush;
        Color color;
    }

    private static final class Mark {

        long t;
        char kind;
        String text;
    }
    private final List<Stroke> strokes = new ArrayList<Stroke>();
    private final List<Mark> marks = new ArrayList<Mark>();

    AlcSongEditor(AlcSongs.Song s, Runnable onSaved) {
        super(Alchemy.window, "Edit song - " + s.title, false);
        this.original = s;
        this.onSaved = onSaved;
        song = new AlcSongs.Song();
        song.title = s.title;
        song.bpm = s.bpm;
        song.length = s.length;
        song.canvasW = s.canvasW;
        song.canvasH = s.canvasH;
        song.osc = s.osc;
        song.brushes = s.brushes;
        song.file = s.file;
        song.acts.addAll(s.acts);
        analyse();

        scroll = new JScrollPane(timeline, ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_ALWAYS);
        scroll.getHorizontalScrollBar().setUnitIncrement(20);

        // --- buttons
        JButton stop = new JButton("Stop");
        JButton delete = new JButton("Delete selection");
        JButton undoB = new JButton("Undo");
        JButton save = new JButton("Save");
        JButton saveCopy = new JButton("Save as copy...");
        JButton addScene = new JButton("Scene here...");
        addScene.setToolTipText("Recall a saved scene at the playhead (Session > Scenes... to save one)");
        addScene.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                addScene();
            }
        });
        JButton zoomIn = new JButton("+"), zoomOut = new JButton("-"), fit = new JButton("Fit");
        play.setToolTipText("Play from the playhead, with everything before it already drawn (Space)");
        stop.setToolTipText("Stop playing or recording");
        delete.setToolTipText("Delete the strokes, Clears, Freezes and scene recalls that start in the selection (Delete key). "
                + "Brush and setting changes are kept so what comes after still looks right.");
        closeGap.setToolTipText("Also pull everything after the selection earlier, so no silence is left");
        overdub.setToolTipText("The song plays from the playhead while you draw on top; what you draw is added in time");
        insert.setToolTipText("Make room at the playhead: draw something new, then Stop - everything after it moves later");
        fit.setToolTipText("Show the whole song");

        play.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (AlcSongs.get().isOverdubbing()) {
                    return;
                }
                AlcSongs.get().playFrom(song, playhead);
            }
        });
        stop.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                stopAll();
            }
        });
        delete.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                deleteSelection();
            }
        });
        overdub.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                take(false);
            }
        });
        insert.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                take(true);
            }
        });
        undoB.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                undo();
            }
        });
        save.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                save(false);
            }
        });
        saveCopy.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                save(true);
            }
        });
        zoomIn.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                zoom(1.5f);
            }
        });
        zoomOut.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                zoom(1 / 1.5f);
            }
        });
        fit.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                fit();
            }
        });

        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        row1.add(play);
        row1.add(stop);
        row1.add(new JLabel("   "));
        row1.add(overdub);
        row1.add(insert);
        row1.add(new JLabel("   Zoom"));
        row1.add(zoomOut);
        row1.add(zoomIn);
        row1.add(fit);
        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        row2.add(delete);
        row2.add(closeGap);
        row2.add(new JLabel("   "));
        row2.add(addScene);
        row2.add(new JLabel("   "));
        row2.add(undoB);
        row2.add(new JLabel("   "));
        row2.add(save);
        row2.add(saveCopy);
        JPanel buttons = new JPanel(new BorderLayout(0, 4));
        buttons.add(row1, BorderLayout.NORTH);
        buttons.add(row2, BorderLayout.SOUTH);

        JLabel help = new JLabel("Click a stroke to select it  -  drag to select a stretch  -  click empty space to move the playhead  -  mouse wheel zooms");
        help.setForeground(AlcTheme.textDim());
        status.setFont(status.getFont().deriveFont(Font.BOLD));

        JPanel root = new JPanel(new BorderLayout(0, 6));
        root.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        root.add(buttons, BorderLayout.NORTH);
        JPanel mid = new JPanel(new BorderLayout(0, 4));
        mid.add(scroll, BorderLayout.CENTER);
        mid.add(help, BorderLayout.SOUTH);
        root.add(mid, BorderLayout.CENTER);
        root.add(status, BorderLayout.SOUTH);
        setContentPane(root);

        // keys
        bind(KeyEvent.VK_DELETE, "delete", new Runnable() {

            public void run() {
                deleteSelection();
            }
        });
        bind(KeyEvent.VK_BACK_SPACE, "delete2", new Runnable() {

            public void run() {
                deleteSelection();
            }
        });
        bind(KeyEvent.VK_SPACE, "play", new Runnable() {

            public void run() {
                if (AlcSongs.get().getPlaying() == song || AlcSongs.get().isOverdubbing()) {
                    stopAll();
                } else {
                    AlcSongs.get().playFrom(song, playhead);
                }
            }
        });

        follow = new Timer(40, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                AlcSongs songs = AlcSongs.get();
                if (songs.getPlaying() == song || songs.isOverdubbing()) {
                    long p = songs.position();
                    if (p >= 0) {
                        playhead = p;
                        // keep the playhead in view
                        int x = timeline.x(playhead);
                        Rectangle v = scroll.getViewport().getViewRect();
                        if (x > v.x + v.width - 40 || x < v.x) {
                            timeline.scrollRectToVisible(new Rectangle(Math.max(0, x - 60), 0, v.width, 10));
                        }
                    }
                    if (songs.isOverdubbing()) {
                        timeline.revalidate();
                    }
                    timeline.repaint();
                }
                updateStatus();
            }
        });
        follow.start();

        addWindowListener(new java.awt.event.WindowAdapter() {

            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                close();
            }
        });
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setSize(1000, 330);
        setLocationRelativeTo(Alchemy.window);
        SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                fit();
            }
        });
        updateStatus();
    }

    private void bind(int key, String name, final Runnable r) {
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(key, 0), name);
        getRootPane().getActionMap().put(name, new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                r.run();
            }
        });
    }

    // ------------------------------------------------------------ the song as strokes and marks

    private void analyse() {
        strokes.clear();
        marks.clear();
        String brush = "";
        Color color = new Color(0xF2C46A);
        Stroke cur = null;
        java.util.Map<String, Boolean> affects = new java.util.HashMap<String, Boolean>();
        List<AlcSongs.Act> acts = song.acts;
        for (int i = 0; i < acts.size(); i++) {
            AlcSongs.Act a = acts.get(i);
            switch (a.kind) {
                case 'P':
                case 'D':
                case 'R':
                    if (cur == null) {
                        cur = new Stroke();
                        cur.t0 = a.t;
                        cur.first = i;
                        cur.brush = brush;
                        cur.color = color;
                        strokes.add(cur);
                    }
                    cur.t1 = a.t;
                    cur.last = i;
                    if (a.kind == 'R') {
                        cur = null;
                    }
                    break;
                case 'B':
                    brush = a.a;
                    mark(a.t, 'B', a.a);
                    break;
                case 'C':
                    try {
                        color = new Color((int) Long.parseLong(a.a.trim(), 16));
                    } catch (Exception ex) {
                        color = new Color((int) a.p);
                    }
                    mark(a.t, 'C', null);
                    break;
                case 'X':
                    mark(a.t, 'X', "Clear");
                    break;
                case 'F':
                    mark(a.t, 'F', "Freeze");
                    break;
                case 'N':
                    // strokes after a recall use the scene's brush and colour
                    try {
                        AlcScenes.Scene sc = AlcScenes.load(a.a);
                        if (sc.brush != null) {
                            brush = sc.brush;
                        }
                        if (sc.color != null) {
                            color = sc.color;
                        }
                    } catch (Exception ignore) {
                        // a scene that isn't here: the timeline keeps what it had
                    }
                    mark(a.t, 'N', a.a + (a.x >= 1 ? " (" + Math.round(a.x) + (Math.round(a.x) == 1 ? " bar)" : " bars)") : ""));
                    break;
                case 'A': {
                    // only real switches: the start of a song lists every affect as off
                    boolean on = a.p > 0.5f;
                    Boolean was = affects.put(a.a, on);
                    if ((was == null && on) || (was != null && was != on)) {
                        mark(a.t, 'A', (on ? "+ " : "- ") + a.a);
                    }
                    break;
                }
                default:
                    mark(a.t, 'K', null);
            }
        }
        long end = 0;
        if (!acts.isEmpty()) {
            end = acts.get(acts.size() - 1).t;
        }
        song.length = Math.max(song.length, end);
    }

    private void mark(long t, char kind, String text) {
        Mark m = new Mark();
        m.t = t;
        m.kind = kind;
        m.text = text;
        marks.add(m);
    }

    // ------------------------------------------------------------ edits

    private void pushUndo() {
        undo.add(new ArrayList<AlcSongs.Act>(song.acts));
        undoLen.add(song.length);
        if (undo.size() > 50) {
            undo.remove(0);
            undoLen.remove(0);
        }
    }

    private void undo() {
        if (undo.isEmpty() || AlcSongs.get().isOverdubbing()) {
            return;
        }
        stopIfMine();
        song.acts.clear();
        song.acts.addAll(undo.remove(undo.size() - 1));
        song.length = undoLen.remove(undoLen.size() - 1);
        changed();
    }

    private void deleteSelection() {
        if (selA < 0 || AlcSongs.get().isOverdubbing()) {
            status.setText("Select a stroke or a stretch of time first");
            return;
        }
        stopIfMine();
        long a = selA, b = selB;
        // what starts in the selection goes: whole strokes, Clears, Freezes
        boolean[] drop = new boolean[song.acts.size()];
        int n = 0;
        for (Stroke s : strokes) {
            if (s.t0 >= a && s.t0 <= b) {
                for (int i = s.first; i <= s.last; i++) {
                    AlcSongs.Act act = song.acts.get(i);
                    if (act.kind == 'P' || act.kind == 'D' || act.kind == 'R') {
                        drop[i] = true;
                    }
                }
                n++;
            }
        }
        for (int i = 0; i < song.acts.size(); i++) {
            AlcSongs.Act act = song.acts.get(i);
            if ((act.kind == 'X' || act.kind == 'F' || act.kind == 'N') && act.t >= a && act.t <= b) {
                drop[i] = true;
                n++;
            }
        }
        boolean gap = closeGap.isSelected() && b > a;
        if (n == 0 && !gap) {
            status.setText("Nothing to delete there");
            return;
        }
        pushUndo();
        List<AlcSongs.Act> out = new ArrayList<AlcSongs.Act>();
        long cut = b - a;
        for (int i = 0; i < song.acts.size(); i++) {
            if (drop[i]) {
                continue;
            }
            AlcSongs.Act act = song.acts.get(i);
            if (gap) {
                if (act.t > b) {
                    act = act.at(act.t - cut);
                } else if (act.t > a) {
                    act = act.at(a);   // settings changed in the cut keep their order, at its start
                }
            }
            out.add(act);
        }
        song.acts.clear();
        song.acts.addAll(out);
        if (gap) {
            song.length = Math.max(0, song.length - cut);
            playhead = a;
        }
        selA = selB = -1;
        changed();
        status.setText(n == 0 ? "Closed the gap" : "Deleted " + n + (n == 1 ? " item" : " items") + (gap ? " and closed the gap" : ""));
    }

    /** Put a scene recall into the song at the playhead */
    private void addScene() {
        if (AlcSongs.get().isOverdubbing()) {
            return;
        }
        List<String> names = AlcScenes.names();
        if (names.isEmpty()) {
            status.setText("No scenes yet: save one in Session > Scenes...");
            return;
        }
        AlcScenes sc = AlcScenes.get();
        javax.swing.JComboBox nameBox = new javax.swing.JComboBox(names.toArray());
        String[] barNames = new String[AlcScenes.BAR_CHOICES.length];
        int barSel = 0;
        for (int i = 0; i < barNames.length; i++) {
            int b = AlcScenes.BAR_CHOICES[i];
            barNames[i] = b == 0 ? "At once" : b + (b == 1 ? " bar" : " bars");
            if (b == sc.getDefaultBars()) {
                barSel = i;
            }
        }
        javax.swing.JComboBox barBox = new javax.swing.JComboBox(barNames);
        barBox.setSelectedIndex(barSel);
        javax.swing.JComboBox switchBox = new javax.swing.JComboBox(AlcScenes.SWITCH_NAMES);
        switchBox.setSelectedIndex(sc.getDefaultSwitch());
        JCheckBox onBar = new JCheckBox("Start on the next bar", sc.getDefaultOnBar());
        JPanel p = new JPanel(new java.awt.GridLayout(0, 2, 6, 4));
        p.add(new JLabel("Scene"));
        p.add(nameBox);
        p.add(new JLabel("Morph over"));
        p.add(barBox);
        p.add(new JLabel("Brush and affects switch at the"));
        p.add(switchBox);
        p.add(new JLabel(""));
        p.add(onBar);
        if (JOptionPane.showConfirmDialog(this, p, "Scene at " + time(playhead), JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) {
            return;
        }
        stopIfMine();
        pushUndo();
        List<AlcSongs.Act> one = new ArrayList<AlcSongs.Act>();
        one.add(new AlcSongs.Act(playhead, 'N', String.valueOf(nameBox.getSelectedItem()),
                AlcScenes.BAR_CHOICES[barBox.getSelectedIndex()], switchBox.getSelectedIndex(), onBar.isSelected() ? 1 : 0));
        AlcSongs.merge(song, one);
        changed();
        status.setText("Scene " + nameBox.getSelectedItem() + " at " + time(playhead));
    }

    private void take(boolean ins) {
        AlcSongs songs = AlcSongs.get();
        if (songs.isOverdubbing()) {
            int added = songs.stopOverdub();
            if (added == 0) {
                undo.remove(undo.size() - 1);
                undoLen.remove(undoLen.size() - 1);
            }
            changed();
            status.setText(added == 0 ? "Nothing was recorded" : "Added " + added + " actions to the song (not saved yet)");
            return;
        }
        pushUndo();
        overdubStart = playhead;
        songs.startOverdub(song, playhead, ins);
        (ins ? insert : overdub).setText("Stop recording");
        (ins ? overdub : insert).setEnabled(false);
    }

    private void stopAll() {
        AlcSongs songs = AlcSongs.get();
        if (songs.isOverdubbing()) {
            take(false);
        } else {
            stopIfMine();
        }
    }

    private void stopIfMine() {
        if (AlcSongs.get().getPlaying() == song) {
            AlcSongs.get().stopPlaying();
        }
    }

    private void changed() {
        dirty = true;
        analyse();
        overdub.setText("Overdub here");
        insert.setText("Insert here");
        overdub.setEnabled(true);
        insert.setEnabled(true);
        timeline.revalidate();
        timeline.repaint();
        updateStatus();
    }

    private void save(boolean copy) {
        if (AlcSongs.get().isOverdubbing()) {
            take(false);
        }
        AlcSongs.refreshBrushes(song);
        try {
            if (copy) {
                String t = JOptionPane.showInputDialog(this, "Name of the copy:", song.title + " (edit)");
                if (t == null || t.trim().length() == 0) {
                    return;
                }
                AlcSongs.Song c = new AlcSongs.Song();
                c.title = t.trim();
                c.bpm = song.bpm;
                c.length = song.length;
                c.canvasW = song.canvasW;
                c.canvasH = song.canvasH;
                c.osc = "";
                c.brushes = song.brushes;
                c.acts.addAll(song.acts);
                File f = AlcSongs.fileFor(c.title);
                AlcSongs.save(c, f);
                status.setText("Saved a copy as \"" + c.title + "\"");
            } else {
                AlcSongs.save(song, original.file);
                original.acts.clear();
                original.acts.addAll(song.acts);
                original.length = song.length;
                original.brushes = song.brushes;
                dirty = false;
                status.setText("Saved");
            }
            if (onSaved != null) {
                onSaved.run();
            }
        } catch (Exception ex) {
            status.setText("Could not save: " + ex.getMessage());
        }
    }

    private void close() {
        if (AlcSongs.get().isOverdubbing()) {
            take(false);
        }
        stopIfMine();
        if (dirty) {
            int r = JOptionPane.showConfirmDialog(this, "Save the changes to \"" + song.title + "\"?", "Edit song",
                    JOptionPane.YES_NO_CANCEL_OPTION);
            if (r == JOptionPane.CANCEL_OPTION || r == JOptionPane.CLOSED_OPTION) {
                return;
            }
            if (r == JOptionPane.YES_OPTION) {
                save(false);
            }
        }
        follow.stop();
        dispose();
    }

    private void zoom(float f) {
        Rectangle v = scroll.getViewport().getViewRect();
        long centre = timeline.t(v.x + v.width / 2);
        pxPerSec = Math.max(2, Math.min(2000, pxPerSec * f));
        timeline.revalidate();
        timeline.repaint();
        final int x = timeline.x(centre);
        SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                Rectangle v = scroll.getViewport().getViewRect();
                timeline.scrollRectToVisible(new Rectangle(Math.max(0, x - v.width / 2), 0, v.width, 10));
            }
        });
    }

    private void fit() {
        int w = Math.max(200, scroll.getViewport().getWidth() - 30);
        pxPerSec = Math.max(2, w / Math.max(1f, song.length / 1000f));
        timeline.revalidate();
        timeline.repaint();
    }

    private void updateStatus() {
        AlcSongs songs = AlcSongs.get();
        String s;
        if (songs.isOverdubbing()) {
            s = "Recording at " + time(songs.position()) + "  - press Stop recording when done";
            status.setForeground(AlcTheme.bad());
        } else if (songs.getPlaying() == song) {
            s = "Playing  " + time(playhead) + " / " + time(song.length);
            status.setForeground(AlcTheme.accent());
        } else {
            status.setForeground(AlcTheme.textDim());
            int n = 0;
            if (selA >= 0) {
                for (Stroke st : strokes) {
                    if (st.t0 >= selA && st.t0 <= selB) {
                        n++;
                    }
                }
            }
            s = "Playhead " + time(playhead) + "   Length " + time(song.length) + "   " + strokes.size() + " strokes"
                    + (selA >= 0 ? "   Selected " + time(selA) + " - " + time(selB) + " (" + n + (n == 1 ? " stroke)" : " strokes)") : "")
                    + (dirty ? "   - not saved" : "");
            if (status.getText().startsWith("Deleted") || status.getText().startsWith("Added") || status.getText().startsWith("Saved")
                    || status.getText().startsWith("Select") || status.getText().startsWith("Nothing") || status.getText().startsWith("Could")
                    || status.getText().startsWith("Closed")) {
                return;   // keep the message until the next click
            }
        }
        status.setText(s);
    }

    private static String time(long ms) {
        ms = Math.max(0, ms);
        return String.format("%d:%02d.%d", ms / 60000, (ms / 1000) % 60, (ms / 100) % 10);
    }

    // ------------------------------------------------------------ the timeline

    private final class Timeline extends JComponent {

        static final int LEFT = 10, RULER = 22, STROKES_Y = 30, STROKES_H = 70, MARKS_Y = 108, H = 170;
        private long dragFrom = -1;
        private boolean dragged;

        Timeline() {
            setOpaque(true);
            MouseAdapter m = new MouseAdapter() {

                @Override
                public void mousePressed(MouseEvent e) {
                    requestFocusInWindow();
                    dragFrom = t(e.getX());
                    dragged = false;
                }

                @Override
                public void mouseDragged(MouseEvent e) {
                    long t = t(e.getX());
                    if (Math.abs(x(t) - x(dragFrom)) > 3) {
                        dragged = true;
                    }
                    if (dragged) {
                        selA = Math.min(dragFrom, t);
                        selB = Math.max(dragFrom, t);
                        playhead = selA;
                        status.setText(" ");
                        repaint();
                    }
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    if (dragged) {
                        return;
                    }
                    status.setText(" ");
                    Stroke hit = strokeAt(e.getX(), e.getY());
                    if (hit != null) {
                        if (e.isShiftDown() && selA >= 0) {
                            selA = Math.min(selA, hit.t0);
                            selB = Math.max(selB, hit.t0);
                        } else {
                            selA = hit.t0;
                            selB = hit.t0;
                        }
                        playhead = hit.t0;
                    } else {
                        selA = selB = -1;
                        playhead = Math.max(0, Math.min(song.length, t(e.getX())));
                    }
                    repaint();
                }

                @Override
                public void mouseWheelMoved(MouseWheelEvent e) {
                    zoom(e.getWheelRotation() < 0 ? 1.25f : 0.8f);
                }
            };
            addMouseListener(m);
            addMouseMotionListener(m);
            addMouseWheelListener(m);
        }

        int x(long t) {
            return LEFT + Math.round(t / 1000f * pxPerSec);
        }

        long t(int x) {
            return Math.max(0, (long) ((x - LEFT) / pxPerSec * 1000));
        }

        private Stroke strokeAt(int px, int py) {
            if (py < STROKES_Y || py > STROKES_Y + STROKES_H) {
                return null;
            }
            Stroke best = null;
            for (Stroke s : strokes) {
                int x0 = x(s.t0), x1 = Math.max(x0 + 4, x(s.t1));
                if (px >= x0 - 2 && px <= x1 + 2 && py >= rowY(s) && py <= rowY(s) + rowH()) {
                    best = s;
                }
            }
            return best;
        }

        /** Overlapping strokes (overdubs) are drawn in two rows */
        private int rowY(Stroke s) {
            return STROKES_Y + (row(s) == 0 ? 0 : STROKES_H / 2 + 2);
        }

        private int rowH() {
            return hasOverlap ? STROKES_H / 2 - 2 : STROKES_H;
        }
        private boolean hasOverlap;

        private int row(Stroke s) {
            int i = strokes.indexOf(s);
            return i > 0 && strokes.get(i - 1).t1 > s.t0 && row(strokes.get(i - 1)) == 0 ? 1 : 0;
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(x(song.length) + 200, H);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0;
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Rectangle clip = g.getClipBounds();
            g.setColor(AlcTheme.WELL);
            g.fillRect(clip.x, clip.y, clip.width, clip.height);
            int end = x(song.length);
            g.setColor(AlcTheme.WELL_LIGHT);
            g.fillRect(LEFT, RULER, Math.max(0, end - LEFT), H - RULER);

            // ruler: a tick every second, numbers where there is room
            Font small = getFont().deriveFont(10f);
            g.setFont(small);
            int every = pxPerSec >= 40 ? 1 : pxPerSec >= 12 ? 5 : pxPerSec >= 4 ? 15 : 60;
            long s0 = Math.max(0, t(clip.x) / 1000 - 1), s1 = t(clip.x + clip.width) / 1000 + 1;
            for (long sec = s0; sec <= s1; sec++) {
                int x = x(sec * 1000);
                boolean major = sec % every == 0;
                g.setColor(AlcTheme.line());
                g.drawLine(x, RULER - (major ? 8 : 3), x, RULER);
                if (major) {
                    g.setColor(AlcTheme.textDim());
                    g.drawString(String.format("%d:%02d", sec / 60, sec % 60), x + 2, RULER - 10);
                    g.setColor(new Color(0x22322A));
                    g.drawLine(x, RULER, x, H);
                }
            }

            // selection
            if (selA >= 0) {
                int a = x(selA), b = Math.max(a + 2, x(selB));
                g.setColor(new Color(AlcTheme.SEAFOAM.getRed(), AlcTheme.SEAFOAM.getGreen(), AlcTheme.SEAFOAM.getBlue(), 45));
                g.fillRect(a, RULER, b - a, H - RULER);
                g.setColor(AlcTheme.SEAFOAM);
                g.drawRect(a, RULER, b - a, H - RULER - 1);
            }

            // strokes
            hasOverlap = false;
            for (int i = 1; i < strokes.size(); i++) {
                if (strokes.get(i - 1).t1 > strokes.get(i).t0) {
                    hasOverlap = true;
                }
            }
            for (Stroke s : strokes) {
                int x0 = x(s.t0), x1 = Math.max(x0 + 3, x(s.t1));
                if (x1 < clip.x || x0 > clip.x + clip.width) {
                    continue;
                }
                int y = rowY(s), h = rowH();
                boolean sel = selA >= 0 && s.t0 >= selA && s.t0 <= selB;
                g.setColor(s.color);
                g.fillRoundRect(x0, y, x1 - x0, h, 5, 5);
                g.setColor(sel ? AlcTheme.GOLD_LIGHT : new Color(0, 0, 0, 120));
                g.setStroke(new BasicStroke(sel ? 2f : 1f));
                g.drawRoundRect(x0, y, x1 - x0, h, 5, 5);
                if (x1 - x0 > 50 && s.brush.length() > 0) {
                    g.setColor(luma(s.color) > 140 ? new Color(20, 20, 20) : Color.WHITE);
                    g.drawString(fitText(g, s.brush, x1 - x0 - 6), x0 + 4, y + 12);
                }
            }
            g.setStroke(new BasicStroke(1f));

            // marks
            for (Mark m : marks) {
                int x = x(m.t);
                if (x < clip.x - 120 || x > clip.x + clip.width) {
                    continue;
                }
                switch (m.kind) {
                    case 'X':
                        g.setColor(AlcTheme.CINNABAR);
                        g.drawLine(x, RULER, x, H);
                        g.drawString("Clear", x + 3, H - 6);
                        break;
                    case 'F':
                        g.setColor(AlcTheme.SEAFOAM);
                        g.drawLine(x, RULER, x, H);
                        g.drawString("Freeze", x + 3, H - 6);
                        break;
                    case 'N':
                        g.setColor(AlcTheme.COPPER);
                        g.setStroke(new BasicStroke(2f));
                        g.drawLine(x, RULER, x, H);
                        g.setStroke(new BasicStroke(1f));
                        g.drawString("Scene " + m.text, x + 4, MARKS_Y + 50);
                        break;
                    case 'B':
                        g.setColor(AlcTheme.GOLD);
                        g.fillPolygon(new int[]{x - 4, x + 4, x}, new int[]{MARKS_Y, MARKS_Y, MARKS_Y + 7}, 3);
                        g.drawString(m.text, x + 5, MARKS_Y + 9);
                        break;
                    case 'A':
                        g.setColor(AlcTheme.JADE);
                        g.fillOval(x - 3, MARKS_Y + 16, 6, 6);
                        g.drawString(m.text, x + 5, MARKS_Y + 23);
                        break;
                    case 'C':
                        g.setColor(AlcTheme.MUTED);
                        g.drawLine(x, MARKS_Y + 28, x, MARKS_Y + 36);
                        break;
                    default:
                        g.setColor(AlcTheme.line());
                        g.drawLine(x, MARKS_Y + 30, x, MARKS_Y + 36);
                }
            }

            // the take being recorded
            AlcSongs songs = AlcSongs.get();
            if (songs.isOverdubbing()) {
                g.setColor(new Color(AlcTheme.CINNABAR.getRed(), AlcTheme.CINNABAR.getGreen(), AlcTheme.CINNABAR.getBlue(), 60));
                int a = x(overdubStart()), b = x(songs.position());
                g.fillRect(a, RULER, Math.max(1, b - a), H - RULER);
            }

            // playhead
            int px = x(playhead);
            g.setColor(AlcTheme.GOLD);
            g.setStroke(new BasicStroke(2f));
            g.drawLine(px, 4, px, H);
            g.fillPolygon(new int[]{px - 5, px + 5, px}, new int[]{4, 4, 11}, 3);
        }
    }

    private long overdubStart = 0;

    private long overdubStart() {
        return overdubStart;
    }

    private static int luma(Color c) {
        return (c.getRed() * 3 + c.getGreen() * 6 + c.getBlue()) / 10;
    }

    private static String fitText(Graphics2D g, String s, int w) {
        if (g.getFontMetrics().stringWidth(s) <= w) {
            return s;
        }
        while (s.length() > 1 && g.getFontMetrics().stringWidth(s + "...") > w) {
            s = s.substring(0, s.length() - 1);
        }
        return s + "...";
    }
}
