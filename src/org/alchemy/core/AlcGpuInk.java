/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Paint;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.prefs.Preferences;

import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.system.MemoryUtil;

import static org.lwjgl.opengl.GL33C.*;

/**
 * Kinseam's new engine, the graphics card's side: draws the strokes kept as ink (AlcInk) straight from their points
 * and marks. A run of them is one call, however many there are.
 *
 * A stroke that crosses itself must not get darker or brighter where it does, just as one filled outline doesn't. Each
 * shape therefore draws at its own depth, a little nearer than the one before: later shapes always show over earlier
 * ones, while a second triangle of the same shape, at the same depth, is turned away.
 *
 * It draws into the same picture as AlcGpu, in the strokes' own order, so strokes that are still outlines, effects,
 * Spout, the screen and saving all carry on as they were. OpenGL is only touched on AlcGpu's thread.
 */
public final class AlcGpuInk {

    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/gpu");
    private static volatile boolean wanted = startWanted();
    /** why the card can't run it (null: it can, or hasn't been asked) */
    static volatile String failure;
    /** strokes' shapes the last frame drew from ink, and from outlines (Performance) */
    static volatile int inks, outlines;
    /** ...and how many of those outlines it drew packed (AlcPack) */
    static volatile int packed;

    private static boolean startWanted() {
        String o = System.getProperty("kinseam.newEngine");
        return o != null ? "true".equalsIgnoreCase(o) : PREFS.getBoolean("newEngine", false);
    }

    /** The switch in Performance (off until switched on) */
    public static boolean isWanted() {
        return wanted;
    }

    public static void setWanted(boolean on) {
        wanted = on;
        PREFS.putBoolean("newEngine", on);
    }

    /** Switched on, and drawing on the graphics card */
    static boolean on() {
        return wanted && failure == null && AlcGpu.isHoped();
    }

    //////////////////////////////////////////////////////////////
    // PLANNING A FRAME (Swing thread)
    //////////////////////////////////////////////////////////////
    /** fours of floats that describe one drawn shape */
    private static final int RECORD = 10;

    /** What one frame draws from ink: every number the card needs, copied, so brushes can move on */
    static final class Frame {

        FloatBuffer data = MemoryUtil.memAllocFloat(1 << 16);
        /** per drawn shape: corners, 1, 0, its record's number (as the card's indirect draws read them) */
        IntBuffer cmds = MemoryUtil.memAllocInt(1 << 10);
        /** shape i of the frame: its first drawn shape and how many (mirror copies); -1: not ink */
        int[] first = new int[0], count = new int[0];
        int records, recordsAt;
        private float[] rec = new float[RECORD * 4 * 64];
        /** the packed outlines still to be copied in (end does it, on several cores): shape, outline, where, first record */
        private AlcShape[] late = new AlcShape[1024];
        private AlcPack[] latePack = new AlcPack[1024];
        private int[] lateAt = new int[1024], lateRecord = new int[1024];
        private int lates;
        long number;
    }

    private static long frames;
    private final Frame[] pool = {new Frame(), new Frame()};
    private int slot;

    /** Start planning a frame of n shapes */
    Frame begin(int n) {
        slot ^= 1;
        Frame f = pool[slot];
        f.data.clear();
        f.cmds.clear();
        f.records = 0;
        f.lates = 0;
        f.number = ++frames;
        if (f.first.length < n) {
            f.first = new int[n + 256];
            f.count = new int[n + 256];
        }
        java.util.Arrays.fill(f.first, 0, n, -1);
        return f;
    }

    /** This shape can be drawn from its ink just as its outline would be */
    static AlcInk inkOf(AlcShape s) {
        AlcInk k = s.getInk();
        if (k == null || s.style != AlcConstants.STYLE_FILL || !on()) {
            return null;
        }
        Paint p = s.getPaint();
        return p instanceof Color || p instanceof GradientPaint ? k : null;
    }

    private static final int MOST = 1 << 20;

