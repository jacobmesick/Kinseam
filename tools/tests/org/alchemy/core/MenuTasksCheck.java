package org.alchemy.core;

import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;

/** the menus by task: items move with their actions, old paths still resolve, nothing is lost */
public class MenuTasksCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static JMenu menu(String name, String... items) {
        JMenu m = new JMenu(name);
        for (String i : items) {
            if (i.startsWith(">")) {
                JMenu sub = new JMenu(i.substring(1));
                sub.add(new JMenuItem("1 sec"));
                sub.add(new JMenuItem("5 secs"));
                m.add(sub);
            } else {
                m.add(i.endsWith("!") ? new JCheckBoxMenuItem(i.substring(0, i.length() - 1)) : new JMenuItem(i));
            }
        }
        return m;
    }

    static JMenuItem find(JMenuBar bar, String path) {
        String[] p = path.split("/");
        for (int i = 0; i < bar.getMenuCount(); i++) {
            JMenu m = bar.getMenu(i);
            if (m == null || !m.getText().equals(p[0])) {
                continue;
            }
            JMenuItem at = m;
            for (int k = 1; k < p.length && at instanceof JMenu; k++) {
                JMenuItem next = null;
                for (java.awt.Component c : ((JMenu) at).getMenuComponents()) {
                    if (c instanceof JMenuItem && p[k].equals(((JMenuItem) c).getText())) {
                        next = (JMenuItem) c;
                    }
                }
                at = next;
            }
            return at;
        }
        return null;
    }

    public static void main(String[] args) {
        // a menu bar like Kinseam's (every item the plan names, plus one it doesn't)
        java.util.Map<String, java.util.List<String>> items = new java.util.LinkedHashMap<String, java.util.List<String>>();
        for (String[] plan : AlcMenuTasks.PLAN) {
            for (int i = 1; i < plan.length; i++) {
                if (!"-".equals(plan[i])) {
                    String from = plan[i].substring(0, plan[i].indexOf('/'));
                    String it = plan[i].substring(plan[i].indexOf('/') + 1);
                    if (!items.containsKey(from)) {
                        items.put(from, new java.util.ArrayList<String>());
                    }
                    items.get(from).add(it.equals("Record Interval") || it.equals("Steady Hand") ? ">" + it : it);
                }
            }
        }
        items.get("Session").add("Something New...");
        items.get("Edit").set(items.get("Edit").indexOf("Undo"), "Undo   (Ctrl+Z)");   // some labels carry their shortcut
        JMenuBar bar = new JMenuBar();
        bar.add(new javax.swing.JLabel("logo"));
        for (String m : new String[]{"File", "Edit", "View", "Session", "Settings"}) {
            bar.add(menu(m, items.get(m).toArray(new String[0])));
        }
        bar.add(menu("Open In", "Open in Vector App"));
        bar.add(menu("Help", "Kinseam Manual"));
        bar.add(javax.swing.Box.createHorizontalGlue());
        JMenuItem scenes = find(bar, "Session/Scenes...");
        final int[] ran = {0};
        scenes.addActionListener(new java.awt.event.ActionListener() {

            public void actionPerformed(java.awt.event.ActionEvent e) {
                ran[0]++;
            }
        });

        AlcMenuTasks.arrange(bar);
        need(AlcMenuTasks.isArranged(), "the plan fits Kinseam's menu bar");
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < bar.getMenuCount(); i++) {
            if (bar.getMenu(i) != null) {
                names.append(names.length() == 0 ? "" : ",").append(bar.getMenu(i).getText());
            }
        }
        need("File,Edit,Draw,Brushes,Audio,Output,Show,View,Settings,Open In,Help".equals(names.toString()), "menus by task: " + names);
        need(bar.getComponent(0) instanceof javax.swing.JLabel, "the logo stays first");
        need(find(bar, "Show/Scenes...") == scenes, "Scenes... moved to Show, the same item");
        find(bar, "Show/Scenes...").doClick();
        need(ran[0] == 1, "and it still does its job");
        need(find(bar, "Output/Record Interval/1 sec") != null, "a submenu moves whole");
        JMenu edit = (JMenu) find(bar, "Edit");
        need(edit.getMenuComponent(0) instanceof JMenuItem && ((JMenuItem) edit.getMenuComponent(0)).getText().startsWith("Undo"),
                "Undo is still first in Edit, though its label carries its shortcut");
        need(find(bar, "Draw/Steady Hand") != null && find(bar, "File/Keep Canvas Between Restarts") != null, "Draw has Steady Hand; File has Keep Canvas");
        need("Show/Scenes...".equals(AlcMenuTasks.resolve("Session/Scenes...")), "the old path still finds it");
        need("Output/Record Interval/1 sec".equals(AlcMenuTasks.resolve("Session/Record Interval/1 sec")), "even inside a submenu");
        need("Help/Kinseam Manual".equals(AlcMenuTasks.resolve("Help/Kinseam Manual")), "a path that did not move is left alone");
        need(find(bar, "Show/Something New...") != null && "Show/Something New...".equals(AlcMenuTasks.resolve("Session/Something New...")),
                "an item the plan doesn't name is kept (Show), and found by its old path");
        need("Draw > Steady Hand".equals(AlcMenuTasks.newWords("Settings/Steady Hand")), "the manual's words: " + AlcMenuTasks.newWords("Settings/Steady Hand"));

        // another language: leave the menus alone
        JMenuBar other = new JMenuBar();
        other.add(menu("Datei", "Neu", "Beenden"));
        other.add(menu("Sitzung", "Szenen..."));
        java.util.Map<String, String> before = new java.util.LinkedHashMap<String, String>(AlcMenuTasks.ALIASES);
        AlcMenuTasks.arrange(other);
        need(other.getMenuCount() == 2 && "Datei".equals(other.getMenu(0).getText()), "a menu bar the plan doesn't fit is left as it was");

        if (fails > 0) {
            System.out.println(fails + " FAILED");
            System.exit(1);
        }
        System.out.println("MENU TASKS OK");
    }
}
