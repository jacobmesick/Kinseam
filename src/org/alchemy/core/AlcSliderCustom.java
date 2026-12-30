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

import java.awt.*;
import java.awt.event.*;
import javax.swing.JComponent;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;

/**
 * AlcSliderCustom
 * @author Karl D.D. Willis
 */
public class AlcSliderCustom extends JComponent implements MouseListener, MouseMotionListener, MouseWheelListener, KeyListener, AlcNumberDialogInterface, AlcConstants {

    int width, height;
    /** Minimum / Maximum / Display Position of the slider */
    int min, max, displayValue;
    /** Actual Value */
    int trueValue;
    boolean mouseDown;
    /** Border painting on/off */
    boolean borderPainting = true;
    /** Fill painting on/off */
    boolean fillPainting = true;
    /** Background Image */
    Image bgImage;
    /** Size of one step */
    private float step;
    private float scale;
    private Color line = AlcTheme.textDim();
    /** The ChangeEvent that is passed to all listeners of this slider. */
    protected transient ChangeEvent changeEvent;
    private AlcNumberDialog dialog;
    private String title;
    /** Kinseam modulation: the home value, drawn as a gold tick (MIN_VALUE = none) */
    private int ghost = Integer.MIN_VALUE;

    /** The home tick's value, or Integer.MIN_VALUE when the slider isn't modulated */
    int getGhost() {
        return ghost;
    }

    void setGhost(int value) {
        if (value != ghost) {
            ghost = value;
            repaint();
        }
    }

    AlcSliderCustom(String title, int width, int height, int min, int max, int initialSliderValue) {
        this.width = width;
        this.height = height;
        this.title = title;
        addMouseListener(this);
        addMouseMotionListener(this);
        addMouseWheelListener(this);
        addKeyListener(this);
        //addFocusListener(this);
        this.setOpaque(false);
        this.setPreferredSize(new Dimension(width, height));
        setup(min, max);
        setValue(initialSliderValue);
        // (the minimum / maximum dialog is made when it's asked for: a window made for every slider,
        // and Kinseam makes sliders all the time, used up Windows' 10,000 window handles)
    }

    /** Kinseam: a new track size (the Dashboard draws its sliders larger); the value stays */
    void setTrack(int w, int h) {
        if (w == width && h == height) {
            return;
        }
        width = w;
        height = h;
        step = scale / (float) width;
        setPreferredSize(new Dimension(width, height));
        setValue(trueValue);
        revalidate();
        repaint();
    }

    public void setup(int min, int max) {
        this.min = min;
        this.max = max;
        this.scale = (max - min);
        this.step = scale / (float) width;
        // Recalculate the true slider value
        moveSlider(displayValue);
        fireStateChanged();
    }

    public String getTitle() {
        return this.title;
    }

