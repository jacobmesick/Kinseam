/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Shape;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.geom.PathIterator;
import java.util.ArrayList;
import java.util.List;

/**
 * Kinseam stroke shading: Metal, Glass and Travel, drawn by the graphics card (AlcGpu.Engine runs
 * the passes; this class holds what needs no OpenGL: where each point is along its stroke, the
 * Travel pulse's geometry, the shaders, the timings and the clock that keeps shaded strokes lit
 * when the canvas is still). The processor, SVG and saved pictures never see shading.
 */
public final class AlcGpuShade {

    private AlcGpuShade() {
    }

    //////////////////////////////////////////////////////////////
    // ALONG THE STROKE
    //////////////////////////////////////////////////////////////

    /** The flattened outline: its subpaths' points (x, y pairs; repeated points and a closing point equal to the first are dropped) */
    static List<float[]> subpaths(Shape s, float flatness) {
        List<float[]> out = new ArrayList<float[]>();
        float[] buf = new float[64];
        int n = 0;
        float[] c = new float[6];
        for (PathIterator it = s.getPathIterator(null, flatness); !it.isDone(); it.next()) {
            int type = it.currentSegment(c);
            if (type == PathIterator.SEG_MOVETO) {
                if (n > 0) {
                    out.add(trim(buf, n));
                }
                n = 0;
            }
            if (type == PathIterator.SEG_LINETO && n >= 2 && buf[n - 2] == c[0] && buf[n - 1] == c[1]) {
                continue;   // a point repeated (Java's outlines start that way)
            }
            if (type == PathIterator.SEG_MOVETO || type == PathIterator.SEG_LINETO) {
                if (n + 2 > buf.length) {
                    buf = java.util.Arrays.copyOf(buf, buf.length * 2);
                }
                buf[n++] = c[0];
                buf[n++] = c[1];
            }
        }
        if (n > 0) {
            out.add(trim(buf, n));
        }
        return out;
    }

    private static float[] trim(float[] buf, int n) {
        if (n >= 4 && buf[0] == buf[n - 2] && buf[1] == buf[n - 1]) {
            n -= 2;
        }
        return java.util.Arrays.copyOf(buf, n);
    }

    /**
     * Where each flattened point of s is along its stroke, 0..1. One closed outline of 4 or
     * more points (a ribbon): out along the first half and back along the second, by length.
     * Several outlines (dots, stamps): outline k of m is k / (m - 1) for all its points.
     */
    public static float[] along(Shape s, float flatness) {
        List<float[]> subs = subpaths(s, flatness);
        int total = 0;
        for (float[] p : subs) {
            total += p.length / 2;
        }
        float[] out = new float[total];
        if (subs.size() == 1) {
            float[] p = subs.get(0);
            alongOne(p, out, 0);
        } else if (subs.size() > 1) {
            int at = 0;
            for (int k = 0; k < subs.size(); k++) {
                float v = k / (float) (subs.size() - 1);
                for (int i = 0; i < subs.get(k).length / 2; i++) {
                    out[at++] = v;
                }
            }
        }
        return out;
    }

    private static void alongOne(float[] p, float[] out, int at) {
        int n = p.length / 2;
        if (n <= 1) {
            return;
        }
        double[] c = new double[n];
        for (int i = 1; i < n; i++) {
            c[i] = c[i - 1] + Math.hypot(p[2 * i] - p[2 * i - 2], p[2 * i + 1] - p[2 * i - 1]);
        }
        if (n < 4) {
            for (int i = 0; i < n; i++) {
                out[at + i] = c[n - 1] > 0 ? (float) (c[i] / c[n - 1]) : 0;
            }
            return;
        }
        // out along points 0..h-1, back along h..n-1 (a Brush Lab ribbon: n/2 points each way),
        // each side by its own length (the caps between them don't count)
        int h = n / 2;
        double out1 = c[h - 1], back = c[n - 1] - c[h];
        for (int i = 0; i < h; i++) {
            out[at + i] = out1 > 0 ? (float) (c[i] / out1) : 0;
        }
        for (int i = h; i < n; i++) {
            out[at + i] = back > 0 ? (float) (1 - (c[i] - c[h]) / back) : 1;
        }
    }

