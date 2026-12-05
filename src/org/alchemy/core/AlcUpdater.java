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
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.prefs.Preferences;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

/**
 * Kinseam updates (Help > Install update and restart). New files go in the "update" folder
 * next to Kinseam - Kinseam.jar, modules\*.zip, lib\... laid out like the Kinseam folder.
 * Kinseam compares them with what it is running, keeps a copy of everything it will replace
 * in update\backups\(date), closes, copies the new files in once it has really stopped,
 * and starts again. An optional update\notes.txt says what the update brings.
 */
final class AlcUpdater {

    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/updater");

    private AlcUpdater() {
    }

    static File dir() {
        return new File("update");
    }

    /** Files in the update folder that differ from the installed ones (paths relative to Kinseam) */
    static List<String> pending() {
        List<String> out = new ArrayList<String>();
        File d = dir();
        if (!d.isDirectory()) {
            return out;
        }
        collect(d, "", out);
        return out;
    }

    private static void collect(File dir, String rel, List<String> out) {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        java.util.Arrays.sort(files);
        for (File f : files) {
            String name = f.getName();
            String path = rel + name;
            if (f.isDirectory()) {
                // only what Kinseam itself is made of
                if (rel.length() == 0 && !(name.equals("modules") || name.equals("lib"))) {
                    continue;
                }
                collect(f, path + File.separator, out);
            } else {
                boolean wanted = rel.length() > 0 || name.equals("Kinseam.jar");
                if (wanted && !same(f, new File(path))) {
                    out.add(path);
                }
            }
        }
    }

    private static boolean same(File a, File b) {
        if (!b.exists() || a.length() != b.length()) {
            return false;
        }
        try {
            return MessageDigest.isEqual(hash(a), hash(b));
        } catch (Exception ex) {
            return false;
        }
    }

