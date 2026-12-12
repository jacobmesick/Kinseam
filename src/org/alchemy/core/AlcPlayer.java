/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - the Player
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.prefs.Preferences;
import javax.swing.JButton;
import javax.swing.JToggleButton;

/**
 * Kinseam Player: plays recorded Songs for an audience, from MIDI pads. The VJ arranges the
 * songs in an order; a song's pad plays it, Next plays the one after; Auto-play goes on when a
 * song ends (Loop goes back to the top); otherwise the picture stays. With Clear between on,
 * changing song waits for the next bar line and then cuts, or fades the old picture out over
 * 1, 2 or 4 bars while the new song draws. Swing thread.
 */
public final class AlcPlayer {

    public static final String STYLE_FADE = "fade", STYLE_CUT = "cut";
    static final String MODULE = "Player";

    private static AlcPlayer instance;

    public static AlcPlayer get() {
        if (instance == null) {
            instance = new AlcPlayer();
        }
        return instance;
    }

    private final Preferences prefs = Preferences.userRoot().node("org/alchemy/player");
    private List<String> order = new ArrayList<String>();
    private final Set<String> skipped = new LinkedHashSet<String>();
    private boolean autoPlay, clearBetween, loop;
    private String style;
    private int fadeBars;

    /** The song the Player started (it is ours while AlcSongs says we own it) */
    private String current, lastPlayed;
    /** Waiting for the next bar line: a song to play there (null = only clear) */
    private boolean waiting;
    private String waitingFile;
    private final long[] lastBar = new long[1];
    private long lastSwitchBarMs = -1;
    private String note = "";   // a message for the status line (missing song, recording...)

    /** The strokes fading out */
    private final List<AlcShape> fadeList = new ArrayList<AlcShape>();
    private long fadeStart, fadeMs;

    final JButton nextButton = new JButton("Next");
    final JButton stopButton = new JButton("Stop");
    final JButton clearButton = new JButton("Clear");
    final JToggleButton autoPlayButton = new JToggleButton("Auto-play");
    final JToggleButton spoutButton = new JToggleButton(AlcSpout.outputName());
    private final Map<String, JButton> pads = new HashMap<String, JButton>();
    private final List<Runnable> listeners = new CopyOnWriteArrayList<Runnable>();
    boolean windowOpen;

    private final AlcClockTimer barTimer = new AlcClockTimer(4, new ActionListener() {

        public void actionPerformed(ActionEvent e) {
            barTick();
        }
    });
    private final AlcClockTimer fadeTimer = new AlcClockTimer(16, new ActionListener() {

        public void actionPerformed(ActionEvent e) {
            fadeTick();
        }
    });