    /**
     * Triangles (x, y, along per vertex) covering s, for the Travel pulse: a strip between the
     * two halves of a ribbon's outline, a band along a stroked line, or each small outline
     * (dots, stamps) as a fan with its one along value.
     */
    static float[] travelTriangles(Shape s, boolean stroked, float lineWidth, float flatness) {
        List<float[]> subs = subpaths(s, flatness);
        Tris t = new Tris();
        if (stroked) {
            double len = 0;
            for (float[] p : subs) {
                for (int i = 1; i < p.length / 2; i++) {
                    len += Math.hypot(p[2 * i] - p[2 * i - 2], p[2 * i + 1] - p[2 * i - 1]);
                }
            }
            float hw = Math.max(0.5f, lineWidth / 2f);
            double c = 0;
            for (float[] p : subs) {
                for (int i = 1; i < p.length / 2; i++) {
                    float x0 = p[2 * i - 2], y0 = p[2 * i - 1], x1 = p[2 * i], y1 = p[2 * i + 1];
                    double d = Math.hypot(x1 - x0, y1 - y0);
                    if (d <= 0) {
                        continue;
                    }
                    float nx = (float) (-(y1 - y0) / d * hw), ny = (float) ((x1 - x0) / d * hw);
                    float a0 = len > 0 ? (float) (c / len) : 0, a1 = len > 0 ? (float) ((c + d) / len) : 0;
                    t.quad(x0 + nx, y0 + ny, a0, x1 + nx, y1 + ny, a1, x1 - nx, y1 - ny, a1, x0 - nx, y0 - ny, a0);
                    c += d;
                }
            }
            return t.done();
        }
        if (subs.size() == 1 && subs.get(0).length / 2 >= 4) {
            float[] p = subs.get(0);
            int n = p.length / 2, h = n / 2;
            float[] a = new float[n];
            alongOne(p, a, 0);
            // side A: points 0..h-1 (along rising); side B: points n-1 down to h (along rising)
            int m = Math.max(h + 1, n - h + 1);
            float[] pa = new float[3], pb = new float[3];
            float[] qa = new float[3], qb = new float[3];
            for (int k = 0; k <= m; k++) {
                float u = k / (float) m;
                at(p, a, 0, h - 1, 1, u, qa);
                atBack(p, a, n, h, u, qb);
                if (k > 0) {
                    t.quad(pa[0], pa[1], pa[2], qa[0], qa[1], qa[2], qb[0], qb[1], qb[2], pb[0], pb[1], pb[2]);
                }
                System.arraycopy(qa, 0, pa, 0, 3);
                System.arraycopy(qb, 0, pb, 0, 3);
            }
            return t.done();
        }
        for (int k = 0; k < subs.size(); k++) {
            float[] p = subs.get(k);
            float v = subs.size() == 1 ? 0 : k / (float) (subs.size() - 1);
            for (int i = 1; i + 1 < p.length / 2; i++) {
                t.tri(p[0], p[1], v, p[2 * i], p[2 * i + 1], v, p[2 * i + 2], p[2 * i + 3], v);
            }
        }
        return t.done();
    }

    /** The point at along u on points from..to (step 1) of p, whose along values a rise */
    private static void at(float[] p, float[] a, int from, int to, int step, float u, float[] out) {
        int i = from;
        while (i < to && a[i + 1] < u) {
            i++;
        }
        int j = Math.min(to, i + 1);
        float t = a[j] > a[i] ? (u - a[i]) / (a[j] - a[i]) : 0;
        t = Math.max(0, Math.min(1, t));
        out[0] = p[2 * i] + (p[2 * j] - p[2 * i]) * t;
        out[1] = p[2 * i + 1] + (p[2 * j + 1] - p[2 * i + 1]) * t;
        out[2] = u;
    }

