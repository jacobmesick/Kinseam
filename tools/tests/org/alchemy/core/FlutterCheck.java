package org.alchemy.core;

/**
 * Wings that beat faster as the music gets more intense: a made-up track through the real audio engine, into the
 * Moth. The speed follows the passage, and the wings never jump when it changes.
 */
public class FlutterCheck {

    static int fails;

    static void ok(boolean good, String what) {
        System.out.println((good ? "ok   " : "FAIL ") + what);
        fails += good ? 0 : 1;
    }

    /** mean intensity and beats a minute of the wings, for each bar */
    static float[][] track(int[][] plan, double gain, int bars, double fps, float[] worst) {
        DropCheck.plan = plan;
        DropCheck.gainAll = gain;
        AlcAudio a = AlcAudio.get();
        final AlcIntensity in = new AlcIntensity();
        AlcPuppet p = AlcPuppetMaker.sample("Moth", 1024, 640);
        AlcPuppet.Node wing = p.named("Left upper wing"), other = p.named("Right upper wing"), j = p.joint(wing);
        AlcPuppetRig r = new AlcPuppetRig();
        for (AlcPuppet.Node n : p.parts()) {
            n.set("turn", 0);
            n.set("up", 0);
        }
        p.joint(wing).set("reach", 0);
        AlcPuppetRig.Source src = new AlcPuppetRig.Source() {

            public float signal(String name) {
                return name.equals(AlcPuppetRig.INTENSITY) ? in.now() : 0;
            }
        };
        float[] b = new float[512];
        float[][] out = new float[bars][3];
        long no = 0;
        double was = 0, wasBeat = 0, frame = 0;
        for (double t; (t = no / DropCheck.R) < bars * DropCheck.BAR;) {
            for (int i = 0; i < 512; i++) {
                b[i] = DropCheck.sample((no + i) / DropCheck.R);
            }
            a.process(b, 512, 1000000 + Math.round(t * 1000));
            no += 512;
            while (frame < t) {
                frame += 1 / fps;
                in.step((float) (1 / fps), a.getLevel(), a.getKickCount(), a.getSnareCount(), a.getHatCount());
                r.step(p, src, frame, (float) (1 / fps));
                AlcPuppetRig.State s = r.state(wing.id), o = r.state(other.id);
                double turn = Math.toDegrees(s.r), beat = r.state(j.id).beat;
                float[] q = out[(int) (t / DropCheck.BAR)];
                q[0] += in.now();
                q[1] += (beat - wasBeat + 1) % 1;
                q[2]++;
                worst[0] = Math.max(worst[0], (float) (Math.abs(turn - was) * fps));
                worst[1] = Math.max(worst[1], (float) Math.abs(Math.toDegrees(s.r + o.r)));
                was = turn;
                wasBeat = beat;
            }
        }
        for (float[] q : out) {
            q[0] /= q[2];
            q[1] *= 60 * fps / q[2];
        }
        return out;
    }

    static float mean(float[][] o, int k, int from, int to) {
        float s = 0;
        for (int i = from; i < to; i++) {
            s += o[i][k];
        }
        return s / (to - from);
    }

    public static void main(String[] x) {
        // full, breakdown, riser with a snare roll, drop
        int[][] plan = {{0, 0}, {8, 1}, {16, 2}, {20, 0}};
        for (double gain : new double[]{1, 0.2}) {
            float[] worst = new float[2];
            float[][] o = track(plan, gain, 26, 60, worst);
            StringBuilder l = new StringBuilder();
            for (float[] q : o) {
                l.append(String.format("%.2f/%.0f ", q[0], q[1]));
            }
            System.out.println("intensity/beats a minute, bar by bar: " + l);
            float full = mean(o, 1, 4, 8), calm = mean(o, 1, 11, 16), rise = mean(o, 1, 18, 20), drop = mean(o, 1, 21, 25);
            ok(full > 2 * calm, "faster in the full part (" + Math.round(full) + " a minute) than in the breakdown (" + Math.round(calm) + ")");
            ok(rise > 1.3f * calm, "the build speeds them up (" + Math.round(rise) + ")");
            ok(drop > 2 * calm, "and the drop (" + Math.round(drop) + ")");
            ok(calm > 20, "they never stop in the quiet part");
            // 12 degrees to and fro at 420 a minute is 528 degrees a second at most: a jump would be far more
            ok(worst[0] < 560, "no jump when the speed changes (" + Math.round(worst[0]) + " degrees a second)");
            ok(worst[1] < 0.5f, "left and right beat against each other (" + worst[1] + ")");
        }
        float[] w = new float[2];
        float a = mean(track(plan, 1, 8, 60, w), 1, 4, 8), b = mean(track(plan, 1, 8, 25, w), 1, 4, 8);
        ok(Math.abs(a - b) < 0.1f * a, "the same speed at 25 frames a second (" + Math.round(a) + ", " + Math.round(b) + ")");
        System.exit(fails == 0 ? 0 : 1);
    }
}
