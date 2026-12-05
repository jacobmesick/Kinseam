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
        AlcMidi.get().addListener(new AlcMidi.Listener() {

            public void control(final int id, final int value) {
                SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        handle(id, value);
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

    static String name(Component c) {
        if (c instanceof AlcSubSlider) {
            return ((AlcSubSlider) c).getTitle();
        }
        if (c instanceof AbstractButton) {
            String t = ((AbstractButton) c).getText();
            return t == null || t.length() == 0 ? null : t;
        }
        return null;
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

    private void showMenu(final String key, final Component c, MouseEvent e) {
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
        menu.show(e.getComponent(), e.getX(), e.getY());
    }

    /** Wait for the next knob / fader / pad and bind it to the key. */
    public void learn(final String key, final Component near) {
        AlcMidi.get().learnNext(new AlcMidi.Listener() {

            public void control(final int id, int value) {
                SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        bind(key, id);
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

    public void unbind(String key) {
        bindings.remove(key);
        prefs.remove(key);
    }

    public Integer getBinding(String key) {
        return bindings.get(key);
    }

    private void refreshTips(String key) {
        List<Component> l = components.get(key);
        if (l != null) {
            for (Component c : l) {
                tip(key, c);
            }
        }
    }

    // ------------------------------------------------------- MIDI in

    private void handle(int id, int value) {
        int prev = lastValue[id];
        lastValue[id] = value;
        for (Map.Entry<String, Integer> en : bindings.entrySet()) {
            if (en.getValue() != id) {
                continue;
            }
            String key = en.getKey();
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
            if (v != s.getValue()) {
                s.setValue(v);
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
        } else if (c instanceof AbstractButton) {
            if (value > 0 && (prev == 0 || !isCC)) {
                ((AbstractButton) c).doClick(0);
            }
        }
    }

    // ------------------------------------------------------- feedback

    private static JWindow lastToast;

    /** A small note that appears under a control for a moment. */
    static void toast(Component near, String text) {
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
