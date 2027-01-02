/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 * 
 *  Copyright (c) 2007-2010 Karl D.D. Willis
 * 
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 * 
 *  Alchemy is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 * 
 *  You should have received a copy of the GNU General Public License
 *  along with Alchemy.  If not, see <http://www.gnu.org/licenses/>.
 * 
 */
package org.alchemy.core;

import java.awt.*;
import java.awt.print.*;
import javax.swing.*;
import java.awt.event.*;
import java.awt.Graphics2D;

// ITEXT
import com.lowagie.text.pdf.*;

import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.awt.print.Printable;
import java.util.ArrayList;
import javax.imageio.ImageIO;
import java.io.*;

// PDF READER
import com.sun.pdfview.*;

// JPEN
import jpen.*;
import jpen.event.PenListener;

/** 
 * The Alchemy canvas <br>
 * Stores all shapes created and handles all graphics related stuff<br>
 * Think saving pdfs, printing, and of course displaying! 
 */
public class AlcCanvas extends JPanel implements AlcConstants, MouseListener, MouseMotionListener, PenListener, Printable, AlcPenInk.Pen {
    //////////////////////////////////////////////////////////////
    // GLOBAL SHAPE SETTINGS
    //////////////////////////////////////////////////////////////
//  /** Global Shape Foreground color */
//    private Color color;
    /** Global Shape Foreground Alpha */
    private int alpha = 255;
    /** Kinseam: the blend mode for new strokes */
    private int blend = BLEND_NORMAL;
    /** Kinseam: locked by default - picking a colour keeps your transparency; remembered when unlocked */
    private boolean alphaLocked = AlcPreferences.prefs == null || AlcPreferences.prefs.getBoolean("AlphaLocked", true);
    
    // The current color is stored here.  An array is used so that
    // mulitple "states" can be stored (Stylus/Eraser, etc)
    private ArrayList<Color> currentColorSet;
    private int[] currentAlphaSet = {255,255};
    private int currentColorIndex;
    
    //  This is not currently used, but may be implemented for
    //  recent color switching a la mypaint.
    public Color previousColor;
    
    // 0-Disabled, 1-Single, 2-Unlimited
    private int undoDepth;
    // remember the size of the shapes array
    private int lastShapesSize;
    
    // Swatch stored here
    public ArrayList<Color> swatch;
    public int activeSwatchIndex;
    
    /** Global Shape Style - (1) LINE or (2) SOLID FILL */
    private int style = STYLE_STROKE;
    /** Globl Shape Line Weight (if the style is line) */
    private float lineWidth = 1F;
    //////////////////////////////////////////////////////////////
    // GLOBAL SETTINGS
    ////////////////////////////////////////////////////////////// 
    /** Background color */
    private Color bgColor;
    /** 'Redraw' on or off **/
    private boolean redraw = true;
    /** Smoothing on or off */
    boolean smoothing;
    /** Boolean used by the timer to determine if there has been canvas activity */
    private boolean canvasChanged = false;
    /** Draw under the other shapes on the canvas */
    private boolean drawUnder = false;
    /** Boolean used to indicate if the user is picking a zoom location with the mouse */
    private boolean zoomMousing = false;
    /** Zoom data */
    private double zoomAmount = 4.0;
    private double currentZoom = 1/zoomAmount;
    private double lastZoomX = 0.0;
    private double lastZoomY = 0.0;
    
    //////////////////////////////////////////////////////////////
    // PEN SETTINGS
    //////////////////////////////////////////////////////////////
    /** Events on or off - stop mouse/pen events to the modules when inside the UI */
    private boolean events = true;
    private boolean createEvents = true;
    private boolean affectEvents = true;
    /** The Pen manager used by JPen*/
    private PenManager pm;
    /** Kinseam: Windows Ink or the tablet's driver */
    private AlcPenRoute penRoute;
    /** Pen down or up */
    private boolean penDown = false;

    /** Kinseam: is the pen (or a replayed stroke) down right now */
    /** does a press reach the brush? (not while a bar that comes and goes is open) */
    boolean takesPresses() {
        return events;
    }

    boolean isPenDownNow() {
        return penDown;
    }
    /** The type of pen - PEN_STYLUS / PEN_ERASER / PEN_CURSOR */
    private int penType = PEN_CURSOR;
    /** Pen Pressure if available */
    private float penPressure = 0F;
    /** Kinseam: tells the tablet pen from the mouse */
    private final AlcPenSense penSense = new AlcPenSense();
    /** Pen Tilt if available */
    private Point2D.Float penTilt = new Point2D.Float();
    /** Pen Location - if a pen is available this will be a float otherwise int */
    private Point2D.Float penLocation = new Point2D.Float();
    private static final boolean DEBUG_PEN = Boolean.getBoolean("kinseam.debugPen");
    /** Pen location has changed or not */
    private boolean penLocationChanged = true;
    //////////////////////////////////////////////////////////////
    // SHAPES
    //////////////////////////////////////////////////////////////
    /** Array list containing shapes that have been commited.
     *  Shapes in this list are generally rendered to the image buffer
     *  to improve performance */
    public ArrayList<AlcShape> shapes;
    /** Array list containing shapes currently in use by create modules */
    public ArrayList<AlcShape> createShapes;
    /** Kinseam: set while an echo brush draws, so its shapes are tagged with its own name */
    String echoBrush;
    /** Array list containing shapes currently in use by affect modules */
    public ArrayList<AlcShape> affectShapes;
    /** Array list containing shapes used as visual guides - not actual geometry */
    public ArrayList<AlcShape> guideShapes;
    /** Keeps track of the shape number of the first shape in a group for undo
        new numbers are entered on mouse presses. Correspondes to "shapes" array */
    public ArrayList<Integer> shapeGroups;
    public ArrayList<Integer> shapeGroupsSize;
    /** Full shape array of each array list */
    ArrayList[] fullShapeList = new ArrayList[3];
    /** Kinseam Live Mirror: Mirror's transforms while it is on - strokes that reach the canvas
     *  without passing through Mirror (brushes that add their own) are drawn mirrored too */
    public static volatile java.awt.geom.AffineTransform[] liveMirror;

    /** Kinseam Live Mirror: give strokes new on the canvas the mirror that is on now */
    void stampLiveMirror() {
        java.awt.geom.AffineTransform[] m = liveMirror;
        for (int i = shapes.size() - 1; i >= 0; i--) {
            AlcShape s = shapes.get(i);
            if (!s.mirrorChecked) {
                s.mirrorChecked = true;
                s.mirror = m;
            }
        }
    }
    /** Active shape list plus guides */
    ArrayList[] activeShapeList = new ArrayList[2];
    //////////////////////////////////////////////////////////////
    // IMAGE
    //////////////////////////////////////////////////////////////
    /** An image of the canvas drawn behind active shapes */
    private Image canvasImage;
    /** Image than can be drawn on the canvas */
    private BufferedImage image;
    private BufferedImage zoomedImage;
    /** Display the Image or not */
    private boolean imageDisplay = false;
    /** Position to display the image */
    private Point imageLocation = new Point(0, 0);
     /** Position to display the zoomed image */
    private Point zoomedImageLocation = new Point(0, 0);
    /** An image used to fake transparency in fullscreen mode */
    private Image transparentImage;
    //////////////////////////////////////////////////////////////
    // DISPLAY
    //////////////////////////////////////////////////////////////
    /** Record indicator on/off */
    private boolean recordIndicator = false;
    /** True while painting for an external output (Spout): hides guides and the record indicator */
    private boolean outputPass = false;
    /** Kinseam: painting into the canvas picture itself, not onto the screen */
    private boolean picturePass = false;
    /** Draw guides */
    private boolean guides = true;
    /** Graphics Envrionment - updated everytime the volatile buffImage is refreshed */
    private GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
    /** Graphics Configuration - updated everytime the volatile buffImage is refreshed */
    private GraphicsConfiguration gc = ge.getDefaultScreenDevice().getDefaultConfiguration();
    /** A Vector based canvas for full redrawing */
    VectorCanvas vectorCanvas;
    /** Previous cursor */
    Cursor oldCursor;
    /** Automatic toggling of the toolbar */
    private boolean autoToggleToolBar;
    
    /** Creates a new instance of AlcCanvas*/
    /** Kinseam: a private canvas for the Brushes panel's live preview (AlcPreviewSandbox).
     *  It is never shown: it holds the preview brush's shapes and leaves everything
     *  global alone - the frame clock, Spout, undo, songs, the toolbar. */
    final boolean sandbox;
    /** The brush the preview canvas sends its pen events to */
    AlcModule sandboxModule;
    /** Kinseam Clips: the pen pressure a clip's brush copy is fed (sandbox canvases only) */
    float sandboxPressure = -1;
    /** how suddenly the recorded pen was pressed (NaN: not from a recording) */
    private float sandboxAttack = Float.NaN;

    /** Kinseam living SVG: the recorded pen a private copy's brush asks about */
    void sandboxPen(int type, float tiltX, float tiltY, float attack) {
        penType = type;
        penTilt.x = tiltX;
        penTilt.y = tiltY;
        sandboxAttack = attack;
    }

    AlcCanvas() {
        this(false);
    }

    AlcCanvas(boolean sandbox) {
        this.sandbox = sandbox;
        currentColorSet = new ArrayList<Color>(2);
        currentColorSet.add(Color.WHITE);
        currentColorSet.add(Color.WHITE);
        currentColorIndex = 0;
        
        this.smoothing = Alchemy.preferences.smoothing;
        this.bgColor = new Color(Alchemy.preferences.bgColor);
        currentColorSet.set(currentColorIndex, new Color(Alchemy.preferences.color));
        // Kinseam: start with the last colour's transparency too
        this.alpha = AlcPreferences.prefs != null ? Math.max(0, Math.min(255, AlcPreferences.prefs.getInt("Alpha", 255))) : 255;
        // Kinseam: and the last blend mode (shown on the toolbar)
        int savedBlend = AlcPreferences.prefs != null ? AlcPreferences.prefs.getInt("Blend", BLEND_NORMAL) : BLEND_NORMAL;
        this.blend = savedBlend >= 0 && savedBlend < AlcBlend.KEYS.length ? savedBlend : BLEND_NORMAL;
        if (!sandbox) {
            AlcShape.newBlend = this.blend;
        }

        this.autoToggleToolBar = !Alchemy.preferences.paletteAttached;
        this.undoDepth = Alchemy.preferences.undoDepth;
        
        /** Holds saved swatch colors */
        swatch = new ArrayList<Color>();
        /** Keeps track of which swatch color is active */
        activeSwatchIndex = -1;

        this.addMouseListener(this);
        this.addMouseMotionListener(this);

        shapes = new ArrayList<AlcShape>(100);
        shapes.ensureCapacity(100);
        createShapes = new ArrayList<AlcShape>(25);
        createShapes.ensureCapacity(25);
        affectShapes = new ArrayList<AlcShape>(25);
        affectShapes.ensureCapacity(25);
        guideShapes = new ArrayList<AlcShape>(25);
        guideShapes.ensureCapacity(25);

        fullShapeList[0] = shapes;
        fullShapeList[1] = createShapes;
        fullShapeList[2] = affectShapes;
        
        /** Keeps track of which shapes in "shapes" array were laid down
         *  in a single mouse/pen click                                   */
        shapeGroups = new ArrayList<Integer>();
        shapeGroupsSize = new ArrayList<Integer>();
        
        activeShapeList[0] = createShapes;
        activeShapeList[1] = affectShapes;

        vectorCanvas = new VectorCanvas();

        if (!sandbox) {
            penRoute = AlcPenRoute.load(Alchemy.OS == OS_WINDOWS);
            followPenRoute();
        }

        this.setCursor(CURSOR_CROSS);
    }

    /** Kinseam: connect the tablet's driver, or let it go, as AlcPenRoute says */
    private void followPenRoute() {
        if (Alchemy.HELPER || penRoute.wantsDriver() == (pm != null)) {
            return;
        }
        if (pm != null) {
            PenManager was = pm;
            pm = null;
            was.pen.removeListener(this);
            AlcPenDriver.letGo(was, this);
            return;
        }
        // Pen tablets are optional: without the JPen library for this system the mouse still draws.
        try {
            pm = new PenManager(this);
            pm.pen.addListener(this);
            pm.pen.setFrequencyLater(200);
            AlcPenDriver.closeAtExit(pm);
            AlcPenDriver.entered(this);
        } catch (Throwable t) {
            pm = null;
            System.err.println("Kinseam: no pen tablet support here (" + t + "); the mouse still draws");
        }
    }

    /** Kinseam: Draw > Pen Input (AlcPenRoute.AUTO, INK, DRIVER) */
    void setPenInput(int choice) {
        penRoute.choose(choice);
        penRoute.keep();
        followPenRoute();
    }

    int getPenInput() {
        return penRoute == null ? AlcPenRoute.AUTO : penRoute.choice();
    }

    /** Kinseam: is the tablet's own driver connected? */
    boolean penDriverOpen() {
        return pm != null;
    }

    /** Paint the canvas as it appears on screen, minus guides and the record indicator.
     *  Used by external outputs such as Spout. */
    void paintForOutput(Graphics2D g) {
        outputPass = true;
        try {
            paintComponent(g.create());
        } finally {
            outputPass = false;
        }
    }

    /** Bitmap Canvas
     *  Draws all current shapes on top of the buffered image
     * @param g Graphics Object to draw on
     */
    @Override
    public void paintComponent(Graphics g) {
        long p0 = System.nanoTime();
        if (!outputPass) {
            shownAt = p0;
        }
        try {
            paintCanvas(g);
        } finally {
            if (!outputPass) {
                AlcFrameLog.part("screen paint (canvas)", System.nanoTime() - p0);
            }
        }
    }

    private void paintCanvas(Graphics g) {
        if (!outputPass) {
            AlcPerf.paint();
        }
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        java.awt.Rectangle visibleRect = this.getVisibleRect();
        int w = visibleRect.width;
        int h = visibleRect.height;

        // Draw the 'fake' Transparent Image
        if (Alchemy.window.isTransparent() && transparentImage != null) {
            g2.drawImage(transparentImage, 0, 0, null);

            // Draw the image if present
            if (imageDisplay && image != null) {
                Point p = getImageLocation();
               g2.drawImage(getImage(), (int)p.getX(), (int)p.getY(), null);
            }
        } else {
            // Draw the image if present
            if (imageDisplay && image != null) {
                Point p = getImageLocation();
                g2.drawImage(getImage(), (int)p.getX(), (int)p.getY(), null);
            }
            // Paint background.
            g2.setColor(new Color(bgColor.getRed(), bgColor.getGreen(), bgColor.getBlue()));
            g2.fillRect(0, 0, w, h);
            // Kinseam: live video behind the strokes, scaled to cover the canvas
            java.awt.image.BufferedImage live = liveBackground;
            if (live == null && layerMode() && imageDisplay && image != null && !(outputPass && imagePrivate)) {
                // layer mode: the texture is not inside the stroke layer, paint it here
                Point p = getImageLocation();
                g2.drawImage(getImage(), (int) p.getX(), (int) p.getY(), null);
            }
            if (live != null) {
                double sc = Math.max(w / (double) live.getWidth(), h / (double) live.getHeight());
                int lw = (int) Math.ceil(live.getWidth() * sc), lh = (int) Math.ceil(live.getHeight() * sc);
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g2.drawImage(live, (w - lw) / 2, (h - lh) / 2, lw, lh, null);
            }
        }


        if (smoothing) {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        } else {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        }

        // Kinseam puppets: one layer alone in front of the artist, lying still. The outputs go on showing everything
        if (!outputPass && !picturePass && AlcPuppets.get().layerView()) {
            AlcPuppetView.layer(g2, this, w, h);
            g2.dispose();
            return;
        }

        // Kinseam: in layer mode the strokes (committed + live) are composed once into
        // the shared stroke frame, which the screen shows and Spout sends as is
        // (effects only on my screen: the screen has a picture of its own, with them)
        java.awt.image.BufferedImage mine = outputPass ? null : AlcGpu.screenPicture(canvasImage);
        Image pic = mine != null ? mine : canvasImage;
        java.awt.image.BufferedImage sf = (mine == null && !drawUnder && layerMode() && !Alchemy.window.isTransparent()) ? strokeFrame() : null;
        if (sf != null) {
            // the new engine: laid over the plain background on all cores, then put on the screen as it is
            boolean plain = AlcInk.wanted() && liveBackground == null && !(imageDisplay && image != null);
            java.awt.image.BufferedImage flat = plain ? flat(sf) : null;
            g2.drawImage(flat != null ? flat : sf, 0, 0, null);
        }
        // Draw the flattened buffImage
        if (sf == null && canvasImage != null && !drawUnder) {
            long c0 = System.nanoTime();
            drawCanvasImage(g2, pic);
            if (!outputPass) {
                AlcFrameLog.detail("screen: canvas picture onto window", System.nanoTime() - c0);
            }
        }
        // Kinseam: with GPU effects on, the strokes being drawn are already in the picture -
        // unless the picture is older than the stroke (no frame since the pen moved): then draw
        // them here and ask the card for a new picture
        // (a frame behind while new pictures keep coming is fine - that's the card keeping up)
        boolean gpuHasLive = AlcGpuFx.liveDrawnByGpu && (AlcGpuFx.liveSig == liveSignature()
                || AlcTime.ms() - AlcGpuFx.liveFrameAt < 60);
        if (AlcGpuFx.liveDrawnByGpu && !gpuHasLive && sf == null || liveUnder() && liveSignature() != underSig) {
            requestRedraw();
        }
        if (sf == null && redraw && !gpuHasLive && !drawUnder && canvasImage != null && liveBlended()) {
            // Kinseam blend modes: a blended stroke being drawn mixes with the pixels under it,
            // which a screen surface can't give - so compose it off screen, then show that
            g2.drawImage(liveBlendFrame(pic), 0, 0, null);
        } else if (sf == null && redraw && !gpuHasLive) {
            long l0 = System.nanoTime();
            // Draw the create, affect, and guide lists
            for (AlcShape currentShape : liveOver()) {
                // Kinseam: the same drawing as everywhere else, Mirror copies included
                AlcParallel.drawShape(g2, currentShape);
            }
            if (!outputPass) {
                AlcFrameLog.detail("screen: strokes being drawn (processor)", System.nanoTime() - l0);
            }
        }

        // Draw the image on top of the current shapes
        if (drawUnder && canvasImage != null) {
            drawCanvasImage(g2, pic);
        }

        // Draw a red circle when saving a frame
        if (recordIndicator && !outputPass) {
            Ellipse2D.Double recordCircle = new Ellipse2D.Double(5, h - 12, 7, 7);
            g2.setColor(Color.RED);
            g2.fill(recordCircle);
        }


        // Draw the guides as required
        if (guides && !outputPass) {
            for (int i = 0; i < guideShapes.size(); i++) {
                AlcShape currentShape = guideShapes.get(i);
                // LINE
                if (currentShape.style == STYLE_STROKE) {
                    //g2.setStroke(new BasicStroke(currentShape.lineWidth, BasicStroke.CAP_SQUARE, BasicStroke.JOIN_BEVEL));
                    g2.setStroke(new BasicStroke(currentShape.lineWidth, BasicStroke.CAP_ROUND, BasicStroke.JOIN_BEVEL));
                    g2.setColor(currentShape.color);
                    g2.draw(currentShape.path());
                // SOLID
                } else {
                    g2.setColor(currentShape.color);
                    g2.fill(currentShape.path());
                }
            }
        }

        // Kinseam: the stroke outline, on screen only (View > Stroke Outline, the O key)
        if (!outputPass) {
            AlcOutline.paintCanvas(g2, this);
        }
        if (!outputPass && !picturePass) {
            AlcPuppetView.over(g2, this);
        }

        g2.dispose();

    // Hints that don't seem to offer any extra performance on OSX
    //g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_SPEED);
    //g2.setRenderingHint(RenderingHints.KEY_ALPHA_INTERPOLATION, RenderingHints.VALUE_ALPHA_INTERPOLATION_SPEED);
    }

