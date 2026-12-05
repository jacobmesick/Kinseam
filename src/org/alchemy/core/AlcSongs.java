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
            return System.currentTimeMillis() - recStart;
        }
        if (playing != null && !armed) {
            return System.currentTimeMillis() - playStart;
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
        recStart = System.currentTimeMillis();
        snapshot();
        changed();
    }

    /** Stop recording; returns the song (not saved yet) or null */
    public Song stopRecording() {
        Song s = recording;
        recording = null;
        if (s != null) {
            s.length = System.currentTimeMillis() - recStart;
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
        if (recording == null || applying) {
            return;
        }
        recording.acts.add(new Act(System.currentTimeMillis() - recStart, kind, a, x, y, p));
    }

    /** At the start: everything needed to begin from the same place */
    private void snapshot() {
        AlcCanvas c = Alchemy.canvas;
        background(c.getBackgroundColor());
        add('C', Integer.toHexString(c.getColor().getRGB()), 0, 0, 0);
        add('L', null, 0, 0, c.getAlpha());
        add('W', null, 0, 0, c.getLineWidth());
        add('S', null, 0, 0, c.getStyle());
        for (int i = 0; i < Alchemy.plugins.affects.length; i++) {
            add('A', Alchemy.plugins.affects[i].getName(), 0, 0, Alchemy.plugins.currentAffects[i] ? 1 : 0);
            if (Alchemy.plugins.currentAffects[i]) {
                controls(Alchemy.plugins.affects[i]);
            }
        }
        brush(Alchemy.plugins.creates[Alchemy.plugins.currentCreate]);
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
            String v = valueOf(comp);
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

    private static String valueOf(Component c) {
        if (c instanceof AlcSubSlider) {
            return String.valueOf(((AlcSubSlider) c).getValue());
        }
        if (c instanceof JToggleButton) {
            return ((JToggleButton) c).isSelected() ? "1" : "0";
        }
        if (c instanceof AlcSubComboBox) {
            return String.valueOf(((AlcSubComboBox) c).getSelectedIndex());
        }
        return null;
    }

    // hooks: the canvas, toolbar and controls report what happens

    void pen(MouseEvent e, char kind) {
        if (recording == null || applying || feeding) {
            return;
        }
        AlcCanvas c = Alchemy.canvas;
        float w = Math.max(1, c.getWidth()), h = Math.max(1, c.getHeight());
        java.awt.geom.Point2D.Float p = c.getPenLocation();
        float x = p != null ? p.x : e.getX(), y = p != null ? p.y : e.getY();
        // pressure and pen type ride along (type in the text field)
        add(kind, String.valueOf(c.getPenType()), x / w, y / h, c.getPenPressure());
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
        String k = controlKey(module, c), v = valueOf(c);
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

    /** Start now, whatever the start mode (the Go button / pad) */
    public void go() {
        if (playing != null && armed) {
            begin();
            changed();
        }
    }

    private void begin() {
        armed = false;
        playStart = System.currentTimeMillis();
        playIndex = 0;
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
        long now = System.currentTimeMillis();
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
        if (stretch && playing.bpm > 40 && bpmNow > 40) {
            rate = bpmNow / playing.bpm;
            if (rate < 0.8f || rate > 1.25f) {
                rate = 1f;   // a different song, or half / double time: don't stretch
            }
        }
        long t = (long) ((now - playStart) * rate);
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
            Song done = playing;
            stopPlaying();
            if (autoNext && onFinished != null) {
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
                if (a.kind == 'D' && !penDownInPlayback) {
                    feedPen(MouseEvent.MOUSE_PRESSED, x, y, a.p, type);
                }
                feedPen(id, x, y, a.p, type);
                break;
            }
            case 'B': {
                int i = indexOf(Alchemy.plugins.creates, a.a);
                if (i >= 0 && i != Alchemy.plugins.currentCreate) {
                    Alchemy.toolBar.selectCreate(i);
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
                setControl(a.a);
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
            default:
        }
    }

    private void feedPen(int id, int x, int y, float pressure, int type) {
        AlcCanvas c = Alchemy.canvas;
        int mods = id == MouseEvent.MOUSE_RELEASED ? 0 : InputEvent.BUTTON1_DOWN_MASK;
        MouseEvent e = new MouseEvent(c, id, System.currentTimeMillis(), mods, x, y, 1, false, MouseEvent.BUTTON1);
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
        for (int i = 0; i < mods.length; i++) {
            if (mods[i].getName().equals(name)) {
                return i;
            }
        }
        return -1;
    }

    /** "Module/K:Name=value" */
    static void setControl(String spec) {
        int eq = spec.lastIndexOf('=');
        int slash = spec.indexOf('/');
        if (eq < 0 || slash < 0) {
            return;
        }
        String module = spec.substring(0, slash);
        String rest = spec.substring(slash + 1, eq);
        String value = spec.substring(eq + 1);
        if (rest.length() < 2 || rest.charAt(1) != ':') {
            return;
        }
        char kind = rest.charAt(0);
        String name = rest.substring(2);
        for (AlcToolBarSubSection sec : AlcToolBarSubSection.all()) {
            if (sec.getModule() == null || !sec.getModule().getName().equals(module)) {
                continue;
            }
            for (Component comp : sec.getControls()) {
                String k = controlKey(module, comp);
                if (k == null || !k.equals(module + "/" + kind + ":" + name)) {
                    continue;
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

    /** Brushes a song uses that this Kinseam doesn't have */
    public static List<String> missing(Song s) {
        List<String> out = new ArrayList<String>();
        Map<String, Boolean> have = new LinkedHashMap<String, Boolean>();
        for (AlcModule m : Alchemy.plugins.creates) {
            have.put(m.getName(), Boolean.TRUE);
        }
        for (AlcModule m : Alchemy.plugins.affects) {
            have.put(m.getName(), Boolean.TRUE);
        }
        for (Act a : s.acts) {
            if ((a.kind == 'B' || a.kind == 'A') && !have.containsKey(a.a) && !out.contains(a.a)) {
                out.add(a.a);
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
