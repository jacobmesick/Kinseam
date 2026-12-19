package org.alchemy.core;

import java.io.File;

/** Clips inside Songs: firing a clip is one song action that saves and comes back */
public class ClipSongCheck {

    static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
        System.out.println("ok   " + what);
    }

    public static void main(String[] args) throws Exception {
        AlcSongs.Song s = new AlcSongs.Song();
        s.title = "Clip song";
        s.acts.add(new AlcSongs.Act(1234, AlcSongs.CLIP, AlcSongs.clipActText("My Logo", 17), 0.25f, 0.75f, 40));
        File f = File.createTempFile("clipsong", ".kinseam");
        AlcSongs.save(s, f);
        AlcSongs.Song b = AlcSongs.load(f);
        AlcSongs.Act a = null;
        for (AlcSongs.Act x : b.acts) {
            if (x.kind == AlcSongs.CLIP) {
                a = x;
            }
        }
        check(a != null && a.t == 1234 && a.x == 0.25f && a.y == 0.75f && a.p == 40, "the clip action comes back: time, place, size");
        Object[] q = AlcSongs.parseClipAct(a.a);
        check(((Integer) q[0]) == 17 && "My Logo".equals(q[1]), "with its speed and name");
        Object[] q2 = AlcSongs.parseClipAct(AlcSongs.clipActText("A|B", 3));
        check(((Integer) q2[0]) == 3 && "A|B".equals(q2[1]), "a name with | survives");
        check(AlcSongs.CLIP != 'L' && AlcSongs.CLIP != 'N' && AlcSongs.CLIP != 'P', "its own kind of action");
        f.delete();
        System.out.println("ClipSongCheck OK");
    }
}
