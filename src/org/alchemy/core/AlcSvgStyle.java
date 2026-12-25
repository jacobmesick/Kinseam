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
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.w3c.dom.Element;

/** Kinseam: how the shapes of an SVG look: colours, simple style rules, and what a shape takes from its group */
final class AlcSvgStyle {

    /** what a shape takes from the group it is in */
    private static final String[] INHERITED = {"fill", "stroke", "color", "stroke-width", "stroke-linecap", "stroke-linejoin", "stroke-miterlimit", "stroke-dasharray",
        "fill-rule", "fill-opacity", "stroke-opacity", "visibility"};
    private static final String[] OWN = {"opacity", "display", "clip-path", "mask", "filter"};

    private static final Map<String, Color> NAMES = new HashMap<String, Color>();

    static {
        String[] w = ("aliceblue f0f8ff antiquewhite faebd7 aqua 00ffff aquamarine 7fffd4 azure f0ffff beige f5f5dc bisque ffe4c4 black 000000 "
            + "blanchedalmond ffebcd blue 0000ff blueviolet 8a2be2 brown a52a2a burlywood deb887 cadetblue 5f9ea0 chartreuse 7fff00 "
            + "chocolate d2691e coral ff7f50 cornflowerblue 6495ed cornsilk fff8dc crimson dc143c cyan 00ffff darkblue 00008b "
            + "darkcyan 008b8b darkgoldenrod b8860b darkgray a9a9a9 darkgreen 006400 darkgrey a9a9a9 darkkhaki bdb76b "
            + "darkmagenta 8b008b darkolivegreen 556b2f darkorange ff8c00 darkorchid 9932cc darkred 8b0000 darksalmon e9967a "
            + "darkseagreen 8fbc8f darkslateblue 483d8b darkslategray 2f4f4f darkslategrey 2f4f4f darkturquoise 00ced1 "
            + "darkviolet 9400d3 deeppink ff1493 deepskyblue 00bfff dimgray 696969 dimgrey 696969 dodgerblue 1e90ff firebrick b22222 "
            + "floralwhite fffaf0 forestgreen 228b22 fuchsia ff00ff gainsboro dcdcdc ghostwhite f8f8ff gold ffd700 goldenrod daa520 "
            + "gray 808080 green 008000 greenyellow adff2f grey 808080 honeydew f0fff0 hotpink ff69b4 indianred cd5c5c indigo 4b0082 "
            + "ivory fffff0 khaki f0e68c lavender e6e6fa lavenderblush fff0f5 lawngreen 7cfc00 lemonchiffon fffacd lightblue add8e6 "
            + "lightcoral f08080 lightcyan e0ffff lightgoldenrodyellow fafad2 lightgray d3d3d3 lightgreen 90ee90 lightgrey d3d3d3 "
            + "lightpink ffb6c1 lightsalmon ffa07a lightseagreen 20b2aa lightskyblue 87cefa lightslategray 778899 lightslategrey 778899 "
            + "lightsteelblue b0c4de lightyellow ffffe0 lime 00ff00 limegreen 32cd32 linen faf0e6 magenta ff00ff maroon 800000 "
            + "mediumaquamarine 66cdaa mediumblue 0000cd mediumorchid ba55d3 mediumpurple 9370db mediumseagreen 3cb371 "
            + "mediumslateblue 7b68ee mediumspringgreen 00fa9a mediumturquoise 48d1cc mediumvioletred c71585 midnightblue 191970 "
            + "mintcream f5fffa mistyrose ffe4e1 moccasin ffe4b5 navajowhite ffdead navy 000080 oldlace fdf5e6 olive 808000 "
            + "olivedrab 6b8e23 orange ffa500 orangered ff4500 orchid da70d6 palegoldenrod eee8aa palegreen 98fb98 paleturquoise afeeee "
            + "palevioletred db7093 papayawhip ffefd5 peachpuff ffdab9 peru cd853f pink ffc0cb plum dda0dd powderblue b0e0e6 "
            + "purple 800080 rebeccapurple 663399 red ff0000 rosybrown bc8f8f royalblue 4169e1 saddlebrown 8b4513 salmon fa8072 "
            + "sandybrown f4a460 seagreen 2e8b57 seashell fff5ee sienna a0522d silver c0c0c0 skyblue 87ceeb slateblue 6a5acd "
            + "slategray 708090 slategrey 708090 snow fffafa springgreen 00ff7f steelblue 4682b4 tan d2b48c teal 008080 thistle d8bfd8 "
            + "tomato ff6347 turquoise 40e0d0 violet ee82ee wheat f5deb3 white ffffff whitesmoke f5f5f5 yellow ffff00 "
            + "yellowgreen 9acd32").split(" ");
        for (int i = 0; i < w.length; i += 2) {
            NAMES.put(w[i], new Color(Integer.parseInt(w[i + 1], 16)));
        }
    }

