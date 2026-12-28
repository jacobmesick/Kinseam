/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Sets: a whole show in one file
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.prefs.Preferences;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * A set (.kset) is a zip holding a whole show: the songs, the scenes, the clips, and the settings that
 * make the show yours, the Brush Lab brushes with the stamps and textures they draw with (MIDI map, modulation, brush presets, Reactions, each brush's music
 * settings, echo brushes, drop and scene defaults). Save one to carry the show to another
 * computer or to share a toolkit. Opening a set first saves what you have now as a backup set,
 * so nothing is lost.
 *
 * Inside: set.txt (what it is), show-list.txt (the Show List), Songs/*.kinseam, Scenes/*.kscene, Clips/*.kclip, Brushes/, Pictures/, Art/, and settings.txt with one
 * line per setting: node, sub node, key, value (tab separated, escaped). Only the nodes below
 * are ever read back, and file names may not leave their folder.
 */
public final class AlcSets {

    public static final String EXT = ".kset";
    static final String MAGIC = "Kinseam set 1";
    /** the settings nodes a set holds, under org/alchemy */
    static final String[] NODES = {"midimap", "midimap-source", "modulation", "presets", "reactions",
        "music", "echoes", "sections", "scenes", "palettes", "player", "motion", "clips"};
    private static final long MAX_ENTRY = 256L << 20;   // 256 MB: songs can be long
    private static final int KEEP_BACKUPS = 20;

    private AlcSets() {
    }

    // ------------------------------------------------------------------ folders

    /** The Sets folder, next to Kinseam */
    public static File folder() {
        File f = new File("Sets");
        if (!f.isDirectory()) {
            f.mkdirs();
        }
        return f;
    }

    static File backups() {
        File f = new File(folder(), "Backups");
        if (!f.isDirectory()) {
            f.mkdirs();
        }
        return f;
    }

    static String safe(String s) {
        String t = s == null ? "" : s.replaceAll("[\\\\/:*?\"<>|\\r\\n\\t]", " ").trim();
        if (t.toLowerCase().endsWith(EXT)) {
            t = t.substring(0, t.length() - EXT.length()).trim();
        }
        return t.length() == 0 ? "My set" : t;
    }

    public static File fileFor(String name) {
        return new File(folder(), safe(name) + EXT);
    }

    /** The sets in the Sets folder, by name */
    public static List<String> names() {
        List<String> out = new ArrayList<String>();
        File[] fs = folder().listFiles();
        if (fs != null) {
            Arrays.sort(fs);
            for (File f : fs) {
                if (f.isFile() && f.getName().toLowerCase().endsWith(EXT)) {
                    out.add(f.getName().substring(0, f.getName().length() - EXT.length()));
                }
            }
        }
        return out;
    }

    /** A name from the Sets folder, or a path to a .kset anywhere */
    public static File find(String nameOrPath) {
        File f = new File(nameOrPath);
        if (f.isFile()) {
            return f;
        }
        f = fileFor(nameOrPath);
        if (f.isFile()) {
            return f;
        }
        for (String n : names()) {
            if (n.equalsIgnoreCase(safe(nameOrPath))) {
                return fileFor(n);
            }
        }
        throw new AlcControl.Oops("No set called " + nameOrPath + " in the Sets folder");
    }

    // ------------------------------------------------------------------ what a set holds

    /** What is inside a set file, read without changing anything */
    public static final class Contents {

        public String name = "", saved = "";
        public final Map<String, byte[]> songs = new LinkedHashMap<String, byte[]>();
        public final Map<String, byte[]> scenes = new LinkedHashMap<String, byte[]>();
        public final Map<String, byte[]> clips = new LinkedHashMap<String, byte[]>();
        /** the Brush Lab brushes the artist made, by file name, and their pictures */
        public final Map<String, byte[]> brushes = new LinkedHashMap<String, byte[]>();
        public final Map<String, byte[]> pictures = new LinkedHashMap<String, byte[]>();
        /** the stamp and texture files those brushes draw with, by path (Art/shapes/..., Art/textures/...) */
        public final Map<String, byte[]> art = new LinkedHashMap<String, byte[]>();
        /** the Show List, or null in a set from before there was one */
        public List<String> showList;
        /** node -> lines of sub \t key \t value */
        public final Map<String, List<String[]>> settings = new LinkedHashMap<String, List<String[]>>();

