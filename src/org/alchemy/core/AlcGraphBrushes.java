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
        add("Night Vine", "node pr src-pressure 560 240\nnode pen pen 0 240\nnode ba src-bass 0 340\nnode ki src-kick 280 620\n"
                + "node wa wave 280 240\nset wa.wavelength = 110\nnode cu curve 560 620\nset cu.shape = ease out\nset cu.lo = 0.35\nset cu.hi = 1.5\n"
                + "node ta taper 840 -20\nnode gr grow 560 320\nset gr.seeds = 3\nset gr.length = 68\nset gr.branches = 1\nset gr.spread = 48\n"
                + "node p1 pin 840 140\nset p1.name = Stem width\nset p1.pin = 1\nnode tb taper 840 260\nset tb.taper = 100\n"
                + "node p2 pin 840 620\nset p2.name = Star size\nset p2.pin = 2\n"
                + "node r1 ribbon 1120 80\nset r1.width = 13\nnode r2 ribbon 1120 280\nset r2.width = 4\nnode st stamps 1120 400\nset st.size = 17\n"
                + "node l1 layer 1400 80\nset l1.c1 = #3f8f74\nnode l2 layer 1400 240\nnode l3 layer 1400 400\nset l3.c1 = #f7c65c\nnode out brush 1680 160\n"
                + "wire pen.o -> wa.a\nwire ba.o -> wa.wave\nwire wa.o -> ta.a\nwire ta.o -> r1.a\nwire pr.o -> p1.a\nwire p1.o -> r1.width\nwire wa.o -> gr.a\n"
                + "wire gr.o -> tb.a\nwire tb.o -> r2.a\nwire gr.t -> st.a\nwire ki.o -> cu.a\nwire cu.o -> p2.a\nwire p2.o -> st.size\nwire cu.o -> r2.width\n"
                + "wire r1.o -> l1.a\nwire r2.o -> l2.a\nwire st.o -> l3.a\nwire l1.o -> out.1\nwire l2.o -> out.2\nwire l3.o -> out.3\n");
        add("Kick Mirror", "node pen pen 0 20\nnode ki src-kick 560 140\nnode ra src-random 560 240\nnode mi mirror 280 20\nset mi.copies = 5\n"
                + "node ma math 840 180\nset ma.op = add\nnode sp along 560 40\nset sp.spacing = 16\nnode sc scatter 840 60\nset sc.scatter = 46\n"
                + "node r1 ribbon 1120 20\nset r1.width = 3\nnode st stamps 1120 120\nset st.shape = circle\nset st.size = 11\n"
                + "node l1 layer 1400 20\nset l1.c1 = #6fb894\nset l1.opacity = 180\nnode l2 layer 1400 180\nset l2.c1 = #e0986a\nnode out brush 1680 20\n"
                + "wire pen.o -> mi.a\nwire mi.o -> sp.a\nwire mi.o -> r1.a\nwire sp.o -> sc.a\nwire ki.o -> sc.scatter\nwire ki.o -> ma.a\nwire ra.o -> ma.b\n"
                + "wire sc.o -> st.a\nwire ma.o -> st.size\nwire r1.o -> l1.a\nwire st.o -> l2.a\nwire l1.o -> out.1\nwire l2.o -> out.2\n");
        add("Colour Play", "node pen pen 0 80\nnode pr src-pressure 0 0\nnode ki src-kick 0 260\nnode sp along 280 400\nset sp.spacing = 26\n"
                + "node ta taper 560 -180\nset ta.taper = 60\nnode gr gradient 280 80\nset gr.c1 = #2b4fa0\nset gr.c2 = #d0508a\nset gr.c3 = #ffd257\n"
                + "node cu curve 280 260\nset cu.shape = ease out\nset cu.lo = 0.7\nset cu.hi = 1.15\nnode sc scatter 560 320\nset sc.scatter = 70\n"
                + "node r1 ribbon 840 -20\nset r1.width = 46\nnode ad adjust 560 120\nset ad.light = 130\nnode st stamps 840 180\nset st.shape = diamond\nset st.size = 15\n"
                + "node pa palette 840 340\nnode cp cpin 840 120\nset cp.name = Ribbon colour\nset cp.pin = 1\nnode l2 layer 1120 180\nnode l1 layer 1120 20\nnode out brush 1400 40\n"
                + "wire pen.o -> ta.a\nwire ta.o -> r1.a\nwire pr.o -> r1.width\nwire pr.o -> gr.a\nwire gr.o -> ad.a\nwire ki.o -> cu.a\nwire cu.o -> ad.light\n"
                + "wire pen.o -> sp.a\nwire sp.o -> sc.a\nwire sc.o -> st.a\nwire cu.o -> st.size\nwire r1.o -> l1.a\nwire ad.o -> cp.a\nwire cp.o -> l1.c\n"
                + "wire st.o -> l2.a\nwire pa.o -> l2.c\nwire l1.o -> out.1\nwire l2.o -> out.2\n");
        add("Pressure Drives Everything", "node pen pen 0 80\nnode pr src-pressure 0 180\nnode ta taper 280 80\nset ta.taper = 60\nnode r1 ribbon 560 140\nset r1.width = 44\n"
                + "node l1 layer 840 40\nset l1.c1 = #2f7fa8\nset l1.c2 = #ffd257\nnode out brush 1120 0\n"
                + "wire pen.o -> ta.a\nwire pr.o -> ta.taper\nwire ta.o -> r1.a\nwire pr.o -> r1.width\nwire r1.o -> l1.a\nwire pr.o -> l1.c\nwire l1.o -> out.1\n");
        add("Ladybugs", "node pen pen 0 20\n"
                + "node ki src-kick 280 160\n"
                + "node wa wave 280 20\n"
                + "set wa.wave = 18\n"
                + "set wa.wavelength = 150\n"
                + "node al along 560 60\n"
                + "set al.spacing = 58\n"
                + "node cu curve 560 160\n"
                + "set cu.shape = ease out\n"
                + "set cu.lo = 0.75\n"
                + "set cu.hi = 1.25\n"
                + "node r1 ribbon 840 0\n"
                + "set r1.width = 4\n"
                + "node s mysvg 840 100\n"
                + "svg s name = ladybug.svg\n"
                + "svg s #6b5648 255 M430-60C430-160 380-230 290-230C200-230 180-120 180 0C180 120 200 230 290 230C380 230 430 160 430 60ZM400-90C430-130 450-180 500-190L494-212C440-205 405-160 378-108ZM400 90C430 130 450 180 500 190L494 212C440 205 405 160 378 108Z\n"
                + "svg s #6b5648 255 M150-250L190-385L215-378L185-240ZM-20-300L-40-420L-14-424L15-300ZM-200-270L-290-385L-268-400L-165-285ZM150 250L190 385L215 378L185 240ZM-20 300L-40 420L-14 424L15 300ZM-200 270L-290 385L-268 400L-165 285Z\n"
                + "svg s #d8412f 255 M290 0C290 190 120 330-110 330C-340 330-500 170-500 0C-500-170-340-330-110-330C120-330 290-190 290 0Z\n"
                + "svg s #241c18 255 M290-9L-500-9L-500 9L290 9ZM150-150A58 58 0 1034-150A58 58 0 10150-150ZM150 150A58 58 0 1034 150A58 58 0 10150 150ZM-90-195A66 66 0 10-222-195A66 66 0 10-90-195ZM-90 195A66 66 0 10-222 195A66 66 0 10-90 195ZM-300-110A52 52 0 10-404-110A52 52 0 10-300-110ZM-300 110A52 52 0 10-404 110A52 52 0 10-300 110Z\n"
                + "svg s #f6efe2 255 M372-150A34 34 0 10304-150A34 34 0 10372-150ZM372 150A34 34 0 10304 150A34 34 0 10372 150Z\n"
                + "set s.size = 46\n"
                + "node l1 layer 1120 0\n"
                + "set l1.c1 = #5f9a5a\n"
                + "node l2 layer 1120 160\n"
                + "node out brush 1400 0\n"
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
        add("Stained Glass", "node pr src-pressure 0 100\nnode pen pen 0 0\nnode sm smooth 280 0\nset sm.smooth = 60\nnode p1 pin 280 100\nset p1.name = Band\nset p1.pin = 1\n"
                + "node ce cells 560 20\nset ce.band = 150\nset ce.size = 38\nset ce.seam = 5\nset ce.vary = 30\nset ce.burst = 25\nset ce.sparkle = 45\n"
                + "set ce.swell = 12\nnode ra ramp 560 240\nset ra.by = by chance\nset ra.colours = 6\nset ra.c1 = #c8402f\nset ra.c2 = #f2b63c\nset ra.c3 = #2f7f8f\n"
                + "set ra.c4 = #274b8a\nset ra.c5 = #7fae5a\nset ra.c6 = #f1e3c0\nnode ri ribbon 560 -80\nset ri.width = 3\nnode l1 layer 840 -80\nset l1.c1 = #f1e3c0\n"
                + "set l1.opacity = 120\nnode l2 layer 840 80\nnode out brush 1120 -60\nwire pr.o -> p1.a\nwire p1.o -> ce.band\nwire pen.o -> sm.a\nwire sm.o -> ce.a\n"
                + "wire sm.o -> ri.a\nwire ri.o -> l1.a\nwire ce.o -> l2.a\nwire ra.o -> l2.c\nwire l1.o -> out.1\nwire l2.o -> out.2\n");
        add("Contour Map", "node pen pen 0 -60\nset pen.fill = close the loop\nnode ba src-bass 280 300\nnode sm smooth 280 -60\nset sm.smooth = 50\nnode sh shape 560 -80\n"
                + "node co contours 560 80\nset co.field = rings\nset co.fills = inside\nset co.spacing = 11\nset co.rough = 45\nset co.width = 1.6\nset co.index = 5\n"
                + "set co.by = inward\nset co.push = 25\nnode ra ramp 560 360\nset ra.by = inward\nset ra.colours = 4\nset ra.c1 = #3f7f6a\nset ra.c2 = #a9b765\n"
                + "set ra.c3 = #e2b45c\nset ra.c4 = #f5ead0\nnode l1 layer 860 -80\nset l1.c1 = #1f4a48\nset l1.opacity = 110\nnode l2 layer 860 80\nnode out brush 1140 -60\n"
                + "wire pen.o -> sm.a\nwire sm.o -> sh.a\nwire sm.o -> co.a\nwire ba.o -> co.push\nwire sh.o -> l1.a\nwire co.o -> l2.a\nwire ra.o -> l2.c\n"
                + "wire l1.o -> out.1\nwire l2.o -> out.2\n");
        add("Fireflies", "node pen pen 0 280\nnode pr src-pressure 560 -20\nnode wa wave 280 280\nset wa.wave = 10\nset wa.wavelength = 190\nnode ta taper 560 120\nset ta.taper = 90\n"
                + "node ri ribbon 840 -40\nset ri.width = 6\nnode fl particles 840 280\nset fl.on = steady\nset fl.particle = dots\nset fl.aim = any\nset fl.rate = 26\n"
                + "set fl.speed = 45\nset fl.gravity = -12\nset fl.swirl = 60\nset fl.lifetime = 2600\nset fl.size = 6\nset fl.sizevar = 60\nset fl.twinkle = 70\n"
                + "set fl.by = age\nnode sp particles 840 620\nset sp.on = kick\nset sp.particle = sparks\nset sp.aim = out\nset sp.amount = 14\nset sp.speed = 260\n"
                + "set sp.drag = 60\nset sp.lifetime = 700\nset sp.size = 4\nnode gr ramp 840 60\nset gr.colours = 3\nset gr.c1 = #f8f3b0\nset gr.c2 = #c9e265\n"
                + "set gr.c3 = #3f8f74\nnode l1 layer 1120 40\nset l1.c1 = #2f6b5a\nnode l2 layer 1120 200\nnode l3 layer 1120 400\nset l3.c1 = #ffb84a\n"
                + "node out brush 1400 120\nwire pen.o -> wa.a\nwire wa.o -> ta.a\nwire ta.o -> ri.a\nwire pr.o -> ri.width\nwire wa.o -> fl.a\nwire wa.o -> sp.a\n"
                + "wire ri.o -> l1.a\nwire fl.o -> l2.a\nwire gr.o -> l2.c\nwire sp.o -> l3.a\nwire l1.o -> out.1\nwire l2.o -> out.2\nwire l3.o -> out.3\n");
        add("Rose Window", "node pr src-pressure 560 100\nnode pen pen 0 60\nnode ki src-kick 280 280\nnode sm smooth 280 60\nset sm.smooth = 50\nnode ta taper 560 0\n"
                + "set ta.taper = 80\nnode al along 560 180\nset al.spacing = 42\nnode cu curve 560 280\nset cu.shape = ease out\nset cu.lo = 0.6\nset cu.hi = 1.3\n"
                + "node ri ribbon 840 0\nset ri.width = 16\nnode st stamps 840 220\nset st.shape = diamond\nset st.size = 16\nnode r1 repeat 1120 0\nset r1.kind = kaleido\n"
                + "set r1.copies = 7\nnode r2 repeat 1120 300\nset r2.kind = kaleido\nset r2.copies = 7\nnode gr gradient 1120 120\nset gr.c1 = #7a2f6b\n"
                + "set gr.c2 = #d9565a\nset gr.c3 = #f5c469\nnode l1 layer 1400 100\nnode l2 layer 1400 260\nset l2.c1 = #f8ecd0\nnode out brush 1680 80\n"
                + "wire pen.o -> sm.a\nwire sm.o -> ta.a\nwire sm.o -> al.a\nwire ta.o -> ri.a\nwire pr.o -> ri.width\nwire al.o -> st.a\nwire ki.o -> cu.a\n"
                + "wire cu.o -> st.size\nwire ri.o -> r1.a\nwire st.o -> r2.a\nwire r1.o -> l1.a\nwire gr.o -> l1.c\nwire r2.o -> l2.a\nwire l1.o -> out.1\n"
                + "wire l2.o -> out.2\n");
        add("Meadow", "node pr src-pressure 0 20\nnode pen pen 0 100\nnode ki src-kick 0 200\nnode wa wave 280 0\nset wa.wave = 14\nset wa.wavelength = 220\n"
                + "node ta taper 500 0\nset ta.taper = 75\nnode ri ribbon 720 0\nset ri.width = 9\nnode gr grow 280 120\nnode cu curve 280 420\nset cu.shape = ease out\n"
                + "set cu.lo = 0.6\nset cu.hi = 1.2\nset gr.seeds = 4\nset gr.length = 90\nset gr.branches = 0\nset gr.spread = 60\nnode tb taper 500 280\n"
                + "set tb.taper = 100\nnode rb ribbon 720 280\nset rb.width = 5\nnode s1 stamps 500 120\nset s1.shape = star\nset s1.size = 26\nnode pa palette 280 360\n"
                + "set pa.c1 = #e8674f\nset pa.c2 = #f6c04d\nset pa.c3 = #f2e6d0\nset pa.c4 = #d873a0\nset pa.c5 = #8fb8e8\nnode l1 layer 560 0\nset l1.c1 = #4d8a5b\n"
                + "node l2 layer 560 160\nset l2.c1 = #7fb06a\nnode l3 layer 560 320\nnode out brush 840 80\nwire pen.o -> wa.a\nwire wa.o -> ta.a\nwire ta.o -> ri.a\n"
                + "wire pr.o -> ri.width\nwire pen.o -> gr.a\nwire gr.o -> tb.a\nwire tb.o -> rb.a\nwire gr.t -> s1.a\nwire ki.o -> cu.a\nwire cu.o -> s1.size\n"
                + "wire ri.o -> l1.a\nwire rb.o -> l2.a\nwire s1.o -> l3.a\nwire pa.o -> l3.c\nwire l1.o -> out.1\nwire l2.o -> out.2\nwire l3.o -> out.3\n"
                + "group g1 = Stem\ngroup g1.nodes = wa ta ri\ngroup g1.front = >ri.o wa.a ri.width wa.wave\ngroup g2 = Flowers\ngroup g2.nodes = cu gr s1 tb rb\n"
                + "group g2.front = >rb.o >s1.o gr.a cu.a s1.size gr.seeds gr.length s1.shape\n");
        // the playful nodes: Happy Accidents, then Sound Bodies
        add("Folded Nib", "node pr src-pressure 0 0\nnode pen pen 0 -100\nnode sm smooth 280 -100\nset sm.smooth = 35\nnode cu curve 280 0\nset cu.lo = 0.55\nset cu.hi = 1\n"
                + "node ni nib 560 -100\nset ni.width = 44\nset ni.thickness = 6\nset ni.held = with the pen\nnode al alternate 560 80\nset al.c1 = #ffb454\n"
                + "set al.c2 = #c2407f\nnode l1 layer 840 -100\nnode out brush 1120 -140\nwire pen.o -> sm.a\nwire pr.o -> cu.a\nwire sm.o -> ni.a\nwire cu.o -> ni.width\n"
                + "wire ni.o -> l1.a\nwire al.o -> l1.c\nwire l1.o -> out.1\n");
        add("Kick Spray", "node ki src-kick 0 -100\nnode pen pen 560 -240\nnode ra src-random 560 0\nnode tr travel 280 -100\nset tr.takes = 0.5\nnode cu curve 560 -140\n"
                + "set cu.lo = 0.6\nset cu.hi = 1.7\nset cu.shape = ease out\nnode cs curve 840 -60\nset cs.lo = 0.25\nnode sp spray 840 -240\nset sp.radius = 32\n"
                + "set sp.density = 170\nset sp.soft = 55\nnode do dots 1120 -240\nset do.size = 6\nnode rm ramp 1120 -100\nset rm.by = by chance\nset rm.colours = 4\n"
                + "set rm.c1 = #4cd5f0\nset rm.c2 = #5b5bf0\nset rm.c3 = #a84af0\nset rm.c4 = #f04a9a\nnode l1 layer 1400 -240\nnode out brush 1680 -280\n"
                + "wire ki.o -> tr.a\nwire tr.o -> cu.a\nwire cu.o -> sp.radius\nwire pen.o -> sp.a\nwire ra.o -> cs.a\nwire cs.o -> do.size\nwire sp.o -> do.a\n"
                + "wire do.o -> l1.a\nwire rm.o -> l1.c\nwire l1.o -> out.1\n");
        add("Thrown Paint", "node sd src-speed 280 -60\nnode pen pen 0 20\nnode ra src-random 280 120\nnode al along 280 20\nset al.spacing = 6\nnode cs curve 560 60\n"
                + "set cs.lo = 0.2\nset cs.hi = 1.1\nnode cu curve 560 -200\nset cu.lo = 1\nset cu.hi = 8\nnode sc scatter 560 -60\nset sc.scatter = 260\n"
                + "set sc.throw = along\nnode d1 dots 840 20\nset d1.size = 11\nnode d2 dots 840 -120\nset d2.size = 5\nset d2.stretch = 1\nnode cg curve 560 200\n"
                + "set cg.hi = 2\nnode g1 gradient 840 160\nset g1.c1 = #4a8df0\nset g1.c2 = #f7c84a\nset g1.c3 = #f0524a\nnode l1 layer 1120 -140\nnode l2 layer 1120 20\n"
                + "node out brush 1400 -180\nwire pen.o -> al.a\nwire al.o -> sc.a\nwire al.o -> d1.a\nwire sc.o -> d2.a\nwire sd.o -> sc.scatter\nwire ra.o -> cs.a\n"
                + "wire cs.o -> d1.size\nwire cs.o -> d2.size\nwire sd.o -> cu.a\nwire cu.o -> d2.stretch\nwire sd.o -> cg.a\nwire cg.o -> g1.a\nwire d2.o -> l1.a\n"
                + "wire d1.o -> l2.a\nwire g1.o -> l1.c\nwire g1.o -> l2.c\nwire l1.o -> out.1\nwire l2.o -> out.2\n");
        add("Spun Hatching", "node ba src-bass 0 20\nnode pen pen 280 -80\nnode di strokedirection 280 160\nnode cu curve 280 20\nset cu.lo = 0.7\nset cu.hi = 1.25\n"
                + "node ry rays 560 -60\nset ry.spacing = 5\nset ry.length = 78\nset ry.width = 1.8\nset ry.way = mirrored\nnode gr gradient 560 120\nset gr.c1 = #4a78f0\n"
                + "set gr.c2 = #4af07a\nset gr.c3 = #f4f04a\nnode l1 layer 840 -60\nnode out brush 1120 -100\nwire ba.o -> cu.a\nwire cu.o -> ry.length\nwire pen.o -> ry.a\n"
                + "wire di.o -> gr.a\nwire ry.o -> l1.a\nwire gr.o -> l1.c\nwire l1.o -> out.1\n");
        add("Beat Beads", "node pen pen 0 100\nnode sd src-speed 0 -40\nnode ki src-kick 0 200\nnode al along 280 100\nset al.spacing = 24\nnode cu curve 280 -40\n"
                + "set cu.lo = 0.45\nset cu.hi = 1.6\nnode ck curve 280 200\nset ck.lo = 0.6\nset ck.hi = 1.3\nset ck.shape = ease out\nnode d1 dots 560 -20\n"
                + "set d1.size = 26\nnode d2 dots 560 120\nset d2.size = 8\nnode a1 alternate 560 -220\nset a1.every = 3\nset a1.c1 = #3fc79a\nset a1.c2 = #e0563f\n"
                + "set a1.swap = beat\nset a1.fade = 120\nnode l1 layer 840 -40\nnode l2 layer 840 120\nset l2.c1 = #fff4dc\nnode out brush 1120 -40\nwire pen.o -> al.a\n"
                + "wire al.o -> d1.a\nwire al.o -> d2.a\nwire sd.o -> cu.a\nwire cu.o -> d1.size\nwire ki.o -> ck.a\nwire ck.o -> d2.size\nwire d1.o -> l1.a\n"
                + "wire a1.o -> l1.c\nwire d2.o -> l2.a\nwire l1.o -> out.1\nwire l2.o -> out.2\n");
        add("Bass Wiggle", "node ba src-bass 0 140\nnode pen pen 280 40\nnode cu curve 280 140\nset cu.lo = 0.45\nset cu.hi = 1.5\nnode w1 wave 560 -80\nset w1.wave = 20\n"
                + "set w1.wavelength = 48\nnode w2 wave 560 40\nset w2.wave = 13\nset w2.wavelength = 48\nnode w3 wave 560 160\nset w3.wave = 6\nset w3.wavelength = 48\n"
                + "node r1 ribbon 840 -120\nset r1.width = 3\nnode r2 ribbon 840 40\nset r2.width = 2\nnode r3 ribbon 840 160\nset r3.width = 1.5\n"
                + "node l1 layer 1120 -120\nset l1.c1 = #ff9238\nnode l2 layer 1120 40\nset l2.c1 = #ffd08a\nnode l3 layer 1120 200\nset l3.c1 = #fff6e4\n"
                + "node out brush 1400 -40\nwire ba.o -> cu.a\nwire cu.o -> w1.wave\nwire cu.o -> w2.wave\nwire cu.o -> w3.wave\nwire pen.o -> w1.a\nwire pen.o -> w2.a\n"
                + "wire pen.o -> w3.a\nwire w1.o -> r1.a\nwire w2.o -> r2.a\nwire w3.o -> r3.a\nwire r1.o -> l1.a\nwire r2.o -> l2.a\nwire r3.o -> l3.a\n"
                + "wire l1.o -> out.1\nwire l2.o -> out.2\nwire l3.o -> out.3\n");
        add("String Art", "node ba src-bass 0 -160\nnode pen pen 280 -260\nnode cu curve 280 -160\nset cu.lo = 0.75\nset cu.hi = 1.1\nnode ry rays 560 -260\nset ry.spacing = 6\n"
                + "set ry.length = 420\nset ry.width = 0.8\nset ry.way = along\nnode rm ramp 560 -80\nset rm.by = along\nset rm.colours = 4\nset rm.c1 = #46d68a\n"
                + "set rm.c2 = #46b4e8\nset rm.c3 = #6a50f0\nset rm.c4 = #e84ad0\nnode l1 layer 840 -260\nset l1.opacity = 190\nnode out brush 1120 -300\n"
                + "wire ba.o -> cu.a\nwire cu.o -> ry.length\nwire pen.o -> ry.a\nwire ry.o -> l1.a\nwire rm.o -> l1.c\nwire l1.o -> out.1\n");
        add("Shell", "node pen pen 0 320\nnode sm smooth 280 320\nset sm.smooth = 40\nnode ov overshoot 560 320\nset ov.throw = 280\nset ov.sideways = 30\nset ov.copies = 4\n"
                + "node we weave 840 240\nset we.spacing = 5\nset we.width = 0.8\nnode ri ribbon 840 420\nset ri.width = 1.2\nnode rm ramp 840 0\nset rm.by = along\n"
                + "set rm.colours = 4\nset rm.c1 = #46c8e8\nset rm.c2 = #7a5af0\nset rm.c3 = #e84ad0\nset rm.c4 = #ff8a4a\nnode l1 layer 1120 240\nnode l2 layer 1120 400\n"
                + "set l2.c1 = #f2e6ff\nset l2.opacity = 130\nnode out brush 1400 240\nwire pen.o -> sm.a\nwire sm.o -> ov.a\nwire ov.o -> we.a\nwire ov.o -> ri.a\n"
                + "wire we.o -> l1.a\nwire rm.o -> l1.c\nwire ri.o -> l2.a\nwire l1.o -> out.1\nwire l2.o -> out.2\n");
        add("Moon Loop", "node wv src-wave-16-bars 0 -140\nnode pen pen 280 -240\nnode cu curve 280 -140\nset cu.lo = 1\nset cu.hi = 1.5\nnode we weave 560 -240\n"
                + "set we.join = times\nset we.times = 2\nset we.spacing = 5\nset we.width = 0.8\nnode rm ramp 560 -40\nset rm.by = along\nset rm.colours = 4\n"
                + "set rm.c1 = #e84ac0\nset rm.c2 = #f07a4a\nset rm.c3 = #f7d34a\nset rm.c4 = #b4f04a\nnode l1 layer 840 -240\nnode out brush 1120 -280\n"
                + "wire wv.o -> cu.a\nwire cu.o -> we.times\nwire pen.o -> we.a\nwire we.o -> l1.a\nwire rm.o -> l1.c\nwire l1.o -> out.1\n");
        add("Spider Silk", "node ba src-bass 0 100\nnode pen pen 280 240\nnode cu curve 280 100\nset cu.lo = 0.7\nset cu.hi = 1.25\nnode we weave 560 40\nset we.join = near\n"
                + "set we.spacing = 10\nset we.reach = 85\nset we.width = 0.9\nnode ri ribbon 560 240\nset ri.width = 1.4\nnode rm ramp 560 -200\nset rm.by = along\n"
                + "set rm.colours = 4\nset rm.c1 = #4af0a0\nset rm.c2 = #4ac8f0\nset rm.c3 = #5a5af0\nset rm.c4 = #d04af0\nnode l1 layer 840 40\nnode l2 layer 840 200\n"
                + "set l2.c1 = #e4f4ff\nset l2.opacity = 170\nnode out brush 1120 0\nwire ba.o -> cu.a\nwire cu.o -> we.reach\nwire pen.o -> we.a\nwire pen.o -> ri.a\n"
                + "wire we.o -> l1.a\nwire rm.o -> l1.c\nwire ri.o -> l2.a\nwire l1.o -> out.1\nwire l2.o -> out.2\n");
        add("Wings", "node pen pen 0 260\nnode sm smooth 280 260\nset sm.smooth = 40\nnode ov overshoot 560 120\nset ov.throw = 300\nset ov.sideways = 45\nset ov.copies = 1\n"
                + "node we weave 840 60\nset we.spacing = 7\nset we.bow = 22\nset we.width = 1.5\nnode ri ribbon 840 260\nset ri.width = 3\nnode rm ramp 840 -200\n"
                + "set rm.by = along\nset rm.colours = 5\nset rm.c1 = #36c4d8\nset rm.c2 = #4a5af0\nset rm.c3 = #f7cf4a\nset rm.c4 = #a8e84a\nset rm.c5 = #f0824a\n"
                + "node l1 layer 1120 60\nnode l2 layer 1120 220\nset l2.c1 = #ffffff\nnode out brush 1400 100\nwire pen.o -> sm.a\nwire sm.o -> ov.a\nwire ov.o -> we.a\n"
                + "wire sm.o -> ri.a\nwire we.o -> l1.a\nwire rm.o -> l1.c\nwire ri.o -> l2.a\nwire l1.o -> out.1\nwire l2.o -> out.2\n");
        add("Sunflowers", "node pen pen 280 -240\nnode sa spectrumalong 0 -140\nnode cu curve 280 -140\nset cu.lo = 0.4\nset cu.hi = 1.2\nnode sp spray 560 -240\nset sp.radius = 42\n"
                + "set sp.density = 130\nset sp.pattern = sunflower\nset sp.soft = 0\nnode do dots 840 -240\nset do.size = 6\nnode rm ramp 840 -100\nset rm.by = in turn\n"
                + "set rm.colours = 8\nset rm.c1 = #fff0a0\nset rm.c2 = #ffd257\nset rm.c3 = #ffb03f\nset rm.c4 = #ff8a3a\nset rm.c5 = #f45f3c\nset rm.c6 = #e0406a\n"
                + "set rm.c7 = #c23a9a\nset rm.c8 = #8e3ac0\nnode l1 layer 1120 -240\nnode out brush 1400 -280\nwire sa.o -> cu.a\nwire cu.o -> sp.density\n"
                + "wire pen.o -> sp.a\nwire sp.o -> do.a\nwire do.o -> l1.a\nwire rm.o -> l1.c\nwire l1.o -> out.1\n");
        add("Graffiti", "node pen pen 0 20\nnode ra src-random 0 200\nnode cs curve 280 200\nset cs.lo = 0.3\nnode sp spray 280 20\nset sp.radius = 26\nset sp.density = 210\n"
                + "set sp.soft = 70\nset sp.builds = 100\nnode dr drips 280 -160\nset dr.length = 130\nset dr.amount = 55\nset dr.runs = 2\nnode d1 dots 560 40\n"
                + "set d1.size = 6\nnode ri ribbon 560 -200\nset ri.width = 5\nnode d2 dots 560 -100\nset d2.size = 8\nnode pa palette 560 180\nset pa.c1 = #ff4f9a\n"
                + "set pa.c2 = #ff8cc0\nset pa.c3 = #ff4f9a\nset pa.c4 = #ffb0d4\nset pa.c5 = #ff6aaa\nnode l1 layer 840 -260\nset l1.c1 = #ff4f9a\nnode l2 layer 840 60\n"
                + "node l3 layer 840 -100\nset l3.c1 = #ff4f9a\nnode out brush 1120 -200\nwire pen.o -> sp.a\nwire pen.o -> dr.a\nwire ra.o -> cs.a\nwire cs.o -> d1.size\n"
                + "wire sp.o -> d1.a\nwire dr.o -> ri.a\nwire dr.t -> d2.a\nwire ri.o -> l1.a\nwire d1.o -> l2.a\nwire pa.o -> l2.c\nwire d2.o -> l3.a\n"
                + "wire l1.o -> out.1\nwire l2.o -> out.2\nwire l3.o -> out.3\n");
        add("Gear Vine", "node wv src-wave-4-bars 280 20\nnode pen pen 0 120\nnode ba src-bass 0 -120\nnode cu curve 280 -120\nset cu.lo = 0.7\nset cu.hi = 1.3\n"
                + "node sm smooth 280 120\nset sm.smooth = 40\nnode o1 orbit 560 0\nset o1.radius = 30\nset o1.turn = 46\nset o1.arm = 50\nset o1.gear = 3\n"
                + "set o1.start = 360\nnode o2 orbit 560 -180\nset o2.radius = 17\nset o2.turn = 46\nset o2.arm = 60\nset o2.gear = 4\nset o2.start = 360\n"
                + "node r1 ribbon 840 0\nset r1.width = 1.6\nnode r2 ribbon 840 -180\nset r2.width = 1.4\nnode r3 ribbon 840 120\nset r3.width = 2\n"
                + "node l1 layer 1120 -40\nset l1.c1 = #46b4e8\nnode l2 layer 1120 -200\nset l2.c1 = #a07af0\nnode l3 layer 1120 120\nset l3.c1 = #f7cf4a\n"
                + "node out brush 1400 -100\nwire pen.o -> sm.a\nwire sm.o -> o1.a\nwire sm.o -> o2.a\nwire sm.o -> r3.a\nwire wv.o -> o1.start\nwire wv.o -> o2.start\n"
                + "wire ba.o -> cu.a\nwire cu.o -> o1.radius\nwire cu.o -> o2.radius\nwire o1.o -> r1.a\nwire o2.o -> r2.a\nwire r1.o -> l1.a\nwire r2.o -> l2.a\n"
                + "wire r3.o -> l3.a\nwire l1.o -> out.1\nwire l2.o -> out.2\nwire l3.o -> out.3\n");
        add("Paper Flower", "node pr src-pressure 0 80\nnode pen pen 0 -40\nnode cu curve 280 80\nset cu.lo = 0.6\nset cu.hi = 1\nnode sm smooth 280 -40\nset sm.smooth = 45\n"
                + "node ni nib 560 -40\nset ni.width = 26\nset ni.thickness = 6\nnode re repeat 840 -40\nset re.kind = kaleido\nset re.copies = 9\n"
                + "node al alternate 840 80\nset al.c1 = #f0a85a\nset al.c2 = #c2407f\nset al.swap = bar\nset al.fade = 300\nnode l1 layer 1120 -40\n"
                + "node out brush 1400 -80\nwire pr.o -> cu.a\nwire cu.o -> ni.width\nwire pen.o -> sm.a\nwire sm.o -> ni.a\nwire ni.o -> re.a\nwire re.o -> l1.a\n"
                + "wire al.o -> l1.c\nwire l1.o -> out.1\n");
        add("Shockwave", "node ki src-kick 0 60\nnode pen pen 280 -60\nnode tr travel 280 60\nset tr.takes = 0.7\nset tr.fades = 30\nnode cu curve 560 40\nset cu.lo = 0.2\n"
                + "set cu.hi = 1.5\nnode sm smooth 560 -60\nset sm.smooth = 35\nnode ni nib 840 -60\nset ni.width = 40\nset ni.thickness = 14\nnode al alternate 840 100\n"
                + "set al.c1 = #ff5a4a\nset al.c2 = #ffd8b0\nnode l1 layer 1120 -60\nnode out brush 1400 -100\nwire ki.o -> tr.a\nwire tr.o -> cu.a\nwire cu.o -> ni.width\n"
                + "wire pen.o -> sm.a\nwire sm.o -> ni.a\nwire ni.o -> l1.a\nwire al.o -> l1.c\nwire l1.o -> out.1\n");
        add("Sound Skyline", "node sa spectrumalong 0 400\nnode pen pen 280 540\nnode cu curve 280 400\nset cu.lo = 0.05\nset cu.hi = 1\nnode ry rays 560 380\nset ry.spacing = 9\n"
                + "set ry.length = 190\nset ry.width = 5\nnode ri ribbon 560 540\nset ri.width = 2\nnode rm ramp 560 140\nset rm.by = along\nset rm.colours = 4\n"
                + "set rm.c1 = #f04a7a\nset rm.c2 = #f7a04a\nset rm.c3 = #4ad8c0\nset rm.c4 = #5a7af0\nnode l1 layer 840 380\nnode l2 layer 840 540\nset l2.c1 = #f4f0ff\n"
                + "set l2.opacity = 160\nnode out brush 1120 340\nwire sa.o -> cu.a\nwire cu.o -> ry.length\nwire pen.o -> ry.a\nwire pen.o -> ri.a\nwire ry.o -> l1.a\n"
                + "wire rm.o -> l1.c\nwire ri.o -> l2.a\nwire l1.o -> out.1\nwire l2.o -> out.2\n");
        add("Breathing Shell", "node ba src-bass 0 340\nnode pen pen 280 480\nnode tr travel 280 340\nset tr.takes = 1.2\nnode cu curve 560 340\nset cu.lo = 0.4\nset cu.hi = 1.2\n"
                + "node sm smooth 560 480\nset sm.smooth = 40\nnode ov overshoot 840 360\nset ov.throw = 290\nset ov.sideways = 30\nset ov.copies = 11\n"
                + "node ri ribbon 1120 360\nset ri.width = 1.4\nnode r2 ribbon 1120 480\nset r2.width = 3\nnode rm ramp 1120 60\nset rm.by = in turn\nset rm.colours = 6\n"
                + "set rm.c1 = #d88af8\nset rm.c2 = #e85ac0\nset rm.c3 = #f0506a\nset rm.c4 = #f0784a\nset rm.c5 = #f0a03c\nset rm.c6 = #d8c43c\nnode l1 layer 1400 300\n"
                + "node l2 layer 1400 460\nset l2.c1 = #e8b0ff\nnode out brush 1680 260\nwire ba.o -> tr.a\nwire tr.o -> cu.a\nwire cu.o -> ov.throw\nwire pen.o -> sm.a\n"
                + "wire sm.o -> ov.a\nwire sm.o -> r2.a\nwire ov.o -> ri.a\nwire ri.o -> l1.a\nwire rm.o -> l1.c\nwire r2.o -> l2.a\nwire l1.o -> out.1\n"
                + "wire l2.o -> out.2\n");
        add("Feather Wings", "node sa spectrumalong 0 280\nset sa.way = there and back\nnode pen pen 0 440\nnode cu curve 280 280\nset cu.lo = 0.2\nset cu.hi = 1.2\n"
                + "node sm smooth 280 440\nset sm.smooth = 40\nnode o1 overshoot 560 160\nset o1.throw = 300\nset o1.sideways = 75\nset o1.copies = 1\n"
                + "node o2 overshoot 560 320\nset o2.throw = 300\nset o2.sideways = -75\nset o2.copies = 1\nnode w1 weave 840 120\nset w1.spacing = 6\nset w1.bow = 20\n"
                + "set w1.width = 1.4\nnode w2 weave 840 320\nset w2.spacing = 6\nset w2.bow = -20\nset w2.width = 1.4\nnode ri ribbon 840 520\nset ri.width = 3\n"
                + "node g1 ramp 840 -100\nset g1.by = along\nset g1.colours = 3\nset g1.c1 = #f7f0d8\nset g1.c2 = #46c8d8\nset g1.c3 = #4a5ae0\nnode l1 layer 1120 120\n"
                + "node l2 layer 1120 320\nnode l3 layer 1120 480\nset l3.c1 = #ffffff\nnode out brush 1400 240\nwire sa.o -> cu.a\nwire cu.o -> o1.throw\n"
                + "wire cu.o -> o2.throw\nwire pen.o -> sm.a\nwire sm.o -> o1.a\nwire sm.o -> o2.a\nwire sm.o -> ri.a\nwire o1.o -> w1.a\nwire o2.o -> w2.a\n"
                + "wire w1.o -> l1.a\nwire w2.o -> l2.a\nwire g1.o -> l1.c\nwire g1.o -> l2.c\nwire ri.o -> l3.a\nwire l1.o -> out.1\nwire l2.o -> out.2\n"
                + "wire l3.o -> out.3\n");
        add("Echo Tunnel", "node ki src-kick 0 120\nnode pen pen 280 20\nnode cu curve 280 120\nset cu.lo = 0.35\nset cu.hi = 1.6\nset cu.shape = ease out\nnode ri ribbon 560 20\n"
                + "set ri.width = 9\nnode fe feedback 840 20\nset fe.echoes = 16\nset fe.every = 0.06\nset fe.zoom = -9\nset fe.turn = 5\nset fe.fade = 7\nset fe.hue = 9\n"
                + "node l1 layer 1120 20\nset l1.c1 = #ff5a8a\nnode out brush 1400 -20\nwire ki.o -> cu.a\nwire cu.o -> ri.width\nwire pen.o -> ri.a\nwire ri.o -> fe.a\n"
                + "wire fe.o -> l1.a\nwire l1.o -> out.1\n");
        add("Paper Mandala", "node sa spectrumalong 0 140\nnode pen pen 0 20\nnode cu curve 280 140\nset cu.lo = 0.25\nset cu.hi = 1.3\nnode sm smooth 280 20\nset sm.smooth = 45\n"
                + "node ni nib 560 20\nset ni.width = 30\nset ni.thickness = 8\nnode re repeat 840 20\nset re.kind = kaleido\nset re.copies = 11\n"
                + "node al alternate 840 140\nset al.c1 = #46d8c8\nset al.c2 = #5a7af0\nnode l1 layer 1120 20\nnode out brush 1400 -20\nwire sa.o -> cu.a\n"
                + "wire cu.o -> ni.width\nwire pen.o -> sm.a\nwire sm.o -> ni.a\nwire ni.o -> re.a\nwire re.o -> l1.a\nwire al.o -> l1.c\nwire l1.o -> out.1\n");
        add("Vine nodes", "node pp src-pressure 0 120\nnode n3 number 0 340\nset n3.v = 0.3\nnode mx math 235 200\nset mx.op = biggest\n"
                + "node p1 pin 470 200\nset p1.pin = 1\nset p1.affects = new\nset p1.name = Size\nnode p2 pin 470 400\n"
                + "set p2.pin = 2\nset p2.affects = new\nset p2.name = Leaves apart\nnode p3 pin 470 560\nset p3.pin = 3\n"
                + "set p3.affects = new\nset p3.name = Flowers\nnode p4 pin 470 720\nset p4.pin = 4\nset p4.affects = all\n"
                + "set p4.name = Grow\nnode p5 pin 470 880\nset p5.pin = 5\nset p5.affects = all\nset p5.name = Shed\n"
                + "node p6 pin 470 1040\nset p6.pin = 6\nset p6.affects = all\nset p6.name = Wilt\nnode pen pen 470 0\n"
                + "node v vine 705 200\nnode gr ramp 940 -40\nset gr.by = one a stroke\nset gr.colours = 4\nset gr.c1 = #489640\n"
                + "set gr.c2 = #60a84c\nset gr.c3 = #3a8658\nset gr.c4 = #6ea03c\nnode mi mine 940 720\nnode l1 layer 1175 0\n"
                + "set l1.c1 = #3a6830\nnode l2 layer 1175 200\nset l2.c1 = #3a6830\nnode l3 layer 1175 400\nnode l4 layer 1175 600\n"
                + "node l5 layer 1175 800\nset l5.c1 = #face5a\nnode out brush 1410 300\nwire pp.o -> mx.a\nwire n3.o -> mx.b\n"
                + "wire mx.o -> p1.a\nwire pen.o -> v.a\nwire p1.o -> v.size\nwire p2.o -> v.gap\nwire p3.o -> v.flowers\n"
                + "wire p4.o -> v.grow\nwire p5.o -> v.shed\nwire p6.o -> v.wilt\nwire v.o -> l1.a\nwire v.tendrils -> l2.a\n"
                + "wire v.leaves -> l3.a\nwire gr.o -> l3.c\nwire v.flowers -> l4.a\nwire mi.o -> l4.c\nwire v.hearts -> l5.a\n"
                + "wire l1.o -> out.1\nwire l2.o -> out.2\nwire l3.o -> out.3\nwire l4.o -> out.4\nwire l5.o -> out.5\n");
        add("Roots nodes", "node pp src-pressure 0 120\nnode n2 number 0 340\nset n2.v = 0.2\nnode mx math 235 200\nset mx.op = biggest\nnode p1 pin 470 200\n"
                + "set p1.pin = 1\nset p1.affects = new\nset p1.name = Depth\nnode p2 pin 470 360\nset p2.pin = 2\nset p2.affects = new\n"
                + "set p2.name = Density\nnode p3 pin 470 520\nset p3.pin = 3\nset p3.affects = new\nset p3.name = Branches\nnode p4 pin 470 680\n"
                + "set p4.pin = 4\nset p4.affects = new\nset p4.name = Thickness\nnode p5 pin 470 840\nset p5.pin = 5\nset p5.affects = new\n"
                + "set p5.name = Wiggle\nnode p6 pin 470 1000\nset p6.pin = 6\nset p6.affects = all\nset p6.name = Grow\nnode p7 pin 470 1160\n"
                + "set p7.pin = 7\nset p7.affects = all\nset p7.name = Bass\nnode p8 pin 470 1320\nset p8.pin = 8\nset p8.affects = all\n"
                + "set p8.name = Sap\nnode pen pen 470 0\nnode mt math 705 900\nnode ro roots 705 200\nnode gr ramp 940 -60\nset gr.colours = 5\nset gr.c1 = #8a5a3b\n"
                + "set gr.c2 = #c08a5b\nset gr.c3 = #e3c08e\nset gr.c4 = #6e4a33\nset gr.c5 = #8a5a3b\nnode gs ramp 940 620\nset gs.colours = 5\n"
                + "set gs.c1 = #dbc7a7\nset gs.c2 = #ecd5b1\nset gs.c3 = #f6e5c0\nset gs.c4 = #d3c2a5\nset gs.c5 = #dbc7a7\nnode l1 layer 1175 0\n"
                + "set l1.c1 = #8a5a3b\nset l1.opacity = 235\nnode l2 layer 1175 220\nset l2.opacity = 245\nnode l3 layer 1175 440\n"
                + "node out brush 1410 200\nwire pp.o -> mx.a\nwire n2.o -> mx.b\nwire mx.o -> p1.a\nwire p4.o -> mt.a\nwire mx.o -> mt.b\nwire mt.o -> ro.thickness\nwire p4.o -> ro.line\nwire pen.o -> ro.a\n"
                + "wire p1.o -> ro.depth\nwire p2.o -> ro.density\nwire p3.o -> ro.branches\nwire p5.o -> ro.wiggle\n"
                + "wire p6.o -> ro.grow\nwire p7.o -> ro.bass\nwire p8.o -> ro.sap\nwire ro.base -> l1.a\nwire ro.o -> l2.a\nwire gr.o -> l2.c\n"
                + "wire ro.sap -> l3.a\nwire gs.o -> l3.c\nwire l1.o -> out.1\nwire l2.o -> out.2\nwire l3.o -> out.3\n");
        add("Flow Field nodes", "node pen pen 0 0\nnode p1 pin 0 180\nset p1.pin = 1\nset p1.affects = new\nset p1.name = Density\nnode p2 pin 0 350\n"
                + "set p2.pin = 2\nset p2.affects = new\nset p2.name = Length\nnode p3 pin 0 520\nset p3.pin = 3\nset p3.affects = new\n"
                + "set p3.name = Swirls\nnode p4 pin 0 690\nset p4.pin = 4\nset p4.affects = new\nset p4.name = Turbulence\nnode p5 pin 0 860\n"
                + "set p5.pin = 5\nset p5.affects = new\nset p5.name = Spread\nnode p6 pin 0 1030\nset p6.pin = 6\nset p6.affects = new\n"
                + "set p6.name = Spacing\nnode p7 pin 0 1200\nset p7.pin = 7\nset p7.affects = new\nset p7.name = Field\nnode p8 pin 0 1370\n"
                + "set p8.pin = 8\nset p8.affects = all\nset p8.name = Music\nnode f fieldlines 235 0\nnode d dance 470 0\nnode ln lines 705 0\n"
                + "set ln.count = 1\nset ln.width = 1\nnode mi mine 705 300\nnode l1 layer 940 0\nnode out brush 1175 0\nwire pen.o -> f.a\n"
                + "wire f.o -> d.a\nwire d.o -> ln.a\nwire ln.o -> l1.a\nwire mi.o -> l1.c\nwire l1.o -> out.1\nwire p1.o -> f.density\n"
                + "wire p2.o -> f.length\nwire p3.o -> f.scale\nwire p4.o -> f.twist\nwire p5.o -> f.spread\nwire p6.o -> f.spacing\n"
                + "wire p7.o -> f.field\nwire p8.o -> d.swell\nwire p8.o -> d.ripple\n");
        add("Topography nodes", "node pen pen 0 0\nnode p1 pin 0 180\nset p1.pin = 1\nset p1.affects = all\nset p1.name = Lines\nnode p2 pin 0 350\n"
                + "set p2.pin = 2\nset p2.affects = new\nset p2.name = Spread\nnode p3 pin 0 520\nset p3.pin = 3\nset p3.affects = all\n"
                + "set p3.name = Rise\nnode p4 pin 0 690\nset p4.pin = 4\nset p4.affects = all\nset p4.name = Flow\nnode p5 pin 0 860\n"
                + "set p5.pin = 5\nset p5.affects = all\nset p5.name = Pulse\nnode p6 pin 0 1030\nset p6.pin = 6\nset p6.affects = all\n"
                + "set p6.name = Rough\nnode p7 pin 0 1200\nset p7.pin = 7\nset p7.affects = all\nset p7.name = Terrain\nnode p8 pin 0 1370\n"
                + "set p8.pin = 8\nset p8.affects = all\nset p8.name = Detail\nnode p9 pin 0 1540\nset p9.pin = 9\nset p9.affects = all\n"
                + "set p9.name = Width\nnode p10 pin 0 1710\nset p10.pin = 10\nset p10.affects = all\nset p10.name = Blend\n"
                + "node t topography 235 0\nnode mi mine 470 300\nnode l1 layer 705 0\nnode l2 layer 705 300\nnode out brush 940 0\n"
                + "wire pen.o -> t.a\nwire t.o -> l1.a\nwire mi.o -> l1.c\nwire t.index -> l2.a\nwire mi.o -> l2.c\nwire l1.o -> out.1\n"
                + "wire l2.o -> out.2\nwire p1.o -> t.lines\nwire p2.o -> t.spread\nwire p3.o -> t.rise\nwire p4.o -> t.roll\n"
                + "wire p5.o -> t.push\nwire p6.o -> t.rough\nwire p7.o -> t.terrain\nwire p8.o -> t.fine\nwire p9.o -> t.width\n"
                + "wire p10.o -> t.blend\n");
        add("Harmonic Lattice nodes", "node pp src-pressure 0 120\nnode n2 number 0 340\nset n2.v = 0.2\nnode mx math 235 200\nset mx.op = biggest\n"
                + "node p1 pin 470 200\nset p1.pin = 1\nset p1.affects = new\nset p1.name = Size\nnode p2 pin 470 370\nset p2.pin = 2\n"
                + "set p2.affects = new\nset p2.name = Width\nnode p3 pin 470 540\nset p3.pin = 3\nset p3.affects = all\n"
                + "set p3.name = Thickness\nnode p4 pin 470 710\nset p4.pin = 4\nset p4.affects = all\nset p4.name = Harmonics\n"
                + "node p5 pin 470 880\nset p5.pin = 5\nset p5.affects = all\nset p5.name = React\nnode p6 pin 470 1050\nset p6.pin = 6\n"
                + "set p6.affects = all\nset p6.name = Pluck\nnode p7 pin 470 1220\nset p7.pin = 7\nset p7.affects = all\nset p7.name = Hum\n"
                + "node p8 pin 470 1390\nset p8.pin = 8\nset p8.affects = all\nset p8.name = Points\nnode pen pen 470 0\n"
                + "node mt math 705 370\nnode la lattice 940 100\nnode ra ramp 1175 -200\nset ra.from = my two\nnode wh mix 1410 200\n"
                + "set wh.c2 = #ffffff\nset wh.m = 45\nnode l1 layer 1645 0\nnode l2 layer 1645 220\nnode l3 layer 1645 440\n"
                + "set l3.c1 = #ffffff\nnode out brush 1880 0\nwire pp.o -> mx.a\nwire n2.o -> mx.b\nwire mx.o -> mt.a\nwire p2.o -> mt.b\n"
                + "wire mt.o -> la.width\nwire pen.o -> la.a\nwire p1.o -> la.size\nwire p3.o -> la.thickness\nwire p4.o -> la.harmonics\n"
                + "wire p5.o -> la.react\nwire p6.o -> la.pluck\nwire p7.o -> la.hum\nwire p8.o -> la.points\nwire la.o -> l1.a\n"
                + "wire ra.o -> l1.c\nwire la.dots -> l2.a\nwire ra.o -> wh.c1\nwire wh.o -> l2.c\nwire la.sparks -> l3.a\n"
                + "wire l1.o -> out.1\nwire l2.o -> out.2\nwire l3.o -> out.3\n");
        add("Line nodes", "node p1 pin 235 -160\nset p1.pin = 1\nset p1.affects = all\nset p1.name = Weight\nnode p2 pin 0 180\nset p2.pin = 2\n"
                + "set p2.affects = all\nset p2.name = Swell\nset p2.v = 0\nnode p3 pin 0 350\nset p3.pin = 3\nset p3.affects = all\n"
                + "set p3.name = Ripple\nset p3.v = 0\nnode pen pen 0 0\nnode da dance 235 0\nset da.swell = 100\nset da.ripple = 100\n"
                + "node li drawnline 470 0\nset li.as = a line\nnode my mine 470 -200\nnode la layer 705 0\nnode out brush 940 0\n"
                + "wire pen.o -> da.a\nwire p2.o -> da.swell\nwire p3.o -> da.ripple\nwire da.o -> li.a\nwire p1.o -> li.weight\n"
                + "wire li.o -> la.a\nwire my.o -> la.c\nwire la.o -> out.1\n");
        add("Gradient Trail nodes", "node p1 pin 0 -730\nset p1.pin = 1\nset p1.affects = all\nset p1.name = Trail\nnode p2 pin 0 -560\nset p2.pin = 2\n"
                + "set p2.affects = all\nset p2.name = Fade\nnode p3 pin 0 -390\nset p3.pin = 3\nset p3.affects = all\n"
                + "set p3.name = Steps a minute\nset p3.v = 0\nnode p4 pin 0 -220\nset p4.pin = 4\nset p4.affects = all\n"
                + "set p4.name = On each beat\nset p4.v = 0\nnode p5 pin 0 -50\nset p5.pin = 5\nset p5.affects = new\nset p5.name = Speed\n"
                + "node p6 pin 0 120\nset p6.pin = 6\nset p6.affects = new\nset p6.name = Swell\nset p6.v = 0\nnode p7 pin 0 290\n"
                + "set p7.pin = 7\nset p7.affects = all\nset p7.name = Ripple\nset p7.v = 0\nnode p8 pin 0 460\nset p8.pin = 8\n"
                + "set p8.affects = all\nset p8.name = Pulse\nset p8.v = 0\nnode p9 pin 0 630\nset p9.pin = 9\nset p9.affects = all\n"
                + "set p9.name = Shift\nset p9.v = 0\nnode sb strokesback 470 -900\nset sb.bpm = 120\nset sb.beats = 1\n"
                + "node sl strokesback 470 -560\nset sl.gives = what is left\nset sl.bpm = 120\nset sl.beats = 1\nnode m1 mine 470 -200\n"
                + "node m2 mine 470 -60\nset m2.which = Secondary\nnode mx mix 705 -300\nset mx.m = 100\nnode ki src-kick 235 720\n"
                + "node fa fall 470 720\nset fa.ms = 170\nnode cu curve 705 -700\nset cu.lo = 1\nset cu.hi = -1\nnode mu math 940 720\n"
                + "node mp math 1175 720\nnode wh mix 1175 -300\nset wh.c2 = #ffffff\nset wh.m = 60\nnode wv src-wave-16-bars 940 -500\n"
                + "node ms math 1175 -600\nnode ad adjust 1410 -300\nset ad.hue = 180\nnode pen pen 470 80\nnode ba src-bass 235 250\n"
                + "set ba.when = drawn\nnode cb curve 470 250\nset cb.hi = 3\nnode mb math 705 250\nnode one number 705 420\n"
                + "node ma math 940 300\nset ma.op = add\nnode m5 math 1175 300\nnode st stretch 1410 80\nnode da dance 1645 80\n"
                + "set da.ripple = 100\nset da.swell = 0\nnode li drawnline 1880 80\nnode la layer 2115 0\nnode out brush 2350 0\n"
                + "wire p1.o -> sb.length\nwire p1.o -> sl.length\nwire p2.o -> sl.fade\nwire p3.o -> sb.bpm\nwire p3.o -> sl.bpm\n"
                + "wire p4.o -> sb.beats\nwire p4.o -> sl.beats\nwire m1.o -> mx.c1\nwire m2.o -> mx.c2\nwire sb.o -> mx.m\n"
                + "wire ki.o -> fa.a\nwire fa.o -> mu.a\nwire sb.o -> cu.a\nwire cu.o -> mu.b\nwire mu.o -> mp.a\nwire p8.o -> mp.b\n"
                + "wire mx.o -> wh.c1\nwire mp.o -> wh.m\nwire wv.o -> ms.a\nwire p9.o -> ms.b\nwire wh.o -> ad.a\nwire ms.o -> ad.hue\n"
                + "wire ba.o -> cb.a\nwire cb.o -> mb.a\nwire p6.o -> mb.b\nwire one.o -> ma.a\nwire mb.o -> ma.b\nwire ma.o -> m5.a\n"
                + "wire p5.o -> m5.b\nwire pen.o -> st.a\nwire m5.o -> st.amount\nwire st.o -> da.a\nwire p7.o -> da.ripple\n"
                + "wire da.o -> li.a\nwire li.o -> la.a\nwire ad.o -> la.c\nwire sl.o -> la.opacity\nwire la.o -> out.1\n");
    }

    private AlcGraphBrushes() {
    }

    private static void add(String name, String text) {
        BUILT_IN.put(name, "nodebrush = 1\nname = " + name + "\n" + text);
    }
}
