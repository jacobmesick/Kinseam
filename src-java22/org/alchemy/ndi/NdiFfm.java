/*
 * NdiFfm - Kinseam's NDI sender, calling the NDI runtime library directly through Java's
 * foreign-function API (Java 22+). Compiled separately (--release 22) and reached from the
 * Java 8 core by reflection (org.alchemy.core.AlcNdi), so the core still builds for Java 8.
 *
 * NDI(R) is a registered trademark of Vizrt NDI AB. The NDI runtime is not shipped with
 * Kinseam: it comes from NDI Tools / the NDI Runtime (https://ndi.video).
 *
 * Part of Kinseam (http://al.chemy.org). GPL v3.
 */
package org.alchemy.ndi;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.file.Path;

public final class NdiFfm {

    private static MethodHandle createH, sendAsyncH, destroyH;
    private static String openedFrom;

    // NDIlib_video_frame_v2_t (64-bit Windows, macOS and Linux all lay it out the same way)
    private static final long XRES = 0, YRES = 4, FOURCC = 8, RATE_N = 12, RATE_D = 16, ASPECT = 20,
            FORMAT = 24, TIMECODE = 32, DATA = 40, STRIDE = 48, METADATA = 56, TIMESTAMP = 64, FRAME_SIZE = 72;
    private static final int FOURCC_BGRA = 'B' | ('G' << 8) | ('R' << 16) | ('A' << 24);
    private static final int FOURCC_BGRX = 'B' | ('G' << 8) | ('R' << 16) | ('X' << 24);
    private static final int PROGRESSIVE = 1;
    private static final long TIMECODE_SYNTHESIZE = Long.MAX_VALUE;

    private NdiFfm() {
    }