    /** The same on the way back: points n-1 down to h */
    private static void atBack(float[] p, float[] a, int n, int h, float u, float[] out) {
        // walk from point n-1 (along 0, beside the start) through n-2 ... h (along 1)
        float px = p[2 * n - 2], py = p[2 * n - 1], pu = a[n - 1];
        if (u <= pu) {
            out[0] = px;
            out[1] = py;
            out[2] = u;
            return;
        }
        for (int i = n - 2; i >= h; i--) {
            float qx = p[2 * i], qy = p[2 * i + 1], qu = a[i];
            if (qu >= u) {
                float t = qu > pu ? (u - pu) / (qu - pu) : 0;
                t = Math.max(0, Math.min(1, t));
                out[0] = px + (qx - px) * t;
                out[1] = py + (qy - py) * t;
                out[2] = u;
                return;
            }
            px = qx;
            py = qy;
            pu = qu;
        }
        out[0] = px;
        out[1] = py;
        out[2] = u;
    }

    private static final class Tris {

        float[] d = new float[256];
        int n;

        void v(float x, float y, float a) {
            if (n + 3 > d.length) {
                d = java.util.Arrays.copyOf(d, d.length * 2);
            }
            d[n++] = x;
            d[n++] = y;
            d[n++] = a;
        }

        void tri(float x0, float y0, float a0, float x1, float y1, float a1, float x2, float y2, float a2) {
            v(x0, y0, a0);
            v(x1, y1, a1);
            v(x2, y2, a2);
        }

        void quad(float x0, float y0, float a0, float x1, float y1, float a1, float x2, float y2, float a2, float x3, float y3, float a3) {
            tri(x0, y0, a0, x1, y1, a1, x2, y2, a2);
            tri(x0, y0, a0, x2, y2, a2, x3, y3, a3);
        }

        float[] done() {
            return java.util.Arrays.copyOf(d, n);
        }
    }

    //////////////////////////////////////////////////////////////
    // SHADERS
    //////////////////////////////////////////////////////////////

    /** The Travel pulse: strips carrying along, coloured by how near the pulse is (max-blended into the mask's alpha) */
    static final String TRAVEL_VS = "#version 330 core\n"
            + "layout(location = 0) in vec2 aPos;\n"
            + "layout(location = 1) in float aAlong;\n"
            + "uniform mat3 uM; uniform vec2 uSize;\n"
            + "out float vAlong;\n"
            + "void main() {\n"
            + "  vAlong = aAlong;\n"
            + "  vec3 p = uM * vec3(aPos, 1.0);\n"
            + "  gl_Position = vec4(p.x / uSize.x * 2.0 - 1.0, p.y / uSize.y * 2.0 - 1.0, 0.0, 1.0);\n"
            + "}\n";
    static final String TRAVEL_FS = "#version 330 core\n"
            + "in float vAlong; out vec4 o;\n"
            + "uniform float uPhase, uWidth, uAmount;\n"
            + "void main() {\n"
            + "  float d = abs(vAlong - uPhase); d = min(d, 1.0 - d);\n"
            + "  float b = 1.0 - smoothstep(0.0, uWidth * 0.5, d);\n"
            + "  o = vec4(0.0, 0.0, 0.0, b * uAmount);\n"
            + "}\n";

