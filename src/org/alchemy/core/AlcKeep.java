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
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Kinseam: save and restore a brush's animation state (its clouds, strands, blots...) with the
 * canvas, so strokes brought back from a saved canvas keep moving.
 *
 * Works on any brush without changes to it: the brush's named fields are walked by reflection.
 * Objects of the brush's own classes are saved field by field; shapes on the canvas are saved
 * as their place in the canvas list; common Java types (lists, maps, arrays, colours, paths,
 * gradients, points) are saved by value. Anything else (timers, Swing parts, the audio) is left
 * out and comes back empty.
 */
final class AlcKeep {

    /** The fields that hold each animated brush's strokes, by class name */
    static final Map<String, String[]> FIELDS = new HashMap<String, String[]>();

    static {
        f("org.alchemy.create.ChristmasLights", "live");
        f("org.alchemy.create.CircuitTrace", "live");
        f("org.alchemy.create.FrequencyComb", "combs");
        f("org.alchemy.create.Glitter", "live");
        f("org.alchemy.create.GradientTrail", "trail");
        f("org.alchemy.create.HarmonicSmoke", "vents");
        f("org.alchemy.create.HarmonicStipple", "patches");
        f("org.alchemy.create.InkBleed", "blots");
        f("org.alchemy.create.Kintsugi", "cracks");
        f("org.alchemy.create.Lightning", "arcs");
        f("org.alchemy.create.OscilloscopeRibbon", "scopes");
        f("org.alchemy.create.ParticleBurst", "live");
        f("org.alchemy.create.PerlinFlow", "fields");
        f("org.alchemy.create.PulseDots", "strokes");
        f("org.alchemy.create.SmokeDrift", "live");
        f("org.alchemy.create.SpinShapes", "spinners");
        f("org.alchemy.create.StormClouds", "live");
        f("org.alchemy.create.TransientStamp", "live");
        f("org.alchemy.create.TextureFill", "fills");
        f("org.alchemy.create.VoronoiShatter", "panes");
        f("org.alchemy.create.VoronoiWeave", "weaves");
        f("org.alchemy.affect.ChromaticAberration", "ghosts", "known");
        f("org.alchemy.affect.LivingPulse", "pulses");
    }

    private static void f(String cls, String... fields) {
        FIELDS.put(cls, fields);
    }

    // tags
    private static final int NULL = 0, SHAPE = 1, BACK = 2, STR = 3, BOX = 4, PRIM_ARR = 5, OBJ_ARR = 6,
            COLL = 7, MAP = 8, COLOR = 9, PATH = 10, GRAD = 11, PT_F = 12, PT_D = 13, RECT_F = 14, RECT_D = 15,
            XFORM = 16, ENUM = 17, MODULE = 18, OBJECT = 19, RANDOM = 20, SHAPE_PATH = 21;

    private AlcKeep() {
    }

    //////////////////////////////////////////////////////////////
    // SAVE
    //////////////////////////////////////////////////////////////
    static final class Writer {

        private final DataOutputStream out;
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream(4096);
        private final IdentityHashMap<AlcShape, Integer> shapeIndex;
        private final IdentityHashMap<Object, Integer> pathOf = new IdentityHashMap<Object, Integer>();
        private final IdentityHashMap<Object, Integer> seen = new IdentityHashMap<Object, Integer>();
        private final Object module;
        private final ClassLoader loader;
        int skipped;

        Writer(Object module, IdentityHashMap<AlcShape, Integer> shapeIndex) {
            this.module = module;
            this.loader = module.getClass().getClassLoader();
            this.shapeIndex = shapeIndex;
            for (Map.Entry<AlcShape, Integer> e : shapeIndex.entrySet()) {
                if (e.getKey().path() != null) {
                    pathOf.put(e.getKey().path(), e.getValue());
                }
            }
            out = new DataOutputStream(bytes);
        }

        byte[] bytes() throws IOException {
            out.flush();
            return bytes.toByteArray();
        }

