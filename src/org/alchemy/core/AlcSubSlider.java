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

import java.awt.FlowLayout;
import javax.swing.*;
import javax.swing.event.ChangeListener;

/** Custom slider to fit the subtoolbar */
public class AlcSubSlider extends JPanel implements AlcConstants {

    private AlcSliderCustom slider;
    /** the name shown beside it (Kinseam: a pin shows its setting; the title stays for MIDI, presets and Songs) */
    private JLabel label;
    private final String title;
    private final int min, max;
    /** Kinseam: the value it was made with (a right-click in the Edit view puts it back) */
    private final int defaultValue;

    /** Kinseam: show another name beside the slider (the title MIDI, presets and Songs use stays) */
    public void setLabel(String text) {
        label.setText(text);
    }

    /** Kinseam: a slider that does nothing for this brush is greyed out and stays put under the mouse */
    @Override
    public void setEnabled(boolean on) {
        super.setEnabled(on);
        slider.setEnabled(on);
        label.setEnabled(on);
        repaint();
    }

    /** Kinseam: the track's size (75 x 15 on the toolbar; the Dashboard draws pins larger) */
    public void setTrackSize(int w, int h) {
        slider.setTrack(w, h);
    }

    /** Kinseam: the track's width */
    public int getTrackWidth() {
        return slider.width;
    }

    /** Kinseam: the name shown beside the slider */
    public String getLabel() {
        return label.getText();
    }

    /** Kinseam: name and range, for MIDI learn and presets */
    public String getTitle() {
        return title;
    }

    public int getMin() {
        return min;
    }

    /** Kinseam: the value it was made with */
    public int getDefault() {
        return defaultValue;
    }

    public int getMax() {
        return max;
    }

    /** Sub tool bar slider
     * 
     * @param title    The title of the slider
     * @param min      The minimum value of the slider
     * @param max      The maximum value of the slider
     * @param value    The start value of the slider
     */
    public AlcSubSlider(String title, int min, int max, int value) {
        this.title = title;
        this.min = min;
        this.max = max;
        this.defaultValue = value;

        // Top Left Bottom Right
        this.setBorder(BorderFactory.createEmptyBorder(0, 2, 0, 2));
        this.setOpaque(false);
        this.setLayout(new FlowLayout(FlowLayout.LEFT, 0, 0));
        slider = new AlcSliderCustom(title, 75, 15, min, max, value);
        //.setBorder(BorderFactory.createEmptyBorder(2, 0, 0, 0));
        this.add(slider);
        // Kinseam: a drag by hand is an undo step
        slider.addMouseListener(new java.awt.event.MouseAdapter() {

            private int before;

            @Override
            public void mousePressed(java.awt.event.MouseEvent e) {
                // Kinseam modulation: undo goes back to your own setting, not where the music had it
                before = slider.getGhost() != Integer.MIN_VALUE ? slider.getGhost() : slider.trueValue;
            }

            @Override
            public void mouseReleased(java.awt.event.MouseEvent e) {
                final int b = before;
                javax.swing.SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        final int after = slider.trueValue;
                        if (after != b && !AlcHistory.isApplying()) {
                            AlcHistory.setting(AlcSubSlider.this.title, new Runnable() {

                                public void run() {
                                    setValue(b);
                                }
                            }, new Runnable() {

                                public void run() {
                                    setValue(after);
                                }
                            });
                        }
                    }
                });
            }
        });
               

        label = new JLabel(title);
        label.setFont(FONT_SMALL);
        label.setBorder(BorderFactory.createEmptyBorder(0, 3, 0, 0));
        //label.setPreferredSize(new Dimension(label.getPreferredSize().width, 26));
        this.add(label);
    }

    /**
     * This method returns this slider's isAdjusting trueValue which is true if the
     * thumb is being dragged.
     *
     * @return The slider's isAdjusting trueValue.
     */
    public boolean getValueIsAdjusting() {
        return slider.mouseDown;
    }

    /** Kinseam modulation: show a value as a gold "home" tick (Integer.MIN_VALUE hides it) */
    void setGhost(int value) {
        slider.setGhost(value);
    }

    /**
     * This method returns the current trueValue of the slider.
     *
     * @return The trueValue of the slider stored in the model.
     */
    public int getValue() {
        return slider.trueValue;
    }
    
    /**
     * Kinseam: this slider's range was narrowed. Saved presets, songs, scenes and drawings may hold any value
     * of the range it had, and keep their look; a drag, a knob or the wheel stays in the new one.
     */
    public void setSavedRange(int min, int max) {
        slider.setSavedRange(min, max);
    }

    /** a saved value, kept within what the slider can hold */
    int fit(int val) {
        return Math.max(slider.lowest(), Math.min(slider.highest(), val));
    }

    /** the value within the range shown (for sliders that mirror this one) */
    int shown() {
        return Math.max(getMin(), Math.min(getMax(), slider.trueValue));
    }

    /** how far it can go in all: a modulation's depth is a share of this */
    int span() {
        return slider.highest() - slider.lowest();
    }

    /**
     * Set the value of the slider.
     * 
     * @param val The value.
     */
    public void setValue(int val) {
        int old = slider.trueValue;
    	slider.setValue(val);
        // Kinseam: tell the brush, as a drag would - MIDI, presets, the Audio panel and
        // Songs all set sliders this way, and the brush never heard about it before
        if (slider.trueValue != old) {
            slider.fireStateChanged();
        }
    }

    /**
     * This method registers a listener to this slider. The listener will be
     * informed of new ChangeEvents.
     *
     * @param listener The listener to register.
     */
    public void addChangeListener(ChangeListener listener) {
        slider.addChangeListener(listener);
    }

    /**
     * This method removes a listener from this slider.
     *
     * @param listener The listener to remove.
     */
    public void removeChangeListener(ChangeListener listener) {
        slider.removeChangeListener(listener);
    }
}
