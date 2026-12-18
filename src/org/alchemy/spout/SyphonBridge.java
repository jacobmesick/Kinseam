/*
 * SyphonBridge - Java side of libsyphonbridge.dylib (Syphon server for the Mac).
 * The Mac twin of SpoutBridge's sender half. Part of Kinseam (http://al.chemy.org). GPL v3.
 */
package org.alchemy.spout;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public final class SyphonBridge {

    public static final String LIB = "libsyphonbridge.dylib";
    private static boolean loaded = false;
    private static String loadError = null;

    private SyphonBridge() {
    }

    /**
     * Where to look, in order: -Dkinseam.syphonLib, lib/ next to Kinseam, java.library.path, then the
     * lib folder inside Kinseam.app next to the Java that runs Kinseam (when it was started without
     * the app's launcher, e.g. by Claude's start_kinseam).
     */
    static List<String> candidates() {
        List<String> candidates = new ArrayList<String>();
        String prop = System.getProperty("kinseam.syphonLib");
        if (prop != null && prop.length() > 0) {
            candidates.add(prop);
        }
        candidates.add(new File("lib", LIB).getAbsolutePath());
        String lp = System.getProperty("java.library.path", "");
        for (String dir : lp.split(File.pathSeparator)) {
            if (dir.length() > 0) {
                candidates.add(new File(dir, LIB).getAbsolutePath());
            }
        }
        // Kinseam.app/Contents/runtime/Contents/Home -> Kinseam.app/Contents/Resources/Kinseam/lib
        File home = new File(System.getProperty("java.home", "."));
        File contents = home.getParentFile() == null || home.getParentFile().getParentFile() == null ? null
                : home.getParentFile().getParentFile().getParentFile();
        if (contents != null) {
            candidates.add(new File(contents, "Resources" + File.separator + "Kinseam" + File.separator + "lib" + File.separator + LIB).getPath());
        }
        return candidates;
    }

    /** Load libsyphonbridge.dylib from the first of candidates() that loads. */
    public static synchronized boolean load() {
        if (loaded) {
            return true;
        }
        List<String> candidates = candidates();
        for (String path : candidates) {
            if (new File(path).isFile()) {
                try {
                    System.load(path);
                    loaded = true;
                    loadError = null;
                    return true;
                } catch (Throwable t) {
                    loadError = "Syphon could not load: " + t.getMessage();
                }
            }
        }
        if (loadError == null) {
            loadError = LIB + " not found in Kinseam's lib folder";
        }
        return false;
    }

    public static String getLoadError() {
        return loadError;
    }

    /** Create a Syphon server; returns a handle, or 0 (see lastError) if neither Metal nor OpenGL could start. */
    public static native long create(String serverName);

    /** Publish ARGB pixels (top row first). False if the frame could not be sent (see lastError). */
    public static native boolean send(long handle, int[] argb, int width, int height);

    public static native void rename(long handle, String serverName);

    /** Turn the picture upside down for clients that show it the wrong way up */
    public static native void setFlip(long handle, boolean flip);

    public static native void release(long handle);

    /** The last error, in plain words (empty if none) */
    public static native String lastError();

    /** "metal" or "opengl": how this server publishes */
    public static native String mode(long handle);

    // ---------------- Syphon input (a client): the same shape as SpoutBridge's receiver

    /** Start receiving from the server called name ("" = the first one found); 0 if there is no Metal device. */
    public static native long rxCreate(String serverName);

    /**
     * Read the newest frame as ARGB (top row first) into argb.
     * @return 0 no server, 1 new frame, 2 size changed (read rxWidth/rxHeight and call again), 3 no new frame
     */
    public static native int rxReceive(long handle, int[] argb, int width, int height);

    public static native int rxWidth(long handle);

    public static native int rxHeight(long handle);

    /** "App - Name" of the server being received, or "" */
    public static native String rxSenderName(long handle);

    /** Syphon servers running now, as "App - Name" */
    public static native String[] servers();

    public static native void rxRelease(long handle);
}
