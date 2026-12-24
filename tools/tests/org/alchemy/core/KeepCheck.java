package org.alchemy.core;

import java.awt.Color;
import java.awt.geom.GeneralPath;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Brush Lab Keep (life.keep): a brush keeps its last N strokes; one more dissolves its oldest, other brushes never. */
public class KeepCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static AlcShape shape() {
        GeneralPath g = new GeneralPath();
        g.moveTo(0, 0);
        g.lineTo(10, 10);
        g.lineTo(0, 10);
        g.closePath();
        return new AlcShape(g, Color.RED, 255, AlcConstants.STYLE_FILL, 1);
    }

    static AlcShape[] stroke(Map<AlcShape, Boolean> on) {
        AlcShape[] a = {shape(), null, shape()};
        on.put(a[0], Boolean.TRUE);
        on.put(a[2], Boolean.TRUE);
        return a;
    }

    public static void main(String[] args) {
        // ---- the recipe
        String old = AlcRecipe.parse("name = Old\npath.wave = 12\nlayer = lines\n").write();
        need(old.indexOf("life.") < 0 && AlcRecipe.parse(old).write().equals(old), "an old brush has no Life lines and writes back unchanged");
        AlcRecipe r = AlcRecipe.parse("name = Embers\nlife.keep = 12\nlife.dissolve = 900\nlife.start = beat\nlayer = dots\n"
                + "wire = life.keep <- Pressure, straight, 0.5 .. 1, ink\n");
        need(r.get("life.keep") == 12 && r.get("life.dissolve") == 900 && "beat".equals(r.lifeStart), "Keep, Dissolve and Start read");
        need(r.wiresFor("life.keep").size() == 1, "a wire on Keep is kept");
        need(AlcRecipe.parse(r.write()).write().equals(r.write()) && r.copy().write().equals(r.write()), "a Keep brush round-trips and copies whole");
        need(r.canonical().containsKey("life.keep") && "beat".equals(r.canonical().get("life.start")), "variations can change Keep and Start");
        AlcRecipe v = r.copy();
        v.applyOver("life.start", "nonsense");
        need("now".equals(v.lifeStart), "an unknown Start reads as at once");
        need(AlcRecipe.range("life.keep").max == 24 && AlcRecipe.range("life.keep").def == 0, "Keep: 0 (off) .. 24, off by default");
        need(AlcRecipe.range("L1.keep") == null && !r.has("L1.keep") && r.has("life.keep"), "Keep is brush-wide, not a layer setting");
        need(AlcRecipe.keepCount(0) == 0 && AlcRecipe.keepCount(1) == 3 && AlcRecipe.keepCount(2.4f) == 3
                && AlcRecipe.keepCount(12) == 12 && AlcRecipe.keepCount(99) == 24, "Keep is off, or 3..24 (1 and 2 keep 3)");
        AlcRecipe fresh = new AlcRecipe();
        fresh.set("life.keep", 50);
        need(fresh.get("life.keep") == 24, "Keep is clamped to 24");

        // ---- dissolving
        Map<AlcShape, Boolean> on = new IdentityHashMap<AlcShape, Boolean>();
        AlcStrokeKeep k = new AlcStrokeKeep();
        List<AlcShape[]> a = new ArrayList<AlcShape[]>();
        for (int i = 0; i < 3; i++) {
            a.add(stroke(on));
            k.add("A", 3, 1000, AlcStrokeKeep.NOW, a.get(i), null);
        }
        List<AlcShape[]> b = new ArrayList<AlcShape[]>();
        for (int i = 0; i < 5; i++) {
            b.add(stroke(on));
            k.add("B", 4, 1000, AlcStrokeKeep.NOW, b.get(i), null);
        }
        Map<AlcShape, Boolean> gone = k.step(0, false, false, false, on);
        need(gone.isEmpty() && a.get(0)[0].getAlpha() == 255, "three A strokes with Keep 3: nothing dissolves, B's strokes don't count");
        need(b.get(0)[0].getAlpha() == 255 && k.fading() == 1, "five B strokes with Keep 4: B's oldest starts to dissolve");
        k.step(500, false, false, false, on);
        int mid = b.get(0)[0].getAlpha();
        need(mid > 0 && mid < 255 && b.get(0)[2].getAlpha() == mid && b.get(1)[0].getAlpha() == 255, "halfway: B's oldest is fading, the rest are as drawn");
        a.add(stroke(on));
        k.add("A", 3, 1000, AlcStrokeKeep.NOW, a.get(3), null);
        k.step(600, false, false, false, on);
        need(k.fading() == 2 && a.get(1)[0].getAlpha() == 255, "a fourth A stroke: A's oldest starts too, the second stays");
        gone = k.step(1100, false, false, true, on);
        need(gone.isEmpty(), "dissolved while the pen is down: it waits (Undo stays in step)");
        gone = k.step(1110, false, false, false, on);
        need(gone.containsKey(b.get(0)[0]) && gone.containsKey(b.get(0)[2]) && gone.size() == 2, "pen up: B's dissolved stroke leaves the canvas, nothing else");
        for (AlcShape s : gone.keySet()) {
            on.remove(s);
        }
        gone = k.step(1700, false, false, false, on);
        need(gone.containsKey(a.get(0)[0]) && !gone.containsKey(a.get(1)[0]), "then A's oldest, after its own Dissolve");
        for (AlcShape s : gone.keySet()) {
            on.remove(s);
        }
        need(k.size() == 7, "seven strokes are left: three A, four B (" + k.size() + ")");

        // a stroke grows a shape after it was kept (a Live wire adds a line): it dissolves too
        AlcStrokeKeep g = new AlcStrokeKeep();
        Map<AlcShape, Boolean> on2 = new IdentityHashMap<AlcShape, Boolean>();
        AlcShape[] first = stroke(on2);
        g.add("C", 3, 1000, AlcStrokeKeep.NOW, first, null);
        AlcShape extra = shape();
        on2.put(extra, Boolean.TRUE);
        List<AlcShape> mirror = new ArrayList<AlcShape>();
        mirror.add(extra);
        g.addExtra(first, mirror);
        first[1] = shape();
        on2.put(first[1], Boolean.TRUE);
        for (int i = 0; i < 3; i++) {
            g.add("C", 3, 1000, AlcStrokeKeep.NOW, stroke(on2), null);
        }
        g.step(0, false, false, false, on2);
        g.step(500, false, false, false, on2);
        need(first[1].getAlpha() < 255 && extra.getAlpha() < 255, "a shape the stroke made later, and one an affect made from it, dissolve with it");

        // Start on the beat / bar
        AlcStrokeKeep t = new AlcStrokeKeep();
        Map<AlcShape, Boolean> on3 = new IdentityHashMap<AlcShape, Boolean>();
        for (int i = 0; i < 4; i++) {
            t.add("D", 3, 1000, AlcStrokeKeep.BEAT, stroke(on3), null);
        }
        t.step(0, false, false, false, on3);
        need(t.fading() == 0, "Start on the beat: nothing dissolves between beats");
        t.step(10, true, false, false, on3);
        need(t.fading() == 1, "and the oldest starts on the beat");
        AlcStrokeKeep bar = new AlcStrokeKeep();
        for (int i = 0; i < 4; i++) {
            bar.add("E", 3, 1000, AlcStrokeKeep.BAR, stroke(on3), null);
        }
        bar.step(0, true, false, false, on3);
        need(bar.fading() == 0, "Start on the bar: a beat isn't enough");
        bar.step(10, true, true, false, on3);
        need(bar.fading() == 1, "the bar is");

        // Undo: a stroke taken off the canvas is forgotten, and doesn't count
        AlcStrokeKeep u = new AlcStrokeKeep();
        Map<AlcShape, Boolean> on4 = new IdentityHashMap<AlcShape, Boolean>();
        AlcShape[] last = null;
        for (int i = 0; i < 4; i++) {
            last = stroke(on4);
            u.add("F", 3, 1000, AlcStrokeKeep.NOW, last, null);
        }
        on4.remove(last[0]);
        on4.remove(last[2]);
        u.step(0, false, false, false, on4);
        need(u.size() == 3 && u.fading() == 0, "the fourth stroke undone: three left, nothing dissolves");
        u.clear();
        need(u.size() == 0, "cleared");
        // the Lab's note and Brush Cost: past 12 it warns
        need(AlcBrushLabWindow.lifeNote(0, false).startsWith("Keep is off"), "Keep 0: the note says every stroke stays");
        need(AlcBrushLabWindow.lifeNote(2, false).startsWith("Keeps 3"), "Keep 2: the note says it keeps 3");
        need(AlcBrushLabWindow.lifeNote(12, false).indexOf("overkill") < 0, "Keep 12: no warning");
        need(AlcBrushLabWindow.lifeNote(20, false).indexOf("overkill") > 0 && AlcBrushLabWindow.lifeNote(20, false).indexOf("20 times") > 0,
                "Keep 20: the note warns it's overkill and costs up to 20 times one");
        AlcRecipe heavy = AlcRecipe.parse("name = Many\nlife.keep = 20\nlayer = dots\n");
        AlcRecipe light = AlcRecipe.parse("name = Few\nlife.keep = 12\nlayer = dots\n");
        AlcCostProbe.Part p = AlcCostProbe.keepCause(heavy, true);
        need(p != null && p.what.startsWith("Keep 20") && p.what.indexOf("worked out every frame") > 0 && p.moving,
                "Brush Cost names Keep 20 as a cause (moving strokes: worked out every frame too)");
        need(AlcCostProbe.keepCause(light, true) == null && AlcCostProbe.keepCause(new AlcRecipe(), false) == null, "and not Keep 12 or off");
        System.out.println(fails == 0 ? "KEEP OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
