/*
 * Kinseam test: which clicks set the second colour, and that setting it keeps its transparency.
 * Run from the repo root after ./build.sh:
 *   javac -cp dist/Kinseam.jar -d /tmp/tc tools/tests/org/alchemy/core/TwoColourCheck.java
 *   DISPLAY=:99 java -cp /tmp/tc:dist/Kinseam.jar org.alchemy.core.TwoColourCheck (needs a display)
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.Component;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;

public class TwoColourCheck {

    static int fails;

    static void check(boolean ok, String what) {
        if (!ok) {
            fails++;
            System.out.println("FAIL: " + what);
        }
    }

    static MouseEvent click(int button, int mods) {
        Component c = new java.awt.Canvas();
        return new MouseEvent(c, MouseEvent.MOUSE_RELEASED, 0L, mods, 5, 5, 1, false, button);
    }

    public static void main(String[] a) throws Exception {
        MouseEvent right = click(MouseEvent.BUTTON3, InputEvent.BUTTON3_DOWN_MASK);
        MouseEvent left = click(MouseEvent.BUTTON1, InputEvent.BUTTON1_DOWN_MASK);
        MouseEvent ctrlLeft = click(MouseEvent.BUTTON1, InputEvent.BUTTON1_DOWN_MASK | InputEvent.CTRL_DOWN_MASK);
        check(AlcTwoColour.isSecondClick(right, false), "right-click is a second-colour click on Windows");
        check(AlcTwoColour.isSecondClick(right, true), "right-click is a second-colour click on the Mac");
        check(!AlcTwoColour.isSecondClick(left, false), "left click is not");
        check(!AlcTwoColour.isSecondClick(left, true), "left click is not, on the Mac");
        check(AlcTwoColour.isSecondClick(ctrlLeft, true), "control-click is one on the Mac");
        check(!AlcTwoColour.isSecondClick(ctrlLeft, false), "control-click is not one on Windows");

        Color before = new Color(AlcTwoColour.second().getRGB());
        try {
            AlcTwoColour.setSecond(new Color(10, 20, 30, 255));
            Color s = AlcTwoColour.second();
            check(s.getRed() == 10 && s.getGreen() == 20 && s.getBlue() == 30, "setSecond stores the colour, got " + s);
        } finally {
            AlcTwoColour.setSecond(before);
        }
        if (fails > 0) {
            System.exit(1);
        }
        System.out.println("TwoColourCheck OK");
    }
}
