package org.alchemy.core;

/** Check My Setup: each part passes, warns or fails in plain words, with what to do next */
public class SetupCheckCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) {
        AlcSetupCheck.Result r;
        long gb = 1024L * 1024 * 1024;

        r = AlcSetupCheck.disk(20 * gb, true);
        need(r.state == AlcSetupCheck.State.PASS && r.words.contains("20 GB"), "plenty of room for the replay buffer: " + r.words);
        r = AlcSetupCheck.disk(gb, true);
        need(r.state == AlcSetupCheck.State.WARN && r.next.length() > 0, "1 GB: a warning with what to do: " + r.next);
        r = AlcSetupCheck.disk(100L * 1024 * 1024, true);
        need(r.state == AlcSetupCheck.State.FAIL, "100 MB: too little to keep a minute of video");
        r = AlcSetupCheck.disk(20 * gb, false);
        need(r.state == AlcSetupCheck.State.WARN && r.words.toLowerCase().contains("ffmpeg"), "no ffmpeg: the replay can't save, whatever the room: " + r.words);

        r = AlcSetupCheck.midi("Launchpad Mini, nanoKONTROL2");
        need(r.state == AlcSetupCheck.State.PASS && r.words.contains("Launchpad Mini"), "a controller found, by name");
        r = AlcSetupCheck.midi("none");
        need(r.state == AlcSetupCheck.State.WARN && r.next.contains("without"), "no controller: a warning, not a failure (you can draw without one): " + r.next);

        r = AlcSetupCheck.pen(0.834f, 0.7f, false);
        need(r.state == AlcSetupCheck.State.PASS && r.words.contains("83%") && r.words.contains("40 degrees") && r.next.isEmpty(), "a pen that pressed and leaned: " + r.words);
        r = AlcSetupCheck.pen(0.834f, 0, true);
        need(r.state == AlcSetupCheck.State.PASS && r.words.contains("83%") && r.words.contains("no tilt"), "one that doesn't lean, or can't: " + r.words);
        r = AlcSetupCheck.pen(0, 0, false);
        need(r.state == AlcSetupCheck.State.PASS && r.next.contains("draw a line") && r.next.contains("Windows Ink"), "no pen yet: fine, with how to try it: " + r.next);
        r = AlcSetupCheck.pen(0, 0, true);
        need(r.state == AlcSetupCheck.State.WARN && r.words.contains("refused") && r.next.contains("Windows Ink"), "the tablet's driver turned Kinseam away: a warning: " + r.words);

        r = AlcSetupCheck.output("OK DirectX 11", "NOT INSTALLED", false);
        need(r.state == AlcSetupCheck.State.PASS && r.words.contains("Spout"), "Spout ready: " + r.words);
        r = AlcSetupCheck.output("OK Metal", "OK", true);
        need(r.state == AlcSetupCheck.State.PASS && r.words.contains("Syphon") && r.words.contains("NDI"), "on the Mac: Syphon and NDI: " + r.words);
        r = AlcSetupCheck.output("FAIL no DirectX", "NOT INSTALLED", false);
        need(r.state == AlcSetupCheck.State.FAIL && r.next.length() > 0, "nothing can send the picture: a failure, with what to do");
        r = AlcSetupCheck.output("n/a", "OK", false);
        need(r.state == AlcSetupCheck.State.PASS && r.words.contains("NDI"), "NDI alone is enough: " + r.words);

        r = AlcSetupCheck.graphics("OK NVIDIA RTX 5090");
        need(r.state == AlcSetupCheck.State.PASS && r.words.contains("RTX 5090"), "the graphics card by name");
        r = AlcSetupCheck.graphics("FALLBACK no OpenGL - drawing on the processor");
        need(r.state == AlcSetupCheck.State.WARN, "drawing on the processor: a warning (it still works)");

        r = AlcSetupCheck.music("none", 0);
        need(r.state == AlcSetupCheck.State.FAIL && r.next.length() > 0, "no input at all: brushes can't hear the music");
        r = AlcSetupCheck.music("Microphone (USB Audio)", 0.01f);
        need(r.state == AlcSetupCheck.State.WARN && r.words.toLowerCase().contains("clap"), "an input but silence: clap or play music: " + r.words);
        r = AlcSetupCheck.music("Microphone (USB Audio)", 0.4f);
        need(r.state == AlcSetupCheck.State.PASS && r.words.contains("Microphone"), "it heard you: " + r.words);

        // the Music row names the input Kinseam listens to, not the first one Windows lists
        need("Voicemeeter Out B1".equals(AlcSetupCheck.listeningTo("Voicemeeter Out B1", "Line In", "Primary Sound Capture Driver")),
                "the input in use, by name");
        need("Line In".equals(AlcSetupCheck.listeningTo(null, "Line In", "Primary Sound Capture Driver")), "else the one last chosen");
        need("Primary Sound Capture Driver".equals(AlcSetupCheck.listeningTo(null, null, "Primary Sound Capture Driver")),
                "else the system's first (the default)");
        need("none".equals(AlcSetupCheck.listeningTo("Voicemeeter Out B1", null, "none")), "no input at all stays none");

        need(AlcSetupCheck.summary(new AlcSetupCheck.State[]{AlcSetupCheck.State.PASS, AlcSetupCheck.State.WARN}).startsWith("Ready"),
                "warnings only: ready, with notes");
        need(AlcSetupCheck.summary(new AlcSetupCheck.State[]{AlcSetupCheck.State.PASS, AlcSetupCheck.State.FAIL}).contains("1"),
                "a failure: says how many need fixing");

        if (fails > 0) {
            System.out.println(fails + " FAILED");
            System.exit(1);
        }
        System.out.println("SETUP CHECK OK");
    }
}
