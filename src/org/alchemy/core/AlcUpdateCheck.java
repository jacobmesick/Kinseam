/*
 *  This file is part of the Kinseam project, a fork of Alchemy (GPL v3 or later).
 */
package org.alchemy.core;

import java.awt.BorderLayout;
import java.io.File;
import java.util.List;
import java.util.prefs.Preferences;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

/**
 * Help > Check for updates: asks the project's GitHub Releases for the latest version, shows what's
 * new, downloads the update zip, checks it and hands over to Help > Install update and restart. At
 * start-up (once a day, can be turned off) it only says, in a small note, that an update is ready.
 */
final class AlcUpdateCheck {

    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/updater");
    private static final long DAY = 24L * 60 * 60 * 1000;

    private AlcUpdateCheck() {
    }

    static boolean autoCheck() {
        return PREFS.getBoolean("autoCheck", true);
    }

    static void setAutoCheck(boolean on) {
        PREFS.putBoolean("autoCheck", on);
    }

    /** Help > Check for updates... */
    static void checkFromMenu() {
        ask(false);
    }

    /** At start-up: quietly, at most once a day; a note if there is something new (once per version) */
    static void checkAtStartup() {
        boolean test = Boolean.getBoolean("kinseam.testAutoUpdate");
        boolean ownFeed = System.getProperty("kinseam.updateFeed") != null;
        if (!test && !autoCheck()) {
            return;
        }
        long now = System.currentTimeMillis();
        if (!test && !ownFeed && now - PREFS.getLong("lastCheck", 0) < DAY) {
            return;
        }
        PREFS.putLong("lastCheck", now);
        ask(true);
    }

    /** A check or a download is running (Swing thread only): another click starts nothing new */
    private static boolean busy;
    /** The download's progress window, while there is one */
    private static JDialog progress;

