package org.alchemy.core;

import java.awt.geom.GeneralPath;

/** Clip strokes coming and going while you draw keep stroke Undo on your own strokes */
public class ClipUndoGroupCheck {

    static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
        System.out.println("ok   " + what);
    }

    static AlcShape shape(String n) {
        GeneralPath p = new GeneralPath();
        p.moveTo(0, 0);
        p.lineTo(10, 10);
        AlcShape s = new AlcShape(p, java.awt.Color.WHITE, 255, AlcConstants.STYLE_STROKE, 1f);
        s.brush = n;
        return s;
    }

    static String names(AlcCanvas c) {
        StringBuilder b = new StringBuilder();
        for (AlcShape s : c.shapes) {
            b.append(s.brush);
        }
        return b.toString();
    }

    public static void main(String[] args) throws Exception {
        if (Alchemy.preferences == null) {
            Alchemy.preferences = new AlcPreferences();
        }
        AlcCanvas c = new AlcCanvas(true);
        c.setUndoDepth(0);
        Alchemy.canvas = c;
        AlcShape a = shape("A"), b = shape("B"), x = shape("X"), y = shape("Y");
        c.startUndoGroup();
        c.shapes.add(a);
        c.shapes.add(b);
        c.finishUndoGroup();
        c.startUndoGroup();
        c.shapes.add(shape("C"));
        c.addOutsideStroke(x);        // a clip stroke arrives while C-D is being drawn
        c.shapes.add(shape("D"));
        c.finishUndoGroup();
        c.removeShapeGroup();
        check(names(c).equals("ABX"), "undo of a stroke drawn while a clip drew leaves the clip's stroke: " + names(c));
        c.startUndoGroup();
        c.shapes.add(shape("E"));
        c.removeOutsideStroke(x);     // a clip drops a stroke while E is being drawn
        c.finishUndoGroup();
        c.removeShapeGroup();
        check(names(c).equals("AB"), "a clip stroke leaving mid-stroke doesn't skew that stroke's undo: " + names(c));
        c.shapes.add(0, y);
        c.shapeGroups.set(0, 1);      // Y sits under stroke A-B
        c.removeOutsideStroke(y);
        c.removeShapeGroup();
        check(names(c).equals(""), "a clip stroke leaving from under older strokes keeps their undo in place: " + names(c));
        c.addOutsideStroke(x);
        check(names(c).equals("X") && c.shapeGroups.isEmpty(), "with no stroke in progress a clip stroke just goes on top");
        System.out.println("ClipUndoGroupCheck OK");
    }
}
