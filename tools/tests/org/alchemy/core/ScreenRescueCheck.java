package org.alchemy.core;

import java.awt.Rectangle;
import java.util.Arrays;
import java.util.List;

/** windows on a screen that is gone, or hanging off the edge, come back into view */
public class ScreenRescueCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) {
        List<Rectangle> one = Arrays.asList(new Rectangle(0, 0, 1920, 1080));
        List<Rectangle> two = Arrays.asList(new Rectangle(0, 0, 1920, 1080), new Rectangle(1920, 0, 2560, 1440));

        Rectangle w = new Rectangle(300, 200, 800, 600);
        need(AlcWindowMemory.rescue(w, one) == null, "a window fully on a screen stays where it is");

        Rectangle onGone = new Rectangle(2400, 300, 800, 600);
        need(AlcWindowMemory.rescue(onGone, two) == null, "on the second screen while it is there: stays");
        Rectangle back = AlcWindowMemory.rescue(onGone, one);
        need(back != null && one.get(0).contains(back), "on a screen that is gone: comes back onto the one left " + back);
        need(back != null && back.width == 800 && back.height == 600, "and keeps its size");

        Rectangle hanging = new Rectangle(1700, 900, 800, 600);
        Rectangle in = AlcWindowMemory.rescue(hanging, one);
        need(in != null && one.get(0).contains(in), "hanging off the bottom right: pulled fully in " + in);

        Rectangle titleOff = new Rectangle(400, -300, 800, 600);
        Rectangle t = AlcWindowMemory.rescue(titleOff, one);
        need(t != null && t.y >= 0, "title bar above the screen (cannot be dragged): pulled down " + t);

        Rectangle huge = new Rectangle(-100, -100, 3000, 2000);
        Rectangle h = AlcWindowMemory.rescue(huge, one);
        need(h != null && one.get(0).contains(h), "bigger than the screen left: shrunk to fit " + h);

        Rectangle across = new Rectangle(1500, 100, 800, 600);
        need(AlcWindowMemory.rescue(across, two) == null, "straddling two screens that are both there: stays");

        if (fails > 0) {
            System.out.println(fails + " FAILED");
            System.exit(1);
        }
        System.out.println("SCREEN RESCUE OK");
    }
}