    /** Load the NDI library (a path, or a name for the system loader). Null when ready, else why not. */
    public static synchronized String open(String lib) {
        if (createH != null) {
            return null;
        }
        try {
            SymbolLookup look = lib.indexOf('/') >= 0 || lib.indexOf('\\') >= 0
                    ? SymbolLookup.libraryLookup(Path.of(lib), Arena.global())
                    : SymbolLookup.libraryLookup(lib, Arena.global());
            Linker l = Linker.nativeLinker();
            MethodHandle init = l.downcallHandle(find(look, "NDIlib_initialize"), FunctionDescriptor.of(ValueLayout.JAVA_BOOLEAN));
            MethodHandle create = l.downcallHandle(find(look, "NDIlib_send_create"),
                    FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS));
            MethodHandle send = l.downcallHandle(find(look, "NDIlib_send_send_video_async_v2"),
                    FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS));
            MethodHandle destroy = l.downcallHandle(find(look, "NDIlib_send_destroy"),
                    FunctionDescriptor.ofVoid(ValueLayout.ADDRESS));
            if (!(boolean) init.invokeExact()) {
                return "NDI cannot run on this processor";
            }
            createH = create;
            sendAsyncH = send;
            destroyH = destroy;
            openedFrom = lib;
            return null;
        } catch (Throwable t) {
            return t.getMessage() == null ? t.toString() : t.getMessage();
        }
    }

    public static String openedFrom() {
        return openedFrom;
    }

    private static MemorySegment find(SymbolLookup look, String name) {
        return look.find(name).orElseThrow(() -> new IllegalStateException("not an NDI library (no " + name + ")"));
    }

    /** One NDI sender and the two frame buffers it alternates between (async sends keep the last one in use) */
    private static final class Sender {

        final Arena arena = Arena.ofShared();
        final MemorySegment instance;
        final MemorySegment frame = arena.allocate(FRAME_SIZE, 8);
        MemorySegment[] buf = new MemorySegment[2];
        int[] scratch = new int[0];
        int next;

        Sender(MemorySegment instance) {
            this.instance = instance;
        }
    }

    private static final java.util.Map<Long, Sender> senders = new java.util.concurrent.ConcurrentHashMap<>();
    private static long nextHandle = 1;

    /** Create a sender called name ("COMPUTER (name)" on the network); 0 if it could not start. */
    public static synchronized long create(String name) {
        if (createH == null) {
            return 0;
        }
        try (Arena tmp = Arena.ofConfined()) {
            // NDIlib_send_create_t: p_ndi_name, p_groups, clock_video, clock_audio
            MemorySegment settings = tmp.allocate(24, 8);
            settings.set(ValueLayout.ADDRESS, 0, tmp.allocateFrom(name));
            settings.set(ValueLayout.ADDRESS, 8, MemorySegment.NULL);
            settings.set(ValueLayout.JAVA_BOOLEAN, 16, false);   // Kinseam paces the frames itself
            settings.set(ValueLayout.JAVA_BOOLEAN, 17, false);
            MemorySegment inst = (MemorySegment) createH.invokeExact(settings);
            if (inst.address() == 0) {
                return 0;
            }
            long h = nextHandle++;
            senders.put(h, new Sender(inst));
            return h;
        } catch (Throwable t) {
            return 0;
        }
    }

    /**
     * Send ARGB pixels (top row first). premultiplied: the pixels carry premultiplied alpha
     * (NDI wants straight alpha, so it is undone here). opaque: alpha is ignored (BGRX).
     */
    public static boolean send(long handle, int[] argb, int w, int h, int fps, boolean premultiplied, boolean opaque) {
        Sender s = senders.get(handle);
        if (s == null || w <= 0 || h <= 0 || argb.length < w * h) {
            return false;
        }
        int n = w * h;
        long bytes = (long) n * 4;
        int i = s.next;
        if (s.buf[i] == null || s.buf[i].byteSize() < bytes) {
            s.buf[i] = s.arena.allocate(bytes, 64);
        }
        MemorySegment data = s.buf[i];
        int[] src = argb;
        if (premultiplied && !opaque) {
            if (s.scratch.length < n) {
                s.scratch = new int[n];
            }
            int[] d = s.scratch;
            for (int k = 0; k < n; k++) {
                d[k] = straight(argb[k]);
            }
            src = d;
        }
        // Java ints in native (little-endian) order are B, G, R, A bytes
        MemorySegment.copy(src, 0, data, ValueLayout.JAVA_INT, 0, n);
        MemorySegment f = s.frame;
        f.set(ValueLayout.JAVA_INT, XRES, w);
        f.set(ValueLayout.JAVA_INT, YRES, h);
        f.set(ValueLayout.JAVA_INT, FOURCC, opaque ? FOURCC_BGRX : FOURCC_BGRA);
        f.set(ValueLayout.JAVA_INT, RATE_N, Math.max(1, fps));
        f.set(ValueLayout.JAVA_INT, RATE_D, 1);
        f.set(ValueLayout.JAVA_FLOAT, ASPECT, w / (float) h);
        f.set(ValueLayout.JAVA_INT, FORMAT, PROGRESSIVE);
        f.set(ValueLayout.JAVA_LONG, TIMECODE, TIMECODE_SYNTHESIZE);
        f.set(ValueLayout.ADDRESS, DATA, data);
        f.set(ValueLayout.JAVA_INT, STRIDE, w * 4);
        f.set(ValueLayout.ADDRESS, METADATA, MemorySegment.NULL);
        f.set(ValueLayout.JAVA_LONG, TIMESTAMP, 0L);
        try {
            // async: NDI compresses on its own thread and keeps this buffer until the next send
            sendAsyncH.invokeExact(s.instance, f);
        } catch (Throwable t) {
            return false;
        }
        s.next = 1 - i;
        return true;
    }

    /** Premultiplied ARGB to straight ARGB (what NDI's BGRA means), rounded, clamped */
    static int straight(int p) {
        int a = p >>> 24;
        if (a == 255) {
            return p;
        }
        if (a == 0) {
            return 0;
        }
        int h = a / 2;
        int r = Math.min(255, (((p >> 16) & 255) * 255 + h) / a);
        int g = Math.min(255, (((p >> 8) & 255) * 255 + h) / a);
        int b = Math.min(255, ((p & 255) * 255 + h) / a);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static void destroy(long handle) {
        Sender s = senders.remove(handle);
        if (s == null) {
            return;
        }
        try {
            sendAsyncH.invokeExact(s.instance, MemorySegment.NULL);   // wait for the frame in flight
            destroyH.invokeExact(s.instance);
        } catch (Throwable t) {
            // closing anyway
        }
        s.arena.close();
    }
}
