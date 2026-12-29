package org.alchemy.core;

import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;

/** What is deleted is kept in a Deleted folder beside it, whoever deleted it. */
public class DeletedCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        fails += ok ? 0 : 1;
    }

    static File put(File d, String name, String text) throws Exception {
        d.mkdirs();
        File f = new File(d, name);
        Files.write(f.toPath(), text.getBytes("UTF-8"));
        return f;
    }

    static String read(File f) throws Exception {
        return f.isFile() ? new String(Files.readAllBytes(f.toPath()), "UTF-8") : null;
    }

    public static void main(String[] a) throws Exception {
        File d = Files.createTempDirectory("deleted").toFile(), bin = new File(d, "Deleted");
        File f = put(d, "Night.scene", "one");
        need(AlcDeleted.away(f) && !f.exists(), "it is gone from its folder");
        need("one".equals(read(new File(bin, "Night.scene"))), "and kept in Deleted");
        put(d, "Night.scene", "two");
        need(AlcDeleted.away(f), "another of the same name");
        String[] all = bin.list();
        Arrays.sort(all);
        need(all.length == 2 && "one".equals(read(new File(bin, "Night.scene"))), "doesn't replace the first: " + Arrays.toString(all));
        boolean two = false;
        for (String n : all) {
            two |= n.endsWith(".scene") && "two".equals(read(new File(bin, n)));
        }
        need(two, "and keeps its ending, so it can be put back");
        need(!AlcDeleted.away(new File(d, "No such.scene")), "nothing there: false");

        System.setProperty("kinseam.brushesDir", Files.createTempDirectory("brushes").toString());
        AlcRecipe r = AlcRecipe.parse("name = Deleted Check\nlayer = lines\n");
        AlcRecipes.save(r);
        need(AlcRecipes.names().contains("Deleted Check") && AlcRecipes.delete("Deleted Check"), "a Brush Lab brush deleted");
        File kept = new File(new File(AlcRecipes.folder(), "Deleted"), "Deleted Check.brush");
        need(kept.isFile() && !AlcRecipes.names().contains("Deleted Check"), "it is kept, and not in the list");
        Files.copy(kept.toPath(), new File(AlcRecipes.folder(), kept.getName()).toPath());
        AlcRecipes.changed();
        need(AlcRecipes.names().contains("Deleted Check"), "copied back, it is a brush again");
        System.out.println(fails == 0 ? "DELETED OK" : "DELETED FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
