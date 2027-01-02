/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Kinseam: the nodes a node brush is made of. One Type each: its sockets, its settings with their
 * limits, and its words. The editor, the browser, the file reader, the connection rules and Claude's
 * brush tools are all made from this list. Limits come from AlcRecipe.range where a list brush has
 * the same setting. What each node does is in AlcGraphNodes.
 */
public final class AlcNodes {

    /** What a wire carries */
    public enum Kind {
        SIGNAL("signal"), PATH("path"), POINTS("points"), MARKS("marks"), COLOUR("colour"), LAYER("layer");
        /** as it reads in a sentence */
        public final String word;

        Kind(String word) {
            this.word = word;
        }

        /** "a path", "points" */
        public String one() {
            return this == POINTS || this == MARKS ? word : "a " + word;
        }
    }

    /** A place to plug a wire in, or out of */
    public static final class Socket {

        public final String id, label;
        public final Kind kind;

        Socket(String id, String label, Kind kind) {
            this.id = id;
            this.label = label;
            this.kind = kind;
        }
    }

    /** A number, a choice or a colour; each is also a socket of the same name */
    public static final class Setting {

        public final String key, label, tip;
        public final float min, max, def;
        /** the choices of a list, and which it starts on (null: not a list) */
        public final String[] choices;
        public final int first;
        /** a colour's start (null: not a colour) */
        public final Color colour;
        /** length: in pixels, scaled by the toolbar's Size; whole: one value for a whole line; counts: changes how many there are */
        public boolean length, whole, counts;
        /** set by hand only: it has no socket */
        public boolean fixed;
        /** a picture's name or none, not only one of its choices */
        public boolean names;
        /** read by the brush, not by the marks: a change needs nothing drawn again */
        boolean aside;
        /** newer than brushes that have the node: those below it were put there without room for it */
        boolean late;
        /** the foldaway section it is in, one of SECTIONS (null: always in sight) */
        public String section;

        private Setting(String key, String label, String tip, float min, float max, float def, String[] choices, int first, Color colour) {
            this.key = key;
            this.label = label;
            this.tip = tip;
            this.min = min;
            this.max = max;
            this.def = def;
            this.choices = choices;
            this.first = first;
            this.colour = colour;
        }

        /** What its socket takes */
        public Kind takes() {
            return colour != null ? Kind.COLOUR : Kind.SIGNAL;
        }

        public float clamp(float v) {
            return Float.isNaN(v) || Float.isInfinite(v) ? def : Math.max(min, Math.min(max, v));
        }

        private Setting px() {
            length = true;
            return this;
        }

        private Setting whole() {
            whole = true;
            return this;
        }

        private Setting counts() {
            whole = counts = true;
            return this;
        }

        private Setting fixed() {
            fixed = true;
            return this;
        }

        private Setting aside() {
            aside = true;
            return this;
        }

        private Setting late() {
            late = true;
            return this;
        }

        private Setting names() {
            names = fixed = true;
            return this;
        }

        private Setting in(String section) {
            this.section = section;
            return this;
        }
    }

    /** One kind of node */
    public static final class Type {

        public final String id, name, group, sub, tip;
        public final List<Socket> in = new ArrayList<Socket>(), out = new ArrayList<Socket>();
        public final List<Setting> settings = new ArrayList<Setting>();
        /** Puppet Layers has it too, made from this very entry; what it does is in AlcNodeChange */
        boolean shared;

        Type(String id, String name, String group, String sub, String tip) {
            this.id = id;
            this.name = name;
            this.group = group;
            this.sub = sub;
            this.tip = tip;
        }

        private Type in(String id, String label, Kind k) {
            in.add(new Socket(id, label, k));
            return this;
        }

        private Type out(String id, String label, Kind k) {
            out.add(new Socket(id, label, k));
            return this;
        }

        private Type set(Setting... s) {
            settings.addAll(Arrays.asList(s));
            return this;
        }

        public Setting setting(String key) {
            for (Setting s : settings) {
                if (s.key.equals(key)) {
                    return s;
                }
            }
            return null;
        }

        private Type shared() {
            shared = true;
            return this;
        }

        /** The plain socket of this name (settings have their own) */
        public Socket socket(String id, boolean output) {
            for (Socket s : output ? out : in) {
                if (s.id.equals(id)) {
                    return s;
                }
            }
            return null;
        }

        /** What goes into a socket or setting of this name; null if there is none. The Brush has one for each layer */
        public Kind takes(String port) {
            Socket s = socket(port, false);
            if (s != null) {
                return s.kind;
            }
            Setting t = setting(port);
            if (t != null) {
                return t.fixed ? null : t.takes();
            }
            return BRUSH.equals(id) && isLayer(port) ? Kind.LAYER : null;
        }
    }

    /** what the pen does, for a Pen path that fills */
    public static final String LOOP = "close the loop", TAP = "tap to fill";
    public static final String BRUSH = "brush", PEN = "pen", PIN = "pin", CPIN = "cpin", LAYER = "layer", SVG = "mysvg";
    /** what a contour's colour goes by */
    static final String[] LINES_BY = {"along", "inward", "line by line", "by chance"};
    public static final String[] GROUPS = {"Signals", "Paths", "Points", "Marks", "Colours", "Layers"};
    private static final Map<String, Type> ALL = new LinkedHashMap<String, Type>();
    /** a source node's id > its source's name */
    private static final Map<String, String> SOURCES = new LinkedHashMap<String, String>();

    private AlcNodes() {
    }

    public static Collection<Type> all() {
        return Collections.unmodifiableCollection(ALL.values());
    }

    public static Type get(String id) {
        return ALL.get(id);
    }

    /** The source (AlcLab.sources()) a node reads, or null */
    public static String source(String type) {
        return SOURCES.get(type);
    }

    /** Does a node read the pen: decided as you draw? */
    static boolean isPenSignal(String type) {
        Type t = get(type);
        return t != null && "Pen".equals(t.sub);
    }

    static String sourceId(String source) {
        return "src-" + source.toLowerCase(Locale.ROOT).replace(' ', '-');
    }

    /** Is this one of the Brush's places for a layer (not one of its settings)? */
    static boolean isLayer(String port) {
        return port.matches("[1-9][0-9]?");
    }

    /** The foldaway sections of a node: how they are saved, and what they are called */
    static final String FLOW = "flow", LIFE = "life", LOOK = "look", MOVE = "move", MUSIC = "music", MORE = "more";
    private static final String[][] SECTIONS = {{FLOW, "Flow", "What moves the stroke after you let go"}, {LIFE, "Over time", "How strokes breathe, ripple the ink round them, age, wear, hush and dissolve"},
        {LOOK, "Look", "Metal, glass or oil slick, and a texture"}, {MOVE, "Move", "Moves the layer off the stroke, and Pulse, which breathes the canvas fluid"}, {MUSIC, "With the music", "What the beat, the bass and the hi-hats do to it"},
        {MORE, "More settings", "The settings used less often. One that is changed or has a wire is never folded away"}};

    /** What a node shows with the rest folded away. A type that isn't here shows all it has */
    private static final Map<String, String> MAIN = new java.util.HashMap<String, String>();

    static {
        for (String[] s : new String[][]{{"travel", "takes fades"}, {"spectrumalong", "low high"}, {"rows", "copies rowstep"}, {"orbit", "radius turn start"}, {"grow", "form length branches"},
            {"spray", "radius density soft"}, {"area", "spacing angle scatter"}, {"nib", "width thickness angle"}, {"lines", "count gap width"}, {"rays", "spacing length width"},
            {"weave", "join spacing width"}, {"stamps", "shape size turn"}, {"mysvg", "size turn"}, {"shape", "style width blend"}, {"hatch", "rows angle width"}, {"cells", "pattern style size"},
            {"contours", "field spacing width"}, {"particles", "particle speed size"}, {"repeat", "kind copies speed"}, {"feedback", "echoes zoom turn"}, {"alternate", "c1 c2 every"},
            {"vine", "size gap flowers grow shed wilt"}, {"roots", "depth density branches"}, {"topography", "lines spread width"}, {"lattice", "size width thickness"}, {"fieldlines", "density length twist"}, {"ramp", "by colours c1 c2 c3 c4 c5 c6 c7 c8"}}) {
            MAIN.put(s[0], s[1]);
        }
    }

    /** Does the node always show it? */
    static boolean main(Type t, Setting s) {
        String m = MAIN.get(t.id);
        return s.section == null && (m == null || one(s.key, m));
    }

    /** ...and as it is set now: one that was changed or has a wire is in sight too. While a setting is worked on it stays where it is */
    static boolean above(AlcGraph g, AlcGraph.Node n, Setting s) {
        Boolean was = n.touched.get(s.key);
        return main(get(n.type), s) || (was != null && (was || n.open.contains(MORE)) ? was : n.set.containsKey(s.key) || g.into(n.id, s.key) != null);
    }

    static String sectionName(String id) {
        for (String[] s : SECTIONS) {
            if (s[0].equals(id)) {
                return s[1];
            }
        }
        return null;
    }

    static String sectionTip(String id) {
        for (String[] s : SECTIONS) {
            if (s[0].equals(id)) {
                return s[2];
            }
        }
        return null;
    }

    /** Is it worth showing? Not one that does nothing until something else is on. One with a wire always is */
    static boolean shown(AlcGraph g, AlcGraph.Node n, Setting s) {
        if (g.into(n.id, s.key) != null) {
            return true;
        }
        if (get(n.type).shared) {
            return AlcNodeChange.shown(n.type, s.key, q -> g.into(n.id, q) != null, get(n.type).setting("runs") != null && "always".equals(g.choice(n, "runs")));
        }
        AlcGraph.Node b = g.brush();
        String k = s.key, src = b == null ? "off" : g.choice(b, "flow.source");
        if ("follow".equals(k)) {
            return !"off".equals(src);
        } else if (LOOK.equals(s.section)) {
            return "depth".equals(k) ? !"flat".equals(g.choice(n, "shading")) : !one(k, "strength grain grainx grainy") || !"none".equals(g.choice(n, "texture"));
        } else if ("weave".equals(n.type)) {
            return "reach".equals(k) ? "near".equals(g.choice(n, "join")) : !"times".equals(k) || "times".equals(g.choice(n, "join"));
        } else if ("rolling".equals(n.type)) {
            return "angle".equals(k) ? !"copy by copy".equals(g.choice(n, "colours")) : !one(k, "thin rest") || !"filled".equals(g.choice(n, "as"));
        } else if ("reach".equals(k)) {
            return on(g, n, "pulse");
        } else if (PEN.equals(n.type)) {
            return !"gap".equals(k) || TAP.equals(g.choice(n, "fill"));
        } else if ("hatch".equals(n.type)) {
            return "gap".equals(k) ? g.num(n, "count") > 1 || g.into(n.id, "count") != null : !"wavelength".equals(k) || on(g, n, "wave");
        } else if ("shape".equals(n.type)) {
            return !one(k, "angle steps") || !"one colour".equals(g.choice(n, "blend")) || "angle".equals(k) && n.like.length() > 0;
        } else if ("cells".equals(n.type)) {
            return "focus".equals(k) ? "voronoi".equals(g.choice(n, "pattern")) : "angle".equals(k) ? !"voronoi".equals(g.choice(n, "pattern"))
                    : "width".equals(k) ? !"fill".equals(g.choice(n, "style")) : "band".equals(k) ? "along the path".equals(g.choice(n, "fills")) : !"back".equals(k) || on(g, n, "burst");
        } else if ("contours".equals(n.type)) {
            return one(k, "sway snap drift") ? on(g, n, "moire") : "angle".equals(k) ? "lines".equals(g.choice(n, "field")) : !"band".equals(k) || "along the path".equals(g.choice(n, "fills"));
        } else if ("particles".equals(n.type)) {
            boolean flow = one(g.choice(n, "on"), "drawing steady"), stamps = "stamps".equals(g.choice(n, "particle"));
            return "rate".equals(k) ? flow : "amount".equals(k) ? !flow : "stretch".equals(k) ? "sparks".equals(g.choice(n, "particle")) : !one(k, "shape spin") || stamps;
        } else if ("alternate".equals(n.type)) {
            return !"fade".equals(k) || !"off".equals(g.choice(n, "swap"));
        } else if ("twotextures".equals(n.type)) {
            return !one(k, "c1 c2") || "own".equals(g.choice(n, "from"));
        } else if ("ramp".equals(n.type)) {
            boolean own = "own".equals(g.choice(n, "from"));
            if (k.startsWith("slide")) {
                return one(g.choice(n, "by"), "along across inward") && !"off".equals(g.choice(n, "pingpong")) && ("slide".equals(k) || !"off".equals(g.choice(n, "slide")));
            }
            return one(k, "swap fade") ? !"rainbow".equals(g.choice(n, "from")) && ("swap".equals(k) || !"off".equals(g.choice(n, "swap"))) : "place".equals(k) ? "by place".equals(g.choice(n, "by")) : one(k, "hold pingpong") ? one(g.choice(n, "by"), "along across inward") : one(k, "from by")
                    || own && ("colours".equals(k) || k.charAt(0) == 'c' && k.charAt(1) - '0' <= g.num(n, "colours"));
        } else if ("repeat".equals(n.type)) {
            String kind = g.choice(n, "kind");
            return one(k, "kind copies") || (k.startsWith("row") ? "row" : "spin").equals(kind);
        } else if ("grow".equals(n.type)) {
            boolean drawn = false;
            for (AlcGraph.Wire w : g.wires) {
                drawn |= w.from.equals(n.id) && "m".equals(w.out);
            }
            return "seek".equals(k) ? "threads".equals(g.choice(n, "form")) : one(k, "spurts still") ? on(g, n, "speed") : !one(k, "width by") || drawn;
        } else if (LIFE.equals(s.section)) {
            String on = one(k, "dissolve start") ? "keep" : one(k, "crumble thin chip") ? "wear" : one(k, "snap turn fringe ghostpitch") ? "split"
                    : one(k, "agefade ageclock agepath") ? "trail" : null;
            if (one(k, "ripback riprings ripspread")) {
                return on(g, n, "life.ripbass") || on(g, n, "life.ripkick") || on(g, n, "life.rippen");
            } else if (one(k, "ripstir")) {
                return on(g, n, "life.ripbass") || on(g, n, "life.ripkick");
            }
            if (on != null) {
                return on(g, n, "life." + on);
            } else if (one(k, "listen when ease")) {
                return "on".equals(g.choice(n, "life.hold")) || on(g, n, "life.grey") || on(g, n, "life.dim");
            }
            return !"life.stagger".equals(k) || on(g, n, "life.swell") || on(g, n, "life.kick") || on(g, n, "life.wobble");
        } else if (!FLOW.equals(s.section) || "flow.source".equals(k)) {
            return true;
        } else if ("off".equals(src)) {
            return false;
        } else if (one(k, "walls time easeout")) {
            return true;
        }
        boolean flag = "flag".equals(src), drift = "driftwood".equals(src), fluid = flag || drift || "fluid".equals(src);
        String walls = g.choice(n, "flow.walls");
        if (one(k, "pin wind angle flutter stiffness droop")) {
            return flag;
        } else if (one(k, "curl thickness stir")) {
            return fluid;
        } else if (one(k, "weight")) {
            return flag || drift;
        } else if (one(k, "spin")) {
            return drift;
        } else if (one(k, "strength size")) {
            return !flag && !drift;
        } else if (one(k, "detail")) {
            return "turbulence".equals(src) || "rise".equals(src);
        } else if (one(k, "change")) {
            return !flag && !drift && !"whirlpool".equals(src);
        } else if (one(k, "bounce")) {
            return drift || !flag && !"off".equals(walls);
        } else if (one(k, "gap")) {
            return !drift && !flag && !"off".equals(walls);
        }
        return drift || !flag && ("shapes".equals(walls) || "both".equals(walls));   // push
    }

