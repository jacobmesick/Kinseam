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
import java.awt.geom.*;
import java.io.Serializable;
import java.util.ArrayList;

/**
 * A shape class used by Alchemy<br>
 * The main shape is stored as a {@link GeneralPath} object
 * with other variables defining the color, style, alpha etc...
 */
public class AlcShape implements AlcConstants, Cloneable, Serializable {

    //////////////////////////////////////////////////////////////
    // SHAPE ATTRIBUTES
    //////////////////////////////////////////////////////////////
    /** The main path stored as a GeneralPath */
    private GeneralPath path;
    /** Kinseam's new engine: what the shape is made of, when its brush gave that instead of an outline (then path is null) */
    private transient volatile AlcInk ink;

    /** The outline, built now if the shape is kept as ink. Don't change it in place: that is own() */
    GeneralPath path() {
        AlcInk k = ink;
        return k != null ? k.outline() : path;
    }

    /** The outline to change in place: from here on the shape is an outline */
    private GeneralPath own() {
        AlcInk k = ink;
        if (k != null) {
            path = new GeneralPath(k.outline());   // (its own: another shape may be made of the same ink)
            ink = null;
        }
        return path;
    }

    private void own(GeneralPath p) {
        path = p;
        ink = null;
    }

    /** Kinseam's new engine: the shape as ink in place of its outline (a brush, for a stroke it lays out) */
    public void setInk(AlcInk k) {
        dots = null;
        changes++;
        path = null;
        ink = k;
    }

    /** It has an outline, or ink to make one from (asking builds nothing) */
    public boolean hasPath() {
        return ink != null || path != null;
    }

    /** null: the shape is an outline */
    public AlcInk getInk() {
        return ink;
    }

    /** Kinseam: bumped by every setter, so the canvas knows which strokes changed */
    transient int changes = 0;
    /** Kinseam: when the shape was made (AlcTime.ms), for the stroke outline; 0 when opened from a file */
    transient long born = AlcTime.ms();

    /** Kinseam: call after changing the path in place (without setPath) */
    public void touch() {
        AlcInk k = ink;
        if (k != null) {
            path = k.outline();   // the one that was changed
            ink = null;
        }
        changes++;
        dots = null;
    }

    /** Kinseam fast dots: the dots this shape's path is made of (see AlcDotSprites) */
    static final class Dots {

        final float[] x, y, r;
        final byte[] kind;
        final int n;
        final boolean mayOverlap;
        final GeneralPath path;

        Dots(float[] x, float[] y, float[] r, byte[] kind, int n, boolean mayOverlap, GeneralPath path) {
            this.x = x;
            this.y = y;
            this.r = r;
            this.kind = kind;
            this.n = n;
            this.mayOverlap = mayOverlap;
            this.path = path;
        }
    }
    transient Dots dots;
    /** Kinseam: the graphics card's own notes on this shape (AlcGpu's geometry; the second for the view beside the canvas) */
    transient Object geo, geoBeside;
    /** Kinseam Clips: on a clip's stand-in, the copy's stroke changes it last followed */
    transient int clipSeen = Integer.MIN_VALUE;

    /**
     * Kinseam fast dots: tell the canvas this shape's current path is exactly these dots
     * (outlines from AlcDotSprites.outline), so it can stamp them instead of filling the
     * path. Call right after setPath. The arrays are kept, not copied: hand over fresh
     * arrays (or ones you no longer change). Anything that changes the path later
     * (setPath, transforms, appending) drops the dots and the path is filled as usual.
     * @param mayOverlap    true if dots can overlap: then only fully opaque dots are stamped,
     *                      so translucent overlaps keep the path's look
     */
    public void setDots(float[] x, float[] y, float[] r, byte[] kind, int n, boolean mayOverlap) {
        dots = n > 0 ? new Dots(x, y, r, kind, n, mayOverlap, path()) : null;
    }

    /** Kinseam Live Mirror: extra copies drawn through these transforms (set once, when the
     *  stroke first reaches the canvas while Mirror is on) */
    transient AffineTransform[] mirror;
    /** Kinseam: the brush that drew this stroke (for brushes set to skip the GPU effects) */
    transient String brush;
    /** Kinseam: what each brush and effect keeps for this shape while it is off the canvas (AlcUndone) */
    transient java.util.IdentityHashMap<AlcUndone<?>, Object> undone;
    /** Kinseam brush cost: the brush list's name for what drew this (a Brush Lab brush by its own name) */
    transient String costName;
    /** Kinseam Live Mirror: the stroke has been looked at (strokes Mirror copied itself are marked too) */
    transient boolean mirrorChecked;

    /** Kinseam: draw this stroke again through each of these transforms (Mirror) - the copies
     *  follow the stroke as it moves, changes colour or fades. null for none. */
    public void setMirror(AffineTransform[] m) {
        if (m != mirror) {
            mirror = m;
            changes++;
        }
        mirrorChecked = true;
    }

    public AffineTransform[] getMirror() {
        return mirror;
    }

    /** Kinseam Motion: how far Motion has carried this stroke while a brush animated it.
     *  Drawn on top of the path (the brush keeps its own coordinates); null for none.
     *  Never changed in place: setCarry hands over a new transform each time. */
    private transient volatile AffineTransform carry;
    /** Kinseam Motion (Tunnel fog): how much of this stroke shows, 0 to 1 */
    private transient volatile float fade = 1f;
    /** drawPath() cache: the carried path and what it was made from */
    private static final class Carried {

        final GeneralPath from, out;
        final AffineTransform carry;
        final int changes;
        final Point2D end;

        Carried(GeneralPath from, AffineTransform carry, int changes, Point2D end, GeneralPath out) {
            this.from = from;
            this.carry = carry;
            this.changes = changes;
            this.end = end;
            this.out = out;
        }
    }
    private transient volatile Carried carried;
    /** getPaint() cache for a faded colour or gradient */
    private transient volatile Object[] faded;
    /** changes made by Motion's carry and fade (the drawing moved, the stroke itself did not) */
    private transient volatile int motionChanges;

