/*
 *  This file is part of Kinseam, a continuation of the Alchemy project - http://al.chemy.org
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import org.alchemy.core.AlcConstants;
import org.alchemy.core.AlcModule;
import org.alchemy.core.AlcMusic;
import org.alchemy.core.AlcShape;
import org.alchemy.core.AlcToolBarSubSection;

/**
 * Line: a plain line that follows the pen, in the first colour and the line weight. It is always
 * a line, also when the toolbar says Fill. The brush Kinseam starts with.
 */
public class Line extends AlcModule implements AlcConstants {

    /** Music and React: finished lines move with the music, as with every brush (Music off: they stay still).
     *  Strokes of the original Alchemy brushes in saved canvases move with this too (AlcCanvasStore) */
    private final AlcMusic music = new AlcMusic(this);
    private AlcToolBarSubSection section;

    @Override
    protected void setup() {
        section = new AlcToolBarSubSection(this);
        music.addTo(section);
        toolBar.addSubToolBarSection(section);
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(section);
    }

    @Override
    public void mousePressed(MouseEvent e) {
        AlcShape line = new AlcShape(e.getPoint());
        line.setStyle(STYLE_STROKE);
        canvas.createShapes.add(line);
        canvas.redraw();
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        // (none while drawing: the canvas was cleared under the pen)
        if (canvas.hasCreateShapes()) {
            AlcShape line = canvas.getCurrentCreateShape();
            Point2D.Float last = line.getLastPoint();
            line.curveTo(last == null ? new Point2D.Float(e.getX(), e.getY())
                    : music.nudge(e.getX(), e.getY(), last.x, last.y));
            canvas.redraw();
        }
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        if (canvas.hasCreateShapes()) {
            AlcShape line = canvas.getCurrentCreateShape();
            line.lineTo(e.getPoint());
            Rectangle2D b = line.getPath().getBounds2D();
            if (b.getWidth() == 0 && b.getHeight() == 0) {
                // a tap: a line too short to see, so its round ends make a dot
                line.lineTo(new Point2D.Float(e.getX() + 0.1f, e.getY()));
            }
            canvas.redraw();
            canvas.commitShapes();
        }
    }
}
