/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingWorker;
import javax.swing.Timer;

/**
 * Kinseam: Check My Setup - the things a show needs, each passed, warned or failed in plain
 * words with what to do next: the music (clap and watch the meter), a MIDI controller, a tablet pen, the picture
 * going out (Spout, Syphon or NDI), the graphics card and room for the replay buffer. It uses the
 * self-test's probes. Help > Check My Setup..., and once by itself the first time Kinseam opens.
 */
final class AlcSetupCheck {

    enum State {
        PASS, WARN, FAIL
    }

    /** one part's verdict */
    static final class Result {

        final String name, words, next;
        final State state;

        Result(String name, State state, String words, String next) {
            this.name = name;
            this.state = state;
            this.words = words;
            this.next = next;
        }
    }

    private static final long GB = 1024L * 1024 * 1024;
    private static final java.util.prefs.Preferences PREFS = java.util.prefs.Preferences.userRoot().node("org/alchemy/setup");

    private AlcSetupCheck() {
    }

    // ---------------------------------------------------------------- the verdicts (plain, testable)

    static Result disk(long free, boolean ffmpeg) {
        String room = free >= GB ? (free / GB) + " GB free" : (free / (1024 * 1024)) + " MB free";
        if (!ffmpeg) {
            return new Result("Replay buffer", State.WARN, "ffmpeg is missing, so the replay buffer can't save clips (" + room + ")",
                    "Reinstall Kinseam (the installer brings ffmpeg), or put ffmpeg in Kinseam's folder");
        }
        if (free < 512L * 1024 * 1024) {
            return new Result("Replay buffer", State.FAIL, "Only " + room + ": not enough to keep the last minute of video",
                    "Free some space on this disk (2 GB or more), or leave the replay buffer off");
        }
        if (free < 2 * GB) {
            return new Result("Replay buffer", State.WARN, room + ": enough for a short show",
                    "Free some space (2 GB or more) before a long night");
        }
        return new Result("Replay buffer", State.PASS, room + " for the replay buffer and saved clips", "");
    }

    static Result midi(String names) {
        if (names == null || names.startsWith("none")) {
            return new Result("MIDI", State.WARN, "No MIDI controller found",
                    "Plug one in and press Run Again, or carry on without one: everything works from the pen and keys");
        }
        return new Result("MIDI", State.PASS, "Found " + names, "");
    }

    /** hardest: how hard a tablet pen has pressed so far, 0..1. tilt: the most it leaned, radians. refused: the tablet's driver wouldn't connect */
    static Result pen(float hardest, float tilt, boolean refused) {
        if (hardest > 0) {
            long lean = Math.round(Math.toDegrees(tilt));
            return new Result("Pen", State.PASS, "Pen pressure works: the hardest press so far is " + Math.max(1, Math.round(hardest * 100)) + "%, "
                    + (lean > 0 ? "the most it leaned is " + lean + " degrees" : "no tilt felt yet"), "");
        }
        if (refused) {
            return new Result("Pen", State.WARN, "The tablet's driver refused Kinseam: a pen draws like a mouse, without pressure",
                    "Turn on Windows Ink in the tablet's own settings, or restart the computer. Then draw a line on the canvas");
        }
        return new Result("Pen", State.PASS, "The mouse draws. No tablet pen pressure felt yet",
                "With a tablet, draw a line on the canvas, light then hard: this row shows how hard it pressed. "
                + "If it stays like this, turn on Windows Ink in the tablet's own settings, or try Draw > Pen Input > Tablet's Driver");
    }

