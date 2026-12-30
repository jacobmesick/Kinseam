/*
 *  This file is part of Kinseam, built on Alchemy - http://al.chemy.org
 */
package org.alchemy.core;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;

/**
 * Kinseam: a brush's strokes that were undone or cleared, so that an Undo or a Redo brings every one of them back
 * moving. A stroke is held by its own anchor shape, and only the shape by whoever can still put it back (the undo
 * history): when that lets go of the shape, the stroke goes with it. So there is no limit on how many come back, and
 * nothing is kept that can't.
 *
 * @param <T> a stroke, as the brush knows it
 */
public abstract class AlcUndone<T> {

    private final List<WeakReference<AlcShape>> anchors = new ArrayList<WeakReference<AlcShape>>();
    private IdentityHashMap<AlcShape, Boolean> looked;

    /** The shape that says if a stroke is on the canvas (null: it has none yet) */
    protected abstract AlcShape anchor(T stroke);

    /** A stroke is on the canvas again: anything to put right before it moves on */
    protected void back(T stroke) {
    }

    private Object held(AlcShape a) {
        return a.undone == null ? null : a.undone.get(this);
    }

    /** (a brush and an effect can both keep something for the same shape, each under its own name) */
    private void hold(AlcShape a, Object stroke) {
        if (stroke != null) {
            if (a.undone == null) {
                a.undone = new IdentityHashMap<AlcUndone<?>, Object>(4);
            }
            a.undone.put(this, stroke);
        } else if (a.undone != null) {
            a.undone.remove(this);
            if (a.undone.isEmpty()) {
                a.undone = null;
            }
        }
    }

    /** A stroke has left the canvas */
    public final void keep(T stroke) {
        AlcShape a = anchor(stroke);
        if (a != null && held(a) != stroke) {
            hold(a, stroke);
            anchors.add(new WeakReference<AlcShape>(a));
            looked = null;
        }
    }

    /** The canvas was cleared: they have all left it */
    public final void cleared(Collection<T> live) {
        for (T s : live) {
            keep(s);
        }
        live.clear();
    }

    /** Is it one that an Undo or a Redo can still bring back? */
    public final boolean has(T stroke) {
        AlcShape a = anchor(stroke);
        return a != null && held(a) == stroke;
    }

    public final boolean isEmpty() {
        return anchors.isEmpty();
    }

    /** Forget them (Freeze) */
    public final void clear() {
        for (WeakReference<AlcShape> r : anchors) {
            AlcShape a = r.get();
            if (a != null) {
                hold(a, null);
            }
        }
        anchors.clear();
    }

    /** Give the brush back the strokes that are on the canvas again. True if it then has none at all */
    @SuppressWarnings("unchecked")
    public final boolean none(Collection<T> live) {
        if (!anchors.isEmpty()) {
            IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
            if (on != looked) {   // (the same set: nothing came or went since the last look)
                looked = on;
                for (Iterator<WeakReference<AlcShape>> it = anchors.iterator(); it.hasNext();) {
                    AlcShape a = it.next().get();
                    if (a == null) {
                        it.remove();
                    } else if (on.containsKey(a)) {
                        it.remove();
                        T s = (T) held(a);
                        hold(a, null);
                        if (s != null) {
                            back(s);
                            live.add(s);
                        }
                    }
                }
            }
        }
        return live.isEmpty();
    }
}