    private AlcPlayer() {
        reload();
        nextButton.setToolTipText("Play the next song in the Player's order");
        stopButton.setToolTipText("Stop the song; the picture stays");
        clearButton.setToolTipText("Stop the song and clear the screen on the next bar (Fade or Cut, as set)");
        autoPlayButton.setToolTipText("When a song ends, play the next one");
        spoutButton.setToolTipText("Send the canvas to Resolume over " + AlcSpout.outputName() + " (same as the toolbar's " + AlcSpout.outputName() + " button)");
        AlcSpout.keepMidiName(spoutButton);
        nextButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                next();
            }
        });
        stopButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                stop();
            }
        });
        clearButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                clear();
            }
        });
        autoPlayButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                setAutoPlay(autoPlayButton.isSelected());
            }
        });
        spoutButton.setSelected(AlcSpout.get().isOn());
        spoutButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                AlcSpout sp = AlcSpout.get();
                if (spoutButton.isSelected()) {
                    if (!sp.start()) {
                        spoutButton.setSelected(false);
                        note = AlcSpout.outputName() + " could not start: " + sp.getStatus();
                        changed();
                    }
                } else {
                    sp.stop();
                }
            }
        });
        AlcSpout.get().addListener(new Runnable() {

            public void run() {
                spoutButton.setSelected(AlcSpout.get().isOn());
                changed();
            }
        });
        AlcMidiMap m = AlcMidiMap.get();
        for (javax.swing.AbstractButton b : new javax.swing.AbstractButton[]{nextButton, stopButton, clearButton, autoPlayButton, spoutButton}) {
            m.register(MODULE, b);
        }
        order();   // registers the song pads
    }

    // ------------------------------------------------------------ settings

    /** Read everything from Preferences again (startup, a Set was opened) */
    void reload() {
        order = AlcPlayerList.split(prefs.get("order", ""));
        skipped.clear();
        skipped.addAll(AlcPlayerList.split(prefs.get("skipped", "")));
        autoPlay = prefs.getBoolean("autoPlay", false);
        clearBetween = prefs.getBoolean("clearBetween", true);
        style = STYLE_CUT.equals(prefs.get("style", STYLE_FADE)) ? STYLE_CUT : STYLE_FADE;
        int b = prefs.getInt("fadeBars", 2);
        fadeBars = b == 1 || b == 4 ? b : 2;
        loop = prefs.getBoolean("loop", false);
        autoPlayButton.setSelected(autoPlay);
        changed();
    }

    public boolean isAutoPlay() {
        return autoPlay;
    }

    public void setAutoPlay(boolean on) {
        autoPlay = on;
        autoPlayButton.setSelected(on);
        prefs.putBoolean("autoPlay", on);
        changed();
    }

    public boolean isClearBetween() {
        return clearBetween;
    }

    public void setClearBetween(boolean on) {
        clearBetween = on;
        prefs.putBoolean("clearBetween", on);
        changed();
    }

    public String getStyle() {
        return style;
    }

    public void setStyle(String s) {
        style = STYLE_CUT.equals(s) ? STYLE_CUT : STYLE_FADE;
        prefs.put("style", style);
        changed();
    }

    public int getFadeBars() {
        return fadeBars;
    }

    public void setFadeBars(int b) {
        fadeBars = b <= 1 ? 1 : b >= 4 ? 4 : 2;
        prefs.putInt("fadeBars", fadeBars);
        changed();
    }

    public boolean isLoop() {
        return loop;
    }

    public void setLoop(boolean on) {
        loop = on;
        prefs.putBoolean("loop", on);
        changed();
    }

    // ------------------------------------------------------------ the order

    /** Song file names (without .kinseam) in the Songs folder */
    static List<String> folder() {
        folderReads++;
        List<String> out = new ArrayList<String>();
        File[] fs = AlcSongs.folder().listFiles();
        if (fs != null) {
            java.util.Arrays.sort(fs);
            for (File f : fs) {
                String n = f.getName();
                if (f.isFile() && n.toLowerCase().endsWith(AlcSongs.EXT)) {
                    out.add(n.substring(0, n.length() - AlcSongs.EXT.length()));
                }
            }
        }
        return out;
    }

    /** The order, brought up to date with the Songs folder (and saved) */
    public List<String> order() {
        // the window asks many times a frame: read the folder only when it changed (or once a second)
        File dir = AlcSongs.folder();
        long mod = dir.lastModified(), t = System.currentTimeMillis();
        if (folderCache == null || mod != folderMod || t - folderAt > 1000) {
            folderCache = folder();
            folderMod = mod;
            folderAt = t;
        }
        List<String> now = AlcPlayerList.arrange(order, folderCache);
        if (!now.equals(order)) {
            order = now;
            saveOrder();
        }
        for (String f : order) {
            if (!pads.containsKey(f)) {
                final String file = f;
                JButton pad = new JButton("Play " + f);
                pad.addActionListener(new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        play(file);
                    }
                });
                pads.put(f, pad);
                AlcMidiMap.get().register(MODULE, pad);
            }
        }
        return new ArrayList<String>(order);
    }

    private void saveOrder() {
        prefs.put("order", AlcPlayerList.join(order));
        Set<String> keep = new HashSet<String>(order);
        skipped.retainAll(keep);
        prefs.put("skipped", AlcPlayerList.join(new ArrayList<String>(skipped)));
    }

    public Set<String> skipped() {
        return new HashSet<String>(skipped);
    }

    public void setSkipped(String file, boolean skip) {
        if (skip) {
            skipped.add(file);
        } else {
            skipped.remove(file);
        }
        saveOrder();
        changed();
    }

    public void move(int from, int to) {
        order = AlcPlayerList.move(order(), from, to);
        saveOrder();
        changed();
    }

    private List<String> folderCache;
    private long folderMod, folderAt;

    /** How often the Songs folder was read (the tests check the window doesn't read it every frame) */
    static int folderReads;

    static String padKey(String file) {
        return MODULE + "/Play " + file;
    }

    // ------------------------------------------------------------ playing

    /** The Player's song that is playing now, or null */
    public String playing() {
        AlcSongs s = AlcSongs.get();
        return s.getOwner() == this && s.isPlaying() ? current : null;
    }

    /** What auto-play / Next would play after the current song */
    public String upNext() {
        String p = playing();
        return AlcPlayerList.next(order(), skipped, waiting && waitingFile != null ? waitingFile : p != null ? p : lastPlayed, loop);
    }

    public boolean waiting() {
        return waiting;
    }

    public boolean fading() {
        return !fadeList.isEmpty();
    }

    long lastSwitchBarMs() {
        return lastSwitchBarMs;
    }

    private static File fileOf(String name) {
        return new File(AlcSongs.folder(), name + AlcSongs.EXT);
    }

    /** Play a song (its pad): at once on an empty canvas or with Clear between off, else on the next bar */
    public void play(String file) {
        note = "";
        if (AlcSongs.get().isRecording()) {
            note = "Songs is recording - stop the recording first";
            changed();
            return;
        }
        if (!fileOf(file).isFile()) {
            note = "\"" + file + "\" is missing from the Songs folder";
            changed();
            return;
        }
        AlcCanvas c = Alchemy.canvas;
        boolean picture = !c.shapes.isEmpty() || !c.createShapes.isEmpty();
        if (!picture || !clearBetween) {
            waiting = false;
            barTimer.stop();
            start(file);
        } else {
            waitFor(file);
        }
        changed();
    }

    /** Play the next song in the order */
    public void next() {
        String n = upNext();
        if (n != null) {
            play(n);
        }
    }

    /** Stop the song; the picture stays */
    public void stop() {
        waiting = false;
        barTimer.stop();
        AlcSongs.get().stopPlaying();
        note = "";
        changed();
    }

    /** Stop the song and clear the screen on the next bar */
    public void clear() {
        AlcSongs.get().stopPlaying();
        note = "";
        waitFor(null);
        changed();
    }

    private void waitFor(String file) {
        waitingFile = file;
        if (!waiting) {
            waiting = true;
            AlcAudioClock.get().ticked(1, lastBar);   // start counting from now
            barTimer.start();
        }
    }

    private boolean start(String file) {
        AlcSongs.Song s;
        try {
            s = AlcSongs.load(fileOf(file));
        } catch (Exception e) {
            note = "\"" + file + "\" could not be read";
            return false;
        }
        current = file;
        lastPlayed = file;
        return AlcSongs.get().cueNow(s, this, new Runnable() {

            public void run() {
                ended();
            }
        });
    }

    /** Our song reached its end: the picture stays; auto-play goes on */
    private void ended() {
        changed();
        if (!autoPlay) {
            return;
        }
        String from = current;
        for (int tries = 0; tries < order.size(); tries++) {
            String n = AlcPlayerList.next(order(), skipped, from, loop);
            if (n == null) {
                return;
            }
            if (fileOf(n).isFile()) {
                play(n);
                return;
            }
            note = "\"" + n + "\" is missing from the Songs folder";
            from = n;
        }
    }

    private void barTick() {
        if (!waiting) {
            barTimer.stop();
            return;
        }
        if (!AlcAudioClock.get().ticked(1, lastBar)) {
            return;
        }
        barTimer.stop();
        waiting = false;
        lastSwitchBarMs = AlcAudioClock.get().msSinceTick(1);
        String file = waitingFile;
        waitingFile = null;
        AlcSongs.get().stopPlaying();
        boolean cut = STYLE_CUT.equals(style) || (file == null && !clearBetween);
        if (cut) {
            endFade();
            Alchemy.canvas.clear();
        } else {
            endFade();
            beginFade();
        }
        if (file != null) {
            start(file);
        }
        changed();
    }

    // ------------------------------------------------------------ the fade

    private void beginFade() {
        fadeList.clear();
        fadeList.addAll(Alchemy.canvas.shapes);
        if (fadeList.isEmpty()) {
            return;
        }
        fadeStart = System.currentTimeMillis();
        fadeMs = Math.max(100, (long) (fadeBars * AlcAudioClock.get().periodMs(1)));
        fadeTimer.start();
    }

    private void fadeTick() {
        if (fadeList.isEmpty()) {
            fadeTimer.stop();
            return;
        }
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        for (int i = fadeList.size() - 1; i >= 0; i--) {
            if (!on.containsKey(fadeList.get(i))) {
                fadeList.remove(i);   // cleared or undone by hand
            }
        }
        float f = 1f - (System.currentTimeMillis() - fadeStart) / (float) fadeMs;
        if (f <= 0 || fadeList.isEmpty()) {
            endFade();
            changed();
            return;
        }
        for (AlcShape s : fadeList) {
            AlcTint.fade(s, f);
        }
        Alchemy.canvas.requestRedraw();
    }

    /** Take the fading strokes off the canvas now, as one undo step */
    private void endFade() {
        fadeTimer.stop();
        if (fadeList.isEmpty()) {
            return;
        }
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        final List<AlcShape> gone = new ArrayList<AlcShape>();
        for (AlcShape s : fadeList) {
            if (on.containsKey(s)) {
                gone.add(s);
            }
        }
        fadeList.clear();
        if (gone.isEmpty()) {
            return;
        }
        remove(gone);
        AlcHistory.record("Player clear", null, new Runnable() {

            public void run() {
                AlcCanvas c = Alchemy.canvas;
                c.shapes.addAll(0, gone);
                c.redraw(true);
            }
        }, new Runnable() {

            public void run() {
                remove(gone);
            }
        });
    }

    private static void remove(List<AlcShape> shapes) {
        Map<AlcShape, Boolean> m = new IdentityHashMap<AlcShape, Boolean>();
        for (AlcShape s : shapes) {
            m.put(s, Boolean.TRUE);
        }
        AlcLayerLimit.removeShapes(m);
    }

    /** The Spout options window (the same one as the toolbar's) */
    void openSpoutOptions() {
        if (Alchemy.toolBar instanceof AlcToolBar) {
            ((AlcToolBar) Alchemy.toolBar).openSpoutOptions();
        }
    }

    // ------------------------------------------------------------ status

    public String status() {
        String p = playing();
        StringBuilder b = new StringBuilder();
        if (p != null) {
            long left = AlcSongs.get().remaining() / 1000;
            b.append("Playing \"").append(p).append("\" - ").append(left / 60).append(':').append(String.format("%02d", left % 60)).append(" left");
        } else if (AlcSongs.get().isPlaying()) {
            b.append("A song from the Songs window is playing");
        } else {
            b.append("Stopped");
        }
        if (waiting) {
            b.append(waitingFile == null ? " - clearing on the next bar..." : " - \"" + waitingFile + "\" starts on the next bar...");
        } else if (fading()) {
            b.append(" - fading out");
        }
        String n = upNext();
        if (n != null) {
            b.append(" - next: \"").append(n).append('"');
        }
        if (note.length() > 0) {
            b.append(" - ").append(note);
        }
        return b.toString();
    }

    public void addListener(Runnable r) {
        listeners.add(r);
    }

    private void changed() {
        for (Runnable r : listeners) {
            r.run();
        }
    }
}
