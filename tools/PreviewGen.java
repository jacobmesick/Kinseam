// Kinseam brush preview recorder. Run with Kinseam.jar on the classpath (compile into package org.alchemy.core):
//   java -cp tools-classes:Kinseam.jar org.alchemy.core.PreviewGen ["BrushClass ..."]
// It draws each brush with a fake 124 BPM beat and writes src/org/alchemy/data/previews/{thumb,anim}.
package org.alchemy.core;

import java.awt.*;
import java.awt.event.*;
import java.awt.image.*;
import java.io.*;
import java.lang.reflect.*;
import javax.imageio.*;
import javax.imageio.stream.*;
import javax.swing.*;

/** Records a thumbnail and a short looping clip of every brush, with a fake 124 BPM beat. */
public class PreviewGen {

    static final String OUT = "/home/claude/Alchemy-2.0/src/org/alchemy/data/previews/";
    static final Color BG = new Color(0x0F1613), INK = new Color(232, 226, 212);
    static final int TH = 92, AW = 230, AH = 110, FPS = 12, FRAMES = 44;

    // ---- fake music
    static AlcAudio au = AlcAudio.get();
    static Object spec;
    static Field fBeat, fLastBeat, fBpm, fLevel, fBass, fHigh, fHitCount, fLastHit, fWave, fBands, fSpecOut, fStrength;
    static Method fire;
    static long t0 = System.currentTimeMillis(), lastKick, lastHat;
    static int beatN;

    static Field f(Class<?> c, String n) throws Exception {
        Field x = c.getDeclaredField(n);
        x.setAccessible(true);
        return x;
    }

    static void setupAudio() throws Exception {
        Class<?> A = AlcAudio.class;
        fBeat = f(A, "beatCount"); fLastBeat = f(A, "lastBeatTime"); fBpm = f(A, "bpm");
        fLevel = f(A, "level"); fBass = f(A, "bass"); fHigh = f(A, "high");
        spec = f(A, "spectrum").get(au);
        Class<?> S = spec.getClass();
        fHitCount = f(S, "hitCount"); fLastHit = f(S, "lastHit"); fWave = f(S, "waveOut"); fBands = f(S, "bandsOut"); fSpecOut = f(S, "spectrumOut");
        try { fStrength = f(S, "lastStrength"); } catch (Exception e) { }
        fire = A.getDeclaredMethod("fireHit", int.class, float.class);
        fire.setAccessible(true);
        new Thread(() -> {
            while (true) {
                try { tick(); Thread.sleep(10); } catch (Exception e) { e.printStackTrace(); return; }
            }
        }).start();
    }

    static void tick() throws Exception {
        long now = System.currentTimeMillis();
        int[] hc = (int[]) fHitCount.get(spec);
        long[] lh = (long[]) fLastHit.get(spec);
        float[] st = fStrength != null ? (float[]) fStrength.get(spec) : null;
        if (now - lastKick >= 484) {
            lastKick = now;
            beatN++;
            fBeat.setInt(au, fBeat.getInt(au) + 1);
            fLastBeat.setLong(au, now);
            hc[0]++; lh[0] = now; if (st != null) st[0] = 1;
            fire.invoke(au, 0, 1f);
            if (beatN % 2 == 0) {
                hc[1]++; lh[1] = now; if (st != null) st[1] = 0.8f;
                fire.invoke(au, 1, 0.8f);
            }
        }
        if (now - lastHat >= 242) {
            lastHat = now;
            hc[2]++; lh[2] = now; if (st != null) st[2] = 0.6f;
            fire.invoke(au, 2, 0.6f);
        }
        fBpm.setFloat(au, 124);
        float dk = (now - lastKick) / 1000f, dh = (now - lastHat) / 1000f;
        float kick = (float) Math.exp(-dk * 7), hat = (float) Math.exp(-dh * 14);
        fLevel.setFloat(au, 0.35f + 0.55f * kick);
        fBass.setFloat(au, 0.15f + 0.8f * kick);
        fHigh.setFloat(au, 0.2f + 0.6f * hat);
        float t = (now - t0) / 1000f;
        float[] w = new float[((float[]) fWave.get(spec)).length];
        for (int i = 0; i < w.length; i++) {
            double x = i / (double) w.length;
            w[i] = (float) ((0.5 + 0.4 * kick) * (Math.sin(x * 6.283 * 3 + t * 9) * 0.7 + Math.sin(x * 6.283 * 11 - t * 5) * 0.25));
        }
        fWave.set(spec, w);
        float[] b = new float[((float[]) fBands.get(spec)).length];
        for (int i = 0; i < b.length; i++) {
            float k = i / (float) b.length;
            b[i] = Math.max(0, (1 - k) * (0.3f + 0.7f * kick) * 0.9f + k * hat * 0.6f + 0.1f * (float) Math.sin(t * 3 + i));
        }
        fBands.set(spec, b);
        float[] s = new float[((float[]) fSpecOut.get(spec)).length];
        for (int i = 0; i < s.length; i++) {
            float k = i / (float) s.length;
            s[i] = Math.max(0, (float) Math.exp(-k * 6) * (0.4f + 0.6f * kick) + 0.15f * hat * k);
        }
        fSpecOut.set(spec, s);
    }

