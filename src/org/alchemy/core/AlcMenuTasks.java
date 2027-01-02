/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Component;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;

/**
 * Kinseam: the menus by task - File, Edit, Draw, Brushes, Audio, Output, Show, View, Settings, Open In,
 * Help - instead of Alchemy's grab-bag Session and Settings menus. The items themselves are the ones
 * the menu bar built (same actions, shortcuts, Stage Lock and reasons); this only moves them. Every
 * old path still works (scripts, MIDI and the tests say "Session/Scenes..."), through ALIASES.
 */
final class AlcMenuTasks {

    /** the new menus in order, each a list of old paths ("-" a separator line) */
    static final String[][] PLAN = {
        {"File", "File/New", "Session/Open Canvas...", "Session/Open Living SVG...", "Session/Save Canvas (editable strokes)...", "Session/Keep Canvas Between Restarts", "-",
            "Session/Save Page", "Session/Save Page & Clear", "-", "Session/Open Set...", "Session/Save Set...", "-",
            "File/Export...", "File/Add to Wallpaper Engine...", "File/Page Setup...", "File/Print...", "-", "File/Stage Lock", "File/Exit"},
        {"Edit", "Edit/Undo", "Edit/Redo", "Edit/History...", "-", "Edit/Copy", "-", "Edit/Flip Horizontal", "Edit/Flip Vertical"},
        {"Draw", "Settings/Steady Hand", "Settings/Pen Input", "Settings/Smoothing", "Settings/Line Smoothing", "-", "View/Stroke Outline", "Settings/Canvas Fluid", "-",
            "View/Canvas Size", "View/Load Background Image...", "View/Unload Background Image", "View/Background Image: Only on My Screen"},
        {"Brushes", "Session/Brush Lab...", "Session/Echo Brushes...", "Session/Gesture Clips...", "-", "View/Colour Palette...",
            "View/Brush Puck", "View/Colour Puck"},
        {"Audio", "Session/Player...", "-", "Settings/MIDI Controls..."},
        {"Output", "View/Fullscreen", "View/Transparent Fullscreen", "Settings/Spout Options...", "Settings/Syphon Options...", "-",
            "Session/Replay Buffer", "Session/Save Replay", "Session/Save Replay As...", "Session/Render Video...", "-",
            "Session/Auto Record", "Session/Record Interval", "Session/Auto Clear Canvas"},
        {"Show", "Session/Show List", "Session/Next on the Show List", "Session/Previous on the Show List", "-", "Session/Scenes...", "Session/Restart Session", "-", "Session/Show Log", "Session/Mark This", "Session/Open the Show's Folder", "-", "Session/Load Session PDF...", "Session/Next Page", "Session/Previous Page",
            "Session/Unload Session PDF", "Session/Link to Current Session"},
        {"View", "View/Keep Toolbars Open", "View/Brush List and Audio Inside the Window", "View/Brushes Panel Inside the Window", "-",
            "View/Panels", "View/Layouts", "View/Bring Windows Back", "-", "Settings/Interface Size", "Settings/Theme"},
        {"Settings", "Settings/Keyboard Shortcuts...", "Settings/Options..."},
        {"Open In"},
        {"Help"},
    };

    /** old path -> new path, for every item or submenu that moved */
    static final Map<String, String> ALIASES = new LinkedHashMap<String, String>();
    private static boolean arranged;

    private AlcMenuTasks() {
    }

    static boolean isArranged() {
        return arranged;
    }

