/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.prefs.Preferences;

/**
 * Which way the tablet's pen comes in on Windows: Windows Ink (AlcPenInk) or the tablet's own driver (Wintab, through
 * JPen). Not both: while Kinseam is in front, a driver that is asked stops Windows Ink, and each stroke then comes as
 * the mouse's. So the driver is asked only when Windows Ink never came, or when it is chosen (Draw > Pen Input).
 */
final class AlcPenRoute {

    static final int AUTO = 0, INK = 1, DRIVER = 2;
    static final String[] NAMES = {"Automatic", "Windows Ink", "Tablet's Driver"};
    /** strokes without a report from Windows Ink before the driver is asked */
    private static final int PATIENCE = 3;

    private static final Preferences P = Preferences.userRoot().node("org/alchemy/pen");

    private final boolean windows;
    private int choice, mouseStrokes;
    /** Windows Ink has brought this computer's pen, now or another day */
    private boolean known;
    /** it has now */
    private boolean came;

    AlcPenRoute(boolean windows, int choice, boolean known) {
        this.windows = windows;
        this.choice = choice < AUTO || choice > DRIVER ? AUTO : choice;
        this.known = known;
    }

    static AlcPenRoute load(boolean windows) {
        return new AlcPenRoute(windows, P.getInt("input", AUTO), P.getBoolean("inkSeen", false));
    }

    void keep() {
        P.putInt("input", choice);
        P.putBoolean("inkSeen", known);
        AlcWindowMemory.flushSoon();
    }

    int choice() {
        return choice;
    }

    void choose(int c) {
        choice = c;
        mouseStrokes = 0;
    }

    boolean inkKnown() {
        return known;
    }

    /** Windows Ink brought a report. True the first time */
    boolean ink() {
        boolean first = !came;
        came = known = true;
        return first;
    }

    /** A stroke ended; mouse: nothing of a pen came with it */
    void stroke(boolean mouse) {
        mouseStrokes = mouse ? mouseStrokes + 1 : 0;
    }

    /** Should the tablet's driver be connected now? */
    boolean wantsDriver() {
        return !windows || choice == DRIVER || choice == AUTO && !known && mouseStrokes >= PATIENCE;
    }
}
