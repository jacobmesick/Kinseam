package org.alchemy.core;

import java.io.File;

/** error messages say what failed, where, why in plain words, and what to do next */
public class ProblemWordsCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) {
        need(AlcProblem.why(new java.nio.file.AccessDeniedException("/x")).contains("not allowed"), "permission refused: in words");
        need(AlcProblem.why(new java.io.IOException("No space left on device")).contains("full"), "disk full: in words");
        need(AlcProblem.why(new java.io.FileNotFoundException("/gone/a.kcanvas (No such file or directory)")).contains("not there"),
                "missing folder or file: in words");
        need(AlcProblem.why(new java.io.FileNotFoundException("C:\\a.kcanvas (Access is denied)")).contains("not allowed"),
                "Windows' access denied: in words");
        need(AlcProblem.why(new java.net.UnknownHostException("github.com")).contains("internet"), "no internet: in words");
        need(AlcProblem.why(new RuntimeException((String) null)).length() > 0, "no message at all still says something");
        need(AlcProblem.why(new java.io.IOException("Bad header in file")).contains("Bad header in file"), "anything else: its own words");

        String m = AlcProblem.text("Could not save the canvas", new File("/shows/tonight.kcanvas"),
                new java.nio.file.AccessDeniedException("/shows"), "Choose another folder");
        need(m.startsWith("Could not save the canvas"), "leads with what failed: " + m);
        need(m.contains("tonight.kcanvas") && m.contains("shows"), "names the file and folder");
        need(m.contains("not allowed"), "says why");
        need(m.trim().endsWith("Choose another folder."), "ends with what to do");
        need(!AlcProblem.text("Could not save", null, new java.io.IOException("x"), null).contains("null"), "no file and no advice: no 'null'");

        if (fails > 0) {
            System.out.println(fails + " FAILED");
            System.exit(1);
        }
        System.out.println("PROBLEM WORDS OK");
    }
}
