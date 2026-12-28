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
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.prefs.Preferences;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;

/**
 * Kinseam: Session > Render Video... - a video of the set: Songs played against the DJ's
 * recorded mix, written frame by frame to an MP4 with the mix as its sound (AlcRender).
 */
final class AlcRenderWindow extends JDialog {

    private static AlcRenderWindow window;

    static void open() {
        if (window == null) {
            window = new AlcRenderWindow();
        }
        window.refresh();
        AlcWindowMemory.place(window, "render", false);
        window.setVisible(true);
        window.toFront();
    }

    private static final String[] SIZES = {"1920 x 1080", "1280 x 720", "3840 x 2160", "1080 x 1080", "1080 x 1920"};
    private static final String[] FPS = {"30", "60", "25", "24"};

    private final Preferences prefs = Preferences.userRoot().node("org/alchemy/render");
    private final DefaultListModel<AlcSongs.Song> model = new DefaultListModel<AlcSongs.Song>();
    private final JList<AlcSongs.Song> list = new JList<AlcSongs.Song>(model);
    private final JTextField mix = new JTextField(28);
    private final JTextField offset = new JTextField("0:00", 6);
    private final JComboBox<String> size = new JComboBox<String>(SIZES);
    private final JComboBox<String> fps = new JComboBox<String>(FPS);
    private final JTextField out = new JTextField(28);
    private final JProgressBar bar = new JProgressBar(0, 1000);
    private final JLabel status = new JLabel(" ");
    private final JButton render = new JButton("Render Video");
    private final JButton cancel = new JButton("Cancel");
    private volatile boolean cancelled;