    /** move the menu bar's items into the task menus (once, after the bar is built) */
    static void arrange(JMenuBar bar) {
        // the old menus and their direct items by path
        List<JMenu> old = new ArrayList<JMenu>();
        Map<String, Component> byPath = new LinkedHashMap<String, Component>();
        int firstMenu = -1;
        for (int i = 0; i < bar.getComponentCount(); i++) {
            Component c = bar.getComponent(i);
            if (c instanceof JMenu) {
                if (firstMenu < 0) {
                    firstMenu = i;
                }
                JMenu m = (JMenu) c;
                old.add(m);
                for (Component k : m.getMenuComponents()) {
                    if (k instanceof JMenuItem && ((JMenuItem) k).getText() != null) {
                        byPath.put(m.getText() + "/" + plain(((JMenuItem) k).getText()), k);
                    }
                }
            }
        }
        // only when the plan fits this menu bar (another language, or a build without these items: leave it)
        int named = 0, found = 0;
        for (String[] menu : PLAN) {
            for (int i = 1; i < menu.length; i++) {
                if (!"-".equals(menu[i])) {
                    named++;
                    found += byPath.containsKey(menu[i]) ? 1 : 0;
                }
            }
        }
        if (firstMenu < 0 || found < named * 0.7) {
            System.out.println("Kinseam: menus left as they were (" + found + " of " + named + " found)");
            return;
        }
        Map<String, JMenu> oldByName = new LinkedHashMap<String, JMenu>();
        for (JMenu m : old) {
            oldByName.put(m.getText(), m);
            bar.remove(m);
        }
        java.util.Set<Component> placed = new java.util.HashSet<Component>();
        List<JMenu> menus = new ArrayList<JMenu>();
        for (String[] plan : PLAN) {
            String name = plan[0];
            JMenu keep = oldByName.get(name);
            JMenu m;
            if (plan.length == 1 && keep != null) {
                m = keep;   // Open In and Help stay as they are
                for (Component k : m.getMenuComponents()) {
                    placed.add(k);
                }
            } else {
                m = new AlcMenu(name);
                boolean lineDue = false;
                for (int i = 1; i < plan.length; i++) {
                    if ("-".equals(plan[i])) {
                        lineDue = m.getMenuComponentCount() > 0;
                        continue;
                    }
                    Component c = byPath.get(plan[i]);
                    if (c == null) {
                        continue;   // not in this build (Spout on Windows, Syphon on the Mac)
                    }
                    if (lineDue) {
                        m.addSeparator();
                        lineDue = false;
                    }
                    detach(c);
                    m.add(c);
                    placed.add(c);
                    String now = name + "/" + ((JMenuItem) c).getText();
                    if (!now.equals(plan[i])) {
                        ALIASES.put(plan[i], now);
                    }
                }
            }
            menus.add(m);
        }
        // anything the plan didn't name: its old menu if that still exists, else Show (nothing is ever lost)
        for (Map.Entry<String, Component> e : byPath.entrySet()) {
            Component c = e.getValue();
            if (placed.contains(c)) {
                continue;
            }
            String from = e.getKey().substring(0, e.getKey().indexOf('/'));
            JMenu to = null;
            for (JMenu m : menus) {
                if (m.getText().equals(from)) {
                    to = m;
                }
            }
            if (to == null) {
                for (JMenu m : menus) {
                    if (m.getText().equals("Show")) {
                        to = m;
                    }
                }
            }
            detach(c);
            if (to.getMenuComponentCount() > 0 && !(to.getMenuComponent(to.getMenuComponentCount() - 1) instanceof JPopupMenu.Separator)) {
                to.addSeparator();
            }
            to.add(c);
            String now = to.getText() + "/" + ((JMenuItem) c).getText();
            if (!now.equals(e.getKey())) {
                ALIASES.put(e.getKey(), now);
            }
        }
        for (String was : new String[]{"Session/Puppets...", "Show/Puppets..."}) {   // its name in .57
            ALIASES.put(was, "Show/Puppet Layers...");
        }
        for (int i = 0; i < menus.size(); i++) {
            bar.add(menus.get(i), firstMenu + i);
        }
        arranged = true;
        bar.revalidate();
    }

    /** a label without the shortcut hint some carry ("Undo   (Ctrl+Z)" -> "Undo") */
    static String plain(String text) {
        return text.replaceAll("\\s{2,}\\(.*$", "");
    }

    private static void detach(Component c) {
        if (c.getParent() != null) {
            c.getParent().remove(c);
        }
    }

    /** an old path rewritten to where it lives now ("Session/Record Interval/1 sec" -> "Output/Record Interval/1 sec"), or the path */
    static String resolve(String path) {
        String p = path.trim();
        String best = null;
        for (String from : ALIASES.keySet()) {
            if ((p.equalsIgnoreCase(from) || p.toLowerCase().startsWith(from.toLowerCase() + "/")) && (best == null || from.length() > best.length())) {
                best = from;
            }
        }
        return best == null ? p : ALIASES.get(best) + p.substring(best.length());
    }

    /** the manual's "Session > Scenes..." in the new words (for docs and notes) */
    static String newWords(String oldPath) {
        return resolve(oldPath).replace("/", " > ");
    }
}
