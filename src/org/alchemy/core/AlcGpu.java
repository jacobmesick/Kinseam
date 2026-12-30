/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Image;
import java.awt.Paint;
import java.awt.Point;
import java.awt.Shape;
import java.awt.TexturePaint;
import java.awt.geom.AffineTransform;
import java.awt.geom.PathIterator;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.awt.image.SinglePixelPackedSampleModel;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.prefs.Preferences;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryUtil;

import static org.lwjgl.opengl.GL33C.*;

/**
 * Kinseam graphics-card renderer.
 *
 * Draws the live canvas frame (background, background image and every committed stroke) with
 * OpenGL on the graphics card, then copies the finished picture into the same image the
 * processor path would have filled - so the screen, Spout, saving and everything else carry on
 * unchanged. Fills use stencil-then-cover (exact for any outline, both winding rules) and edges
 * are smoothed with multisampling. Anything it cannot draw (a PDF page, an unknown paint, a
 * graphics card without OpenGL 3.3) falls back to the processor for that frame.
 *
 * All OpenGL work runs on one thread of its own; callers wait for the frame.
 */
public final class AlcGpu implements AlcConstants {

    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/gpu");
    /** Off until switched on in Performance */
    private static volatile boolean wanted = startWanted();

    /** The saved switch, unless -Dkinseam.gpu=true or false says otherwise (used by tests). */
    private static boolean startWanted() {
        String o = System.getProperty("kinseam.gpu");
        if ("true".equalsIgnoreCase(o)) {
            return true;
        }
        if ("false".equalsIgnoreCase(o)) {
            return false;
        }
        return PREFS.getBoolean("enabled", false);
    }
    /** Smoothing samples asked for (the card may offer fewer) */
    private static volatile int samplesWanted = PREFS.getInt("samples", 8);
    /** Set when the graphics card cannot be used at all this run */
    private static volatile String failure;
    private static volatile String rendererName;
    private static volatile int samplesInUse;
    /** Frames drawn on the card / handed back to the processor (for the Performance panel) */
    private static volatile long gpuFrames, cpuFrames;
    private static volatile String lastFallback = "";
    private static volatile String timing = "";
    private static volatile float planMs, drawMs;

    /** ms a frame spent planning the strokes' shapes (Swing thread) and drawing them (the card's thread) */
    static float planMs() {
        return planMs;
    }

    static float drawMs() {
        return drawMs;
    }
    private static volatile int cachedShapes;

    private static ExecutorService thread;
    /** The next copy back waits for the card (set when frames have stopped) */
    private static volatile boolean syncNext;
    private static volatile long lastAsync;
    private static javax.swing.Timer flush;
    private static final boolean DEBUG = Boolean.getBoolean("kinseam.gpuDebug");
    private static final float FLATNESS = 0.25f;

    private AlcGpu() {
    }

    //////////////////////////////////////////////////////////////
    // SETTINGS
    //////////////////////////////////////////////////////////////
    public static boolean isWanted() {
        return wanted;
    }

    public static void setWanted(boolean on) {
        wanted = on;
        PREFS.putBoolean("enabled", on);
    }

    public static int getSamplesWanted() {
        return samplesWanted;
    }

    public static void setSamplesWanted(int s) {
        samplesWanted = Math.max(0, Math.min(16, s));
        PREFS.putInt("samples", samplesWanted);
    }

    /** One line for the Performance panel */
    public static String status() {
        if (!wanted) {
            return "Drawing on the processor";
        }
        if (failure != null) {
            return "Graphics card not available (" + failure + ") - drawing on the processor";
        }
        if (rendererName == null) {
            return "Graphics card: starts with the next frame";
        }
        String s = "Graphics card: " + rendererName + ", " + (samplesInUse > 1 ? samplesInUse + "x smoothing" : "no smoothing");
        s += "<br>" + timing + ", " + cachedShapes + " strokes cached";
        if (shadedShapes > 0) {
            s += ", shading " + shadedShapes + " strokes";
        }
        if (cpuFrames > 0 && lastFallback.length() > 0) {
            s += " - processor used for " + lastFallback;
        }
        return s;
    }

    /** Kinseam stroke shading: how many shaded strokes the last card frame lit */
    static volatile int shadedShapes;

    public static boolean isActive() {
        return wanted && failure == null && rendererName != null;
    }

    //////////////////////////////////////////////////////////////
    // ENTRY POINT
    //////////////////////////////////////////////////////////////
    /**
     * Draw the live frame on the graphics card.
     * @return false if the processor should draw this frame instead
     */
    static boolean render(final AlcCanvas canvas, final BufferedImage buff, final boolean transparent, final float rs) {
        boolean ok = draw(canvas, buff, transparent, rs);
        screenPic = ok ? donePic : null;
        screenFor = screenPic == null ? null : buff;
        return ok;
    }

    /**
     * Effects only on my screen: the canvas image stays without them, so everything that goes out does too, and the
     * card draws the picture with them beside it, for the screen. Two, in turn: the card fills one while the other shows.
     */
    private static final BufferedImage[] screenPics = new BufferedImage[2];
    /** the one with the last frame the card finished (null: that frame had no picture of its own for the screen) */
    private static BufferedImage donePic;
    /** what the screen shows, in place of which canvas image */
    private static BufferedImage screenPic;
    private static java.awt.Image screenFor;

    /** The picture with the effects to show in place of this canvas image, or null: show the canvas image */
    static BufferedImage screenPicture(java.awt.Image canvasImage) {
        return screenFor != null && screenFor == canvasImage ? screenPic : null;
    }

    /** This image is about to hold another picture */
    static void reused(java.awt.Image b) {
        if (screenFor == b) {
            screenFor = null;
        }
    }

    /** The canvas image was replaced by one with these finished strokes added: the screen's picture gets them too */
    static void screenLifted(java.awt.Image was, java.awt.Image now, AlcCanvas canvas, List<AlcShape> all) {
        if (screenFor == null || screenFor != was) {
            return;
        }
        drawOnto(screenPic, canvas, all, screenPic.getWidth() / (double) Math.max(1, canvas.getVisibleRect().width));
        screenFor = now;
    }

    private static void drawOnto(BufferedImage im, AlcCanvas canvas, List<AlcShape> strokes, double scale) {
        java.awt.Graphics2D g = im.createGraphics();
        try {
            if (canvas.isSmoothing()) {
                g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            }
            g.scale(scale, scale);
            for (AlcShape s : strokes) {
                AlcParallel.drawShape(g, s);
            }
        } finally {
            g.dispose();
        }
    }

    /**
     * Kinseam puppets: these strokes, as they look right now, on a see-through picture of their own (the layer view).
     * Planned here; the card draws it after the canvas's frame. Null: the card can't, the processor should.
     */
    static Future<Boolean> beside(final AlcCanvas canvas, List<AlcShape> shapes, final BufferedImage into) {
        final int[] pixels = pixelsOf(into);
        if (!isActive() || Engine.instance == null || pixels == null) {
            return null;
        }
        for (AlcShape s : shapes) {
            Paint p = s.getPaint();
            if (!(p instanceof Color || p instanceof GradientPaint || p instanceof TexturePaint)
                    || !AlcBlend.onCard(s.blend) || s.blend == AlcConstants.BLEND_MULTIPLY) {
                return null;
            }
        }
        try {
            if (Engine.beside == null) {
                Engine.beside = executor().submit(new Callable<Engine>() {

                    public Engine call() {
                        return new Engine(true);
                    }
                }).get();
            }
            final Engine e = Engine.beside;
            final Engine.Plan plan = e.plan(canvas, shapes, into.getWidth(), into.getHeight(), true, 1f, null, Integer.MAX_VALUE);
            return executor().submit(new Callable<Boolean>() {

                public Boolean call() {
                    return e.draw(plan, pixels, true);
                }
            });
        } catch (Exception ex) {
            System.err.println("Kinseam GPU: the layer view is drawn on the processor - " + ex);
            return null;
        }
    }

    /** the one of the two that isn't showing, at this size */
    private static BufferedImage freeScreenPic(int w, int h) {
        int i = screenPics[0] != null && screenPics[0] == screenPic ? 1 : 0;
        if (screenPics[i] == null || screenPics[i].getWidth() != w || screenPics[i].getHeight() != h) {
            screenPics[i] = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
        }
        return screenPics[i];
    }

    /** the card is wanted and has not failed (it may not have started yet) */
    static boolean isHoped() {
        return wanted && failure == null;
    }

    private static boolean draw(final AlcCanvas canvas, final BufferedImage buff, final boolean transparent, final float rs) {
        if (!wanted || failure != null) {
            dropInFlight();
            return false;
        }
        if (Alchemy.session.pdfReadPage != null) {
            return fallback("a PDF page");
        }
        final int[] pixels = pixelsOf(buff);
        if (pixels == null) {
            return fallback("this image format");
        }
        AlcGpuFx.liveDrawnByGpu = false;
        canvas.stampLiveMirror();
        final long sigNow = canvas.liveSignature();
        final AlcGpuFx.FxFrame fx = AlcGpuFx.active() ? AlcGpuFx.frame() : null;
        if (fx != null) {
            AlcGpuFx.startClock();   // keeps frames coming while the effects move (started once, here: never during start up)
        }
        // with effects on, the strokes being drawn go through them too (the screen then skips them)
        // (Kinseam puppets: a stroke that lies under others is among the canvas's already)
        final List<AlcShape> over = fx != null && !transparent ? canvas.liveOver() : java.util.Collections.<AlcShape>emptyList();
        final boolean withLive = !over.isEmpty();
        List<AlcShape> shapes;
        if (withLive) {
            shapes = new java.util.ArrayList<AlcShape>(canvas.shapes.size() + over.size());
            shapes.addAll(canvas.shapes);
            shapes.addAll(over);
        } else {
            shapes = canvas.shapes;
        }
        int crispFrom = Integer.MAX_VALUE;
        if (fx != null && !transparent && AlcGpuFx.anyCrisp()) {
            String cur = AlcGpuFx.currentBrush();
            List<AlcShape> main = new java.util.ArrayList<AlcShape>(shapes.size());
            List<AlcShape> top = new java.util.ArrayList<AlcShape>();
            for (int i = 0, n = shapes.size(); i < n; i++) {
                AlcShape s = shapes.get(i);
                String b = s.brush != null ? s.brush : (i >= canvas.shapes.size() ? cur : null);
                (AlcGpuFx.isCrisp(b) ? top : main).add(s);
            }
            if (!top.isEmpty()) {
                crispFrom = main.size();
                main.addAll(top);
                shapes = main;
            }
        }
        final int crispAt = crispFrom;
        final List<AlcShape> drawList = shapes;
        for (int i = 0, n = shapes.size(); i < n; i++) {
            Paint p = shapes.get(i).getPaint();
            if (!(p instanceof Color || p instanceof GradientPaint || p instanceof TexturePaint)) {
                return fallback("a custom paint");
            }
            // Kinseam blend modes: the card's blend unit does Add, Screen and Multiply exactly
            // (Multiply only over a solid background); the processor draws the rest
            int bl = shapes.get(i).blend;
            // (with effects on the strokes are drawn on their own see-through layer, so Multiply
            // has nothing to darken there either)
            if (!AlcBlend.onCard(bl) || ((transparent || fx != null) && bl == AlcConstants.BLEND_MULTIPLY)) {
                return fallback("a blend mode");
            }
        }
        final BufferedImage forScreen = fx != null && transparent && AlcGpuFx.onlyScreen ? freeScreenPic(buff.getWidth(), buff.getHeight()) : null;
        try {
            boolean ok = PIPELINE && Engine.instance != null
                    ? overlapped(canvas, drawList, buff, pixels, transparent, rs, fx, crispAt, forScreen)
                    : executor().submit(new Callable<Boolean>() {

                        public Boolean call() throws Exception {
                            Engine e = Engine.get();
                            Engine.Plan p = e.plan(canvas, drawList, buff.getWidth(), buff.getHeight(), transparent, rs, fx, crispAt);
                            p.screen = forScreen;
                            boolean drawn = e.draw(p, pixels, false);
                            donePic = drawn ? forScreen : null;
                            return drawn;
                        }
                    }).get();
            if (ok) {
                gpuFrames++;
                AlcGpuFx.liveDrawnByGpu = fx != null && !transparent;
                // the copy back hands over the frame before this one, except when copied straight away
                AlcGpuFx.liveSig = deliveredPrevious ? prevSig : sigNow;
                prevSig = sigNow;
                AlcGpuFx.liveFrameAt = AlcTime.ms();
                flushLater(canvas);
            }
            return ok;
        } catch (Throwable t) {
            Throwable c = t.getCause() != null ? t.getCause() : t;
            failure = c.getClass().getSimpleName() + (c.getMessage() != null ? ": " + c.getMessage() : "");
            System.err.println("Kinseam GPU: switching to the processor - " + failure);
            c.printStackTrace();
            return false;
        }
    }

    /**
     * Kinseam: the card draws a frame while the Swing thread goes on to the next one. Each
     * frame is planned here (reading the shapes), handed to the card, and the picture the card
     * finished meanwhile - the frame before - goes into the canvas image. The first frame of a
     * run, and the one after the strokes stop, are drawn and copied straight away instead.
     * -Dkinseam.gpuPipeline=false draws every frame start to finish on the Swing thread's time.
     */
    static final boolean PIPELINE = !"false".equals(System.getProperty("kinseam.gpuPipeline"));
    /** The frame the card is drawing now (null if none) */
    private static Future<Boolean> inFlight;
    /** the screen's picture that frame fills (null: none) */
    private static BufferedImage inFlightPic;
    /** Where the card puts the frame it draws while the Swing thread moves on */
    private static int[] staging;
    /** staging holds the last frame the card drew for this run of card frames */
    private static boolean stagingValid;
    /** The canvas image the last overlapped frame went into (the flush finishes it) */
    private static BufferedImage lastBuff;

    private static boolean overlapped(final AlcCanvas canvas, List<AlcShape> drawList, BufferedImage buff, int[] pixels,
            boolean transparent, float rs, AlcGpuFx.FxFrame fx, int crispAt, BufferedImage forScreen) throws Exception {
        final Engine e = Engine.instance;
        final int w = buff.getWidth(), h = buff.getHeight();
        // planned while the card may still be drawing the frame before (the plan fills the other
        // vertex buffer); that frame is collected once this one is ready to go
        final Engine.Plan plan = e.plan(canvas, drawList, w, h, transparent, rs, fx, crispAt);
        waitInFlight();
        if (forScreen != null && forScreen == donePic) {
            // the frame just collected is in it, about to be shown: this one goes into the other
            forScreen = screenPics[forScreen == screenPics[0] ? 1 : 0];
            if (forScreen == null || forScreen.getWidth() != w || forScreen.getHeight() != h) {
                forScreen = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
                screenPics[donePic == screenPics[0] ? 1 : 0] = forScreen;
            }
        }
        plan.screen = forScreen;
        boolean fresh = stagingValid && staging != null && staging.length == w * h && pixels.length == w * h;
        if (staging == null || staging.length != w * h) {
            staging = new int[w * h];
        }
        final int[] into = staging;
        Callable<Boolean> job = new Callable<Boolean>() {

            public Boolean call() throws Exception {
                return e.draw(plan, into, true);
            }
        };
        if (!fresh) {
            // nothing of this run to show yet: draw this one now
            stagingValid = false;
            if (!executor().submit(job).get()) {
                return false;
            }
            System.arraycopy(into, 0, pixels, 0, w * h);
            donePic = forScreen;
            lifted.clear();
            stagingValid = true;
            deliveredPrevious = false;
            lastBuff = null;
            return true;
        }
        long c0 = System.nanoTime();
        System.arraycopy(into, 0, pixels, 0, w * h);   // the last frame the card finished
        AlcFrameLog.detail("card: copy finished frame in", System.nanoTime() - c0);
        drawLifted(canvas, buff, rs, fx != null && !transparent);
        inFlightPic = forScreen;
        inFlight = executor().submit(job);
        deliveredPrevious = true;
        lastBuff = buff;
        return true;
    }

    /** Strokes finished since the card's last frame was planned: that frame doesn't have them yet */
    private static final List<AlcShape> lifted = new java.util.ArrayList<AlcShape>();

    /** The pen lifted: these are on the canvas from now on */
    static void strokesLifted(List<AlcShape> shapes) {
        if (PIPELINE && stagingValid) {
            lifted.addAll(shapes);
        }
    }

