package org.alchemy.core;

import java.awt.event.ActionEvent;
import javax.swing.AbstractAction;
import javax.swing.JLabel;

/** a key or MIDI press answers at once with a flash of what it did */
public class FlashCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) {
        need("Line weight 4".equals(AlcFlash.sliderText("Line Weight", 4)), "a slider says its name and value");
        need("Hold: on".equals(AlcFlash.toggleText("Hold", true)), "a toggle says on");
        need("Hold: off".equals(AlcFlash.toggleText("Hold", false)), "or off");
        need("Brushes panel".equals(AlcFlash.keyText("Brushes panel")), "a key says what it does");
        need("Freeze".equals(AlcFlash.keyText("freeze")), "in words, starting with a capital");
        need("Toggle cursor".equals(AlcFlash.keyText("toggleCursor")), "even a name written in code style");

        final int[] ran = {0};
        AlcFlash.Flashing f = new AlcFlash.Flashing("Freeze", new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                ran[0]++;
            }
        });
        f.actionPerformed(new ActionEvent(new JLabel(), 0, "x"));   // the first press loads the classes
        long t0 = System.nanoTime();
        f.actionPerformed(new ActionEvent(new JLabel(), 0, "x"));
        long ms = (System.nanoTime() - t0) / 1000000;
        need(ran[0] == 2, "the key still does its job");
        need("Freeze".equals(AlcFlash.lastText), "and flashes what it did: " + AlcFlash.lastText);
        need(ms < 100, "within a tenth of a second: " + ms + " ms");
        need(AlcFlash.SHOW_MS >= 600 && AlcFlash.SHOW_MS <= 1500, "the flash is brief");

        if (fails > 0) {
            System.out.println(fails + " FAILED");
            System.exit(1);
        }
        System.out.println("FLASH OK");
    }
}
