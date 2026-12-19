package org.alchemy.core;

import java.awt.Color;
import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.io.File;
import java.util.*;

/** Clips: a clip saves to a .kclip file and comes back the same */
public class ClipFileCheck {

    static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
        System.out.println("ok   " + what);
    }

    static List<float[]> segs(GeneralPath p) {
        List<float[]> out = new ArrayList<float[]>();
        float[] c = new float[6];
        for (PathIterator it = p.getPathIterator(null); !it.isDone(); it.next()) {
            int t = it.currentSegment(c);
            float[] s = new float[7];
            s[0] = t;
            System.arraycopy(c, 0, s, 1, 6);
            out.add(s);
        }
        return out;
    }

    static boolean samePath(GeneralPath a, GeneralPath b) {
        List<float[]> x = segs(a), y = segs(b);
        if (x.size() != y.size()) {
            return false;
        }
        for (int i = 0; i < x.size(); i++) {
            int n = (int) x.get(i)[0];
            int pts = n == PathIterator.SEG_CUBICTO ? 6 : n == PathIterator.SEG_QUADTO ? 4 : n == PathIterator.SEG_CLOSE ? 0 : 2;
            if (x.get(i)[0] != y.get(i)[0]) {
                return false;
            }
            for (int j = 1; j <= pts; j++) {
                if (Math.abs(x.get(i)[j] - y.get(i)[j]) > 0.001f) {
                    return false;
                }
            }
        }
        return true;
    }

    public static void main(String[] args) throws Exception {
        File dir = new File(System.getProperty("java.io.tmpdir"), "clipfilecheck-" + System.nanoTime());
        System.setProperty("kinseam.clipsDir", dir.getPath());

        GeneralPath p = new GeneralPath();
        p.moveTo(1.5f, -2f);
        p.lineTo(10, 3.25f);
        p.quadTo(4, 5, 6, 7);
        p.curveTo(1, 2, 3, 4, 5.5f, 6.5f);
        p.closePath();
        check(samePath(p, AlcClip.parsePath(AlcClip.pathText(p))), "a path with M L Q C Z comes back the same");

        AlcClip c = new AlcClip();
        c.name = "Logo";
        c.w = 300;
        c.h = 200.5f;
        AlcClip.Stroke s = new AlcClip.Stroke();
        s.brush = "Pulse Shapes";
        s.fields.put("PulseDots.spacing", "12");
        s.fields.put("PulseDots.beat", "true");
        s.color = 0xff00ff00;
        s.alpha = 200;
        s.style = 1;
        s.blend = 2;
        s.lineWidth = 3.5f;
        s.pens.add(new AlcClip.Pen('P', 0, -10, 5, 0.8f, 1));
        s.pens.add(new AlcClip.Pen('D', 16, -5, 6, 0.7f, 1));
        s.pens.add(new AlcClip.Pen('R', 40, 0, 7, 0f, 1));
        c.strokes.add(s);
        AlcClip.Stroke s2 = new AlcClip.Stroke();
        s2.brush = "Kintsugi";
        s2.pens.add(new AlcClip.Pen('P', 500, 1, 1, 1f, 0));
        s2.pens.add(new AlcClip.Pen('R', 600, 2, 2, 0f, 0));
        c.strokes.add(s2);
        AlcClip.Still st = new AlcClip.Still();
        st.brush = "MidiBrush";
        st.path = p;
        st.color = 0x80ff0000;
        st.alpha = 128;
        st.style = 2;
        st.blend = 0;
        st.lineWidth = 1;
        c.stills.add(st);
        AlcClip.save(c);
        check(new File(dir, "Logo" + AlcClip.EXT).isFile(), "saved as Clips/Logo.kclip");

        AlcClip b = AlcClip.load("Logo");
        check("Logo".equals(b.name) && b.w == 300 && b.h == 200.5f, "name and size come back");
        check(b.strokes.size() == 2, "two strokes come back");
        AlcClip.Stroke bs = b.strokes.get(0);
        check("Pulse Shapes".equals(bs.brush) && bs.fields.equals(s.fields), "brush and its settings come back");
        check(bs.color == 0xff00ff00 && bs.alpha == 200 && bs.style == 1 && bs.blend == 2 && bs.lineWidth == 3.5f,
                "colour, alpha, style, blend and weight come back");
        check(bs.pens.size() == 3, "every pen event comes back");
        AlcClip.Pen pn = bs.pens.get(1);
        check(pn.kind == 'D' && pn.t == 16 && pn.x == -5 && pn.y == 6 && pn.p == 0.7f && pn.type == 1, "a pen event comes back exactly");
        check(b.strokes.get(1).pens.get(0).t == 500, "the second stroke keeps its time");
        check(b.stills.size() == 1 && "MidiBrush".equals(b.stills.get(0).brush) && b.stills.get(0).color == 0x80ff0000
                && samePath(p, b.stills.get(0).path), "the still shapes come back");

        check(!AlcClip.safe("a/b:c").contains("/") && !AlcClip.safe("a/b:c").contains(":"), "a name with / and : is made safe");
        check(AlcClip.names().contains("Logo"), "the clip is listed");
        AlcClip.delete("Logo");
        check(!AlcClip.names().contains("Logo"), "a deleted clip is gone");

        long[] q = AlcClip.squeezePauses(new long[]{0, 500, 9000, 9100}, 2000);
        check(Arrays.equals(q, new long[]{0, 500, 2500, 2600}), "pauses longer than 2 s are cut to 2 s");
        System.out.println("ClipFileCheck OK");
    }
}
