/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Dialog;
import java.awt.Frame;
import java.awt.Window;
import java.util.ArrayList;
import java.util.List;

/**
 * Tab: hide everything at once (both toolbars, the menu bar and every open panel) for a clean
 * canvas, and bring back exactly what was showing on the next Tab. Something opened while
 * everything is hidden stays open.
 */
final class AlcHideAll {

    /** The bars that Tab hides */
    interface Bars {

        boolean toolBar();

        void toolBar(boolean visible);

        boolean colourBar();

        void colourBar(boolean visible);

        boolean menuBar();

        void menuBar(boolean visible);
    }

    private final Window owner;
    private final Bars bars;
    private boolean hidden;
    private boolean hadTool, hadColour, hadMenu;
    private final List<Window> hadPanels = new ArrayList<Window>();
    private final List<AlcSideBay> hadBays = new ArrayList<AlcSideBay>();

    AlcHideAll(Window owner, Bars bars) {
        this.owner = owner;
        this.bars = bars;
    }

    boolean isHidden() {
        return hidden;
    }

    /** Hide everything, or bring back what Tab hid (Swing thread) */
    void toggle() {
        if (hidden) {
            restore();
        } else {
            hide();
        }
    }

    private void hide() {
        hadTool = bars.toolBar();
        hadColour = bars.colourBar();
        hadMenu = bars.menuBar();
        hadPanels.clear();
        for (Window w : owner.getOwnedWindows()) {
            // panels and windows of Kinseam's; not tooltips and popup menus
            if (w.isVisible() && (w instanceof Dialog || w instanceof Frame)) {
                hadPanels.add(w);
            }
        }
        for (Window w : hadPanels) {
            w.setVisible(false);
        }
        // Kinseam: and the side panels sitting inside the window
        hadBays.clear();
        for (AlcSideBay b : AlcSideBay.all()) {
            if (b.isOpen() && b.isShowing()) {
                hadBays.add(b);
                b.close();
            }
        }
        bars.colourBar(false);
        bars.toolBar(false);
        bars.menuBar(false);
        hidden = true;
    }

    private void restore() {
        hidden = false;
        if (hadMenu) {
            bars.menuBar(true);
        }
        if (hadTool) {
            bars.toolBar(true);
        }
        if (hadColour) {
            bars.colourBar(true);
        }
        for (Window w : hadPanels) {
            if (w.isDisplayable()) {
                // back without taking the keys from the main window (Tab, Space... keep working)
                boolean grab = w.isAutoRequestFocus();
                w.setAutoRequestFocus(false);
                w.setVisible(true);
                w.setAutoRequestFocus(grab);
            }
        }
        hadPanels.clear();
        for (AlcSideBay b : hadBays) {
            b.open();
        }
        hadBays.clear();
        // the keys go back to the main window (the panels stay in front of it)
        javax.swing.SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                owner.requestFocus();
            }
        });
    }
}
