/*
 * Kinseam test helper: a real mouse on the X display (java.awt.Robot), for things MCP can't do
 * because they need the person's own pen, like the Shape modes.
 *   java -cp <dir> Pen "move x y" "down" "drag x y" "up" "click x y" "dbl x y" "right x y" "key ENTER" "shiftkey ENTER" "ctrlkey BACK_SPACE" "wait ms"
 * x y are screen pixels. Drags move in small steps, like a hand.
 */
import java.awt.Robot;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;

public class Pen {

    public static void main(String[] a) throws Exception {
        Robot r = new Robot();
        r.setAutoDelay(4);
        int cx = 0, cy = 0;
        for (String cmd : a) {
            String[] w = cmd.trim().split("\\s+");
            switch (w[0]) {
                case "move":
                    cx = Integer.parseInt(w[1]);
                    cy = Integer.parseInt(w[2]);
                    r.mouseMove(cx, cy);
                    break;
                case "down":
                    r.mousePress(InputEvent.BUTTON1_DOWN_MASK);
                    break;
                case "up":
                    r.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
                    break;
                case "drag": {
                    int tx = Integer.parseInt(w[1]), ty = Integer.parseInt(w[2]);
                    int n = Math.max(1, (int) (Math.hypot(tx - cx, ty - cy) / 6));
                    for (int i = 1; i <= n; i++) {
                        r.mouseMove(cx + (tx - cx) * i / n, cy + (ty - cy) * i / n);
                    }
                    cx = tx;
                    cy = ty;
                    break;
                }
                case "click":
                case "dbl":
                case "right": {
                    cx = Integer.parseInt(w[1]);
                    cy = Integer.parseInt(w[2]);
                    r.mouseMove(cx, cy);
                    int b = w[0].equals("right") ? InputEvent.BUTTON3_DOWN_MASK : InputEvent.BUTTON1_DOWN_MASK;
                    int times = w[0].equals("dbl") ? 2 : 1;
                    for (int i = 0; i < times; i++) {
                        r.mousePress(b);
                        r.mouseRelease(b);
                    }
                    break;
                }
                case "key":
                case "ctrlkey":
                case "shiftkey": {
                    int k = KeyEvent.class.getField("VK_" + w[1]).getInt(null);
                    int mod = w[0].equals("shiftkey") ? KeyEvent.VK_SHIFT : w[0].equals("ctrlkey") ? KeyEvent.VK_CONTROL : 0;
                    if (mod != 0) {
                        r.keyPress(mod);
                    }
                    r.keyPress(k);
                    r.keyRelease(k);
                    if (mod != 0) {
                        r.keyRelease(mod);
                    }
                    break;
                }
                case "wait":
                    Thread.sleep(Long.parseLong(w[1]));
                    break;
                default:
                    throw new IllegalArgumentException(cmd);
            }
            r.delay(30);
        }
        r.waitForIdle();
    }
}