    static Result output(String share, String ndi, boolean mac) {
        String what = mac ? "Syphon" : "Spout";
        boolean shareOk = share != null && share.startsWith("OK");
        boolean ndiOk = "OK".equals(ndi);
        if (shareOk && ndiOk) {
            return new Result("Picture out", State.PASS, what + " and NDI are ready to send the picture", "");
        }
        if (shareOk) {
            return new Result("Picture out", State.PASS, what + " is ready to send the picture (" + share.substring(2).trim() + ")", "");
        }
        if (ndiOk) {
            return new Result("Picture out", State.PASS, "NDI is ready to send the picture", "");
        }
        return new Result("Picture out", State.FAIL, "Nothing can send the picture to OBS or other apps yet",
                (share != null && share.startsWith("FAIL") ? what + " did not start (" + share.substring(4).trim() + "). " : "")
                + "Install the NDI runtime (ndi.video), or update the graphics driver, then press Run Again");
    }

    static Result graphics(String probe) {
        if (probe != null && probe.startsWith("OK")) {
            return new Result("Graphics card", State.PASS, "Drawing with " + probe.substring(2).trim(), "");
        }
        return new Result("Graphics card", State.WARN, "Drawing on the processor: it works, but heavy brushes may stutter",
                "Update the graphics driver; Help > Kinseam Self-Test shows the reason");
    }

    static Result music(String input, float peak) {
        if (input == null || input.startsWith("none")) {
            return new Result("Music", State.FAIL, "No sound input found: brushes can't hear the music",
                    "Plug in a microphone or an audio interface, or turn on Stereo Mix, then press Run Again");
        }
        if (peak < 0.08f) {
            return new Result("Music", State.WARN, "Listening on " + input + ": clap, or play some music, and watch the meter",
                    "Nothing heard yet. If the meter stays still, pick another input in the Audio panel or raise the Gain");
        }
        return new Result("Music", State.PASS, "Heard you on " + input, "");
    }

    /** the input the Music row names: the one in use, else the one last chosen, else the system's first */
    static String listeningTo(String inUse, String chosen, String first) {
        if (first == null || first.startsWith("none")) {
            return first;
        }
        return inUse != null ? inUse : chosen != null ? chosen : first;
    }

    static String summary(State[] states) {
        int bad = 0, warn = 0;
        for (State s : states) {
            bad += s == State.FAIL ? 1 : 0;
            warn += s == State.WARN ? 1 : 0;
        }
        if (bad > 0) {
            return bad + (bad == 1 ? " thing needs" : " things need") + " fixing before a show (below, with what to do)";
        }
        return warn > 0 ? "Ready to draw: " + warn + (warn == 1 ? " note" : " notes") + " below" : "Ready for a show: everything passed";
    }

    // ---------------------------------------------------------------- the window

    private static JDialog shown;

    static boolean isOpen() {
        return shown != null && shown.isVisible();
    }

    /** the first time Kinseam opens (not in scripted runs) */
    static void firstRun() {
        if (PREFS.getBoolean("shown", false) || System.getProperty("kinseam.mcp") != null || Boolean.getBoolean("kinseam.noSetup")) {
            return;
        }
        PREFS.putBoolean("shown", true);
        open();
    }

