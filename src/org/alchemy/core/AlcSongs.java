/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.Component;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.prefs.Preferences;
import javax.swing.JComboBox;
import javax.swing.JToggleButton;

/**
 * Kinseam Songs: record a performance as actions - every pen movement and its pressure,
 * every brush, colour, setting and affect change, every Clear and Freeze, each with its
 * time - and play it back later in time with the song. Playback feeds the actions to the
 * canvas exactly as the pen would, so the brushes still react to the music that is playing
 * and you can keep drawing on top. Recordings are small text files (".kinseam") in the
 * Songs folder next to Kinseam, so they can be shared: anyone with Kinseam can play them.
 * <p>
 * A song can start: right away (Go), on the first sound after silence, or when Resolume
 * sends the OSC message learned for it (e.g. its clip starting).
 */
public final class AlcSongs {

    public static final String EXT = ".kinseam";
    public static final int START_GO = 0, START_SOUND = 1, START_OSC = 2;
    public static final String[] START_NAMES = {"Right away (Go)", "On the first sound", "When Resolume starts it (OSC)"};

    private static final AlcSongs INSTANCE = new AlcSongs();

    public static AlcSongs get() {
        return INSTANCE;
    }

    // ------------------------------------------------------------ the recording format

    /** One action: time (ms from the start), a one-letter kind and its values */
    static final class Act {

        final long t;
        final char kind;
        final String a;       // text value (brush, control key...)
        final float x, y, p;  // numbers (pen position 0..1, pressure / value)

        Act(long t, char kind, String a, float x, float y, float p) {
            this.t = t;
            this.kind = kind;
            this.a = a == null ? "" : a;
            this.x = x;
            this.y = y;
            this.p = p;
        }

        /** The same action at another time */
        Act at(long nt) {
            return new Act(nt, kind, a, x, y, p);
        }
    }

    /** A recorded song */
    public static final class Song {

        public String title = "Untitled";
        public float bpm = 0;
        public long length = 0;
        public int canvasW, canvasH;
        public String osc = "";          // OSC address that starts it (learned)
        public String brushes = "";
        public File file;
        final List<Act> acts = new ArrayList<Act>();

        public String toString() {
            return title;
        }

        public String lengthText() {
            long s = length / 1000;
            return String.format("%d:%02d", s / 60, s % 60);
        }
    }

    private static final String MAGIC = "KINSEAM-SONG 1";

    public static void save(Song s, File f) throws Exception {
        PrintWriter w = new PrintWriter(new OutputStreamWriter(new FileOutputStream(f), "UTF-8"));
        try {
            w.println(MAGIC);
            w.println("title=" + clean(s.title));
            w.println("bpm=" + s.bpm);
            w.println("length=" + s.length);
            w.println("canvas=" + s.canvasW + "x" + s.canvasH);
            w.println("brushes=" + clean(s.brushes));
            w.println("osc=" + clean(s.osc));
            w.println("---");
            for (Act a : s.acts) {
                w.print(a.t);
                w.print(' ');
                w.print(a.kind);
                w.print(' ');
                w.print(a.x);
                w.print(' ');
                w.print(a.y);
                w.print(' ');
                w.print(a.p);
                if (a.a.length() > 0) {
                    w.print(' ');
                    w.print(clean(a.a));
                }
                w.println();
            }
        } finally {
            w.close();
        }
        s.file = f;
    }

    public static Song load(File f) throws Exception {
        BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
        Song s = new Song();
        s.file = f;
        try {
            String line = r.readLine();
            if (line == null || !line.startsWith("KINSEAM-SONG")) {
                throw new Exception(f.getName() + " is not a Kinseam song");
            }
            while ((line = r.readLine()) != null && !line.equals("---")) {
                int eq = line.indexOf('=');
                if (eq < 0) {
                    continue;
                }
                String k = line.substring(0, eq), v = line.substring(eq + 1);
                if (k.equals("title")) {
                    s.title = v;
                } else if (k.equals("bpm")) {
                    s.bpm = parseF(v);
                } else if (k.equals("length")) {
                    s.length = (long) parseF(v);
                } else if (k.equals("canvas")) {
                    String[] p = v.split("x");
                    if (p.length == 2) {
                        s.canvasW = (int) parseF(p[0]);
                        s.canvasH = (int) parseF(p[1]);
                    }
                } else if (k.equals("brushes")) {
                    s.brushes = v;
                } else if (k.equals("osc")) {
                    s.osc = v;
                }
            }
            while ((line = r.readLine()) != null) {
                String[] p = line.split(" ", 6);
                if (p.length < 5 || p[1].length() != 1) {
                    continue;
                }
                s.acts.add(new Act((long) parseF(p[0]), p[1].charAt(0), p.length > 5 ? p[5] : "",
                        parseF(p[2]), parseF(p[3]), parseF(p[4])));
            }
        } finally {
            r.close();
        }
        // a song recorded before blend modes draws Normal, not with whatever the toolbar is on
        boolean hasBlend = false;
        for (Act a : s.acts) {
            hasBlend |= a.kind == 'M';
        }
        if (!hasBlend) {
            s.acts.add(0, new Act(0, 'M', "", 0, 0, AlcConstants.BLEND_NORMAL));
        }
        return s;
    }