    /** Kinseam: changes to the stroke itself - its outline, colour, style - leaving out Motion's
     *  carry and fade (the audio reactions use it to notice a brush redrawing the stroke) */
    int ownChanges() {
        return changes - motionChanges;
    }

    /** Kinseam: a count that goes up whenever the stroke changes (its path, style, Motion's carry
     *  or fade): Brush Lab's walls notice moved shapes by it */
    public int changeCount() {
        return changes;
    }

    /** Kinseam Motion: the move Motion has carried this stroke by (null for none; never changed in place) */
    public AffineTransform getCarry() {
        return carry;
    }

    /** Kinseam Motion: draw this stroke moved by t (null to stop). Keep t: don't change it later. */
    void setCarry(AffineTransform t) {
        if (t != null && t.isIdentity()) {
            t = null;
        }
        if (t != carry) {
            carry = t;
            widen = 0;
            changes++;
            motionChanges++;
        }
    }

    /** Kinseam puppets: how much the carry widens the lines (Motion's doesn't) */
    private transient volatile float widen;

    /** Kinseam puppets: this stroke's part is there now, and shows so much of it. True if that is new. Keep t: don't change it later */
    boolean carryOn(AffineTransform t, float show) {
        if (t != null && t.isIdentity()) {
            t = null;
        }
        if (t == carry && show == fade) {
            return false;
        }
        if (t != carry) {
            carry = t;
            widen = t == null ? 0 : (float) Math.sqrt(Math.abs(t.getDeterminant()));
        }
        fade = show;
        changes++;
        motionChanges++;
        return true;
    }

    /** Kinseam puppets, Symmetry: the reverse of this stroke on the part on the other side. It is on no list of the canvas:
     *  it is there when the canvas is drawn, made of what this shape is made of (AlcPuppets.reverse) */
    transient AlcShape reverse;
    /** ... and on such a one, the shape it is the reverse of */
    transient AlcShape reverseOf;
    private transient int reverseSeen = Integer.MIN_VALUE;

    AlcShape reverse() {
        AlcShape r = reverse;
        if (r == null) {
            AlcLivingDrawing.Stroke was = newDrawn;
            newDrawn = null;
            r = new AlcShape();
            newDrawn = was;
            r.reverseOf = this;
            r.mirrorChecked = true;
            r.born = born;
            reverse = r;
        }
        int now = ownChanges();
        if (r.reverseSeen != now || r.path != path || r.ink != ink || r.dots != dots || r.mirror != mirror) {
            r.reverseSeen = now;
            r.path = path;
            r.ink = ink;
            r.dots = dots;
            r.mirror = mirror;
            r.color = color;
            r.alpha = alpha;
            r.blend = blend;
            r.shading = shading;
            r.shadeDepth = shadeDepth;
            r.travel = travel;
            r.style = style;
            r.gradientPaint = gradientPaint;
            r.texturePaint = texturePaint;
            r.grain = grain;
            r.grainStrength = grainStrength;
            r.grainSize = grainSize;
            r.grainX = grainX;
            r.grainY = grainY;
            r.grainMade = null;
            r.faded = null;
            r.lineWidth = lineWidth;
            r.pathClosed = pathClosed;
            r.penShape = penShape;
            r.changes++;
        }
        r.brush = brush;
        r.costName = costName;
        r.setLeave(leave);
        return r;
    }

    /** Kinseam puppets: look at it from somewhere else for a moment, without anyone noticing; what() puts it back */
    Object[] lookFrom(AffineTransform t) {
        Object[] was = {carry, Float.valueOf(widen), Float.valueOf(fade), carried};
        carry = t.isIdentity() ? null : t;
        widen = (float) Math.sqrt(Math.abs(t.getDeterminant()));
        fade = 1;
        return was;
    }

    void lookBack(Object[] was) {
        carry = (AffineTransform) was[0];
        widen = ((Float) was[1]).floatValue();
        fade = ((Float) was[2]).floatValue();
        carried = (Carried) was[3];
    }

    /** Kinseam puppets: the line width as it is drawn */
    float drawWidth() {
        float w = widen;
        return w == 0 ? lineWidth : lineWidth * w;
    }

    /** Kinseam Motion: the outline as drawn - the path, moved by the carry if there is one */
    GeneralPath drawPath() {
        AffineTransform t = carry;
        GeneralPath p = path();
        if (t == null || p == null) {
            return p;
        }
        Point2D end = p.getCurrentPoint();
        Carried c = carried;
        if (c != null && c.from == p && c.carry == t && c.changes == changes
                && (end == null ? c.end == null : end.equals(c.end))) {
            return c.out;
        }
        GeneralPath out = new GeneralPath(p);
        out.transform(t);
        carried = new Carried(p, t, changes, end, out);
        return out;
    }

    /** Kinseam Motion: move the path (and spine and gradient) by the carry for good, and drop it */
    void bakeCarry() {
        AffineTransform t = carry;
        if (t == null) {
            return;
        }
        if (own() != null) {
            path.transform(t);
        }
        if (spine != null) {
            for (Point2D.Float q : spine) {
                t.transform(q, q);
            }
        }
        if (gradientPaint != null) {
            GradientPaint gp = gradientPaint;
            Point2D a = t.transform(gp.getPoint1(), null), b = t.transform(gp.getPoint2(), null);
            gradientPaint = new GradientPaint((float) a.getX(), (float) a.getY(), gp.getColor1(),
                    (float) b.getX(), (float) b.getY(), gp.getColor2(), gp.isCyclic());
        }
        carry = null;
        carried = null;
        dots = null;
        changes++;
    }

    /** Kinseam Motion (Tunnel fog): how much of this stroke shows, 0 to 1 */
    float getFade() {
        return fade;
    }

