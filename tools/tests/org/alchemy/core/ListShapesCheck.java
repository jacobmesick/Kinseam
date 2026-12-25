// needs module: brushLab
package org.alchemy.core;

import java.awt.Color;
import java.awt.event.MouseEvent;
import java.awt.geom.PathIterator;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Every built-in list brush draws exactly what it drew before node brushes came: each is drawn with a
 * set clock, seed and silence, as the pen lifts and after three seconds, and its shapes are compared
 * with list-shapes-v1.txt. -Dwrite=true writes that file (only when a change to them is meant).
 */
public class ListShapesCheck {

    static final File KEPT = new File("tools/tests/org/alchemy/core/list-shapes-v1.txt");
    static int fails;

    static void need(boolean ok, String what) {
        if (!ok || !what.contains(" draws as it did")) {
            System.out.println((ok ? "ok   " : "FAIL ") + what);
        }
        if (!ok) {
            fails++;
        }
    }

    /** A fingerprint of every shape on a canvas, in order */
    static String print(AlcCanvas c) throws Exception {
        List<AlcShape> all = new ArrayList<AlcShape>(c.shapes);
        all.addAll(c.createShapes);
        all.addAll(c.affectShapes);
        MessageDigest d = MessageDigest.getInstance("SHA-1");
        StringBuilder b = new StringBuilder();
        for (AlcShape s : all) {
            b.append(s.getColor().getRGB()).append(' ').append(s.getAlpha()).append(' ').append(s.getStyle()).append(' ')
                    .append(Math.round(s.getLineWidth() * 10)).append('\n');
            float[] q = new float[6];
            for (PathIterator it = s.getPath().getPathIterator(null); !it.isDone(); it.next()) {
                int t = it.currentSegment(q), k = t == PathIterator.SEG_CLOSE ? 0 : t == PathIterator.SEG_CUBICTO ? 6 : t == PathIterator.SEG_QUADTO ? 4 : 2;
                b.append(t);
                for (int i = 0; i < k; i++) {
                    b.append(' ').append(Math.round(q[i] * 10));
                }
                b.append('\n');
            }
            d.update(b.toString().getBytes(StandardCharsets.US_ASCII));
            b.setLength(0);
        }
        StringBuilder hex = new StringBuilder();
        for (byte v : d.digest()) {
            hex.append(String.format("%02x", v & 255));
        }
        return all.size() + ":" + hex;
    }

    /** What a brush draws along the sample stroke: as the pen lifts, then after 30 frames of 100 ms */
    static String draw(AlcModule lab, AlcRecipe r) throws Exception {
        java.lang.reflect.Method animate = lab.getClass().getDeclaredMethod("animate");
        animate.setAccessible(true);
        long now = 1000000;
        AlcTime.setVirtual(now);
        AlcPreviewSandbox box = AlcPreviewSandbox.create(lab, 640, 400);
        try {
            box.canvas.setColor(new Color(0x30, 0x90, 0xC0));
            box.canvas.setSecondColor(new Color(0xF0, 0xA0, 0x40));
            box.canvas.setAlpha(255);
            AlcRecipes.sandboxRecipe = r;
            for (int k = 0; k <= 90; k++) {
                float t = k / 90f;
                AlcTime.setVirtual(now += 16);
                box.pen(k == 0 ? MouseEvent.MOUSE_PRESSED : MouseEvent.MOUSE_DRAGGED, 640 * (0.15f + 0.7f * t),
                        400 * (0.5f - 0.3f * (float) Math.sin(t * Math.PI * 2)), 0.3f + 0.7f * t);
            }
            box.pen(MouseEvent.MOUSE_RELEASED, 640 * 0.85f, 200, 1);
            String lifted = print(box.canvas);
            for (int k = 0; k < 30; k++) {
                AlcTime.setVirtual(now += 100);
                unpaced(box.module);
                box.enter();
                try {
                    animate.invoke(box.module);
                } finally {
                    box.exit();
                }
            }
            return lifted + " " + print(box.canvas);
        } finally {
            AlcRecipes.sandboxRecipe = null;
            box.dispose();
            AlcTime.setVirtual(-1);
        }
    }

    /** Forget how long each stroke's layout took: a heavy stroke moves less often on a busy computer, not here */
    static void unpaced(AlcModule m) throws Exception {
        java.lang.reflect.Field live = m.getClass().getDeclaredField("live");
        live.setAccessible(true);
        for (Object stroke : (List<?>) live.get(m)) {
            java.lang.reflect.Field ns = stroke.getClass().getDeclaredField("layoutNs");
            ns.setAccessible(true);
            ns.setLong(stroke, 0);
        }
    }

    /** The Brush Lab module, running without a window (its class is compiled beside the check) */
    static AlcModule lab() throws Exception {
        System.setProperty("kinseam.noFrameClock", "true");
        System.setProperty("java.util.prefs.userRoot", Files.createTempDirectory("prefs").toString());
        if (System.getProperty("kinseam.brushesDir") == null) {
            System.setProperty("kinseam.brushesDir", Files.createTempDirectory("brushes").toString());
        }
        if (Alchemy.bundle == null) {
            Alchemy.bundle = java.util.ResourceBundle.getBundle("org/alchemy/core/AlcResourceBundle", java.util.Locale.ENGLISH);
        }
        if (Alchemy.preferences == null) {
            Alchemy.preferences = new AlcPreferences();
        }
        return (AlcModule) Class.forName("org.alchemy.create.BrushLab").newInstance();
    }

    public static void main(String[] args) throws Exception {
        final AlcModule lab = lab();
        final Map<String, String> now = new TreeMap<String, String>();
        javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                try {
                    AlcRecipes.sandboxSeed = 42L;
                    for (String n : AlcRecipes.exampleNames()) {
                        if (AlcRecipes.get(n).graph == null) {
                            now.put(n, draw(lab, AlcRecipes.get(n)));
                        }
                    }
                } catch (Exception ex) {
                    throw new RuntimeException(ex);
                } finally {
                    AlcRecipes.sandboxSeed = null;
                }
            }
        });
        if (Boolean.getBoolean("write")) {
            StringBuilder b = new StringBuilder();
            for (Map.Entry<String, String> e : now.entrySet()) {
                b.append(e.getKey()).append(" = ").append(e.getValue()).append('\n');
            }
            Files.write(KEPT.toPath(), b.toString().getBytes(StandardCharsets.US_ASCII));
            System.out.println("wrote " + KEPT);
            System.exit(0);
        }
        Map<String, String> kept = new TreeMap<String, String>();
        for (String l : Files.readAllLines(KEPT.toPath(), StandardCharsets.US_ASCII)) {
            int i = l.indexOf(" = ");
            kept.put(l.substring(0, i), l.substring(i + 3));
        }
        int drew = 0;
        for (Map.Entry<String, String> e : now.entrySet()) {
            need(e.getValue().equals(kept.get(e.getKey())), e.getKey() + " draws as it did: " + e.getValue() + " (was " + kept.get(e.getKey()) + ")");
            drew += e.getValue().startsWith("0:") ? 0 : 1;
        }
        need(kept.size() == now.size(), "every built-in list brush has a baseline (" + kept.size() + ")");
        need(drew > now.size() * 0.9, drew + " of them drew something by the time the pen lifted");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
