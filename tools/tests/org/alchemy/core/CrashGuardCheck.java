package org.alchemy.core;

import java.io.File;
import java.nio.file.Files;

/** after a crash Kinseam knows, and offers the canvas it kept; after a clean exit it says nothing */
public class CrashGuardCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) throws Exception {
        File dir = Files.createTempDirectory("kinseam-crash").toFile();
        AlcCrashGuard g = new AlcCrashGuard(dir);
        need(!g.start(), "first start: nothing crashed");
        need(g.marker().isFile(), "a running marker is left while Kinseam runs");
        g.cleanExit();
        need(!g.marker().exists(), "a clean exit takes the marker away");

        need(!new AlcCrashGuard(dir).start(), "after a clean exit: no crash");
        // a crash: the marker stays
        AlcCrashGuard after = new AlcCrashGuard(dir);
        need(after.start(), "started again without a clean exit: it crashed");
        need(after.offerable() == null, "no safety copy kept: nothing to offer");
        Files.write(after.crashFile().toPath(), new byte[]{1, 2, 3});
        need(after.offerable() != null, "a safety copy kept: it is offered");
        after.cleanExit();
        need(!after.crashFile().exists(), "a clean exit drops the safety copy too");

        java.util.Calendar c = java.util.Calendar.getInstance();
        c.set(2026, 11, 24, 21, 42, 0);
        String t = AlcCrashGuard.offerText(c.getTimeInMillis(), c.getTimeInMillis() + 3600000L);
        need(t.contains("21:42") && t.startsWith("Kinseam closed unexpectedly"), "the offer says when: " + t);
        String y = AlcCrashGuard.offerText(c.getTimeInMillis(), c.getTimeInMillis() + 2 * 86400000L);
        need(y.contains("Dec") || y.contains("24"), "an older copy also says the day: " + y);

        for (File f : dir.listFiles()) {
            f.delete();
        }
        dir.delete();
        if (fails > 0) {
            System.out.println(fails + " FAILED");
            System.exit(1);
        }
        System.out.println("CRASH GUARD OK");
    }
}
