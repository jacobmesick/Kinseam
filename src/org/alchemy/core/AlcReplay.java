/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.prefs.Preferences;

/**
 * Kinseam replay buffer: while it is on, the output picture (what Spout sends) is recorded at
 * 30 frames a second into two-second pieces that are written over after about 80 seconds, and the
 * sound the Audio panel hears goes into a ring in memory. Save Replay makes an MP4 of the last
 * 15, 30, 45 or 60 seconds, shaped for where it will be posted: Vertical 9:16, Portrait 4:5,
 * Square, Wide 16:9 or as on screen; Fit keeps the whole canvas and fills the rest with the
 * background colour, Crop fills the frame. Needs ffmpeg (bundled with the Windows installer).
 * <p>
 * The drawing thread only copies the frame (30 times a second); a writer thread hands it to
 * ffmpeg on the wall clock, so the video keeps time with the sound. If the computer falls behind,
 * the recording repeats a frame; the show never waits for it.
 */
public final class AlcReplay {

    public static final int FPS = 30, PIECE_S = 2, PIECES = 40;
    public static final int[] LENGTHS = {15, 30, 45, 60};
    public static final String[] FORMATS = {"vertical", "portrait", "square", "wide", "screen"};
    public static final String[] FORMAT_LABELS = {"Vertical 9:16 (TikTok, Reels, Shorts, Stories)", "Portrait 4:5 (Instagram, Facebook feed)",
        "Square 1:1 (any feed)", "Wide 16:9 (YouTube, Facebook, X)", "As on screen"};
    public static final String[] QUALITIES = {"high", "small"};
    public static final String[] QUALITY_LABELS = {"High (1080)", "Smaller file (720)"};
    static final int RATE = 44100;
    private static final boolean DEBUG = Boolean.getBoolean("kinseam.replayDebug");
    private static final Preferences P = Preferences.userRoot().node("org/alchemy/replay");

    private AlcReplay() {
    }

    // ============================================================ settings

    public static int seconds() {
        return validSeconds(P.getInt("seconds", 30));
    }

    public static String format() {
        String f = P.get("format", "vertical");
        return indexOf(FORMATS, f) >= 0 ? f : "vertical";
    }

    public static String quality() {
        return "small".equals(P.get("quality", "high")) ? "small" : "high";
    }

    public static boolean fit() {
        return P.getBoolean("fit", true);
    }

    public static boolean sound() {
        return P.getBoolean("sound", true);
    }

    /** Loud enough for social: the sound brought to -14 LUFS (what the platforms play at) */
    public static boolean loud() {
        return P.getBoolean("loud", true);
    }

    public static void setLoud(boolean on) {
        P.putBoolean("loud", on);
        AlcWindowMemory.flushSoon();
    }

    public static void setChoices(int seconds, String format, String quality, boolean fit, boolean sound) {
        P.putInt("seconds", validSeconds(seconds));
        P.put("format", indexOf(FORMATS, format) >= 0 ? format : "vertical");
        P.put("quality", "small".equals(quality) ? "small" : "high");
        P.putBoolean("fit", fit);
        P.putBoolean("sound", sound);
        AlcWindowMemory.flushSoon();
    }

    /** 15, 30, 45 or 60: the nearest at or below (15 at least) */
    static int validSeconds(int s) {
        int best = LENGTHS[0];
        for (int l : LENGTHS) {
            if (l <= s) {
                best = l;
            }
        }
        return best;
    }

    /** where clips go: Videos/Kinseam in the home folder (-Dkinseam.replayDir to choose) */
    public static File folder() {
        String d = System.getProperty("kinseam.replayDir");
        if (d != null && d.length() > 0) {
            return new File(d);
        }
        File home = new File(System.getProperty("user.home"));
        File videos = new File(home, Alchemy.OS == AlcConstants.OS_MAC ? "Movies" : "Videos");
        return new File(videos, "Kinseam");
    }

    // ============================================================ shapes

