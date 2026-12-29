/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Component;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.prefs.Preferences;
import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JWindow;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * MIDI learn for every control in Kinseam's sub-toolbar: right-click any
 * brush slider, toggle or button, choose Learn MIDI and move a knob, fader or
 * pad. Knobs and faders set sliders; pads and buttons flip toggles and press
 * buttons. Mappings are remembered, and work even while another brush is
 * selected. Presets can be learned to pads too (see {@link AlcPresets}).
 */
public final class AlcMidiMap {

    private static final AlcMidiMap INSTANCE = new AlcMidiMap();

    public static AlcMidiMap get() {
        return INSTANCE;
    }

    private final Preferences prefs = Preferences.userRoot().node("org/alchemy/midimap");
    /** key -> control id */
    private final Map<String, Integer> bindings = new ConcurrentHashMap<String, Integer>();
    /** key -> live components */
    private final Map<String, List<Component>> components = new ConcurrentHashMap<String, List<Component>>();
    private final int[] lastValue = new int[AlcMidi.CC + 128];
    /** Kinseam: where a mapping listens - channel (0 = any) and controller ("" = any) */
    private final Preferences sourcePrefs = Preferences.userRoot().node("org/alchemy/midimap-source");
    private final Map<String, Object[]> sources = new ConcurrentHashMap<String, Object[]>();

    /** {channel (0 any), controller ("" any)} for a mapping */
    public Object[] getSource(String key) {
        Object[] s = sources.get(key);
        return s == null ? new Object[]{0, ""} : s;
    }

    /** Every mapping: key -> control id */
    boolean has(String key) {
        return bindings.containsKey(key);
    }

    public Map<String, Integer> allBindings() {
        return new java.util.TreeMap<String, Integer>(bindings);
    }

    /** Kinseam MCP: every live control by key */
    Map<String, List<Component>> components() {
        return components;
    }

    /** The controls Kinseam knows right now (brush controls appear once a brush has been used) */
    public java.util.Set<String> knownControls() {
        return new java.util.TreeSet<String>(components.keySet());
    }

    /** Map a control to a knob / pad, only from one channel and controller if given */
    public void bind(String key, int id, int channel, String device) {
        String dev = device == null ? "" : device;
        // free the knob from anything else it drove - on the same controller and channel
        for (Map.Entry<String, Integer> en : bindings.entrySet()) {
            if (en.getValue() == id && !en.getKey().equals(key)) {
                Object[] o = getSource(en.getKey());
                int och = (Integer) o[0];
                String odev = (String) o[1];
                boolean overlap = (och <= 0 || channel <= 0 || och == channel)
                        && (odev.length() == 0 || dev.length() == 0 || odev.equals(dev));
                if (overlap) {
                    unbind(en.getKey());
                    refreshTips(en.getKey());
                }
            }
        }
        bindings.put(key, id);
        prefs.putInt(key, id);
        setSource(key, channel, dev);
        refreshTips(key);
        AlcMidi.get().use();
    }

    private void setSource(String key, int channel, String device) {
        if (channel <= 0 && (device == null || device.length() == 0)) {
            sources.remove(key);
            sourcePrefs.remove(key);
        } else {
            sources.put(key, new Object[]{channel, device == null ? "" : device});
            sourcePrefs.put(key, channel + "|" + (device == null ? "" : device));
        }
    }

    private boolean matches(String key, int channel, String device) {
        Object[] s = sources.get(key);
        if (s == null) {
            return true;
        }
        int ch = (Integer) s[0];
        String dev = (String) s[1];
        return (ch <= 0 || ch == channel) && (dev.length() == 0 || dev.equals(device));
    }

