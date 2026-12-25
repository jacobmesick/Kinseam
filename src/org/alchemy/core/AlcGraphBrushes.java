/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.LinkedHashMap;
import java.util.Map;

/** Kinseam: the node brushes that come with it, name > its text, and what a new one starts as */
final class AlcGraphBrushes {

    static final Map<String, String> BUILT_IN = new LinkedHashMap<String, String>();
    /** a new node brush: a line drawn as a ribbon */
    static final String START = "node pen pen 0 40\nnode ribbon1 ribbon 250 30\nnode layer1 layer 500 20\nnode brush brush 750 30\n"
            + "wire pen.o -> ribbon1.a\nwire ribbon1.o -> layer1.a\nwire layer1.o -> brush.1\n";

    static {
        add("Night Vine", "node pr src-pressure 0 0\nnode pen pen 0 115\nnode ba src-bass 0 195\nnode ki src-kick 0 400\n"
                + "node wa wave 235 130\nset wa.wavelength = 110\nnode cu curve 235 370\nset cu.shape = ease out\nset cu.lo = 0.35\nset cu.hi = 1.5\n"
                + "node ta taper 470 0\nnode gr grow 470 125\nset gr.seeds = 3\nset gr.length = 68\nset gr.branches = 1\nset gr.spread = 48\n"
                + "node p1 pin 705 -20\nset p1.name = Stem width\nset p1.pin = 1\nnode tb taper 705 125\nset tb.taper = 100\n"
                + "node p2 pin 705 400\nset p2.name = Star size\nset p2.pin = 2\n"
                + "node r1 ribbon 940 10\nset r1.width = 13\nnode r2 ribbon 940 145\nset r2.width = 4\nnode st stamps 940 280\nset st.size = 17\n"
                + "node l1 layer 1175 0\nset l1.c1 = #3f8f74\nnode l2 layer 1175 145\nnode l3 layer 1175 290\nset l3.c1 = #f7c65c\nnode out brush 1410 110\n"
                + "wire pen.o -> wa.a\nwire ba.o -> wa.wave\nwire wa.o -> ta.a\nwire ta.o -> r1.a\nwire pr.o -> p1.a\nwire p1.o -> r1.width\nwire wa.o -> gr.a\n"
                + "wire gr.o -> tb.a\nwire tb.o -> r2.a\nwire gr.t -> st.a\nwire ki.o -> cu.a\nwire cu.o -> p2.a\nwire p2.o -> st.size\nwire cu.o -> r2.width\n"
                + "wire r1.o -> l1.a\nwire r2.o -> l2.a\nwire st.o -> l3.a\nwire l1.o -> out.1\nwire l2.o -> out.2\nwire l3.o -> out.3\n");
        add("Kick Mirror", "node pen pen 0 60\nnode ki src-kick 0 180\nnode ra src-random 0 310\nnode mi mirror 235 60\nset mi.copies = 5\n"
                + "node ma math 235 230\nset ma.op = add\nnode sp along 470 150\nset sp.spacing = 16\nnode sc scatter 705 170\nset sc.scatter = 46\n"
                + "node r1 ribbon 940 20\nset r1.width = 3\nnode st stamps 940 170\nset st.shape = circle\nset st.size = 11\n"
                + "node l1 layer 1175 20\nset l1.c1 = #6fb894\nset l1.opacity = 180\nnode l2 layer 1175 170\nset l2.c1 = #e0986a\nnode out brush 1410 80\n"
                + "wire pen.o -> mi.a\nwire mi.o -> sp.a\nwire mi.o -> r1.a\nwire sp.o -> sc.a\nwire ki.o -> sc.scatter\nwire ki.o -> ma.a\nwire ra.o -> ma.b\n"
                + "wire sc.o -> st.a\nwire ma.o -> st.size\nwire r1.o -> l1.a\nwire st.o -> l2.a\nwire l1.o -> out.1\nwire l2.o -> out.2\n");
        add("Colour Play", "node pen pen 0 0\nnode pr src-pressure 0 110\nnode ki src-kick 0 250\nnode sp along 235 -130\nset sp.spacing = 26\n"
                + "node ta taper 235 -15\nset ta.taper = 60\nnode gr gradient 235 100\nset gr.c1 = #2b4fa0\nset gr.c2 = #d0508a\nset gr.c3 = #ffd257\n"
                + "node cu curve 235 285\nset cu.shape = ease out\nset cu.lo = 0.7\nset cu.hi = 1.15\nnode sc scatter 470 -140\nset sc.scatter = 70\n"
                + "node r1 ribbon 470 -20\nset r1.width = 46\nnode ad adjust 470 110\nset ad.light = 130\nnode st stamps 705 -190\nset st.shape = diamond\nset st.size = 15\n"
                + "node pa palette 705 40\nnode cp cpin 705 290\nset cp.name = Ribbon colour\nset cp.pin = 1\nnode l2 layer 940 -110\nnode l1 layer 940 60\nnode out brush 1175 -30\n"
                + "wire pen.o -> ta.a\nwire ta.o -> r1.a\nwire pr.o -> r1.width\nwire pr.o -> gr.a\nwire gr.o -> ad.a\nwire ki.o -> cu.a\nwire cu.o -> ad.light\n"
                + "wire pen.o -> sp.a\nwire sp.o -> sc.a\nwire sc.o -> st.a\nwire cu.o -> st.size\nwire r1.o -> l1.a\nwire ad.o -> cp.a\nwire cp.o -> l1.c\n"
                + "wire st.o -> l2.a\nwire pa.o -> l2.c\nwire l1.o -> out.1\nwire l2.o -> out.2\n");
        add("Pressure Drives Everything", "node pen pen 0 0\nnode pr src-pressure 0 130\nnode ta taper 250 0\nset ta.taper = 60\nnode r1 ribbon 500 0\nset r1.width = 44\n"
                + "node l1 layer 750 0\nset l1.c1 = #2f7fa8\nset l1.c2 = #ffd257\nnode out brush 1000 0\n"
                + "wire pen.o -> ta.a\nwire pr.o -> ta.taper\nwire ta.o -> r1.a\nwire pr.o -> r1.width\nwire r1.o -> l1.a\nwire pr.o -> l1.c\nwire l1.o -> out.1\n");
        add("Ladybugs", "node pen pen 0 40\n"
                + "node ki src-kick 0 200\n"
                + "node wa wave 235 0\n"
                + "set wa.wave = 18\n"
                + "set wa.wavelength = 150\n"
                + "node al along 470 90\n"
                + "set al.spacing = 58\n"
                + "node cu curve 235 180\n"
                + "set cu.shape = ease out\n"
                + "set cu.lo = 0.75\n"
                + "set cu.hi = 1.25\n"
                + "node r1 ribbon 705 0\n"
                + "set r1.width = 4\n"
                + "node s mysvg 705 140\n"
                + "svg s name = ladybug.svg\n"
                + "svg s #6b5648 255 M430-60C430-160 380-230 290-230C200-230 180-120 180 0C180 120 200 230 290 230C380 230 430 160 430 60ZM400-90C430-130 450-180 500-190L494-212C440-205 405-160 378-108ZM400 90C430 130 450 180 500 190L494 212C440 205 405 160 378 108Z\n"
                + "svg s #6b5648 255 M150-250L190-385L215-378L185-240ZM-20-300L-40-420L-14-424L15-300ZM-200-270L-290-385L-268-400L-165-285ZM150 250L190 385L215 378L185 240ZM-20 300L-40 420L-14 424L15 300ZM-200 270L-290 385L-268 400L-165 285Z\n"
                + "svg s #d8412f 255 M290 0C290 190 120 330-110 330C-340 330-500 170-500 0C-500-170-340-330-110-330C120-330 290-190 290 0Z\n"
                + "svg s #241c18 255 M290-9L-500-9L-500 9L290 9ZM150-150A58 58 0 1034-150A58 58 0 10150-150ZM150 150A58 58 0 1034 150A58 58 0 10150 150ZM-90-195A66 66 0 10-222-195A66 66 0 10-90-195ZM-90 195A66 66 0 10-222 195A66 66 0 10-90 195ZM-300-110A52 52 0 10-404-110A52 52 0 10-300-110ZM-300 110A52 52 0 10-404 110A52 52 0 10-300 110Z\n"
                + "svg s #f6efe2 255 M372-150A34 34 0 10304-150A34 34 0 10372-150ZM372 150A34 34 0 10304 150A34 34 0 10372 150Z\n"
                + "set s.size = 46\n"
                + "node l1 layer 940 0\n"
                + "set l1.c1 = #5f9a5a\n"
                + "node l2 layer 940 160\n"
                + "node out brush 1175 40\n"
                + "wire pen.o -> wa.a\n"
                + "wire wa.o -> r1.a\n"
                + "wire wa.o -> al.a\n"
                + "wire al.o -> s.a\n"
                + "wire ki.o -> cu.a\n"
                + "wire cu.o -> s.size\n"
                + "wire r1.o -> l1.a\n"
                + "wire s.o -> l2.a\n"
                + "wire l1.o -> out.1\n"
                + "wire l2.o -> out.2\n");
        add("Stained Glass", "node pr src-pressure 0 0\nnode pen pen 0 115\nnode sm smooth 235 100\nset sm.smooth = 60\nnode p1 pin 235 -60\nset p1.name = Band\nset p1.pin = 1\n"
                + "node ce cells 470 60\nset ce.band = 150\nset ce.size = 38\nset ce.seam = 5\nset ce.vary = 30\nset ce.burst = 25\nset ce.sparkle = 45\n"
                + "set ce.swell = 12\nnode ra ramp 470 420\nset ra.by = by chance\nset ra.colours = 6\nset ra.c1 = #c8402f\nset ra.c2 = #f2b63c\nset ra.c3 = #2f7f8f\n"
                + "set ra.c4 = #274b8a\nset ra.c5 = #7fae5a\nset ra.c6 = #f1e3c0\nnode ri ribbon 470 -90\nset ri.width = 3\nnode l1 layer 705 -90\nset l1.c1 = #f1e3c0\n"
                + "set l1.opacity = 120\nnode l2 layer 705 95\nnode out brush 940 0\nwire pr.o -> p1.a\nwire p1.o -> ce.band\nwire pen.o -> sm.a\nwire sm.o -> ce.a\n"
                + "wire sm.o -> ri.a\nwire ri.o -> l1.a\nwire ce.o -> l2.a\nwire ra.o -> l2.c\nwire l1.o -> out.1\nwire l2.o -> out.2\n");
        add("Contour Map", "node pen pen 0 100\nset pen.fill = close the loop\nnode ba src-bass 0 280\nnode sm smooth 235 100\nset sm.smooth = 50\nnode sh shape 470 -90\n"
                + "node co contours 470 95\nset co.field = rings\nset co.fills = inside\nset co.spacing = 11\nset co.rough = 45\nset co.width = 1.6\nset co.index = 5\n"
                + "set co.by = inward\nset co.push = 25\nnode ra ramp 470 470\nset ra.by = inward\nset ra.colours = 4\nset ra.c1 = #3f7f6a\nset ra.c2 = #a9b765\n"
                + "set ra.c3 = #e2b45c\nset ra.c4 = #f5ead0\nnode l1 layer 705 -90\nset l1.c1 = #1f4a48\nset l1.opacity = 110\nnode l2 layer 705 95\nnode out brush 940 0\n"
                + "wire pen.o -> sm.a\nwire sm.o -> sh.a\nwire sm.o -> co.a\nwire ba.o -> co.push\nwire sh.o -> l1.a\nwire co.o -> l2.a\nwire ra.o -> l2.c\n"
                + "wire l1.o -> out.1\nwire l2.o -> out.2\n");
        add("Fireflies", "node pen pen 0 100\nnode pr src-pressure 0 0\nnode wa wave 235 60\nset wa.wave = 10\nset wa.wavelength = 190\nnode ta taper 470 -40\nset ta.taper = 90\n"
                + "node ri ribbon 705 -40\nset ri.width = 6\nnode fl particles 470 90\nset fl.on = steady\nset fl.particle = dots\nset fl.aim = any\nset fl.rate = 26\n"
                + "set fl.speed = 45\nset fl.gravity = -12\nset fl.swirl = 60\nset fl.lifetime = 2600\nset fl.size = 6\nset fl.sizevar = 60\nset fl.twinkle = 70\n"
                + "set fl.by = age\nnode sp particles 470 575\nset sp.on = kick\nset sp.particle = sparks\nset sp.aim = out\nset sp.amount = 14\nset sp.speed = 260\n"
                + "set sp.drag = 60\nset sp.lifetime = 700\nset sp.size = 4\nnode gr ramp 705 420\nset gr.colours = 3\nset gr.c1 = #f8f3b0\nset gr.c2 = #c9e265\n"
                + "set gr.c3 = #3f8f74\nnode l1 layer 940 -40\nset l1.c1 = #2f6b5a\nnode l2 layer 940 145\nnode l3 layer 940 330\nset l3.c1 = #ffb84a\n"
                + "node out brush 1175 60\nwire pen.o -> wa.a\nwire wa.o -> ta.a\nwire ta.o -> ri.a\nwire pr.o -> ri.width\nwire wa.o -> fl.a\nwire wa.o -> sp.a\n"
                + "wire ri.o -> l1.a\nwire fl.o -> l2.a\nwire gr.o -> l2.c\nwire sp.o -> l3.a\nwire l1.o -> out.1\nwire l2.o -> out.2\nwire l3.o -> out.3\n");
        add("Rose Window", "node pr src-pressure 0 0\nnode pen pen 0 115\nnode ki src-kick 0 260\nnode sm smooth 235 115\nset sm.smooth = 50\nnode ta taper 470 0\n"
                + "set ta.taper = 80\nnode al along 470 130\nset al.spacing = 42\nnode cu curve 235 260\nset cu.shape = ease out\nset cu.lo = 0.6\nset cu.hi = 1.3\n"
                + "node ri ribbon 705 0\nset ri.width = 16\nnode st stamps 705 130\nset st.shape = diamond\nset st.size = 16\nnode r1 repeat 940 0\nset r1.kind = kaleido\n"
                + "set r1.copies = 7\nnode r2 repeat 940 170\nset r2.kind = kaleido\nset r2.copies = 7\nnode gr gradient 940 340\nset gr.c1 = #7a2f6b\n"
                + "set gr.c2 = #d9565a\nset gr.c3 = #f5c469\nnode l1 layer 1175 0\nnode l2 layer 1175 185\nset l2.c1 = #f8ecd0\nnode out brush 1410 60\n"
                + "wire pen.o -> sm.a\nwire sm.o -> ta.a\nwire sm.o -> al.a\nwire ta.o -> ri.a\nwire pr.o -> ri.width\nwire al.o -> st.a\nwire ki.o -> cu.a\n"
                + "wire cu.o -> st.size\nwire ri.o -> r1.a\nwire st.o -> r2.a\nwire r1.o -> l1.a\nwire gr.o -> l1.c\nwire r2.o -> l2.a\nwire l1.o -> out.1\n"
                + "wire l2.o -> out.2\n");
        add("Meadow", "node pr src-pressure 0 0\nnode pen pen 0 115\nnode ki src-kick 0 560\nnode wa wave 260 0\nset wa.wave = 14\nset wa.wavelength = 220\n"
                + "node ta taper 480 0\nset ta.taper = 75\nnode ri ribbon 700 0\nset ri.width = 9\nnode gr grow 260 260\nnode cu curve 260 560\nset cu.shape = ease out\n"
                + "set cu.lo = 0.6\nset cu.hi = 1.2\nset gr.seeds = 4\nset gr.length = 90\nset gr.branches = 0\nset gr.spread = 60\nnode tb taper 480 420\n"
                + "set tb.taper = 100\nnode rb ribbon 700 420\nset rb.width = 5\nnode s1 stamps 480 260\nset s1.shape = star\nset s1.size = 26\nnode pa palette 700 740\n"
                + "set pa.c1 = #e8674f\nset pa.c2 = #f6c04d\nset pa.c3 = #f2e6d0\nset pa.c4 = #d873a0\nset pa.c5 = #8fb8e8\nnode l1 layer 940 0\nset l1.c1 = #4d8a5b\n"
                + "node l2 layer 940 220\nset l2.c1 = #7fb06a\nnode l3 layer 940 600\nnode out brush 1175 120\nwire pen.o -> wa.a\nwire wa.o -> ta.a\nwire ta.o -> ri.a\n"
                + "wire pr.o -> ri.width\nwire pen.o -> gr.a\nwire gr.o -> tb.a\nwire tb.o -> rb.a\nwire gr.t -> s1.a\nwire ki.o -> cu.a\nwire cu.o -> s1.size\n"
                + "wire ri.o -> l1.a\nwire rb.o -> l2.a\nwire s1.o -> l3.a\nwire pa.o -> l3.c\nwire l1.o -> out.1\nwire l2.o -> out.2\nwire l3.o -> out.3\n"
                + "group g1 = Stem\ngroup g1.nodes = wa ta ri\ngroup g1.front = >ri.o wa.a ri.width wa.wave\ngroup g2 = Flowers\ngroup g2.nodes = cu gr s1 tb rb\n"
                + "group g2.front = >rb.o >s1.o gr.a cu.a s1.size gr.seeds gr.length s1.shape\n");
    }

    private AlcGraphBrushes() {
    }

    private static void add(String name, String text) {
        BUILT_IN.put(name, "nodebrush = 1\nname = " + name + "\n" + text);
    }
}