    // ---- drawing
    static boolean pen;

    static void drag(AlcModule m, AlcCanvas c, double[][] p, int msPerPoint) throws Exception {
        Field pt = AlcCanvas.class.getDeclaredField("penType"), pp = AlcCanvas.class.getDeclaredField("penPressure");
        pt.setAccessible(true);
        pp.setAccessible(true);
        if (pen) {
            pt.setInt(c, AlcConstants.PEN_STYLUS);
            pp.setFloat(c, 0.2f);
            Field pl = AlcCanvas.class.getDeclaredField("penLocation");
            pl.setAccessible(true);
            pl.set(c, new java.awt.geom.Point2D.Float((float) p[0][0], (float) p[0][1]));
        }
        SwingUtilities.invokeAndWait(() -> m.mousePressed(new MouseEvent(c, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(), 0, (int) p[0][0], (int) p[0][1], 1, false)));
        for (int i = 1; i < p.length; i++) {
            final int j = i;
            if (pen) {
                pp.setFloat(c, (float) (0.15 + 0.85 * Math.sin(Math.PI * i / (p.length - 1))));
                Field pl = AlcCanvas.class.getDeclaredField("penLocation");
                pl.setAccessible(true);
                pl.set(c, new java.awt.geom.Point2D.Float((float) p[i][0], (float) p[i][1]));
            }
            SwingUtilities.invokeAndWait(() -> m.mouseDragged(new MouseEvent(c, MouseEvent.MOUSE_DRAGGED, System.currentTimeMillis(), 0, (int) p[j][0], (int) p[j][1], 1, false)));
            Thread.sleep(msPerPoint);
        }
        SwingUtilities.invokeAndWait(() -> m.mouseReleased(new MouseEvent(c, MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), 0, (int) p[p.length - 1][0], (int) p[p.length - 1][1], 1, false)));
        pt.setInt(c, AlcConstants.PEN_CURSOR);
        pp.setFloat(c, 0);
    }

    static BufferedImage snap(AlcCanvas c, int w, int h) throws Exception {
        final BufferedImage[] s = new BufferedImage[1];
        SwingUtilities.invokeAndWait(() -> s[0] = (BufferedImage) c.renderSnapshot(false));
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setColor(BG);
        g.fillRect(0, 0, w, h);
        g.drawImage(s[0], 0, 0, w, h, 0, 0, w, h, null);
        g.dispose();
        return out;
    }

    static BufferedImage scale(BufferedImage src, int w, int h) {
        BufferedImage cur = src;
        while (cur.getWidth() / 2 >= w) {
            cur = step(cur, cur.getWidth() / 2, cur.getHeight() / 2);
        }
        return step(cur, w, h);
    }

    static BufferedImage step(BufferedImage src, int w, int h) {
        BufferedImage o = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = o.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return o;
    }

    /** How much is drawn: share of pixels clearly different from the background */
    static float ink(BufferedImage im) {
        int n = 0, tot = 0;
        for (int y = 0; y < im.getHeight(); y += 2) {
            for (int x = 0; x < im.getWidth(); x += 2) {
                int p = im.getRGB(x, y);
                int d = Math.abs(((p >> 16) & 255) - BG.getRed()) + Math.abs(((p >> 8) & 255) - BG.getGreen()) + Math.abs((p & 255) - BG.getBlue());
                if (d > 40) n++;
                tot++;
            }
        }
        return n / (float) tot;
    }

    static void clear(AlcCanvas c) throws Exception {
        SwingUtilities.invokeAndWait(() -> c.clear());
        Thread.sleep(250);
    }

    public static void main(String[] a) throws Exception {
        new File(OUT + "thumb").mkdirs();
        new File(OUT + "anim").mkdirs();
        new Thread(() -> { try { Alchemy.main(new String[0]); } catch (Throwable t) { t.printStackTrace(); } }).start();
        for (int i = 0; i < 300 && (Alchemy.canvas == null || !Alchemy.canvas.isShowing()); i++) Thread.sleep(100);
        Thread.sleep(2500);
        final AlcCanvas c = Alchemy.canvas;
        SwingUtilities.invokeAndWait(() -> {
            Alchemy.window.setBounds(0, 0, 960, 560);
            c.setBackgroundColor(BG);
            c.setColor(INK);
            c.setLineWidth(3);
        });
        setupAudio();
        String only = a.length > 0 ? a[0] : null;
        for (int i = 0; i < Alchemy.plugins.creates.length; i++) {
            final AlcModule m = Alchemy.plugins.creates[i];
            if (m == null) continue;
            String name = m.getClass().getSimpleName();
            if (only != null && !java.util.Arrays.asList(only.split(" ")).contains(name)) continue;
            final int idx = i;
            pen = false;
            try {
                SwingUtilities.invokeAndWait(() -> { Alchemy.toolBar.selectCreate(idx); c.setColor(INK); });
                Thread.sleep(300);
                // ---- thumbnail: an S in a 280 px square, then a second of music
                clear(c);
                double[][] s = new double[70][2];
                for (int k = 0; k < s.length; k++) {
                    double t = k / (double) (s.length - 1);
                    s[k][0] = 60 + 240 * t;
                    s[k][1] = 180 - 95 * Math.sin(t * 6.283);
                }
                drag(m, c, s, 10);
                Thread.sleep(900);
                BufferedImage best = null; float bestInk = -1;
                for (int k = 0; k < 4; k++) {   // keep the busiest of a few moments (a flash, a burst)
                    BufferedImage im = snap(c, 360, 360);
                    float in = ink(im);
                    if (in > bestInk) { bestInk = in; best = im; }
                    Thread.sleep(110);
                }
                if (bestInk < 0.004f) {
                    System.out.println(name + ": draws nothing without input - keeps its icon");
                    continue;
                }
                ImageIO.write(scale(best, TH, TH), "png", new File(OUT + "thumb/" + name + ".png"));
                // ---- clip: a wave drawn across, then the music plays on it
                clear(c);
                final double[][] w = new double[64][2];
                for (int k = 0; k < w.length; k++) {
                    double t = k / (double) (w.length - 1);
                    w[k][0] = 62 + 450 * t;
                    w[k][1] = 140 + 60 * Math.sin(t * 6.283 * 1.25 + 0.4);
                }
                Thread drawer = new Thread(() -> { try { drag(m, c, w, 17); } catch (Exception e) { e.printStackTrace(); } });
                BufferedImage sheet = new BufferedImage(AW, AH * FRAMES, BufferedImage.TYPE_INT_RGB);
                Graphics2D sg = sheet.createGraphics();
                long start = System.currentTimeMillis();
                drawer.start();
                for (int f = 0; f < FRAMES; f++) {
                    BufferedImage fr = scale(snap(c, 575, 275), AW, AH);
                    sg.drawImage(fr, 0, f * AH, null);
                    long wait = start + (f + 1) * 1000L / FPS - System.currentTimeMillis();
                    if (wait > 0) Thread.sleep(wait);
                }
                sg.dispose();
                drawer.join();
                ImageWriter jw = ImageIO.getImageWritersByFormatName("jpg").next();
                ImageWriteParam p = jw.getDefaultWriteParam();
                p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                p.setCompressionQuality(0.82f);
                File out = new File(OUT + "anim/" + name + ".jpg");
                try (ImageOutputStream ios = ImageIO.createImageOutputStream(out)) {
                    jw.setOutput(ios);
                    jw.write(null, new IIOImage(sheet, null, null), p);
                }
                jw.dispose();
                System.out.println(name + ": ok  ink " + String.format("%.3f", bestInk) + "  clip " + out.length() / 1024 + " KB");
            } catch (Exception e) {
                Throwable t = e.getCause() != null ? e.getCause() : e;
                System.out.println(name + ": FAILED " + t);
                t.printStackTrace(System.out);
            }
        }
        clear(c);
        System.exit(0);
    }
}
