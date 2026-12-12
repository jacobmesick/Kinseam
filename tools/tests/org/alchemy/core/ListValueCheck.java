/*
 * Kinseam test: Songs keep list choices by name, and still read old index values.
 * Run from the repo root after ./build.sh:
 *   javac -cp dist/Kinseam.jar -d /tmp/lv tools/tests/org/alchemy/core/ListValueCheck.java
 *   DISPLAY=:99 java -cp /tmp/lv:dist/Kinseam.jar org.alchemy.core.ListValueCheck
 */
package org.alchemy.core;

import javax.swing.JComboBox;

public class ListValueCheck {

    static int fails;

    static void check(boolean ok, String what) {
        if (!ok) {
            fails++;
            System.out.println("FAIL: " + what);
        }
    }

    public static void main(String[] a) throws Exception {
        JComboBox box = new JComboBox(new Object[]{"A", "B c", "D=e"});
        check(AlcSongs.applyListValue(box, "@B c") && box.getSelectedIndex() == 1, "by name selects B c");
        check(AlcSongs.applyListValue(box, "2") && box.getSelectedIndex() == 2, "old index form selects 2");
        box.setSelectedIndex(1);
        check(!AlcSongs.applyListValue(box, "@missing") && box.getSelectedIndex() == 1, "missing name leaves the choice");
        check(!AlcSongs.applyListValue(box, "9") && box.getSelectedIndex() == 1, "index out of range leaves the choice");
        check(AlcSongs.applyListValue(box, "@D=e") && box.getSelectedIndex() == 2, "name with = in it");
        AlcSubComboBox c = new AlcSubComboBox("T");
        c.addItem("A");
        c.addItem("B c");
        c.setSelectedIndex(1);
        check("@B c".equals(AlcSongs.listValue(c)), "listValue gives @B c, got " + AlcSongs.listValue(c));
        if (fails > 0) {
            System.exit(1);
        }
        System.out.println("ListValueCheck OK");
    }
}
