/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.prefs.Preferences;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;

/**
 * Kinseam: File > Add to Wallpaper Engine. The drawing on the canvas, or saved ones, as live wallpapers that move to
 * whatever is playing. Kinseams without a window (AlcWallpaperBake) play the drawing in silence and to a song, then
 * AlcWallpaperPack writes the folder. The artist goes on drawing meanwhile.
 */
final class AlcWallpaper {

    private static final Preferences P = Preferences.userRoot().node("org/alchemy/wallpaper");
    static final String[] SOUNDS = {"silence", "a song"};
    static final int SECONDS = AlcWallpaperSong.SECONDS, FPS = 10;
    private static final double GLOW = .45;   // close to the canvas's own Glow

    /** one wallpaper to make */
    static final class Job {
        File drawing, folder, signature;
        boolean ours, listed;   // ours: the drawing is a file of ours, to be deleted; listed: straight into Wallpaper Engine
        String title;
        double glow;
    }

    private static final List<Process> running = new ArrayList<Process>();
    private static final ExecutorService QUEUE = Executors.newSingleThreadExecutor(quiet("Kinseam wallpaper"));
    private static int waiting;
    private static boolean hooked, stop;
    /** what the menu says while one is made, or null; and how the last one went, for tests */
    static volatile String progress, last;
    static AlcMenuItem item;

    private AlcWallpaper() {
    }