    static void open() {
        if (shown != null) {
            shown.setVisible(true);
            shown.toFront();
            return;
        }
        final JDialog d = new JDialog(Alchemy.window, "Check My Setup", false);
        shown = d;
        final JLabel head = new JLabel("Checking...");
        head.setFont(head.getFont().deriveFont(java.awt.Font.BOLD, head.getFont().getSize2D() + 2));
        head.setBorder(BorderFactory.createEmptyBorder(12, 14, 6, 14));
        final JPanel rows = new JPanel(new GridBagLayout());
        rows.setBorder(BorderFactory.createEmptyBorder(0, 10, 6, 10));
        final Meter meter = new Meter();
        final float[] peak = {0};
        final Result[][] last = {null};
        final AlcAudio audio = AlcAudio.get();
        audio.use();   // the meter needs the input running
        final Runnable[] show = new Runnable[1];
        final int[] felt = {0};
        final Timer listen = new Timer(50, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                int press = Math.round(Alchemy.canvas.hardestPress() * 100) * 1000 + (int) Math.round(Math.toDegrees(Alchemy.canvas.hardestTilt()));
                if (press != felt[0] && last[0] != null) {
                    felt[0] = press;
                    show[0].run();   // the pen pressed harder than before
                }
                float lv = audio.getLevel();
                meter.level = lv;
                meter.repaint();
                if (lv > peak[0]) {
                    boolean crossed = peak[0] < 0.08f && lv >= 0.08f;
                    peak[0] = lv;
                    if (crossed && last[0] != null) {
                        show[0].run();   // it heard you: the Music row turns to a pass at once
                    }
                }
            }
        });
        final String[] probes = new String[6];
        show[0] = new Runnable() {

            public void run() {
                boolean mac = Alchemy.OS == AlcConstants.OS_MAC;
                Result[] r = {music(probes[0], peak[0]), midi(probes[1]), pen(Alchemy.canvas.hardestPress(), Alchemy.canvas.hardestTilt(), Alchemy.canvas.penRefused()), output(probes[2], probes[3], mac), graphics(probes[4]),
                    disk(Long.parseLong(probes[5]), ffmpeg())};
                last[0] = r;
                State[] st = new State[r.length];
                rows.removeAll();
                for (int i = 0; i < r.length; i++) {
                    st[i] = r[i].state;
                    GridBagConstraints c = new GridBagConstraints();
                    c.gridy = i * 2;
                    c.anchor = GridBagConstraints.NORTHWEST;
                    c.insets = new Insets(8, 4, 0, 8);
                    rows.add(new JLabel(mark(r[i].state)), c);
                    c.gridx = 1;
                    JLabel n = new JLabel(r[i].name);
                    n.setFont(n.getFont().deriveFont(java.awt.Font.BOLD));
                    rows.add(n, c);
                    c.gridx = 2;
                    c.weightx = 1;
                    c.fill = GridBagConstraints.HORIZONTAL;
                    rows.add(new JLabel("<html><div style='width:430px'>" + esc(r[i].words) + "</div></html>"), c);
                    if (i == 0) {
                        c.gridx = 3;
                        c.weightx = 0;
                        c.fill = GridBagConstraints.NONE;
                        rows.add(meter, c);
                    }
                    if (r[i].next.length() > 0) {
                        GridBagConstraints t = new GridBagConstraints();
                        t.gridy = i * 2 + 1;
                        t.gridx = 2;
                        t.gridwidth = 2;
                        t.anchor = GridBagConstraints.WEST;
                        t.insets = new Insets(1, 4, 0, 8);
                        JLabel nx = new JLabel("<html><small>" + esc(r[i].next) + "</small></html>");
                        nx.setForeground(AlcTheme.textDim());
                        rows.add(nx, t);
                    }
                }
                head.setText(summary(st));
                rows.revalidate();
                rows.repaint();
                d.pack();
            }
        };
        final Runnable probe = new Runnable() {

            public void run() {
                head.setText("Checking...");
                new SwingWorker<Void, Void>() {

                    protected Void doInBackground() {
                        probes[0] = listeningTo(audio.getInputName(), audio.getSavedInputName(), AlcSelfTest.musicInput());
                        probes[1] = AlcSelfTest.midiInputs();
                        probes[2] = AlcSpout.probePlatform();
                        try {
                            probes[3] = AlcNdi.get().probe();
                        } catch (Throwable t) {
                            probes[3] = "FAIL " + t;
                        }
                        try {
                            probes[4] = AlcGpu.probe();
                        } catch (Throwable t) {
                            probes[4] = "CRASH " + t;
                        }
                        probes[5] = String.valueOf(freeForReplay());
                        return null;
                    }

                    protected void done() {
                        show[0].run();
                    }
                }.execute();
            }
        };
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton again = new JButton("Run Again");
        again.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                probe.run();
            }
        });
        JButton report = new JButton("Full Report...");
        report.setToolTipText("The self-test's report, to copy and send when asking for help");
        report.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                AlcSelfTest.showDialog();
            }
        });
        JButton close = new JButton("Done");
        close.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                d.setVisible(false);
            }
        });
        buttons.add(report);
        buttons.add(again);
        buttons.add(close);
        d.getContentPane().add(head, BorderLayout.NORTH);
        d.getContentPane().add(rows, BorderLayout.CENTER);
        d.getContentPane().add(buttons, BorderLayout.SOUTH);
        d.addWindowListener(new java.awt.event.WindowAdapter() {

            @Override
            public void windowDeactivated(java.awt.event.WindowEvent e) {
                if (!d.isVisible()) {   // (still open: it goes on listening while you draw)
                    listen.stop();
                }
            }

            @Override
            public void windowActivated(java.awt.event.WindowEvent e) {
                listen.start();
            }
        });
        d.addComponentListener(new java.awt.event.ComponentAdapter() {

            @Override
            public void componentHidden(java.awt.event.ComponentEvent e) {
                listen.stop();
            }
        });
        d.setMinimumSize(new java.awt.Dimension(560, 300));
        d.pack();
        d.setLocationRelativeTo(Alchemy.window);
        AlcWindowMemory.place(d, "setupcheck", false);
        d.setVisible(true);
        listen.start();
        probe.run();
    }

    private static boolean ffmpeg() {
        try {
            return AlcRender.findFfmpeg() != null;
        } catch (Throwable t) {
            return false;
        }
    }

    /** the room on the disks the replay buffer writes to (its work folder) and saves into (Videos/Kinseam) */
    static long freeForReplay() {
        long free = new File(System.getProperty("java.io.tmpdir")).getUsableSpace();
        try {
            File out = AlcReplay.folder();
            File probe = out;
            while (probe != null && !probe.exists()) {
                probe = probe.getParentFile();
            }
            if (probe != null) {
                free = Math.min(free, probe.getUsableSpace());
            }
        } catch (Throwable ignored) {
        }
        return free;
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /** a pass tick, a warning triangle or a failure cross: the shape says it without the colour */
    private static javax.swing.Icon mark(final State s) {
        return new javax.swing.Icon() {

            public void paintIcon(java.awt.Component c, Graphics g0, int x, int y) {
                Graphics2D g = (Graphics2D) g0.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setStroke(new java.awt.BasicStroke(2.2f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
                if (s == State.PASS) {
                    g.setColor(AlcTheme.good());
                    g.drawPolyline(new int[]{x + 3, x + 7, x + 14}, new int[]{y + 9, y + 13, y + 4}, 3);
                } else if (s == State.WARN) {
                    g.setColor(AlcTheme.warn());
                    g.drawPolygon(new int[]{x + 8, x + 15, x + 1}, new int[]{y + 2, y + 15, y + 15}, 3);
                    g.drawLine(x + 8, y + 7, x + 8, y + 10);
                    g.fillOval(x + 7, y + 12, 2, 2);
                } else {
                    g.setColor(AlcTheme.bad());
                    g.drawLine(x + 3, y + 3, x + 13, y + 13);
                    g.drawLine(x + 13, y + 3, x + 3, y + 13);
                }
                g.dispose();
            }

            public int getIconWidth() {
                return 17;
            }

            public int getIconHeight() {
                return 17;
            }
        };
    }

    /** the music input's level, live */
    private static final class Meter extends JComponent {

        volatile float level;

        Meter() {
            setPreferredSize(new java.awt.Dimension(110, 12));
            setToolTipText("The sound Kinseam hears right now: clap or play music");
        }

        @Override
        protected void paintComponent(Graphics g) {
            g.setColor(AlcTheme.WELL);
            g.fillRect(0, 2, getWidth(), getHeight() - 4);
            g.setColor(AlcTheme.good());
            g.fillRect(0, 2, Math.round(getWidth() * Math.min(1f, level)), getHeight() - 4);
            g.setColor(new Color(255, 255, 255, 60));
            int t = Math.round(getWidth() * 0.08f);
            g.drawLine(t, 0, t, getHeight());   // the level that counts as heard
        }
    }
}
