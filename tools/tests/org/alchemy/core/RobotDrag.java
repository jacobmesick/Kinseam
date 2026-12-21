package org.alchemy.core;

import java.awt.Robot;
import java.awt.event.InputEvent;

/** Test helper: press a key over a window, or drag with the left button from (x1, y1) to (x2, y2) on the screen, in small steps */
public final class RobotDrag {

    public static void main(String[] a) throws Exception {
        if ("key".equals(a[0])) {
            // "key <x> <y> <keycode>": click at (x, y) to give that window the keys, then press the key
            Robot r = new Robot();
            r.setAutoDelay(30);
            r.mouseMove(Integer.parseInt(a[1]), Integer.parseInt(a[2]));
            int k = Integer.parseInt(a[3]);
            r.keyPress(k);
            r.keyRelease(k);
            r.delay(200);
            return;
        }
        int x1 = Integer.parseInt(a[0]), y1 = Integer.parseInt(a[1]), x2 = Integer.parseInt(a[2]), y2 = Integer.parseInt(a[3]);
        Robot r = new Robot();
        r.setAutoDelay(15);
        r.mouseMove(x1, y1);
        r.mousePress(InputEvent.BUTTON1_DOWN_MASK);
        for (int i = 1; i <= 20; i++) {
            r.mouseMove(x1 + (x2 - x1) * i / 20, y1 + (y2 - y1) * i / 20);
        }
        r.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
        r.delay(200);
    }
}
