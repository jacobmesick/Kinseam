/*
 * Kinseam - a live drawing instrument, mended from Alchemy
 * Copyright (C) 2026 the Kinseam contributors. GPL v3 or later (see LICENSE.md).
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.RandomAccessFile;
import java.io.Writer;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.Charset;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.prefs.Preferences;
import javax.swing.AbstractButton;
import javax.swing.JComboBox;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import org.alchemy.mcp.Json;

/**
 * Kinseam: lets Claude (or any MCP client) control Kinseam through the Kinseam MCP server
 * (org.alchemy.mcp.KinseamMcp). Listens on 127.0.0.1 only, and every request must carry the key
 * kept in the "mcp" folder beside Kinseam.jar, so only programs on this computer that can read
 * that folder can use it. Off unless turned on (Help > Let Claude Control Kinseam), the
 * installer's "Claude MCP" option, or -Dkinseam.mcp=true.
 *
 * Protocol: one JSON request per line {"token":..,"tool":..,"args":{..}}, one JSON reply per line
 * {"content":[..],"isError":bool} (MCP tool-result shape).
 */
public final class AlcControl {

    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/mcp");
    static final int DEFAULT_PORT = 47821;
    private static ServerSocket server;
    private static String token;
    private static volatile boolean greeted;
    private static final Charset UTF8 = Charset.forName("UTF-8");

    private AlcControl() {
    }

    /** The folder holding the key and port (beside Kinseam.jar / the working folder) */
    public static File folder() {
        return new File(System.getProperty("user.dir"), "mcp");
    }

    public static boolean isEnabled() {
        if (Boolean.getBoolean("kinseam.mcp")) {
            return true;
        }
        // the installer's "Claude MCP" option leaves mcp/enabled; the menu's choice wins after that
        return PREFS.getBoolean("enabled", new File(folder(), "enabled").exists());
    }

    public static boolean isRunning() {
        return server != null && !server.isClosed();
    }

    public static void setEnabled(boolean on) {
        PREFS.putBoolean("enabled", on);
        if (on) {
            start();
        } else {
            stop();
        }
    }

    /** Called once Kinseam's window is up */
    static void startUp() {
        if (isEnabled()) {
            start();
        }
    }

    static synchronized void start() {
        if (isRunning()) {
            return;
        }
        try {
            File dir = folder();
            dir.mkdirs();
            File keyFile = new File(dir, "token.txt");
            token = keyFile.exists() ? new String(java.nio.file.Files.readAllBytes(keyFile.toPath()), UTF8).trim() : "";
            if (token.length() < 32) {
                byte[] b = new byte[24];
                new SecureRandom().nextBytes(b);
                StringBuilder sb = new StringBuilder();
                for (byte x : b) {
                    sb.append(String.format("%02x", x & 0xff));
                }
                token = sb.toString();
                java.nio.file.Files.write(keyFile.toPath(), token.getBytes(UTF8));
            }
            int port = Integer.getInteger("kinseam.mcpPort", PREFS.getInt("port", DEFAULT_PORT));
            InetAddress local = InetAddress.getByName("127.0.0.1");
            try {
                server = new ServerSocket(port, 8, local);
            } catch (java.io.IOException busy) {
                server = new ServerSocket(0, 8, local);   // another Kinseam has the usual port
            }
            java.nio.file.Files.write(new File(dir, "port.txt").toPath(), String.valueOf(server.getLocalPort()).getBytes(UTF8));
            Thread t = new Thread(new Runnable() {

                public void run() {
                    acceptLoop();
                }
            }, "Kinseam MCP");
            t.setDaemon(true);
            t.start();
            System.out.println("Kinseam MCP: listening on 127.0.0.1:" + server.getLocalPort());
        } catch (Exception e) {
            System.err.println("Kinseam MCP could not start: " + e);
        }
    }

    static synchronized void stop() {
        try {
            if (server != null) {
                server.close();
            }
        } catch (Exception ignore) {
        }
        server = null;
        new File(folder(), "port.txt").delete();
    }

    private static void acceptLoop() {
        ServerSocket s = server;
        while (s != null && !s.isClosed()) {
            try {
                final Socket c = s.accept();
                Thread t = new Thread(new Runnable() {

                    public void run() {
                        serve(c);
                    }
                }, "Kinseam MCP client");
                t.setDaemon(true);
                t.start();
            } catch (Exception e) {
                if (s.isClosed()) {
                    return;
                }
            }
        }
    }

    private static void serve(Socket c) {
        try {
            c.setSoTimeout(0);
            BufferedReader in = new BufferedReader(new InputStreamReader(c.getInputStream(), UTF8));
            Writer out = new OutputStreamWriter(c.getOutputStream(), UTF8);
            String line;
            while ((line = in.readLine()) != null) {
                if (line.trim().length() == 0) {
                    continue;
                }
                Map<String, Object> reply;
                try {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> req = (Map<String, Object>) Json.parse(line);
                    if (!token.equals(req.get("token"))) {
                        reply = error("Wrong key: the Kinseam MCP server and this Kinseam don't match. Restart Claude so it reads the key in " + folder());
                    } else {
                        @SuppressWarnings("unchecked")
                        Map<String, Object> args = req.get("args") instanceof Map ? (Map<String, Object>) req.get("args") : new LinkedHashMap<String, Object>();
                        reply = call(String.valueOf(req.get("tool")), args);
                    }
                } catch (Throwable t) {
                    reply = error("Kinseam couldn't do that: " + t);
                }
                out.write(Json.write(reply));
                out.write("\n");
                out.flush();
            }
        } catch (Exception ignore) {
        } finally {
            try {
                c.close();
            } catch (Exception ignore) {
            }
        }
    }

    // ------------------------------------------------------------ results

    static Map<String, Object> text(Object v) {
        String s = v instanceof String ? (String) v : Json.pretty(v);
        return Json.obj("content", Json.arr(Json.obj("type", "text", "text", s)), "isError", Boolean.FALSE);
    }

    static Map<String, Object> error(String msg) {
        return Json.obj("content", Json.arr(Json.obj("type", "text", "text", msg)), "isError", Boolean.TRUE);
    }

    /** Thrown for a mistake in the request: becomes an error result */
    static final class Oops extends RuntimeException {

        Oops(String m) {
            super(m);
        }
    }

    // ------------------------------------------------------------ dispatch

    /** Run a tool. Drawing runs here (it paces itself); everything else on the Swing thread. */
    static Map<String, Object> call(final String tool, final Map<String, Object> a) throws Exception {
        if (!greeted) {
            greeted = true;
            SwingUtilities.invokeLater(new Runnable() {

                public void run() {
                    if (Alchemy.window != null) {
                        AlcMidiMap.toast(Alchemy.window.getContentPane(), "Claude is connected to Kinseam");
                    }
                }
            });
        }
        try {
            if (tool.equals("draw_stroke")) {
                return drawStroke(a);
            }
            if (tool.equals("draw_shape")) {
                return drawShape(a);
            }
            if (tool.equals("brush_cost")) {
                return text(brushCost(a));   // probes watch test strokes for seconds: not on the Swing thread
            }
            if (tool.equals("replay")) {
                return text(replay(a));   // starts ffmpeg and waits for saves: not on the Swing thread
            }
            final Object[] box = new Object[1];
            final Throwable[] err = new Throwable[1];
            final java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(1);
            SwingUtilities.invokeLater(new Runnable() {

                public void run() {
                    try {
                        box[0] = onSwing(tool, a);
                    } catch (Throwable t) {
                        err[0] = t;
                    } finally {
                        done.countDown();
                    }
                }
            });
            if (!done.await(60, java.util.concurrent.TimeUnit.SECONDS)) {
                return error("Kinseam is busy: a window that needs an answer (a dialog) may be open on its screen. "
                        + "Ask the person to close it; the command will finish then.");
            }
            if (err[0] != null) {
                throw err[0] instanceof Exception ? (Exception) err[0] : new RuntimeException(err[0]);
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> r = (Map<String, Object>) box[0];
            return r;
        } catch (Oops o) {
            return error(o.getMessage());
        } catch (java.lang.reflect.InvocationTargetException e) {
            Throwable t = e.getCause();
            return error(t instanceof Oops ? t.getMessage() : "Kinseam couldn't do that: " + t);
        }
    }

    private static Map<String, Object> onSwing(String tool, Map<String, Object> a) throws Exception {
        if (tool.equals("kinseam_status")) {
            return text(status());
        } else if (tool.equals("list_brushes")) {
            return text(brushes());
        } else if (tool.equals("select_brush")) {
            // Kinseam: a brush by its exact name (a recipe brush too), else the closest module name
            AlcBrushEntries.Entry e = AlcBrushEntries.find(str(a, "name", null));
            String v = a.get("variation") == null ? null : String.valueOf(a.get("variation"));
            if (e != null && e.isRecipe()) {
                AlcBrushEntries.select(e);
                return text("Brush: " + e.name() + " (a Brush Lab brush)" + variation(v));
            }
            int i = find(Alchemy.plugins.creates, str(a, "name", null), "brush");
            Alchemy.toolBar.selectCreate(i);
            return text("Brush: " + Alchemy.plugins.creates[i].getName()
                    + (AlcBrushEntries.LAB.equals(Alchemy.plugins.creates[i].getName()) ? variation(v) : ""));
        } else if (tool.equals("set_affect")) {
            int i = find(Alchemy.plugins.affects, str(a, "name", null), "affect");
            boolean on = bool(a, "on", true);
            if (Alchemy.plugins.currentAffects[i] != on) {
                Alchemy.toolBar.setAffect(i, on);
            }
            return text(Alchemy.plugins.affects[i].getName() + (Alchemy.plugins.currentAffects[i] ? " is on" : " is off"));
        } else if (tool.equals("list_controls")) {
            return text(controls(opt(a, "brush"), opt(a, "filter")));
        } else if (tool.equals("set_control")) {
            return text(setControl(str(a, "key", null), a.get("value")));
        } else if (tool.equals("set_colors")) {
            return text(setColors(a));
        } else if (tool.equals("set_pen")) {
            return text(setPen(a));
        } else if (tool.equals("clear_canvas")) {
            Alchemy.canvas.clear();
            return text("Canvas cleared (Undo brings it back).");
        } else if (tool.equals("undo") || tool.equals("redo")) {
            int n = (int) num(a, "steps", 1);
            int done = 0;
            for (int k = 0; k < n; k++) {
                if (tool.equals("undo") ? !AlcHistory.canUndo() : !AlcHistory.canRedo()) {
                    break;
                }
                if (tool.equals("undo")) {
                    AlcHistory.undo();
                } else {
                    AlcHistory.redo();
                }
                done++;
            }
            return text((tool.equals("undo") ? "Undid " : "Redid ") + done + " step" + (done == 1 ? "" : "s")
                    + ". Can undo: " + AlcHistory.canUndo() + ", can redo: " + AlcHistory.canRedo());
        } else if (tool.equals("history")) {
            // Kinseam: the History window's list, and its click (jump to a step)
            if ("jump".equals(str(a, "action", "list"))) {
                int to = (int) num(a, "to", -1);
                if (to < 0 || to > AlcHistory.steps().size()) {
                    throw new Oops("to must be 0 (the start) to " + AlcHistory.steps().size() + " (the newest step)");
                }
                AlcHistory.jumpTo(to);
            }
            StringBuilder b = new StringBuilder("{\"done\":" + AlcHistory.done() + ",\"steps\":[");
            java.util.List<AlcHistory.Step> st = AlcHistory.steps();
            for (int i = 0; i < st.size(); i++) {
                b.append(i == 0 ? "" : ",").append("{\"name\":\"").append(st.get(i).name.replace("\"", "'"))
                        .append("\",\"undone\":").append(st.get(i).undone).append('}');
            }
            return text(b.append("]}").toString());
        } else if (tool.equals("hold")) {
            // Kinseam: Hold - brush and variation changes from Scenes and Songs wait while on
            if (a != null && a.get("on") != null) {
                AlcHold.setHeld(bool(a, "on", false));
            }
            return text("{\"held\":" + AlcHold.held() + ",\"waiting\":" + AlcHold.waiting() + "}");
        } else if (tool.equals("freeze")) {
            AlcLive.get().freeze();
            return text("Frozen: the strokes keep their look and stop moving.");
        } else if (tool.equals("screenshot")) {
            return screenshot(a);
        } else if (tool.equals("spout")) {
            return text(spout(a));
        } else if (tool.equals("effects")) {
            return text(effects(a));
        } else if (tool.equals("audio_status")) {
            return text(audio(bool(a, "spectrum", false)));
        } else if (tool.equals("audio_setup")) {
            return text(audioSetup(a));
        } else if (tool.equals("tempo")) {
            return text(tempo(a));
        } else if (tool.equals("songs")) {
            return text(songs(a));
        } else if (tool.equals("canvas_file")) {
            return text(canvasFile(a));
        } else if (tool.equals("brush_presets")) {
            return text(presets(a));
        } else if (tool.equals("brush_lab")) {
            return text("help".equals(a.get("action")) ? AlcToolHelp.of(tool, a.get("topic") == null ? null : str(a, "topic", null)) : brushLab(a));
        } else if (tool.equals("list_menu")) {
            return text(menu(opt(a, "filter")));
        } else if (tool.equals("layout")) {
            return text(layout(a));
        } else if (tool.equals("run_menu")) {
            return text(runMenu(str(a, "path", null)));
        } else if (tool.equals("midi_mappings")) {
            return text(midi(a));
        } else if (tool.equals("sets")) {
            return text(sets(a));
        } else if (tool.equals("echoes")) {
            return text(echoes(a));
        } else if (tool.equals("motion")) {
            return text(motion(a));
        } else if (tool.equals("puppet")) {
            return text("help".equals(a.get("action")) ? AlcToolHelp.of(tool, a.get("topic") == null ? null : str(a, "topic", null)) : AlcPuppetControl.run(a));
        } else if (tool.equals("scenes")) {
            return text(scenes(a));
        } else if (tool.equals("clips")) {
            return text(clips(a));
        } else if (tool.equals("player")) {
            return text(player(a));
        } else if (tool.equals("modulation")) {
            return text(modulation(a));
        } else if (tool.equals("performance")) {
            return text(performance(a));
        } else if (tool.equals("show_list")) {
            return text(showList(a));
        } else if (tool.equals("read_log")) {
            if (str(a, "which", "log").equals("selftest")) {
                return text(AlcSelfTest.run());
            }
            return text(readLog(str(a, "which", "log"), (int) num(a, "lines", 80)));
        } else if (tool.equals("show_panel")) {
            return text(showPanel(str(a, "panel", null), bool(a, "show", true), a.containsKey("inside") ? Boolean.valueOf(bool(a, "inside", false)) : null));
        } else if (tool.equals("render_video")) {
            return text(renderVideo(a));
        } else if (tool.equals("canvas_size")) {
            return text(canvasSize(a));
        } else if (tool.equals("background_image")) {
            return text(background(a));
        }
        throw new Oops("Kinseam doesn't know the tool \"" + tool + "\" (an older Kinseam? update it with Help > Install update).");
    }

    // ------------------------------------------------------------ argument helpers

    /** what a node brush's save says: what it holds, and what is wrong with it */
    static String savedNodes(AlcRecipe r) {
        StringBuilder b = new StringBuilder("Saved " + r.name + " (" + r.graph.nodes.size() + " nodes, " + r.graph.layers().size()
                + (r.graph.layers().size() == 1 ? " layer) to " : " layers) to ")
                + new java.io.File(AlcRecipes.folder(), r.name + ".nodebrush").getPath() + ".");
        for (String p : r.graph.problems()) {
            b.append('\n').append(p);
        }
        for (AlcGraph.Node n : r.graph.nodes) {
            if (AlcNodes.SVG.equals(n.type) && n.drawing == null) {
                b.append('\n').append(n.id).append(": this My SVG has no drawing, so it draws nothing. Give it svg lines, or choose a file in the Brush Lab.");
            }
        }
        return b.toString();
    }

    /** a drawing of more text than this is one line in what brush_lab get answers */
    private static final int LONG_DRAWING = 4000;
    private static final java.util.regex.Pattern KEPT = java.util.regex.Pattern.compile("svg (\\S+) kept [0-9]+ lines? from (.+)");

    /** A brush's text with a line in place of each long drawing: svg d kept 301 lines from Lace */
    static String brief(String text, String name) {
        Map<String, int[]> size = new LinkedHashMap<String, int[]>();   // node: lines, characters
        String[] lines = text.split("\n", -1);
        for (String l : lines) {
            if (l.startsWith("svg ")) {
                String id = l.split(" ", 3)[1];
                int[] n = size.containsKey(id) ? size.get(id) : new int[2];
                n[0]++;
                n[1] += l.length() + 1;
                size.put(id, n);
            }
        }
        StringBuilder b = new StringBuilder();
        java.util.Set<String> done = new java.util.HashSet<String>();
        for (int i = 0; i < lines.length; i++) {
            String id = lines[i].startsWith("svg ") ? lines[i].split(" ", 3)[1] : null;
            if (id == null || size.get(id)[1] <= LONG_DRAWING) {
                b.append(lines[i]).append(i < lines.length - 1 ? "\n" : "");
            } else if (done.add(id)) {
                b.append("svg ").append(id).append(" kept ").append(size.get(id)[0]).append(" lines from ").append(name).append('\n');
            }
        }
        return b.toString();
    }

    /** The text with the drawings that brief() left out put back, from the brush they are in */
    static String whole(String text) {
        if (!text.contains(" kept ")) {
            return text;
        }
        StringBuilder b = new StringBuilder();
        String[] lines = text.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            java.util.regex.Matcher m = KEPT.matcher(lines[i].trim());
            if (!m.matches()) {
                b.append(lines[i]).append(i < lines.length - 1 ? "\n" : "");
                continue;
            }
            int n = b.length();
            AlcRecipe r = AlcRecipes.names().contains(m.group(2)) ? AlcRecipes.get(m.group(2)) : null;
            for (String l : r == null ? new String[0] : r.write().split("\n")) {
                if (l.startsWith("svg " + m.group(1) + " ")) {
                    b.append(l).append('\n');
                }
            }
            if (b.length() == n) {
                throw new Oops("Nothing was saved: " + m.group(2) + " has no drawing in a node called " + m.group(1)
                        + ". Get the brush again with full = true for all of its svg lines.");
            }
        }
        return b.toString();
    }

