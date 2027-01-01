package org.alchemy.core;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Brush Lab and Puppet Layers have the same signal nodes, wherever they make sense in both, and they give the same.
 * A new one in either list fails here until the other has it too, or NOT_THERE or NOT_HERE says why it can't.
 */
public class NodeMatchCheck {

    static void need(boolean ok, String what) {
        GraphRunCheck.need(ok, what);
    }

    /** in the Brush Lab only, and why */
    static final Map<String, String> NOT_THERE = new LinkedHashMap<String, String>();
    /** in Puppet Layers only, and why */
    static final Map<String, String> NOT_HERE = new LinkedHashMap<String, String>();

    static {
        for (String s : new String[]{"src-pressure", "src-speed", "src-tilt", "pencurve", "penattack", "dwell", "strokedirection", "leandirection"}) {
            NOT_THERE.put(s, "reads the pen along a stroke: a puppet has none");
        }
        for (String s : new String[]{"src-along", "travel", "spectrumalong"}) {
            NOT_THERE.put(s, "differs from place to place on a line: a part moves as a whole");
        }
        for (String s : new String[]{"src-age", "src-random", "strokesback"}) {
            NOT_THERE.put(s, "differs from stroke to stroke");
        }
        for (String s : new String[]{AlcNodes.PIN, AlcNodes.CPIN}) {
            NOT_THERE.put(s, "every slider of a puppet takes a MIDI knob as it is");
        }
        NOT_HERE.put("signal", "one node for every source: they are compared by name");
        NOT_HERE.put(AlcPuppet.JOINT, "hangs parts on parts");
        NOT_HERE.put(AlcPuppet.PART, "a piece of a puppet");
    }

    static void lists() {
        List<String> signals = Arrays.asList(AlcPuppetRig.SIGNALS);
        for (AlcNodes.Type t : AlcNodes.all()) {
            if (!t.group.equals("Signals")) {
                continue;
            }
            boolean there = AlcNodes.source(t.id) != null ? signals.contains(AlcNodes.source(t.id)) : AlcPuppet.TYPES.containsKey(t.id);
            if (there == NOT_THERE.containsKey(t.id)) {
                need(false, t.name + (there ? " is in both: take it off the list of exceptions" : " is not in Puppet Layers. Add it there, or say here why it can't be"));
            }
        }
        for (String s : signals) {
            if (!AlcNodes.sourceId(s).startsWith("src-") || AlcNodes.get(AlcNodes.sourceId(s)) == null) {
                need(false, "the signal " + s + " is not in the Brush Lab");
            }
        }
        for (AlcPuppet.Type t : AlcPuppet.TYPES.values()) {
            AlcNodes.Type b = AlcNodes.get(t.id);
            if ((b == null) != NOT_HERE.containsKey(t.id)) {
                need(false, t.name + " of Puppet Layers is not in the Brush Lab. Add it there, or say here why it can't be");
            }
            if (b != null && !t.name.equals(b.name)) {
                need(false, t.id + " has two names: " + t.name + " and " + b.name);
            }
            if (t.shared) {
                need(t.set.length == b.settings.size() && t.ins.length == b.in.size(), t.name + " has the same settings and sockets in both");
            }
        }
        need(AlcPuppet.byGroup().size() == AlcPuppet.TYPES.size(), "every kind is in the lists of nodes to add");
    }

    // ---------------------------------------------------------------- what they give

    /** music is 0 to 1: a Remap in front of each socket makes it -4 to 4 */
    static float heard(float v) {
        return (v + 4) / 8;
    }

    /** a node x with Bass in A, and Kick in B if it has one: what it gives after each frame of 16 ms, in the brush */
    static float[] brush(String type, Map<String, String> set, boolean plugged, float[][] in) {
        AlcNodes.Type t = AlcNodes.get(type);
        StringBuilder b = new StringBuilder("node x " + type + " 0 0\nnode s src-bass 0 0\nnode k src-kick 0 0\nnode s4 remap 0 0\nset s4.tolo = -4\nset s4.tohi = 4\nnode k4 remap 0 0\nset k4.tolo = -4\nset k4.tohi = 4\nwire s.o -> s4.a\nwire k.o -> k4.a\nnode r rays 0 0\nnode l layer 0 0\n");
        for (Map.Entry<String, String> e : set.entrySet()) {
            b.append("set x.").append(e.getKey()).append(" = ").append(e.getValue()).append('\n');
        }
        for (int i = 0; plugged && i < t.in.size(); i++) {
            b.append("wire ").append(i == 0 ? "s4" : "k4").append(".o -> x.").append(t.in.get(i).id).append('\n');
        }
        b.append("wire x.o -> r.length\nwire pen.o -> r.a\nwire r.o -> l.a\nwire l.o -> out.1\n");
        AlcGraphRun r = GraphRunCheck.run(b.toString());
        GraphRunCheck.Fake f = new GraphRunCheck.Fake();
        float[] out = new float[in.length];
        GraphRunCheck.now = 0;
        for (int i = 0; i < in.length; i++) {
            f.is.put("Bass", heard(in[i][0]));
            f.is.put("Kick", heard(in[i][1]));
            GraphRunCheck.frame(r, f, 100);
            if (r.op("x") == null || r.op("x").failed != null) {
                need(false, type + " works in a brush: " + (r.op("x") == null ? "it isn't there" : r.op("x").failed));
                return out;
            }
            out[i] = ((AlcGraphNodes.Sig) r.op("x")).at(r.mid);
        }
        return out;
    }