    //////////////////////////////////////////////////////////////
    // CANVAS FUNCTIONALITY
    //////////////////////////////////////////////////////////////
    /** Kinseam puppets: the stroke being drawn lies under other layers: the picture of the canvas has it, in its place */
    boolean liveUnder() {
        return !sandbox && !(createShapes.isEmpty() && affectShapes.isEmpty()) && AlcPuppets.get().under();
    }

    /** the strokes being drawn as the last picture has them */
    private long underSig;

    /** Kinseam: the strokes being drawn, as they are laid over the picture of the canvas */
    java.util.List<AlcShape> liveOver() {
        if (!sandbox) {
            return AlcPuppets.get().over(this);
        }
        java.util.List<AlcShape> l = new ArrayList<AlcShape>(createShapes);
        l.addAll(affectShapes);
        return l;
    }

    /** Kinseam: a fingerprint of the strokes being drawn right now - changes whenever one grows */
    long liveSignature() {
        long sig = 17;
        for (int j = 0; j < activeShapeList.length; j++) {
            java.util.List<?> list = activeShapeList[j];
            sig = sig * 31 + list.size();
            for (int i = 0; i < list.size(); i++) {
                AlcShape s = (AlcShape) list.get(i);
                sig = sig * 31 + System.identityHashCode(s);
                sig = sig * 31 + s.changes;
            }
        }
        return sig;
    }

    /** Redraw the canvas */
    /** Kinseam: counts full redraws, so outputs (Spout) know shapes changed in place */
    volatile int fullRedraws = 0;

    public void redraw() {
        if (sandbox) {
            return;
        }
        redraw(false);
    }

    /** Redraw the canvas
     *  @param fullRedraw   Specify if the full set of vector shapes should be redrawn
     *                  or just add the new shape to the existing buffer image
     */
    public void redraw(boolean fullRedraw) {
        if (sandbox) {
            return;
        }
        frameSerial++;
        if (fullRedraw) {
            fullRedraws++;
            if (!useBase) {
                // someone outside the frame clock may have changed shapes in place: start the cache again
                baseCount = 0;
                dropRunLayers();
            }
        }
        applyAffects();
        if (redraw) {
            if (fullRedraw) {
                long t0 = System.nanoTime();
                // If the window is transparent
                if (Alchemy.window.isTransparent()) {
                    canvasImage = renderCanvas(true, true);
                } else {
                    canvasImage = renderCanvas(true);
                }
                long took = System.nanoTime() - t0;
                AlcPerf.render(took);
                // Kinseam brush cost: learn what a unit of drawing costs on this computer (every 10th frame)
                if (++costFrames % 10 == 0) {
                    AlcCost.learn(took / 1e6f, movingUnits());
                }
            }
            if (fullRedraw || !penDown) {
                this.repaint();
            } else {
                showStroke();
            }
            // Something has happened on the canvas and the user is still active
            canvasChanged = true;
        }
    }

    /** Kinseam: when the canvas was last put on the screen (or asked to be), ns */
    private long shownAt;
    /** the stroke being drawn moved on, and the screen hasn't shown it yet: the next frame does */
    private boolean strokeOwed;

    /**
     * Show the stroke being drawn. A pen reports 200 to 300 times a second: painting the screen for each of them
     * took all of the event thread's time for a wide stroke, and everything else (Clear too) had to wait behind it.
     * So: at once if the last picture is a frame old, or else with the next frame.
     */
    private void showStroke() {
        long now = System.nanoTime();
        if (AlcFrameClock.DISABLED || AlcTime.isVirtual() || now - shownAt >= 1000000000L / Math.max(10, maxFps)) {
            shownAt = now;
            repaint();
        } else {
            strokeOwed = true;
            AlcFrameClock.get().canvasNeedsFrame();
        }
    }

    /** Force the canvas to redraw regardless of the current redraw setting */
    public void forceRedraw() {
        if (sandbox) {
            return;
        }
        this.setRedraw(true);
        this.redraw(true);
        this.setRedraw(false);
    }

    /** Set the canvas redraw state
     * @param redraw    Redraw state 
     */
    public void setRedraw(boolean redraw) {
        this.redraw = redraw;
    }

    /** Get the canvas redraw state
     * @return  Redraw state on or off
     */
    public boolean isRedraw() {
        return redraw;
    }

    /** Set the draw under state to draw under existing shapes 
     * @param drawUnder
     */
    void setDrawUnder(boolean drawUnder) {
        if (!sandbox && drawUnder != this.drawUnder) {
            AlcHistory.overChanged(this.drawUnder, drawUnder);
        }
        this.drawUnder = drawUnder;
        updateCanvasImage(true);
    }

    /** Get the draw under state
     * @return 
     */
    boolean getDrawUnder() {
        return this.drawUnder;
    }

    /** Update the canvasImage with transparency if required 
     * 
     * @param transparency
     */
    void updateCanvasImage(boolean transparency) {
        canvasImage = renderCanvas(true, true);
    }

    /** Set Smoothing (AntiAliasing) on or off
     * @param smoothing     Smoothing on or off
     */
    void setSmoothing(boolean smoothing) {
        this.smoothing = smoothing;
        if (redraw) {
            this.redraw(true);
        // If redraw is off, just update the canvas image
        } else {
            canvasImage = renderCanvas(true);
        }
    }

    /** Get Antialiasing
     * @return 
     */
    boolean isSmoothing() {
        return this.smoothing;
    }

    /** Return if there has been activity on the canvas since the last time the timer checked */
    boolean canvasChanged() {
        return this.canvasChanged;
    }

    /** Reset the activity flag - called by the timer */
    void resetCanvasChanged() {
        this.canvasChanged = false;
    }
    //////////////////////////////////////////////////////////////
    // PEN EVENTS
    //////////////////////////////////////////////////////////////
    /** Turn on/off mouse/pen events being sent to modules
     * @param events 
     */
    public void setEvents(boolean events) {
        this.events = events;
    }

    /** Turn on/off mouse/pen events  being sent to create modules
     * @param createEvents 
     */
    public void setCreateEvents(boolean createEvents) {
        this.createEvents = createEvents;
    }

    /** Turn on/off mouse/pen events  being sent to affect modules
     * @param affectEvents 
     */
    public void setAffectEvents(boolean affectEvents) {
        this.affectEvents = affectEvents;
    }

    /** Pen (or mouse) down or up
     * @return  The state of the pen or mouse
     */
    public boolean isPenDown() {
        return penDown;
    }

    /** Pen (or mouse) down or up
     * @return  The state of the pen or mouse
     */
    public boolean isMouseDown() {
        return penDown;
    }

    /** Kinseam: how suddenly the pen was pressed since this was last asked, 0..1 (-1: no tablet has said) */
    public float takePenAttack() {
        if (sandbox && !Float.isNaN(sandboxAttack)) {
            float a = sandboxAttack;
            sandboxAttack = -1;
            return a;
        }
        float a = penType == PEN_CURSOR ? -1 : penSense.attack();
        if (!sandbox && a >= 0) {
            AlcLiving.attack(a);
        }
        return a;
    }

    /** Kinseam: which way the pen leans, radians clockwise from straight up (NaN: a mouse, or a pen standing up) */
    public float getPenLean() {
        return penType == PEN_CURSOR ? Float.NaN : AlcPenSense.lean(penTilt.x, penTilt.y);
    }

    /** Kinseam: the hardest a tablet pen has pressed since Kinseam opened, 0..1 (0: none has drawn yet) */
    float hardestPress() {
        return penSense.hardest();
    }

    /** Kinseam: the most a tablet pen has leaned in a stroke since Kinseam opened, radians (0: none has) */
    float hardestTilt() {
        return mostTilt;
    }

    /** Kinseam: the tablet's driver is there but turned Kinseam away, and Windows doesn't report the pen either */
    boolean penRefused() {
        return inkAt == 0 && pm != null && AlcPenDriver.refused(pm);
    }

    /** Get the pen pressure (if available)
     * @return
     */
    public float getPenPressure() {
        if (sandbox && sandboxPressure >= 0) {
            return sandboxPressure;
        }
        if (!sandbox && AlcSongs.get().isFeeding()) {
            return AlcSongs.get().feedPressure();
        }
        return penPressure;
    }

    /** Pen Tilt  if available 
     * @return  Point2D.Float with tilt information
     */
    public Point2D.Float getPenTilt() {
        return penTilt;
    }

    /** Pen Location as a new Point2D.Float object. <br>
     *  If a pen tablet is available, this method will return more accurate
     *  information on the pen location than the standard {@link MouseEvent}
     * @return  Point2D.Float with pen location information
     */
    public Point2D.Float getPenLocation() {
        return sandbox ? new Point2D.Float(penLocation.x, penLocation.y) : AlcPuppets.get().toPart(penLocation.x, penLocation.y);
    }

    /** Kinseam puppets: where the audience sees the pen (getPenLocation is where the brush draws: on its part, at rest) */
    Point2D.Float penOnShow() {
        return AlcPuppets.get().shown(penLocation.x, penLocation.y);
    }

    /** Set the pen location - set internally by mouse events */
    private void setPenLocation(MouseEvent event) {
        if (sandbox || AlcSongs.get().isFeeding() || AlcGeometry.replaying) {
            // a song is playing: the pen is where the recording says
            penLocation.x = event.getX();
            penLocation.y = event.getY();
            penLocationChanged = true;
            return;
        }
        // Kinseam: after the tablet pen was used, the mouse still moves the pen location
        // (otherwise brushes that follow the pen, like Pulse Shapes, stop at the last pen point)
        if (penType != PEN_CURSOR) {
            float dx = event.getX() - penLocation.x, dy = event.getY() - penLocation.y;
            if (penSense.mouse(dx, dy, System.nanoTime() / 1000000)) {
                // the tablet pen isn't where the mouse is: it's the mouse drawing now
                // (the tablet switches back the moment the pen comes near it again)
                penType = PEN_CURSOR;
                penPressure = 0;
            } else if (Math.abs(dx) > AlcPenSense.NEAR || Math.abs(dy) > AlcPenSense.NEAR) {
                // a fast stroke: the pointer is ahead of the tablet's report. It is still the pen, and keeps its pressure
                penLocation.x = event.getX();
                penLocation.y = event.getY();
            }
        }
        if (penType == PEN_CURSOR) {
            penLocation.x = event.getX();
            penLocation.y = event.getY();
        //System.out.println("Mouse: " + penLocation + " " + penLocationChanged);
        }
    }

    // ---- Kinseam: hold Shift while drawing to keep the line straight - across, up/down or at 45 degrees
    private float anchorX, anchorY;
    private volatile boolean shiftHeld;
    private static final int NO_DIR = 99;
    private int snapDir = NO_DIR;   // the direction is picked once the pen has moved a little, then kept

    /** The point moved onto the nearest of the 8 directions (every 45 degrees) from where the stroke began */
    private float[] snap(float x, float y) {
        float dx = x - anchorX, dy = y - anchorY;
        if (snapDir == NO_DIR) {
            if (dx * dx + dy * dy < 20 * 20) {
                return new float[]{anchorX, anchorY};   // not far enough to tell the direction yet
            }
            snapDir = (int) Math.round(Math.atan2(dy, dx) / (Math.PI / 4));   // -4..4
        }
        int dir = snapDir;
        float sx = (float) Math.round(Math.cos(dir * Math.PI / 4)), sy = (float) Math.round(Math.sin(dir * Math.PI / 4));
        if (sx == 0) {
            return new float[]{anchorX, y};          // straight up or down
        }
        if (sy == 0) {
            return new float[]{x, anchorY};          // straight across
        }
        float t = (dx * sx + dy * sy) / 2f;          // 45 degrees
        return new float[]{anchorX + t * sx, anchorY + t * sy};
    }

    // ---- Kinseam: Steady Hand - the pen point and pressure steadied before any brush sees them
    // (one filter for the tablet's own reports, one for the mouse events the brushes are given)
    private AlcSteady.Stroke steadyMouse, steadyPen;
    private boolean steadyPressureStarted, steadyCatchingUp;

    /** steadying applies: a hand drawing live (not a song, a replay, a traced shape or the test canvas) */
    private boolean steadying() {
        return !sandbox && !AlcSongs.get().isFeeding() && !AlcAutoDraw.get().isReplaying() && !AlcGeometry.replaying;
    }

    /** the event the brushes see, steadied (Shift's straight line is already steady: it's left alone) */
    private MouseEvent steady(MouseEvent e) {
        if (steadyCatchingUp || steadyMouse == null || !steadyMouse.on() || shiftHeld || !steadying()) {
            return e;
        }
        float[] c = steadyMouse.move(e.getX(), e.getY(), System.nanoTime());
        int x = Math.round(c[0]), y = Math.round(c[1]);
        if (x == e.getX() && y == e.getY()) {
            return e;
        }
        return new MouseEvent(e.getComponent(), e.getID(), e.getWhen(), e.getModifiersEx(),
                x, y, e.getClickCount(), e.isPopupTrigger(), e.getButton());
    }

    /** With Shift held, the event the brushes see is moved onto the straight line */
    private MouseEvent constrain(MouseEvent e) {
        if (AlcSongs.get().isFeeding() || AlcAutoDraw.get().isReplaying() || !penDown) {
            return e;
        }
        boolean was = shiftHeld;
        shiftHeld = e.isShiftDown();
        if (!shiftHeld) {
            return e;
        }
        if (!was) {
            // Shift pressed part way through: the straight line starts from here
            anchorX = e.getX();
            anchorY = e.getY();
            snapDir = NO_DIR;
        }
        float[] c = snap(e.getX(), e.getY());
        return new MouseEvent(e.getComponent(), e.getID(), e.getWhen(), e.getModifiersEx(),
                Math.round(c[0]), Math.round(c[1]), e.getClickCount(), e.isPopupTrigger(), e.getButton());
    }

    /** Has the pen location changed - useful for filtering out repeats
     * @return Boolean indicating if the pen location has changed or not
     */
    public boolean isPenLocationChanged() {
        return penLocationChanged;
    }

    /** The type of pen being used
     * @return  {@link AlcConstants#PEN_STYLUS}, {@link AlcConstants#PEN_ERASER}, {@link AlcConstants#PEN_CURSOR} or ZERO for unknown
     */
    public int getPenType() {
        if (!sandbox && AlcSongs.get().isFeeding()) {
            return AlcSongs.get().feedPenType();
        }
        return penType;
    }

    /** Set the pen type - Default is PEN_CURSOR: what the JPen pen tablet library says it is */
    private void setPenType() {
        if (pm != null) {
            kindSays(pm.pen.getKind().getType());
        }
    }