    /** Put shape i in the frame */
    void add(Frame f, int i, AlcShape s, AlcInk k) {
        f.first[i] = f.records;
        f.count[i] = 0;
        int corners = k.corners();
        if (corners == 0) {
            return;
        }
        boolean travels = s.getTravel() > 0;
        int room = k.room(f.number, travels);
        if (f.data.remaining() < room) {
            f.data = MemoryUtil.memRealloc(f.data, Math.max(f.data.capacity() * 2, f.data.position() + room + 4096));
        }
        int at = k.put(f.data, f.number, travels);
        AffineTransform[] mirror = s.mirror;
        int copies = 1 + (mirror == null ? 0 : mirror.length);
        for (int c = 0; c < copies && f.records < MOST; c++) {
            record(f, s, k, at, c == 0 ? null : mirror[c - 1]);
            command(f, corners, f.records);
            f.records++;
            f.count[i]++;
        }
    }

    /** Put shape i in the frame: an outline, packed */
    void add(Frame f, int i, AlcShape s, AlcPack k) {
        f.first[i] = f.records;
        f.count[i] = 0;
        if (f.data.remaining() < k.n * 4) {
            f.data = MemoryUtil.memRealloc(f.data, Math.max(f.data.capacity() * 2, f.data.position() + k.n * 4 + 4096));
        }
        int at = f.data.position() / 4, corners = k.corners();
        f.data.position((at + k.n) * 4);
        if (f.lates == f.late.length) {
            int most = f.lates * 2;
            f.late = java.util.Arrays.copyOf(f.late, most);
            f.latePack = java.util.Arrays.copyOf(f.latePack, most);
            f.lateAt = java.util.Arrays.copyOf(f.lateAt, most);
            f.lateRecord = java.util.Arrays.copyOf(f.lateRecord, most);
        }
        f.late[f.lates] = s;
        f.latePack[f.lates] = k;
        f.lateAt[f.lates] = at;
        f.lateRecord[f.lates++] = f.records;
        AffineTransform[] mirror = s.mirror;
        int copies = 1 + (mirror == null ? 0 : mirror.length);
        for (int c = 0; c < copies && f.records < MOST; c++) {
            start(f);
            command(f, corners, f.records);
            f.records++;
            f.count[i]++;
        }
    }

    /** The packed outlines a..b, copied into their places (any thread; each has its own) */
    private static void copy(Frame f, FloatBuffer d, int a, int b) {
        for (int j = a; j < b; j++) {
            AlcShape s = f.late[j];
            AlcPack k = f.latePack[j];
            d.position(f.lateAt[j] * 4);
            d.put(k.t, 0, k.n * 4);
            AffineTransform[] mirror = s.mirror;
            int copies = 1 + (mirror == null ? 0 : mirror.length);
            for (int c = 0; c < copies && f.lateRecord[j] + c < MOST; c++) {
                int r = f.lateRecord[j] + c, o = r * RECORD * 4;
                f.rec[o] = k.lines ? 3 : 2;
                f.rec[o + 1] = f.lateAt[j];
                f.rec[o + 2] = k.n;
                f.rec[o + 3] = k.half;
                f.rec[o + 39] = k.round;
                // (its path has been moved by any carry already)
                record(f, r, o, s, null, c == 0 ? null : mirror[c - 1]);
            }
        }
    }

    private static final int SHARE = 512;

    private static int start(Frame f) {
        int o = f.records * RECORD * 4;
        if (o + RECORD * 4 > f.rec.length) {
            f.rec = java.util.Arrays.copyOf(f.rec, f.rec.length * 2);
        }
        return o;
    }

    private static void command(Frame f, int corners, int record) {
        if (f.cmds.remaining() < 4) {
            f.cmds = MemoryUtil.memRealloc(f.cmds, f.cmds.capacity() * 2);
        }
        f.cmds.put(corners).put(1).put(0).put(record);
    }

    /** Shape i (already in the frame) is drawn once more, for its shading; how many draws that adds */
    int again(Frame f, int i) {
        for (int c = 0; c < f.count[i]; c++) {
            int r = f.first[i] + c;
            command(f, f.cmds.get(r * 4), r);
        }
        return f.count[i];
    }

    /** The number the next draw added will have */
    static int next(Frame f) {
        return f.cmds.position() / 4;
    }

    private static void record(Frame f, AlcShape s, AlcInk k, int at, AffineTransform mirror) {
        int o = start(f);
        float[] r = f.rec;
        r[o] = k.line != null ? 0 : 1;
        r[o + 1] = at;
        r[o + 2] = k.line != null ? k.line.n : k.mesh.corners;
        r[o + 3] = k.line != null ? k.side : k.mesh.at;
        r[o + 39] = k.line != null ? 0 : k.count;
        record(f, f.records, o, s, s.getCarry(), mirror);
    }