    /**
     * The distance-field bevel (after Gustavson, "2D Shape Rendering by Distance Fields", OpenGL
     * Insights ch. 12, and Rong and Tan's jump flooding). Seed: a pixel inside the mask (Metal, Oil
     * slick or Glass) with a neighbour outside it (or the frame's edge) holds the point on its edge,
     * half a pixel towards the outside; every other pixel holds none (alpha 0).
     */
    static final String SEED_FS = "#version 330 core\n"
            + "uniform sampler2D uMask; out vec4 o;\n"
            + "bool inside(ivec2 q, ivec2 sz) {\n"
            + "  if (q.x < 0 || q.y < 0 || q.x >= sz.x || q.y >= sz.y) return false;\n"
            + "  vec4 m = texelFetch(uMask, q, 0);\n"
            + "  return m.r > 0.0 || m.g > 0.0;\n"
            + "}\n"
            + "void main() {\n"
            + "  ivec2 p = ivec2(gl_FragCoord.xy), sz = textureSize(uMask, 0);\n"
            + "  o = vec4(-1.0, -1.0, 0.0, 0.0);\n"
            + "  if (!inside(p, sz)) return;\n"
            + "  vec2 out_ = vec2(0.0);\n"
            + "  if (!inside(p + ivec2(1, 0), sz)) out_.x += 1.0;\n"
            + "  if (!inside(p - ivec2(1, 0), sz)) out_.x -= 1.0;\n"
            + "  if (!inside(p + ivec2(0, 1), sz)) out_.y += 1.0;\n"
            + "  if (!inside(p - ivec2(0, 1), sz)) out_.y -= 1.0;\n"
            + "  bool edge = !inside(p + ivec2(1, 0), sz) || !inside(p - ivec2(1, 0), sz)\n"
            + "      || !inside(p + ivec2(0, 1), sz) || !inside(p - ivec2(0, 1), sz);\n"
            + "  if (edge) o = vec4(vec2(p) + (dot(out_, out_) > 0.0 ? 0.5 * normalize(out_) : vec2(0.0)), 0.0, 1.0);\n"
            + "}\n";

    /** One jump: keep the nearest of the seeds held by this pixel and its 8 neighbours uStep away */
    static final String JUMP_FS = "#version 330 core\n"
            + "uniform sampler2D uSeed; uniform int uStep; out vec4 o;\n"
            + "void main() {\n"
            + "  ivec2 p = ivec2(gl_FragCoord.xy), sz = textureSize(uSeed, 0);\n"
            + "  vec2 fp = vec2(p);\n"
            + "  vec4 best = texelFetch(uSeed, p, 0);\n"
            + "  float bd = best.a > 0.0 ? distance(best.xy, fp) : 1e9;\n"
            + "  for (int dy = -1; dy <= 1; dy++) {\n"
            + "    for (int dx = -1; dx <= 1; dx++) {\n"
            + "      ivec2 q = p + ivec2(dx, dy) * uStep;\n"
            + "      if ((dx == 0 && dy == 0) || q.x < 0 || q.y < 0 || q.x >= sz.x || q.y >= sz.y) continue;\n"
            + "      vec4 sd = texelFetch(uSeed, q, 0);\n"
            + "      if (sd.a > 0.0) {\n"
            + "        float d = distance(sd.xy, fp);\n"
            + "        if (d < bd) { bd = d; best = sd; }\n"
            + "      }\n"
            + "    }\n"
            + "  }\n"
            + "  o = best;\n"
            + "}\n";

