/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * Kinseam: what Kinseam is busy with, in the status - long jobs (saving the replay, rendering against
 * the mix, downloading an update) show what they do, how far they are and about how long is left, then
 * say done; and a moment the drawing stopped (a stall over 120 ms) is named, not a silent hitch. Jobs
 * run in the background, so the canvas never waits for them.
 */
final class AlcBusy {

    private static final List<Job> jobs = new ArrayList<Job>();
    private static final List<Runnable> listeners = new ArrayList<Runnable>();
    private static volatile String paused;
    private static volatile long pausedUntil;

    private AlcBusy() {
    }

    /** a long job: call progress as it goes (0..1, or never for "no measure"), then done or failed */
    static final class Job {

        final String what;
        final long start = System.currentTimeMillis();
        private volatile float share = -1;

        Job(String what) {
            this.what = what;
        }

        void progress(float s) {
            share = Math.max(0, Math.min(1, s));
            changed();
        }

        float share() {
            return share;
        }

        String label() {
            return AlcBusy.label(what, share, System.currentTimeMillis() - start);
        }

        void done(String said) {
            end();
            if (said != null) {
                AlcNote.say(said);
            }
        }

        void failed(String why) {
            end();
            AlcNote.problem(what + " stopped: " + why);
        }

        private void end() {
            synchronized (jobs) {
                jobs.remove(this);
            }
            changed();
        }
    }

    static Job begin(String what) {
        Job j = new Job(what);
        synchronized (jobs) {
            jobs.add(j);
        }
        System.out.println("Kinseam: busy - " + what);
        changed();
        return j;
    }

    /** the job the status shows (the newest), or null */
    static Job current() {
        synchronized (jobs) {
            return jobs.isEmpty() ? null : jobs.get(jobs.size() - 1);
        }
    }

    /** "Rendering 40% - about 6 s left" (no guess before a second in, or under 3%) */
    static String label(String what, float share, long elapsedMs) {
        if (share < 0) {
            return what + "...";
        }
        String s = what + " " + Math.round(share * 100) + "%";
        if (elapsedMs >= 1000 && share >= 0.03f && share < 1) {
            long left = Math.round(elapsedMs * (1 - share) / share / 1000.0);
            s += " - about " + (left >= 90 ? Math.round(left / 60.0) + " min" : left + " s") + " left";
        }
        return s;
    }

    static String pausedText(long ms) {
        return "Paused " + String.format(java.util.Locale.ROOT, "%.1f", ms / 1000.0) + " s";
    }

    /** the drawing was held up this long (from the stall watcher, any thread) */
    static void paused(long ms, String why) {
        paused = pausedText(ms) + (why == null ? "" : ": " + why);
        pausedUntil = System.currentTimeMillis() + 3000;
        changed();
    }

    private static void changed() {
        final List<Runnable> l;
        synchronized (listeners) {
            l = new ArrayList<Runnable>(listeners);
        }
        for (final Runnable r : l) {
            if (SwingUtilities.isEventDispatchThread()) {
                r.run();
            } else {
                SwingUtilities.invokeLater(r);
            }
        }
    }

    /** the status pill: the current job with a thin progress bar under it, or "Paused 0.3 s" for a moment */
    static JLabel indicator() {
        final JLabel l = new JLabel() {

            @Override
            protected void paintComponent(Graphics g0) {
                Graphics2D g = (Graphics2D) g0.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(AlcTheme.WELL);
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 10, 10);
                Job j = current();
                if (j != null && j.share() >= 0) {
                    g.setColor(AlcTheme.accent());
                    g.fillRect(6, getHeight() - 4, Math.round((getWidth() - 12) * j.share()), 2);
                }
                g.dispose();
                super.paintComponent(g0);
            }
        };
        l.setFont(AlcConstants.FONT_MEDIUM);
        l.setBorder(javax.swing.BorderFactory.createEmptyBorder(2, 8, 4, 8));
        l.setVisible(false);
        final Runnable update = new Runnable() {

            public void run() {
                Job j = current();
                boolean pause = j == null && paused != null && System.currentTimeMillis() < pausedUntil;
                String t = j != null ? j.label() : pause ? paused : null;
                if ((t != null) != l.isVisible() && l.getParent() != null) {
                    l.getParent().revalidate();
                }
                l.setVisible(t != null);
                if (t != null) {
                    l.setText(t);
                    l.setForeground(pause ? AlcTheme.GOLD : AlcTheme.text());
                    l.setToolTipText(pause ? "The drawing stopped for a moment while Kinseam did this. Help > Kinseam Self-Test lists recent ones."
                            : "Runs in the background: you can keep drawing");
                }
                l.repaint();
            }
        };
        synchronized (listeners) {
            listeners.add(update);
        }
        new Timer(500, new ActionListener() {   // the time left counts down, and Paused goes

            public void actionPerformed(ActionEvent e) {
                update.run();
            }
        }).start();
        return l;
    }
}
