/*
 * Kinseam - a live drawing instrument, mended from Alchemy
 * Copyright (C) 2026 the Kinseam contributors. GPL v3 or later (see LICENSE.md).
 */
package org.alchemy.mcp;

import java.io.File;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Adds the Kinseam MCP server to Claude Desktop's settings (or takes it out), and turns on
 * Kinseam's "Let Claude Control Kinseam" for this install. Used by the installer:
 *
 *   java -cp Kinseam.jar org.alchemy.mcp.Setup install   [--dir <Kinseam folder>]
 *   java -cp Kinseam.jar org.alchemy.mcp.Setup uninstall [--dir <Kinseam folder>]
 *   java -cp Kinseam.jar org.alchemy.mcp.Setup show
 *
 * Every Claude Desktop settings file found is updated (a backup is kept beside it as
 * claude_desktop_config.json.kinseam-backup). Claude Desktop must be restarted to pick it up.
 */
public final class Setup {

    static final String NAME = "kinseam";
    private static final Charset UTF8 = Charset.forName("UTF-8");

    public static void main(String[] args) throws Exception {
        String act = args.length > 0 ? args[0] : "show";
        File dir = KinseamMcp.jarFolder();
        for (int i = 0; i + 1 < args.length; i++) {
            if (args[i].equals("--dir")) {
                dir = new File(args[i + 1]);
            }
        }
        dir = dir.getAbsoluteFile();
        List<File> configs = configs();
        if (act.equals("show")) {
            System.out.println("Kinseam folder: " + dir);
            System.out.println("Claude Desktop settings found: " + (configs.isEmpty() ? "none" : ""));
            for (File f : configs) {
                System.out.println("  " + f + (hasEntry(f) ? "  (Kinseam MCP is in it)" : ""));
            }
            System.out.println("Entry: " + Json.pretty(entry(dir)));
            return;
        }
        boolean install = act.equals("install");
        if (configs.isEmpty() && install) {
            configs.add(defaultConfig());
        }
        int changed = 0;
        for (File f : configs) {
            try {
                if (update(f, install ? entry(dir) : null)) {
                    changed++;
                    System.out.println((install ? "Added Kinseam MCP to " : "Removed Kinseam MCP from ") + f);
                }
            } catch (Exception e) {
                System.err.println("Could not update " + f + ": " + e.getMessage());
            }
        }
        File flag = new File(new File(dir, "mcp"), "enabled");
        if (install) {
            flag.getParentFile().mkdirs();
            java.nio.file.Files.write(flag.toPath(), "Made by the installer: Kinseam starts with 'Let Claude Control Kinseam' on.\n".getBytes(UTF8));
        } else {
            flag.delete();
            new File(new File(dir, "mcp"), "token.txt").delete();
            new File(new File(dir, "mcp"), "port.txt").delete();
            new File(dir, "mcp").delete();
        }
        System.out.println(changed == 0 ? "Nothing to change." : "Restart Claude Desktop to " + (install ? "use" : "drop") + " it.");
    }

    /** The command Claude runs: the Java that came with Kinseam if there is one */
    static Map<String, Object> entry(File dir) {
        boolean win = System.getProperty("os.name").toLowerCase().contains("win");
        File runtime = new File(dir, "runtime" + File.separator + "bin" + File.separator + (win ? "java.exe" : "java"));
        File own = new File(System.getProperty("java.home"), "bin" + File.separator + (win ? "java.exe" : "java"));
        String java = runtime.exists() ? runtime.getPath() : own.getPath();
        return Json.obj("command", java,
                "args", Json.arr("-Dfile.encoding=UTF-8", "-cp", new File(dir, "Kinseam.jar").getPath(), "org.alchemy.mcp.KinseamMcp", "--dir", dir.getPath()));
    }

    /** Claude Desktop's settings files on this computer (all the places different versions keep them) */
    static List<File> configs() {
        List<File> out = new ArrayList<File>();
        String home = System.getProperty("user.home");
        String appData = System.getenv("APPDATA"), local = System.getenv("LOCALAPPDATA");
        List<File> candidates = new ArrayList<File>();
        if (appData != null) {
            candidates.add(new File(appData, "Claude/claude_desktop_config.json"));
        }
        if (local != null) {
            File[] data = new File(local, "Claude-Data").listFiles();
            if (data != null) {
                for (File d : data) {
                    candidates.add(new File(d, "claude_desktop_config.json"));
                }
            }
            File[] pk = new File(local, "Packages").listFiles();
            if (pk != null) {
                for (File d : pk) {
                    if (d.getName().startsWith("Claude_") || d.getName().startsWith("AnthropicPBC.Claude")) {
                        candidates.add(new File(d, "LocalCache/Roaming/Claude/claude_desktop_config.json"));
                    }
                }
            }
        }
        candidates.add(new File(home, "Library/Application Support/Claude/claude_desktop_config.json"));
        candidates.add(new File(home, ".config/Claude/claude_desktop_config.json"));
        for (File f : candidates) {
            if (f.isFile() && !out.contains(f)) {
                out.add(f);
            }
        }
        return out;
    }

    static File defaultConfig() {
        String appData = System.getenv("APPDATA");
        String home = System.getProperty("user.home");
        if (appData != null) {
            return new File(appData, "Claude/claude_desktop_config.json");
        }
        if (System.getProperty("os.name").toLowerCase().contains("mac")) {
            return new File(home, "Library/Application Support/Claude/claude_desktop_config.json");
        }
        return new File(home, ".config/Claude/claude_desktop_config.json");
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> read(File f) throws Exception {
        if (!f.exists()) {
            return new LinkedHashMap<String, Object>();
        }
        String s = new String(java.nio.file.Files.readAllBytes(f.toPath()), UTF8);
        if (s.length() > 0 && s.charAt(0) == (char) 0xFEFF) {
            s = s.substring(1);
        }
        if (s.trim().length() == 0) {
            return new LinkedHashMap<String, Object>();
        }
        Object o = Json.parse(s);
        if (!(o instanceof Map)) {
            throw new IllegalStateException("not a JSON object");
        }
        return (Map<String, Object>) o;
    }

    @SuppressWarnings("unchecked")
    static boolean hasEntry(File f) {
        try {
            Object s = read(f).get("mcpServers");
            return s instanceof Map && ((Map<String, Object>) s).containsKey(NAME);
        } catch (Exception e) {
            return false;
        }
    }

    /** Put the entry in (or take it out when entry is null); true if the file changed */
    @SuppressWarnings("unchecked")
    static boolean update(File f, Map<String, Object> entry) throws Exception {
        Map<String, Object> cfg = read(f);   // throws if the file isn't valid JSON: then it is left alone
        Object s = cfg.get("mcpServers");
        Map<String, Object> servers = s instanceof Map ? (Map<String, Object>) s : new LinkedHashMap<String, Object>();
        if (entry == null) {
            if (!servers.containsKey(NAME)) {
                return false;
            }
            servers.remove(NAME);
        } else {
            if (Json.write(entry).equals(Json.write(servers.get(NAME)))) {
                return false;
            }
            servers.put(NAME, entry);
        }
        cfg.put("mcpServers", servers);
        if (f.exists()) {
            java.nio.file.Files.copy(f.toPath(), new File(f.getPath() + ".kinseam-backup").toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } else {
            f.getParentFile().mkdirs();
        }
        File tmp = new File(f.getPath() + ".kinseam-tmp");
        java.nio.file.Files.write(tmp.toPath(), Json.pretty(cfg).getBytes(UTF8));
        java.nio.file.Files.move(tmp.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        return true;
    }
}
