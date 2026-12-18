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
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import javax.swing.SwingUtilities;

/**
 * Kinseam: a video of a set. Plays Songs against the DJ's recorded mix, frame by frame (not in
 * real time), with the brushes hearing that mix, and writes an MP4 with the mix as its sound.
 * <p>
 * How: AlcTime becomes a virtual clock that moves on exactly one frame per frame; the live music
 * input and the frame clock's own loop rest; ffmpeg decodes the mix into samples that go through
 * the Audio panel's analysis (AlcAudio.process) for each frame; the frame clock's tick runs the
 * brushes, Motion, the reactions and the Song; the frame Spout would send is piped into ffmpeg.
 * Needs ffmpeg: -Dkinseam.ffmpeg, next to Kinseam (ffmpeg / ffmpeg.exe, or in lib/), or on the PATH.
 */
public final class AlcRender {

    /** What the render window shows while it works */
    public interface Progress {

        void frame(int done, int total);

        boolean cancelled();
    }

    static final int RATE = 44100;
    private static volatile boolean busy = false;

    private AlcRender() {
    }

    public static boolean isBusy() {
        return busy;
    }

    // ------------------------------------------------------------ ffmpeg

    /** The ffmpeg to use, or null if there is none */
    public static String findFfmpeg() {
        String exe = Alchemy.OS == AlcConstants.OS_WINDOWS ? "ffmpeg.exe" : "ffmpeg";
        List<File> tries = new ArrayList<File>();
        String prop = System.getProperty("kinseam.ffmpeg");
        if (prop != null && prop.length() > 0) {
            tries.add(new File(prop));
        }
        tries.add(new File(exe));
        tries.add(new File("lib", exe));
        String path = System.getenv("PATH");
        if (path != null) {
            for (String dir : path.split(File.pathSeparator)) {
                if (dir.length() > 0) {
                    tries.add(new File(dir, exe));
                }
            }
        }
        // the usual places on the Mac (apps opened from the Finder don't get the shell's PATH)
        tries.add(new File("/opt/homebrew/bin/ffmpeg"));
        tries.add(new File("/usr/local/bin/ffmpeg"));
        for (File f : tries) {
            if (f.isFile() && f.canExecute()) {
                return f.getAbsolutePath();
            }
        }
        return null;
    }

    static String seconds(long ms) {
        return String.format(java.util.Locale.ROOT, "%.3f", ms / 1000.0);
    }

    /** ffmpeg reads the mix from offsetMs as mono 16-bit samples at RATE */
    static List<String> decodeCommand(String ff, File mix, long offsetMs) {
        List<String> c = new ArrayList<String>();
        String[] a = {ff, "-v", "error", "-ss", seconds(offsetMs), "-i", mix.getAbsolutePath(),
            "-f", "s16le", "-ac", "1", "-ar", String.valueOf(RATE), "-"};
        for (String s : a) {
            c.add(s);
        }
        return c;
    }

    /** ffmpeg takes raw BGRA frames on its input and the mix (from offsetMs) as the sound */
    static List<String> encodeCommand(String ff, int w, int h, int fps, int frames, File mix, long offsetMs, File out) {
        List<String> c = new ArrayList<String>();
        String[] a = {ff, "-v", "error", "-y",
            "-f", "rawvideo", "-pix_fmt", "bgra", "-s", w + "x" + h, "-r", String.valueOf(fps), "-i", "-",
            "-ss", seconds(offsetMs), "-i", mix.getAbsolutePath(),
            "-map", "0:v:0", "-map", "1:a:0?",
            "-c:v", "libx264", "-preset", "veryfast", "-crf", "18", "-pix_fmt", "yuv420p",
            "-c:a", "aac", "-b:a", "256k", "-t", seconds(frames * 1000L / fps), "-movflags", "+faststart", out.getAbsolutePath()};
        for (String s : a) {
            c.add(s);
        }
        return c;
    }

    /** How many samples belong to frame f, so that no sample is lost or doubled over the whole render */
    static int samplesFor(int f, int fps) {
        return (int) ((long) (f + 1) * RATE / fps - (long) f * RATE / fps);
    }

    /** Frames for songs this long, plus a tail for the last strokes to settle */
    static int framesFor(long songsMs, long tailMs, int fps) {
        return (int) Math.ceil((songsMs + tailMs) * fps / 1000.0);
    }

    /** Fit src into a w x h frame without stretching, on the background colour */
    static void fit(BufferedImage src, BufferedImage dst, Color bg) {
        Graphics2D g = dst.createGraphics();
        g.setColor(bg);
        g.fillRect(0, 0, dst.getWidth(), dst.getHeight());
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        double k = Math.min(dst.getWidth() / (double) src.getWidth(), dst.getHeight() / (double) src.getHeight());
        int sw = (int) Math.round(src.getWidth() * k), sh = (int) Math.round(src.getHeight() * k);
        g.drawImage(src, (dst.getWidth() - sw) / 2, (dst.getHeight() - sh) / 2, sw, sh, null);
        g.dispose();
    }

    // ------------------------------------------------------------ the render

