import org.alchemy.spout.SyphonBridge;

/** CI helper: receives Syphon server "KinseamTest" (SyphonSendTest) through Kinseam's own
 *  Syphon input and checks the frame: 64x32, pixel ARGB 0xFF3366CC at (10,5) top-left origin
 *  ("up") or (10,26) ("down", the sender's Flip switch on), and (40,20) transparent.
 *  Prints "RECEIVE OK ..." or "RECEIVE FAIL ...". Usage: SyphonReceiveTest <up|down> */
public class SyphonReceiveTest {
    static void fail(String why) {
        System.out.println("RECEIVE FAIL " + why);
        System.exit(1);
    }

    public static void main(String[] args) throws Exception {
        java.awt.Toolkit.getDefaultToolkit();   // AppKit's main loop, as in Kinseam
        java.awt.EventQueue.invokeAndWait(new Runnable() { public void run() { } });
        int row = args.length > 0 && args[0].equals("down") ? 32 - 1 - 5 : 5;
        if (!SyphonBridge.load()) {
            fail("load: " + SyphonBridge.getLoadError());
        }
        String label = null;
        for (int i = 0; i < 100 && label == null; i++) {
            for (String s : SyphonBridge.servers()) {
                if (s.endsWith("KinseamTest")) {
                    label = s;
                }
            }
            Thread.sleep(100);
        }
        if (label == null) {
            fail("KinseamTest not in the server list: " + java.util.Arrays.toString(SyphonBridge.servers()));
        }
        System.out.println("listed \"" + label + "\"");
        long h = SyphonBridge.rxCreate("KinseamTest");
        if (h == 0) {
            fail("rxCreate: " + SyphonBridge.lastError());
        }
        int w = 0, ht = 0, frames = 0;
        int[] px = new int[0];
        long end = System.currentTimeMillis() + 10000;
        while (System.currentTimeMillis() < end && frames < 3) {
            int r = SyphonBridge.rxReceive(h, px, w, ht);
            if (r == 2) {
                w = SyphonBridge.rxWidth(h);
                ht = SyphonBridge.rxHeight(h);
                px = new int[w * ht];
            } else if (r == 1) {
                frames++;
            } else {
                Thread.sleep(20);
            }
        }
        String name = SyphonBridge.rxSenderName(h);
        SyphonBridge.rxRelease(h);
        if (frames == 0) {
            fail("no frame received (size " + w + "x" + ht + ")");
        }
        System.out.println("frames=" + frames + " size=" + w + "x" + ht + " from \"" + name + "\"");
        if (w != 64 || ht != 32) {
            fail("size " + w + "x" + ht + ", wanted 64x32");
        }
        int p = px[row * w + 10];
        if (Math.abs(((p >> 16) & 255) - 0x33) > 2 || Math.abs(((p >> 8) & 255) - 0x66) > 2 || Math.abs((p & 255) - 0xCC) > 2 || (p >>> 24) != 0xFF) {
            int lit = -1;
            for (int i = 0; i < px.length && lit < 0; i++) {
                if (px[i] != 0) {
                    lit = i;
                }
            }
            fail(String.format("pixel (10,%d) = %08X, wanted FF3366CC; first lit pixel at (%d,%d)", row, p,
                    lit < 0 ? -1 : lit % w, lit < 0 ? -1 : lit / w));
        }
        if ((px[20 * w + 40] >>> 24) != 0) {
            fail(String.format("pixel (40,20) = %08X, wanted transparent", px[20 * w + 40]));
        }
        if (!name.endsWith("KinseamTest")) {
            fail("sender name \"" + name + "\"");
        }
        System.out.println("RECEIVE OK " + args[0]);
        System.exit(0);
    }
}
