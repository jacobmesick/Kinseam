/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.prefs.Preferences;
import javax.swing.SwingUtilities;

/**
 * Live -> Bake for Kinseam.
 *
 * "Live" modules keep their strokes moving with the music (Performance). Freeze
 * tells every live module to bake what is on the canvas right now into ordinary,
 * permanent shapes (Illustration) - they stop animating and can be exported,
 * undone or drawn over like anything else. New strokes start live again.
 *
 * Freeze comes from the toolbar's Freeze button, the Enter key, or a MIDI button
 * learned in the Freeze options. Modules register with {@link #addListener}.
 */
public final class AlcLive {

    /** Implemented by modules with live (animated) strokes. Called on the Swing thread. */
    public interface Listener {

        /** Bake: stop animating every current stroke, leaving it exactly as it looks now. */
        void freeze();
    }

    private static final AlcLive INSTANCE = new AlcLive();

    public static AlcLive get() {
        return INSTANCE;
    }

    private final Preferences prefs = Preferences.userRoot().node("org/alchemy/live");
    private final List<Listener> listeners = new CopyOnWriteArrayList<Listener>();
    private volatile int midiControl;
    private int freezeCount = 0;
    private Runnable onFreeze;

    private AlcLive() {
        midiControl = prefs.getInt("midiControl", -1);
        AlcMidi.get().addListener(new AlcMidi.Listener() {

            public void control(int id, int value) {
                if (id == midiControl && value > 0) {
                    SwingUtilities.invokeLater(new Runnable() {

                        public void run() {
                            freeze();
                        }
                    });
                }
            }
        });
        if (midiControl >= 0) {
            AlcMidi.get().use();
        }
    }

    public void addListener(Listener l) {
        if (AlcPreviewSandbox.current != null) {
            return;   // the live preview's brush: Freeze is for the real canvas
        }
        if (!listeners.contains(l)) {
            listeners.add(l);
        }
    }

    public void removeListener(Listener l) {
        listeners.remove(l);
    }

    /** Bake all live strokes now. Safe to call from any thread. */
    public void freeze() {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(new Runnable() {

                public void run() {
                    freeze();
                }
            });
            return;
        }
        for (Listener l : listeners) {
            try {
                l.freeze();
            } catch (Exception ex) {
                ex.printStackTrace();
            }
        }
        AlcLiving.get().frozen();
        freezeCount++;
        AlcSongs.get().frozen();
        if (Alchemy.canvas != null) {
            Alchemy.canvas.redraw(true);
        }
        if (onFreeze != null) {
            onFreeze.run();
        }
    }

    /** How many times Freeze has been used (for brushes that react to it). */
    public int getFreezeCount() {
        return freezeCount;
    }

    /** MIDI control id that triggers Freeze (see {@link AlcMidi}), or -1 */
    public int getMidiControl() {
        return midiControl;
    }

    public void setMidiControl(int id) {
        midiControl = id;
        prefs.putInt("midiControl", id);
        if (id >= 0) {
            AlcMidi.get().use();
        }
    }

    /** UI hook, e.g. to flash the toolbar button */
    void setOnFreeze(Runnable r) {
        onFreeze = r;
    }
}
