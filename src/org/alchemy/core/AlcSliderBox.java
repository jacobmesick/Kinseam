/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam: a number box beside a settings slider.
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Dimension;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.JSlider;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;

/**
 * Puts a typeable number box beside a slider, and makes a right-click on the
 * slider put its default back. The box shows the value; Enter or leaving the
 * box sets the typed number (kept inside the slider's range); anything that is
 * not a number is ignored and the box shows the value again.
 */
final class AlcSliderBox {

    /** where the value really lives */
    interface Value {

        float get();

        void set(float v);
    }

    private AlcSliderBox() {
    }

    /**
     * @param s      the slider
     * @param min    the smallest value
     * @param max    the largest value
     * @param def    the value a right-click puts back
     * @param whole  whole numbers only (otherwise one decimal place)
     * @param value  reads and sets the value
     * @return the box, to lay out beside the slider
     */
    static JTextField attach(final JSlider s, final float min, final float max, final float def,
            final boolean whole, final Value value) {
        final JTextField f = new JTextField(AlcRecipe.num(value.get()), 4);
        f.setHorizontalAlignment(JTextField.RIGHT);
        f.setPreferredSize(new Dimension(52, f.getPreferredSize().height));
        f.setToolTipText("Type a number and press Enter (" + AlcRecipe.num(min) + " to " + AlcRecipe.num(max) + ")");
        final Runnable show = new Runnable() {

            public void run() {
                f.setText(AlcRecipe.num(value.get()));
            }
        };
        final Runnable take = new Runnable() {

            public void run() {
                float v;
                try {
                    v = Float.parseFloat(f.getText().trim());
                } catch (NumberFormatException ex) {
                    show.run();
                    return;
                }
                if (Float.isNaN(v)) {
                    show.run();
                    return;
                }
                v = Math.max(min, Math.min(max, v));
                v = whole ? Math.round(v) : Math.round(v * 10) / 10f;
                if (v != value.get()) {
                    value.set(v);
                }
                show.run();
            }
        };
        f.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                take.run();
            }
        });
        f.addFocusListener(new FocusAdapter() {

            @Override
            public void focusLost(FocusEvent e) {
                take.run();
            }
        });
        s.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                show.run();
            }
        });
        s.addMouseListener(new MouseAdapter() {

            @Override
            public void mousePressed(MouseEvent e) {
                if (SwingUtilities.isRightMouseButton(e)) {
                    value.set(def);
                    show.run();
                }
            }
        });
        String tip = s.getToolTipText();
        String more = "Right-click: back to " + AlcRecipe.num(def);
        s.setToolTipText(tip == null || tip.length() == 0 ? more : "<html>" + tip + "<br>" + more + "</html>");
        return f;
    }
}