    /**
     * The height, in pixels (R), the rim's width (G, for Glass's bend), how much is Glass (B) and how
     * much Metal or Oil slick (A), all 0 outside the mask (blurred after, B and A are smooth edges). The rim is uScale * (2 + 30 * depth) px wide, a quarter round, flat on top past it. Where
     * the stroke is narrower than two rims, the rim is the stroke's half-width there, found by
     * walking inwards until the nearest edge is the far one: a thin stroke is a round tube, with no
     * ridge down its middle.
     */
    static final String HEIGHT_FS = "#version 330 core\n"
            + "uniform sampler2D uMask, uSeed; uniform float uScale; out vec4 o;\n"
            + "float distAt(vec2 q) {\n"
            + "  ivec2 qi = ivec2(floor(q + 0.5)), sz = textureSize(uSeed, 0);\n"
            + "  if (qi.x < 0 || qi.y < 0 || qi.x >= sz.x || qi.y >= sz.y) return 0.0;\n"
            + "  vec4 sd = texelFetch(uSeed, qi, 0);\n"
            + "  return sd.a > 0.0 ? distance(sd.xy, vec2(qi)) : 1e4;\n"
            + "}\n"
            + "void main() {\n"
            + "  ivec2 p = ivec2(gl_FragCoord.xy);\n"
            + "  vec4 m = texelFetch(uMask, p, 0);\n"
            + "  if (!(m.r > 0.0 || m.g > 0.0)) { o = vec4(0.0); return; }\n"
            + "  float rim = (2.0 + 30.0 * clamp(m.b, 0.0, 1.0)) * uScale;\n"
            + "  vec4 sd = texelFetch(uSeed, p, 0);\n"
            + "  vec2 fp = vec2(p);\n"
            + "  float d = sd.a > 0.0 ? distance(sd.xy, fp) : rim;\n"
            + "  if (sd.a > 0.0 && d > 0.01 && d < rim) {\n"
            + "    vec2 g = (fp - sd.xy) / d;\n"   // inwards, away from the nearest edge
            + "    float lo = 0.0, hi = -1.0;\n"
            + "    for (float s = 1.0; s <= 2.0 * rim; s *= 2.0) {\n"
            + "      if (distAt(fp + g * s) < d + s - 0.75) { hi = s; break; }\n"
            + "      lo = s;\n"
            + "    }\n"
            + "    if (hi > 0.0) {\n"
            + "      for (int i = 0; i < 4; i++) {\n"
            + "        float mid = 0.5 * (lo + hi);\n"
            + "        if (distAt(fp + g * mid) < d + mid - 0.75) hi = mid; else lo = mid;\n"
            + "      }\n"
            + "      rim = min(rim, max(d + 0.5 * (lo + hi), 0.75));\n"   // the middle is the crest
            + "    }\n"
            + "  }\n"
            + "  float t = 1.0 - min(d / rim, 1.0);\n"
            + "  o = vec4(rim * sqrt(max(0.0, 1.0 - t * t)), rim, m.g > 0.0 ? 1.0 : 0.0, m.r > 0.0 ? 1.0 : 0.0);\n"
            + "}\n";

    /** The first jump: the power of two at or above the widest rim in the frame (at least 1) */
    static int firstStep(float maxRimPx) {
        int s = 1;
        while (s < maxRimPx && s < 4096) {
            s <<= 1;
        }
        return s;
    }