    /** is a setting, by the last part of its name, one of these? */
    private static boolean one(String key, String these) {
        return (" " + these + " ").contains(" " + key.substring(key.indexOf('.') + 1) + " ");
    }

    private static boolean on(AlcGraph g, AlcGraph.Node n, String key) {
        return g.num(n, key) != 0 || g.into(n.id, key) != null;
    }

    /** What a folded section has going on, in a few words ("": nothing) */
    static String summary(AlcGraph g, AlcGraph.Node n, String section) {
        if (FLOW.equals(section)) {
            String s = g.choice(n, "flow.source");
            return "off".equals(s) ? "" : AlcNodeBox.cap(s);
        }
        if (LOOK.equals(section)) {
            String s = g.choice(n, "shading"), t = "none".equals(g.choice(n, "texture")) ? on(g, n, "travel") ? "Travel" : "" : "texture";
            return "flat".equals(s) ? AlcNodeBox.cap(t) : t.length() == 0 ? AlcNodeBox.cap(s) : AlcNodeBox.cap(s) + ", " + t;
        } else if (MOVE.equals(section)) {
            boolean m = on(g, n, "movex") || on(g, n, "movey"), p = on(g, n, "pulse");
            return m && p ? "Moved, Pulse" : m ? "Moved" : p ? "Pulse" : "";
        }
        StringBuilder b = new StringBuilder();
        if (MUSIC.equals(section)) {
            for (Setting s : get(n.type).settings) {
                if (MUSIC.equals(s.section) && !one(s.key, "back spurts still index") && on(g, n, s.key) && shown(g, n, s)) {
                    b.append(b.length() > 0 ? ", " : "").append(s.label);
                }
            }
            return b.toString();
        }
        for (String[] k : new String[][]{{"Keep", "keep"}, {"Hush", "grey", "dim"}, {"Breathe", "swell", "kick", "wobble", "flicker"}, {"Ripple", "ripbass", "ripkick", "rippen"}, {"Age", "trail"}, {"Ghosts", "split"}, {"Wear", "wear"}}) {
            boolean any = "Hush".equals(k[0]) && "on".equals(g.choice(n, "life.hold"));
            for (int i = 1; i < k.length; i++) {
                any |= on(g, n, "life." + k[i]);
            }
            b.append(any ? b.length() > 0 ? ", " + k[0] : k[0] : "");
        }
        return b.toString();
    }

    public static boolean isPin(String type) {
        return PIN.equals(type) || CPIN.equals(type);
    }

    private static Type add(Type t) {
        ALL.put(t.id, t);
        return t;
    }

    /** A setting of its own */
    private static Setting n(String key, String label, float min, float max, float def, String tip) {
        return new Setting(key, label, tip, min, max, def, null, 0, null);
    }

    /** A setting list brushes have too: their limits and words */
    private static Setting r(String key) {
        return r(key, AlcRecipe.range(key).def);
    }

    /** ...starting somewhere else (a node must do something the moment it is added) */
    private static Setting r(String key, float def) {
        AlcRecipe.Range g = AlcRecipe.range(key);
        return new Setting(key, g.label, words(g.tip), g.min, g.max, def, null, 0, null);
    }

    /** A list brush's words name the layers a setting is for ("Grow: how far..."); on a node that is plain */
    private static String words(String tip) {
        String t = tip.replaceFirst("^(Grow|Lines|Glitch|Copies in a row|Cells|Contours|Emit)(, [A-Za-z]+)*: ", "").replaceFirst("\\.? (Contours|Cracks): .*$", "");
        return Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }

    private static Setting list(String key, String label, String tip, String first, String... choices) {
        return new Setting(key, label, tip, 0, 0, 0, choices, Math.max(0, AlcRecipe.indexOf(choices, first)), null);
    }

    private static Setting c(String key, String label, int rgb, String tip) {
        return new Setting(key, label, tip, 0, 0, 0, null, 0, new Color(rgb));
    }

    /** The nodes Puppet Layers has too. What each does is in AlcNodeChange; that is all there is to add for a new one */
    private static void shared() {
        add(new Type("remap", "Remap", "Signals", "Remap", "Takes a signal from one range to another: 0 to 1 becomes 1 to 5")).in("a", "Signal", Kind.SIGNAL).out("o", "Value", Kind.SIGNAL).shared()
                .set(n("fromlo", "From low", -10, 10, 0, "The lowest the signal gets"),
                        n("fromhi", "From high", -10, 10, 1, "The highest the signal gets"),
                        n("tolo", "To low", -10, 10, 1, "What the lowest becomes"),
                        n("tohi", "To high", -10, 10, 5, "What the highest becomes. Less than To low turns it upside down"),
                        list("ends", "Past the ends", "Stop there: never further than To low and To high. Go on: it may. Start over: round again from the other end. Turn back: there and back", "stop there", "stop there", "go on", "start over", "turn back"));
        add(new Type("stairs", "Stairs", "Signals", "Remap", "Cuts a smooth signal into even steps")).in("a", "Signal", Kind.SIGNAL).out("o", "Value", Kind.SIGNAL).shared()
                .set(n("count", "Steps", 2, 32, 4, "How many levels there are from 0 to 1").whole());
        add(new Type("glide", "Glide", "Signals", "Remap", "Smooths a jumpy signal: it slides to where the signal is. What the pen did goes straight through")).in("a", "Signal", Kind.SIGNAL).out("o", "Value", Kind.SIGNAL).shared()
                .set(n("upms", "Rise time", 0, 4000, 200, "How long it takes to get up there, in milliseconds").whole(),
                        n("downms", "Fall time", 0, 4000, 600, "How long it takes to come down, in milliseconds").whole());
        add(new Type("sine", "Sine", "Signals", "Maths", "A smooth wave. Plug a signal in to bend it into waves, or nothing and it swings by itself")).in("a", "Signal", Kind.SIGNAL).out("o", "Value", Kind.SIGNAL).shared()
                .set(n("waves", "Waves", -16, 16, 1, "How many waves while the signal goes from 0 to 1"),
                        n("start", "Starts at", 0, 1, 0, "Where in the wave it starts: 0.5 is half a wave on"),
                        list("gives", "Gives", "-1 to 1: as in maths, to and fro. 0 to 1: never below nothing, for a size or a width", "-1 to 1", "-1 to 1", "0 to 1"),
                        list("runs", "Runs", "By itself: it swings on its own only with nothing plugged in. Always: it swings on top of the signal too, so a wave runs along the line with Along plugged in", "by itself", "by itself", "always").fixed(),
                        n("speed", "Waves a minute", 0, 600, 30, "How fast it swings on its own"));
        add(new Type("cosine", "Cosine", "Signals", "Maths", "The same wave as Sine, a quarter ahead: with one on each side of a movement, it goes round in a circle")).in("a", "Signal", Kind.SIGNAL).out("o", "Value", Kind.SIGNAL).shared()
                .set(n("waves", "Waves", -16, 16, 1, "How many waves while the signal goes from 0 to 1"),
                        n("start", "Starts at", 0, 1, 0, "Where in the wave it starts: 0.5 is half a wave on"),
                        list("gives", "Gives", "-1 to 1: as in maths, to and fro. 0 to 1: never below nothing, for a size or a width", "-1 to 1", "-1 to 1", "0 to 1"),
                        list("runs", "Runs", "By itself: it swings on its own only with nothing plugged in. Always: it swings on top of the signal too, so a wave runs along the line with Along plugged in", "by itself", "by itself", "always").fixed(),
                        n("speed", "Waves a minute", 0, 600, 30, "How fast it swings on its own"));
        add(new Type("step", "Step", "Signals", "Maths", "Nothing below the edge, all of it from there up")).in("a", "Signal", Kind.SIGNAL).out("o", "Value", Kind.SIGNAL).shared()
                .set(n("at", "Edge", -10, 10, 0.5f, "Where it goes from 0 to 1"),
                        n("soft", "Soft edge", 0, 1, 0, "How gradually it goes over. 0: at once"));
        add(new Type("min", "Min", "Signals", "Maths", "The smaller of the two: B is a ceiling for A")).in("a", "A", Kind.SIGNAL).in("b", "B", Kind.SIGNAL).out("o", "Value", Kind.SIGNAL).shared()
                .set(n("or", "B by hand", -10, 10, 0.5f, "What B is while nothing is plugged into it"));
        add(new Type("max", "Max", "Signals", "Maths", "The bigger of the two: B is a floor for A")).in("a", "A", Kind.SIGNAL).in("b", "B", Kind.SIGNAL).out("o", "Value", Kind.SIGNAL).shared()
                .set(n("or", "B by hand", -10, 10, 0.5f, "What B is while nothing is plugged into it"));
        add(new Type("clamp", "Clamp", "Signals", "Maths", "Keeps a signal between two limits")).in("a", "Signal", Kind.SIGNAL).out("o", "Value", Kind.SIGNAL).shared()
                .set(n("lo", "Lowest", -10, 10, 0, "It never gives less"),
                        n("hi", "Highest", -10, 10, 1, "It never gives more"));
        add(new Type("absolute", "Absolute", "Signals", "Maths", "Drops the minus: what goes below 0 comes up again")).in("a", "Signal", Kind.SIGNAL).out("o", "Value", Kind.SIGNAL).shared();
        add(new Type("divide", "Divide", "Signals", "Maths", "A divided by B. By nothing gives 0")).in("a", "A", Kind.SIGNAL).in("b", "B", Kind.SIGNAL).out("o", "Value", Kind.SIGNAL).shared()
                .set(n("or", "B by hand", -10, 10, 2, "What B is while nothing is plugged into it"));
        add(new Type("power", "Power", "Signals", "Maths", "A to the power of B: above 1 only the loud parts are left, below 1 the quiet ones come up")).in("a", "A", Kind.SIGNAL).in("b", "B", Kind.SIGNAL).out("o", "Value", Kind.SIGNAL).shared()
                .set(n("or", "B by hand", -10, 10, 2, "What B is while nothing is plugged into it"));
        add(new Type("remainder", "Remainder", "Signals", "Maths", "What is left of A after taking B off as often as it goes: one long rise becomes many short ones")).in("a", "A", Kind.SIGNAL).in("b", "B", Kind.SIGNAL).out("o", "Value", Kind.SIGNAL).shared()
                .set(n("or", "B by hand", -10, 10, 0.25f, "What B is while nothing is plugged into it"));
        add(new Type("compare", "Compare", "Signals", "Logic", "On while A is above B, or below it, or close to it")).in("a", "A", Kind.SIGNAL).in("b", "B", Kind.SIGNAL).out("o", "Value", Kind.SIGNAL).shared()
                .set(list("is", "On while A is", "Which way it compares", "above B", "above B", "below B", "close to B"),
                        n("or", "B by hand", -10, 10, 0.5f, "What B is while nothing is plugged into it"),
                        n("soft", "Soft edge", 0, 1, 0, "How gradually it goes over. 0: at once"));
        add(new Type("logic", "Logic", "Signals", "Logic", "On or off by two signals: only when the kick and the snare hit together, for example")).in("a", "A", Kind.SIGNAL).in("b", "B", Kind.SIGNAL).out("o", "Value", Kind.SIGNAL).shared()
                .set(list("does", "On with", "Both: A and B. Either: one of them will do. Only one: not when both are on. Neither, Not both, A without B and Not A turn it round", "both", "both", "either", "only one", "neither", "not both", "A without B", "not A"),
                        n("at", "Counts above", 0, 2, 0.5f, "How high a signal must be to count as on"));
        add(new Type("switch", "Switch", "Signals", "Logic", "Lets one of two signals through, and a third says which")).in("w", "Which", Kind.SIGNAL).in("a", "While off", Kind.SIGNAL).in("b", "While on", Kind.SIGNAL).out("o", "Value", Kind.SIGNAL).shared()
                .set(n("off", "Off by hand", -10, 10, 0, "What it gives while off, with nothing plugged into While off"),
                        n("on", "On by hand", -10, 10, 1, "What it gives while on, with nothing plugged into While on"),
                        list("change", "Changes", "At once: over at Counts above. Blend: as far over as Which is high", "at once", "at once", "blend"),
                        n("at", "Counts above", 0, 2, 0.5f, "How high a signal must be to count as on"));
        add(new Type("toggle", "Toggle", "Signals", "Logic", "One hit turns it on, the next turns it off. One value for the whole stroke")).in("a", "Hit", Kind.SIGNAL).out("o", "Value", Kind.SIGNAL).shared()
                .set(list("starts", "Starts", "How it stands before the first hit", "off", "off", "on"),
                        n("at", "Counts above", 0, 2, 0.5f, "How high a signal must be to count as on"));
        add(new Type("count", "Count", "Signals", "Logic", "Counts hits: climbs a step on each, or lets only every fourth through. One value for the whole stroke")).in("a", "Hit", Kind.SIGNAL).out("o", "Value", Kind.SIGNAL).shared()
                .set(n("to", "Counts to", 2, 32, 4, "How many hits before it starts over").whole(),
                        list("gives", "Gives", "Climbs: from 0 up to 1, a step a hit. Only the last: that hit goes through, the others are left out", "climbs", "climbs", "only the last"),
                        n("at", "Counts above", 0, 2, 0.5f, "How high a signal must be to count as on"));
        add(new Type("hold", "Hold", "Signals", "Logic", "Takes the signal at each hit and keeps it until the next. With nothing plugged into Signal it takes a new number by chance. One value for the whole stroke")).in("a", "Signal", Kind.SIGNAL).in("t", "Hit", Kind.SIGNAL).out("o", "Value", Kind.SIGNAL).shared()
                .set(n("at", "Counts above", 0, 2, 0.5f, "How high a signal must be to count as on"));
    }

    private static final String BYHAND = "A colour you choose. Plug in a colour node to replace it";

