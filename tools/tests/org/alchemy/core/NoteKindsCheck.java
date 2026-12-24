package org.alchemy.core;

/** notes say their kind with a word and a shape, not only a colour; problems stay up longer */
public class NoteKindsCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) {
        need(AlcNote.lead(AlcNote.Kind.INFO).equals(""), "an ordinary note needs no label");
        need(AlcNote.lead(AlcNote.Kind.WARNING).equals("Warning"), "a warning says Warning");
        need(AlcNote.lead(AlcNote.Kind.PROBLEM).equals("Problem"), "a problem says Problem");
        need(AlcNote.html(AlcNote.Kind.WARNING, "Disk <low>").equals("<html><b>Warning:</b> Disk &lt;low&gt;</html>"),
                "the label leads the words, which are escaped");
        need(AlcNote.html(AlcNote.Kind.INFO, "Saved").equals("<html>Saved</html>"), "an ordinary note is just its words");
        need(AlcNote.showMs(AlcNote.Kind.PROBLEM) > AlcNote.showMs(AlcNote.Kind.INFO), "a problem stays up longer");

        AlcNote.problem("Could not open the folder");
        need(AlcNote.lastKind == AlcNote.Kind.PROBLEM && "Could not open the folder".equals(AlcNote.lastText), "problem() records its kind");
        AlcNote.say("Saved");
        need(AlcNote.lastKind == AlcNote.Kind.INFO, "say() is an ordinary note");

        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(20, 20, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        for (AlcNote.Kind k : AlcNote.Kind.values()) {
            javax.swing.Icon ic = AlcNote.icon(k);
            need(ic.getIconWidth() >= 14, k + " has a symbol of its own");
            ic.paintIcon(new javax.swing.JLabel(), img.getGraphics(), 0, 0);
        }
        if (fails > 0) {
            System.out.println(fails + " FAILED");
            System.exit(1);
        }
        System.out.println("NOTE KINDS OK");
    }
}
