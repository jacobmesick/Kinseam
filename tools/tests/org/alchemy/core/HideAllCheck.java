/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 */
package org.alchemy.core;

import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;

/**
 * Tab hides everything: both toolbars, the menu bar and every open panel; Tab again brings back
 * exactly what was showing, and nothing that was already hidden.
 */
public class HideAllCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static final class Bars implements AlcHideAll.Bars {

        boolean tool = true, colour = false, menu = true;

        public boolean toolBar() {
            return tool;
        }

        public void toolBar(boolean v) {
            tool = v;
        }

        public boolean colourBar() {
            return colour;
        }

        public void colourBar(boolean v) {
            colour = v;
        }

        public boolean menuBar() {
            return menu;
        }

        public void menuBar(boolean v) {
            menu = v;
        }
    }

    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                JFrame owner = new JFrame("owner");
                JDialog brushes = new JDialog(owner, "Brushes", false);
                JDialog audio = new JDialog(owner, "Audio", false);
                JDialog closed = new JDialog(owner, "Songs", false);
                brushes.setVisible(true);
                audio.setVisible(true);
                Bars bars = new Bars();
                AlcHideAll h = new AlcHideAll(owner, bars);

                need(!h.isHidden(), "starts with nothing hidden");
                h.toggle();
                need(h.isHidden(), "Tab hides");
                need(!bars.tool && !bars.colour && !bars.menu, "both toolbars and the menu bar are hidden");
                need(!brushes.isVisible() && !audio.isVisible(), "every open panel is hidden");

                h.toggle();
                need(!h.isHidden(), "Tab again restores");
                need(bars.tool && bars.menu, "the toolbar and the menu bar come back");
                need(!bars.colour, "the colour bar stays hidden: it was not showing");
                need(brushes.isVisible() && audio.isVisible(), "the open panels come back");
                need(!closed.isVisible(), "a closed panel stays closed");

                // a panel opened while hidden stays; restoring does not hide it
                h.toggle();
                closed.setVisible(true);
                h.toggle();
                need(closed.isVisible() && brushes.isVisible(), "a panel opened while hidden stays open after restore");

                // nothing showing at all: Tab still hides (and then restores) cleanly
                bars.tool = false;
                bars.menu = false;
                brushes.setVisible(false);
                audio.setVisible(false);
                closed.setVisible(false);
                h.toggle();
                h.toggle();
                need(!bars.tool && !bars.menu && !brushes.isVisible(), "with nothing showing, Tab twice changes nothing");
                for (java.awt.Window w : owner.getOwnedWindows()) {
                    w.dispose();
                }
                owner.dispose();
            }
        });
        System.out.println(fails == 0 ? "HIDEALL OK" : "HIDEALL FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
