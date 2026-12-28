package org.alchemy.core;

import java.util.ArrayList;
import java.util.List;

/** The Show Log notes what changed in a show, once each, and nothing while all is well. */
public class ShowLogCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static AlcShowWatch.Now now(float level, float bpm, String source, String brush) {
        AlcShowWatch.Now n = new AlcShowWatch.Now();
        n.listening = true;
        n.level = level;
        n.bpm = bpm;
        n.source = source;
        n.brush = brush;
        n.picture = "Spout";
        n.pictureAge = 30;
        return n;
    }

    static long t = 1000;

    /** the same state for some seconds: all that was noted */
    static List<String> run(AlcShowWatch w, AlcShowWatch.Now n, int seconds) {
        List<String> l = new ArrayList<String>();
        for (int i = 0; i < seconds; i++, t += 1000) {
            l.addAll(w.look(n, t));
        }
        return l;
    }

    static boolean one(List<String> l, String part) {
        return l.size() == 1 && l.get(0).contains(part);
    }

    /** a pad marks once a press, however long it is held; a knob's button too */
    static void pads() throws Exception {
        final int[] marks = {0};
        AlcShowLog.markAction = new Runnable() {
            public void run() {
                marks[0]++;
            }
        };
        AlcMidiMap m = AlcMidiMap.get();
        Integer was = m.getBinding(AlcShowLog.MIDI_KEY);
        int[][] ids = {{36, 100, 0}, {AlcMidi.CC + 20, 127, 90, 0}};
        for (int[] id : ids) {
            marks[0] = 0;
            m.bind(AlcShowLog.MIDI_KEY, id[0]);
            for (int i = 1; i < id.length; i++) {
                m.handle(id[0], id[i], 0, null);
            }
            javax.swing.SwingUtilities.invokeAndWait(new Runnable() {
                public void run() {
                }
            });
            need(marks[0] == 1, (id[0] < AlcMidi.CC ? "a pad" : "a button that sends CC") + " marks once a press: " + marks[0]);
        }
        if (was == null) {
            m.unbind(AlcShowLog.MIDI_KEY);
        } else {
            m.bind(AlcShowLog.MIDI_KEY, was);
        }
        need(AlcMidiPanel.pretty(AlcShowLog.MIDI_KEY).startsWith("Mark this"), "the MIDI panel names it");
    }

    public static void main(String[] a) throws Exception {
        AlcShowWatch w = new AlcShowWatch();
        List<String> l = run(w, now(0.2f, 125, "OSC", "Tide Lines"), 1);
        need(l.size() == 4, "the start says how things stand: " + l);
        l = run(w, now(0.2f, 125, "OSC", "Tide Lines"), 600);
        need(l.isEmpty(), "ten good minutes: nothing to say " + l);

        l = run(w, now(0, 125, "OSC", "Tide Lines"), 2);
        need(l.isEmpty(), "a gap of two seconds is music");
        run(w, now(0.2f, 125, "OSC", "Tide Lines"), 2);
        l = run(w, now(0, 125, "OSC", "Tide Lines"), 30);
        need(one(l, "Sound went silent"), "silence is noted once: " + l);
        l = run(w, now(0.2f, 125, "OSC", "Tide Lines"), 5);
        need(one(l, "Sound is back after 30 s"), "and how long it was: " + l);
        AlcShowWatch.Now off = now(0, 125, "OSC", "Tide Lines");
        off.listening = false;
        l = run(w, off, 5);
        need(one(l, "stopped listening"), "a sound input that stops isn't a quiet track: " + l);
        l = run(w, now(0.2f, 125, "OSC", "Tide Lines"), 5);
        need(one(l, "listening again"), "and starts again: " + l);

        l = run(w, now(0.2f, 126, "OSC", "Tide Lines"), 5);
        need(l.isEmpty(), "a tempo that wanders by one is no news " + l);
        l = run(w, now(0.2f, 174, "OSC", "Tide Lines"), 5);
        need(one(l, "Tempo 125 to 174"), "a jump is: " + l);
        l = run(w, now(0.2f, 172, "the music", "Tide Lines"), 5);
        need(one(l, "Tempo now from the music"), "OSC lost: " + l);
        List<String> creep = new ArrayList<String>();
        for (int b = 172; b >= 120; b--) {
            creep.addAll(run(w, now(0.2f, b, "the music", "Tide Lines"), 1));
        }
        need(creep.size() >= 5 && creep.size() < 15, "a slow slide is noted now and then: " + creep.size());
        run(w, now(0.2f, 120, "the music", "Tide Lines"), 1);

        AlcShowWatch.Now stuck = now(0.2f, 120, "the music", "Tide Lines");
        stuck.pictureAge = 9000;
        l = run(w, stuck, 10);
        need(one(l, "No new picture has gone to Spout"), "a frozen picture is noted once: " + l);
        l = run(w, now(0.2f, 120, "the music", "Tide Lines"), 5);
        need(one(l, "Pictures go to Spout again"), "and when it runs again: " + l);
        AlcShowWatch.Now none = now(0.2f, 120, "the music", "Tide Lines");
        none.picture = "";
        l = run(w, none, 5);
        need(one(l, "Picture out: off"), "Spout switched off: " + l);

        none.canvas = "1920x1080";
        none.modifiers = "";
        none.effects = "off";
        l = run(w, none, 5);
        need(l.size() == 1 && l.get(0).contains("Canvas 1920x1080"), "the canvas's size, once; nothing on is no news: " + l);
        List<String> drag = new ArrayList<String>();
        for (int i = 0; i < 10; i++) {
            none.canvas = (1900 - i * 20) + "x1080";
            drag.addAll(run(w, none, 1));
        }
        drag.addAll(run(w, none, 3));
        need(one(drag, "Canvas 1920x1080 to 1720x1080"), "a side panel dragged wider is one line, when it rests: " + drag);
        none.modifiers = "Mirror";
        l = run(w, none, 5);
        need(one(l, "Modifiers on: Mirror"), "Mirror on: " + l);
        none.modifiers = "";
        l = run(w, none, 5);
        need(one(l, "Modifiers on: none (was Mirror)"), "and off: " + l);
        none.effects = "Glow 40";
        l = run(w, none, 5);
        need(one(l, "Effects: Glow 40"), "Glow on: " + l);
        none.brush = "Folded Nib";
        l = run(w, none, 5);
        need(one(l, "Brush: Folded Nib"), "a new brush: " + l);
        none.level = Float.NaN;
        none.bpm = Float.NaN;
        none.brush = null;
        l = run(w, none, 5);
        need(l.size() <= 1, "nonsense in doesn't fill the log: " + l);
        pads();
        System.out.println(fails == 0 ? "SHOW LOG OK" : "SHOW LOG FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