    /** brush_lab: the Brush Lab brush's recipes */
    private static Object brushLab(Map<String, Object> a) throws Exception {
        String action = str(a, "action", null), name = opt(a, "name");
        if (action.equals("where")) {   // for the live tests: where things are on the screen
            AlcBrushLabWindow lw = AlcBrushLabWindow.shown();
            return lw == null ? new LinkedHashMap<String, Object>() : lw.where();
        }
        if (action.equals("edit")) {
            AlcPlugins p = Alchemy.plugins;
            AlcModule m = p.currentCreate >= 0 && p.currentCreate < p.creates.length ? p.creates[p.currentCreate] : null;
            AlcBrushLabWindow.openFor(m);
            AlcBrushLabWindow lw = AlcBrushLabWindow.shown();
            boolean brush = lw != null && AlcBrushLabWindow.BRUSH.equals(lw.view());
            List<Object> sl = new ArrayList<Object>();
            if (brush) {
                sl.addAll(lw.brushView().sliderNames());
            }
            return Json.obj("view", brush ? "brush" : "recipe", "brush", m == null ? "" : m.getName(),
                    "recipe", brush ? "" : AlcRecipes.current(), "sliders", sl);
        } else if (action.equals("wire") || action.equals("unwire") || action.equals("save_preset")) {
            AlcBrushLabWindow lw = AlcBrushLabWindow.shown();
            if (lw == null || !AlcBrushLabWindow.BRUSH.equals(lw.view()) || lw.brushView().module() == null) {
                throw new Oops("Open a brush first: select_brush, then brush_lab edit.");
            }
            AlcBrushEditView v = lw.brushView();
            if (action.equals("save_preset")) {
                if (name == null) {
                    throw new Oops("Missing \"name\".");
                }
                AlcPresets.save(v.module(), name);
                return "Saved preset " + name + " of " + v.module().getName() + " (settings and music wires).";
            }
            String key = str(a, "key", null);
            if (!v.sliderNames().contains(key)) {
                throw new Oops(v.module().getName() + " has no slider " + key + ". Its sliders: " + v.sliderNames());
            }
            String full = AlcBrushEditView.key(v.module(), key);
            if (action.equals("unwire")) {
                AlcModulation.get().remove(full);
                v.refresh();
                return "Took the wire off " + full + ".";
            }
            String src = str(a, "source", "Bass");
            AlcModulation.get().set(full, src, (int) num(a, "depth", 40), (int) num(a, "smooth", 20));
            v.refresh();
            return "Wired " + full + " to " + src + ".";
        }
        if (action.equals("list")) {
            StringBuilder b = new StringBuilder("Brush Lab recipes (current: " + AlcRecipes.current() + "):");
            for (String n : AlcRecipes.names()) {
                AlcRecipe r = AlcRecipes.get(n);
                b.append("\n- ").append(n).append(r != null && r.graph != null ? " (nodes)" : "").append(AlcRecipes.isBuiltIn(n) ? " (built in)" : AlcRecipes.hasBuiltIn(n) ? " (your version of a built-in)" : "");
            }
            return b.toString();
        } else if (action.equals("nodes")) {
            return AlcNodes.describe();
        } else if (action.equals("open")) {
            AlcBrushLabWindow.open();
            return "Opened the Brush Lab window on " + AlcRecipes.current() + ".";
        } else if (action.equals("save")) {
            AlcRecipe r = AlcRecipe.parse(whole(str(a, "text", null)));
            if (name != null) {
                r.name = name;
            }
            AlcRecipes.save(r);
            if (r.graph != null) {
                return savedNodes(r);
            }
            return "Saved " + r.name + " (" + r.layers.length + (r.layers.length == 1 ? " layer, " : " layers, ") + r.wires.size()
                    + (r.wires.size() == 1 ? " wire)" : " wires)") + " to " + new java.io.File(AlcRecipes.folder(), r.name + ".brush").getPath() + ".";
        }
        if (name == null) {
            throw new Oops("Missing \"name\".");
        }
        if (!AlcRecipes.names().contains(name)) {
            throw new Oops("There's no recipe called " + name + ". brush_lab list shows them.");
        }
        if (action.equals("get")) {
            String text = AlcRecipes.get(name).write();
            return Boolean.TRUE.equals(a.get("full")) ? text : brief(text, name);
        } else if (action.equals("convert")) {
            AlcRecipe r = AlcRecipes.get(name);
            String why = AlcGraphConvert.why(r);
            if (why.length() > 0) {
                throw new Oops("Couldn't convert " + name + ". " + why);
            }
            AlcGraphConvert.Result to = AlcGraphConvert.convert(r, AlcGraphConvert.nameFor(name, AlcRecipes.names()));
            AlcRecipes.save(to.recipe);
            return savedNodes(to.recipe) + " " + name + " is as it was." + (to.left.isEmpty() ? "" : " Variations left behind (they change which parts or wires there are): " + to.left + ".");
        } else if (action.equals("picture")) {
            int n = AlcBrushPictures.make(name, true);
            return n == 0 ? "Couldn't draw a picture of " + name + "." : "Drew " + n + (n == 1 ? " picture" : " pictures")
                    + " of " + name + " (its Base and each variation) in " + AlcBrushPictures.folder().getPath() + ".";
        } else if (action.equals("delete")) {
            if (AlcRecipes.isBuiltIn(name)) {
                throw new Oops(name + " is built in and can't be deleted.");
            }
            AlcRecipes.delete(name);
            return "Deleted " + name + (AlcRecipes.hasBuiltIn(name) ? " (the built-in " + name + " is back)." : ".") + BIN;
        } else if (action.equals("use")) {
            int i = find(Alchemy.plugins.creates, "Brush Lab", "brush");
            Alchemy.toolBar.selectCreate(i);
            AlcRecipes.setCurrent(name);
            return "Brush: Brush Lab, recipe " + name + ".";
        }
        throw new Oops("Unknown action " + action + ": use list, get, save, nodes, convert, delete, use, open, edit, wire, unwire or save_preset.");
    }

    static String str(Map<String, Object> a, String k, String def) {
        Object v = a.get(k);
        if (v == null) {
            if (def == null) {
                throw new Oops("Missing \"" + k + "\".");
            }
            return def;
        }
        return String.valueOf(v);
    }

    /** An optional text argument, or null */
    static String opt(Map<String, Object> a, String k) {
        Object v = a.get(k);
        return v == null || String.valueOf(v).trim().length() == 0 ? null : String.valueOf(v);
    }

    static double num(Map<String, Object> a, String k, double def) {
        Object v = a.get(k);
        if (v instanceof Number) {
            return ((Number) v).doubleValue();
        }
        if (v instanceof String) {
            try {
                return Double.parseDouble(((String) v).trim());
            } catch (NumberFormatException e) {
                throw new Oops("\"" + k + "\" should be a number.");
            }
        }
        return def;
    }

    static boolean bool(Map<String, Object> a, String k, boolean def) {
        Object v = a.get(k);
        if (v instanceof Boolean) {
            return (Boolean) v;
        }
        if (v instanceof String) {
            return v.equals("true") || v.equals("1") || ((String) v).equalsIgnoreCase("on");
        }
        if (v instanceof Number) {
            return ((Number) v).doubleValue() != 0;
        }
        return def;
    }

    static String hex(Color c) {
        return String.format("#%06X", c.getRGB() & 0xffffff);
    }

    static Color color(String s) {
        String h = s.trim().replace("#", "");
        try {
            if (h.length() == 8) {
                long v = Long.parseLong(h, 16);
                return new Color((int) (v >> 8) & 0xffffff | (int) (v & 0xff) << 24, true);
            }
            return new Color(Integer.parseInt(h, 16));
        } catch (NumberFormatException e) {
            throw new Oops("\"" + s + "\" isn't a hex colour like #FF3300.");
        }
    }

    /** A brush/affect by name: exact, then starts-with, then contains (case-insensitive) */
    static int find(AlcModule[] mods, String name, String what) {
        String n = AlcRenames.current(name).trim().toLowerCase();
        for (int pass = 0; pass < 3; pass++) {
            for (int i = 0; i < mods.length; i++) {
                String m = mods[i].getName().toLowerCase();
                if (pass == 0 ? m.equals(n) : pass == 1 ? m.startsWith(n) : m.contains(n)) {
                    return i;
                }
            }
        }
        StringBuilder b = new StringBuilder();
        for (AlcModule m : mods) {
            b.append(b.length() > 0 ? ", " : "").append(m.getName());
        }
        throw new Oops("No " + what + " called \"" + name + "\". There are: " + b);
    }

    // ------------------------------------------------------------ status

    static Map<String, Object> status() {
        AlcCanvas c = Alchemy.canvas;
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("running", true);
        m.put("stage_lock", AlcStageLock.isOn());
        m.put("kinseam_folder", System.getProperty("user.dir"));
        m.put("last_flash", AlcFlash.lastText);
        m.put("settings_window", AlcAllSettings.isOpen());
        m.put("setup_window", AlcSetupCheck.isOpen());   // what the last key or MIDI press said
        AlcBusy.Job job = AlcBusy.current();
        m.put("busy", job == null ? null : job.label());
        m.put("brush", Alchemy.plugins.creates[Alchemy.plugins.currentCreate].getName());
        if (AlcBrushEntries.LAB.equals(m.get("brush"))) {
            m.put("recipe", AlcRecipes.current());
        }
        List<Object> on = new ArrayList<Object>();
        for (int i = 0; i < Alchemy.plugins.affects.length; i++) {
            if (Alchemy.plugins.currentAffects[i]) {
                on.add(Alchemy.plugins.affects[i].getName());
            }
        }
        m.put("affects_on", on);
        m.put("color", hex(c.getColor()));
        m.put("alpha", c.getAlpha());
        m.put("blend", AlcBlend.KEYS[c.getBlend()]);
        m.put("alpha_locked", c.isAlphaLocked());
        m.put("second_color", hex(c.getSecondColor()));
        m.put("background", hex(c.getBackgroundColor()));
        m.put("line_width", c.getLineWidth());
        m.put("style", c.getStyle() == AlcConstants.STYLE_FILL ? "fill" : "stroke");
        m.put("draw", c.getDrawUnder() ? "under" : "over");
        m.put("shape_mode", AlcGeometry.KEYS[AlcGeometry.getMode()]);
        m.put("canvas", c.getWidth() + "x" + c.getHeight() + (AlcCanvasSize.fixed() == null ? " (fit window)" : " (fixed)"));
        m.put("strokes", c.shapes.size());
        try {
            java.awt.Point o = c.getLocationOnScreen();
            m.put("canvas_on_screen", Json.obj("x", o.x, "y", o.y));
        } catch (Exception e) {
            // not on screen
        }
        m.put("spout", AlcSpout.get().isOn() ? "on - " + AlcSpout.get().getStatus() : "off");
        m.put("effects", AlcGpuFx.on ? "on (" + AlcGpuFx.currentPreset() + ")" : "off");
        AlcAudio au = AlcAudio.get();
        m.put("music", Json.obj("input", au.getStatus(), "level", round(au.getLevel()), "bpm", round(AlcAudioClock.get().getBpm()), "beats", au.getBeatCount()));
        m.put("fps", round(AlcPerf.getRendersPerSecond()));
        m.put("ms_per_frame", round(AlcPerf.getMsPerRender()));
        m.put("can_undo", AlcHistory.canUndo());
        m.put("can_redo", AlcHistory.canRedo());
        AlcSongs s = AlcSongs.get();
        m.put("song", s.isRecording() ? "recording" : s.isPlaying() ? "playing " + (s.getPlaying() == null ? "" : s.getPlaying().title) : s.isArmed() ? "armed" : "idle");
        return m;
    }

    static double round(double v) {
        return Math.round(v * 100) / 100.0;
    }

    /** select_brush's variation for the Brush Lab brush now in use: what it draws, as text */
    private static String variation(String v) {
        if (v == null) {
            return "";
        }
        if (!"base".equalsIgnoreCase(v.trim()) && !AlcRecipes.variationNames(AlcRecipes.current()).contains(v.trim())) {
            throw new IllegalArgumentException("No variation " + v + " - " + AlcRecipes.current() + " has: Base"
                    + (AlcRecipes.variationNames(AlcRecipes.current()).isEmpty() ? "" : ", " + String.join(", ", AlcRecipes.variationNames(AlcRecipes.current()))));
        }
        AlcRecipes.setVariation(v.trim());
        return ", variation " + (AlcRecipes.variation().length() == 0 ? "Base" : AlcRecipes.variation());
    }

    static Map<String, Object> brushes() {
        List<Object> br = new ArrayList<Object>();
        AlcBrushEntries.Entry cur = AlcBrushEntries.current();
        for (AlcBrushEntries.Entry e : AlcBrushEntries.list()) {
            br.add(e.name() + (e.isRecipe() ? "  (Brush Lab)" : "") + (e.equals(cur) ? "  <- selected" : ""));
        }
        List<Object> af = new ArrayList<Object>();
        for (int i = 0; i < Alchemy.plugins.affects.length; i++) {
            af.add(Alchemy.plugins.affects[i].getName() + (Alchemy.plugins.currentAffects[i] ? "  (on)" : ""));
        }
        return Json.obj("brushes", br, "affects", af);
    }

