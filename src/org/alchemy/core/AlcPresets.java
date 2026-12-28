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
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.prefs.Preferences;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPopupMenu;
import javax.swing.JToggleButton;

/**
 * Brush presets for Kinseam (toolbar > Presets): save the sliders and
 * toggles of the current brush - and any affects that are on - under a name,
 * recall them from the menu or from a MIDI pad.
 */
public final class AlcPresets {

    static final String MIDI_PREFIX = "preset:";
    private static final Preferences ROOT = Preferences.userRoot().node("org/alchemy/presets");

    private AlcPresets() {
    }

    /** Modules whose controls are showing: the current brush, then the active affects. */
    static List<AlcModule> activeModules() {
        List<AlcModule> out = new ArrayList<AlcModule>();
        AlcPlugins p = Alchemy.plugins;
        if (p == null) {
            return out;
        }
        if (p.creates != null && p.currentCreate < p.creates.length) {
            out.add(p.creates[p.currentCreate]);
        }
        if (p.affects != null && p.currentAffects != null) {
            for (int i = 0; i < p.affects.length; i++) {
                if (p.currentAffects[i]) {
                    out.add(p.affects[i]);
                }
            }
        }
        return out;
    }

    static {
        AlcRenames.migrate();
    }

    static String safe(String s) {
        String t = s.replace('/', '-').trim();
        return t.length() > 70 ? t.substring(0, 70) : t;
    }

    // ---------------------------------------------------------- Kinseam: for the brush list

    private static final List<Runnable> LISTENERS = new java.util.concurrent.CopyOnWriteArrayList<Runnable>();
    /** the preset last loaded or saved, by brush */
    private static final java.util.Map<String, String> LAST = new java.util.concurrent.ConcurrentHashMap<String, String>();

    /** told when a preset is saved, loaded, renamed or deleted */
    static void addListener(Runnable r) {
        LISTENERS.add(r);
    }

    private static void changed() {
        for (Runnable r : LISTENERS) {
            r.run();
        }
    }

    /** the preset of this brush last loaded or saved, or null */
    static String lastLoaded(AlcModule m) {
        return m == null ? null : LAST.get(m.getName());
    }

    /** a list's saved item in a preset (lists are kept by their saved name, e.g. "Recipe"), or null */
    static String listValue(AlcModule m, String name, String list) {
        try {
            if (!ROOT.node(safe(m.getName())).nodeExists(safe(name))) {
                return null;
            }
            return ROOT.node(safe(m.getName())).node(safe(name)).get("c:" + list, null);
        } catch (Exception ex) {
            return null;
        }
    }

    /** give a preset a new name, keeping its settings and MIDI pad; false if the name is taken or empty */
    static boolean rename(AlcModule m, String from, String to) {
        to = to == null ? "" : to.trim();
        if (to.length() == 0 || safe(to).equals(safe(from))) {
            return false;
        }
        try {
            Preferences brush = ROOT.node(safe(m.getName()));
            if (!brush.nodeExists(safe(from)) || brush.nodeExists(safe(to))) {
                return false;
            }
            Preferences a = brush.node(safe(from)), b = brush.node(safe(to));
            for (String k : a.keys()) {
                b.put(k, a.get(k, ""));
            }
            b.flush();
            Integer pad = AlcMidiMap.get().getBinding(MIDI_PREFIX + safe(m.getName()) + "/" + safe(from));
            a.removeNode();
            brush.flush();
            AlcMidiMap.get().unbind(MIDI_PREFIX + safe(m.getName()) + "/" + safe(from));
            if (pad != null) {
                AlcMidiMap.get().bind(MIDI_PREFIX + safe(m.getName()) + "/" + safe(to), pad);
            }
            if (safe(from).equals(LAST.get(m.getName()))) {
                LAST.put(m.getName(), safe(to));
            }
            AlcShowList.get().renamed(AlcShowList.presetKey(m, from), AlcShowList.presetKey(m, to));
        } catch (Exception ex) {
            return false;
        }
        changed();
        return true;
    }

    /** A preset's saved slider and toggle values by control name (sliders as whole numbers, toggles "true"/"false"); empty if there's no such preset */
    static java.util.Map<String, String> values(AlcModule m, String preset) {
        return values(m.getName(), preset);
    }

    static java.util.Map<String, String> values(String module, String preset) {
        java.util.Map<String, String> out = new java.util.LinkedHashMap<String, String>();
        try {
            Preferences brush = ROOT.node(safe(module));
            if (!brush.nodeExists(safe(preset))) {
                return out;
            }
            Preferences node = brush.node(safe(preset));
            for (String k : node.keys()) {
                if (k.startsWith("s:") || k.startsWith("t:")) {
                    out.put(k.substring(2), node.get(k, ""));
                }
            }
        } catch (Exception ex) {
            // no preferences: no values
        }
        return out;
    }