    void kindSays(PKind.Type kindType) {
        if (kindType == PKind.Type.CURSOR && penType != PEN_CURSOR && penSense.drawing()) {
            return;   // Kinseam: the tablet was quiet for a moment. The stroke is the pen's to its end
        }
        switch (kindType) {
            case CUSTOM:
                penType = 0;
                break;
            case STYLUS:
                currentColorIndex = 0;
                if(!alphaLocked){
                    setAlpha(currentAlphaSet[currentColorIndex]);
                }
                setColor(currentColorSet.get(currentColorIndex));                    
                if (Alchemy.toolBar != null) {
                    Alchemy.toolBar.refreshColorButton();
                }
                penType = PEN_STYLUS;
                break;
            case ERASER:
                currentColorIndex = 1;
                if(!alphaLocked){
                    setAlpha(currentAlphaSet[currentColorIndex]);
                }
                setColor(currentColorSet.get(currentColorIndex));
                if (Alchemy.toolBar != null) {
                    Alchemy.toolBar.refreshColorButton();
                }
                penType = PEN_ERASER;
                break;
            case CURSOR:
                penType = PEN_CURSOR;
        }
    }

    /** Resize the canvas - called when the window is resized
     * @param windowSize    The new window size
     */
    public void resizeCanvas(Dimension windowSize) {
        // Allow for the left hand toolbar if in 'simple' mode
        int x = 0;
        if (Alchemy.preferences.simpleToolBar) {
            x = Alchemy.toolBar.toolBarWidth;
            windowSize.width -= Alchemy.toolBar.toolBarWidth;
        }
        // Kinseam: Fit Window, or a fixed canvas size in the middle of the window (View > Canvas Size)
        int[] b = AlcCanvasSize.bounds(x, windowSize.width, windowSize.height);
        this.setBounds(b[0], b[1], b[2], b[3]);
    }

    /** Clear all shapes and then redraws the canvas */
    public void clear() {
        if (sandbox) {
            shapes.clear();
            createShapes.clear();
            affectShapes.clear();
            guideShapes.clear();
            return;
        }
        AlcInputLog.cleared();
        AlcShowLog.note("Clear (" + shapes.size() + " shapes)");
        AlcHistory.clearing(this);
        AlcSongs.get().cleared();
        AlcLayerLimit.get().cleared();
        AlcEchoes.get().forget();
        AlcTint.forgetAll();
        shapes.clear();
        createShapes.clear();
        affectShapes.clear();
        guideShapes.clear();
        // Kinseam: the graphics card shows its last finished frame while it draws the next -
        // after Clear that frame still has the old strokes, so it must not be shown
        AlcGpu.forgetFrame();
        AlcClips.get().cleared();
        AlcLiving.get().cleared();

        this.canvasImage = null;
        frameSerial++;
        if (imageDisplay && image != null) {
            canvasImage = renderCanvas(true);
        }

        if (redraw) {
            // If a session is loaded then make sure to redraw it below
            if (Alchemy.session.pdfReadPage == null) {
                this.redraw(false);
            } else {
                this.redraw(true);
            }
        // Redraw to clear the screen even if redrawing is off
        } else {
            forceRedraw();
        }
        // Pass this on to the currently selected modules
        Alchemy.plugins.creates[Alchemy.plugins.currentCreate].cleared();

        if (Alchemy.plugins.hasCurrentAffects()) {
            for (int i = 0; i < Alchemy.plugins.currentAffects.length; i++) {
                if (Alchemy.plugins.currentAffects[i]) {
                    Alchemy.plugins.affects[i].cleared();
                }
            }
        }
        // Now is a good time to clean up memory (beside the drawing: the next stroke doesn't wait for it)
        AlcTidy.soon();
    }

    /** Set the cursor temporarily - can be restored with {@link #restoreCursor()}
     * @param cursor    New temp cursor
     */
    public void setTempCursor(Cursor cursor) {
        if (oldCursor == null) {
            oldCursor = this.getCursor();
            this.setCursor(cursor);
        }
    }

    /** Restore the cursor */
    public void restoreCursor() {
        if (oldCursor != null) {
            this.setCursor(oldCursor);
            oldCursor = null;
        }
    }

    /** Apply affects to the current shape and redraw the canvas */
    private void applyAffects() {
        if (Alchemy.plugins.hasCurrentAffects()) {
            for (int i = 0; i < Alchemy.plugins.currentAffects.length; i++) {
                if (Alchemy.plugins.currentAffects[i]) {
                    Alchemy.plugins.affects[i].affect();
                }
            }
        }
    }

    /** Commit all shapes to the main {@link #shapes} array and render the image buffer */
    public void commitShapes() {
        if (sandbox) {
            shapes.addAll(createShapes);
            shapes.addAll(affectShapes);
            createShapes.clear();
            affectShapes.clear();
            return;
        }
        // Kinseam Live Mirror: these strokes went through Mirror already (or it was off)
        String brushName = echoBrush != null ? echoBrush : Alchemy.plugins != null && Alchemy.plugins.currentCreate >= 0
                ? Alchemy.plugins.creates[Alchemy.plugins.currentCreate].getName() : null;
        String costName = costName(brushName);
        for (AlcShape s : createShapes) {
            s.mirrorChecked = true;
            if (s.brush == null) {
                s.brush = brushName;
            }
            if (s.costName == null) {
                s.costName = costName;
            }
            if (s.drawn == null) {
                s.drawn = AlcLiving.latestOf(s.brush);   // made by something the brush listens to (a beat)
            }
        }
        for (AlcShape s : affectShapes) {
            s.mirrorChecked = true;
        }
        // Add the createShapes and affectShapes to the main array
        // Add to the bottom if drawUnder is on
        if (drawUnder) {
            shapes.addAll(0, createShapes);
            shapes.addAll(0, affectShapes);
            // Refresh the canvasImage after the shapes have been added
            // to keep the ordering correct
            createShapes.clear();
            affectShapes.clear();
            canvasImage = renderCanvas(true, true);

        // Otherwise add to the top
        } else {
            // If the window is transparent
            if (Alchemy.window.isTransparent()) {
                canvasImage = renderCanvas(true, true);
            } else {
                canvasImage = liftedPicture();
            }
            AlcGpu.strokesLifted(liveOver());   // (none that lie under others: the picture has them)
            shapes.addAll(createShapes);
            shapes.addAll(affectShapes);
            createShapes.clear();
            affectShapes.clear();
        }

        // Tell the modules the shapes have been commited
        if (Alchemy.plugins.currentCreate >= 0) {
            Alchemy.plugins.creates[Alchemy.plugins.currentCreate].commited();
        }
        if (Alchemy.plugins.hasCurrentAffects()) {
            for (int i = 0; i < Alchemy.plugins.currentAffects.length; i++) {
                if (Alchemy.plugins.currentAffects[i]) {
                    Alchemy.plugins.affects[i].commited();
                }
            }
        }
    }

    /** Is this the whole canvas, drawn at a lower resolution (Performance)? Not a picture from before the canvas changed size */
    private static boolean drawnSmaller(BufferedImage p, java.awt.Rectangle canvas) {
        float s = p.getWidth() / (float) Math.max(1, canvas.width);
        return p.getWidth() < canvas.width && s >= 0.35f && Math.abs(canvas.height * s - p.getHeight()) <= 1.5f;
    }

    /** is this finished stroke still on the canvas (not undone)? Asked about the newest ones, so from the end */
    boolean holds(AlcShape s) {
        s = s.reverseOf != null ? s.reverseOf : s;
        for (int i = shapes.size() - 1; i >= 0; i--) {
            if (shapes.get(i) == s) {
                return true;
            }
        }
        return false;
    }

    /**
     * Kinseam: the picture as the pen lifts: the one there is, with the finished stroke added. On the see-through
     * layer (Spout's Transparent, live video behind) every stroke used to be drawn again here, on one core.
     */
    Image liftedPicture() {
        if (liveUnder()) {
            requestRedraw();
            return canvasImage != null ? canvasImage : renderCanvas(true);   // it is in there already
        }
        if (!layerMode()) {
            return renderCanvas(false);
        }
        java.awt.Rectangle v = getVisibleRect();
        BufferedImage now = canvasImage instanceof BufferedImage ? (BufferedImage) canvasImage : null;
        boolean fits = now != null && now.getColorModel().hasAlpha()
                && (now.getWidth() == v.width && now.getHeight() == v.height || drawnSmaller(now, v));
        if (!fits || !reuseBuffers) {
            return renderCanvas(true);   // no picture to add to: all of them, on every core
        }
        frameSerial++;
        BufferedImage next = reusable(v.width, v.height, true);
        Graphics2D g = next.createGraphics();
        try {
            quality(g);
            g.setComposite(java.awt.AlphaComposite.Src);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(now, 0, 0, v.width, v.height, null);
            g.setComposite(java.awt.AlphaComposite.SrcOver);
            for (AlcShape s : liveOver()) {
                AlcParallel.drawShape(g, s);
            }
        } finally {
            g.dispose();
        }
        AlcGpu.screenLifted(now, next, this, liveOver());
        return next;
    }

    /** Get a normalized array of shapes with the top-left corner set to 0,0
     *  and the size set to the given value
     *
     * @param inputShapes   The shapes to normalize
     * @param size          The size to scale the shapes to
     * @return              The normailzed array list of shapes
     */
    public ArrayList<AlcShape> normailzeShapes(ArrayList<AlcShape> inputShapes, int size){
        ArrayList<AlcShape> outputShapes = new ArrayList<AlcShape>(inputShapes.size());

        for (AlcShape shape : inputShapes) {

            // Scale to size
            Rectangle bounds = shape.getBounds();
            // Figure out the longest side
            int longestSize = (bounds.width > bounds.height) ? bounds.width : bounds.height;
            // Create the scaling factor
            double scale = (float) size / longestSize;
            AffineTransform scaleTransform = new AffineTransform();
            scaleTransform.scale(scale, scale);
            GeneralPath gp = (GeneralPath) shape.getPath().createTransformedShape(scaleTransform);
            bounds = gp.getBounds();

            // Reset to 0, 0
            AffineTransform transform = new AffineTransform();
            transform.translate(0 - bounds.x, 0 - bounds.y);
            GeneralPath transformedPath = (GeneralPath) gp.createTransformedShape(transform);
            outputShapes.add(shape.customClone(transformedPath));
        }


        return outputShapes;
    }

    //////////////////////////////////////////////////////////////
    // SHAPES
    //////////////////////////////////////////////////////////////
    /** Check if there are {@link #shapes} available
     * @return True if there are shapes available, else false
     */
    public boolean hasShapes(){
        return shapes.size() > 0;
    }

    /** Returns the most recently added shape
     * @return The current shape
     */
    public AlcShape getCurrentShape() {
        if (shapes.size() > 0) {
            return shapes.get(shapes.size() - 1);
        } else {
            return null;
        }
    }

    /** Sets the most recently added shape
     * @param shape (@link AlcShape} to become the current shape
     */
    public void setCurrentShape(AlcShape shape) {
        if (shapes.size() > 0) {
            shapes.set(shapes.size() - 1, shape);
        }
    }

    /** Removes the most recently added shape */
    public void removeCurrentShape() {
        if (shapes.size() > 0) {
            shapes.remove(shapes.size() - 1);
        }
    }
    /** Removes a shape */
    public void removeShape(int s) {
        if (shapes.size() > 0 && s<shapes.size()) {
            shapes.remove(s);
        }
    }
    
    /** True while a stroke has an Undo start but no size yet */
    private boolean strokeOpen() {
        return shapeGroups != null && shapeGroups.size() > shapeGroupsSize.size();
    }

    /**
     * Put in a shape that isn't part of the stroke being drawn (a clip's stroke): before that
     * stroke, so stroke Undo keeps taking exactly the stroke's own shapes.
     */
    void addOutsideStroke(AlcShape s) {
        int idx = shapes.size();
        if (strokeOpen()) {
            if (!drawUnder) {   // drawing under puts the stroke at the bottom: then go on top
                idx = Math.min(shapeGroups.get(shapeGroups.size() - 1), idx);
            }
            lastShapesSize++;
        }
        shapes.add(idx, s);
        if (shapeGroups != null) {
            for (int g = 0; g < shapeGroups.size(); g++) {
                if (shapeGroups.get(g) >= idx) {
                    shapeGroups.set(g, shapeGroups.get(g) + 1);
                }
            }
        }
    }

    /**
     * Put in a shape that belongs with the shape at idx (Ghosts' copies): it goes in that shape's
     * stroke, so Undo takes them together and Redo puts them back together.
     */
    public void addWithShape(int idx, AlcShape s) {
        shapes.add(idx, s);
        if (shapeGroups == null) {
            return;
        }
        int done = Math.min(shapeGroups.size(), shapeGroupsSize.size());
        for (int g = 0; g < shapeGroups.size(); g++) {
            int start = shapeGroups.get(g);
            if (start > idx) {
                shapeGroups.set(g, start + 1);
            } else if (g < done && idx < start + shapeGroupsSize.get(g)) {
                shapeGroupsSize.set(g, shapeGroupsSize.get(g) + 1);
            }
        }
        if (strokeOpen()) {
            lastShapesSize++;   // a stroke being drawn now doesn't count it
        }
    }

    /**
     * Put a shape right under (or above) another one, in the same stroke: one being drawn, or one on the
     * canvas already. False if that one isn't here.
     */
    public boolean addBeside(AlcShape near, AlcShape s, boolean above) {
        int i = createShapes.indexOf(near);
        if (i >= 0) {
            createShapes.add(above ? i + 1 : i, s);
            return true;
        }
        i = shapes.lastIndexOf(near);
        if (i < 0) {
            return false;
        }
        s.brush = near.brush;
        s.costName = near.costName;
        s.mirrorChecked = near.mirrorChecked;
        s.drawn = near.drawn;
        if (near.drawn != null && near.drawn.part != null) {
            s.carryOn(near.getCarry(), near.getFade());
        } else {
            s.setCarry(near.getCarry());
        }
        addWithShape(i, s);
        if (!sandbox) {
            AlcLayerLimit.get().joined(near, s);
        }
        if (above) {
            shapes.set(i, near);
            shapes.set(i + 1, s);
        }
        return true;
    }

    /** Take out a shape that isn't part of the stroke being drawn, keeping stroke Undo in step */
    boolean removeOutsideStroke(AlcShape s) {
        int idx = -1;
        for (int i = shapes.size() - 1; i >= 0; i--) {
            if (shapes.get(i) == s) {
                idx = i;
                break;
            }
        }
        if (idx < 0) {
            return false;
        }
        shapes.remove(idx);
        if (shapeGroups != null) {
            int done = Math.min(shapeGroups.size(), shapeGroupsSize.size());
            java.util.ArrayList<Integer> starts = new java.util.ArrayList<Integer>(), sizes = new java.util.ArrayList<Integer>();
            for (int g = 0; g < shapeGroups.size(); g++) {
                int start = shapeGroups.get(g);
                int size = g < done ? shapeGroupsSize.get(g) : -1;
                if (size >= 0 && idx >= start && idx < start + size) {
                    size--;   // it was counted in an older stroke (shouldn't happen): shrink that stroke
                    if (size == 0) {
                        continue;
                    }
                } else if (idx < start) {
                    start--;
                }
                starts.add(start);
                if (size >= 0) {
                    sizes.add(size);
                }
            }
            shapeGroups.clear();
            shapeGroups.addAll(starts);
            shapeGroupsSize.clear();
            shapeGroupsSize.addAll(sizes);
            if (strokeOpen()) {
                lastShapesSize--;
            }
        }
        return true;
    }

    /** Removes the most recently added group of shapes which were
     *  laid down in a single mouse/pen event                      */
    public boolean removeShapeGroup(){
        
        if (!shapes.isEmpty()){
           int i = 0;
           while(i<shapeGroupsSize.get(shapeGroupsSize.size()-1)){
              removeShape(shapeGroups.get(shapeGroups.size()-1)); 
              i++;
           }
           i = 0;
           while(i<shapeGroups.size()){
               if(shapeGroups.get(i)>shapeGroups.get(shapeGroups.size()-1)){
               shapeGroups.set(i, shapeGroups.get(i)-shapeGroupsSize.get(shapeGroupsSize.size()-1));
               }
               i++;
           }
           redraw(true);
        
           shapeGroups.remove(shapeGroups.size()-1);
           shapeGroupsSize.remove(shapeGroupsSize.size()-1);        
        }
        if(shapes.isEmpty()){
            return(true);
        }else{
            return(false);
        }
            
    }
    
    /** Adds the current color, to the swatch array, sets it active */
    public void addCurrentColorToSwatch(){
        swatch.add(activeSwatchIndex+1, new Color(currentColorSet.get(currentColorIndex).getRed(),
                                                  currentColorSet.get(currentColorIndex).getGreen(),
                                                  currentColorSet.get(currentColorIndex).getBlue(),
                                                  currentAlphaSet[currentColorIndex]));
        activeSwatchIndex+=1;
    }

    //////////////////////////////////////////////////////////////
    // CREATE SHAPES
    //////////////////////////////////////////////////////////////
    /** Check if there are {@link #createShapes} available
     * @return True if there are create shapes available, else false
     */
    public boolean hasCreateShapes(){
        return createShapes.size() > 0;
    }

    /** Returns the most recently added create shape
     * @return The current create shape
     */
    public AlcShape getCurrentCreateShape() {
        if (createShapes.size() > 0) {
            return createShapes.get(createShapes.size() - 1);
        }
        return null;
    }

