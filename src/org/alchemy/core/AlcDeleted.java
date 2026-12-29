/*
 *  Kinseam - a fork of Alchemy (c) 2007-2010 Karl D.D. Willis, GPL v3 or later
 */
package org.alchemy.core;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Scenes, clips, songs, node groups and Brush Lab brushes that are deleted go into a "Deleted" folder beside them, whoever
 * deleted them: to have one back, move it up again. Undo is for the canvas and the settings, not for files.
 */
final class AlcDeleted {

    static final String FOLDER = "Deleted";

    private AlcDeleted() {
    }

    /** Move the file there; false (and the file stays) if it isn't there or can't be moved */
    static boolean away(File f) {
        if (!f.isFile()) {
            return false;
        }
        File bin = new File(f.getAbsoluteFile().getParentFile(), FOLDER);
        bin.mkdirs();
        String n = f.getName();
        File to = new File(bin, n);
        if (to.exists()) {
            int dot = n.lastIndexOf('.');
            String stem = (dot > 0 ? n.substring(0, dot) : n) + " " + new SimpleDateFormat("yyyy-MM-dd HHmmss").format(new Date()), end = dot > 0 ? n.substring(dot) : "";
            to = new File(bin, stem + end);
            for (int i = 2; to.exists(); i++) {
                to = new File(bin, stem + " " + i + end);
            }
        }
        try {
            Files.move(f.toPath(), to.toPath());
            return true;
        } catch (IOException e) {
            System.err.println("Kinseam: could not delete " + f + " - " + e.getMessage());
            return false;
        }
    }
}
