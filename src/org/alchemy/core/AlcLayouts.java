/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.prefs.Preferences;
import javax.swing.AbstractAction;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JSeparator;

/**
 * Kinseam: named layouts (View > Layouts, F5-F7). One click puts every panel where the layout says:
 * which side or window each sits in, which are open, the side widths and the floating windows' places.
 *
 * A layout is one line: "key=where:open[:extra][@x,y,w,h];...". Keys: dock (the brush list / Audio,
 * extra = its tab), brushpanel, lab (Brush Lab), each AlcPanelDialog key, leftW and rightW.
 * A panel the line does not name is closed and stays where it lives.
 */
final class AlcLayouts {

    static final String PERFORM = "Perform", BUILD = "Build Brushes", SETUP = "Set Up";
    static final String[] NAMES = {PERFORM, BUILD, SETUP};
    static Preferences prefs = Preferences.userRoot().node("org/alchemy/layouts");

    private AlcLayouts() {
    }

    static String defaultOf(String name) {
        if (BUILD.equals(name)) {
            return "dock=left:open:brushes;brushpanel=right:open;lab=window:open";
        }
        if (SETUP.equals(name)) {
            return "dock=left:open:audio;brushpanel=right:closed;spout=right:open;layers=right:open;effects=right:open;lab=window:closed";
        }
        return "dock=left:open:brushes;brushpanel=right:closed;scenes=right:open;lab=window:closed";
    }

    static String get(String name) {
        return prefs.get(name, defaultOf(name));
    }

    static void save(String name, String layout) {
        prefs.put(name, layout);
        AlcWindowMemory.flushSoon();
    }

    static void reset() {
        for (String n : NAMES) {
            prefs.remove(n);
        }
        AlcWindowMemory.flushSoon();
    }

    // ---------------------------------------------------------------- the line

    static Map<String, String> parse(String s) {
        Map<String, String> m = new LinkedHashMap<String, String>();
        if (s == null) {
            return m;
        }
        for (String part : s.split(";")) {
            int eq = part.indexOf('=');
            if (eq > 0 && eq < part.length() - 1) {
                m.put(part.substring(0, eq).trim(), part.substring(eq + 1).trim());
            }
        }
        return m;
    }