        void write(Object o) throws IOException {
            if (o == null) {
                out.writeByte(NULL);
                return;
            }
            if (o instanceof AlcShape) {
                Integer i = shapeIndex.get(o);
                out.writeByte(SHAPE);
                out.writeInt(i == null ? -1 : i);
                return;
            }
            if (o == module) {
                out.writeByte(MODULE);
                return;
            }
            Integer id = seen.get(o);
            if (id != null) {
                out.writeByte(BACK);
                out.writeInt(id);
                return;
            }
            if (o instanceof String) {
                out.writeByte(STR);
                out.writeUTF((String) o);
                return;
            }
            if (o instanceof Number || o instanceof Boolean || o instanceof Character) {
                out.writeByte(BOX);
                box(o);
                return;
            }
            Class<?> c = o.getClass();
            if (c.isArray()) {
                Class<?> ct = c.getComponentType();
                int n = Array.getLength(o);
                if (ct.isPrimitive()) {
                    out.writeByte(PRIM_ARR);
                    out.writeUTF(ct.getName());
                    out.writeInt(n);
                    remember(o);
                    primArray(o);
                } else {
                    out.writeByte(OBJ_ARR);
                    out.writeUTF(ct.getName());
                    out.writeInt(n);
                    remember(o);
                    for (int i = 0; i < n; i++) {
                        write(Array.get(o, i));
                    }
                }
                return;
            }
            if (o instanceof Collection && c.getName().startsWith("java.util.")) {
                Collection<?> col = (Collection<?>) o;
                out.writeByte(COLL);
                out.writeUTF(c.getName());
                Object[] items = col.toArray();
                out.writeInt(items.length);
                remember(o);
                for (Object it : items) {
                    write(it);
                }
                return;
            }
            if (o instanceof Map && c.getName().startsWith("java.util.") && !(o instanceof java.util.SortedMap)) {
                Map<?, ?> m = (Map<?, ?>) o;
                out.writeByte(MAP);
                out.writeUTF(c.getName());
                Object[] keys = m.keySet().toArray();
                out.writeInt(keys.length);
                remember(o);
                for (Object k : keys) {
                    write(k);
                    write(m.get(k));
                }
                return;
            }
            if (o instanceof Color) {
                out.writeByte(COLOR);
                out.writeInt(((Color) o).getRGB());
                return;
            }
            if (o instanceof Path2D) {
                Integer owner = pathOf.get(o);
                if (owner != null) {
                    // the very outline a canvas shape is drawing (brushes compare these by identity)
                    out.writeByte(SHAPE_PATH);
                    out.writeInt(owner);
                    return;
                }
                out.writeByte(PATH);
                remember(o);
                path((Path2D) o);
                return;
            }
            if (o instanceof GradientPaint) {
                GradientPaint g = (GradientPaint) o;
                out.writeByte(GRAD);
                out.writeFloat((float) g.getPoint1().getX());
                out.writeFloat((float) g.getPoint1().getY());
                out.writeFloat((float) g.getPoint2().getX());
                out.writeFloat((float) g.getPoint2().getY());
                out.writeInt(g.getColor1().getRGB());
                out.writeInt(g.getColor2().getRGB());
                out.writeBoolean(g.isCyclic());
                return;
            }
            if (o instanceof Point2D.Float) {
                out.writeByte(PT_F);
                out.writeFloat(((Point2D.Float) o).x);
                out.writeFloat(((Point2D.Float) o).y);
                remember(o);
                return;
            }
            if (o instanceof Point2D) {
                out.writeByte(PT_D);
                out.writeDouble(((Point2D) o).getX());
                out.writeDouble(((Point2D) o).getY());
                out.writeBoolean(o instanceof java.awt.Point);
                remember(o);
                return;
            }
            if (o instanceof Rectangle2D.Float) {
                Rectangle2D.Float r = (Rectangle2D.Float) o;
                out.writeByte(RECT_F);
                out.writeFloat(r.x);
                out.writeFloat(r.y);
                out.writeFloat(r.width);
                out.writeFloat(r.height);
                remember(o);
                return;
            }
            if (o instanceof Rectangle2D) {
                Rectangle2D r = (Rectangle2D) o;
                out.writeByte(RECT_D);
                out.writeDouble(r.getX());
                out.writeDouble(r.getY());
                out.writeDouble(r.getWidth());
                out.writeDouble(r.getHeight());
                out.writeBoolean(o instanceof java.awt.Rectangle);
                remember(o);
                return;
            }
            if (o instanceof AffineTransform) {
                double[] m = new double[6];
                ((AffineTransform) o).getMatrix(m);
                out.writeByte(XFORM);
                for (double d : m) {
                    out.writeDouble(d);
                }
                remember(o);
                return;
            }
            if (o instanceof java.util.Random) {
                out.writeByte(RANDOM);
                return;
            }
            if (c.isEnum() && c.getClassLoader() == loader) {
                out.writeByte(ENUM);
                out.writeUTF(c.getName());
                out.writeUTF(((Enum<?>) o).name());
                return;
            }
            if (c.getClassLoader() == loader && !(o instanceof AlcModule)) {
                // one of the brush's own objects: field by field
                out.writeByte(OBJECT);
                out.writeUTF(c.getName());
                remember(o);
                List<Field> fs = fields(c);
                out.writeInt(fs.size());
                for (Field fl : fs) {
                    out.writeUTF(fl.getDeclaringClass().getName() + "#" + fl.getName());
                    Object v;
                    try {
                        v = fl.get(o);
                    } catch (IllegalAccessException e) {
                        v = null;
                    }
                    Class<?> t = fl.getType();
                    if (t.isPrimitive()) {
                        out.writeByte(BOX);
                        box(v);
                    } else {
                        write(v);
                    }
                }
                return;
            }
            // timers, Swing parts, the audio, other brushes: left out
            skipped++;
            out.writeByte(NULL);
        }

