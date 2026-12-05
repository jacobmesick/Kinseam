/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.util.prefs.Preferences;

/**
 * Kinseam: tempo from OSC, e.g. Resolume's OSC output. Listens on a UDP port for
 * <ul>
 * <li>/composition/tempocontroller/tempo - the BPM (Resolume sends it as 0..1 over
 *     20..500 BPM; plain BPM values above 1 are taken as they are)</li>
 * <li>/composition/tempocontroller/resync - the bar starts now (Resolume's Resync button)</li>
 * </ul>
 * Any address ending in /tempo or /bpm counts as tempo, any ending in /resync as resync.
 */
public final class AlcOscSync {

    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/audio/osc");
    /** Resolume's tempo range when it sends the tempo as 0..1 */
    static final float MIN_BPM = 20, MAX_BPM = 500;
    private static AlcOscSync instance;

    private volatile boolean enabled = PREFS.getBoolean("enabled", false);
    private volatile int port = PREFS.getInt("port", 7001);
    private volatile float bpm;
    private volatile long lastTempo, lastMessage;
    private volatile String lastAddress = "";
    private volatile String error;
    private DatagramSocket socket;
    private Thread thread;

    public static synchronized AlcOscSync get() {
        if (instance == null) {
            instance = new AlcOscSync();
        }
        return instance;
    }

    private AlcOscSync() {
        if (enabled) {
            start();
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public synchronized void setEnabled(boolean on) {
        enabled = on;
        PREFS.putBoolean("enabled", on);
        if (on) {
            start();
        } else {
            stop();
        }
    }

    public int getPort() {
        return port;
    }

    public synchronized void setPort(int p) {
        p = Math.max(1024, Math.min(65535, p));
        if (p == port) {
            return;
        }
        port = p;
        PREFS.putInt("port", p);
        if (enabled) {
            stop();
            start();
        }
    }

    /** The BPM last received, if it came in the last 30 s (else 0) */
    public float getBpm() {
        return enabled && System.currentTimeMillis() - lastTempo < 30000 ? bpm : 0;
    }

    /** One line for the Audio panel */
    public String getStatus() {
        if (!enabled) {
            return "Off";
        }
        if (error != null) {
            return error;
        }
        long since = System.currentTimeMillis() - lastMessage;
        if (lastMessage == 0) {
            return "Listening on port " + port + " - no messages yet";
        }
        if (getBpm() > 0) {
            return String.format("%.1f BPM from OSC (port %d)", bpm, port);
        }
        return "Port " + port + ": last " + lastAddress + (since < 5000 ? "" : " (" + since / 1000 + " s ago)");
    }

    // ------------------------------------------------------------------ receiving

    private synchronized void start() {
        stop();
        error = null;
        try {
            socket = new DatagramSocket(null);
            socket.setReuseAddress(true);
            socket.bind(new InetSocketAddress(port));
        } catch (Exception ex) {
            error = "Port " + port + " is in use - pick another";
            socket = null;
            return;
        }
        final DatagramSocket s = socket;
        thread = new Thread("Kinseam OSC sync") {

            @Override
            public void run() {
                byte[] buf = new byte[4096];
                while (!s.isClosed()) {
                    try {
                        DatagramPacket p = new DatagramPacket(buf, buf.length);
                        s.receive(p);
                        handle(ByteBuffer.wrap(p.getData(), 0, p.getLength()));
                    } catch (Exception ex) {
                        // closed, or a packet we don't understand
                    }
                }
            }
        };
        thread.setDaemon(true);
        thread.start();
    }

    private synchronized void stop() {
        if (socket != null) {
            socket.close();
            socket = null;
        }
        thread = null;
    }

    /** One OSC packet: a message or a bundle of them */
    void handle(ByteBuffer b) {
        int start = b.position(), end = b.limit();
        String addr = readString(b);
        if ("#bundle".equals(addr)) {
            b.position(start + 16);   // "#bundle" + 8-byte time tag
            while (b.position() + 4 <= end) {
                int size = b.getInt();
                if (size <= 0 || b.position() + size > end) {
                    return;
                }
                ByteBuffer part = b.duplicate();
                part.limit(b.position() + size);
                handle(part.slice());
                b.position(b.position() + size);
            }
            return;
        }
        if (addr == null || !addr.startsWith("/")) {
            return;
        }
        String tags = b.hasRemaining() ? readString(b) : ",";
        float v = Float.NaN;
        if (tags != null && tags.length() > 1) {
            char t = tags.charAt(1);
            if (t == 'f') {
                v = b.getFloat();
            } else if (t == 'i') {
                v = b.getInt();
            } else if (t == 'd') {
                v = (float) b.getDouble();
            } else if (t == 'T') {
                v = 1;
            } else if (t == 'F') {
                v = 0;
            }
        }
        message(addr, v);
    }

    /** React to one message (package-visible for testing) */
    void message(String addr, float v) {
        lastMessage = System.currentTimeMillis();
        lastAddress = addr;
        AlcSongs.get().osc(addr, v);
        String a = addr.toLowerCase();
        if (a.endsWith("/tempo") || a.endsWith("/bpm") || a.endsWith("/tempo/value")) {
            if (Float.isNaN(v) || v <= 0) {
                return;
            }
            float b = v <= 1f ? MIN_BPM + v * (MAX_BPM - MIN_BPM) : v;
            if (b >= 20 && b <= 999) {
                bpm = b;
                lastTempo = lastMessage;
            }
        } else if (a.endsWith("/resync") || a.endsWith("/resync/value")) {
            if (Float.isNaN(v) || v > 0) {
                AlcAudioClock.get().resync();
            }
        }
    }

    /** An OSC string: ASCII, ended by 0, padded to 4 bytes */
    private static String readString(ByteBuffer b) {
        int s = b.position();
        int e = s;
        while (e < b.limit() && b.get(e) != 0) {
            e++;
        }
        if (e >= b.limit()) {
            return null;
        }
        byte[] bytes = new byte[e - s];
        b.get(bytes);
        b.position(Math.min(b.limit(), (e + 4) & ~3));
        return new String(bytes, java.nio.charset.StandardCharsets.US_ASCII);
    }
}