    // ---------------------------------------------------------------- style rules

    /** "rect", ".class" or "#id" > each property's place among the rules and value */
    private final Map<String, Map<String, Rule>> rules = new HashMap<String, Map<String, Rule>>();
    private int count;

    private static final class Rule {

        int place;
        String value;
    }

    /** Take in a style element's rules: tags, classes and ids, one or a list. Anything cleverer is passed over */
    void add(String css) {
        StringBuilder b = new StringBuilder();
        int i = 0;
        while (i < css.length()) {   // without comments
            int c = css.indexOf("/*", i), end = c < 0 ? -1 : css.indexOf("*/", c + 2);
            b.append(css, i, c < 0 ? css.length() : c);
            i = c < 0 || end < 0 ? css.length() : end + 2;
        }
        css = b.toString().replace("<!--", "").replace("-->", "");
        i = 0;
        while (true) {
            int open = css.indexOf('{', i);
            if (open < 0) {
                return;
            }
            String heads = css.substring(i, open);
            int semi = heads.lastIndexOf(';');   // after an @import
            heads = heads.substring(semi + 1).trim();
            int close = css.indexOf('}', open);
            if (close < 0) {
                close = css.length();
            }
            if (heads.startsWith("@")) {   // @media, @font-face: over all of it
                int deep = 1, k = open + 1;
                while (k < css.length() && deep > 0) {
                    char c = css.charAt(k++);
                    deep += c == '{' ? 1 : c == '}' ? -1 : 0;
                }
                i = k;
                continue;
            }
            Map<String, String> set = new HashMap<String, String>();
            declarations(css.substring(open + 1, close), set);
            count++;
            for (String h : heads.split(",")) {
                h = h.trim();
                if (!h.matches("[.#]?[A-Za-z_][\\w-]*")) {
                    continue;
                }
                Map<String, Rule> r = rules.get(h);
                if (r == null) {
                    rules.put(h, r = new HashMap<String, Rule>());
                }
                for (Map.Entry<String, String> e : set.entrySet()) {
                    Rule q = new Rule();
                    q.place = count;
                    q.value = e.getValue();
                    r.put(e.getKey(), q);
                }
            }
            i = Math.min(css.length(), close + 1);
        }
    }

    private static void declarations(String s, Map<String, String> into) {
        for (String d : s.split(";")) {
            int c = d.indexOf(':');
            if (c > 0) {
                String v = d.substring(c + 1).trim();
                int bang = v.indexOf('!');
                into.put(d.substring(0, c).trim().toLowerCase(Locale.ROOT), bang < 0 ? v : v.substring(0, bang).trim());
            }
        }
    }

