package org.alchemy.core;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** Living SVG: what is kept of a drawing comes back as it was, and a damaged or foreign file is told apart */
public class LivingSvgCheck {

    static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
        System.out.println("ok   " + what);
    }

    static AlcLivingDrawing.Stroke stroke(String brush, long start, int ms, long gone) {
        AlcLivingDrawing.Stroke s = new AlcLivingDrawing.Stroke();
        s.brush = brush;
        s.start = start;
        s.gone = gone;
        s.w = 800;
        s.h = 600;
        s.add('P', 0, 10.5f, 20.25f, 0.25f, 1, 0.3f, -0.4f, 0.5f);
        s.add('D', ms / 2, 100, 50, 0.75f, 1, 0.1f, 0.2f, 0);
        s.add('R', ms, 200, 80, 0, 1, 0, 0, 0);
        return s;
    }

    static boolean refused(String text, String why) {
        try {
            AlcLivingDrawing.read(text);
            return false;
        } catch (IOException e) {
            return e.getMessage().contains(why);
        }
    }

    static File file(String text) throws IOException {
        File f = File.createTempFile("living", ".svg");
        f.deleteOnExit();
        Files.write(f.toPath(), text.getBytes("UTF-8"));
        return f;
    }

    public static void main(String[] args) throws Exception {
        AlcLivingDrawing d = new AlcLivingDrawing();
        d.w = 800;
        d.h = 600;
        AlcLivingDrawing.Stroke a = stroke("Brush Lab", 5000, 400, 9000), b = stroke("A | odd = name\n", 8000, 600, -1);
        a.recipe = "name = Mine\nlayer = lines\n";
        a.seed = 123456789012345L;
        b.recipe = a.recipe;
        b.seed = 7L;
        b.place.translate(12, 0);
        a.turns.add(new Object[]{1, "p1", 0.25f});
        a.turns.add(new Object[]{1, "odd = pin", 2f});
        d.items.add(a);
        d.items.add(b);
        String text = d.write();
        AlcLivingDrawing r = AlcLivingDrawing.read(AlcLiving.unpack(AlcLiving.pack(text)));
        List<AlcLivingDrawing.Stroke> s = r.strokes();
        check(s.size() == 2 && r.w == 800 && r.h == 600, "both strokes come back, and the canvas size");
        check(s.get(0).recipe.equals(a.recipe) && s.get(1).recipe.equals(a.recipe), "each with its whole brush, said once in the file");
        check(s.get(0).seed == 123456789012345L && s.get(1).seed == 7L, "and its own seed");
        check(s.get(1).brush.equals(b.brush), "a brush name with odd characters");
        check(s.get(0).n == 3 && Math.abs(s.get(0).at(0, 0) - 10.5f) < 0.02 && Math.abs(s.get(0).at(1, 2) - 0.75f) < 0.01, "the pen's points and pressure");
        check(Math.abs(s.get(0).at(0, 3) - 0.3f) < 0.02 && Math.abs(s.get(0).at(0, 4) + 0.4f) < 0.02, "and its tilt");
        check(s.get(0).t[1] == 200 && s.get(0).length() == 400 && s.get(1).start - s.get(0).start == 3000, "and all its timing");
        List<Object[]> turns = s.get(0).turns;
        check(turns.size() == 2 && turns.get(0)[0].equals(1) && turns.get(0)[1].equals("p1") && turns.get(0)[2].equals(0.25f) && turns.get(1)[1].equals("odd = pin") && s.get(1).turns.isEmpty(),
                "the sliders turned while it was drawn, each with its pen event");
        AlcLivingDrawing.Stroke w = stroke("Brush Lab", 0, 400, -1);
        w.turned("p", 1);
        w.turned("p", 1);
        check(w.turns.isEmpty(), "a slider that stands still is not kept: it is in the recipe");
        w.turned("p", 1.5f);
        check(w.turns.size() == 1 && w.turns.get(0)[0].equals(2), "one that is turned is");
        check(s.get(0).gone == 4000 && s.get(1).gone == -1, "when the stroke limit took one off");
        check(s.get(1).place.getTranslateX() == 12, "where a moved stroke stands");
        check(r.write().equals(text), "saved again, it is the same");
        for (String l : text.split("\n")) {
            String k = l.substring(0, Math.max(0, l.indexOf('='))).toLowerCase();
            check(!k.contains("audio") && !k.contains("sound") && !k.contains("music"), "no sound in: " + k);
        }

        List<AlcLivingDrawing.Item> items = new ArrayList<AlcLivingDrawing.Item>(r.items);
        long[] starts = AlcLivingRun.starts(items), leaves = AlcLivingRun.leaves(items, starts);
        check(starts[0] == 0 && starts[1] > starts[0] && starts[1] <= 400 + AlcLiving.MAX_PAUSE, "drawn again in order, without the long pauses");
        check(leaves[0] >= starts[1] && leaves[1] == Long.MAX_VALUE, "a stroke that left the canvas leaves again, after the stroke that followed it began");

        check(refused(text.replace("version=1", "version=99"), "newer"), "a file from a newer Kinseam is refused");
        check(refused("nothing here", "damaged"), "a damaged recording is refused");
        check(AlcLivingDrawing.read(text + "pen=not numbers\nwhat=is this\n").strokes().size() == 2, "a damaged line costs only itself");
        String open = "<svg xmlns=\"http://www.w3.org/2000/svg\">", in = "<metadata><k:drawing xmlns:k=\"urn:kinseam:living\" version=\"1\">" + AlcLiving.pack(text) + "</k:drawing></metadata>";
        check(AlcLiving.read(file(open + "<path d=\"M0 0\"/></svg>")) == null, "an ordinary SVG holds only the picture");
        check(AlcLiving.read(file(open + in + "</svg>")).strokes().size() == 2, "a living one holds the strokes");
        File secret = file("secret");
        boolean leaked = false;
        try {
            AlcLivingDrawing x = AlcLiving.read(file("<!DOCTYPE svg [<!ENTITY e SYSTEM \"" + secret.toURI() + "\">]>" + open + "<k:drawing xmlns:k=\"urn:kinseam:living\">&e;</k:drawing></svg>"));
            leaked = x != null;
        } catch (IOException e) {
            leaked = String.valueOf(e.getMessage()).contains("secret");
        }
        check(!leaked, "a file can't pull another file in");
        System.exit(0);
    }
}