    /** ...and in a puppet */
    static float[] puppet(String type, Map<String, String> set, boolean plugged, final float[][] in) {
        AlcPuppet p = new AlcPuppet();
        AlcPuppet.Node x = p.add(type, "", 0, 0), s = p.add("signal", "Bass", 0, 0), k = p.add("signal", "Kick", 0, 0);
        for (Map.Entry<String, String> e : set.entrySet()) {
            AlcPuppet.Setting q = x.t.setting(e.getKey());
            x.set(q.key, q.choices != null ? AlcRecipe.indexOf(q.choices, e.getValue()) : q.typed(e.getValue()));
        }
        for (int i = 0; plugged && i < x.t.ins.length; i++) {
            AlcPuppet.Node four = p.add("remap", "", 0, 0);
            four.set("tolo", -400);
            four.set("tohi", 400);
            p.wire(i == 0 ? s : k, four, "a");
            p.wire(four, x, x.t.ins[i][0]);
        }
        String text = p.write();
        try {
            p = AlcPuppet.read(text);
        } catch (java.io.IOException e) {
            need(false, type + " can be read: " + e);
        }
        if (!p.write().equals(text)) {
            need(false, type + " is saved and read again");
        }
        AlcPuppetRig r = new AlcPuppetRig();
        float[] out = new float[in.length];
        for (int i = 0; i < in.length; i++) {
            final int n = i;
            r.step(p, name -> heard(in[n][name.equals("Bass") ? 0 : 1]), (i + 1) * 0.016, 0.016f);
            out[i] = r.value(x.id);
        }
        return out;
    }

    static float[] both(String type, String set, boolean plugged, float[][] in) {
        Map<String, String> m = new LinkedHashMap<String, String>();
        for (String s : set.isEmpty() ? new String[0] : set.split(", ")) {
            m.put(s.substring(0, s.indexOf('=')), s.substring(s.indexOf('=') + 1));
        }
        float[] a = brush(type, m, plugged, in), b = puppet(type, m, plugged, in);
        for (int i = 0; i < a.length; i++) {
            if (Math.abs(a[i] - b[i]) > 0.002) {
                need(false, type + " " + set + (plugged ? "" : " (nothing in)") + " gives " + a[i] + " in a brush and " + b[i] + " in a puppet, frame " + i);
                break;
            }
        }
        return b;
    }

    /** one frame: a and b in, what comes out */
    static void gives(String type, String set, double a, double b, double want) {
        float v = both(type, set, true, new float[][]{{(float) a, (float) b}})[0];
        need(Math.abs(v - want) < 0.002, AlcNodes.get(type).name + (set.isEmpty() ? "" : " " + set) + " of " + a + ", " + b + ": " + v);
    }

    /** the same signal in, one frame after another */
    static float[][] row(double... v) {
        float[][] r = new float[v.length][];
        for (int i = 0; i < r.length; i++) {
            r[i] = new float[]{(float) v[i], (float) v[i]};
        }
        return r;
    }

