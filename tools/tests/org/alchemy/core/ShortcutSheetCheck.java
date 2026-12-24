package org.alchemy.core;

import java.util.ArrayList;
import java.util.List;

/** Help > Keyboard Shortcuts (Printable): the page lists every shortcut, sorted, safely escaped */
public class ShortcutSheetCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) {
        List<String[]> rows = new ArrayList<String[]>();
        rows.add(new String[]{"Undo", "Ctrl+Z"});
        rows.add(new String[]{"Brushes panel", "K"});
        rows.add(new String[]{"Hide <Everything>", "Tab"});
        String html = AlcShortcuts.sheet(rows);
        need(html.startsWith("<!DOCTYPE html>"), "a web page");
        need(html.contains("Ctrl+Z") && html.contains(">K<") && html.contains("Tab"), "with every key");
        need(html.indexOf("Brushes panel") < html.indexOf("Hide") && html.indexOf("Hide") < html.indexOf("Undo"), "sorted by what it does");
        need(html.contains("Hide &lt;Everything&gt;") && !html.contains("<Everything>"), "names are escaped");
        need(html.contains("@media print"), "laid out for printing on one page");
        if (fails > 0) {
            System.out.println(fails + " FAILED");
            System.exit(1);
        }
        System.out.println("SHORTCUT SHEET OK");
    }
}
