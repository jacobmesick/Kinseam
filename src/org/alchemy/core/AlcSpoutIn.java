/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.prefs.Preferences;
import javax.swing.SwingUtilities;
import org.alchemy.spout.SpoutBridge;
import org.alchemy.spout.SyphonBridge;

/**
 * Spout input (Windows) and Syphon input (Mac) for Kinseam: live video from
 * another app (a Resolume layer, Blender, a camera app...) shown behind the
 * canvas, so you draw on top of moving pictures. Choose the sender in the
 * Spout/Syphon window (right-click the Spout or Syphon button).
 * Frames are read on their own thread and only repaint the canvas, so the
 * strokes are not re-rendered for every video frame.
 */
public final class AlcSpoutIn {

    private static final AlcSpoutIn INSTANCE = new AlcSpoutIn();

    public static AlcSpoutIn get() {
        return INSTANCE;
    }

    private final Preferences prefs = Preferences.userRoot().node("org/alchemy/spoutin");
    private volatile boolean running = false;
    private volatile String wanted;          // "" = active sender
    private volatile String status = "Off";
    private volatile String connected = "";
    private Thread thread;
    private int fps = 30;

    private AlcSpoutIn() {
        wanted = prefs.get("sender", "");
    }

    // ---- the platform's bridge: Syphon on the Mac, Spout elsewhere (same receiver shape)
    private static boolean mac() {
        return Alchemy.OS == AlcConstants.OS_MAC;
    }

    /** "Spout" or "Syphon", for the words the person sees */
    static String word() {
        return mac() ? "Syphon" : "Spout";
    }

    private static boolean bridgeLoad() {
        return mac() ? SyphonBridge.load() : SpoutBridge.load();
    }

    private static String bridgeLoadError() {
        return mac() ? SyphonBridge.getLoadError() : SpoutBridge.getLoadError();
    }

    private static long rxCreate(String name) {
        return mac() ? SyphonBridge.rxCreate(name) : SpoutBridge.rxCreate(name);
    }

    private static int rxReceive(long h, int[] px, int w, int ht) {
        return mac() ? SyphonBridge.rxReceive(h, px, w, ht) : SpoutBridge.rxReceive(h, px, w, ht);
    }

    private static int rxWidth(long h) {
        return mac() ? SyphonBridge.rxWidth(h) : SpoutBridge.rxWidth(h);
    }

    private static int rxHeight(long h) {
        return mac() ? SyphonBridge.rxHeight(h) : SpoutBridge.rxHeight(h);
    }

    private static String rxSenderName(long h) {
        return mac() ? SyphonBridge.rxSenderName(h) : SpoutBridge.rxSenderName(h);
    }

    private static void rxRelease(long h) {
        if (mac()) {
            SyphonBridge.rxRelease(h);
        } else {
            SpoutBridge.rxRelease(h);
        }
    }

    public boolean isRunning() {
        return running;
    }

    public String getStatus() {
        return status;
    }

    public String getSenderWanted() {
        return wanted;
    }

    /** Sender to receive from ("" = whichever is active). Restarts if running. */
    public void setSender(String name) {
        wanted = name == null ? "" : name;
        prefs.put("sender", wanted);
        if (running) {
            stop();
            start();
        }
    }

    /** Spout senders (Syphon servers on the Mac) running now (empty if not available). */
    public String[] listSenders() {
        if (!bridgeLoad()) {
            return new String[0];
        }
        if (mac()) {
            try {
                String[] s = SyphonBridge.servers();
                return s == null ? new String[0] : s;
            } catch (Throwable t) {
                return new String[0];
            }
        }
        long h = 0;
        try {
            h = SpoutBridge.rxCreate("");
            if (h == 0) {
                return new String[0];
            }
            String[] s = SpoutBridge.senders(h);
            return s == null ? new String[0] : s;
        } catch (Throwable t) {
            return new String[0];
        } finally {
            if (h != 0) {
                try {
                    SpoutBridge.rxRelease(h);
                } catch (Throwable t) {
                }
            }
        }
    }

    public synchronized boolean start() {
        if (running) {
            return true;
        }
        if (!bridgeLoad()) {
            status = word() + " not available: " + bridgeLoadError();
            return false;
        }
        running = true;
        thread = new Thread(new Runnable() {

            public void run() {
                loop();
            }
        }, "Alchemy " + word() + " input");
        thread.setDaemon(true);
        thread.start();
        return true;
    }

    public synchronized void stop() {
        running = false;
        if (thread != null) {
            try {
                thread.join(1000);
            } catch (InterruptedException ex) {
            }
            thread = null;
        }
        status = "Off";
        SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                if (Alchemy.canvas != null) {
                    Alchemy.canvas.setLiveBackground(null);
                }
            }
        });
    }

    private void loop() {
        long h = 0;
        try {
            h = rxCreate(wanted);
        } catch (Throwable t) {
            status = word() + " input failed: " + t;
            running = false;
            return;
        }
        if (h == 0) {
            status = word() + " input: " + (mac() ? "no Metal graphics" : "DirectX 11 not available");
            running = false;
            return;
        }
        int w = 0, ht = 0;
        int[] pixels = new int[0];
        // two images: one being shown while the next is filled
        BufferedImage[] frames = new BufferedImage[2];
        int which = 0;
        status = "Waiting for " + (wanted.length() == 0 ? "a " + word() + " sender" : "\"" + wanted + "\"");
        try {
            while (running) {
                long t0 = System.currentTimeMillis();
                if (w > 0 && frames[which] == null) {
                    frames[0] = new BufferedImage(w, ht, BufferedImage.TYPE_INT_RGB);
                    frames[1] = new BufferedImage(w, ht, BufferedImage.TYPE_INT_RGB);
                }
                int[] target = w > 0 ? ((DataBufferInt) frames[which].getRaster().getDataBuffer()).getData() : pixels;
                int r = rxReceive(h, target, w, ht);
                if (r == 2) {
                    w = rxWidth(h);
                    ht = rxHeight(h);
                    frames[0] = frames[1] = null;
                    if (w > 0 && ht > 0) {
                        frames[0] = new BufferedImage(w, ht, BufferedImage.TYPE_INT_RGB);
                        frames[1] = new BufferedImage(w, ht, BufferedImage.TYPE_INT_RGB);
                    }
                } else if (r == 1 && w > 0) {
                    connected = rxSenderName(h);
                    status = "Receiving \"" + connected + "\" " + w + "x" + ht;
                    final BufferedImage show = frames[which];
                    which = 1 - which;
                    SwingUtilities.invokeLater(new Runnable() {

                        public void run() {
                            if (running && Alchemy.canvas != null) {
                                Alchemy.canvas.setLiveBackground(show);
                            }
                        }
                    });
                } else if (r == 0) {
                    status = "Waiting for " + (wanted.length() == 0 ? "a " + word() + " sender" : "\"" + wanted + "\"");
                }
                long wait = 1000 / fps - (System.currentTimeMillis() - t0);
                if (wait > 0) {
                    Thread.sleep(wait);
                }
            }
        } catch (Throwable t) {
            status = word() + " input stopped: " + t;
        } finally {
            try {
                rxRelease(h);
            } catch (Throwable t) {
            }
            running = false;
        }
    }
}
