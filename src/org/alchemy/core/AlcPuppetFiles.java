/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.geom.Rectangle2D;
import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.swing.Timer;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * Kinseam puppets kept in files. A puppet's file is an SVG: the parts as any drawing app shows them, and the puppet
 * itself (pivots, joints, nodes) tucked inside, as a living SVG does. The one on the canvas is kept by itself.
 */
final class AlcPuppetFiles {

    private AlcPuppetFiles() {
    }

    private static Timer soon;

    static File folder() {
        return new File(System.getProperty("kinseam.puppetsDir", "Puppets"));
    }

    /** The one worked on last: kept while it changes, and still there after it is taken off the canvas */
    static File last() {
        return new File(folder(), "Last puppet.svg");
    }

    static List<String> names() {
        List<String> l = new ArrayList<String>();
        File[] all = folder().listFiles();
        for (File f : all == null ? new File[0] : all) {
            if (f.getName().toLowerCase().endsWith(".svg") && !f.equals(last())) {
                l.add(f.getName().substring(0, f.getName().length() - 4));
            }
        }
        Collections.sort(l, String.CASE_INSENSITIVE_ORDER);
        return l;
    }

    static File named(String name) {
        return new File(folder(), AlcScenes.safe(name) + ".svg");
    }

    static void keepSoon() {
        if (soon == null) {
            soon = new Timer(1500, new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    keepNow();
                }
            });
            soon.setRepeats(false);
        }
        if (AlcPuppets.get().active()) {
            soon.restart();
        } else {
            soon.stop();   // the last one stays as it was
        }
    }

    /** Kinseam closes, or the puppet hasn't changed for a moment */
    static void keepNow() {
        if (Alchemy.HELPER) {
            return;   // the artist's own stays the last one
        }
        if (soon == null || !AlcPuppets.get().active()) {
            return;
        }
        soon.stop();
        try {
            save(last(), AlcPuppets.get().snap());
        } catch (IOException e) {
            System.err.println("Kinseam: could not keep the puppet - " + e);
        }
    }

    static void save(File f, AlcPuppet p) throws IOException {
        Rectangle2D b = p.box();
        if (b == null) {
            throw new IOException("the puppet has no parts yet");
        }
        StringBuilder s = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<svg xmlns=\"http://www.w3.org/2000/svg\" xmlns:kinseam=\"")
                .append(AlcLiving.NS).append("\" viewBox=\"").append(b.getX() - 10).append(' ').append(b.getY() - 10).append(' ')
                .append(b.getWidth() + 20).append(' ').append(b.getHeight() + 20).append("\">\n<metadata><kinseam:puppet version=\"")
                .append(AlcPuppet.VERSION).append("\">").append(AlcLiving.pack(p.write())).append("</kinseam:puppet></metadata>\n");
        for (AlcPuppet.Node n : p.parts()) {
            s.append("<g id=\"").append(xml(n.title())).append("\">");
            for (AlcPuppet.Art a : n.art) {
                s.append("<path fill=\"").append(String.format("#%06x", a.colour.getRGB() & 0xffffff)).append('"');
                if (a.alpha < 255) {
                    s.append(" fill-opacity=\"").append(a.alpha / 255f).append('"');
                }
                if (a.path.getWindingRule() == java.awt.geom.GeneralPath.WIND_EVEN_ODD) {
                    s.append(" fill-rule=\"evenodd\"");
                }
                s.append(" d=\"").append(AlcClip.pathText(a.path)).append("\"/>");
            }
            s.append("</g>\n");
        }
        s.append("</svg>\n");
        File parent = f.getAbsoluteFile().getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("could not make the folder " + parent);
        }
        File tmp = new File(f.getPath() + ".tmp");
        FileOutputStream out = new FileOutputStream(tmp);
        try {
            out.write(s.toString().getBytes("UTF-8"));
        } finally {
            out.close();
        }
        java.nio.file.Files.move(tmp.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    private static String xml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    /** The puppet in an SVG (its own file, or a living SVG drawn on one); null: there is none. Nothing outside the file is fetched */
    static AlcPuppet read(File f) throws IOException {
        InputStream in = new BufferedInputStream(new FileInputStream(f), 1 << 16);
        try {
            XMLInputFactory x = XMLInputFactory.newInstance();
            x.setProperty(XMLInputFactory.SUPPORT_DTD, Boolean.FALSE);
            x.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
            XMLStreamReader r = x.createXMLStreamReader(in);
            while (r.hasNext()) {
                if (r.next() == XMLStreamConstants.START_ELEMENT && AlcLiving.NS.equals(r.getNamespaceURI())) {
                    if (r.getLocalName().equals("puppet")) {
                        return AlcPuppet.read(AlcLiving.unpack(r.getElementText()));
                    }
                    if (r.getLocalName().equals("drawing")) {
                        String t = AlcLivingDrawing.read(AlcLiving.unpack(r.getElementText())).puppet;
                        return t == null ? null : AlcPuppet.read(t);
                    }
                }
            }
            return null;
        } catch (XMLStreamException e) {
            throw new IOException("not an SVG Kinseam can read");
        } finally {
            in.close();
        }
    }

    /** Any SVG as a puppet: one it holds, or its picture made into parts. split: each piece is one */
    static AlcPuppet open(File f, boolean split) throws IOException {
        AlcPuppet p = f.length() > 60000000 ? null : read(f);
        if (p != null && p.hasParts()) {
            return p;
        }
        InputStream in = new FileInputStream(f);
        try {
            AlcSvg.Doc d = AlcSvg.doc(in, f.length());
            AlcCanvas c = Alchemy.canvas;
            String name = f.getName().replaceAll("(?i)\\.svg$", "");
            return AlcPuppetMaker.fromSvg(d, split, name, Math.max(1, c.getWidth()), Math.max(1, c.getHeight()));
        } catch (AlcSvg.Refused e) {
            throw new IOException(e.getMessage());
        } finally {
            in.close();
        }
    }
}