        private void remember(Object o) {
            seen.put(o, seen.size());
        }

        private void box(Object v) throws IOException {
            if (v instanceof Integer) {
                out.writeByte('I');
                out.writeInt((Integer) v);
            } else if (v instanceof Float) {
                out.writeByte('F');
                out.writeFloat((Float) v);
            } else if (v instanceof Double) {
                out.writeByte('D');
                out.writeDouble((Double) v);
            } else if (v instanceof Long) {
                out.writeByte('J');
                out.writeLong((Long) v);
            } else if (v instanceof Boolean) {
                out.writeByte('Z');
                out.writeBoolean((Boolean) v);
            } else if (v instanceof Byte) {
                out.writeByte('B');
                out.writeByte((Byte) v);
            } else if (v instanceof Short) {
                out.writeByte('S');
                out.writeShort((Short) v);
            } else if (v instanceof Character) {
                out.writeByte('C');
                out.writeChar((Character) v);
            } else {
                out.writeByte('0');
            }
        }

        /** Primitive arrays element by element without boxing (brush state is mostly these) */
        private void primArray(Object a) throws IOException {
            if (a instanceof float[]) {
                for (float v : (float[]) a) {
                    out.writeFloat(v);
                }
            } else if (a instanceof int[]) {
                for (int v : (int[]) a) {
                    out.writeInt(v);
                }
            } else if (a instanceof double[]) {
                for (double v : (double[]) a) {
                    out.writeDouble(v);
                }
            } else if (a instanceof boolean[]) {
                for (boolean v : (boolean[]) a) {
                    out.writeBoolean(v);
                }
            } else if (a instanceof byte[]) {
                out.write((byte[]) a);
            } else if (a instanceof long[]) {
                for (long v : (long[]) a) {
                    out.writeLong(v);
                }
            } else if (a instanceof short[]) {
                for (short v : (short[]) a) {
                    out.writeShort(v);
                }
            } else {
                for (char v : (char[]) a) {
                    out.writeChar(v);
                }
            }
        }

        private void prim(Class<?> ct, Object v) throws IOException {
            if (ct == int.class) {
                out.writeInt((Integer) v);
            } else if (ct == float.class) {
                out.writeFloat((Float) v);
            } else if (ct == double.class) {
                out.writeDouble((Double) v);
            } else if (ct == long.class) {
                out.writeLong((Long) v);
            } else if (ct == boolean.class) {
                out.writeBoolean((Boolean) v);
            } else if (ct == byte.class) {
                out.writeByte((Byte) v);
            } else if (ct == short.class) {
                out.writeShort((Short) v);
            } else {
                out.writeChar((Character) v);
            }
        }

