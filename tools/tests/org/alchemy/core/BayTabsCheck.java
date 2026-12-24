package org.alchemy.core;

import java.awt.Dimension;
import java.util.Arrays;
import java.util.prefs.Preferences;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;

/** Several panels in one side bay: tabs, the strip, the left dock's own two tabs, and the Host */
public class BayTabsCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static JPanel panel(String title) {
        JPanel p = new JPanel();
        p.add(new JLabel(title));
        AlcSideBay.title(p, title);
        return p;
    }

    /** stands in for the left dock's BRUSHES / AUDIO */
    static final class Dock implements AlcSideBay.SubTabs {

        String tab = "BRUSHES";
        boolean bar = true;

        public String[] names() {
            return new String[]{"BRUSHES", "AUDIO"};
        }

        public String current() {
            return tab;
        }

        public void open(String name) {
            tab = name;
        }

        public void ownBar(boolean visible) {
            bar = visible;
        }
    }

    public static void main(String[] args) throws Exception {
        Preferences p = Preferences.userRoot().node("org/alchemy/test/baytabs");
        p.clear();
        AlcSideBay bay = new AlcSideBay(true, p.node("left"));
        Dimension win = new Dimension(1600, 900);

        JPanel scenes = panel("Scenes"), palette = panel("Colour Palette");
        bay.addTab(scenes);
        bay.open();
        need(bay.isOpen() && bay.body() == scenes, "one tab: it is the body");
        need(!bay.stripShowing(), "one tab: no strip");

        bay.addTab(palette);
        need(bay.body() == palette, "a new tab is selected");
        need(bay.stripShowing(), "two tabs: the strip shows");
        need(Arrays.asList("Scenes", "Colour Palette").equals(Arrays.asList(bay.tabTitles())),
                "the strip names them in order: " + Arrays.toString(bay.tabTitles()));
        need(scenes.getParent() == null || !scenes.isVisible(), "only the selected tab is in view");

        bay.clickTab(0);
        need(bay.body() == scenes, "clicking a tab selects it");

        bay.addTab(scenes);
        need(bay.tabs().size() == 2, "adding a tab twice keeps one");

        bay.close();
        bay.layoutIn(win);
        need(!bay.isOpen() && !bay.isVisible() && bay.tabs().size() == 2, "close hides the bay and keeps its tabs (Tab hides everything)");
        bay.open();
        need(bay.isOpen() && bay.body() == scenes, "open brings back the same tab");

        bay.removeTab(scenes);
        need(bay.body() == palette && bay.isOpen() && !bay.stripShowing(), "closing the shown tab shows the other");
        bay.removeTab(palette);
        need(bay.tabs().isEmpty() && !bay.isOpen(), "closing the last tab closes the bay");

        // the left dock: its own two tabs go into the strip when it shares the bay
        JPanel dockBody = panel("Brushes");
        Dock dock = new Dock();
        dockBody.putClientProperty(AlcSideBay.SUBTABS, dock);
        bay.addTab(dockBody);
        bay.open();
        need(!bay.stripShowing() && dock.bar, "the dock alone keeps its own BRUSHES / AUDIO bar");
        bay.addTab(scenes);
        need(!dock.bar, "sharing the bay, the dock's own bar hides");
        need(Arrays.asList("BRUSHES", "AUDIO", "Scenes").equals(Arrays.asList(bay.tabTitles())),
                "and its two tabs are in the strip: " + Arrays.toString(bay.tabTitles()));
        bay.clickTab(1);
        need(bay.body() == dockBody && "AUDIO".equals(dock.tab), "clicking AUDIO shows the dock on Audio");
        need(bay.selectedTitle().equals("AUDIO"), "AUDIO is the lit tab: " + bay.selectedTitle());
        bay.removeTab(scenes);
        need(dock.bar, "alone again, the dock's bar comes back");
        bay.removeTab(dockBody);

        // the Host puts a dialog's content in as a tab and takes it back out
        JDialog d1 = new JDialog((java.awt.Frame) null, "Songs", false);
        d1.setContentPane(panel("Songs"));
        JDialog d2 = new JDialog((java.awt.Frame) null, "Player", false);
        d2.setContentPane(panel("Player"));
        AlcSideBay.Host h1 = new AlcSideBay.Host(d1, bay), h2 = new AlcSideBay.Host(d2, bay);
        h1.moveIn();
        h2.moveIn();
        need(h1.isInside() && !h1.isOpen() && bay.tabs().isEmpty(), "moved in but not shown: no tab yet");
        h1.show();
        h2.show();
        need(h1.isInside() && bay.tabs().size() == 2 && h2.isOpen() && !h1.isOpen(), "two shown: the last one is in front");
        need(Arrays.asList("Songs", "Player").equals(Arrays.asList(bay.tabTitles())), "titled from their windows: " + Arrays.toString(bay.tabTitles()));
        h1.show();
        need(h1.isOpen() && bay.tabs().size() == 2, "showing one that is already a tab brings it to the front");
        h1.hide();
        need(!h1.isOpen() && bay.tabs().size() == 1 && h2.isOpen(), "hiding one takes its tab away");
        h2.moveOut();
        need(!h2.isInside() && bay.tabs().isEmpty() && d2.getContentPane().getComponentCount() > 0, "moved out: its window has its content back");

        // the other side
        AlcSideBay right = new AlcSideBay(false, p.node("right"));
        h1.show();
        h1.setBay(right);
        need(bay.tabs().isEmpty() && right.tabs().size() == 1 && h1.isOpen() && h1.bay() == right, "a shown tab moves to the other bay");

        p.removeNode();
        if (fails > 0) {
            System.out.println(fails + " FAILED");
            System.exit(1);
        }
        System.out.println("BAY TABS OK");
        System.exit(0);
    }
}
