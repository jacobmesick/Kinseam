package org.alchemy.core;

import javax.swing.JButton;

/** A greyed-out control says why on hover, and gets its own tooltip back when it is on again. */
public class WhyCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) {
        System.setProperty("java.awt.headless", "true");   // no screen needed
        JButton b = new JButton("Next Page");
        b.setToolTipText("Go to the next page");
        AlcWhy.when(b, "Load a session first");
        need("Go to the next page".equals(b.getToolTipText()), "while on, the control keeps its own tooltip");

        b.setEnabled(false);
        need("Load a session first".equals(b.getToolTipText()), "greyed out, the tooltip says why: " + b.getToolTipText());

        b.setEnabled(true);
        need("Go to the next page".equals(b.getToolTipText()), "on again, its own tooltip is back: " + b.getToolTipText());

        JButton bare = new JButton("Unload");
        bare.setEnabled(false);
        AlcWhy.when(bare, "Nothing is loaded");
        need("Nothing is loaded".equals(bare.getToolTipText()), "registered while already greyed out: says why at once");
        bare.setEnabled(true);
        need(bare.getToolTipText() == null, "a control with no tooltip of its own has none again when on");

        JButton add = new JButton("Add Layer");
        add.setToolTipText("Add a layer");
        AlcWhy.set(add, false, "A brush has at most 8 layers");
        need(!add.isEnabled() && "A brush has at most 8 layers".equals(add.getToolTipText()), "set(): off, with this reason");
        AlcWhy.set(add, false, "A variation keeps its base's layers");
        need("A variation keeps its base's layers".equals(add.getToolTipText()), "set(): the reason can change while it stays off");
        AlcWhy.set(add, true, "ignored");
        need(add.isEnabled() && "Add a layer".equals(add.getToolTipText()), "set(): on again, its own tooltip is back");

        if (fails > 0) {
            System.out.println(fails + " FAILED");
            System.exit(1);
        }
        System.out.println("WHY OK");
    }
}
