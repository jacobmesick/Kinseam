/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Component;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.prefs.Preferences;
import javax.swing.filechooser.FileNameExtensionFilter;

/**
 * Kinseam: picking files. Each kind of pick (shapes, textures, background, session)
 * remembers the folder it was last used in, and starts in Kinseam's own folder for that
 * kind the first time. Files added as shapes or textures are copied into Kinseam's
 * "shapes" / "textures" folders, so the brushes and View > Textures find them.
 */
public final class AlcFolders {

    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/dirs");

    private AlcFolders() {
    }

    /** The folder a pick of this kind starts in: the last one used, else the given default */
    public static File startDir(String kind, File fallback) {
        String last = PREFS.get(kind, null);
        if (last != null) {
            File f = new File(last);
            if (f.isDirectory()) {
                return f;
            }
        }
        if (fallback != null && !fallback.exists()) {
            fallback.mkdirs();
        }
        return fallback;
    }

    /** Remember where a pick of this kind ended up */
    public static void remember(String kind, File picked) {
        if (picked == null) {
            return;
        }
        File dir = picked.isDirectory() ? picked : picked.getParentFile();
        if (dir != null) {
            PREFS.put(kind, dir.getAbsolutePath());
        }
    }

    /**
     * Ask for files.
     * @param kind  what is being picked ("shapes", "textures", ...) - its folder is remembered
     * @param exts  allowed extensions without the dot, or null for any file
     * @return the chosen files, or an empty array if cancelled
     */
    public static File[] pick(String title, String kind, File fallback, String what, String[] exts, boolean multi, Component parent) {
        if (!AlcFileChooser.ready()) {
            return new File[0];
        }
        AlcFileChooser fc;
        File start = startDir(kind, fallback);
        fc = start != null ? new AlcFileChooser(start) : new AlcFileChooser();
        fc.setDialogTitle(title);
        fc.setMultiSelectionEnabled(multi);
        if (exts != null) {
            fc.setFileFilter(new FileNameExtensionFilter(what, exts));
        }
        int r = fc.showOpenDialog(parent != null ? parent : Alchemy.window);
        if (r != AlcFileChooser.APPROVE_OPTION) {
            return new File[0];
        }
        File[] files = multi ? fc.getSelectedFiles() : new File[]{fc.getSelectedFile()};
        if (files.length > 0) {
            remember(kind, files[0]);
        }
        return files;
    }

    /** Copy files into a folder (files already there are left alone). Returns how many are now in it. */
    public static int copyInto(File[] files, File folder) {
        folder.mkdirs();
        int n = 0;
        for (File f : files) {
            if (f == null || !f.isFile()) {
                continue;
            }
            try {
                File to = new File(folder, f.getName());
                if (!to.getCanonicalFile().equals(f.getCanonicalFile())) {
                    Files.copy(f.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
                n++;
            } catch (Exception ex) {
                System.err.println("Kinseam: could not copy " + f + " - " + ex);
            }
        }
        return n;
    }

    /** Kinseam's stamp shapes folder */
    public static File shapesFolder() {
        return AlcTextures.shapesFolder();
    }

    /** Ask for SVG / PDF files and add them to the stamp shapes */
    public static int addShapes(Component parent) {
        File[] files = pick("Add Shapes", "shapes", shapesFolder(), "SVG and PDF shapes", new String[]{"svg", "pdf"}, true, parent);
        if (files.length == 0) {
            return 0;
        }
        int n = copyInto(files, shapesFolder());
        // Kinseam: remember which file was picked (brushes can use just that one)
        File last = files[files.length - 1];
        String rel = AlcStamps.relative(last);
        AlcStamps.lastPicked = rel != null ? rel : last.getName();
        return n;
    }

    /** Ask for images, add them to the textures and use the last one as the background */
    public static void addTextures(Component parent) {
        File[] files = pick("Add Textures", "textures", AlcTextures.folder(), "Images (PNG, JPG)", new String[]{"png", "jpg", "jpeg"}, true, parent);
        if (files.length == 0) {
            return;
        }
        copyInto(files, AlcTextures.folder());
        File last = new File(AlcTextures.folder(), files[files.length - 1].getName());
        if (!AlcTextures.apply(last)) {
            AlcUtil.showConfirmDialogFromBundle("imageErrorDialogTitle", "imageErrorDialogMessage");
        }
    }

    /** A brush button: "Add Shapes..." */
    public static AlcSubButton addShapesButton() {
        final AlcSubButton b = new AlcSubButton("Add Shapes...");
        b.setToolTipText("Add SVG or PDF files to the stamp shapes (opens the shapes folder, or where you last picked from)");
        b.addActionListener(new java.awt.event.ActionListener() {

            public void actionPerformed(java.awt.event.ActionEvent e) {
                int n = addShapes(b);
                if (n > 0) {
                    AlcStamps.reload();
                }
            }
        });
        return b;
    }
}