        private void path(Path2D p) throws IOException {
            PathIterator it = p.getPathIterator(null);
            out.writeByte(it.getWindingRule());
            ByteArrayOutputStream pb = new ByteArrayOutputStream();
            DataOutputStream po = new DataOutputStream(pb);
            float[] c = new float[6];
            int segs = 0;
            for (; !it.isDone(); it.next()) {
                int type = it.currentSegment(c);
                po.writeByte(type);
                int n = type == PathIterator.SEG_CUBICTO ? 6 : type == PathIterator.SEG_QUADTO ? 4 : type == PathIterator.SEG_CLOSE ? 0 : 2;
                for (int k = 0; k < n; k++) {
                    po.writeFloat(c[k]);
                }
                segs++;
            }
            po.flush();
            out.writeInt(segs);
            pb.writeTo(out);
        }
    }

    //////////////////////////////////////////////////////////////
    // RESTORE
    //////////////////////////////////////////////////////////////
    static final class Reader {

        private final DataInputStream in;
        private final AlcShape[] shapes;
        private final List<Object> seen = new ArrayList<Object>();
        private final Object module;
        private final ClassLoader loader;
        /** the shapes the brush has back in hand, by their place in the canvas list */
        final java.util.BitSet found = new java.util.BitSet();

        Reader(byte[] data, Object module, AlcShape[] shapes) {
            this.in = new DataInputStream(new ByteArrayInputStream(data));
            this.module = module;
            this.loader = module.getClass().getClassLoader();
            this.shapes = shapes;
        }

        Object read() throws Exception {
            int tag = in.readByte();
            switch (tag) {
                case NULL:
                    return null;
                case SHAPE: {
                    int i = in.readInt();
                    if (i < 0 || i >= shapes.length) {
                        return null;
                    }
                    found.set(i);
                    return shapes[i];
                }
                case MODULE:
                    return module;
                case BACK:
                    return seen.get(in.readInt());
                case STR:
                    return in.readUTF();
                case BOX:
                    return unbox();
                case PRIM_ARR: {
                    Class<?> ct = primClass(in.readUTF());
                    int n = in.readInt();
                    Object a = Array.newInstance(ct, n);
                    seen.add(a);
                    for (int i = 0; i < n; i++) {
                        Array.set(a, i, prim(ct));
                    }
                    return a;
                }
                case OBJ_ARR: {
                    Class<?> ct = cls(in.readUTF());
                    int n = in.readInt();
                    Object a = Array.newInstance(ct, n);
                    seen.add(a);
                    for (int i = 0; i < n; i++) {
                        Object v = read();
                        if (v == null || ct.isInstance(v)) {
                            Array.set(a, i, v);
                        }
                    }
                    return a;
                }
                case COLL: {
                    String cn = in.readUTF();
                    int n = in.readInt();
                    @SuppressWarnings("unchecked")
                    Collection<Object> col = (Collection<Object>) javaUtil(cn, n);
                    seen.add(col);
                    for (int i = 0; i < n; i++) {
                        Object v = read();
                        if (col != null) {
                            col.add(v);
                        }
                    }
                    return col;
                }
                case MAP: {
                    String cn = in.readUTF();
                    int n = in.readInt();
                    @SuppressWarnings("unchecked")
                    Map<Object, Object> m = (Map<Object, Object>) javaUtil(cn, n);
                    seen.add(m);
                    for (int i = 0; i < n; i++) {
                        Object k = read(), v = read();
                        if (m != null && k != null) {
                            m.put(k, v);
                        }
                    }
                    return m;
                }
                case COLOR:
                    return new Color(in.readInt(), true);
                case SHAPE_PATH: {
                    int i = in.readInt();
                    return i >= 0 && i < shapes.length && shapes[i] != null ? shapes[i].getPath() : null;
                }
                case PATH: {
                    int at = seen.size();
                    seen.add(null);
                    GeneralPath gp = path();
                    seen.set(at, gp);
                    return gp;
                }
                case GRAD: {
                    float x1 = in.readFloat(), y1 = in.readFloat(), x2 = in.readFloat(), y2 = in.readFloat();
                    Color c1 = new Color(in.readInt(), true), c2 = new Color(in.readInt(), true);
                    return new GradientPaint(x1, y1, c1, x2, y2, c2, in.readBoolean());
                }
                case PT_F: {
                    Object p = new Point2D.Float(in.readFloat(), in.readFloat());
                    seen.add(p);
                    return p;
                }
                case PT_D: {
                    double x = in.readDouble(), y = in.readDouble();
                    Object p = in.readBoolean() ? new java.awt.Point((int) x, (int) y) : new Point2D.Double(x, y);
                    seen.add(p);
                    return p;
                }
                case RECT_F: {
                    Object r = new Rectangle2D.Float(in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat());
                    seen.add(r);
                    return r;
                }
                case RECT_D: {
                    double x = in.readDouble(), y = in.readDouble(), w = in.readDouble(), h = in.readDouble();
                    Object r = in.readBoolean() ? new java.awt.Rectangle((int) x, (int) y, (int) w, (int) h) : new Rectangle2D.Double(x, y, w, h);
                    seen.add(r);
                    return r;
                }
                case XFORM: {
                    double[] m = new double[6];
                    for (int i = 0; i < 6; i++) {
                        m[i] = in.readDouble();
                    }
                    Object t = new AffineTransform(m);
                    seen.add(t);
                    return t;
                }
                case RANDOM:
                    return new java.util.Random();
                case ENUM: {
                    Class<?> c = cls(in.readUTF());
                    String name = in.readUTF();
                    for (Object e : c.getEnumConstants()) {
                        if (((Enum<?>) e).name().equals(name)) {
                            return e;
                        }
                    }
                    return null;
                }
                case OBJECT: {
                    Class<?> c = cls(in.readUTF());
                    Object o = blank(c);
                    seen.add(o);
                    int n = in.readInt();
                    Map<String, Field> byName = new HashMap<String, Field>();
                    for (Field fl : fields(c)) {
                        byName.put(fl.getDeclaringClass().getName() + "#" + fl.getName(), fl);
                    }
                    for (int i = 0; i < n; i++) {
                        String key = in.readUTF();
                        Object v = read();
                        Field fl = byName.get(key);
                        if (fl != null) {
                            set(fl, o, v);
                        }
                    }
                    return o;
                }
                default:
                    throw new IOException("unknown entry " + tag);
            }
        }

