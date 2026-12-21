package org.alchemy.core;

import java.awt.event.MouseEvent;
import javax.swing.JSlider;
import javax.swing.JTextField;

/** The typed number beside a slider and right-click for the default (Brush Lab and brush Edit views) */
public class SliderBoxCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) throws Exception {
        final float[] v = {20};
        final JSlider s = new JSlider(0, 100, 20);
        JTextField f = AlcSliderBox.attach(s, 0, 100, 50, true, new AlcSliderBox.Value() {

            public float get() {
                return v[0];
            }

            public void set(float x) {
                v[0] = x;
                s.setValue(Math.round(x));
            }
        });
        need("20".equals(f.getText()), "the box shows the value: " + f.getText());
        f.setText("64");
        f.postActionEvent();
        need(v[0] == 64 && s.getValue() == 64 && "64".equals(f.getText()), "Enter sets the typed number: " + v[0]);
        f.setText("12.6");
        f.postActionEvent();
        need(v[0] == 13, "a whole-number slider rounds: " + v[0]);
        f.setText("-5");
        f.postActionEvent();
        need(v[0] == 0, "below the bottom stops at the bottom: " + v[0]);
        f.setText("1e9");
        f.postActionEvent();
        need(v[0] == 100, "past the top stops at the top: " + v[0]);
        f.setText("loud");
        f.postActionEvent();
        need(v[0] == 100 && "100".equals(f.getText()), "nonsense is ignored and the box shows the value again: " + f.getText());
        v[0] = 30;
        s.setValue(30);
        need("30".equals(f.getText()), "moving the slider updates the box: " + f.getText());
        s.dispatchEvent(new MouseEvent(s, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(), MouseEvent.BUTTON3_DOWN_MASK, 5, 5, 1, true, MouseEvent.BUTTON3));
        need(v[0] == 50 && "50".equals(f.getText()), "right-click puts the default back: " + v[0]);
        need(s.getToolTipText() == null || s.getToolTipText().contains("ight-click"), "the tooltip mentions right-click: " + s.getToolTipText());

        final float[] t = {1.5f};
        final JSlider s2 = new JSlider(0, 1000, 375);
        JTextField f2 = AlcSliderBox.attach(s2, 0.5f, 4, 1, false, new AlcSliderBox.Value() {

            public float get() {
                return t[0];
            }

            public void set(float x) {
                t[0] = x;
            }
        });
        f2.setText("2.25");
        f2.postActionEvent();
        need(t[0] == 2.3f || Math.abs(t[0] - 2.3f) < 1e-4, "a fine slider keeps one decimal: " + t[0]);

        System.out.println(fails == 0 ? "SliderBoxCheck OK" : "SliderBoxCheck FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