    /** ...what every kind has: its depth, paint, place and shading */
    private static void record(Frame f, int number, int o, AlcShape s, AffineTransform carry, AffineTransform mirror) {
        float[] r = f.rec;
        Paint p = s.getPaint();
        r[o + 4] = 1f - 2f * (number + 1) / (MOST + 2f);   // its depth: nearer than the shapes before it
        if (p instanceof GradientPaint) {
            GradientPaint g = (GradientPaint) p;
            r[o + 5] = g.isCyclic() ? 2 : 1;
            Point2D a = g.getPoint1(), b = g.getPoint2();
            float dx = (float) (b.getX() - a.getX()), dy = (float) (b.getY() - a.getY()), d = Math.max(dx * dx + dy * dy, 1e-9f);
            r[o + 6] = (float) a.getX();
            r[o + 7] = (float) a.getY();
            r[o + 8] = dx / d;
            r[o + 9] = dy / d;
            colour(r, o + 12, g.getColor1());
            colour(r, o + 16, g.getColor2());
        } else {
            r[o + 5] = 0;
            r[o + 6] = r[o + 7] = r[o + 8] = r[o + 9] = 0;
            colour(r, o + 12, (Color) p);
            colour(r, o + 16, (Color) p);
        }
        r[o + 10] = r[o + 11] = 0;
        matrix(r, o + 20, carry);
        matrix(r, o + 28, mirror);
        r[o + 36] = s.getShading();
        r[o + 37] = s.getShadeDepth();
        r[o + 38] = s.getTravel();
    }

    private static void colour(float[] r, int o, Color c) {
        r[o] = c.getRed() / 255f;
        r[o + 1] = c.getGreen() / 255f;
        r[o + 2] = c.getBlue() / 255f;
        r[o + 3] = c.getAlpha() / 255f;
    }

    private static void matrix(float[] r, int o, AffineTransform t) {
        r[o] = t == null ? 1 : (float) t.getScaleX();
        r[o + 1] = t == null ? 0 : (float) t.getShearY();
        r[o + 2] = t == null ? 0 : (float) t.getShearX();
        r[o + 3] = t == null ? 1 : (float) t.getScaleY();
        r[o + 4] = t == null ? 0 : (float) t.getTranslateX();
        r[o + 5] = t == null ? 0 : (float) t.getTranslateY();
        r[o + 6] = r[o + 7] = 0;
    }

    /** The frame is planned */
    void end(final Frame f) {
        final int n = f.records * RECORD * 4;
        if (f.data.remaining() < n) {
            f.data = MemoryUtil.memRealloc(f.data, Math.max(f.data.capacity() * 2, f.data.position() + n));
        }
        f.recordsAt = f.data.position() / 4;
        final FloatBuffer data = f.data;
        final int at = data.position();
        AlcParallel.forEach((f.lates + SHARE - 1) / SHARE, new java.util.function.IntConsumer() {

            public void accept(int c) {
                copy(f, data.duplicate(), c * SHARE, Math.min(f.lates, (c + 1) * SHARE));
            }
        });
        final int each = SHARE * RECORD * 4;
        AlcParallel.forEach((n + each - 1) / each, new java.util.function.IntConsumer() {

            public void accept(int c) {
                FloatBuffer d = data.duplicate();
                d.position(at + c * each);
                d.put(f.rec, c * each, Math.min(each, n - c * each));
            }
        });
        java.util.Arrays.fill(f.late, 0, f.lates, null);   // (a cleared canvas's shapes are not held on to)
        java.util.Arrays.fill(f.latePack, 0, f.lates, null);
        f.data.position(at + n);
        f.data.flip();
        f.cmds.flip();
    }

