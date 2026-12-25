package org.alchemy.core;

import java.awt.Color;
import java.awt.geom.Rectangle2D;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileWriter;

/** Reading an SVG's shapes with their colours and outlines, and saying what can't be used */
public class SvgCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        fails += ok ? 0 : 1;
    }

    static AlcSvg.Doc read(String text) throws Exception {
        byte[] b = text.getBytes("UTF-8");
        return AlcSvg.doc(new ByteArrayInputStream(b), b.length);
    }

    static AlcSvg.Doc in(String body) throws Exception {
        return read("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 200 100\">" + body + "</svg>");
    }

    static String refused(String text) {
        try {
            read(text);
            return "read";
        } catch (AlcSvg.Refused ex) {
            return ex.getMessage();
        } catch (Throwable ex) {
            return ex.toString();
        }
    }

    static final String BOX = "<rect width='10' height='10' ";

    /** one box's colour and alpha, "layer" for none of its own, "" for no shape */
    static String colour(String body) throws Exception {
        AlcSvg.Doc d;
        try {
            d = in(body);
        } catch (AlcSvg.Refused ex) {
            return ex.getMessage().startsWith("There are no shapes") ? "" : ex.getMessage();
        }
        AlcSvg.Item i = d.items.get(0);
        return (i.colour == null ? "layer" : AlcGraph.hex(i.colour)) + " " + i.alpha;
    }

    static boolean same(String a, String b) {
        Rectangle2D x = AlcSvg.parsePath(a).getBounds2D(), y = AlcSvg.parsePath(b).getBounds2D();
        return y.getWidth() > 0 && Math.abs(x.getX() - y.getX()) < 0.001 && Math.abs(x.getY() - y.getY()) < 0.001
                && Math.abs(x.getWidth() - y.getWidth()) < 0.001 && Math.abs(x.getHeight() - y.getHeight()) < 0.001;
    }

    static boolean near(Rectangle2D r, double x, double y, double w, double h) {
        return Math.abs(r.getX() - x) < 0.05 && Math.abs(r.getY() - y) < 0.05 && Math.abs(r.getWidth() - w) < 0.05 && Math.abs(r.getHeight() - h) < 0.05;
    }

    static String many(String s, int n) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) {
            b.append(s);
        }
        return b.toString();
    }

    public static void main(String[] args) {
        try {
            run();
        } catch (Throwable ex) {
            ex.printStackTrace(System.out);
            fails++;
        }
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }

    static void run() throws Exception {
        // arcs
        need(near(AlcSvg.parsePath("M0 0a5 5 0 0110 0").getBounds2D(), 0, -5, 10, 5), "an arc whose flags are run together");
        need(same("M0 0a5 5 0 01.5.5", "M0 0a5 5 0 0 1 .5 .5"), "and run into its end point");
        need(same("M0 0a5 5 0 0110 0 5 5 0 0110 0L30 30", "M0 0a5 5 0 0 1 10 0a5 5 0 0 1 10 0L30 30"), "two arcs after one letter");
        need(same("M0 0A5,5 0 1,0 10,0", "M0 0a5 5 0 1 0 10 0"), "flags with commas, as before");

        // colours
        need(colour(BOX + "fill='#f00'/>").equals("#ff0000 255"), "#f00");
        need(colour(BOX + "fill='#ff0000'/>").equals("#ff0000 255"), "#ff0000");
        need(colour(BOX + "fill='#ff000080'/>").equals("#ff0000 128"), "#ff000080 is half there");
        need(colour(BOX + "fill='rgb(255,0,0)'/>").equals("#ff0000 255"), "rgb()");
        need(colour(BOX + "fill='rgb(100%,0%,0%)'/>").equals("#ff0000 255"), "rgb() in percent");
        need(colour(BOX + "fill='rgba(255, 0, 0, .5)'/>").equals("#ff0000 128"), "rgba()");
        need(colour(BOX + "fill='hsl(120, 100%, 50%)'/>").equals("#00ff00 255"), "hsl()");
        need(colour(BOX + "fill='Red'/>").equals("#ff0000 255") && colour(BOX + "fill='cornflowerblue'/>").equals("#6495ed 255"), "colours by name");
        need(colour(BOX + "fill='black'/>").equals("#000000 255"), "black stays black");
        need(colour(BOX + "fill='none'/>").isEmpty() && colour(BOX + "fill='transparent'/>").isEmpty(), "none and transparent draw nothing");
        need(colour(BOX + "/>").equals("layer 255") && colour(BOX + "fill='currentColor'/>").equals("layer 255"), "no colour, and currentColor: the Layer's");
        need(colour("<g color='#00f'>" + BOX + "fill='currentColor'/></g>").equals("#0000ff 255"), "currentColor where the file says which");
        need(colour(BOX + "fill='url(#g)'/>").equals("layer 255") && in(BOX + "fill='url(#g)'/>").left.contains("gradients")
                && in(BOX + "/>").left.isEmpty(), "a gradient takes the Layer's colour, and is named");

        // styles
        String css = "<style>/* made by hand */ .a, .z { fill : #f00 } rect{fill:#0f0;} #k{fill:#00f !important} @media print{.a{fill:#123456}}</style>";
        need(colour(css + BOX + "/>").equals("#00ff00 255"), "a rule for a tag");
        need(colour(css + BOX + "class='x a' fill='#123'/>").equals("#ff0000 255"), "a class beats a tag's rule and an attribute");
        need(colour(css + BOX + "class='a' id='k'/>").equals("#0000ff 255"), "an id beats a class");
        need(colour(css + BOX + "class='a' id='k' style='fill:#abcdef'/>").equals("#abcdef 255"), "style on the shape beats them all");
        need(colour("<style>.b{fill:#111111}.a{fill:#222222}</style>" + BOX + "class='a b'/>").equals("#222222 255"), "of two classes, the later rule");
        need(colour("<g fill='#ff0000'><g>" + BOX + "/></g></g>").equals("#ff0000 255"), "a shape takes its group's colour");
        need(colour("<g fill='#ff0000'>" + BOX + "fill='inherit'/></g>").equals("#ff0000 255"), "inherit");
        need(colour("<g opacity='.5'>" + BOX + "fill='#f00' fill-opacity='.5'/></g>").equals("#ff0000 64"), "opacities multiply");
        need(colour(BOX + "opacity='0'/>").isEmpty(), "opacity 0 draws nothing");

        // outlines
        AlcSvg.Doc d = in("<g transform='scale(3)'><line x1='0' y1='10' x2='20' y2='10' stroke='#f00' stroke-width='2'/></g>");
        need(d.items.size() == 1 && near(d.items.get(0).path.getBounds2D(), 0, 27, 60, 6), "an outline grows with its group: 2 wide, 3 times the size, is 6");
        d = in("<rect width='10' height='10' fill='#0f0' stroke='#f00'/>");
        need(d.items.size() == 2 && Color.GREEN.equals(d.items.get(0).colour) && Color.RED.equals(d.items.get(1).colour)
                && near(d.items.get(1).path.getBounds2D(), -0.5, -0.5, 11, 11), "a filled and outlined shape is two, the outline in front, 1 wide if it doesn't say");
        need(in(BOX + "stroke='none'/>").items.size() == 1 && in(BOX + "stroke='#f00' stroke-width='0'/>").items.size() == 1, "no outline, and one 0 wide");
        d = in("<path d='M0 0L10 0' stroke='#f00' stroke-width='4' stroke-linecap='round'/>");
        need(d.items.size() == 1 && near(d.items.get(0).path.getBounds2D(), -2, -2, 14, 4), "round ends; a line has no inside to fill");
        d = in("<circle cx='.5' cy='.5' r='.4' fill='none' stroke='#f00' stroke-width='.1'/>");
        need(near(d.items.get(0).path.getBounds2D(), .05, .05, .9, .9) && !d.items.get(0).path.contains(.5, .5) && d.items.get(0).path.contains(.5, .11)
                && !d.items.get(0).path.contains(.5, .17), "a tiny drawing's outline is as exact as a big one's");

        // what is left out
        need(in(BOX + "display='none'/><g style='display:none'>" + BOX + "/></g>" + BOX + "visibility='hidden'/>" + BOX + "fill='#fff'/>").items.size() == 1
                && in(BOX + "visibility='hidden'/>" + BOX + "/>").left.isEmpty(), "hidden shapes are left out without a word");
        d = in("<text>hi</text><image href='a.png'/><use href='#a'/>" + BOX + "clip-path='url(#c)'/><defs>" + BOX + "/></defs>");
        need(in(BOX + "stroke='red' stroke-dasharray='4 2'/>").left.toString().equals("[dashes]") && in(BOX + "stroke-dasharray='4 2'/>").left.isEmpty()
                && in(BOX + "stroke='red' stroke-dasharray='none' filter='none'/>").left.isEmpty() && in(BOX + "style='filter:url(#f)'/>").left.toString().equals("[filters]"), "dashes and filters are named too");
        need(d.items.size() == 1 && d.left.toString().equals("[text, pictures, linked shapes, clipping]"), "what is left out is named " + d.left);
        d = in("<rect width='100%' height='50%' fill='#f00'/>");
        need(near(d.items.get(0).path.getBounds2D(), 0, 0, 200, 50), "sizes in percent");
        d = read("<?xml version=\"1.0\" encoding=\"utf-8\"?><!DOCTYPE svg PUBLIC \"-//W3C//DTD SVG 1.1//EN\" \"http://www.w3.org/Graphics/SVG/1.1/DTD/svg11.dtd\" [\n"
                + "<!ENTITY ns_svg \"http://www.w3.org/2000/svg\">]>\n<svg version=\"1.1\" xmlns=\"&ns_svg;\" x=\"0px\" y=\"0px\" viewBox=\"0 0 50 50\">\n"
                + "<style type=\"text/css\">\n\t.st0{fill:#E30613;}\n\t.st1{fill:none;stroke:#1D1D1B;stroke-width:2;stroke-miterlimit:10;}\n</style>\n"
                + "<g id=\"Layer_1\"><path class=\"st0\" d=\"M10,10h20v20H10V10z\"/><circle class=\"st1\" cx=\"20\" cy=\"20\" r=\"5\"/></g></svg>");
        need(d.items.size() == 2 && AlcGraph.hex(d.items.get(0).colour).equals("#e30613") && AlcGraph.hex(d.items.get(1).colour).equals("#1d1d1b")
                && near(d.items.get(1).path.getBounds2D(), 14, 14, 12, 12), "a file as Illustrator saves it");
        d = in("<path d='M0 0L1e39 5 3 3z'/>" + BOX + "transform='scale(NaN)'/><path d='M0 0L5 L 5'/>" + BOX + "/>");
        need(d.items.size() >= 1 && d.items.size() <= 2, "shapes with nonsense numbers are skipped, the rest is read");

        // refused
        String no = "This isn't an SVG file.";
        need(refused("hello").equals(no) && refused("").equals(no) && refused("<html/>").equals(no), "not an SVG");
        need(refused("<svg>" + many(" ", 2100000) + "</svg>").equals("This file is over 2 MB."), "over 2 MB");
        need(refused("<svg>" + many(BOX + "/>", 601) + "</svg>").equals("This drawing has more than 600 shapes.")
                && refused("<svg>" + many(BOX + "/>", 600) + "</svg>").equals("read"), "over 600 shapes");
        need(refused("<svg><path d='M0 0" + many("L1 1 5 3", 10100) + "'/></svg>").equals("This drawing has more than 20,000 points."), "over 20,000 commands");
        need(refused("<svg/>").equals("There are no shapes in this file."), "nothing in it");
        need(refused("<svg><text>a</text><image/></svg>").equals("There are no shapes in this file. Kinseam can't use its text and pictures."), "nothing it can use");

        // hostile
        long t = System.nanoTime();
        StringBuilder e = new StringBuilder("<!DOCTYPE svg [<!ENTITY a0 \"lol\">");
        for (int i = 1; i < 10; i++) {
            e.append("<!ENTITY a").append(i).append(" \"").append(many("&a" + (i - 1) + ";", 10)).append("\">");
        }
        String r = refused(e + "]><svg><text>&a9;</text>" + BOX + "/></svg>");
        need(r.equals(no) || r.equals("read"), "nested entities: " + r);
        r = refused("<svg>" + many("<g>", 5000) + BOX + "/>" + many("</g>", 5000) + "</svg>");
        need(r.equals("read") || r.equals(no), "5,000 groups in each other: " + r);
        File secret = File.createTempFile("secret", ".txt");
        FileWriter w = new FileWriter(secret);
        w.write("M0 0L77 0L77 77Z");
        w.close();
        r = refused("<!DOCTYPE svg [<!ENTITY x SYSTEM \"" + secret.toURI() + "\">]><svg><g>&x;</g><style>&x;</style>" + BOX + "/></svg>");
        need(!r.contains("77"), "an outside entity isn't fetched: " + r);
        secret.delete();
        refused("<svg><g transform='" + many("a", 1900000) + "'>" + BOX + "/></g></svg>");
        refused("<svg><style>" + many("a", 1900000) + "</style>" + BOX + "/></svg>");
        refused("<svg><path d='" + many("-", 1900000) + "'/></svg>");
        long ms = (System.nanoTime() - t) / 1000000;
        need(ms < 6000, "all six within 2 s each: " + ms + " ms");
    }
}
