package org.alchemy.core;

import java.awt.Color;
import java.util.Map;

/** Clips: a brush's settings as text, and back onto another copy of the brush */
public class ClipSnapshotCheck {

    static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
        System.out.println("ok   " + what);
    }

    static class Brushy {

        int a = 3;
        float b = 1.5f;
        boolean c = true;
        String d = "hello=there|x";
        Color e = new Color(10, 20, 30, 40);
        Thread.State f = Thread.State.BLOCKED;
        Integer g = 7;
        static int s = 9;
        final int h = 1;
        Object other = new Object();
    }

    public static void main(String[] args) throws Exception {
        Brushy one = new Brushy();
        Map<String, String> m = AlcPreviewSandbox.snapshot(one);
        String pre = "Brushy.";
        check(m.size() == 7, "only plain settings are kept (7, not statics, finals or objects): " + m.keySet());
        check("3".equals(m.get(pre + "a")) && "true".equals(m.get(pre + "c")), "numbers and switches as text");
        Brushy two = new Brushy();
        two.a = 0;
        two.b = 0;
        two.c = false;
        two.d = "";
        two.e = Color.WHITE;
        two.f = Thread.State.NEW;
        two.g = 0;
        AlcPreviewSandbox.applySnapshot(two, m);
        check(two.a == 3 && two.b == 1.5f && two.c && "hello=there|x".equals(two.d) && new Color(10, 20, 30, 40).equals(two.e)
                && two.f == Thread.State.BLOCKED && two.g == 7, "the settings go onto another copy exactly");
        m.put(pre + "nope", "1");
        m.put(pre + "a", "abc");
        AlcPreviewSandbox.applySnapshot(two, m);
        check(two.a == 3, "a bad value or an unknown setting is skipped");

        if (Alchemy.preferences == null) {
            Alchemy.preferences = new AlcPreferences();
        }
        AlcCanvas sb = new AlcCanvas(true);
        sb.sandboxPressure = 0.3f;
        check(sb.getPenPressure() == 0.3f, "a brush copy's canvas reports the clip's pen pressure");
        System.out.println("ClipSnapshotCheck OK");
    }
}
