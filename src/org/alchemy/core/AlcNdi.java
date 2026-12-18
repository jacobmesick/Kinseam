/*
 * AlcNdi - "Also send NDI": the canvas frames AlcSpout prepares also go out over NDI.
 * The NDI calls live in org.alchemy.ndi.NdiFfm (Java 22+, foreign-function API), reached by
 * reflection so this core class stays Java 8. The NDI library is only loaded when NDI is
 * switched on; when it is off, nothing NDI runs.
 *
 * NDI(R) is a registered trademark of Vizrt NDI AB.
 * Part of Kinseam (http://al.chemy.org). GPL v3.
 */
package org.alchemy.core;

import java.io.File;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

public final class AlcNdi implements AlcSpout.NdiSink {

    static final String NOT_INSTALLED = "NDI is not installed - get the free NDI Tools from ndi.video";
    private static final AlcNdi INSTANCE = new AlcNdi();

    public static AlcNdi get() {
        return INSTANCE;
    }

    private Method mOpen, mCreate, mSend, mDestroy;
    private long handle = 0;
    private String status = "Off";
    private String library;

    private AlcNdi() {
        Runtime.getRuntime().addShutdownHook(new Thread() {

            @Override
            public void run() {
                release();
            }
        });
    }

    public synchronized boolean isOn() {
        return handle != 0;
    }

    public synchronized String getStatus() {
        return status;
    }

    /** Where the NDI library was loaded from (null until NDI has started once) */
    public synchronized String getLibrary() {
        return library;
    }

    /** Switch NDI on or off. Returns false (status says why) if it could not start. */
    public boolean setOn(boolean on) {
        synchronized (this) {
            if (on == (handle != 0)) {
                return true;
            }
            if (!on) {
                release();
                status = "Off";
            } else {
                String why = load();
                if (why != null) {
                    status = why;
                    return false;
                }
                try {
                    handle = ((Long) mCreate.invoke(null, AlcSpout.SENDER_NAME)).longValue();
                } catch (Throwable t) {
                    handle = 0;
                }
                if (handle == 0) {
                    status = "NDI could not start a sender";
                    return false;
                }
                status = "Sending \"" + AlcSpout.SENDER_NAME + "\"";
            }
        }
        AlcSpout.get().setNdiSink(on ? this : null);
        return true;
    }

    private void release() {
        long h;
        synchronized (this) {
            h = handle;
            handle = 0;
        }
        if (h != 0) {
            AlcSpout.get().setNdiSink(null);
            try {
                mDestroy.invoke(null, Long.valueOf(h));
            } catch (Throwable t) {
                // closing anyway
            }
        }
    }

    public boolean send(int[] argb, int w, int h, int fps) {
        long hd;
        synchronized (this) {
            hd = handle;
        }
        if (hd == 0) {
            return false;
        }
        AlcSpout sp = AlcSpout.get();
        boolean opaque = !sp.isTransparent();
        try {
            boolean ok = ((Boolean) mSend.invoke(null, Long.valueOf(hd), argb, Integer.valueOf(w), Integer.valueOf(h),
                    Integer.valueOf(fps), Boolean.valueOf(sp.isPremultiply()), Boolean.valueOf(opaque))).booleanValue();
            synchronized (this) {
                if (handle != 0) {
                    status = ok ? "Sending \"" + AlcSpout.SENDER_NAME + "\" " + w + "x" + h : "Send failed";
                }
            }
            return ok;
        } catch (Throwable t) {
            return false;
        }
    }

    /** For the self-test: "OK", "NOT INSTALLED" or "FAIL reason" (loads NDI if it is not loaded yet) */
    synchronized String probe() {
        String why = load();
        if (why == null) {
            return "OK";
        }
        return why.equals(NOT_INSTALLED) ? "NOT INSTALLED" : "FAIL " + why;
    }

    /** Find NdiFfm and an NDI library; null when ready, else the reason in plain words */
    private String load() {
        if (mSend != null) {
            return null;
        }
        Class<?> c;
        try {
            c = Class.forName("org.alchemy.ndi.NdiFfm");
            mOpen = c.getMethod("open", String.class);
            mCreate = c.getMethod("create", String.class);
            mSend = c.getMethod("send", long.class, int[].class, int.class, int.class, int.class, boolean.class, boolean.class);
            mDestroy = c.getMethod("destroy", long.class);
        } catch (Throwable t) {
            mSend = null;
            return "NDI needs Java 22 or newer (this is Java " + System.getProperty("java.version") + ")";
        }
        String firstError = null;
        for (String lib : candidates()) {
            String why;
            try {
                why = (String) mOpen.invoke(null, lib);
            } catch (Throwable t) {
                why = t.toString();
            }
            if (why == null) {
                library = lib;
                return null;
            }
            boolean missing = why.contains("No such file") || why.contains("not found") || why.contains("cannot open")
                    || why.contains("image not found") || why.contains("Library not found") || why.contains("no such file")
                    || why.contains("could not be found") || why.contains("Can't load");
            if (!missing && firstError == null && new File(lib).isFile()) {
                firstError = "NDI could not load " + lib + ": " + why;
            }
        }
        mSend = null;
        return firstError != null ? firstError : NOT_INSTALLED;
    }

    /** Where NDI might be, most specific first */
    static List<String> candidates() {
        List<String> l = new ArrayList<String>();
        String prop = System.getProperty("kinseam.ndiLib");
        if (prop != null && prop.length() > 0) {
            l.add(prop);
            return l;   // tests (and people who know where theirs is) point straight at it
        }
        if (Alchemy.OS == AlcConstants.OS_WINDOWS) {
            for (String env : new String[]{"NDI_RUNTIME_DIR_V6", "NDI_RUNTIME_DIR_V5"}) {
                String d = System.getenv(env);
                if (d != null) {
                    l.add(new File(d, "Processing.NDI.Lib.x64.dll").getAbsolutePath());
                }
            }
            l.add(new File("lib", "Processing.NDI.Lib.x64.dll").getAbsolutePath());
            l.add("Processing.NDI.Lib.x64.dll");
        } else if (Alchemy.OS == AlcConstants.OS_MAC) {
            l.add(new File("lib", "libndi.dylib").getAbsolutePath());
            l.add("/usr/local/lib/libndi.dylib");
            l.add("/opt/homebrew/lib/libndi.dylib");
            l.add("/Library/NDI SDK for Apple/lib/macOS/libndi.dylib");
            l.add("/Library/NDI SDK for Apple/lib/macOS/libndi_advanced.dylib");
            l.add("/Library/NDI/lib/libndi.dylib");
            l.add("libndi.dylib");
        } else {
            l.add(new File("lib", "libndi.so").getAbsolutePath());
            l.add("libndi.so.6");
            l.add("libndi.so.5");
            l.add("libndi.so");
        }
        return l;
    }
}
