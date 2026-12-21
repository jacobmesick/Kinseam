/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam: a small colour square that opens Kinseam's colour drop-down.
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.JButton;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;

/**
 * A colour square. Click: Kinseam's colour drop-down (the colours, the eye
 * dropper and the full selector), with the colour going to this square.
 * Right-click: copy in your Primary or Secondary colour.
 */
final class AlcColourSwatch extends JButton {

    /** where the colour lives */
    interface Value {

        Color get();

        void set(Color c);
    }

    private final Value value;

    AlcColourSwatch(String tip, Value value) {
        this.value = value;
        setPreferredSize(new Dimension(34, 22));
        setFocusable(false);
        setToolTipText("<html>" + tip + "<br>Click: pick a colour. Right-click: use your Primary or Secondary colour</html>");
        addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                openPicker();
            }
        });
        addMouseListener(new MouseAdapter() {

            @Override
            public void mousePressed(MouseEvent e) {
                if (SwingUtilities.isRightMouseButton(e) || e.isPopupTrigger()) {
                    openCopyMenu(e.getX(), e.getY());
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (e.isPopupTrigger() && !SwingUtilities.isRightMouseButton(e)) {
                    openCopyMenu(e.getX(), e.getY());
                }
            }
        });
    }

    /** set the colour (as a pick would) */
    void pick(Color c) {
        if (c != null) {
            value.set(new Color(c.getRGB() & 0xffffff));
            repaint();
        }
    }

    private void openPicker() {
        final JPopupMenu pop = new JPopupMenu();
        AlcColorPicker picker = new AlcColorPicker(new java.util.function.Consumer<Color>() {

            public void accept(Color c) {
                pick(c);
            }
        }, new java.util.function.Supplier<Color>() {

            public Color get() {
                return value.get();
            }
        }, new Runnable() {

            public void run() {
                pop.setVisible(false);
            }
        });
        pop.add(picker);
        pop.show(this, 0, getHeight());
    }

    private void openCopyMenu(int x, int y) {
        JPopupMenu pop = new JPopupMenu();
        JMenuItem primary = new JMenuItem("Use Primary colour");
        primary.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (Alchemy.canvas != null) {
                    pick(Alchemy.canvas.getColor());
                }
            }
        });
        JMenuItem second = new JMenuItem("Use Secondary colour");
        second.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (Alchemy.canvas != null) {
                    pick(Alchemy.canvas.getSecondColor());
                }
            }
        });
        pop.add(primary);
        pop.add(second);
        pop.show(this, x, y);
    }

    @Override
    protected void paintComponent(Graphics g) {
        g.setColor(Color.DARK_GRAY);
        g.fillRect(0, 0, getWidth(), getHeight());
        g.setColor(value.get());
        g.fillRect(2, 2, getWidth() - 4, getHeight() - 4);
    }
}