    private static float parseF(String v) {
        try {
            return Float.parseFloat(v.trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private static String clean(String v) {
        return v == null ? "" : v.replace('\n', ' ').replace('\r', ' ');
    }

    /** The Songs folder, next to Kinseam (created when first needed) */
    public static File folder() {
        File f = new File("Songs");
        if (!f.isDirectory()) {
            f.mkdirs();
        }
        return f;
    }

    /** Every song in the Songs folder, by name */
    public static List<Song> library() {
        List<Song> out = new ArrayList<Song>();
        File[] files = folder().listFiles();
        if (files == null) {
            return out;
        }
        java.util.Arrays.sort(files);
        for (File f : files) {
            if (f.getName().toLowerCase().endsWith(EXT)) {
                try {
                    out.add(load(f));
                } catch (Exception ex) {
                    System.err.println("Kinseam Songs: " + ex.getMessage());
                }
            }
        }
        return out;
    }

    /** A file name for a title that doesn't overwrite another song */
    public static File fileFor(String title) {
        String base = title.replaceAll("[^\\p{L}\\p{N} ._-]", "").trim();
        if (base.length() == 0) {
            base = "Song";
        }
        File f = new File(folder(), base + EXT);
        for (int i = 2; f.exists(); i++) {
            f = new File(folder(), base + " " + i + EXT);
        }
        return f;
    }

    // ------------------------------------------------------------ state

    private final Preferences prefs = Preferences.userRoot().node("org/alchemy/songs");
    private int startMode = prefs.getInt("start", START_SOUND);
    private Song recording;          // being recorded
    private long recStart;
    private Song playing;            // being played
    private long playStart;
    private int playIndex;
    private boolean armed;           // waiting for the song to start
    private long quietSince;
    private boolean penDownInPlayback;
    /** true while the player itself is changing things (so it doesn't record itself) */
    private boolean applying;
    private Runnable onChange;
    private final AlcClockTimer clock = new AlcClockTimer(4, new ActionListener() {

        public void actionPerformed(ActionEvent e) {
            tick();
        }
    });

    private AlcSongs() {
    }

    void setOnChange(Runnable r) {
        onChange = r;
    }

    private void changed() {
        if (onChange != null) {
            onChange.run();
        }
    }

    public int getStartMode() {
        return startMode;
    }

    public void setStartMode(int m) {
        startMode = Math.max(0, Math.min(START_NAMES.length - 1, m));
        prefs.putInt("start", startMode);
    }

    public boolean isRecording() {
        return recording != null;
    }

    public boolean isPlaying() {
        return playing != null && !armed;
    }

    public boolean isArmed() {
        return playing != null && armed;
    }

    public Song getPlaying() {
        return playing;
    }

    /** ms into the recording or playback, or -1 */
    public long position() {
        if (recording != null) {
            return AlcTime.ms() - recStart;
        }
        if (playing != null && !armed) {
            return songT;
        }
        return -1;
    }

    /** True while playback is feeding the canvas (the canvas uses the recorded pen) */
    boolean isFeeding() {
        return feeding;
    }
    private boolean feeding;
    private float feedPressure;
    private int feedPenType;

    float feedPressure() {
        return feedPressure;
    }

    int feedPenType() {
        return feedPenType;
    }

    // ------------------------------------------------------------ recording

    public void startRecording() {
        stopPlaying();
        recording = new Song();
        recording.canvasW = Alchemy.canvas.getWidth();
        recording.canvasH = Alchemy.canvas.getHeight();
        recStart = AlcTime.ms();
        snapshot();
        changed();
    }

    /** Stop recording; returns the song (not saved yet) or null */
    public Song stopRecording() {
        if (overdubSong != null) {
            stopOverdub();
            return null;
        }
        Song s = recording;
        recording = null;
        if (s != null) {
            s.length = AlcTime.ms() - recStart;
            s.bpm = AlcAudioClock.get().getBpm();
            // which brushes it needs
            LinkedHashMap<String, Boolean> names = new LinkedHashMap<String, Boolean>();
            for (Act a : s.acts) {
                if (a.kind == 'B') {
                    names.put(a.a, Boolean.TRUE);
                }
            }
            StringBuilder b = new StringBuilder();
            for (String n : names.keySet()) {
                b.append(b.length() == 0 ? "" : ", ").append(n);
            }
            s.brushes = b.toString();
        }
        changed();
        return s;
    }

    private void add(char kind, String a, float x, float y, float p) {
        if (recording == null || applying || AlcScenes.isApplying()) {
            return;
        }
        recording.acts.add(new Act(AlcTime.ms() - recStart, kind, a, x, y, p));
    }

    /** At the start: everything needed to begin from the same place */
    private void snapshot() {
        AlcCanvas c = Alchemy.canvas;
        background(c.getBackgroundColor());
        add('C', Integer.toHexString(c.getColor().getRGB()), 0, 0, 0);
        add('L', null, 0, 0, c.getAlpha());
        add('M', null, 0, 0, c.getBlend());
        add('W', null, 0, 0, c.getLineWidth());
        add('S', null, 0, 0, c.getStyle());
        for (int i = 0; i < Alchemy.plugins.affects.length; i++) {
            add('A', Alchemy.plugins.affects[i].getName(), 0, 0, Alchemy.plugins.currentAffects[i] ? 1 : 0);
            if (Alchemy.plugins.currentAffects[i]) {
                controls(Alchemy.plugins.affects[i]);
            }
        }
        brush(Alchemy.plugins.creates[Alchemy.plugins.currentCreate]);
        // Kinseam: the Effects settings too, so a song starts from the same look
        for (String spec : AlcGpuFx.songState()) {
            add('K', spec, 0, 0, 0);
        }
    }

    /** Kinseam: an Effects change ("Effects/S:Trails=70", "Effects/P:Preset=Tunnel") */
    void effects(String spec) {
        add('K', spec, 0, 0, 0);
    }

    /** The brush in use, followed by all its settings */
    private void brush(AlcModule m) {
        add('B', m.getName(), 0, 0, 0);
        controls(m);
    }

    private void controls(AlcModule m) {
        AlcToolBarSubSection sec = AlcToolBarSubSection.forModule(m);
        if (sec == null) {
            return;
        }
        for (Component comp : sec.getControls()) {
            String v = valueOf(m.getName(), comp);
            String k = controlKey(m.getName(), comp);
            if (v != null && k != null) {
                add('K', k + "=" + v, 0, 0, 0);
            }
        }
    }

    static String controlKey(String module, Component c) {
        String n = AlcMidiMap.name(c);
        if (n == null && c instanceof AlcSubComboBox) {
            n = ((AlcSubComboBox) c).getTitle();
        }
        return n == null ? null : module + "/" + kindOf(c) + ":" + n;
    }

    private static char kindOf(Component c) {
        return c instanceof AlcSubSlider ? 'S' : c instanceof JToggleButton ? 'T' : c instanceof AlcSubComboBox ? 'C' : 'X';
    }

    private static String valueOf(String module, Component c) {
        if (c instanceof AlcSubSlider) {
            // Kinseam modulation: a modulated slider is kept at its home, not where the music had it
            AlcSubSlider s = (AlcSubSlider) c;
            return String.valueOf(AlcModulation.get().homeValue(module + "/" + s.getTitle(), s));
        }
        if (c instanceof JToggleButton) {
            return ((JToggleButton) c).isSelected() ? "1" : "0";
        }
        if (c instanceof AlcSubComboBox) {
            return listValue((AlcSubComboBox) c);
        }
        return null;
    }

    /** A list choice as songs keep it: by name ("@Sunset"), so new items can't shift it */
    static String listValue(AlcSubComboBox c) {
        return "@" + String.valueOf(c.getComboBox().getSelectedItem());
    }

    /**
     * Apply a song's list value: "@name" picks that item; a plain number is the index
     * older songs kept. Returns false (and changes nothing) if there's no such item.
     */
    static boolean applyListValue(JComboBox box, String v) {
        v = v.trim();
        if (v.startsWith("@")) {
            String name = v.substring(1);
            for (int i = 0; i < box.getItemCount(); i++) {
                if (String.valueOf(box.getItemAt(i)).equals(name)) {
                    if (box.getSelectedIndex() != i) {
                        box.setSelectedIndex(i);
                    }
                    return true;
                }
            }
            return false;
        }
        try {
            int i = Integer.parseInt(v);
            if (i >= 0 && i < box.getItemCount()) {
                if (box.getSelectedIndex() != i) {
                    box.setSelectedIndex(i);
                }
                return true;
            }
        } catch (NumberFormatException ignore) {
        }
        return false;
    }

    // hooks: the canvas, toolbar and controls report what happens

    /** The real pen (not a song) is down - a song playing meanwhile holds its own strokes */
    private boolean userPenDown;

    void pen(MouseEvent e, char kind) {
        if (!feeding) {
            if (kind == 'P') {
                if (penDownInPlayback) {
                    // you take the canvas: the song's stroke ends here and goes on after you lift the pen
                    feedPen(MouseEvent.MOUSE_RELEASED, lastX, lastY, 0, AlcConstants.PEN_CURSOR);
                }
                userPenDown = true;
            } else if (kind == 'R') {
                userPenDown = false;
            }
        }
        if (recording == null || applying || feeding) {
            return;
        }
        AlcCanvas c = Alchemy.canvas;
        float w = Math.max(1, c.getWidth()), h = Math.max(1, c.getHeight());
        java.awt.geom.Point2D.Float p = c.penOnShow();
        float x = p != null ? p.x : e.getX(), y = p != null ? p.y : e.getY();
        float nx = x / w, ny = y / h;
        Song o = overdubSong;
        if (o != null && keepShape && o.canvasW > 0 && o.canvasH > 0) {
            // a take goes into the song's own canvas shape (the inverse of playback's fit)
            float k = Math.min(w / o.canvasW, h / o.canvasH);
            nx = (x - (w - o.canvasW * k) / 2) / (o.canvasW * k);
            ny = (y - (h - o.canvasH * k) / 2) / (o.canvasH * k);
        }
        // pressure and pen type ride along (type in the text field)
        add(kind, String.valueOf(c.getPenType()), nx, ny, c.getPenPressure());
    }

    void brushChanged(AlcModule m) {
        if (recording != null && !applying) {
            brush(m);
        }
    }

    void affectChanged(AlcModule m, boolean on) {
        if (recording != null && !applying) {
            add('A', m.getName(), 0, 0, on ? 1 : 0);
            if (on) {
                controls(m);
            }
        }
    }

    void control(String module, Component c) {
        if (recording == null || applying) {
            return;
        }
        String k = controlKey(module, c), v = valueOf(module, c);
        if (k != null && v != null) {
            add('K', k + "=" + v, 0, 0, 0);
        }
    }

    void color(Color col) {
        add('C', Integer.toHexString(col.getRGB()), 0, 0, 0);
    }

    void background(Color col) {
        add('G', Integer.toHexString(col.getRGB()), 0, 0, 0);
    }

    /** Colours are kept as hex text (a float can't hold all 32 bits) */
    private static int rgb(Act a) {
        try {
            return (int) Long.parseLong(a.a.trim(), 16);
        } catch (Exception ex) {
            return (int) a.p;
        }
    }

    void alpha(int a) {
        add('L', null, 0, 0, a);
    }

    /** Kinseam: the blend mode for the strokes drawn next */
    void blend(int b) {
        add('M', null, 0, 0, b);
    }

    void lineWidth(float w) {
        add('W', null, 0, 0, w);
    }

    void style(int s) {
        add('S', null, 0, 0, s);
    }

    void cleared() {
        add('X', null, 0, 0, 0);
    }

    void frozen() {
        add('F', null, 0, 0, 0);
    }

    /**
     * A scene recall, as one action: name, bars, where things switch (0 start, 1 middle, 2 end)
     * and whether it waits for the bar line. On playback the recall runs again, so the morph
     * follows the tempo that is playing then.
     */
    void scene(String name, int bars, int switchAt, boolean onBar) {
        add('N', name, bars, switchAt, onBar ? 1 : 0);
    }

    /** Kinseam Clips: a clip fired (x, y fractions of the canvas, size %, speed 1-16 or instant) */
    static final char CLIP = 'Q';

    static String clipActText(String name, int speed) {
        return speed + "|" + name;
    }

    /** {speed (Integer), name} from a clip action's text */
    static Object[] parseClipAct(String a) {
        int bar = a.indexOf('|');
        int speed = 2;
        try {
            speed = Integer.parseInt(a.substring(0, Math.max(0, bar)).trim());
        } catch (Exception ignore) {
        }
        return new Object[]{speed, bar >= 0 ? a.substring(bar + 1) : a};
    }

    void clip(String name, float fx, float fy, int size, int speed) {
        if (feeding) {
            return;   // a song's own clip, playing back
        }
        add(CLIP, clipActText(name, speed), fx, fy, size);
    }

    /** Clips a song asked for that aren't there (said once per song) */
    private final java.util.Set<String> missingClips = new java.util.HashSet<String>();

    // ------------------------------------------------------------ playback

    /** Get ready to play: starts at once, on the first sound, or on its OSC trigger */
    public void cue(Song s) {
        if (s == null) {
            return;
        }
        stopPlaying();
        if (recording != null) {
            stopRecording();
        }
        playing = s;
        playIndex = 0;
        armed = startMode != START_GO;
        quietSince = 0;
        if (startMode == START_SOUND) {
            AlcAudio.get().use();
        }
        if (!armed) {
            begin();
        }
        clock.start();
        changed();
    }

    /**
     * Play a song now, whatever the start mode, for an owner (the Player): at its end onEnd
     * runs instead of the Songs window's auto-next. False (nothing changes) while recording.
     */
    public boolean cueNow(Song s, Object owner, Runnable onEnd) {
        if (s == null || recording != null) {
            return false;
        }
        stopPlaying();
        playing = s;
        playIndex = 0;
        armed = false;
        quietSince = 0;
        begin();
        playOwner = owner;
        playOnEnd = onEnd;
        clock.start();
        changed();
        return true;
    }

    /** Kinseam: a video render plays a song now, at its recorded speed (no tempo stretch) */
    void cueForRender(Song s, Runnable onEnd) {
        if (cueNow(s, AlcRender.class, onEnd)) {
            noStretch = true;
        }
    }

    /** Who started the playing song with cueNow, or null */
    public Object getOwner() {
        return playing == null ? null : playOwner;
    }

    /** ms left in the playing song (0 if none, or waiting to start) */
    public long remaining() {
        return playing == null || armed ? 0 : Math.max(0, playing.length - songT);
    }

    private Object playOwner;
    private Runnable playOnEnd;

    /** Start now, whatever the start mode (the Go button / pad) */
    public void go() {
        if (playing != null && armed) {
            begin();
            changed();
        }
    }

    private void begin() {
        armed = false;
        playStart = AlcTime.ms();
        playOffset = 0;
        songT = 0;
        playIndex = 0;
    }

    /** Where playback started from (ms into the song) and where it is now */
    private long playOffset, songT;

    // ------------------------------------------------------------ editing: seek, overdub, insert

    /**
     * Put the canvas in the state the song has at time t: cleared, then every action before t
     * done at once (with its drawing if showDrawing, else only the settings).
     * Returns the index of the first action at or after t.
     */
    /** true while seek() replays the song up to a point: scene recalls land at once */
    private boolean seeking;

    private int seek(Song s, long t, boolean showDrawing) {
        AlcCanvas c = Alchemy.canvas;
        stopPlaying();
        playing = s;          // apply() reads the song's canvas size
        applying = true;
        seeking = true;
        int i = 0;
        try {
            c.clear();
            for (; i < s.acts.size() && s.acts.get(i).t < t; i++) {
                Act a = s.acts.get(i);
                boolean pen = a.kind == 'P' || a.kind == 'D' || a.kind == 'R';
                if (showDrawing || (!pen && a.kind != 'X' && a.kind != 'F')) {
                    apply(a);
                }
            }
            if (penDownInPlayback) {
                feedPen(MouseEvent.MOUSE_RELEASED, lastX, lastY, 0, AlcConstants.PEN_CURSOR);
            }
        } finally {
            applying = false;
            seeking = false;
            playing = null;
        }
        c.redraw(true);
        return i;
    }

    /** Play a song from a point in it, with the drawing up to that point already on the canvas */
    public void playFrom(Song s, long t) {
        if (recording != null) {
            stopRecording();
        }
        int i = seek(s, t, true);
        playing = s;
        armed = false;
        playIndex = i;
        playStart = AlcTime.ms();
        playOffset = t;
        songT = t;
        noStretch = true;
        clock.start();
        changed();
    }
    /** Editing plays at the recorded speed, so new takes line up with the old ones */
    private boolean noStretch;

    private Song overdubSong;
    private long overdubFrom;
    private boolean overdubInsert;

    /**
     * Record into a song from time t. Overdub: the song plays on while you add to it.
     * Insert: the song waits at t; what you record is put in there and everything after
     * moves later by its length.
     */
    public void startOverdub(Song s, long t, boolean insert) {
        if (insert) {
            seek(s, t, true);
        } else {
            playFrom(s, t);
        }
        overdubSong = s;
        overdubFrom = t;
        overdubInsert = insert;
        recording = new Song();
        recStart = AlcTime.ms() - t;   // the take is timed in song time
        changed();
    }

    public boolean isOverdubbing() {
        return overdubSong != null && recording != null;
    }

    /** Stop the take and put it into the song (not saved). Returns how many actions were added. */
    public int stopOverdub() {
        Song s = overdubSong;
        Song take = recording;
        recording = null;
        overdubSong = null;
        stopPlaying();
        if (s == null || take == null || take.acts.isEmpty()) {
            changed();
            return 0;
        }
        long end = AlcTime.ms() - recStart;
        if (overdubInsert) {
            long len = Math.max(1, end - overdubFrom);
            for (int i = 0; i < s.acts.size(); i++) {
                Act a = s.acts.get(i);
                if (a.t >= overdubFrom) {
                    s.acts.set(i, a.at(a.t + len));
                }
            }
            s.length += len;
        }
        mergeTake(s, take.acts);
        s.length = Math.max(s.length, end);
        refreshBrushes(s);
        changed();
        return take.acts.size();
    }

    /** Add actions keeping time order (new ones after old ones at the same moment) */
    static void merge(Song s, List<Act> add) {
        List<Act> out = new ArrayList<Act>(s.acts.size() + add.size());
        int i = 0, j = 0;
        while (i < s.acts.size() || j < add.size()) {
            if (j >= add.size() || (i < s.acts.size() && s.acts.get(i).t <= add.get(j).t)) {
                out.add(s.acts.get(i++));
            } else {
                out.add(add.get(j++));
            }
        }
        s.acts.clear();
        s.acts.addAll(out);
    }

    /**
     * Put a take into the song the way it sounded live: the canvas has one pen, so while a
     * stroke of the take is down the song's own stroke pauses, and goes on after it.
     */
    static void mergeTake(Song s, List<Act> take) {
        List<Act> out = new ArrayList<Act>(s.acts.size() + take.size());
        boolean userDown = false, songDown = false;
        Act lastSong = null;
        int i = 0, j = 0;
        while (i < s.acts.size() || j < take.size()) {
            boolean fromSong = j >= take.size() || (i < s.acts.size() && s.acts.get(i).t <= take.get(j).t);
            Act a = fromSong ? s.acts.get(i++) : take.get(j++);
            boolean pen = a.kind == 'P' || a.kind == 'D' || a.kind == 'R';
            if (!pen) {
                out.add(a);
                continue;
            }
            if (fromSong) {
                if (userDown) {
                    continue;
                }
                if (a.kind == 'R') {
                    if (songDown) {
                        out.add(a);
                        songDown = false;
                    }
                } else {
                    if (!songDown && a.kind == 'D') {
                        a = new Act(a.t, 'P', a.a, a.x, a.y, a.p);   // the stroke goes on
                    }
                    out.add(a);
                    songDown = true;
                    lastSong = a;
                }
            } else {
                if (a.kind == 'P') {
                    if (songDown && lastSong != null) {
                        out.add(new Act(a.t, 'R', lastSong.a, lastSong.x, lastSong.y, 0));
                        songDown = false;
                    }
                    userDown = true;
                } else if (a.kind == 'R') {
                    userDown = false;
                }
                out.add(a);
            }
        }
        s.acts.clear();
        s.acts.addAll(out);
    }

    static void refreshBrushes(Song s) {
        LinkedHashMap<String, Boolean> names = new LinkedHashMap<String, Boolean>();
        for (Act a : s.acts) {
            if (a.kind == 'B') {
                names.put(a.a, Boolean.TRUE);
            }
        }
        StringBuilder b = new StringBuilder();
        for (String n : names.keySet()) {
            b.append(b.length() == 0 ? "" : ", ").append(n);
        }
        s.brushes = b.toString();
    }

    public void stopPlaying() {
        if (playing == null) {
            return;
        }
        if (penDownInPlayback) {
            feedPen(MouseEvent.MOUSE_RELEASED, lastX, lastY, 0, AlcConstants.PEN_CURSOR);
        }
        playing = null;
        armed = false;
        noStretch = false;
        playOwner = null;
        playOnEnd = null;
        clock.stop();
        changed();
    }

    /** An OSC message arrived (Resolume): start the song it belongs to */
    void osc(final String addr, final float v) {
        String low = addr.toLowerCase();
        boolean streaming = low.contains("tempo") || low.contains("bpm") || low.contains("position") || low.contains("time")
                || low.contains("audio") || low.contains("volume") || low.contains("opacity");
        if (learnOsc != null) {
            // the clip trigger, not the values Resolume streams all the time
            if (!streaming && (Float.isNaN(v) || v > 0)) {
                final Song s = learnOsc;
                learnOsc = null;
                javax.swing.SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        s.osc = addr;
                        try {
                            save(s, s.file);
                        } catch (Exception ex) {
                            System.err.println("Kinseam Songs: " + ex);
                        }
                        if (onLearned != null) {
                            onLearned.run();
                        }
                        changed();
                    }
                });
            }
            return;
        }
        if (startMode != START_OSC || (!Float.isNaN(v) && v <= 0)) {
            return;
        }
        javax.swing.SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                if (playing != null && armed && addr.equals(playing.osc)) {
                    begin();
                    changed();
                    return;
                }
                // a trigger for another song in the folder: play that one
                for (Song s : library()) {
                    if (s.osc.length() > 0 && addr.equals(s.osc)) {
                        int keep = startMode;
                        startMode = START_GO;
                        cue(s);
                        startMode = keep;
                        return;
                    }
                }
            }
        });
    }
    private volatile Song learnOsc;
    private Runnable onLearned;

    /** The next OSC message (e.g. starting a clip in Resolume) becomes this song's trigger */
    public void learnOsc(Song s, Runnable done) {
        learnOsc = s;
        onLearned = done;
        AlcOscSync.get().setEnabled(true);
    }

    private int lastX, lastY;

    private void tick() {
        if (playing == null) {
            clock.stop();
            return;
        }
        long now = AlcTime.ms();
        if (armed) {
            if (startMode == START_SOUND) {
                float lvl = AlcAudio.get().getRawLevel();
                if (lvl < 0.004f) {
                    if (quietSince == 0) {
                        quietSince = now;
                    }
                } else if (lvl > 0.02f && quietSince != 0 && now - quietSince > 400) {
                    begin();
                    changed();
                }
            }
            return;
        }
        // the song may run at another tempo than when it was recorded: follow it
        float rate = 1f;
        float bpmNow = AlcAudioClock.get().getBpm();
        if (stretch && !noStretch && playing.bpm > 40 && bpmNow > 40) {
            rate = bpmNow / playing.bpm;
            if (rate < 0.8f || rate > 1.25f) {
                rate = 1f;   // a different song, or half / double time: don't stretch
            }
        }
        long t = playOffset + (long) ((now - playStart) * rate);
        songT = t;
        List<Act> acts = playing.acts;
        applying = true;
        try {
            while (playIndex < acts.size() && acts.get(playIndex).t <= t) {
                apply(acts.get(playIndex++));
            }
        } finally {
            applying = false;
        }
        if (playIndex >= acts.size() && !penDownInPlayback) {
            boolean editing = noStretch;
            Object owner = playOwner;
            Runnable end = playOnEnd;
            stopPlaying();
            if (owner != null) {
                if (end != null) {
                    end.run();   // the Player's song: the Player decides what comes next
                }
            } else if (!editing && autoNext && onFinished != null) {
                onFinished.run();
            }
        }
    }
    private boolean stretch = true, autoNext = false;
    private Runnable onFinished;

    void setOnFinished(Runnable r) {
        onFinished = r;
    }

    private void apply(Act a) {
        AlcCanvas c = Alchemy.canvas;
        switch (a.kind) {
            case 'P':
            case 'D':
            case 'R': {
                if (userPenDown) {
                    break;   // the real pen has the canvas
                }
                int x, y;
                if (keepShape && playing.canvasW > 0 && playing.canvasH > 0) {
                    // fit the recorded canvas inside this one without stretching, centred
                    float k = Math.min(c.getWidth() / (float) playing.canvasW, c.getHeight() / (float) playing.canvasH);
                    float ox = (c.getWidth() - playing.canvasW * k) / 2, oy = (c.getHeight() - playing.canvasH * k) / 2;
                    x = Math.round(ox + a.x * playing.canvasW * k);
                    y = Math.round(oy + a.y * playing.canvasH * k);
                } else {
                    x = Math.round(a.x * c.getWidth());
                    y = Math.round(a.y * c.getHeight());
                }
                int type = AlcConstants.PEN_CURSOR;
                try {
                    type = Integer.parseInt(a.a.trim());
                } catch (Exception ignore) {
                }
                int id = a.kind == 'P' ? MouseEvent.MOUSE_PRESSED : a.kind == 'D' ? MouseEvent.MOUSE_DRAGGED : MouseEvent.MOUSE_RELEASED;
                if (a.kind == 'R' && !penDownInPlayback) {
                    break;   // this stroke was already ended
                }
                if (a.kind == 'P' && penDownInPlayback) {
                    feedPen(MouseEvent.MOUSE_RELEASED, lastX, lastY, 0, type);
                }
                if (a.kind == 'D' && !penDownInPlayback) {
                    feedPen(MouseEvent.MOUSE_PRESSED, x, y, a.p, type);
                }
                feedPen(id, x, y, a.p, type);
                break;
            }
            case 'B': {
                // Kinseam: a brush change waits for pen-up and for Hold
                final int i = indexOf(Alchemy.plugins.creates, a.a);
                if (i >= 0) {
                    AlcHold.brushChange("brush", new Runnable() {

                        public void run() {
                            if (i != Alchemy.plugins.currentCreate) {
                                quietly(new Runnable() {

                                    public void run() {
                                        Alchemy.toolBar.selectCreate(i);
                                    }
                                });
                            }
                        }
                    });
                }
                break;
            }
            case 'A': {
                int i = indexOf(Alchemy.plugins.affects, a.a);
                if (i >= 0) {
                    boolean on = a.p > 0.5f;
                    if (Alchemy.plugins.currentAffects[i] != on) {
                        Alchemy.toolBar.setAffect(i, on);
                    }
                }
                break;
            }
            case 'K':
                if (isBrushKey(a.a) && (AlcHold.held() || AlcHold.waiting())) {
                    // Kinseam: a brush's own value waits with the brush while Hold is on (or behind a brush change that waits)
                    final String spec = a.a;
                    int eq = spec.indexOf("=@") >= 0 ? spec.indexOf("=@") : spec.lastIndexOf('=');
                    AlcHold.brushChange("value " + (eq > 0 ? spec.substring(0, eq) : spec), new Runnable() {

                        public void run() {
                            quietly(new Runnable() {

                                public void run() {
                                    setControl(spec);
                                }
                            });
                        }
                    });
                } else {
                    setControl(a.a);
                }
                break;
            case 'C':
                c.setColor(new Color(rgb(a), true));
                Alchemy.toolBar.refreshColorButton();
                break;
            case 'G':
                c.setBackgroundColor(new Color(rgb(a)));
                break;
            case 'L':
                c.setAlpha(Math.round(a.p));
                break;
            case 'M':
                c.setBlend(Math.round(a.p));
                break;
            case 'W':
                c.setLineWidth(a.p);
                Alchemy.toolBar.refreshStroke();
                break;
            case 'S':
                c.setStyle(Math.round(a.p));
                Alchemy.toolBar.refreshStroke();
                break;
            case 'X':
                c.clear();
                break;
            case 'F':
                AlcLive.get().freeze();
                break;
            case CLIP: {
                Object[] q = parseClipAct(a.a);
                float fx = a.x, fy = a.y;
                int cw = c.getWidth(), ch = c.getHeight();
                float px, py;
                if (keepShape && playing.canvasW > 0 && playing.canvasH > 0) {
                    float k = Math.min(cw / (float) playing.canvasW, ch / (float) playing.canvasH);
                    px = (cw - playing.canvasW * k) / 2 + fx * playing.canvasW * k;
                    py = (ch - playing.canvasH * k) / 2 + fy * playing.canvasH * k;
                } else {
                    px = fx * cw;
                    py = fy * ch;
                }
                String name = (String) q[1];
                try {
                    feeding = true;   // not recorded again (an overdub keeps the song's own)
                    AlcClips.get().fire(name, px, py, Math.round(a.p), seeking ? AlcClips.INSTANT : (Integer) q[0]);
                } catch (Exception ex) {
                    if (missingClips.add(name)) {
                        System.err.println("Kinseam Songs: clip " + name + " is missing - skipped");
                        AlcMidiMap.toast(Alchemy.window.getContentPane(), "Song: clip \"" + name + "\" is missing - skipped");
                    }
                } finally {
                    feeding = false;
                }
                break;
            }
            case 'N':
                try {
                    if (seeking) {
                        AlcScenes.get().go(a.a, 0, 0, false);
                    } else {
                        AlcScenes.get().go(a.a, Math.round(a.x), Math.round(a.y), a.p > 0.5f);
                    }
                } catch (Exception ex) {
                    System.err.println("Kinseam Songs: scene " + a.a + ": " + ex.getMessage());
                }
                break;
            default:
        }
    }

    /** Kinseam MCP: a pen event from Claude, fed like a song's (with pressure) */
    void feedExternal(int id, int x, int y, float pressure, int penType) {
        external = true;
        try {
            feedPen(id, x, y, pressure, penType);
        } finally {
            external = false;
        }
    }

    /** True while a playing song's own pen is on the canvas (not Claude's strokes, not yours) */
    boolean isFeedingSong() {
        return feeding && !external;
    }
    private boolean external;

    private void feedPen(int id, int x, int y, float pressure, int type) {
        AlcCanvas c = Alchemy.canvas;
        int mods = id == MouseEvent.MOUSE_RELEASED ? 0 : InputEvent.BUTTON1_DOWN_MASK;
        MouseEvent e = new MouseEvent(c, id, AlcTime.ms(), mods, x, y, 1, false, MouseEvent.BUTTON1);
        feeding = true;
        feedPressure = pressure;
        feedPenType = type;
        try {
            c.dispatchEvent(e);
        } finally {
            feeding = false;
        }
        penDownInPlayback = id != MouseEvent.MOUSE_RELEASED;
        lastX = x;
        lastY = y;
    }

    private static int indexOf(AlcModule[] mods, String name) {
        name = AlcRenames.current(name);   // songs recorded before a brush was renamed
        for (int i = 0; i < mods.length; i++) {
            if (mods[i].getName().equals(name)) {
                return i;
            }
        }
        return -1;
    }

    /** "Module/K:Name=value" */
    /** run a change Songs makes later (after Hold) without recording it again */
    private void quietly(Runnable r) {
        boolean was = applying;
        applying = true;
        try {
            r.run();
        } finally {
            applying = was;
        }
    }

    /** is a song's control value one of a brush's own (its toolbar or its Reactions) */
    static boolean isBrushKey(String spec) {
        int slash = spec.indexOf('/');
        if (slash < 0 || Alchemy.plugins == null || Alchemy.plugins.creates == null) {
            return false;
        }
        String module = AlcRenames.current(spec.substring(0, slash));
        if (module.startsWith("Reactions ")) {
            return true;
        }
        for (AlcModule m : Alchemy.plugins.creates) {
            if (m.getName().equals(module)) {
                return true;
            }
        }
        return false;
    }

    static void setControl(String spec) {
        int eq = spec.indexOf("=@");   // a list kept by name (the name may hold '=')
        if (eq < 0) {
            eq = spec.lastIndexOf('=');
        }
        int slash = spec.indexOf('/');
        if (eq < 0 || slash < 0) {
            return;
        }
        String module = AlcRenames.current(spec.substring(0, slash));
        String rest = spec.substring(slash + 1, eq);
        String value = spec.substring(eq + 1);
        if (rest.length() < 2 || rest.charAt(1) != ':') {
            return;
        }
        char kind = rest.charAt(0);
        String name = rest.substring(2);
        if (module.equals(AlcGpuFx.MODULE)) {
            AlcGpuFx.songSet(kind, name, value);
            return;
        }
        for (AlcToolBarSubSection sec : AlcToolBarSubSection.all()) {
            if (sec.getModule() == null || !sec.getModule().getName().equals(module)) {
                continue;
            }
            for (Component comp : sec.getControls()) {
                String k = controlKey(module, comp);
                if (k == null || !k.equals(module + "/" + kind + ":" + name)) {
                    continue;
                }
                if (comp instanceof AlcSubComboBox) {
                    applyListValue(((AlcSubComboBox) comp).getComboBox(), value);
                    return;
                }
                try {
                    int v = Integer.parseInt(value.trim());
                    if (comp instanceof AlcSubSlider) {
                        if (((AlcSubSlider) comp).getValue() != v) {
                            ((AlcSubSlider) comp).setValue(v);
                        }
                    } else if (comp instanceof JToggleButton) {
                        JToggleButton b = (JToggleButton) comp;
                        if (b.isSelected() != (v == 1)) {
                            b.doClick(0);
                        }
                    } else if (comp instanceof AlcSubComboBox) {
                        JComboBox box = ((AlcSubComboBox) comp).getComboBox();
                        if (v >= 0 && v < box.getItemCount() && box.getSelectedIndex() != v) {
                            box.setSelectedIndex(v);
                        }
                    }
                } catch (NumberFormatException ignore) {
                }
                return;
            }
        }
    }

    /** The scenes a song recalls, in order of first use */
    public static String scenes(Song s) {
        LinkedHashMap<String, Boolean> names = new LinkedHashMap<String, Boolean>();
        for (Act a : s.acts) {
            if (a.kind == 'N') {
                names.put(a.a, Boolean.TRUE);
            }
        }
        StringBuilder b = new StringBuilder();
        for (String n : names.keySet()) {
            b.append(b.length() == 0 ? "" : ", ").append(n);
        }
        return b.toString();
    }

    /** Brushes (and scenes) a song uses that this Kinseam doesn't have */
    public static List<String> missing(Song s) {
        return missing(s, Alchemy.plugins.creates, Alchemy.plugins.affects);
    }

    static List<String> missing(Song s, AlcModule[] creates, AlcModule[] affects) {
        List<String> out = new ArrayList<String>();
        Map<String, Boolean> have = new LinkedHashMap<String, Boolean>();
        for (AlcModule m : creates) {
            have.put(m.getName(), Boolean.TRUE);
        }
        for (AlcModule m : affects) {
            have.put(m.getName(), Boolean.TRUE);
        }
        for (Act a : s.acts) {
            // (a song starts by writing down every affect, on or off: only one it turns on is needed)
            if ((a.kind == 'B' || (a.kind == 'A' && a.p > 0.5f)) && !have.containsKey(AlcRenames.current(a.a)) && !out.contains(a.a)) {
                out.add(a.a);
            }
            if (a.kind == 'N' && !AlcScenes.fileFor(a.a).isFile() && !out.contains("scene " + a.a)) {
                out.add("scene " + a.a);
            }
        }
        return out;
    }

    private boolean keepShape = prefs.getBoolean("keepShape", true);

    public boolean isKeepShape() {
        return keepShape;
    }

    public void setKeepShape(boolean on) {
        keepShape = on;
        prefs.putBoolean("keepShape", on);
    }

    public boolean isStretch() {
        return stretch;
    }

    public void setStretch(boolean on) {
        stretch = on;
    }

    public boolean isAutoNext() {
        return autoNext;
    }

    public void setAutoNext(boolean on) {
        autoNext = on;
    }
}
