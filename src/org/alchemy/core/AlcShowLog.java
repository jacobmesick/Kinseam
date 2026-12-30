/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Desktop;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.prefs.Preferences;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * The Show Log: a folder for each show (Videos/Kinseam/Shows) with show.txt, what happened and when, and a small
 * picture of the canvas each minute. A show starts when the picture first goes out, or at the first mark. Mark This
 * (M, or a MIDI pad) notes a moment with a bigger picture and the drawing itself as a living SVG, which can be opened and dance
 * again, and saves a replay when the buffer is on.
 */
final class AlcShowLog {

    static final String MIDI_KEY = "markthis";
    private static final Preferences P = Preferences.userRoot().node("org/alchemy/show");
    private static final int LOOK_MS = 250, LOOKS = 4;
    private static final long PICTURE_MS = Long.getLong("kinseam.showPictureMs", 60000);
    private static final int SMALL = 640, BIG = 1600;
    /** marks closer than this share one replay */
    private static final long REPLAY_GAP_MS = 5000;

    private static volatile File dir;   // this show's folder; null: no show
    private static volatile boolean on = P.getBoolean("on", true);
    private static AlcShowWatch watch;
    private static int looks, marks;
    private static float loudest, minuteLoudest;
    private static long pictureAt, replayAt, outSince;
    private static String lastPicture = "";
    private static AlcShowWatch.Now latest;
    private static ExecutorService writer;

    private AlcShowLog() {
    }

    static boolean isOn() {
        return on;
    }

    /** Ticked: a new show from now. Unticked: this one is over */
    static void setOn(boolean want) {
        P.putBoolean("on", want);
        on = want;
        end("The Show Log was switched off");
        if (want) {
            begin();
        }
    }

