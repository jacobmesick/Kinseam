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

import java.awt.Insets;
import java.net.URL;
import javax.swing.*;

/** Custom toggle button to fit the subtoolbar */
public class AlcSubToggleButton extends JToggleButton implements AlcConstants {

    public AlcSubToggleButton(String text, URL iconUrl) {

        if (iconUrl != null) {
            // Set the main icon
            this.setIcon(AlcUtil.getImageIcon(iconUrl));
            // Set the rollover icon
            URL rolloverIconUrl = AlcUtil.appendStringToUrl(iconUrl, "-over");
            this.setRolloverIcon(AlcUtil.getImageIcon(rolloverIconUrl));
            // Set the selected icon
            URL selectedIconUrl = AlcUtil.appendStringToUrl(iconUrl, "-on");
            this.setSelectedIcon(AlcUtil.getImageIcon(selectedIconUrl));
            // Set the rollover - selected icon
            URL rolloverSelectedIconUrl = AlcUtil.appendStringToUrl(iconUrl, "-on-over");
            this.setRolloverSelectedIcon(AlcUtil.getImageIcon(rolloverSelectedIconUrl));
        } else {
            // Kinseam: text-only switches get a small box that shows whether they are on
            this.setIcon(new Check());
        }

        this.setFont(FONT_SMALL);
        this.setText(text);
        // Insets(int top, int left, int bottom, int right)
        this.setMargin(new Insets(0, 0, 0, 0));
        this.setIconTextGap(3);
        this.setBorderPainted(false);    // Draw the button shape
        this.setContentAreaFilled(false);  // Draw the background behind the button
        this.setFocusPainted(false);       // Draw the highlight when focused
        // Kinseam: switching it by hand is an undo step
        this.addActionListener(new java.awt.event.ActionListener() {

            public void actionPerformed(java.awt.event.ActionEvent e) {
                if (AlcHistory.isApplying()) {
                    return;
                }
                final boolean now = isSelected();
                String name = getText() != null && getText().length() > 0 ? getText() : getToolTipText();
                AlcHistory.setting(name != null ? name : "Switch", new Runnable() {

                    public void run() {
                        if (isSelected() == now) {
                            doClick(0);
                        }
                    }
                }, new Runnable() {

                    public void run() {
                        if (isSelected() != now) {
                            doClick(0);
                        }
                    }
                });
            }
        });
    }

    /** A small check box drawn in the theme's colours: gold and ticked when on */
    private static final class Check implements javax.swing.Icon {

        public int getIconWidth() {
            return 11;
        }

        public int getIconHeight() {
            return 11;
        }

        public void paintIcon(java.awt.Component c, java.awt.Graphics g, int x, int y) {
            java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
            g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            boolean on = ((javax.swing.AbstractButton) c).isSelected();
            if (on) {
                g2.setColor(AlcTheme.accent());
                g2.fillRoundRect(x, y, 10, 10, 3, 3);
                g2.setColor(AlcTheme.CELADON ? AlcTheme.LACQUER : java.awt.Color.WHITE);
                g2.setStroke(new java.awt.BasicStroke(1.6f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
                g2.drawPolyline(new int[]{x + 2, x + 4, x + 8}, new int[]{y + 5, y + 7, y + 3}, 3);
            } else {
                g2.setColor(AlcTheme.textDim());
                g2.drawRoundRect(x, y, 10, 10, 3, 3);
            }
            g2.dispose();
        }
    }
}