    /** Kinseam Motion (Tunnel fog): show this much of the stroke, 0 to 1 */
    void setFade(float f) {
        f = f != f ? 1f : Math.max(0f, Math.min(1f, f));
        if (f != fade) {
            fade = f;
            changes++;
            motionChanges++;
        }
    }

    /** Kinseam's new engine: solid strokes cover this one completely, so the card leaves it out (AlcStrokeRoom) */
    private transient volatile boolean hidden;
    /** ... and how much of it is left as it leaves the canvas, 1 to 0 */
    private transient volatile float leave = 1f;

    public boolean isHidden() {
        return hidden;
    }

    /** True if that changed */
    boolean setHidden(boolean on) {
        if (hidden == on) {
            return false;
        }
        hidden = on;
        changes++;
        motionChanges++;
        return true;
    }

    void setLeave(float f) {
        if (f != leave) {
            leave = f;
            changes++;
            motionChanges++;
        }
    }

    /** Kinseam: the alpha the stroke is drawn with (its own, times the fog's fade) */
    int drawAlpha() {
        float f = fade * leave;
        return f >= 1f ? alpha : Math.round(alpha * f);
    }

    private static Color fadeColor(Color c, float f) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.round(c.getAlpha() * f));
    }

    /** Kinseam: the shape as it is drawn, and any mirrored copies (Flow's walls: Shapes) */
    public java.util.List<java.awt.Shape> wallPaths() {
        java.util.List<java.awt.Shape> l = new java.util.ArrayList<java.awt.Shape>(1);
        GeneralPath p = drawPath();
        if (p == null) {
            return l;
        }
        l.add(p);
        AffineTransform[] m = mirror;
        if (m != null) {
            for (AffineTransform t : m) {
                l.add(t.createTransformedShape(p));
            }
        }
        return l;
    }

    /** Kinseam: drawn filled (Fill style), not as a line */
    public boolean isFilled() {
        return style == STYLE_FILL;
    }

    /** Kinseam: the area this stroke paints, line width and any mirrored copies included */
    Rectangle2D drawBounds() {
        Rectangle2D b = drawPath().getBounds2D();
        double pad = (style == STYLE_STROKE ? drawWidth() : 0) + 2;
        b = new Rectangle2D.Double(b.getX() - pad, b.getY() - pad, b.getWidth() + 2 * pad, b.getHeight() + 2 * pad);
        AffineTransform[] m = mirror;
        if (m != null) {
            Rectangle2D u = b;
            for (AffineTransform t : m) {
                u = u.createUnion(t.createTransformedShape(b).getBounds2D());
            }
            b = u;
        }
        return b;
    }
    /** Color of this shape */
    Color color;
    /** Alpha of this shape */
    int alpha = 255;
    /** Kinseam: how this stroke mixes with what is under it (AlcConstants.BLEND_*), taken from the
     *  canvas when the shape is made, like its transparency */
    int blend = newBlend;
    /** Kinseam living SVG: how the stroke this shape belongs to was drawn (null: not known) */
    transient AlcLivingDrawing.Stroke drawn = newDrawn;
    {
        // Kinseam puppets: a stroke on a part stands where the part is from its first moment
        if (drawn != null && drawn.part != null && AlcPreviewSandbox.current == null) {
            carryOn(drawn.carry, drawn.show);
        }
    }
    /** Kinseam: it came with an opened living drawing, whose own brushes move it: no other brush takes it for one of its strokes */
    transient boolean opened;
    /** the stroke being drawn (or grown) now: shapes made meanwhile are its. Swing thread */
    static AlcLivingDrawing.Stroke newDrawn;
    /** Kinseam: the canvas's blend mode for new strokes (kept here so making a shape needs no canvas) */
    static volatile int newBlend = 0;
    /** Kinseam stroke shading on the graphics card: flat (as drawn), metal or glass */
    public static final int SHADE_FLAT = 0, SHADE_METAL = 1, SHADE_GLASS = 2, SHADE_OIL = 3;
    /** Kinseam: this stroke's shading (SHADE_*), its bevel depth and its Travel pulse, 0..1; never in SVG */
    int shading;
    float shadeDepth = 0.5f, travel;
    /** Style of this shape - (1) LINE or (2) SOLID FILL */
    int style;
    /** The Gradient of this shape (if available) */
    private GradientPaint gradientPaint;
    /** Kinseam: any other paint (Texture Fill's moving textures) - drawn before gradient or colour */
    private transient Paint texturePaint;
    /** Kinseam: a greyscale grain the stroke is painted through (Brush Lab), or null; its strength and size */
    private transient String grain;
    private transient float grainStrength = 1, grainSize = 100;
    /** Kinseam: Grain X / Grain Y, the texture slid inside the shape (px) */
    private transient float grainX, grainY;
    /** the last grain paint and what it was made for (colour object, alpha) */
    private transient Object[] grainMade;
    /** Line Weight if the style is line */
    float lineWidth;
    /** Line smoothing global setting */
    private static boolean lineSmoothing = true;
    /** The last point */
    private Point2D.Float lastPoint;
    /** If the path has been closed or not */
    private boolean pathClosed = false;
    /** If this shape has been created with pen strokes or not */
    private boolean penShape = false;
    /** Keep track of the number of points added */
    private int totalPoints = 0;
    /** For shapes drawn as a line with a variable width, this is the spine of the shape */
    private ArrayList<Point2D.Float> spine;
    /** For shapes drawn as a line with a variable width, this is the width of the shape */
    private ArrayList<Float> spineWidth;
    /** Utility variable used for storing the sort index of an array of AlcShapes */
    private int sortIndex = 0;
    //////////////////////////////////////////////////////////////
    // SHAPE PREFERENCES
    //////////////////////////////////////////////////////////////
    /** For drawing smaller marks - draw lines until x points have been made */
    private final int startPoints = 5;
    /** Minimum distance until points are added */
    private final int minDistance = 5;

    /** Kinseam: filled shapes keep close points (small shapes keep their form); lines skip them as before */
    private double pointSpacing() {
        return style == STYLE_FILL ? 1.5 : minDistance;
    }
    /**
     * Kinseam: set by the canvas while it hands the brush the point where the pen lifted (Steady
     * Hand's catch-up): the line goes all the way there, however close it is to the last point.
     */
    static volatile boolean finalPoint;

    /** Minimum distance until spine points are added */
    private final int minDistanceSpine = 3;

    //////////////////////////////////////////////////////////////
    // CONSTRUCTORS
    //////////////////////////////////////////////////////////////
    /**
     * Creates a new instance of AlcShape with the default values
     * @param p Initial point to set the GeneralPath moveto
     */
    public AlcShape(Point p) {
        setup(p);
        setup();
    }

    /**
     * Creates a new instance of AlcShape with the default values
     * @param p Initial point to set the GeneralPath moveto
     */
    public AlcShape(Point2D.Float p) {
        setup(p);
        setup();
    }
    
    /**
     * Creates a new instance of AlcShape with defined values
     * @param p         Initial point to set the GeneralPath moveto
     * @param color     Color of the shape
     * @param alpha     Alpha value of the shape
     * @param style     Style of the shape - (1) LINE or (2) SOLID FILL 
     * @param lineWidth Line width of the shape
     */
    public AlcShape(Point p, Color color, int alpha, int style, float lineWidth) {
        setup(p);
        setup(color, alpha, style, lineWidth);
    }

    /**
     * Creates a new instance of AlcShape with defined values
     * @param p         Initial point to set the GeneralPath moveto
     * @param color    color of the shape
     * @param alpha     Alpha value of the shape
     * @param style     Style of the shape - (1) LINE or (2) SOLID FILL 
     * @param lineWidth Line width of the shape
     */
    public AlcShape(Point2D.Float p, Color color, int alpha, int style, float lineWidth) {
        setup(p);
        setup(color, alpha, style, lineWidth);
    }

    /** 
     * Creates a blank AlcShape object
     */
    public AlcShape() {
        // Create an empty shape
        own(new GeneralPath(GeneralPath.WIND_NON_ZERO, 1000));
        setup();
    }

    /**
     * Creates a new instance of AlcShape with the default values
     * @param path    GeneralPath path
     */
    public AlcShape(GeneralPath path) {
        setup(path);
        setup();
    }

    /**
     * Creates a new instance of AlcShape with defined values
     * @param path      GeneralPath path
     * @param color     Color of the shape
     * @param alpha     Alpha value of the shape
     * @param style     Style of the shape - (1) LINE or (2) SOLID FILL 
     * @param lineWidth Line width of the shape
     */
    public AlcShape(GeneralPath path, Color color, int alpha, int style, float lineWidth) {
        setup(path);
        setup(color, alpha, style, lineWidth);
    }

    //////////////////////////////////////////////////////////////
    // SHAPE INITILISATION
    //////////////////////////////////////////////////////////////
    private void setup(Point p) {
        setup(new Point2D.Float(p.x, p.y));
    }

    private void setup(Point2D.Float p) {
        // Create the path and move to the first point
        own(new GeneralPath(GeneralPath.WIND_NON_ZERO, 1000));
        path.moveTo(p.x, p.y);
        totalPoints++;
        savePoints(p);
    }

    private void setup(GeneralPath path) {
        // Add the path
        this.path = path;
        path.setWindingRule(GeneralPath.WIND_NON_ZERO);
        recalculateTotalPoints();
    }

    /** Setup the attributes of a shape
     * 
     * @param color     Color of the shape
     * @param alpha     Alpha value of the shape
     * @param style     Style of the shape - (1) LINE or (2) SOLID FILL 
     * @param lineWidth Line width of the shape
     */
    public void setup(Color color, int alpha, int style, float lineWidth) {
        this.alpha = alpha;
        setColor(color);
        this.style = style;
        if (lineWidth < 0) {
            lineWidth = 0;
        }
        this.lineWidth = lineWidth;
    }

    /** Set the attributes of this shape (Alpha/Color/Style/LineWidth)
     *  to the current values of the canvas
     */
    public void setup() {
        // a brush running on a private canvas (live preview, brush pictures) takes that canvas's values
        AlcCanvas c = AlcPreviewSandbox.current != null ? AlcPreviewSandbox.current.canvas : Alchemy.canvas;
        if (c == null) {
            return;   // no program round it: a tool that only wants the path
        }
        this.alpha = c.getAlpha();
        setColor(c.getColor());
        this.style = c.getStyle();
        if (c.getLineWidth() < 0) {
            this.lineWidth = 0;
        } else {
            this.lineWidth = c.getLineWidth();
        }
    }

    /** 
     * Add a curve point to the shape 
     * This method uses a simple smoothing algorithm to get rid of hard edges
     * @param p Point to curve to
     */
    public void curveTo(Point p) {
        curveTo(new Point2D.Float(p.x, p.y));
    }

    /** 
     * Add a curve point to the shape 
     * This method uses a simple smoothing algorithm to get rid of hard edges
     * @param p Point to curve to
     */
    public void curveTo(Point2D.Float p) {
        changes++;   // Kinseam: the stroke grew - renderers must not treat it as finished
        dots = null;
        if (lineSmoothing) {

            // Filter out repeats
            if (!p.equals(lastPoint)) {

                // At the start just draw lines so smaller marks can be made
                if (totalPoints < startPoints) {

                    own().lineTo(p.x, p.y);
                    savePoints(p);

                } else if (finalPoint) {
                    // Kinseam: the end of the line, where the pen lifted - curve right to it
                    own().quadTo(lastPoint.x, lastPoint.y, p.x, p.y);
                    savePoints(p);

                } else {

                    // Movement since the last point was drawn
                    double movement = p.distance(lastPoint);
                    //System.out.println(p.x + " " + lastPt.x);

                    // Test to see if this point has moved far enough
                    if (movement > pointSpacing()) {

                        // New control point value
                        Point2D.Float pt = new Point2D.Float();

                        // Average the points
                        pt.x = (lastPoint.x + p.x) / 2F;
                        pt.y = (lastPoint.y + p.y) / 2F;

                        // Add the Quadratic curve - control point x1, y1 and actual point x2, y2
                        own().quadTo(lastPoint.x, lastPoint.y, pt.x, pt.y);
                        savePoints(p);

                    }
                }
            }
        } else {
            lineTo(p);
        }
    }

    /**
     * Add a straight line point to the shape
     * @param p Point to draw a line to
     */
    public void lineTo(Point p) {
        lineTo(new Point2D.Float(p.x, p.y));
    }

    /**
     * Add a straight line point to the shape
     * @param p Point to draw a line to
     */
    public void lineTo(Point2D.Float p) {
        changes++;   // Kinseam: the stroke grew - renderers must not treat it as finished
        dots = null;
        // Filter out repeats
        if (!p.equals(lastPoint)) {
            // At the start just draw lines so smaller marks can be made
            if (totalPoints < startPoints) {

                own().lineTo(p.x, p.y);
                savePoints(p);

            } else {

                // Movement since the last point was drawn
                double movement = p.distance(lastPoint);

                // Test to see if this point has moved far enough
                if (movement > pointSpacing()) {
                    own().lineTo(p.x, p.y);
                    savePoints(p);
                }
            }
        }
    }

    /** 
     * Add a spine point for variable width lines
     * @param p     The point to add
     * @param width The width of the line
     */
    public void spineTo(Point2D.Float p, float width) {
        dots = null;
        this.penShape = true;
        if (spine == null) {
            spine = new ArrayList<Point2D.Float>(1000);
        }
        if (spineWidth == null) {
            spineWidth = new ArrayList<Float>(1000);
        }

        // Check that the pen location has changed
        if (Alchemy.canvas.isPenLocationChanged()) {
            // If this is the first point then add it
            if (spine.size() == 0) {
                spine.add(p);
                spineWidth.add(width);

            // If this is the second point onwards
            // Then check there has been enough movement    
            } else {
                Point2D.Float lastPt = spine.get(spine.size() - 1);
                double distance = p.distance(lastPt);
                if (distance > minDistanceSpine) {
                    spine.add(p);
                    spineWidth.add(width);
                    createSpine();
                }
            }
        }
    }

    /** Create the spine - redraws the variable width line based on the spine points */
    public void createSpine() {
        if (spine.size() > 0) {
            // Reset the shape and create the first point
            setPoint(spine.get(0));
            // Draw the outer points
            for (int i = 1; i < spine.size(); i++) {
                Point2D.Float p2 = spine.get(i - 1);
                Point2D.Float p1 = spine.get(i);
                float level = (spineWidth.get(i)).floatValue();
                Point2D.Float pOut = rightAngle(p1, p2, level);
                curveTo(pOut);
            }
            // Draw the inner points
            for (int j = 1; j < spine.size(); j++) {
                int index = (spine.size() - j);
                Point2D.Float p2 = spine.get(index);
                Point2D.Float p1 = spine.get(index - 1);
                float level = (spineWidth.get(index)).floatValue();
                Point2D.Float pIn = rightAngle(p1, p2, level);
                curveTo(pIn);
            }
            // Close the shape
            closePath();
        }
    }

    /** Append a GeneralPath to this shape
     * 
     * @param newPath   The path to be appended
     * @param connect   Connect the two paths together or not
     */
    public void append(GeneralPath newPath, boolean connect) {
        changes++;
        dots = null;
        own().append(newPath, connect);
    }

    /** 
     * Save the points to keep track of the total number of points
     * along with setting the last point
     * @param p     Point to be saved
     */
    private void savePoints(Point2D.Float p) {
        // Increment the total number of points
        totalPoints++;
        // Set the current point to the (original) last point value - not the altered pt value
        lastPoint = new Point2D.Float(p.x, p.y);
        penShape = true;
    }

    /** Move to the given Point
     * @param p Point to draw a line to
     */
    public void moveTo(Point p) {
        changes++;
        dots = null;
        own().moveTo(p.x, p.y);
    }

    /** Move to the given Point
     * @param p Point to draw a line to
     */
    public void moveTo(Point2D.Float p) {
        changes++;
        dots = null;
        own().moveTo(p.x, p.y);
    }

    /**
     *  Closes the current subpath by drawing a straight line back to the coordinates of the last moveTo
     */
    public void closePath() {
        changes++;
        dots = null;
        own().closePath();
        pathClosed = true;
    }

    //////////////////////////////////////////////////////////////
    // TRANSFORM FUNCTIONS
    //////////////////////////////////////////////////////////////
    /** Move the shape by the specified distance.
     *  Consecutive calls will accumulate the overall distance
     * @param x     x distance
     * @param y     y distance
     */
    public void move(double x, double y) {
        AffineTransform move = AffineTransform.getTranslateInstance(x, y);
        GeneralPath transformedPath = (GeneralPath) path().createTransformedShape(move);
        own(transformedPath);
    }

    /** Scale the shape by a certain factor
     * 
     * @param sx    X scale factor
     * @param sy    Y scale factor
     */
    public void scale(double sx, double sy) {
        AffineTransform scale = AffineTransform.getScaleInstance(sx, sy);
        GeneralPath transformedPath = (GeneralPath) path().createTransformedShape(scale);
        own(transformedPath);
    }

    /** Rotate the shape using the shapes centre as the anchor point
     * 
     * @param theta     The angle of rotation in radians
     */
    public void rotate(double theta) {
        Rectangle bounds = path().getBounds();
        int x = bounds.x + bounds.width / 2;
        int y = bounds.y + bounds.height / 2;
        rotate(theta, x, y);
    }

    /** Rotate the shape
     * 
     * @param theta     The angle of rotation in radians
     * @param x         The coordinates of the x anchor point
     * @param y         The coordinates of the y anchor point
     */
    public void rotate(double theta, double x, double y) {
        AffineTransform rotate = AffineTransform.getRotateInstance(theta, x, y);
        GeneralPath transformedPath = (GeneralPath) path().createTransformedShape(rotate);
        own(transformedPath);
    }

    //////////////////////////////////////////////////////////////
    // ALCSHAPE GETTERS/SETTERS
    //////////////////////////////////////////////////////////////
    /** 
     * Return the GeneralPath path
     * @return GeneralPath path
     */
    public GeneralPath getPath() {
        return path();
    }

    /**
     * Set the path using a GeneralPath
     * @param path
     */
    public void setPath(GeneralPath path) {
        changes++;
        own(path);
    }

    /**
     * Set (or reset perhaps) the shape with a single Point
     * @param p
     */
    public void setPoint(Point p) {
        setPoint(new Point2D.Float(p.x, p.y));
    }

    /**
     * Set (or reset perhaps) the shape with a single Point
     * @param p
     */
    public void setPoint(Point2D.Float p) {
        changes++;
        own(new GeneralPath(GeneralPath.WIND_NON_ZERO, 1000));
        path.moveTo(p.x, p.y);
        totalPoints = 1;
    }

    /** 
     * Return the total number of points in this shape
     * @return Total number of points
     */
    public int getTotalPoints() {
        return totalPoints;
    }

    /** 
     * Set the total number of points for this shape
     * Useful when creating a duplicate object
     * @param totalPoints   Total number of points
     */
    public void setTotalPoints(int totalPoints) {
        this.totalPoints = totalPoints;
    }

    /** 
     * Recalculates the number of points for this shape
     * Useful when shapes have been merged together
     */
    public void recalculateTotalPoints() {
        PathIterator count = path().getPathIterator(null);
        int numberOfPoints = 0;
        while (!count.isDone()) {
            numberOfPoints++;
            count.next();
        }
        this.totalPoints = numberOfPoints;
    }

    /** 
     * Return the last point
     * @return The last point
     */
    public Point2D.Float getLastPoint() {
        return lastPoint;
    }

    /** 
     * Set the last point for this shape
     * Useful when creating a duplicate object
     * @param lastPt   The last point
     */
    public void setLastPoint(Point2D.Float lastPt) {
        this.lastPoint = lastPt;
    }

    /**
     * Get the color of this shape
     * @return The color
     */
    public Color getColor() {
        return color;
    }

    /**
     * Set the color of this shape
     * @param color The color
     */
    public void setColor(Color color) {
        // Kinseam: skip no-op updates, so unchanged strokes stay in the render cache
        // (and no new Color is allocated every animation step)
        if (this.color != null && this.color.getAlpha() == alpha
                && (this.color.getRGB() & 0xFFFFFF) == (color.getRGB() & 0xFFFFFF)) {
            return;
        }
        changes++;
        this.color = new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
    }

    /**
     * Get the Paint to draw this shape
     * @return  GradientPaint if available else Color
     */
    Paint getPaint() {
        if (this.texturePaint != null) {
            return this.texturePaint;
        }
        String gn = grain;
        if (gn != null && color != null) {
            // the grain tinted with the colour at the alpha it is drawn with (the fog's fade included);
            // AlcGrain hands back the same paint for the same rounded settings
            int da = drawAlpha();
            Object[] m = grainMade;
            if (m != null && m[0] == gn && m[1] == color && ((Integer) m[2]).intValue() == da) {
                if (m[3] != null) {
                    return (Paint) m[3];
                }
            } else {
                Paint gp = AlcGrain.paint(gn, color, da, grainStrength, grainSize, grainX, grainY);
                grainMade = new Object[]{gn, color, Integer.valueOf(da), gp};
                if (gp != null) {
                    return gp;
                }
            }
        }
        Paint p = this.gradientPaint != null ? this.gradientPaint : this.color;
        float f = fade * leave;
        AffineTransform t = p instanceof GradientPaint ? carry : null;
        if ((f >= 1f && t == null) || p == null) {
            return p;
        }
        // Kinseam Motion: the fog fades the colour or gradient, and a gradient moves with the
        // carry (cached while nothing changes)
        Object[] c = faded;
        if (c != null && c[0] == p && ((Float) c[1]).floatValue() == f && c[3] == t) {
            return (Paint) c[2];
        }
        Paint out;
        if (p instanceof GradientPaint) {
            GradientPaint gp = (GradientPaint) p;
            Point2D a = gp.getPoint1(), b = gp.getPoint2();
            if (t != null) {
                a = t.transform(a, null);
                b = t.transform(b, null);
            }
            out = new GradientPaint(a, f >= 1f ? gp.getColor1() : fadeColor(gp.getColor1(), f), b,
                    f >= 1f ? gp.getColor2() : fadeColor(gp.getColor2(), f), gp.isCyclic());
        } else {
            out = fadeColor((Color) p, f);
        }
        faded = new Object[]{p, Float.valueOf(f), out, t};
        return out;
    }

    /** Kinseam: the blend mode (AlcConstants.BLEND_*) */
    public int getBlend() {
        return blend;
    }

    /** Kinseam: set the blend mode (AlcConstants.BLEND_*; anything else is Normal) */
    public void setBlend(int blend) {
        blend = blend < 0 || blend > BLEND_DIFFERENCE ? 0 : blend;
        if (blend != this.blend) {
            changes++;
            this.blend = blend;
        }
    }

    /** Kinseam: how the graphics card shades this stroke (SHADE_*) */
    public int getShading() {
        return shading;
    }

    /** Kinseam: the Metal / Glass bevel's depth, 0..1 */
    public float getShadeDepth() {
        return shadeDepth;
    }

    /** Kinseam: how bright the Travel pulse is, 0..1 (0: none) */
    public float getTravel() {
        return travel;
    }

    /** Kinseam: is there anything for the graphics card to shade */
    public boolean isShaded() {
        return shading != SHADE_FLAT || travel > 0;
    }

    /** Kinseam: set the shading (SHADE_*; anything else is flat), depth and travel (clamped to 0..1) */
    public void setShading(int kind, float depth, float travel) {
        kind = kind < SHADE_FLAT || kind > SHADE_OIL ? SHADE_FLAT : kind;
        depth = Float.isNaN(depth) ? 0.5f : Math.max(0, Math.min(1, depth));
        travel = Float.isNaN(travel) ? 0 : Math.max(0, Math.min(1, travel));
        if (kind != shading) {
            changes++;   // (Glass leaves the main picture; Depth and Travel are read fresh by the card every frame)
        }
        shading = kind;
        shadeDepth = depth;
        this.travel = travel;
        if (isShaded() && Alchemy.canvas != null && AlcGpu.isWanted()) {
            AlcGpuShade.startClock();   // the card keeps shaded strokes lit, even when nothing else moves
        }
    }

    /**
     * Get the alpha (transparency) value of this shape
     * @return Alpha value
     */
    public int getAlpha() {
        return alpha;
    }

    /**
     * Set the alpha (transparency) value of this shape
     * @param alpha Alpha value
     */
    public void setAlpha(int alpha) {
        if (alpha == this.alpha && (this.color == null || this.color.getAlpha() == alpha)) {
            return;
        }
        changes++;
        this.alpha = alpha;
        setColor(this.color);
    }

    /**
     * Set a color with alpha directly
     * @param color
     */
    public void setAlphaColor(Color color) {
        changes++;
        this.color = color;
    }

    /**
     * Get the style of this shape
     * @return  The style of this shape as {@link AlcConstants#STYLE_STROKE} or {@link AlcConstants#STYLE_FILL}
     */
    public int getStyle() {
        return style;
    }

    /**
     * Set the style of this shape
     * @param style  The style of this shape either {@link AlcConstants#STYLE_STROKE} or {@link AlcConstants#STYLE_FILL}
     */
    public void setStyle(int style) {
        changes++;
        this.style = style;
    }

    /** 
     * Get this shapes Gradient 
     * @return  The gradient
     */
    public GradientPaint getGradientPaint() {
        return gradientPaint;
    }

    /** 
     * Set this shapes gradient
     * @param gradientPaint The gradient
     */
    public void setGradientPaint(GradientPaint gradientPaint) {
        changes++;
        this.gradientPaint = gradientPaint;
    }

    /** The texture paint, or null */
    public Paint getTexturePaint() {
        return texturePaint;
    }

    /** Paint this shape with any Paint (a texture) instead of its gradient or colour; null to stop */
    public void setTexturePaint(Paint texturePaint) {
        changes++;
        this.texturePaint = texturePaint;
    }

    /** Kinseam: paint the stroke through a grain (a file AlcGrain knows), or plain (null) */
    public void setGrain(String name, float strength, float sizePct) {
        setGrain(name, strength, sizePct, 0, 0);
    }

    /** Kinseam: the same, the texture slid by ox, oy px inside the shape (Grain X / Grain Y) */
    public void setGrain(String name, float strength, float sizePct, float ox, float oy) {
        if (name != null && name.length() == 0) {
            name = null;
        }
        if ((name == null ? grain != null : !name.equals(grain)) || strength != grainStrength || sizePct != grainSize
                || ox != grainX || oy != grainY) {
            grain = name;
            grainStrength = strength;
            grainSize = sizePct;
            grainX = ox;
            grainY = oy;
            grainMade = null;
            changes++;
        }
    }

    /** Kinseam living SVG: the grain and texture another shape is painted with, at this scale */
    void takePaint(AlcShape from, float scale) {
        setGrain(from.grain, from.grainStrength, from.grainSize * scale, from.grainX * scale, from.grainY * scale);
        if (texturePaint != from.texturePaint) {
            setTexturePaint(from.texturePaint);
        }
    }

    /** Kinseam: the grain's name, or null */
    public String getGrain() {
        return grain;
    }

    /**
     * Get the line width of this shape
     * @return  The line width
     */
    public float getLineWidth() {
        return lineWidth;
    }

    /** 
     * Set the line width of this shape
     * @param lineWidth The line width
     */
    public void setLineWidth(float lineWidth) {
        changes++;
        this.lineWidth = lineWidth;
    }

    /** 
     * Check if line smoothing is on or off 
     * @return boolean for line smoothing
     */
    public static boolean isLineSmoothing() {
        return lineSmoothing;
    }

    /** 
     * Set the line smoothing variable for AlcShape
     * @param lineSmoothing boolean to set line smoothing on or off
     */
    public static void setLineSmoothing(boolean lineSmoothing) {
        AlcShape.lineSmoothing = lineSmoothing;
    }

    /** 
     * Get the bounds of this shape 
     * @return Rectangle representing the shapes bounds
     */
    public Rectangle getBounds() {
        return path().getBounds();
    }

    /**
     * Return if the path has been closed or not
     * @return  True if the path has been closed else false
     */
    public boolean isPathClosed() {
        return pathClosed;
    }

    void setPathClosed(boolean pathClosed) {
        this.pathClosed = pathClosed;
    }

    /** 
     * Return if this shape has been created with pen strokes or not
     * @return True if this shape has been created with pen strokes or else false
     */
    public boolean isPenShape() {
        return penShape;
    }

    void setPenShape(boolean penShape) {
        this.penShape = penShape;
    }

    /** 
     * Return if this shape uses a spine or not
     * @return True if the path uses a spine else false
     */
    public boolean hasSpine() {
        return spine != null;
    }

    /** 
     * Get the spine (used for variable width lines) of this shape
     * @return  An arraylist containing the spine
     */
    public ArrayList<Point2D.Float> getSpine() {
        return spine;
    }

    /** 
     * Set the spine (used for variable width lines) of this shape
     * @param spine  An arraylist containing the new spine
     */
    public void setSpine(ArrayList<Point2D.Float> spine) {
        changes++;
        this.spine = spine;
    }

    /** 
     * Get the spine width (used for variable width lines) of this shape
     * @return  An arraylist containing the spine width
     */
    public ArrayList<Float> getSpineWidth() {
        return spineWidth;
    }

    /** 
     * Set the spine width (used for variable width lines) of this shape
     * @param spineWidth  An arraylist containing the new spine width
     */
    public void setSpineWidth(ArrayList<Float> spineWidth) {
        changes++;
        this.spineWidth = spineWidth;
    }

    /**
     * Return a simple list of x,y points from this AlcShape object
     * @return  ArrayList<Point2D.Float> containing x,y points
     */
    public ArrayList<Point2D.Float> getPoints() {
        PathIterator pathIterator = path().getPathIterator(null);
        float[] points = new float[6];
        int allocate = (totalPoints > 0) ? totalPoints : 1000;
        ArrayList<Point2D.Float> list = new ArrayList<Point2D.Float>(allocate);

        while (!pathIterator.isDone()) {

            switch (pathIterator.currentSegment(points)) {
                case PathIterator.SEG_MOVETO:
                    list.add(new Point2D.Float(points[0], points[1]));
                    break;
                case PathIterator.SEG_LINETO:
                    list.add(new Point2D.Float(points[0], points[1]));
                    break;
                case PathIterator.SEG_QUADTO:
                    list.add(new Point2D.Float(points[2], points[3]));
                    break;
                case PathIterator.SEG_CUBICTO:
                    list.add(new Point2D.Float(points[4], points[5]));
                    break;
            }
            pathIterator.next();
        }
        return list;
    }

    //////////////////////////////////////////////////////////////
    // UTILITY
    //////////////////////////////////////////////////////////////
    /** Calculate a right angle perpendicular to the two given points at the given distance
     * 
     * @param p1        The first point
     * @param p2        The second point
     * @param distance  The distance away from the two points
     * @return          The point at a perpendicular right angle
     */
    public static Point2D.Float rightAngle(Point2D.Float p1, Point2D.Float p2, double distance) {
        // Calculate the angle between the last point and the new point
        double angle = Math.atan2(p1.y - p2.y, p1.x - p2.x) - MATH_HALF_PI;
        // Convert the polar coordinates to cartesian
        double x = p1.x + (distance * Math.cos(angle));
        double y = p1.y + (distance * Math.sin(angle));
        return new Point2D.Float((float) x, (float) y);
    }

    /** Get the sort index */
    public int getSortIndex() {
        return sortIndex;
    }

    /** Set the sort index */
    public void setSortIndex(int sortIndex) {
        this.sortIndex = sortIndex;
    }



    //////////////////////////////////////////////////////////////
    // CLONE STUFF
    //////////////////////////////////////////////////////////////
    /**
     * 'Deep' Clone this object using the existing style/color etc.. values
     * @return An new cloned object of this shape
     */
    @Override
    public Object clone() {
        //Deep copy
        AlcShape tempShape = new AlcShape(path(), this.color, this.alpha, this.style, this.lineWidth);
        cloneAttributes(tempShape);
        return tempShape;
    }

    /** 
     * A custom clone that adds a new GeneralPath to the shape
     * while keeping all of the style infomation.
     * Note that this function does not clone the spine.
     * 
     * @param tempPath  A GeneralPath to be added to the AlcShape
     * @return          The cloned shape
     */
    public AlcShape customClone(GeneralPath tempPath) {
        //Deep copy
        AlcShape tempShape = new AlcShape(tempPath);
        cloneAttributes(tempShape);
        return tempShape;
    }

    /** 
     * A custom clone that adds a new spine (variable width line) to the shape the creates the path 
     * while keeping all of the style infomation.
     * 
     * @param spine         The spine of the shape
     * @param spineWidth    The width of the spine
     * @return              The cloned shape
     */
    public AlcShape customClone(ArrayList<Point2D.Float> spine, ArrayList<Float> spineWidth) {
        //Deep copy
        AlcShape tempShape = new AlcShape();
        tempShape.setSpine(spine);
        tempShape.setSpineWidth(spineWidth);
        tempShape.createSpine();
        cloneAttributes(tempShape);
        return tempShape;
    }

    /** Clone other attributes of this shape */
    private void cloneAttributes(AlcShape tempShape) {
        tempShape.drawn = this.drawn;
        if (drawn != null && drawn.part != null) {
            tempShape.carryOn(carry, fade);
        }
        tempShape.opened = opened;
        tempShape.setAlpha(this.alpha);
        tempShape.setBlend(this.blend);
        tempShape.setShading(this.shading, this.shadeDepth, this.travel);
        tempShape.setStyle(this.style);
        tempShape.setLineWidth(this.lineWidth);
        tempShape.setTotalPoints(this.totalPoints);
        tempShape.setLastPoint(this.lastPoint);
        tempShape.setPathClosed(this.pathClosed);
        tempShape.setPenShape(this.penShape);
        tempShape.setGrain(this.grain, this.grainStrength, this.grainSize, this.grainX, this.grainY);
        if (this.gradientPaint != null) {
            GradientPaint gp = new GradientPaint(this.gradientPaint.getPoint1(), this.gradientPaint.getColor1(), this.gradientPaint.getPoint2(), this.gradientPaint.getColor2());
            tempShape.setGradientPaint(gp);
        }
    }
}
