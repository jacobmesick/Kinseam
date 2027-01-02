/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/**
 * Kinseam: what the signal nodes do that the Brush Lab and Puppet Layers share. Each is listed once, in AlcNodes (its
 * sockets, settings and words, marked shared()), and worked out once, here: a brush asks at every place on its line, a
 * puppet once a frame. A node added in those two places is in both editors. NodeMatchCheck holds the two lists together.
 */
abstract class AlcNodeChange {

    /** The node it works for: what is plugged in, and its settings with what is plugged into those */
    interface Reads {

        boolean has(String socket);

        /** what comes in there (none: with nothing plugged in) */
        float in(String socket, float none);

        float num(String setting);

        /** which of a list's choices */
        int pick(String setting);

        /** a number of its own, for chance */
        long salt();
    }

    /** It remembers: one value for a whole stroke, worked out once a frame by step() */
    boolean keeps() {
        return false;
    }

    /** What it remembers should be the same for every stroke on the canvas, so they all change on the same hit */
    boolean together() {
        return false;
    }

    /** What doesn't move by itself (the pen) goes straight through, each place its own */
    boolean passes() {
        return false;
    }

    /** Does it move by itself, with nothing that moves plugged in? */
    boolean clock(Reads r) {
        return false;
    }

    /** A frame, dt ms after the last. Only for those that keep() something or have a clock */
    void step(Reads r, double dt, long now) {
    }

    abstract float give(Reads r);

    /** Is a setting worth showing? Not one that stands in for a wire that is there. plugged: is there a wire into that socket; clock: Runs is set to always */
    static boolean shown(String type, String key, Plugged at, boolean always) {
        if (!MAKERS.containsKey(type)) {
            return true;
        }
        return key.equals("or") ? !at.plugged("b") : key.equals("off") ? !at.plugged("a") : key.equals("on") ? !at.plugged("b") : !key.equals("speed") || always || !at.plugged("a");
    }

    interface Plugged {

        boolean plugged(String socket);
    }

    // ---------------------------------------------------------------- the list

    private interface Maker {

        AlcNodeChange make();
    }

    private static final Map<String, Maker> MAKERS = new HashMap<String, Maker>();

    /** A new one at work, or null: no such node */
    static AlcNodeChange make(String type) {
        Maker m = MAKERS.get(type);
        return m == null ? null : m.make();
    }

    static java.util.Set<String> all() {
        return java.util.Collections.unmodifiableSet(MAKERS.keySet());
    }

    /** one with two numbers in: B's own slider stands in while nothing is plugged into B */
    private abstract static class Two extends AlcNodeChange {

        abstract float of(float a, float b);

        float give(Reads r) {
            return of(r.in("a", 1), r.has("b") ? r.in("b", 0) : r.num("or"));
        }
    }

    /** one that waits for hits: a hit is the signal coming up past Counts above, and it must fall back a little before the next */
    private abstract static class Hits extends AlcNodeChange {

        boolean up, begun;
        long hits;

        boolean keeps() {
            return true;
        }

        boolean together() {
            return true;
        }

        /** the socket it listens on */
        String ear() {
            return "a";
        }

        void step(Reads r, double dt, long now) {
            float v = r.in(ear(), 0), at = r.num("at");
            boolean was = up;
            up = v >= at || up && v > at - Math.max(0.02f, Math.abs(at) * 0.2f);
            if (up && !was) {
                hits++;
                hit(r);
            }
        }

        void hit(Reads r) {
        }
    }

    private static final double ROUND = 2 * Math.PI;

    private static class Sine extends AlcNodeChange {

        private final double ahead;
        private double turn = Double.NaN;

        Sine(double ahead) {
            this.ahead = ahead;
        }

        boolean clock(Reads r) {
            return !r.has("a") || r.pick("runs") == 1;
        }