    /**
     * The frame the card finished was planned before the pen lifted: without the stroke, which would blink out for
     * that one frame. Draw it here. (Effects on a solid canvas had the stroke in the frame while it was being drawn.)
     */
    private static void drawLifted(AlcCanvas canvas, BufferedImage buff, float rs, boolean hadLive) {
        if (lifted.isEmpty()) {
            return;
        }
        List<AlcShape> held = new java.util.ArrayList<AlcShape>();
        for (AlcShape l : lifted) {
            if (!hadLive && canvas.holds(l)) {
                held.add(l);
            }
        }
        drawOnto(buff, canvas, held, rs);
        if (donePic != null) {
            drawOnto(donePic, canvas, held, rs);
        }
        lifted.clear();
    }

    /**
     * No frame came after the one the card is drawing: put it on the canvas now (else the last
     * change would wait for the next frame), and tell the screen and Spout there is a new picture.
     */
    private static void finishInFlight(AlcCanvas canvas) {
        if (inFlight == null) {
            return;
        }
        BufferedImage b = lastBuff;
        try {
            waitInFlight();
        } catch (Exception ex) {
            Throwable c = ex.getCause() != null ? ex.getCause() : ex;
            failure = c.getClass().getSimpleName() + (c.getMessage() != null ? ": " + c.getMessage() : "");
            System.err.println("Kinseam GPU: switching to the processor - " + failure);
            c.printStackTrace();
            stagingValid = false;
            canvas.requestRedraw();
            return;
        }
        if (b != null && b != canvas.shownImage()) {
            canvas.requestRedraw();   // the pen lifted meanwhile: that picture has the stroke but not this last change
            return;
        }
        int[] px = b == null ? null : pixelsOf(b);
        if (px == null || px.length != staging.length || b != canvas.shownImage()) {
            return;
        }
        System.arraycopy(staging, 0, px, 0, px.length);
        screenPic = donePic;
        screenFor = donePic == null ? null : b;
        AlcGpuFx.liveSig = prevSig;
        AlcGpuFx.liveFrameAt = AlcTime.ms();
        canvas.gpuFrameArrived();
    }

    /** Wait for the frame the card is drawing; false if there was none. Errors carry on to the caller. */
    private static boolean waitInFlight() throws Exception {
        Future<Boolean> f = inFlight;
        if (f == null) {
            return false;
        }
        inFlight = null;
        long w0 = System.nanoTime();
        boolean ok = f.get();
        donePic = ok ? inFlightPic : null;
        AlcFrameLog.detail("card: waiting for the frame before", System.nanoTime() - w0);
        return ok;
    }

    /**
     * The canvas was cleared: the frame the card finished last (and the one it is drawing) still
     * holds the old strokes, and showing it would flash them back for a frame. Draw the next one fresh.
     */
    static void forgetFrame() {
        dropInFlight();
        stagingValid = false;
        lastBuff = null;
        screenFor = null;
        donePic = null;
        lifted.clear();
        syncNext = true;   // and copy that next one back straight away, not a frame late
    }

    /** A frame drawn on the processor (or none): what the card was drawing is no longer wanted */
    private static void dropInFlight() {
        Future<Boolean> f = inFlight;
        if (f == null) {
            return;
        }
        inFlight = null;
        stagingValid = false;
        try {
            f.get();
        } catch (Exception ex) {
            // reported by the next frame that needs the card
        }
    }

    /**
     * For the self-test: start OpenGL if it has not started (even with the switch off) and say how it went.
     * @return "OK renderer" or "FALLBACK reason"
     */
    static String probe() {
        if (failure == null && rendererName == null) {
            try {
                executor().submit(new Callable<Boolean>() {

                    public Boolean call() throws Exception {
                        Engine.get();
                        return Boolean.TRUE;
                    }
                }).get(20, java.util.concurrent.TimeUnit.SECONDS);
            } catch (Throwable t) {
                Throwable c = t.getCause() != null ? t.getCause() : t;
                failure = c.getClass().getSimpleName() + (c.getMessage() != null ? ": " + c.getMessage() : "");
                System.err.println("Kinseam GPU: switching to the processor - " + failure);
            }
        }
        return failure != null ? "FALLBACK " + failure + " - drawing on the processor" : "OK " + rendererName;
    }

    /** When no frame follows soon, draw one more with a direct copy so the last change shows */
    private static void flushLater(final AlcCanvas canvas) {
        if (flush == null) {
            flush = new javax.swing.Timer(40, new java.awt.event.ActionListener() {

                public void actionPerformed(java.awt.event.ActionEvent e) {
                    if (inFlight != null) {
                        if (inFlight.isDone()) {
                            finishInFlight(canvas);
                        } else {
                            // the card is still drawing it: look again shortly, never wait here
                            flush.setInitialDelay(8);
                            flush.restart();
                            return;
                        }
                    } else if (AlcTime.ms() - lastAsync >= 35 && lastAsync != 0) {
                        lastAsync = 0;
                        syncNext = true;
                        canvas.requestRedraw();
                    }
                }
            });
            flush.setRepeats(false);
        }
        flush.setInitialDelay(40);
        flush.restart();
    }

    private static long prevSig = Long.MIN_VALUE;
    /** The pixels just handed over are the previous frame's (async copy back) */
    static volatile boolean deliveredPrevious;

    private static boolean fallback(String why) {
        dropInFlight();
        cpuFrames++;
        lastFallback = why;
        return false;
    }

    /** The int[] behind a canvas buffer, or null if the card cannot write it directly */
    private static int[] pixelsOf(BufferedImage b) {
        int t = b.getType();
        if (t != BufferedImage.TYPE_INT_RGB && t != BufferedImage.TYPE_INT_ARGB_PRE) {
            return null;
        }
        if (!(b.getRaster().getDataBuffer() instanceof DataBufferInt)
                || !(b.getSampleModel() instanceof SinglePixelPackedSampleModel)) {
            return null;
        }
        SinglePixelPackedSampleModel sm = (SinglePixelPackedSampleModel) b.getSampleModel();
        DataBufferInt db = (DataBufferInt) b.getRaster().getDataBuffer();
        if (sm.getScanlineStride() != b.getWidth() || db.getOffset() != 0
                || b.getRaster().getSampleModelTranslateX() != 0 || b.getRaster().getSampleModelTranslateY() != 0) {
            return null;
        }
        return db.getData();
    }

    private static synchronized ExecutorService executor() {
        if (thread == null) {
            thread = Executors.newSingleThreadExecutor(new ThreadFactory() {

                public Thread newThread(Runnable r) {
                    Thread t = new Thread(r, "Kinseam GPU");
                    t.setDaemon(true);
                    t.setPriority(Thread.MAX_PRIORITY - 1);
                    return t;
                }
            });
        }
        return thread;
    }

    //////////////////////////////////////////////////////////////
    // THE OPENGL ENGINE (only touched on the GPU thread)
    //////////////////////////////////////////////////////////////
    /** a shader program (on the card's thread) */
    static int program(String vs, String fs) {
        return Engine.program(vs, fs);
    }

    private static final class Engine {

        private static volatile Engine instance;
        private long window;
        private int program, vao, vbo;
        private int uM, uSize, uMode, uC1, uC2, uP1, uP2, uCyclic, uAnchor, uTexPremul, uTex;
        private int maxSamples;
        // framebuffers
        private int msFbo, msColor, msStencil, outFbo, outColor;
        private int fbW, fbH, fbSamples = -1;
        // vertex data for one frame
        private FloatBuffer verts;   // the one being filled (one of vertsPool)
        // geometry cache
        // (kept on the shape itself: a lookup for each of 30,000 shapes, each frame, took longer than drawing them)
        private Geo geo(AlcShape s) {
            return (Geo) (side ? s.geoBeside : s.geo);
        }

        private void geo(AlcShape s, Geo g) {
            if (side) {
                s.geoBeside = g;
            } else {
                s.geo = g;
            }
        }
        // textures used this frame, and the pool they come from
        private final IdentityHashMap<Image, Tex> frameTex = new IdentityHashMap<Image, Tex>();
        private final ArrayList<Tex> texPool = new ArrayList<Tex>();
        /** Converted copies of images in formats the card cannot take as they are */
        private final Map<Image, BufferedImage> converted = new WeakHashMap<Image, BufferedImage>();
        private final float[] mat = new float[9];
        private final AffineTransform tmp = new AffineTransform();

        static Engine get() {
            if (instance == null) {
                instance = new Engine(false);
            }
            return instance;
        }

        /** draws the puppet's layer view beside the canvas: nothing of the canvas's (its kept base, its numbers) is touched */
        private final boolean side;
        private static volatile Engine beside;

        private Engine(boolean side) {
            this.side = side;
            if (side) {
                setUp();   // on the same card thread, in the same context
                return;
            }
            if (Alchemy.OS == OS_MAC) {
                macContext();
            } else {
                glfwContext();
            }
            setUp();
        }

        /**
         * On the Mac a GLFW window must live on the main thread, which AWT owns.
         * A bare CGL context needs no window and works from this engine's own thread.
         */
        private void macContext() {
            org.lwjgl.PointerBuffer pix = org.lwjgl.PointerBuffer.allocateDirect(1);
            int[] count = new int[1];
            int[] attrs = {
                org.lwjgl.opengl.CGL.kCGLPFAOpenGLProfile, org.lwjgl.opengl.CGL.kCGLOGLPVersion_3_2_Core,
                org.lwjgl.opengl.CGL.kCGLPFAColorSize, 24,
                org.lwjgl.opengl.CGL.kCGLPFAAlphaSize, 8,
                org.lwjgl.opengl.CGL.kCGLPFAAllowOfflineRenderers,
                org.lwjgl.opengl.CGL.kCGLPFAAccelerated,
                0};
            int err = org.lwjgl.opengl.CGL.CGLChoosePixelFormat(attrs, pix, count);
            if (err != org.lwjgl.opengl.CGL.kCGLNoError || pix.get(0) == MemoryUtil.NULL) {
                // try again without asking for a hardware renderer
                attrs[attrs.length - 2] = 0;
                err = org.lwjgl.opengl.CGL.CGLChoosePixelFormat(attrs, pix, count);
            }
            if (err != org.lwjgl.opengl.CGL.kCGLNoError || pix.get(0) == MemoryUtil.NULL) {
                throw new IllegalStateException("this Mac has no OpenGL 3.2 (CGL error " + err + ")");
            }
            org.lwjgl.PointerBuffer ctx = org.lwjgl.PointerBuffer.allocateDirect(1);
            err = org.lwjgl.opengl.CGL.CGLCreateContext(pix.get(0), MemoryUtil.NULL, ctx);
            org.lwjgl.opengl.CGL.CGLDestroyPixelFormat(pix.get(0));
            if (err != org.lwjgl.opengl.CGL.kCGLNoError || ctx.get(0) == MemoryUtil.NULL) {
                throw new IllegalStateException("OpenGL could not start (CGL error " + err + ")");
            }
            org.lwjgl.opengl.CGL.CGLSetCurrentContext(ctx.get(0));
        }