        int count(String node) {
            List<String[]> l = settings.get(node);
            return l == null ? 0 : l.size();
        }

        int subNodes(String node) {
            java.util.Set<String> s = new java.util.HashSet<String>();
            List<String[]> l = settings.get(node);
            if (l != null) {
                for (String[] r : l) {
                    if (r[0].length() > 0) {
                        int slash = r[0].indexOf('/');
                        s.add(slash < 0 ? r[0] : r[0].substring(0, slash));
                    }
                }
            }
            return s.size();
        }

        /** One line for people: what opening this set brings */
        public String summary() {
            StringBuilder b = new StringBuilder();
            b.append(plural(songs.size(), "song")).append(", ").append(plural(scenes.size(), "scene"));
            if (!clips.isEmpty()) {
                b.append(", ").append(plural(clips.size(), "clip"));
            }
            if (!brushes.isEmpty()) {
                b.append(", ").append(plural(brushes.size(), "Brush Lab brush", "Brush Lab brushes"));
            }
            if (showList != null && !showList.isEmpty()) {
                b.append(", a Show List of ").append(showList.size());
            }
            b.append(", ").append(plural(count("midimap"), "MIDI mapping"));
            b.append(", ").append(plural(count("modulation"), "modulated slider"));
            b.append(", presets for ").append(plural(subNodes("presets"), "brush", "brushes"));
            b.append(", Reactions for ").append(plural(subNodes("reactions"), "brush", "brushes"));
            if (count("echoes") > 0) {
                b.append(", echo brushes");
            }
            if (count("motion") > 0) {
                b.append(", Motion settings");
            }
            return b.toString();
        }
    }

    private static String plural(int n, String one) {
        return plural(n, one, one + "s");
    }

    private static String plural(int n, String one, String many) {
        return n + " " + (n == 1 ? one : many);
    }

    // ------------------------------------------------------------------ save

    /** Save everything that makes the show into a set file */
    public static File save(File f, String name) throws IOException {
        f.getAbsoluteFile().getParentFile().mkdirs();
        File tmp = new File(f.getPath() + ".part");
        int songs = 0, scenes = 0, clips = 0;
        ZipOutputStream z = new ZipOutputStream(new FileOutputStream(tmp));
        try {
            songs = addFolder(z, "Songs/", AlcSongs.folder(), AlcSongs.EXT);
            scenes = addFolder(z, "Scenes/", AlcScenes.folder(), AlcScenes.EXT);
            clips = addFolder(z, "Clips/", AlcClip.folder(), AlcClip.EXT);
            addBrushes(z);
            StringBuilder s = new StringBuilder();
            Preferences root = Preferences.userRoot().node("org/alchemy");
            for (String n : NODES) {
                s.append("#node\t").append(n).append('\n');
                dump(root.node(n), "", n, s);
            }
            put(z, "show-list.txt", AlcShowList.text(AlcShowList.get().keys()));
            put(z, "settings.txt", s.toString().getBytes("UTF-8"));
            String head = MAGIC + "\nname=" + clean(name) + "\nsaved="
                    + new SimpleDateFormat("yyyy-MM-dd HH:mm").format(new Date())
                    + "\nsongs=" + songs + "\nscenes=" + scenes + "\nclips=" + clips + "\n";
            put(z, "set.txt", head.getBytes("UTF-8"));
        } finally {
            z.close();
        }
        if (f.exists() && !f.delete()) {
            tmp.delete();
            throw new IOException("Couldn't replace " + f.getName() + " (is it open somewhere else?)");
        }
        if (!tmp.renameTo(f)) {
            throw new IOException("Couldn't write " + f.getName());
        }
        return f;
    }

    /** the artist's own brushes, their pictures, and the stamps and textures they name */
    private static void addBrushes(ZipOutputStream z) throws IOException {
        StringBuilder all = new StringBuilder();
        List<File> files = AlcRecipes.brushFiles();
        java.util.Collections.sort(files);
        for (File f : files) {
            byte[] data = read(new FileInputStream(f), MAX_ENTRY);
            put(z, "Brushes/" + f.getName(), data);
            all.append(new String(data, "UTF-8")).append('\n');
        }
        if (files.isEmpty()) {
            return;
        }
        addFolder(z, "Pictures/", AlcBrushPictures.folder(), ".png");
        String text = all.toString();
        for (String s : AlcStamps.files()) {
            addArt(z, "shapes/" + s, new File("shapes", s), text.contains(s));
        }
        for (String dir : new String[]{"grain", "fill"}) {
            File[] fs = new File("textures", dir).listFiles();
            if (fs != null) {
                Arrays.sort(fs);
                for (File f : fs) {
                    addArt(z, "textures/" + dir + "/" + f.getName(), f, text.contains(f.getName()));
                }
            }
        }
    }

