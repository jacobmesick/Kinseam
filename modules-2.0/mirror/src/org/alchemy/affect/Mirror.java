/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Copyright (c) 2007-2010 Karl D.D. Willis
 *  Kaleidoscope added for Kinseam (community edition)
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
package org.alchemy.affect;

import org.alchemy.core.*;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GradientPaint;
import java.awt.event.*;
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Mirror Module
 * Horizontal and vertical reflections (Karl D.D. Willis), plus a Kaleidoscope
 * mode for Kinseam: 2 to 12 segments turning around the mirror centre,
 * optionally reflected inside each segment like a real kaleidoscope.
 * Move sets the centre for both.
 * @author Karl D.D. Willis
 */
public class Mirror extends AlcModule implements AlcConstants {

    private AlcToolBarSubSection subToolBarSection;
    private boolean horizontal = true;
    private boolean vertical = false;
    private boolean kaleidoscope = false;
    private int segments = 6;
    private boolean reflect = true;
    private int baseHorizontalAxis, horizontalAxis, baseVerticalAxis, verticalAxis;
    private boolean selectAxis = false;
    private boolean firstSelect = false;
    /** Mirror is switched on */
    private boolean on = false;
    /** The centre was put somewhere with Move (else it is the middle of the canvas) */
    private boolean moved = false;
    /** The canvas size the centre was set for */
    private int sizeW, sizeH;
    /** The copies made of every shape, rebuilt when the settings or centre change */
    private List<AffineTransform> transforms = new ArrayList<AffineTransform>();
    /** The transforms as handed to strokes (one array per mirror setup) */
    private AffineTransform[] transformArray;
    private int builtFor = Integer.MIN_VALUE;

    /** Creates a new instance of Mirror */
    public Mirror() {
    }

    @Override
    protected void setup() {
        // Set the initial axis to the middle
        on = true;
        resetAxis();
        canvas.addComponentListener(new ComponentAdapter() {

            @Override
            public void componentResized(ComponentEvent e) {
                followSize();
            }
        });
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
        on = true;
        resetAxis();
        publishLive();
    }

    /**
     * The canvas has another size (fullscreen, a side bay, Canvas Size): the centre goes with it, or
     * reflections land where the middle used to be. One put somewhere with Move keeps its place in the picture.
     */
    private void followSize() {
        Dimension size = canvas.getSize();
        if (!on || size.width <= 0 || size.height <= 0 || size.width == sizeW && size.height == sizeH) {
            return;
        }
        baseHorizontalAxis = follow(baseHorizontalAxis, sizeW, size.width, moved);
        baseVerticalAxis = follow(baseVerticalAxis, sizeH, size.height, moved);
        sizeW = size.width;
        sizeH = size.height;
        invalidate();
    }

    static int follow(int axis, int was, int is, boolean moved) {
        return moved && was > 0 ? (int) Math.round(axis * (double) is / was) : is / 2;
    }

    @Override
    protected void cleared() {
        firstSelect = true;
    }

