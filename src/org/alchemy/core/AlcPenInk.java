/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.EventQueue;
import java.awt.Insets;
import java.awt.Point;
import java.nio.ByteBuffer;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.SharedLibrary;
import org.lwjgl.system.windows.User32;
import org.lwjgl.system.windows.WindowProc;
import org.lwjgl.system.windows.WindowProcI;

/**
 * The pen as Windows itself reports it (Windows Ink), without the tablet's own driver library. Kinseam's window
 * is asked first about each message; the pen's are read, and all of them go on to where they were going. A report
 * joins the same queue as the mouse event Windows makes of it, just ahead of it: the brushes always have the
 * pressure that belongs to the point. Only touched on Windows.
 */
final class AlcPenInk {

    /** Told of each report, on the event thread: where (on the component), how hard 0..1, tilt in radians */
    interface Pen {

        void inkPen(float x, float y, float pressure, float tiltX, float tiltY, boolean eraser);
    }

    private static final int UPDATE = 0x0245, DOWN = 0x0246, UP = 0x0247, NCDESTROY = 0x0082, MOUSE_DOWN = 0x0201, RIGHT_DOWN = 0x0204;
    private static final int PEN = 3, IN_CONTACT = 4;
    /** no waiting to see if a touch is a right-click, no rings around the pen, no flicks: a stroke starts at once */
    private static final int AT_ONCE = 0x1 | 0x8 | 0x10 | 0x10000;
    /** a window made again (full screen) is found this soon, ms */
    private static final int LOOK = 300;

    private final JFrame window;
    private final JComponent on;
    private final Pen pen;
    private final Map<Long, Long> old = new ConcurrentHashMap<Long, Long>();   // window > what it asked before us
    private final long type, penInfo, rects, toClient, find, text, owner, setProp;
    private final long buf = MemoryUtil.nmemCalloc(1, 512);    // only the window's own thread uses this
    private final long mine = MemoryUtil.nmemCalloc(1, 1024);  // and this one, the thread that looks for the window
    private final ByteBuffer frames = MemoryUtil.memUTF16("SunAwtFrame"), prop = MemoryUtil.memUTF16("MicrosoftTabletPenServiceProperty");
    private final WindowProc proc;
    private final int pid;

    private AlcPenInk(JFrame window, JComponent on, Pen pen) {
        this.window = window;
        this.on = on;
        this.pen = pen;
        SharedLibrary u = User32.getLibrary();
        type = need(u, "GetPointerType");
        penInfo = need(u, "GetPointerPenInfo");
        rects = need(u, "GetPointerDeviceRects");
        toClient = need(u, "ScreenToClient");
        find = need(u, "FindWindowExW");
        text = need(u, "GetWindowTextW");
        owner = need(u, "GetWindowThreadProcessId");
        setProp = need(u, "SetPropW");
        pid = processId();
        proc = WindowProc.create(new WindowProcI() {

            public long invoke(long hwnd, int msg, long w, long l) {
                return message(hwnd, msg, w, l);
            }
        });
    }

    private static int processId() {
        String n = java.lang.management.ManagementFactory.getRuntimeMXBean().getName();   // "pid@host"
        return Integer.parseInt(n.substring(0, n.indexOf('@')));
    }

    private static long need(SharedLibrary u, String name) {
        long f = u.getFunctionAddress(name);
        if (f == 0) {
            throw new UnsatisfiedLinkError(name + " (Windows 8 or later has it)");
        }
        return f;
    }

    /** Listen to the pen over this window, now and whenever Windows makes it anew */
    static void start(JFrame window, JComponent on, Pen pen) {
        final AlcPenInk ink = new AlcPenInk(window, on, pen);
        Thread t = new Thread("Kinseam pen") {

            @Override
            public void run() {
                try {
                    while (true) {
                        ink.look();
                        Thread.sleep(LOOK);
                    }
                } catch (InterruptedException e) {
                    // told to stop
                } catch (Throwable e) {
                    System.err.println("Kinseam: Windows Ink stopped (" + e + "); the tablet's driver is still asked");
                }
            }
        };
        t.setDaemon(true);
        t.start();
    }

    /** Is there a window of ours not listened to yet? */
    private void look() {
        String title = window.getTitle();
        if (title == null || title.isEmpty()) {
            return;
        }
        long h = 0;
        while ((h = JNI.callPPPPP(0L, h, MemoryUtil.memAddress(frames), 0L, find)) != 0) {
            if (old.containsKey(h)) {
                continue;
            }
            JNI.callPPI(h, mine, owner);
            if (MemoryUtil.memGetInt(mine) != pid) {
                continue;
            }
            int n = JNI.callPPI(h, mine, 500, text);
            if (!title.equals(MemoryUtil.memUTF16(mine, n))) {
                continue;
            }
            JNI.callPPPI(h, MemoryUtil.memAddress(prop), AT_ONCE, setProp);
            old.put(h, User32.nGetWindowLongPtr(0L, h, User32.GWL_WNDPROC));   // before it can be asked
            if (User32.nSetWindowLongPtr(0L, h, User32.GWL_WNDPROC, proc.address()) == 0) {
                old.remove(h);
            }
        }
    }

