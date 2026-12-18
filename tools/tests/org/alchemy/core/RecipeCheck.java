package org.alchemy.core;

import java.io.File;
import java.nio.file.Files;
import java.util.List;

/** Brush Lab recipes: the file format, clamping, junk tolerance and the Brushes folder. */
public class RecipeCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) throws Exception {
        File dir = Files.createTempDirectory("brushes").toFile();
        System.setProperty("kinseam.brushesDir", dir.getPath());

        List<String> names = AlcRecipes.names();
        need(names.size() >= 6, "six built-ins listed: " + names);
        for (String n : new String[]{"Ribbon", "Neon Lines", "Dot Trail", "Confetti", "Ink Brush", "Garland"}) {
            need(names.contains(n) && AlcRecipes.isBuiltIn(n), "built-in " + n);
            AlcRecipe r = AlcRecipes.get(n);
            need(r != null && r.write().equals(AlcRecipe.parse(r.write()).write()), n + " round-trips");
        }

        AlcRecipe r = AlcRecipe.parse("name = Test\n"
                + "path.wave = 12\n"
                + "this is junk\n"
                + "path.smooth = banana\n"
                + "layer = lines\n"
                + "L1.width = 999\n"
                + "L1.colour = across\n"
                + "layer = dots\nlayer = dots\nlayer = dots\nlayer = dots\n"
                + "wire = L1.width <- Pressure, ease in, 0.2 .. 1.5, ink\n"
                + "wire = L1.width <- Bass, straight, 0 .. 2, live, decay 200\n"
                + "wire = L1.width <- Kick, straight, 1 .. 3, live\n"
                + "wire = nonsense\n"
                + "wire = L9.width <- Bass, straight, 0 .. 1, live\n");
        need("Test".equals(r.name), "name");
        need(r.get("path.wave") == 12, "path.wave 12");
        need(r.get("path.smooth") == AlcRecipe.range("path.smooth").def, "bad number -> default");
        need(r.layers.length == 4, "layers capped at 4, got " + r.layers.length);
        need(r.get("L1.width") == 80, "L1.width clamped to 80, got " + r.get("L1.width"));
        need("lines".equals(r.layers[0].type) && "across".equals(r.layers[0].colour), "layer 1 lines, across");
        need(r.wiresFor("L1.width").size() == 2, "2 wires per setting");
        need(r.wires.size() == 2, "junk and unknown-target wires dropped, got " + r.wires.size());
        AlcRecipe.Wire w = r.wiresFor("L1.width").get(1);
        need("Bass".equals(w.source) && w.live && w.decay == 200 && w.from == 0 && w.to == 2, "wire fields");
        AlcRecipe back = AlcRecipe.parse(r.write());
        need(back.write().equals(r.write()), "parsed recipe round-trips");
        AlcRecipe c = r.copy();
        c.set("L1.width", 5);
        c.wires.clear();
        need(r.get("L1.width") == 80 && r.wires.size() == 2, "copy is deep");
        need(AlcRecipe.parse("").layers.length == 1, "empty text -> one ribbon layer");

        // folder
        AlcRecipe mine = AlcRecipes.get("Ribbon");
        mine.name = "My Ribbon";
        AlcRecipes.save(mine);
        need(new File(dir, "My Ribbon.brush").isFile(), "saved as My Ribbon.brush");
        need(AlcRecipes.names().contains("My Ribbon") && !AlcRecipes.isBuiltIn("My Ribbon"), "listed, not built-in");
        AlcRecipe over = AlcRecipes.get("Confetti");
        over.set("path.wave", 33);
        AlcRecipes.save(over);
        need(AlcRecipes.get("Confetti").get("path.wave") == 33, "a file overrides the built-in of the same name");
        need(AlcRecipes.names().indexOf("Confetti") == AlcRecipes.names().lastIndexOf("Confetti"), "listed once");
        Files.write(new File(dir, "Broken.brush").toPath(), new byte[]{0, 1, 2, (byte) 0xff});
        need(AlcRecipes.names().contains("My Ribbon"), "a broken file doesn't stop the others");
        need(AlcRecipes.delete("My Ribbon") && !AlcRecipes.names().contains("My Ribbon"), "delete a file");
        need(!AlcRecipes.delete("Ribbon"), "a built-in can't be deleted");
        need(AlcRecipes.delete("Confetti") && AlcRecipes.get("Confetti").get("path.wave") != 33, "deleting the override brings back the built-in");

        // the Lab's unsaved copy never hides a newer save or a delete of the same recipe
        AlcRecipe a = AlcRecipes.get("Ribbon");
        a.name = "Stale";
        AlcRecipes.save(a);
        AlcRecipes.setCurrent("Stale");
        AlcRecipe open = AlcRecipes.get("Stale");
        open.set("L1.width", 3);
        AlcRecipes.setWorking(open);
        need(AlcRecipes.forDrawing().get("L1.width") == 3, "the Lab's unsaved copy draws");
        AlcRecipe newer = AlcRecipes.get("Stale");
        newer.set("L1.width", 44);
        AlcRecipes.save(newer);
        need(AlcRecipes.forDrawing().get("L1.width") == 44, "a newer save of the same recipe wins over the stale copy");
        AlcRecipes.setWorking(AlcRecipes.get("Stale"));
        AlcRecipes.delete("Stale");
        need(!"Stale".equals(AlcRecipes.current()) && AlcRecipes.forDrawing() != null && !"Stale".equals(AlcRecipes.forDrawing().name),
                "deleting the recipe in use falls back to another");

        System.out.println(fails == 0 ? "RecipeCheck OK" : "RecipeCheck FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
