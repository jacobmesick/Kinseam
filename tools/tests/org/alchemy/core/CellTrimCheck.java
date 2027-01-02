package org.alchemy.core;

import java.awt.geom.Area;
import java.util.List;

/** Panes at a line's edge are trimmed to the part of it nearby: the same panes as trimmed to all of it, and a long line stays quick */
public final class CellTrimCheck {

    /** a long winding line, a point every 4 px; some cross themselves */
    static float[][] line(int n, int s) {
        float[][] l = new float[2][n];
        double x = 200, y = 300, a = s;
        for (int i = 0; i < n; i++) {
            a += Math.sin(i * (0.013 + s % 5 * 0.004) + s) * 0.06;
            x += Math.cos(a) * 4;
            y += Math.sin(a) * 4;
            l[0][i] = (float) x;
            l[1][i] = (float) y;
        }
        return l;
    }

    static AlcCells.Params params(int s) {
        AlcCells.Params p = new AlcCells.Params();
        p.size = 24 + s % 4 * 7;
        p.gap = 5;
        p.seed = s;
        return p;
    }

    /** how far the corners of one go from the outline of the other, at most */
    static double away(float[] p, float[] q) {
        double most = 0;
        for (int i = 0; i < p.length; i += 2) {
            double d = Double.MAX_VALUE;
            for (int j = 0, k = q.length; j < k; j += 2) {
                d = Math.min(d, java.awt.geom.Line2D.ptSegDist(q[j], q[j + 1], q[(j + 2) % k], q[(j + 3) % k], p[i], p[i + 1]));
            }
            most = Math.max(most, d);
        }
        return most;
    }

    /** back and forth across the canvas, a point every 4 px */
    static float[][] rows(int n) {
        float[][] l = new float[2][n];
        for (int i = 0; i < n; i++) {
            double d = i * 4, row = Math.floor(d / 1500), t = d % 1500 / 1500;
            l[0][i] = (float) (200 + (row % 2 == 0 ? t : 1 - t) * 1500);
            l[1][i] = (float) (120 + row * 130 + 25 * Math.sin(d * 0.01) + Math.max(0, t - 0.93) / 0.07 * 130);
        }
        return l;
    }

    public static void main(String[] args) {
        int panes = 0, same = 0, off = 0, cuts = 0;
        double worst = 0;
        for (int s = 0; s < 24; s++) {
            int n = 100 + s % 6 * 120;
            float[][] l = line(n, s);
            float w = 60 + s % 4 * 40;
            AlcCells.nearby = false;
            List<AlcCells.Cell> a = AlcCells.plan(AlcCells.band(l[0], l[1], n, w), l[0], l[1], n, params(s));
            AlcCells.nearby = true;
            List<AlcCells.Cell> b = AlcCells.plan(AlcCells.band(l[0], l[1], n, w), l[0], l[1], n, params(s));
            cuts++;
            if (a.size() != b.size()) {
                System.out.println("line " + s + ": " + a.size() + " panes, now " + b.size());
                off++;
                continue;
            }
            for (int i = 0; i < a.size(); i++) {
                AlcCells.Cell c = a.get(i), d = b.get(i);
                panes++;
                if (java.util.Arrays.equals(c.poly, d.poly) && c.cx == d.cx && c.cy == d.cy && c.shade == d.shade && c.weight == d.weight) {
                    same++;
                } else {
                    // a round corner may come in other short straight pieces: never half a pixel from the curve, so at most one apart
                    double e = Math.max(away(c.poly, d.poly), away(d.poly, c.poly));
                    worst = Math.max(worst, e);
                    off += e > 1 || c.shade != d.shade ? 1 : 0;
                }
            }
        }
        System.out.println(cuts + " lines, " + panes + " panes: " + same + " the same to the last bit, " + off + " look different, furthest off " + worst);
        double[][] ms = new double[2][2];
        for (int pass = 0; pass < 2; pass++) {
            for (int size = 0; size < 2; size++) {
                int n = size == 0 ? 500 : 2000;
                float[][] l = rows(n);
                for (int way = 0; way < 2; way++) {
                    AlcCells.nearby = way == 1;
                    Area r = AlcCells.band(l[0], l[1], n, 90);
                    long t = System.nanoTime();
                    AlcCells.plan(r, l[0], l[1], n, params(2));
                    ms[size][way] = (System.nanoTime() - t) / 1e6;
                }
            }
        }
        System.out.printf("a line of 2000 px: %.1f ms before, %.1f now; of 8000 px: %.1f before, %.1f now%n", ms[0][0], ms[0][1], ms[1][0], ms[1][1]);
        boolean quick = ms[1][1] * 3 < ms[1][0];
        System.exit(off == 0 && panes > 3000 && quick ? 0 : 1);
    }
}
