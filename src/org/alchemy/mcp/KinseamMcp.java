/*
 * Kinseam - a live drawing instrument, mended from Alchemy
 * Copyright (C) 2026 the Kinseam contributors. GPL v3 or later (see LICENSE.md).
 */
package org.alchemy.mcp;

import org.alchemy.core.AlcTime;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintStream;
import java.io.Writer;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The Kinseam MCP server. Claude (Desktop, Code, or any MCP client) starts it and talks to it over
 * stdin/stdout (JSON-RPC, MCP stdio transport); it passes each tool call to the running Kinseam
 * (AlcControl, on 127.0.0.1 with the key in Kinseam's "mcp" folder) and can start Kinseam itself.
 *
 *   java -cp Kinseam.jar org.alchemy.mcp.KinseamMcp [--dir <Kinseam folder>]
 */
public final class KinseamMcp {

    static final String VERSION = "1.0.0";
    static final String[] PROTOCOLS = {"2025-06-18", "2025-03-26", "2024-11-05"};
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final PrintStream LOG = System.err;

    private final File dir;
    private Socket socket;
    private BufferedReader sockIn;
    private Writer sockOut;

    KinseamMcp(File dir) {
        this.dir = dir;
    }

    public static void main(String[] args) throws Exception {
        File dir = null;
        for (int i = 0; i + 1 < args.length; i++) {
            if (args[i].equals("--dir")) {
                dir = new File(args[i + 1]);
            }
        }
        if (dir == null && System.getenv("KINSEAM_DIR") != null) {
            dir = new File(System.getenv("KINSEAM_DIR"));
        }
        if (dir == null) {
            dir = jarFolder();
        }
        // stdout carries the protocol only: anything else printed goes to stderr
        PrintStream protocol = new PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true, "UTF-8");
        System.setOut(LOG);
        new KinseamMcp(dir).run(new BufferedReader(new InputStreamReader(System.in, UTF8)), protocol);
    }

    static File jarFolder() {
        try {
            File f = new File(KinseamMcp.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            return f.isFile() ? f.getParentFile() : f;
        } catch (Exception e) {
            return new File(System.getProperty("user.dir"));
        }
    }

    void run(BufferedReader in, PrintStream out) throws Exception {
        LOG.println("Kinseam MCP " + VERSION + " - Kinseam folder: " + dir);
        String line;
        while ((line = in.readLine()) != null) {
            if (line.trim().length() == 0) {
                continue;
            }
            Object msg;
            try {
                msg = Json.parse(line);
            } catch (Exception e) {
                send(out, Json.obj("jsonrpc", "2.0", "id", null, "error", Json.obj("code", -32700, "message", "Parse error: " + e.getMessage())));
                continue;
            }
            if (msg instanceof List) {
                for (Object m : (List) msg) {
                    handle(m, out);
                }
            } else {
                handle(msg, out);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void handle(Object o, PrintStream out) {
        if (!(o instanceof Map)) {
            return;
        }
        Map<String, Object> m = (Map<String, Object>) o;
        Object id = m.get("id");
        String method = (String) m.get("method");
        if (method == null) {
            return;   // a response to something we never ask
        }
        Map<String, Object> params = m.get("params") instanceof Map ? (Map<String, Object>) m.get("params") : Json.obj();
        Object result;
        try {
            if (method.equals("initialize")) {
                String want = String.valueOf(params.get("protocolVersion"));
                String use = PROTOCOLS[0];
                for (String p : PROTOCOLS) {
                    if (p.equals(want)) {
                        use = p;
                    }
                }
                result = Json.obj("protocolVersion", use,
                        "capabilities", Json.obj("tools", Json.obj("listChanged", Boolean.FALSE)),
                        "serverInfo", Json.obj("name", "kinseam", "title", "Kinseam", "version", VERSION),
                        "instructions", INSTRUCTIONS);
            } else if (method.equals("ping")) {
                result = Json.obj();
            } else if (method.equals("tools/list")) {
                result = Json.obj("tools", McpTools.all());
            } else if (method.equals("tools/call")) {
                String name = String.valueOf(params.get("name"));
                Map<String, Object> args = params.get("arguments") instanceof Map ? (Map<String, Object>) params.get("arguments") : Json.obj();
                result = call(name, args);
            } else if (method.equals("resources/list")) {
                result = Json.obj("resources", Json.arr());
            } else if (method.equals("prompts/list")) {
                result = Json.obj("prompts", Json.arr());
            } else if (method.startsWith("notifications/")) {
                return;
            } else {
                if (id != null) {
                    send(out, Json.obj("jsonrpc", "2.0", "id", id, "error", Json.obj("code", -32601, "message", "Method not found: " + method)));
                }
                return;
            }
        } catch (Throwable t) {
            if (id != null) {
                send(out, Json.obj("jsonrpc", "2.0", "id", id, "error", Json.obj("code", -32603, "message", String.valueOf(t))));
            }
            return;
        }
        if (id != null) {
            send(out, Json.obj("jsonrpc", "2.0", "id", id, "result", result));
        }
    }

    private static synchronized void send(PrintStream out, Map<String, Object> msg) {
        out.print(Json.write(msg));
        out.print("\n");
        out.flush();
    }

    static final String INSTRUCTIONS = "Kinseam is a live drawing instrument for visuals (brushes that react to music, MIDI, Spout output to Resolume). "
            + "Start with kinseam_status (and start_kinseam if it isn't running). Draw with draw_stroke / draw_shape using the current brush; "
            + "pick brushes with list_brushes + select_brush; change any setting with list_controls + set_control; use screenshot (view output) to see the result. "
            + "undo takes back what you did to the canvas, colours and settings, but not to saved files: ask before you delete, rename or replace a scene, clip, brush, preset or set. "
            + "(Deleted scenes, clips and Brush Lab brushes are kept in a Deleted folder beside them; a deleted preset or a replaced file is gone.) "
            + "Kinseam may be in use for a live show: ask before clearing the canvas, taking away or swapping the puppet, "
            + "turning Spout off, or making big changes while music is playing. brush_lab and puppet explain themselves with action help.";

    // ------------------------------------------------------------ calls

    Map<String, Object> call(String name, Map<String, Object> args) throws Exception {
        if (name.equals("start_kinseam")) {
            return startKinseam();
        }
        String reply;
        try {
            reply = ask(name, args);
        } catch (Exception first) {
            close();
            try {
                reply = ask(name, args);   // Kinseam may have restarted: once more with a fresh link
            } catch (java.net.ConnectException | java.io.FileNotFoundException e) {
                return notRunning(name);
            } catch (Exception e) {
                close();
                return error("Lost the connection to Kinseam (" + e.getMessage() + "). Is it still open? Call kinseam_status to check.");
            }
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> r = (Map<String, Object>) Json.parse(reply);
        return r;
    }

    private Map<String, Object> notRunning(String name) {
        if (name.equals("kinseam_status")) {
            return text("{\n  \"running\": false,\n  \"kinseam_folder\": \"" + dir.getPath().replace("\\", "\\\\")
                    + "\",\n  \"note\": \"Kinseam isn't open, or 'Help > Let Claude Control Kinseam' is off. Call start_kinseam to open it.\"\n}");
        }
        return error("Kinseam isn't reachable: it isn't open, or 'Help > Let Claude Control Kinseam (MCP)' is off in its menu. "
                + "Call start_kinseam to open it with the connection on (if it is open with the option off, ask the person to turn it on).");
    }

    static Map<String, Object> text(String s) {
        return Json.obj("content", Json.arr(Json.obj("type", "text", "text", s)), "isError", Boolean.FALSE);
    }

    static Map<String, Object> error(String s) {
        return Json.obj("content", Json.arr(Json.obj("type", "text", "text", s)), "isError", Boolean.TRUE);
    }

    private String read(String file) throws java.io.IOException {
        File f = new File(new File(dir, "mcp"), file);
        if (!f.exists()) {
            throw new java.io.FileNotFoundException(f.getPath());
        }
        return new String(java.nio.file.Files.readAllBytes(f.toPath()), UTF8).trim();
    }

    private synchronized String ask(String tool, Map<String, Object> args) throws Exception {
        if (socket == null) {
            int port = Integer.parseInt(read("port.txt"));
            Socket s = new Socket();
            s.connect(new InetSocketAddress("127.0.0.1", port), 3000);
            s.setSoTimeout(180000);
            socket = s;
            sockIn = new BufferedReader(new InputStreamReader(s.getInputStream(), UTF8));
            sockOut = new OutputStreamWriter(s.getOutputStream(), UTF8);
        }
        sockOut.write(Json.write(Json.obj("token", read("token.txt"), "tool", tool, "args", args)));
        sockOut.write("\n");
        sockOut.flush();
        String line = sockIn.readLine();
        if (line == null) {
            throw new java.io.EOFException("Kinseam closed the connection");
        }
        return line;
    }

    private synchronized void close() {
        try {
            if (socket != null) {
                socket.close();
            }
        } catch (Exception ignore) {
        }
        socket = null;
    }

    private Map<String, Object> startKinseam() throws Exception {
        try {
            close();
            ask("kinseam_status", Json.obj());
            return text("Kinseam is already open and connected.");
        } catch (Exception notYet) {
            close();
        }
        File jar = new File(dir, "Kinseam.jar");
        if (!jar.exists()) {
            return error("Kinseam.jar isn't in " + dir + ".");
        }
        boolean win = System.getProperty("os.name").toLowerCase().contains("win");
        File runtime = new File(dir, "runtime" + File.separator + "bin" + File.separator + (win ? "javaw.exe" : "java"));
        File own = new File(System.getProperty("java.home"), "bin" + File.separator + (win ? "javaw.exe" : "java"));
        String java = runtime.exists() ? runtime.getPath() : own.exists() ? own.getPath() : "java";
        List<String> cmd = new ArrayList<String>();
        cmd.add(java);
        cmd.add("--enable-native-access=ALL-UNNAMED");
        // the low-pause collector (as the installer's shortcuts), unless it's an unknown Java from the PATH
        if (runtime.exists() || (own.exists() && javaAtLeast(21))) {
            cmd.add("-XX:+UseZGC");
            cmd.add("-XX:SoftMaxHeapSize=768m");
        }
        cmd.add("-Djava.library.path=lib");
        cmd.add("-Dkinseam.mcp=true");
        cmd.add("-jar");
        cmd.add("Kinseam.jar");
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.directory(dir);
        pb.redirectOutput(ProcessBuilder.Redirect.appendTo(new File(dir, "kinseam-log.txt")));
        pb.redirectError(ProcessBuilder.Redirect.appendTo(new File(dir, "kinseam-err.txt")));
        Process p = pb.start();
        long until = AlcTime.ms() + 90000;
        while (AlcTime.ms() < until) {
            Thread.sleep(1000);
            if (!p.isAlive()) {
                return error("Kinseam closed right after starting (exit code " + p.exitValue() + "). See read_log errors, or kinseam-err.txt in " + dir + ".");
            }
            try {
                close();
                ask("kinseam_status", Json.obj());
                Thread.sleep(2500);   // let the first frames render, so a screenshot right away shows the canvas
                String r = ask("kinseam_status", Json.obj());
                return text("Kinseam is open and connected.\n" + ((Map) ((List) ((Map) Json.parse(r)).get("content")).get(0)).get("text"));
            } catch (Exception wait) {
                close();
            }
        }
        return error("Kinseam was started but didn't answer within 90 seconds. Check it on screen, then call kinseam_status.");
    }

    /** Is the Java running this at least the given version? */
    static boolean javaAtLeast(int v) {
        try {
            String spec = System.getProperty("java.specification.version", "1.8");
            return Integer.parseInt(spec.startsWith("1.") ? spec.substring(2) : spec) >= v;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