    //////////////////////////////////////////////////////////////
    // DRAWING (AlcGpu's thread)
    //////////////////////////////////////////////////////////////
    /** what a draw is for: the picture (and the glass's own colour), the shading's mask, the Travel pulse */
    static final int PICTURE = 0, MASK = 1, TRAVEL = 2;
    private static final String VS = "#version 330 core\n"
            + "layout(location = 0) in int aRec;\n"
            + "uniform samplerBuffer uData; uniform int uRecords, uOne, uPass; uniform float uScale; uniform vec2 uSize;\n"
            + "flat out vec4 vC1, vC2; flat out int vMode; noperspective out float vT;\n"
            + "flat out vec4 vShade; noperspective out float vAlong;\n"
            + "int F, N; float side;\n"
            + "vec4 pt(int i) { return texelFetch(uData, F + clamp(i, 0, N - 1)); }\n"
            // the same way to the side as AlcLab.ribbon: across the points either side, straight down where they meet
            + "vec2 across(vec2 d) { float l = length(d); return l > 0.0 ? vec2(-d.y, d.x) / l : vec2(0.0, 1.0); }\n"
            + "vec2 mid(int i) { i = clamp(i, 0, N - 1); vec2 p = pt(i).xy; return side == 0.0 ? p : p + across(pt(i + 1).xy - pt(i - 1).xy) * side; }\n"
            + "void main() {\n"
            + "  int R = uRecords + (aRec + uOne) * " + RECORD + ";\n"
            + "  vec4 a = texelFetch(uData, R), b = texelFetch(uData, R + 1), g = texelFetch(uData, R + 2);\n"
            + "  vec4 h = texelFetch(uData, R + 9);\n"
            + "  F = int(a.y); vec2 p; vAlong = 0.0;\n"
            // the shading's mask, as AlcGpu's: R 1 Metal or 2 Oil slick, G Glass, B depth. A: how bright its Travel pulse is
            + "  vShade = vec4(h.x == 1.0 ? 1.0 : h.x == 3.0 ? 2.0 : 0.0, h.x == 2.0 ? 1.0 : 0.0, h.y, h.z);\n"
            + "  if (a.x == 0.0) {\n"
            + "    N = int(a.z); side = a.w;\n"
            + "    int c = gl_VertexID % 6, i = gl_VertexID / 6 + (c == 2 || c >= 4 ? 1 : 0);\n"
            + "    float s = c == 0 || c == 2 || c == 4 ? 1.0 : -1.0;\n"   // 0+ 0- 1+   0- 1+ 1-
            + "    p = mid(i) + across(mid(i + 1) - mid(i - 1)) * pt(i).z * s; vAlong = pt(i).w;\n"
            // an outline as strips (AlcPack): each four is a point on one side and the one across from it
            + "  } else if (a.x == 2.0) {\n"
            + "    int c = gl_VertexID % 6, i = F + gl_VertexID / 6;\n"
            + "    vec4 q = texelFetch(uData, i), e = texelFetch(uData, i + 1);\n"
            + "    p = q.x > 1e29 || e.x > 1e29 ? vec2(0.0) : c == 0 ? q.xy : c == 1 || c == 3 ? q.zw : c == 5 ? e.zw : e.xy;\n"
            // a line as its pieces: each four is one, from end to end. A quad, the corner to the piece before, round ends
            + "  } else if (a.x == 3.0) {\n"
            + "    N = int(a.z); int k = int(h.w), each = 12 + k * 6, c = gl_VertexID % each, i = gl_VertexID / each;\n"
            + "    vec4 q = texelFetch(uData, F + i); vec2 n = across(q.zw - q.xy) * a.w;\n"
            + "    if (c < 6) {\n"
            + "      p = (c == 0 || c == 1 || c == 3 ? q.xy : q.zw) + n * (c == 0 || c == 2 || c == 4 ? 1.0 : -1.0);\n"
            + "    } else if (c < 12) {\n"
            + "      vec4 b4 = i > 0 ? texelFetch(uData, F + i - 1) : vec4(1e30); float s = c < 9 ? 1.0 : -1.0; int j = (c - 6) % 3;\n"
            + "      p = q.xy; if (b4.zw == q.xy && j > 0) p += (j == 1 ? across(b4.zw - b4.xy) * a.w : n) * s;\n"
            + "    } else {\n"
            + "      int j = c - 12; bool last = j >= k * 3; j -= last ? k * 3 : 0;\n"
            + "      vec4 o4 = last ? (i < N - 1 ? texelFetch(uData, F + i + 1) : vec4(1e30)) : (i > 0 ? texelFetch(uData, F + i - 1) : vec4(1e30));\n"
            + "      p = last ? q.zw : q.xy;\n"
            + "      if ((last ? o4.xy : o4.zw) != p && j % 3 > 0) {\n"
            + "        float w = 3.14159265 * float(j / 3 + j % 3 - 1) / float(k);\n"
            + "        p += n * cos(w) + vec2(n.y, -n.x) * sin(w) * (last ? 1.0 : -1.0);\n"
            + "      }\n"
            + "    }\n"
            + "  } else {\n"
            + "    int n = int(a.z), m = gl_VertexID / n;\n"
            + "    vec3 u = texelFetch(uData, int(a.w) + gl_VertexID % n).xyz;\n"
            + "    vec4 q = texelFetch(uData, F + m * 2), e = texelFetch(uData, F + m * 2 + 1);\n"
            + "    p = q.xy + q.zw * (u.x + e.z * u.z) + e.xy * u.y;\n"
            + "    vAlong = h.w > 1.0 ? float(m) / (h.w - 1.0) : 0.5 - 0.5 * u.x;\n"   // mark after mark; a mark alone: across it
            + "  }\n"
            + "  vec4 m = texelFetch(uData, R + 5); vec2 t = texelFetch(uData, R + 6).xy;\n"
            + "  p = mat2(m.xy, m.zw) * p + t;\n"
            + "  vT = dot(p - b.zw, g.xy); vMode = int(b.y);\n"
            + "  vC1 = texelFetch(uData, R + 3); vC2 = texelFetch(uData, R + 4);\n"
            + "  m = texelFetch(uData, R + 7); t = texelFetch(uData, R + 8).xy;\n"
            + "  p = (mat2(m.xy, m.zw) * p + t) * uScale;\n"
            + "  gl_Position = vec4(p / uSize * 2.0 - 1.0, b.x, 1.0);\n"
            + "}\n";
    private static final String FS = "#version 330 core\n"
            + "flat in vec4 vC1, vC2; flat in int vMode; noperspective in float vT; out vec4 o;\n"
            + "flat in vec4 vShade; noperspective in float vAlong; uniform int uPass; uniform float uPhase, uWidth;\n"
            + "void main() {\n"
            + "  if (uPass == " + MASK + ") { o = vec4(vShade.rgb, 1.0); return; }\n"
            + "  if (uPass == " + TRAVEL + ") {\n"   // (as AlcGpuShade.TRAVEL_FS)
            + "    float d = abs(vAlong - uPhase); d = min(d, 1.0 - d);\n"
            + "    o = vec4(0.0, 0.0, 0.0, (1.0 - smoothstep(0.0, uWidth * 0.5, d)) * vShade.a); return;\n"
            + "  }\n"
            + "  vec4 c = vC1;\n"
            + "  if (vMode > 0) {\n"
            + "    float t = vT;\n"
            + "    if (vMode == 2) { t = mod(t, 2.0); if (t > 1.0) t = 2.0 - t; } else { t = clamp(t, 0.0, 1.0); }\n"
            + "    c = mix(vC1, vC2, t);\n"
            + "  }\n"
            + "  o = vec4(c.rgb * c.a, c.a);\n"
            + "}\n";

