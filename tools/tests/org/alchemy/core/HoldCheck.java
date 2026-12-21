package org.alchemy.core;

import java.util.ArrayList;
import java.util.List;

/** Hold: brush and variation switches wait for pen-up, and for Hold to be let go. */
public class HoldCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static Runnable add(final List<String> to, final String s) {
        return new Runnable() {

            public void run() {
                to.add(s);
            }
        };
    }

    public static void main(String[] args) {
        final List<String> ran = new ArrayList<String>();
        final int[] told = {0};
        AlcHold.addListener(new Runnable() {

            public void run() {
                told[0]++;
            }
        });

        AlcHold.penDownForTest = false;
        AlcHold.brushChange(add(ran, "a"));
        need(ran.toString().equals("[a]") && !AlcHold.waiting(), "not held, pen up: runs now");

        AlcHold.penDownForTest = true;
        AlcHold.brushChange(add(ran, "b"));
        need(ran.toString().equals("[a]") && AlcHold.waiting(), "pen down: waits");
        AlcHold.penDownForTest = false;
        AlcHold.penUp();
        need(ran.toString().equals("[a, b]") && !AlcHold.waiting(), "pen-up runs it");

        int before = told[0];
        AlcHold.setHeld(true);
        need(AlcHold.held() && told[0] > before, "Hold on, listeners told");
        AlcHold.brushChange(add(ran, "c"));
        AlcHold.brushChange(add(ran, "d"));
        AlcHold.brushChange(add(ran, "e"));
        AlcHold.penUp();
        need(ran.toString().equals("[a, b]") && AlcHold.waiting(), "held: waits through pen-up");
        AlcHold.setHeld(false);
        need(ran.toString().equals("[a, b, c, d, e]") && !AlcHold.waiting() && !AlcHold.held(), "let go: all run, in order");

        AlcHold.setHeld(true);
        AlcHold.brushChange(add(ran, "f"));
        AlcHold.penDownForTest = true;
        AlcHold.setHeld(false);
        need(ran.toString().equals("[a, b, c, d, e]") && AlcHold.waiting(), "let go while the pen is down: still waits");
        AlcHold.penDownForTest = false;
        AlcHold.penUp();
        need(ran.toString().equals("[a, b, c, d, e, f]") && !AlcHold.waiting(), "then runs at pen-up");

        // while held, only the last change to each thing waits (the spec: the last one waiting is applied)
        ran.clear();
        AlcHold.setHeld(true);
        AlcHold.brushChange("brush", add(ran, "scene A"));
        AlcHold.brushChange("value Brush Lab/s:Size", add(ran, "size 1"));
        AlcHold.brushChange("value Brush Lab/s:Size", add(ran, "size 2"));
        AlcHold.brushChange("brush", add(ran, "scene B"));
        AlcHold.setHeld(false);
        need(ran.toString().equals("[size 2, scene B]"), "let go: the last brush change and the last of each value: " + ran);

        System.out.println(fails == 0 ? "HoldCheck OK" : "HoldCheck FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