    static {
        String sig = "Signals", pa = "Paths", po = "Points", ma = "Marks", co = "Colours";
        for (String s : AlcLab.sources()) {
            boolean pen = AlcLab.isPen(s);
            String sub = pen ? "Pen" : AlcRecipe.indexOf(AlcLab.SECTIONS, s) >= 0 ? "Song sections"
                    : AlcRecipe.indexOf(AlcLab.TIME, s) >= 0 || AlcRecipe.indexOf(AlcLab.CHANCE, s) >= 0 || AlcLab.isHit(s) ? "Time and chance"
                    : AlcRecipe.indexOf(AlcModulation.WAVES, s) >= 0 ? "Waves on the tempo" : "Music";
            String tip = AlcLab.describe(s);
            Type t = add(new Type(sourceId(s), s, sig, sub, tip.length() > 0 ? tip : s + ", from the music")).out("o", "Value", Kind.SIGNAL);
            if (!pen) {
                t.set(list("when", "When", "Live: it goes on moving with the music after the pen lifts. Drawn: each part keeps the value from the moment you drew it",
                        // live chance gives every mark a new amount every frame: a choice, not where it starts
                        AlcRecipe.indexOf(AlcLab.CHANCE, s) >= 0 ? "drawn" : "live", "live", "drawn"));
            }
            SOURCES.put(t.id, s);
        }
        add(new Type("pencurve", "Pressure curve", sig, "Pen", "Pressure, fitted to your hand. It hears the whole range of the pen, light touches too. A mouse counts as full"))
                .out("o", "Value", Kind.SIGNAL).set(list("feel", "Feel", "Soft: a light touch goes far. Normal: half a press is half. Firm: it takes a real press", "normal", "soft", "normal", "firm").fixed(),
                        n("full", "Full at", 20, 100, 100, "How hard a press counts as all of it, in percent of what the pen can feel").whole().fixed());
        add(new Type("penattack", "Press attack", sig, "Pen", "How suddenly you press, like hitting a drum pad: a stab is full, a soft landing hardly anything. A mouse lands hard"))
                .out("o", "Value", Kind.SIGNAL).set(list("where", "Counts for", "Each press: around the spot where you pressed. The whole stroke: how the pen landed sets all of it", "each press", "each press", "the whole stroke").fixed(),
                        n("full", "Full at", 10, 100, 50, "How much sudden pressure counts as all of it, in percent. Lower: it takes less").whole().fixed(),
                        n("ms", "Fall time", 20, 4000, 300, "How long it takes to fall away along the stroke, in milliseconds").whole().fixed());
        add(new Type("dwell", "Dwell", sig, "Pen", "How long the pen rests in one place, like ink that spreads while you wait. It grows as you hold still, and stays"))
                .out("o", "Value", Kind.SIGNAL).set(n("full", "Full after", 100, 8000, 1000, "How long a rest counts as all of it, in milliseconds").whole().fixed(),
                        n("spread", "Spread", 1, 300, 24, "How far it reaches along the line, either side of the place, in pixels").whole().fixed());
        String toward = "The way that counts as full, like a compass, in degrees: 0 up, 90 right, 180 down, 270 left",
                within = "How far off that way it still counts, in degrees. 180: it fades all the way round to the opposite. Less: only near it",
                counts = "One way: the opposite way is the least. Both ways: the opposite counts the same, like a flat nib";
        add(new Type("strokedirection", "Stroke direction", sig, "Pen", "Which way the line is heading: thick downstrokes and thin upstrokes. Works with a mouse too"))
                .out("o", "Value", Kind.SIGNAL).set(n("toward", "Toward", 0, 360, 180, toward).whole(), n("within", "Within", 10, 180, 180, within).whole(),
                        list("counts", "Counts", counts, "one way", "one way", "both ways").fixed());
        add(new Type("leandirection", "Lean direction", sig, "Pen", "Which way the pen leans, on tablets that report tilt. A mouse, or a pen standing straight up, gives the middle"))
                .out("o", "Value", Kind.SIGNAL).set(n("toward", "Toward", 0, 360, 90, toward).whole(), n("within", "Within", 10, 180, 180, within).whole(),
                        list("counts", "Counts", counts, "one way", "one way", "both ways").fixed());
        add(new Type("strokesback", "Strokes back", sig, "Time and chance", "How many strokes ago this one was drawn, so a colour or a size can run through your strokes from the newest to the oldest"))
                .out("o", "Value", Kind.SIGNAL).set(list("gives", "Gives", "How far back: 0 for the newest stroke, 1 for the last of the trail. What is left: 1, falling to 0 over the last strokes of the trail", "how far back", "how far back", "what is left").fixed(),
                        n("length", "Trail", 3, 60, 25, "How many strokes the trail is long").whole(), n("fade", "Fade", 0, 30, 5, "For what is left: how many of the oldest strokes fade out").whole(),
                        n("bpm", "Steps a minute", 0, 300, 0, "They also grow older by themselves, so many strokes a minute. 0: only as you draw").whole(),
                        n("beats", "On each beat", 0, 4, 0, "They also grow older with the music: so many strokes on each beat").in(MUSIC));
        add(new Type("curve", "Curve", sig, "Change a signal", "Reshapes a signal and sets the range it covers. One Curve can feed as many settings as you like"))
                .in("a", "Signal", Kind.SIGNAL).out("o", "Value", Kind.SIGNAL)
                .set(list("shape", "Shape", "How it gets from the lowest to the highest", "straight", AlcRecipe.SHAPES),
                        n("lo", "Lowest", -4, 8, 0, "What it gives when the signal is at 0"), n("hi", "Highest", -4, 8, 1, "What it gives when the signal is at 1"));
        add(new Type("math", "Math", sig, "Change a signal", "Combines two signals: a kick that only counts when you press hard, for example"))
                .in("a", "A", Kind.SIGNAL).in("b", "B", Kind.SIGNAL).out("o", "Value", Kind.SIGNAL)
                .set(list("op", "Does", "What it does with the two", "multiply", "multiply", "add", "subtract", "biggest", "smallest"));
        add(new Type("number", "Number", sig, "Change a signal", "One number you set by hand. Plug it into several settings to move them together"))
                .out("o", "Value", Kind.SIGNAL).set(n("v", "Amount", 0, 2, 1, "The number"));
        add(new Type("fall", "Fall", sig, "Change a signal", "Jumps up with a signal and falls away slowly: a kick that rings on. One value for the whole stroke"))
                .in("a", "Signal", Kind.SIGNAL).out("o", "Value", Kind.SIGNAL).set(n("ms", "Fall time", 0, 4000, 300, "How long it takes to fall away, in milliseconds").whole());
        add(new Type("delay", "Delay", sig, "Change a signal", "The same signal, later: one layer answers the kick after the other. What the pen did goes straight through"))
                .in("a", "Signal", Kind.SIGNAL).out("o", "Value", Kind.SIGNAL).set(n("ms", "Later", 0, 2000, 120, "How much later, in milliseconds").whole());
        shared();
        add(new Type("travel", "Travel", sig, "Change a signal", "Sends the music along the line: a kick starts at one end and runs to the other. What the pen did is in its place already, so Pressure and the like go straight through"))
                .in("a", "Signal", Kind.SIGNAL).out("o", "Value", Kind.SIGNAL)
                .set(n("takes", "Takes", 0, 4, 0.8f, "How long it takes from one end to the other, in seconds. 0: everywhere at once"),
                        list("step", "Step", "By the clock: just as long as Takes. On the beat: the nearest part of a beat to it, from a sixteenth to eight", "by the clock", "by the clock", "on the beat").fixed(),
                        list("from", "From", "Where it sets out", "start", "start", "end", "middle"), n("fades", "Fades", 0, 100, 0, "How much weaker it is at the far end, in percent"));
        add(new Type("spectrumalong", "Spectrum along", sig, "Music", "The whole sound laid out along the line: bass at one end, hats at the other, each place moving to its own notes"))
                .out("o", "Value", Kind.SIGNAL)
                .set(n("low", "From", 0, 100, 0, "The lowest notes it hears, in percent of the way up: 0 the deepest bass").whole(), n("high", "To", 0, 100, 100, "The highest notes it hears, in percent of the way up: 100 the brightest hiss").whole(),
                        list("way", "Way", "Up: from low to high along the line. Down: from high to low. There and back: low at both ends, high in the middle", "up", "up", "down", "there and back"),
                        n("later", "Later", 0, 4, 0, "How much later the far end hears it, in seconds"));
        Setting af = list("affects", "Affects", "All strokes: moving it changes the strokes on the canvas too. New strokes: only the ones you draw next", "all", "all", "new");
        add(new Type(PIN, "Pin to properties", sig, "Properties", "Puts a slider in Properties. The signal goes straight through at 100%, and the slider turns it down or up. "
                + "With nothing plugged in, it is a plain slider for the setting it feeds"))
                .in("a", "In", Kind.SIGNAL).out("o", "Out", Kind.SIGNAL).set(n("v", "Slider", 0, 2, 1, "1 lets the signal straight through"),
                        list("affects", "Affects", "All strokes: moving it changes the strokes on the canvas too. New strokes: only the ones you draw next. As drawn: turn it while you draw, and the line changes from there on", "all", "all", "new", "drawn"));
        add(new Type(CPIN, "Pin a colour", sig, "Properties", "Puts a swatch in Properties. The incoming colour goes straight through until you pick a swatch; the slider sets how much "
                + "of the swatch takes over. With nothing plugged in, the swatch is the colour"))
                .in("a", "In", Kind.COLOUR).out("o", "Out", Kind.COLOUR)
                .set(c("c", "Swatch", 0xffffff, "The colour that takes over"), n("v", "Take over", 0, 1, 0, "0: the incoming colour goes straight through. 1: all swatch"), af);

        add(new Type(PEN, "Pen path", pa, "Start here", "The line you draw. Every branch of the brush starts here")).out("o", "Path", Kind.PATH)
                .set(list("fill", "Pen", "Draw: the line you draw. Close the loop: it joins its ends when the pen lifts, for the nodes that fill an area. Tap to fill: tap inside lines "
                        + "already on the canvas, and the path is the edge of the area they enclose", "draw", "draw", LOOP, TAP).fixed().late(),
                        n("gap", "Gap", 0, 20, 4, "Tap to fill: gaps in the lines up to this many pixels wide count as closed").fixed().late());
        path("smooth", "Smooth", "Bend", "Irons out bumps in the path").set(r("smooth", 40).whole());
        path("jitter", "Jitter", "Bend", "Shakes the path so it looks hand drawn").set(r("jitter", 8).px(),
                n("bumps", "Bumps apart", 4, 100, 24, "How far apart the shakes are, in pixels: near each other it trembles, far apart it wanders").px(), n("loops", "Loops", 0, 100, 0, "Shakes it back and forth along the path too, so it loops over itself like a scribble"));
        path("wave", "Wave", "Bend", "Swings the path from side to side").set(r("wave", 16).px(), r("wavelength").px().whole());
        path("stretch", "Speed stretch", "Bend", "Fast moves throw the line ahead of the pen, so it swings wide and loops").set(n("amount", "Amount", 0, 35, 15, "How far fast moves throw it. Plug a signal in and the music throws it"));
        path("taper", "Taper", "Bend", "Thins whatever is drawn along the path towards its ends").set(r("taper", 70).whole());
        path("grid", "Snap to grid", "Bend", "Pulls the path onto a grid, and can run it in straight steps")
                .set(r("grid", 40).px().whole(), list("route", "Runs", "Free: as drawn. 45 or 90: straight runs that turn by that many degrees", "free", AlcPathShape.ROUTES));
        path("runs", "Straight runs", "Bend", "Turns the line into straight runs along, across and slantwise, with sharp corners, like a circuit or a letter")
                .set(n("amount", "Amount", 0, 100, 100, "0: your line as drawn. 100: all straight. In between: a blend").whole(), n("corner", "Corner", 6, 100, 24, "How far your hand strays before a run turns. Low: many short runs. High: long clean ones").px().whole());
        path("scrawl", "Scrawl", "Bend", "Scribbles loops along the path").set(r("scrawl", 20).px().whole());
        path("scope", "Scope", "Bend", "Puts the music's waveform in the path, like an oscilloscope").set(r("scope", 40).px().whole());
        path("comb", "Comb", "Bend", "Stands the music's spectrum up along the path like the teeth of a comb").set(r("comb", 40).px().whole());
        path("glitch", "Glitch", "Bend", "Cuts the path into slices and shifts some sideways, new ones on each kick").set(r("glitch", 30).px().whole(), r("slice").px().whole());
        path("slice", "Slice", "Copy and grow", "Cuts the path into separate pieces with gaps between them")
                .set(r("slice").px().whole(), n("gap", "Gap", 0, 100, 10, "Space between the pieces, in pixels").px().whole());
        Setting copies = n("copies", "Copies", 0, AlcCopies.MAX, 3, "How many more besides the one you draw. One value for the whole stroke").counts();
        path("mirror", "Mirror copies", "Copy and grow", "Repeats the path around the middle of the canvas")
                .set(list("kind", "Kind", "Mirror: left to right, then up and down (3 at most). Kaleido: turned round the middle", "kaleido", "mirror", "kaleido"), copies);
        path("rows", "Rows", "Copy and grow", "Repeats the path in a row").set(copies, r("rowstep").px().whole(), r("rowangle").whole(), r("rowscale").whole());
        path("turn", "Turn", "Copy and grow", "Turns the path round its own middle, with copies spread evenly. Plug Beat into By and it spins")
                .set(copies, n("turn", "Turn", 0, 360, 360, "How far it turns, in degrees").whole(), n("by", "By", 0, 1, 1, "How much of the turn: 0 none, 1 all of it").whole());
        path("overshoot", "Overshoot", "Copy and grow", "Flings copies of the path off itself, the way you were going and further where you drew faster: shells, wings, folded paper. Plug Bass into Throw and it breathes")
                .set(n("throw", "Throw", 0, 300, 60, "How far the last copy flies where you drew at full speed, in pixels").px(), n("sideways", "Sideways", -100, 100, 0, "0: straight on, the way you were going. 100: square off to one side, -100 to the other"),
                        n("copies", "Copies", 0, 24, 8, "How many copies, evenly spread from the line out to the furthest. 0: just the line").counts(),
                        n("detail", "Detail", 10, 100, 100, "Fewer of them, each wider, so it looks as full and moves more lightly: 50 is half as many. Plug a signal in and it fills up with the music"));
        path("orbit", "Orbit", "Bend", "A point on a gear that rides along the path: loops, petals and lace. Plug Wave 1 bar into Start and the gear rolls")
                .set(n("radius", "Radius", 0, 300, 24, "How far the point is from the path, in pixels").px(), n("turn", "Turn every", 4, 400, 40, "How far the gear rides for each time round, in pixels").px(),
                        n("arm", "Second arm", 0, 100, 50, "A small arm at the end of the first, turning the other way, in percent of Radius. 0: plain loops"),
                        n("gear", "Gear", 1, 9, 3, "How many times the second arm turns while the first goes round once: more makes more petals").whole(),
                        n("start", "Start", 0, 360, 0, "Where on the gear the point starts, in degrees. With a signal it rolls").whole());
        path("drips", "Drips", "Copy and grow", "Paint that runs down: a little anywhere, and most where the pen was slow or waited. It runs for a moment after you draw, then it is dry. Tips are the ends, for a drop on each")
                .out("t", "Tips", Kind.POINTS)
                .set(n("length", "Length", 0, 600, 90, "How far the longest run, in pixels").px(), n("amount", "Amount", 0, 100, 40, "How many there are: 0 none"),
                        n("runs", "Runs for", 0, 10, 1.5f, "How long each takes to run down, in seconds. 0: at once").whole());
        path("turntable", "Turntable", "Bend", "The path turns about the middle of the canvas, or about its own, each stroke at a speed of its own. It waits for the pen to lift")
                .set(list("about", "About", "What it turns about. A point of the canvas: where Across and Down put it", "a point of the canvas", "a point of the canvas", "its own middle").fixed(),
                        n("slow", "Slowest", 0, 720, 0, "The slowest a stroke turns, in degrees a second").whole(), n("fast", "Fastest", 0, 720, 120, "The fastest a stroke turns, in degrees a second").whole(),
                        list("ways", "Ways", "Both: each stroke goes one way or the other, by chance", "both ways", "both ways", "clockwise").fixed(),
                        n("across", "Across", -50, 150, 50, "The point it turns about, in percent of the canvas's width. 50: the middle"), n("down", "Down", -50, 150, 50, "The point it turns about, in percent of the canvas's height. 50: the middle"),
                        n("react", "React", 0, 100, 50, "0: it turns steadily. 100: only the music turns it, in bursts, and it stops when it is quiet").whole().in(MUSIC));
        path("dance", "Dance", "Bend", "The path swells with the beat and the sound wave ripples along it, each line about its own middle. It waits for the pen to lift")
                .set(n("swell", "Swell", 0, 200, 50, "How much the bass and the kicks swell it, in percent").whole().in(MUSIC), n("ripple", "Ripple", 0, 200, 50, "How far the sound wave pushes it from side to side, in percent").whole().in(MUSIC));
        path("fieldlines", "Field lines", "Copy and grow", "Many lines that start round the path and wander side by side through an unseen field, like combed hair or iron filings")
                .set(n("density", "Density", 1, 30, 6, "How many lines start at each place").counts(), n("length", "Length", 10, 600, 120, "How long each line is, in pixels").px().whole(),
                        n("twist", "Turbulence", 1, 10, 3, "How twisty the field is"), n("scale", "Swirls", 1, 100, 25, "How big the swirls in the field are").whole(),
                        n("spread", "Spread", 0, 150, 20, "How far from the path they start, in pixels").px().whole(), n("spacing", "Spacing", 1, 80, 12, "How far apart the places are where they start, in pixels").px().whole(),
                        n("field", "Field", 0, 100, 20, "Another number is another field"), n("drift", "Drift", 0, 100, 20, "How much the field changes along the path").whole(),
                        n("beat", "Longer on the beat", 0, 200, 50, "Lines you draw on a beat come out longer, in percent").whole().in(MUSIC),
                        n("stir", "Stir", 0, 100, 0, "The music stirs the field, and the lines sway like grass in the wind. It costs more: every line is worked out again").whole().in(MUSIC),
                        list("kind", "The field is", "Rough: lines like hair. Smooth: long clean currents, as of water", "rough", "rough", "smooth").fixed(),
                        n("all", "Lines in all", 0, 400, 0, "So many lines, however long the path is. 0: Density and Spacing say how many").whole(),
                        n("swing", "Swing on the kick", 0, 100, 0, "Each kick swings the whole field round, and it swings back").whole().in(MUSIC),
                        n("breathe", "Length with the bass", 0, 100, 0, "The lines reach further as the bass gets louder. At 50: from about half as long to nearly half as long again").whole().in(MUSIC));
        path("crawl", "Crawl", "Bend", "Shows only part of the path, which travels along it after you let go")
                .set(r("crawl", 40).whole(), list("mode", "Moves", "Inch: a step on each kick. Glide: steadily, round and round. Bounce: there and back. Comet: a glide with a thin tail", "inch", AlcCopies.CRAWL_MODES),
                        r("inch").whole());
        path("grow", "Grow", "Copy and grow", "Grows branches out of a path. The branches are paths themselves, every tip is a point you can put a mark on, and Marks are the branches ready to colour. Give it a Speed and it grows with the music")
                .out("t", "Tips", Kind.POINTS).out("m", "Marks", Kind.MARKS)
                .set(list("form", "Form", "What it grows like", "roots", AlcGrow.FORMS), list("toward", "Towards", "Which way it grows", "out", AlcGrow.TOWARDS),
                        r("seeds").counts(), r("length").px().whole(), r("branches").counts(), r("spread").whole(), r("wander").whole(), r("fine").whole(), r("seek").px().whole(), r("width", 3).px(),
                        list("by", "Colours run", "On the Marks output. Along: the colours change as it grows out. Branch: each branch has one colour", "along", "along", "branch"),
                        r("speed", 0).whole().in(MUSIC), r("spurts").whole().in(MUSIC), r("still").whole().in(MUSIC), r("glow").whole().in(MUSIC));

        add(new Type("along", "Points along", po, "Place", "Places points along a path")).in("a", "Path", Kind.PATH).out("o", "Points", Kind.POINTS).set(r("spacing").px(), r("follow").whole());
        add(new Type("march", "Marching points", po, "Place", "Points spread along a path that march on with the music: gliding when it is loud, jumping on every beat. What runs off the end comes in at the start"))
                .in("a", "Path", Kind.PATH).out("o", "Points", Kind.POINTS)
                .set(n("spacing", "Spacing", 4, 80, 18, "How far apart they are, in pixels").px().whole(), n("speed", "Speed", 0, 100, 40, "How fast they glide, and how far they jump").whole().in(MUSIC),
                        n("flow", "Glide", 0, 100, 100, "They glide faster the louder it is. 0: not at all").whole().in(MUSIC), n("beat", "Jump", 0, 100, 100, "They jump on every beat. 0: not at all").whole().in(MUSIC), r("follow").whole());
        add(new Type("drumhits", "Drum hits", po, "Place", "Points that the drums throw down: at the pen while you draw, and stepping along the stroke once you let go. Harder hits make bigger marks"))
                .in("a", "Path", Kind.PATH).out("o", "All of them", Kind.POINTS).out("kicks", "Kicks and pen", Kind.POINTS).out("snares", "Snares", Kind.POINTS).out("hats", "Hats", Kind.POINTS)
                .set(n("spacing", "Spacing", 0, 300, 50, "Points along the pen as well, so far apart. 0: only where you touch down, and the hits").px().whole(), n("step", "Step", 8, 200, 36, "How far along the stroke the next hit lands, after you let go").px().whole(),
                        list("walks", "Goes on", "After you let go, the hits go on along: the newest stroke, every stroke, or none", "the newest stroke", "the newest stroke", "every stroke", "not at all").fixed(),
                        n("keeps", "Keeps", 1, 300, 60, "How many hits after you let go stay. A new one then takes the oldest one's place").counts(), n("fade", "Fade", 0, 10, 0, "Seconds until a point has faded away. 0: they stay"),
                        n("kick", "Kick", 0, 200, 100, "How big a kick's mark is, in percent. 0: none").whole().in(MUSIC), n("snare", "Snare", 0, 200, 100, "How big a snare's mark is, in percent. 0: none").whole().in(MUSIC),
                        n("hat", "Hat", 0, 200, 0, "How big a hi-hat's mark is, in percent. 0: none").whole().in(MUSIC), n("punch", "Punch", 0, 100, 60, "How much bigger a hard hit's mark is than a soft one's").whole().in(MUSIC), r("follow").whole());
        add(new Type("spray", "Spray", po, "Place", "Paint from a can: points thrown all round the path, more of them where the pen waits. Give them Dots, Stamps or your own SVG"))
                .in("a", "Path", Kind.PATH).out("o", "Points", Kind.POINTS)
                .set(n("radius", "Radius", 1, 300, 24, "How far from the line they land, in pixels").px(), n("density", "Density", 0, 400, 40, "How many there are to every 100 pixels of line"),
                        list("pattern", "Pattern", "Loose: anywhere, like paint. Sunflower: one flower of seeds after another. Rings: circles in circles", "loose", "loose", "sunflower", "rings").fixed(),
                        n("soft", "Soft edge", 0, 100, 30, "How much they thin out towards the edge, in percent"),
                        n("builds", "Builds up", 0, 200, 50, "How fast more comes while you hold the pen still, in percent, for up to 4 seconds"),
                        n("detail", "Detail", 10, 100, 100, "Fewer of them, each bigger, so it looks as full and moves more lightly: 50 is half as many. Plug a signal in and it fills up with the music"), r("follow").whole());
        add(new Type("area", "Points in an area", po, "Place", "Fills the area a path goes round with points, in rows")).in("a", "Path", Kind.PATH).out("o", "Points", Kind.POINTS)
                .set(r("spacing").px().whole(), r("angle").whole(), r("scatter").px(), r("follow").whole(),
                        n("rows", "Rows", 0, 120, 0, "How far apart the rows are, in pixels. 0: as far as the points in them").px().whole().late(),
                        list("trim", "At the edge", "Whole: marks may reach over the edge. Trimmed: they are cut off at it", "whole", "whole", "trimmed").fixed().late());
        add(new Type("scatter", "Scatter", po, "Move", "Throws points off their places")).in("a", "Points", Kind.POINTS).out("o", "Points", Kind.POINTS)
                .set(r("scatter", 24).px(), list("throw", "Throw", "Any way: all round. Along: forwards, the way you draw, like flicked paint. Across: off to both sides", "any way", "any way", "along", "across").fixed().late());
        add(new Type("burstapart", "Burst apart", po, "Move", "A kick throws the points off in all directions, and springs pull them back to their places. Or they burst once, as the pen lifts, and fade away"))
                .in("a", "Points", Kind.POINTS).out("o", "Points", Kind.POINTS)
                .set(list("on", "Bursts", "Once: as the pen lifts; then the stroke fades and leaves the canvas. Each kick: it stays, and bursts again and again", "each kick", "once", "each kick"),
                        n("force", "Force", 0, 100, 50, "How hard they are thrown").in(MUSIC), n("back", "Return", 1, 100, 30, "Each kick: how fast they spring back"),
                        n("life", "Life", 0.5f, 10, 3, "Once: seconds until they have faded away"));

        Setting follow = r("follow").whole();
        add(new Type("drawnline", "Line or shape", ma, "Along a path", "The path as Kinseam's toolbar draws a stroke: a line of its weight, or a filled shape"))
                .in("a", "Path", Kind.PATH).out("o", "Marks", Kind.MARKS).set(list("as", "Draw", "Toolbar: Line or Fill, as it was set when you drew the stroke. Or always the one. By its shape: filled if it goes round something, else a line", "as the toolbar says", "as the toolbar says", "a line", "filled", "by its shape").fixed(),
                        n("weight", "Weight", 10, 500, 100, "In percent of the toolbar's line weight").whole(),
                        n("size", "Size", 0, 80, 0, "How thick the line is in pixels, whatever the toolbar says. A signal can make it swell and thin along the way. 0: the toolbar's weight").px(), list("corners", "Corners", "Smooth: curves through the pen's points. Straight: from point to point", "smooth", "smooth", "straight").fixed());
        add(new Type("ribbon", "Ribbon", ma, "Along a path", "A filled band along a path")).in("a", "Path", Kind.PATH).out("o", "Marks", Kind.MARKS).set(r("width").px(), follow);
        add(new Type("glow", "Glow", ma, "Along a path", "A line of light, as a lamp leaves it on a long exposure: a thin white-hot core in halos that get wider and fainter. Give it a Ramp whose colours slide"))
                .in("a", "Path", Kind.PATH).out("o", "Marks", Kind.MARKS)
                .set(n("width", "Width", 0, 160, 40, "How wide the whole glow is, core and halos together, in pixels").px(), n("glow", "Glow", 0, 100, 60, "How strong the halos are, in percent"), n("white", "White core", 0, 100, 80, "How white-hot the core is, in percent. 0: it has the layer's colour"),
                        n("breathe", "Breathe", 0, 50, 15, "How much the halos come and go by themselves, slowly, in percent. In silence they nearly hold still"),
                        n("bloom", "Bloom", 0, 100, 0, "The bass makes the halos wider and stronger, in percent").in(MUSIC), n("strobe", "Strobe", 0, 100, 0, "A kick breaks the line into dashes for a moment, in percent. 100: every other piece goes dark").in(MUSIC),
                        n("flicker", "Flicker", 0, 100, 0, "Busy music makes the halos flicker, in percent").in(MUSIC));
        add(new Type("rolling", "Rolling copies", ma, "Along a path", "Copies of the line beside it, or of a closed shape around it or inside it. Each beat rolls them out from the stroke and lets them back in. The copies outside go behind the stroke, those inside in front of it"))
                .in("a", "Path", Kind.PATH).out("o", "Copies outside", Kind.MARKS).out("main", "The stroke", Kind.MARKS).out("in", "Copies inside", Kind.MARKS).out("paths", "The copies, as paths", Kind.PATH)
                .set(n("copies", "Copies", 1, 24, 3, "How many on a side").counts(), n("gap", "Gap", 3, 80, 16, "Space between them, in pixels").px(),
                        list("way", "Side", "Outside: around a shape, on the left of a line. Inside: into a shape, on the right of a line", "outside", "outside", "inside", "both").fixed(),
                        list("as", "Draw", "Toolbar: Line or Fill, as it was set when you drew the stroke. Or always the one", "as the toolbar says", "as the toolbar says", "a line", "filled").fixed(),
                        n("thin", "Thin", 10, 100, 50, "Copies drawn as lines: how thick, in percent of the stroke's line"), n("rest", "Rest", 0, 100, 100, "Copies drawn as lines: how far apart they sit between beats, in percent of the Gap. 0: tucked into the stroke. Filled ones always go back in"),
                        n("fade", "Fade", 0, 100, 40, "How much fainter the furthest copies are, in percent"),
                        list("colours", "Colours run", "Copy by copy: the stroke has the first colour, the last copy the last. Along each: every line and shape blends from the first into the last. Both: along each, a step further on every copy. Give the layers a Ramp", "copy by copy", "copy by copy", "along each", "both").fixed(),
                        n("angle", "Colour angle", 0, 360, 90, "Along each: which way the colours cross a closed shape, in degrees. 90: from top to bottom"),
                        n("reach", "Reach", 0, 100, 60, "How far a beat pushes them out").in(MUSIC), list("on", "Rolls on", "What sends a wave through them", "kick", "kick", "snare", "beat", "bar").fixed().in(MUSIC),
                        list("motion", "Motion", "Roll: a wave rolls out from the stroke. Inchworm: the far copy reaches out first and the rest catch up. Breathe: all at once", "roll", "roll", "inchworm", "breathe").fixed().in(MUSIC),
                        n("stagger", "Stagger", 0, 100, 50, "How far behind each other they move. 0: all at once").in(MUSIC), n("swell", "Swell", 0, 100, 20, "How far apart loud music pushes them").in(MUSIC));
        add(new Type("nib", "Nib", ma, "Along a path", "A flat pen tip, as in calligraphy: thick one way, thin the other. Where the line turns past the tip's own angle the ribbon turns over: give it Alternate for a back in another colour"))
                .in("a", "Path", Kind.PATH).out("o", "Marks", Kind.MARKS)
                .set(r("width", 24).px(), n("thickness", "Thickness", 0, 100, 10, "How thick the tip is, in percent of its width. 0: a blade. 100: round"),
                        n("angle", "Angle", 0, 360, 45, "How the tip is held, in degrees: 0 flat, 45 the slant of a right-handed pen, 90 upright"),
                        list("held", "Held", "Still: always at Angle. With the pen: it turns as the pen leans round, on tablets that report tilt", "still", "still", "with the pen").fixed(),
                        list("sides", "Sides", "Two: front and back can have different colours, with Alternate. One: the same all over", "two", "two", "one").fixed(), follow);
        add(new Type("calligraphy", "Calligraphy", ma, "Along a path", "A broad nib and wet ink. What you hear while you write goes into the ink's edges for good; the ink stays wet and the music goes on moving it. Droplets are flicked off it on the hats"))
                .in("a", "Path", Kind.PATH).out("o", "Ink", Kind.MARKS).out("drops", "Droplets", Kind.MARKS)
                .set(r("width", 18).px(), n("hair", "Hairline", 2, 100, 12, "How thin the thinnest part is, in percent of the width. 100: an even line"),
                        n("angle", "Angle", 0, 180, 35, "How the nib is held, in degrees: strokes across it are thick, along it thin"),
                        n("ink", "Ink", 0, 100, 50, "How much the sound playing while you write roughens the ink's edges"),
                        n("wave", "Wave", 0, 100, 40, "How much the sound pulses along the wet ink").in(MUSIC), n("swell", "Swell", 0, 100, 50, "How much kicks and the bass swell the wet ink").in(MUSIC),
                        n("tilt", "Tilt", 0, 100, 40, "How far the note turns the nib, which moves the thick and the thin parts").in(MUSIC), n("sway", "Sway", 0, 100, 40, "How far the nib sways by itself, so that the ink breathes in silence too").in(MUSIC),
                        n("splash", "Splash", 0, 100, 40, "Hats flick droplets off the wet ink").in(MUSIC), n("dry", "Dry", 0, 60, 0, "Seconds from pen down until the ink dries and holds still. 0: it stays wet").in(MUSIC));
        add(new Type("lines", "Lines", ma, "Along a path", "Several thin lines running side by side along a path")).in("a", "Path", Kind.PATH).out("o", "Marks", Kind.MARKS)
                .set(r("count").counts(), r("gap").px(), r("width", 2).px(), r("fray").px().whole(), follow);
        add(new Type("glitter", "Glitter", ma, "Along a path", "Sparkles strewn along a path: four-point stars and specks that twinkle, each at its own pace, and flash with the hi-hats"))
                .in("a", "Path", Kind.PATH).out("o", "Marks", Kind.MARKS)
                .set(n("density", "Density", 1, 40, 10, "Sparkles for every 20 pixels of path").counts(), n("size", "Size", 2, 40, 10, "The biggest sparkle, in pixels").px(),
                        n("width", "Width", 0, 100, 14, "How far they scatter round the path, in pixels").px(), n("stars", "Stars", 0, 100, 55, "How many are four-point stars, in percent. The rest are specks"),
                        n("pale", "Pale", 0, 100, 55, "How many are white or a pale tint of the colour, in percent"), n("twinkle", "Twinkle", 0, 100, 50, "How fast they twinkle. 0: still").in(MUSIC),
                        n("flash", "Flash", 0, 100, 50, "How hard the hi-hats and the high notes make them flash").in(MUSIC));
        add(new Type("stipple", "Music stipple", ma, "Along a path", "Shading in dots that the music puts down one by one: bass brings big dots, high notes fine grain. Some of the grain goes on twinkling with the hi-hats; give it the same Colour or its own"))
                .in("a", "Path", Kind.PATH).out("o", "Dots", Kind.MARKS).out("grain", "Grain", Kind.MARKS)
                .set(n("width", "Width", 4, 400, 80, "How wide the shading is, in pixels").px(), n("density", "Density", 1, 100, 50, "How dark it gets"), n("dot", "Dot", 1, 100, 30, "How big the dots are"),
                        n("grain", "Grain", 0, 100, 30, "How much of the fine grain twinkles, in percent"),
                        list("fills", "Fills", "With the music: it builds up, in about eight seconds when it is loud. At once: it is all there as you draw", "with the music", "with the music", "at once"));
        add(new Type("puffs", "Smoke puffs", ma, "Along a path", "Smoke that pours off a path with the music, curls and thins out. Its colours follow the notes"))
                .in("a", "Path", Kind.PATH).out("o", "Marks", Kind.MARKS)
                .set(n("amount", "Amount", 0, 100, 50, "How much smoke pours out").in(MUSIC), n("size", "Puff size", 2, 80, 14, "How big a puff starts, in pixels. It grows to about five times that").px(), n("life", "Life", 0.5f, 15, 4, "How long a puff lasts, in seconds"),
                        n("rise", "Rise", -100, 100, 40, "How fast it drifts up. Below 0: it sinks"), n("swirl", "Swirl", 0, 100, 50, "How much it curls").in(MUSIC),
                        n("notes", "Colour by note", 0, 100, 100, "How far low and high notes move the colour to either side, in percent. 0: one colour. A Ramp gives each note its own"),
                        n("bursts", "Bursts", 0, 100, 50, "How much smoke each kick throws out").in(MUSIC));
        add(new Type("wisps", "Smoke wisps", ma, "Along a path", "A bundle of fine smoky lines that curls apart, rises and fades away. A stroke that has faded leaves the canvas; with Life at 0 it never does"))
                .in("a", "Path", Kind.PATH).out("o", "Marks", Kind.MARKS)
                .set(n("width", "Width", 2, 120, 18, "How wide the bundle is, in pixels").px(), n("wisps", "Wisps", 1, 40, 14, "Fine lines in a stroke").counts(), n("drift", "Drift", 0, 100, 30, "How fast the smoke curls apart"),
                        n("rise", "Rise", -100, 100, 35, "How fast it rises. Below 0: it sinks"), n("life", "Life", 0, 30, 8, "Seconds until a stroke has faded away. 0: it hangs in the air for good"),
                        n("gust", "Gust", 0, 100, 50, "How hard the kicks and the bass push it").in(MUSIC));
        add(new Type("wash", "Wash", ma, "Along a path", "Watercolour or ink on wet paper: many see-through glazes with ragged edges that creep outwards with the bass until they dry. Give its layer a low Opacity, about 8"))
                .in("a", "Path", Kind.PATH).out("o", "Glazes", Kind.MARKS).out("edge", "Edge", Kind.MARKS)
                .set(n("width", "Width", 4, 300, 40, "How wide the brush is, in pixels").px(), n("wetness", "Wetness", 0, 200, 40, "How far the paint bleeds, in pixels").px(), n("dry", "Dry", 1, 100, 40, "How quickly it dries. A dry stroke is still"),
                        n("glazes", "Glazes", 1, 60, 24, "Layers of paint on top of each other").counts(),
                        list("as", "Paint", "Watercolour bleeds evenly. Ink shoots out in fine spikes", "watercolour", "watercolour", "ink"));
        add(new Type("teeth", "Spectrum teeth", ma, "Along a path", "The whole sound laid out along the path, low notes at its start and high ones at its end. Each place stands up as loud as its tone is"))
                .in("a", "Path", Kind.PATH).out("o", "Marks", Kind.MARKS)
                .set(n("height", "Height", 10, 500, 120, "How tall the tallest gets, in pixels").px(), n("spacing", "Spacing", 3, 60, 8, "Space between teeth, in pixels").px(),
                        list("as", "Draw", "Teeth: a line for each tone. Skyline: one filled shape", "teeth", "teeth", "skyline"),
                        list("side", "Side", "Which side of the path they stand on", "one side", "one side", "the other", "both"),
                        n("low", "Low", 20, 1000, 30, "The tone at the start of the path, in hertz").whole(), n("high", "High", 1000, 20000, 16000, "The tone at its end, in hertz").whole(),
                        n("tilt", "Tilt", 0, 100, 40, "Lifts the high notes, which are quieter by nature"), n("release", "Release", 0, 100, 50, "How slowly they fall back"),
                        n("width", "Width", 0, 20, 0, "How thick the teeth are, in pixels. 0: the toolbar's line weight").px());
        add(new Type("soundwave", "Sound wave", ma, "Along a path", "The sound itself along the path, as an oscilloscope shows it: a line, or a filled band"))
                .in("a", "Path", Kind.PATH).out("o", "Marks", Kind.MARKS).out("paths", "The wave, as a path", Kind.PATH)
                .set(n("height", "Height", 5, 400, 80, "How far a full wave swings, in pixels").px(), n("window", "Window", 64, 1024, 512, "How much sound fits along the path. Little: a smooth wave. Much: a busy one").whole(),
                        n("smooth", "Smooth", 0, 95, 20, "Calms the wave from one moment to the next"), list("as", "Draw", "A line, or a band as wide as the wave is high", "a line", "a line", "a band"),
                        list("still", "Hold still", "On: each picture starts where the wave rises, so that it stands. Off: it runs", "on", "on", "off").fixed(),
                        n("width", "Width", 0, 20, 0, "How thick the line is, in pixels. 0: the toolbar's line weight").px());
        add(new Type("rays", "Rays", ma, "Along a path", "A straight stroke at every step along a path: needles, hatching, bars. Plug Speed or Bass into Length")).in("a", "Path", Kind.PATH).out("o", "Marks", Kind.MARKS)
                .set(n("spacing", "Spacing", 2, 200, 8, "How far apart they are, in pixels").px(), n("length", "Length", 0, 600, 60, "How long each one is, in pixels").px(), r("width", 1.5f).px(),
                        list("way", "Way", "Along: the way the line goes. Across: square to it. Mirrored: tipped over, so they cross as the line turns", "across", "along", "across", "mirrored"), n("detail", "Detail", 10, 100, 100, "Fewer of them, each wider, so it looks as full and moves more lightly: 50 is half as many. Plug a signal in and it fills up with the music"), follow);
        add(new Type("weave", "Weave", ma, "Along a path", "Threads sewn from place to place: string art, spider silk, wings. With nothing in With a path is sewn to itself, or several paths each to the next"))
                .in("a", "Path", Kind.PATH).in("b", "With", Kind.PATH).out("o", "Marks", Kind.MARKS)
                .set(list("join", "Join", "In step: the same place on both. Times: each place to the one so many times further along. Near: places close to each other, wherever the line crosses or comes back", "in step", "in step", "times", "near"),
                        n("spacing", "Spacing", 2, 200, 8, "How far apart the threads start, in pixels").px(), n("times", "Times", 0, 9, 2, "For times: how many times further along. Between whole numbers the pattern turns into the next one"),
                        n("reach", "Reach", 5, 300, 48, "For near: how long a thread may be, in pixels").px(), n("bow", "Bow", -100, 100, 0, "Bends every thread, in percent of its length. Below 0 the other way"), r("width", 1).px(), n("detail", "Detail", 10, 100, 100, "Fewer of them, each wider, so it looks as full and moves more lightly: 50 is half as many. Plug a signal in and it fills up with the music"), follow);
        add(new Type("dots", "Dots", ma, "On points", "A dot on every point")).in("a", "Points", Kind.POINTS).out("o", "Marks", Kind.MARKS)
                .set(r("size", 16).px(), r("stretch"), r("rough"));
        add(new Type("smallshapes", "Small shapes", ma, "On points", "One of seventeen shapes on every point, from dots and dashes to hearts and stars, or a mix. Filled or outlined, as the toolbar says"))
                .in("a", "Points", Kind.POINTS).out("o", "Marks", Kind.MARKS)
                .set(list("shape", "Shape", "What is put there. Mixed: each its own", "dot", AlcGraphPulse.SHAPES), n("size", "Size", 2, 200, 8, "How big they are, in pixels").px(),
                        list("angle", "Angle", "Follow the line: they point along it. Upright: they point up", "follow the line", "follow the line", "upright").fixed(), n("turn", "Turn", 0, 360, 0, "Turns every one, in degrees"),
                        list("as", "Draw", "Toolbar: outlined or filled, as it was set when you drew the stroke. Or always the one", "as the toolbar says", "as the toolbar says", "filled", "outline").fixed(),
                        n("weight", "Weight", 10, 500, 100, "Of an outline, in percent of the toolbar's line weight").whole(), n("spin", "Spin", 0, 100, 0, "They turn round, faster when it is loud").whole().in(MUSIC));
        add(new Type("flowers", "Flowers", ma, "On points", "A flower on every point, with up to three rings of petals. The outer ring opens to the bass and the kick, the middle one to the mids and the snare, the inner one to the highs and the hats. In the quiet they close to buds"))
                .in("a", "Points", Kind.POINTS).out("o", "Marks", Kind.MARKS)
                .set(n("size", "Size", 5, 200, 46, "How long the petals of the outer ring are when it is wide open, in pixels").px(), n("vary", "Vary", 0, 80, 15, "How much the flowers differ in size, in percent"),
                        n("petals", "Petals", 3, 16, 7, "In each ring").whole(), n("rings", "Rings", 1, 3, 3, "Of petals. With two, the inner one opens to the highs").whole(),
                        n("rest", "Open", 0, 100, 25, "How far open they stay in the quiet. 0: tight buds"), n("spiral", "Spiral", 0, 100, 0, "0: even rings. 100: the golden spiral of a sunflower, its inner rings turning faster"),
                        n("edge", "Edge", 0, 300, 100, "How thick the petals' edges are, in percent. 0: none. With thousands of petals on the canvas the inner rings lose theirs, then all"), c("edgecolour", "Edge colour", 0xecc256, "Of the edges and the hearts"),
                        list("colours", "Colours run", "Ring by ring: from the outer ring in. Flower by flower: each has one colour", "ring by ring", "ring by ring", "flower by flower").fixed(),
                        n("react", "React", 0, 100, 70, "How far the music opens them").in(MUSIC), n("spin", "Spin", 0, 100, 20, "How fast they turn. Kicks push them on").in(MUSIC));
        add(new Type("stamps", "Stamps", ma, "On points", "Puts a shape on every point. Plug Random into Shape for a mix")).in("a", "Points", Kind.POINTS).out("o", "Marks", Kind.MARKS)
                .set(list("shape", "Shape", "What is stamped", "star", AlcRecipe.STAMPS), r("size", 16).px(), n("turn", "Turn", 0, 360, 0, "Turns every mark, in degrees"),
                        r("spin"), r("stretch"), r("rough"));
        add(new Type("filestamps", "Shapes from a file", ma, "On points", "Puts a shape from your shapes folder on every point: bones, tangrams, machine parts, or a PDF or SVG of your own, full of shapes"))
                .in("a", "Points", Kind.POINTS).out("o", "Marks", Kind.MARKS)
                .set(list("file", "Shapes", "One file in the shapes folder, or all of them. Add shapes... copies yours there", "all", "all").names(), list("pick", "Pick", "By chance, or one after another", "by chance", "by chance", "in order").fixed(), n("size", "Size", 2, 400, 60, "How big they are, in pixels").px(),
                        n("spin", "Any way up", 0, 180, 30, "Turns each one by chance, up to so many degrees either way").whole(), n("turn", "Turn", 0, 360, 0, "Turns every one, in degrees").whole(),
                        list("as", "Draw", "Toolbar: outlined or filled, as it was set when you drew the stroke. Or always the one", "as the toolbar says", "as the toolbar says", "filled", "outline").fixed(),
                        n("weight", "Weight", 10, 500, 100, "Of an outline, in percent of the toolbar's line weight").whole(), list("angle", "Angle", "Follow the line: turned the way you draw. Upright: as in the file", "follow the line", "follow the line", "upright").fixed());
        add(new Type(SVG, "My SVG", ma, "On points", "Puts your own drawing on every point. Choose an SVG file, or drop one on it")).in("a", "Points", Kind.POINTS).out("o", "Marks", Kind.MARKS)
                .set(r("size", 40).px(), n("turn", "Turn", 0, 360, 0, "Turns every drawing, in degrees"),
                        list("angle", "Angle", "Follow the line: turned the way you draw. Upright: as it is in the file", "follow the line", "follow the line", "upright"),
                        list("colours", "Colours", "File: the colours it was made in. Layer: one shape, in the Layer's colour", "file", "file", "layer"));
        add(new Type("shape", "Shape", ma, "Fill an area", "The shape a path goes round, closed straight and filled or outlined")).in("a", "Path", Kind.PATH).out("o", "Marks", Kind.MARKS)
                .set(list("style", "Style", "Filled, outlined, or both", "fill", "fill", "outline", "both"), r("width", 3).px(), follow,
                        list("blend", "Blend", "One colour: a Ramp gives the shape one of its colours. Across it: the Ramp's colours run across the shape, in steps", "one colour", "one colour", "across it").fixed().late(),
                        n("angle", "Angle", 0, 180, 0, "Which way the colours run, in degrees (0: left to right)").whole().late(),
                        n("steps", "Steps", 0, 32, 0, "How many steps the colours take. 0: as many as the toolbar's Steps, or a smooth blend of two colours").whole().late(),
                        list("under", "While drawing", "What shows until the pen lifts: the shape so far, or a line as wide as Width that fills when you let go", "the shape", "the shape", "a line").fixed().late());
        add(new Type("hatch", "Fill lines", ma, "Fill an area", "Fills the area a path goes round with lines from edge to edge. Plug Bass into Wave and they bend with it")).in("a", "Path", Kind.PATH).out("o", "Marks", Kind.MARKS)
                .set(n("rows", "Rows", 4, 120, 12, "How far apart the lines are, in pixels").px().whole(), n("angle", "Angle", 0, 180, 0, "Which way they run, in degrees (0: left to right)").whole(), r("width", 2).px(),
                        n("wave", "Wave", 0, 60, 0, "How far the lines swing from side to side, in pixels").px().whole(), r("wavelength").px().whole(),
                        n("count", "Lines", 1, 8, 1, "How many lines side by side in each row").counts(), r("gap").px().whole(), follow);
        Setting fills = list("fills", "Fills", "A band along the path, or the area the path goes round", "along the path", "along the path", "inside");
        add(new Type("cells", "Cells", ma, "Fill an area", "Cuts a band along the path, or the area it goes round, into a mosaic. The music can burst it, flip it and make it sparkle"))
                .in("a", "Path", Kind.PATH).out("o", "Marks", Kind.MARKS)
                .set(list("pattern", "Pattern", "What the cells are", "voronoi", AlcCells.PATTERNS), list("style", "Style", "Filled, a mesh of outlines, or strings that swing", "fill", AlcCells.STYLES),
                        fills, r("band").px().whole(), r("size", 30).px(), r("seam"), r("angle").whole(), r("focus").whole(), r("vary").whole(), r("width", 2).px(),
                        r("burst").whole().in(MUSIC), r("back").whole().in(MUSIC), r("flip").whole().in(MUSIC), r("swell").whole().in(MUSIC), r("sparkle").whole().in(MUSIC), r("wobble").whole().in(MUSIC));
        add(new Type("shards", "Shards", ma, "Fill an area", "Breaks an area into shards. A hit throws them out, spinning, and they snap back, or drift on for good"))
                .in("a", "Path", Kind.PATH).out("o", "Marks", Kind.MARKS)
                .set(n("cells", "Shards", 4, 300, 40, "How many there are"), n("focus", "Focus", 0, 100, 40, "Smaller shards towards the middle"), n("seam", "Gap", 0, 20, 2, "Between the shards, in pixels").px(),
                        n("vary", "Vary", 0, 100, 25, "How much their shades differ"), list("draw", "Draw", "Filled, or outlines in the toolbar's line weight", "filled", "filled", "outlines"),
                        list("fills", "Fills", "By itself: what the path goes round, or a band along it if it goes round next to nothing", "by itself", "by itself", "along the path", "inside"),
                        n("band", "Band", 4, 300, 60, "Along the path: how wide, in pixels").px(), list("on", "Shatters on", "Which drum breaks it", "kicks", "kicks", "snares", "both").fixed(),
                        n("burst", "Burst", 0, 100, 50, "How hard a hit throws them").in(MUSIC), n("spin", "Spin", 0, 100, 30, "How much they turn as they fly").in(MUSIC), n("back", "Return", 1, 100, 50, "How quickly they snap back"),
                        list("then", "Then", "Snap back: to their places. Drift on: every hit sends them further", "snap back", "drift on", "snap back"));
        add(new Type("livingcells", "Living cells", ma, "Fill an area", "A band of cells, as under a microscope, whose walls wander with the bass and jolt on every kick. There is a point in the heart of each"))
                .in("a", "Path", Kind.PATH).out("o", "Cells", Kind.MARKS).out("hearts", "Hearts", Kind.POINTS)
                .set(n("width", "Width", 10, 500, 120, "How wide the band is, in pixels").px(), n("size", "Cell size", 8, 150, 28, "How big a cell is, in pixels. A long stroke has bigger ones, 260 at most").px(),
                        list("draw", "Draw", "Web: only the walls, in the toolbar's line weight. Filled: cells with gaps between", "web", "filled", "web"), n("seam", "Gap", 0, 30, 3, "Filled: between the cells, in pixels").px(),
                        n("vary", "Vary", 0, 100, 30, "Filled: how much their shades differ"), n("wobble", "Wobble", 0, 100, 40, "How far they drift with the music").in(MUSIC), n("pulse", "Pulse", 0, 100, 40, "How hard a kick jolts them").in(MUSIC));
        add(new Type("contours", "Contours", ma, "Fill an area", "Lines like a map's, in a band along the path or the area it goes round. The music can push them out, roll them and make them shimmer"))
                .in("a", "Path", Kind.PATH).out("o", "Marks", Kind.MARKS)
                .set(list("field", "Lines", "Straight lines, rings round the middle, lines that follow the path, or a ridge along it", "lines", AlcContours.FIELDS), fills, r("band").px().whole(),
                        r("spacing", 8).px(), r("angle").whole(), r("rough").whole(), r("width", 1).px(), r("index").whole(),
                        list("by", "Colours run", "How the layer's colours are shared out: along the path, inwards, line by line, or by chance", "along", LINES_BY),
                        r("moire").whole(), r("sway").whole().in(MUSIC), r("snap").whole().in(MUSIC), r("drift").whole().in(MUSIC), r("push").whole().in(MUSIC), r("roll").whole().in(MUSIC), r("swell").whole().in(MUSIC));
        add(new Type("particles", "Particles", ma, "Along a path", "Throws dots, sparks, stamps or puffs off the path: on a hit, while you draw, or all the time. They fly, fade and can settle"))
                .in("a", "Path", Kind.PATH).out("o", "Marks", Kind.MARKS)
                .set(list("on", "Thrown on", "What throws them", "steady", AlcEmit.TRIGGERS), list("particle", "Particle", "What they are", "dots", AlcEmit.PARTICLES),
                        list("shape", "Shape", "What is stamped", "star", AlcRecipe.STAMPS), list("aim", "Aim", "Which way they head", "out", AlcEmit.AIMS),
                        r("rate", 60).whole(), r("amount").whole(), r("speed", 200).whole(), r("fan").whole(), r("gravity").whole(), r("drag").whole(), r("swirl").whole(), r("lifetime").whole(),
                        r("size").px(), r("sizevar").whole(), r("growth").whole(), r("stretch"), r("spin").whole(), r("fade").whole(),
                        list("by", "Colours run", "Place: by where on the path each was thrown. Age: as they get older", "place", "place", "age"), r("settle").whole(), r("twinkle").whole().in(MUSIC));

        add(new Type("vine", "Vine", ma, "Along a path", "A vine that grows along the path. Leaves unfurl as it passes, buds open as the music builds, a drop shakes petals off, and it wilts in silence. Its parts come out one by one: give each its own Layer"))
                .in("a", "Path", Kind.PATH).out("o", "Stem", Kind.MARKS).out("tendrils", "Tendrils", Kind.MARKS).out("leaves", "Leaves", Kind.MARKS).out("flowers", "Flowers", Kind.MARKS)
                .out("hearts", "Hearts", Kind.MARKS).out("places", "Flower places", Kind.POINTS)
                .set(n("size", "Size", 4, 40, 14, "How big the stem, leaves and flowers are. A signal is read where the stroke starts").px().whole(),
                        n("gap", "Leaves apart", 12, 120, 34, "How far apart the leaves are along the vine").px().whole(), n("flowers", "Flowers", 0, 100, 35, "How many leaves have a flower. 0: just leaves and tendrils").whole(),
                        n("grow", "Grow", 0, 100, 55, "How fast it grows along the path; loud music speeds it up. 100: at once").whole().in(MUSIC),
                        n("shed", "Shed", 0, 100, 60, "How much falls on a drop: petals first, then leaves. They grow back. 0: nothing falls").whole().in(MUSIC),
                        n("wilt", "Wilt", 0, 100, 70, "How far it wilts in silence: leaves hang and turn brown, flowers close. 0: never").whole().in(MUSIC), r("follow").whole());
        add(new Type("roots", "Roots", ma, "Along a path", "Roots that start along the path, wander off and branch. Bass makes them grow in spurts, and a kick sends sap along them. Turn Direction up and they are trees. Something can sit on their tips"))
                .in("a", "Path", Kind.PATH).out("o", "Roots", Kind.MARKS).out("base", "Line along the path", Kind.MARKS).out("sap", "Sap", Kind.MARKS).out("tips", "Tips", Kind.POINTS)
                .set(n("depth", "Depth", 40, 400, 160, "How far they reach. A signal is read where each one starts").px().whole(), n("density", "Density", 0, 100, 50, "How many start along the path").whole(),
                        n("branches", "Branches", 0, 3, 2, "How many times they branch").whole(), n("thickness", "Thickness", 1, 20, 6, "How thick they are where they start").px().whole(),
                        n("line", "Line", 1, 20, 3.6f, "How thick the line they start from is. It is an output of its own").px(),
                        n("wiggle", "Wiggle", 0, 100, 50, "How much they wander").whole(),
                        n("direction", "Direction", -180, 180, 0, "Which way they are pulled, in degrees. 0: down. 180: up, like trees. Wire a slow signal in and they sway").whole(),
                        n("grow", "Grow", 0, 100, 50, "How fast they grow").whole().in(MUSIC), n("bass", "Bass", 0, 100, 50, "The bass and busy music make them grow in spurts").whole().in(MUSIC),
                        n("sap", "Sap", 0, 100, 60, "Kicks send glowing sap along them. In silence it beats slowly. 0: none").whole().in(MUSIC), r("follow").whole());
        add(new Type("mycelium", "Mycelium", ma, "Along a path", "Fine threads that grow off the line once you let go, fork, and turn towards your other strokes near them. The bass drives them on, hats loosen spores and a kick sends a pulse out along them"))
                .in("a", "Path", Kind.PATH).out("o", "Threads", Kind.MARKS).out("pulse", "Pulse", Kind.MARKS).out("spores", "Spores and knots", Kind.POINTS)
                .set(n("grow", "Growth", 0, 100, 50, "How fast they grow").whole().in(MUSIC), n("branching", "Branching", 0, 100, 40, "How often a thread forks. Busy music forks more").whole().in(MUSIC),
                        n("seek", "Seek", 0, 300, 120, "How far a tip can sense another stroke and turn towards it, in pixels. Where it gets there it ties a knot").px().whole(),
                        n("spread", "Spread", 1, 100, 40, "How much one stroke can grow before it rests").whole(), n("width", "Width", 0.5f, 12, 1, "How thick the threads are").px(),
                        n("spores", "Spores", 0, 100, 40, "Specks that hats loosen from the newest growth. 0: none").whole().in(MUSIC),
                        n("pulse", "Pulse", 0, 100, 60, "A kick sends a pulse out along the threads: how fast and how long it is. 0: none").whole().in(MUSIC));
        add(new Type("crack", "Crack", ma, "Along a path", "A jagged crack with side cracks, filled as a kintsugi bowl is with gold. It spreads once you let go, and light runs over it. Shadow is a wider copy, a little lower, to go underneath"))
                .in("a", "Path", Kind.PATH).out("o", "Seams", Kind.MARKS).out("shadow", "Shadow", Kind.MARKS)
                .set(n("width", "Width", 1, 60, 6, "The widest part of the seam, in pixels").px(), n("jag", "Jagged", 0, 100, 14, "How sharply it zigzags, in pixels").px(), n("branches", "Side cracks", 0, 100, 50, "How many smaller cracks split off").whole(),
                        list("grows", "Appears", "Bit by bit: it spreads out from where you began. At once: it is there when you let go", "bit by bit", "bit by bit", "at once").fixed(),
                        n("speed", "Speed", 0, 100, 30, "Bit by bit: how fast it spreads").whole().in(MUSIC), n("hits", "Jumps", 0, 100, 100, "Bit by bit: how far it leaps on every kick and snare").whole().in(MUSIC),
                        n("shine", "Shine", 0, 100, 50, "Light running over the seams; high notes brighten them all. 0: none").whole().in(MUSIC));
        add(new Type("lightning", "Lightning", ma, "Along a path", "A bolt of lightning along the path: a new one strikes on every hit, flickers and fades. Tap to have it strike there from above"))
                .in("a", "Path", Kind.PATH).out("o", "Bolt", Kind.MARKS).out("glow", "Light round it", Kind.MARKS)
                .set(list("on", "Strikes on", "Which drums bring a new bolt", "kicks and snares", AlcGraphBolt.ON), n("wild", "Chaos", 0, 100, 45, "How far it strays from the path").whole(),
                        n("forks", "Forks", 0, 100, 40, "How often it splits").whole(), n("width", "Width", 0.5f, 30, 3, "How thick the main bolt is, in pixels").px().whole(),
                        n("fade", "Fades in", 0.05f, 4, 0.35f, "How long a bolt lasts, in seconds").whole(), list("stays", "Then", "Fade: it is gone before the next one. Stay: it stays until the next one strikes", "fade", "fade", "stay"),
                        list("flicker", "Flicker", "Whether it flickers as it fades", "on", "off", "on"), n("cycle", "Colour turns", 0, 180, 0, "How far round the colour wheel it goes with every kick and snare, in degrees").whole());
        add(new Type("silk", "Silk strands", ma, "Along a path", "A ribbon of fine strands that sway along the path, with colour flowing down them. Kicks and the bass open it, hats make strands flare"))
                .in("a", "Path", Kind.PATH).out("o", "Strands", Kind.MARKS)
                .set(n("strands", "Strands", 2, 80, 30, "How many there are. With many strokes on the canvas each draws fewer, ten at least").whole().counts(), n("width", "Width", 4, 400, 60, "How wide the ribbon is, in pixels").px(),
                        n("phase", "Phase", 0, 100, 30, "0: they sway together. 100: each in its own time, so they drift apart and cross").whole().in(MUSIC), n("weave", "Weave", 0, 100, 0, "0: the colour flows down in waves. 100: every strand has its own").whole(),
                        n("flow", "Flow", 0, 100, 40, "How fast the colour flows").whole().in(MUSIC), n("kick", "Kick", 0, 100, 60, "How much a kick hurries the colour and opens the ribbon").whole().in(MUSIC),
                        n("bass", "Bass", 0, 100, 50, "How much wider the bass makes it").whole().in(MUSIC), n("sparkle", "Sparkle", 0, 100, 40, "Hats make a few strands flare").whole().in(MUSIC));
        add(new Type("cloud", "Storm cloud", ma, "Along a path", "Clouds heaped up along the path that churn slowly. Lightning lights them from inside on the drums, and now and then a bolt drops out. All their shades come from the layer's one colour"))
                .in("a", "Path", Kind.PATH).out("o", "Cloud", Kind.MARKS).out("flash", "Lightning inside", Kind.MARKS).out("bolt", "Bolt", Kind.MARKS)
                .set(n("size", "Size", 8, 300, 55, "How big a puff is, in pixels").px(), n("puffy", "Puffy", 0, 100, 60, "Small round billows on the tops").whole(), n("rough", "Rough", 0, 100, 35, "How ragged their edges are").whole(),
                        list("base", "Underneath", "Flat, as on a summer's day, or round", "flat", "flat", "round"), n("depth", "Depth", 0, 100, 60, "How far the near billows stand out from those behind").whole(),
                        n("boil", "Boil", 0, 100, 30, "How much they roll and breathe: slowly by themselves, faster with the music. 0: they stay still").whole().in(MUSIC),
                        n("storm", "Storm", 0, 100, 50, "How often a kick or snare lights them up").whole().in(MUSIC), n("flash", "Flash", 0, 100, 70, "How bright it is").whole().in(MUSIC), n("bolts", "Bolts", 0, 100, 25, "How often a flash drops a bolt").whole().in(MUSIC));
        add(new Type("circuit", "Circuit", ma, "Along a path", "Lays the path down as straight traces, across, up and slantwise, with pads and tiny parts on them. They pump with the bass and shake on the drums"))
                .in("a", "Path", Kind.PATH).out("o", "Traces", Kind.MARKS).out("route", "Straight path", Kind.PATH).out("turns", "Corners", Kind.POINTS)
                .set(n("width", "Width", 1, 60, 8, "How thick the traces are, in pixels").px(), n("press", "Pressure", 0, 100, 100, "How much pressing harder thickens them, or with a mouse drawing slower").whole(),
                        list("pads", "Hard press", "Whether pressing the pen hard at a corner leaves a pad there", "leaves a pad", "leaves nothing", "leaves a pad"),
                        n("snap", "Snap", 4, 120, 24, "How far the line must stray before the trace turns, in pixels. Low: many short runs. High: long clean ones").px().whole(), n("grid", "Grid", 0, 80, 0, "Corners land on an invisible grid of squares this big, so that traces line up. 0: anywhere").px().whole(),
                        list("corners", "Corners", "How the corners are cut", "cut", AlcGraphCircuit.CORNERS), list("ends", "Ends", "What is at both ends", "dot", AlcGraphCircuit.ENDS),
                        n("lines", "Lines", 1, 8, 1, "Parallel traces that turn together").whole().counts(), n("gap", "Gap", 0, 60, 10, "The space between parallel traces, in pixels").px().whole(),
                        n("jogs", "Doglegs", 0, 100, 35, "How often a straight run steps aside and back").whole(), n("jogsize", "Dogleg size", 1, 100, 30, "How far it steps aside").whole(),
                        n("cuts", "Cuts", 0, 100, 30, "How many empty cuts there are in the traces").whole(), n("parts", "Parts", 0, 100, 25, "How many tiny parts sit on them").whole(),
                        n("pulse", "Pulse", 0, 100, 40, "How much thicker the bass and kicks make them").whole().in(MUSIC), n("shake", "Shake", 0, 100, 25, "How far kicks and hats shake them").whole().in(MUSIC));
        add(new Type("fairylights", "Fairy lights", ma, "Along a path", "Bulbs in sockets along a wire, blinking in time with the beat. Ramp, in turn, gives them their colours. Those that are off are dark in the same colour"))
                .in("a", "Path", Kind.PATH).out("o", "Bulbs", Kind.MARKS).out("glow", "Light round them", Kind.MARKS).out("sockets", "Sockets", Kind.MARKS)
                .set(list("pattern", "Pattern", "How they blink. Steady twinkles a little; strobe flashes on every beat; pulse follows how loud it is", "chase", AlcGraphLights.PATTERNS),
                        n("speed", "Speed", 1, 8, 2, "Steps to the beat").whole().in(MUSIC), n("spacing", "Spacing", 6, 200, 34, "How far apart they are, in pixels").px(), n("size", "Size", 1, 60, 9, "How big a bulb is, in pixels").px(),
                        n("glow", "Light", 0, 100, 60, "How strong the light round a lit bulb is. It is an output of its own").whole().in(MUSIC),
                        n("press", "Press", 0, 100, 100, "Press harder for bigger bulbs, with a pen: how much. 0: all the same size").whole(),
                        list("aim", "Aim", "Hang: they hang down. Pen: each points the way your pen points as you draw it. Lean: the way the pen leans", "pen", "hang", "pen", "lean"),
                        n("colours", "Colours", 2, 8, 5, "Sequence: how many colours take turns. As many as the Ramp has").counts());
        add(new Type("tiles", "Tiles", ma, "Fill an area", "A band of tiles along the path, in one of twelve patterns. Strokes with the same tiles, size and angle fill in each other's empty places. A kick runs along them and turns tiles over"))
                .in("a", "Path", Kind.PATH).out("o", "Tiles", Kind.MARKS).out("middles", "Middles", Kind.POINTS)
                .set(list("tiles", "Tiles", "Which pattern. In the mixed ones each kind of shape takes a colour of its own", "hexagons", AlcGraphTiles.NAMES), n("size", "Size", 8, 200, 28, "How big a tile is, in pixels").px(),
                        n("width", "Width", 4, 600, 120, "How wide the band is, in pixels").px(), n("angle", "Angle", 0, 180, 0, "Turns the grid, in degrees").whole(), n("gap", "Gap", 0, 100, 20, "Room between the tiles").whole(),
                        list("draw", "Draw", "Filled, or outlines in the toolbar's line weight", "filled", "filled", "outlines"),
                        list("grid", "Grid", "Shared: one grid for all the strokes. Its own: it starts where you began the stroke", "shared", "shared", "its own"),
                        n("mix", "Mix", 0, 100, 30, "0: the colours run along the band. 100: a mosaic, by chance").whole(), n("flow", "Flow", 0, 100, 30, "How fast the colours move along the band").whole().in(MUSIC),
                        n("flip", "Flip", 0, 100, 70, "How many tiles turn over as a kick runs by").whole().in(MUSIC), n("swell", "Swell", 0, 100, 50, "The bass swells the tiles into the gaps").whole().in(MUSIC),
                        n("sparkle", "Sparkle", 0, 100, 40, "Hats make a few tiles flash").whole().in(MUSIC));
        add(new Type("moire", "Moire", ma, "Fill an area", "Two sets of fine lines on top of each other in a band along the path. One moves with the music, and wide waves sweep through them both. Give each a layer"))
                .in("a", "Path", Kind.PATH).out("o", "Lines that stay", Kind.MARKS).out("top", "Lines that move", Kind.MARKS)
                .set(list("pattern", "Pattern", "Lines: straight ones, the way you drew. Rings: round the middle of the stroke. Follow: lines that trace it", "lines", AlcGraphMoire.PATTERNS),
                        n("size", "Size", 8, 600, 140, "How wide the band is, in pixels").px(), n("spacing", "Spacing", 3, 40, 6, "How far apart the lines are, in pixels. Finer ones make bigger waves").px(),
                        n("weight", "Weight", 10, 80, 40, "How thick the lines are, in percent of the spacing. About half gives the strongest waves"), n("angle", "Angle", 0, 100, 25, "How far the moving set is turned at rest: a little makes wide slow waves"),
                        n("drift", "Drift", 0, 100, 20, "The moving set turns by itself, so the waves sweep").in(MUSIC), n("bass", "Bass", 0, 100, 50, "The bass turns it").in(MUSIC),
                        n("kick", "Kick", 0, 100, 50, "A kick snaps it bigger, and the waves jump").in(MUSIC), n("shimmer", "Shimmer", 0, 100, 30, "Busy music shakes it").in(MUSIC));
        add(new Type("frost", "Frost", ma, "Along a path", "Ice needles that grow off the line and branch at sixty degrees, like frost on a window. The quiet slows them, the bass drives them on, and hats and kicks make their tips glint. Tap for a snowflake"))
                .in("a", "Path", Kind.PATH).out("o", "Needles", Kind.MARKS).out("glints", "Glints", Kind.MARKS)
                .set(n("long", "Reach", 10, 400, 70, "How long the longest needles are, in pixels. Read where each one starts").px(), n("density", "Density", 0, 100, 50, "How many crystals start along the line").whole(),
                        n("branches", "Branches", 0, 3, 2, "How many times they branch").whole(), n("grow", "Growth", 0, 100, 50, "How fast they grow").whole().in(MUSIC),
                        n("bass", "Bass", 0, 100, 50, "The bass and busy music make them grow in spurts").whole().in(MUSIC), n("glint", "Glint", 0, 100, 50, "Hats twinkle on the tips. 0: none").whole().in(MUSIC),
                        n("shimmer", "Shimmer", 0, 100, 50, "A kick flashes many glints at once. 0: none").whole().in(MUSIC));
        add(new Type("topography", "Topography", ma, "Along a path", "Contour lines, as on a map: the path is a ridge. All its strokes make one land. Where they cross, the hills add up and their colours fade into each other, and what other brushes drew lifts it. A Ramp colours it by height"))
                .in("a", "Path", Kind.PATH).out("o", "Lines", Kind.MARKS).out("index", "Every fifth line", Kind.MARKS)
                .set(n("lines", "Lines", 3, 20, 8, "How many lines one ridge has").whole(), n("spread", "Spread", 12, 150, 45, "How wide the slopes are, in pixels").px().whole(),
                        n("width", "Width", 0.5f, 6, 1, "How thick the lines are. Every fifth is one thicker").px(), n("height", "Height", 0, 200, 100, "How high the ridge is, in percent. Plug the pen's pressure in, and pressing hard makes a mountain").whole(),
                        n("rough", "Rough", 0, 100, 30, "Rough ground: the lines wander. Busy music adds more").whole().in(MUSIC),
                        n("rise", "Rise", 0, 100, 50, "The bass swells the hills, and the rings spread out").whole().in(MUSIC),
                        n("roll", "Roll", 0, 100, 20, "New rings rise at the ridge and roll downhill").whole().in(MUSIC),
                        n("push", "Push", 0, 100, 50, "A kick pushes the rings out a step").whole().in(MUSIC),
                        n("terrain", "Terrain", 0, 100, 50, "How much other brushes' strokes lift the land they cross").whole(),
                        n("blend", "Blend", 0, 100, 60, "Where strokes of different colours meet, how wide the fade is. 0: a hard edge").whole(),
                        n("fine", "Detail", 1, 10, 6, "How finely the lines are traced. Fine costs more").whole(), r("follow").whole());
        add(new Type("lattice", "Harmonic lattice", ma, "Along a path", "A band of lattice points along the path, joined by strings that swing like a guitar's. High notes make more waves on each string. A kick plucks the strings along the grid, a snare the ones across, and the hats make the points sparkle"))
                .in("a", "Path", Kind.PATH).out("o", "Strings", Kind.MARKS).out("dots", "Points", Kind.MARKS).out("sparks", "Sparkles", Kind.MARKS).out("places", "Where the points are", Kind.POINTS)
                .set(list("grid", "Grid", "Triangles: strings run three ways. Squares: two ways", "triangles", "triangles", "squares"),
                        n("size", "Size", 12, 80, 28, "How far apart the points are, in pixels").px().whole(), n("width", "Width", 20, 300, 120, "How wide the band is, in pixels. Plug Pressure in and it swells as you press").px().whole(),
                        n("thickness", "Thickness", 0.5f, 8, 2, "How thick the strings are").px(), n("points", "Points", 0, 100, 50, "How big the points are. They swell with the bass. 0: none").whole(),
                        n("harmonics", "Harmonics", 1, 8, 5, "How many waves the highest note makes on each string. 1: always one bow").whole().in(MUSIC),
                        n("react", "React", 0, 100, 70, "How far the music swings the strings").whole().in(MUSIC), n("pluck", "Pluck", 0, 100, 70, "How hard kicks and snares pluck them").whole().in(MUSIC),
                        n("hum", "Hum", 0, 100, 40, "How fast the strings vibrate").whole().in(MUSIC), n("drift", "Drift", 0, 100, 20, "How fast the colours drift along it, when they run along").whole().in(MUSIC), r("follow").whole());
        add(new Type("cutter", "Cutter", ma, "Copy", "A stroke that cuts its shape out of the strokes drawn before it, like a biscuit cutter, and the holes move as it moves. Every stroke with a Cutter in it can be cut"))
                .in("a", "Marks", Kind.MARKS).out("o", "What is left", Kind.MARKS).out("edge", "A line round it", Kind.MARKS)
                .set(n("cuts", "Cuts", 0, 100, 0, "50 or more: this stroke is a hole in the ones before it. Less: it is paint, and later strokes can cut it").whole(),
                        n("edge", "Edge", 0, 40, 3, "How thick the line round it is, in pixels. 0: none").px());
        add(new Type("repeat", "Repeat marks", ma, "Copy", "Draws finished marks again: mirrored, round the canvas, spinning round the stroke, or in a row. Mirror copies and Rows repeat the path instead, so each copy can look different"))
                .in("a", "Marks", Kind.MARKS).out("o", "Marks", Kind.MARKS)
                .set(list("kind", "Kind", "Mirror: left to right, then up and down (3 at most). Kaleido: turned round the middle of the canvas. Spin: round the stroke, turning. Row: one after another", "kaleido",
                        "mirror", "kaleido", "spin", "row"), copies, n("speed", "Turning", -720, 720, 30, "How fast they turn, in degrees a second. Below 0 the other way").whole(), r("kickturn").whole(),
                        r("rowstep").px().whole(), r("rowangle").whole(), r("rowscale").whole());

        add(new Type("feedback", "Feedback", ma, "Copy", "Draws what was there a moment ago again, a little smaller, turned and fainter, over and over: tunnels, trails and spirals. A kick runs down the echoes one after another"))
                .in("a", "Marks", Kind.MARKS).out("o", "Marks", Kind.MARKS)
                .set(n("echoes", "Echoes", 0, 40, 12, "How many times it comes round again").counts(), n("every", "Every", 0.02f, 2, 0.07f, "How much later each echo is, in seconds"),
                        list("step", "Step", "By the clock: just as long as Every. On the beat: the nearest part of a beat to it, from a sixteenth to four", "by the clock", "by the clock", "on the beat").fixed(),
                        n("zoom", "Zoom", -50, 50, -6, "How much bigger each echo is, in percent. Below 0 smaller, into the middle"), n("turn", "Turn", -180, 180, 3, "How far each echo turns, in degrees. Below 0 the other way"),
                        n("driftx", "Drift across", -100, 100, 0, "How far right each echo moves, in pixels. Below 0 left").px(), n("drifty", "Drift down", -100, 100, 0, "How far down each echo moves, in pixels. Below 0 up").px(),
                        n("fade", "Fade", 0, 90, 10, "How much fainter each echo is, in percent"), n("hue", "Hue", -180, 180, 0, "Moves each echo's colour round the rainbow, in degrees"),
                        list("middle", "Middle", "What they shrink into and turn round: the middle of the canvas, or of the stroke", "canvas", "canvas", "stroke"));

        add(new Type("colour", "Colour", co, "Pick", "One colour you choose. Feed it to several layers and change them all in one place")).out("o", "Colour", Kind.COLOUR)
                .set(c("c", "Colour", 0x8fc3c9, BYHAND));
        add(new Type("mine", "My colour", co, "Pick", "The Primary or Secondary colour picked in Kinseam when the stroke starts, so the brush follows you")).out("o", "Colour", Kind.COLOUR)
                .set(list("which", "Which", "Primary: left click on a colour. Secondary: right click", "Primary", "Primary", "Secondary"));
        add(new Type("palette", "Palette", co, "Pick", "Five colours, or the palette strip. With nothing in Pick, each mark takes one by chance. Plug in Along, Beat or Kick random to choose another way"))
                .in("a", "Pick", Kind.SIGNAL).out("o", "Colour", Kind.COLOUR)
                .set(list("from", "From", "Own: the five here. Strip: Kinseam's palette strip as the stroke starts", "own", "own", "strip"), c("c1", "First", 0xe0563f, BYHAND),
                        c("c2", "Second", 0xf7c65c, BYHAND), c("c3", "Third", 0x6fb894, BYHAND), c("c4", "Fourth", 0x4f8fd0, BYHAND), c("c5", "Fifth", 0xc07ad6, BYHAND));
        add(new Type("alternate", "Alternate", co, "Pick", "Two colours in turn, mark by mark. Swap on makes them change places with the music")).out("o", "Colour", Kind.COLOUR)
                .set(c("c1", "First", 0x8fc3c9, BYHAND), c("c2", "Second", 0xddb65c, BYHAND), n("every", "Every", 0, 20, 1, "How many marks before it changes. 0: all of them have the same colour, for a Swap that changes the whole layer"),
                        list("swap", "Swap on", "The two colours change places on every beat, bar, kick or snare, on finished strokes too", "off", AlcLab.SWAPS).fixed().late(),
                        n("fade", "Swap fade", 0, 1000, 0, "How long the colours take to fade into each other when they swap, in milliseconds. 0: at once, which a roll of kicks or snares can turn into a strobe").whole().late());
        add(new Type("gradient", "Gradient", co, "Blend", "Runs through three colours. Position says where: Pressure, Kick or any signal. With nothing plugged in, it runs along the line"))
                .in("a", "Position", Kind.SIGNAL).out("o", "Colour", Kind.COLOUR)
                .set(c("c1", "Start", 0x2f5fa8, BYHAND), c("c2", "Middle", 0xc0508f, BYHAND), c("c3", "End", 0xffd257, BYHAND));
        Type ramp = add(new Type("ramp", "Ramp", co, "Blend", "Two to eight colours, or the rainbow, laid over the marks: along them, inward in rings, by chance, in turn, or wherever a signal says"))
                .out("o", "Colour", Kind.COLOUR)
                .set(list("from", "From", "My two: Primary and Secondary. Own: the colours here. Strip: Kinseam's palette strip. Rainbow: starting somewhere else each stroke", "own", AlcGraphRamp.FROM),
                        list("by", "Colours run", "Along or across the marks, inward from the edge, by chance, one after another, where Place says, or one of them for the whole stroke, by chance", "along", AlcGraphRamp.BY),
                        list("pingpong", "Ping pong", "The colours run there and back: first, last, first again, as many times as you say. More Steps make it smoother", "off", AlcRecipe.PONGS).late(),
                        list("slide", "Slide", "The ping pong travels along the marks, on finished strokes too: steadily with time, a step on every beat, or pushed by the bass or the kick", "off", AlcLab.SLIDES).fixed().late(),
                        list("slideway", "Slide way", "One way: like light running along the line. Back and forth: it turns round after each there-and-back", "one way", AlcLab.SLIDE_WAYS).fixed().late(),
                        list("slidesync", "Slide sync", "In step: every stroke that slides this way at this speed shows the same place at the same time. Each its own: it starts when you draw it", "each its own", AlcLab.SLIDE_SYNCS).fixed().late(),
                        n("slidespeed", "Slide speed", -200, 200, 25, "How much of one there-and-back it travels, in percent, each second or on each beat (a full Bass or Kick pushes it four times as far). Below 0 it runs towards the start. It never does more than two a second").late(),
                        list("swap", "Swap on", "The colours run from the other end, and back, on every beat, bar, kick or snare, on finished strokes too", "off", AlcLab.SWAPS).fixed().late(),
                        n("fade", "Swap fade", 0, 1000, 0, "How long the colours take to fade into each other when they swap, in milliseconds. 0: at once, which a roll of kicks or snares can turn into a strobe").whole().late(),
                        n("place", "Place", 0, 100, 50, "Where in the colours each mark sits: 0 the first, 100 the last. Plug a signal in"),
                        n("hold", "Start", 0, 100, 0, "How far along the first colour holds before the blending starts, in percent"),
                        n("colours", "Colours", 2, 8, 3, "How many of the colours below it uses").whole());
        int[] eight = {0x2f5fa8, 0xc0508f, 0xffd257, 0x6fb894, 0x4f8fd0, 0xc07ad6, 0xe0563f, 0xf6efe2};
        String[] nth = {"First", "Second", "Third", "Fourth", "Fifth", "Sixth", "Seventh", "Eighth"};
        for (int i = 0; i < 8; i++) {
            ramp.set(c("c" + (i + 1), nth[i], eight[i], BYHAND));
        }
        add(new Type("spectrum", "Spectrum", co, "Blend", "The rainbow. Position moves through it; Start and Spread pick which part")).in("a", "Position", Kind.SIGNAL).out("o", "Colour", Kind.COLOUR)
                .set(n("start", "Start", 0, 360, 0, "Where in the rainbow it starts, in degrees"), n("spread", "Spread", 0, 360, 300, "How much of the rainbow it covers, in degrees"),
                        n("strength", "Strength", 0, 100, 75, "0 is grey, 100 the purest colour"), n("light", "Lightness", 0, 100, 62, "0 is black, 100 white"));
        add(new Type("twotextures", "Two textures", co, "Blend", "Paints a layer's shapes with two pictures at once: one says how solid the paint is, the other blends two colours. On kicks they grow, jump and flash. Plug it into a layer's Colour"))
                .out("o", "Colour", Kind.COLOUR)
                .set(list("holes", "Solid by", "The picture that says how solid the paint is: light parts are solid, dark parts let through what is below", "clouds", AlcFillTexture.MADE).names(),
                        list("solid", "Solid where", "Turn the picture round: solid where it is dark", "it is light", "it is light", "it is dark"),
                        n("size", "Size", 10, 400, 100, "How big that picture is on the canvas. 100: 512 pixels").whole(), n("strength", "Strength", 0, 100, 100, "How much of that picture shows. 0: solid paint").whole(),
                        list("tones", "Colours by", "The picture that blends the colours: dark parts are the first colour, light parts the second", "seams", AlcFillTexture.MADE).names(),
                        list("second", "Second where", "Turn the picture round: the second colour where it is dark", "it is light", "it is light", "it is dark"),
                        n("tonesize", "Colours size", 10, 400, 100, "How big that picture is on the canvas. 100: 512 pixels").whole(),
                        list("from", "From", "My two: Primary and Secondary. My first: one colour, lightened by the picture. Own: the colours here", "my two", AlcGraphFill.FROM), c("c1", "First", 0x2f5fa8, BYHAND), c("c2", "Second", 0xffd257, BYHAND),
                        n("highlight", "Highlight", 0, 100, 25, "How much lighter the light parts of the colours are all the time").whole(), n("darken", "Darken", 0, 100, 50, "How far the paint sinks between hits").whole().in(MUSIC),
                        n("glow", "Glow", 0, 100, 70, "How brightly the light parts flash on a kick").whole().in(MUSIC), n("drift", "Drift", 0, 100, 20, "How fast the colours slide across").whole().in(MUSIC),
                        n("bounce", "Bounce", 0, 100, 50, "How much the pictures grow on a kick").whole().in(MUSIC), n("jump", "Jump", 0, 100, 40, "How far the pictures hop on a kick").whole().in(MUSIC),
                        n("shiver", "Shiver", 0, 100, 50, "How far the sound itself shakes the colours").whole().in(MUSIC), n("react", "React", 0, 100, 50, "How strongly it answers the music in all").whole().in(MUSIC));
        add(new Type("mix", "Mix colours", co, "Blend", "Blends two colours. Plug Kick into Amount to flash from one to the other")).out("o", "Colour", Kind.COLOUR)
                .set(c("c1", "A", 0x3f8f74, BYHAND), c("c2", "B", 0xfff0c0, BYHAND), n("m", "Amount", 0, 100, 50, "0 is all A, 100 all B"));
        add(new Type("adjust", "Adjust colour", co, "Change", "Shifts the hue, strength or brightness of any colour on its way through. In the middle, nothing changes"))
                .in("a", "Colour", Kind.COLOUR).out("o", "Colour", Kind.COLOUR)
                .set(n("hue", "Hue shift", -180, 180, 0, "Turns the colour round the rainbow, in degrees"), n("strength", "Strength", 0, 200, 100, "Below 100 greyer, above it purer"),
                        n("light", "Brightness", 0, 200, 100, "Below 100 darker, above it lighter"));
        add(new Type("readcolour", "Read colour", co, "Change", "Turns a colour back into a number: how bright it is, how strong, or its place in the rainbow"))
                .in("a", "Colour", Kind.COLOUR).out("o", "Value", Kind.SIGNAL)
                .set(list("read", "Read", "What it measures", "brightness", "brightness", "strength", "hue"));

        add(new Type(LAYER, "Layer", "Layers", "Finish", "Gives marks their colour and turns them into a layer. Colour takes a colour node, or a signal that blends from the first swatch "
                + "to the second. A layer plugs only into the Brush, so layers can never loop"))
                .in("a", "Marks", Kind.MARKS).in("c", "Colour", Kind.COLOUR).out("o", "Layer", Kind.LAYER)
                .set(c("c1", "Swatch", 0x8fc3c9, "The layer's colour, when nothing is plugged into Colour"), c("c2", "Blends to", 0xddb65c, "A signal in Colour blends from the swatch to this"),
                        r("opacity"),
                        list("shading", "Shading", "Metal, glass or an oil slick. Shows with Draw with: Graphics card", "flat", AlcRecipe.SHADINGS).fixed().in(LOOK), r("depth").whole().in(LOOK),
                        r("travel").whole().in(LOOK), list("texture", "Texture", "A greyscale grain the layer is painted through, pinned to the canvas", "none", "none").names().in(LOOK),
                        r("strength").whole().in(LOOK), r("grain").whole().in(LOOK), r("grainx").whole().in(LOOK), r("grainy").whole().in(LOOK),
                        r("movex").px().whole().in(MOVE), r("movey").px().whole().in(MOVE), r("pulse").whole().aside().in(MOVE), r("reach").whole().aside().in(MOVE));
        Type b = add(new Type(BRUSH, "Brush", "Layers", "The end", "The finished brush, where every layer ends. Layers number themselves in the order you connect them. "
                + "Order says whether the first sits at the back or in front, or lets you arrange them by hand. Flow and Over time are what the whole stroke does after you let go"));
        b.set(list("flow.source", "Source", "After the pen lifts the stroke drifts, then eases to a stop. Turbulence: swirls. Whirlpool: one spinning eddy. Rise: lifts like smoke. "
                + "Fluid: a fluid the whole canvas shares, which your pen stirs. Driftwood: floats as one solid piece. Flag: held at one end, it waves", "off", AlcFlow.SOURCES).fixed().in(FLOW),
                list("flow.walls", "Walls", "Edge: it can't leave the canvas. Shapes: what is already drawn is a wall", "edge", AlcFlow.WALLS).fixed().in(FLOW),
                list("flow.pin", "Pinned at", "Which end the flag is held at", "start", AlcFlag.PINS).fixed().in(FLOW));
        for (String k : new String[]{"weight", "spin", "wind", "angle", "flutter", "stiffness", "droop", "strength", "size", "detail", "change", "curl", "thickness", "stir", "time", "easeout", "bounce",
            "gap", "push"}) {
            Setting s = r("flow." + k).whole().in(FLOW);
            b.set("size".equals(k) || "gap".equals(k) ? s.px() : s);
        }
        String[][] life = {{"keep"}, {"dissolve"}, {"start", "Dissolves", "When a stroke over Keep starts to dissolve: now, or on the next beat or bar", "now", "now", "beat", "bar"}, {"grey"}, {"dim"},
            {"hold", "Hush hold", "On: while the music is hushed its strokes hold still", "off", "off", "on"},
            {"listen", "Hush hears", "Quiet: quieter parts. Breakdowns: when the drop detector finds one. Both: either", "both", "quiet", "breakdowns", "both"}, {"when"}, {"ease"},
            {"swell"}, {"kick"}, {"wobble"}, {"flicker"}, {"stagger"}, {"ripbass"}, {"ripkick"}, {"rippen"}, {"ripback"}, {"riprings"}, {"ripspread"}, {"ripstir"}, {"trail"}, {"agefade"},
            {"ageclock", "Age clock", "Off: strokes age as you draw more. Beat or bar: they also age on every one", "off", "off", "beat", "bar"},
            {"agepath", "Age path", "How the colour gets to the end colour: straight across, or round the colour wheel", "straight", "straight", "wheel"}, {"split"}, {"snap"}, {"turn"}, {"fringe"},
            {"ghostpitch", "Ghost pitch", "On: the ghosts take their colours from the music's pitch. Off: red and cyan", "on", "on", "off"}, {"wear"}, {"crumble"}, {"thin"}, {"chip"}};
        for (String[] k : life) {
            b.set((k.length == 1 ? r("life." + k[0]).whole() : list("life." + k[0], k[1], k[2], k[3], Arrays.copyOfRange(k, 4, k.length)).fixed()).aside().in(LIFE));
        }
    }