    static String format(Map<String, String> m) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, String> e : m.entrySet()) {
            if (b.length() > 0) {
                b.append(';');
            }
            b.append(e.getKey()).append('=').append(e.getValue());
        }
        return b.toString();
    }

    private static String[] fields(String v) {
        if (v == null) {
            return new String[0];
        }
        int at = v.indexOf('@');
        return (at >= 0 ? v.substring(0, at) : v).split(":");
    }

    static String whereOf(String v) {
        String[] f = fields(v);
        return f.length > 0 ? f[0] : AlcPanelDialog.WINDOW;
    }

    static boolean isOpen(String v) {
        String[] f = fields(v);
        return f.length > 1 && "open".equals(f[1]);
    }

    static String extraOf(String v) {
        String[] f = fields(v);
        return f.length > 2 ? f[2] : null;
    }

    /** a floating window's place, or null */
    static Rectangle boundsOf(String v) {
        int at = v == null ? -1 : v.indexOf('@');
        if (at < 0) {
            return null;
        }
        String[] n = v.substring(at + 1).split(",");
        try {
            return new Rectangle(Integer.parseInt(n[0].trim()), Integer.parseInt(n[1].trim()),
                    Integer.parseInt(n[2].trim()), Integer.parseInt(n[3].trim()));
        } catch (Exception e) {
            return null;
        }
    }

    private static String entry(String where, boolean open, String extra, Rectangle at) {
        String v = where + ":" + (open ? "open" : "closed") + (extra == null ? "" : ":" + extra);
        return at == null ? v : v + "@" + at.x + "," + at.y + "," + at.width + "," + at.height;
    }

    // ---------------------------------------------------------------- now / apply

    private static AlcToolBar toolBar() {
        return Alchemy.toolBar instanceof AlcToolBar ? (AlcToolBar) Alchemy.toolBar : null;
    }

    /** how things are now, as a layout line */
    static String capture() {
        Map<String, String> m = new LinkedHashMap<String, String>();
        AlcToolBar tb = toolBar();
        if (tb != null) {
            AlcAudioDock d = tb.audioDock();
            m.put("dock", entry(d.isInside() ? AlcPanelDialog.LEFT : AlcPanelDialog.WINDOW, d.isOpen(), d.tab(),
                    !d.isInside() && d.isOpen() ? d.getBounds() : null));
            AlcBrushPanel bp = tb.brushPanel();
            m.put("brushpanel", entry(bp.isInside() ? AlcPanelDialog.RIGHT : AlcPanelDialog.WINDOW, bp.isOpen(), null,
                    !bp.isInside() && bp.isOpen() ? bp.getBounds() : null));
        }
        for (String[] p : AlcPanelDialog.PANELS) {
            AlcPanelDialog d = AlcPanelDialog.get(p[0]);
            boolean open = d != null && d.isPresent();
            String where = AlcPanelDialog.where(p[0]);
            m.put(p[0], entry(where, open, null, open && !d.isDocked() ? d.getBounds() : null));
        }
        AlcBrushLabWindow lab = AlcBrushLabWindow.shown();
        m.put("lab", entry(AlcPanelDialog.WINDOW, lab != null, null, lab != null ? lab.getBounds() : null));
        if (AlcWindow.leftBay != null) {
            m.put("leftW", String.valueOf(AlcWindow.leftBay.bayWidth()));
            m.put("rightW", String.valueOf(AlcWindow.rightBay.bayWidth()));
        }
        return format(m);
    }

    /** put everything where the named layout says */
    static void apply(String name) {
        applyLine(get(name));
        System.out.println("Kinseam: layout " + name);
        AlcNote.say("Layout: " + name);
    }

    static void applyLine(String line) {
        Map<String, String> m = parse(line);
        AlcToolBar tb = toolBar();
        // 1. close what the layout does not have open, so the sides are free
        for (String[] p : AlcPanelDialog.PANELS) {
            AlcPanelDialog d = AlcPanelDialog.get(p[0]);
            if (d != null && d.isPresent() && !isOpen(m.get(p[0]))) {
                d.setVisible(false);
            }
        }
        if (tb != null) {
            if (!isOpen(m.get("dock")) && tb.audioDock().isOpen()) {
                tb.audioDock().close();
            }
            if (!isOpen(m.get("brushpanel")) && tb.brushPanel().isOpen()) {
                tb.brushPanel().close();
            }
        }
        AlcBrushLabWindow lab = AlcBrushLabWindow.shown();
        if (lab != null && !isOpen(m.get("lab"))) {
            lab.setVisible(false);
        }
        // 2. where things live, and the side widths
        for (String[] p : AlcPanelDialog.PANELS) {
            if (m.containsKey(p[0])) {
                AlcPanelDialog.setWhere(p[0], whereOf(m.get(p[0])));
            }
        }
        if (tb != null) {
            if (m.containsKey("dock")) {
                tb.setPanelInside(true, AlcPanelDialog.LEFT.equals(whereOf(m.get("dock"))));
            }
            if (m.containsKey("brushpanel")) {
                tb.setPanelInside(false, AlcPanelDialog.RIGHT.equals(whereOf(m.get("brushpanel"))));
            }
        }
        width(AlcWindow.leftBay, m.get("leftW"));
        width(AlcWindow.rightBay, m.get("rightW"));
        // 3. open, in order (the last tab opened on a side is in front)
        if (tb != null) {
            if (isOpen(m.get("dock"))) {
                String tab = extraOf(m.get("dock"));
                tb.audioDock().openTab(AlcAudioDock.AUDIO.equals(tab) ? AlcAudioDock.AUDIO : AlcAudioDock.BRUSHES);
                place(tb.audioDock(), m.get("dock"));
            }
            if (isOpen(m.get("brushpanel"))) {
                tb.brushPanel().open();
                place(tb.brushPanel(), m.get("brushpanel"));
            }
        }
        for (Map.Entry<String, String> e : m.entrySet()) {
            if (AlcPanelDialog.get(e.getKey()) != null || isPanel(e.getKey())) {
                if (isOpen(e.getValue())) {
                    AlcPanelDialog d = AlcPanelDialog.get(e.getKey());
                    if (d == null || !d.isPresent()) {
                        open(e.getKey());
                    }
                    place(AlcPanelDialog.get(e.getKey()), e.getValue());
                }
            }
        }
        if (isOpen(m.get("lab"))) {
            if (AlcBrushLabWindow.shown() == null) {
                AlcBrushLabWindow.open();
            }
            place(AlcBrushLabWindow.shown(), m.get("lab"));
        }
        AlcMenuBar.sidePanelsChanged();
    }

    private static boolean isPanel(String key) {
        for (String[] p : AlcPanelDialog.PANELS) {
            if (p[0].equals(key)) {
                return true;
            }
        }
        return false;
    }

    private static void width(AlcSideBay bay, String w) {
        if (bay == null || w == null) {
            return;
        }
        try {
            bay.setBayWidth(Integer.parseInt(w));
        } catch (NumberFormatException e) {
        }
    }

    /** a floating window to its saved place, if that is still on a screen */
    private static void place(java.awt.Window w, String v) {
        Rectangle r = boundsOf(v);
        if (w == null || r == null || !w.isVisible() || !AlcWindowMemory.onScreen(r.x, r.y)) {
            return;
        }
        if (w instanceof java.awt.Dialog && !((java.awt.Dialog) w).isResizable()) {
            w.setLocation(r.x, r.y);
        } else {
            w.setBounds(r);
        }
    }

    /** open a panel by its usual way in */
    private static void open(String key) {
        AlcToolBar tb = toolBar();
        if ("scenes".equals(key)) {
            AlcScenesWindow.open();
        } else if ("echoes".equals(key)) {
            AlcEchoesWindow.open();
        } else if ("puppets".equals(key)) {
            AlcPuppetWindow.open();
        } else if ("palette".equals(key)) {
            AlcPaletteWindow.open();
        } else if ("clips".equals(key)) {
            AlcClipsWindow.open();
        } else if ("songs".equals(key)) {
            AlcSongsPanel s = AlcSongsPanel.get();
            if (!s.isPresent()) {
                s.toggle();
            }
        } else if ("player".equals(key)) {
            AlcPlayerWindow.open();
        } else if ("spout".equals(key) && tb != null) {
            tb.openSpoutOptions();
        } else if ("layers".equals(key) && tb != null) {
            tb.openLayers();
        } else if ("effects".equals(key)) {
            if (!AlcGpuFx.isPanelVisible()) {
                AlcGpuFx.togglePanel(Alchemy.window);
            }
        }
    }

    // ---------------------------------------------------------------- the menu

    /** View > Layouts: the three layouts (F5-F7), Save Current as, Reset Layouts */
    static JMenu menu() {
        AlcMenu menu = new AlcMenu("Layouts");
        menu.setToolTipText("Put every panel where a layout says: Perform, Build Brushes or Set Up");
        int[] keys = {KeyEvent.VK_F5, KeyEvent.VK_F6, KeyEvent.VK_F7};
        String[] tips = {
            "For the show: the brush list on the left, Scenes on the right, nothing floating",
            "Making brushes: the brush list on the left, the Brushes panel on the right, Brush Lab open",
            "Before the show: Audio on the left; Spout, Visual Performance and Effects on the right"};
        for (int i = 0; i < NAMES.length; i++) {
            final String name = NAMES[i];
            AbstractAction a = new AbstractAction(name) {

                public void actionPerformed(ActionEvent e) {
                    apply(name);
                }
            };
            AlcMenuItem item = new AlcMenuItem(a);
            int key = Alchemy.shortcuts.setShortcut(item, keys[i], "Layout: " + name, a);
            item.setup(name, key);
            item.setToolTipText(tips[i]);
            menu.add(item);
        }
        menu.add(new JSeparator());
        AlcMenu saveAs = new AlcMenu("Save Current as");
        saveAs.setToolTipText("Make a layout what you have now: where each panel is, which are open, the side widths");
        for (final String name : NAMES) {
            JMenuItem item = new AlcMenuItem(new AbstractAction(name) {

                public void actionPerformed(ActionEvent e) {
                    save(name, capture());
                    AlcNote.say("Saved what you have now as the " + name + " layout");
                }
            });
            item.setText(name);
            saveAs.add(item);
        }
        menu.add(saveAs);
        JMenuItem reset = new AlcMenuItem(new AbstractAction("Reset Layouts") {

            public void actionPerformed(ActionEvent e) {
                reset();
                AlcNote.say("The three layouts are back to how Kinseam ships them");
            }
        });
        reset.setText("Reset Layouts");
        reset.setToolTipText("Put Perform, Build Brushes and Set Up back to how Kinseam ships them");
        menu.add(reset);
        return menu;
    }
}
