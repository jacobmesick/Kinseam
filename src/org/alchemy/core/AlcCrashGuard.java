/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.io.File;
import java.io.IOException;

/**
 * Kinseam: did Kinseam close properly last time? A marker file is left while it runs and taken away
 * on a clean exit, so a marker found at start means it crashed (or the computer did). With Keep Canvas
 * Between Restarts off, a safety copy of the canvas is still kept while it runs, and after a crash
 * Kinseam offers it back ("Restore the canvas from 21:42?").
 */
final class AlcCrashGuard {

    private final File marker, crash;

    AlcCrashGuard(File dir) {
        marker = new File(dir, "kinseam-running.mark");
        crash = new File(dir, "canvas-crash.kcanvas");
    }

    File marker() {
        return marker;
    }

    /** the safety copy kept while Keep Canvas Between Restarts is off */
    File crashFile() {
        return crash;
    }

    /** at start: true if the last run did not close properly; leaves the marker for this run */
    boolean start() {
        boolean crashed = marker.exists();
        try {
            marker.getAbsoluteFile().getParentFile().mkdirs();
            java.nio.file.Files.write(marker.toPath(), String.valueOf(System.currentTimeMillis()).getBytes("UTF-8"));
        } catch (IOException e) {
            System.err.println("Kinseam: could not leave the running marker - " + e);
        }
        // told to close (a kill, Windows logging off, the installer closing it) is not a crash: Java
        // runs this then; a real crash, a power cut or End Task skips it and the marker stays
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {

            public void run() {
                marker.delete();
            }
        }, "Kinseam running marker"));
        return crashed;
    }

    /** the safety copy to offer after a crash, or null */
    File offerable() {
        return crash.isFile() && crash.length() > 0 ? crash : null;
    }

    /** a clean exit: no crash to report next time, and no safety copy to offer */
    void cleanExit() {
        crash.delete();
        marker.delete();
    }

    /** "Kinseam closed unexpectedly. Restore the canvas from 21:42?" (with the day if not today) */
    static String offerText(long savedAt, long now) {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat(now - savedAt < 18 * 3600000L ? "HH:mm" : "EEE d MMM, HH:mm",
                java.util.Locale.ENGLISH);
        return "Kinseam closed unexpectedly. Restore the canvas from " + f.format(new java.util.Date(savedAt)) + "?";
    }
}
