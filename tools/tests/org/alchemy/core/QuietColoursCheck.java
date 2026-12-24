package org.alchemy.core;

import java.awt.Color;

/** red is kept for live, recording, destructive and problems: information never uses it */
public class QuietColoursCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    /** a hue in the red band (within 15 degrees of pure red), strong enough to read as an alarm */
    static boolean alarmRed(Color c) {
        if (c == null) {
            return false;
        }
        float[] hsb = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
        float deg = hsb[0] * 360;
        return (deg < 15 || deg > 345) && hsb[1] > 0.5f && hsb[2] > 0.5f;
    }

    public static void main(String[] args) {
        need(alarmRed(AlcBadge.LIVE), "LIVE and REC are red");
        need(alarmRed(AlcTheme.bad()), "problems are red");
        for (String level : new String[]{"Light", "Medium", "Heavy", "Very heavy"}) {
            Color c = AlcBrushCosts.colour(level);
            need(c != null && !alarmRed(c), "a brush's weight is information, not an alarm: " + level);
        }
        for (int i = 0; i < 3; i++) {
            need(!alarmRed(AlcBrushCost.colorOf(i)), "nor the Lab's cost strip, level " + i);
        }
        need(!alarmRed(AlcTheme.notice()), "a missing device is a notice, not an alarm");
        Color heavy = AlcBrushCosts.colour("Heavy"), very = AlcBrushCosts.colour("Very heavy");
        need(heavy != null && very != null && !heavy.equals(very), "Heavy and Very heavy still look different");

        if (fails > 0) {
            System.out.println(fails + " FAILED");
            System.exit(1);
        }
        System.out.println("QUIET COLOURS OK");
    }
}
