/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.io.File;

/**
 * Kinseam: error messages in one shape - what failed, where, why in plain words, and what to do
 * next - so a message answers "why did this appear, and what now?" instead of showing Java's text.
 */
final class AlcProblem {

    private AlcProblem() {
    }

    /** why it failed, in plain words */
    static String why(Throwable e) {
        String m = e.getMessage() == null ? "" : e.getMessage();
        String low = m.toLowerCase();
        if (e instanceof java.nio.file.AccessDeniedException || low.contains("access is denied") || low.contains("permission denied")
                || e instanceof SecurityException) {
            return "Kinseam is not allowed to write or read there (the folder is protected or read-only)";
        }
        if (low.contains("no space") || low.contains("disk full") || low.contains("not enough space")) {
            return "the disk is full";
        }
        if (e instanceof java.nio.file.NoSuchFileException || low.contains("no such file") || low.contains("cannot find the path")
                || low.contains("cannot find the file")) {
            return "that file or folder is not there any more (a drive unplugged, or it was moved)";
        }
        if (e instanceof java.net.UnknownHostException || e instanceof java.net.ConnectException
                || e instanceof java.net.SocketTimeoutException) {
            return "Kinseam could not reach the internet";
        }
        if (m.trim().length() == 0) {
            return "something unexpected went wrong (" + e.getClass().getSimpleName() + ")";
        }
        return m;
    }

    /** the whole message: what failed, the file and its folder, why, what to do next */
    static String text(String what, File where, Throwable e, String next) {
        StringBuilder b = new StringBuilder(what);
        if (where != null) {
            File dir = where.getAbsoluteFile().getParentFile();
            b.append(": ").append(where.getName());
            if (dir != null) {
                b.append(" in ").append(dir.getPath());
            }
        }
        b.append(".\nWhy: ").append(why(e)).append('.');
        if (next != null && next.length() > 0) {
            b.append("\n").append(next).append('.');
        }
        return b.toString();
    }

    /** as a note (one line): for problems during a show that need no choice */
    static void note(String what, File where, Throwable e, String next) {
        System.out.println("Kinseam: " + what + (where == null ? "" : " (" + where + ")") + ": " + e);
        AlcNote.problem(text(what, where, e, next).replace("\n", " "));
    }

    /**
     * as a box with a way forward: true when "Choose Another..." was pressed (saving or opening in
     * another place is the usual fix, so it is offered rather than only described)
     */
    static boolean offerAnother(String what, File where, Throwable e) {
        System.out.println("Kinseam: " + what + (where == null ? "" : " (" + where + ")") + ": " + e);
        Object[] options = {"Choose Another...", "Cancel"};
        int r = javax.swing.JOptionPane.showOptionDialog(Alchemy.window, text(what, where, e, "Choose another file or folder, or cancel"),
                what, javax.swing.JOptionPane.DEFAULT_OPTION, javax.swing.JOptionPane.ERROR_MESSAGE, null, options, options[0]);
        return r == 0;
    }
}
