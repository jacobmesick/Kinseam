package org.alchemy.core;

/** long jobs show progress, a time left and "done"; a stall is named, not silent */
public class BusyCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) {
        need("Saving the replay...".equals(AlcBusy.label("Saving the replay", -1, 5000)), "no measure yet: just what it is doing");
        need("Rendering 40%".equals(AlcBusy.label("Rendering", 0.4f, 500)), "under a second in: the share, no guess at the time");
        need("Rendering 40% - about 6 s left".equals(AlcBusy.label("Rendering", 0.4f, 4000)), "then the time left: 4 s for 40% leaves 6 s");
        need("Rendering 10% - about 2 min left".equals(AlcBusy.label("Rendering", 0.1f, 15000)), "long ones in minutes");
        need("Rendering 1%".equals(AlcBusy.label("Rendering", 0.01f, 5000)), "too early to guess (under 3%): no time");

        need("Paused 0.3 s".equals(AlcBusy.pausedText(340)), "a stall in tenths of a second");
        need("Paused 1.2 s".equals(AlcBusy.pausedText(1240)), "and longer ones");

        AlcBusy.Job j = AlcBusy.begin("Saving the replay");
        need(AlcBusy.current() == j, "a job that starts is the one shown");
        j.progress(0.5f);
        need(j.share() == 0.5f, "it keeps its progress");
        AlcBusy.Job k = AlcBusy.begin("Downloading the update");
        need(AlcBusy.current() == k, "the newest job is shown");
        k.done("Downloaded");
        need(AlcBusy.current() == j, "when it ends the other shows again");
        j.done("Saved the replay");
        need(AlcBusy.current() == null, "nothing running: nothing shown");
        need("Saved the replay".equals(AlcNote.lastText), "and it says done: " + AlcNote.lastText);
        AlcBusy.Job f = AlcBusy.begin("Rendering");
        f.failed("the disk is full");
        need(AlcNote.lastKind == AlcNote.Kind.PROBLEM && AlcNote.lastText.contains("Rendering") && AlcNote.lastText.contains("disk is full"),
                "a failed job says so as a problem: " + AlcNote.lastText);
        need(AlcBusy.current() == null, "and goes");

        if (fails > 0) {
            System.out.println(fails + " FAILED");
            System.exit(1);
        }
        System.out.println("BUSY OK");
    }
}