    private int prog, uRecords, uOne, uScale, uSize, uPass, uPhase, uWidth;
    private int vao, ids, idRoom, buf, tex, cmdBuf;
    private boolean together;
    private int mostTexels;

    private void setUp() {
        GLCapabilities c = GL.getCapabilities();
        together = (c.OpenGL43 || c.GL_ARB_multi_draw_indirect && c.GL_ARB_base_instance) && !Boolean.getBoolean("kinseam.oneByOne");
        mostTexels = glGetInteger(GL_MAX_TEXTURE_BUFFER_SIZE);
        prog = AlcGpu.program(VS, FS);
        uRecords = glGetUniformLocation(prog, "uRecords");
        uOne = glGetUniformLocation(prog, "uOne");
        uScale = glGetUniformLocation(prog, "uScale");
        uSize = glGetUniformLocation(prog, "uSize");
        uPass = glGetUniformLocation(prog, "uPass");
        uPhase = glGetUniformLocation(prog, "uPhase");
        uWidth = glGetUniformLocation(prog, "uWidth");
        glUseProgram(prog);
        glUniform1i(glGetUniformLocation(prog, "uData"), 0);
        vao = glGenVertexArrays();
        ids = glGenBuffers();
        buf = glGenBuffers();
        tex = glGenTextures();
        cmdBuf = glGenBuffers();
    }

