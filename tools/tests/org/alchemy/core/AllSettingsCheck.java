package org.alchemy.core;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.ButtonGroup;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenuItem;
import javax.swing.JRadioButtonMenuItem;

/** one Settings window: sections down the side, rows made from the menu's own items, a search over all of them */
public class AllSettingsCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) {
        Map<String, JMenuItem> items = new LinkedHashMap<String, JMenuItem>();
        final JCheckBoxMenuItem keep = new JCheckBoxMenuItem("Keep Canvas Between Restarts");
        keep.setToolTipText("The canvas comes back next time you open Kinseam");
        items.put("File/Keep Canvas Between Restarts", keep);
        ButtonGroup g = new ButtonGroup();
        for (String s : new String[]{"Off", "Light", "Medium", "Strong"}) {
            JRadioButtonMenuItem r = new JRadioButtonMenuItem(s, s.equals("Light"));
            g.add(r);
            items.put("Draw/Steady Hand/" + s, r);
        }
        items.put("Settings/Keyboard Shortcuts...", new JMenuItem("Keyboard Shortcuts..."));
        items.put("Draw/Smoothing", new JCheckBoxMenuItem("Smoothing", true));

        List<AlcAllSettings.Row> rows = AlcAllSettings.rows(items);
        AlcAllSettings.Row steady = null, keepRow = null, keys = null;
        for (AlcAllSettings.Row r : rows) {
            if (r.label.equals("Steady Hand")) {
                steady = r;
            } else if (r.label.equals("Keep Canvas Between Restarts")) {
                keepRow = r;
            } else if (r.label.equals("Keyboard Shortcuts...")) {
                keys = r;
            }
        }
        need(steady != null && steady.kind == AlcAllSettings.Kind.CHOICE && steady.choices.size() == 4, "a group of choices is one drop-down row");
        need(steady != null && "Light".equals(steady.current()), "showing the one that is on: " + (steady == null ? null : steady.current()));
        need(steady != null && "Drawing".equals(steady.section), "Steady Hand is under Drawing");
        need(keepRow != null && keepRow.kind == AlcAllSettings.Kind.TOGGLE && "Canvas".equals(keepRow.section), "Keep Canvas is a tick box under Canvas");
        need(keys != null && keys.kind == AlcAllSettings.Kind.OPEN, "a window of its own is a button row");

        keepRow.toggle(true);
        need(keep.isSelected(), "ticking the row runs the menu item: the two never disagree");
        steady.choose("Strong");
        need(items.get("Draw/Steady Hand/Strong").isSelected(), "choosing in the drop-down picks the menu's choice");

        need(AlcAllSettings.filter(rows, "steady").size() == 1, "search: 'steady' finds Steady Hand");
        need(AlcAllSettings.filter(rows, "next time").size() == 1, "search reads the tooltips too: 'next time' finds Keep Canvas");
        need(AlcAllSettings.filter(rows, "medium").size() == 1, "and the choices: 'medium' finds Steady Hand");
        need(AlcAllSettings.filter(rows, "").size() == rows.size(), "no words: everything");
        need(AlcAllSettings.filter(rows, "zzzz").isEmpty(), "nothing matches: nothing");
        need(AlcAllSettings.SECTIONS.length >= 5, "sections down the side: " + java.util.Arrays.toString(AlcAllSettings.SECTIONS));

        if (fails > 0) {
            System.out.println(fails + " FAILED");
            System.exit(1);
        }
        System.out.println("SETTINGS WINDOW OK");
    }
}