    /**
     * Putting it together over the picture (premultiplied): mask R Metal (1) or Oil slick (2), G
     * Glass, B depth, A Travel; height is the bevel in pixels (R), its rim's width (G) and the Glass
     * (B) and Metal or Oil (A) cover, lightly blurred: the weights, smooth at the edges (the mask
     * itself isn't antialiased); glass is the glass strokes' own colour. Metal relights the picture inside its strokes,
     * Glass bends the picture under it, Travel brightens where the pulse is.
     */
    static final String COMPOSE_FS = "#version 330 core\n"
            + "in vec2 uv; out vec4 o;\n"
            + "uniform sampler2D uSrc, uMask, uHeight, uGlass;\n"
            + "uniform vec2 uSize, uLight; uniform float uShine, uBend, uRipple, uTime, uFilm, uSwirl, uSwirlTime;\n"
            + "float hash(vec2 q) { return fract(sin(dot(q, vec2(127.1, 311.7))) * 43758.5453); }\n"
            + "float vnoise(vec2 q) {\n"
            + "  vec2 i = floor(q), f = fract(q); f = f * f * (3.0 - 2.0 * f);\n"
            + "  return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);\n"
            + "}\n"
            + "void main() {\n"
            + "  vec4 src = texture(uSrc, uv);\n"
            + "  vec4 m = texture(uMask, uv), hv = texture(uHeight, uv);\n"
            + "  vec2 px = 1.0 / uSize;\n"
            + "  float h = hv.g > 0.001 ? clamp(hv.r / hv.g, 0.0, 1.0) : 0.0;\n"
            + "  float hx = 0.5 * (texture(uHeight, uv + vec2(px.x, 0.0)).r - texture(uHeight, uv - vec2(px.x, 0.0)).r);\n"
            + "  float hy = 0.5 * (texture(uHeight, uv + vec2(0.0, px.y)).r - texture(uHeight, uv - vec2(0.0, px.y)).r);\n"
            + "  vec3 n = normalize(vec3(-hx, -hy, 1.0));\n"
            + "  vec3 L = normalize(vec3(uLight, 0.8));\n"
            + "  vec3 H = normalize(L + vec3(0.0, 0.0, 1.0));\n"
            + "  float diff = max(dot(n, L), 0.0);\n"
            + "  float spec = pow(max(dot(n, H), 0.0), 8.0 + 120.0 * uShine) * (0.3 + 1.2 * uShine);\n"
            + "  vec4 c = src;\n"
            + "  vec3 col = src.a > 0.001 ? src.rgb / src.a : vec3(0.0);\n"
            // just outside a stroke the mask is empty: its kind comes from the neighbours
            + "  float kind = m.r;\n"
            + "  for (int j = 0; j < 4; j++) {\n"
            + "    vec2 dd = vec2(j == 0 ? 1.0 : j == 1 ? -1.0 : 0.0, j == 2 ? 1.0 : j == 3 ? -1.0 : 0.0) * px;\n"
            + "    kind = max(kind, texture(uMask, uv + dd).r);\n"
            + "  }\n"
            + "  float cover = smoothstep(0.1, 0.6, hv.a);\n"
            + "  float wm = (kind > 0.5 && kind < 1.5 ? cover : 0.0) * step(0.001, src.a);\n"
            + "  if (wm > 0.0) {\n"
            + "    vec3 metal = col * (0.35 + 0.65 * diff) + vec3(spec);\n"
            + "    c.rgb = mix(c.rgb, min(metal, vec3(1.0)) * src.a, wm);\n"
            + "  }\n"
            // Oil slick (after Bailey and Cunningham, Graphics Shaders, "Oil Slicks"): the film's
            // thickness in nm is the bevel's height plus a drifting swirl; light reflected off its top
            // and its bottom interferes, strong where 2 n T is an odd half of the wavelength
            + "  float wo = (kind > 1.5 ? cover : 0.0) * step(0.001, src.a);\n"
            + "  if (wo > 0.0) {\n"
            + "    vec2 q = uv * uSize / 90.0;\n"
            + "    float sw = vnoise(q + vec2(0.3, -0.2) * uSwirlTime) + 0.5 * vnoise(q * 2.1 + vec2(-0.25, 0.35) * uSwirlTime) - 0.75;\n"
            + "    float x = 1.0 - sqrt(max(0.0, 1.0 - h * h));\n"   // how far across the rim: 0 at the edge, 1 on top
            + "    float T = 150.0 + 500.0 * uFilm + 300.0 * x + (200.0 + 200.0 * uSwirl) * sw;\n"
            + "    vec3 film = 0.5 - 0.5 * cos(4.0 * 3.14159265 * 1.33 * T / vec3(650.0, 532.0, 460.0));\n"
            + "    vec3 oil = col * (0.25 + 0.45 * diff) + film * (0.3 + 0.5 * diff) * 0.75 + vec3(spec);\n"
            + "    c.rgb = mix(c.rgb, min(oil, vec3(1.0)) * src.a, wo);\n"
            + "  }\n"
            + "  float wg = smoothstep(0.1, 0.6, hv.b);\n"
            + "  if (wg > 0.0) {\n"
            + "    vec2 off = n.xy * uBend * h + n.xy * uRipple * 8.0 * sin(20.0 * h + 6.0 * uTime);\n"
            + "    vec4 refr = texture(uSrc, uv - off * px);\n"
            + "    vec4 tint = texture(uGlass, uv);\n"
            + "    vec4 g = refr * (1.0 - tint.a * 0.3) + tint * 0.3;\n"
            + "    vec3 tc = tint.a > 0.001 ? tint.rgb / tint.a : vec3(1.0);\n"
            + "    float rim = smoothstep(0.25, 0.95, length(n.xy));\n"   // glass catches light at its edges
            + "    vec3 add = vec3(spec * 0.8) + (tc * 0.6 + 0.4) * rim * 0.35;\n"
            + "    g.rgb += add;\n"
            + "    g.a = max(g.a, max(max(add.r, max(add.g, add.b)), tint.a * 0.3));\n"
            + "    c = mix(c, g, wg);\n"
            + "  }\n"
            + "  float tr = m.a;\n"
            + "  if (tr > 0.0 && c.a > 0.001) {\n"
            + "    c.rgb += (col + 0.3) * tr * 1.5 * c.a;\n"
            + "  }\n"
            + "  c.a = clamp(c.a, 0.0, 1.0);\n"
            + "  o = vec4(min(c.rgb, vec3(c.a)), c.a);\n"
            + "}\n";