        private Object unbox() throws IOException {
            switch (in.readByte()) {
                case 'I':
                    return in.readInt();
                case 'F':
                    return in.readFloat();
                case 'D':
                    return in.readDouble();
                case 'J':
                    return in.readLong();
                case 'Z':
                    return in.readBoolean();
                case 'B':
                    return in.readByte();
                case 'S':
                    return in.readShort();
                case 'C':
                    return in.readChar();
                default:
                    return null;
            }
        }

        private Object prim(Class<?> ct) throws IOException {
            if (ct == int.class) {
                return in.readInt();
            } else if (ct == float.class) {
                return in.readFloat();
            } else if (ct == double.class) {
                return in.readDouble();
            } else if (ct == long.class) {
                return in.readLong();
            } else if (ct == boolean.class) {
                return in.readBoolean();
            } else if (ct == byte.class) {
                return in.readByte();
            } else if (ct == short.class) {
                return in.readShort();
            }
            return in.readChar();
        }

        private GeneralPath path() throws IOException {
            int wind = in.readByte();
            int segs = in.readInt();
            GeneralPath p = new GeneralPath(wind, Math.max(8, segs));
            for (int k = 0; k < segs; k++) {
                switch (in.readByte()) {
                    case PathIterator.SEG_MOVETO:
                        p.moveTo(in.readFloat(), in.readFloat());
                        break;
                    case PathIterator.SEG_LINETO:
                        p.lineTo(in.readFloat(), in.readFloat());
                        break;
                    case PathIterator.SEG_QUADTO:
                        p.quadTo(in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat());
                        break;
                    case PathIterator.SEG_CUBICTO:
                        p.curveTo(in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat());
                        break;
                    default:
                        p.closePath();
                }
            }
            return p;
        }

        private Class<?> cls(String name) throws ClassNotFoundException {
            Class<?> p = primClass(name);
            return p != null ? p : Class.forName(name, false, loader);
        }

