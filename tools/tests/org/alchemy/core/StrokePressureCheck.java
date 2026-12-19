package org.alchemy.core;

/** Brushes sized by pressure: a pen touching down at 0 doesn't start the stroke at full size */
public class StrokePressureCheck {

    static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
        System.out.println("ok   " + what);
    }

    public static void main(String[] args) {
        AlcStrokePressure p = new AlcStrokePressure();
        p.start();
        check(p.next(true, 0f) < 0, "a pen touching down at 0 has no size yet (wait for its first reading)");
        check(Math.abs(p.next(true, 0.4f) - 0.4f) < 1e-6, "then its real pressure");
        check(Math.abs(p.next(true, 0f) - 0.4f) < 1e-6, "a 0 while lifting off keeps the stroke's last pressure, not full size");
        check(Math.abs(p.next(true, 0.05f) - AlcStrokePressure.MIN) < 1e-6, "a feather touch is the smallest size");
        p.start();
        check(p.next(true, 0f) < 0, "a new stroke forgets the last stroke's pressure");
        check(p.next(false, 0f) == 1f, "a mouse (no pressure) draws full size as before");
        check(Math.abs(p.next(false, 0.6f) - 0.6f) < 1e-6, "a pressure given with the mouse kind (Claude's strokes) is still used");
        check(p.settle(-1f) == AlcStrokePressure.TAP, "a pen that never reported (a quick tap) gets the middle size");
        System.out.println("StrokePressureCheck OK");
    }
}
