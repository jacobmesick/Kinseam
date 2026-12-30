/*
 * Kinseam test: Storm Clouds shares a cloud's billows between the cores in runs.
 * The outlines must be the same as when one core works them all out in one go.
 */
package org.alchemy.create;

import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class StormCloudsCheck {

    static Object get(Object o, String name) throws Exception {
        Field f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    static void set(Object o, String name, Object v) throws Exception {
        Field f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(o, v);
    }

    static Method method(String name, Class<?>... types) throws Exception {
        Method m = StormClouds.class.getDeclaredMethod(name, types);
        m.setAccessible(true);
        return m;
    }

    static boolean same(GeneralPath a, GeneralPath b) {
        PathIterator i = a.getPathIterator(null), j = b.getPathIterator(null);
        float[] x = new float[6], y = new float[6];
        for (; !i.isDone() && !j.isDone(); i.next(), j.next()) {
            int s = i.currentSegment(x);
            if (s != j.currentSegment(y) || s != PathIterator.SEG_CLOSE && (x[0] != y[0] || x[1] != y[1])) {
                return false;
            }
        }
        return i.isDone() && j.isDone();
    }

    public static void main(String[] args) throws Exception {
        int bad = 0;
        StormClouds storm = new StormClouds();
        Class<?> cloudType = Class.forName("org.alchemy.create.StormClouds$Cloud"), runType = Class.forName("org.alchemy.create.StormClouds$Run");
        Constructor<?> newCloud = cloudType.getDeclaredConstructor(), newRun = runType.getDeclaredConstructor(int.class, int.class, int.class);
        newCloud.setAccessible(true);
        newRun.setAccessible(true);
        // an edge's kept noise is the noise itself, as time slides on and when its number of corners changes
        Class<?> edgeType = Class.forName("org.alchemy.create.StormClouds$Edge");
        Constructor<?> newEdge = edgeType.getDeclaredConstructor();
        newEdge.setAccessible(true);
        Method at = edgeType.getDeclaredMethod("at", int.class, float.class, float.class);
        at.setAccessible(true);
        Object edge = newEdge.newInstance();
        float most = 0;
        for (int i = 0; i < 4000; i++) {
            int sides = i % 700 < 300 ? 10 : i % 700 < 500 ? 16 : 22;
            float z = i * 0.004f, seed = 37.25f;
            float[] got = (float[]) at.invoke(edge, sides, seed, z);
            for (int k = 0; k < sides; k++) {
                float ca = (float) Math.cos(k * Math.PI * 2 / sides), sa = (float) Math.sin(k * Math.PI * 2 / sides);
                float want = StormClouds.noise(ca * 1.7f + seed, sa * 1.7f + seed * 0.37f, 0.5f + z) + 0.5f * StormClouds.noise(ca * 4f + seed, sa * 4f, 2.5f + z * 1.6f);
                most = Math.max(most, Math.abs(got[k] - want));
            }
        }
        System.out.println((most < 1e-4f ? "ok   " : "FAIL ") + "kept edges are the noise itself (at most " + most + " off)");
        bad += most < 1e-4f ? 0 : 1;
        for (int puffs : new int[]{1, 12, 80}) {
            Object cloud = newCloud.newInstance();
            for (int i = 0; i < puffs; i++) {
                method("addPuff", cloudType, float.class, float.class).invoke(storm, cloud, 100f + i * 20, 300f);
            }
            set(cloud, "time", 2.5f);
            set(cloud, "flashT", 0.05f);   // lightning on, so its layers are checked too
            set(cloud, "flashStrength", 1f);
            set(cloud, "flashPuff", 0);
            int n = ((List<?>) get(cloud, "billows")).size();
            Object shared = ((Object[]) method("compute", List.class).invoke(storm, Collections.singletonList(cloud)))[0];
            Object whole = newRun.newInstance(0, 0, n);
            Field rooms = runType.getDeclaredField("p");
            rooms.setAccessible(true);
            rooms.set(whole, java.lang.reflect.Array.newInstance(rooms.getType().getComponentType(), ((GeneralPath[]) get(shared, "p")).length));
            method("billows", cloudType, runType).invoke(storm, cloud, whole);
            List<Object> one = new ArrayList<Object>();
            one.add(whole);
            GeneralPath[] p = (GeneralPath[]) get(shared, "p");
            int drawn = 0;
            for (int k = 0; k < p.length - 1; k++) {
                GeneralPath q = (GeneralPath) method("join", List.class, int.class, int.class, int.class).invoke(null, one, 0, 1, k);
                if (!same(p[k], q)) {
                    System.out.println("FAIL " + puffs + " puffs: layer " + k + " differs");
                    bad++;
                }
                drawn += q.getCurrentPoint() == null ? 0 : 1;
            }
            if (!get(shared, "top").equals(get(whole, "top")) || !get(shared, "bottom").equals(get(whole, "bottom")) || drawn < 5) {
                System.out.println("FAIL " + puffs + " puffs: height, or too little drawn (" + drawn + " layers)");
                bad++;
            }
            System.out.println(puffs + " puffs, " + n + " billows, " + drawn + " layers drawn");
        }
        System.out.println(bad == 0 ? "StormCloudsCheck passed" : "StormCloudsCheck FAILED " + bad);
        System.exit(bad == 0 ? 0 : 1);
    }
}
