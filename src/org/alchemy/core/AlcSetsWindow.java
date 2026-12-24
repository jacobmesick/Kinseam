/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Session > Save Set... / Open Set...
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.io.File;
import javax.swing.JOptionPane;
import javax.swing.filechooser.FileFilter;

/** The two Session menu commands for sets */
final class AlcSetsWindow {

    private AlcSetsWindow() {
    }

    private static final FileFilter SETS = new FileFilter() {

        public boolean accept(File f) {
            return f.isDirectory() || f.getName().toLowerCase().endsWith(AlcSets.EXT);
        }

        public String getDescription() {
            return "Kinseam sets (*" + AlcSets.EXT + ")";
        }
    };

    static void save() {
        AlcFileChooser fc = new AlcFileChooser(AlcSets.folder().getAbsoluteFile());
        fc.setDialogTitle("Save Set - your songs, scenes, MIDI map, modulation, presets and Reactions in one file");
        fc.setAcceptAllFileFilterUsed(false);
        fc.setFileFilter(SETS);
        fc.setSelectedFile(new File(AlcSets.folder().getAbsoluteFile(), "My set" + AlcSets.EXT));
        if (fc.showSaveDialog(Alchemy.window) != AlcFileChooser.APPROVE_OPTION) {
            return;
        }
        File f = fc.getSelectedFile();
        String name = AlcSets.safe(f.getName());
        if (!f.getName().toLowerCase().endsWith(AlcSets.EXT)) {
            f = new File(f.getParentFile(), name + AlcSets.EXT);
        }
        if (f.exists() && JOptionPane.showConfirmDialog(Alchemy.window, "Replace the set \"" + name + "\"?",
                "Save Set", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) {
            return;
        }
        try {
            AlcSets.save(f, name);
            AlcSets.Contents c = AlcSets.read(f);
            AlcMidiMap.toast(Alchemy.window.getContentPane(), "Saved the set \"" + name + "\": " + c.summary());
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(Alchemy.window, "Couldn't save the set: " + ex.getMessage(), "Save Set", JOptionPane.WARNING_MESSAGE);
        }
    }

    static void open() {
        if (AlcStageLock.blocks("Open Set")) {
            return;
        }
        AlcFileChooser fc = new AlcFileChooser(AlcSets.folder().getAbsoluteFile());
        fc.setDialogTitle("Open Set");
        fc.setAcceptAllFileFilterUsed(false);
        fc.setFileFilter(SETS);
        if (fc.showOpenDialog(Alchemy.window) != AlcFileChooser.APPROVE_OPTION) {
            return;
        }
        File f = fc.getSelectedFile();
        AlcSets.Contents c;
        try {
            c = AlcSets.read(f);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(Alchemy.window, "Couldn't open " + f.getName() + ": " + ex.getMessage(), "Open Set", JOptionPane.WARNING_MESSAGE);
            return;
        }
        String[] choices = {"Replace mine", "Add to mine", "Cancel"};
        int pick = JOptionPane.showOptionDialog(Alchemy.window,
                "<html><b>" + html(c.name) + "</b>" + (c.saved.length() > 0 ? " (saved " + html(c.saved) + ")" : "")
                + "<br>" + html(c.summary()) + "<br><br>"
                + "<b>Replace mine</b>: the set's MIDI map, modulation, presets and Reactions take the place of yours.<br>"
                + "<b>Add to mine</b>: keep yours and add the set's (the set wins where both have the same thing).<br>"
                + "Songs and scenes are added either way. What you have now is saved first in Sets\\Backups.</html>",
                "Open Set", JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, choices, choices[0]);
        if (pick != 0 && pick != 1) {
            return;
        }
        try {
            File backup = AlcSets.open(c, pick == 0);
            AlcMidiMap.toast(Alchemy.window.getContentPane(), "Opened the set \"" + c.name + "\". Your old setup is in Sets\\Backups\\" + backup.getName());
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(Alchemy.window, "Couldn't open the set: " + ex.getMessage(), "Open Set", JOptionPane.WARNING_MESSAGE);
        }
    }

    private static String html(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
