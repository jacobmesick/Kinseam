/*
 * Kinseam test: the Mac/Linux install-and-restart script (Help > Install update and restart).
 * Writes the script for a few files into a scratch Kinseam folder, runs it with /bin/sh and
 * checks it waited for Kinseam, copied every file, logged it and started Kinseam again.
 * Run from the repo root after ./build.sh:
 *   javac -cp dist/Kinseam.jar -d /tmp/uc tools/tests/org/alchemy/core/UpdaterScriptCheck.java
 *   java -Djava.awt.headless=true -cp /tmp/uc:dist/Kinseam.jar org.alchemy.core.UpdaterScriptCheck
 */
package org.alchemy.core;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

public class UpdaterScriptCheck {

    static int fails;

    static void check(boolean ok, String what) {
        if (!ok) {
            fails++;
            System.out.println("FAIL: " + what);
        }
    }

    static void write(File f, String s) throws Exception {
        f.getParentFile().mkdirs();
        Files.write(f.toPath(), s.getBytes(StandardCharsets.UTF_8));
    }

    static String read(File f) throws Exception {
        return f.isFile() ? new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8) : null;
    }

    public static void main(String[] a) throws Exception {
        File k = Files.createTempDirectory("kinseam-upd").toFile();
        String sep = File.separator;
        List<String> files = Arrays.asList("Kinseam.jar", "modules" + sep + "org.alchemy.create.new-1.0.0.zip",
                "modules" + sep + "it's got spaces.zip");
        write(new File(k, "Kinseam.jar"), "old jar");
        write(new File(k, "update" + sep + "Kinseam.jar"), "new jar");
        write(new File(k, "update" + sep + files.get(1)), "new module");
        write(new File(k, "update" + sep + files.get(2)), "odd name");

        // a "Kinseam" that is still running for a second: the script must wait for it
        Process fake = new ProcessBuilder("sleep", "1.5").start();
        long pid = fake.pid();
        String script = AlcUpdater.posixScript(files, String.valueOf(pid), "echo started > started.txt");
        check(script.startsWith("#!/bin/sh"), "a shell script");
        File sh = new File(k, "update" + sep + "install-and-restart.sh");
        write(sh, script);
        long t0 = System.currentTimeMillis();
        Process p = new ProcessBuilder("/bin/sh", sh.getAbsolutePath()).directory(new File("/")).start();
        check(p.waitFor() == 0, "the script runs");
        long took = System.currentTimeMillis() - t0;
        check(took >= 1000, "it waited for Kinseam to close (" + took + " ms)");
        check("new jar".equals(read(new File(k, "Kinseam.jar"))), "Kinseam.jar replaced");
        check("new module".equals(read(new File(k, files.get(1)))), "a new module copied in (folder made)");
        check("odd name".equals(read(new File(k, files.get(2)))), "a name with spaces and a quote");
        String log = read(new File(k, "update" + sep + "install-log.txt"));
        check(log != null && log.contains("updated Kinseam.jar") && log.contains("updated " + files.get(2)), "the log: " + log);
        check(read(new File(k, "started.txt")) != null, "Kinseam started again, from the Kinseam folder");

        // a file that can't be copied is logged and the rest still goes in
        File k2 = Files.createTempDirectory("kinseam-upd2").toFile();
        write(new File(k2, "update" + sep + "Kinseam.jar"), "new");
        String s2 = AlcUpdater.posixScript(Arrays.asList("missing.zip", "Kinseam.jar"), "999999999", "true");
        File sh2 = new File(k2, "update" + sep + "install-and-restart.sh");
        write(sh2, s2);
        new ProcessBuilder("/bin/sh", sh2.getAbsolutePath()).start().waitFor();
        String log2 = read(new File(k2, "update" + sep + "install-log.txt"));
        check(log2 != null && log2.contains("could not replace missing.zip") && log2.contains("updated Kinseam.jar"), "a failed copy is logged: " + log2);

        System.out.println(fails == 0 ? "UpdaterScriptCheck OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
