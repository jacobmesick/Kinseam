package org.alchemy.core;

import java.awt.Color;
import java.awt.geom.GeneralPath;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * The graphics card's shape builder (AlcGpu.Engine.build) needs no OpenGL, so it is checked here
 * directly. Run headless: java -cp <classes>:dist/Kinseam.jar org.alchemy.core.GpuGeoCheck
 */
public class GpuGeoCheck implements AlcConstants {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static GeneralPath line(int points) {
        GeneralPath p = new GeneralPath();
        p.moveTo(0, 0);
        for (int i = 1; i < points; i++) {
            p.lineTo(i * 3, (i % 7) * 5);
        }
        return p;
    }

    public static void main(String[] args) throws Exception {
        Class<?> engine = Class.forName("org.alchemy.core.AlcGpu$Engine");
        Class<?> geo = Class.forName("org.alchemy.core.AlcGpu$Engine$Geo");
        Method build = engine.getDeclaredMethod("build", AlcShape.class, geo);
        build.setAccessible(true);
        Constructor<?> mk = geo.getDeclaredConstructor();
        mk.setAccessible(true);
        Field fPath = geo.getDeclaredField("path"), fStyle = geo.getDeclaredField("style"),
                fWidth = geo.getDeclaredField("lineWidth"), fData = geo.getDeclaredField("data"),
                fCount = geo.getDeclaredField("count");
        for (Field f : new Field[]{fPath, fStyle, fWidth, fData, fCount}) {
            f.setAccessible(true);
        }
        for (int style : new int[]{STYLE_STROKE, STYLE_FILL}) {
            String kind = style == STYLE_STROKE ? "line" : "fill";
            Object g = mk.newInstance();
            AlcShape s = new AlcShape(line(3000), Color.RED, 255, style, 4f);
            fStyle.setInt(g, style);
            fWidth.setFloat(g, 4f);
            // a big outline, then an empty one (a stroke reset for a moment), then a normal one again
            String err = null;
            try {
                fPath.set(g, line(3000));
                build.invoke(null, s, g);
                fPath.set(g, new GeneralPath());
                build.invoke(null, s, g);
                fPath.set(g, line(40));
                build.invoke(null, s, g);
            } catch (java.lang.reflect.InvocationTargetException e) {
                err = String.valueOf(e.getCause());
            }
            need(err == null, kind + ": big, then empty, then normal again builds (" + err + ")");
            need(err != null || fCount.getInt(g) > 0, kind + ": and draws something");
        }
        System.out.println(fails == 0 ? "GPU GEO OK" : "GPU GEO FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
