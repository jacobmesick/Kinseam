package org.alchemy.core;

import java.io.File;
import java.nio.file.Files;

/** Renaming a clip only ever touches that clip's own file */
public class ClipRenameCheck {

    static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
        System.out.println("ok   " + what);
    }

    public static void main(String[] args) throws Exception {
        File dir = Files.createTempDirectory("cliprename").toFile();
        System.setProperty("kinseam.clipsDir", dir.getPath());
        if (Alchemy.preferences == null) {
            Alchemy.preferences = new AlcPreferences();
        }
        AlcClip c = new AlcClip();
        c.name = "Logo";
        c.w = 10;
        c.h = 10;
        AlcClip.save(c);
        Files.copy(AlcClip.fileFor("Logo").toPath(), new File(dir, "Logo2" + AlcClip.EXT).toPath());
        check(AlcClip.load("Logo2").name.equals("Logo2"), "a copied clip file is known by its file name");
        AlcClips.get().rename("Logo2", "Eye");
        check(AlcClip.fileFor("Logo").isFile(), "renaming the copy leaves the original alone");
        check(AlcClip.fileFor("Eye").isFile() && !AlcClip.fileFor("Logo2").isFile(), "and the copy has its new name");
        AlcClips.get().rename("Eye", "eye");
        check(AlcClip.names().contains("eye") && !AlcClip.names().contains("Eye"), "a change of case only keeps the clip: " + AlcClip.names());
        try {
            AlcClips.get().rename("eye", "Logo");
            check(false, "renaming onto another clip is refused");
        } catch (java.io.IOException ok) {
            check(AlcClip.fileFor("eye").isFile() && AlcClip.fileFor("Logo").isFile(), "renaming onto another clip is refused and both stay");
        }
        System.out.println("ClipRenameCheck OK");
    }
}
