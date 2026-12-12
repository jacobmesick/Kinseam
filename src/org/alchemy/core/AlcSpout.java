/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.ArrayList;
import java.util.List;
import java.util.prefs.Preferences;
import javax.swing.Timer;
import org.alchemy.spout.SpoutBridge;

/**
 * Spout output built into Kinseam: publishes the canvas as the Spout
 * sender "Kinseam" (Resolume, TouchDesigner, OBS, Blender...). Toolbars,
 * guides and the record indicator are never included.
 */
public final class AlcSpout {

    private static final AlcSpout INSTANCE = new AlcSpout();
    public static final String SENDER_NAME = "Kinseam";

    public static AlcSpout get() {
        return INSTANCE;
    }

    private final Preferences prefs = Preferences.userRoot().node("org/alchemy/spout");
    private int fps;
    private boolean transparent;
    private boolean hd;
    private boolean premultiply;

    private long sender = 0;
    private Timer timer;
    /** Kinseam: sending on the frame clock (instead of the timer) */
    private boolean clocked = false;
    private long lastTick = 0;

    /** Called by the frame clock after each frame is drawn: send it if one is due at the Spout FPS */
    void clockTick(long now) {
        if (!clocked) {
            return;
        }
        if (now - lastTick >= 1000 / fps - 3) {
            lastTick = now;
            sendFrame();
        }
    }
    private String status = "Off";

    private BufferedImage frame;
    private int[] pixels;
    private BufferedImage committed;
    private int committedCount = -1;
    private AlcShape committedLast;
    private long committedSig;
    private int committedRedraws = -1;
    private int lastRedraws = -1, lastW, lastH, lastSerial = -1;
    private Object lastLive;
    private long lastSent;

    private AlcSpout() {
        fps = prefs.getInt("fps", 30);
        transparent = prefs.getBoolean("transparent", true);   // Kinseam: send only the drawing unless told otherwise (as Alchemy 2.0 did)
        hd = prefs.getBoolean("hd", false);
        premultiply = prefs.getBoolean("premultiply", true);
        Runtime.getRuntime().addShutdownHook(new Thread() {

            @Override
            public void run() {
                if (sender != 0 && !DRY_RUN) {
                    SpoutBridge.release(sender);
                    sender = 0;
                }
            }
        });
    }

    // ================================================================ API

    public boolean isOn() {
        return sender != 0;
    }

    private final java.util.List<Runnable> listeners = new java.util.concurrent.CopyOnWriteArrayList<Runnable>();

    /** Told after Spout starts or stops (the toolbar button and the Player's switch follow it) */
    public void addListener(Runnable r) {
        listeners.add(r);
    }

    private void fire() {
        for (Runnable r : listeners) {
            r.run();
        }
    }

    public String getStatus() {
        return status;
    }