    private static ThreadFactory quiet(final String name) {
        return new ThreadFactory() {
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, name);
                t.setDaemon(true);
                t.setPriority(Thread.MIN_PRIORITY);
                return t;
            }
        };
    }

    // ------------------------------------------------------------------ Wallpaper Engine's folder

    /** the folders Steam keeps games in, from its list: "path" "D:\\SteamLibrary" */
    static List<String> libraries(String vdf) {
        List<String> out = new ArrayList<String>();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"path\"\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(vdf);
        while (m.find()) {
            out.add(m.group(1).replaceAll("\\\\(.)", "$1"));
        }
        return out;
    }

    /** Wallpaper Engine's own projects, or null if it isn't on this computer */
    static File projects() {
        List<String> steams = new ArrayList<String>();
        String forced = System.getProperty("kinseam.steamDir");
        if (forced != null) {
            steams.add(forced);
        } else if (Alchemy.OS == AlcConstants.OS_WINDOWS) {
            String s = registry();
            if (s != null) {
                steams.add(s);
            }
            steams.add("C:\\Program Files (x86)\\Steam");
        }
        List<String> all = new ArrayList<String>(steams);
        for (String s : steams) {
            File list = new File(s, "steamapps" + File.separator + "libraryfolders.vdf");
            if (list.isFile()) {
                try {
                    all.addAll(libraries(new String(Files.readAllBytes(list.toPath()), StandardCharsets.UTF_8)));
                } catch (IOException e) {
                    System.err.println("Kinseam: Steam's list of folders can't be read: " + e);
                }
            }
        }
        for (String s : all) {
            File p = new File(s, "steamapps/common/wallpaper_engine/projects");
            if (p.isDirectory()) {
                return new File(p, "myprojects");
            }
        }
        return null;
    }

    private static String registry() {
        try {
            Process p = new ProcessBuilder("reg", "query", "HKCU\\Software\\Valve\\Steam", "/v", "SteamPath").redirectErrorStream(true).start();
            p.getOutputStream().close();
            String out = new String(AlcWallpaperPack.read(p.getInputStream()), StandardCharsets.UTF_8);
            int i = out.indexOf("REG_SZ");
            return i < 0 ? null : out.substring(i + 6).trim().split("[\r\n]")[0].trim();
        } catch (IOException e) {
            return null;
        }
    }

    /** Always a new folder: Wallpaper Engine keeps a wallpaper's settings by its folder, and stale ones can silence a new drawing */
    static File fresh(File in, String title) {
        String safe = title.replaceAll("[<>:\"/\\\\|?*\\p{Cntrl}]", "_").replaceAll("[. ]+$", "");
        safe = "Kinseam " + (safe.length() > 80 ? safe.substring(0, 80).trim() : safe);
        File f = new File(in, safe);
        for (int i = 2; f.exists(); i++) {
            f = new File(in, safe + " " + i);
        }
        return f;
    }

    // ------------------------------------------------------------------ asking

    /** File > Add to Wallpaper Engine... */
    static void open() {
        if (progress != null) {
            Object[] ways = {"Carry on", "Make another too", "Stop making it"};
            int w = JOptionPane.showOptionDialog(Alchemy.window, progress + ".\nYou can go on drawing meanwhile.", "Wallpapers", JOptionPane.DEFAULT_OPTION,
                    JOptionPane.PLAIN_MESSAGE, null, ways, ways[0]);
            if (w == 2) {
                cancel();
            }
            if (w != 1) {
                return;
            }
        }
        final File we = projects();
        boolean drawn = !Alchemy.canvas.shapes.isEmpty();
        final JRadioButton now = new JRadioButton("What is on the canvas now", drawn), saved = new JRadioButton("Saved drawings (the SVGs in a show's folder; choose one or more)", !drawn);
        now.setEnabled(drawn);
        ButtonGroup g = new ButtonGroup();
        g.add(now);
        g.add(saved);
        final JTextField title = new JTextField(P.get("title", ""), 28);
        final JCheckBox glow = new JCheckBox("A soft glow around bright colours", P.getBoolean("glow", true));
        final JLabel sign = new JLabel();
        final File[] signature = {P.get("signature", "").length() == 0 ? null : new File(P.get("signature", ""))};
        final Runnable tell = new Runnable() {
            public void run() {
                sign.setText("Signature: " + (signature[0] == null ? "none" : signature[0].isFile() ? signature[0].getName() : signature[0].getName() + " (not found)"));
            }
        };
        tell.run();
        JButton pick = new JButton("Choose..."), none = new JButton("None");
        pick.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                File[] f = choose("Your signature: a PNG with a clear background", "PNG (*.png)", "png", false);
                if (f != null) {
                    signature[0] = f[0];
                    tell.run();
                }
            }
        });
        none.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                signature[0] = null;
                tell.run();
            }
        });
        JPanel p = new JPanel(new GridLayout(0, 1, 0, 4));
        p.add(now);
        p.add(saved);
        JPanel t = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        t.add(new JLabel("Title:  "));
        t.add(title);
        p.add(t);
        p.add(glow);
        JPanel s = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        s.add(sign);
        s.add(pick);
        s.add(none);
        p.add(s);
        p.add(new JLabel(we == null ? "Wallpaper Engine isn't on this computer: you choose where the folder goes." : "It takes a few minutes, in the background. You can go on drawing."));
        Object[] ways = {we == null ? "Choose a folder..." : "Add to Wallpaper Engine", "Cancel"};
        if (JOptionPane.showOptionDialog(Alchemy.window, p, "Add to Wallpaper Engine", JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, ways, ways[0]) != 0) {
            return;
        }
        File[] from = null;
        if (saved.isSelected() && (from = choose("Saved drawings (SVG)", "SVG (*.svg)", "svg", true)) == null) {
            return;
        }
        File to = we;
        if (we == null) {
            if (!AlcFileChooser.ready()) {
                return;
            }
            AlcFileChooser fc = new AlcFileChooser(Alchemy.preferences.exportDirectory);
            fc.setFileSelectionMode(AlcFileChooser.DIRECTORIES_ONLY);
            fc.setDialogTitle("Where to put the wallpaper");
            if (fc.showOpenDialog(Alchemy.window) != AlcFileChooser.APPROVE_OPTION) {
                return;
            }
            to = fc.getSelectedFile();
        }
        P.put("title", from == null ? title.getText().trim() : P.get("title", ""));
        P.putBoolean("glow", glow.isSelected());
        P.put("signature", signature[0] == null ? "" : signature[0].getPath());
        start(from, title.getText().trim(), glow.isSelected() ? GLOW : 0, signature[0], to, we != null);
    }

    private static File[] choose(String title, String kind, String end, boolean several) {
        if (!AlcFileChooser.ready()) {
            return null;
        }
        AlcFileChooser fc = new AlcFileChooser(Alchemy.preferences.exportDirectory);
        fc.setDialogTitle(title);
        fc.setFileFilter(new FileNameExtensionFilter(kind, end));
        fc.setMultiSelectionEnabled(several);
        if (fc.showOpenDialog(Alchemy.window) != AlcFileChooser.APPROVE_OPTION) {
            return null;
        }
        return several && fc.getSelectedFiles().length > 0 ? fc.getSelectedFiles() : new File[]{fc.getSelectedFile()};
    }

    /** from: saved drawings, or null for the canvas as it is. The Swing thread */
    static void start(File[] from, String title, double glow, File signature, File to, boolean listed) {
        List<Job> jobs = new ArrayList<Job>();
        for (int i = 0; i < (from == null ? 1 : from.length); i++) {
            Job j = new Job();
            j.glow = glow;
            j.signature = signature;
            j.folder = to;
            j.listed = listed;
            try {
                if (from == null) {
                    AlcLivingDrawing d = AlcLiving.get().drawing();
                    if (Alchemy.canvas.shapes.isEmpty() && d.puppet == null) {
                        AlcNote.say("There is nothing on the canvas to make a wallpaper of");
                        return;
                    }
                    j.drawing = File.createTempFile("kinseam-wallpaper", ".svg");
                    j.ours = true;
                    if (!AlcLiving.write(d, new byte[0], j.drawing)) {
                        j.drawing.delete();
                        AlcNote.say("Nothing on the canvas can be played again, so it can't be a wallpaper");
                        return;
                    }
                } else {
                    j.drawing = from[i];
                    if (AlcLiving.read(from[i]) == null) {
                        AlcNote.warn(from[i].getName() + " holds only the picture, not how it was drawn: no wallpaper");
                        continue;
                    }
                }
            } catch (Exception e) {
                AlcProblem.note("Could not read the drawing for a wallpaper", from == null ? null : from[i], e, "No wallpaper was made");
                continue;
            }
            String name = from == null ? "Untitled" : from[i].getName().replaceFirst("\\.[^.]*$", "").replaceAll("\\s+", " ");
            j.title = title.length() == 0 || from != null && from.length > 1 ? name : title;
            jobs.add(j);
        }
        for (final Job j : jobs) {
            synchronized (running) {
                waiting++;
                stop = false;
            }
            QUEUE.execute(new Runnable() {
                public void run() {
                    make(j);
                }
            });
        }
        if (!jobs.isEmpty()) {
            AlcNote.say(jobs.size() == 1 ? "Making the wallpaper in the background: keep drawing" : "Making " + jobs.size() + " wallpapers in the background: keep drawing");
        }
    }

    static void cancel() {
        synchronized (running) {
            stop = true;
            for (Process p : running) {
                p.destroyForcibly();
            }
        }
    }

    // ------------------------------------------------------------------ making

    /** how many helpers at once: a show may be running on this computer */
    static int helpers(int cores) {
        return Math.max(1, Math.min(3, (cores - 2) / 4));
    }

    private static void show(String s) {
        progress = s;
        SwingUtilities.invokeLater(new Runnable() {
            public void run() {
                if (item != null) {
                    item.setText(progress == null ? "Add to Wallpaper Engine..." : progress + "...");
                }
            }
        });
    }

    private static void make(final Job j) {
        File dir = null;
        ExecutorService pool = Executors.newFixedThreadPool(helpers(Runtime.getRuntime().availableProcessors()), quiet("Kinseam wallpaper helper"));
        try {
            if (stopped()) {
                last = "stopped";
                return;
            }
            dir = Files.createTempDirectory("kinseam-wallpaper").toFile();
            final File tmp = dir;
            final int[] done = {0};
            // names with accents or quotes can be lost on a Windows command line: helpers only get plain ones
            final File drawing = new File(tmp, "drawing.svg");
            Files.copy(j.drawing.toPath(), drawing.toPath());
            Files.write(new File(tmp, "title.txt").toPath(), j.title.getBytes(StandardCharsets.UTF_8));
            show("Making \"" + j.title + "\": 0 of " + (SOUNDS.length + 1));
            List<Future<Object>> all = new ArrayList<Future<Object>>();
            for (int k = 0; k < SOUNDS.length; k++) {
                final int key = k;
                all.add(pool.submit(new java.util.concurrent.Callable<Object>() {
                    public Object call() throws Exception {
                        helper("AlcWallpaperBake", "listening to " + SOUNDS[key], new File(tmp, "log." + key), "1500m", drawing.getPath(),
                                new File(tmp, "raw." + key).getPath(), "" + SECONDS, "" + FPS, "" + key);
                        synchronized (done) {
                            show("Making \"" + j.title + "\": " + ++done[0] + " of " + (SOUNDS.length + 1));
                        }
                        return null;
                    }
                }));
            }
            for (Future<Object> f : all) {
                f.get();
            }
            List<String> a = new ArrayList<String>(java.util.Arrays.asList(new File(tmp, "raw").getPath(), new File(tmp, "out").getPath(), new File(tmp, "title.txt").getPath(), "1", "" + j.glow));
            if (j.signature != null && j.signature.isFile()) {
                File sign = new File(tmp, "signature.png");
                Files.copy(j.signature.toPath(), sign.toPath());
                a.add(sign.getPath());
            }
            helper("AlcWallpaperPack", "writing it", new File(tmp, "log.pack"), "3g", a.toArray(new String[0]));
            File out = fresh(j.folder, j.title);
            if (!out.mkdirs()) {
                throw new IOException("the folder can't be made: " + out);
            }
            // project.json last: Wallpaper Engine lists a folder by it, so it is never listed half made
            for (String f : new String[]{"index.html", "preview.jpg", "project.json"}) {
                Files.copy(new File(new File(tmp, "out"), f).toPath(), new File(out, f).toPath());
            }
            last = "made " + out.getPath();
            say(j.listed ? "\"Kinseam - " + j.title + "\" is in Wallpaper Engine's Installed list" : "The wallpaper is in " + out.getPath(), false);
        } catch (Exception e) {
            Throwable why = e instanceof java.util.concurrent.ExecutionException && e.getCause() != null ? e.getCause() : e;
            last = stopped() ? "stopped" : "failed: " + why.getMessage();
            if (!stopped()) {
                why.printStackTrace();
                say("The wallpaper \"" + j.title + "\" was not made: " + why.getMessage(), true);
            }
        } finally {
            pool.shutdownNow();
            synchronized (running) {
                for (Process p : running) {
                    p.destroyForcibly();
                }
                waiting--;
            }
            if (j.ours) {
                j.drawing.delete();
            }
            try {
                pool.awaitTermination(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            clear(dir);
            show(null);
        }
    }

    /** our own temporary folder, one level deep */
    private static void clear(File dir) {
        File[] in = dir == null ? null : dir.listFiles();
        if (in != null) {
            for (File f : in) {
                clear(f);
            }
        }
        if (dir != null) {
            dir.delete();
        }
    }

    private static boolean stopped() {
        synchronized (running) {
            return stop;
        }
    }

    private static void say(final String text, final boolean problem) {
        SwingUtilities.invokeLater(new Runnable() {
            public void run() {
                if (problem) {
                    AlcNote.problem(text);
                } else {
                    AlcNote.say(text);
                }
            }
        });
    }

    /** the Java this Kinseam runs on, with a class of its own, and nothing of the artist's: see Alchemy.HELPER */
    static List<String> command(String what, String memory, String... args) throws Exception {
        String bin = System.getProperty("java.home") + File.separator + "bin" + File.separator;
        boolean windows = new File(bin + "javaw.exe").isFile();
        List<String> c = new ArrayList<String>(java.util.Arrays.asList(bin + (windows ? "javaw.exe" : "java"),
                "--enable-native-access=ALL-UNNAMED", "--add-opens", "java.base/java.lang=ALL-UNNAMED",
                "-Xmx" + memory, "-XX:+UseSerialGC", "-XX:ActiveProcessorCount=2", "-Djava.library.path=lib", "-Dkinseam.helper=true",
                "-Djava.util.prefs.PreferencesFactory=org.alchemy.core.AlcHelperPrefs", "-Dkinseam.gpu=false", "-Dkinseam.noFrameLog=true",
                "-Dfile.encoding=UTF-8", "-Dsun.jnu.encoding=UTF-8", "-cp"));
        c.add(new File(AlcWallpaper.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getPath());
        c.add("org.alchemy.core." + what);
        c.addAll(java.util.Arrays.asList(args));
        return c;
    }

    private static void helper(String what, String doing, File log, String memory, String... args) throws Exception {
        Process p;
        synchronized (running) {
            if (stop) {
                throw new IOException("stopped");
            }
            if (!hooked) {
                hooked = true;
                Runtime.getRuntime().addShutdownHook(new Thread("Kinseam wallpaper helpers") {
                    @Override
                    public void run() {
                        cancel();
                    }
                });
            }
            p = new ProcessBuilder(command(what, memory, args)).directory(new File(System.getProperty("user.dir", "."))).redirectErrorStream(true).redirectOutput(log).start();
            running.add(p);
        }
        try {
            p.getOutputStream().close();
            if (!p.waitFor(60, TimeUnit.MINUTES)) {
                throw new IOException("it took over an hour (" + doing + ")");
            }
            String said = log.isFile() ? new String(Files.readAllBytes(log.toPath()), StandardCharsets.UTF_8) : "";
            if (p.exitValue() != 0) {
                System.err.println("Kinseam wallpaper, " + doing + ":\n" + (said.length() > 4000 ? said.substring(said.length() - 4000) : said));
                throw new IOException(said.contains("OutOfMemoryError") ? "the drawing is too big for it (" + doing + ")" : "its helper stopped while " + doing + " (kinseam-err.txt says more)");
            }
            System.out.println("Kinseam wallpaper, " + doing + ": " + said.trim().replaceAll("(?s).*\\n(?=[^\\n]*\\n[^\\n]*$)", "").replace('\n', ' '));
        } finally {
            p.destroyForcibly();
            synchronized (running) {
                running.remove(p);
            }
        }
    }
}