    private AlcMidiMap() {
        AlcRenames.migrate();   // mappings of renamed brushes move to the new name first
        try {
            for (String k : prefs.keys()) {
                int id = prefs.getInt(k, -1);
                if (id >= 0) {
                    bindings.put(k, id);
                }
            }
        } catch (Exception ex) {
        }
        try {
            for (String k : sourcePrefs.keys()) {
                String v = sourcePrefs.get(k, "");
                int bar = v.indexOf('|');
                if (bar > 0) {
                    sources.put(k, new Object[]{Integer.parseInt(v.substring(0, bar)), v.substring(bar + 1)});
                }
            }
        } catch (Exception ex) {
        }
        AlcMidi.get().addListener(new AlcMidi.Listener() {

            public void control(final int id, final int value) {
                final int ch = AlcMidi.get().lastChannel();
                final String dev = AlcMidi.get().lastDevice();
                SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        handle(id, value, ch, dev);
                    }
                });
            }
        });
        if (!bindings.isEmpty()) {
            AlcMidi.get().use();
        }
    }

    /** Key of a control: "Module/Control" */
    static String key(String module, Component c) {
        String name = name(c);
        return name == null ? null : module + "/" + name;
    }

    /** Client property: the name a control is mapped under when its label differs by platform */
    static final String NAME_PROPERTY = "kinseam.midiName";

    static String name(Component c) {
        if (c instanceof javax.swing.JComponent && ((javax.swing.JComponent) c).getClientProperty(NAME_PROPERTY) != null) {
            return ((javax.swing.JComponent) c).getClientProperty(NAME_PROPERTY).toString();
        }
        if (c instanceof AlcSubSlider) {
            return ((AlcSubSlider) c).getTitle();
        }
        if (c instanceof AbstractButton) {
            String t = ((AbstractButton) c).getText();
            return t == null || t.length() == 0 ? null : t;
        }
        return null;
    }

    /** Kinseam: the key a brush control was registered under, or null */
    String keyOf(Component original) {
        for (java.util.Map.Entry<String, List<Component>> e : components.entrySet()) {
            if (e.getValue().contains(original)) {
                return e.getKey();
            }
        }
        return null;
    }

    /** Kinseam: right-click on a stand-in (the Audio panel's copy) learns MIDI for the brush's own control */
    void menuFor(final Component standIn, Component original) {
        final String key = keyOf(original);
        if (key == null) {
            return;
        }
        MouseAdapter right = new MouseAdapter() {

            @Override
            public void mousePressed(MouseEvent e) {
                if (e.isPopupTrigger() || SwingUtilities.isRightMouseButton(e)) {
                    showMenu(key, standIn, e);
                }
            }
        };
        standIn.addMouseListener(right);
        if (standIn instanceof java.awt.Container) {
            for (Component child : ((java.awt.Container) standIn).getComponents()) {
                child.addMouseListener(right);
            }
        }
        if (standIn instanceof javax.swing.JComponent) {
            javax.swing.JComponent j = (javax.swing.JComponent) standIn;
            Integer id = bindings.get(key);
            String base = j.getToolTipText() == null ? "" : j.getToolTipText();
            String midi = id == null ? "right-click to learn MIDI" : "MIDI " + AlcMidi.describe(id);
            j.setToolTipText(base.length() == 0 ? midi : base + "  (" + midi + ")");
        }
    }

    /** Called for every control added to a sub-toolbar section. */
    void register(String module, final Component c) {
        final String key = key(module, c);
        if (key == null) {
            return;
        }
        List<Component> l = components.get(key);
        if (l == null) {
            l = new CopyOnWriteArrayList<Component>();
            components.put(key, l);
        }
        l.add(c);
        MouseAdapter right = new MouseAdapter() {

            @Override
            public void mousePressed(MouseEvent e) {
                if (e.isPopupTrigger() || SwingUtilities.isRightMouseButton(e)) {
                    showMenu(key, c, e);
                }
            }
        };
        c.addMouseListener(right);
        if (c instanceof java.awt.Container) {
            for (Component child : ((java.awt.Container) c).getComponents()) {
                child.addMouseListener(right);
            }
        }
        tip(key, c);
    }

    private void tip(String key, Component c) {
        if (c instanceof javax.swing.JComponent) {
            javax.swing.JComponent j = (javax.swing.JComponent) c;
            String base = (String) j.getClientProperty("alchemy.baseTip");
            if (base == null) {
                base = j.getToolTipText() == null ? "" : j.getToolTipText();
                j.putClientProperty("alchemy.baseTip", base);
            }
            Integer id = bindings.get(key);
            String midi = id == null ? "right-click to learn MIDI" : "MIDI " + AlcMidi.describe(id);
            AlcModulation.Binding mb = AlcModulation.get().get(key);
            if (mb != null) {
                midi += "; moved by " + mb.source + " - the gold tick is your setting";
            }
            j.setToolTipText(base.length() == 0 ? midi : base + "  (" + midi + ")");
            if (c instanceof AlcSubSlider) {
                for (Component child : ((java.awt.Container) c).getComponents()) {
                    if (child instanceof javax.swing.JComponent) {
                        ((javax.swing.JComponent) child).setToolTipText(j.getToolTipText());
                    }
                }
            }
        }
    }

    void showMenu(final String key, final Component c, MouseEvent e) {
        JPopupMenu menu = new JPopupMenu();
        Integer id = bindings.get(key);
        JMenuItem learn = new JMenuItem(id == null ? "Learn MIDI..." : "Learn MIDI again... (now " + AlcMidi.describe(id) + ")");
        learn.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent ev) {
                learn(key, c);
            }
        });
        menu.add(learn);
        if (id != null) {
            JMenuItem forget = new JMenuItem("Forget MIDI");
            forget.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent ev) {
                    unbind(key);
                    refreshTips(key);
                    toast(c, "MIDI removed");
                }
            });
            menu.add(forget);
        }
        // Kinseam modulation: sliders can be moved by the music
        if (hasSlider(key)) {
            menu.addSeparator();
            final AlcModulation.Binding mb = AlcModulation.get().get(key);
            JMenuItem mod = new JMenuItem(mb == null ? "Modulate..." : "Modulate... (now " + mb.source + ")");
            mod.setToolTipText("Let the music move this slider around your setting");
            mod.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent ev) {
                    AlcSettingsWindow.modulate(key).open();
                }
            });
            menu.add(mod);
            if (mb != null) {
                JMenuItem stop = new JMenuItem("Stop modulating");
                stop.addActionListener(new ActionListener() {

                    public void actionPerformed(ActionEvent ev) {
                        AlcModulation.get().remove(key);
                        refreshTips(key);
                        toast(c, "Modulation off");
                    }
                });
                menu.add(stop);
            }
        }
        menu.show(e.getComponent(), e.getX(), e.getY());
    }

    /** Kinseam modulation: is there a slider under this key? */
    boolean hasSlider(String key) {
        List<Component> l = components.get(key);
        if (l != null) {
            for (Component c : l) {
                if (c instanceof AlcSubSlider) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Wait for the next knob / fader / pad and bind it to the key. */
    public void learn(final String key, final Component near) {
        AlcMidi.get().learnNext(new AlcMidi.Listener() {

            public void control(final int id, int value) {
                // learned from this controller and channel: only they drive it
                final int ch = AlcMidi.get().lastChannel();
                final String dev = AlcMidi.get().lastDevice();
                SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        bind(key, id, ch, dev);
                        refreshTips(key);
                        toast(near, key.substring(key.indexOf('/') + 1) + " = MIDI " + AlcMidi.describe(id));
                    }
                });
            }
        });
        toast(near, "Move a knob or press a pad...  (" + AlcMidi.get().getStatus() + ")");
    }

    public void bind(String key, int id) {
        // one control drives one thing: free the knob from anything it did before
        for (Map.Entry<String, Integer> en : bindings.entrySet()) {
            if (en.getValue() == id && !en.getKey().equals(key)) {
                unbind(en.getKey());
                refreshTips(en.getKey());
            }
        }
        bindings.put(key, id);
        prefs.putInt(key, id);
        AlcMidi.get().use();
    }

    /** Kinseam: give a pad's mapping to another key (same knob, channel and controller); nothing if it had none */
    public void move(String from, String to) {
        Integer id = bindings.get(from);
        if (id == null || from.equals(to)) {
            return;
        }
        Object[] src = getSource(from);
        unbind(from);
        refreshTips(from);
        bind(to, id, (Integer) src[0], (String) src[1]);
    }

    public void unbind(String key) {
        bindings.remove(key);
        prefs.remove(key);
        sources.remove(key);
        sourcePrefs.remove(key);
    }

    /** Kinseam sets: read the mappings again after a set was opened */
    void reload() {
        java.util.Set<String> touched = new java.util.HashSet<String>(bindings.keySet());
        bindings.clear();
        sources.clear();
        try {
            for (String k : prefs.keys()) {
                int id = prefs.getInt(k, -1);
                if (id >= 0) {
                    bindings.put(k, id);
                    touched.add(k);
                }
            }
            for (String k : sourcePrefs.keys()) {
                String v = sourcePrefs.get(k, "");
                int bar = v.indexOf('|');
                if (bar > 0) {
                    sources.put(k, new Object[]{Integer.parseInt(v.substring(0, bar)), v.substring(bar + 1)});
                }
            }
        } catch (Exception ex) {
            System.err.println("Kinseam MIDI map: " + ex.getMessage());
        }
        for (String k : touched) {
            refreshTips(k);
        }
        if (!bindings.isEmpty()) {
            AlcMidi.get().use();
        }
    }

    public Integer getBinding(String key) {
        return bindings.get(key);
    }

    void refreshTips(String key) {
        List<Component> l = components.get(key);
        if (l != null) {
            for (Component c : l) {
                tip(key, c);
            }
        }
    }

    // ------------------------------------------------------- MIDI in

    /** What came in (package: the checks press pads with it) */
    void handle(int id, int value, int channel, String device) {
        int prev = lastValue[id];
        lastValue[id] = value;
        for (Map.Entry<String, Integer> en : bindings.entrySet()) {
            if (en.getValue() != id) {
                continue;
            }
            String key = en.getKey();
            if (!matches(key, channel, device)) {
                continue;
            }
            if (key.equals(AlcShowLog.MIDI_KEY)) {
                if (value > 0 && prev == 0 || id < AlcMidi.CC && value > 0) {
                    AlcShowLog.markSoon();
                }
                continue;
            }
            if (key.equals(AlcShowList.NEXT_KEY) || key.equals(AlcShowList.BACK_KEY)) {
                if (value > 0 && prev == 0 || id < AlcMidi.CC && value > 0) {
                    if (key.equals(AlcShowList.NEXT_KEY)) {
                        AlcShowList.nextSoon();
                    } else {
                        AlcShowList.backSoon();
                    }
                }
                continue;
            }
            if (id < AlcMidi.CC ? value > 0 : value > 0 && prev == 0 && !components.containsKey(key)) {
                AlcShowLog.note("MIDI: " + AlcMidiPanel.pretty(key));   // the pads; a knob would fill the log
            }
            if (key.startsWith(AlcScenes.DROP_PREFIX)) {
                if (value > 0 && prev == 0 || id < AlcMidi.CC && value > 0) {
                    // press again to disarm
                    String n = key.substring(AlcScenes.DROP_PREFIX.length());
                    AlcAudioSections s = AlcAudioSections.get();
                    s.arm(n.equals(s.getArmed()) ? null : n);
                }
                continue;
            }
            if (key.startsWith(AlcScenes.MIDI_PREFIX)) {
                if (value > 0 && prev == 0 || id < AlcMidi.CC && value > 0) {
                    AlcScenes.goFromMidi(key.substring(AlcScenes.MIDI_PREFIX.length()));
                }
                continue;
            }
            if (key.equals(AlcReplayUi.MIDI_KEY)) {
                if (value > 0 && prev == 0 || id < AlcMidi.CC && value > 0) {
                    AlcReplayUi.fromMidi();
                }
                continue;
            }
            if (key.startsWith(AlcClips.MIDI_PREFIX) || key.equals(AlcClips.RECORD_KEY)) {
                if (value > 0 && prev == 0 || id < AlcMidi.CC && value > 0) {
                    if (key.equals(AlcClips.RECORD_KEY)) {
                        AlcClips.recordFromMidi();
                    } else {
                        AlcClips.fromMidi(key.substring(AlcClips.MIDI_PREFIX.length()));
                    }
                }
                continue;
            }
            if (key.startsWith(AlcBrushList.BRUSH_PREFIX)) {
                if (value > 0 && prev == 0 || id < AlcMidi.CC && value > 0) {
                    AlcBrushList.brushFromKey(key.substring(AlcBrushList.BRUSH_PREFIX.length()));
                }
                continue;
            }
            if (key.startsWith(AlcBrushList.VARIATION_PREFIX)) {
                if (value > 0 && prev == 0 || id < AlcMidi.CC && value > 0) {
                    AlcBrushList.variationFromKey(key.substring(AlcBrushList.VARIATION_PREFIX.length()));
                }
                continue;
            }
            if (key.startsWith(AlcPresets.MIDI_PREFIX)) {
                if (value > 0 && prev == 0 || id < AlcMidi.CC && value > 0) {
                    AlcPresets.loadFromKey(key.substring(AlcPresets.MIDI_PREFIX.length()));
                }
                continue;
            }
            List<Component> l = components.get(key);
            if (l == null) {
                continue;
            }
            for (Component c : l) {
                apply(c, id, value, prev);
            }
        }
    }

    private static void apply(Component c, int id, int value, int prev) {
        boolean isCC = id >= AlcMidi.CC;
        if (c instanceof AlcSubSlider) {
            AlcSubSlider s = (AlcSubSlider) c;
            if (!isCC && value == 0) {
                return;   // pad released
            }
            int v = isCC ? Math.round(s.getMin() + (s.getMax() - s.getMin()) * (value / 127f))
                    : Math.round(s.getMin() + (s.getMax() - s.getMin()) * (value / 127f));
            if (isCC && s.getClientProperty(AlcMidiPickup.PROPERTY) != null) {
                int now = AlcModulation.get().homeValue(INSTANCE.keyOf(s), s);
                if (!AlcMidiPickup.takes(s, id, v, now)) {
                    AlcFlash.show(AlcFlash.sliderText(s.getTitle(), now) + (v < now ? "  (turn up to take it)" : "  (turn down to take it)"));
                    return;
                }
            }
            if (v != s.getValue()) {
                s.setValue(v);
                AlcFlash.show(AlcFlash.sliderText(s.getTitle(), v));   // the knob answers at once
            }
        } else if (c instanceof javax.swing.JToggleButton) {
            javax.swing.JToggleButton b = (javax.swing.JToggleButton) c;
            if (isCC) {
                // a knob / fader: upper half on, lower half off; a CC button: press flips
                boolean want = value >= 64;
                if (prev == 0 && value == 127 || prev == 127 && value == 0) {
                    if (value == 127) {
                        b.doClick(0);
                    }
                } else if (b.isSelected() != want) {
                    b.doClick(0);
                }
            } else if (value > 0) {
                b.doClick(0);
            }
            AlcFlash.show(AlcFlash.toggleText(controlName(b), b.isSelected()));
        } else if (c instanceof AbstractButton) {
            if (value > 0 && (prev == 0 || !isCC)) {
                ((AbstractButton) c).doClick(0);
                AlcFlash.show(AlcFlash.keyText(controlName((AbstractButton) c)));
            }
        }
    }

    /** a button's name in words: its text, else the first part of its tooltip */
    private static String controlName(AbstractButton b) {
        String t = b.getText();
        if (t == null || t.trim().length() == 0) {
            t = b.getToolTipText() == null ? "" : b.getToolTipText().replaceAll("<[^>]*>", "");
            int cut = t.indexOf(" - ");
            if (cut < 0) {
                cut = t.indexOf(": ");
            }
            if (cut > 0) {
                t = t.substring(0, cut);
            }
            if (t.length() > 40) {
                t = t.substring(0, 40);
            }
        }
        return t.trim();
    }

    // ------------------------------------------------------- feedback

    private static JWindow lastToast;

    /** A small note that appears under a control for a moment. */
    static void toast(Component near, String text) {
        // Kinseam: a note for the whole window goes inside it (under the window it could be off-screen)
        if (Alchemy.window != null && near == Alchemy.window.getContentPane()) {
            AlcNote.say(text);
            return;
        }
        if (near == null || !near.isShowing()) {
            return;
        }
        if (lastToast != null) {
            lastToast.dispose();
        }
        final JWindow w = new JWindow(SwingUtilities.getWindowAncestor(near));
        lastToast = w;
        JLabel l = new JLabel(text);
        l.setFont(AlcConstants.FONT_SMALL);
        l.setOpaque(true);
        l.setBackground(AlcTheme.CELADON ? AlcTheme.WELL : new java.awt.Color(255, 255, 225));
        l.setForeground(AlcTheme.text());
        l.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(AlcTheme.CELADON ? AlcTheme.GOLD : java.awt.Color.GRAY),
                BorderFactory.createEmptyBorder(3, 6, 3, 6)));
        w.getContentPane().add(l);
        w.pack();
        Point p = near.getLocationOnScreen();
        w.setLocation(p.x, p.y + near.getHeight() + 2);
        w.setVisible(true);
        Timer t = new Timer(2500, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                w.dispose();
            }
        });
        t.setRepeats(false);
        t.start();
    }

    /** All keys bound (for listing). */
    List<String> boundKeys() {
        return new ArrayList<String>(bindings.keySet());
    }
}