    static String[] names(AlcModule m) {
        try {
            String[] n = ROOT.node(safe(m.getName())).childrenNames();
            Arrays.sort(n, String.CASE_INSENSITIVE_ORDER);
            return n;
        } catch (Exception ex) {
            return new String[0];
        }
    }

    /**
     * Kinseam: keep the brush's music wires (Modulation) in a preset - a marker, then one
     * "w:slider" = "source|depth|smooth" per wired slider.
     */
    static void saveWires(String brush, List<String> sliders, Preferences node) {
        node.putBoolean("wires", true);
        for (String n : sliders) {
            AlcModulation.Binding b = AlcModulation.get().get(brush + "/" + n);
            if (b != null) {
                node.put("w:" + n, b.source + "|" + b.depth + "|" + b.smooth);
            }
        }
    }

    /**
     * Put back the wires a preset kept: exactly those on the brush's listed sliders. A preset
     * saved before presets kept wires (no marker) leaves the wires as they are.
     */
    static void loadWires(String brush, List<String> sliders, Preferences node) {
        if (!node.getBoolean("wires", false)) {
            return;
        }
        AlcModulation mod = AlcModulation.get();
        for (String n : sliders) {
            String key = brush + "/" + n;
            String v = node.get("w:" + n, null);
            String[] p = v == null ? null : v.split("\\|");
            if (p != null && p.length == 3) {
                try {
                    mod.set(key, p[0], Integer.parseInt(p[1].trim()), Integer.parseInt(p[2].trim()));
                    continue;
                } catch (IllegalArgumentException ex) {
                    // an unknown source or a bad number: no wire
                }
            }
            if (mod.get(key) != null) {
                mod.remove(key);
            }
        }
    }

    /** The names of a section's sliders (as MIDI and Modulation know them) */
    private static List<String> sliderNames(AlcToolBarSubSection sec) {
        List<String> out = new ArrayList<String>();
        for (Component c : sec.getControls()) {
            String n = c instanceof AlcSubSlider ? AlcMidiMap.name(c) : null;
            if (n != null) {
                out.add(n);
            }
        }
        return out;
    }

    static void save(AlcModule m, String name) {
        AlcToolBarSubSection sec = AlcToolBarSubSection.forModule(m);
        if (sec == null) {
            return;
        }
        Preferences node = ROOT.node(safe(m.getName())).node(safe(name));
        try {
            node.clear();
        } catch (Exception ex) {
        }
        for (Component c : sec.getControls()) {
            if (c instanceof AlcSubComboBox) {
                // lists are kept by the item's name, so new items can't shift them
                AlcSubComboBox box = (AlcSubComboBox) c;
                node.put("c:" + box.getTitle(), String.valueOf(box.getComboBox().getSelectedItem()));
                continue;
            }
            if (c instanceof AlcSubSwatch) {
                if (!((AlcSubSwatch) c).isUsed()) {
                    continue;
                }
                node.put("w:" + ((AlcSubSwatch) c).getTitle(), AlcGraph.hex(((AlcSubSwatch) c).getColour()));
                continue;
            }
            String n = AlcMidiMap.name(c);
            if (n == null) {
                continue;
            }
            if (c instanceof AlcSubSlider) {
                // Kinseam: a modulated slider keeps its home, not where the music had pushed it
                node.putInt("s:" + n, AlcModulation.get().homeValue(m.getName() + "/" + n, (AlcSubSlider) c));
            } else if (c instanceof JToggleButton) {
                node.putBoolean("t:" + n, ((JToggleButton) c).isSelected());
            }
        }
        saveWires(m.getName(), sliderNames(sec), node);
        try {
            node.flush();
        } catch (Exception ex) {
        }
        LAST.put(m.getName(), safe(name));
        changed();
    }