    /** the clip's size for a format and quality, from the canvas's size (even numbers) */
    static int[] size(String format, String quality, int cw, int ch) {
        boolean small = "small".equals(quality);
        int s = small ? 720 : 1080;
        if ("portrait".equals(format)) {
            return new int[]{s, s * 5 / 4};
        } else if ("square".equals(format)) {
            return new int[]{s, s};
        } else if ("wide".equals(format)) {
            return new int[]{s * 16 / 9, s};
        } else if ("screen".equals(format)) {
            int max = small ? 1280 : 1920;
            double k = Math.min(1, max / (double) Math.max(cw, ch));
            return new int[]{even(cw * k), even(ch * k)};
        }
        return new int[]{s, s * 16 / 9};
    }

    private static int even(double v) {
        return Math.max(2, (int) Math.round(v / 2) * 2);
    }

    /** ffmpeg's picture filter: Fit (padded with the background colour) or Crop to the format's size */
    static String filter(String format, String quality, boolean fit, Color bg, int cw, int ch) {
        int[] s = size(format, quality, cw, ch);
        String wh = s[0] + ":" + s[1];
        if ("screen".equals(format)) {
            return "scale=" + wh + ":flags=lanczos,setsar=1";
        }
        if (fit) {
            return "scale=" + wh + ":force_original_aspect_ratio=decrease:flags=lanczos,pad=" + wh + ":(ow-iw)/2:(oh-ih)/2:color=0x"
                    + String.format(Locale.ROOT, "%02x%02x%02x", bg.getRed(), bg.getGreen(), bg.getBlue()) + ",setsar=1";
        }
        return "scale=" + wh + ":force_original_aspect_ratio=increase:flags=lanczos,crop=" + wh + ",setsar=1";
    }

    static String fileName(Date when, int seconds, String format) {
        String shape = "portrait".equals(format) ? "4x5" : "square".equals(format) ? "1x1" : "wide".equals(format) ? "16x9"
                : "screen".equals(format) ? "screen" : "9x16";
        return new java.text.SimpleDateFormat("'Kinseam' yyyy-MM-dd HH-mm-ss", Locale.ROOT).format(when) + " " + seconds + "s " + shape + ".mp4";
    }

    // ============================================================ the recorded pieces

    /** one two-second piece: its file and where it sits in the recording, in seconds */
    static final class Piece {

        final String file;
        final double start, end;

        Piece(String file, double start, double end) {
            this.file = file;
            this.start = start;
            this.end = end;
        }
    }

    /** the pieces a save takes, how far into the first the clip starts, and how long it is */
    static final class Cut {

        final List<Piece> pieces = new ArrayList<Piece>();
        double offset, length;
    }

    /** ffmpeg's piece list (csv: file,start,end) */
    static List<Piece> pieces(String csv) {
        List<Piece> out = new ArrayList<Piece>();
        for (String line : csv.split("\r?\n")) {
            String[] w = line.trim().split(",");
            if (w.length < 3) {
                continue;
            }
            try {
                out.add(new Piece(w[0], Double.parseDouble(w[1]), Double.parseDouble(w[2])));
            } catch (NumberFormatException ex) {
                // a line being written: skip it
            }
        }
        return out;
    }

    /** the pieces covering from..to (recording seconds), or null if none are kept */
    static Cut cut(List<Piece> all, double from, double to) {
        Cut c = new Cut();
        for (Piece p : all) {
            if (p.end > from && p.start < to) {
                c.pieces.add(p);
            }
        }
        if (c.pieces.isEmpty()) {
            return null;
        }
        double first = c.pieces.get(0).start, last = c.pieces.get(c.pieces.size() - 1).end;
        double a = Math.max(from, first), b = Math.min(to, last);
        if (b <= a) {
            return null;
        }
        c.offset = a - first;
        c.length = b - a;
        return c;
    }

    // ============================================================ the sound

    /** the last seconds of sound, each sample's time known (from the time each block arrived) */
    static final class Ring {

