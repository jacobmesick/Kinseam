package org.alchemy.core;

import java.util.List;

/** What a song says is "Not in this Kinseam": an affect it only ever had off is not needed */
public class MissingInSongCheck {

    static int bad;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        bad += ok ? 0 : 1;
    }

    static AlcModule named(String n) {
        AlcModule m = new AlcModule() {
        };
        m.setName(n);
        return m;
    }

    public static void main(String[] args) {
        AlcSongs.Song s = new AlcSongs.Song();
        s.acts.add(new AlcSongs.Act(1, 'A', "Displace", 0, 0, 0));
        s.acts.add(new AlcSongs.Act(1, 'A', "Repeat", 0, 0, 0));
        s.acts.add(new AlcSongs.Act(1, 'A', "Mirror", 0, 0, 1));
        s.acts.add(new AlcSongs.Act(1, 'B', "Line", 0, 0, 0));
        List<String> m = AlcSongs.missing(s, new AlcModule[]{named("Line")}, new AlcModule[]{named("Mirror")});
        need(m.isEmpty(), "affects that were off are not missed: " + m);
        s.acts.add(new AlcSongs.Act(900, 'A', "Repeat", 0, 0, 1));
        s.acts.add(new AlcSongs.Act(950, 'B', "Speed Shapes", 0, 0, 0));
        m = AlcSongs.missing(s, new AlcModule[]{named("Line")}, new AlcModule[]{named("Mirror")});
        need(m.equals(java.util.Arrays.asList("Repeat", "Speed Shapes")), "one it turned on is, and a brush it drew with: " + m);
        System.exit(bad == 0 ? 0 : 1);
    }
}