    // ------------------------------------------------------------ controls

    /** A brush's controls exist once it has been set up: select it once, then go back */
    static void ensureLoaded(String moduleName) {
        for (int i = 0; i < Alchemy.plugins.creates.length; i++) {
            if (Alchemy.plugins.creates[i].getName().equalsIgnoreCase(moduleName) && !Alchemy.plugins.creates[i].getLoaded()) {
                final int back = Alchemy.plugins.currentCreate;
                final int ii = i;
                AlcHistory.quietly(new Runnable() {

                    public void run() {
                        Alchemy.toolBar.selectCreate(ii);
                        Alchemy.toolBar.selectCreate(back);
                    }
                });
            }
        }
        for (int i = 0; i < Alchemy.plugins.affects.length; i++) {
            if (Alchemy.plugins.affects[i].getName().equalsIgnoreCase(moduleName) && !Alchemy.plugins.affects[i].getLoaded()) {
                final int ii = i;
                AlcHistory.quietly(new Runnable() {

                    public void run() {
                        Alchemy.toolBar.setAffect(ii, true);
                        Alchemy.toolBar.setAffect(ii, false);
                    }
                });
            }
        }
    }

    /** Every control by key: the MIDI map's, plus each brush section's (lists aren't MIDI-mappable) */
    static Map<String, List<Component>> allControls() {
        Map<String, List<Component>> all = new java.util.TreeMap<String, List<Component>>(AlcMidiMap.get().components());
        for (AlcToolBarSubSection sec : AlcToolBarSubSection.all()) {
            if (sec.getModule() == null) {
                continue;
            }
            for (Component c : sec.getControls()) {
                String n = AlcMidiMap.name(c);
                if (n == null && c instanceof AlcSubComboBox) {
                    n = ((AlcSubComboBox) c).getTitle();
                }
                if (n == null) {
                    continue;
                }
                String key = sec.getModule().getName() + "/" + n;
                List<Component> l = all.get(key);
                if (l == null) {
                    l = new ArrayList<Component>();
                    all.put(key, l);
                }
                if (!l.contains(c)) {
                    l.add(c);
                }
            }
        }
        return all;
    }

    /** The live component for a key (the one on screen if there are copies) */
    static Component control(String key) {
        Map<String, List<Component>> all = allControls();
        List<Component> l = all.get(key);
        if (l == null) {
            for (Map.Entry<String, List<Component>> e : all.entrySet()) {
                if (e.getKey().equalsIgnoreCase(key)) {
                    l = e.getValue();
                    break;
                }
            }
        }
        if (l == null || l.isEmpty()) {
            return null;
        }
        for (Component c : l) {
            if (c.isShowing()) {
                return c;
            }
        }
        return l.get(0);
    }