        private final float[] buf;
        private final int rate;
        private long total;          // samples ever added
        private double anchorMs = Double.NaN;   // the time of sample 0, kept up with the clock

        Ring(int rate, int seconds) {
            this.rate = rate;
            this.buf = new float[rate * seconds];
        }

        /** a block of samples whose last one arrived at nowMs */
        synchronized void add(float[] s, int count, long nowMs) {
            for (int i = 0; i < count; i++) {
                buf[(int) ((total + i) % buf.length)] = s[i];
            }
            total += count;
            double a = nowMs - total * 1000.0 / rate;
            // the sound card's clock and the computer's drift a little: follow slowly, jump on a gap
            anchorMs = Double.isNaN(anchorMs) || Math.abs(a - anchorMs) > 500 ? a : anchorMs * 0.98 + a * 0.02;
        }

        synchronized boolean isEmpty() {
            return total == 0;
        }

        /** write fromMs..toMs as a 16-bit mono WAV; returns the samples written (0: none kept) */
        int writeWav(File f, long fromMs, long toMs) throws IOException {
            return writeWav(f, fromMs, toMs, null);
        }

        /** the same, brought to -14 LUFS first when loud is given (it says what was done) */
        int writeWav(File f, long fromMs, long toMs, AlcLoudness.Result[] loud) throws IOException {
            float[] out;
            synchronized (this) {
                if (total == 0) {
                    return 0;
                }
                long first = Math.max(0, total - buf.length);
                long a = Math.max(first, (long) Math.floor((fromMs - anchorMs) * rate / 1000.0));
                long b = Math.min(total, (long) Math.ceil((toMs - anchorMs) * rate / 1000.0));
                if (b <= a) {
                    return 0;
                }
                out = new float[(int) (b - a)];
                for (int i = 0; i < out.length; i++) {
                    out[i] = buf[(int) ((a + i) % buf.length)];
                }
            }
            if (loud != null) {
                loud[0] = AlcLoudness.makeLoud(out, rate);   // on the samples, before they are rounded to 16 bits
            }
            ByteBuffer bb = ByteBuffer.allocate(44 + out.length * 2).order(ByteOrder.LITTLE_ENDIAN);
            bb.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36 + out.length * 2).put("WAVE".getBytes(StandardCharsets.US_ASCII));
            bb.put("fmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16).putShort((short) 1).putShort((short) 1)
                    .putInt(rate).putInt(rate * 2).putShort((short) 2).putShort((short) 16);
            bb.put("data".getBytes(StandardCharsets.US_ASCII)).putInt(out.length * 2);
            for (float v : out) {
                bb.putShort((short) Math.round(Math.max(-1, Math.min(1, v)) * 32767));
            }
            java.nio.file.Files.write(f.toPath(), bb.array());
            return out.length;
        }
    }

    // ============================================================ ffmpeg commands

    /** recording: raw frames in on stdin, two-second pieces (written over after PIECES) out */
    static List<String> recordCommand(String ff, int w, int h, String encoder, File dir) {
        List<String> c = new ArrayList<String>();
        add(c, ff, "-v", "error", "-y", "-f", "rawvideo", "-pix_fmt", "bgra", "-s", w + "x" + h, "-r", String.valueOf(FPS), "-i", "-");
        add(c, "-c:v", encoder);
        if ("libx264".equals(encoder)) {
            add(c, "-preset", "veryfast", "-crf", "18");
        } else {
            add(c, "-b:v", "16M");
        }
        // even pieces: a keyframe every PIECE_S and none on scene changes; the cut allows for the
        // keyframe's time rounding just under PIECE_S (else that piece runs on to the next one)
        add(c, "-pix_fmt", "yuv420p", "-g", String.valueOf(FPS * PIECE_S), "-sc_threshold", "0",
                "-force_key_frames", "expr:gte(t,n_forced*" + PIECE_S + ")",
                "-f", "segment", "-segment_time", String.valueOf(PIECE_S), "-segment_time_delta", "0.05", "-segment_format", "mpegts",
                "-segment_wrap", String.valueOf(PIECES), "-segment_list", new File(dir, "list.csv").getPath(),
                "-segment_list_type", "csv", "-segment_list_size", String.valueOf(PIECES), "-segment_list_flags", "+live",
                new File(dir, "piece%03d.ts").getPath());
        return c;
    }

