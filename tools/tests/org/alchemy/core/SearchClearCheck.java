package org.alchemy.core;

import java.awt.Component;
import java.awt.Container;
import java.awt.event.MouseEvent;
import java.lang.reflect.Field;
import javax.swing.JTextField;

/** The X right of the brush search empties it, and can be drawn full and empty (no window) */
public class SearchClearCheck {

    public static void main(String[] args) throws Exception {
        AlcBrushList l = new AlcBrushList();
        Field sf = AlcBrushList.class.getDeclaredField("search"), cf = AlcBrushList.class.getDeclaredField("clear");
        sf.setAccessible(true);
        cf.setAccessible(true);
        JTextField search = (JTextField) sf.get(l);
        Component x = (Component) cf.get(l);
        Container east = x.getParent(), row = east.getParent();
        row.setSize(300, 24);
        row.doLayout();
        east.doLayout();
        boolean right = east.getX() + x.getX() >= search.getX() + search.getWidth() && x.getWidth() > 0 && x.getY() >= 0;
        x.paint(new java.awt.image.BufferedImage(30, 30, 2).createGraphics());
        search.setText("moire");
        x.paint(new java.awt.image.BufferedImage(30, 30, 2).createGraphics());
        x.dispatchEvent(new MouseEvent(x, MouseEvent.MOUSE_PRESSED, 0, MouseEvent.BUTTON1_DOWN_MASK, 5, 5, 1, false, MouseEvent.BUTTON1));
        boolean empty = search.getText().isEmpty();
        System.out.println((right ? "ok    " : "WRONG ") + "it is right of the box");
        System.out.println((empty ? "ok    " : "WRONG ") + "a press empties the box");
        System.exit(right && empty ? 0 : 1);
    }
}
