/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.event.MouseEvent;
import javax.swing.SwingUtilities;

/**
 * Kinseam: taps a pen can make. A pen's tip moves a pixel or two between press and release, and
 * Java then sends no "click" at all - so nothing should wait for one. These answer on the release,
 * which always comes; the double-tap count is set on the press, which allows a little movement.
 */
final class AlcTap {

    /** how far a tap may wobble before it is a drag, in pixels */
    static final int SLOP = 4;

    private AlcTap() {
    }

    /** the release of the second tap of a double-tap (left button), let go over the component */
    static boolean doubleTap(MouseEvent e) {
        return e.getID() == MouseEvent.MOUSE_RELEASED && e.getButton() == MouseEvent.BUTTON1 && e.getClickCount() == 2 && over(e);
    }

    /** the release of a tap with Ctrl held (Cmd on the Mac), let go over the component */
    static boolean ctrlTap(MouseEvent e) {
        boolean held = Alchemy.OS == AlcConstants.OS_MAC ? e.isMetaDown() : e.isControlDown();
        return e.getID() == MouseEvent.MOUSE_RELEASED && held && !SwingUtilities.isRightMouseButton(e) && over(e);
    }

    private static boolean over(MouseEvent e) {
        return e.getComponent() == null || e.getComponent().contains(e.getPoint());
    }
}
