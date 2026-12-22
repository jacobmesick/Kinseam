package org.alchemy.core;

import java.awt.Color;
import java.io.File;
import java.util.List;

/** Replay buffer: sizes, Fit and Crop, which recorded pieces a save takes, the sound file, names */
public class ReplayCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static String size(int[] s) {
        return s[0] + "x" + s[1];
    }

    /** with ffmpeg and ffprobe on the PATH: real pieces, cut at awkward offsets, keep picture and sound together */
    static void offsetsRun() throws Exception {
        String saver = System.getenv("REPLAY_FFMPEG") != null ? System.getenv("REPLAY_FFMPEG") : "ffmpeg";
        if (run(null, "ffmpeg", "-version") != 0 || run(null, "ffprobe", "-version") != 0) {
            System.out.println("skip the offsets run (no ffmpeg/ffprobe)");
            return;
        }
        File d = java.nio.file.Files.createTempDirectory("replaycheck").toFile();
        need(run(d, "ffmpeg", "-v", "error", "-f", "lavfi", "-i", "testsrc2=s=320x240:r=30", "-t", "12", "-c:v", "libx264", "-preset", "veryfast",
                "-bf", "3", "-g", "60", "-sc_threshold", "0", "-force_key_frames", "expr:gte(t,n_forced*2)", "-f", "segment", "-segment_time", "2",
                "-segment_time_delta", "0.05", "-segment_list", "list.csv", "-segment_format", "mpegts", "p%02d.ts") == 0
                && run(d, "ffmpeg", "-v", "error", "-f", "lavfi", "-i", "sine=f=440:r=44100", "-t", "6", "a.wav") == 0, "made test pieces");
        File joined = new File(d, "clip.ts");
        java.io.OutputStream o = new java.io.FileOutputStream(joined);
        for (String n : new String[]{"p02.ts", "p03.ts", "p04.ts"}) {
            java.nio.file.Files.copy(new File(d, n).toPath(), o);
        }
        o.close();
        for (double off : new double[]{0, 0.5, 1.37, 2.5}) {
            File out = new File(d, "o.mp4");
            run(d, AlcReplay.saveCommand(saver, joined, off, 3, new File(d, "a.wav"), "scale=320:240,setsar=1", "small", out).toArray(new String[0]));
            String probe = output(d, "ffprobe", "-v", "error", "-select_streams", "v", "-show_entries", "stream=start_time,duration", "-of", "csv=p=0", out.getPath());
            String[] w = probe.trim().split(",");
            boolean ok = w.length == 2 && Math.abs(Double.parseDouble(w[0])) < 0.001 && Math.abs(Double.parseDouble(w[1]) - 3) < 0.05;
            need(ok, "cut at " + off + " s: the picture starts with the sound and runs the whole clip (" + probe.trim() + ")");
        }
    }

    /** with ffmpeg on the PATH: a quiet clip saved Loud enough for social reads -14 LUFS in the finished MP4, as a platform measures it */
    static void loudRun() throws Exception {
        String saver = System.getenv("REPLAY_FFMPEG") != null ? System.getenv("REPLAY_FFMPEG") : "ffmpeg";
        if (run(null, "ffmpeg", "-version") != 0) {
            System.out.println("skip the loudness run (no ffmpeg)");
            return;
        }
        File d = java.nio.file.Files.createTempDirectory("replayloud").toFile();
        run(d, "ffmpeg", "-v", "error", "-f", "lavfi", "-i", "testsrc2=s=320x240:r=30", "-t", "8", "-c:v", "libx264", "-preset", "veryfast",
                "-f", "mpegts", "clip.ts");
        AlcReplay.Ring ring = new AlcReplay.Ring(AlcReplay.RATE, 10);
        float[] x = new float[AlcReplay.RATE * 8];
        java.util.Random rnd = new java.util.Random(3);
        for (int i = 0; i < x.length; i++) {
            double t = i / (double) AlcReplay.RATE, beat = t % 0.5;
            x[i] = (float) (0.03 * (0.6 * Math.sin(2 * Math.PI * 55 * t) * Math.exp(-beat * 6)
                    + (beat < 0.03 ? (rnd.nextDouble() * 2 - 1) * 0.9 : 0) + 0.25 * Math.sin(2 * Math.PI * 330 * t)));
        }
        ring.add(x, x.length, 8000);
        for (boolean loud : new boolean[]{false, true}) {
            AlcLoudness.Result[] r = loud ? new AlcLoudness.Result[1] : null;
            File wav = new File(d, "a.wav"), out = new File(d, "o.mp4");
            ring.writeWav(wav, 0, 8000, r);
            run(d, AlcReplay.saveCommand(saver, new File(d, "clip.ts"), 0, 8, wav, "scale=320:240,setsar=1", "small", out).toArray(new String[0]));
            Process p = new ProcessBuilder("ffmpeg", "-hide_banner", "-nostats", "-i", out.getPath(), "-af", "ebur128=peak=true", "-f", "null", "-")
                    .redirectErrorStream(true).start();
            String txt = new String(readAll(p.getInputStream()), "UTF-8");
            p.waitFor();
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("I:\\s+(-?[0-9.]+) LUFS").matcher(txt);
            java.util.regex.Matcher pk = java.util.regex.Pattern.compile("Peak:\\s+(-?[0-9.]+) dBFS").matcher(txt);
            double lufs = -99, peak = 99;
            while (m.find()) {
                lufs = Double.parseDouble(m.group(1));
            }
            while (pk.find()) {
                peak = Double.parseDouble(pk.group(1));
            }
            if (loud) {
                need(Math.abs(lufs - AlcLoudness.TARGET) < 1, "Loud enough for social: the MP4 reads " + lufs + " LUFS (aim -14)");
                need(peak < -1, "and its true peak stays under -1 dBFS: " + peak);
            } else {
                need(lufs < -30, "without it the quiet clip stays as heard: " + lufs + " LUFS");
            }
        }
    }

    static byte[] readAll(java.io.InputStream in) throws java.io.IOException {
        java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int k;
        while ((k = in.read(buf)) >= 0) {
            b.write(buf, 0, k);
        }
        return b.toByteArray();
    }

    static int run(File dir, String... cmd) {
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd).redirectErrorStream(true);
            if (dir != null) {
                pb.directory(dir);
            }
            Process p = pb.start();
            java.io.InputStream in = p.getInputStream();
            while (in.read() >= 0) {
            }
            return p.waitFor();
        } catch (Exception e) {
            return -1;
        }
    }

    static String output(File dir, String... cmd) throws Exception {
        Process p = new ProcessBuilder(cmd).directory(dir).start();
        java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
        java.io.InputStream in = p.getInputStream();
        int c;
        while ((c = in.read()) >= 0) {
            b.write(c);
        }
        p.waitFor();
        return b.toString("UTF-8");
    }

    public static void main(String[] args) throws Exception {
        // sizes
        need("1080x1920".equals(size(AlcReplay.size("vertical", "high", 1920, 1080))), "Vertical 9:16, High: 1080x1920");
        need("720x1280".equals(size(AlcReplay.size("vertical", "small", 1920, 1080))), "Vertical, Smaller file: 720x1280");
        need("1080x1350".equals(size(AlcReplay.size("portrait", "high", 1920, 1080))), "Portrait 4:5: 1080x1350");
        need("720x900".equals(size(AlcReplay.size("portrait", "small", 1920, 1080))), "Portrait, Smaller: 720x900");
        need("1080x1080".equals(size(AlcReplay.size("square", "high", 1920, 1080))), "Square: 1080x1080");
        need("1920x1080".equals(size(AlcReplay.size("wide", "high", 1280, 720))), "Wide 16:9: 1920x1080");
        need("1280x720".equals(size(AlcReplay.size("wide", "small", 1920, 1080))), "Wide, Smaller: 1280x720");
        need("1600x900".equals(size(AlcReplay.size("screen", "high", 1600, 900))), "As on screen: the canvas size");
        need("1920x1080".equals(size(AlcReplay.size("screen", "high", 3840, 2160))), "As on screen, a 4K canvas: at most 1920 wide");
        need("1280x720".equals(size(AlcReplay.size("screen", "small", 1920, 1080))), "As on screen, Smaller: at most 1280");
        int[] odd = AlcReplay.size("screen", "high", 1001, 667);
        need(odd[0] % 2 == 0 && odd[1] % 2 == 0, "sizes are even (video needs it): " + size(odd));
        need("1080x1920".equals(size(AlcReplay.size("nonsense", "high", 1920, 1080))), "an unknown format is Vertical");

        // Fit (background colour) and Crop
        String fit = AlcReplay.filter("vertical", "high", true, new Color(0x10, 0x20, 0x30), 1920, 1080);
        need(fit.contains("scale=1080:1920:force_original_aspect_ratio=decrease") && fit.contains("pad=1080:1920:(ow-iw)/2:(oh-ih)/2:color=0x102030"),
                "Fit: the whole canvas, the rest in the background colour: " + fit);
        String crop = AlcReplay.filter("vertical", "high", false, Color.BLACK, 1920, 1080);
        need(crop.contains("force_original_aspect_ratio=increase") && crop.contains("crop=1080:1920") && !crop.contains("pad="),
                "Crop: fills the frame, the sides cut: " + crop);
        need(AlcReplay.filter("screen", "high", true, Color.BLACK, 1600, 900).startsWith("scale=1600:900"), "As on screen: only scaled");

        // the recorded pieces: which a save takes, and where in the first one it starts
        String csv = "seg003.ts,6.000000,8.000000\nseg004.ts,8.000000,10.000000\nseg005.ts,10.000000,12.000000\nseg006.ts,12.000000,14.000000\n";
        List<AlcReplay.Piece> all = AlcReplay.pieces(csv);
        need(all.size() == 4 && "seg004.ts".equals(all.get(1).file) && all.get(1).start == 8 && all.get(1).end == 10, "the piece list reads");
        AlcReplay.Cut cut = AlcReplay.cut(all, 9.5, 13.5);
        need(cut != null && cut.pieces.size() == 3 && "seg004.ts".equals(cut.pieces.get(0).file) && Math.abs(cut.offset - 1.5) < 1e-6
                && Math.abs(cut.length - 4) < 1e-6, "9.5 s to 13.5 s: pieces 4-6, starting 1.5 s into the first");
        AlcReplay.Cut early = AlcReplay.cut(all, 2, 9);
        need(early != null && "seg003.ts".equals(early.pieces.get(0).file) && Math.abs(early.offset) < 1e-6 && Math.abs(early.length - 3) < 1e-6,
                "asking for more than was kept: what there is (3 s from the oldest)");
        need(AlcReplay.cut(all, 20, 25) == null && AlcReplay.cut(AlcReplay.pieces(""), 0, 5) == null, "nothing kept: no cut");
        need(AlcReplay.pieces("garbage\nseg1.ts,x,y\n").isEmpty(), "a bad list reads as nothing");

        // the sound: a WAV of the ring's samples
        AlcReplay.Ring ring = new AlcReplay.Ring(44100, 10);
        float[] tone = new float[44100];
        for (int i = 0; i < tone.length; i++) {
            tone[i] = (float) Math.sin(i * 2 * Math.PI * 440 / 44100) * 0.5f;
        }
        ring.add(tone, tone.length, 2000);   // one second ending at 2000 ms
        ring.add(tone, tone.length, 3000);   // and another ending at 3000 ms
        File wav = File.createTempFile("replay", ".wav");
        int n = ring.writeWav(wav, 1500, 2500);
        need(Math.abs(n - 44100) < 500, "one second of sound from 1.5 s to 2.5 s (" + n + " samples)");
        byte[] head = java.util.Arrays.copyOf(java.nio.file.Files.readAllBytes(wav.toPath()), 12);
        need(new String(head, 0, 4, "US-ASCII").equals("RIFF") && new String(head, 8, 4, "US-ASCII").equals("WAVE")
                && wav.length() == 44 + n * 2, "it is a WAV file, 16-bit mono (" + wav.length() + " bytes)");
        need(ring.writeWav(wav, 100, 900) == 0, "before the sound started: nothing");
        AlcReplay.Ring wrap = new AlcReplay.Ring(1000, 2);   // keeps 2 s
        float[] s = new float[1000];
        for (int k = 1; k <= 5; k++) {
            wrap.add(s, s.length, k * 1000);
        }
        need(Math.abs(wrap.writeWav(wav, 0, 5000) - 2000) < 20, "the ring keeps only its last seconds (" + wrap.writeWav(wav, 0, 5000) + ")");

        // names
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.set(2026, 11, 22, 21, 14, 5);
        need("Kinseam 2026-12-22 21-14-05 30s 9x16.mp4".equals(AlcReplay.fileName(c.getTime(), 30, "vertical")),
                "the file name says when, how long and the shape: " + AlcReplay.fileName(c.getTime(), 30, "vertical"));
        need(AlcReplay.fileName(c.getTime(), 60, "screen").endsWith("60s screen.mp4"), "As on screen: 'screen'");
        need(AlcReplay.validSeconds(45) == 45 && AlcReplay.validSeconds(20) == 15 && AlcReplay.validSeconds(99) == 60,
                "lengths are 15, 30, 45 or 60 s");

        // the encoder ffmpeg is asked for while recording, and for the clip
        List<String> rec = AlcReplay.recordCommand("ffmpeg", 1920, 1080, "libx264", new File("/tmp/r"));
        String r = String.join(" ", rec);
        need(r.contains("-f rawvideo -pix_fmt bgra -s 1920x1080 -r 30 -i -") && r.contains("-f segment") && r.contains("-segment_time 2")
                && r.contains("-segment_list") && r.contains("-segment_wrap"), "recording: raw frames in, two-second pieces out");
        need(r.contains("-sc_threshold 0") && r.contains("-segment_time_delta 0.05"),
                "even pieces: no extra keyframes on scene changes, and the cut allows for rounding at 2.0 s");
        List<String> save = AlcReplay.saveCommand("ffmpeg", new File("/tmp/r/clip.ts"), 1.5, 30, new File("/tmp/a.wav"), fit, "high", new File("/tmp/o.mp4"));
        String sv = String.join(" ", save);
        need(sv.contains("-i /tmp/r/clip.ts") && !sv.contains("concat"),
                "saving reads the pieces joined into one file (the concat list guesses each piece's length and drops frames)");
        // (an input -ss into the joined pieces loses the picture's start against the sound: a 0.5 s cut
        // left 1.5 s with no picture; the picture is trimmed from its own first frame instead)
        need(!sv.contains("-ss") && sv.contains("-vf setpts=PTS-STARTPTS,trim=start=1.500,setpts=PTS-STARTPTS,"),
                "saving trims the picture from its first frame (no -ss seek into the pieces)");
        need(sv.contains("-t 30.000") && sv.contains("-c:v libx264") && sv.contains("-pix_fmt yuv420p")
                && sv.contains("-c:a aac") && sv.contains("+faststart") && sv.contains(fit), "saving: cut, shaped, H.264 + AAC, ready to post");
        offsetsRun();
        loudRun();
        List<String> silent = AlcReplay.saveCommand("ffmpeg", new File("/tmp/r/clip.ts"), 0, 15, null, fit, "small", new File("/tmp/o.mp4"));
        need(!String.join(" ", silent).contains("aac") && String.join(" ", silent).contains("-an"), "Sound off: no sound track");

        // Save Replay As...: the choices are kept for Save Replay; As on screen has no Fit/Crop
        java.util.prefs.Preferences.userRoot().node("org/alchemy/replay").clear();
        need(AlcReplay.seconds() == 30 && "vertical".equals(AlcReplay.format()) && AlcReplay.fit() && AlcReplay.sound()
                && "high".equals(AlcReplay.quality()), "first time: 30 s, Vertical, Fit, High, with sound");
        final AlcReplayUi.Dialog[] d = new AlcReplayUi.Dialog[1];
        javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                d[0] = new AlcReplayUi.Dialog(null);
            }
        });
        need(d[0].lengths.length == 4 && d[0].lengths[0].getText().equals("15 s") && d[0].lengths[3].getText().equals("1 min")
                && d[0].lengths[1].isSelected(), "lengths: 15 s, 30 s, 45 s, 1 min (30 s chosen)");
        need(d[0].format.getItemCount() == 5 && d[0].fit.isSelected() && d[0].sound.isSelected(), "five shapes; Fit and Sound on");
        javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                d[0].lengths[2].setSelected(true);
                d[0].format.setSelectedIndex(4);
            }
        });
        need(!d[0].fit.isEnabled() && !d[0].crop.isEnabled(), "As on screen: Fit and Crop don't apply");
        javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                d[0].format.setSelectedIndex(2);
                d[0].crop.setSelected(true);
                d[0].quality.setSelectedIndex(1);
                d[0].sound.setSelected(false);
                d[0].keep();
            }
        });
        need(d[0].fit.isEnabled() && AlcReplay.seconds() == 45 && "square".equals(AlcReplay.format()) && !AlcReplay.fit()
                && "small".equals(AlcReplay.quality()) && !AlcReplay.sound(), "the choices are kept: 45 s, Square, Crop, Smaller, no sound");
        java.util.prefs.Preferences.userRoot().node("org/alchemy/replay").clear();
        javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                d[0].dispose();
            }
        });

        // the encoder probe: a few raw frames on a pipe (as recording does), each candidate in turn
        List<String> probe = AlcReplay.probeCommand("ffmpeg", "h264_nvenc");
        String pr = String.join(" ", probe);
        need(pr.contains("-f rawvideo -pix_fmt bgra -s 256x256") && pr.contains("-i -") && pr.contains("-c:v h264_nvenc")
                && pr.contains("-f null") && !pr.contains("lavfi"), "the encoder probe sends raw frames (no test-pattern source needed)");
        String ff = System.getenv("REPLAY_FFMPEG");
        if (ff != null && ff.length() > 0) {
            need("libx264".equals(AlcReplay.encoder(ff, new String[]{"no_such_encoder", "libx264"})),
                    "the probe skips an encoder ffmpeg can't use and takes the next (" + ff + ")");
        }

        System.out.println(fails == 0 ? "ReplayCheck OK" : "ReplayCheck FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