    /** On the window's own thread, for every message: it must be quick, and never throw */
    private long message(long hwnd, int msg, long w, long l) {
        Long next = old.get(hwnd);
        if (msg == MOUSE_DOWN || msg == RIGHT_DOWN) {
            AlcInputLog.winMouseDown++;
        }
        if (msg == UPDATE || msg == DOWN || msg == UP) {
            if (msg == DOWN) {
                AlcInputLog.winPenDown++;
            } else if (msg == UP) {
                AlcInputLog.winPenUp++;
            } else {
                AlcInputLog.winPenMoves++;
            }
            try {
                read(hwnd, (int) (w & 0xffff));
            } catch (Throwable e) {
                // a report lost: the next one is 5 ms away
            }
        } else if (msg == NCDESTROY) {
            old.remove(hwnd);
        }
        return next == null ? User32.DefWindowProc(hwnd, msg, w, l) : User32.nCallWindowProc(next, hwnd, msg, w, l);
    }

    private void read(long hwnd, int id) {
        if (JNI.callPI(id, buf, type) == 0 || MemoryUtil.memGetInt(buf) != PEN || JNI.callPI(id, buf, penInfo) == 0) {
            return;
        }
        // POINTER_PEN_INFO: flags 12, device 16, pixel 32, himetric 40, pen flags 96, mask 100, pressure 104, tilt 112 116
        final boolean contact = (MemoryUtil.memGetInt(buf + 12) & IN_CONTACT) != 0;
        int px = MemoryUtil.memGetInt(buf + 32), py = MemoryUtil.memGetInt(buf + 36);
        float[] at = {px, py};
        long device = buf + 256, display = buf + 272, corner = buf + 288;
        if (JNI.callPPPI(MemoryUtil.memGetAddress(buf + 16), device, display, rects) != 0) {
            at = fine(px, py, MemoryUtil.memGetInt(buf + 40), MemoryUtil.memGetInt(buf + 44), rect(device), rect(display));
        }
        MemoryUtil.memPutInt(corner, 0);
        MemoryUtil.memPutInt(corner + 4, 0);
        JNI.callPPI(hwnd, corner, toClient);   // the screen's corner, seen from the window
        final float x = at[0] + MemoryUtil.memGetInt(corner), y = at[1] + MemoryUtil.memGetInt(corner + 4);
        final boolean eraser = (MemoryUtil.memGetInt(buf + 96) & (2 | 4)) != 0;
        final int mask = MemoryUtil.memGetInt(buf + 100);
        // (a pen that can't tell how hard it is pressed counts as full)
        final float p = !contact ? 0 : (mask & 1) == 0 ? 1 : Math.min(1f, MemoryUtil.memGetInt(buf + 104) / 1024f);
        final float tx = (float) Math.toRadians(MemoryUtil.memGetInt(buf + 112)), ty = (float) Math.toRadians(MemoryUtil.memGetInt(buf + 116));
        EventQueue.invokeLater(new Runnable() {

            public void run() {
                tell(x, y, p, tx, ty, eraser);
            }
        });
    }

    private static int[] rect(long at) {
        return new int[]{MemoryUtil.memGetInt(at), MemoryUtil.memGetInt(at + 4), MemoryUtil.memGetInt(at + 8), MemoryUtil.memGetInt(at + 12)};
    }

    /** Finer than a pixel: the tablet's own measure (hx, hy on device) put on the display, if it agrees with the pixel */
    static float[] fine(int px, int py, int hx, int hy, int[] device, int[] display) {
        int dw = device[2] - device[0], dh = device[3] - device[1];
        if (dw > 0 && dh > 0) {
            float x = display[0] + (float) ((hx - device[0]) * (double) (display[2] - display[0]) / dw);
            float y = display[1] + (float) ((hy - device[1]) * (double) (display[3] - display[1]) / dh);
            if (Math.abs(x - px) <= 1.5f && Math.abs(y - py) <= 1.5f) {
                return new float[]{x, y};
            }
        }
        return new float[]{px, py};
    }

    /** x, y: pixels from the corner of the window's inside */
    private void tell(float x, float y, float p, float tx, float ty, boolean eraser) {
        if (!on.isShowing() || window.getGraphicsConfiguration() == null) {
            return;
        }
        java.awt.geom.AffineTransform scale = window.getGraphicsConfiguration().getDefaultTransform();
        Insets in = window.getInsets();
        Point o = SwingUtilities.convertPoint(on, 0, 0, window);
        pen.inkPen((float) (x / scale.getScaleX()) + in.left - o.x, (float) (y / scale.getScaleY()) + in.top - o.y, p, tx, ty, eraser);
    }
}