    /** saving: the joined pieces from offset for length seconds, the sound (or none), shaped and made ready to post */
    static List<String> saveCommand(String ff, File joined, double offset, double length, File wav, String filter, String quality, File out) {
        boolean small = "small".equals(quality);
        List<String> c = new ArrayList<String>();
        // (no -ss seek into the joined pieces: ffmpeg then loses where the picture starts against the
        // sound - a cut 0.5 s in left 1.5 s without picture. The picture is trimmed from its own first frame.)
        add(c, ff, "-v", "error", "-y", "-i", joined.getPath());
        if (wav != null) {
            add(c, "-i", wav.getPath());
        }
        add(c, "-t", AlcRender.seconds(Math.round(length * 1000)), "-map", "0:v:0");
        if (wav != null) {
            add(c, "-map", "1:a:0");
        }
        String trim = "setpts=PTS-STARTPTS,trim=start=" + AlcRender.seconds(Math.round(offset * 1000)) + ",setpts=PTS-STARTPTS,";
        add(c, "-vf", trim + filter, "-r", String.valueOf(FPS), "-c:v", "libx264", "-preset", "fast", "-crf", small ? "23" : "20",
                "-maxrate", small ? "5M" : "10M", "-bufsize", small ? "10M" : "20M", "-pix_fmt", "yuv420p",
                "-profile:v", "high", "-level", "4.1");
        if (wav != null) {
            add(c, "-c:a", "aac", "-b:a", "192k", "-ar", String.valueOf(RATE), "-ac", "2");
        } else {
            add(c, "-an");
        }
        add(c, "-movflags", "+faststart", out.getPath());
        return c;
    }

    private static void add(List<String> c, String... a) {
        for (String s : a) {
            c.add(s);
        }
    }

    private static int indexOf(String[] a, String s) {
        for (int i = 0; i < a.length; i++) {
            if (a[i].equals(s)) {
                return i;
            }
        }
        return -1;
    }

    // ============================================================ recording

    private static final Object LOCK = new Object();
    private static volatile Recorder rec;
    private static final Ring SOUND = new Ring(RATE, 70);
    private static volatile String lastError;
    private static final List<Runnable> listeners = new java.util.concurrent.CopyOnWriteArrayList<Runnable>();

    /** told (on the Swing thread) when the buffer starts, stops or a save ends */
    public static void addListener(Runnable r) {
        listeners.add(r);
    }

