/*
 * This file is part of the Alchemy project - http://al.chemy.org
 * 
 * Copyright (c) 2007-2010 Karl D.D. Willis
 * 
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 * 
 * Alchemy is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 * 
 * You should have received a copy of the GNU General Public License
 * along with Alchemy.  If not, see <http://www.gnu.org/licenses/>.
 */
package org.alchemy.core;

import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.ActionListener;
import javax.swing.*;

/**
 *
 * AlcSubComboBox.java
 */
public class AlcSubComboBox extends JPanel implements AlcConstants {

    private JComboBox comboBox;
    private final String title;

    /** Kinseam: the label, so the Audio panel can find this control */
    public String getTitle() {
        return title;
    }

    /** Kinseam: the name shown on screen when it differs from the saved name (the title) */
    private String label;

    public void setLabel(String label) {
        this.label = label;
    }

    /** Kinseam: the name shown on screen */
    public String getLabel() {
        return label != null ? label : title;
    }

    /** Kinseam: the list itself, so another view can share its items and selection */
    public JComboBox getComboBox() {
        return comboBox;
    }

    public AlcSubComboBox(String name) {
        this.title = name;

        // Top Left Bottom Right
        this.setBorder(BorderFactory.createEmptyBorder(0, 2, 0, 2));
        this.setOpaque(false);
        this.setLayout(new FlowLayout(FlowLayout.LEFT, 0, 0));

        comboBox = new JComboBox();
        comboBox.setFont(FONT_SMALL);
        if (Alchemy.OS == OS_MAC) {
            comboBox.setPreferredSize(new Dimension(85, 23));
        } else {
            comboBox.setPreferredSize(new Dimension(80, 16));
        }
        //comboBox.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 0));
        this.add(comboBox);
        // Kinseam: choosing from the list by hand is an undo step
        comboBox.addPopupMenuListener(new javax.swing.event.PopupMenuListener() {

            private int before;

            public void popupMenuWillBecomeVisible(javax.swing.event.PopupMenuEvent e) {
                before = comboBox.getSelectedIndex();
            }

            public void popupMenuWillBecomeInvisible(javax.swing.event.PopupMenuEvent e) {
                final int b = before;
                javax.swing.SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        final int after = comboBox.getSelectedIndex();
                        if (after != b && b >= 0 && !AlcHistory.isApplying()) {
                            AlcHistory.setting(title != null ? getLabel() : "List", new Runnable() {

                                public void run() {
                                    if (b < comboBox.getItemCount()) {
                                        comboBox.setSelectedIndex(b);
                                    }
                                }
                            }, new Runnable() {

                                public void run() {
                                    if (after < comboBox.getItemCount()) {
                                        comboBox.setSelectedIndex(after);
                                    }
                                }
                            });
                        }
                    }
                });
            }

            public void popupMenuCanceled(javax.swing.event.PopupMenuEvent e) {
            }
        });

        if (name != null) {
            JLabel label = new JLabel(name);
            label.setFont(FONT_SMALL);
            label.setBorder(BorderFactory.createEmptyBorder(0, 3, 0, 0));
            //label.setPreferredSize(new Dimension(label.getPreferredSize().width, 26));
            this.add(label);
        }

    }

    public void addItem(Object object) {
        comboBox.addItem(object);
    }

    public void removeAllItems() {
        comboBox.removeAllItems();
    }

    public void addActionListener(ActionListener l) {
        comboBox.addActionListener(l);
    }

    public void setSelectedIndex(int index) {
        comboBox.setSelectedIndex(index);
    }

    public int getSelectedIndex() {
        return comboBox.getSelectedIndex();
    }

    /** Kinseam: choose an item from another view (a picture grid...): same as picking it from the list by hand, an undo step */
    public void selectByHand(final int index) {
        final int before = comboBox.getSelectedIndex();
        if (index == before || index < 0 || index >= comboBox.getItemCount()) {
            return;
        }
        comboBox.setSelectedIndex(index);
        final int after = comboBox.getSelectedIndex();
        if (after != before && before >= 0 && !AlcHistory.isApplying()) {
            AlcHistory.setting(title != null ? getLabel() : "List", new Runnable() {

                public void run() {
                    if (before < comboBox.getItemCount()) {
                        comboBox.setSelectedIndex(before);
                    }
                }
            }, new Runnable() {

                public void run() {
                    if (after < comboBox.getItemCount()) {
                        comboBox.setSelectedIndex(after);
                    }
                }
            });
        }
    }
}