    private static void addArt(ZipOutputStream z, String path, File f, boolean used) throws IOException {
        if (used && f.isFile() && artFile("Art/" + path) != null) {
            put(z, "Art/" + path, read(new FileInputStream(f), MAX_ENTRY));
        }
    }

    /** where a stamp or texture in a set goes, or null: only pictures and drawings, only inside those folders */
    static File artFile(String n) {
        String l = n.toLowerCase(java.util.Locale.ROOT);
        if (!n.startsWith("Art/shapes/") && !n.startsWith("Art/textures/grain/") && !n.startsWith("Art/textures/fill/")
                || !l.matches(".*[^/]\\.(svg|pdf|png|jpg|jpeg)") || n.matches(".*[:*?\"<>|\\\\\\p{Cntrl}].*")) {
            return null;
        }
        for (String part : n.split("/", -1)) {
            if (part.length() == 0 || part.startsWith(".") || part.endsWith(".") || part.endsWith(" ")) {
                return null;
            }
        }
        return new File(n.substring(4).replace('/', File.separatorChar));
    }

    private static int addFolder(ZipOutputStream z, String prefix, File dir, String ext) throws IOException {
        int n = 0;
        File[] fs = dir.listFiles();
        if (fs != null) {
            Arrays.sort(fs);
            for (File f : fs) {
                if (f.isFile() && f.getName().toLowerCase().endsWith(ext)) {
                    put(z, prefix + f.getName(), read(new FileInputStream(f), MAX_ENTRY));
                    n++;
                }
            }
        }
        return n;
    }

    private static void dump(Preferences p, String sub, String node, StringBuilder out) {
        try {
            String[] keys = p.keys();
            Arrays.sort(keys);
            for (String k : keys) {
                String v = p.get(k, null);
                if (v != null) {
                    out.append(esc(node)).append('\t').append(esc(sub)).append('\t').append(esc(k)).append('\t').append(esc(v)).append('\n');
                }
            }
            String[] kids = p.childrenNames();
            Arrays.sort(kids);
            for (String c : kids) {
                dump(p.node(c), sub.length() == 0 ? c : sub + "/" + c, node, out);
            }
        } catch (Exception ex) {
            System.err.println("Kinseam sets: " + ex.getMessage());
        }
    }

    private static void put(ZipOutputStream z, String name, byte[] data) throws IOException {
        z.putNextEntry(new ZipEntry(name));
        z.write(data);
        z.closeEntry();
    }

    // ------------------------------------------------------------------ read

