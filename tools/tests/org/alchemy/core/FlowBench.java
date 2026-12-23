package org.alchemy.core;

/** Kinseam: how long moving strokes through the canvas fluid takes on 1, 2, 4... cores. java ... FlowBench <strokes> [max cores] */
public class FlowBench {
    public static void main(String[] a) {
        int n = Integer.parseInt(a[0]);
        AlcFluid w = FlowSpeedCheck.water();
        AlcFlow.Params[] p = new AlcFlow.Params[n];
        AlcFlow.State[] s = FlowSpeedCheck.strokes(n, p, w);
        double[] to = new double[n];
        int yours = AlcParallel.getCores();   // put back afterwards: Cores is a saved setting
        int most = a.length > 1 ? Integer.parseInt(a[1]) : AlcParallel.maxCores();
        java.util.List<Integer> list = new java.util.ArrayList<Integer>();
        for (int round = 0; round < 2; round++) {
            for (int c = 1; c <= most; c *= 2) {
                list.add(c);
            }
        }
        for (int cores : list) {
            AlcParallel.setCores(cores);
            long best = Long.MAX_VALUE;
            for (int step = 0; step < 120; step++) {
                for (int k = 0; k < n; k++) to[k] = s[k].ms + AlcFluid.STEP_MS;
                long t0 = System.nanoTime();
                AlcFlow.advanceAll(s, p, to, 4);
                best = Math.min(best, System.nanoTime() - t0);
            }
            System.out.printf("%d strokes, cores %d: best %.2f ms a water step%n", n, cores, best / 1e6);
        }
        AlcParallel.setCores(yours);
        System.exit(0);
    }
}