    /** Start sending. Returns false (and sets the status) if Spout could not start. */
    public boolean start() {
        if (sender != 0) {
            return true;
        }
        if (DRY_RUN) {
            sender = -1;   // testing without Spout: everything but the native send
        } else if (!SpoutBridge.load()) {
            status = SpoutBridge.getLoadError();
            return false;
        } else {
            sender = SpoutBridge.create(SENDER_NAME);
        }
        if (sender == 0) {
            status = "Could not start DirectX 11";
            return false;
        }
        committed = null;
        committedCount = -1;
        if (AlcFrameClock.DISABLED) {
            timer = new Timer(1000 / fps, new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    sendFrame();
                }
            });
            timer.setCoalesce(true);
            timer.start();
        } else {
            // Kinseam: the frame clock calls clockTick right after the canvas has drawn
            clocked = true;
            lastTick = 0;
            AlcFrameClock.get().setOutputOn(true);
        }
        layerModeChanged();
        status = "Sending \"" + SENDER_NAME + "\"";
        fire();
        return true;
    }

    public void stop() {
        if (clocked) {
            clocked = false;
            AlcFrameClock.get().setOutputOn(false);
            layerModeChanged();
        }
        if (timer != null) {
            timer.stop();
            timer = null;
            layerModeChanged();
        }
        if (sender != 0) {
            if (!DRY_RUN) {
                SpoutBridge.release(sender);
            }
            sender = 0;
        }
        status = "Off";
        fire();
    }

    public int getFps() {
        return fps;
    }

    public void setFps(int v) {
        fps = Math.max(5, Math.min(60, v));
        prefs.putInt("fps", fps);
        if (timer != null) {
            timer.setDelay(1000 / fps);
        }
    }

    /** Kinseam: transparent output reuses the canvas's own stroke layer (no second render). */
    boolean wantsCanvasLayer() {
        return transparent && (timer != null || clocked);
    }

    private void layerModeChanged() {
        if (Alchemy.canvas != null) {
            Alchemy.canvas.redraw(true);
        }
    }

    public boolean isTransparent() {
        return transparent;
    }

    public void setTransparent(boolean on) {
        transparent = on;
        prefs.putBoolean("transparent", on);
        try {
            prefs.flush();
        } catch (Exception e) {
        }
        committed = null;
        committedCount = -1;
        layerModeChanged();
    }

    public boolean isHd() {
        return hd;
    }

    public void setHd(boolean on) {
        hd = on;
        prefs.putBoolean("hd", on);
    }

    public boolean isPremultiply() {
        return premultiply;
    }

    public void setPremultiply(boolean on) {
        premultiply = on;
        prefs.putBoolean("premultiply", on);
    }

    // ============================================================ Frames

    /** Runs on the Swing thread, so the canvas is never read mid-change. */
    private void sendFrame() {
        AlcCanvas canvas = Alchemy.canvas;
        int cw = canvas.getWidth(), ch = canvas.getHeight();
        if (sender == 0 || cw <= 0 || ch <= 0) {
            return;
        }
        // Nothing changed since the last frame? Don't redraw / resend it (keep-alive every second)
        Object live = canvas.hasLiveBackground() ? canvas.getLiveFrameKey() : null;
        int serial = canvas.getFrameSerial();
        boolean sameSize = cw == lastW && ch == lastH;
        boolean idle = canvas.createShapes.isEmpty() && canvas.affectShapes.isEmpty()
                && canvas.fullRedraws == lastRedraws && live == lastLive && sameSize;
        // Kinseam: the transparent stroke layer only changes when the canvas says so
        boolean useLayer = transparent && canvas.layerMode() && !canvas.isDrawUnderActive();
        if (useLayer && serial == lastSerial && sameSize) {
            idle = true;
        }
        long nowMs = System.currentTimeMillis();
        if (idle && nowMs - lastSent < 1000) {
            return;
        }
        lastRedraws = canvas.fullRedraws;
        lastSerial = serial;
        lastLive = live;
        lastW = cw;
        lastH = ch;
        lastSent = nowMs;
        int ow = hd ? 1920 : cw;
        int oh = hd ? 1080 : ch;
        long t0 = System.nanoTime();

        // Kinseam: the canvas already composed this frame for the screen - send it as is
        if (useLayer) {
            BufferedImage sf = canvas.strokeFrame();
            if (sf != null && premultiply && sf.getWidth() == ow && sf.getHeight() == oh) {
                int[] px = ((DataBufferInt) sf.getRaster().getDataBuffer()).getData();
                report(nativeSend(sender, px, ow, oh), ow, oh, t0);
                return;
            }
        }
        int type = premultiply ? BufferedImage.TYPE_INT_ARGB_PRE : BufferedImage.TYPE_INT_ARGB;
        if (frame == null || frame.getWidth() != ow || frame.getHeight() != oh || frame.getType() != type) {
            frame = new BufferedImage(ow, oh, type);
            pixels = ((DataBufferInt) frame.getRaster().getDataBuffer()).getData();
        }

        Graphics2D g = frame.createGraphics();
        g.setComposite(AlphaComposite.Src);
        g.setColor(new Color(0, 0, 0, transparent ? 0 : 255));
        g.fillRect(0, 0, ow, oh);
        g.setComposite(AlphaComposite.SrcOver);
        if (hd) {
            double s = Math.min(ow / (double) cw, oh / (double) ch);
            g.translate((ow - cw * s) / 2.0, (oh - ch * s) / 2.0);
            g.scale(s, s);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        }
        g.setClip(0, 0, cw, ch);

        BufferedImage layer = useLayer ? canvas.strokeFrame() : null;
        if (layer != null) {
            // the canvas already composed the strokes (live ones included): scale or convert it
            g.drawImage(layer, 0, 0, null);
        } else if (transparent) {
            updateCommitted(canvas, cw, ch);
            g.drawImage(committed, 0, 0, null);
            quality(g, canvas);
            drawShapes(g, canvas.createShapes);
            drawShapes(g, canvas.affectShapes);
        } else {
            canvas.paintForOutput(g);
        }
        g.dispose();

        if (!transparent) {
            for (int i = 0; i < pixels.length; i++) {
                pixels[i] |= 0xFF000000;
            }
        }
        report(nativeSend(sender, pixels, ow, oh), ow, oh, t0);
    }

    /** -Dkinseam.spoutDryRun=true: run the whole output path without Spout (for profiling on any OS) */
    private static final boolean DRY_RUN = Boolean.getBoolean("kinseam.spoutDryRun");

    private static boolean nativeSend(long sender, int[] px, int w, int h) {
        return DRY_RUN || SpoutBridge.send(sender, px, w, h);
    }

    private void report(boolean ok, int ow, int oh, long t0) {
        if (!ok) {
            status = "Send failed";
        } else {
            status = "Sending \"" + SENDER_NAME + "\" " + ow + "x" + oh;
        }
        AlcPerf.spout(System.nanoTime() - t0);
    }

    /** Transparent image of finished shapes, updated incrementally when possible. */
    private void updateCommitted(AlcCanvas canvas, int cw, int ch) {
        ArrayList<AlcShape> shapes = canvas.shapes;
        int n = shapes.size();
        boolean sizeChanged = committed == null || committed.getWidth() != cw || committed.getHeight() != ch;
        boolean appendOnly = !sizeChanged && committedCount >= 0 && n >= committedCount
                && (committedCount == 0 || shapes.get(committedCount - 1) == committedLast);
        // Brushes like Gradient Trail recolour old strokes while adding new ones
        if (committedCount >= 0 && n >= committedCount && signature(shapes, committedCount) != committedSig) {
            appendOnly = false;
        }
        // Live brushes move, fade and recolour shapes in place and then ask for a full redraw
        int redraws = canvas.fullRedraws;
        if (redraws != committedRedraws) {
            appendOnly = false;
            committedRedraws = redraws;
            committedCount = -1;
        }
        if (!sizeChanged && n == committedCount && appendOnly) {
            return;
        }
        if (sizeChanged) {
            committed = new BufferedImage(cw, ch, BufferedImage.TYPE_INT_ARGB_PRE);
        }
        Graphics2D cg = committed.createGraphics();
        quality(cg, canvas);
        int from = 0;
        if (appendOnly) {
            from = committedCount;
        } else {
            cg.setComposite(AlphaComposite.Clear);
            cg.fillRect(0, 0, cw, ch);
            cg.setComposite(AlphaComposite.SrcOver);
        }
        for (int i = from; i < n; i++) {
            drawShape(cg, shapes.get(i));
        }
        cg.dispose();
        committedCount = n;
        committedLast = n > 0 ? shapes.get(n - 1) : null;
        committedSig = signature(shapes, n);
    }

    private static long signature(List<AlcShape> shapes, int count) {
        long sig = count;
        for (int i = 0; i < count; i++) {
            AlcShape sh = shapes.get(i);
            sig = sig * 31 + System.identityHashCode(sh);
            sig = sig * 31 + sh.getColor().getRGB();
        }
        return sig;
    }

    private static void drawShapes(Graphics2D g, List<AlcShape> list) {
        for (int i = 0; i < list.size(); i++) {
            drawShape(g, list.get(i));
        }
    }

    private static void drawShape(Graphics2D g, AlcShape shape) {
        // AlcParallel draws a stroke and its Live Mirror copies exactly as the screen does
        AlcParallel.drawShape(g, shape);
    }

    private static void quality(Graphics2D g, AlcCanvas canvas) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                canvas.isSmoothing() ? RenderingHints.VALUE_ANTIALIAS_ON : RenderingHints.VALUE_ANTIALIAS_OFF);
    }
}