    /** Read a set file (nothing changes yet) */
    public static Contents read(File f) throws IOException {
        Contents c = new Contents();
        boolean ok = false;
        ZipInputStream z = new ZipInputStream(new FileInputStream(f));
        try {
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                String n = e.getName().replace('\\', '/');
                if (e.isDirectory()) {
                    continue;
                }
                if (n.equals("set.txt")) {
                    for (String line : new String(read(z, 1 << 16), "UTF-8").split("\n")) {
                        line = line.trim();
                        if (line.equals(MAGIC)) {
                            ok = true;
                        } else if (line.startsWith("name=")) {
                            c.name = line.substring(5);
                        } else if (line.startsWith("saved=")) {
                            c.saved = line.substring(6);
                        }
                    }
                } else if (AlcRecipes.isBrushFile(n) && plainFile(n, "Brushes/", "brush")) {
                    c.brushes.put(n.substring(8), read(z, MAX_ENTRY));
                } else if (plainFile(n, "Pictures/", ".png")) {
                    c.pictures.put(n.substring(9), read(z, MAX_ENTRY));
                } else if (artFile(n) != null) {
                    c.art.put(n, read(z, MAX_ENTRY));
                } else if (n.equals("show-list.txt")) {
                    c.showList = AlcShowList.parse(read(z, 1 << 20));
                } else if (n.equals("settings.txt")) {
                    readSettings(new String(read(z, 64 << 20), "UTF-8"), c);
                } else if (plainFile(n, "Songs/", AlcSongs.EXT)) {
                    c.songs.put(n.substring(6), read(z, MAX_ENTRY));
                } else if (plainFile(n, "Scenes/", AlcScenes.EXT)) {
                    c.scenes.put(n.substring(7), read(z, MAX_ENTRY));
                } else if (plainFile(n, "Clips/", AlcClip.EXT)) {
                    c.clips.put(n.substring(6), read(z, MAX_ENTRY));
                }
                // anything else is ignored
            }
        } catch (java.util.zip.ZipException ex) {
            throw new IOException(f.getName() + " isn't a Kinseam set (" + ex.getMessage() + ")");
        } finally {
            z.close();
        }
        if (!ok) {
            throw new IOException(f.getName() + " isn't a Kinseam set");
        }
        if (c.name.length() == 0) {
            c.name = safe(f.getName());
        }
        return c;
    }

    /** "Songs/name.kinseam": straight inside the folder, nothing that could climb out */
    static boolean plainFile(String n, String prefix, String ext) {
        if (!n.startsWith(prefix) || !n.toLowerCase().endsWith(ext)) {
            return false;
        }
        String f = n.substring(prefix.length());
        return f.length() > ext.length() && f.indexOf('/') < 0 && f.indexOf(':') < 0
                && !f.startsWith(".") && !f.contains("..");
    }

    private static void readSettings(String text, Contents c) {
        List<String> allowed = Arrays.asList(NODES);
        for (String line : text.split("\n")) {
            if (line.startsWith("#node\t")) {
                String n = line.substring(6).trim();
                if (allowed.contains(n) && !c.settings.containsKey(n)) {
                    c.settings.put(n, new ArrayList<String[]>());
                }
                continue;
            }
            String[] f = line.split("\t", -1);
            if (f.length != 4) {
                continue;
            }
            String node = unesc(f[0]), sub = unesc(f[1]);
            if (!allowed.contains(node) || !plainSub(sub)) {
                continue;
            }
            List<String[]> l = c.settings.get(node);
            if (l == null) {
                l = new ArrayList<String[]>();
                c.settings.put(node, l);
            }
            l.add(new String[]{sub, unesc(f[2]), unesc(f[3])});
        }
    }

    /** a sub node path that stays inside its node */
    private static boolean plainSub(String sub) {
        if (sub.length() == 0) {
            return true;
        }
        if (sub.startsWith("/") || sub.endsWith("/") || sub.contains("//") || sub.length() > 400) {
            return false;
        }
        for (String part : sub.split("/")) {
            if (part.equals(".") || part.equals("..") || part.length() > Preferences.MAX_NAME_LENGTH) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ open

    /**
     * Open a set. Saves the current setup as a backup set first. replace = the set's maps take
     * the place of yours (MIDI, modulation, presets...); otherwise they are added, and the set
     * wins where both have the same thing. Songs, scenes and clips are always added (a file with the
     * same name is replaced - it is in the backup). Returns the backup file.
     */
    public static File open(Contents c, boolean replace) throws IOException {
        if (AlcStageLock.isOn()) {
            throw new AlcControl.Oops("Stage Lock is on: opening a set is blocked (File > Stage Lock)");
        }
        if (Alchemy.canvas != null && Alchemy.canvas.isPenDownNow()) {
            throw new AlcControl.Oops("Lift the pen first");
        }
        File backup = new File(backups(), new SimpleDateFormat("yyyy-MM-dd HHmmss").format(new Date())
                + " before " + safe(c.name) + EXT);
        save(backup, "Backup before " + c.name);
        prune();

        AlcScenes.get().stop();
        AlcEchoes.get().flush();
        for (Map.Entry<String, byte[]> e : c.songs.entrySet()) {
            write(new File(AlcSongs.folder(), e.getKey()), e.getValue());
        }
        for (Map.Entry<String, byte[]> e : c.scenes.entrySet()) {
            write(new File(AlcScenes.folder(), e.getKey()), e.getValue());
        }
        for (Map.Entry<String, byte[]> e : c.clips.entrySet()) {
            write(new File(AlcClip.folder(), e.getKey()), e.getValue());
        }
        for (Map.Entry<String, byte[]> e : c.art.entrySet()) {
            File f = artFile(e.getKey());
            if (f != null && !f.exists() && (f.getParentFile().isDirectory() || f.getParentFile().mkdirs())) {
                write(f, e.getValue());   // (one that is there stays: other brushes draw with it)
            }
        }
        AlcStamps.reload();
        if (!c.pictures.isEmpty() && (AlcBrushPictures.folder().isDirectory() || AlcBrushPictures.folder().mkdirs())) {
            for (Map.Entry<String, byte[]> e : c.pictures.entrySet()) {
                write(new File(AlcBrushPictures.folder(), e.getKey()), e.getValue());
            }
        }
        for (Map.Entry<String, byte[]> e : c.brushes.entrySet()) {
            try {
                AlcRecipes.bring(e.getKey(), e.getValue());
            } catch (RuntimeException ex) {
                System.err.println("Kinseam sets: the brush " + e.getKey() + " couldn't be read - " + ex);
            }
        }
        Preferences root = Preferences.userRoot().node("org/alchemy");
        for (Map.Entry<String, List<String[]>> e : c.settings.entrySet()) {
            Preferences node = root.node(e.getKey());
            if (replace) {
                wipe(node);
            }
            for (String[] r : e.getValue()) {
                try {
                    Preferences p = r[0].length() == 0 ? node : node.node(r[0]);
                    p.put(r[1], r[2]);
                } catch (IllegalArgumentException ex) {
                    // a key or value too long for the Preferences store: skip it
                }
            }
        }
        try {
            root.flush();
        } catch (Exception ex) {
        }
        reloadEverything();
        if (c.showList != null && (replace || !c.showList.isEmpty())) {
            AlcShowList.get().replace(c.showList);
        }
        return backup;
    }

    /** Empty a node and its children, keeping the nodes (live code holds on to them) */
    private static void wipe(Preferences p) {
        try {
            for (String c : p.childrenNames()) {
                wipe(p.node(c));
            }
            p.clear();
        } catch (Exception ex) {
            System.err.println("Kinseam sets: " + ex.getMessage());
        }
    }

    /** Everything that keeps settings in memory reads them again */
    static void reloadEverything() {
        AlcMidiMap.get().reload();
        AlcModulation.get().reload();
        AlcReactions.get().reload();
        AlcMusic.reloadAll();
        AlcEchoes.get().reload();
        AlcMotion.get().reload();
        AlcAudioSections.get().setFast(Preferences.userRoot().node("org/alchemy/sections").getBoolean("fast", false));
        AlcScenesWindow.refreshIfOpen();
        AlcClipsWindow.refreshIfOpen();
        AlcPlayer.get().reload();
        AlcPalettes.changed();   // brushes with a Colours list (Silk Ribbon) refresh it
    }

    private static void prune() {
        File[] fs = backups().listFiles();
        if (fs == null || fs.length <= KEEP_BACKUPS) {
            return;
        }
        Arrays.sort(fs);   // names start with the date: oldest first
        for (int i = 0; i < fs.length - KEEP_BACKUPS; i++) {
            if (fs[i].getName().endsWith(EXT)) {
                fs[i].delete();
            }
        }
    }

    // ------------------------------------------------------------------ little helpers

    private static void write(File f, byte[] data) throws IOException {
        FileOutputStream o = new FileOutputStream(f);
        try {
            o.write(data);
        } finally {
            o.close();
        }
    }

    private static byte[] read(InputStream in, long max) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        long total = 0;
        int n;
        try {
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > max) {
                    throw new IOException("A file in the set is too big");
                }
                b.write(buf, 0, n);
            }
        } finally {
            if (!(in instanceof ZipInputStream)) {
                in.close();
            }
        }
        return b.toByteArray();
    }

    private static String clean(String s) {
        return s == null ? "" : s.replace('\n', ' ').replace('\r', ' ');
    }

    static String esc(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '\\': b.append("\\\\"); break;
                case '\t': b.append("\\t"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                default: b.append(ch);
            }
        }
        return b.toString();
    }

    static String unesc(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\\' && i + 1 < s.length()) {
                char nx = s.charAt(++i);
                b.append(nx == 't' ? '\t' : nx == 'n' ? '\n' : nx == 'r' ? '\r' : nx);
            } else {
                b.append(ch);
            }
        }
        return b.toString();
    }
}