    /** Once, at start up */
    static void start() {
        new Timer(LOOK_MS, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                try {
                    tick();
                } catch (RuntimeException ignored) {
                    // a log must never get in the way
                }
            }
        }).start();
        Runtime.getRuntime().addShutdownHook(new Thread("Kinseam show log") {

            @Override
            public void run() {
                end("Kinseam closed");
                ExecutorService w = writer;
                if (w != null) {
                    w.shutdown();
                    try {
                        w.awaitTermination(2, TimeUnit.SECONDS);
                    } catch (InterruptedException ignored) {
                        // closing anyway
                    }
                }
            }
        });
    }

    private static long now() {
        return System.nanoTime() / 1000000L;
    }

    private static void tick() {
        if (AlcTime.isVirtual() || Alchemy.canvas == null) {
            return;   // a video render drives its own clock: not a show
        }
        if (AlcAudio.get().isRunning()) {
            loudest = Math.max(loudest, AlcAudio.get().getRawLevel());
        }
        if (++looks < LOOKS) {
            return;
        }
        looks = 0;
        AlcShowWatch.Now n = gather();
        latest = n;
        minuteLoudest = Math.max(minuteLoudest, loudest);
        loudest = 0;
        if (!on) {
            return;   // only marks
        }
        if (dir == null) {
            if (n.picture.isEmpty()) {
                return;
            }
            begin();
        }
        for (String s : watch.look(n, now())) {
            note(s);
        }
        if (now() - pictureAt >= PICTURE_MS) {
            pictureAt = now();
            String name = new SimpleDateFormat("HH.mm.ss").format(new Date()) + ".jpg";
            note(summary(n) + ", picture " + name);
            minuteLoudest = 0;
            picture(name, SMALL, null);
        }
    }

    private static String summary(AlcShowWatch.Now n) {
        return "Now: " + (n.listening ? "sound up to " + Math.round(minuteLoudest * 100) + "%" : "not listening") + ", " + Math.round(n.bpm) + " BPM from "
                + n.source + ", " + Math.round(AlcFrameClock.get().getFramesPerSecond()) + " frames a second, shapes: " + Alchemy.canvas.shapes.size()
                + ", brush: " + n.brush;
    }

    /** How the show stands */
    private static AlcShowWatch.Now gather() {
        AlcShowWatch.Now n = new AlcShowWatch.Now();
        n.listening = AlcAudio.get().isRunning();
        n.level = loudest;
        AlcAudioClock clock = AlcAudioClock.get();
        n.bpm = clock.getBpm();
        float heard = AlcAudio.get().getBpm();
        n.source = AlcOscSync.get().getBpm() > 0 ? "OSC" : clock.isLocked() ? "the lock" : heard >= 40 && heard <= 240 ? "the music" : "nobody (120)";
        String out = AlcOnAir.liveWhat(AlcSpout.get().isOn(), AlcNdi.get().isOn());
        n.picture = out == null ? "" : out;
        if (n.picture.isEmpty()) {
            outSince = now();
        }
        n.pictureAge = Math.min(AlcSpout.get().pictureAge(), now() - outSince);
        n.brush = AlcBrushList.currentName(AlcBrushEntries.current());
        String v = AlcRecipes.variation();
        if (n.brush != null && n.brush.equals(AlcRecipes.current()) && v.length() > 0) {
            n.brush += " > " + v;
        }
        n.canvas = Alchemy.canvas.getWidth() + "x" + Alchemy.canvas.getHeight();
        StringBuilder b = new StringBuilder();
        AlcPlugins p = Alchemy.plugins;
        for (int i = 0; p != null && p.affects != null && i < p.affects.length; i++) {
            if (p.currentAffects[i]) {
                b.append(b.length() == 0 ? "" : ", ").append(p.affects[i].getName());
            }
        }
        n.modifiers = b.toString();
        n.effects = !AlcGpuFx.on ? "off" : "on (Glow " + AlcGpuFx.glow + ", Trails " + AlcGpuFx.trails + ", Strobe " + AlcGpuFx.strobe + ")";
        return n;
    }

    private static void begin() {
        File f = new File(root(), new SimpleDateFormat("yyyy-MM-dd HH.mm").format(new Date()));
        for (int i = 2; f.exists(); i++) {
            f = new File(root(), new SimpleDateFormat("yyyy-MM-dd HH.mm").format(new Date()) + " (" + i + ")");
        }
        f.mkdirs();
        watch = new AlcShowWatch();
        marks = 0;
        minuteLoudest = 0;
        pictureAt = now() - PICTURE_MS;   // the first one at once
        dir = f;
        write("The show starts (Kinseam " + AlcSelfTest.version() + ")");
    }

    private static void end(String why) {
        write(why);
        dir = null;
    }

    /** what a pad does (the checks count it) */
    static Runnable markAction = new Runnable() {

        public void run() {
            mark();
        }
    };

    /** From the event thread or a MIDI one */
    static void markSoon() {
        SwingUtilities.invokeLater(markAction);
    }

    /** This moment: a line, a big picture and, with the buffer on, a replay. With the log switched off, only the marks are kept */
    static void mark() {
        if (dir == null) {
            begin();
        }
        marks++;
        String name = "Mark " + marks + "  " + new SimpleDateFormat("HH.mm.ss").format(new Date()) + ".jpg";
        AlcLivingDrawing drawing = null;
        long t0 = System.nanoTime();
        try {
            drawing = AlcLiving.get().drawing(true);
            if (drawing.strokes().isEmpty() && drawing.puppet == null) {
                drawing = null;
            }
        } catch (RuntimeException ex) {
            ex.printStackTrace();   // the mark itself still counts
        }
        AlcFrameLog.part("Mark: the drawing", System.nanoTime() - t0);
        AlcShowWatch.Now n = latest == null ? gather() : latest;
        write("=== MARK " + marks + " ===  " + summary(n) + ", canvas " + n.canvas + ", modifiers " + (n.modifiers.isEmpty() ? "none" : n.modifiers)
                + ", effects " + n.effects + ", picture " + name + (drawing == null ? "" : ", drawing " + svgName(name)));
        picture(name, BIG, drawing);
        boolean replay = AlcReplay.isOn() && (replayAt == 0 || now() - replayAt > REPLAY_GAP_MS);
        if (replay) {
            replayAt = now();
            AlcReplayUi.saveNow();
        }
        AlcNote.say("Mark " + marks + (drawing == null ? "" : ": the drawing is kept") + (replay ? (drawing == null ? ": " : ", and ") + "saving the last "
                + AlcReplay.seconds() + " s" + (drawing == null ? " too" : "") : ""));
    }

    private static String svgName(String picture) {
        return picture.substring(0, picture.length() - 4) + ".svg";
    }

    /** One thing that happened, if a show is on and logged. Any thread */
    static void note(String what) {
        if (on) {
            write(what);
        }
    }

    private static void write(String what) {
        final File d = dir;
        if (d == null) {
            return;
        }
        final String line = new SimpleDateFormat("HH:mm:ss").format(new Date()) + "  " + what + System.lineSeparator();
        later(new Runnable() {

            public void run() {
                try {
                    Files.write(new File(d, "show.txt").toPath(), line.getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                } catch (Exception ignored) {
                    // a full disk mustn't stop the show
                }
            }
        });
    }

    /** The canvas as it goes out, drawn small at once (no full-size copy) and written in the background; a mark's drawing with it */
    private static void picture(final String name, int wide, final AlcLivingDrawing drawing) {
        final File d = dir;
        AlcCanvas c = Alchemy.canvas;
        if (d == null || c.getWidth() < 1 || c.getHeight() < 1) {
            return;
        }
        long t0 = System.nanoTime();
        double k = Math.min(1, wide / (double) c.getWidth());
        final BufferedImage im = new BufferedImage(Math.max(1, (int) (c.getWidth() * k)), Math.max(1, (int) (c.getHeight() * k)), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = im.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.scale(k, k);
        c.paintForOutput(g);
        g.dispose();
        AlcFrameLog.part("Show Log picture", System.nanoTime() - t0);
        later(new Runnable() {

            public void run() {
                byte[] jpg = new byte[0];
                try {
                    java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
                    javax.imageio.ImageIO.write(im, "jpg", b);
                    jpg = b.toByteArray();
                    Files.write(new File(d, name).toPath(), jpg);
                } catch (Exception ignored) {
                    // the line in show.txt is what matters
                }
                if (drawing != null) {
                    try {
                        AlcLiving.write(drawing, jpg, new File(d, svgName(name)));
                    } catch (Exception ex) {
                        write("The drawing of " + name.substring(0, name.length() - 4) + " could not be saved: " + ex.getMessage());
                    }
                }
            }
        });
    }

    private static synchronized void later(Runnable r) {
        if (writer == null) {
            writer = Executors.newSingleThreadExecutor(new ThreadFactory() {

                public Thread newThread(Runnable job) {
                    Thread t = new Thread(job, "Kinseam show writer");
                    t.setDaemon(true);
                    t.setPriority(Thread.MIN_PRIORITY);
                    return t;
                }
            });
        }
        if (!writer.isShutdown()) {
            writer.execute(r);
        }
    }

    static File root() {
        return new File(AlcReplay.folder(), "Shows");
    }

    /** show.txt of this show, else of the one before; null if there was none */
    static File newest() {
        File d = dir;
        if (d != null) {
            return new File(d, "show.txt");
        }
        File best = null;
        File[] all = root().listFiles();
        for (int i = 0; all != null && i < all.length; i++) {
            File f = new File(all[i], "show.txt");
            if (f.exists() && (best == null || f.lastModified() > best.lastModified())) {
                best = f;
            }
        }
        return best;
    }

    static void openFolder() {
        File f = newest();
        File d = f == null ? root() : f.getParentFile();
        d.mkdirs();
        try {
            Desktop.getDesktop().open(d);
        } catch (Exception ex) {
            AlcNote.say("The shows are in " + d.getPath());
        }
    }
}
