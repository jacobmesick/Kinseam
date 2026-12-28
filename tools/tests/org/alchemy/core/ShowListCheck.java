package org.alchemy.core;

import java.io.File;
import java.util.Arrays;
import java.util.List;

/** The Show List: kept in order, stepped through both ways, and still right after renames, deletes and a restart. */
public class ShowListCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static void is(Object got, Object want, String what) {
        need(want.equals(got), what + (want.equals(got) ? "" : ": " + got + " not " + want));
    }

    public static void main(String[] a) throws Exception {
        File f = File.createTempFile("showlist", ".txt");
        f.delete();
        AlcShowList l = new AlcShowList(f);
        need(l.size() == 0 && l.next(1, null) == -1, "an empty list steps nowhere");
        l.add("brush:Ribbon");
        l.add("variation:Tide/Up tempo");
        l.add("preset:Vine/Soft");
        l.add("brush:Ribbon");
        l.add("nonsense");
        l.add("brush:");
        is(l.keys(), Arrays.asList("brush:Ribbon", "variation:Tide/Up tempo", "preset:Vine/Soft", "brush:Ribbon"), "only brushes, variations and presets go on; one can be on twice");

        is(AlcShowList.label("brush:Ribbon"), "Ribbon", "a brush's name");
        is(AlcShowList.label("variation:Tide/Up tempo"), "Tide: Up tempo", "a variation's");
        is(AlcShowList.label("preset:Vine/Soft"), "Vine: Soft", "a preset's");

        // stepping
        is(l.next(1, null), 0, "the first step takes the first");
        is(l.next(-1, null), 3, "or, going back, the last");
        l.at(0);
        is(l.next(1, "brush:Ribbon"), 1, "then the second");
        l.at(3);
        is(l.next(1, "brush:Ribbon"), 0, "after the last comes the first again");
        is(l.next(-1, "brush:Ribbon"), 2, "the second time round Ribbon is the fourth, not the first");
        l.at(1);
        is(l.next(1, "brush:Something else"), 2, "a brush picked off the list: on from where the list was");
        is(l.next(1, "preset:Vine/Soft"), 3, "one of the list picked by hand: on from that one");
        l.at(-1);
        is(l.next(1, "variation:Tide/Up tempo"), 2, "also before the first step");

        // order
        l.at(1);
        l.move(1, 0);
        is(l.keys().get(0), "variation:Tide/Up tempo", "moved up");
        is(l.now(), 0, "and the place in the list goes with it");
        l.move(3, 1);
        is(l.keys(), Arrays.asList("variation:Tide/Up tempo", "brush:Ribbon", "brush:Ribbon", "preset:Vine/Soft"), "dragged two up");
        is(l.now(), 0, "the place stays");
        l.move(0, 3);
        is(l.now(), 3, "dragged to the end, the place too");
        l.move(0, -1);
        l.move(9, 0);
        is(l.size(), 4, "moves that make no sense do nothing");
        l.at(3);
        l.remove(0);
        is(l.now(), 2, "one taken off above it: the place moves up");
        l.remove(2);
        need(l.now() == -1 || l.now() < l.size(), "the one in use taken off: the place is still one of the list");
        is(l.next(1, null), 0, "and the next step is a good one");

        // names
        l.add("variation:Tide/Up tempo");
        l.renamed("variation:Tide/Up tempo", "variation:Tide/Fast");
        need(l.keys().contains("variation:Tide/Fast") && !l.keys().contains("variation:Tide/Up tempo"), "a renamed variation keeps its place");

        l.add("brush:Tide");
        l.renamedBrush("Tide", "High Tide");
        need(l.keys().contains("variation:High Tide/Fast") && l.keys().contains("brush:High Tide") && l.keys().contains("brush:Ribbon")
                && !l.keys().toString().contains(":Tide"), "a renamed brush keeps its places, its variations too: " + l.keys());

        // a pad and a CC button: one step a press
        AlcMidiMap m = AlcMidiMap.get();
        for (String key : new String[]{AlcShowList.NEXT_KEY, AlcShowList.BACK_KEY}) {
            Integer was = m.getBinding(key);
            for (int[] id : new int[][]{{36, 100, 0}, {AlcMidi.CC + 20, 127, 90, 0}}) {
                m.bind(key, id[0]);
                AlcShowList.steps = 0;
                for (int i = 1; i < id.length; i++) {
                    m.handle(id[0], id[i], 0, null);
                }
                javax.swing.SwingUtilities.invokeAndWait(() -> { });
                is(AlcShowList.steps, key.equals(AlcShowList.NEXT_KEY) ? 1 : -1, key + " on " + (id[0] < AlcMidi.CC ? "a pad" : "a CC button"));
            }
            m.unbind(key);
            if (was != null) {
                m.bind(key, was);
            }
        }

        // a renamed Brush Lab brush takes its pads along, its variations' too
        String[][] pads = {{"brush:ShowPadOld", "brush:ShowPadNew"}, {"variation:ShowPadOld/Fast", "variation:ShowPadNew/Fast"}};
        for (int i = 0; i < pads.length; i++) {
            m.bind(pads[i][0], 40 + i);
        }
        AlcBrushList.renamedBrush("ShowPadOld", "ShowPadNew", Arrays.asList("Fast"));
        for (int i = 0; i < pads.length; i++) {
            need(m.getBinding(pads[i][0]) == null && Integer.valueOf(40 + i).equals(m.getBinding(pads[i][1])), "its pad goes along: " + pads[i][1]);
            m.unbind(pads[i][0]);
            m.unbind(pads[i][1]);
        }

        // what a set may write
        need(AlcSets.artFile("Art/shapes/Mine/leaf.svg") != null && AlcSets.artFile("Art/textures/grain/dust.png") != null, "a set brings stamps and grains");
        for (String bad : new String[]{"Art/../x.svg", "Art/shapes/../../x.svg", "Art/shapes/a:b.svg", "Art/shapes/x.exe", "Art/lib/x.png", "Art//shapes/x.svg", "Art/shapes/"}) {
            need(AlcSets.artFile(bad) == null, "but never " + bad);
        }

        // kept
        AlcShowList again = new AlcShowList(f);
        is(again.keys(), l.keys(), "the list is there after a restart");
        AlcShowList.write(f, Arrays.asList("brush:Caf\u00e9", "rubbish", "", "brush:Ribbon"));
        is(new AlcShowList(f).keys(), Arrays.asList("brush:Caf\u00e9", "brush:Ribbon"), "lines that mean nothing are skipped; names in any language");
        l = new AlcShowList(f);
        l.clear();
        is(new AlcShowList(f).size(), 0, "cleared, also on disk");

        // rows
        AlcBrushList.Brush rib = new AlcBrushList.Brush("Ribbon", "Line", false, null);
        l.add("brush:Ribbon");
        l.add("variation:Tide/Fast");
        l.set(1, AlcShowList.State.MISSING);
        List<AlcBrushList.Item> rows = AlcBrushList.showRows(l, Arrays.asList(rib), "");
        is(rows.toString(), "[header SHOW LIST, show 1 Ribbon waiting, show 2 Tide: Fast missing]", "the rows, numbered, with how each stands");
        is(AlcBrushList.showRows(l, Arrays.asList(rib), "fast").toString(), "[header SHOW LIST, show 2 Tide: Fast missing]", "a search keeps the numbers");
        is(l.standing(), "getting ready, 1 to look at", "in words");
        l.set(0, AlcShowList.State.READY);
        is(l.standing(), "1 to look at", "one done, one missing");
        l.set(1, AlcShowList.State.READY);
        is(l.standing(), "ready", "all done");
        f.delete();
        System.out.println(fails == 0 ? "SHOW LIST OK" : "SHOW LIST FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