    private static byte[] hash(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("MD5");
        InputStream in = new FileInputStream(f);
        try {
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) {
                md.update(buf, 0, n);
            }
        } finally {
            in.close();
        }
        return md.digest();
    }

    private static String describe(List<String> files) {
        int brushes = 0, libs = 0;
        boolean core = false;
        for (String f : files) {
            if (f.equals("Kinseam.jar")) {
                core = true;
            } else if (f.startsWith("modules")) {
                brushes++;
            } else {
                libs++;
            }
        }
        StringBuilder b = new StringBuilder();
        if (core) {
            b.append("Kinseam itself");
        }
        if (brushes > 0) {
            b.append(b.length() > 0 ? ", " : "").append(brushes).append(brushes == 1 ? " brush" : " brushes");
        }
        if (libs > 0) {
            b.append(b.length() > 0 ? ", " : "").append(libs).append(libs == 1 ? " library" : " libraries");
        }
        return b.toString();
    }

    private static String notes() {
        File n = new File(dir(), "notes.txt");
        if (!n.isFile() || n.length() > 20000) {
            return null;
        }
        try {
            byte[] all = new byte[(int) n.length()];
            InputStream in = new FileInputStream(n);
            try {
                int off = 0;
                while (off < all.length) {
                    int r = in.read(all, off, all.length - off);
                    if (r < 0) {
                        break;
                    }
                    off += r;
                }
            } finally {
                in.close();
            }
            return new String(all, "UTF-8").trim();
        } catch (Exception ex) {
            return null;
        }
    }

    /** Help > Install update and restart */
    static void installFromMenu() {
        List<String> files = pending();
        if (files.isEmpty()) {
            JOptionPane.showMessageDialog(Alchemy.window,
                    "Kinseam is up to date.\n\nNew versions go in the \"update\" folder:\n" + dir().getAbsolutePath(),
                    "Install update", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        ask(files, false);
    }

    /** At startup: offer an update that is waiting, once per update */
    static void checkAtStartup() {
        final List<String> files = pending();
        if (files.isEmpty()) {
            return;
        }
        if (Boolean.getBoolean("kinseam.testAutoInstall")) {
            // for testing the updater end to end without anyone clicking
            SwingUtilities.invokeLater(new Runnable() {

                public void run() {
                    restart(files);
                }
            });
            return;
        }
        String key = fingerprint(files);
        if (key.equals(PREFS.get("offered", ""))) {
            return;   // already offered this one; Help > Install update is still there
        }
        PREFS.put("offered", key);
        SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                ask(files, true);
            }
        });
    }

    private static String fingerprint(List<String> files) {
        StringBuilder b = new StringBuilder();
        for (String f : files) {
            File u = new File(dir(), f);
            b.append(f).append(':').append(u.length()).append(':').append(u.lastModified()).append(';');
        }
        return Integer.toHexString(b.toString().hashCode());
    }

    private static void ask(List<String> files, boolean startup) {
        StringBuilder msg = new StringBuilder();
        msg.append(startup ? "An update for Kinseam is ready: " : "Ready to install: ").append(describe(files)).append(".\n");
        String n = notes();
        if (n != null && n.length() > 0) {
            msg.append("\n").append(n).append("\n");
        }
        msg.append("\nKinseam will close, put the new files in and open again.\n"
                + "The files it replaces are kept in update\\backups.");
        if (Alchemy.canvas.shapes.size() > 0) {
            msg.append("\n\nThe drawing on the canvas will be closed - save it first if you want to keep it.");
        }
        Object[] options = {"Install and restart", startup ? "Later" : "Cancel"};
        int r = JOptionPane.showOptionDialog(Alchemy.window, msg.toString(), "Kinseam update",
                JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, options[0]);
        if (r == 0) {
            restart(files);
        }
    }

    /** Help > Restart Kinseam (no update) */
    static void restartFromMenu() {
        restart(new ArrayList<String>());
    }

    /**
     * Back up what will be replaced, then quit; a small script waits for Kinseam to stop,
     * copies the new files in and starts it again.
     */
    private static void restart(List<String> files) {
        if (Alchemy.OS != AlcConstants.OS_WINDOWS) {
            JOptionPane.showMessageDialog(Alchemy.window, "Installing and restarting from here works on Windows.\n"
                    + "Close Kinseam and copy the files from the update folder over the old ones.");
            return;
        }
        final File script;
        try {
            String stamp = new SimpleDateFormat("yyyy-MM-dd_HHmmss").format(new Date());
            File backups = new File(dir(), "backups" + File.separator + stamp);
            for (String f : files) {
                File old = new File(f);
                if (old.isFile()) {
                    File to = new File(backups, f);
                    to.getParentFile().mkdirs();
                    copy(old, to);
                }
            }
            script = writeScript(files, backups);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(Alchemy.window, "The update could not be prepared:\n" + ex.getMessage(),
                    "Kinseam update", JOptionPane.ERROR_MESSAGE);
            return;
        }
        // the script starts as Kinseam quits (after any "save the drawing?" question)
        final Thread launch = new Thread(new Runnable() {

            public void run() {
                try {
                    // runs on after Kinseam has gone (Windows doesn't end child processes);
                    // its output goes to a file so nothing waits on Kinseam
                    File log = new File(dir(), "install-run.txt");
                    new ProcessBuilder("cmd.exe", "/c", script.getAbsolutePath())
                            .directory(new File(".").getAbsoluteFile())
                            .redirectErrorStream(true)
                            .redirectOutput(ProcessBuilder.Redirect.to(log))
                            .redirectInput(ProcessBuilder.Redirect.from(new File("NUL")))
                            .start();
                } catch (Exception ex) {
                    System.err.println("Kinseam update: " + ex);
                }
            }
        });
        Runtime.getRuntime().addShutdownHook(launch);
        if (!Alchemy.window.exitAlchemy()) {
            Runtime.getRuntime().removeShutdownHook(launch);   // quitting was cancelled
        }
    }

    private static File writeScript(List<String> files, File backups) throws Exception {
        String pid = java.lang.management.ManagementFactory.getRuntimeMXBean().getName();
        pid = pid.indexOf('@') > 0 ? pid.substring(0, pid.indexOf('@')) : "0";
        File bat = new File(dir(), "install-and-restart.bat");
        dir().mkdirs();
        PrintWriter w = new PrintWriter(new OutputStreamWriter(new FileOutputStream(bat), "UTF-8"));
        try {
            w.print("@echo off\r\n");
            w.print("rem Written by Kinseam (Help > Install update and restart)\r\n");
            w.print("title Kinseam update\r\n");
            w.print("cd /d \"%~dp0..\"\r\n");
            w.print("echo Waiting for Kinseam to close...\r\n");
            w.print(":wait\r\n");
            w.print("tasklist /FI \"PID eq " + pid + "\" 2>nul | find \" " + pid + " \" >nul\r\n");
            // ping as a one-second pause: it works without a console (timeout does not)
            w.print("if not errorlevel 1 ( ping -n 2 127.0.0.1 >nul & goto wait )\r\n");
            w.print("echo %date% %time% > update\\install-log.txt\r\n");
            int i = 0;
            for (String f : files) {
                i++;
                String dirOf = new File(f).getParent();
                if (dirOf != null) {
                    w.print("if not exist \"" + dirOf + "\" mkdir \"" + dirOf + "\"\r\n");
                }
                // a file can stay locked for a moment after Kinseam stops: try for up to 20 s
                w.print("set n=0\r\n");
                w.print(":copy" + i + "\r\n");
                w.print("copy /Y \"update\\" + f + "\" \"" + f + "\" >nul 2>&1 && goto ok" + i + "\r\n");
                w.print("set /a n+=1\r\n");
                w.print("if %n% geq 20 goto fail" + i + "\r\n");
                w.print("ping -n 2 127.0.0.1 >nul\r\n");
                w.print("goto copy" + i + "\r\n");
                w.print(":fail" + i + "\r\n");
                w.print("echo could not replace " + f + " >> update\\install-log.txt\r\n");
                w.print("goto next" + i + "\r\n");
                w.print(":ok" + i + "\r\n");
                w.print("echo updated " + f + " >> update\\install-log.txt\r\n");
                w.print(":next" + i + "\r\n");
            }
            w.print("if exist \"Start Kinseam.bat\" ( call \"Start Kinseam.bat\" ) else ( start \"\" javaw -Djava.library.path=lib -jar Kinseam.jar )\r\n");
            w.print("exit\r\n");
        } finally {
            w.close();
        }
        return bat;
    }

    private static void copy(File from, File to) throws Exception {
        InputStream in = new FileInputStream(from);
        FileOutputStream out = new FileOutputStream(to);
        try {
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
        } finally {
            in.close();
            out.close();
        }
    }
}
