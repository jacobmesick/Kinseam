package org.alchemy.core;

import java.util.prefs.Preferences;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/** A tool panel as its own window or a tab in a side bay (AlcPanelDialog) */
public class PanelDockCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static boolean holds(AlcSideBay bay, JLabel inside) {
        for (javax.swing.JComponent t : bay.tabs()) {
            if (SwingUtilities.isDescendingFrom(inside, t)) {
                return true;
            }
        }
        return false;
    }

    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                try {
                    check();
                } catch (Exception e) {
                    e.printStackTrace();
                    fails++;
                }
            }
        });
        if (fails > 0) {
            System.out.println(fails + " FAILED");
            System.exit(1);
        }
        System.out.println("PANEL DOCK OK");
        System.exit(0);
    }

    static void check() throws Exception {
        Preferences p = Preferences.userRoot().node("org/alchemy/test/paneldock");
        p.clear();
        AlcWindow.leftBay = new AlcSideBay(true, p.node("left"));
        AlcWindow.rightBay = new AlcSideBay(false, p.node("right"));
        final String key = "test.paneldock";
        Preferences.userRoot().node("org/alchemy/panels").remove(key + ".where");

        AlcPanelDialog d = new AlcPanelDialog(null, "Test Panel", key);
        JPanel root = new JPanel();
        JLabel label = new JLabel("inside the panel");
        root.add(label);
        d.setContentPane(root);
        d.pack();

        need(AlcPanelDialog.get(key) == d, "a panel is found by its key");
        need(AlcPanelDialog.WINDOW.equals(d.where()), "a panel starts as its own window");
        d.setVisible(true);
        need(d.isVisible() && d.isUp() && !d.isDocked(), "shown as a window");

        d.setWhere(AlcPanelDialog.LEFT);
        need(!d.isVisible() && d.isDocked() && d.isUp(), "moved to the left bay, it stays showing, as a tab");
        need(holds(AlcWindow.leftBay, label) && AlcWindow.leftBay.isOpen(), "the left bay holds it, open");
        need(AlcPanelDialog.LEFT.equals(AlcPanelDialog.where(key)), "where it lives is remembered");
        need(java.util.Arrays.asList(AlcWindow.leftBay.tabTitles()).contains("Test Panel"), "its tab has the window's title");

        d.setVisible(false);
        need(!d.isUp() && d.isDocked() && AlcWindow.leftBay.tabs().isEmpty(), "setVisible(false) takes its tab away");
        d.setVisible(true);
        need(d.isUp() && holds(AlcWindow.leftBay, label), "setVisible(true) brings the tab back");

        AlcWindow.leftBay.close();
        need(!d.isUp(), "the bay closed (Tab): not showing");
        AlcWindow.leftBay.open();

        AlcSideBay.TabActions acts = (AlcSideBay.TabActions) AlcWindow.leftBay.body().getClientProperty(AlcSideBay.ACTIONS);
        need(acts != null && "Move to the right side".equals(acts.otherSide()), "its tab menu offers the other side");
        acts.move();
        need(holds(AlcWindow.rightBay, label) && !holds(AlcWindow.leftBay, label) && d.isUp(), "moved to the right bay, still showing");

        d.setWhere(AlcPanelDialog.WINDOW);
        need(d.isVisible() && !d.isDocked() && AlcWindow.rightBay.tabs().isEmpty(), "back to its own window, showing");
        need(SwingUtilities.isDescendingFrom(label, d.getContentPane()), "with its content back");

        d.setVisible(false);
        d.setWhere(AlcPanelDialog.RIGHT);
        need(!d.isUp() && AlcWindow.rightBay.tabs().isEmpty(), "moved while closed: it stays closed");
        d.setVisible(true);
        need(d.isUp() && holds(AlcWindow.rightBay, label), "and opens as a tab");

        d.dispose();
        need(AlcWindow.rightBay.tabs().isEmpty() && AlcPanelDialog.get(key) == null, "disposed: its tab goes and the key is free");

        Preferences.userRoot().node("org/alchemy/panels").remove(key + ".where");
        p.removeNode();
    }
}
