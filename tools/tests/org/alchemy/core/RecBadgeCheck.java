package org.alchemy.core;

import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import javax.swing.JLabel;

/**
 * The REC badge reacts to a pen: the tip moves a pixel or two between press and release,
 * which Java doesn't count as a click. Releasing over the badge saves (left) or opens the
 * choices (right, or a pen's press-and-hold / barrel button).
 */
public class RecBadgeCheck {

    static int bad;
    static int saves, choices;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            bad++;
        }
    }

    static void press(JLabel l, int button, int mask, int x1, int y1, int x2, int y2, boolean popup) {
        long t = System.currentTimeMillis();
        for (java.awt.event.MouseListener m : l.getMouseListeners()) {
            m.mousePressed(new MouseEvent(l, MouseEvent.MOUSE_PRESSED, t, mask, x1, y1, 1, popup, button));
            m.mouseReleased(new MouseEvent(l, MouseEvent.MOUSE_RELEASED, t + 80, mask, x2, y2, 1, popup, button));
            // (no MOUSE_CLICKED: the pen moved)
        }
    }

    public static void main(String[] args) throws Exception {
        if (Alchemy.bundle == null) {
            Alchemy.bundle = java.util.ResourceBundle.getBundle("org/alchemy/core/AlcResourceBundle", java.util.Locale.ENGLISH);
        }
        javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                AlcReplayUi.saveAction = new Runnable() {

                    public void run() {
                        saves++;
                    }
                };
                AlcReplayUi.choicesAction = new Runnable() {

                    public void run() {
                        choices++;
                    }
                };
                JLabel l = AlcReplayUi.indicator();
                l.setText("REC 30s");
                l.setSize(60, 16);
                press(l, MouseEvent.BUTTON3, InputEvent.BUTTON3_DOWN_MASK, 10, 8, 13, 9, true);
                need(choices == 1 && saves == 0, "right-click with a pen that moved 3 px opens the choices");
                press(l, MouseEvent.BUTTON1, InputEvent.BUTTON1_DOWN_MASK, 10, 8, 12, 7, false);
                need(saves == 1 && choices == 1, "left-click with a pen that moved 2 px saves");
                press(l, MouseEvent.BUTTON1, InputEvent.BUTTON1_DOWN_MASK, 10, 8, 200, 8, false);
                need(saves == 1, "letting go away from the badge does nothing");
            }
        });
        System.exit(bad == 0 ? 0 : 1);
    }
}