    public void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);

        // Horizontal button
        AlcSubToggleButton horizontalButton = new AlcSubToggleButton("Horizontal", AlcUtil.getUrlPath("horizontal.png", getClassLoader()));
        horizontalButton.setSelected(true);
        horizontalButton.setToolTipText("Mirror left and right across the centre");
        horizontalButton.addActionListener(
                new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        horizontal = !horizontal;
                        invalidate();
                    }
                });
        subToolBarSection.add(horizontalButton);

        // Vertical button
        AlcSubToggleButton verticalButton = new AlcSubToggleButton("Vertical", AlcUtil.getUrlPath("vertical.png", getClassLoader()));
        verticalButton.setToolTipText("Mirror top and bottom across the centre (with Horizontal: four-way)");
        verticalButton.addActionListener(
                new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        vertical = !vertical;
                        invalidate();
                    }
                });
        subToolBarSection.add(verticalButton);

        // Kaleidoscope (Kinseam)
        subToolBarSection.add(AlcSubControls.toggle("Kaleidoscope",
                "Repeat around the centre like a kaleidoscope (replaces Horizontal / Vertical)", kaleidoscope,
                new AlcSubControls.Setter() {

                    public void set(int v) {
                        kaleidoscope = v == 1;
                        invalidate();
                    }
                }));
        subToolBarSection.add(AlcSubControls.slider("Segments", "Kaleidoscope: how many times the pattern repeats around the centre",
                2, 12, segments, new AlcSubControls.Setter() {

                    public void set(int v) {
                        segments = v;
                        invalidate();
                    }
                }));
        subToolBarSection.add(AlcSubControls.toggle("Reflect", "Kaleidoscope: mirror inside each segment too (off: just rotate)",
                reflect, new AlcSubControls.Setter() {

                    public void set(int v) {
                        reflect = v == 1;
                        invalidate();
                    }
                }));

        // Move Axis
        AlcSubButton moveAxisButton = new AlcSubButton("Move", AlcUtil.getUrlPath("move.png", getClassLoader()));
        moveAxisButton.setToolTipText("Move the mirror / kaleidoscope centre");
        moveAxisButton.addActionListener(
                new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        selectAxis = true;
                        firstSelect = true;
                        canvas.setCreateEvents(false);
                        canvas.commitShapes();
                    }
                });
        subToolBarSection.add(moveAxisButton);

        // Reset Button
        AlcSubButton resetButton = new AlcSubButton("Reset", AlcUtil.getUrlPath("reset.png", getClassLoader()));
        resetButton.setToolTipText("Put the centre back in the middle of the canvas");
        resetButton.addActionListener(
                new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        resetAxis();
                    }
                });
        subToolBarSection.add(resetButton);
    }

    private void invalidate() {
        builtFor = Integer.MIN_VALUE;
        publishLive();
    }

    /**
     * Live Mirror: hand the canvas the current reflections, so strokes that brushes add
     * to the canvas themselves (and keep animating) are drawn mirrored as well.
     */
    private void publishLive() {
        horizontalAxis = baseHorizontalAxis;
        verticalAxis = baseVerticalAxis;
        buildTransforms();
        AlcCanvas.liveMirror = transforms.isEmpty() ? null : transformArray;
    }

    @Override
    protected void deselect() {
        on = false;
        if (selectAxis) {   // switched off half way through Move: the canvas would take no strokes
            canvas.guideShapes.clear();
            selectAxis = false;
            canvas.setCreateEvents(true);
        }
        AlcCanvas.liveMirror = null;
    }

    /** Rebuild the list of copies if anything changed. */
    private void buildTransforms() {
        int key = (kaleidoscope ? 1 : 0) | (horizontal ? 2 : 0) | (vertical ? 4 : 0) | (reflect ? 8 : 0)
                | (segments << 4) | (horizontalAxis << 9) ^ (verticalAxis << 20);
        if (key == builtFor) {
            return;
        }
        builtFor = key;
        transforms = new ArrayList<AffineTransform>();
        transformArray = null;
        double cx = horizontalAxis, cy = verticalAxis;
        if (kaleidoscope) {
            for (int k = 1; k < segments; k++) {
                transforms.add(AffineTransform.getRotateInstance(Math.PI * 2 * k / segments, cx, cy));
            }
            if (reflect) {
                // mirror across the line through the centre, then turn it into every segment
                AffineTransform flip = new AffineTransform();
                flip.translate(cx, cy);
                flip.scale(1, -1);
                flip.translate(-cx, -cy);
                for (int k = 0; k < segments; k++) {
                    AffineTransform t = AffineTransform.getRotateInstance(Math.PI * 2 * k / segments, cx, cy);
                    t.concatenate(flip);
                    transforms.add(t);
                }
            }
        } else {
            AffineTransform h = new AffineTransform(-1, 0, 0, 1, cx * 2, 0);
            AffineTransform v = new AffineTransform(1, 0, 0, -1, 0, cy * 2);
            if (horizontal) {
                transforms.add(h);
            }
            if (vertical) {
                transforms.add(v);
            }
            if (horizontal && vertical) {
                AffineTransform hv = new AffineTransform(h);
                hv.concatenate(v);
                transforms.add(hv);
            }
        }
        transformArray = transforms.toArray(new AffineTransform[transforms.size()]);
    }

    @Override
    protected void affect() {

        followSize();   // the canvas's own news of a new size can come after a stroke
        //If the canvas is zoomed, calculate the "zoomed" axis location
        if (canvas.isCanvasZoomed()) {
            horizontalAxis = (int) canvas.calculateZoomedX(baseHorizontalAxis);
            verticalAxis = (int) canvas.calculateZoomedY(baseVerticalAxis);
        //Canvas is not zoomed, use the base axis location
        } else {
            horizontalAxis = baseHorizontalAxis;
            verticalAxis = baseVerticalAxis;
        }

        if (selectAxis) {
            return;
        }
        buildTransforms();
        // Kinseam: no copies - each stroke is told to draw itself through the mirror's
        // transforms, so its reflections move, sparkle, fade and change colour with it
        AffineTransform[] arr = transforms.isEmpty() ? null : transformArray;
        for (int i = 0; i < canvas.createShapes.size(); i++) {
            AlcShape shape = canvas.createShapes.get(i);
            if (shape.getMirror() != arr) {
                shape.setMirror(arr);
            }
        }
    }

    private static ArrayList<Point2D.Float> transformSpine(ArrayList<Point2D.Float> spine, AffineTransform t) {
        ArrayList<Point2D.Float> out = new ArrayList<Point2D.Float>(spine.size());
        for (Point2D.Float p : spine) {
            Point2D.Float q = new Point2D.Float();
            t.transform(p, q);
            out.add(q);
        }
        return out;
    }

    private static GradientPaint transformGradient(GradientPaint gp, AffineTransform t) {
        Point2D p1 = t.transform(gp.getPoint1(), null), p2 = t.transform(gp.getPoint2(), null);
        return new GradientPaint((float) p1.getX(), (float) p1.getY(), gp.getColor1(),
                (float) p2.getX(), (float) p2.getY(), gp.getColor2());
    }

    private void resetAxis() {
        Dimension size = canvas.getSize();
        baseHorizontalAxis = size.width / 2;
        baseVerticalAxis = size.height / 2;
        sizeW = size.width;
        sizeH = size.height;
        moved = false;
        invalidate();
    }

    @Override
    public void mouseMoved(MouseEvent e) {
        if (selectAxis) {

            Dimension size = canvas.getSize();

            GeneralPath line = new GeneralPath(new Line2D.Float(e.getX(), 0, e.getX(), size.height));
            line.append(new Line2D.Float(0, e.getY(), size.width, e.getY()), false);

            if (firstSelect) {
                firstSelect = false;
                canvas.guideShapes.clear();
                AlcShape axis = new AlcShape(line, new Color(0, 255, 255), 100, STYLE_STROKE, 1);
                canvas.guideShapes.add(axis);
            } else {
                if (canvas.getCurrentGuideShape() != null) {
                    canvas.getCurrentGuideShape().setPath(line);
                }
            }
            canvas.redraw();
        }
    }

    @Override
    public void mousePressed(MouseEvent e) {
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        if (selectAxis) {
            canvas.removeCurrentGuideShape();
            baseHorizontalAxis = e.getX();
            baseVerticalAxis = e.getY();
            moved = true;
            selectAxis = false;
            canvas.setCreateEvents(true);
            invalidate();
            canvas.redraw();
        }
    }
}
