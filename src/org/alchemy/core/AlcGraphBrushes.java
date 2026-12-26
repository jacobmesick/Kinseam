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
        // the playful nodes: Happy Accidents, then Sound Bodies
        add("Folded Nib", "node pr src-pressure 0 -80\nnode pen pen 0 30\nnode sm smooth 250 70\nset sm.smooth = 35\nnode cu curve 250 -140\nset cu.lo = 0.55\nset cu.hi = 1\n"
                + "node ni nib 500 -80\nset ni.width = 44\nset ni.thickness = 6\nset ni.held = with the pen\nnode al alternate 500 160\nset al.c1 = #ffb454\n"
                + "set al.c2 = #c2407f\nnode l1 layer 750 50\nnode out brush 1000 50\nwire pen.o -> sm.a\nwire pr.o -> cu.a\nwire sm.o -> ni.a\nwire cu.o -> ni.width\n"
                + "wire ni.o -> l1.a\nwire al.o -> l1.c\nwire l1.o -> out.1\n");
        add("Kick Spray", "node ki src-kick 0 -110\nnode pen pen 0 20\nnode ra src-random 500 -240\nnode tr travel 250 -90\nset tr.takes = 0.5\nnode cu curve 500 -110\n"
                + "set cu.lo = 0.6\nset cu.hi = 1.7\nset cu.shape = ease out\nnode cs curve 750 -280\nset cs.lo = 0.25\nnode sp spray 750 -70\nset sp.radius = 32\n"
                + "set sp.density = 170\nset sp.soft = 55\nnode do dots 1000 -260\nset do.size = 6\nnode rm ramp 1000 -60\nset rm.by = by chance\nset rm.colours = 4\n"
                + "set rm.c1 = #4cd5f0\nset rm.c2 = #5b5bf0\nset rm.c3 = #a84af0\nset rm.c4 = #f04a9a\nnode l1 layer 1250 -140\nnode out brush 1500 -140\n"
                + "wire ki.o -> tr.a\nwire tr.o -> cu.a\nwire cu.o -> sp.radius\nwire pen.o -> sp.a\nwire ra.o -> cs.a\nwire cs.o -> do.size\nwire sp.o -> do.a\n"
                + "wire do.o -> l1.a\nwire rm.o -> l1.c\nwire l1.o -> out.1\n");
        add("Thrown Paint", "node sd src-speed 250 50\nnode pen pen 0 150\nnode ra src-random 250 310\nnode al along 250 170\nset al.spacing = 6\nnode cs curve 500 380\n"
                + "set cs.lo = 0.2\nset cs.hi = 1.1\nnode cu curve 500 10\nset cu.lo = 1\nset cu.hi = 8\nnode sc scatter 500 210\nset sc.scatter = 260\n"
                + "set sc.throw = along\nnode d1 dots 750 310\nset d1.size = 11\nnode d2 dots 750 120\nset d2.size = 5\nset d2.stretch = 1\nnode cg curve 500 -200\n"
                + "set cg.hi = 2\nnode g1 gradient 750 -90\nset g1.c1 = #4a8df0\nset g1.c2 = #f7c84a\nset g1.c3 = #f0524a\nnode l1 layer 1000 -50\nnode l2 layer 1000 160\n"
                + "node out brush 1250 60\nwire pen.o -> al.a\nwire al.o -> sc.a\nwire al.o -> d1.a\nwire sc.o -> d2.a\nwire sd.o -> sc.scatter\nwire ra.o -> cs.a\n"
                + "wire cs.o -> d1.size\nwire cs.o -> d2.size\nwire sd.o -> cu.a\nwire cu.o -> d2.stretch\nwire sd.o -> cg.a\nwire cg.o -> g1.a\nwire d2.o -> l1.a\n"
                + "wire d1.o -> l2.a\nwire g1.o -> l1.c\nwire g1.o -> l2.c\nwire l1.o -> out.1\nwire l2.o -> out.2\n");
        add("Spun Hatching", "node ba src-bass 0 40\nnode pen pen 0 170\nnode di strokedirection 250 -100\nnode cu curve 250 80\nset cu.lo = 0.7\nset cu.hi = 1.25\n"
                + "node ry rays 500 120\nset ry.spacing = 5\nset ry.length = 78\nset ry.width = 1.8\nset ry.way = mirrored\nnode gr gradient 500 -90\nset gr.c1 = #4a78f0\n"
                + "set gr.c2 = #4af07a\nset gr.c3 = #f4f04a\nnode l1 layer 750 10\nnode out brush 1000 10\nwire ba.o -> cu.a\nwire cu.o -> ry.length\nwire pen.o -> ry.a\n"
                + "wire di.o -> gr.a\nwire ry.o -> l1.a\nwire gr.o -> l1.c\nwire l1.o -> out.1\n");
        add("Beat Beads", "node pen pen 0 -160\nnode sd src-speed 0 100\nnode ki src-kick 0 -40\nnode al along 250 -30\nset al.spacing = 24\nnode cu curve 250 120\n"
                + "set cu.lo = 0.45\nset cu.hi = 1.6\nnode ck curve 250 -230\nset ck.lo = 0.6\nset ck.hi = 1.3\nset ck.shape = ease out\nnode d1 dots 500 10\n"
                + "set d1.size = 26\nnode d2 dots 500 -190\nset d2.size = 8\nnode a1 alternate 500 200\nset a1.every = 3\nset a1.c1 = #3fc79a\nset a1.c2 = #e0563f\n"
                + "set a1.swap = beat\nset a1.fade = 120\nnode l1 layer 750 100\nnode l2 layer 750 -120\nset l2.c1 = #fff4dc\nnode out brush 1000 -10\nwire pen.o -> al.a\n"
                + "wire al.o -> d1.a\nwire al.o -> d2.a\nwire sd.o -> cu.a\nwire cu.o -> d1.size\nwire ki.o -> ck.a\nwire ck.o -> d2.size\nwire d1.o -> l1.a\n"
                + "wire a1.o -> l1.c\nwire d2.o -> l2.a\nwire l1.o -> out.1\nwire l2.o -> out.2\n");
        add("Bass Wiggle", "node ba src-bass 0 20\nnode pen pen 0 150\nnode cu curve 250 80\nset cu.lo = 0.45\nset cu.hi = 1.5\nnode w1 wave 500 -60\nset w1.wave = 20\n"
                + "set w1.wavelength = 48\nnode w2 wave 500 110\nset w2.wave = 13\nset w2.wavelength = 48\nnode w3 wave 500 280\nset w3.wave = 6\nset w3.wavelength = 48\n"
                + "node r1 ribbon 750 -50\nset r1.width = 3\nnode r2 ribbon 750 100\nset r2.width = 2\nnode r3 ribbon 750 250\nset r3.width = 1.5\n"
                + "node l1 layer 1000 -120\nset l1.c1 = #ff9238\nnode l2 layer 1000 100\nset l2.c1 = #ffd08a\nnode l3 layer 1000 310\nset l3.c1 = #fff6e4\n"
                + "node out brush 1250 100\nwire ba.o -> cu.a\nwire cu.o -> w1.wave\nwire cu.o -> w2.wave\nwire cu.o -> w3.wave\nwire pen.o -> w1.a\nwire pen.o -> w2.a\n"
                + "wire pen.o -> w3.a\nwire w1.o -> r1.a\nwire w2.o -> r2.a\nwire w3.o -> r3.a\nwire r1.o -> l1.a\nwire r2.o -> l2.a\nwire r3.o -> l3.a\n"
                + "wire l1.o -> out.1\nwire l2.o -> out.2\nwire l3.o -> out.3\n");
        add("String Art", "node ba src-bass 0 -140\nnode pen pen 0 -270\nnode cu curve 250 -200\nset cu.lo = 0.75\nset cu.hi = 1.1\nnode ry rays 500 -310\nset ry.spacing = 6\n"
                + "set ry.length = 420\nset ry.width = 0.8\nset ry.way = along\nnode rm ramp 500 -90\nset rm.by = along\nset rm.colours = 4\nset rm.c1 = #46d68a\n"
                + "set rm.c2 = #46b4e8\nset rm.c3 = #6a50f0\nset rm.c4 = #e84ad0\nnode l1 layer 750 -180\nset l1.opacity = 190\nnode out brush 1000 -180\n"
                + "wire ba.o -> cu.a\nwire cu.o -> ry.length\nwire pen.o -> ry.a\nwire ry.o -> l1.a\nwire rm.o -> l1.c\nwire l1.o -> out.1\n");
        add("Shell", "node pen pen 0 120\nnode sm smooth 250 190\nset sm.smooth = 40\nnode ov overshoot 500 330\nset ov.throw = 280\nset ov.sideways = 30\nset ov.copies = 4\n"
                + "node we weave 750 340\nset we.spacing = 5\nset we.width = 0.8\nnode ri ribbon 750 580\nset ri.width = 1.2\nnode rm ramp 750 -10\nset rm.by = along\n"
                + "set rm.colours = 4\nset rm.c1 = #46c8e8\nset rm.c2 = #7a5af0\nset rm.c3 = #e84ad0\nset rm.c4 = #ff8a4a\nnode l1 layer 1000 200\nnode l2 layer 1000 410\n"
                + "set l2.c1 = #f2e6ff\nset l2.opacity = 130\nnode out brush 1250 310\nwire pen.o -> sm.a\nwire sm.o -> ov.a\nwire ov.o -> we.a\nwire ov.o -> ri.a\n"
                + "wire we.o -> l1.a\nwire rm.o -> l1.c\nwire ri.o -> l2.a\nwire l1.o -> out.1\nwire l2.o -> out.2\n");
        add("Moon Loop", "node wv src-wave-16-bars 0 -130\nnode pen pen 0 -250\nnode cu curve 250 -180\nset cu.lo = 1\nset cu.hi = 1.5\nnode we weave 500 -280\n"
                + "set we.join = times\nset we.times = 2\nset we.spacing = 5\nset we.width = 0.8\nnode rm ramp 500 -20\nset rm.by = along\nset rm.colours = 4\n"
                + "set rm.c1 = #e84ac0\nset rm.c2 = #f07a4a\nset rm.c3 = #f7d34a\nset rm.c4 = #b4f04a\nnode l1 layer 750 -130\nnode out brush 1000 -130\n"
                + "wire wv.o -> cu.a\nwire cu.o -> we.times\nwire pen.o -> we.a\nwire we.o -> l1.a\nwire rm.o -> l1.c\nwire l1.o -> out.1\n");
        add("Spider Silk", "node ba src-bass 0 -70\nnode pen pen 0 60\nnode cu curve 250 -130\nset cu.lo = 0.7\nset cu.hi = 1.25\nnode we weave 500 -200\nset we.join = near\n"
                + "set we.spacing = 10\nset we.reach = 85\nset we.width = 0.9\nnode ri ribbon 500 420\nset ri.width = 1.4\nnode rm ramp 500 70\nset rm.by = along\n"
                + "set rm.colours = 4\nset rm.c1 = #4af0a0\nset rm.c2 = #4ac8f0\nset rm.c3 = #5a5af0\nset rm.c4 = #d04af0\nnode l1 layer 750 30\nnode l2 layer 750 250\n"
                + "set l2.c1 = #e4f4ff\nset l2.opacity = 170\nnode out brush 1000 140\nwire ba.o -> cu.a\nwire cu.o -> we.reach\nwire pen.o -> we.a\nwire pen.o -> ri.a\n"
                + "wire we.o -> l1.a\nwire rm.o -> l1.c\nwire ri.o -> l2.a\nwire l1.o -> out.1\nwire l2.o -> out.2\n");
        add("Wings", "node pen pen 0 140\nnode sm smooth 250 160\nset sm.smooth = 40\nnode ov overshoot 500 -30\nset ov.throw = 300\nset ov.sideways = 45\nset ov.copies = 1\n"
                + "node we weave 750 -200\nset we.spacing = 7\nset we.bow = 22\nset we.width = 1.5\nnode ri ribbon 750 410\nset ri.width = 3\nnode rm ramp 750 40\n"
                + "set rm.by = along\nset rm.colours = 5\nset rm.c1 = #36c4d8\nset rm.c2 = #4a5af0\nset rm.c3 = #f7cf4a\nset rm.c4 = #a8e84a\nset rm.c5 = #f0824a\n"
                + "node l1 layer 1000 10\nnode l2 layer 1000 230\nset l2.c1 = #ffffff\nnode out brush 1250 120\nwire pen.o -> sm.a\nwire sm.o -> ov.a\nwire ov.o -> we.a\n"
                + "wire sm.o -> ri.a\nwire we.o -> l1.a\nwire rm.o -> l1.c\nwire ri.o -> l2.a\nwire l1.o -> out.1\nwire l2.o -> out.2\n");
        add("Sunflowers", "node pen pen 0 -160\nnode sa spectrumalong 0 -40\nnode cu curve 250 -80\nset cu.lo = 0.4\nset cu.hi = 1.2\nnode sp spray 500 -160\nset sp.radius = 42\n"
                + "set sp.density = 130\nset sp.pattern = sunflower\nset sp.soft = 0\nnode do dots 750 -280\nset do.size = 6\nnode rm ramp 750 -90\nset rm.by = in turn\n"
                + "set rm.colours = 8\nset rm.c1 = #fff0a0\nset rm.c2 = #ffd257\nset rm.c3 = #ffb03f\nset rm.c4 = #ff8a3a\nset rm.c5 = #f45f3c\nset rm.c6 = #e0406a\n"
                + "set rm.c7 = #c23a9a\nset rm.c8 = #8e3ac0\nnode l1 layer 1000 -170\nnode out brush 1250 -170\nwire sa.o -> cu.a\nwire cu.o -> sp.density\n"
                + "wire pen.o -> sp.a\nwire sp.o -> do.a\nwire do.o -> l1.a\nwire rm.o -> l1.c\nwire l1.o -> out.1\n");
        add("Graffiti", "node pen pen 0 -90\nnode ra src-random 0 30\nnode cs curve 250 -30\nset cs.lo = 0.3\nnode sp spray 250 -270\nset sp.radius = 26\nset sp.density = 210\n"
                + "set sp.soft = 70\nset sp.builds = 100\nnode dr drips 250 180\nset dr.length = 130\nset dr.amount = 55\nset dr.runs = 2\nnode d1 dots 500 -270\n"
                + "set d1.size = 6\nnode ri ribbon 500 200\nset ri.width = 5\nnode d2 dots 500 350\nset d2.size = 8\nnode pa palette 500 -80\nset pa.c1 = #ff4f9a\n"
                + "set pa.c2 = #ff8cc0\nset pa.c3 = #ff4f9a\nset pa.c4 = #ffb0d4\nset pa.c5 = #ff6aaa\nnode l1 layer 750 100\nset l1.c1 = #ff4f9a\nnode l2 layer 750 -120\n"
                + "node l3 layer 750 310\nset l3.c1 = #ff4f9a\nnode out brush 1000 100\nwire pen.o -> sp.a\nwire pen.o -> dr.a\nwire ra.o -> cs.a\nwire cs.o -> d1.size\n"
                + "wire sp.o -> d1.a\nwire dr.o -> ri.a\nwire dr.t -> d2.a\nwire ri.o -> l1.a\nwire d1.o -> l2.a\nwire pa.o -> l2.c\nwire d2.o -> l3.a\n"
                + "wire l1.o -> out.1\nwire l2.o -> out.2\nwire l3.o -> out.3\n");
        add("Gear Vine", "node wv src-wave-4-bars 250 -150\nnode pen pen 0 0\nnode ba src-bass 0 130\nnode cu curve 250 130\nset cu.lo = 0.7\nset cu.hi = 1.3\n"
                + "node sm smooth 250 -10\nset sm.smooth = 40\nnode o1 orbit 500 -130\nset o1.radius = 30\nset o1.turn = 46\nset o1.arm = 50\nset o1.gear = 3\n"
                + "set o1.start = 360\nnode o2 orbit 500 110\nset o2.radius = 17\nset o2.turn = 46\nset o2.arm = 60\nset o2.gear = 4\nset o2.start = 360\n"
                + "node r1 ribbon 750 -150\nset r1.width = 1.6\nnode r2 ribbon 750 150\nset r2.width = 1.4\nnode r3 ribbon 750 0\nset r3.width = 2\n"
                + "node l1 layer 1000 -210\nset l1.c1 = #46b4e8\nnode l2 layer 1000 220\nset l2.c1 = #a07af0\nnode l3 layer 1000 10\nset l3.c1 = #f7cf4a\n"
                + "node out brush 1250 10\nwire pen.o -> sm.a\nwire sm.o -> o1.a\nwire sm.o -> o2.a\nwire sm.o -> r3.a\nwire wv.o -> o1.start\nwire wv.o -> o2.start\n"
                + "wire ba.o -> cu.a\nwire cu.o -> o1.radius\nwire cu.o -> o2.radius\nwire o1.o -> r1.a\nwire o2.o -> r2.a\nwire r1.o -> l1.a\nwire r2.o -> l2.a\n"
                + "wire r3.o -> l3.a\nwire l1.o -> out.1\nwire l2.o -> out.2\nwire l3.o -> out.3\n");
        add("Paper Flower", "node pr src-pressure 0 0\nnode pen pen 0 110\nnode cu curve 250 -50\nset cu.lo = 0.6\nset cu.hi = 1\nnode sm smooth 250 150\nset sm.smooth = 45\n"
                + "node ni nib 500 10\nset ni.width = 26\nset ni.thickness = 6\nnode re repeat 750 -80\nset re.kind = kaleido\nset re.copies = 9\n"
                + "node al alternate 750 90\nset al.c1 = #f0a85a\nset al.c2 = #c2407f\nset al.swap = bar\nset al.fade = 300\nnode l1 layer 1000 10\n"
                + "node out brush 1250 10\nwire pr.o -> cu.a\nwire cu.o -> ni.width\nwire pen.o -> sm.a\nwire sm.o -> ni.a\nwire ni.o -> re.a\nwire re.o -> l1.a\n"
                + "wire al.o -> l1.c\nwire l1.o -> out.1\n");
        add("Shockwave", "node ki src-kick 0 -30\nnode pen pen 0 100\nnode tr travel 250 -70\nset tr.takes = 0.7\nset tr.fades = 30\nnode cu curve 500 -110\nset cu.lo = 0.2\n"
                + "set cu.hi = 1.5\nnode sm smooth 500 90\nset sm.smooth = 35\nnode ni nib 750 -70\nset ni.width = 40\nset ni.thickness = 14\nnode al alternate 750 170\n"
                + "set al.c1 = #ff5a4a\nset al.c2 = #ffd8b0\nnode l1 layer 1000 60\nnode out brush 1250 60\nwire ki.o -> tr.a\nwire tr.o -> cu.a\nwire cu.o -> ni.width\n"
                + "wire pen.o -> sm.a\nwire sm.o -> ni.a\nwire ni.o -> l1.a\nwire al.o -> l1.c\nwire l1.o -> out.1\n");
        add("Sound Skyline", "node sa spectrumalong 0 320\nnode pen pen 0 530\nnode cu curve 250 370\nset cu.lo = 0.05\nset cu.hi = 1\nnode ry rays 500 480\nset ry.spacing = 9\n"
                + "set ry.length = 190\nset ry.width = 5\nnode ri ribbon 500 700\nset ri.width = 2\nnode rm ramp 500 130\nset rm.by = along\nset rm.colours = 4\n"
                + "set rm.c1 = #f04a7a\nset rm.c2 = #f7a04a\nset rm.c3 = #4ad8c0\nset rm.c4 = #5a7af0\nnode l1 layer 750 310\nnode l2 layer 750 530\nset l2.c1 = #f4f0ff\n"
                + "set l2.opacity = 160\nnode out brush 1000 420\nwire sa.o -> cu.a\nwire cu.o -> ry.length\nwire pen.o -> ry.a\nwire pen.o -> ri.a\nwire ry.o -> l1.a\n"
                + "wire rm.o -> l1.c\nwire ri.o -> l2.a\nwire l1.o -> out.1\nwire l2.o -> out.2\n");
        add("Breathing Shell", "node ba src-bass 0 140\nnode pen pen 0 270\nnode tr travel 250 130\nset tr.takes = 1.2\nnode cu curve 500 180\nset cu.lo = 0.4\nset cu.hi = 1.2\n"
                + "node sm smooth 500 380\nset sm.smooth = 40\nnode ov overshoot 750 300\nset ov.throw = 290\nset ov.sideways = 30\nset ov.copies = 11\n"
                + "node ri ribbon 1000 400\nset ri.width = 1.4\nnode r2 ribbon 1000 550\nset r2.width = 3\nnode rm ramp 1000 50\nset rm.by = in turn\nset rm.colours = 6\n"
                + "set rm.c1 = #d88af8\nset rm.c2 = #e85ac0\nset rm.c3 = #f0506a\nset rm.c4 = #f0784a\nset rm.c5 = #f0a03c\nset rm.c6 = #d8c43c\nnode l1 layer 1250 220\n"
                + "node l2 layer 1250 440\nset l2.c1 = #e8b0ff\nnode out brush 1500 330\nwire ba.o -> tr.a\nwire tr.o -> cu.a\nwire cu.o -> ov.throw\nwire pen.o -> sm.a\n"
                + "wire sm.o -> ov.a\nwire sm.o -> r2.a\nwire ov.o -> ri.a\nwire ri.o -> l1.a\nwire rm.o -> l1.c\nwire r2.o -> l2.a\nwire l1.o -> out.1\n"
                + "wire l2.o -> out.2\n");
        add("Feather Wings", "node sa spectrumalong 0 200\nset sa.way = there and back\nnode pen pen 0 400\nnode cu curve 250 210\nset cu.lo = 0.2\nset cu.hi = 1.2\n"
                + "node sm smooth 250 420\nset sm.smooth = 40\nnode o1 overshoot 500 170\nset o1.throw = 300\nset o1.sideways = 75\nset o1.copies = 1\n"
                + "node o2 overshoot 500 360\nset o2.throw = 300\nset o2.sideways = -75\nset o2.copies = 1\nnode w1 weave 750 -100\nset w1.spacing = 6\nset w1.bow = 20\n"
                + "set w1.width = 1.4\nnode w2 weave 750 470\nset w2.spacing = 6\nset w2.bow = -20\nset w2.width = 1.4\nnode ri ribbon 750 710\nset ri.width = 3\n"
                + "node g1 ramp 750 140\nset g1.by = along\nset g1.colours = 3\nset g1.c1 = #f7f0d8\nset g1.c2 = #46c8d8\nset g1.c3 = #4a5ae0\nnode l1 layer 1000 80\n"
                + "node l2 layer 1000 300\nnode l3 layer 1000 510\nset l3.c1 = #ffffff\nnode out brush 1250 300\nwire sa.o -> cu.a\nwire cu.o -> o1.throw\n"
                + "wire cu.o -> o2.throw\nwire pen.o -> sm.a\nwire sm.o -> o1.a\nwire sm.o -> o2.a\nwire sm.o -> ri.a\nwire o1.o -> w1.a\nwire o2.o -> w2.a\n"
                + "wire w1.o -> l1.a\nwire w2.o -> l2.a\nwire g1.o -> l1.c\nwire g1.o -> l2.c\nwire ri.o -> l3.a\nwire l1.o -> out.1\nwire l2.o -> out.2\n"
                + "wire l3.o -> out.3\n");
        add("Echo Tunnel", "node ki src-kick 0 -20\nnode pen pen 0 110\nnode cu curve 250 20\nset cu.lo = 0.35\nset cu.hi = 1.6\nset cu.shape = ease out\nnode ri ribbon 500 60\n"
                + "set ri.width = 9\nnode fe feedback 750 60\nset fe.echoes = 16\nset fe.every = 0.06\nset fe.zoom = -9\nset fe.turn = 5\nset fe.fade = 7\nset fe.hue = 9\n"
                + "node l1 layer 1000 60\nset l1.c1 = #ff5a8a\nnode out brush 1250 60\nwire ki.o -> cu.a\nwire cu.o -> ri.width\nwire pen.o -> ri.a\nwire ri.o -> fe.a\n"
                + "wire fe.o -> l1.a\nwire l1.o -> out.1\n");
        add("Paper Mandala", "node sa spectrumalong 0 40\nnode pen pen 0 250\nnode cu curve 250 20\nset cu.lo = 0.25\nset cu.hi = 1.3\nnode sm smooth 250 230\nset sm.smooth = 45\n"
                + "node ni nib 500 80\nset ni.width = 30\nset ni.thickness = 8\nnode re repeat 750 -20\nset re.kind = kaleido\nset re.copies = 11\n"
                + "node al alternate 750 150\nset al.c1 = #46d8c8\nset al.c2 = #5a7af0\nnode l1 layer 1000 70\nnode out brush 1250 70\nwire sa.o -> cu.a\n"
                + "wire cu.o -> ni.width\nwire pen.o -> sm.a\nwire sm.o -> ni.a\nwire ni.o -> re.a\nwire re.o -> l1.a\nwire al.o -> l1.c\nwire l1.o -> out.1\n");
    }

    private AlcGraphBrushes() {
    }

    private static void add(String name, String text) {
        BUILT_IN.put(name, "nodebrush = 1\nname = " + name + "\n" + text);
    }
}