        private void glfwContext() {
            GLFW.glfwSetErrorCallback(new org.lwjgl.glfw.GLFWErrorCallback() {

                public void invoke(int error, long description) {
                    System.err.println("Kinseam GPU (GLFW " + error + "): " + getDescription(description));
                }
            });
            if (!GLFW.glfwInit()) {
                throw new IllegalStateException("OpenGL could not start");
            }
            GLFW.glfwDefaultWindowHints();
            GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 3);
            GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 3);
            GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_CORE_PROFILE);
            GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_FORWARD_COMPAT, GLFW.GLFW_TRUE);
            window = GLFW.glfwCreateWindow(16, 16, "Kinseam GPU", MemoryUtil.NULL, MemoryUtil.NULL);
            if (window == MemoryUtil.NULL) {
                throw new IllegalStateException("this graphics card has no OpenGL 3.3");
            }
            GLFW.glfwMakeContextCurrent(window);
        }

        private void setUp() {
            GL.createCapabilities();
            maxSamples = glGetInteger(GL_MAX_SAMPLES);
            buildProgram();
            vao = glGenVertexArrays();
            glBindVertexArray(vao);
            vbo = glGenBuffers();
            glBindBuffer(GL_ARRAY_BUFFER, vbo);
            glEnableVertexAttribArray(0);
            glVertexAttribPointer(0, 2, GL_FLOAT, false, 8, 0);
            if (side) {
                return;
            }
            String r = glGetString(GL_RENDERER);
            rendererName = r == null ? "OpenGL" : r.replace("/PCIe/SSE2", "").trim();
            System.out.println("Kinseam GPU: " + glGetString(GL_RENDERER) + " / " + glGetString(GL_VERSION)
                    + " / max samples " + maxSamples);
        }

        //------------------------------------------------------------
        // SHADERS
        //------------------------------------------------------------
        private static final String VS = "#version 330 core\n"
                + "layout(location = 0) in vec2 aPos;\n"
                + "uniform mat3 uM;\n"
                + "uniform vec2 uSize;\n"
                + "out vec2 vLocal;\n"
                + "void main() {\n"
                + "  vLocal = aPos;\n"
                + "  vec3 p = uM * vec3(aPos, 1.0);\n"
                + "  gl_Position = vec4(p.x / uSize.x * 2.0 - 1.0, p.y / uSize.y * 2.0 - 1.0, 0.0, 1.0);\n"
                + "}\n";
        private static final String FS = "#version 330 core\n"
                + "in vec2 vLocal;\n"
                + "out vec4 o;\n"
                + "uniform int uMode;\n" // 0 colour, 1 gradient, 2 texture
                + "uniform vec4 uC1;\n"
                + "uniform vec4 uC2;\n"
                + "uniform vec2 uP1;\n"
                + "uniform vec2 uP2;\n"
                + "uniform int uCyclic;\n"
                + "uniform vec4 uAnchor;\n"
                + "uniform int uTexPremul;\n"
                + "uniform sampler2D uTex;\n"
                + "void main() {\n"
                + "  vec4 c;\n"
                + "  if (uMode == 2) {\n"
                + "    c = texture(uTex, (vLocal - uAnchor.xy) / uAnchor.zw);\n"
                + "    if (uTexPremul == 0) c.rgb *= c.a;\n"
                + "    o = c;\n"
                + "    return;\n"
                + "  }\n"
                + "  if (uMode == 1) {\n"
                + "    vec2 d = uP2 - uP1;\n"
                + "    float t = dot(vLocal - uP1, d) / max(dot(d, d), 1e-9);\n"
                + "    if (uCyclic == 1) { t = mod(t, 2.0); if (t > 1.0) t = 2.0 - t; } else { t = clamp(t, 0.0, 1.0); }\n"
                + "    c = mix(uC1, uC2, t);\n"
                + "  } else {\n"
                + "    c = uC1;\n"
                + "  }\n"
                + "  o = vec4(c.rgb * c.a, c.a);\n"
                + "}\n";

        private void buildProgram() {
            int vs = shader(GL_VERTEX_SHADER, VS);
            int fs = shader(GL_FRAGMENT_SHADER, FS);
            program = glCreateProgram();
            glAttachShader(program, vs);
            glAttachShader(program, fs);
            glBindAttribLocation(program, 0, "aPos");
            glLinkProgram(program);
            if (glGetProgrami(program, GL_LINK_STATUS) == GL_FALSE) {
                throw new IllegalStateException("shader link: " + glGetProgramInfoLog(program));
            }
            glDeleteShader(vs);
            glDeleteShader(fs);
            glUseProgram(program);
            uM = glGetUniformLocation(program, "uM");
            uSize = glGetUniformLocation(program, "uSize");
            uMode = glGetUniformLocation(program, "uMode");
            uC1 = glGetUniformLocation(program, "uC1");
            uC2 = glGetUniformLocation(program, "uC2");
            uP1 = glGetUniformLocation(program, "uP1");
            uP2 = glGetUniformLocation(program, "uP2");
            uCyclic = glGetUniformLocation(program, "uCyclic");
            uAnchor = glGetUniformLocation(program, "uAnchor");
            uTexPremul = glGetUniformLocation(program, "uTexPremul");
            uTex = glGetUniformLocation(program, "uTex");
            glUniform1i(uTex, 0);
        }

        static int shader(int type, String src) {
            int s = glCreateShader(type);
            glShaderSource(s, src);
            glCompileShader(s);
            if (glGetShaderi(s, GL_COMPILE_STATUS) == GL_FALSE) {
                throw new IllegalStateException("shader: " + glGetShaderInfoLog(s));
            }
            return s;
        }

        //------------------------------------------------------------
        // FRAMEBUFFERS
        //------------------------------------------------------------
        private void ensureTargets(int w, int h) {
            int want = samplesWanted <= 1 ? 0 : Math.min(samplesWanted, maxSamples);
            if (w == fbW && h == fbH && want == fbSamples && msFbo != 0) {
                return;
            }
            if (msFbo != 0) {
                glDeleteFramebuffers(new int[]{msFbo, baseFbo, outFbo});
                glDeleteRenderbuffers(new int[]{msColor, baseColor, msStencil, outColor});
            }
            msStencil = renderbuffer(want, GL_DEPTH24_STENCIL8, w, h);
            msColor = renderbuffer(want, GL_RGBA8, w, h);
            baseColor = renderbuffer(want, GL_RGBA8, w, h);
            msFbo = framebuffer(msColor, msStencil);
            baseFbo = framebuffer(baseColor, msStencil);
            outColor = renderbuffer(-1, GL_RGBA8, w, h);
            outFbo = framebuffer(outColor, 0);
            fbW = w;
            fbH = h;
            fbSamples = want;
            if (!side) {
                samplesInUse = Math.max(1, want);
            }
        }

        private static int renderbuffer(int samples, int format, int w, int h) {
            int rb = glGenRenderbuffers();
            glBindRenderbuffer(GL_RENDERBUFFER, rb);
            if (samples < 0) {
                glRenderbufferStorage(GL_RENDERBUFFER, format, w, h);
            } else {
                glRenderbufferStorageMultisample(GL_RENDERBUFFER, samples, format, w, h);
            }
            return rb;
        }

        private static int framebuffer(int color, int stencil) {
            int fb = glGenFramebuffers();
            glBindFramebuffer(GL_FRAMEBUFFER, fb);
            glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_RENDERBUFFER, color);
            if (stencil != 0) {
                glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_STENCIL_ATTACHMENT, GL_RENDERBUFFER, stencil);
            }
            if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
                throw new IllegalStateException("drawing surface not supported by this card");
            }
            return fb;
        }

        //------------------------------------------------------------
        // ONE FRAME
        //------------------------------------------------------------
        // The base: a picture of the settled strokes at the bottom of the list, kept between
        // frames, so each frame only draws what is still changing on top of it.
        private int baseFbo, baseColor;
        private AlcShape[] baseShapes = new AlcShape[256];
        private int[] baseChanges = new int[256];
        private int baseCount;
        private String baseKey = "";
        private static final int STABLE_FRAMES = 12;
        /** Timing of the last frames, for the Performance panel */
        private long tGeo, tDraw, tRead;

        /**
         * Everything one card frame needs, read from the shapes on the Swing thread (no OpenGL),
         * so the card can draw it while the Swing thread moves on to the next frame.
         */
        static final class Plan {
            int w, h, n, nAll, from, t, quadAt;
            boolean transparentOut, transparent, smoothing, rebuild;
            Color bg;
            Image bgImage, layerImage;
            Point bgAt;
            float rs;
            AlcGpuFx.FxFrame fx;
            FloatBuffer verts;
            AlcGpuInk.Frame ink;    // the strokes kept as ink (null: none)
            int[] offs, fan, blend;
            byte[] flags;
            Paint[] paint;
            AffineTransform[][] mirror;
            // Kinseam stroke shading: the shaded strokes (their outlines again, after the quad)
            int shadeN;
            int[] shOff, shFan, shKind;
            byte[] shFlags;
            float[] shDepth, shTravel;
            Paint[] shPaint;
            AffineTransform[][] shMirror;
            int[] shInk, shInkN;    // glass kept as ink: its draws in ink (shInkN 0: an outline)
            int inkMaskAt, inkMaskN, inkTravelAt, inkTravelN;   // all the ink's draws for the mask and the pulse
            int[] trOff, trCount;   // the Travel pulse's strips, in travVerts (x, y, along)
            FloatBuffer travVerts;
            AlcGpuFx.ShadeFrame shade;
            /** effects only on my screen: the picture with them goes here, the one without into the canvas image (null: no) */
            BufferedImage screen;
        }
        private static final byte F_DRAW = 1, F_BAND = 2, F_EVENODD = 4, F_CONVEX = 8, F_GLASS = 16;
        /** Two vertex buffers, used in turn: the card reads one while the next frame fills the other */
        private final FloatBuffer[] vertsPool = {MemoryUtil.memAllocFloat(1 << 16), MemoryUtil.memAllocFloat(1 << 16)};
        private int vertsSlot;

        /** Step 1 of a frame (Swing thread): what to draw, the geometry, and the cached-base bookkeeping */
        Plan plan(AlcCanvas canvas, List<AlcShape> shapes, int w, int h,
                boolean transparentOut, float rs, AlcGpuFx.FxFrame fx, int crispFrom) {
            // with effects, the strokes are drawn on their own (see-through) layer first
            boolean transparent = transparentOut || fx != null;
            long t0 = System.nanoTime();
            int nAll = shapes.size();
            int n = Math.min(crispFrom, nAll);   // strokes past this are drawn after the effects
            Color bg = canvas.getBackgroundColor();

            // background image (drawn under every frame; it may change, so it is never cached)
            Image bgImage = null;
            Point bgAt = null;
            if (!transparentOut && canvas.isImageDisplayEnabled() && canvas.isImageSet()) {
                bgImage = canvas.getImage();
                bgAt = canvas.getImageLocation();
            }
            boolean cacheable = !side && (bgImage == null || fx != null);
            Image layerImage = fx != null ? null : bgImage;   // with effects the image goes under them, at the end

            // 1. how much of the cached base is still right
            int samples = samplesWanted <= 1 ? 0 : Math.min(samplesWanted, maxSamples);
            String key = w + "x" + h + "/" + samples + "/" + transparent + "/" + bg.getRGB() + "/" + canvas.smoothing + "/" + rs;
            if (!cacheable || !key.equals(baseKey)) {
                baseCount = 0;
                baseKey = key;
            }
            int m = 0;
            while (m < baseCount && m < n && shapes.get(m) == baseShapes[m] && shapes.get(m).changes == baseChanges[m]) {
                m++;
            }
            // 2. which strokes above that have stopped changing
            for (int i = m; i < n; i++) {
                AlcShape s = shapes.get(i);
                Geo g = geo(s);
                if (g == null) {
                    g = new Geo();
                    g.changes = Integer.MIN_VALUE;
                    g.stChanges = s.changes;
                    geo(s, g);
                } else if (g.stChanges != s.changes) {
                    g.stChanges = s.changes;
                    g.stFrames = 0;
                } else if (g.stFrames < STABLE_FRAMES) {
                    g.stFrames++;
                }
            }
            int t = m;
            if (cacheable) {
                while (t < n && geo(shapes.get(t)).stFrames >= STABLE_FRAMES) {
                    t++;
                }
            }
            if (DEBUG) {
                System.out.println("GPUDBG n=" + n + " m=" + m + " t=" + t + " base=" + baseCount + " cacheable=" + cacheable + " key=" + key
                        + (n > 0 ? " st0=" + geo(shapes.get(Math.min(m, n - 1))).stFrames + " ch=" + shapes.get(Math.min(m, n - 1)).changes : ""));
            }
            boolean rebuild = m < baseCount || baseCount == 0;
            int from = rebuild ? 0 : baseCount;
            if (!cacheable || t == 0) {
                from = 0;
                t = 0;
            }
            // the base the card will hold once this frame is drawn
            if (t > 0) {
                if (baseShapes.length < t) {
                    baseShapes = new AlcShape[t + 256];
                    baseChanges = new int[t + 256];
                }
                for (int i = 0; i < t; i++) {
                    baseShapes[i] = shapes.get(i);
                    baseChanges[i] = shapes.get(i).changes;
                }
                for (int i = t; i < baseCount; i++) {
                    baseShapes[i] = null;
                }
                baseCount = t;
            } else {
                java.util.Arrays.fill(baseShapes, null);
                baseCount = 0;
            }

            // 3. geometry for the strokes drawn this frame, packed into one buffer, and what
            // the card needs of each shape (so it never reads a shape a brush is changing)
            int slot = vertsSlot;
            vertsSlot ^= 1;
            verts = vertsPool[slot];
            verts.clear();
            Geo[] frameGeo = new Geo[nAll];
            Plan p = new Plan();
            p.offs = new int[nAll];
            p.fan = new int[nAll];
            p.blend = new int[nAll];
            p.flags = new byte[nAll];
            p.paint = new Paint[nAll];
            p.mirror = new AffineTransform[nAll][];
            int at = 0;
            AlcInk[] inks = new AlcInk[nAll];
            int inked = 0;
            for (int i = from; i < nAll; i++) {
                inks[i] = shapes.get(i).isHidden() ? null : AlcGpuInk.inkOf(shapes.get(i));
                if (inks[i] != null) {
                    inked++;
                }
            }
            if (!side) {
                AlcGpuInk.inks = inked;
                AlcGpuInk.outlines = nAll - from - inked;
            }
            // shaded ink in the cached base: not drawn again, but its shading is
            int lit = 0;
            for (int i = 0; i < from; i++) {
                AlcShape s = shapes.get(i);
                if (s.isShaded() && !s.isHidden()) {
                    inks[i] = AlcGpuInk.inkOf(s);
                    lit += inks[i] != null ? 1 : 0;
                }
            }
            prepare(shapes, from, nAll, frameGeo, inks);
            int packed = 0;
            for (int i = from; i < nAll; i++) {
                packed += frameGeo[i] != null && frameGeo[i].pack != null && frameGeo[i].pack.n > 0 ? 1 : 0;
            }
            if (!side) {
                AlcGpuInk.packed = packed;
            }
            if (inked + lit + packed > 0) {
                p.ink = inkCard.begin(nAll);
            }
            for (int i = 0; i < from && lit > 0; i++) {   // (first, so what is under others stays under them)
                if (inks[i] != null) {
                    inkCard.add(p.ink, i, shapes.get(i), inks[i]);
                }
            }
            for (int i = from; i < nAll; i++) {
                Geo g = frameGeo[i];
                if (g != null && g.pack != null && g.pack.n > 0) {
                    inkCard.add(p.ink, i, shapes.get(i), g.pack);
                    p.blend[i] = shapes.get(i).blend;
                }
                if (inks[i] != null) {
                    AlcShape s = shapes.get(i);
                    inkCard.add(p.ink, i, s, inks[i]);
                    p.blend[i] = s.blend;
                    p.flags[i] = s.getShading() == AlcShape.SHADE_GLASS ? F_GLASS : 0;
                }
                p.offs[i] = at;
                if (g != null && g.count > 0) {
                    put(g.data, g.count * 2);
                    at += g.count;
                    if (g.fanCount > 0) {
                        AlcShape s = shapes.get(i);
                        p.flags[i] = (byte) (F_DRAW | (g.band ? F_BAND : 0) | (g.evenOdd ? F_EVENODD : 0) | (g.convex ? F_CONVEX : 0)
                                | (s.getShading() == AlcShape.SHADE_GLASS ? F_GLASS : 0));
                        p.fan[i] = g.fanCount;
                        p.blend[i] = s.blend;
                        p.paint[i] = s.getPaint();
                        AffineTransform[] mt = s.mirror;
                        if (mt != null) {
                            AffineTransform[] copy = new AffineTransform[mt.length];
                            for (int k = 0; k < mt.length; k++) {
                                copy[k] = new AffineTransform(mt[k]);
                            }
                            p.mirror[i] = copy;
                        }
                    }
                }
            }
            p.quadAt = at;
            put(QUAD, 12);
            at += 6;
            planShade(p, shapes, from, n, frameGeo, inks, at);
            if (p.ink != null) {
                inkCard.end(p.ink);
            }
            verts.flip();
            vertsPool[slot] = verts;   // (put may have grown it)
            p.verts = verts;
            p.w = w;
            p.h = h;
            p.n = n;
            p.nAll = nAll;
            p.from = from;
            p.t = t;
            p.rebuild = rebuild;
            p.transparentOut = transparentOut;
            p.transparent = transparent;
            p.smoothing = canvas.smoothing;
            p.bg = bg;
            p.bgImage = bgImage;
            p.bgAt = bgAt;
            p.layerImage = layerImage;
            p.rs = rs;
            p.fx = fx;
            tGeo = (tGeo * 7 + (System.nanoTime() - t0)) / 8;
            if (!side) {
                cachedShapes = baseCount;
            }
            return p;
        }

        /**
         * Step 2 of a frame (card thread): draw the plan and copy the picture into pixels.
         * @param direct copy straight into pixels now (else through the pixel buffers, one frame late)
         */
        boolean draw(Plan p, int[] pixels, boolean direct) {
            long t1 = System.nanoTime();
            int w = p.w, h = p.h, n = p.n, nAll = p.nAll, from = p.from, t = p.t, quadAt = p.quadAt;
            boolean transparent = p.transparent, transparentOut = p.transparentOut;
            Color bg = p.bg;
            float rs = p.rs;
            ensureTargets(w, h);
            frameTex.clear();
            glUseProgram(program);
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, vbo);
            glEnable(GL_STENCIL_TEST);
            lastMatrixValid = false;
            glBufferData(GL_ARRAY_BUFFER, p.verts, GL_STREAM_DRAW);
            if (p.ink != null && !inkCard.upload(p.ink)) {
                p.ink = null;
            }

            glViewport(0, 0, w, h);
            glUseProgram(program);
            glBindVertexArray(vao);
            glUniform2f(uSize, w, h);
            if (transparent) {
                glClearColor(0, 0, 0, 0);
            } else {
                glClearColor(bg.getRed() / 255f, bg.getGreen() / 255f, bg.getBlue() / 255f, 1f);
            }
            glClearStencil(0);
            glStencilMask(0xFF);
            glColorMask(true, true, true, true);
            glDisable(GL_DEPTH_TEST);
            glDisable(GL_CULL_FACE);
            glEnable(GL_BLEND);
            glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
            if (p.smoothing && fbSamples > 1) {
                glEnable(GL_MULTISAMPLE);
            } else {
                glDisable(GL_MULTISAMPLE);
            }

            if (t > 0) {
                // 4a. bring the base up to date, then start the frame from it
                glBindFramebuffer(GL_FRAMEBUFFER, baseFbo);
                if (p.rebuild) {
                    glClear(GL_COLOR_BUFFER_BIT | GL_STENCIL_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
                } else {
                    glClear(GL_STENCIL_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
                }
                drawRange(p, from, t);
                glBindFramebuffer(GL_READ_FRAMEBUFFER, baseFbo);
                glBindFramebuffer(GL_DRAW_FRAMEBUFFER, msFbo);
                glBlitFramebuffer(0, 0, w, h, 0, 0, w, h, GL_COLOR_BUFFER_BIT, GL_NEAREST);
                glBindFramebuffer(GL_FRAMEBUFFER, msFbo);
            } else {
                // 4b. no base: clear to the background
                glBindFramebuffer(GL_FRAMEBUFFER, msFbo);
                glClear(GL_COLOR_BUFFER_BIT | GL_STENCIL_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
                Image layerImage = p.layerImage;
                Point bgAt = p.bgAt;
                if (layerImage != null) {
                    Tex tx = texture(layerImage);
                    if (tx != null) {
                        glDisable(GL_STENCIL_TEST);
                        tmp.setToScale(rs, rs);
                        tmp.translate(bgAt.x, bgAt.y);
                        tmp.scale(tx.w, tx.h);
                        setMatrix(tmp);
                        glUniform1i(uMode, 2);
                        glUniform4f(uAnchor, 0, 0, 1, 1);
                        glUniform1i(uTexPremul, tx.premul ? 1 : 0);
                        glBindTexture(GL_TEXTURE_2D, tx.id);
                        glDrawArrays(GL_TRIANGLES, quadAt, 6);
                    }
                }
            }

            // 5. the strokes still changing, in order
            drawRange(p, t, n);

            // 5b. Kinseam stroke shading: Metal, Glass and Travel light the picture so far
            if (p.shadeN > 0) {
                shade(p, w, h, rs);
            }

            // 6. resolve the smoothing and copy into the canvas image
            long t2 = System.nanoTime();
            if (p.fx == null) {
                glBindFramebuffer(GL_READ_FRAMEBUFFER, msFbo);
                glBindFramebuffer(GL_DRAW_FRAMEBUFFER, outFbo);
                glBlitFramebuffer(0, 0, w, h, 0, 0, w, h, GL_COLOR_BUFFER_BIT, GL_NEAREST);
            } else if (p.screen != null) {
                // the strokes as they are go out; the effects start from the same layer
                glBindFramebuffer(GL_READ_FRAMEBUFFER, msFbo);
                glBindFramebuffer(GL_DRAW_FRAMEBUFFER, outFbo);
                glBlitFramebuffer(0, 0, w, h, 0, 0, w, h, GL_COLOR_BUFFER_BIT, GL_NEAREST);
                copyOut(w, h, pixels, direct);
                effects(p.fx, w, h, transparentOut, bg, p.bgImage, p.bgAt, rs, quadAt);
            } else {
                effects(p.fx, w, h, transparentOut, bg, p.bgImage, p.bgAt, rs, quadAt);
                if (n < nAll) {
                    crisp(p, n, nAll, w, h, rs, p.smoothing);
                }
            }
            if (p.screen != null) {
                glBindFramebuffer(GL_READ_FRAMEBUFFER, outFbo);
                glPixelStorei(GL_PACK_ALIGNMENT, 4);
                glReadPixels(0, 0, w, h, GL_BGRA, GL_UNSIGNED_INT_8_8_8_8_REV, pixelsOf(p.screen));
            } else {
                copyOut(w, h, pixels, direct);
            }
            glBindFramebuffer(GL_FRAMEBUFFER, 0);
            sweepTextures();
            if (side) {
                return true;
            }
            long t3 = System.nanoTime();
            tDraw = (tDraw * 7 + (t2 - t1)) / 8;
            tRead = (tRead * 7 + (t3 - t2)) / 8;
            planMs = tGeo / 1e6f;
            drawMs = tDraw / 1e6f;
            timing = String.format("%.1f ms shapes, %.1f ms drawing, %.1f ms copy back", tGeo / 1e6, tDraw / 1e6, tRead / 1e6);
            return true;
        }

        //------------------------------------------------------------
        // STROKE SHADING (Kinseam): Metal, Glass and Travel. The shaded strokes are drawn again
        // into a mask (R Metal, G Glass, B depth, A the Travel pulse) and the glass strokes'
        // own colour into a second picture; the mask is blurred narrow and wide, and one pass
        // relights the picture through it, straight into the frame.
        //------------------------------------------------------------
        private final FloatBuffer[] travPool = {MemoryUtil.memAllocFloat(1 << 12), MemoryUtil.memAllocFloat(1 << 12)};
        private int travSlot;

        /** Plan step (Swing thread): the shaded strokes' outlines after the quad, and their Travel strips */
        private void planShade(Plan p, List<AlcShape> shapes, int from, int n, Geo[] frameGeo, AlcInk[] inks, int at) {
            int count = 0;
            for (int i = 0; i < n; i++) {
                if (shapes.get(i).isShaded()) {
                    count++;
                }
            }
            if (!side) {
                shadedShapes = count;
            }
            if (count == 0) {
                return;
            }
            AlcGpuShade.startClock();
            p.shade = AlcGpuFx.shadeFrame();
            p.shOff = new int[count];
            p.shFan = new int[count];
            p.shKind = new int[count];
            p.shFlags = new byte[count];
            p.shDepth = new float[count];
            p.shTravel = new float[count];
            p.shPaint = new Paint[count];
            p.shMirror = new AffineTransform[count][];
            p.trOff = new int[count];
            p.trCount = new int[count];
            p.shInk = new int[count];
            p.shInkN = new int[count];
            int[] inkAt = new int[count];   // the shape each one kept as ink is
            int slot = travSlot;
            travSlot ^= 1;
            FloatBuffer tv = travPool[slot];
            tv.clear();
            int tat = 0, k = 0;
            for (int i = 0; i < n && k < count; i++) {
                AlcShape s = shapes.get(i);
                if (!s.isShaded() || s.isHidden()) {
                    continue;
                }
                if (inks[i] != null) {
                    if (p.ink.count[i] == 0) {
                        continue;
                    }
                    inkAt[k] = i;
                    p.shInkN[k] = p.ink.count[i];
                    p.shKind[k] = s.getShading();
                    p.shDepth[k] = s.getShadeDepth();
                    p.shTravel[k] = s.getTravel();
                    k++;
                    continue;
                }
                if (!s.hasPath()) {
                    continue;
                }
                Geo g = i >= from ? frameGeo[i] : geo(s);
                if (g == null || g.fanCount == 0 || g.data == null) {
                    continue;
                }
                p.shOff[k] = at;
                put(g.data, g.count * 2);
                at += g.count;
                p.shFlags[k] = (byte) (F_DRAW | (g.band ? F_BAND : 0) | (g.evenOdd ? F_EVENODD : 0) | (g.convex ? F_CONVEX : 0));
                p.shFan[k] = g.fanCount;
                p.shKind[k] = s.getShading();
                p.shDepth[k] = s.getShadeDepth();
                p.shTravel[k] = s.getTravel();
                p.shPaint[k] = s.getPaint();
                AffineTransform[] mt = s.mirror;
                if (mt != null) {
                    AffineTransform[] copy = new AffineTransform[mt.length];
                    for (int j = 0; j < mt.length; j++) {
                        copy[j] = new AffineTransform(mt[j]);
                    }
                    p.shMirror[k] = copy;
                }
                if (s.getTravel() > 0) {
                    java.awt.geom.GeneralPath dp = s.drawPath();
                    if (g.trav == null || g.travChanges != s.changes || g.travPath != dp) {
                        g.trav = AlcGpuShade.travelTriangles(dp, s.style == STYLE_STROKE, s.drawWidth(), FLATNESS);
                        g.travChanges = s.changes;
                        g.travPath = dp;
                    }
                    if (tv.remaining() < g.trav.length) {
                        tv = MemoryUtil.memRealloc(tv, Math.max(tv.capacity() * 2, tv.position() + g.trav.length + 1024));
                    }
                    tv.put(g.trav);
                    p.trOff[k] = tat;
                    p.trCount[k] = g.trav.length / 3;
                    tat += p.trCount[k];
                }
                k++;
            }
            if (p.ink != null) {
                p.inkMaskAt = AlcGpuInk.next(p.ink);
                for (int j = 0; j < k; j++) {
                    p.inkMaskN += p.shInkN[j] > 0 && p.shKind[j] != AlcShape.SHADE_FLAT ? inkCard.again(p.ink, inkAt[j]) : 0;
                }
                p.inkTravelAt = AlcGpuInk.next(p.ink);
                for (int j = 0; j < k; j++) {
                    p.inkTravelN += p.shInkN[j] > 0 && p.shTravel[j] > 0 ? inkCard.again(p.ink, inkAt[j]) : 0;
                }
                for (int j = 0; j < k; j++) {
                    p.shInk[j] = AlcGpuInk.next(p.ink);
                    if (p.shInkN[j] > 0 && p.shKind[j] == AlcShape.SHADE_GLASS) {
                        inkCard.again(p.ink, inkAt[j]);
                    }
                }
            }
            tv.flip();
            travPool[slot] = tv;
            p.travVerts = tv;
            p.shadeN = k;
        }

        private int shW, shH, shStencil;
        private int[] shSrc, shMask, shGlass, shSeedA, shSeedB, shHeight, shHeightS, shMid;
        private int progShBlur, shBlurDir, progShade, progTravel, trVao, trVbo, progSeed, progJump, progHeight;
        private int sdSize, sdLight, sdShine, sdBend, sdRipple, sdTime, sdFilm, sdSwirl, sdSwirlTime, jStep, hScale;
        private int trM, trSize, trPhase, trWidth, trAmount;

        private void ensureShade(int w, int h) {
            if (progShade == 0) {
                progShBlur = program(FX_VS, FX_BLUR);
                glUseProgram(progShBlur);
                glUniform1i(glGetUniformLocation(progShBlur, "uSrc"), 0);
                shBlurDir = glGetUniformLocation(progShBlur, "uDir");
                progShade = program(FX_VS, AlcGpuShade.COMPOSE_FS);
                glUseProgram(progShade);
                String[] tex = {"uSrc", "uMask", "uHeight", "uGlass"};
                for (int i = 0; i < tex.length; i++) {
                    glUniform1i(glGetUniformLocation(progShade, tex[i]), i);
                }
                sdSize = glGetUniformLocation(progShade, "uSize");
                sdLight = glGetUniformLocation(progShade, "uLight");
                sdShine = glGetUniformLocation(progShade, "uShine");
                sdBend = glGetUniformLocation(progShade, "uBend");
                sdRipple = glGetUniformLocation(progShade, "uRipple");
                sdTime = glGetUniformLocation(progShade, "uTime");
                sdFilm = glGetUniformLocation(progShade, "uFilm");
                sdSwirl = glGetUniformLocation(progShade, "uSwirl");
                sdSwirlTime = glGetUniformLocation(progShade, "uSwirlTime");
                progSeed = program(FX_VS, AlcGpuShade.SEED_FS);
                glUseProgram(progSeed);
                glUniform1i(glGetUniformLocation(progSeed, "uMask"), 0);
                progJump = program(FX_VS, AlcGpuShade.JUMP_FS);
                glUseProgram(progJump);
                glUniform1i(glGetUniformLocation(progJump, "uSeed"), 0);
                jStep = glGetUniformLocation(progJump, "uStep");
                progHeight = program(FX_VS, AlcGpuShade.HEIGHT_FS);
                glUseProgram(progHeight);
                glUniform1i(glGetUniformLocation(progHeight, "uMask"), 0);
                glUniform1i(glGetUniformLocation(progHeight, "uSeed"), 1);
                hScale = glGetUniformLocation(progHeight, "uScale");
                progTravel = program(AlcGpuShade.TRAVEL_VS, AlcGpuShade.TRAVEL_FS);
                glUseProgram(progTravel);
                trM = glGetUniformLocation(progTravel, "uM");
                trSize = glGetUniformLocation(progTravel, "uSize");
                trPhase = glGetUniformLocation(progTravel, "uPhase");
                trWidth = glGetUniformLocation(progTravel, "uWidth");
                trAmount = glGetUniformLocation(progTravel, "uAmount");
                trVao = glGenVertexArrays();
                trVbo = glGenBuffers();
                glBindVertexArray(trVao);
                glBindBuffer(GL_ARRAY_BUFFER, trVbo);
                glEnableVertexAttribArray(0);
                glVertexAttribPointer(0, 2, GL_FLOAT, false, 12, 0L);
                glEnableVertexAttribArray(1);
                glVertexAttribPointer(1, 1, GL_FLOAT, false, 12, 8L);
            }
            if (w == shW && h == shH && shSrc != null) {
                return;
            }
            for (int[] t : new int[][]{shSrc, shMask, shGlass, shSeedA, shSeedB, shHeight, shHeightS, shMid}) {
                free(t);
            }
            if (shStencil != 0) {
                glDeleteRenderbuffers(shStencil);
            }
            shSrc = target(w, h, GL_RGBA8);
            shMask = target(w, h, GL_RGBA16F);
            shGlass = target(w, h, GL_RGBA8);
            shSeedA = target(w, h, GL_RGBA32F);   // (positions: half floats aren't exact past 2048)
            shSeedB = target(w, h, GL_RGBA32F);
            shHeight = target(w, h, GL_RGBA16F);
            shHeightS = target(w, h, GL_RGBA16F);
            shMid = target(w, h, GL_RGBA16F);
            shStencil = glGenRenderbuffers();
            glBindRenderbuffer(GL_RENDERBUFFER, shStencil);
            glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH24_STENCIL8, w, h);
            for (int[] t : new int[][]{shMask, shGlass}) {
                glBindFramebuffer(GL_FRAMEBUFFER, t[1]);
                glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_STENCIL_ATTACHMENT, GL_RENDERBUFFER, shStencil);
                if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
                    throw new IllegalStateException("shading surface not supported by this card");
                }
            }
            shW = w;
            shH = h;
        }

        private void shBlur(int srcTex, int[] dst, float spread) {
            glUseProgram(progShBlur);
            glActiveTexture(GL_TEXTURE0);
            glBindFramebuffer(GL_FRAMEBUFFER, shMid[1]);
            glViewport(0, 0, shMid[2], shMid[3]);
            glBindTexture(GL_TEXTURE_2D, srcTex);
            glUniform2f(shBlurDir, spread / shMid[2], 0);
            glDrawArrays(GL_TRIANGLES, 0, 3);
            glBindFramebuffer(GL_FRAMEBUFFER, dst[1]);
            glViewport(0, 0, dst[2], dst[3]);
            glBindTexture(GL_TEXTURE_2D, shMid[0]);
            glUniform2f(shBlurDir, 0, spread / dst[3]);
            glDrawArrays(GL_TRIANGLES, 0, 3);
        }

        /** Draw shaded stroke k (and its mirror copies) with the main program's current colour */
        private void shGeo(Plan p, int k, float rs) {
            AffineTransform t = AffineTransform.getScaleInstance(rs, rs);
            drawGeo(p.shFlags[k], p.shFan[k], p.shOff[k], t);
            if (p.shMirror[k] != null) {
                for (AffineTransform mt : p.shMirror[k]) {
                    AffineTransform m = AffineTransform.getScaleInstance(rs, rs);
                    m.concatenate(mt);
                    drawGeo(p.shFlags[k], p.shFan[k], p.shOff[k], m);
                }
            }
        }

        /** Some of the ink's draws for a shading pass; the main program is back in place after */
        private void shInk(Plan p, int pass, int first, int n, int w, int h, float rs) {
            if (p.ink != null && n > 0) {
                inkCard.draw(p.ink, pass, first, n, rs, w, h, p.shade.travelPhase, p.shade.travelWidth);
                glUseProgram(program);
                glBindVertexArray(vao);
                glBindBuffer(GL_ARRAY_BUFFER, vbo);
                lastMatrixValid = false;
            }
        }

        private void travelMatrix(AffineTransform t) {
            float[] m = {(float) t.getScaleX(), (float) t.getShearY(), 0, (float) t.getShearX(), (float) t.getScaleY(), 0,
                (float) t.getTranslateX(), (float) t.getTranslateY(), 1};
            glUniformMatrix3fv(trM, false, m);
        }

        // the card's clock for the shading: 5 stamps a frame, 3 frames in flight
        private int[][] shQ;
        private final boolean[] shQPending = new boolean[3];
        private int shSet;
        private boolean shTimerBroken, shSkip;

        private void shStamp(int i) {
            if (shTimerBroken) {
                return;
            }
            try {
                if (i == 0) {
                    if (shQ == null) {
                        shQ = new int[3][5];
                        for (int[] q : shQ) {
                            glGenQueries(q);
                        }
                    }
                    shSkip = false;
                    if (shQPending[shSet]) {
                        if (glGetQueryObjecti(shQ[shSet][4], GL_QUERY_RESULT_AVAILABLE) == 0) {
                            shSkip = true;
                            return;
                        }
                        long[] t = new long[5];
                        for (int k = 0; k < 5; k++) {
                            t[k] = glGetQueryObjecti64(shQ[shSet][k], GL_QUERY_RESULT);
                        }
                        AlcGpuShade.record(((t[1] - t[0]) + (t[4] - t[3])) / 1e6f, (t[2] - t[1]) / 1e6f, (t[3] - t[2]) / 1e6f,
                                AlcGpuShade.lastCount());
                        shQPending[shSet] = false;
                    }
                }
                if (!shSkip) {
                    glQueryCounter(shQ[shSet][i], GL_TIMESTAMP);
                    if (i == 4) {
                        shQPending[shSet] = true;
                        shSet = (shSet + 1) % shQ.length;
                    }
                }
            } catch (Throwable t) {
                shTimerBroken = true;
                System.err.println("Kinseam: the card can't time the shading - " + t);
            }
        }

        /** Card step: light the frame drawn so far (in msFbo) through the shaded strokes */
        private void shade(Plan p, int w, int h, float rs) {
            AlcGpuFx.ShadeFrame sf = p.shade;
            ensureShade(w, h);
            shStamp(0);
            // the picture so far, to relight and to look through
            glBindFramebuffer(GL_READ_FRAMEBUFFER, msFbo);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, shSrc[1]);
            glBlitFramebuffer(0, 0, w, h, 0, 0, w, h, GL_COLOR_BUFFER_BIT, GL_NEAREST);
            // the mask: Metal, Glass and depth where shaded strokes are (alpha kept for Travel)
            glBindFramebuffer(GL_FRAMEBUFFER, shMask[1]);
            glViewport(0, 0, w, h);
            glClearColor(0, 0, 0, 0);
            glClear(GL_COLOR_BUFFER_BIT | GL_STENCIL_BUFFER_BIT);
            glUseProgram(program);
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, vbo);
            glUniform2f(uSize, w, h);
            glUniform1i(uMode, 0);
            glEnable(GL_STENCIL_TEST);
            glStencilMask(0xFF);
            glEnable(GL_BLEND);
            glBlendEquation(GL_MAX);
            glBlendFunc(GL_ONE, GL_ONE);
            writeAlpha = false;
            boolean anyGlass = false, anyTravel = false;
            for (int k = 0; k < p.shadeN; k++) {
                int kind = p.shKind[k];
                anyGlass |= kind == AlcShape.SHADE_GLASS;
                anyTravel |= p.shTravel[k] > 0;
                if (kind == AlcShape.SHADE_FLAT || p.shInkN[k] > 0) {
                    continue;
                }
                // R: 1 Metal, 2 Oil slick (where they overlap the higher wins); G: Glass; B: depth
                glUniform4f(uC1, kind == AlcShape.SHADE_METAL ? 1 : kind == AlcShape.SHADE_OIL ? 2 : 0,
                        kind == AlcShape.SHADE_GLASS ? 1 : 0, p.shDepth[k], 1);
                shGeo(p, k, rs);
            }
            glColorMask(true, true, true, false);
            shInk(p, AlcGpuInk.MASK, p.inkMaskAt, p.inkMaskN, w, h, rs);
            writeAlpha = true;
            glColorMask(true, true, true, true);
            shStamp(1);
            // the glass strokes' own colour: the tint they lay over what they bend
            glBlendEquation(GL_FUNC_ADD);
            glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
            glBindFramebuffer(GL_FRAMEBUFFER, shGlass[1]);
            glDepthMask(true);
            glClear(GL_COLOR_BUFFER_BIT | GL_STENCIL_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
            if (anyGlass) {
                int inkFrom = 0, inkN = 0;   // the run of ink waiting to be drawn
                for (int k = 0; k <= p.shadeN; k++) {
                    if (k < p.shadeN && p.shKind[k] != AlcShape.SHADE_GLASS) {
                        continue;
                    }
                    if (k < p.shadeN && p.shInkN[k] > 0) {
                        inkFrom = inkN == 0 ? p.shInk[k] : inkFrom;
                        inkN += p.shInkN[k];
                        continue;
                    }
                    shInk(p, AlcGpuInk.PICTURE, inkFrom, inkN, w, h, rs);
                    glColorMask(true, true, true, true);
                    inkN = 0;
                    if (k < p.shadeN && p.shKind[k] == AlcShape.SHADE_GLASS && setPaint(p.shPaint[k])) {
                        shGeo(p, k, rs);
                    }
                }
            }
            glDisable(GL_STENCIL_TEST);
            shStamp(2);
            // the Travel pulse, into the mask's alpha
            if (anyTravel) {
                glBindFramebuffer(GL_FRAMEBUFFER, shMask[1]);
                glColorMask(false, false, false, true);
                glBlendEquation(GL_MAX);
                glBlendFunc(GL_ONE, GL_ONE);
                shInk(p, AlcGpuInk.TRAVEL, p.inkTravelAt, p.inkTravelN, w, h, rs);
                glDisable(GL_STENCIL_TEST);
                glUseProgram(progTravel);
                glBindVertexArray(trVao);
                glBindBuffer(GL_ARRAY_BUFFER, trVbo);
                glBufferData(GL_ARRAY_BUFFER, p.travVerts, GL_STREAM_DRAW);
                glUniform2f(trSize, w, h);
                glUniform1f(trPhase, sf.travelPhase);
                glUniform1f(trWidth, sf.travelWidth);
                for (int k = 0; k < p.shadeN; k++) {
                    if (p.shTravel[k] <= 0 || p.trCount[k] == 0) {
                        continue;
                    }
                    glUniform1f(trAmount, p.shTravel[k]);
                    travelMatrix(AffineTransform.getScaleInstance(rs, rs));
                    glDrawArrays(GL_TRIANGLES, p.trOff[k], p.trCount[k]);
                    if (p.shMirror[k] != null) {
                        for (AffineTransform mt : p.shMirror[k]) {
                            AffineTransform m = AffineTransform.getScaleInstance(rs, rs);
                            m.concatenate(mt);
                            travelMatrix(m);
                            glDrawArrays(GL_TRIANGLES, p.trOff[k], p.trCount[k]);
                        }
                    }
                }
                glColorMask(true, true, true, true);
                glBlendEquation(GL_FUNC_ADD);
            }
            shStamp(3);
            // the bevel: each pixel's distance to its stroke's edge (jump flooding), then the height
            glDisable(GL_BLEND);
            float maxRim = 1;
            for (int k = 0; k < p.shadeN; k++) {
                if (p.shKind[k] != AlcShape.SHADE_FLAT) {
                    maxRim = Math.max(maxRim, (2 + 30 * p.shDepth[k]) * rs);
                }
            }
            glViewport(0, 0, w, h);
            glActiveTexture(GL_TEXTURE0);
            glUseProgram(progSeed);
            glBindFramebuffer(GL_FRAMEBUFFER, shSeedA[1]);
            glBindTexture(GL_TEXTURE_2D, shMask[0]);
            glDrawArrays(GL_TRIANGLES, 0, 3);
            glUseProgram(progJump);
            int[] from = shSeedA, to = shSeedB;
            int step = AlcGpuShade.firstStep(maxRim);
            boolean last = false;
            while (true) {
                glBindFramebuffer(GL_FRAMEBUFFER, to[1]);
                glBindTexture(GL_TEXTURE_2D, from[0]);
                glUniform1i(jStep, step);
                glDrawArrays(GL_TRIANGLES, 0, 3);
                int[] t = from;
                from = to;
                to = t;
                if (step > 1) {
                    step >>= 1;
                } else if (!last) {
                    last = true;   // one more pass at 1 mends the few misses of a single sweep
                } else {
                    break;
                }
            }
            glUseProgram(progHeight);
            glUniform1f(hScale, rs);
            glBindFramebuffer(GL_FRAMEBUFFER, shHeight[1]);
            glActiveTexture(GL_TEXTURE1);
            glBindTexture(GL_TEXTURE_2D, from[0]);
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, shMask[0]);
            glDrawArrays(GL_TRIANGLES, 0, 3);
            // a light blur rounds the crest of a thin stroke (where the nearest edge changes side)
            shBlur(shHeight[0], shHeightS, Math.max(0.5f, 0.8f * rs));
            // relight the picture, straight into the frame
            glBindFramebuffer(GL_FRAMEBUFFER, msFbo);
            glViewport(0, 0, w, h);
            glUseProgram(progShade);
            int[] tex = {shSrc[0], shMask[0], shHeightS[0], shGlass[0]};
            for (int i = 0; i < tex.length; i++) {
                glActiveTexture(GL_TEXTURE0 + i);
                glBindTexture(GL_TEXTURE_2D, tex[i]);
            }
            glUniform2f(sdSize, w, h);
            glUniform2f(sdLight, sf.lightX, sf.lightY);
            glUniform1f(sdShine, sf.shine);
            glUniform1f(sdBend, sf.bend * rs);
            glUniform1f(sdRipple, sf.ripple);
            glUniform1f(sdTime, sf.timeSec);
            glUniform1f(sdFilm, sf.film);
            glUniform1f(sdSwirl, sf.swirl);
            glUniform1f(sdSwirlTime, sf.swirlTime);
            glDrawArrays(GL_TRIANGLES, 0, 3);
            glActiveTexture(GL_TEXTURE0);
            shStamp(4);
            // back to the frame as the rest of the draw expects it
            glEnable(GL_BLEND);
            glBlendEquation(GL_FUNC_ADD);
            glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
            glUseProgram(program);
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, vbo);
            glUniform2f(uSize, w, h);
            AlcGpuShade.ran(p.shadeN);
        }

        //------------------------------------------------------------
        // EFFECTS: feedback, glow and blur on the stroke layer, then over the background
        //------------------------------------------------------------
        private static final String FX_VS = "#version 330 core\n"
                + "out vec2 uv;\n"
                + "void main() {\n"
                + "  vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));\n"
                + "  uv = p;\n"
                + "  gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);\n"
                + "}\n";
        private static final String FX_FEEDBACK = "#version 330 core\n"
                + "in vec2 uv; out vec4 o;\n"
                + "uniform sampler2D uLayer; uniform sampler2D uPrev;\n"
                + "uniform float uKeep; uniform mat3 uT; uniform vec2 uSize; uniform float uHue;\n"
                + "vec3 hueTurn(vec3 c, float a) {\n"
                + "  const mat3 toYIQ = mat3(0.299, 0.596, 0.211, 0.587, -0.274, -0.523, 0.114, -0.322, 0.312);\n"
                + "  const mat3 toRGB = mat3(1.0, 1.0, 1.0, 0.956, -0.272, -1.106, 0.621, -0.647, 1.703);\n"
                + "  vec3 y = toYIQ * c; float cs = cos(a), sn = sin(a);\n"
                + "  y = vec3(y.x, y.y * cs - y.z * sn, y.y * sn + y.z * cs);\n"
                + "  return max(toRGB * y, vec3(0.0));\n"
                + "}\n"
                + "void main() {\n"
                + "  vec4 l = texture(uLayer, uv);\n"
                + "  vec2 pu = (uT * vec3(uv * uSize, 1.0)).xy / uSize;\n"
                + "  vec4 p = vec4(0.0);\n"
                + "  if (pu.x >= 0.0 && pu.y >= 0.0 && pu.x <= 1.0 && pu.y <= 1.0) p = texture(uPrev, pu);\n"
                + "  p.rgb = min(hueTurn(p.rgb, uHue), vec3(p.a));\n"
                + "  p *= uKeep;\n"
                + "  o = l + p * (1.0 - l.a);\n"
                + "}\n";
        private static final String FX_BLUR = "#version 330 core\n"
                + "in vec2 uv; out vec4 o;\n"
                + "uniform sampler2D uSrc; uniform vec2 uDir;\n"
                + "void main() {\n"
                + "  vec4 c = texture(uSrc, uv) * 0.2270;\n"
                + "  c += (texture(uSrc, uv + uDir) + texture(uSrc, uv - uDir)) * 0.1945;\n"
                + "  c += (texture(uSrc, uv + uDir * 2.0) + texture(uSrc, uv - uDir * 2.0)) * 0.1216;\n"
                + "  c += (texture(uSrc, uv + uDir * 3.0) + texture(uSrc, uv - uDir * 3.0)) * 0.0540;\n"
                + "  c += (texture(uSrc, uv + uDir * 4.0) + texture(uSrc, uv - uDir * 4.0)) * 0.0162;\n"
                + "  o = c;\n"
                + "}\n";
        private static final String FX_COMPOSE = "#version 330 core\n"
                + "in vec2 uv; out vec4 o;\n"
                + "uniform sampler2D uAcc; uniform sampler2D uSoft; uniform sampler2D uGlowT;\n"
                + "uniform float uBlur; uniform float uGlow;\n"
                + "void main() {\n"
                + "  vec4 a = mix(texture(uAcc, uv), texture(uSoft, uv), uBlur);\n"
                + "  vec4 g = texture(uGlowT, uv) * uGlow;\n"
                + "  vec3 rgb = a.rgb + g.rgb;\n"
                + "  float al = clamp(a.a + max(g.r, max(g.g, g.b)), 0.0, 1.0);\n"
                + "  o = vec4(min(rgb, vec3(al)), al);\n"
                + "}\n";

        private static final String FX_POST = "#version 330 core\n"
                + "in vec2 uv; out vec4 o;\n"
                + "uniform sampler2D uSrc; uniform vec2 uSize;\n"
                + "uniform float uSeg, uKAng, uSplit, uSplitAng, uPix, uEdge, uFlash;\n"
                + "vec4 base(vec2 p) {\n"   // p in pixels: pixelate, then the RGB split
                + "  if (uPix > 1.0) p = (floor(p / uPix) + 0.5) * uPix;\n"
                + "  vec2 q = p / uSize;\n"
                + "  if (q.x < 0.0 || q.y < 0.0 || q.x > 1.0 || q.y > 1.0) return vec4(0.0);\n"
                + "  if (uSplit > 0.0) {\n"
                + "    vec2 off = vec2(cos(uSplitAng), sin(uSplitAng)) * uSplit / uSize;\n"
                + "    vec4 r = texture(uSrc, q + off), g = texture(uSrc, q), b = texture(uSrc, q - off);\n"
                + "    return vec4(r.r, g.g, b.b, max(r.a, max(g.a, b.a)));\n"
                + "  }\n"
                + "  return texture(uSrc, q);\n"
                + "}\n"
                + "vec4 look(vec2 p) {\n"   // the kaleidoscope: every stroke in every slice, mirrored
                + "  if (uSeg < 2.0) return base(p);\n"
                + "  vec2 c = uSize * 0.5; vec2 d = p - c; float r = length(d);\n"
                + "  float a = atan(d.y, d.x) - uKAng; float seg = 6.2831853 / uSeg;\n"
                + "  vec4 acc = vec4(0.0);\n"
                + "  for (int k = 0; k < 16; k++) {\n"
                + "    if (float(k) >= uSeg) break;\n"
                + "    float t = a + float(k) * seg;\n"
                + "    acc = max(acc, base(c + r * vec2(cos(t + uKAng), sin(t + uKAng))));\n"
                + "    float m = -a + float(k) * seg;\n"
                + "    acc = max(acc, base(c + r * vec2(cos(m + uKAng), sin(m + uKAng))));\n"
                + "  }\n"
                + "  return acc;\n"
                + "}\n"
                + "void main() {\n"
                + "  vec2 p = uv * uSize;\n"
                + "  vec4 c = look(p);\n"
                + "  if (uEdge > 0.0) {\n"
                + "    vec4 l = look(p - vec2(1.5, 0.0)), r = look(p + vec2(1.5, 0.0));\n"
                + "    vec4 d = look(p - vec2(0.0, 1.5)), u = look(p + vec2(0.0, 1.5));\n"
                + "    float e = clamp(length(vec2(r.a - l.a, u.a - d.a)) * uEdge, 0.0, 1.0);\n"
                + "    vec4 n = max(max(l, r), max(u, d));\n"
                + "    vec3 tint = n.a > 0.001 ? n.rgb / n.a : vec3(1.0);\n"
                + "    c.rgb += mix(tint, vec3(1.0), 0.35) * e;\n"
                + "    c.a = max(c.a, e);\n"
                + "  }\n"
                + "  c.rgb += vec3(uFlash); c.a = max(c.a, uFlash);\n"
                + "  c.a = clamp(c.a, 0.0, 1.0);\n"
                + "  o = vec4(min(c.rgb, vec3(c.a)), c.a);\n"
                + "}\n";

        private int progPost, postSize, postSeg, postKAng, postSplit, postSplitAng, postPix, postEdge, postFlash;
        private int[] postT;
        private int progFeedback, progBlur, progCompose;
        private int fbKeep, fbT, fbSize, fbHue, blurDir, compBlur, compGlow;
        private int fxW, fxH;
        // texture + framebuffer pairs
        private int[] layerT, accA, accB, q1, q2, b1, b2;
        private boolean accValid;
        private boolean accFlip;

        static int program(String vs, String fs) {
            int v = shader(GL_VERTEX_SHADER, vs), f = shader(GL_FRAGMENT_SHADER, fs);
            int p = glCreateProgram();
            glAttachShader(p, v);
            glAttachShader(p, f);
            glLinkProgram(p);
            if (glGetProgrami(p, GL_LINK_STATUS) == GL_FALSE) {
                throw new IllegalStateException("effects shader: " + glGetProgramInfoLog(p));
            }
            glDeleteShader(v);
            glDeleteShader(f);
            return p;
        }

        private static int[] target(int w, int h, int format) {
            int tex = glGenTextures();
            glBindTexture(GL_TEXTURE_2D, tex);
            glTexImage2D(GL_TEXTURE_2D, 0, format, w, h, 0, GL_RGBA, format == GL_RGBA8 ? GL_UNSIGNED_BYTE : GL_FLOAT, (java.nio.ByteBuffer) null);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            int fb = glGenFramebuffers();
            glBindFramebuffer(GL_FRAMEBUFFER, fb);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, tex, 0);
            if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
                throw new IllegalStateException("effects surface not supported by this card");
            }
            glClearColor(0, 0, 0, 0);
            glClear(GL_COLOR_BUFFER_BIT);
            return new int[]{tex, fb, w, h};
        }

        private static void free(int[] t) {
            if (t != null) {
                glDeleteTextures(t[0]);
                glDeleteFramebuffers(t[1]);
            }
        }

        private void ensureFx(int w, int h) {
            if (progFeedback == 0) {
                progFeedback = program(FX_VS, FX_FEEDBACK);
                progBlur = program(FX_VS, FX_BLUR);
                progCompose = program(FX_VS, FX_COMPOSE);
                glUseProgram(progFeedback);
                glUniform1i(glGetUniformLocation(progFeedback, "uLayer"), 0);
                glUniform1i(glGetUniformLocation(progFeedback, "uPrev"), 1);
                fbKeep = glGetUniformLocation(progFeedback, "uKeep");
                fbT = glGetUniformLocation(progFeedback, "uT");
                fbSize = glGetUniformLocation(progFeedback, "uSize");
                fbHue = glGetUniformLocation(progFeedback, "uHue");
                glUseProgram(progBlur);
                glUniform1i(glGetUniformLocation(progBlur, "uSrc"), 0);
                blurDir = glGetUniformLocation(progBlur, "uDir");
                glUseProgram(progCompose);
                glUniform1i(glGetUniformLocation(progCompose, "uAcc"), 0);
                glUniform1i(glGetUniformLocation(progCompose, "uSoft"), 1);
                glUniform1i(glGetUniformLocation(progCompose, "uGlowT"), 2);
                compBlur = glGetUniformLocation(progCompose, "uBlur");
                compGlow = glGetUniformLocation(progCompose, "uGlow");
                progPost = program(FX_VS, FX_POST);
                glUseProgram(progPost);
                glUniform1i(glGetUniformLocation(progPost, "uSrc"), 0);
                postSize = glGetUniformLocation(progPost, "uSize");
                postSeg = glGetUniformLocation(progPost, "uSeg");
                postKAng = glGetUniformLocation(progPost, "uKAng");
                postSplit = glGetUniformLocation(progPost, "uSplit");
                postSplitAng = glGetUniformLocation(progPost, "uSplitAng");
                postPix = glGetUniformLocation(progPost, "uPix");
                postEdge = glGetUniformLocation(progPost, "uEdge");
                postFlash = glGetUniformLocation(progPost, "uFlash");
            }
            if (w == fxW && h == fxH && layerT != null) {
                return;
            }
            for (int[] t : new int[][]{layerT, accA, accB, q1, q2, b1, b2, postT}) {
                free(t);
            }
            layerT = target(w, h, GL_RGBA8);
            accA = target(w, h, GL_RGBA16F);
            accB = target(w, h, GL_RGBA16F);
            int qw = Math.max(1, w / 4), qh = Math.max(1, h / 4);
            q1 = target(qw, qh, GL_RGBA16F);
            q2 = target(qw, qh, GL_RGBA16F);
            int hw = Math.max(1, w / 2), hh = Math.max(1, h / 2);
            b1 = target(hw, hh, GL_RGBA16F);
            b2 = target(hw, hh, GL_RGBA16F);
            postT = target(w, h, GL_RGBA16F);
            fxW = w;
            fxH = h;
            accValid = false;
        }

        /** Two blur passes (across, then down) from a texture into dst (via mid), spread in dst pixels */
        private void blur2(int srcTex, int[] mid, int[] dst, float spread) {
            glUseProgram(progBlur);
            glActiveTexture(GL_TEXTURE0);
            glBindFramebuffer(GL_FRAMEBUFFER, mid[1]);
            glViewport(0, 0, mid[2], mid[3]);
            glBindTexture(GL_TEXTURE_2D, srcTex);
            glUniform2f(blurDir, spread / mid[2], 0);
            glDrawArrays(GL_TRIANGLES, 0, 3);
            glBindFramebuffer(GL_FRAMEBUFFER, dst[1]);
            glViewport(0, 0, dst[2], dst[3]);
            glBindTexture(GL_TEXTURE_2D, mid[0]);
            glUniform2f(blurDir, 0, spread / dst[3]);
            glDrawArrays(GL_TRIANGLES, 0, 3);
        }

        /** Strokes of brushes that skip the effects: drawn on their own, then laid on top, sharp */
        private void crisp(Plan p, int from, int to, int w, int h, float rs, boolean smooth) {
            glBindFramebuffer(GL_FRAMEBUFFER, msFbo);
            glViewport(0, 0, w, h);
            glUseProgram(program);
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, vbo);
            glUniform2f(uSize, w, h);
            glClearColor(0, 0, 0, 0);
            glClearStencil(0);
            glStencilMask(0xFF);
            glColorMask(true, true, true, true);
            glClear(GL_COLOR_BUFFER_BIT | GL_STENCIL_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
            glEnable(GL_BLEND);
            glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
            if (smooth && fbSamples > 1) {
                glEnable(GL_MULTISAMPLE);
            }
            drawRange(p, from, to);
            glBindFramebuffer(GL_READ_FRAMEBUFFER, msFbo);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, layerT[1]);
            glBlitFramebuffer(0, 0, w, h, 0, 0, w, h, GL_COLOR_BUFFER_BIT, GL_NEAREST);
            glBindFramebuffer(GL_FRAMEBUFFER, outFbo);
            glDisable(GL_STENCIL_TEST);
            glEnable(GL_BLEND);
            glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
            glUseProgram(progCompose);
            glActiveTexture(GL_TEXTURE2);
            glBindTexture(GL_TEXTURE_2D, q2[0]);
            glActiveTexture(GL_TEXTURE1);
            glBindTexture(GL_TEXTURE_2D, layerT[0]);
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, layerT[0]);
            glUniform1f(compBlur, 0);
            glUniform1f(compGlow, 0);
            glDrawArrays(GL_TRIANGLES, 0, 3);
            glUseProgram(program);
            // the base layer the strokes below were cached in is untouched; the stencil is clear again
        }

        private void effects(AlcGpuFx.FxFrame fx, int w, int h, boolean transparentOut, Color bg, Image bgImage, Point bgAt,
                float rs, int quadAt) {
            ensureFx(w, h);
            fxStamp(0);
            glDisable(GL_STENCIL_TEST);
            glDisable(GL_BLEND);
            // 1. the stroke layer out of the smoothing
            glBindFramebuffer(GL_READ_FRAMEBUFFER, msFbo);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, layerT[1]);
            glBlitFramebuffer(0, 0, w, h, 0, 0, w, h, GL_COLOR_BUFFER_BIT, GL_NEAREST);
            // 2. feedback: the layer over the last picture, moved, recoloured and faded
            int accTex = layerT[0];
            if (fx.trails) {
                int[] prev = accFlip ? accA : accB, next = accFlip ? accB : accA;
                if (!accValid) {
                    glBindFramebuffer(GL_FRAMEBUFFER, prev[1]);
                    glClearColor(0, 0, 0, 0);
                    glClear(GL_COLOR_BUFFER_BIT);
                }
                glUseProgram(progFeedback);
                glBindFramebuffer(GL_FRAMEBUFFER, next[1]);
                glViewport(0, 0, w, h);
                glActiveTexture(GL_TEXTURE1);
                glBindTexture(GL_TEXTURE_2D, prev[0]);
                glActiveTexture(GL_TEXTURE0);
                glBindTexture(GL_TEXTURE_2D, layerT[0]);
                // where each pixel of the new picture was in the last one
                AffineTransform fwd = new AffineTransform();
                fwd.translate(w / 2.0 + fx.dx * rs, h / 2.0 + fx.dy * rs);
                fwd.rotate(fx.spin);
                fwd.scale(fx.zoom, fx.zoom);
                fwd.translate(-w / 2.0, -h / 2.0);
                AffineTransform inv;
                try {
                    inv = fwd.createInverse();
                } catch (java.awt.geom.NoninvertibleTransformException e) {
                    inv = new AffineTransform();
                }
                float[] m = {(float) inv.getScaleX(), (float) inv.getShearY(), 0, (float) inv.getShearX(), (float) inv.getScaleY(), 0,
                    (float) inv.getTranslateX(), (float) inv.getTranslateY(), 1};
                glUniformMatrix3fv(fbT, false, m);
                glUniform2f(fbSize, w, h);
                glUniform1f(fbKeep, fx.keep);
                glUniform1f(fbHue, fx.hue);
                glDrawArrays(GL_TRIANGLES, 0, 3);
                accTex = next[0];
                accFlip = !accFlip;
                accValid = true;
            } else {
                accValid = false;
            }
            fxStamp(1);
            // 3. glow (quarter size) and blur (half size)
            int glowTex = q2[0], softTex = b2[0];
            if (fx.glow > 0) {
                blur2(accTex, q1, q2, fx.glowSpread);
                blur2(q2[0], q1, q2, fx.glowSpread);
            } else {
                glBindFramebuffer(GL_FRAMEBUFFER, q2[1]);
                glClearColor(0, 0, 0, 0);
                glClear(GL_COLOR_BUFFER_BIT);
            }
            fxStamp(2);
            if (fx.blur > 0) {
                blur2(accTex, b1, b2, 1.5f);
                blur2(b2[0], b1, b2, 1.5f);
            } else {
                softTex = accTex;
            }
            fxStamp(3);
            // 4. background, then the layer with its glow on top
            glBindFramebuffer(GL_FRAMEBUFFER, outFbo);
            glViewport(0, 0, w, h);
            if (transparentOut) {
                glClearColor(0, 0, 0, 0);
            } else {
                glClearColor(bg.getRed() / 255f, bg.getGreen() / 255f, bg.getBlue() / 255f, 1f);
            }
            glClear(GL_COLOR_BUFFER_BIT);
            glEnable(GL_BLEND);
            glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
            if (bgImage != null) {
                Tex tx = texture(bgImage);
                if (tx != null) {
                    glUseProgram(program);
                    glUniform2f(uSize, w, h);
                    tmp.setToScale(rs, rs);
                    tmp.translate(bgAt.x, bgAt.y);
                    tmp.scale(tx.w, tx.h);
                    setMatrix(tmp);
                    glUniform1i(uMode, 2);
                    glUniform4f(uAnchor, 0, 0, 1, 1);
                    glUniform1i(uTexPremul, tx.premul ? 1 : 0);
                    glActiveTexture(GL_TEXTURE0);
                    glBindTexture(GL_TEXTURE_2D, tx.id);
                    glDrawArrays(GL_TRIANGLES, quadAt, 6);
                }
            }
            boolean post = fx.post();
            if (post) {
                // the layer with its glow, then reshaped and recoloured on its way over the background
                glBindFramebuffer(GL_FRAMEBUFFER, postT[1]);
                glDisable(GL_BLEND);
            }
            glUseProgram(progCompose);
            glActiveTexture(GL_TEXTURE2);
            glBindTexture(GL_TEXTURE_2D, glowTex);
            glActiveTexture(GL_TEXTURE1);
            glBindTexture(GL_TEXTURE_2D, softTex);
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, accTex);
            glUniform1f(compBlur, fx.blur);
            glUniform1f(compGlow, fx.glow);
            glDrawArrays(GL_TRIANGLES, 0, 3);
            fxStamp(4);
            if (post) {
                glBindFramebuffer(GL_FRAMEBUFFER, outFbo);
                glEnable(GL_BLEND);
                glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
                glUseProgram(progPost);
                glBindTexture(GL_TEXTURE_2D, postT[0]);
                glUniform2f(postSize, w, h);
                glUniform1f(postSeg, fx.segments);
                glUniform1f(postKAng, fx.kAngle);
                glUniform1f(postSplit, fx.split * rs);
                glUniform1f(postSplitAng, fx.splitAngle);
                glUniform1f(postPix, fx.pixel * rs);
                glUniform1f(postEdge, fx.edges);
                glUniform1f(postFlash, fx.flash);
                glDrawArrays(GL_TRIANGLES, 0, 3);
            }
            fxStamp(5);
            fxTimed(new boolean[]{fx.trails, fx.glow > 0, fx.blur > 0, true, post});
            glUseProgram(program);
        }

        //------------------------------------------------------------
        // Kinseam: what the effects cost, timed by the card (AlcFxCost). Timestamps go into
        // one of three sets of queries; a set is read only once the card has its answers
        // (a few frames later), so the frame never waits for them.
        //------------------------------------------------------------
        private int[][] fxQ;
        private boolean[][] fxRan;
        private int fxSet;
        private boolean fxBroken;

        private void fxStamp(int i) {
            if (fxBroken) {
                return;
            }
            try {
                if (fxQ == null) {
                    fxQ = new int[3][6];
                    fxRan = new boolean[3][];
                    for (int[] q : fxQ) {
                        glGenQueries(q);
                    }
                }
                if (i == 0 && fxRan[fxSet] != null) {
                    // this set is still waiting for its answers: read them, or skip timing this frame
                    if (glGetQueryObjecti(fxQ[fxSet][5], GL_QUERY_RESULT_AVAILABLE) == 0) {
                        fxSkip = true;
                        return;
                    }
                    long[] t = new long[6];
                    for (int k = 0; k < 6; k++) {
                        t[k] = glGetQueryObjecti64(fxQ[fxSet][k], GL_QUERY_RESULT);
                    }
                    AlcFxCost.frame(t, fxRan[fxSet], System.currentTimeMillis());
                    fxRan[fxSet] = null;
                }
                if (i == 0) {
                    fxSkip = false;
                }
                if (!fxSkip) {
                    glQueryCounter(fxQ[fxSet][i], GL_TIMESTAMP);
                }
            } catch (Throwable t) {
                fxBroken = true;   // no timer on this card: the effects simply aren't timed
                System.err.println("Kinseam: the card can't time the effects - " + t);
            }
        }

        private boolean fxSkip;

        private void fxTimed(boolean[] ran) {
            if (fxBroken || fxSkip || fxQ == null) {
                return;
            }
            fxRan[fxSet] = ran;
            fxSet = (fxSet + 1) % fxQ.length;
        }

        //------------------------------------------------------------
        // COPY BACK: the card copies frame N into a pixel buffer while the processor moves on;
        // frame N is handed over at the next frame (one frame later). When frames stop, one
        // last frame is copied straight away so the canvas never stays a frame behind.
        //------------------------------------------------------------
        private final int[] pbo = new int[2];
        private int pboW, pboH, pboCur;
        private boolean pending;
        private long[] fence = new long[2];

        /** the finished picture into the canvas image: now, or a frame late through the pixel buffers */
        private void copyOut(int w, int h, int[] pixels, boolean direct) {
            glBindFramebuffer(GL_READ_FRAMEBUFFER, outFbo);
            glPixelStorei(GL_PACK_ALIGNMENT, 4);
            if (direct) {
                glReadPixels(0, 0, w, h, GL_BGRA, GL_UNSIGNED_INT_8_8_8_8_REV, pixels);
                pending = false;
            } else {
                readBack(w, h, pixels);
            }
        }

        private void readBack(int w, int h, int[] pixels) {
            boolean async = !syncNext && pixels.length == w * h;
            syncNext = false;
            if (!async) {
                glReadPixels(0, 0, w, h, GL_BGRA, GL_UNSIGNED_INT_8_8_8_8_REV, pixels);
                pending = false;
                deliveredPrevious = false;
                return;
            }
            if (pbo[0] == 0 || pboW != w || pboH != h) {
                if (pbo[0] != 0) {
                    glDeleteBuffers(pbo);
                }
                glGenBuffers(pbo);
                for (int b : pbo) {
                    glBindBuffer(GL_PIXEL_PACK_BUFFER, b);
                    glBufferData(GL_PIXEL_PACK_BUFFER, (long) w * h * 4, GL_STREAM_READ);
                }
                glBindBuffer(GL_PIXEL_PACK_BUFFER, 0);
                pboW = w;
                pboH = h;
                pending = false;
            }
            int cur = pboCur, prev = 1 - pboCur;
            // this frame: copy on the card, don't wait
            glBindBuffer(GL_PIXEL_PACK_BUFFER, pbo[cur]);
            glReadPixels(0, 0, w, h, GL_BGRA, GL_UNSIGNED_INT_8_8_8_8_REV, 0L);
            if (fence[cur] != 0) {
                glDeleteSync(fence[cur]);
            }
            fence[cur] = glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
            glFlush();
            if (pending) {
                // the frame before: long finished on the card, just collect it
                glBindBuffer(GL_PIXEL_PACK_BUFFER, pbo[prev]);
                if (fence[prev] != 0) {
                    glClientWaitSync(fence[prev], GL_SYNC_FLUSH_COMMANDS_BIT, 100000000L);
                }
                java.nio.ByteBuffer mapped = glMapBufferRange(GL_PIXEL_PACK_BUFFER, 0, (long) w * h * 4, GL_MAP_READ_BIT);
                if (mapped != null) {
                    mapped.order(java.nio.ByteOrder.nativeOrder()).asIntBuffer().get(pixels, 0, w * h);
                    glUnmapBuffer(GL_PIXEL_PACK_BUFFER);
                }
                glBindBuffer(GL_PIXEL_PACK_BUFFER, 0);
                deliveredPrevious = true;
            } else {
                // the first frame of a run: nothing waiting yet, so copy this one straight away too
                glBindBuffer(GL_PIXEL_PACK_BUFFER, 0);
                glReadPixels(0, 0, w, h, GL_BGRA, GL_UNSIGNED_INT_8_8_8_8_REV, pixels);
                deliveredPrevious = false;
            }
            glBindBuffer(GL_PIXEL_PACK_BUFFER, 0);
            pending = true;
            pboCur = prev;
            lastAsync = AlcTime.ms();
        }

        //------------------------------------------------------------
        // BATCHES: runs of simple solid-colour shapes (Voronoi cells, dots) in one draw call,
        // each vertex carrying its colour; the card blends them in order, as one by one
        //------------------------------------------------------------
        private static final String BATCH_VS = "#version 330 core\n"
                + "layout(location = 0) in vec2 aPos;\n"
                + "layout(location = 1) in vec4 aCol;\n"
                + "uniform mat3 uM; uniform vec2 uSize;\n"
                + "out vec4 vCol;\n"
                + "void main() {\n"
                + "  vCol = aCol;\n"
                + "  vec3 p = uM * vec3(aPos, 1.0);\n"
                + "  gl_Position = vec4(p.x / uSize.x * 2.0 - 1.0, p.y / uSize.y * 2.0 - 1.0, 0.0, 1.0);\n"
                + "}\n";
        private static final String BATCH_FS = "#version 330 core\n"
                + "in vec4 vCol; out vec4 o;\n"
                + "void main() { o = vCol; }\n";
        private int progBatch, batchM, batchSize, batchVao, batchVbo;
        private FloatBuffer batch = MemoryUtil.memAllocFloat(1 << 16);
        private int batchVerts;
        private float batchRs;
        private int batchW, batchH;

        private void ensureBatch() {
            if (progBatch != 0) {
                return;
            }
            progBatch = program(BATCH_VS, BATCH_FS);
            batchM = glGetUniformLocation(progBatch, "uM");
            batchSize = glGetUniformLocation(progBatch, "uSize");
            batchVao = glGenVertexArrays();
            glBindVertexArray(batchVao);
            batchVbo = glGenBuffers();
            glBindBuffer(GL_ARRAY_BUFFER, batchVbo);
            glEnableVertexAttribArray(0);
            glVertexAttribPointer(0, 2, GL_FLOAT, false, 24, 0);
            glEnableVertexAttribArray(1);
            glVertexAttribPointer(1, 4, GL_FLOAT, false, 24, 8);
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, vbo);
        }

        private void batchAdd(FloatBuffer v, int off, int fanCount, Color c) {
            int floats = fanCount * 6;
            if (batch.remaining() < floats) {
                batch = MemoryUtil.memRealloc(batch, Math.max(batch.capacity() * 2, batch.position() + floats + 1024));
            }
            float a = c.getAlpha() / 255f, r = c.getRed() / 255f * a, gr = c.getGreen() / 255f * a, b = c.getBlue() / 255f * a;
            int at = off * 2;
            for (int k = 0; k < fanCount; k++, at += 2) {
                batch.put(v.get(at)).put(v.get(at + 1)).put(r).put(gr).put(b).put(a);
            }
            batchVerts += fanCount;
        }

        private void batchFlush() {
            if (batchVerts == 0) {
                return;
            }
            batch.flip();
            glDisable(GL_STENCIL_TEST);
            glUseProgram(progBatch);
            glBindVertexArray(batchVao);
            glBindBuffer(GL_ARRAY_BUFFER, batchVbo);
            glBufferData(GL_ARRAY_BUFFER, batch, GL_STREAM_DRAW);
            float[] m = {batchRs, 0, 0, 0, batchRs, 0, 0, 0, 1};
            glUniformMatrix3fv(batchM, false, m);
            glUniform2f(batchSize, batchW, batchH);
            glDrawArrays(GL_TRIANGLES, 0, batchVerts);
            batch.clear();
            batchVerts = 0;
            glUseProgram(program);
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, vbo);
            glEnable(GL_STENCIL_TEST);
            lastMatrixValid = false;
        }

        private boolean lastMatrixValid;
        /** Kinseam's new engine: the strokes kept as ink */
        private final AlcGpuInk inkCard = new AlcGpuInk();

        /** draw this run of the frame's ink, and be ready for outlines again */
        private void inkFlush(Plan p, int first, int n) {
            if (n > 0) {
                inkCard.draw(p.ink, first, n, p.rs, batchW, batchH);
                glUseProgram(program);
                glBindVertexArray(vao);
                glBindBuffer(GL_ARRAY_BUFFER, vbo);
                lastMatrixValid = false;
            }
        }

        private void drawRange(Plan p, int from, int to) {
            if (from >= to) {
                return;
            }
            float rs = p.rs;
            ensureBatch();
            batch.clear();
            batchVerts = 0;
            batchRs = rs;
            int[] vp = new int[4];
            glGetIntegerv(GL_VIEWPORT, vp);
            batchW = vp[2];
            batchH = vp[3];
            glEnable(GL_STENCIL_TEST);
            AffineTransform base = new AffineTransform();
            int curBlend = AlcConstants.BLEND_NORMAL;
            int inkFrom = 0, inkN = 0;   // the run of ink waiting to be drawn
            for (int i = from; i < to; i++) {
                int f = p.flags[i];
                if (p.ink != null && p.ink.first[i] >= 0) {
                    if ((f & F_GLASS) != 0) {
                        inkFlush(p, inkFrom, inkN);   // (glass: the shading draws it)
                        inkN = 0;
                        continue;
                    }
                    if (p.ink.count[i] == 0) {
                        continue;
                    }
                    batchFlush();
                    if (p.blend[i] != curBlend) {
                        inkFlush(p, inkFrom, inkN);
                        inkN = 0;
                        curBlend = p.blend[i];
                        blendFunc(curBlend);
                    }
                    if (inkN == 0) {
                        inkFrom = p.ink.first[i];
                    }
                    inkN += p.ink.count[i];
                    continue;
                }
                if ((f & F_DRAW) == 0 || (f & F_GLASS) != 0) {
                    continue;   // (glass strokes are drawn by the shading, bending what's under them)
                }
                inkFlush(p, inkFrom, inkN);
                inkN = 0;
                if (p.blend[i] != curBlend) {
                    batchFlush();
                    curBlend = p.blend[i];
                    blendFunc(curBlend);
                }
                Paint paint = p.paint[i];
                AffineTransform[] mirror = p.mirror[i];
                if ((f & F_CONVEX) != 0 && (f & F_BAND) == 0 && mirror == null && paint instanceof Color) {
                    batchAdd(p.verts, p.offs[i], p.fan[i], (Color) paint);
                    continue;
                }
                batchFlush();
                if (!setPaint(paint)) {
                    continue;
                }
                base.setToScale(rs, rs);
                drawGeo(f, p.fan[i], p.offs[i], base);
                if (mirror != null) {
                    for (AffineTransform mt : mirror) {
                        tmp.setToScale(rs, rs);
                        tmp.concatenate(mt);
                        drawGeo(f, p.fan[i], p.offs[i], tmp);
                    }
                }
            }
            batchFlush();
            inkFlush(p, inkFrom, inkN);
            if (curBlend != AlcConstants.BLEND_NORMAL) {
                blendFunc(AlcConstants.BLEND_NORMAL);
            }
            glDisable(GL_STENCIL_TEST);
        }

        /** Kinseam blend modes on premultiplied colour (the same results as AlcBlend over a solid background) */
        private void blendFunc(int blend) {
            switch (blend) {
                case AlcConstants.BLEND_ADD:
                    glBlendFunc(GL_ONE, GL_ONE);
                    break;
                case AlcConstants.BLEND_SCREEN:
                    glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_COLOR);
                    break;
                case AlcConstants.BLEND_MULTIPLY:
                    glBlendFunc(GL_DST_COLOR, GL_ONE_MINUS_SRC_ALPHA);
                    break;
                default:
                    glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
            }
        }

        private static final float[] QUAD = {0, 0, 1, 0, 1, 1, 0, 0, 1, 1, 0, 1};

        /**
         * Fills: stencil the outline, then cover its bounds where the stencil says "inside".
         * Strokes: mark the band's triangles once in the stencil, then colour exactly those
         * pixels (each once, however the triangles overlap) - no work outside the line.
         */
        /** false while the shading's mask is drawn: its alpha holds the Travel pulse */
        private boolean writeAlpha = true;

        private void drawGeo(int flags, int fanCount, int off, AffineTransform t) {
            setMatrix(t);
            glColorMask(false, false, false, false);
            if ((flags & F_BAND) != 0) {
                glStencilFunc(GL_ALWAYS, 1, 0xFF);
                glStencilOp(GL_KEEP, GL_KEEP, GL_REPLACE);
                glDrawArrays(GL_TRIANGLES, off, fanCount);
                glColorMask(true, true, true, writeAlpha);
                glStencilFunc(GL_EQUAL, 1, 0xFF);
                glStencilOp(GL_ZERO, GL_ZERO, GL_ZERO);
                glDrawArrays(GL_TRIANGLES, off, fanCount);
                return;
            }
            glStencilFunc(GL_ALWAYS, 0, 0xFF);
            if ((flags & F_EVENODD) != 0) {
                glStencilOp(GL_KEEP, GL_KEEP, GL_INVERT);
            } else {
                glStencilOpSeparate(GL_FRONT, GL_KEEP, GL_KEEP, GL_INCR_WRAP);
                glStencilOpSeparate(GL_BACK, GL_KEEP, GL_KEEP, GL_DECR_WRAP);
            }
            glDrawArrays(GL_TRIANGLES, off, fanCount);
            glColorMask(true, true, true, writeAlpha);
            glStencilFunc(GL_NOTEQUAL, 0, 0xFF);
            glStencilOp(GL_ZERO, GL_ZERO, GL_ZERO);
            glDrawArrays(GL_TRIANGLES, off + fanCount, 6);
        }

        private void setMatrix(AffineTransform t) {
            mat[0] = (float) t.getScaleX();
            mat[1] = (float) t.getShearY();
            mat[2] = 0;
            mat[3] = (float) t.getShearX();
            mat[4] = (float) t.getScaleY();
            mat[5] = 0;
            mat[6] = (float) t.getTranslateX();
            mat[7] = (float) t.getTranslateY();
            mat[8] = 1;
            glUniformMatrix3fv(uM, false, mat);
        }

        private boolean setPaint(Paint p) {
            if (p instanceof Color) {
                glUniform1i(uMode, 0);
                color(uC1, (Color) p);
                return true;
            }
            if (p instanceof GradientPaint) {
                GradientPaint gp = (GradientPaint) p;
                glUniform1i(uMode, 1);
                color(uC1, gp.getColor1());
                color(uC2, gp.getColor2());
                Point2D a = gp.getPoint1(), b = gp.getPoint2();
                glUniform2f(uP1, (float) a.getX(), (float) a.getY());
                glUniform2f(uP2, (float) b.getX(), (float) b.getY());
                glUniform1i(uCyclic, gp.isCyclic() ? 1 : 0);
                return true;
            }
            if (p instanceof TexturePaint) {
                TexturePaint tp = (TexturePaint) p;
                Tex t = texture(tp.getImage());
                if (t == null) {
                    return false;
                }
                Rectangle2D r = tp.getAnchorRect();
                glUniform1i(uMode, 2);
                glUniform4f(uAnchor, (float) r.getX(), (float) r.getY(), (float) r.getWidth(), (float) r.getHeight());
                glUniform1i(uTexPremul, t.premul ? 1 : 0);
                glBindTexture(GL_TEXTURE_2D, t.id);
                return true;
            }
            return false;
        }

        private static void color(int loc, Color c) {
            glUniform4f(loc, c.getRed() / 255f, c.getGreen() / 255f, c.getBlue() / 255f, c.getAlpha() / 255f);
        }

        private void put(float[] d, int len) {
            if (verts.remaining() < len) {
                int cap = Math.max(verts.capacity() * 2, verts.position() + len + 1024);
                verts = MemoryUtil.memRealloc(verts, cap);
            }
            verts.put(d, 0, len);
        }

        //------------------------------------------------------------
        // GEOMETRY: outlines flattened into stencil fans + a cover quad
        //------------------------------------------------------------
        private static final class Geo {

            int changes, style;
            int stChanges, stFrames;
            float lineWidth;
            Object path;
            float cx, cy;
            boolean evenOdd;
            boolean band;   // a stroke drawn as triangles along its line
            boolean convex; // one outline that never turns back: drawn straight, no stencil
            float[] data;
            int count;      // vertices (fans + 6 cover)
            int fanCount;   // vertices in the fans
            float[] trav;   // Kinseam stroke shading: the Travel pulse's strips (x, y, along)
            int travChanges = Integer.MIN_VALUE;
            Object travPath;
            boolean packs;  // it may be packed (the new engine is on, and nothing about the shape rules it out)
            AlcPack pack;   // the outline as strips or line pieces, for AlcGpuInk (its n is 0: it is in data instead)
        }

        /** The new engine may take this outline, packed: a plain colour or blend, not shaded, not textured */
        private static boolean packs(AlcShape s) {
            if (!AlcPack.on || !AlcGpuInk.on() || s.isShaded()) {
                return false;
            }
            Paint p = s.getPaint();
            return p instanceof Color || p instanceof GradientPaint;
        }

        /** Geometry for shapes[from..to): outlines that changed are rebuilt, on several cores when many did */
        private void prepare(final List<AlcShape> shapes, final int from, final int to, final Geo[] out, final AlcInk[] inks) {
            final ArrayList<Geo> stale = new ArrayList<Geo>();
            final ArrayList<AlcShape> staleShape = new ArrayList<AlcShape>();
            // which outlines changed: looked at a few hundred at a time, on several cores when there are many
            final boolean[] old = new boolean[Math.max(0, to - from)];
            AlcParallel.forEach((old.length + LOOK - 1) / LOOK, new java.util.function.IntConsumer() {

                public void accept(int c) {
                    look(shapes, from, from + c * LOOK, Math.min(to, from + (c + 1) * LOOK), out, inks, old);
                }
            });
            for (int i = from; i < to; i++) {
                if (old[i - from]) {
                    stale.add(out[i]);
                    staleShape.add(shapes.get(i));
                }
            }
            buildAll(stale, staleShape);
        }

        private static final int LOOK = 512;

        /** shapes[a..b): what the card has of each, and whether its outline changed since */
        private void look(List<AlcShape> shapes, int from, int a, int b, Geo[] out, AlcInk[] inks, boolean[] old) {
            for (int i = a; i < b; i++) {
                AlcShape s = shapes.get(i);
                if (inks[i] != null || !s.hasPath() || s.isHidden()) {
                    out[i] = null;
                    continue;
                }
                Geo g = geo(s);
                if (g == null) {
                    g = new Geo();
                    g.changes = Integer.MIN_VALUE;
                    geo(s, g);
                }
                out[i] = g;
                // Kinseam Motion: the outline as drawn (moved by any carry)
                java.awt.geom.GeneralPath dp = s.drawPath();
                Point2D cur = dp.getCurrentPoint();
                float cx = cur == null ? Float.NaN : (float) cur.getX();
                float cy = cur == null ? Float.NaN : (float) cur.getY();
                boolean packs = packs(s);
                if (g.packs == packs && g.changes == s.changes && g.path == dp && g.style == s.style
                        && g.lineWidth == s.drawWidth() && same(g.cx, cx) && same(g.cy, cy)) {
                    continue;
                }
                g.packs = packs;
                g.changes = s.changes;
                g.path = dp;
                g.style = s.style;
                g.lineWidth = s.drawWidth();
                g.cx = cx;
                g.cy = cy;
                old[i - from] = true;
            }
        }

        private static void buildAll(final ArrayList<Geo> stale, final ArrayList<AlcShape> staleShape) {
            final int k = stale.size();
            int threads = Math.min(AlcParallel.getCores(), k / 4);
            if (threads <= 1) {
                for (int i = 0; i < k; i++) {
                    build(staleShape.get(i), stale.get(i));
                }
                return;
            }
            // split the work in more pieces than threads, handed out as threads come free
            final java.util.concurrent.atomic.AtomicInteger next = new java.util.concurrent.atomic.AtomicInteger();
            ArrayList<Future<?>> jobs = new ArrayList<Future<?>>();
            java.util.concurrent.ExecutorService pool = AlcParallel.workers();
            for (int t = 0; t < threads; t++) {
                jobs.add(pool.submit(new Runnable() {

                    public void run() {
                        int i;
                        while ((i = next.getAndIncrement()) < k) {
                            build(staleShape.get(i), stale.get(i));
                        }
                    }
                }));
            }
            for (Future<?> f : jobs) {
                try {
                    f.get();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
        }

        private static void build(AlcShape s, Geo g) {
            if (g.pack != null) {
                g.pack.n = 0;
            }
            if (g.packs) {
                if (g.pack == null) {
                    g.pack = new AlcPack();
                }
                if (g.style == STYLE_STROKE ? g.pack.line((Shape) g.path, g.lineWidth, FLATNESS) : g.pack.fill((Shape) g.path, FLATNESS)) {
                    g.data = null;
                    g.count = g.fanCount = 0;
                    return;
                }
            }
            if (g.style == STYLE_STROKE) {
                band((Shape) g.path, g.lineWidth, g);
            } else {
                g.band = false;
                tessellate((Shape) g.path, g);
            }
        }

        /**
         * A stroke as triangles: a quad per segment, bevel joins, round caps (as Java's
         * BasicStroke CAP_ROUND / JOIN_BEVEL). Overlaps are fine: the stencil draws each pixel once.
         */
        private static void band(Shape path, float lineWidth, Geo g) {
            g.band = true;
            g.evenOdd = false;
            float hw = Math.max(0.5f, lineWidth / 2f);   // width 0 is Java's thinnest line
            int capSides = Math.max(6, Math.min(24, (int) Math.ceil(hw * 1.5f) + 4));
            Tri t = new Tri(g.data);
            float[] seg = new float[6];
            float[] pts = new float[256];
            int n = 0;
            boolean closed = false;
            PathIterator it = path.getPathIterator(null, FLATNESS);
            while (true) {
                boolean done = it.isDone();
                int type = done ? PathIterator.SEG_MOVETO : it.currentSegment(seg);
                if (type == PathIterator.SEG_CLOSE) {
                    closed = true;
                }
                if (done || type == PathIterator.SEG_MOVETO || type == PathIterator.SEG_CLOSE) {
                    if (n >= 2) {
                        polyline(t, pts, n, closed, hw, capSides);
                    }
                    if (type == PathIterator.SEG_CLOSE && n >= 2) {
                        // drawing may carry on from the closed sub path's start
                        pts[0] = pts[0];
                        pts[1] = pts[1];
                        n = 1;
                    } else {
                        n = 0;
                    }
                    closed = false;
                    if (done) {
                        break;
                    }
                    if (type == PathIterator.SEG_MOVETO) {
                        pts[0] = seg[0];
                        pts[1] = seg[1];
                        n = 1;
                    }
                } else {
                    float x = seg[0], y = seg[1];
                    // a repeated point adds nothing (but a sub path that is only one point gets its dot)
                    if (n > 0 && pts[n * 2 - 2] == x && pts[n * 2 - 1] == y) {
                        if (n == 1) {
                            pts = grow(pts, n);
                            pts[2] = x;
                            pts[3] = y;
                            n = 2;
                        }
                    } else {
                        pts = grow(pts, n);
                        pts[n * 2] = x;
                        pts[n * 2 + 1] = y;
                        n++;
                    }
                }
                it.next();
            }
            g.data = t.a;
            g.fanCount = t.o / 2;
            g.count = g.fanCount;
            // drop very oversized buffers, but never to nothing (an empty buffer cannot double)
            if (g.data.length > t.o * 4 + 4096) {
                g.data = java.util.Arrays.copyOf(g.data, Math.max(t.o, 1024));
            }
        }

        private static float[] grow(float[] a, int n) {
            return n * 2 + 2 > a.length ? java.util.Arrays.copyOf(a, Math.max(a.length * 2, n * 2 + 64)) : a;
        }

        /** Growing triangle list */
        private static final class Tri {

            float[] a;
            int o;

            Tri(float[] reuse) {
                a = reuse != null && reuse.length >= 64 ? reuse : new float[1024];
            }

            void tri(float x1, float y1, float x2, float y2, float x3, float y3) {
                if (o + 6 > a.length) {
                    a = java.util.Arrays.copyOf(a, Math.max(a.length * 2, o + 1024));
                }
                a[o++] = x1;
                a[o++] = y1;
                a[o++] = x2;
                a[o++] = y2;
                a[o++] = x3;
                a[o++] = y3;
            }

            void disc(float x, float y, float r, int sides) {
                float px = x + r, py = y;
                for (int k = 1; k <= sides; k++) {
                    double an = k * Math.PI * 2 / sides;
                    float nx = x + r * (float) Math.cos(an), ny = y + r * (float) Math.sin(an);
                    tri(x, y, px, py, nx, ny);
                    px = nx;
                    py = ny;
                }
            }
        }

        private static void polyline(Tri t, float[] p, int n, boolean closed, float hw, int capSides) {
            // all the points the same: a round dot
            boolean any = false;
            for (int i = 1; i < n && !any; i++) {
                any = p[i * 2] != p[0] || p[i * 2 + 1] != p[1];
            }
            if (!any) {
                t.disc(p[0], p[1], hw, capSides);
                return;
            }
            float pnx = 0, pny = 0;
            boolean havePrev = false;
            float firstNx = 0, firstNy = 0;
            int segs = closed ? n : n - 1;
            for (int i = 0; i < segs; i++) {
                float ax = p[i * 2], ay = p[i * 2 + 1];
                int j = (i + 1) % n;
                float bx = p[j * 2], by = p[j * 2 + 1];
                float dx = bx - ax, dy = by - ay;
                float len = (float) Math.sqrt(dx * dx + dy * dy);
                if (len == 0) {
                    continue;
                }
                float nx = -dy / len * hw, ny = dx / len * hw;
                t.tri(ax + nx, ay + ny, bx + nx, by + ny, bx - nx, by - ny);
                t.tri(ax + nx, ay + ny, bx - nx, by - ny, ax - nx, ay - ny);
                if (havePrev) {
                    // bevel join at a: both sides (the stencil keeps it to one coat)
                    t.tri(ax, ay, ax + pnx, ay + pny, ax + nx, ay + ny);
                    t.tri(ax, ay, ax - pnx, ay - pny, ax - nx, ay - ny);
                } else {
                    firstNx = nx;
                    firstNy = ny;
                }
                pnx = nx;
                pny = ny;
                havePrev = true;
            }
            if (closed) {
                float ax = p[0], ay = p[1];
                t.tri(ax, ay, ax + pnx, ay + pny, ax + firstNx, ay + firstNy);
                t.tri(ax, ay, ax - pnx, ay - pny, ax - firstNx, ay - firstNy);
            } else {
                t.disc(p[0], p[1], hw, capSides);
                t.disc(p[(n - 1) * 2], p[(n - 1) * 2 + 1], hw, capSides);
            }
        }

        private static boolean same(float a, float b) {
            return a == b || (a != a && b != b);
        }

        private static void tessellate(Shape outline, Geo g) {
            float[] seg = new float[6];
            float[] sub = new float[256];
            PathIterator it = outline.getPathIterator(null, FLATNESS);
            g.evenOdd = it.getWindingRule() == PathIterator.WIND_EVEN_ODD;
            float[] out = g.data != null ? g.data : new float[256];
            int o = 0;
            int sn = 0; // floats in the current sub path
            float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
            int contours = 0;
            boolean convex = false;
            while (true) {
                boolean done = it.isDone();
                int type = done ? PathIterator.SEG_MOVETO : it.currentSegment(seg);
                if (done || type == PathIterator.SEG_MOVETO || type == PathIterator.SEG_CLOSE) {
                    // emit the finished sub path as a fan
                    int pts = sn / 2;
                    if (pts >= 3) {
                        contours++;
                        convex = contours == 1 && convex(sub, pts);
                        int need = o + (pts - 2) * 6 + 12;
                        if (need > out.length) {
                            out = java.util.Arrays.copyOf(out, Math.max(out.length * 2, need + 256));
                        }
                        float x0 = sub[0], y0 = sub[1];
                        for (int k = 1; k < pts - 1; k++) {
                            out[o++] = x0;
                            out[o++] = y0;
                            out[o++] = sub[k * 2];
                            out[o++] = sub[k * 2 + 1];
                            out[o++] = sub[k * 2 + 2];
                            out[o++] = sub[k * 2 + 3];
                        }
                    }
                    if (type == PathIterator.SEG_CLOSE && sn >= 2) {
                        // a new sub path starts at the closed one's first point unless moved
                        float x0 = sub[0], y0 = sub[1];
                        sn = 0;
                        sub = add(sub, sn, x0, y0);
                        sn = 2;
                    } else {
                        sn = 0;
                    }
                    if (done) {
                        break;
                    }
                    if (type == PathIterator.SEG_MOVETO) {
                        sub = add(sub, 0, seg[0], seg[1]);
                        sn = 2;
                        if (seg[0] < minX) minX = seg[0];
                        if (seg[0] > maxX) maxX = seg[0];
                        if (seg[1] < minY) minY = seg[1];
                        if (seg[1] > maxY) maxY = seg[1];
                    }
                } else { // SEG_LINETO (flattened)
                    sub = add(sub, sn, seg[0], seg[1]);
                    sn += 2;
                    if (seg[0] < minX) minX = seg[0];
                    if (seg[0] > maxX) maxX = seg[0];
                    if (seg[1] < minY) minY = seg[1];
                    if (seg[1] > maxY) maxY = seg[1];
                }
                it.next();
            }
            g.fanCount = o / 2;
            g.convex = convex && contours == 1;
            if (g.fanCount == 0) {
                g.data = out;
                g.count = 0;
                return;
            }
            if (o + 12 > out.length) {
                out = java.util.Arrays.copyOf(out, o + 12);
            }
            minX -= 1;
            minY -= 1;
            maxX += 1;
            maxY += 1;
            float[] q = {minX, minY, maxX, minY, maxX, maxY, minX, minY, maxX, maxY, minX, maxY};
            System.arraycopy(q, 0, out, o, 12);
            o += 12;
            // drop very oversized buffers left from an earlier, bigger outline
            if (out.length > o * 4 + 4096) {
                out = java.util.Arrays.copyOf(out, Math.max(o, 256));
            }
            g.data = out;
            g.count = o / 2;
        }

        /** One outline that never turns back on itself: its fan covers each pixel once */
        private static boolean convex(float[] p, int n) {
            int sign = 0;
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n, k = (i + 2) % n;
                float cross = (p[j * 2] - p[i * 2]) * (p[k * 2 + 1] - p[j * 2 + 1]) - (p[j * 2 + 1] - p[i * 2 + 1]) * (p[k * 2] - p[j * 2]);
                if (cross > 1e-6f) {
                    if (sign < 0) {
                        return false;
                    }
                    sign = 1;
                } else if (cross < -1e-6f) {
                    if (sign > 0) {
                        return false;
                    }
                    sign = -1;
                }
            }
            // also the total turn must be one full turn (no star-shaped loops)
            double turn = 0;
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n, k = (i + 2) % n;
                double a1 = Math.atan2(p[j * 2 + 1] - p[i * 2 + 1], p[j * 2] - p[i * 2]);
                double a2 = Math.atan2(p[k * 2 + 1] - p[j * 2 + 1], p[k * 2] - p[j * 2]);
                double d = a2 - a1;
                while (d > Math.PI) {
                    d -= 2 * Math.PI;
                }
                while (d < -Math.PI) {
                    d += 2 * Math.PI;
                }
                turn += d;
            }
            return Math.abs(Math.abs(turn) - 2 * Math.PI) < 0.01;
        }

        private static float[] add(float[] a, int at, float x, float y) {
            if (at + 2 > a.length) {
                a = java.util.Arrays.copyOf(a, Math.max(a.length * 2, 64));
            }
            a[at] = x;
            a[at + 1] = y;
            return a;
        }

        //------------------------------------------------------------
        // TEXTURES: uploaded once per frame per picture
        //------------------------------------------------------------
        private static final class Tex {

            int id, w, h;
            boolean premul;
            boolean used;
        }

        private int[] texScratch = new int[0];

        private Tex texture(Image img) {
            Tex t = frameTex.get(img);
            if (t != null) {
                return t;
            }
            BufferedImage b = direct(img);
            if (b == null) {
                return null;
            }
            int w = b.getWidth(), h = b.getHeight();
            // copied out, not the raster's own array: taking that would stop Java2D caching the
            // picture (a grain tile drawn later through XRender then throws "Surface not cacheable")
            if (texScratch.length < w * h) {
                texScratch = new int[w * h];
            }
            int[] px = texScratch;
            b.getRaster().getDataElements(0, 0, w, h, px);
            t = null;
            for (Tex c : texPool) {
                if (!c.used && c.w == w && c.h == h) {
                    t = c;
                    break;
                }
            }
            boolean fresh = t == null;
            if (fresh) {
                t = new Tex();
                t.id = glGenTextures();
                t.w = w;
                t.h = h;
                texPool.add(t);
            }
            t.used = true;
            glBindTexture(GL_TEXTURE_2D, t.id);
            glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
            if (fresh) {
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_REPEAT);
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w, h, 0, GL_BGRA, GL_UNSIGNED_INT_8_8_8_8_REV, px);
            } else {
                glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, w, h, GL_BGRA, GL_UNSIGNED_INT_8_8_8_8_REV, px);
            }
            // pictures without alpha read as opaque
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_SWIZZLE_A, b.getType() == BufferedImage.TYPE_INT_RGB ? GL_ONE : GL_ALPHA);
            t.premul = b.getType() == BufferedImage.TYPE_INT_ARGB_PRE || b.getType() == BufferedImage.TYPE_INT_RGB;
            frameTex.put(img, t);
            return t;
        }

        /** The picture as a plain int image the card can read (converted once if needed) */
        private BufferedImage direct(Image img) {
            if (img instanceof BufferedImage) {
                BufferedImage b = (BufferedImage) img;
                int ty = b.getType();
                if ((ty == BufferedImage.TYPE_INT_ARGB || ty == BufferedImage.TYPE_INT_ARGB_PRE || ty == BufferedImage.TYPE_INT_RGB)
                        && pixelsOfAny(b)) {
                    return b;
                }
            }
            BufferedImage c = converted.get(img);
            if (c == null) {
                int w = img.getWidth(null), h = img.getHeight(null);
                if (w <= 0 || h <= 0) {
                    return null;
                }
                c = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
                java.awt.Graphics2D g = c.createGraphics();
                g.drawImage(img, 0, 0, null);
                g.dispose();
                converted.put(img, c);
            }
            return c;
        }

        private static boolean pixelsOfAny(BufferedImage b) {
            if (!(b.getRaster().getDataBuffer() instanceof DataBufferInt)
                    || !(b.getSampleModel() instanceof SinglePixelPackedSampleModel)) {
                return false;
            }
            SinglePixelPackedSampleModel sm = (SinglePixelPackedSampleModel) b.getSampleModel();
            return sm.getScanlineStride() == b.getWidth() && ((DataBufferInt) b.getRaster().getDataBuffer()).getOffset() == 0
                    && b.getRaster().getSampleModelTranslateX() == 0 && b.getRaster().getSampleModelTranslateY() == 0;
        }

        /** Keep a few spare textures; free the rest */
        private void sweepTextures() {
            int spare = 0;
            for (int i = texPool.size() - 1; i >= 0; i--) {
                Tex t = texPool.get(i);
                if (!t.used) {
                    if (++spare > 8) {
                        glDeleteTextures(t.id);
                        texPool.remove(i);
                    }
                }
                t.used = false;
            }
        }
    }
}