    private AlcRenderWindow() {
        super(Alchemy.window, "Render Video", false);
        AlcWindowMemory.remember(this, "render");
        JPanel p = new JPanel(new GridBagLayout());
        p.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(3, 3, 3, 3);
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;
        int row = 0;

        JLabel help = new JLabel("<html><body style='width:380px'>A video of your set: the Songs you pick play one after another "
                + "against the DJ's recording of the mix, and the brushes hear that recording. Kinseam draws it frame by frame, "
                + "so the video is smooth on any computer, then saves an MP4 with the mix as its sound. "
                + "Kinseam is not live while it renders. Needs ffmpeg (free, ffmpeg.org).</body></html>");
        c.gridx = 0;
        c.gridy = row++;
        c.gridwidth = 3;
        p.add(help, c);

        list.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        list.setVisibleRowCount(6);
        c.gridy = row++;
        p.add(new JLabel("Songs (select one or more; they play in this order)"), c);
        JScrollPane songsPane = new JScrollPane(list);
        songsPane.setPreferredSize(new java.awt.Dimension(440, 120));
        songsPane.setMinimumSize(new java.awt.Dimension(300, 100));
        c.gridy = row++;
        p.add(songsPane, c);
        c.gridwidth = 1;

        row = field(p, c, row, "Mix", mix, browse(mix, false));
        row = field(p, c, row, "First song starts at", offset, new JLabel("minutes:seconds into the mix"));
        JPanel look = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        look.add(size);
        look.add(new JLabel("frames per second"));
        look.add(fps);
        row = field(p, c, row, "Size", look, null);
        row = field(p, c, row, "Save as", out, browse(out, true));

        c.gridx = 0;
        c.gridy = row++;
        c.gridwidth = 3;
        p.add(bar, c);
        c.gridy = row++;
        p.add(status, c);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        buttons.add(cancel);
        buttons.add(render);
        c.gridy = row++;
        p.add(buttons, c);

        mix.setText(prefs.get("mix", ""));
        size.setSelectedItem(prefs.get("size", SIZES[0]));
        fps.setSelectedItem(prefs.get("fps", "30"));
        AlcWhy.when(cancel, "Nothing is rendering");
        AlcWhy.when(render, "Rendering now: wait for it to finish, or Cancel");
        cancel.setEnabled(false);
        render.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                start();
            }
        });
        cancel.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                cancelled = true;
                status.setText("Cancelling...");
            }
        });
        getContentPane().add(p, BorderLayout.CENTER);
        pack();
        setLocationRelativeTo(Alchemy.window);
    }

    private static int field(JPanel p, GridBagConstraints c, int row, String label, java.awt.Component comp, java.awt.Component extra) {
        c.gridy = row;
        c.gridx = 0;
        c.weightx = 0;
        p.add(new JLabel(label), c);
        c.gridx = 1;
        c.weightx = 1;
        p.add(comp, c);
        if (extra != null) {
            c.gridx = 2;
            c.weightx = 0;
            p.add(extra, c);
        }
        c.weightx = 0;
        return row + 1;
    }

    private JButton browse(final JTextField f, final boolean save) {
        JButton b = new JButton("Choose...");
        b.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (!AlcFileChooser.ready()) {
                    return;
                }
                JFileChooser ch = new AlcFileChooser.Plain(f.getText().length() > 0 ? new File(f.getText()).getParentFile() : null);
                int r = save ? ch.showSaveDialog(AlcRenderWindow.this) : ch.showOpenDialog(AlcRenderWindow.this);
                if (r == JFileChooser.APPROVE_OPTION) {
                    String path = ch.getSelectedFile().getPath();
                    if (save && !path.toLowerCase().endsWith(".mp4")) {
                        path += ".mp4";
                    }
                    f.setText(path);
                }
            }
        });
        return b;
    }

    private void refresh() {
        model.clear();
        for (AlcSongs.Song s : AlcSongs.library()) {
            model.addElement(s);
        }
        if (out.getText().length() == 0) {
            String stamp = new java.text.SimpleDateFormat("yyyy-MM-dd HH-mm").format(new java.util.Date());
            out.setText(new File(AlcCanvasStore.FOLDER, "Kinseam set " + stamp + ".mp4").getPath());
        }
        if (AlcRender.findFfmpeg() == null) {
            status.setText("ffmpeg was not found: install it (ffmpeg.org), or put it in Kinseam's folder.");
        }
    }

    /** "1:30", "90" or "1:02:03" as ms; -1 if it can't be read */
    static long parseOffset(String s) {
        try {
            String[] parts = s.trim().split(":");
            double total = 0;
            for (String part : parts) {
                total = total * 60 + Double.parseDouble(part.trim());
            }
            return total < 0 ? -1 : Math.round(total * 1000);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private void start() {
        final List<AlcSongs.Song> songs = new ArrayList<AlcSongs.Song>(list.getSelectedValuesList());
        final File mixFile = new File(mix.getText().trim());
        final long off = parseOffset(offset.getText());
        String sz = (String) size.getSelectedItem();
        final int w = Integer.parseInt(sz.substring(0, sz.indexOf(' ')).trim());
        final int h = Integer.parseInt(sz.substring(sz.lastIndexOf(' ') + 1).trim());
        final int f = Integer.parseInt((String) fps.getSelectedItem());
        final File outFile = new File(out.getText().trim());
        if (songs.isEmpty()) {
            status.setText("Select the songs to render.");
            return;
        }
        if (!mixFile.isFile()) {
            status.setText("Choose the mix (the DJ's recording of the set).");
            return;
        }
        if (off < 0) {
            status.setText("Write where the first song starts as minutes:seconds, e.g. 1:30.");
            return;
        }
        if (AlcRender.findFfmpeg() == null) {
            status.setText("ffmpeg was not found: install it (ffmpeg.org), or put it in Kinseam's folder.");
            return;
        }
        prefs.put("mix", mixFile.getPath());
        prefs.put("size", sz);
        prefs.put("fps", String.valueOf(f));
        if (outFile.getParentFile() != null) {
            outFile.getParentFile().mkdirs();
        }
        cancelled = false;
        render.setEnabled(false);
        cancel.setEnabled(true);
        bar.setValue(0);
        status.setText("Rendering...");
        final AlcBusy.Job job = AlcBusy.begin("Rendering the video");
        Thread t = new Thread(new Runnable() {

            public void run() {
                String done;
                try {
                    AlcRender.render(songs, mixFile, off, w, h, f, outFile, new AlcRender.Progress() {

                        public void frame(final int n, final int total) {
                            if (n % 10 == 0 || n == total) {
                                job.progress(n / (float) total);
                                SwingUtilities.invokeLater(new Runnable() {

                                    public void run() {
                                        bar.setValue((int) (1000L * n / total));
                                        status.setText("Frame " + n + " of " + total);
                                    }
                                });
                            }
                        }

                        public boolean cancelled() {
                            return cancelled;
                        }
                    });
                    done = "Saved " + outFile.getPath();
                } catch (InterruptedException e) {
                    done = "Cancelled.";
                } catch (Exception e) {
                    done = "Could not render: " + e.getMessage();
                }
                final String msg = done;
                job.done(null);   // this window shows how it went
                SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        status.setText(msg);
                        render.setEnabled(true);
                        cancel.setEnabled(false);
                    }
                });
            }
        }, "Kinseam render");
        t.setDaemon(true);
        t.start();
    }
}