    //////////////////////////////////////////////////////////////
    // TIMINGS AND THE CLOCK
    //////////////////////////////////////////////////////////////

    private static final float[] ms = new float[3];
    private static volatile long ranAt;
    private static volatile int lastCount;

    /** The card's times for the last shaded frame: the shared passes (Metal's), Glass's extra pass, Travel's */
    static synchronized void record(float shared, float glass, float travel, int count) {
        float[] now = {shared, glass, travel};
        for (int i = 0; i < 3; i++) {
            ms[i] = ranAt == 0 ? now[i] : ms[i] * 0.9f + now[i] * 0.1f;
        }
        ranAt = System.currentTimeMillis();
        lastCount = count;
    }

    /** A frame was shaded (timed or not) */
    static void ran(int count) {
        lastCount = count;
        if (ranAt == 0) {
            ranAt = 1;
        }
        lastShadedFrame = System.currentTimeMillis();
    }

    private static volatile long lastShadedFrame;

    /** Did the card shade strokes in the last two seconds */
    static boolean ranLastFrame() {
        return System.currentTimeMillis() - lastShadedFrame < 2000;
    }

    /** Metal (the shared passes), Glass, Travel: ms a frame on the card */
    static synchronized float[] msLastFrame() {
        return ms.clone();
    }

    static int lastCount() {
        return lastCount;
    }

    private static AlcClockTimer timer;
    private static int scanIn;
    private static boolean anyShaded;

    /**
     * Keep the card's picture on screen while a shaded stroke is on the canvas: the light and the
     * pulse move with the music, and the processor (which draws the canvas at rest) can't shade.
     */
    static synchronized void startClock() {
        if (timer != null || AlcPreviewSandbox.current != null) {
            return;   // (never from a brush preview: its timers stop with the preview)
        }
        timer = new AlcClockTimer(16, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                AlcCanvas c = Alchemy.canvas;
                if (c == null || !AlcGpu.isActive()) {
                    return;
                }
                if (--scanIn <= 0) {
                    scanIn = 20;
                    anyShaded = shaded(c.shapes);
                }
                if (anyShaded) {
                    c.requestRedraw();
                }
            }
        });
        timer.start();
    }

    /** Is any stroke in the list shaded */
    static boolean shaded(List<AlcShape> shapes) {
        try {
            for (int i = shapes.size() - 1; i >= 0; i--) {
                if (shapes.get(i).isShaded()) {
                    return true;
                }
            }
        } catch (RuntimeException e) {
            return true;   // the list changed under us: look again next time
        }
        return false;
    }
}
