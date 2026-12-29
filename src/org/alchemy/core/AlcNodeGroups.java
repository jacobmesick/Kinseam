/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Kinseam: My groups. Each is a file in Brushes/Groups holding its nodes as a node brush's text. One put
 * into a brush is a copy: changing or deleting the file changes no brush.
 */
final class AlcNodeGroups {

    private static final String ENDING = ".nodegroup";
    /** goes up when one is saved or deleted */
    private static int version;

    private AlcNodeGroups() {
    }

    static int version() {
        return version;
    }

    private static File folder() {
        return new File(AlcRecipes.folder(), "Groups");
    }

    private static File file(String name) {
        return new File(folder(), AlcRecipes.safe(name) + ENDING);
    }

    /** A to Z */
    static List<String> names() {
        List<String> l = new ArrayList<String>();
        File[] fs = folder().listFiles();
        for (File f : fs == null ? new File[0] : fs) {
            if (f.isFile() && f.getName().endsWith(ENDING)) {
                l.add(f.getName().substring(0, f.getName().length() - ENDING.length()));
            }
        }
        Collections.sort(l, String.CASE_INSENSITIVE_ORDER);
        return l;
    }

    static boolean has(String name) {
        return file(name).isFile();
    }

    /** The name with the first number that none has: Name 2, Name 3... */
    static String free(String name) {
        String bare = name.replaceAll(" [0-9]{1,4}$", "");
        int i = 2;
        while (has(bare + " " + i)) {
            i++;
        }
        return bare + " " + i;
    }

    /** Its nodes, as AlcGraphEdit.copy() gives them, or null */
    static String text(String name) {
        File f = file(name);
        try {
            return f.length() > AlcGraphEdit.MOST_TEXT ? null : new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            return null;
        }
    }

    /** Written beside it first, so a save that can't finish leaves the old one */
    static void save(String name, String text) throws IOException {
        File to = file(name), tmp = new File(folder(), to.getName() + ".tmp");
        if (!folder().isDirectory() && !folder().mkdirs()) {
            throw new IOException("Couldn't make the folder " + folder());
        }
        Files.write(tmp.toPath(), text.getBytes(StandardCharsets.UTF_8));
        Files.move(tmp.toPath(), to.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        version++;
    }

    static boolean delete(String name) {
        version++;
        return AlcDeleted.away(file(name));
    }
}