    static void values() {
        gives("remap", "", 0, 0, 1);
        gives("remap", "", 0.5, 0, 3);
        gives("remap", "", 1, 0, 5);
        gives("remap", "tolo=5, tohi=1", 0.25, 0, 4);
        gives("remap", "fromhi=0.5", 0.9, 0, 5);
        gives("remap", "fromhi=0.5, ends=go on", 1, 0, 9);
        gives("remap", "fromhi=0.5, ends=start over", 0.75, 0, 3);
        gives("remap", "fromhi=0.5, ends=turn back", 0.625, 0, 4);
        gives("remap", "fromlo=1, fromhi=1", 0.4, 0, 1);
        gives("stairs", "count=5", 0.6, 0, 0.5);
        gives("stairs", "count=2", 0.6, 0, 1);
        gives("sine", "", 0.25, 0, 1);
        gives("sine", "", 0.75, 0, -1);
        gives("sine", "gives=0 to 1", 0.75, 0, 0);
        gives("sine", "waves=2", 0.125, 0, 1);
        gives("sine", "start=0.5", 0.25, 0, -1);
        gives("cosine", "", 0, 0, 1);
        gives("cosine", "", 0.5, 0, -1);
        gives("cosine", "", 0.25, 0, 0);
        gives("step", "", 0.49, 0, 0);
        gives("step", "", 0.5, 0, 1);
        gives("step", "soft=1", 0.5, 0, 0.5);
        gives("min", "", 0.7, 0.3, 0.3);
        gives("max", "", 0.7, 0.3, 0.7);
        gives("clamp", "lo=0.2, hi=0.6", 0.9, 0, 0.6);
        gives("clamp", "lo=0.2, hi=0.6", 0.1, 0, 0.2);
        gives("absolute", "", -0.4, 0, 0.4);
        gives("divide", "", 0.6, 0.3, 2);
        gives("divide", "", 0.6, 0, 0);
        gives("power", "", 0.5, 2, 0.25);
        gives("remainder", "", 0.7, 0.3, 0.1);
        gives("compare", "", 0.7, 0.3, 1);
        gives("compare", "is=below B", 0.7, 0.3, 0);
        gives("compare", "is=close to B", 0.35, 0.3, 1);
        int i = 0;
        String[] does = AlcNodes.get("logic").setting("does").choices;
        String want = "0001 0111 0110 1000 1110 0010 1100";   // for A and B off, B on, A on, both on
        for (String d : does) {
            for (int k = 0; k < 4; k++) {
                gives("logic", "does=" + d, k / 2, k % 2, want.charAt(i * 5 + k) - '0');
            }
            i++;
        }
        // the third socket has Kick too: While on gives what is in B
        gives("switch", "", 0.9, 0.3, 0.3);

        // nothing plugged in
        need(both("min", "or=0.25", false, row(0))[0] == 0.25f, "Min with nothing in: B by hand");
        need(both("switch", "off=3, on=-2", false, row(0))[0] == 3, "Switch with nothing in: Off by hand");
        float[] w = both("sine", "speed=60", false, new float[63][2]);   // a wave a second: 62.5 frames
        float lo = 1, hi = -1;
        for (float v : w) {
            lo = Math.min(lo, v);
            hi = Math.max(hi, v);
        }
        need(lo < -0.99 && hi > 0.99 && Math.abs(w[62] - w[0]) < 0.06, "Sine with nothing in swings by itself, once a second at 60 a minute");

        // the ones that remember
        need(Arrays.toString(both("toggle", "", true, row(0, 1, 1, 0, 1, 0, 0.45, 1))).equals("[0.0, 1.0, 1.0, 1.0, 0.0, 0.0, 0.0, 1.0]"), "Toggle turns over on each hit");
        need(Arrays.toString(both("count", "to=3", true, row(0, 1, 0, 1, 0, 1, 0, 1))).equals("[0.0, 0.5, 0.5, 1.0, 1.0, 0.0, 0.0, 0.5]"), "Count goes up with each hit and round again");
        float[] h = both("hold", "", true, new float[][]{{0.3f, 0}, {0.4f, 0}, {0.6f, 1}, {0.9f, 1}, {0.2f, 0}, {0.1f, 1}});
        for (i = 0; i < h.length; i++) {
            h[i] = Math.round(h[i] * 1000) / 1000f;
        }
        need(Arrays.toString(h).equals("[0.3, 0.3, 0.6, 0.6, 0.6, 0.1]"), "Hold keeps what there was at the last hit: " + Arrays.toString(h));
        float[][] up = new float[60][];
        for (i = 0; i < up.length; i++) {
            up[i] = new float[]{i == 0 ? 0 : 1, 0};
        }
        float[] g = both("glide", "upms=320", true, up);
        need(g[1] > 0 && g[1] < 0.2 && g[20] > 0.9 && g[20] < 1 && g[59] > 0.99, "Glide takes its time: " + g[1] + ", " + g[20]);
    }

    /** every shared one, with anything in: a number, the same in both, and none is left out */
    static void all() {
        float[][] in = new float[200][];
        for (int i = 0; i < in.length; i++) {
            // in steps: a brush leaves out changes in the music too small to see
            in[i] = new float[]{Math.round(4 * Math.sin(i * 0.31) * (i % 50 < 10 ? 3 : 1)) / 4f, Math.round(4 * Math.cos(i * 0.17)) / 4f};
        }
        int n = 0;
        for (AlcNodes.Type t : AlcNodes.all()) {
            if (!t.shared) {
                continue;
            }
            n++;
            for (boolean plugged : new boolean[]{true, false}) {
                if (t.id.equals("hold") && !plugged) {
                    continue;   // by chance: each node has its own
                }
                for (float v : both(t.id, "", plugged, in)) {
                    if (Float.isNaN(v) || Float.isInfinite(v)) {
                        need(false, t.name + " gives a number");
                        break;
                    }
                }
                for (AlcNodes.Setting s : t.settings) {
                    for (String c : s.choices != null ? s.choices : new String[]{AlcRecipe.num(s.min), AlcRecipe.num(s.max)}) {
                        both(t.id, s.key + "=" + c, plugged, in);
                    }
                }
            }
        }
        need(n == AlcNodeChange.all().size() - 1, "all " + n + " shared nodes give the same in both (Delay is in both too, each with its own)");
    }

    public static void main(String[] a) {
        lists();
        values();
        all();
        System.out.println(GraphRunCheck.fails == 0 ? "NODE MATCH OK" : "NODE MATCH FAILED " + GraphRunCheck.fails);
        System.exit(GraphRunCheck.fails == 0 ? 0 : 1);
    }
}
