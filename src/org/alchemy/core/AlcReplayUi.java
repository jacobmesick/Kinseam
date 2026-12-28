/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import javax.swing.*;

/**
 * Kinseam: the replay buffer's controls. Session > Replay Buffer turns it on; Save Replay
 * (Ctrl+Shift+R, the status readout's REC dot, or a MIDI pad) saves the last seconds with the
 * choices made in Save Replay As..., which asks for the length, the shape and the rest.
 */
final class AlcReplayUi {

    static final String MIDI_KEY = "replaysave";

    private AlcReplayUi() {
    }

    private static Component near() {
        return Alchemy.window != null ? Alchemy.window.getContentPane() : null;
    }

    private static void toast(String s) {
        if (near() != null) {
            AlcMidiMap.toast(near(), s);
        }
    }

    /** turn the buffer on or off (ffmpeg starts off the Swing thread); then() runs on it after */
    static void setOn(final boolean on, final Runnable then) {
        new Thread(new Runnable() {

            public void run() {
                final String why = AlcReplay.setOn(on);
                SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        if (why != null) {
                            AlcNote.problem(near(), "The replay buffer did not start: " + why);   // no box over the show
                        } else {
                            toast(on ? "Replay buffer on: Ctrl+Shift+R saves the last " + AlcReplay.seconds() + " s" : "Replay buffer off");
                        }
                        if (then != null) {
                            then.run();
                        }
                    }
                });
            }
        }, "Kinseam replay start").start();
    }

    /** Save Replay: the last seconds with the saved choices */
    static void saveNow() {
        if (!AlcReplay.isOn()) {
            toast("Turn on Session > Replay Buffer first");
            return;
        }
        save(AlcReplay.seconds(), AlcReplay.format(), AlcReplay.quality(), AlcReplay.fit(), AlcReplay.sound());
    }

    private static void save(int seconds, String format, String quality, boolean fit, boolean sound) {
        toast("Saving the last " + seconds + " s...");
        AlcReplay.save(seconds, format, quality, fit, sound, new AlcReplay.Saved() {

            public void done(File clip, String problem) {
                if (clip == null) {
                    AlcShowLog.note("The replay was not saved: " + problem);
                    AlcNote.problem(near(), "The replay was not saved: " + problem);
                    return;
                }
                AlcShowLog.note("Replay saved: " + clip.getName());
                toast("Saved " + clip.getName() + (problem == null ? "" : " - " + problem));
            }
        });
    }

    static void openFolder() {
        File f = AlcReplay.folder();
        f.mkdirs();
        try {
            Desktop.getDesktop().open(f);
        } catch (Exception ex) {
            AlcNote.say(near(), "The replay clips are in " + f.getPath());
        }
    }

    /** the MIDI pad */
    static void fromMidi() {
        SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                saveNow();
            }
        });
    }

    // ------------------------------------------------------------ Save Replay As...

    /** the choices, and Save; the choices are kept for Save Replay */
    static final class Dialog extends JDialog {

        final JRadioButton[] lengths = new JRadioButton[AlcReplay.LENGTHS.length];
        final JComboBox<String> format = new JComboBox<String>(AlcReplay.FORMAT_LABELS);
        final JRadioButton fit = new JRadioButton("Fit: the whole canvas, the rest in the background colour");
        final JRadioButton crop = new JRadioButton("Crop: fill the frame (the sides are cut)");
        final JComboBox<String> quality = new JComboBox<String>(AlcReplay.QUALITY_LABELS);
        final JCheckBox sound = new JCheckBox("Sound (the music the Audio panel hears)");
        final JCheckBox loud = new JCheckBox("Loud enough for social (-14 LUFS)");
        final JButton saveButton = new JButton("Save replay");
        final JLabel note = new JLabel(" ");

        Dialog(Window owner) {
            super(owner, "Save Replay", ModalityType.MODELESS);
            JPanel p = new JPanel(new GridBagLayout());
            p.setBorder(BorderFactory.createEmptyBorder(12, 14, 10, 14));
            GridBagConstraints c = new GridBagConstraints();
            c.anchor = GridBagConstraints.WEST;
            c.insets = new Insets(4, 4, 4, 4);
            c.gridy = 0;
            ButtonGroup lg = new ButtonGroup();
            JPanel lp = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
            for (int i = 0; i < lengths.length; i++) {
                int s = AlcReplay.LENGTHS[i];
                lengths[i] = new JRadioButton(s == 60 ? "1 min" : s + " s");
                lengths[i].setSelected(s == AlcReplay.seconds());
                lg.add(lengths[i]);
                lp.add(lengths[i]);
            }
            row(p, c, "The last", lp);
            format.setSelectedIndex(indexOf(AlcReplay.FORMATS, AlcReplay.format()));
            row(p, c, "Shape", format);
            ButtonGroup fg = new ButtonGroup();
            fg.add(fit);
            fg.add(crop);
            fit.setSelected(AlcReplay.fit());
            crop.setSelected(!AlcReplay.fit());
            JPanel fp = new JPanel(new GridLayout(2, 1));
            fp.add(fit);
            fp.add(crop);
            row(p, c, "Fit", fp);
            quality.setSelectedIndex("small".equals(AlcReplay.quality()) ? 1 : 0);
            row(p, c, "Quality", quality);
            sound.setSelected(AlcReplay.sound());
            row(p, c, "", sound);
            loud.setSelected(AlcReplay.loud());
            loud.setEnabled(sound.isSelected());
            loud.setToolTipText("<html>Brings the sound to -14 LUFS, the loudness TikTok, Instagram and YouTube play at,<br>"
                    + "with one steady gain (no pumping)<br>"
                    + "and the peaks held just under full scale. Off: the sound as the Audio panel heard it.</html>");
            sound.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    loud.setEnabled(sound.isSelected());
                }
            });
            row(p, c, "", loud);
            JLabel where = new JLabel("Saved in " + AlcReplay.folder().getPath());
            where.setForeground(AlcTheme.textDim());
            row(p, c, "", where);
            note.setForeground(AlcTheme.textDim());
            row(p, c, "", note);
            ActionListener shapeChanged = new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    boolean screen = "screen".equals(AlcReplay.FORMATS[format.getSelectedIndex()]);
                    fit.setEnabled(!screen);
                    crop.setEnabled(!screen);
                }
            };
            format.addActionListener(shapeChanged);
            shapeChanged.actionPerformed(null);

            JButton folder = new JButton("Open folder");
            folder.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    openFolder();
                }
            });
            JButton close = new JButton("Close");
            close.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    keep();
                    dispose();
                }
            });
            saveButton.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    keep();
                    if (!AlcReplay.isOn()) {
                        note.setText("Turn on Session > Replay Buffer first: it keeps the last minute from then on.");
                        return;
                    }
                    save(AlcReplay.seconds(), AlcReplay.format(), AlcReplay.quality(), AlcReplay.fit(), AlcReplay.sound());
                    dispose();
                }
            });
            JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
            buttons.add(folder);
            buttons.add(close);
            buttons.add(saveButton);
            c.gridx = 0;
            c.gridwidth = 2;
            c.anchor = GridBagConstraints.EAST;
            c.insets = new Insets(10, 4, 0, 4);
            p.add(buttons, c);
            setContentPane(p);
            getRootPane().setDefaultButton(saveButton);
            if (!AlcReplay.isOn()) {
                note.setText("The replay buffer is off: turn it on in the Session menu.");
            } else {
                note.setText(AlcReplay.keptSeconds() + " s kept so far.");
            }
            pack();
            setLocationRelativeTo(owner);
        }

        private static void row(JPanel p, GridBagConstraints c, String label, JComponent comp) {
            c.gridx = 0;
            c.gridwidth = 1;
            p.add(new JLabel(label), c);
            c.gridx = 1;
            p.add(comp, c);
            c.gridy++;
        }

        /** remember the choices */
        void keep() {
            int secs = AlcReplay.seconds();
            for (int i = 0; i < lengths.length; i++) {
                if (lengths[i].isSelected()) {
                    secs = AlcReplay.LENGTHS[i];
                }
            }
            AlcReplay.setChoices(secs, AlcReplay.FORMATS[format.getSelectedIndex()], AlcReplay.QUALITIES[quality.getSelectedIndex()],
                    fit.isSelected(), sound.isSelected());
            AlcReplay.setLoud(loud.isSelected());
        }
    }

    private static Dialog open;

    static Dialog openDialog() {
        if (open != null && open.isDisplayable()) {
            open.toFront();
            return open;
        }
        open = new Dialog(Alchemy.window);
        open.setVisible(true);
        return open;
    }

    private static int indexOf(String[] a, String s) {
        for (int i = 0; i < a.length; i++) {
            if (a[i].equals(s)) {
                return i;
            }
        }
        return 0;
    }

    // ------------------------------------------------------------ the REC dot

    /** what the REC badge does (tests replace these) */
    static Runnable saveAction = new Runnable() {

        public void run() {
            saveNow();
        }
    };
    static Runnable choicesAction = new Runnable() {

        public void run() {
            openDialog();
        }
    };

    /** in the status readout: shown while the buffer is on; click to save */
    static JLabel indicator() {
        final JLabel l = new AlcBadge("REC", AlcBadge.LIVE);   // big and red: readable across the room
        l.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        l.setIconTextGap(4);
        l.setIcon(new Icon() {   // a drawn dot: not every font has the character

            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(c.getForeground());
                g2.fillOval(x, y + 1, 8, 8);
                g2.dispose();
            }

            public int getIconWidth() {
                return 8;
            }

            public int getIconHeight() {
                return 10;
            }
        });
        // (on release over the badge, not on Java's "click": a pen's tip moves a pixel or two between
        // press and release, and then no click comes at all)
        l.addMouseListener(new MouseAdapter() {

            private boolean right;

            @Override
            public void mousePressed(MouseEvent e) {
                right = SwingUtilities.isRightMouseButton(e) || e.isPopupTrigger();
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                boolean r = right || SwingUtilities.isRightMouseButton(e) || e.isPopupTrigger();
                right = false;
                if (!l.contains(e.getPoint())) {
                    return;
                }
                if (r) {
                    choicesAction.run();
                } else {
                    saveAction.run();
                }
            }
        });
        Runnable update = new Runnable() {

            public void run() {
                boolean on = AlcReplay.isOn();
                l.setVisible(on);
                if (on) {
                    int kept = AlcReplay.keptSeconds();
                    l.setText("REC " + Math.min(kept, AlcReplay.seconds()) + "s");
                    l.setToolTipText("Replay buffer: keeping the last " + AlcReplay.seconds() + " s. Click (or Ctrl+Shift+R) to save them;"
                            + " right-click for the choices.");
                }
            }
        };
        AlcReplay.addListener(update);
        final Runnable tick = update;
        new Timer(1000, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                tick.run();
            }
        }).start();
        update.run();
        return l;
    }
}
