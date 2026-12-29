package org.alchemy.core;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What Claude is told about Kinseam's tools: short, complete, and the same in MCP.md. */
public class ToolTextCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        fails += ok ? 0 : 1;
    }

    static List<?> options(Map<?, ?> tool, String name) {
        Map<?, ?> p = (Map<?, ?>) ((Map<?, ?>) tool.get("inputSchema")).get("properties");
        return (List<?>) ((Map<?, ?>) p.get(name)).get("enum");
    }

    public static void main(String[] a) throws Exception {
        String md = new String(Files.readAllBytes(new File("MCP.md").toPath()), "UTF-8");
        List<?> tools = org.alchemy.mcp.McpTools.all();
        int total = 0;
        for (Object o : tools) {
            Map<?, ?> t = (Map<?, ?>) o;
            String name = (String) t.get("name"), text = (String) t.get("description");
            total += text.length();
            if (text.length() > 1600) {
                need(false, name + ": " + text.length() + " characters; put the detail in its help action");
            }
            if (!md.contains("`" + name + "`")) {
                need(false, name + " is in MCP.md");
            }
            if (name.equals("brush_lab") || name.equals("puppet")) {
                need(options(t, "action").contains("help") && text.contains("help"), name + " says there is help");
                String all = text + AlcToolHelp.of(name, "all");
                for (Object act : options(t, "action")) {
                    if (!Pattern.compile("\\b" + act + "\\b").matcher(all).find()) {
                        need(false, name + " explains " + act);
                    }
                }
                for (Object topic : options(t, "topic")) {
                    need(AlcToolHelp.of(name, (String) topic).length() > 60, name + " help on " + topic);
                }
            }
            if (name.equals("show_panel")) {
                need(options(t, "panel").contains("puppets"), "show_panel opens the Puppets window");
            }
        }
        need(total < 26000, "all the descriptions together: " + total + " characters");
        Matcher m = Pattern.compile("\\((\\d+) tools\\)").matcher(md);
        need(m.find() && Integer.parseInt(m.group(1)) == tools.size(), "MCP.md counts " + tools.size() + " tools");
        need(md.contains("Tunnel"), "MCP.md names every Motion style");

        Field f = Class.forName("org.alchemy.mcp.KinseamMcp").getDeclaredField("INSTRUCTIONS");
        f.setAccessible(true);
        String s = (String) f.get(null);
        need(!s.contains("Everything you change can be undone") && !md.contains("Everything Claude changes can be undone"), "no promise that everything can be undone");
        need(s.contains("Deleted") && s.contains("delet") && s.contains("puppet"), "it asks before deleting a file, and before taking the puppet away");

        // every setting a Brush Lab brush can have is in the help
        String help = AlcToolHelp.of("brush_lab", "all");
        for (String key : new String[]{"flow.source", "flow.walls", "flow.gap", "path.scope", "path.comb", "path.copykind", "path.crawlmode", "Ln.pattern", "Ln.field", "Ln.emiton",
            "Ln.particle", "Ln.form", "Ln.shading", "Ln.texture", "Ln.colour", "Ln.gradient", "Ln.pingpong", "Ln.swap", "Ln.nib", "life.keep", "life.listen", "life.swell",
            "life.ripbass", "life.trail", "life.split", "life.wear", "pins =", "toolbar.size", "variation =", "wire =", "nodebrush = 1", "group g1"}) {
            if (!help.contains(key)) {
                need(false, "the help has " + key);
            }
        }
        System.out.println(fails == 0 ? "TOOL TEXT OK" : "TOOL TEXT FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
