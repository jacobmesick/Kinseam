package org.alchemy.core;

import java.awt.Dimension;
import java.awt.Rectangle;
import java.util.prefs.Preferences;
import javax.swing.JLabel;
import javax.swing.JPanel;

/** The side bays that hold the left dock and the Brushes panel inside the main window */
public class SideBayCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) throws Exception {
        Preferences p = Preferences.userRoot().node("org/alchemy/test/sidebay");
        p.clear();
        AlcSideBay left = new AlcSideBay(true, p.node("left"));
        AlcSideBay right = new AlcSideBay(false, p.node("right"));
        Dimension win = new Dimension(1600, 900);

        need(!left.isOpen(), "a new bay is not open");
        left.layoutIn(win);
        need(!left.isVisible(), "a closed bay is not visible");

        JPanel body = new JPanel();
        body.add(new JLabel("x"));
        left.setBody(body);
        left.open();
        need(left.isOpen(), "a bay with a body opens");
        left.layoutIn(win);
        Rectangle b = left.getBounds();
        need(left.isVisible() && b.x == 0 && b.y == 0 && b.height == 900, "the left bay sits on the left edge, full height: " + b);
        need(b.width == left.bayWidth(), "it is as wide as its width: " + b.width);

        right.setBody(new JPanel());
        right.open();
        right.setBayWidth(400);
        right.layoutIn(win);
        b = right.getBounds();
        need(b.x == 1600 - 400 && b.width == 400, "the right bay sits on the right edge: " + b);

        right.setBayWidth(50);
        need(right.bayWidth() == AlcSideBay.MIN_W, "width has a floor of " + AlcSideBay.MIN_W + ": " + right.bayWidth());
        right.setBayWidth(5000);
        right.layoutIn(win);
        need(right.getWidth() == 800, "laid out no wider than half the window: " + right.getWidth());
        need(p.node("right").getInt("width", 0) == 5000 || p.node("right").getInt("width", 0) > 0, "the width is saved");

        right.setBayWidth(420);
        AlcSideBay again = new AlcSideBay(false, p.node("right"));
        need(again.bayWidth() == 420, "a new bay reads the saved width: " + again.bayWidth());

        left.setShut(true, false);
        left.layoutIn(win);
        need(left.isShut() && left.getWidth() == AlcSideBay.SHUT_W, "shut leaves a strip of " + AlcSideBay.SHUT_W + ": " + left.getWidth());
        need(p.node("left").getBoolean("shut", false), "shut is remembered");
        left.setShut(false, false);
        left.layoutIn(win);
        need(left.getWidth() == left.bayWidth(), "opened again: " + left.getWidth());

        left.close();
        left.layoutIn(win);
        need(!left.isOpen() && !left.isVisible(), "close hides it");
        need(left.takeBody() == body && !left.isOpen(), "takeBody gives the body back");
        need(left.takeBody() == null, "and then there is none");

        need(AlcSideBay.all().contains(left) && AlcSideBay.all().contains(right), "all() lists the bays");
        p.removeNode();
        if (fails > 0) {
            System.out.println(fails + " FAILED");
            System.exit(1);
        }
        System.out.println("SIDE BAY CHECK OK");
        System.exit(0);
    }
}
