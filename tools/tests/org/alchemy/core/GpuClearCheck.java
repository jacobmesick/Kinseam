package org.alchemy.core;

import java.lang.reflect.Field;

/**
 * Clear must not flash the old strokes on the graphics card: the card shows the last finished
 * frame while it draws the next, so after Clear that saved frame has to be thrown away and the
 * next frame drawn fresh.
 */
public class GpuClearCheck {

    static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
        System.out.println("ok   " + what);
    }

    public static void main(String[] args) throws Exception {
        Field valid = AlcGpu.class.getDeclaredField("stagingValid");
        valid.setAccessible(true);
        valid.setBoolean(null, true);   // a finished frame of the old strokes is waiting
        AlcGpu.forgetFrame();
        check(!valid.getBoolean(null), "after Clear the card's saved frame is not shown again");
        Field sync = AlcGpu.class.getDeclaredField("syncNext");
        sync.setAccessible(true);
        check(sync.getBoolean(null), "after Clear the next frame is copied back straight away, not one frame late");
        sync.setBoolean(null, false);
        AlcGpu.forgetFrame();           // nothing saved, nothing drawing: still fine
        check(!valid.getBoolean(null), "forgetting twice is harmless");
        System.out.println("GpuClearCheck OK");
    }
}