    static Map<String, Object> describe(String key, Component c) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("key", key);
        if (!c.isEnabled()) {
            m.put("enabled", false);   // e.g. Brush Lab's Fill while the recipe sets its own
        }
        if (c instanceof AlcSubSlider) {
            AlcSubSlider s = (AlcSubSlider) c;
            m.put("type", "slider");
            m.put("value", s.getValue());
            m.put("min", s.getMin());
            m.put("max", s.getMax());
            AlcModulation.Binding mb = AlcModulation.get().get(key);
            if (mb != null) {
                m.put("modulated_by", mb.source + ", depth " + mb.depth + "%, smooth " + mb.smooth);
                m.put("home", AlcModulation.get().homeValue(key, s));
            }
        } else if (c instanceof JToggleButton) {
            m.put("type", "toggle");
            m.put("value", ((JToggleButton) c).isSelected());
        } else if (c instanceof AlcSubComboBox) {
            JComboBox box = ((AlcSubComboBox) c).getComboBox();
            m.put("type", "list");
            m.put("value", String.valueOf(box.getSelectedItem()));
            List<Object> opts = new ArrayList<Object>();
            for (int i = 0; i < box.getItemCount(); i++) {
                opts.add(String.valueOf(box.getItemAt(i)));
            }
            m.put("choices", opts);
        } else if (c instanceof AbstractButton) {
            m.put("type", "button");
        } else {
            m.put("type", c.getClass().getSimpleName());
        }
        if (c instanceof javax.swing.JComponent && ((javax.swing.JComponent) c).getToolTipText() != null) {
            String tip = ((javax.swing.JComponent) c).getToolTipText().replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").trim();
            if (tip.length() > 0) {
                m.put("help", tip.length() > 200 ? tip.substring(0, 200) + "..." : tip);
            }
        }
        Integer id = AlcMidiMap.get().getBinding(key);
        if (id != null) {
            m.put("midi", AlcMidi.describe(id));
        }
        return m;
    }

    static Object controls(String brush, String filter) {
        if (brush != null) {
            ensureLoaded(resolveModuleName(brush));
            brush = resolveModuleName(brush);
        }
        List<Object> out = new ArrayList<Object>();
        for (String key : allControls().keySet()) {
            if (brush != null && !key.toLowerCase().startsWith(brush.toLowerCase() + "/")
                    && !key.toLowerCase().startsWith(("Reactions " + brush).toLowerCase() + "/")) {
                continue;
            }
            if (filter != null && !key.toLowerCase().contains(filter.toLowerCase())) {
                continue;
            }
            Component c = control(key);
            if (c != null) {
                out.add(describe(key, c));
            }
        }
        if (out.isEmpty()) {
            return "No controls match. Brush controls appear once a brush has been loaded (give brush=...); "
                    + "Effects controls once the Effects panel has been opened (show_panel effects).";
        }
        return out;
    }

    static String resolveModuleName(String name) {
        try {
            return Alchemy.plugins.creates[find(Alchemy.plugins.creates, name, "brush")].getName();
        } catch (Oops o) {
            try {
                return Alchemy.plugins.affects[find(Alchemy.plugins.affects, name, "affect")].getName();
            } catch (Oops o2) {
                return name;   // Effects, Songs, Toolbar...
            }
        }
    }

    static Object setControl(String key, Object value) {
        Component c = control(key);
        if (c == null) {
            int slash = key.indexOf('/');
            if (slash > 0) {
                ensureLoaded(resolveModuleName(key.substring(0, slash)));
                c = control(key);
            }
        }
        if (c == null) {
            throw new Oops("No control \"" + key + "\". Use list_controls to see the keys.");
        }
        final Component comp = c;
        String v = String.valueOf(value);
        if (comp instanceof AlcSubSlider) {
            AlcSubSlider s = (AlcSubSlider) comp;
            int n;
            try {
                n = (int) Math.round(Double.parseDouble(v));
            } catch (NumberFormatException e) {
                throw new Oops(key + " is a slider: give a number from " + s.getMin() + " to " + s.getMax() + ".");
            }
            n = Math.max(s.getMin(), Math.min(s.getMax(), n));
            int before = s.getValue();
            s.setValue(n);
            recordSlider(key, s, before, n);
        } else if (comp instanceof JToggleButton) {
            JToggleButton b = (JToggleButton) comp;
            boolean want = v.equalsIgnoreCase("true") || v.equals("1") || v.equalsIgnoreCase("on") || v.equals("1.0");
            if (b.isSelected() != want) {
                b.doClick(0);
            }
        } else if (comp instanceof AlcSubComboBox) {
            AlcSubComboBox box = (AlcSubComboBox) comp;
            JComboBox jb = box.getComboBox();
            int idx = -1;
            for (int i = 0; i < jb.getItemCount(); i++) {
                if (String.valueOf(jb.getItemAt(i)).equalsIgnoreCase(v.trim())) {
                    idx = i;
                }
            }
            if (idx < 0) {
                try {
                    idx = (int) Math.round(Double.parseDouble(v));
                } catch (NumberFormatException ignore) {
                }
            }
            if (idx < 0 || idx >= jb.getItemCount()) {
                throw new Oops(key + " has no choice \"" + v + "\".");
            }
            box.selectByHand(idx);
        } else if (comp instanceof AbstractButton) {
            ((AbstractButton) comp).doClick(0);
        } else {
            throw new Oops(key + " can't be set from here.");
        }
        return describe(key, comp);
    }

    /** Sliders moved by hand record undo on release; record ours the same way */
    private static void recordSlider(String key, final AlcSubSlider s, final int before, final int after) {
        if (before == after) {
            return;
        }
        AlcHistory.setting(key, new Runnable() {

            public void run() {
                s.setValue(before);
            }
        }, new Runnable() {

            public void run() {
                s.setValue(after);
            }
        });
    }

    // ------------------------------------------------------------ colours and pen

    static Object sets(Map<String, Object> a) throws Exception {
        String act = str(a, "action", "list");
        if (act.equals("save")) {
            String name = AlcSets.safe(str(a, "name", null));
            java.io.File f = AlcSets.fileFor(name);
            if (f.exists() && !bool(a, "overwrite", false)) {
                throw new Oops("A set called " + name + " exists; pass overwrite true to replace it");
            }
            AlcSets.save(f, name);
            return "Saved " + f.getPath() + ": " + AlcSets.read(f).summary();
        } else if (act.equals("show")) {
            AlcSets.Contents c = AlcSets.read(AlcSets.find(str(a, "name", null)));
            return Json.obj("name", c.name, "saved", c.saved, "holds", c.summary(),
                    "songs", new ArrayList<String>(c.songs.keySet()), "scenes", new ArrayList<String>(c.scenes.keySet()),
                    "clips", new ArrayList<String>(c.clips.keySet()));
        } else if (act.equals("open")) {
            AlcSets.Contents c = AlcSets.read(AlcSets.find(str(a, "name", null)));
            String mode = str(a, "mode", "replace");
            java.io.File backup = AlcSets.open(c, !mode.toLowerCase().startsWith("a"));
            return "Opened " + c.name + " (" + c.summary() + "). The previous setup was saved as " + backup.getPath();
        } else if (!act.equals("list")) {
            throw new Oops("action is list, show, save or open");
        }
        return Json.obj("folder", AlcSets.folder().getAbsolutePath(), "sets", AlcSets.names());
    }

    static Object echoes(Map<String, Object> a) {
        AlcEchoes ec = AlcEchoes.get();
        if (a.get("slot") != null) {
            int i = (int) num(a, "slot", 1) - 1;
            if (i < 0 || i >= AlcEchoes.SLOTS) {
                throw new Oops("slot is 1 or 2");
            }
            AlcEchoes.Slot s = ec.slot(i);
            String brush = a.get("brush") == null ? s.brush : str(a, "brush", "");
            if (brush.length() > 0 && !brush.equalsIgnoreCase("none")) {
                brush = Alchemy.plugins.creates[find(Alchemy.plugins.creates, brush, "brush")].getName();
            } else {
                brush = "";
            }
            int delay = s.delay;
            if (a.get("when") != null) {
                String w = str(a, "when", "Live");
                delay = -1;
                for (int k = 0; k < AlcEchoes.DELAY_NAMES.length; k++) {
                    if (AlcEchoes.DELAY_NAMES[k].toLowerCase().startsWith(w.toLowerCase())) {
                        delay = k;
                    }
                }
                if (delay < 0) {
                    throw new Oops("when is one of Live, 1/16, 1/8, 1/4, 1/2");
                }
            }
            ec.set(i, brush, (int) num(a, "dx", s.dx), (int) num(a, "dy", s.dy), delay);
        }
        if (a.get("on") != null) {
            ec.setOn(bool(a, "on", false));
        }
        return ec.describe();
    }

    /** Motion: style, speeds, Breathe, centre and Tunnel fog; reports every setting */
    static Object motion(Map<String, Object> a) {
        AlcMotion mo = AlcMotion.get();
        AlcMotionMath.Settings s = mo.settings();
        if (a.get("style") != null) {
            s.style = pick(AlcMotionMath.STYLES, str(a, "style", ""), "style");
        }
        if (a.get("centre") != null) {
            s.centre = pick(AlcMotionMath.CENTRES, str(a, "centre", ""), "centre");
        }
        s.spin = AlcMotionMath.clamp((int) num(a, "spin", s.spin), -100, 100);
        s.zoom = AlcMotionMath.clamp((int) num(a, "zoom", s.zoom), -100, 100);
        s.driftX = AlcMotionMath.clamp((int) num(a, "drift_x", s.driftX), -100, 100);
        s.driftY = AlcMotionMath.clamp((int) num(a, "drift_y", s.driftY), -100, 100);
        s.react = AlcMotionMath.clamp((int) num(a, "music", s.react), 0, 100);
        s.kick = AlcMotionMath.clamp((int) num(a, "kick", s.kick), 0, 100);
        s.fog = AlcMotionMath.clamp((int) num(a, "fog", s.fog), 0, 100);
        if (a.get("breathe") != null) {
            int b = (int) num(a, "breathe", 0);
            if (java.util.Arrays.binarySearch(AlcMotionMath.BREATHE_BARS, b) < 0) {
                throw new Oops("breathe is 0 (off), 1, 2, 4 or 8 bars");
            }
            s.breathe = b;
        }
        if (a.get("on") != null) {
            s.on = bool(a, "on", false);
        }
        mo.apply(s);
        s = mo.settings();
        Map<String, Object> r = new LinkedHashMap<String, Object>();
        r.put("on", s.on);
        r.put("style", AlcMotionMath.STYLES[s.style]);
        r.put("spin", s.spin);
        r.put("zoom", s.zoom);
        r.put("drift_x", s.driftX);
        r.put("drift_y", s.driftY);
        r.put("music", s.react);
        r.put("kick", s.kick);
        r.put("breathe", s.breathe);
        r.put("centre", AlcMotionMath.CENTRES[s.centre]);
        r.put("fog", s.fog);
        return r;
    }

    /** index of name in names (case ignored, a start is enough) */
    private static int pick(String[] names, String name, String what) {
        for (int i = 0; i < names.length; i++) {
            if (names[i].equalsIgnoreCase(name)) {
                return i;
            }
        }
        for (int i = 0; i < names.length; i++) {
            if (name.length() > 0 && names[i].toLowerCase().startsWith(name.toLowerCase())) {
                return i;
            }
        }
        throw new Oops(what + " is one of " + java.util.Arrays.toString(names));
    }

    /** The Player: songs in an order, played from pads, auto-play, clear between songs */
    static Object player(Map<String, Object> a) throws Exception {
        AlcPlayer p = AlcPlayer.get();
        String act = str(a, "action", "list");
        if (act.equals("play")) {
            String f = str(a, "file", null);
            if (f == null) {
                throw new Oops("play needs file (a song's file name, from list)");
            }
            p.play(f);
        } else if (act.equals("next")) {
            p.next();
        } else if (act.equals("stop")) {
            p.stop();
        } else if (act.equals("clear")) {
            p.clear();
        } else if (act.equals("move")) {
            p.move((int) num(a, "from", -1), (int) num(a, "to", -1));
        } else if (act.equals("set")) {
            if (a.get("auto_play") != null) {
                p.setAutoPlay(bool(a, "auto_play", false));
            }
            if (a.get("clear_between") != null) {
                p.setClearBetween(bool(a, "clear_between", true));
            }
            if (a.get("style") != null) {
                p.setStyle(str(a, "style", AlcPlayer.STYLE_FADE));
            }
            if (a.get("fade_bars") != null) {
                p.setFadeBars((int) num(a, "fade_bars", 2));
            }
            if (a.get("loop") != null) {
                p.setLoop(bool(a, "loop", false));
            }
            if (a.get("skip") != null) {
                String f = str(a, "file", null);
                if (f == null) {
                    throw new Oops("skip needs file");
                }
                p.setSkipped(f, bool(a, "skip", false));
            }
        } else if (act.equals("show")) {
            if (bool(a, "show", true)) {
                AlcPlayerWindow.open();
            } else {
                AlcPlayerWindow.close();
            }
        } else if (!act.equals("list")) {
            throw new Oops("Unknown action \"" + act + "\": list, play, next, stop, clear, set, move or show.");
        }
        Map<String, AlcSongs.Song> songs = new java.util.HashMap<String, AlcSongs.Song>();
        for (AlcSongs.Song s : AlcSongs.library()) {
            String n = s.file.getName();
            songs.put(n.substring(0, n.length() - AlcSongs.EXT.length()), s);
        }
        List<Object> order = new ArrayList<Object>();
        java.util.Set<String> skipped = p.skipped();
        for (String f : p.order()) {
            AlcSongs.Song s = songs.get(f);
            Integer id = AlcMidiMap.get().getBinding(AlcPlayer.padKey(f));
            order.add(Json.obj("file", f, "title", s == null ? f : s.title, "length", s == null ? "" : s.lengthText(),
                    "skipped", skipped.contains(f), "pad", id == null ? "" : AlcMidi.describe(id)));
        }
        return Json.obj("order", order, "playing", p.playing(), "next", p.upNext(), "waiting", p.waiting(), "fading", p.fading(),
                "status", p.status(), "auto_play", p.isAutoPlay(), "clear_between", p.isClearBetween(), "style", p.getStyle(),
                "fade_bars", p.getFadeBars(), "loop", p.isLoop(), "bar_ms", Math.round(AlcAudioClock.get().periodMs(1)),
                "last_switch_bar_ms", p.lastSwitchBarMs(), "window_open", AlcPlayerWindow.isOpen(), "folder_reads", AlcPlayer.folderReads);
    }

    /** Kinseam Clips over MCP: list, record, stop, fire, delete */
    static Object clips(Map<String, Object> a) throws Exception {
        String act = str(a, "action", "list");
        AlcClips cl = AlcClips.get();
        if (act.equals("record")) {
            cl.startRecording();
            return cl.status();
        } else if (act.equals("stop")) {
            String name = str(a, "name", null);
            if (name == null || name.trim().length() == 0) {
                name = cl.freeName("Clip");
            }
            if (cl.isRecording() && AlcClips.exists(name) && !bool(a, "overwrite", false)) {
                throw new Oops("A clip called " + AlcClip.safe(name) + " exists; pass overwrite true to replace it (still recording)");
            }
            AlcClip c = cl.stopRecording(name);
            return c == null ? "Nothing was drawn: no clip saved" : "Saved clip " + c.name + ": " + c.strokes.size()
                    + (c.strokes.size() == 1 ? " stroke" : " strokes");
        } else if (act.equals("fire")) {
            String n = str(a, "name", null);
            AlcCanvas c = Alchemy.canvas;
            Object sp = a.get("speed");
            int speed = sp == null ? cl.getSpeed() : String.valueOf(sp).toLowerCase().startsWith("i") ? AlcClips.INSTANT
                    : (int) Math.round(Double.parseDouble(String.valueOf(sp)));
            int size = (int) num(a, "size", cl.getSize());
            if (a.get("x") == null && a.get("y") == null) {
                cl.fireAt(n, size, speed);
            } else {
                cl.fire(n, (float) (num(a, "x", 0.5) * c.getWidth()), (float) (num(a, "y", 0.5) * c.getHeight()), size, speed);
            }
            return cl.status();
        } else if (act.equals("delete")) {
            String n = str(a, "name", null);
            boolean had = AlcClip.names().contains(AlcClip.safe(n));
            cl.delete(n);
            return had ? "Deleted " + n + "." + BIN : "No clip called " + n;
        }
        List<Object> list = new ArrayList<Object>();
        for (String n : AlcClip.names()) {
            try {
                AlcClip c = AlcClip.load(n);
                list.add(Json.obj("name", c.name, "strokes", c.strokes.size(), "width", Math.round(c.w), "height", Math.round(c.h)));
            } catch (Exception ex) {
                list.add(Json.obj("name", n, "error", ex.getMessage()));
            }
        }
        return Json.obj("clips", list, "status", cl.status(), "recording", cl.isRecording(), "animating", cl.running(),
                "size", cl.getSize(), "speed", cl.getSpeed() >= AlcClips.INSTANT ? "instant" : String.valueOf(cl.getSpeed()),
                "playing", cl.describeRuns(), "folder", AlcClip.folder().getAbsolutePath());
    }

    static Object scenes(Map<String, Object> a) throws Exception {
        String act = str(a, "action", "list");
        AlcScenes sc = AlcScenes.get();
        if (act.equals("save")) {
            AlcScenes.Scene s = AlcScenes.capture(str(a, "name", null));
            AlcScenes.save(s);
            return "Saved " + AlcScenes.describe(s);
        } else if (act.equals("go")) {
            String sw = str(a, "switch_at", AlcScenes.SWITCH_NAMES[sc.getDefaultSwitch()]).toLowerCase();
            int at = sw.startsWith("s") ? 0 : sw.startsWith("e") ? 2 : 1;
            sc.go(str(a, "name", null), (int) num(a, "bars", sc.getDefaultBars()), at, bool(a, "on_bar", sc.getDefaultOnBar()));
            return sc.status();
        } else if (act.equals("stop")) {
            sc.stop();
            return sc.status();
        } else if (act.equals("arm")) {
            String n = str(a, "name", null);
            AlcScenes.load(n);   // must exist
            AlcAudioSections.get().arm(n);
            if (a.get("fast") != null) {
                AlcAudioSections.get().setFast(bool(a, "fast", false));
            }
            return AlcAudioSections.get().status();
        } else if (act.equals("disarm")) {
            AlcAudioSections.get().arm(null);
            return AlcAudioSections.get().status();
        } else if (act.equals("delete")) {
            String n = str(a, "name", null);
            return AlcScenes.delete(n) ? "Deleted " + n + "." + BIN : "No scene called " + n;
        }
        List<Object> list = new ArrayList<Object>();
        for (String n : AlcScenes.names()) {
            try {
                list.add(AlcScenes.describe(AlcScenes.load(n)));
            } catch (Exception ex) {
                list.add(n + ": unreadable (" + ex.getMessage() + ")");
            }
        }
        return Json.obj("scenes", list, "now", sc.status(), "section", AlcAudioSections.get().status(),
                "drop_mode", AlcAudioSections.get().isFast() ? "fast" : "sure", "folder", AlcScenes.folder().getAbsolutePath());
    }

    static Object setColors(Map<String, Object> a) {
        AlcCanvas c = Alchemy.canvas;
        if (bool(a, "swap", false)) {
            Color one = c.getColor(), two = c.getSecondColor();
            c.setColor(new Color(two.getRed(), two.getGreen(), two.getBlue(), one.getAlpha()));
            c.setSecondColor(new Color(one.getRed(), one.getGreen(), one.getBlue()));
        }
        if (a.get("color") != null) {
            Color col = color(str(a, "color", null));
            c.setColor(col.getAlpha() == 255 && str(a, "color", "").replace("#", "").length() == 6
                    ? new Color(col.getRed(), col.getGreen(), col.getBlue(), c.getAlpha()) : col);
        }
        if (a.get("second_color") != null) {
            c.setSecondColor(color(str(a, "second_color", null)));
        }
        // Kinseam: the blend mode checked first, so a bad name changes nothing
        int blend = -1;
        if (a.get("blend") != null) {
            blend = AlcBlend.byKey(str(a, "blend", ""));
            if (blend < 0) {
                throw new Oops("No blend mode called \"" + str(a, "blend", "") + "\". The modes: " + String.join(", ", AlcBlend.KEYS) + ".");
            }
        }
        if (a.get("alpha") != null) {
            c.setAlpha((int) Math.max(0, Math.min(255, num(a, "alpha", 255))));
        }
        if (blend >= 0) {
            c.setBlend(blend);
        }
        if (a.get("background") != null) {
            c.setBackgroundColor(color(str(a, "background", null)));
        }
        if (a.get("palette") instanceof List) {
            // Kinseam: replace the palette strip, colours checked first so a bad one changes nothing
            List<Color> strip = new ArrayList<Color>();
            for (Object o : (List) a.get("palette")) {
                Color pc = color(String.valueOf(o));
                strip.add(new Color(pc.getRed(), pc.getGreen(), pc.getBlue()));
            }
            c.swatch.clear();
            c.swatch.addAll(strip);
            c.activeSwatchIndex = strip.isEmpty() ? -1 : 0;
            Alchemy.toolBar.refreshSwatch();
        }
        Alchemy.toolBar.refreshColorButton();
        Map<String, Object> r = Json.obj("color", hex(c.getColor()), "alpha", c.getAlpha(), "blend", AlcBlend.KEYS[c.getBlend()],
                "second_color", hex(c.getSecondColor()), "background", hex(c.getBackgroundColor()));
        List<Object> strip = new ArrayList<Object>();
        for (Color sc : c.swatch) {
            strip.add(hex(sc));
        }
        r.put("palette", strip);
        String note = blend >= 0 ? c.blendNote() : null;
        if (note != null) {
            r.put("note", note);
        }
        return r;
    }

    static Object setPen(Map<String, Object> a) {
        AlcCanvas c = Alchemy.canvas;
        if (a.get("line_width") != null) {
            c.setLineWidth((float) num(a, "line_width", 1));
        }
        if (a.get("style") != null) {
            boolean fill = str(a, "style", null).equalsIgnoreCase("fill");
            if ((c.getStyle() == AlcConstants.STYLE_FILL) != fill) {
                c.toggleStyle();
            }
        }
        if (a.get("draw") != null) {
            c.setDrawUnder(str(a, "draw", null).equalsIgnoreCase("under"));
        }
        if (a.get("shape_mode") != null) {
            String m = str(a, "shape_mode", null).toLowerCase();
            AlcGeometry.setMode(Math.max(0, AlcGeometry.modeFor(m)));
        }
        if (a.get("steady_hand") != null) {
            int lv = AlcSteady.byName(str(a, "steady_hand", null));
            if (lv < 0) {
                throw new Oops("steady_hand is off, light, medium or strong.");
            }
            AlcSteady.setLevel(lv);
            if (AlcMenuBar.STEADY_ITEMS[lv] != null) {
                AlcMenuBar.STEADY_ITEMS[lv].setSelected(true);
            }
        }
        if (a.get("canvas_fluid") != null) {
            int q = AlcFluid.byName(str(a, "canvas_fluid", null));
            if (q < 0) {
                throw new Oops("canvas_fluid is coarse, medium or fine.");
            }
            AlcFluid.setQuality(q);
            if (AlcMenuBar.FLUID_ITEMS[q] != null) {
                AlcMenuBar.FLUID_ITEMS[q].setSelected(true);
            }
        }
        Alchemy.toolBar.refreshStroke();
        return Json.obj("line_width", c.getLineWidth(), "style", c.getStyle() == AlcConstants.STYLE_FILL ? "fill" : "stroke",
                "draw", c.getDrawUnder() ? "under" : "over", "shape_mode", AlcGeometry.KEYS[AlcGeometry.getMode()],
                "steady_hand", AlcSteady.LEVELS[AlcSteady.level()].toLowerCase(),
                "canvas_fluid", AlcFluid.QUALITY[AlcFluid.quality()].toLowerCase());
    }

    // ------------------------------------------------------------ drawing

    private static final Object DRAW_LOCK = new Object();

    static Map<String, Object> drawStroke(Map<String, Object> a) throws Exception {
        Object p = a.get("points");
        if (!(p instanceof List) || ((List) p).isEmpty()) {
            throw new Oops("points should be a list like [[0.2,0.5],[0.8,0.5]].");
        }
        boolean pixels = "pixels".equals(a.get("units"));
        float defP = (float) num(a, "pressure", 0.8);
        List<float[]> pts = new ArrayList<float[]>();
        for (Object o : (List) p) {
            if (!(o instanceof List) || ((List) o).size() < 2) {
                throw new Oops("Each point should be [x, y] or [x, y, pressure].");
            }
            List l = (List) o;
            pts.add(new float[]{((Number) l.get(0)).floatValue(), ((Number) l.get(1)).floatValue(),
                l.size() > 2 ? ((Number) l.get(2)).floatValue() : defP});
        }
        boolean stylus = "stylus".equals(a.get("pen"));
        if (a.get("pen") != null && !stylus && !"mouse".equals(a.get("pen"))) {
            throw new Oops("pen should be \"mouse\" or \"stylus\".");
        }
        synchronized (DRAW_LOCK) {
            penStylus = stylus;
            try {
                return stroke(pts, pixels, (int) num(a, "duration_ms", 800));
            } finally {
                penStylus = false;
            }
        }
    }

    /** draw_stroke with pen "stylus": fed as a tablet pen, which reports no pressure yet as it touches down and lifts */
    private static boolean penStylus;

    static Map<String, Object> drawShape(Map<String, Object> a) throws Exception {
        String shape = str(a, "shape", null).toLowerCase();
        final int[] wh = new int[2];
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                wh[0] = Alchemy.canvas.getWidth();
                wh[1] = Alchemy.canvas.getHeight();
            }
        });
        float aspect = wh[1] > 0 ? (float) wh[0] / wh[1] : 1.78f;
        float cx = (float) num(a, "x", 0.5), cy = (float) num(a, "y", 0.5);
        float r = (float) num(a, "size", 0.3);
        float rx = r / aspect;   // the radius across, as a fraction of the width, so circles are round
        float w = (float) num(a, "width", 0), h = (float) num(a, "height", 0);
        double rot = Math.toRadians(num(a, "rotation", 0));
        int sides = (int) num(a, "sides", shape.equals("star") ? 5 : 6);
        double turns = num(a, "turns", shape.equals("spiral") ? 3 : 2);
        float pr = (float) num(a, "pressure", 0.8);
        List<float[]> pts = new ArrayList<float[]>();
        if (shape.equals("line")) {
            float half = (w > 0 ? w : rx * 2) / 2;
            pts.add(new float[]{cx - half, cy});
            pts.add(new float[]{cx + half, cy});
        } else if (shape.equals("circle") || shape.equals("ellipse")) {
            float ex = shape.equals("ellipse") && w > 0 ? w / 2 : rx, ey = shape.equals("ellipse") && h > 0 ? h / 2 : r;
            for (int k = 0; k <= 96; k++) {
                double t = 2 * Math.PI * k / 96;
                pts.add(new float[]{cx + ex * (float) Math.cos(t), cy + ey * (float) Math.sin(t)});
            }
        } else if (shape.equals("rectangle")) {
            float hw = (w > 0 ? w : rx * 2) / 2, hh = (h > 0 ? h : r * 2) / 2;
            float[][] c = {{-hw, -hh}, {hw, -hh}, {hw, hh}, {-hw, hh}, {-hw, -hh}};
            for (float[] q : c) {
                pts.add(new float[]{cx + q[0], cy + q[1]});
            }
        } else if (shape.equals("polygon") || shape.equals("star")) {
            int n = shape.equals("star") ? sides * 2 : sides;
            for (int k = 0; k <= n; k++) {
                double t = -Math.PI / 2 + 2 * Math.PI * k / n;
                float rr = shape.equals("star") && k % 2 == 1 ? 0.45f : 1f;
                pts.add(new float[]{cx + rx * rr * (float) Math.cos(t), cy + r * rr * (float) Math.sin(t)});
            }
        } else if (shape.equals("spiral")) {
            int n = (int) (120 * turns);
            for (int k = 0; k <= n; k++) {
                double f = (double) k / n, t = 2 * Math.PI * turns * f;
                pts.add(new float[]{cx + rx * (float) (f * Math.cos(t)), cy + r * (float) (f * Math.sin(t))});
            }
        } else if (shape.equals("wave") || shape.equals("zigzag")) {
            float half = (w > 0 ? w : 0.8f) / 2, amp = h > 0 ? h / 2 : r / 2;
            int n = shape.equals("wave") ? 200 : (int) Math.round(turns * 2);
            for (int k = 0; k <= n; k++) {
                double f = (double) k / n;
                float y = shape.equals("wave") ? (float) Math.sin(2 * Math.PI * turns * f) : (k % 2 == 0 ? -1 : 1);
                pts.add(new float[]{cx - half + 2 * half * (float) f, cy + amp * y});
            }
        } else if (shape.equals("heart")) {
            for (int k = 0; k <= 120; k++) {
                double t = 2 * Math.PI * k / 120;
                double x = 16 * Math.pow(Math.sin(t), 3), y = 13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t);
                pts.add(new float[]{cx + rx * (float) x / 17, cy - r * (float) y / 17});
            }
        } else if (shape.equals("infinity")) {
            for (int k = 0; k <= 160; k++) {
                double t = 2 * Math.PI * k / 160, d = 1 + Math.sin(t) * Math.sin(t);
                pts.add(new float[]{cx + rx * 1.4f * (float) (Math.cos(t) / d), cy + r * (float) (Math.sin(t) * Math.cos(t) / d)});
            }
        } else if (shape.equals("scribble")) {
            java.util.Random rnd = new java.util.Random((long) num(a, "seed", System.nanoTime()));
            float x = cx, y = cy, vx = 0, vy = 0;
            for (int k = 0; k < 160; k++) {
                vx = vx * 0.85f + (rnd.nextFloat() - 0.5f) * rx * 0.12f;
                vy = vy * 0.85f + (rnd.nextFloat() - 0.5f) * r * 0.12f;
                x = Math.max(cx - rx, Math.min(cx + rx, x + vx));
                y = Math.max(cy - r, Math.min(cy + r, y + vy));
                pts.add(new float[]{x, y});
            }
        } else {
            throw new Oops("Unknown shape \"" + shape + "\".");
        }
        if (rot != 0) {
            for (float[] q : pts) {
                double dx = (q[0] - cx) * aspect, dy = q[1] - cy;
                q[0] = cx + (float) ((dx * Math.cos(rot) - dy * Math.sin(rot)) / aspect);
                q[1] = cy + (float) (dx * Math.sin(rot) + dy * Math.cos(rot));
            }
        }
        for (int k = 0; k < pts.size(); k++) {
            float[] q = pts.get(k);
            pts.set(k, new float[]{q[0], q[1], pr});
        }
        return stroke(pts, false, (int) num(a, "duration_ms", 1200));
    }

    /** Feed a pen stroke to the canvas: press, drags spaced in time, release (like a hand) */
    static Map<String, Object> stroke(final List<float[]> raw, final boolean pixels, int durationMs) throws Exception {
        synchronized (DRAW_LOCK) {
            final int[] wh = new int[2];
            final int[] modeBefore = {0};
            final int[] before = new int[1];
            SwingUtilities.invokeAndWait(new Runnable() {

                public void run() {
                    wh[0] = Alchemy.canvas.getWidth();
                    wh[1] = Alchemy.canvas.getHeight();
                    before[0] = Alchemy.canvas.shapes.size();
                    modeBefore[0] = AlcGeometry.getMode();
                    if (AlcGeometry.clicky(modeBefore[0])) {
                        AlcGeometry.setModeQuietly(0);   // corners by clicks makes no sense for a drawn stroke
                    }
                }
            });
            // resample by length, so the pen moves at an even speed
            List<float[]> pts = new ArrayList<float[]>();
            for (float[] q : raw) {
                pts.add(new float[]{pixels ? q[0] : q[0] * wh[0], pixels ? q[1] : q[1] * wh[1], q[2]});
            }
            double total = 0;
            for (int k = 1; k < pts.size(); k++) {
                total += Math.hypot(pts.get(k)[0] - pts.get(k - 1)[0], pts.get(k)[1] - pts.get(k - 1)[1]);
            }
            int steps = Math.max(1, Math.min(4000, (int) Math.max(total / 3, durationMs / 8)));
            List<float[]> path = new ArrayList<float[]>();
            path.add(pts.get(0));
            if (pts.size() > 1 && total > 0) {
                int seg = 1;
                double acc = 0;
                for (int s = 1; s <= steps; s++) {
                    double target = total * s / steps;
                    while (seg < pts.size()) {
                        float[] p0 = pts.get(seg - 1), p1 = pts.get(seg);
                        double len = Math.hypot(p1[0] - p0[0], p1[1] - p0[1]);
                        if (acc + len >= target || seg == pts.size() - 1) {
                            double f = len > 0 ? Math.min(1, (target - acc) / len) : 1;
                            path.add(new float[]{(float) (p0[0] + f * (p1[0] - p0[0])), (float) (p0[1] + f * (p1[1] - p0[1])), (float) (p0[2] + f * (p1[2] - p0[2]))});
                            break;
                        }
                        acc += len;
                        seg++;
                    }
                }
            }
            long t0 = System.nanoTime();
            try {
                feed(MouseEvent.MOUSE_PRESSED, path.get(0));
                for (int k = 1; k < path.size(); k++) {
                    long due = t0 + (long) durationMs * 1000000L * k / path.size();
                    long wait = (due - System.nanoTime()) / 1000000L;
                    if (wait > 0) {
                        Thread.sleep(wait);
                    }
                    feed(MouseEvent.MOUSE_DRAGGED, path.get(k));
                }
            } finally {
                feed(MouseEvent.MOUSE_RELEASED, path.get(path.size() - 1));
                final int[] after = new int[1];
                SwingUtilities.invokeAndWait(new Runnable() {

                    public void run() {
                        if (AlcGeometry.clicky(modeBefore[0])) {
                            AlcGeometry.setModeQuietly(modeBefore[0]);
                        }
                        after[0] = Alchemy.canvas.shapes.size();
                    }
                });
                before[0] = after[0] - before[0];
            }
            return text("Drew a stroke with " + Alchemy.plugins.creates[Alchemy.plugins.currentCreate].getName()
                    + " (" + path.size() + " points over " + durationMs + " ms). Strokes on the canvas: " + Alchemy.canvas.shapes.size() + ".");
        }
    }

    private static void feed(final int id, final float[] p) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                boolean touch = penStylus && id != MouseEvent.MOUSE_DRAGGED;
                AlcSongs.get().feedExternal(id, Math.round(p[0]), Math.round(p[1]), touch ? 0f : Math.max(0f, Math.min(1f, p[2])),
                        penStylus ? AlcConstants.PEN_STYLUS : AlcConstants.PEN_CURSOR);
            }
        });
    }

    // ------------------------------------------------------------ pictures

    static BufferedImage outputImage() {
        AlcCanvas c = Alchemy.canvas;
        BufferedImage im = new BufferedImage(Math.max(1, c.getWidth()), Math.max(1, c.getHeight()), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = im.createGraphics();
        c.paintForOutput(g);
        g.dispose();
        return im;
    }

    /** The canvas as shown on this screen (with a background image kept off Spout) */
    static BufferedImage canvasImage() {
        AlcCanvas c = Alchemy.canvas;
        BufferedImage im = new BufferedImage(Math.max(1, c.getWidth()), Math.max(1, c.getHeight()), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = im.createGraphics();
        c.paintComponent(g);
        g.dispose();
        return im;
    }

    /**
     * The whole window, drawn by Kinseam itself (not copied off the screen, so it works when the
     * window is covered, the screen is locked or the display sleeps).
     */
    static BufferedImage windowImage() {
        java.awt.Window w = Alchemy.window;
        BufferedImage im = new BufferedImage(Math.max(1, w.getWidth()), Math.max(1, w.getHeight()), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = im.createGraphics();
        w.printAll(g);   // the canvas paints itself into this too (the toolbars sit over it)
        g.dispose();
        return im;
    }

    /**
     * Kinseam: an open panel window (Spout/Syphon options, Effects...), painted like windowImage().
     * The one whose title contains title (any case), else the last one opened; null if none is open.
     */
    static BufferedImage panelImage(String title) {
        java.awt.Window pick = null;
        for (java.awt.Window w : java.awt.Window.getWindows()) {
            if (w == Alchemy.window || !w.isShowing() || w.getWidth() < 40 || w.getHeight() < 40) {
                continue;
            }
            String t = w instanceof java.awt.Dialog ? ((java.awt.Dialog) w).getTitle()
                    : w instanceof java.awt.Frame ? ((java.awt.Frame) w).getTitle() : "";
            if (title == null || title.length() == 0 || (t != null && t.toLowerCase().contains(title.toLowerCase()))) {
                pick = w;   // getWindows() lists them oldest first
            }
        }
        if (pick == null) {
            return null;
        }
        BufferedImage im = new BufferedImage(pick.getWidth(), pick.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = im.createGraphics();
        pick.printAll(g);
        g.dispose();
        return im;
    }

    static Map<String, Object> screenshot(Map<String, Object> a) throws Exception {
        String view = str(a, "view", "output");
        BufferedImage im;
        if (view.equals("panel")) {
            im = panelImage(str(a, "title", ""));
            if (im == null) {
                throw new IllegalArgumentException("no panel window is open - open one with show_panel first");
            }
        } else {
            im = view.equals("window") ? windowImage() : view.equals("canvas") ? canvasImage() : outputImage();
        }
        int maxW = (int) num(a, "max_width", 1280);
        boolean png = "png".equals(a.get("format"));
        int w = im.getWidth(), h = im.getHeight();
        if (w > maxW) {
            h = Math.max(1, h * maxW / w);
            w = maxW;
        }
        BufferedImage out = new BufferedImage(w, h, png ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        if (!png) {
            g.setColor(Alchemy.canvas.getBackgroundColor());
            g.fillRect(0, 0, w, h);
        }
        g.drawImage(im, 0, 0, w, h, null);
        g.dispose();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        if (png) {
            javax.imageio.ImageIO.write(out, "png", bytes);
        } else {
            javax.imageio.ImageWriter wr = javax.imageio.ImageIO.getImageWritersByFormatName("jpeg").next();
            javax.imageio.ImageWriteParam prm = wr.getDefaultWriteParam();
            prm.setCompressionMode(javax.imageio.ImageWriteParam.MODE_EXPLICIT);
            prm.setCompressionQuality(0.85f);
            javax.imageio.stream.ImageOutputStream ios = javax.imageio.ImageIO.createImageOutputStream(bytes);
            wr.setOutput(ios);
            wr.write(null, new javax.imageio.IIOImage(out, null, null), prm);
            ios.close();
            wr.dispose();
        }
        String b64 = java.util.Base64.getEncoder().encodeToString(bytes.toByteArray());
        return Json.obj("content", Json.arr(
                Json.obj("type", "image", "data", b64, "mimeType", png ? "image/png" : "image/jpeg"),
                Json.obj("type", "text", "text", "Kinseam " + view + " (" + im.getWidth() + "x" + im.getHeight() + ", shown at " + w + "x" + h + ")")),
                "isError", Boolean.FALSE);
    }

    // ------------------------------------------------------------ output, effects, music

    static Object spout(Map<String, Object> a) {
        AlcSpout s = AlcSpout.get();
        if (a.get("transparent") != null) {
            s.setTransparent(bool(a, "transparent", false));
        }
        if (a.get("hd") != null) {
            s.setHd(bool(a, "hd", false));
        }
        if (a.get("premultiply") != null) {
            s.setPremultiply(bool(a, "premultiply", false));
        }
        if (a.get("fps") != null) {
            s.setFps((int) num(a, "fps", 60));
        }
        if (a.get("flip") != null) {
            s.setFlip(bool(a, "flip", false));
        }
        if (a.get("ndi") != null) {
            AlcNdi.get().setOn(bool(a, "ndi", false));
        }
        if (a.get("on") != null) {
            // Start/stop directly (the toolbar button and the Player's pad follow AlcSpout's listener).
            // Clicking the button would show a warning dialog on failure and hold this call.
            if (bool(a, "on", false)) {
                s.start();
            } else {
                s.stop();
            }
        }
        return Json.obj("on", s.isOn(), "status", s.getStatus(), "transparent", s.isTransparent(), "hd_1920x1080", s.isHd(),
                "premultiply", s.isPremultiply(), "fps", s.getFps(), "source_name", "Kinseam", "output", AlcSpout.outputName(),
                "flip", s.isFlip(), "ndi", AlcNdi.get().isOn(), "ndi_status", AlcNdi.get().getStatus(), "frames_flowing", s.isPumping());
    }

    static AbstractButton findButton(Container root, String tipStart) {
        if (root == null) {
            return null;
        }
        for (Component c : root.getComponents()) {
            if (c instanceof AbstractButton && ((AbstractButton) c).getToolTipText() != null
                    && ((AbstractButton) c).getToolTipText().startsWith(tipStart)) {
                return (AbstractButton) c;
            }
            if (c instanceof Container) {
                AbstractButton b = findButton((Container) c, tipStart);
                if (b != null) {
                    return b;
                }
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    static Object effects(Map<String, Object> a) {
        if (a.get("preset") != null) {
            String want = str(a, "preset", null);
            String hit = null;
            for (String n : AlcGpuFx.presetNames()) {
                if (n.equalsIgnoreCase(want)) {
                    hit = n;
                }
            }
            if (hit == null) {
                throw new Oops("No Effects preset \"" + want + "\". Presets: " + AlcGpuFx.presetNames());
            }
            AlcGpuFx.loadPreset(hit);
        }
        if (a.get("settings") instanceof Map) {
            for (Map.Entry<String, Object> e : ((Map<String, Object>) a.get("settings")).entrySet()) {
                String name = null;
                for (String n : AlcGpuFx.settingNames()) {
                    if (n.equalsIgnoreCase(e.getKey().trim())) {
                        name = n;
                    }
                }
                if (name == null) {
                    throw new Oops("No Effects setting \"" + e.getKey() + "\". Settings: " + AlcGpuFx.settingNames());
                }
                AlcGpuFx.songSet('S', name, String.valueOf(Math.round(((Number) e.getValue()).doubleValue())));
            }
        }
        if (a.get("on") != null) {
            AlcGpuFx.songSet('T', "Effects On", bool(a, "on", false) ? "1" : "0");
        }
        if (a.get("only_on_my_screen") != null) {
            AlcGpuFx.setOnlyScreen(bool(a, "only_on_my_screen", false));
        }
        if (a.get("save_preset_as") != null) {
            AlcGpuFx.savePreset(str(a, "save_preset_as", null));
        }
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("on", AlcGpuFx.on);
        m.put("only_on_my_screen", AlcGpuFx.onlyScreen);
        m.put("preset", AlcGpuFx.currentPreset());
        m.put("presets", AlcGpuFx.presetNames());
        Map<String, Object> st = new LinkedHashMap<String, Object>();
        for (String s : AlcGpuFx.songState()) {
            int slash = s.indexOf(':'), eq = s.lastIndexOf('=');
            if (slash > 0 && eq > slash && s.charAt(slash - 1) == 'S') {
                st.put(s.substring(slash + 1, eq), Integer.valueOf(s.substring(eq + 1)));
            }
        }
        m.put("settings", st);
        m.put("gpu", plain(AlcGpu.status()));
        return m;
    }

    static String plain(String html) {
        return html == null ? null : html.replaceAll("<br\\s*/?>", " / ").replaceAll("<[^>]*>", "").replaceAll("\\s+", " ").trim();
    }

    static Object audio(boolean spectrum) {
        AlcAudio au = AlcAudio.get();
        au.use();
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("input", au.getStatus());
        m.put("running", au.isRunning());
        m.put("level", round(au.getLevel()));
        m.put("raw_level", round(au.getRawLevel()));
        m.put("bass", round(au.getBass()));
        m.put("highs", round(au.getHigh()));
        m.put("brightness", round(au.getBrightness()));
        m.put("centroid_hz", Math.round(au.getCentroidHz()));
        m.put("change", round(au.getFlux()));
        m.put("section", AlcAudioSections.get().status());
        m.put("drops", AlcAudioSections.get().getDropCount());
        m.put("bpm", round(AlcAudioClock.get().getBpm()));
        m.put("bpm_locked", AlcAudioClock.get().isLocked());
        m.put("beat_of_bar", AlcAudioClock.get().beatOfBar());
        m.put("resolume_osc", AlcOscSync.get().isEnabled() ? AlcOscSync.get().getStatus() : "off");
        m.put("beats", au.getBeatCount());
        m.put("kicks", au.getKickCount());
        m.put("snares", au.getSnareCount());
        m.put("hats", au.getHatCount());
        m.put("ms_since_beat", au.msSinceBeat() > 3600000L ? null : au.msSinceBeat());
        Map<String, Object> bands = new LinkedHashMap<String, Object>();
        for (int i = 0; i < au.getBandCount(); i++) {
            bands.put(au.getBandName(i) + " (" + Math.round(au.getBandLowHz(i)) + "-" + Math.round(au.getBandHighHz(i)) + " Hz)", round(au.getBand(i)));
        }
        m.put("bands", bands);
        if (spectrum) {
            float[] sp = au.getSpectrum();
            List<Object> l = new ArrayList<Object>();
            if (sp != null && sp.length > 0) {
                int n = 32;
                for (int b = 0; b < n; b++) {
                    // log-spaced bins
                    int lo = (int) Math.floor(Math.pow(sp.length, (double) b / n)) - 1;
                    int hi = Math.max(lo + 1, (int) Math.floor(Math.pow(sp.length, (double) (b + 1) / n)) - 1);
                    float mx = 0;
                    for (int k = Math.max(0, lo); k < Math.min(sp.length, hi); k++) {
                        mx = Math.max(mx, sp[k]);
                    }
                    l.add(Json.obj("hz", Math.round(au.getSpectrumHz(Math.max(0, lo))), "level", round(mx)));
                }
            }
            m.put("spectrum", l);
        }
        return m;
    }

    static Object audioSetup(Map<String, Object> a) {
        AlcAudio au = AlcAudio.get();
        AlcAudioBands bands = AlcAudioBands.get();
        if (a.get("input") != null) {
            String want = str(a, "input", null), hit = null;
            for (String n : au.getInputNames()) {
                if (n.equalsIgnoreCase(want) || (hit == null && n.toLowerCase().contains(want.toLowerCase()))) {
                    hit = n;
                }
            }
            if (hit == null) {
                throw new Oops("No input \"" + want + "\". Inputs: " + au.getInputNames());
            }
            au.setInputName(hit);
        }
        if (a.get("genre_preset") != null) {
            String want = str(a, "genre_preset", null), hit = null;
            for (String n : bands.presetNames()) {
                if (n.equalsIgnoreCase(want)) {
                    hit = n;
                }
            }
            if (hit == null) {
                throw new Oops("No preset \"" + want + "\". Presets: " + bands.presetNames());
            }
            bands.applyPreset(hit);
        }
        if (a.get("smoothing") != null) {
            bands.setSmoothing((int) num(a, "smoothing", 50));
        }
        if (a.get("react_late_ms") != null) {
            au.setReactLate((int) num(a, "react_late_ms", 0));
        }
        if (a.get("band") != null) {
            int i = java.util.Arrays.asList(AlcAudioBands.NAMES).indexOf(str(a, "band", null));
            if (i < 0) {
                throw new Oops("Bands are " + java.util.Arrays.toString(AlcAudioBands.NAMES));
            }
            AlcAudioBands.Band b = bands.bands[i];
            if (a.get("low_hz") != null || a.get("high_hz") != null) {
                bands.setRange(i, (float) num(a, "low_hz", b.lo), (float) num(a, "high_hz", b.hi));
            }
            if (a.get("sensitivity") != null) {
                bands.setSensitivity(i, (int) num(a, "sensitivity", b.sensitivity));
            }
            if (a.get("gap_ms") != null) {
                bands.setGap(i, (int) num(a, "gap_ms", b.gap));
            }
        }
        Map<String, Object> bl = new LinkedHashMap<String, Object>();
        for (int i = 0; i < AlcAudioBands.COUNT; i++) {
            AlcAudioBands.Band b = bands.bands[i];
            bl.put(AlcAudioBands.NAMES[i], AlcAudioBands.DRUM[i]
                    ? Json.obj("range", AlcAudioBands.rangeText(b), "sensitivity", b.sensitivity, "gap_ms", b.gap)
                    : Json.obj("range", AlcAudioBands.rangeText(b)));
        }
        return Json.obj("input", au.getInputName(), "inputs", au.getInputNames(), "genre_preset", bands.getPreset(),
                "genre_presets", bands.presetNames(), "smoothing", bands.getSmoothing(), "react_late_ms", au.getReactLate(),
                "bands", bl, "status", au.getStatus());
    }

    static Object tempo(Map<String, Object> a) {
        AlcAudioClock clk = AlcAudioClock.get();
        if (bool(a, "tap", false)) {
            clk.tap();
        }
        if (a.get("lock") != null) {
            clk.setLocked(bool(a, "lock", false));
        }
        if (bool(a, "resync", false)) {
            clk.resync();
        }
        return Json.obj("bpm", round(clk.getBpm()), "locked", clk.isLocked(), "beat_of_bar", clk.beatOfBar());
    }

    // ------------------------------------------------------------ songs, files, presets

    static Object songs(Map<String, Object> a) throws Exception {
        String act = str(a, "action", null);
        AlcSongs s = AlcSongs.get();
        if (act.equals("record")) {
            s.startRecording();
            return "Recording a song. Play your set, then call songs with action stop_recording and a title.";
        } else if (act.equals("stop_recording")) {
            if (!s.isRecording()) {
                throw new Oops("Not recording.");
            }
            AlcSongs.Song song = s.stopRecording();
            song.title = str(a, "title", "Song " + new java.text.SimpleDateFormat("yyyy-MM-dd HH-mm").format(new java.util.Date()));
            File f = AlcSongs.fileFor(song.title);
            AlcSongs.save(song, f);
            return "Saved \"" + song.title + "\" (" + song.lengthText() + ") to " + f;
        } else if (act.equals("play")) {
            String t = str(a, "title", null);
            for (AlcSongs.Song song : AlcSongs.library()) {
                if (song.title.equalsIgnoreCase(t)) {
                    String st = str(a, "start", "now");
                    s.setStartMode(st.equals("osc") ? 2 : st.equals("first_sound") ? 1 : 0);
                    s.cue(song);
                    if (st.equals("now")) {
                        s.go();
                    }
                    List<String> miss = AlcSongs.missing(song);
                    return (st.equals("now") ? "Playing " : "Cued ") + "\"" + song.title + "\"" + (st.equals("now") ? "" : " - it starts " + AlcSongs.START_NAMES[s.getStartMode()].toLowerCase())
                            + (miss.isEmpty() ? "" : ". Missing: " + miss);
                }
            }
            throw new Oops("No song \"" + t + "\". Use action list.");
        } else if (act.equals("go")) {
            s.go();
            return "Go.";
        } else if (act.equals("stop")) {
            s.stopPlaying();
            return "Stopped.";
        }
        List<Object> l = new ArrayList<Object>();
        for (AlcSongs.Song song : AlcSongs.library()) {
            l.add(Json.obj("title", song.title, "length", song.lengthText(), "start_osc", song.osc));
        }
        return Json.obj("songs", l, "folder", AlcSongs.folder().getPath(), "state", s.isRecording() ? "recording" : s.isPlaying() ? "playing" : s.isArmed() ? "armed" : "idle");
    }

    // Kinseam: replay - the replay buffer (the last 15-60 s of the output, saved as an MP4)
    /** Kinseam brush cost: score one brush, every brush, or split the live frame by brush */
    private static Object brushCost(Map<String, Object> a) throws Exception {
        String action = str(a, "action", a.containsKey("brush") ? "brush" : "live");
        if (action.equals("live")) {
            final Object[] box = new Object[1];
            SwingUtilities.invokeAndWait(new Runnable() {

                public void run() {
                    box[0] = liveCost();
                }
            });
            return box[0];
        }
        final List<AlcBrushEntries.Entry> todo = new ArrayList<AlcBrushEntries.Entry>();
        if (action.equals("all")) {
            todo.addAll(AlcBrushEntries.list());
        } else {
            String want = str(a, "brush", "").replace("(Brush Lab)", "").trim();
            AlcBrushEntries.Entry e = AlcBrushEntries.findOrBuiltIn(want);
            if (e == null) {
                throw new Oops("No brush called '" + str(a, "brush", "") + "'. list_brushes shows them all.");
            }
            todo.add(e);
        }
        List<Object> out = new ArrayList<Object>();
        int batch = 6;
        for (int from = 0; from < todo.size(); from += batch) {
            final List<AlcBrushEntries.Entry> part = todo.subList(from, Math.min(todo.size(), from + batch));
            final Map<String, Object>[] got = scoreAll(part);
            for (Map<String, Object> g : got) {
                out.add(g);
            }
        }
        Map<String, Object> o = new java.util.LinkedHashMap<String, Object>();
        o.put("ms_per_unit_on_this_computer", AlcCost.msPerUnit());
        o.put("brushes", out);
        return o;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object>[] scoreAll(final List<AlcBrushEntries.Entry> part) throws Exception {
        final Map<String, Object>[] got = new Map[part.size()];
        final java.util.concurrent.CountDownLatch left = new java.util.concurrent.CountDownLatch(part.size());
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                for (int i = 0; i < part.size(); i++) {
                    final int k = i;
                    final String name = part.get(i).name();
                    AlcCostProbe.score(part.get(i), new AlcCostProbe.Done() {

                        public void done(AlcCostProbe.Result r) {
                            got[k] = AlcCostProbe.json(name, r);
                            AlcBrushCosts.remember(part.get(k), r);
                            left.countDown();
                        }
                    });
                }
            }
        });
        left.await(AlcCostProbe.WATCH_MS * 3, java.util.concurrent.TimeUnit.MILLISECONDS);
        for (int i = 0; i < got.length; i++) {
            if (got[i] == null) {
                got[i] = Json.obj("brush", part.get(i).name(), "level", "Not measured", "summary", "Can't measure: it took too long");
            }
        }
        return got;
    }

    /** the live frame split by brush (Swing thread) */
    static Map<String, Object> liveCost() {
        List<Object> rows = new ArrayList<Object>();
        float total = 0;
        List<java.util.Map.Entry<String, float[]>> by = Alchemy.canvas.costByBrush();
        for (java.util.Map.Entry<String, float[]> e : by) {
            total += e.getValue()[0];
        }
        float each = AlcCost.msPerUnitNow(total, AlcPerf.getMsPerRender());
        for (java.util.Map.Entry<String, float[]> e : by) {
            float[] v = e.getValue();
            Map<String, Object> r = new java.util.LinkedHashMap<String, Object>();
            r.put("brush", e.getKey());
            r.put("ms_per_frame", Math.round(v[0] * each * 100) / 100.0);
            r.put("share_pct", total > 0 ? Math.round(v[0] / total * 100) : 0);
            r.put("moving_pieces", (int) v[1]);
            r.put("settled_pieces", (int) v[2]);
            if (v[3] > 0) {
                r.put("leaves_graphics_card", true);
            }
            rows.add(r);
        }
        Map<String, Object> o = new java.util.LinkedHashMap<String, Object>();
        o.put("frame_ms_measured", Math.round(AlcPerf.getMsPerRender() * 10) / 10.0);
        o.put("frame_ms_estimated", Math.round(total * each * 10) / 10.0);
        o.put("by_brush", rows);
        long now = System.currentTimeMillis();
        if (AlcFxCost.measured(now)) {
            Map<String, Object> fx = new java.util.LinkedHashMap<String, Object>();
            for (int i = 0; i < AlcFxCost.STAGES.length; i++) {
                fx.put(AlcFxCost.STAGES[i], Math.round(AlcFxCost.stageMs(i) * 100) / 100.0);
            }
            o.put("effects_ms", Math.round(AlcFxCost.totalMs() * 100) / 100.0);
            o.put("effects_by_stage_ms", fx);
        } else {
            o.put("effects_ms", AlcGpuFx.active() ? "not timed (needs Draw with: Graphics card)" : (Object) 0);
        }
        o.put("everything_else_ms", Math.round(AlcFxCost.restMs(AlcPerf.getMsPerRender(), total * each, now) * 10) / 10.0);
        // Flow's shared parts, not any one brush's: the canvas fluid, and the wall map (built when the canvas changes)
        o.put("canvas_fluid", AlcFluid.awake && AlcFluid.current != null
                ? String.format(java.util.Locale.ROOT, "%.2f ms a frame", AlcFluid.frameMs) : "asleep");
        AlcWalls wm = AlcWalls.current;
        o.put("walls", wm != null && AlcWalls.inUse
                ? String.format(java.util.Locale.ROOT, "%.1f ms when the canvas changes", wm.buildMs) : "unused");
        if (rows.isEmpty()) {
            o.put("note", "nothing drawn");
        }
        return o;
    }

    private static String replay(Map<String, Object> a) throws Exception {
        String action = str(a, "action", "status");
        if (action.equals("start") || action.equals("stop")) {
            String why = AlcReplay.setOn(action.equals("start"));
            if (why != null) {
                return why;
            }
        } else if (action.equals("save")) {
            final int secs = (int) num(a, "seconds", AlcReplay.seconds());
            final String format = str(a, "format", AlcReplay.format());
            final String quality = str(a, "quality", AlcReplay.quality());
            final boolean fit = a.containsKey("fit") ? bool(a, "fit", true) : AlcReplay.fit();
            final boolean sound = a.containsKey("sound") ? bool(a, "sound", true) : AlcReplay.sound();
            final Object[] got = new Object[2];
            final java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(1);
            final boolean loud = a.containsKey("loud") ? bool(a, "loud", true) : AlcReplay.loud();
            AlcReplay.save(secs, format, quality, fit, sound, loud, new AlcReplay.Saved() {

                public void done(java.io.File clip, String problem) {
                    got[0] = clip;
                    got[1] = problem;
                    done.countDown();
                }
            });
            if (!done.await(180, java.util.concurrent.TimeUnit.SECONDS)) {
                return "Still saving: look in " + AlcReplay.folder() + " in a moment.";
            }
            if (got[0] == null) {
                return String.valueOf(got[1]);
            }
            return Json.write(Json.obj("file", ((java.io.File) got[0]).getPath(), "note", got[1] == null ? "" : got[1]));
        }
        return Json.write(Json.obj("on", AlcReplay.isOn(), "kept_seconds", AlcReplay.keptSeconds(), "seconds", AlcReplay.seconds(),
                "format", AlcReplay.format(), "quality", AlcReplay.quality(), "fit", AlcReplay.fit(), "sound", AlcReplay.sound(), "loud", AlcReplay.loud(),
                "folder", AlcReplay.folder().getPath(), "ffmpeg", AlcRender.findFfmpeg() != null,
                "error", AlcReplay.lastError() == null ? "" : AlcReplay.lastError()));
    }

    // Kinseam: render_video - one render at a time, in the background
    private static volatile String renderState = "No render yet.";
    private static volatile boolean renderCancel;

    static Object renderVideo(Map<String, Object> a) throws Exception {
        if (Boolean.TRUE.equals(a.get("cancel"))) {
            renderCancel = true;
            return "Cancelling.";
        }
        if (a.get("songs") == null) {
            return Json.obj("busy", AlcRender.isBusy(), "state", renderState);
        }
        if (AlcRender.isBusy()) {
            throw new Oops("A render is running: " + renderState);
        }
        final List<AlcSongs.Song> songs = new ArrayList<AlcSongs.Song>();
        List<AlcSongs.Song> lib = AlcSongs.library();
        for (Object t : (List<?>) a.get("songs")) {
            AlcSongs.Song found = null;
            for (AlcSongs.Song s : lib) {
                if (s.title.equalsIgnoreCase(String.valueOf(t))) {
                    found = s;
                }
            }
            if (found == null) {
                throw new Oops("No song \"" + t + "\". Use songs with action list.");
            }
            songs.add(found);
        }
        final File mix = new File(str(a, "mix", null));
        if (!mix.isFile()) {
            throw new Oops("No mix file " + mix);
        }
        if (AlcRender.findFfmpeg() == null) {
            throw new Oops("Rendering needs ffmpeg (ffmpeg.org): install it, or put it in Kinseam's folder.");
        }
        final long offset = (long) num(a, "offset_ms", 0);
        final int w = (int) num(a, "width", 1920), h = (int) num(a, "height", 1080), fps = (int) num(a, "fps", 30);
        String stamp = new java.text.SimpleDateFormat("yyyy-MM-dd HH-mm-ss").format(new java.util.Date());
        AlcCanvasStore.FOLDER.mkdirs();
        final File out = inFolder(str(a, "out", "Kinseam video " + stamp), AlcCanvasStore.FOLDER, ".mp4");
        renderCancel = false;
        renderState = "Starting.";
        Thread t = new Thread(new Runnable() {

            public void run() {
                try {
                    AlcRender.render(songs, mix, offset, w, h, fps, out, new AlcRender.Progress() {

                        public void frame(int done, int total) {
                            renderState = "Frame " + done + " of " + total;
                        }

                        public boolean cancelled() {
                            return renderCancel;
                        }
                    });
                    renderState = "Done: " + out;
                } catch (InterruptedException e) {
                    renderState = "Cancelled.";
                } catch (Exception e) {
                    renderState = "Failed: " + e.getMessage();
                }
            }
        }, "Kinseam render");
        t.setDaemon(true);
        t.start();
        return "Rendering " + songs.size() + " song(s) to " + out + ". Call render_video with no arguments for progress.";
    }

    static File inFolder(String path, File folder, String ext) {
        File f = new File(path);
        if (!f.isAbsolute()) {
            f = new File(folder, path);
        }
        if (ext != null && !f.getName().toLowerCase().endsWith(ext)) {
            f = new File(f.getPath() + ext);
        }
        return f;
    }

    static Object canvasFile(Map<String, Object> a) throws Exception {
        String act = str(a, "action", null);
        File folder = AlcCanvasStore.FOLDER;
        folder.mkdirs();
        String stamp = new java.text.SimpleDateFormat("yyyy-MM-dd HH-mm-ss").format(new java.util.Date());
        if (act.equals("save")) {
            File f = inFolder(str(a, "path", "Canvas " + stamp), folder, ".kcanvas");
            AlcCanvasStore.save(f);
            return "Saved the canvas (" + Alchemy.canvas.shapes.size() + " shapes) to " + f;
        } else if (act.equals("open")) {
            File f = inFolder(str(a, "path", null), folder, ".kcanvas");
            if (!f.exists()) {
                throw new Oops("No file " + f);
            }
            int n = AlcCanvasStore.open(f);
            return "Added " + n + " strokes from " + f;
        } else if (act.equals("open_living")) {
            File f = inFolder(str(a, "path", null), folder, ".svg");
            if (!f.exists()) {
                throw new Oops("No file " + f);
            }
            AlcLivingDrawing d = AlcLiving.read(f);
            if (d == null) {
                throw new Oops(f + " holds only the picture, not how it was drawn");
            }
            boolean finished = "finished".equals(str(a, "way", "redraw"));
            AlcLivingRun run = AlcLiving.get().play(d, finished, f.getName());
            return Json.obj("file", f.getPath(), "way", finished ? "finished" : "redraw", "strokes", run.total(),
                    "drawn_with_affects", run.withAffects);
        } else if (act.equals("living")) {
            return Json.obj("playing", AlcLiving.get().describe());
        } else if (act.equals("export_image")) {
            File f = inFolder(str(a, "path", "Kinseam " + stamp), folder, ".png");
            BufferedImage im = "canvas".equals(a.get("view")) ? canvasImage() : outputImage();
            f.getParentFile().mkdirs();
            javax.imageio.ImageIO.write(im, "png", f);
            return "Saved a " + im.getWidth() + "x" + im.getHeight() + " PNG to " + f;
        } else if (act.equals("export_vector")) {
            boolean pdf = "pdf".equals(str(a, "format", "svg"));
            File f = inFolder(str(a, "path", "Kinseam " + stamp), folder, pdf ? ".pdf" : ".svg");
            f.getParentFile().mkdirs();
            boolean ok = pdf ? Alchemy.session.saveSinglePdf(f) : Alchemy.session.saveSVG(f, true);
            if (!ok) {
                throw new Oops("Couldn't write " + f);
            }
            return "Saved the strokes as " + (pdf ? "PDF" : "SVG") + " to " + f;
        }
        List<Object> l = new ArrayList<Object>();
        File[] fs = folder.listFiles();
        if (fs != null) {
            java.util.Arrays.sort(fs);
            for (File f : fs) {
                if (f.getName().endsWith(".kcanvas") || f.getName().endsWith(".svg") || f.getName().endsWith(".png")) {
                    l.add(f.getName());
                }
            }
        }
        return Json.obj("folder", folder.getPath(), "files", l);
    }

    static Object presets(Map<String, Object> a) {
        String act = str(a, "action", null);
        AlcModule m = a.get("brush") == null ? Alchemy.plugins.creates[Alchemy.plugins.currentCreate]
                : Alchemy.plugins.creates[find(Alchemy.plugins.creates, str(a, "brush", null), "brush")];
        ensureLoaded(m.getName());
        if (act.equals("load") || act.equals("save") || act.equals("delete") || act.equals("rename")) {
            String name = str(a, "name", null);
            if (act.equals("save")) {
                AlcPresets.save(m, name);
            } else {
                boolean known = false;
                for (String n : AlcPresets.names(m)) {
                    if (n.equalsIgnoreCase(name)) {
                        name = n;
                        known = true;
                    }
                }
                if (!known) {
                    throw new Oops(m.getName() + " has no preset \"" + name + "\". Presets: " + java.util.Arrays.toString(AlcPresets.names(m)));
                }
                if (act.equals("load")) {
                    AlcPresets.load(m, name);
                } else if (act.equals("rename")) {
                    String to = str(a, "to", "");
                    if (!AlcPresets.rename(m, name, to)) {
                        throw new Oops("Can't rename " + name + " to \"" + to + "\": the new name is empty or already a preset of " + m.getName() + ".");
                    }
                } else {
                    AlcPresets.delete(m, name);
                }
            }
        }
        return Json.obj("brush", m.getName(), "presets", java.util.Arrays.asList(AlcPresets.names(m)));
    }

    // ------------------------------------------------------------ menus

    private static void walk(JMenuItem item, String path, Map<String, JMenuItem> out) {
        String p = path.length() == 0 ? item.getText() : path + "/" + item.getText();
        if (item instanceof JMenu) {
            for (Component c : ((JMenu) item).getMenuComponents()) {
                if (c instanceof JMenuItem) {
                    walk((JMenuItem) c, p, out);
                }
            }
        } else if (item.getText() != null && item.getText().length() > 0) {
            out.put(p, item);
        }
    }

    static Map<String, JMenuItem> menuItems() {
        Map<String, JMenuItem> out = new LinkedHashMap<String, JMenuItem>();
        for (int i = 0; i < Alchemy.menuBar.getMenuCount(); i++) {
            JMenu m = Alchemy.menuBar.getMenu(i);
            if (m != null) {
                walk(m, "", out);
            }
        }
        return out;
    }

    static Object menu(String filter) {
        List<Object> l = new ArrayList<Object>();
        for (Map.Entry<String, JMenuItem> e : menuItems().entrySet()) {
            if (filter != null && !e.getKey().toLowerCase().contains(filter.toLowerCase())) {
                continue;
            }
            JMenuItem it = e.getValue();
            String s = e.getKey();
            if (it instanceof javax.swing.JCheckBoxMenuItem || it instanceof javax.swing.JRadioButtonMenuItem) {
                s += it.isSelected() ? "  [on]" : "  [off]";
            }
            if (!it.isEnabled()) {
                s += "  (disabled)";
            }
            l.add(s);
        }
        return l;
    }

    /** Kinseam: panels in the side bays, the named layouts, Tab */
    static Object layout(Map<String, Object> a) {
        String act = str(a, "action", null);
        if (act.equals("list")) {
            Map<String, Object> panels = new LinkedHashMap<String, Object>();
            for (Map.Entry<String, String> e : AlcLayouts.parse(AlcLayouts.capture()).entrySet()) {
                if (e.getKey().endsWith("W")) {
                    panels.put(e.getKey(), Integer.valueOf(e.getValue()));
                } else {
                    panels.put(e.getKey(), Json.obj("where", AlcLayouts.whereOf(e.getValue()), "open", AlcLayouts.isOpen(e.getValue())));
                }
            }
            AlcHideAll h = Alchemy.toolBar instanceof AlcToolBar ? ((AlcToolBar) Alchemy.toolBar).hideAll() : null;
            return Json.obj("panels", panels, "layouts", java.util.Arrays.asList(AlcLayouts.NAMES),
                    "left_tabs", java.util.Arrays.asList(AlcWindow.leftBay.tabTitles()), "right_tabs", java.util.Arrays.asList(AlcWindow.rightBay.tabTitles()),
                    "hidden", h != null && h.isHidden(), "status_floating", AlcStatus.isFloating());
        }
        if (act.equals("apply") || act.equals("save")) {
            String name = null, want = str(a, "name", "");
            for (String n : AlcLayouts.NAMES) {
                if (n.equalsIgnoreCase(want.trim())) {
                    name = n;
                }
            }
            if (name == null) {
                throw new Oops("No layout called \"" + want + "\". The layouts: " + java.util.Arrays.asList(AlcLayouts.NAMES));
            }
            if (act.equals("save")) {
                AlcLayouts.save(name, AlcLayouts.capture());
                return "Saved what is on screen as the " + name + " layout";
            }
            AlcLayouts.apply(name);
            return "Layout: " + name;
        }
        if (act.equals("reset")) {
            AlcLayouts.reset();
            return "The layouts are back to how Kinseam ships them";
        }
        if (act.equals("move")) {
            String panel = str(a, "panel", ""), where = str(a, "where", AlcPanelDialog.WINDOW);
            for (String[] p : AlcPanelDialog.PANELS) {
                if (p[0].equalsIgnoreCase(panel) || p[1].equalsIgnoreCase(panel)) {
                    AlcPanelDialog.setWhere(p[0], where);
                    return p[1] + ": " + AlcPanelDialog.where(p[0]);
                }
            }
            throw new Oops("No panel \"" + panel + "\". Panels: scenes, echoes, palette, clips, songs, player, spout, layers, effects");
        }
        if (act.equals("hide_all")) {
            AlcHideAll h = ((AlcToolBar) Alchemy.toolBar).hideAll();
            h.toggle();
            return h.isHidden() ? "Everything is hidden but the canvas and the status" : "Everything is back";
        }
        throw new Oops("Unknown action " + act);
    }

    static Object runMenu(String path) {
        JMenuItem hit = null;
        String key = AlcMenuTasks.resolve(path);   // an old path ("Session/Scenes...") finds where the item lives now
        for (Map.Entry<String, JMenuItem> e : menuItems().entrySet()) {
            if (e.getKey().equalsIgnoreCase(key)) {
                hit = e.getValue();
                key = e.getKey();
            }
        }
        if (hit == null) {
            for (Map.Entry<String, JMenuItem> e : menuItems().entrySet()) {
                if (e.getKey().toLowerCase().endsWith(key.toLowerCase())) {
                    if (hit != null) {
                        throw new Oops("\"" + path + "\" matches more than one command; give the whole path from list_menu.");
                    }
                    hit = e.getValue();
                    key = e.getKey();
                }
            }
        }
        if (hit == null) {
            throw new Oops("No menu command \"" + path + "\". Use list_menu.");
        }
        if (!hit.isEnabled()) {
            String why = AlcWhy.reason(hit);
            throw new Oops("\"" + key + "\" is disabled right now" + (why == null ? "." : ": " + why));
        }
        final JMenuItem item = hit;
        // later, so a command that opens a dialog doesn't hold up the reply
        SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                item.doClick(0);
            }
        });
        return "Ran " + key + ". If it opens a window or a file dialog, it is on screen now.";
    }

    // ------------------------------------------------------------ MIDI, performance, logs

    /** Kinseam modulation: list, set or remove what moves a slider */
    static Object modulation(Map<String, Object> a) {
        String act = str(a, "action", null);
        AlcModulation mod = AlcModulation.get();
        if (act.equals("set")) {
            String key = str(a, "key", null);
            Component c = control(key);
            if (c == null) {
                int slash = key.indexOf('/');
                if (slash > 0) {
                    ensureLoaded(resolveModuleName(key.substring(0, slash)));
                    c = control(key);
                }
            }
            if (!(c instanceof AlcSubSlider)) {
                throw new Oops("No slider \"" + key + "\". Use list_controls (only sliders can be modulated).");
            }
            String src = str(a, "source", "Bass");
            if (!java.util.Arrays.asList(AlcModulation.sources()).contains(src)) {
                throw new Oops("No source \"" + src + "\". Sources: " + java.util.Arrays.toString(AlcModulation.sources()));
            }
            mod.set(key, src, (int) num(a, "depth", 40), (int) num(a, "smooth", 30));
            AlcMidiMap.get().refreshTips(key);
        } else if (act.equals("remove")) {
            String key = str(a, "key", null);
            mod.remove(key);
            AlcMidiMap.get().refreshTips(key);
        } else if (!act.equals("list")) {
            throw new Oops("action is list, set or remove.");
        }
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("modulated", mod.describeAll());
        m.put("sources", Json.arr((Object[]) AlcModulation.sources()));
        return m;
    }

    /** the Show List: what is on it and how it stands; add, remove, move, clear, step */
    static Object showList(Map<String, Object> a) {
        AlcShowList l = AlcShowList.get();
        String act = str(a, "action", "list");
        int n = (int) num(a, "number", 0) - 1;
        if (act.equals("add")) {
            String brush = str(a, "brush", null), v = str(a, "variation", ""), p = str(a, "preset", "");
            AlcBrushEntries.Entry e = AlcBrushEntries.findOrBuiltIn(brush);
            if (e == null) {
                throw new Oops("No brush \"" + brush + "\" in the brush list.");
            }
            String key = v.length() > 0 ? AlcBrushList.variationKey(e.name(), v) : p.length() > 0 ? AlcShowList.presetKey(e.module, p)
                    : AlcBrushList.brushKey(e.name());
            if (AlcShowList.target(key) == null) {
                throw new Oops(e.name() + " has no " + (v.length() > 0 ? "variation \"" + v : "preset \"" + p) + "\".");
            }
            l.add(key);
        } else if (act.equals("remove") || act.equals("move") || act.equals("go")) {
            if (n < 0 || n >= l.size()) {
                throw new Oops("number: 1 to " + l.size() + ", as list shows them.");
            }
            if (act.equals("remove")) {
                l.remove(n);
            } else if (act.equals("move")) {
                l.move(n, Math.max(0, Math.min(l.size() - 1, (int) num(a, "to", 1) - 1)));
            } else {
                l.go(n);
            }
        } else if (act.equals("clear")) {
            l.clear();
        } else if (act.equals("next") || act.equals("previous")) {
            l.step(act.equals("next") ? 1 : -1);
        } else if (!act.equals("list")) {
            throw new Oops("action: list, add, remove, move, clear, go, next or previous.");
        }
        List<Object> rows = new ArrayList<Object>();
        int now = l.place(AlcShowList.inUse());
        for (int i = 0; i < l.size(); i++) {
            rows.add(Json.obj("number", i + 1, "name", AlcShowList.label(l.keys().get(i)), "state", l.state(i).name().toLowerCase(),
                    "in_use", i == now));
        }
        return Json.obj("standing", l.standing(), "brushes", rows);
    }

    static Object midi(Map<String, Object> a) {
        String act = str(a, "action", null);
        AlcMidiMap mm = AlcMidiMap.get();
        if (act.equals("map")) {
            String key = str(a, "key", null);
            if (key.startsWith(AlcBrushList.BRUSH_PREFIX)) {
                String n = key.substring(AlcBrushList.BRUSH_PREFIX.length());
                AlcBrushEntries.Entry e = AlcBrushList.padTarget(Alchemy.plugins == null ? null : Alchemy.plugins.creates, n);
                if (e == null) {
                    throw new Oops("No brush \"" + n + "\" in the brush list.");
                }
                key = AlcBrushList.brushKey(e.isRecipe() ? e.recipe : e.name());
            } else if (!key.startsWith(AlcBrushList.VARIATION_PREFIX) && !key.startsWith(AlcPresets.MIDI_PREFIX) && control(key) == null) {
                throw new Oops("No control \"" + key + "\". Use list_controls, or brush:<name> for a pad that picks a brush.");
            }
            int id;
            if (a.get("cc") != null) {
                id = AlcMidi.CC + (int) num(a, "cc", 0);
            } else if (a.get("note") != null) {
                id = (int) num(a, "note", 0);
            } else {
                throw new Oops("Give cc or note.");
            }
            mm.bind(key, id, (int) num(a, "channel", 0), "");
        } else if (act.equals("unmap")) {
            mm.unbind(str(a, "key", null));
        }
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        for (Map.Entry<String, Integer> e : mm.allBindings().entrySet()) {
            Object[] src = mm.getSource(e.getKey());
            int ch = src[0] instanceof Number ? ((Number) src[0]).intValue() : 0;
            out.put(e.getKey(), AlcMidi.describe(e.getValue()) + (ch > 0 ? " (channel " + ch + ")" : ""));
        }
        return Json.obj("mappings", out, "devices", AlcMidi.get().getDeviceNames(), "midi_status", AlcMidi.get().getStatus());
    }

    static Object performance(Map<String, Object> a) {
        if (a.get("mode") != null) {
            String want = str(a, "mode", null);
            for (int i = 0; i < AlcPerfGuard.MODES.length; i++) {
                if (AlcPerfGuard.MODES[i].equalsIgnoreCase(want)) {
                    AlcPerfGuard.get().setMode(i);
                }
            }
        }
        if (a.get("longest_stroke") != null) {
            AlcPerfGuard.get().setLongestStroke((int) num(a, "longest_stroke", 2));
        }
        if (a.get("render_scale") != null) {
            Alchemy.canvas.setRenderScale((float) num(a, "render_scale", 1));   // (0.4 - 1; it asks for a frame)
        }
        if (a.get("new_engine") != null) {
            AlcGpuInk.setWanted(Boolean.parseBoolean(String.valueOf(a.get("new_engine"))));
            Alchemy.canvas.requestRedraw();
        }
        Runtime rt = Runtime.getRuntime();
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("fps", round(AlcPerf.getRendersPerSecond()));
        m.put("ms_per_frame", round(AlcPerf.getMsPerRender()));
        m.put("last_render_ms", Alchemy.canvas.getLastRenderMs());
        m.put("worst_stall_ms", AlcStallMeter.takeWorstMs());   // the longest the drawing thread was held up since the last ask
        m.put("clock_fps", round(AlcFrameClock.get().getFramesPerSecond()));
        m.put("repaints_per_second", round(AlcPerf.getRepaintsPerSecond()));
        m.put("spout_sends_per_second", round(AlcPerf.getSpoutSendsPerSecond()));
        m.put("ms_per_spout_send", round(AlcPerf.getMsPerSpoutSend()));
        m.put("render_scale", round(Alchemy.canvas.getRenderScale()));
        m.put("mode", AlcPerfGuard.MODES[AlcPerfGuard.get().getMode()]);
        m.put("auto_resolution", AlcPerfGuard.AUTO[AlcPerfGuard.get().getAuto()]);
        m.put("longest_stroke", AlcPerfGuard.get().getLongestStroke());
        m.put("new_engine", AlcInk.wanted());
        if (AlcInk.wanted()) {
            m.put("strokes_drawn", AlcStrokeRoom.get().getShown());
            m.put("strokes_covered", AlcStrokeRoom.get().getHidden());
            m.put("strokes_that_fit", AlcStrokeRoom.get().getRoom());
        }
        m.put("strokes", Alchemy.canvas.shapes.size());
        m.put("gpu", plain(AlcGpu.status()));
        // Kinseam stroke shading: the card's time for Metal (the shared passes), Glass and Travel
        if (AlcGpuShade.ranLastFrame()) {
            float[] sm = AlcGpuShade.msLastFrame();
            Map<String, Object> sh = new java.util.LinkedHashMap<String, Object>();
            sh.put("strokes", AlcGpuShade.lastCount());
            sh.put("metal_ms", Math.round(sm[0] * 100) / 100.0);
            sh.put("glass_ms", Math.round(sm[1] * 100) / 100.0);
            sh.put("travel_ms", Math.round(sm[2] * 100) / 100.0);
            m.put("shading", sh);
        } else {
            m.put("shading", "none");
        }
        m.put("cpu_cores", rt.availableProcessors());
        m.put("memory_used_mb", (rt.totalMemory() - rt.freeMemory()) / 1048576);
        m.put("memory_max_mb", rt.maxMemory() / 1048576);
        // Kinseam: windows the system is holding for Kinseam (Windows allows 10,000 window handles to a program:
        // this should stay small and steady - one that keeps climbing is a leak)
        int held = 0;
        for (java.awt.Window w : java.awt.Window.getWindows()) {
            if (w.isDisplayable()) {
                held++;
            }
        }
        m.put("windows_held", held);
        // Kinseam: the shared canvas fluid (Brush Lab, Flow: Canvas fluid): asleep costs nothing
        AlcFluid fl = AlcFluid.current;
        m.put("lab_layouts_per_second", round(AlcPerf.getLabLayoutsPerSecond()));
        m.put("lab_kept_per_second", round(AlcPerf.getLabKeptPerSecond()));
        m.put("canvas_fluid", fl != null && AlcFluid.awake ? fl.nx + "x" + fl.ny + " cells, stepping (" + fl.steps + " steps)" : "asleep");
        // the wall map (Flow, Walls: Shapes): built when the shapes change, not every frame
        AlcWalls wm = AlcWalls.current;
        m.put("walls", wm != null && AlcWalls.inUse ? wm.nx + "x" + wm.ny + " cells, built " + wm.builds + " times (last "
                + String.format(java.util.Locale.ROOT, "%.1f", wm.buildMs) + " ms)" : "unused");
        List<Object> gc = new ArrayList<Object>();
        for (java.lang.management.GarbageCollectorMXBean b : java.lang.management.ManagementFactory.getGarbageCollectorMXBeans()) {
            gc.add(b.getName() + ": " + b.getCollectionCount() + " runs, " + b.getCollectionTime() + " ms");
        }
        m.put("garbage_collection", gc);
        m.put("java", System.getProperty("java.version") + " " + System.getProperty("java.vm.name"));
        return m;
    }

    static String readLog(String which, int lines) throws Exception {
        String name = which.equals("errors") ? "kinseam-err.txt" : which.equals("perf") ? "kinseam-perf.txt" : which.equals("input") ? "kinseam-input.txt" : "kinseam-log.txt";
        File f = new File(System.getProperty("user.dir"), name);
        if (which.equals("show")) {
            f = AlcShowLog.newest();
            if (f == null) {
                return "No show yet in " + AlcShowLog.root() + " (one starts when the picture first goes out, or at the first Mark This).";
            }
            name = f.getPath();
        }
        if (!f.exists()) {
            return "No " + name + " in " + f.getParent() + " (it is written when Kinseam is started from Start Kinseam.bat or the installer's shortcut).";
        }
        RandomAccessFile r = new RandomAccessFile(f, "r");
        try {
            long len = r.length();
            int want = Math.min((int) len, Math.max(4096, lines * 200));
            byte[] b = new byte[want];
            r.seek(len - want);
            r.readFully(b);
            String[] all = new String(b, UTF8).split("\r?\n");
            StringBuilder sb = new StringBuilder(name + " (last " + Math.min(lines, all.length) + " lines):\n");
            for (int i = Math.max(0, all.length - lines); i < all.length; i++) {
                sb.append(all[i]).append('\n');
            }
            return sb.toString();
        } finally {
            r.close();
        }
    }

    // ------------------------------------------------------------ panels, size, background

    /** what has the keys now, for tests: "text" for a text box, else the kind of component */
    private static String focusName() {
        java.awt.Component c = java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        if (c == null) {
            return "none";
        }
        return c instanceof javax.swing.text.JTextComponent ? "text" : c.getClass().getName();
    }

    /** Kinseam: where a side panel is - its own window, or a bay inside the main window */
    static Map<String, Object> placeOf(boolean inside, boolean open, AlcSideBay bay) {
        Map<String, Object> o = new LinkedHashMap<String, Object>();
        o.put("inside", inside);
        o.put("open", open);
        if (bay != null) {
            o.put("bay_width", bay.bayWidth());
            o.put("shut", bay.isShut());
            if (bay.isShowing()) {
                java.awt.Point p = bay.getLocationOnScreen();
                o.put("bay", Json.arr(p.x, p.y, bay.getWidth(), bay.getHeight()));
            }
        }
        java.awt.Dimension c = Alchemy.canvas.getSize();
        o.put("canvas", Json.arr(c.width, c.height));
        return o;
    }

    /** said after a file was deleted */
    private static final String BIN = " Its file is kept in the Deleted folder beside the others: moved back up, it is there again.";

    static Object showPanel(String panel, boolean show) throws Exception {
        return showPanel(panel, show, null);
    }

    static Object showPanel(String panel, boolean show, Boolean inside) throws Exception {
        if (panel.equals("brushes")) {
            java.lang.reflect.Method m = AlcToolBar.class.getDeclaredMethod("brushPanel");
            m.setAccessible(true);
            AlcBrushPanel bp = (AlcBrushPanel) m.invoke(Alchemy.toolBar);
            if (inside != null) {
                bp.setInside(inside.booleanValue());
            }
            if (show) {
                bp.open();
            } else {
                bp.close();
            }
            Map<String, Object> o = Json.obj("panel", "brushes", "place", placeOf(bp.isInside(), bp.isOpen(), AlcWindow.rightBay));
            o.putAll(bp.layoutReport());
            return o;
        } else if (panel.equals("audio") || panel.equals("brush_list")) {
            // Kinseam: the left dock's two tabs
            String tab = panel.equals("audio") ? AlcAudioDock.AUDIO : AlcAudioDock.BRUSHES;
            AlcAudioDock d = ((AlcToolBar) Alchemy.toolBar).audioDock();
            if (inside != null) {
                d.setInside(inside.booleanValue());
            }
            if (show) {
                d.openTab(tab);
            } else if (d.isOpen() && tab.equals(d.tab())) {
                d.close();
            }
            if (show && panel.equals("brush_list")) {
                List<Object> where = new ArrayList<Object>();
                for (int[] r : d.brushList().screenRows()) {
                    where.add(r == null ? null : Json.arr(r[0], r[1], r[2], r[3]));
                }
                int[] sb = d.brushList().screenSearch();
                return Json.obj("tab", d.tab(), "query", d.brushList().query(), "rows", d.brushList().shown(), "screen", where, "tabs", d.brushList().screenTabs(),
                        "search", sb == null ? null : Json.arr(sb[0], sb[1], sb[2], sb[3]),
                        "place", placeOf(d.isInside(), d.isOpen(), AlcWindow.leftBay), "focus", focusName());
            }
            return Json.obj("panel", panel, "tab", d.tab(), "place", placeOf(d.isInside(), d.isOpen(), AlcWindow.leftBay));
        } else if (panel.equals("effects")) {
            if (AlcGpuFx.isPanelVisible() != show) {
                AlcGpuFx.togglePanel(Alchemy.window);
            }
        } else if (panel.equals("songs")) {
            if (AlcSongsPanel.peek() == null || AlcSongsPanel.get().isUp() != show) {
                if (show || AlcSongsPanel.peek() != null) {
                    AlcSongsPanel.get().toggle();
                }
            }
        } else if (panel.equals("clips")) {
            AlcClipsWindow.setShown(show);
        } else if (panel.equals("puppets") && show) {
            AlcPuppetWindow.open();
        } else if (panel.equals("player")) {
            if (show) {
                AlcPlayerWindow.open();
            } else {
                AlcPlayerWindow.close();
            }
        } else if (panel.equals("brush_puck") || panel.equals("color_puck")) {
            AlcPuck.setShown(panel.equals("brush_puck") ? AlcPuck.BRUSH : AlcPuck.COLOR, show);
            AlcMenuBar.refreshPuckItems();
        } else if (!show) {
            return "Close " + panel + " with its own close button.";
        } else if (panel.equals("spout") || panel.equals("layers") || panel.equals("midi") || panel.equals("preferences") || panel.equals("shortcuts")) {
            final String which = panel;
            // later: some of these wait for the person to close them
            SwingUtilities.invokeLater(new Runnable() {

                public void run() {
                    if (which.equals("spout")) {
                        ((AlcToolBar) Alchemy.toolBar).openSpoutOptions();   // the one panel, not a second
                    } else if (which.equals("layers")) {
                        ((AlcToolBar) Alchemy.toolBar).openLayers();
                    } else if (which.equals("midi")) {
                        Alchemy.shortcuts.showMidi();
                    } else if (which.equals("preferences")) {
                        Alchemy.preferences.showWindow();
                    } else {
                        Alchemy.shortcuts.showWindow();
                    }
                }
            });
        } else {
            throw new Oops("No panel \"" + panel + "\".");
        }
        return (show ? "Opened " : "Closed ") + panel + ".";
    }

    static Object canvasSize(Map<String, Object> a) {
        if (bool(a, "fit", false)) {
            AlcCanvasSize.set(0, 0);
        } else if (a.get("width") != null && a.get("height") != null) {
            AlcCanvasSize.set((int) num(a, "width", 0), (int) num(a, "height", 0));
        }
        return Json.obj("canvas", Alchemy.canvas.getWidth() + "x" + Alchemy.canvas.getHeight(),
                "setting", AlcCanvasSize.fixed() == null ? "fit window" : AlcCanvasSize.fixed().width + "x" + AlcCanvasSize.fixed().height);
    }

    static Object background(Map<String, Object> a) throws Exception {
        AlcCanvas c = Alchemy.canvas;
        if (a.get("path") != null) {
            File f = new File(str(a, "path", null));
            if (!f.exists()) {
                throw new Oops("No file " + f);
            }
            java.awt.Image image = AlcUtil.getImage(f.toURI().toURL());
            if (image == null) {
                throw new Oops("Couldn't read the picture " + f);
            }
            Rectangle vr = c.getVisibleRect();
            c.setImageLocation((vr.width - image.getWidth(null)) / 2, (vr.height - image.getHeight(null)) / 2);
            c.setImageDisplay(true);
            c.setImage(AlcUtil.getBufferedImage(image));
        }
        if (a.get("show") != null) {
            c.setImageDisplay(bool(a, "show", true));
        }
        if (a.get("only_on_my_screen") != null) {
            c.setImagePrivate(bool(a, "only_on_my_screen", true));
        }
        c.redraw();
        return Json.obj("image_loaded", c.isImageSet(), "shown", c.isImageDisplayEnabled(), "only_on_my_screen", c.isImagePrivate());
    }
}
