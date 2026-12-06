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

import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;

/**
 * AlcSingleColorButton
 *
 * Custom color button - really rough placeholder,
 *  
 * based on AlcColorButton by Karl D.D. Willis
 */
class AlcSingleColorButton extends JComponent implements MouseListener, AlcPopupInterface, AlcConstants {

    private AlcPopupMenu lClickMenu;
    private AlcPopupMenu rClickMenu;
    //
    // COLOR PANEL
    private JComponent colorPanel;
    private Image colorPanelImage;
   
    /** Creates a new instance of AlcColorButton */
    AlcSingleColorButton(String text, String toolTip, int buttWidth) {

        //this.setOpaque(true);
        this.setLayout(new BoxLayout(this, BoxLayout.PAGE_AXIS));

        // COLOR PANEL
        colorPanel = new JComponent() {

            @Override
            public void paintComponent(Graphics g) {
                g.drawImage(colorPanelImage, 0, 0, null);
            }
        };

        colorPanel.setPreferredSize(new Dimension(64, 60));
        colorPanel.setAlignmentX(Component.CENTER_ALIGNMENT);
        colorPanel.addMouseListener(this);
        colorPanel.addComponentListener(new java.awt.event.ComponentAdapter() {

            @Override
            public void componentResized(java.awt.event.ComponentEvent e) {
                refresh();
            }
        });

        this.add(colorPanel);

        colorPanel.setToolTipText(toolTip);
        this.setToolTipText(toolTip);


        lClickMenu = new AlcPopupMenu();
        lClickMenu.addPopupMenuListener(new PopupMenuListener() {

            public void popupMenuCanceled(PopupMenuEvent e) {
            }

            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
            }

            public void popupMenuWillBecomeInvisible(PopupMenuEvent e) {
                //highlight = 0;
                //refresh();
            }
        });
                
        rClickMenu = new AlcPopupMenu();
        rClickMenu.addPopupMenuListener(new PopupMenuListener() {

            public void popupMenuCanceled(PopupMenuEvent e) {
            }

            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
            }

            public void popupMenuWillBecomeInvisible(PopupMenuEvent e) {
                //highlight = 0;
                //refresh();
            }
        });

        
    }

    /** Add an interface element to the foreground popup menu */
    void addlClickItem(Component item) {
        lClickMenu.add(item);
    }
    void addrClickItem(Component item) {
        rClickMenu.add(item);
    }

       /** Refresh the color panel */
    void refresh() {
        colorPanelImage = getColorPanelImage();
        colorPanel.repaint();
    }


    /** Get visibility of the popup menu */
    public boolean isPopupVisible() {
        if (lClickMenu.isVisible()|| rClickMenu.isVisible()) {
            return true;
        } else {
            return false;
        }
    }

    public boolean isInside() {
        if (lClickMenu.inside || rClickMenu.inside){
            return true;
        }else{
            return false;
        }
    }

    public void hidePopup() {
        lClickMenu.setVisible(false);
        rClickMenu.setVisible(false);
        refresh();
    }

    /** Get the color panel image */
    private Image getColorPanelImage() {
        // Kinseam: drawn at the panel's own size, so it shrinks with a short colour bar
        Dimension d = colorPanel.getWidth() > 0 ? colorPanel.getSize() : colorPanel.getPreferredSize();
        BufferedImage image = new BufferedImage(d.width, Math.max(1, d.height - 1), BufferedImage.TYPE_INT_ARGB);
        Graphics g = image.createGraphics();

        g.setColor(Alchemy.canvas.getColor());
        if (d.height >= 54) {
            g.fillRect(5, 5, 59, 46);
        } else {
            g.fillRect(4, 3, d.width - 6, d.height - 7);
        }
        return image;
    }

    public void mouseClicked(MouseEvent e) {
    }

    public void mousePressed(MouseEvent e) {
        if(e.getButton() == MouseEvent.BUTTON1){
            if (lClickMenu.clickOk) {
                lClickMenu.clickOk = false;
                showMenu(lClickMenu, e.getComponent());
            } else {
                refresh();
            }
        }else {
            Alchemy.toolBar.refreshRClickPicker();
            if (rClickMenu.clickOk) {
                rClickMenu.clickOk = false;
                showMenu(rClickMenu, e.getComponent());
            } else {
                refresh();
            }
        }
    }

    public void mouseReleased(MouseEvent e) {
    }

    /** Kinseam: open the colour picker beside another control (the Color Puck) */
    void showPickerBeside(Component c) {
        refresh();
        Dimension size = lClickMenu.getPreferredSize();
        int x = c.getWidth() + 6, y = 0;
        try {
            java.awt.Point on = c.getLocationOnScreen();
            java.awt.Rectangle screen = c.getGraphicsConfiguration().getBounds();
            if (on.x + x + size.width > screen.x + screen.width) {
                x = -size.width - 6;
            }
            if (on.y + size.height > screen.y + screen.height) {
                y = screen.y + screen.height - on.y - size.height;
            }
        } catch (Exception ex) {
            // not on screen yet
        }
        lClickMenu.show(c, x, y);
    }

    /**
     * Kinseam: open the menu below the button, or above it when the button sits low on the
     * screen (the colour bar along the bottom). Otherwise Java slides the menu up over the
     * button, the pen or mouse lifts onto the colour picker, and the menu closes at once.
     */
    private void showMenu(AlcPopupMenu menu, Component c) {
        Dimension size = menu.getPreferredSize();
        int y = 55;
        try {
            java.awt.Point on = c.getLocationOnScreen();
            java.awt.GraphicsConfiguration gc = c.getGraphicsConfiguration();
            java.awt.Rectangle screen = gc.getBounds();
            java.awt.Insets in = java.awt.Toolkit.getDefaultToolkit().getScreenInsets(gc);
            int bottom = screen.y + screen.height - in.bottom;
            if (on.y + 55 + size.height > bottom) {
                y = -size.height - 4;
            }
        } catch (Exception ex) {
            // not on screen yet: below
        }
        menu.show(c, 0, y);
    }

    public void mouseEntered(MouseEvent e) {
    }

    public void mouseExited(MouseEvent e) {
    }

    /** Kinseam: the colour square follows the colour bar's height */
    void setPanelHeight(int h) {
        Dimension d = new Dimension(h < 54 ? Math.max(24, h + 8) : 64, h);
        colorPanel.setPreferredSize(d);
        colorPanel.setMinimumSize(d);
        colorPanel.setMaximumSize(new Dimension(Short.MAX_VALUE, h));
        revalidate();
        refresh();
    }
}