    private static void tell() {
        javax.swing.SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                for (Runnable r : listeners) {
                    r.run();
                }
            }
        });
    }

    public static boolean isOn() {
        return rec != null;
    }

    /** seconds kept so far (up to 60) */
    public static int keptSeconds() {
        Recorder r = rec;
        return r == null ? 0 : (int) Math.min(60, (AlcTime.ms() - r.t0) / 1000);
    }

    public static String lastError() {
        return lastError;
    }

    private static boolean hooked;

    /** pieces left in the temp folder by a Kinseam that didn't quit cleanly */
    private static void cleanLeftovers() {
        File[] dirs = new File(System.getProperty("java.io.tmpdir")).listFiles();
        for (File d : dirs == null ? new File[0] : dirs) {
            if (d.isDirectory() && (d.getName().startsWith("kinseam-replay") || d.getName().startsWith("kinseam-clip"))
                    && System.currentTimeMillis() - d.lastModified() > 10 * 60 * 1000L) {
                File[] all = d.listFiles();
                for (File f : all == null ? new File[0] : all) {
                    f.delete();
                }
                d.delete();
            }
        }
    }

    /** the Audio panel's sound (after its delay, as the brushes hear it) */
    static void sound(float[] samples, int count, long now) {
        if (rec != null && !AlcTime.isVirtual()) {
            SOUND.add(samples, count, now);
        }
    }

    /** turn the buffer on or off; null if done, else why not */
    public static String setOn(boolean on) {
        synchronized (LOCK) {
            if (!on) {
                Recorder r = rec;
                rec = null;
                if (r != null) {
                    r.stop();
                }
                tell();
                return null;
            }
            if (rec != null) {
                return null;
            }
            String ff = AlcRender.findFfmpeg();
            if (ff == null) {
                return lastError = "The replay buffer needs ffmpeg, which wasn't found (it comes with the Windows installer; "
                        + "on the Mac: brew install ffmpeg).";
            }
            AlcCanvas c = Alchemy.canvas;
            if (c == null) {
                return "No canvas yet.";
            }
            if (!hooked) {
                hooked = true;
                cleanLeftovers();
                Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {

                    public void run() {
                        setOn(false);   // stop ffmpeg and delete the pieces when Kinseam quits
                    }
                }, "Kinseam replay quit"));
            }
            try {
                rec = new Recorder(ff, even(Math.min(c.getWidth(), 3840)), even(Math.min(c.getHeight(), 2160)));
                lastError = null;
            } catch (IOException ex) {
                rec = null;
                return lastError = "Couldn't start recording: " + ex.getMessage();
            }
            tell();
            return null;
        }
    }

    /** the frame clock, after each frame is drawn (Swing thread): copy the picture when one is due */
    static void clockTick(long now) {
        Recorder r = rec;
        if (r != null && !AlcTime.isVirtual()) {   // a video render drives its own clock: rest
            r.grab(now);
        }
    }

    /** the encoder to record with: the graphics card's when ffmpeg can use it, else libx264 */
    private static String encoder(String ff) {
        String forced = System.getProperty("kinseam.replayEncoder");
        if (forced != null && forced.length() > 0) {
            return forced;
        }
        String[] tryThese = Alchemy.OS == AlcConstants.OS_MAC ? new String[]{"h264_videotoolbox"}
                : Alchemy.OS == AlcConstants.OS_WINDOWS ? new String[]{"h264_nvenc", "h264_amf"} : new String[0];
        return encoder(ff, tryThese);
    }

    /** the first of these encoders that ffmpeg can use here, else libx264 */
    static String encoder(String ff, String[] tryThese) {
        byte[] frame = new byte[256 * 256 * 4];
        for (String e : tryThese) {
            try {
                Process p = new ProcessBuilder(probeCommand(ff, e)).redirectErrorStream(true).start();
                drain(p);
                OutputStream in = p.getOutputStream();
                try {
                    for (int k = 0; k < 5; k++) {
                        in.write(frame);
                    }
                    in.close();
                } catch (IOException gone) {
                    // ffmpeg stopped early: it can't use this one
                }
                if (p.waitFor(10, java.util.concurrent.TimeUnit.SECONDS) && p.exitValue() == 0) {
                    return e;
                }
                p.destroyForcibly();
            } catch (Exception ex) {
                // not this one
            }
        }
        return "libx264";
    }

    /** can ffmpeg encode with this? A few raw frames on a pipe, as recording sends them */
    static List<String> probeCommand(String ff, String encoder) {
        List<String> c = new ArrayList<String>();
        add(c, ff, "-v", "error", "-f", "rawvideo", "-pix_fmt", "bgra", "-s", "256x256", "-r", String.valueOf(FPS), "-i", "-",
                "-c:v", encoder, "-pix_fmt", "yuv420p", "-f", "null", "-");
        return c;
    }

    private static void drain(final Process p) {
        Thread t = new Thread(new Runnable() {

            public void run() {
                try {
                    java.io.InputStream in = p.getInputStream();
                    byte[] b = new byte[4096];
                    while (in.read(b) >= 0) {
                        // ffmpeg's messages: not needed
                    }
                } catch (IOException ex) {
                    // gone
                }
            }
        }, "Kinseam replay ffmpeg output");
        t.setDaemon(true);
        t.start();
    }

    /** one recording: ffmpeg, the frame hand-over and the writer */
    private static final class Recorder implements Runnable {

        final int w, h;
        final File dir;
        final Process ff;
        final OutputStream out;
        final long t0;
        final String encoder;
        private final BufferedImage grabImage;
        private final int[] grabbed;
        private int[] latest;          // the newest frame for the writer (swapped under the lock)
        private boolean fresh;
        private long lastGrab;
        private volatile boolean running = true;
        private volatile long written; // frames handed to ffmpeg
        private final Thread writer;
        private javax.swing.Timer timer;

        Recorder(String ffmpeg, int w, int h) throws IOException {
            this.w = w;
            this.h = h;
            dir = java.nio.file.Files.createTempDirectory("kinseam-replay").toFile();
            encoder = encoder(ffmpeg);
            ff = new ProcessBuilder(recordCommand(ffmpeg, w, h, encoder, dir)).redirectErrorStream(true).start();
            // ffmpeg that can't start (a broken or blocked copy) ends at once: say so now, not later
            try {
                if (ff.waitFor(400, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                    java.io.ByteArrayOutputStream got = new java.io.ByteArrayOutputStream();
                    byte[] b = new byte[4096];
                    int n;
                    while ((n = ff.getInputStream().read(b)) > 0 && got.size() < 4000) {
                        got.write(b, 0, n);
                    }
                    String said = new String(got.toByteArray(), StandardCharsets.UTF_8).trim();
                    throw new IOException("ffmpeg (" + ffmpeg + ") stopped at once" + (said.isEmpty() ? "" : ": " + said)
                            + ". Put a full ffmpeg.exe in Kinseam's folder to use that one instead.");
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            drain(ff);
            out = new java.io.BufferedOutputStream(ff.getOutputStream(), 1 << 20);
            grabImage = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            grabbed = ((DataBufferInt) grabImage.getRaster().getDataBuffer()).getData();
            latest = new int[w * h];
            t0 = AlcTime.ms();
            writer = new Thread(this, "Kinseam replay writer");
            writer.setDaemon(true);
            writer.start();
            if (AlcFrameClock.DISABLED) {   // no frame clock (-Dkinseam.noFrameClock): a timer of its own
                timer = new javax.swing.Timer(1000 / FPS, new java.awt.event.ActionListener() {

                    public void actionPerformed(java.awt.event.ActionEvent e) {
                        if (!AlcTime.isVirtual()) {
                            grab(AlcTime.ms());
                        }
                    }
                });
                timer.start();
            }
        }

        /** Swing thread: draw the output picture and hand a copy to the writer */
        void grab(long now) {
            if (now - lastGrab < 1000 / FPS - 3) {
                return;
            }
            lastGrab = now;
            AlcCanvas c = Alchemy.canvas;
            Graphics2D g = grabImage.createGraphics();
            g.setColor(c.getBackgroundColor());
            g.fillRect(0, 0, w, h);
            if (c.getWidth() != w || c.getHeight() != h) {
                double k = Math.min(w / (double) c.getWidth(), h / (double) c.getHeight());
                g.translate((w - c.getWidth() * k) / 2, (h - c.getHeight() * k) / 2);
                g.scale(k, k);
            }
            c.paintForOutput(g);
            g.dispose();
            synchronized (this) {
                System.arraycopy(grabbed, 0, latest, 0, latest.length);
                fresh = true;
                notifyAll();
            }
        }

        /** the writer: frames to ffmpeg on the wall clock (the newest picture, repeated if none came) */
        public void run() {
            ByteBuffer bytes = ByteBuffer.allocate(w * h * 4).order(ByteOrder.LITTLE_ENDIAN);
            java.nio.IntBuffer ints = bytes.asIntBuffer();
            int[] mine = new int[w * h];
            try {
                while (running) {
                    long due = (AlcTime.ms() - t0) * FPS / 1000 + 1;
                    if (written >= due) {
                        Thread.sleep(5);
                        continue;
                    }
                    synchronized (this) {
                        if (fresh) {
                            int[] t = mine;
                            mine = latest;
                            latest = t;
                            fresh = false;
                        }
                    }
                    ints.clear();
                    ints.put(mine);
                    // behind (a busy moment): the same frame for each one missed, so the video keeps time
                    long n = Math.min(due - written, FPS * 2);
                    for (long k = 0; k < n; k++) {
                        out.write(bytes.array());
                    }
                    written += n;
                    if (due - written > 0) {
                        written = due;   // more than two seconds behind: skip (very rare)
                    }
                }
            } catch (Exception ex) {
                if (running) {
                    lastError = "Recording stopped: " + ex.getMessage();
                    System.err.println("Kinseam replay: " + lastError);
                    rec = null;
                    tell();
                }
            }
        }

        void stop() {
            running = false;
            if (timer != null) {
                timer.stop();
            }
            try {
                writer.join(2000);
                out.close();
                ff.waitFor(5, java.util.concurrent.TimeUnit.SECONDS);
            } catch (Exception ex) {
                // closing anyway
            }
            ff.destroyForcibly();
            File[] all = dir.listFiles();
            for (File f : all == null ? new File[0] : all) {
                f.delete();
            }
            dir.delete();
        }

        /** recording seconds for a time on the clock */
        double at(long ms) {
            return (ms - t0) / 1000.0;
        }
    }

    // ============================================================ saving

    /** what a save made: the file, or why there is none */
    public interface Saved {

        void done(File clip, String problem);
    }

    /**
     * Save the last seconds as an MP4, in the background (Swing thread or any). The clip ends at the
     * moment of the call; this waits for the piece being written to finish (up to two seconds).
     */
    public static void save(final int seconds, final String format, final String quality, final boolean fit, final boolean withSound, final Saved then) {
        save(seconds, format, quality, fit, withSound, loud(), then);
    }

    public static void save(final int seconds, final String format, final String quality, final boolean fit, final boolean withSound,
            final boolean loud, final Saved then) {
        final Recorder r = rec;
        final long end = AlcTime.ms();
        final Color bg = Alchemy.canvas != null ? Alchemy.canvas.getBackgroundColor() : Color.BLACK;
        if (r == null) {
            finish(then, null, "The replay buffer is off: turn it on first (Session > Replay Buffer).");
            return;
        }
        final AlcBusy.Job job = AlcBusy.begin("Saving the replay");
        Thread t = new Thread(new Runnable() {

            public void run() {
                try {
                    run2();
                } finally {
                    job.done(null);   // the save's own note says how it went
                }
            }

            private void run2() {
                File work = null;
                try {
                    String ff = AlcRender.findFfmpeg();
                    double to = r.at(end), from = to - validLength(seconds);
                    // wait for the piece holding the end to be finished
                    List<Piece> all = new ArrayList<Piece>();
                    long wait = System.currentTimeMillis() + (PIECE_S + 3) * 1000L;
                    while (System.currentTimeMillis() < wait) {
                        File csv = new File(r.dir, "list.csv");
                        all = csv.isFile() ? pieces(new String(java.nio.file.Files.readAllBytes(csv.toPath()), StandardCharsets.UTF_8))
                                : new ArrayList<Piece>();
                        if (!all.isEmpty() && all.get(all.size() - 1).end >= to - 0.05) {
                            break;
                        }
                        Thread.sleep(100);
                    }
                    Cut cut = cut(all, from, to);
                    if (DEBUG) {
                        System.err.println("Kinseam replay: from " + from + " to " + to + " pieces " + all.size()
                                + (all.isEmpty() ? "" : " last end " + all.get(all.size() - 1).end) + " written " + r.written
                                + " cut " + (cut == null ? "none" : cut.pieces.size() + " offset " + cut.offset + " length " + cut.length));
                    }
                    if (cut == null) {
                        finish(then, null, "Nothing recorded yet: give it a few seconds.");
                        return;
                    }
                    // join the pieces into one file first (ffmpeg writes over the oldest while this works). MPEG-TS
                    // pieces join end to end with their times kept; ffmpeg's concat list would guess each piece's
                    // length from its size and drop frames at the joins.
                    work = java.nio.file.Files.createTempDirectory("kinseam-clip").toFile();
                    File joined = new File(work, "clip.ts");
                    OutputStream jo = new java.io.BufferedOutputStream(new java.io.FileOutputStream(joined), 1 << 20);
                    try {
                        for (Piece p : cut.pieces) {
                            java.nio.file.Files.copy(new File(r.dir, p.file).toPath(), jo);
                        }
                    } finally {
                        jo.close();
                    }
                    File wav = null;
                    AlcLoudness.Result[] loudness = loud ? new AlcLoudness.Result[1] : null;
                    if (withSound) {
                        long fromMs = r.t0 + Math.round((cut.pieces.get(0).start + cut.offset) * 1000);
                        File wf = new File(work, "sound.wav");
                        if (SOUND.writeWav(wf, fromMs, fromMs + Math.round(cut.length * 1000), loudness) > 0) {
                            wav = wf;
                        }
                    }
                    File dir = folder();
                    if (!dir.isDirectory() && !dir.mkdirs()) {
                        finish(then, null, "Couldn't make the folder " + dir);
                        return;
                    }
                    int secs = (int) Math.round(cut.length);
                    File out = new File(dir, fileName(new Date(), Math.max(1, secs), format));
                    String vf = filter(format, quality, fit, bg, r.w, r.h);
                    Process p = new ProcessBuilder(saveCommand(ff, joined, cut.offset, cut.length, wav, vf, quality, out))
                            .directory(work).redirectErrorStream(true).start();
                    StringBuilder msg = new StringBuilder();
                    java.io.InputStream in = p.getInputStream();
                    byte[] b = new byte[4096];
                    int k;
                    while ((k = in.read(b)) >= 0) {
                        if (msg.length() < 2000) {
                            msg.append(new String(b, 0, k, StandardCharsets.UTF_8));
                        }
                    }
                    if (DEBUG) {
                        System.err.println("Kinseam replay: " + String.join(" ", saveCommand(ff, joined, cut.offset, cut.length, wav, vf, quality, out)) + "\n" + msg);
                        for (Piece q : cut.pieces) {
                            System.err.println("  " + q.file + " " + q.start + " " + q.end);
                        }
                    }
                    if (p.waitFor() != 0 || !out.isFile()) {
                        finish(then, null, "ffmpeg couldn't make the clip: " + msg.toString().trim());
                        return;
                    }
                    String quiet = wav != null && loudness != null && loudness[0] != null && !loudness[0].changed ? loudness[0].note() : null;
                    String shortOf = secs < validLength(seconds) - 1 ? "Only " + secs + " s were recorded so far." : null;
                    finish(then, out, shortOf != null && quiet != null ? shortOf + " " + quiet : shortOf != null ? shortOf : quiet);
                } catch (Exception ex) {
                    finish(then, null, "Couldn't save the replay: " + ex.getMessage());
                } finally {
                    if (work != null) {
                        File[] all = work.listFiles();
                        for (File f : all == null ? new File[0] : all) {
                            f.delete();
                        }
                        work.delete();
                    }
                }
            }
        }, "Kinseam replay save");
        t.setDaemon(true);
        t.start();
    }

    /** a length for a save: 15, 30, 45 or 60 from the menus; MCP may ask for 3..60 */
    private static double validLength(int s) {
        return Math.max(3, Math.min(60, s));
    }

    private static void finish(final Saved then, final File clip, final String problem) {
        javax.swing.SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                if (then != null) {
                    then.done(clip, problem);
                }
                for (Runnable r : listeners) {
                    r.run();
                }
            }
        });
    }
}
