import java.awt.Robot;
import java.awt.event.InputEvent;
import java.util.Random;

/** Draws one slow, shaky horizontal line with the real mouse (for tools/tests/steady.sh):
 *  ShakyHand x0 y length seconds shakePx seed */
public class ShakyHand {
    public static void main(String[] a) throws Exception {
        int x0 = Integer.parseInt(a[0]), y = Integer.parseInt(a[1]), len = Integer.parseInt(a[2]);
        double secs = Double.parseDouble(a[3]), shake = Double.parseDouble(a[4]);
        Random r = new Random(Long.parseLong(a[5]));
        Robot rb = new Robot();
        rb.mouseMove(x0, y);
        rb.delay(150);
        rb.mousePress(InputEvent.BUTTON1_DOWN_MASK);
        int steps = (int) (secs * 200);
        long t0 = System.nanoTime();
        for (int i = 1; i <= steps; i++) {
            int x = x0 + (int) Math.round((double) len * i / steps);
            int yy = i == steps ? y : y + (int) Math.round(r.nextGaussian() * shake);
            rb.mouseMove(x, yy);
            long due = t0 + (long) (i * 5_000_000L);
            while (System.nanoTime() < due) {
                Thread.sleep(0, 200_000);
            }
        }
        rb.delay(30);
        rb.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
        rb.delay(200);
        System.exit(0);
    }
}
