package org.alchemy.core;

import java.awt.Robot;
import java.awt.event.InputEvent;

/** Test helper: press a key over a window, click or right-click, or drag with the left button from (x1, y1) to (x2, y2) on the screen, in small steps */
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
        if ("move".equals(a[0])) {
            // "move <x> <y>": only the pointer
            Robot r = new Robot();
            r.mouseMove(Integer.parseInt(a[1]) + 1, Integer.parseInt(a[2]));
            r.delay(40);
            r.mouseMove(Integer.parseInt(a[1]), Integer.parseInt(a[2]));
            r.delay(200);
            return;
        }
        if ("with".equals(a[0])) {
            // "with <keycode> <x1> <y1> <x2> <y2>": drag (or click, if both are one place) with a key held; "with <keycode> <keycode>": press the second with the first held
            Robot r = new Robot();
            r.setAutoDelay(30);
            int held = Integer.parseInt(a[1]);
            r.keyPress(held);
            try {
                if (a.length == 3) {
                    r.keyPress(Integer.parseInt(a[2]));
                    r.keyRelease(Integer.parseInt(a[2]));
                } else {
                    int x1 = Integer.parseInt(a[2]), y1 = Integer.parseInt(a[3]), x2 = Integer.parseInt(a[4]), y2 = Integer.parseInt(a[5]);
                    r.mouseMove(x1, y1);
                    r.mousePress(InputEvent.BUTTON1_DOWN_MASK);
                    for (int i = 1; i <= 10 && (x1 != x2 || y1 != y2); i++) {
                        r.mouseMove(x1 + (x2 - x1) * i / 10, y1 + (y2 - y1) * i / 10);
                    }
                    r.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
                }
            } finally {
                r.keyRelease(held);
            }
            r.delay(300);
            return;
        }
        if ("keys".equals(a[0])) {
            // "keys <text> [letter]": type to whatever has the keys (after Alt and that letter), a line end is Enter
            Robot r = new Robot();
            r.setAutoDelay(30);
            if (a.length > 2) {
                r.keyPress(java.awt.event.KeyEvent.VK_ALT);
                r.keyPress(a[2].charAt(0));
                r.keyRelease(a[2].charAt(0));
                r.keyRelease(java.awt.event.KeyEvent.VK_ALT);
                r.delay(300);
            }
            for (char ch : a[1].toUpperCase().toCharArray()) {
                int k = ch == '\n' ? java.awt.event.KeyEvent.VK_ENTER : java.awt.event.KeyEvent.getExtendedKeyCodeForChar(ch);
                r.keyPress(k);
                r.keyRelease(k);
            }
            r.delay(300);
            return;
        }
        if ("type".equals(a[0]) || "fill".equals(a[0])) {
            // "type <x> <y> <text>": click at (x, y), then type the letters (a-z, space); "fill": in place of what is there
            Robot r = new Robot();
            r.setAutoDelay(40);
            r.mouseMove(Integer.parseInt(a[1]), Integer.parseInt(a[2]));
            r.mousePress(InputEvent.BUTTON1_DOWN_MASK);
            r.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
            r.delay(600);
            if ("fill".equals(a[0])) {
                r.keyPress(java.awt.event.KeyEvent.VK_CONTROL);
                r.keyPress(java.awt.event.KeyEvent.VK_A);
                r.keyRelease(java.awt.event.KeyEvent.VK_A);
                r.keyRelease(java.awt.event.KeyEvent.VK_CONTROL);
            }
            for (char ch : a[3].toUpperCase().toCharArray()) {
                int k = ch == ' ' ? java.awt.event.KeyEvent.VK_SPACE : java.awt.event.KeyEvent.getExtendedKeyCodeForChar(ch);
                r.keyPress(k);
                r.keyRelease(k);
            }
            r.delay(300);
            return;
        }
        if ("click".equals(a[0]) || "rclick".equals(a[0]) || "twice".equals(a[0])) {
            // "click <x> <y>" or "rclick <x> <y>": one click of the left or right button; "twice": a double-click
            int b = "rclick".equals(a[0]) ? InputEvent.BUTTON3_DOWN_MASK : InputEvent.BUTTON1_DOWN_MASK;
            Robot r = new Robot();
            r.setAutoDelay(40);
            r.mouseMove(Integer.parseInt(a[1]), Integer.parseInt(a[2]));
            for (int i = "twice".equals(a[0]) ? 2 : 1; i > 0; i--) {
                r.mousePress(b);
                r.mouseRelease(b);
            }
            r.delay(300);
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