    /** What an element looks like, from its own attributes and style, the rules, and the group it is in */
    Map<String, String> of(Element e, String tag, Map<String, String> group) {
        Map<String, String> own = new HashMap<String, String>();
        for (String[] l : new String[][]{INHERITED, OWN}) {
            for (String k : l) {
                String v = e.getAttribute(k).trim();
                if (v.length() > 0) {
                    own.put(k, v);
                }
            }
        }
        if (!rules.isEmpty()) {
            rule(tag, own);
            Map<String, Rule> last = new HashMap<String, Rule>();
            for (String c : e.getAttribute("class").trim().split("\\s+")) {
                Map<String, Rule> r = rules.get("." + c);
                if (r != null) {
                    for (Map.Entry<String, Rule> q : r.entrySet()) {
                        Rule was = last.get(q.getKey());
                        if (was == null || was.place < q.getValue().place) {
                            last.put(q.getKey(), q.getValue());
                        }
                    }
                }
            }
            for (Map.Entry<String, Rule> q : last.entrySet()) {
                own.put(q.getKey(), q.getValue().value);
            }
            rule("#" + e.getAttribute("id").trim(), own);
        }
        declarations(e.getAttribute("style"), own);
        for (String k : INHERITED) {
            String v = own.get(k);
            if (v == null || v.equals("inherit")) {
                own.remove(k);
                if (group.containsKey(k)) {
                    own.put(k, group.get(k));
                }
            }
        }
        return own;
    }

    private void rule(String key, Map<String, String> own) {
        Map<String, Rule> r = rules.get(key);
        if (r != null) {
            for (Map.Entry<String, Rule> q : r.entrySet()) {
                own.put(q.getKey(), q.getValue().value);
            }
        }
    }

    // ---------------------------------------------------------------- colours

    /** What a fill or outline is painted with */
    static final class Paint {

        /** nothing is drawn */
        boolean none;
        /** null: the file doesn't say, so it is the Layer's */
        Color colour;
        float alpha = 1;
        /** a gradient or pattern, which marks can't have */
        boolean gradient;
    }

    static Paint paint(String v, String current) {
        Paint p = new Paint();
        v = v == null ? "" : v.trim().toLowerCase(Locale.ROOT);
        if (v.equals("currentcolor")) {
            v = current == null ? "" : current.trim().toLowerCase(Locale.ROOT);
        }
        if (v.equals("none") || v.equals("transparent")) {
            p.none = true;
        } else if (v.startsWith("url")) {
            p.gradient = true;
        } else if (v.startsWith("#")) {
            hex(v.substring(1), p);
        } else if (v.startsWith("rgb") || v.startsWith("hsl")) {
            int a = v.indexOf('('), b = v.indexOf(')');
            String[] w = a < 0 || b < a ? new String[0] : v.substring(a + 1, b).replace('/', ' ').replace(',', ' ').trim().split("\\s+");
            if (w.length >= 3) {
                if (v.startsWith("rgb")) {
                    p.colour = new Color(part(w[0], 255), part(w[1], 255), part(w[2], 255));
                } else {
                    p.colour = AlcGraphNodes.hsl(AlcSvg.number(w[0], 0) / 360, part(w[1], 100), part(w[2], 100));
                }
                p.alpha = w.length > 3 ? part(w[3], 1) : 1;
            }
        } else {
            p.colour = NAMES.get(v);
        }
        return p;
    }

    /** 0..1 from a number up to all, or a percentage */
    static float part(String v, float all) {
        float f = AlcSvg.number(v, 0) / (v.endsWith("%") ? 100 : all);
        return f > 0 ? Math.min(1, f) : 0;
    }

    private static void hex(String h, Paint p) {
        if (!h.matches("[0-9a-f]{3,8}")) {
            return;
        }
        if (h.length() < 5) {
            StringBuilder b = new StringBuilder();
            for (char c : h.toCharArray()) {
                b.append(c).append(c);
            }
            h = b.toString();
        }
        if (h.length() == 6 || h.length() == 8) {
            p.colour = new Color(Integer.parseInt(h.substring(0, 6), 16));
            p.alpha = h.length() == 8 ? Integer.parseInt(h.substring(6), 16) / 255f : 1;
        }
    }
}
