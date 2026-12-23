package org.alchemy.core;

import java.util.Arrays;

/** Kinseam test: the Effects tab's Stroke light controls (Metal, Glass, Travel). */
public class StrokeLightCheck {

    static int failed;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            failed++;
        }
    }

    public static void main(String[] a) throws Exception {
        String[] keys = {"light", "lightMove", "shine", "bend", "ripple", "travelSpeed", "travelWidth"};
        int[] defs = {315, 40, 60, 40, 30, 100, 15};
        for (int i = 0; i < keys.length; i++) {
            int[] r = AlcGpuFx.shadeRange(keys[i]);
            need(r != null && r[2] == defs[i], keys[i] + " defaults to " + defs[i]);
            need(Arrays.asList(AlcGpuFx.KEYS).contains(keys[i]), keys[i] + " is in the presets' keys");
        }
        need(AlcGpuFx.shadeRange("glow") == null, "the other effects aren't Stroke light");
        int[] old = new int[keys.length];
        for (int i = 0; i < keys.length; i++) {
            old[i] = AlcGpuFx.get(keys[i]);
        }
        int oldMorph = AlcGpuFx.morph;
        boolean oldOn = AlcGpuFx.on;
        try {
            AlcGpuFx.put("travelSpeed", 1000);
            need(AlcGpuFx.travelSpeed == 400, "values clamp to the range: " + AlcGpuFx.travelSpeed);
            AlcGpuFx.put("travelWidth", 0);
            need(AlcGpuFx.travelWidth == 2, "Travel width at least 2");

            AlcGpuFx.put("light", 0);
            AlcGpuFx.put("lightMove", 0);
            AlcGpuFx.on = false;
            AlcGpuFx.ShadeFrame f = AlcGpuFx.shadeFrame();
            need(f != null, "the Stroke light works with the effects off");
            need(Math.abs(f.lightX - 1) < 0.01f && Math.abs(f.lightY) < 0.01f, "Light 0: from the right (" + f.lightX + ", " + f.lightY + ")");
            AlcGpuFx.put("light", 90);
            f = AlcGpuFx.shadeFrame();
            need(Math.abs(f.lightX) < 0.01f && Math.abs(f.lightY - 1) < 0.01f, "Light 90: from below (" + f.lightX + ", " + f.lightY + ")");
            AlcGpuFx.put("shine", 50);
            AlcGpuFx.put("bend", 50);
            AlcGpuFx.put("travelWidth", 20);
            f = AlcGpuFx.shadeFrame();
            need(f.shine == 0.5f && f.bend == 12f && f.travelWidth == 0.2f, "Shine, Bend and Travel width scale");
            float p0 = f.travelPhase;
            Thread.sleep(120);
            float p1 = AlcGpuFx.shadeFrame().travelPhase;
            need(p0 >= 0 && p0 < 1 && p1 >= 0 && p1 < 1 && p1 != p0, "the Travel pulse moves with the beat clock (" + p0 + " -> " + p1 + ")");

            // a preset carries them, and an old preset without them leaves them alone
            AlcGpuFx.morph = 0;
            AlcGpuFx.put("shine", 90);
            AlcGpuFx.put("bend", 10);
            AlcGpuFx.savePreset("StrokeLightCheck");
            AlcGpuFx.put("shine", 20);
            AlcGpuFx.put("bend", 70);
            AlcGpuFx.loadPreset("StrokeLightCheck");
            need(AlcGpuFx.shine == 90 && AlcGpuFx.bend == 10, "a preset brings back Shine and Bend");
            AlcGpuFx.deletePreset("StrokeLightCheck");
        } finally {
            for (int i = 0; i < keys.length; i++) {
                AlcGpuFx.put(keys[i], old[i]);
            }
            AlcGpuFx.morph = oldMorph;
            AlcGpuFx.on = oldOn;
        }
        System.out.println(failed == 0 ? "STROKELIGHT OK" : "STROKELIGHT FAILED " + failed);
        System.exit(failed == 0 ? 0 : 1);
    }
}