    /** Sets the most recently added create shape
     * @param shape     (@link AlcShape} to become the current create shape
     */
    public void setCurrentCreateShape(AlcShape shape) {
        if (createShapes.size() > 0) {
            createShapes.set(createShapes.size() - 1, shape);
        } else {
            createShapes.add(shape);
        }
    }

    /** Removes the most recently added create shape */
    public void removeCurrentCreateShape() {
        if (createShapes.size() > 0) {
            createShapes.remove(createShapes.size() - 1);
        }
    }

    /** Commit all create shapes to the main shapes array */
    public void commitCreateShapes() {
        canvasImage = renderCanvas(false);
        for (int i = 0; i < createShapes.size(); i++) {
            shapes.add(createShapes.get(i));
        }
        createShapes.clear();
    }

    //////////////////////////////////////////////////////////////
    // AFFECT SHAPES
    //////////////////////////////////////////////////////////////
    /** Check if there are {@link #affectShapes} available
     * @return True if there are affect shapes available, else false
     */
    public boolean hasAffectShapes(){
        return affectShapes.size() > 0;
    }

    /** Returns the most recently added affect shape
     * @return The current create shape
     */
    public AlcShape getCurrentAffectShape() {
        if (affectShapes.size() > 0) {
            return affectShapes.get(affectShapes.size() - 1);
        } else {
            return null;
        }
    }

    /** Sets the most recently added affect shape
     * @param shape     (@link AlcShape} to become the current affect shape
     */
    public void setCurrentAffectShape(AlcShape shape) {
        if (affectShapes.size() > 0) {
            affectShapes.set(affectShapes.size() - 1, shape);
        } else {
            affectShapes.add(shape);
        }
    }

    /** Removes the most recently added affect shape */
    public void removeCurrentAffectShape() {
        if (affectShapes.size() > 0) {
            affectShapes.remove(affectShapes.size() - 1);
        }
    }

    /** Commit all affect shapes to the main shapes array */
    public void commitAffectShapes() {
        if (sandbox) {
            shapes.addAll(affectShapes);
            affectShapes.clear();
            return;
        }
        canvasImage = renderCanvas(false);

        for (int i = 0; i < affectShapes.size(); i++) {
            shapes.add(affectShapes.get(i));
        }
        affectShapes.clear();
    }

    //////////////////////////////////////////////////////////////
    // GUIDE SHAPES
    //////////////////////////////////////////////////////////////
    /** Returns the most recently added guide shape
     * @return The current guide shape
     */
    public AlcShape getCurrentGuideShape() {
        if (guideShapes.size() > 0) {
            return guideShapes.get(guideShapes.size() - 1);
        } else {
            return null;
        }
    }

    /** Sets the most recently added guide shape
     * @param shape     Shape to become the current guide shape
     */
    public void setCurrentGuideShape(AlcShape shape) {
        if (guideShapes.size() > 0) {
            guideShapes.set(guideShapes.size() - 1, shape);
        }
    }

    /** Removes the most recently added guide shape */
    public void removeCurrentGuideShape() {
        if (guideShapes.size() > 0) {
            guideShapes.remove(guideShapes.size() - 1);
        }
    }

    //////////////////////////////////////////////////////////////
    // SHAPE/COLOR SETTINGS
    //////////////////////////////////////////////////////////////
    /** Get the current color
     * @return      The current color
     */
    public Color getColor() {
            return currentColorSet.get(currentColorIndex);
    }

    /** Set the current color
     * @param color
     */
    public void setColor(Color color) {
        if (sandbox) {
            currentColorSet.set(currentColorIndex, new Color(color.getRed(), color.getGreen(), color.getBlue()));
            return;
        }
        AlcSongs.get().color(color);
        try {
            previousColor = currentColorSet.get(currentColorIndex);
            currentColorSet.set(currentColorIndex, new Color(color.getRed(), color.getGreen(), color.getBlue()));
            if(!alphaLocked){
                currentAlphaSet[currentColorIndex] = alpha;
            }

            if (Alchemy.preferences.paletteAttached || Alchemy.preferences.simpleToolBar) {
                Alchemy.toolBar.refreshColorButton();
            }
            rememberColours();
            fireColourListeners();
        } catch (IllegalArgumentException ex) {
            // Ignore the color out of range exception caused by out of bounds slider settings
        }
    }

    // ---- Kinseam: the two colours (colour square + second colour) for brushes with Start and End colours
    private final java.util.List<Runnable> colourListeners = new java.util.concurrent.CopyOnWriteArrayList<Runnable>();
    private boolean colourFirePending;

    /** The second colour beside the colour square (W swaps them) - brushes use it as their End colour */
    public Color getSecondColor() {
        return AlcTwoColour.second();
    }

    public void setSecondColor(Color c) {
        if (sandbox) {
            AlcTwoColour.sandboxSecond = new Color(c.getRed(), c.getGreen(), c.getBlue());
            return;
        }
        AlcTwoColour.setSecond(c);
    }

    /** Called on the Swing thread, soon after the drawing colour or the second colour changes */
    public void addColourListener(Runnable r) {
        colourListeners.add(r);
    }

    void fireColourListeners() {
        if (sandbox || colourFirePending) {
            return;
        }
        colourFirePending = true;
        EventQueue.invokeLater(new Runnable() {

            public void run() {
                colourFirePending = false;
                AlcHistory.colourChanged();
                for (Runnable r : colourListeners) {
                    try {
                        r.run();
                    } catch (RuntimeException ex) {
                        ex.printStackTrace();
                    }
                }
            }
        });
    }
    
    // relay method to allow modules access to the toolbar color button
    public void refreshColorButtonRelay(){
        if (sandbox) {
            return;
        }
        Alchemy.toolBar.refreshColorButton();
    }

    /** Get the background color
     * @return Color object of the background color
     */
    public Color getBackgroundColor() {
        return bgColor;
    }

    /** Set the background Color
     * @param color
     */
    public void setBackgroundColor(Color color) {
        if (sandbox) {
            this.bgColor = new Color(color.getRed(), color.getGreen(), color.getBlue());
            return;
        }
        AlcSongs.get().background(color);
        if (bgColor != null && bgColor.getRGB() != color.getRGB()) {
            AlcHistory.backgroundChanging(bgColor, new Color(color.getRed(), color.getGreen(), color.getBlue()));
        }
        this.bgColor = new Color(color.getRed(), color.getGreen(), color.getBlue());
        redraw(true);
        rememberColours();
    }

    /** Kinseam: save the drawing colour, its transparency and the background as soon as they
     *  change, so Kinseam opens with them next time (even if it was not closed normally) */
    private void rememberColours() {
        if (AlcPreferences.prefs == null || currentColorSet == null) {
            return;
        }
        try {
            AlcPreferences.prefs.putInt("Color", getColor().getRGB());
            AlcPreferences.prefs.putInt("Alpha", alpha);
            if (bgColor != null) {
                AlcPreferences.prefs.putInt("Background Color", bgColor.getRGB());
            }
            if (Alchemy.window != null) {
                AlcWindowMemory.flushSoon();
            }
        } catch (Exception ex) {
        }
    }

    /** Get the current alpha value
     * @return 
     */
    public int getAlpha() {
            return alpha;
    }

    /** Set the current alpha value
     * @param alpha 
     */
    public void setAlpha(int alpha) {
        if (sandbox) {
            this.alpha = alpha;
            return;
        }
        AlcSongs.get().alpha(alpha);
            this.alpha = alpha;
            setColor(this.getColor());
            Alchemy.toolBar.refreshTransparencySlider();
    }

    /** Kinseam: the blend mode new strokes are drawn with (AlcConstants.BLEND_*) */
    public int getBlend() {
        return blend;
    }

    /** Kinseam: set the blend mode new strokes are drawn with; strokes already drawn keep theirs */
    public void setBlend(int blend) {
        blend = blend < 0 || blend >= AlcBlend.KEYS.length ? BLEND_NORMAL : blend;
        this.blend = blend;
        if (sandbox) {
            return;
        }
        AlcSongs.get().blend(blend);
        if (AlcPreferences.prefs != null) {
            AlcPreferences.prefs.putInt("Blend", blend);
        }
        if (Alchemy.toolBar != null) {
            Alchemy.toolBar.refreshBlend();
        }
    }

    /** Kinseam: what the current blend costs with the graphics card drawing, or null */
    public String blendNote() {
        Color bg = getBackgroundColor();
        return AlcBlend.cardNote(blend, AlcGpu.isActive(), AlcGpuFx.active(),
                bg == null || (bg.getRGB() & 0xFFFFFF) == 0);
    }

    /** Returns the state of alpha lock */
    public boolean isAlphaLocked(){
        return alphaLocked;
    }
    
    /** Toggles the state of alpha lock */
    public void toggleAlphaLocked(){
        if(alphaLocked){
            alphaLocked=false;
            setAlpha(currentAlphaSet[currentColorIndex]);
        }else{
            alphaLocked=true;
        }
        if (!sandbox && AlcPreferences.prefs != null) {
            AlcPreferences.prefs.putBoolean("AlphaLocked", alphaLocked);
        }
    }
    
    public void setUndoDepth(int i){
        undoDepth = i;
    }
    
    public int getUndoDepth(){
        return undoDepth;
    }

    /** Get the current style
     * @return 
     */
    public int getStyle() {
        return style;
    }

    /** Set the current style
     * @param style 
     */
    public void setStyle(int style) {
        this.style = style;
        if (!sandbox) {
            AlcSongs.get().style(style);
        }
    }

    /** Toggle the style between line and solid */
    public void toggleStyle() {
        AlcHistory.styleToggled();
        if (style == STYLE_STROKE) {
            style = STYLE_FILL;
        } else {
            style = STYLE_STROKE;
        }
    }

    /** Get the current line width
     * @return 
     */
    public float getLineWidth() {
        return lineWidth;
    }

    /** Set the current line width
     * @param lineWidth 
     */
    public void setLineWidth(float lineWidth) {
        if (!sandbox && lineWidth != this.lineWidth) {
            AlcHistory.lineWidthChanged(this.lineWidth, lineWidth);
        }
        this.lineWidth = lineWidth;
        if (!sandbox) {
            AlcSongs.get().lineWidth(lineWidth);
        }
    }

    //////////////////////////////////////////////////////////////
    // DISPLAY
    //////////////////////////////////////////////////////////////
    boolean isGuideEnabled() {
        return guides;
    }

    void setGuide(boolean guides) {
        this.guides = guides;
    }

    /** Returns if the record indicator (used with session auto-saving) is enabled 
     * @return
     */
    public boolean isRecordIndicatorEnabled() {
        return recordIndicator;
    }

    /** Set the display of the record indicator (used with session auto-saving)
     * @param recordIndicator   On or off
     */
    public void setRecordIndicator(boolean recordIndicator) {
        this.recordIndicator = recordIndicator;
    }

    /** Manage the automatic toggling of the toolbar */
    void setAutoToggleToolBar(boolean manageToolBar) {
        if (!Alchemy.preferences.paletteAttached) {
            this.autoToggleToolBar = manageToolBar;
        }
    }

    /** If the toolbar is being automatically toggled on/off or not */
    boolean isAutoToggleToolBar() {
        if (Alchemy.preferences.paletteAttached) {
            return false;
        } else {
            return this.autoToggleToolBar;
        }
    }

    //////////////////////////////////////////////////////////////
    // TRANSFORM
    //////////////////////////////////////////////////////////////
    /** Flip the shapes on the canvas horizontally */
    void flipHorizontal(){
        AlcHistory.flipped(true);
        AffineTransform horizontalReflection = new AffineTransform();
        // Move the reflection into place
        horizontalReflection.translate(this.getWidth(), 0);
        // Reflect it using a negative scale
        horizontalReflection.scale(-1, 1);
        // Apply to every shape
        for(AlcShape shape : shapes){
            if (shape.drawn != null && shape.drawn.part != null) {
                continue;   // Kinseam puppets: it goes with its part
            }
            GeneralPath reflectedPath = (GeneralPath) shape.getPath().createTransformedShape(horizontalReflection);
            shape.setPath(reflectedPath);
            shape.setGradientPaint(makeHorizontalReflectedGradientPaint(shape.getGradientPaint()));
        }
        AlcLiving.get().moved(horizontalReflection);
        redraw(true);
    }
    
    /** Make a GradientPaint reflected through the horizontal axis */
    private GradientPaint makeHorizontalReflectedGradientPaint(GradientPaint gp) {
        if(gp == null){
            return null;
        }
        float horizontalAxis = this.getWidth() / 2;
        float x1 = horizontalAxis - ((float) gp.getPoint1().getX() - horizontalAxis);
        float x2 = horizontalAxis - ((float) gp.getPoint2().getX() - horizontalAxis);
        GradientPaint newGp = new GradientPaint(
                x1,
                (float) gp.getPoint1().getY(),
                gp.getColor1(),
                x2,
                (float) gp.getPoint2().getY(),
                gp.getColor2());
        return newGp;
    }


    /** Flip the shapes on the canvas Vertically */
    void flipVertical(){
        AlcHistory.flipped(false);
        AffineTransform verticalReflection = new AffineTransform();
        // Move the reflection into place
        verticalReflection.translate(0, this.getHeight());
        // Reflect it using a negative scale
        verticalReflection.scale(1, -1);
        // Apply to every shape
        for(AlcShape shape : shapes){
            if (shape.drawn != null && shape.drawn.part != null) {
                continue;   // Kinseam puppets: it goes with its part
            }
            GeneralPath reflectedPath = (GeneralPath) shape.getPath().createTransformedShape(verticalReflection);
            shape.setPath(reflectedPath);
            shape.setGradientPaint(makeVerticalReflectedGradientPaint(shape.getGradientPaint()));
        }
        AlcLiving.get().moved(verticalReflection);
        redraw(true);
    }

    /** Make a GradientPaint reflected through the vertical axis */
    private GradientPaint makeVerticalReflectedGradientPaint(GradientPaint gp) {
        if(gp == null){
            return null;
        }
        float verticalAxis = this.getHeight() / 2;
        float y1 = verticalAxis - ((float) gp.getPoint1().getY() - verticalAxis);
        float y2 = verticalAxis - ((float) gp.getPoint2().getY() - verticalAxis);
        GradientPaint newGp = new GradientPaint(
                (float) gp.getPoint1().getX(),
                y1,
                gp.getColor1(),
                (float) gp.getPoint2().getX(),
                y2,
                gp.getColor2());
        return newGp;
    }
    
    /** Zoom the Canvas 4x - keep location under mouse, under the mouse */
    public boolean zoomCanvas(boolean keyLaunch){
        
        //things get wacky if you quick-key zoom while over the toolbar...       
        if(this.getMousePosition()!=null||!keyLaunch){

            double x;
            double y;
            double imageZoomX;
            double imageZoomY;
            AffineTransform zoom = new AffineTransform();
            
            // Not Zoomed, lets set data for zooming/
            if(currentZoom==1/zoomAmount){
                currentZoom = zoomAmount;
                Point location = this.getMousePosition();
                // set the zoom coordinate so that location under mouse remains under the mouse
                lastZoomX = location.getX()-((this.getWidth()/zoomAmount)*(location.getX()/this.getWidth()));
                lastZoomY = location.getY()-((this.getHeight()/zoomAmount)*(location.getY()/this.getHeight()));
                imageZoomX = (location.getX()-imageLocation.getX())-
                   ( (this.getWidth()/zoomAmount) * ( (location.getX()-imageLocation.getX()) / this.getWidth() ) );
                imageZoomY = (location.getY()-imageLocation.getY())-
                   ( (this.getWidth()/zoomAmount) * ( (location.getY()-imageLocation.getY()) / this.getWidth() ) );
                x = 0 - ((zoomAmount * lastZoomX));
                y = 0 - ((zoomAmount * lastZoomY));
                
                zoomedImageLocation.x = (int)(imageLocation.getX() - (zoomAmount*imageZoomX));
                zoomedImageLocation.y = (int)(imageLocation.getY() - (zoomAmount*imageZoomY));
                
            // Zoomed, lets set data for unzooming
            }else{
                currentZoom = 1/zoomAmount;
                x = lastZoomX;
                y = lastZoomY;
            }       
            zoom = AffineTransform.getTranslateInstance ( x,y );
            zoom.scale(currentZoom,currentZoom);
            for(AlcShape shape : shapes){
                GeneralPath zoomPath = (GeneralPath) shape.getPath().createTransformedShape(zoom);
                shape.setPath(zoomPath);
                shape.setGradientPaint(makeHorizontalReflectedGradientPaint(shape.getGradientPaint()));
            }
            redraw(true);
            
            // success
            return(true);
        
        }else{
            // fail
            return(false);
        }       
    }
    
    public void startZoomMousing(){
        if(currentZoom<1){
            zoomMousing = true;
            Alchemy.toolBar.setToolBarVisible(false);
            setTempCursor(CURSOR_ZOOM);

        }else{
            zoomCanvas(false);
        }
    }
    public void stopZoomMousing(){
        zoomMousing = false;
        restoreCursor();
    }
    public boolean isCanvasZoomed(){
        if (currentZoom>1){
            return true;
        }else{
            return false;
        }
    }
    public Point2D.Double getZoomLocation(){
        Point2D.Double p = new Point2D.Double();
        if(isCanvasZoomed()){
            p.setLocation(lastZoomX,lastZoomY);
        }else{
            p.setLocation(0.0,0.0);
        }
        return p;
    }
    public double calculateZoomedX(double c){
        if(isCanvasZoomed()){
           c = (0 - (4*(int)lastZoomX))+(c*4);
           return c;
        }else{
           return c;
        }
    }
    public double calculateZoomedY(double c){
        if(isCanvasZoomed()){
           c = (0 - (4*(int)lastZoomY))+(c*4);
           return c;
        }else{
           return c;
        }
    }

