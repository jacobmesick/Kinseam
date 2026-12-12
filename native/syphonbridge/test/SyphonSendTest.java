import org.alchemy.spout.SyphonBridge;

/** CI helper: publishes a 64x32 test frame as Syphon server "KinseamTest" for 25 s
 *  (pixel (10,5) = 0xFF3366CC, the rest transparent), with AWT running as in Kinseam.
 *  Argument "flip": the person's Flip vertically switch is on. */
public class SyphonSendTest {
    public static void main(String[] args) throws Exception {
        java.awt.Toolkit.getDefaultToolkit();   // starts AppKit's main loop, as Kinseam's window does
        java.awt.EventQueue.invokeAndWait(new Runnable() { public void run() { } });
        if (!SyphonBridge.load()) {
            System.out.println("SEND FAIL load: " + SyphonBridge.getLoadError());
            System.exit(1);
        }
        final long[] h = new long[1];
        java.awt.EventQueue.invokeAndWait(new Runnable() {   // Kinseam starts Spout/Syphon on the Swing thread
            public void run() { h[0] = SyphonBridge.create("KinseamTest"); }
        });
        if (h[0] == 0) {
            System.out.println("SEND FAIL create: " + SyphonBridge.lastError());
            System.exit(1);
        }
        if (args.length > 0 && args[0].equals("flip")) {
            SyphonBridge.setFlip(h[0], true);
        }
        System.out.println("SEND started mode=" + SyphonBridge.mode(h[0]) + (args.length > 0 ? " " + args[0] : ""));
        int w = 64, ht = 32;
        int[] px = new int[w * ht];
        px[5 * w + 10] = 0xFF3366CC;
        long end = System.currentTimeMillis() + 25000;
        int sent = 0;
        while (System.currentTimeMillis() < end) {
            if (!SyphonBridge.send(h[0], px, w, ht)) {
                System.out.println("SEND FAIL send: " + SyphonBridge.lastError());
                System.exit(1);
            }
            sent++;
            Thread.sleep(33);
        }
        SyphonBridge.release(h[0]);
        System.out.println("SEND done frames=" + sent);
        System.exit(0);
    }
}
