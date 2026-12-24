/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.JLayeredPane;
import javax.swing.Timer;

/**
 * Kinseam: every key and MIDI press answers at once - a brief flash at the top of the canvas of what
 * it did ("Brush: Smoke Trail", "Line weight 4", "Hold: on"). Eyes are often on the controller, not
 * the screen; a glance is enough. It is drawn inside the window (no new window), at once.
 */
final class AlcFlash extends JComponent {

    static final int SHOW_MS = 900;
    /** the last flash's words, for tests */
    static volatile String lastText;
    private static AlcFlash flash;
    private static Timer hide;
    private String text = "";

    private AlcFlash() {
        setFont(AlcConstants.FONT_MEDIUM.deriveFont(Font.BOLD, 15f));
        setOpaque(false);
    }

    // ------------------------------------------------------------ words

    static String sliderText(String title, int value) {
        return words(title) + " " + value;
    }

    static String toggleText(String title, boolean on) {
        return words(title) + ": " + (on ? "on" : "off");
    }

    static String keyText(String title) {
        return words(title);
    }

    /** "toggleCursor" -> "Toggle cursor", "Line Weight" -> "Line weight", "freeze" -> "Freeze" */
    private static String words(String t) {
        if (t == null || t.length() == 0) {
            return "";
        }
        String spaced = t.replaceAll("([a-z])([A-Z])", "$1 $2");
        StringBuilder b = new StringBuilder();
        String[] w = spaced.split(" ");
        for (int i = 0; i < w.length; i++) {
            String s = w[i];
            boolean acronym = s.length() > 1 && s.equals(s.toUpperCase());
            b.append(i == 0 ? "" : " ").append(i == 0 ? Character.toUpperCase(s.charAt(0)) + s.substring(1)
                    : acronym ? s : s.toLowerCase());
        }
        return b.toString();
    }

    // ------------------------------------------------------------ showing

    /** flash the words now (from the Swing thread) */
    static void show(String words) {
        lastText = words;
        if (words == null || words.length() == 0 || Alchemy.window == null || !Alchemy.window.isShowing()) {
            return;
        }
        JLayeredPane lp = Alchemy.window.getLayeredPane();
        if (flash == null || flash.getParent() != lp) {
            flash = new AlcFlash();
            lp.add(flash, JLayeredPane.POPUP_LAYER);
            hide = new Timer(SHOW_MS, new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    flash.setVisible(false);
                }
            });
            hide.setRepeats(false);
        }
        flash.text = words;
        FontMetrics fm = flash.getFontMetrics(flash.getFont());
        Dimension d = new Dimension(fm.stringWidth(words) + 32, fm.getHeight() + 14);
        java.awt.Rectangle canvas = Alchemy.canvas != null && Alchemy.canvas.isShowing()
                ? javax.swing.SwingUtilities.convertRectangle(Alchemy.canvas.getParent(), Alchemy.canvas.getBounds(), lp)
                : new java.awt.Rectangle(0, 0, lp.getWidth(), lp.getHeight());
        int top = canvas.y;
        if (Alchemy.toolBar != null && Alchemy.toolBar.isShowing()) {   // the toolbars sit over the canvas: go under them
            top = Math.max(top, javax.swing.SwingUtilities.convertPoint(Alchemy.toolBar, 0, Alchemy.toolBar.getHeight(), lp).y);
        }
        int left = canvas.x, right = canvas.x + canvas.width;   // centred on the open canvas, between the side bays
        for (AlcSideBay bay : new AlcSideBay[]{AlcWindow.leftBay, AlcWindow.rightBay}) {
            if (bay != null && bay.isShowing() && bay.getWidth() > 0) {
                java.awt.Rectangle b = javax.swing.SwingUtilities.convertRectangle(bay.getParent(), bay.getBounds(), lp);
                if (b.x + b.width / 2 < canvas.x + canvas.width / 2) {
                    left = Math.max(left, b.x + b.width);
                } else {
                    right = Math.min(right, b.x);
                }
            }
        }
        flash.setBounds(left + Math.max(0, (right - left - d.width) / 2), top + 14, d.width, d.height);
        flash.setVisible(true);
        flash.paintImmediately(0, 0, d.width, d.height);   // within a frame, not when the queue gets to it
        hide.restart();
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0, 0, 0, 190));
        g.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
        g.setColor(AlcTheme.accent());
        g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, getHeight(), getHeight());
        g.setColor(Color.WHITE);
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, (getWidth() - fm.stringWidth(text)) / 2, (getHeight() + fm.getAscent() - fm.getDescent()) / 2);
        g.dispose();
    }

    // ------------------------------------------------------------ a key's action, with its flash

    /** a shortcut's action that flashes what it did: the new brush if it changed one, else its name */
    static final class Flashing extends AbstractAction {

        final String title;
        final Action inner;

        Flashing(String title, Action inner) {
            this.title = title;
            this.inner = inner;
        }

        public void actionPerformed(ActionEvent e) {
            String before = brush();
            inner.actionPerformed(e);
            String after = brush();
            show(after != null && !after.equals(before) ? "Brush: " + after : keyText(title));
        }

        @Override
        public boolean isEnabled() {
            return inner.isEnabled();
        }

        private static String brush() {
            try {
                return Alchemy.plugins.creates[Alchemy.plugins.currentCreate].getName();
            } catch (Throwable t) {
                return null;
            }
        }
    }
}