    /** Ask the feed in the background, then answer on the Swing thread */
    private static void ask(final boolean startup) {
        if (busy) {
            if (progress != null && !startup) {
                progress.toFront();
            }
            return;
        }
        busy = true;
        Thread t = new Thread(new Runnable() {

            public void run() {
                AlcUpdateFeed.Release r = null;
                Exception err = null;
                try {
                    r = AlcUpdateFeed.latest(AlcUpdateFeed.feed());
                } catch (Exception ex) {
                    err = ex;
                }
                final AlcUpdateFeed.Release rel = r;
                final Exception e = err;
                SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        answer(rel, e, startup);
                    }
                });
            }
        }, "Kinseam update check");
        t.setDaemon(true);
        t.start();
    }

    private static void answer(AlcUpdateFeed.Release r, Exception err, boolean startup) {
        busy = false;   // the question below is modal; a download sets it again
        String current = AlcUpdateFeed.current();
        if (startup) {
            if (err != null || !AlcUpdateFeed.newer(r, current)) {
                return;   // no network, or nothing new: say nothing mid-set
            }
            if (Boolean.getBoolean("kinseam.testAutoUpdate")) {
                download(r, true);
                return;
            }
            if (r.version.equals(PREFS.get("noted", ""))) {
                return;
            }
            PREFS.put("noted", r.version);
            if (Alchemy.window != null) {
                AlcMidiMap.toast(Alchemy.window.getContentPane(), "Kinseam " + r.version + " is ready: Help > Check for updates");
            }
            return;
        }
        if (err != null) {
            JOptionPane.showMessageDialog(Alchemy.window,
                    "Kinseam couldn't check for updates:\n" + err.getMessage()
                    + "\n\nCheck the internet connection and try again.",
                    "Check for updates", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (!AlcUpdateFeed.newer(r, current)) {
            JOptionPane.showMessageDialog(Alchemy.window,
                    "Kinseam is up to date.\n\nThis is " + current + "; the latest release is " + r.version + ".",
                    "Check for updates", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        if (r.updateUrl == null) {
            Object[] options = {"Open the release page", "Later"};
            int c = JOptionPane.showOptionDialog(Alchemy.window,
                    r.name + " is out, but it needs the full installer (it changes more than Kinseam itself).\n"
                    + "Download the installer from the release page and run it; your brushes and settings are kept.",
                    "Kinseam update", JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null, options, options[0]);
            if (c == 0) {
                browse(r.page);
            }
            return;
        }
        JTextArea notes = new JTextArea(r.notes.length() > 0 ? r.notes : "(no notes)");
        notes.setEditable(false);
        notes.setLineWrap(true);
        notes.setWrapStyleWord(true);
        notes.setRows(Math.min(14, Math.max(4, r.notes.split("\n").length + 1)));
        notes.setColumns(52);
        JPanel p = new JPanel(new BorderLayout(0, 8));
        p.add(new JLabel(r.name + " is ready (this is " + current + "). What's new:"), BorderLayout.NORTH);
        p.add(new JScrollPane(notes), BorderLayout.CENTER);
        String after = "Kinseam will download it, close, put the new files in and open again.\n"
                + "The files it replaces are kept in update\\backups.";
        if (Alchemy.canvas != null && Alchemy.canvas.shapes.size() > 0) {
            after += "\nThe drawing on the canvas will be closed - save it first if you want to keep it.";
        }
        p.add(new JLabel("<html>" + after.replace("\n", "<br>") + "</html>"), BorderLayout.SOUTH);
        Object[] options = {"Download and restart", "Later"};
        int c = JOptionPane.showOptionDialog(Alchemy.window, p, "Kinseam update",
                JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, options[0]);
        if (c == 0) {
            download(r, false);
        }
    }

    /** Download with a progress window, check, unpack into update/ and restart */
    private static void download(final AlcUpdateFeed.Release r, final boolean quiet) {
        if (!AlcUpdateFeed.allowed(r.updateUrl) || !AlcUpdateFeed.allowed(r.shaUrl)) {
            fail("the download isn't on GitHub (" + r.updateUrl + ")", quiet);
            return;
        }
        if (busy) {
            return;
        }
        busy = true;
        final JDialog d = new JDialog(Alchemy.window, "Downloading " + r.name, false);
        progress = d;
        final JProgressBar bar = new JProgressBar(0, 1000);
        bar.setStringPainted(true);
        bar.setString("Starting...");
        final boolean[] stop = {false};
        JButton cancel = new JButton("Cancel");
        cancel.addActionListener(new java.awt.event.ActionListener() {

            public void actionPerformed(java.awt.event.ActionEvent e) {
                stop[0] = true;
            }
        });
        JPanel p = new JPanel(new BorderLayout(8, 8));
        p.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        p.add(bar, BorderLayout.CENTER);
        p.add(cancel, BorderLayout.EAST);
        d.setContentPane(p);
        d.setSize(420, 90);
        d.setLocationRelativeTo(Alchemy.window);
        d.setVisible(true);
        Thread t = new Thread(new Runnable() {

            public void run() {
                File zip = new File(AlcUpdater.dir(), "downloads" + File.separator + "Kinseam-update-" + r.version + ".zip");
                List<String> got = null;
                Exception err = null;
                try {
                    String sha = AlcUpdateFeed.shaOf(AlcUpdateFeed.text(r.shaUrl));
                    if (sha.length() == 0) {
                        throw new java.io.IOException("the release has no usable checksum");
                    }
                    AlcUpdateFeed.fetch(r.updateUrl, zip, sha, new AlcUpdateFeed.Progress() {

                        public boolean at(final long done, final long total) {
                            SwingUtilities.invokeLater(new Runnable() {

                                public void run() {
                                    if (total > 0) {
                                        bar.setValue((int) (1000 * done / total));
                                    }
                                    bar.setString((done >> 20) + " of " + (total > 0 ? (total >> 20) + " MB" : "? MB"));
                                }
                            });
                            return !stop[0];
                        }
                    });
                    got = AlcUpdateFeed.unpack(zip, AlcUpdater.dir());
                } catch (Exception ex) {
                    err = ex;
                } finally {
                    zip.delete();
                    new File(AlcUpdater.dir(), "downloads").delete();
                }
                final Exception e = err;
                final boolean cancelled = stop[0];
                SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        d.dispose();
                        progress = null;
                        busy = false;
                        if (cancelled) {
                            return;
                        }
                        if (e != null) {
                            fail(e.getMessage(), quiet);
                            return;
                        }
                        List<String> files = AlcUpdater.pending();
                        if (files.isEmpty()) {
                            fail("the download holds nothing new", quiet);
                            return;
                        }
                        AlcUpdater.restart(files);
                    }
                });
            }
        }, "Kinseam update download");
        t.setDaemon(true);
        t.start();
    }

    private static void fail(String why, boolean quiet) {
        System.err.println("Kinseam update: " + why);
        if (!quiet) {
            JOptionPane.showMessageDialog(Alchemy.window, "The update was not installed:\n" + why
                    + "\n\nNothing was changed. Try again later, or download the installer from GitHub.",
                    "Kinseam update", JOptionPane.ERROR_MESSAGE);
        }
    }

    private static void browse(String url) {
        try {
            if (url != null && java.awt.Desktop.isDesktopSupported()) {
                java.awt.Desktop.getDesktop().browse(new java.net.URI(url));
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(Alchemy.window, "Open this page in a browser:\n" + url,
                    "Kinseam update", JOptionPane.INFORMATION_MESSAGE);
        }
    }
}