    @Override
    public void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g;
        if (!isEnabled()) {
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.35f));
        }
        if (bgImage != null) {
            g2.drawImage(bgImage, 0, 0, null);
        } else {
            // BACKGROUND FILL
            g2.setColor(COLOR_UI_START);
            g2.fillRect(1, 1, width - 2, height - 2);
        }
        g2.setColor(AlcTheme.CELADON ? AlcTheme.CELADON_GREEN : Color.LIGHT_GRAY);
        if (borderPainting) {
            if (fillPainting) {
                g2.fillRect(1, 1, displayValue, height - 2);
            }

            AlcUtil.drawSoftRect(g2, 0, 0, width, height);

        } else {
            if (fillPainting) {
                g2.fillRect(0, 0, displayValue, height);
            }
        }

        if (bgImage != null) {
            g2.setColor(Color.WHITE);
            int displayValueMinus = displayValue - 1;
            if (displayValueMinus >= 0) {
                g2.drawLine(displayValueMinus, 0, displayValueMinus, height);
            }
            g2.setColor(Color.BLACK);
        } else {
            g2.setColor(line);
        }
        //g2.setStroke(new BasicStroke(2, BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL));
        g2.drawLine(displayValue, 0, displayValue, height);
        // Kinseam modulation: your own setting (home) as a gold tick with small notches
        if (ghost != Integer.MIN_VALUE && scale > 0) {
            int gx = Math.max(0, Math.min(width - 1, Math.round((width / scale) * (ghost - min))));
            g2.setColor(AlcTheme.CELADON ? AlcTheme.GOLD : new Color(200, 150, 30));
            g2.fillRect(gx - 1, 0, 2, height);
            g2.fillRect(gx - 2, 0, 5, 2);
            g2.fillRect(gx - 2, height - 2, 5, 2);
        }

    }

    private void moveSlider(int x) {
        if (x < 0) {
            displayValue = 0;
        } else if (x > width) {
            displayValue = width;
        } else if (x >= 0 && x < width) {
            displayValue = x;
        }
        trueValue = min + Math.round(step * displayValue);
        this.repaint();
    }

    /** Turn border painting on or off */
    void setBorderPainted(boolean b) {
        borderPainting = b;
    }

    /** Turn fill painting on or off */
    void setFillPainted(boolean b) {
        fillPainting = b;
    }

    /** Set the background image */
    void setBgImage(Image bgImage) {
        this.bgImage = bgImage;
    }

    boolean getValueIsAdjusting() {
        return mouseDown;
    }

    int getValue() {
        return trueValue;
    }

    /** Kinseam: the range this slider used to have (saved work may hold any of it); the hand, knobs and wheel get min to max */
    private int savedMin = Integer.MAX_VALUE, savedMax = Integer.MIN_VALUE;

    void setSavedRange(int lo, int hi) {
        savedMin = lo;
        savedMax = hi;
    }

    /** the lowest and highest value it can hold */
    int lowest() {
        return Math.min(min, savedMin);
    }

    int highest() {
        return Math.max(max, savedMax);
    }

    void setValue(int value) {
        if (value >= lowest() && value <= highest()) {
            trueValue = value;
            // Kinseam: from the low end, not from 0 (a saved value past an end shows at that end)
            displayValue = Math.round((width / scale) * (Math.max(min, Math.min(max, value)) - min));
            this.repaint();
        }
    }

    void addChangeListener(ChangeListener listener) {
        listenerList.add(ChangeListener.class, listener);
    }

    void removeChangeListener(ChangeListener listener) {
        listenerList.remove(ChangeListener.class, listener);
    }

    /**
     * This method is called whenever the model fires a ChangeEvent. It should
     * propagate the ChangeEvent to its listeners with a new ChangeEvent that
     * identifies the slider as the source.
     */
    void fireStateChanged() {
        // Repaint here incase the UI element is triggered by a shortcut
        this.repaint();
        Object[] changeListeners = listenerList.getListenerList();
        if (changeEvent == null) {
            changeEvent = new ChangeEvent(this);
        }
        for (int i = changeListeners.length - 2; i >= 0; i -= 2) {
            if (changeListeners[i] == ChangeListener.class) {
                ((ChangeListener) changeListeners[i + 1]).stateChanged(changeEvent);
            }
        }
    }

    public void mouseClicked(MouseEvent e) {
    }

    public void mousePressed(MouseEvent e) {
        if (!isEnabled()) {
            return;
        }
        mouseDown = true;
        this.requestFocus();
    }

    public void mouseReleased(MouseEvent e) {
        if (!isEnabled()) {
            return;
        }
        moveSlider(e.getX());
        mouseDown = false;
        fireStateChanged();
        // Ctrl-tap (Cmd on the Mac): type a number. On release: a pen's tap sends no click.
        if (AlcTap.ctrlTap(e) && !Alchemy.preferences.simpleToolBar) {
            openNumberDialog();
        }
    }

    /** the minimum / maximum dialog, as a Ctrl-tap opens it */
    void openNumberDialog() {
        if (dialog == null) {
            dialog = new AlcNumberDialog(this);
        }
        dialog.show(this.min, this.max);
    }

    /** (for the checks) */
    javax.swing.JDialog numberDialog() {
        return dialog;
    }

    public void mouseEntered(MouseEvent e) {
        line = AlcTheme.accent();
        this.repaint();
    }

    public void mouseExited(MouseEvent e) {
        line = AlcTheme.textDim();
        this.repaint();
    }

    public void mouseDragged(MouseEvent e) {
        if (!isEnabled()) {
            return;
        }
        moveSlider(e.getX());
        fireStateChanged();
    }

    public void mouseMoved(MouseEvent e) {
    }

    public void keyTyped(KeyEvent e) {
    }

    public void keyPressed(KeyEvent e) {
        if (!isEnabled()) {
            return;
        }
        switch (e.getKeyCode()) {
            case KeyEvent.VK_LEFT:
            case KeyEvent.VK_DOWN:
                moveSlider(displayValue - 1);
                fireStateChanged();
                break;
            case KeyEvent.VK_UP:
            case KeyEvent.VK_RIGHT:
                moveSlider(displayValue + 1);
                fireStateChanged();
                break;
        }
    }

    public void keyReleased(KeyEvent e) {
    }

    public void mouseWheelMoved(MouseWheelEvent e) {
        if (!isEnabled()) {
            return;
        }
        int scrollAmount = Math.round(e.getUnitsToScroll() * step) * -1;
        this.setValue(savedMin > savedMax ? trueValue + scrollAmount : Math.max(min, Math.min(max, trueValue + scrollAmount)));
    }
}