    /** Hand the frame's numbers to the card. False: it can't (from the next frame on, brushes' outlines are drawn) */
    boolean upload(Frame f) {
        if (f.records == 0) {
            return true;
        }
        try {
            if (prog == 0) {
                setUp();
            }
            if (f.data.limit() / 4 > mostTexels) {
                throw new IllegalStateException("too much for this graphics card");
            }
        } catch (IllegalStateException e) {
            failure = e.getMessage();
            System.err.println("Kinseam new engine: drawing from outlines - " + failure);
            return false;
        }
        glBindBuffer(GL_TEXTURE_BUFFER, buf);
        glBufferData(GL_TEXTURE_BUFFER, f.data, GL_STREAM_DRAW);
        glBindTexture(GL_TEXTURE_BUFFER, tex);
        glTexBuffer(GL_TEXTURE_BUFFER, GL_RGBA32F, buf);
        glBindBuffer(GL_TEXTURE_BUFFER, 0);
        if (together) {
            glBindBuffer(GL43C.GL_DRAW_INDIRECT_BUFFER, cmdBuf);
            glBufferData(GL43C.GL_DRAW_INDIRECT_BUFFER, f.cmds, GL_STREAM_DRAW);
            glBindBuffer(GL43C.GL_DRAW_INDIRECT_BUFFER, 0);
            if (idRoom < f.records) {
                // the numbers 0, 1, 2...: each draw reads its own through its base instance
                idRoom = Math.max(1024, f.records * 2);
                IntBuffer b = MemoryUtil.memAllocInt(idRoom);
                for (int i = 0; i < idRoom; i++) {
                    b.put(i);
                }
                b.flip();
                glBindVertexArray(vao);
                glBindBuffer(GL_ARRAY_BUFFER, ids);
                glBufferData(GL_ARRAY_BUFFER, b, GL_STATIC_DRAW);
                glEnableVertexAttribArray(0);
                glVertexAttribIPointer(0, 1, GL_INT, 4, 0L);
                glVertexAttribDivisor(0, 1);
                MemoryUtil.memFree(b);
            }
        }
        return true;
    }

    /** Draw n of the frame's drawn shapes, from first on (the caller's blend mode and target are set) */
    void draw(Frame f, int first, int n, float scale, int w, int h) {
        draw(f, PICTURE, first, n, scale, w, h, 0, 1);
    }

    /** The same for one of the shading's passes (PICTURE, MASK or TRAVEL with where the pulse is and how wide) */
    void draw(Frame f, int pass, int first, int n, float scale, int w, int h, float phase, float width) {
        if (n <= 0) {
            return;
        }
        glUseProgram(prog);
        glBindVertexArray(vao);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_BUFFER, tex);
        glUniform1i(uRecords, f.recordsAt);
        glUniform1f(uScale, scale);
        glUniform2f(uSize, w, h);
        glUniform1i(uPass, pass);
        glUniform1f(uPhase, phase);
        glUniform1f(uWidth, width);
        glDisable(GL_STENCIL_TEST);
        if (pass == PICTURE) {
            glEnable(GL_DEPTH_TEST);   // (the others keep the highest value, however often a spot is drawn)
        }
        glDepthMask(true);
        glDepthFunc(GL_LESS);
        if (together) {
            glUniform1i(uOne, 0);
            glBindBuffer(GL43C.GL_DRAW_INDIRECT_BUFFER, cmdBuf);
            GL43C.glMultiDrawArraysIndirect(GL_TRIANGLES, first * 16L, n, 16);
            glBindBuffer(GL43C.GL_DRAW_INDIRECT_BUFFER, 0);
        } else {
            for (int i = first; i < first + n; i++) {
                glUniform1i(uOne, f.cmds.get(i * 4 + 3));
                glDrawArrays(GL_TRIANGLES, 0, f.cmds.get(i * 4));
            }
        }
        glDisable(GL_DEPTH_TEST);
        glEnable(GL_STENCIL_TEST);
    }
}