    //////////////////////////////////////////////////////////////
    // IMAGE
    //////////////////////////////////////////////////////////////
    /** Set the Image to be drawn on the canvas
     * 
     * @param image Image to be drawn
     */
    public void setImage(BufferedImage image) {
        this.image = image;
        if(this.image!=null){
           this.zoomedImage = getZoomedImage(this.image);
        }else{
            this.zoomedImage =null;
        }
        canvasImage = renderCanvas(true);
        if (image != null) {
            Alchemy.menuBar.unloadBackgroundImageItem.setEnabled(true);
        } else {
            Alchemy.menuBar.unloadBackgroundImageItem.setEnabled(false);
        }
    }
    
    private BufferedImage getZoomedImage(BufferedImage image){
        
        // Create new (blank) image of required (scaled) size
        BufferedImage scaledImage = new BufferedImage((int)(image.getWidth()*zoomAmount), 
                                                      (int)(image.getHeight()*zoomAmount), 
                                                      BufferedImage.TYPE_INT_ARGB);

        // Paint scaled version of image to new image
        Graphics2D graphics2D = scaledImage.createGraphics();
        graphics2D.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
        RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        graphics2D.drawImage(image, 0, 0, (int)(image.getWidth()*zoomAmount), (int)(image.getHeight()*zoomAmount), null);

        // clean up
        graphics2D.dispose();
        
        return scaledImage;
    }

    /** Get the current image
     * 
     * @return  The current image
     */
    public Image getImage() {
        if(isCanvasZoomed()){
            return this.zoomedImage;
        }else{
            return this.image;
        }
    }

    /** Check if an Image is defined or not
     * 
     * @return Image display on or off
     */
    public boolean isImageSet() {
        return image == null ? false : true;
    }

    /** Set image display to on or off
     * 
     * @param imageDisplay Image display on or off
     */
    public void setImageDisplay(boolean imageDisplay) {
        this.imageDisplay = imageDisplay;
        canvasImage = renderCanvas(true);
    }

    /** Check if image display is enabled
     * @return 
     */
    public boolean isImageDisplayEnabled() {
        return imageDisplay;
    }

    /** Set the location for the image to be displayed on the canvas
     * 
     * @param p
     */
    public void setImageLocation(Point p) {
        this.imageLocation = p;
    }

    /** Set the location for the image to be displayed on the canvas
     * 
     * @param x
     * @param y
     */
    public void setImageLocation(int x, int y) {
        this.imageLocation.x = x;
        this.imageLocation.y = y;
    }
    
    private void setZoomedImageLocation(){
        
    }
    /** Get the location where the image is displayed on the canvas
     * 
     * @return  Point - x & y location
     */
    public Point getImageLocation() {
        if(isCanvasZoomed()){
         return zoomedImageLocation;   
        }else{
        return imageLocation;
        }
    }

    /** Reset the image location back to zero */
    public void resetImageLocation() {
        this.imageLocation.x = 0;
        this.imageLocation.y = 0;
    }

    /** Set the transparent image to be drawn behind the canvas
     * 
     * @param transparentImage
     */
    void setTransparentImage(Image transparentImage) {
        this.transparentImage = transparentImage;
    }

    /** Create an image from the canvas
     * 
     * @param vectorMode    In vector mode all shapes are rendered from scratch.
     *                      Otherwise the active shapes are rendered on top of the current canvas image
     * @return
     */
    Image renderCanvas(boolean vectorMode) {
        // Kinseam: with live video behind the canvas, keep the strokes on a transparent layer
        return renderCanvas(vectorMode, layerMode(), 1, -1, -1);
    }

    /** Create an image from the canvas
     * 
     * @param vectorMode    In vector mode all shapes are rendered from scratch.
     *                      Otherwise the active shapes are rendered on top of the current canvas image
     * @param transparent   Ignore the background and create a transparent image with only shapes
     * @return
     */
    Image renderCanvas(boolean vectorMode, boolean transparent) {
        return renderCanvas(vectorMode, transparent || layerMode(), 1, -1, -1);
    }

    /** Kinseam: live video (Spout input) drawn behind the strokes, or null */
    private volatile java.awt.image.BufferedImage liveBackground;

    /** Show a new video frame behind the canvas (null to stop). Only repaints - the strokes are not re-rendered. */
    public void setLiveBackground(java.awt.image.BufferedImage frame) {
        boolean modeChange = (frame == null) != (liveBackground == null);
        liveBackground = frame;
        liveFrameKey = new Object();
        if (modeChange) {
            redraw(true);
        } else {
            repaint();
        }
    }

    public boolean hasLiveBackground() {
        return liveBackground != null;
    }

    /**
     * Kinseam: keep the strokes on their own transparent layer (background,
     * texture and live video are painted underneath at screen time). Used with
     * Spout input and transparent Spout output, so neither needs its own render.
     */
    boolean layerMode() {
        return liveBackground != null || AlcSpout.get().wantsCanvasLayer() || AlcGpuFx.cleanFeed()
                || (imagePrivate && imageDisplay && image != null);
    }

    // ---- Kinseam: the background image is for you (tracing, reference) - not sent to Spout
    private static final java.util.prefs.Preferences IMG_PREFS = java.util.prefs.Preferences.userRoot().node("org/alchemy/backgroundImage");
    private volatile boolean imagePrivate = IMG_PREFS.getBoolean("private", true);

    boolean isImagePrivate() {
        return imagePrivate;
    }

    void setImagePrivate(boolean on) {
        imagePrivate = on;
        IMG_PREFS.putBoolean("private", on);
        AlcWindowMemory.flushSoon();
        redraw(true);
        repaint();
    }

    /** Identity of the current live video frame (changes with every new frame) */
    Object getLiveFrameKey() {
        return liveFrameKey;
    }
    private volatile Object liveFrameKey;

    boolean isDrawUnderActive() {
        return drawUnder;
    }

    /** The cached image of all committed strokes */
    Image getCanvasImage() {
        return canvasImage;
    }

    // ---------------------------------------------- Kinseam shared stroke frame
    /** Goes up whenever anything that can change the picture happens (renders, redraws, clears) */
    volatile int frameSerial = 0;
    private java.awt.image.BufferedImage strokeFrame;
    private int[] strokeFramePixels;
    private int strokeFrameSerial = -1;

    /** Changes whenever the picture may have changed: outputs use it to skip identical frames */
    /** Kinseam: the picture on screen now (the graphics card finishes a frame into it late) */
    Image shownImage() {
        return canvasImage;
    }

    /** Kinseam: the graphics card finished the last frame into the picture on screen: show and send it */
    void gpuFrameArrived() {
        frameSerial++;
        fullRedraws++;
        canvasChanged = true;
        repaint();
    }

    public int getFrameSerial() {
        return frameSerial;
    }

    /**
     * Layer mode only: the committed strokes plus the shapes being drawn right now,
     * composed once into one transparent (premultiplied) image. The screen paints it
     * over the background and Spout sends its pixels directly, so nothing is drawn
     * twice. Rebuilt only when something changed. Returns null outside layer mode.
     */
    private long strokeFrameLiveSig;