    /**
     * Render songs, one after another from the start of the first, against mix (the first song starts
     * offsetMs into the mix), at w x h and fps, to out (an .mp4). Blocks until done; call it off the
     * Swing thread. Kinseam goes back to live afterwards (the canvas is cleared).
     */
    public static void render(final List<AlcSongs.Song> songs, File mix, long offsetMs, int w, int h, int fps,
            File out, Progress progress) throws Exception {
        if (songs == null || songs.isEmpty()) {
            throw new IOException("Pick at least one song to render.");
        }
        if (mix == null || !mix.isFile()) {
            throw new IOException("The mix file was not found.");
        }
        if (SwingUtilities.isEventDispatchThread()) {
            throw new IllegalStateException("render runs off the Swing thread");
        }
        String ff = findFfmpeg();
        if (ff == null) {
            throw new IOException("Rendering needs ffmpeg (free, ffmpeg.org). Install it, or put ffmpeg"
                    + (Alchemy.OS == AlcConstants.OS_WINDOWS ? ".exe" : "") + " in Kinseam's folder.");
        }
        w &= ~1;   // H.264 wants even sizes
        h &= ~1;
        long songsMs = 0;
        for (AlcSongs.Song s : songs) {
            songsMs += Math.max(0, s.length);
        }
        final int frames = framesFor(songsMs, 2000, fps);
        File log = new File(out.getAbsolutePath() + ".log");
        Process dec = null, enc = null;
        busy = true;
        final AlcSongs player = AlcSongs.get();
        final int[] next = {0};
        try {
            ProcessBuilder db = new ProcessBuilder(decodeCommand(ff, mix, offsetMs));
            db.redirectError(ProcessBuilder.Redirect.appendTo(log));
            dec = db.start();
            ProcessBuilder eb = new ProcessBuilder(encodeCommand(ff, w, h, fps, frames, mix, offsetMs, out));
            eb.redirectError(ProcessBuilder.Redirect.to(log));
            eb.redirectOutput(ProcessBuilder.Redirect.appendTo(log));
            enc = eb.start();
            DataInputStream pcm = new DataInputStream(new java.io.BufferedInputStream(dec.getInputStream(), 1 << 16));
            OutputStream video = new java.io.BufferedOutputStream(enc.getOutputStream(), 1 << 20);

            // Kinseam stops listening and runs on the render's clock
            AlcAudio.get().pauseForRender();
            AlcFrameClock.get().setRendering(true);
            final long t0 = System.currentTimeMillis();
            AlcTime.setVirtual(t0);
            final Runnable[] startNext = new Runnable[1];
            startNext[0] = new Runnable() {

                public void run() {
                    if (next[0] < songs.size()) {
                        player.cueForRender(songs.get(next[0]++), startNext[0]);
                    }
                }
            };
            SwingUtilities.invokeAndWait(new Runnable() {

                public void run() {
                    Alchemy.canvas.clear();
                    startNext[0].run();
                }
            });

            BufferedImage frame = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            int[] px = ((DataBufferInt) frame.getRaster().getDataBuffer()).getData();
            byte[] bytes = new byte[w * h * 4];
            byte[] raw = new byte[2 * (RATE / Math.max(1, fps) + 2)];
            float[] samples = new float[raw.length / 2];
            boolean mixEnded = false;
            final BufferedImage[] shot = new BufferedImage[1];
            for (int f = 0; f < frames; f++) {
                if (progress != null && progress.cancelled()) {
                    throw new InterruptedException("cancelled");
                }
                AlcTime.setVirtual(t0 + Math.round(f * 1000.0 / fps));
                // the music of this frame
                int n = samplesFor(f, fps);
                if (!mixEnded) {
                    try {
                        pcm.readFully(raw, 0, n * 2);
                    } catch (EOFException e) {
                        mixEnded = true;
                    }
                }
                for (int i = 0; i < n; i++) {
                    samples[i] = mixEnded ? 0 : (short) ((raw[2 * i] & 0xff) | (raw[2 * i + 1] << 8)) / 32768f;
                }
                AlcAudio.get().process(samples, n, AlcTime.ms());
                // the frame: brushes, Motion, reactions, the Song, then the drawing
                SwingUtilities.invokeAndWait(new Runnable() {

                    public void run() {
                        AlcFrameClock.get().renderTick();
                        shot[0] = AlcControl.outputImage();
                    }
                });
                fit(shot[0], frame, Alchemy.canvas.getBackgroundColor());
                for (int i = 0, b = 0; i < px.length; i++) {
                    int p = px[i];
                    bytes[b++] = (byte) p;           // B
                    bytes[b++] = (byte) (p >> 8);    // G
                    bytes[b++] = (byte) (p >> 16);   // R
                    bytes[b++] = (byte) 0xFF;        // A (the video is opaque)
                }
                try {
                    video.write(bytes);
                } catch (IOException e) {
                    throw new IOException("ffmpeg stopped taking frames (see " + log.getName() + ")", e);
                }
                if (progress != null) {
                    progress.frame(f + 1, frames);
                }
            }
            video.close();
            if (enc.waitFor() != 0) {
                throw new IOException("ffmpeg could not write the video (see " + log.getName() + ")");
            }
            log.delete();
        } finally {
            if (dec != null) {
                dec.destroy();
            }
            if (enc != null && enc.isAlive()) {
                enc.destroy();
            }
            try {
                SwingUtilities.invokeAndWait(new Runnable() {

                    public void run() {
                        next[0] = Integer.MAX_VALUE;
                        player.stopPlaying();
                        Alchemy.canvas.clear();
                    }
                });
            } catch (Exception ignore) {
            }
            AlcTime.setVirtual(-1);
            AlcFrameClock.get().setRendering(false);
            AlcAudio.get().resumeAfterRender();
            busy = false;
        }
    }

    /** Read all of a stream (tests) */
    static byte[] readAll(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[1 << 16];
        int n;
        while ((n = in.read(buf)) > 0) {
            b.write(buf, 0, n);
        }
        return b.toByteArray();
    }
}