        private static Object javaUtil(String name, int n) {
            try {
                Class<?> c = Class.forName(name);
                return c.getConstructor().newInstance();
            } catch (Exception e) {
                // lists from Arrays.asList, unmodifiable views...: a plain one does
                return name.contains("Map") ? new HashMap<Object, Object>() : new ArrayList<Object>(n);
            }
        }

        private void set(Field fl, Object o, Object v) {
            try {
                Class<?> t = fl.getType();
                if (t.isPrimitive()) {
                    if (v != null) {
                        fl.set(o, v);
                    }
                } else if (v == null || t.isInstance(v)) {
                    fl.set(o, v);
                }
            } catch (Exception e) {
                // a field that changed type since the canvas was saved: left empty
            }
        }
    }

    //////////////////////////////////////////////////////////////
    // SHARED
    //////////////////////////////////////////////////////////////
    private static final Map<Class<?>, List<Field>> FIELD_CACHE = new HashMap<Class<?>, List<Field>>();

    /** Every instance field of a class and its own-module superclasses */
    static synchronized List<Field> fields(Class<?> c) {
        List<Field> l = FIELD_CACHE.get(c);
        if (l != null) {
            return l;
        }
        l = new ArrayList<Field>();
        ClassLoader loader = c.getClassLoader();
        for (Class<?> k = c; k != null && k != Object.class && k.getClassLoader() == loader; k = k.getSuperclass()) {
            for (Field fl : k.getDeclaredFields()) {
                if (Modifier.isStatic(fl.getModifiers()) || fl.isSynthetic() && !fl.getName().startsWith("this$")) {
                    continue;
                }
                try {
                    fl.setAccessible(true);
                    l.add(fl);
                } catch (RuntimeException e) {
                    // not reachable: left out
                }
            }
        }
        FIELD_CACHE.put(c, l);
        return l;
    }

    static Class<?> primClass(String n) {
        if (n.equals("int")) {
            return int.class;
        } else if (n.equals("float")) {
            return float.class;
        } else if (n.equals("double")) {
            return double.class;
        } else if (n.equals("long")) {
            return long.class;
        } else if (n.equals("boolean")) {
            return boolean.class;
        } else if (n.equals("byte")) {
            return byte.class;
        } else if (n.equals("short")) {
            return short.class;
        } else if (n.equals("char")) {
            return char.class;
        }
        return null;
    }

    /** A new object of a brush's class without running its constructor (fields are all set after) */
    static Object blank(Class<?> c) throws Exception {
        try {
            Constructor<?> k = c.getDeclaredConstructor();
            k.setAccessible(true);
            return k.newInstance();
        } catch (NoSuchMethodException e) {
            // fall through
        }
        Class<?> rf = Class.forName("sun.reflect.ReflectionFactory");
        Object factory = rf.getMethod("getReflectionFactory").invoke(null);
        Constructor<?> base = Object.class.getDeclaredConstructor();
        Constructor<?> k = (Constructor<?>) rf.getMethod("newConstructorForSerialization", Class.class, Constructor.class)
                .invoke(factory, c, base);
        return k.newInstance();
    }

    /** Put restored items into a brush's field: lists and maps are filled in place */
    @SuppressWarnings("unchecked")
    static void putField(Object module, String name, Object value) throws Exception {
        Field fl = null;
        for (Class<?> k = module.getClass(); k != null && fl == null; k = k.getSuperclass()) {
            try {
                fl = k.getDeclaredField(name);
            } catch (NoSuchFieldException e) {
                // keep looking
            }
        }
        if (fl == null || value == null) {
            return;
        }
        fl.setAccessible(true);
        Object cur = fl.get(module);
        if (cur instanceof Collection && value instanceof Collection) {
            ((Collection<Object>) cur).addAll((Collection<Object>) value);
        } else if (cur instanceof Map && value instanceof Map) {
            ((Map<Object, Object>) cur).putAll((Map<Object, Object>) value);
        } else if (fl.getType().isInstance(value)) {
            fl.set(module, value);
        }
    }

    static Object getField(Object module, String name) throws Exception {
        for (Class<?> k = module.getClass(); k != null; k = k.getSuperclass()) {
            try {
                Field fl = k.getDeclaredField(name);
                fl.setAccessible(true);
                return fl.get(module);
            } catch (NoSuchFieldException e) {
                // keep looking
            }
        }
        return null;
    }
}