    private static Type path(String id, String name, String sub, String tip) {
        return add(new Type(id, name, "Paths", sub, tip)).in("a", "Path", Kind.PATH).out("o", id.equals("grow") ? "Branches" : id.equals("drips") ? "Drips" : "Path", Kind.PATH);
    }

    /** The catalogue as text, a line for each node, for Claude: made from the same list the browser shows */
    public static String describe() {
        StringBuilder b = new StringBuilder();
        for (Type t : all()) {
            b.append(t.id).append(" (").append(t.name).append("; ").append(t.group).append(')');
            for (Socket s : t.in) {
                b.append("; in ").append(s.id).append(' ').append(s.kind.name().toLowerCase(java.util.Locale.ROOT));
            }
            if (BRUSH.equals(t.id)) {
                b.append("; in 1..").append(AlcGraph.MAX_LAYERS).append(" layer");
            }
            for (Socket s : t.out) {
                b.append("; out ").append(s.id).append(' ').append(s.kind.name().toLowerCase(java.util.Locale.ROOT));
                if (t.out.size() > 1) {
                    b.append(" (").append(s.label).append(')');
                }
            }
            for (Setting s : t.settings) {
                b.append("; ").append(s.key).append(s.fixed ? " (no socket) = " : " = ");
                if (s.choices != null) {
                    b.append(String.join("|", s.choices)).append(s.names ? "file".equals(s.key) ? "|a file in shapes" : "|a picture in textures/grain" : "").append(" [").append(s.choices[s.first]).append(']');
                } else if (s.colour != null) {
                    b.append("#rrggbb [").append(AlcGraph.hex(s.colour)).append(']');
                } else {
                    b.append(AlcRecipe.num(s.min)).append("..").append(AlcRecipe.num(s.max)).append(" [").append(AlcRecipe.num(s.def)).append(']');
                }
            }
            if (SVG.equals(t.id)) {
                b.append("; its drawing, a line a shape, back to front: svg <id> #rrggbb|layer <opacity 1..255> <SVG path data>, with svg <id> name = X (layer: the Layer's colour; any size, right is ahead; e.g. svg s1 #d03020 255 M0 0L20 10L0 20Z)");
            }
            b.append(". ").append(words(t.tip)).append('\n');
        }
        return b.toString();
    }
}