        void step(Reads r, double dt, long now) {
            // it sets out where the clock is, so all that swing at one speed swing together; a new speed goes on from there
            double a = r.num("speed") / 60000.0;
            turn = !clock(r) ? 0 : Double.isNaN(turn) ? now * a : turn + dt * a;
            turn -= Math.floor(turn);
        }

        float give(Reads r) {
            double v = Math.sin(ROUND * (r.in("a", 0) * r.num("waves") + r.num("start") + ahead + (Double.isNaN(turn) ? 0 : turn)));
            return (float) (r.pick("gives") == 0 ? v : 0.5 + 0.5 * v);
        }
    }

    private static float unit(float v) {
        return v > 0 ? Math.min(1, v) : 0;
    }

    /** 0 under the edge, 1 over it; soft: how wide the way up is */
    private static float edge(float v, float at, float soft) {
        if (!(soft > 0)) {
            return v >= at ? 1 : 0;
        }
        float f = unit((v - at) / soft + 0.5f);
        return f * f * (3 - 2 * f);
    }

    private static float finite(double v) {
        return v != v ? 0 : (float) Math.max(-1e6, Math.min(1e6, v));
    }

    static {
        MAKERS.put("sine", () -> new Sine(0));
        MAKERS.put("cosine", () -> new Sine(0.25));
        MAKERS.put("step", () -> new AlcNodeChange() {

            float give(Reads r) {
                return edge(r.in("a", 1), r.num("at"), r.num("soft"));
            }
        });
        MAKERS.put("min", () -> new Two() {

            float of(float a, float b) {
                return Math.min(a, b);
            }
        });
        MAKERS.put("max", () -> new Two() {

            float of(float a, float b) {
                return Math.max(a, b);
            }
        });
        MAKERS.put("clamp", () -> new AlcNodeChange() {

            float give(Reads r) {
                float a = r.num("lo"), b = r.num("hi");
                return Math.max(Math.min(a, b), Math.min(Math.max(a, b), r.in("a", 1)));
            }
        });
        MAKERS.put("absolute", () -> new AlcNodeChange() {

            float give(Reads r) {
                return Math.abs(r.in("a", 1));
            }
        });
        MAKERS.put("divide", () -> new Two() {

            float of(float a, float b) {
                return Math.abs(b) < 1e-4f ? 0 : finite(a / b);
            }
        });
        MAKERS.put("power", () -> new Two() {

            float of(float a, float b) {
                return a <= 0 && b <= 0 ? 1 : finite(Math.pow(Math.max(0, a), b));
            }
        });
        MAKERS.put("remainder", () -> new Two() {

            float of(float a, float b) {
                b = Math.abs(b);
                return b < 1e-4f ? 0 : (float) (a - b * Math.floor(a / b));
            }
        });

        MAKERS.put("remap", () -> new AlcNodeChange() {

            float give(Reads r) {
                float a = r.num("fromlo"), b = r.num("fromhi"), c = r.num("tolo"), d = r.num("tohi"), v = r.in("a", 1);
                float f = Math.abs(b - a) < 1e-5f ? v >= a ? 1 : 0 : (v - a) / (b - a);
                switch (r.pick("ends")) {
                    case 1:
                        break;
                    case 2:
                        f = f == 1 ? 1 : f - (float) Math.floor(f);
                        break;
                    case 3:
                        f = Math.abs(f) % 2;
                        f = f > 1 ? 2 - f : f;
                        break;
                    default:
                        f = unit(f);
                }
                return finite(c + (d - c) * f);
            }
        });
        MAKERS.put("stairs", () -> new AlcNodeChange() {

            float give(Reads r) {
                int n = Math.max(1, Math.round(r.num("count")) - 1);
                return Math.round(r.in("a", 1) * n) / (float) n;
            }
        });
        MAKERS.put("glide", () -> new AlcNodeChange() {

            private float at = Float.NaN;

            boolean keeps() {
                return true;
            }

            boolean passes() {
                return true;
            }

            void step(Reads r, double dt, long now) {
                float to = r.in("a", 1), ms = r.num(to > at ? "upms" : "downms");
                at = Float.isNaN(at) || ms < 1 || Math.abs(to - at) < 1e-4f ? to : to + (at - to) * (float) Math.exp(-dt * 3 / ms);
            }

            float give(Reads r) {
                return Float.isNaN(at) ? 0 : at;
            }
        });
        MAKERS.put("delay", () -> new AlcNodeChange() {

            private final ArrayDeque<double[]> past = new ArrayDeque<double[]>();
            private double clock;
            private float at;

            boolean keeps() {
                return true;
            }

            boolean passes() {
                return true;
            }

            void step(Reads r, double dt, long now) {
                clock += dt;
                past.addLast(new double[]{clock, r.in("a", 1)});
                double want = clock - r.num("ms");
                while (past.size() > 1 && past.getFirst()[0] <= want) {
                    at = (float) past.removeFirst()[1];
                }
                if (past.getFirst()[0] <= want) {
                    at = (float) past.getFirst()[1];
                }
            }

            float give(Reads r) {
                return at;
            }
        });

        MAKERS.put("compare", () -> new AlcNodeChange() {

            float give(Reads r) {
                float a = r.in("a", 0), b = r.has("b") ? r.in("b", 0) : r.num("or"), soft = r.num("soft");
                int is = r.pick("is");
                if (is == 2) {   // close: within a tenth, and Soft edge further
                    float off = Math.abs(a - b) - 0.1f;
                    return off <= 0 ? 1 : soft > 0 ? 1 - unit(off / soft) : 0;
                }
                return is == 0 ? soft > 0 ? edge(a, b, soft) : a > b ? 1 : 0 : soft > 0 ? 1 - edge(a, b, soft) : a < b ? 1 : 0;
            }
        });
        MAKERS.put("logic", () -> new AlcNodeChange() {

            float give(Reads r) {
                float at = r.num("at");
                boolean a = r.in("a", 0) >= at, b = r.in("b", 0) >= at, v;
                a &= r.has("a");
                b &= r.has("b");
                switch (r.pick("does")) {
                    case 1:
                        v = a || b;
                        break;
                    case 2:
                        v = a != b;
                        break;
                    case 3:
                        v = !a && !b;
                        break;
                    case 4:
                        v = !a || !b;
                        break;
                    case 5:
                        v = a && !b;
                        break;
                    case 6:
                        v = !a;
                        break;
                    default:
                        v = a && b;
                }
                return v ? 1 : 0;
            }
        });
        MAKERS.put("switch", () -> new AlcNodeChange() {

            float give(Reads r) {
                float w = r.in("w", 0), a = r.has("a") ? r.in("a", 0) : r.num("off"), b = r.has("b") ? r.in("b", 0) : r.num("on");
                return r.pick("change") == 1 ? a + (b - a) * unit(w) : w >= r.num("at") ? b : a;
            }
        });
        MAKERS.put("toggle", () -> new Hits() {

            float give(Reads r) {
                return hits % 2 != 0 != (r.pick("starts") == 1) ? 1 : 0;
            }
        });
        MAKERS.put("count", () -> new Hits() {

            float give(Reads r) {
                int n = Math.max(2, Math.round(r.num("to")));
                return r.pick("gives") == 0 ? hits % n / (n - 1f) : hits > 0 && hits % n == 0 ? r.in("a", 0) : 0;
            }
        });
        MAKERS.put("hold", () -> new Hits() {

            private float held;

            String ear() {
                return "t";
            }

            void step(Reads r, double dt, long now) {
                if (!begun) {
                    begun = true;
                    hit(r);
                }
                super.step(r, dt, now);
            }

            void hit(Reads r) {   // nothing to hold: a new number by chance
                held = r.has("a") ? r.in("a", 0) : AlcGraphParts.chance(r.salt(), hits);
            }

            float give(Reads r) {
                return held;
            }
        });
    }
}