    static void load(AlcModule m, String name) {
        AlcToolBarSubSection sec = AlcToolBarSubSection.forModule(m);
        if (sec == null) {
            return;
        }
        Preferences node = ROOT.node(safe(m.getName())).node(safe(name));
        LAST.put(m.getName(), safe(name));
        // the wires first: a wire taken off puts its slider home, then the preset's value goes on
        // top; a wire put on takes the preset's value as its home on the next frame
        loadWires(m.getName(), sliderNames(sec), node);
        for (Component c : sec.getControls()) {
            if (c instanceof AlcSubComboBox) {
                String v = node.get("c:" + ((AlcSubComboBox) c).getTitle(), null);
                if (v != null) {
                    AlcSongs.applyListValue(((AlcSubComboBox) c).getComboBox(), "@" + v);
                }
                continue;
            }
            if (c instanceof AlcSubSwatch) {
                String v = node.get("w:" + ((AlcSubSwatch) c).getTitle(), "");
                if (v.matches("#[0-9a-fA-F]{6}") && ((AlcSubSwatch) c).isUsed()) {
                    ((AlcSubSwatch) c).pick(java.awt.Color.decode(v));
                }
                continue;
            }
            String n = AlcMidiMap.name(c);
            if (n == null) {
                continue;
            }
            if (c instanceof AlcSubSlider) {
                int v = node.getInt("s:" + n, Integer.MIN_VALUE);
                if (v != Integer.MIN_VALUE) {
                    ((AlcSubSlider) c).setValue(v);
                }
            } else if (c instanceof JToggleButton) {
                JToggleButton b = (JToggleButton) c;
                String k = "t:" + n;
                if (node.get(k, null) != null && b.isSelected() != node.getBoolean(k, false)) {
                    b.doClick(0);
                }
            }
        }
        changed();
    }

    static void delete(AlcModule m, String name) {
        try {
            ROOT.node(safe(m.getName())).node(safe(name)).removeNode();
        } catch (Exception ex) {
        }
        AlcMidiMap.get().unbind(MIDI_PREFIX + safe(m.getName()) + "/" + safe(name));
        if (safe(name).equals(LAST.get(m.getName()))) {
            LAST.remove(m.getName());
        }
        changed();
    }

    /** MIDI pad: "Module/Preset" - switches to that brush if needed, then loads. */
    static void loadFromKey(String key) {
        int slash = key.indexOf('/');
        if (slash < 0) {
            return;
        }
        String module = key.substring(0, slash), name = key.substring(slash + 1);
        AlcPlugins p = Alchemy.plugins;
        if (p.creates != null) {
            for (int i = 0; i < p.creates.length; i++) {
                if (safe(p.creates[i].getName()).equals(module)) {
                    if (p.currentCreate != i) {
                        if (Alchemy.toolBar instanceof AlcToolBar) {
                            ((AlcToolBar) Alchemy.toolBar).selectCreate(i);
                        }
                    }
                    load(p.creates[i], name);
                    return;
                }
            }
        }
        if (p.affects != null) {
            for (int i = 0; i < p.affects.length; i++) {
                if (safe(p.affects[i].getName()).equals(module)) {
                    load(p.affects[i], name);
                    return;
                }
            }
        }
    }

    // ---------------------------------------------------------- menu

    static void showMenu(final Component near) {
        JPopupMenu menu = new JPopupMenu();
        List<AlcModule> mods = activeModules();
        if (mods.isEmpty()) {
            menu.add(new JMenuItem("(no brush selected)"));
        }
        for (final AlcModule m : mods) {
            JMenuItem header = new JMenuItem(m.getName());
            header.setEnabled(false);
            menu.add(header);
            for (final String n : names(m)) {
                JMenu sub = new JMenu("   " + n + midiNote(m, n));
                JMenuItem load = new JMenuItem("Load");
                load.addActionListener(new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        load(m, n);
                    }
                });
                sub.add(load);
                JMenuItem update = new JMenuItem("Save current settings here");
                update.addActionListener(new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        save(m, n);
                    }
                });
                sub.add(update);
                JMenuItem pad = new JMenuItem("Learn MIDI pad...");
                pad.addActionListener(new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        AlcMidiMap.get().learn(MIDI_PREFIX + safe(m.getName()) + "/" + safe(n), near);
                    }
                });
                sub.add(pad);
                JMenuItem del = new JMenuItem("Delete");
                del.addActionListener(new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        delete(m, n);
                    }
                });
                sub.add(del);
                menu.add(sub);
            }
            JMenuItem saveNew = new JMenuItem("   Save " + m.getName() + " settings as...");
            saveNew.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    String name = JOptionPane.showInputDialog(Alchemy.window,
                            "Name for this " + m.getName() + " preset:", "Save preset", JOptionPane.PLAIN_MESSAGE);
                    if (name != null && name.trim().length() > 0) {
                        save(m, name.trim());
                    }
                }
            });
            menu.add(saveNew);
            menu.addSeparator();
        }
        menu.show(near, 0, near.getHeight());
    }

    private static String midiNote(AlcModule m, String n) {
        Integer id = AlcMidiMap.get().getBinding(MIDI_PREFIX + safe(m.getName()) + "/" + safe(n));
        return id == null ? "" : "   (MIDI " + AlcMidi.describe(id) + ")";
    }
}
