/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;

/** Kinseam: a colour to pick on the brush toolbar, the size of a slider: a swatch and its name. A right-click takes your Primary or Secondary colour */
public class AlcSubSwatch extends JPanel implements AlcConstants {

    private final String title;
    private final JLabel label;
    private final AlcColourSwatch swatch;
    private final List<Runnable> listeners = new ArrayList<Runnable>();
    private Color colour;
    private boolean used = true;

    public AlcSubSwatch(String title, Color start) {
        this.title = title;
        colour = start;
        setBorder(BorderFactory.createEmptyBorder(0, 2, 0, 2));
        setOpaque(false);
        setLayout(new FlowLayout(FlowLayout.LEFT, 0, 0));
        swatch = new AlcColourSwatch("The brush's own colour", new AlcColourSwatch.Value() {

            public Color get() {
                return colour;
            }

            public void set(Color c) {
                colour = c;
                for (Runnable r : listeners) {
                    r.run();
                }
            }
        });
        swatch.setPreferredSize(new java.awt.Dimension(34, 15));
        swatch.setName(title);
        add(swatch);
        label = new JLabel(title);
        label.setFont(FONT_SMALL);
        label.setBorder(BorderFactory.createEmptyBorder(0, 3, 0, 0));
        add(label);
    }

    /** The name presets keep it by */
    public String getTitle() {
        return title;
    }

    /** Does it stand for anything now? It may, and still be put away (More pins) */
    public boolean isUsed() {
        return used;
    }

    public void setUsed(boolean used) {
        this.used = used;
    }

    /** The name shown beside it */
    public void setLabel(String text) {
        label.setText(text);
    }

    public String getLabel() {
        return label.getText();
    }

    public Color getColour() {
        return colour;
    }

    /** Show a colour, without telling anyone */
    public void show(Color c) {
        if (!c.equals(colour)) {
            colour = c;
            swatch.repaint();
        }
    }

    /** Choose a colour, as a click does */
    public void pick(Color c) {
        swatch.pick(c);
    }

    /** Run when a colour is chosen */
    public void onPick(Runnable r) {
        listeners.add(r);
    }

    @Override
    public void setToolTipText(String text) {
        super.setToolTipText(text);
        swatch.setToolTipText("<html>" + text + "<br>Click: pick a colour. Right-click: use your Primary or Secondary colour</html>");
    }
}
