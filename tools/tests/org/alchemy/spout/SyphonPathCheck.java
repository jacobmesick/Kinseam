package org.alchemy.spout;

import java.io.File;
import java.util.List;

/**
 * Kinseam started without the Mac launcher (Claude's start_kinseam runs java -jar in ~/Kinseam)
 * must still find the Syphon bridge inside Kinseam.app, next to the Java that runs it.
 * Run: java -cp build/classes:tools/tests/build org.alchemy.spout.SyphonPathCheck
 */
public class SyphonPathCheck {

    public static void main(String[] args) throws Exception {
        File app = new File(System.getProperty("java.io.tmpdir"), "SyphonPathCheck/Kinseam.app").getCanonicalFile();
        File home = new File(app, "Contents/runtime/Contents/Home");
        home.mkdirs();
        System.setProperty("java.home", home.getPath());
        List<String> c = SyphonBridge.candidates();
        String want = new File(app, "Contents/Resources/Kinseam/lib/libsyphonbridge.dylib").getPath();
        if (!c.contains(want)) {
            System.out.println("FAIL the app's own lib is not searched: " + c);
            System.exit(1);
        }
        if (c.indexOf(want) < c.indexOf(new File("lib", "libsyphonbridge.dylib").getAbsolutePath())) {
            System.out.println("FAIL the app's lib comes before Kinseam's own lib folder: " + c);
            System.exit(1);
        }
        System.out.println("SyphonPathCheck OK");
    }
}