    java.awt.image.BufferedImage strokeFrame() {
        if (!layerMode() || drawUnder) {
            return null;
        }
        int w, h;
        java.awt.image.BufferedImage base = canvasImage instanceof java.awt.image.BufferedImage
                ? (java.awt.image.BufferedImage) canvasImage : null;
        java.awt.Rectangle vr = getVisibleRect();
        // a base drawn at a lower resolution is scaled up into a full-size frame
        // (also just after the resolution went back up: the last small picture must not go out at its own size)
        boolean scaledBase = base != null && drawnSmaller(base, vr);
        if (base != null && !scaledBase) {
            w = base.getWidth();
            h = base.getHeight();
        } else {
            w = vr.width;
            h = vr.height;
        }
        if (w <= 0 || h <= 0) {
            return null;
        }
        boolean live = redraw && (!createShapes.isEmpty() || !affectShapes.isEmpty());
        if (!live && !scaledBase && base != null && base.getType() == java.awt.image.BufferedImage.TYPE_INT_ARGB_PRE) {
            // nothing being drawn right now: the committed layer already is the frame (no copy)
            return base;
        }
        boolean resized = strokeFrame == null || strokeFrame.getWidth() != w || strokeFrame.getHeight() != h;
        // Kinseam: rebuilt when the canvas changed OR the stroke being drawn grew (after Clear the
        // canvas image stops changing while you draw, and the stroke froze until pen-up)
        long liveSig = live ? liveSignature() : 0;
        if (!resized && strokeFrameSerial == frameSerial && strokeFrameLiveSig == liveSig) {
            return strokeFrame;
        }
        strokeFrameLiveSig = liveSig;
        if (resized) {
            strokeFrame = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB_PRE);
            strokeFramePixels = ((java.awt.image.DataBufferInt) strokeFrame.getRaster().getDataBuffer()).getData();
        }
        strokeFrameSerial = frameSerial;
        // 1. the committed strokes: a straight copy when the formats match
        if (!scaledBase && base != null && base.getType() == java.awt.image.BufferedImage.TYPE_INT_ARGB_PRE
                && base.getRaster().getDataBuffer() instanceof java.awt.image.DataBufferInt
                && base.getRaster().getSampleModelTranslateX() == 0 && base.getRaster().getSampleModelTranslateY() == 0) {
            int[] src = ((java.awt.image.DataBufferInt) base.getRaster().getDataBuffer()).getData();
            System.arraycopy(src, 0, strokeFramePixels, 0, Math.min(src.length, strokeFramePixels.length));
        } else {
            Graphics2D g = strokeFrame.createGraphics();
            g.setComposite(java.awt.AlphaComposite.Src);
            if (canvasImage != null) {
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(canvasImage, 0, 0, w, h, null);
            } else {
                g.setColor(new Color(0, 0, 0, 0));
                g.fillRect(0, 0, w, h);
            }
            g.dispose();
        }
        // 2. the shapes being drawn right now
        if (live) {
            Graphics2D g = strokeFrame.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    smoothing ? RenderingHints.VALUE_ANTIALIAS_ON : RenderingHints.VALUE_ANTIALIAS_OFF);
            for (AlcShape s : liveOver()) {
                AlcParallel.drawShape(g, s);
            }
            g.dispose();
        }
        return strokeFrame;
    }

    // ---------------------------------------------- Kinseam live resolution (Performance)
    /** Live frames are drawn at this fraction of the canvas size (1 = full) */
    private volatile float renderScale = 1f;
    /** The scale the cached base and runs were drawn at */
    private float builtScale = 1f;

    public float getRenderScale() {
        return renderScale;
    }

    /** Draw live frames at a lower resolution (0.5 .. 1); the screen and Spout scale them up */
    public void setRenderScale(float s) {
        s = Math.max(0.4f, Math.min(1f, s));
        if (s != renderScale) {
            renderScale = s;
            requestRedraw();
        }
    }

    /** Draw the cached strokes image to fill the canvas, whatever resolution it was drawn at */
    /** Kinseam: is a stroke being drawn right now in a blend mode other than Normal? */
    private boolean liveBlended() {
        for (AlcShape s : liveOver()) {
            if (s.blend != BLEND_NORMAL) {
                return true;
            }
        }
        return false;
    }

    private java.awt.image.BufferedImage liveBlendImage;

    /** Kinseam: the finished strokes plus the strokes being drawn, composed off screen */
    private java.awt.image.BufferedImage liveBlendFrame(Image pic) {
        java.awt.Rectangle v = getVisibleRect();
        int w = Math.max(1, v.width), h = Math.max(1, v.height);
        if (liveBlendImage == null || liveBlendImage.getWidth() != w || liveBlendImage.getHeight() != h) {
            liveBlendImage = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB_PRE);
        }
        Graphics2D g = liveBlendImage.createGraphics();
        try {
            g.setComposite(java.awt.AlphaComposite.Src);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(pic, 0, 0, w, h, null);
            g.setComposite(java.awt.AlphaComposite.SrcOver);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    smoothing ? RenderingHints.VALUE_ANTIALIAS_ON : RenderingHints.VALUE_ANTIALIAS_OFF);
            for (AlcShape s : liveOver()) {
                AlcParallel.drawShape(g, s);
            }
        } finally {
            g.dispose();
        }
        return liveBlendImage;
    }

    private java.awt.image.BufferedImage flatImage;

    /** The see-through stroke picture over the background colour, solid (null: not that kind of picture) */
    private java.awt.image.BufferedImage flat(java.awt.image.BufferedImage sf) {
        if (sf.getType() != java.awt.image.BufferedImage.TYPE_INT_ARGB_PRE || !(sf.getRaster().getDataBuffer() instanceof java.awt.image.DataBufferInt)
                || sf.getRaster().getSampleModelTranslateX() != 0 || sf.getRaster().getSampleModelTranslateY() != 0) {
            return null;
        }
        final int w = sf.getWidth(), h = sf.getHeight();
        final int[] from = ((java.awt.image.DataBufferInt) sf.getRaster().getDataBuffer()).getData();
        if (from.length != w * h) {
            return null;
        }
        if (flatImage == null || flatImage.getWidth() != w || flatImage.getHeight() != h) {
            flatImage = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
        }
        final int[] to = ((java.awt.image.DataBufferInt) flatImage.getRaster().getDataBuffer()).getData();
        final int bg = bgColor.getRGB() & 0xffffff, rb = bg & 0xff00ff, g = bg >> 8 & 0xff, rows = 32;
        AlcParallel.forEach((h + rows - 1) / rows, new java.util.function.IntConsumer() {

            public void accept(int band) {
                for (int i = band * rows * w, end = Math.min(h, (band + 1) * rows) * w; i < end; i++) {
                    int p = from[i], a = 255 - (p >>> 24);
                    if (a == 255) {
                        to[i] = bg;
                    } else if (a == 0) {
                        to[i] = p & 0xffffff;
                    } else {
                        int x = rb * a + 0x800080, y = g * a + 0x80;
                        x = x + (x >>> 8 & 0xff00ff) >>> 8 & 0xff00ff;
                        y = y + (y >> 8) >> 8;
                        to[i] = (p & 0xffffff) + x + (y << 8);
                    }
                }
            }
        });
        return flatImage;
    }

    private void drawCanvasImage(Graphics2D g2, Image pic) {
        java.awt.Rectangle v = getVisibleRect();
        int iw = pic.getWidth(null), ih = pic.getHeight(null);
        if (iw == v.width && ih == v.height) {
            g2.drawImage(pic, 0, 0, null);
        } else {
            Object old = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2.drawImage(pic, 0, 0, v.width, v.height, null);
            if (old != null) {
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, old);
            }
        }
    }

    // ---------------------------------------------- Kinseam frame clock
    private volatile boolean frameDirty = false;
    private javax.swing.Timer frameClock;
    private long nextFrameAt = 0;
    private int maxFps = java.util.prefs.Preferences.userRoot().node("org/alchemy/perf").getInt("maxFps", 60);

    /**
     * Ask for a full re-render at the next frame. Live brushes call this every
     * animation step; however many ask, the canvas renders at most once per
     * frame (and backs off if rendering gets slow, so the UI stays smooth).
     */
    public void requestRedraw() {
        if (sandbox) {
            return;
        }
        if (!frameDirty) {
            frameDirtyTick = AlcFrameClock.tickNo;
        }
        frameDirty = true;
        if (!AlcFrameClock.DISABLED) {
            // Kinseam: the frame clock draws it, right after this frame's animation steps
            AlcFrameClock.get().canvasNeedsFrame();
            return;
        }
        if (frameClock == null) {
            frameClock = new javax.swing.Timer(4, new java.awt.event.ActionListener() {

                public void actionPerformed(java.awt.event.ActionEvent e) {
                    frameTick();
                }
            });
            frameClock.setCoalesce(true);
            frameClock.start();
        }
    }

    /** Draw the frame if one was asked for (called once per frame by the frame clock) */
    void frameTick() {
        if (strokeOwed) {
            strokeOwed = false;
            repaint();   // (with the frame's own below, if there is one: Swing paints once for both)
        }
        if (!frameDirty) {
            return;
        }
        long now = AlcTime.ms();
        if (now < nextFrameAt && !AlcTime.isVirtual()) {   // a render draws every frame
            AlcFrameClock.get().canvasNeedsFrame();   // still owed: ask again next frame
            return;
        }
        frameDirty = false;
        long t0 = System.nanoTime();
        useBase = true;
        try {
            redraw(true);
        } finally {
            useBase = false;
        }
        long ms = (System.nanoTime() - t0) / 1000000L;
        lastRenderMs = ms;
        // Kinseam cost meter: what drawing costs with the brush in use
        AlcPlugins pl = Alchemy.plugins;
        if (pl != null && pl.creates != null && pl.currentCreate >= 0 && pl.currentCreate < pl.creates.length) {
            AlcBrushCost.record(pl.creates[pl.currentCreate], (System.nanoTime() - t0) / 1e6f);
        }
        if (AlcFrameClock.DISABLED) {
            // never spend more than about half the Swing thread on rendering
            nextFrameAt = now + Math.max(1000 / maxFps, ms * 2);
        } else {
            // on the frame clock: draw every frame, unless drawing alone takes more than about
            // two thirds of a frame - then skip one now and then so the window stays responsive
            long period = 1000 / Math.max(10, maxFps);
            nextFrameAt = ms * 3 > period * 2 ? now + Math.round(ms * 1.5) : 0;
        }
    }

    /** How long the last full render took, ms */
    private volatile long lastRenderMs;

    public long getLastRenderMs() {
        return lastRenderMs;
    }

    /**
     * Kinseam: true while a requested frame has not been drawn yet. Live brushes can
     * skip rebuilding their geometry until then: it would be replaced before anyone sees it.
     */
    public boolean isFramePending() {
        // Kinseam: only a frame asked for in an EARLIER tick and still not drawn counts - another
        // brush asking for this tick's frame a moment ago must not hold this brush back
        return frameDirty && frameDirtyTick != AlcFrameClock.tickNo;
    }
    private long frameDirtyTick = -1;

    public void setMaxFps(int fps) {
        maxFps = Math.max(10, Math.min(120, fps));
        java.util.prefs.Preferences.userRoot().node("org/alchemy/perf").putInt("maxFps", maxFps);
    }

    public int getMaxFps() {
        return maxFps;
    }

    private boolean reuseBuffers = true;

    // ---------------------------------------------- Kinseam cached base layer
    /** true only while the frame clock renders: lets the render reuse the base layer */
    private boolean useBase = false;
    /** strokes 0..baseCount-1, already drawn into baseImage (they have stopped changing) */
    private java.awt.image.BufferedImage baseImage;
    private boolean baseImageTransparent;
    private int baseCount = 0;
    private AlcShape[] baseShapes = new AlcShape[0];
    private int[] baseChanges = new int[0];
    /** per shape: {changes seen, frames without a change} */
    private final java.util.IdentityHashMap<AlcShape, int[]> stability = new java.util.IdentityHashMap<AlcShape, int[]>();
    private static final int STABLE_FRAMES = 12;

    private int costFrames;
    private static final int WEIGHED = 200;

    /** Kinseam brush cost: the work units of the strokes drawn every frame (not yet settled into the cache) */
    float movingUnits() {
        float u = 0;
        // weighing a shape reads its whole outline: of very many, every so many-th stands for the rest
        int each = Math.max(1, shapes.size() / WEIGHED);
        for (int i = 0, n = shapes.size(); i < n; i += each) {
            AlcShape sh = shapes.get(i);
            if (!isStable(sh)) {
                u += AlcCost.units(sh) * (sh.drawn != null && sh.drawn.twinOn != null ? 2 : 1);
            }
        }
        u *= each;
        for (AlcShape sh : createShapes) {
            u += AlcCost.units(sh);
        }
        for (AlcShape sh : affectShapes) {
            u += AlcCost.units(sh);
        }
        return u;
    }

    /** the name the cost readouts use: a Brush Lab brush by its recipe (no disk, no lookups: once a stroke) */
    static String costName(String brushName) {
        if (AlcBrushEntries.LAB.equals(brushName)) {
            String r = AlcRecipes.current();
            return r != null ? r : brushName;
        }
        return brushName;
    }

    /**
     * Kinseam brush cost, the live split: per brush (worst first) {units drawn every frame,
     * moving shapes, settled shapes, 1 if a shape's blend sends the frame to the processor}
     */
    java.util.List<java.util.Map.Entry<String, float[]>> costByBrush() {
        java.util.Map<String, float[]> by = new java.util.HashMap<String, float[]>();
        boolean fx = AlcCost.effectsOrSeeThrough();
        String now = costName(Alchemy.plugins != null && Alchemy.plugins.currentCreate >= 0
                && Alchemy.plugins.currentCreate < Alchemy.plugins.creates.length
                ? Alchemy.plugins.creates[Alchemy.plugins.currentCreate].getName() : "the brush in hand");
        java.util.List<AlcShape> all = new java.util.ArrayList<AlcShape>(shapes);
        int committed = all.size();
        all.addAll(createShapes);
        all.addAll(affectShapes);
        for (int i = 0; i < all.size(); i++) {
            AlcShape sh = all.get(i);
            boolean live = i >= committed;
            String name = live ? now : sh.costName != null ? sh.costName : sh.brush != null ? sh.brush : "older strokes";
            float[] v = by.get(name);
            if (v == null) {
                v = new float[4];
                by.put(name, v);
            }
            if (live || !isStable(sh)) {
                v[0] += AlcCost.units(sh);
                v[1]++;
            } else {
                v[2]++;
            }
            if (AlcCost.leavesCard(sh.blend, fx)) {
                v[3] = 1;
            }
        }
        java.util.List<java.util.Map.Entry<String, float[]>> out = new java.util.ArrayList<java.util.Map.Entry<String, float[]>>(by.entrySet());
        java.util.Collections.sort(out, new java.util.Comparator<java.util.Map.Entry<String, float[]>>() {

            public int compare(java.util.Map.Entry<String, float[]> a, java.util.Map.Entry<String, float[]> b) {
                int c = Float.compare(b.getValue()[3], a.getValue()[3]);
                return c != 0 ? c : Float.compare(b.getValue()[0], a.getValue()[0]);
            }
        });
        return out;
    }

    /** Number of strokes currently served from the cache (for the performance readout) */
    int getCachedCount() {
        int c = baseCount;
        for (RunLayer rl : runLayers) {
            c += rl.members.length;
        }
        return c;
    }

    // ---------------------------------------------- Kinseam cached runs
    /** A run of settled strokes above a changing one, drawn once into a cropped picture */
    private static final class RunLayer {

        AlcShape[] members;
        int[] changes;
        AlcParallel.Sprite sprite;
        int usedFrame;
    }
    private final ArrayList<RunLayer> runLayers = new ArrayList<RunLayer>();
    /** at most this many cached runs above the base (each is cropped to its strokes) */
    private static final int MAX_RUN_LAYERS = 6;
    /** shorter runs are cheaper to just draw */
    private static final int MIN_RUN = 3;
    /** cap on cached-run memory, in pixels (about two 1080p frames) */
    private static final long MAX_RUN_PIXELS = 1920L * 1080L * 2;
    private int frameNo = 0;
    private final ArrayList<Object> frameItems = new ArrayList<Object>(256);

    private void dropRunLayers() {
        runLayers.clear();
    }

    private boolean isStable(AlcShape sh) {
        int[] st = stability.get(sh);
        return st != null && st[1] >= STABLE_FRAMES;
    }

    /** Find (or build) the cached picture for shapes[i..j), or null to draw them directly */
    private AlcParallel.Sprite runSprite(int i, int j, int w, int h, float rs) {
        int len = j - i;
        for (RunLayer rl : runLayers) {
            if (rl.members.length != len) {
                continue;
            }
            boolean same = true;
            for (int k = 0; k < len && same; k++) {
                AlcShape sh = shapes.get(i + k);
                same = rl.members[k] == sh && rl.changes[k] == sh.changes;
            }
            if (same) {
                rl.usedFrame = frameNo;
                return rl.sprite;
            }
        }
        // build a new one, cropped to the strokes' bounds
        java.awt.geom.Rectangle2D u = null;
        for (int k = i; k < j; k++) {
            AlcShape sh = shapes.get(k);
            java.awt.geom.Rectangle2D b = sh.drawBounds();   // mirrored copies included
            u = u == null ? b : u.createUnion(b);
        }
        // in image pixels (w x h is the image, which may be smaller than the canvas)
        java.awt.Rectangle r = rs == 1f ? u.getBounds() : new java.awt.Rectangle(
                (int) Math.floor(u.getX() * rs), (int) Math.floor(u.getY() * rs),
                (int) Math.ceil(u.getWidth() * rs) + 2, (int) Math.ceil(u.getHeight() * rs) + 2);
        r = r.intersection(new java.awt.Rectangle(0, 0, w, h));
        if (r.isEmpty()) {
            return null;
        }
        // free layers nobody used this frame, then check the budget
        long used = 0;
        java.util.Iterator<RunLayer> it = runLayers.iterator();
        while (it.hasNext()) {
            RunLayer rl = it.next();
            if (rl.usedFrame < frameNo - 1) {
                it.remove();
            } else {
                used += (long) rl.sprite.image.getWidth() * rl.sprite.image.getHeight();
            }
        }
        if (runLayers.size() >= MAX_RUN_LAYERS || used + (long) r.width * r.height > MAX_RUN_PIXELS) {
            return null;
        }
        BufferedImage img = new BufferedImage(r.width, r.height, BufferedImage.TYPE_INT_ARGB_PRE);
        AlcParallel.paint(img, shapes.subList(i, j), smoothing, -r.x, -r.y, rs);
        RunLayer rl = new RunLayer();
        rl.members = new AlcShape[len];
        rl.changes = new int[len];
        for (int k = 0; k < len; k++) {
            rl.members[k] = shapes.get(i + k);
            rl.changes[k] = rl.members[k].changes;
        }
        rl.sprite = new AlcParallel.Sprite(img, r.x, r.y);
        rl.usedFrame = frameNo;
        runLayers.add(rl);
        return rl.sprite;
    }

    /**
     * Render a frame: blit the cached base, then the strokes above it. Strokes that have
     * settled are kept in cached pictures even when a stroke below them is still changing
     * (e.g. Gradient Trail fading its oldest layers), and everything is drawn on several cores.
     */
    private void renderWithBase(Graphics2D g2, java.awt.image.BufferedImage buff, boolean transparent, float rs) {
        frameNo++;
        stampLiveMirror();
        int w = buff.getWidth(), h = buff.getHeight();
        int n = shapes.size();
        if (baseImage == null || baseImage.getWidth() != w || baseImage.getHeight() != h || baseImageTransparent != transparent) {
            baseCount = 0;
            baseImage = gc.createCompatibleImage(w, h, transparent ? Transparency.TRANSLUCENT : Transparency.OPAQUE);
            baseImageTransparent = transparent;
            dropRunLayers();
        }
        // 1. how much of the cache is still right
        int m = 0;
        while (m < baseCount && m < n && shapes.get(m) == baseShapes[m] && shapes.get(m).changes == baseChanges[m]) {
            m++;
        }
        // 2. which strokes above that have stopped changing
        if (stability.size() > n * 2 + 200) {
            java.util.IdentityHashMap<AlcShape, Boolean> keep = new java.util.IdentityHashMap<AlcShape, Boolean>();
            for (AlcShape sh : shapes) {
                keep.put(sh, Boolean.TRUE);
            }
            stability.keySet().retainAll(keep.keySet());
        }
        for (int i = m; i < n; i++) {
            AlcShape sh = shapes.get(i);
            int[] st = stability.get(sh);
            if (st == null) {
                stability.put(sh, new int[]{sh.changes, 0});
            } else if (st[0] != sh.changes) {
                st[0] = sh.changes;
                st[1] = 0;
            } else if (st[1] < STABLE_FRAMES) {
                st[1]++;
            }
        }
        int t = m;
        while (t < n && isStable(shapes.get(t))) {
            t++;
        }
        // 3. bring the base up to date
        vectorCanvas.transparent = transparent;
        try {
            if (m < baseCount || baseCount == 0) {
                Graphics2D bg = baseImage.createGraphics();
                if (transparent) {
                    bg.setComposite(java.awt.AlphaComposite.Clear);
                    bg.fillRect(0, 0, w, h);
                    bg.setComposite(java.awt.AlphaComposite.SrcOver);
                }
                if (rs != 1f) {
                    bg.scale(rs, rs);
                    bg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                }
                vectorCanvas.paintBackground(bg);
                bg.dispose();
                AlcParallel.paint(baseImage, shapes.subList(0, t), smoothing, 0, 0, rs);
                baseCount = t;
            } else if (t > baseCount) {
                AlcParallel.paint(baseImage, shapes.subList(baseCount, t), smoothing, 0, 0, rs);
                baseCount = t;
            }
            if (baseShapes.length < baseCount) {
                baseShapes = new AlcShape[baseCount + 256];
                baseChanges = new int[baseCount + 256];
            }
            for (int i = 0; i < baseCount; i++) {
                baseShapes[i] = shapes.get(i);
                baseChanges[i] = shapes.get(i).changes;
            }
            // 4. the frame: base + (cached runs of settled strokes | changing strokes), in order.
            //    The stroke being drawn (create / affect lists) and guides are painted on top at
            //    screen time / by Spout, so they are not baked in here.
            g2.drawImage(baseImage, 0, 0, null);
            ArrayList<Object> items = frameItems;
            items.clear();
            int i = baseCount;
            while (i < n) {
                AlcShape sh = shapes.get(i);
                if (isStable(sh) && sh.blend == BLEND_NORMAL) {
                    // (a blended stroke mixes with what is under it: never cached on a see-through picture)
                    int j = i + 1;
                    while (j < n && isStable(shapes.get(j)) && shapes.get(j).blend == BLEND_NORMAL) {
                        j++;
                    }
                    AlcParallel.Sprite sp = j - i >= MIN_RUN ? runSprite(i, j, w, h, rs) : null;
                    if (sp != null) {
                        items.add(sp);
                    } else {
                        for (int k = i; k < j; k++) {
                            items.add(shapes.get(k));
                        }
                    }
                    i = j;
                } else {
                    items.add(sh);
                    i++;
                }
            }
            AlcParallel.paint(buff, items, smoothing, 0, 0, rs);
            items.clear();
        } finally {
            vectorCanvas.transparent = false;
        }
    }

    /** A full render outside the frame clock, on several cores (no caches involved) */
    private void renderFullParallel(Graphics2D g2, BufferedImage buff, boolean transparent) {
        stampLiveMirror();
        vectorCanvas.transparent = transparent;
        try {
            vectorCanvas.paintBackground(g2);
            ArrayList<Object> items = new ArrayList<Object>(shapes.size() + 16);
            for (int j = 0; j < fullShapeList.length; j++) {
                items.addAll(fullShapeList[j]);
            }
            AlcParallel.paint(buff, items, smoothing, 0, 0);
            vectorCanvas.paintGuides(g2);
        } finally {
            vectorCanvas.transparent = false;
        }
    }

    private void quality(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                smoothing ? RenderingHints.VALUE_ANTIALIAS_ON : RenderingHints.VALUE_ANTIALIAS_OFF);
    }

    /** A freshly allocated render (for saving / copying, never reused) */
    Image renderSnapshot(boolean transparent) {
        AlcLabPace.full();
        reuseBuffers = false;
        try {
            return renderCanvas(true, transparent, 1, -1, -1);
        } finally {
            reuseBuffers = true;
        }
    }
    // reusable render buffers (two, so the shown image is never drawn into)
    private java.awt.image.BufferedImage[] reuseOpaque = new java.awt.image.BufferedImage[2];
    private java.awt.image.BufferedImage[] reuseTranslucent = new java.awt.image.BufferedImage[2];

    private java.awt.image.BufferedImage reusable(int width, int height, boolean transparent) {
        java.awt.image.BufferedImage[] pool = transparent ? reuseTranslucent : reuseOpaque;
        for (int i = 0; i < 2; i++) {
            java.awt.image.BufferedImage b = pool[i];
            if (b != null && b != canvasImage && b.getWidth() == width && b.getHeight() == height) {
                AlcGpu.reused(b);
                if (transparent) {
                    Graphics2D g = b.createGraphics();
                    g.setComposite(java.awt.AlphaComposite.Clear);
                    g.fillRect(0, 0, width, height);
                    g.dispose();
                }
                return b;
            }
        }
        int slot = pool[0] == canvasImage ? 1 : 0;
        // Kinseam: the transparent stroke layer is premultiplied ARGB on every OS - the fastest
        // format to blend into, and the one Spout sends without converting
        pool[slot] = transparent
                ? new java.awt.image.BufferedImage(width, height, java.awt.image.BufferedImage.TYPE_INT_ARGB_PRE)
                : gc.createCompatibleImage(width, height, Transparency.OPAQUE);
        return pool[slot];
    }

    /** Create an image from the canvas
     * 
     * @param vectorMode    In vector mode all shapes are rendered from scratch.
     *                      Otherwise the active shapes are rendered on top of the current canvas image
     * @param scale         Scale setting to scale the canvas up or down
     * @return
     */
    Image renderCanvas(boolean vectorMode, double scale) {
        return renderCanvas(vectorMode, false, scale, -1, -1);
    }

    /** Create an image from the canvas
     * 
     * @param vectorMode    In vector mode all shapes are rendered from scratch.
     *                      Otherwise the active shapes are rendered on top of the current canvas image
     * @param transparent   Ignore the background and create a transparent image with only shapes
     * @param scale         Scale setting to scale the canvas up or down
     * @return
     */
    Image renderCanvas(boolean vectorMode, boolean transparent, double scale, int width, int height) {
        if (sandbox || !AlcPuppets.get().active()) {
            return renderShapes(vectorMode, transparent, scale, width, height);
        }
        // Kinseam puppets: the layers lie over each other as the artist ordered them, in every picture made of the canvas
        ArrayList<AlcShape> strokes = shapes;
        ArrayList[] lists = fullShapeList;
        stampLiveMirror();
        fullShapeList = arrangedLists();
        shapes = fullShapeList[0];
        arranged = true;
        underSig = liveSignature();
        try {
            return renderShapes(vectorMode, transparent, scale, width, height);
        } finally {
            shapes = strokes;
            fullShapeList = lists;
            arranged = false;
        }
    }

    /** the shapes are in the order of the puppet's layers while a picture is made */
    private boolean arranged;

    /** The shapes, and those being drawn, in the order they are drawn in */
    ArrayList[] arrangedLists() {
        AlcPuppets u = AlcPuppets.get();
        if (sandbox || arranged || !u.active()) {
            return fullShapeList;
        }
        return new ArrayList[]{u.arranged(this, liveUnder()), u.over(this), new ArrayList<AlcShape>()};
    }

    private Image renderShapes(boolean vectorMode, boolean transparent, double scale, int width, int height) {
        frameSerial++;
        if (width == -1 || height == -1) {
            // Get the canvas size with out the frame/decorations
            java.awt.Rectangle visibleRect = this.getVisibleRect();
            width = visibleRect.width;
            height = visibleRect.height;
        }
        ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
        gc = ge.getDefaultScreenDevice().getDefaultConfiguration();
        BufferedImage buffImage;
        // Kinseam: live frames (frame clock) may be drawn at a lower resolution (Performance)
        boolean live = useBase && scale == 1 && reuseBuffers && vectorMode && !drawUnder;
        float rs = live ? renderScale : 1f;
        if (live && rs != builtScale) {
            builtScale = rs;
            baseCount = 0;
            dropRunLayers();
        }
        if (rs != 1f) {
            buffImage = reusable(Math.max(1, Math.round(width * rs)), Math.max(1, Math.round(height * rs)), transparent);
        } else if (scale == 1 && reuseBuffers) {
            // Kinseam: reuse buffers for the on-screen canvas instead of allocating every frame
            buffImage = reusable(width, height, transparent);
        } else if (transparent) {
            buffImage = gc.createCompatibleImage(width, height, Transparency.TRANSLUCENT);
        } else {
            buffImage = gc.createCompatibleImage(width, height, Transparency.OPAQUE);
        }
        // Paint the buffImage with the canvas
        Graphics2D g2 = buffImage.createGraphics();
        // Make sure the record indicator is off
        recordIndicator = false;

        if (scale != 1) {
            g2.scale(scale, scale);
        }

        if (live && AlcGpu.render(this, buffImage, transparent, rs)) {
            // Kinseam: drawn on the graphics card
        } else if (live) {
            renderWithBase(g2, buffImage, transparent, rs);
        } else if (scale == 1 && vectorMode && !drawUnder && Alchemy.session.pdfReadPage == null
                && AlcParallel.getCores() > 1) {
            renderFullParallel(g2, buffImage, transparent);
        } else if (transparent) {
            vectorCanvas.transparent = true;
            vectorCanvas.paintComponent(g2);
            vectorCanvas.transparent = false;
        } else {
//            vectorCanvas.transparent = false;
            if (vectorMode) {
                vectorCanvas.paintComponent(g2);
            } else {
                picturePass = true;
                try {
                    this.paintComponent(g2);
                } finally {
                    picturePass = false;
                }
            }
        }
        g2.dispose();
        return buffImage;
    }
    //////////////////////////////////////////////////////////////
    // SAVE BITMAP
    //////////////////////////////////////////////////////////////
    /** Save the canvas to a bitmap file
     * 
     * @param file  The file object to save the bitmap to
     * @return      True if save worked, otherwise false
     */
    boolean saveBitmap(File file) {
        return saveBitmap(file, "png", false);
    }

    /** Save the canvas to a bitmap file
     * 
     * @param file          The file object to save the bitmap to
     * @param transparent   An image with transparency or not
     * @return              True if save worked, otherwise false
     */
    boolean saveBitmap(File file, boolean transparent) {
        return saveBitmap(file, "png", transparent);
    }

    /** Save the canvas to a bitmap file
     * 
     * @param file          The file object to save the bitmap to
     * @param format        The file format to save in
     * @return              True if save worked, otherwise false
     */
    boolean saveBitmap(File file, String format) {
        return saveBitmap(file, format, false);
    }

    // TODO - Scaleable image export
    /** Save the canvas to a bitmap file
     * 
     * @param file          The file object to save the bitmap to
     * @param format        The file format to save in
     * @param transparent   An image with transparency or not
     * @return              True if save worked, otherwise false
     */
    boolean saveBitmap(File file, String format, boolean transparent) {
        try {
            setGuide(false);
            Image bitmapImage = renderSnapshot(transparent);
            setGuide(true);
            ImageIO.write((BufferedImage) bitmapImage, format, file);
            return true;
        } catch (IOException ex) {
            System.err.println(ex);
            return false;
        }
    }
    //////////////////////////////////////////////////////////////
    // PRINT STUFF
    //////////////////////////////////////////////////////////////
    /**
     * This is the method defined by the Printable interface.  It prints the
     * canvas to the specified Graphics object, respecting the paper size
     * and margins specified by the PageFormat.  If the specified pdfReadPage number
     * is not pdfReadPage 0, it returns a code saying that printing is complete.  The
     * method must be prepared to be called multiple times per printing request
     * 
     * This code is based on code from the book Java Examples in a Nutshell, 2nd Edition. Copyright (c) 2000 David Flanagan. 
     *
     * @param g
     * @param format
     * @param pageIndex
     * @return
     * @throws PrinterException 
     */
    public int print(Graphics g, PageFormat format, int pageIndex) throws PrinterException {
        // We are only one pdfReadPage long; reject any other pdfReadPage numbers
        if (pageIndex > 0) {
            return Printable.NO_SUCH_PAGE;
        }
        AlcLabPace.full();

        // The Java 1.2 printing API passes us a Graphics object, but we
        // can always cast it to a Graphics2D object
        Graphics2D g2p = (Graphics2D) g;

        // Translate to accomodate the requested top and left margins.
        g2p.translate(format.getImageableX(), format.getImageableY());


        // Figure out how big the drawing is, and how big the pdfReadPage (excluding margins) is
        Dimension size = this.getSize();                  // Canvas size
        double pageWidth = format.getImageableWidth();    // Page width
        double pageHeight = format.getImageableHeight();  // Page height

        // If the canvas is too wide or tall for the pdfReadPage, scale it down
        if (size.width > pageWidth) {
            double factor = pageWidth / size.width;  // How much to scale
            System.out.println("Width Scale: " + factor);
            g2p.scale(factor, factor);              // Adjust coordinate system
            pageWidth /= factor;                   // Adjust pdfReadPage size up
            pageHeight /= factor;
        }

        if (size.height > pageHeight) {   // Do the same thing for height
            double factor = pageHeight / size.height;
            System.out.println("Height Scale: " + factor);
            g2p.scale(factor, factor);
            pageWidth /= factor;
            pageHeight /= factor;

        }

        // Now we know the canvas will fit on the pdfReadPage.  Center it by translating as necessary.
        g2p.translate((pageWidth - size.width) / 2, (pageHeight - size.height) / 2);

        // Draw a line around the outside of the drawing area
        //g2.drawRect(-1, -1, size.width + 2, size.height + 2);

        // Set a clipping region so the canvas doesn't go out of bounds
        g2p.setClip(0, 0, size.width, size.height);

        // Finally, print the component by calling the paintComponent() method.
        // Or, call paint() to paint the component, its background, border, and
        // children, including the Print JButton
        vectorCanvas.paintComponent(g);

        // Tell the PrinterJob that the pdfReadPage number was valid
        return Printable.PAGE_EXISTS;

    }

    //////////////////////////////////////////////////////////////
    // MOUSE EVENTS
    //////////////////////////////////////////////////////////////
    public void mouseMoved(MouseEvent event) {
        setPenLocation(event);
        if (!sandbox) {
            AlcGeometry.moved(this, event);
        }
        if (isAutoToggleToolBar()) {
            Alchemy.toolBar.toggleToolBar(event.getY());
            Alchemy.toolBar.toggleColorBar(event.getY());
        }
        if (events) {
            // Pass to the current create module
            if (createEvents) {
                Alchemy.plugins.creates[Alchemy.plugins.currentCreate].mouseMoved(event);
            }
            // Pass to all active affect modules
            if (affectEvents) {
                if (Alchemy.plugins.hasCurrentAffects()) {
                    for (int i = 0; i < Alchemy.plugins.currentAffects.length; i++) {
                        if (Alchemy.plugins.currentAffects[i]) {
                            Alchemy.plugins.affects[i].mouseMoved(event);
                        }
                    }
                }
            }
        }
        if (penType != PEN_CURSOR) {
            penLocationChanged = false;
        }
    }

    public void mousePressed(MouseEvent event) {
        if (sandbox) {
            setPenLocation(event);
            penDown = true;
            if (sandboxModule != null) {
                sandboxModule.mousePressed(event);
            }
            return;
        }
        // Kinseam: every shape a brush makes from here (while drawing, or growing on afterwards)
        // takes the blend mode this stroke starts with
        AlcShape.newBlend = blend;
        // Kinseam: Click Polygon / Straighten take the pen and give the brush a traced shape
        if (AlcPuppets.get().takes(this, event, 'P')) {
            return;   // Kinseam puppets: a hand on a part, a part being drawn, a pivot
        }
        if (AlcGeometry.pressed(this, event)) {
            return;
        }
        AlcAutoDraw.get().observe(AlcPuppets.get().shown(event));
        penSense.press(System.nanoTime() / 1000000);
        setPenLocation(event);
        penDown = true;
        // Kinseam: Steady Hand starts each stroke exactly where the pen touches down
        steadyMouse = null;
        steadyPen = null;
        steadyPressureStarted = false;
        if (steadying()) {
            int level = AlcSteady.level();
            long now = System.nanoTime();
            steadyMouse = new AlcSteady.Stroke(level);
            steadyMouse.start(event.getX(), event.getY(), now);
            steadyPen = new AlcSteady.Stroke(level);
            steadyPen.start(penLocation.x, penLocation.y, now);
        }
        // Kinseam: Shift-constrained lines start here
        anchorX = penType == PEN_CURSOR ? event.getX() : penLocation.x;
        anchorY = penType == PEN_CURSOR ? event.getY() : penLocation.y;
        shiftHeld = event.isShiftDown();
        snapDir = NO_DIR;
        if (DEBUG_PEN) {
            System.out.println("[pen] press mouse=" + event.getX() + "," + event.getY() + " pen=" + penLocation.x + "," + penLocation.y
                    + " type=" + penType + " pressure=" + penPressure + " canvas=" + getBounds());
        }
        // Hide the toolbar when clicking on the canvas
        if (!AlcAutoDraw.get().isReplaying() && !AlcSongs.get().isFeeding() && !Alchemy.preferences.paletteAttached && Alchemy.toolBar.isToolBarVisible() &&
                !Alchemy.toolBar.isPinned() &&
                !Alchemy.preferences.simpleToolBar && event.getY() >= Alchemy.toolBar.getTotalHeight()) {
            Alchemy.toolBar.setToolBarVisible(false);
        }
        if (!AlcSongs.get().isFeeding()) {
            Alchemy.toolBar.canvasPressed(event.getY());
        }
        AlcSongs.get().pen(AlcPuppets.get().shown(event), 'P');
        AlcClips.get().pen(AlcPuppets.get().shown(event), 'P');
        
        if(event.getButton()!=MouseEvent.BUTTON1&&zoomMousing){
            stopZoomMousing();
        }

        AlcInputLog.pressed(events, "the toolbar or the colour bar is open");
        if (events) {          
            if(zoomMousing){             
                zoomMousing = false;
                zoomCanvas(false);
                Alchemy.toolBar.setZoomButtonSelected();
                restoreCursor();
                
            }else{
                AlcEchoes.get().flush();   // Kinseam: land any echo of the last gesture first
                AlcPuppets.get().penDown(event);
                event = AlcPuppets.get().toPart(event);   // Kinseam puppets: the brush draws on the part, at rest
                startUndoGroup();   
                // Pass to the current create module
                if (createEvents) {
                    AlcEchoes.get().pen(AlcEchoes.PRESS, event);   // the current brush, then any echo brushes
                }
                // Pass to all active affect modules
                if (affectEvents) {
                    if (Alchemy.plugins.hasCurrentAffects()) {
                        for (int i = 0; i < Alchemy.plugins.currentAffects.length; i++) {
                            if (Alchemy.plugins.currentAffects[i]) {
                                Alchemy.plugins.affects[i].mousePressed(event);
                            }
                        }
                    }
                }
    
            }      
        }
    }
    
    public void startUndoGroup(){
        AlcLayerLimit.get().strokeStarted();
        lastShapesSize = shapes.size();
        if(drawUnder){//drawUnder){
            shapeGroups.add(0);
        }else{
            shapeGroups.add(shapes.size());         
        } 
    }
    
    public void finishUndoGroup(){
        if(undoDepth>0){Alchemy.toolBar.enableUndo();}
        AlcHistory.stroke();
        AlcLayerLimit.get().strokeFinished();

        int groupSize = shapes.size() - lastShapesSize;
        shapeGroupsSize.add(groupSize);
         
        //drawunder was enabled - or it was the first shape and doesnt matter
        if(shapeGroups.get(shapeGroups.size()-1)==0){
            int i = shapeGroups.size()-2;
            int test;
            while(i>=0){
                test = shapeGroups.get(i)+groupSize;
                shapeGroups.set(i, shapeGroups.get(i)+groupSize);
                i--;
            }
        }     
    }

    public void mouseClicked(MouseEvent event) {
        if (events) {
            // Pass to the current create module
            if (createEvents) {
                Alchemy.plugins.creates[Alchemy.plugins.currentCreate].mouseClicked(event);
            }
            // Pass to all active affect modules
            if (affectEvents) {
                if (Alchemy.plugins.hasCurrentAffects()) {
                    for (int i = 0; i < Alchemy.plugins.currentAffects.length; i++) {
                        if (Alchemy.plugins.currentAffects[i]) {
                            Alchemy.plugins.affects[i].mouseClicked(event);
                        }
                    }
                }
            }           
        }
    }

    public void mouseEntered(MouseEvent event) {
        if (events) {
            // Pass to the current create module
            if (createEvents) {
                Alchemy.plugins.creates[Alchemy.plugins.currentCreate].mouseEntered(event);
            }
            // Pass to all active affect modules
            if (affectEvents) {
                if (Alchemy.plugins.hasCurrentAffects()) {
                    for (int i = 0; i < Alchemy.plugins.currentAffects.length; i++) {
                        if (Alchemy.plugins.currentAffects[i]) {
                            Alchemy.plugins.affects[i].mouseEntered(event);
                        }
                    }
                }
            }
        }
    }

    public void mouseExited(MouseEvent event) {
        if (events) {
            // Pass to the current create module
            if (createEvents) {
                Alchemy.plugins.creates[Alchemy.plugins.currentCreate].mouseExited(event);
            }
            // Pass to all active affect modules
            if (affectEvents) {
                if (Alchemy.plugins.hasCurrentAffects()) {
                    for (int i = 0; i < Alchemy.plugins.currentAffects.length; i++) {
                        if (Alchemy.plugins.currentAffects[i]) {
                            Alchemy.plugins.affects[i].mouseExited(event);
                        }
                    }
                }
            }
        }
    }

    public void mouseReleased(MouseEvent event) {
        if (sandbox) {
            penDown = false;
            if (sandboxModule != null) {
                sandboxModule.mouseReleased(event);
            }
            return;
        }
        if (!penDown && AlcPuppets.get().takes(this, event, 'R')) {
            return;
        }
        if (AlcGeometry.released(this, event)) {
            return;
        }
        // Kinseam: Steady Hand lags a touch behind the pen: the line is brought to where the pen lifted
        if (steadyMouse != null && !shiftHeld && steadying()) {
            float[] end = steadyMouse.end(event.getX(), event.getY());
            if (end != null) {
                if (penType != PEN_CURSOR && steadyPen != null) {
                    penLocation.x = steadyPen.rawX();
                    penLocation.y = steadyPen.rawY();
                }
                steadyCatchingUp = true;
                AlcShape.finalPoint = true;
                try {
                    mouseDragged(new MouseEvent(event.getComponent(), MouseEvent.MOUSE_DRAGGED, event.getWhen(),
                            event.getModifiersEx() | java.awt.event.InputEvent.BUTTON1_DOWN_MASK, event.getX(), event.getY(), 0, false,
                            MouseEvent.NOBUTTON));
                } finally {
                    steadyCatchingUp = false;
                    AlcShape.finalPoint = false;
                }
            }
        }
        steadyMouse = null;
        steadyPen = null;
        event = constrain(event);
        AlcAutoDraw.get().observe(AlcPuppets.get().shown(event));
        AlcSongs.get().pen(AlcPuppets.get().shown(event), 'R');
        AlcClips.get().pen(AlcPuppets.get().shown(event), 'R');
        penDown = false;
        if (penRoute != null) {
            penRoute.stroke(penType == PEN_CURSOR && !inkHolds());
            if (penRoute.wantsDriver() && pm == null && !driverTried) {
                driverTried = true;   // (no library, no driver: once is enough)
                followPenRoute();
            }
        }
        penSense.release();
        shiftHeld = false;
        event = AlcPuppets.get().toPart(event);
        if (events) {
            // Pass to the current create module
            if (createEvents) {
                AlcEchoes.get().pen(AlcEchoes.RELEASE, event);   // the current brush, then any echo brushes
            }
            // Pass to all active affect modules
            if (affectEvents) {
                if (Alchemy.plugins.hasCurrentAffects()) {
                    for (int i = 0; i < Alchemy.plugins.currentAffects.length; i++) {
                        if (Alchemy.plugins.currentAffects[i]) {
                            Alchemy.plugins.affects[i].mouseReleased(event);
                        }
                    }
                }
            }
            // Kinseam: a delayed echo brush is still drawing this gesture - one undo step when it lands
            AlcEchoes.get().afterStroke(new Runnable() {

                public void run() {
                    finishUndoGroup();
                }
            });
        }
        AlcPuppets.get().penUp();
        // Kinseam: a brush change from a Scene or Song that waited for this stroke to end
        AlcHold.penUp();
    }

    public void mouseDragged(MouseEvent event) {
        if (sandbox) {
            setPenLocation(event);
            if (sandboxModule != null) {
                sandboxModule.mouseDragged(event);
            }
            return;
        }
        if (!penDown && AlcPuppets.get().takes(this, event, 'D')) {
            return;
        }
        if (AlcGeometry.dragged(this, event)) {
            return;
        }
        event = steady(constrain(event));
        AlcAutoDraw.get().observe(AlcPuppets.get().shown(event));
        setPenLocation(event);
        if (shiftHeld) {
            penLocation.x = event.getX();
            penLocation.y = event.getY();
        }
        AlcSongs.get().pen(AlcPuppets.get().shown(event), 'D');
        AlcClips.get().pen(AlcPuppets.get().shown(event), 'D');
        event = AlcPuppets.get().toPart(event);
        if (events) {
            // Pass to the current create module
            if (createEvents) {
                AlcEchoes.get().pen(AlcEchoes.DRAG, event);   // the current brush, then any echo brushes
            }
            // Pass to all active affect modules
            if (affectEvents) {
                if (Alchemy.plugins.hasCurrentAffects()) {
                    for (int i = 0; i < Alchemy.plugins.currentAffects.length; i++) {
                        if (Alchemy.plugins.currentAffects[i]) {
                            Alchemy.plugins.affects[i].mouseDragged(event);
                        }
                    }
                }
            }
        }
        if (penType != PEN_CURSOR) {
            penLocationChanged = false;
        }
    }
    //////////////////////////////////////////////////////////////
    // PEN EVENTS
    //////////////////////////////////////////////////////////////
    /** Kinseam: when Windows Ink last reported the pen, ms (0: never) */
    private long inkAt;
    /** while Windows Ink reports the pen, the tablet's driver isn't asked, ms */
    private static final long INK_HOLDS = 1000;
    private int inkKind = PEN_CURSOR;
    private float mostTilt;

    private boolean driverTried;

    private boolean inkHolds() {
        return inkAt != 0 && System.nanoTime() / 1000000 - inkAt < INK_HOLDS;
    }

    /** Kinseam: the pen, as Windows Ink reports it (see AlcPenInk). x, y: on the canvas; the tilt in radians */
    public void inkPen(float x, float y, float pressure, float tiltX, float tiltY, boolean eraser) {
        inkAt = Math.max(1, System.nanoTime() / 1000000);
        if (penRoute != null && penRoute.ink()) {
            penRoute.keep();
            followPenRoute();
        }
        if (AlcGeometry.replaying || AlcSongs.get().isFeeding()) {
            return;   // a shape or a song is being drawn: the real pen waits
        }
        if (penDown && penType == PEN_CURSOR && pressure == 0) {
            return;   // the mouse is drawing, and the pen only hovers
        }
        int kind = eraser ? PEN_ERASER : PEN_STYLUS;
        if (kind != inkKind && (eraser || inkKind == PEN_ERASER)) {
            kindSays(eraser ? PKind.Type.ERASER : PKind.Type.STYLUS);   // turned round: its colour changes too
        }
        inkKind = kind;
        penType = kind;
        penFeels(pressure, tiltX, tiltY);
        penAt(x, y, true, true);
    }

    public void penKindEvent(PKindEvent ev) {
        if (!inkHolds()) {
            setPenType();
        }
    }

    public void penLevelEvent(PLevelEvent ev) {
        if (AlcGeometry.replaying) {
            return;   // a shape is being traced for the brush: the real pen waits
        }
        if (inkHolds() || pm == null) {
            return;   // Kinseam: Windows Ink has the pen
        }
        boolean tablet = pm.pen.getKind().getType() != PKind.Type.CURSOR;
        // Kinseam: the mouse took over (see setPenLocation) and now the tablet pen is back
        if (penType == PEN_CURSOR && tablet) {
            setPenType();
        }
        // Register the pen pressure, tilt and location 
        // Do this only if this is an actual pen
        // Otherwise register pen location using the mouse
        if (penType != PEN_CURSOR) {
            if (tablet) {   // (in a pen's stroke the library may call it the mouse for a while: that says nothing of pressure)
                penFeels(pm.pen.getLevelValue(PLevel.Type.PRESSURE), pm.pen.getLevelValue(PLevel.Type.TILT_X), pm.pen.getLevelValue(PLevel.Type.TILT_Y));
            }
            // If this event is a movement
            if (ev.isMovement()) {
                float x = 0, y = 0;
                boolean hasX = false, hasY = false;
                for (PLevel level : ev.levels) {
                    if (level.getType() == PLevel.Type.X) {
                        x = level.value;
                        hasX = true;
                    } else if (level.getType() == PLevel.Type.Y) {
                        y = level.value;
                        hasY = true;
                    }
                }
                penAt(x, y, hasX, hasY);
            }
        }
    }

    /** How hard the tablet's pen is pressed (0..1, as it comes) and how it leans */
    private void penFeels(float pressure, float tiltX, float tiltY) {
        penSense.report(pressure, penDown, System.nanoTime() / 1000000);
        // Pressure and tilt is only good when the pen is down
        if (penDown) {
            // parabolic sensitivity
            penPressure = pressure * pressure;
            // Kinseam: Steady Hand calms a jumpy pressure sensor too
            if (steadyPen != null && steadyPen.on() && steadying()) {
                long now = System.nanoTime();
                penPressure = steadyPressureStarted ? steadyPen.pressure(penPressure, now) : steadyPen.startPressure(penPressure, now);
                steadyPressureStarted = true;
            }
            penTilt.x = tiltX;
            penTilt.y = tiltY;
            if (pressure > 0) {
                mostTilt = Math.max(mostTilt, (float) Math.hypot(tiltX, tiltY));
            }
        }
    }

    /** Where the tablet's pen is, even when it is up. A report can carry only x or only y */
    private void penAt(float x, float y, boolean hasX, boolean hasY) {
        boolean steadyThis = penDown && !shiftHeld && steadyPen != null && steadyPen.on() && steadying();
        if (steadyThis) {
            // (start from where the pen really is, not the steadied point)
            penLocation.x = steadyPen.rawX();
            penLocation.y = steadyPen.rawY();
        }
        if (hasX) {
            penLocation.x = x;
        }
        if (hasY) {
            penLocation.y = y;
        }
        if (penDown && shiftHeld) {
            float[] c = snap(penLocation.x, penLocation.y);
            penLocation.x = c[0];
            penLocation.y = c[1];
        } else if (steadyThis) {
            // Kinseam: Steady Hand - brushes that read the pen's own position get it steadied
            float[] c = steadyPen.move(penLocation.x, penLocation.y, System.nanoTime());
            penLocation.x = c[0];
            penLocation.y = c[1];
        }
        penLocationChanged = true;
    }

    public void penButtonEvent(PButtonEvent arg0) {
    }

    public void penScrollEvent(PScrollEvent arg0) {
    }

    public void penTock(long arg0) {
    }

    /** Vector Canvas
     *  Draws the canvas in full, including all shapes,
     *  the background and buffImage if any.
     */
    class VectorCanvas extends JPanel implements AlcConstants {

        boolean transparent = false;
        private int width,  height;

        @Override
        public void paintComponent(Graphics g) {

            super.paintComponent(g);

            width = Alchemy.canvas.getWidth();
            height = Alchemy.canvas.getHeight();

            Graphics2D g2 = (Graphics2D) g;

            // Get the PDF Content Byte
            PdfContentByte cb = null;

            if (g2 instanceof PdfGraphics2D) {
                PdfGraphics2D g2pdf = (PdfGraphics2D) g2;
                cb = g2pdf.getContent();
            }

            if (Alchemy.canvas.smoothing) {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            } else {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            }

            // Do not draw the background when creating a transparent image
            if (!transparent) {
                // Paint background without transparency
                Color bgColor = Alchemy.canvas.getBackgroundColor();
                g2.setColor(new Color(bgColor.getRed(), bgColor.getGreen(), bgColor.getBlue()));
                g2.fillRect(0, 0, width, height);
            }

            // PDF READER
            if (Alchemy.session.pdfReadPage != null) {

                // Remember the old transform settings
                AffineTransform at = g2.getTransform();

                int pageWidth = (int) Alchemy.session.pdfReadPage.getWidth();
                int pageHeight = (int) Alchemy.session.pdfReadPage.getHeight();
                PDFRenderer renderer = new PDFRenderer(Alchemy.session.pdfReadPage, g2, new Rectangle(0, 0, pageWidth, pageHeight), null, Alchemy.canvas.getBackgroundColor());
                try {
                    Alchemy.session.pdfReadPage.waitForFinish();
                    renderer.run();
                } catch (InterruptedException ex) {
                    ex.printStackTrace();
                }

                // Revert to the old transform settings
                g2.setTransform(at);

            }

            // Draw Image (not into the transparent stroke layer: the canvas paints it underneath)
            if (!transparent && Alchemy.canvas.isImageDisplayEnabled() && Alchemy.canvas.isImageSet()) {
                Point p = Alchemy.canvas.getImageLocation();
                g2.drawImage(Alchemy.canvas.getImage(), p.x, p.y, null);
            }


            // Draw the shapes, create, and affect lists
            Alchemy.canvas.stampLiveMirror();
            for (ArrayList l : Alchemy.canvas.arrangedLists()) {   // Kinseam puppets: an SVG or a PDF has the layers in their order too
                paintShapes(g2, l, 0, l.size(), cb);
            }
            paintGuides(g2);
            g2.dispose();
        }

        /** Kinseam: draw shapes from..to-1 of a list (the original per-shape drawing code) */
        void paintShapes(Graphics2D g2, java.util.List list, int from, int to, PdfContentByte cb) {
                for (int i = from; i < to; i++) {
                    AlcShape currentShape = (AlcShape) list.get(i);
                    Paint paint = currentShape.getPaint();
                    // Kinseam Motion: drawn where any carry puts it
                    java.awt.geom.GeneralPath drawn = currentShape.drawPath();
                    // Kinseam blend modes (the PDF gets its own blend state instead)
                    java.awt.Composite savedComposite = null;
                    boolean pdfBlend = false;
                    if (currentShape.blend != BLEND_NORMAL && cb == null
                            && (AlcParallel.onImage(g2) || g2 instanceof org.apache.batik.svggen.SVGGraphics2D)) {
                        // pictures blend through AlcBlend; the SVG writer turns it into mix-blend-mode
                        savedComposite = g2.getComposite();
                        g2.setComposite(AlcBlend.composite(currentShape.blend));
                    } else if (currentShape.blend != BLEND_NORMAL && cb != null) {
                        pdfBlend = setPdfBlend(cb, AlcBlend.PDF[currentShape.blend]);
                    }

                    
                    // LINE
                    if (currentShape.style == STYLE_STROKE) {
                        //g2.setStroke(new BasicStroke(currentShape.lineWidth, BasicStroke.CAP_SQUARE, BasicStroke.JOIN_BEVEL));
                        g2.setStroke(new BasicStroke(currentShape.drawWidth(), BasicStroke.CAP_ROUND, BasicStroke.JOIN_BEVEL));

                        // If this shape is a gradient and we are making a PDF
                        if (paint instanceof GradientPaint && cb != null) {
                            drawTransparentGradient(cb, g2, (GradientPaint) paint, drawn, false);
                        } else {
                            g2.setPaint(paint);
                            g2.draw(drawn);
                        }

                    // SOLID
                    } else {

                        // If this shape is a gradient and we are making a PDF
                        if (paint instanceof GradientPaint && cb != null) {
                            drawTransparentGradient(cb, g2, (GradientPaint) paint, drawn, true);
                        } else {
                            g2.setPaint(paint);
                            g2.fill(drawn);
                        }


                    }
                    // Kinseam Live Mirror
                    if (currentShape.mirror != null) {
                        java.awt.geom.AffineTransform saved = g2.getTransform();
                        for (java.awt.geom.AffineTransform t : currentShape.mirror) {
                            g2.transform(t);
                            g2.setPaint(paint);
                            if (currentShape.style == STYLE_STROKE) {
                                g2.draw(drawn);
                            } else {
                                g2.fill(drawn);
                            }
                            g2.setTransform(saved);
                        }
                    }
                    if (savedComposite != null) {
                        g2.setComposite(savedComposite);
                    }
                    if (pdfBlend) {
                        setPdfBlend(cb, "Normal");
                    }
                }
        }

        /** Kinseam: set the PDF's blend mode for what is drawn next. A graphics state is set
         *  rather than saved and restored, so the PDF writer's idea of the current colour holds. */
        private boolean setPdfBlend(PdfContentByte cb, String mode) {
            PdfGState gs = new PdfGState();
            gs.setBlendMode(new com.lowagie.text.pdf.PdfName(mode));
            cb.setGState(gs);
            return true;
        }

        /** Kinseam: guides, as drawn at the end of a full paint */
        void paintGuides(Graphics2D g2) {
            if (Alchemy.canvas.isGuideEnabled()) {
                for (int i = 0; i < Alchemy.canvas.guideShapes.size(); i++) {
                    AlcShape currentShape = Alchemy.canvas.guideShapes.get(i);
                    // LINE
                    if (currentShape.style == STYLE_STROKE) {
                        //g2.setStroke(new BasicStroke(currentShape.lineWidth, BasicStroke.CAP_SQUARE, BasicStroke.JOIN_BEVEL));
                        g2.setStroke(new BasicStroke(currentShape.lineWidth, BasicStroke.CAP_ROUND, BasicStroke.JOIN_BEVEL));
                        g2.setColor(currentShape.color);
                        g2.draw(currentShape.path());
                    // SOLID
                    } else {
                        g2.setColor(currentShape.color);
                        g2.fill(currentShape.path());
                    }
                }
            }

        }

        /** Kinseam: background parts (colour, PDF page, image) and quality hints */
        PdfContentByte paintBackground(Graphics2D g2) {
            width = Alchemy.canvas.getWidth();
            height = Alchemy.canvas.getHeight();
            PdfContentByte cb = null;
            if (g2 instanceof PdfGraphics2D) {
                cb = ((PdfGraphics2D) g2).getContent();
            }
            if (Alchemy.canvas.smoothing) {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            } else {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            }
            if (!transparent) {
                Color bgColor = Alchemy.canvas.getBackgroundColor();
                g2.setColor(new Color(bgColor.getRed(), bgColor.getGreen(), bgColor.getBlue()));
                g2.fillRect(0, 0, width, height);
            }
            if (Alchemy.session.pdfReadPage != null) {
                AffineTransform at = g2.getTransform();
                int pageWidth = (int) Alchemy.session.pdfReadPage.getWidth();
                int pageHeight = (int) Alchemy.session.pdfReadPage.getHeight();
                PDFRenderer renderer = new PDFRenderer(Alchemy.session.pdfReadPage, g2, new Rectangle(0, 0, pageWidth, pageHeight), null, Alchemy.canvas.getBackgroundColor());
                try {
                    Alchemy.session.pdfReadPage.waitForFinish();
                    renderer.run();
                } catch (InterruptedException ex) {
                    ex.printStackTrace();
                }
                g2.setTransform(at);
            }
            if (!transparent && Alchemy.canvas.isImageDisplayEnabled() && Alchemy.canvas.isImageSet()) {
                Point p = Alchemy.canvas.getImageLocation();
                g2.drawImage(Alchemy.canvas.getImage(), p.x, p.y, null);
            }
            return cb;
        }


        /** Draw a transparent gradient to the PDF */
        private void drawTransparentGradient(PdfContentByte cb, Graphics2D g2, GradientPaint gp, GeneralPath path, boolean fill) {

            //Create template
            PdfTemplate template = cb.createTemplate(width, height);

            //Prepare transparent group
            PdfTransparencyGroup transGroup = new PdfTransparencyGroup();
            transGroup.put(PdfName.CS, PdfName.DEVICERGB);
            transGroup.setIsolated(true);
            transGroup.setKnockout(false);
            template.setGroup(transGroup);

            //Prepare graphic state
            PdfGState gState = new PdfGState();
            PdfDictionary maskDict = new PdfDictionary();
            maskDict.put(PdfName.TYPE, PdfName.MASK);
            maskDict.put(PdfName.S, new PdfName("Luminosity"));
            maskDict.put(new PdfName("G"), template.getIndirectReference());
            gState.put(PdfName.SMASK, maskDict);
            cb.setGState(gState);

            // Create a gradient to use as the mask
            // Also flip the Y location
            PdfShading shading = PdfShading.simpleAxial(
                    cb.getPdfWriter(),
                    (float) gp.getPoint1().getX(),
                    (float) (height - gp.getPoint1().getY()),
                    (float) gp.getPoint2().getX(),
                    (float) (height - gp.getPoint2().getY()),
                    Color.WHITE,
                    Color.BLACK,
                    true,
                    true);
            template.paintShading(shading);

            // Draw the actual color under the mask
            g2.setColor(gp.getColor1());
            // SOLID
            if (fill) {
                g2.fill(path);
            // LINE    
            } else {
                g2.draw(path);
            }

        }
    }
}
