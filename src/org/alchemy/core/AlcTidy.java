/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

/**
 * Tidies memory (a garbage collection) on a thread of its own. Asked for on the drawing thread it holds every
 * stroke until it is done, about 0.2 s; Kinseam runs with a collector that works beside the drawing.
 */
final class AlcTidy {

    /** for the checks */
    static volatile int runs;
    static volatile String lastBy;

    private static boolean asked, running;

    private AlcTidy() {
    }

    /** Soon; asked again meanwhile, once more after */
    static synchronized void soon() {
        asked = true;
        if (running) {
            return;
        }
        running = true;
        Thread t = new Thread("Kinseam tidy") {

            @Override
            public void run() {
                while (more()) {
                    lastBy = getName();
                    runs++;
                    System.gc();
                }
            }
        };
        t.setDaemon(true);
        t.start();
    }

    private static synchronized boolean more() {
        running = asked;
        asked = false;
        return running;
    }
}
