package org.alchemy.core;

import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.JLabel;
import javax.swing.JList;

/**
 * A pen's tip moves a pixel or two between press and release, and Java then sends no "click".
 * Double-taps and Ctrl-taps must act on the release instead; nothing may wait for Java's click.
 */
public class PenTapCheck {

    static int bad;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            bad++;
        }
    }

    static MouseEvent ev(java.awt.Component c, int id, int x, int y, int count, int button, int mods) {
        return new MouseEvent(c, id, System.currentTimeMillis(), mods, x, y, count, false, button);
    }

    public static void main(String[] args) throws Exception {
        JLabel l = new JLabel("x");
        l.setSize(100, 30);
        int L = InputEvent.BUTTON1_DOWN_MASK;
        // the second tap of a double-tap, let go 2 px from where it went down: no click comes, the release does
        need(AlcTap.doubleTap(ev(l, MouseEvent.MOUSE_RELEASED, 52, 11, 2, MouseEvent.BUTTON1, 0)), "a double-tap counts on release");
        need(!AlcTap.doubleTap(ev(l, MouseEvent.MOUSE_RELEASED, 52, 11, 1, MouseEvent.BUTTON1, 0)), "a single tap is not a double-tap");
        need(!AlcTap.doubleTap(ev(l, MouseEvent.MOUSE_RELEASED, 52, 11, 2, MouseEvent.BUTTON3, 0)), "a right double-tap is not");
        need(!AlcTap.doubleTap(ev(l, MouseEvent.MOUSE_RELEASED, 150, 11, 2, MouseEvent.BUTTON1, 0)), "let go outside: not");
        need(!AlcTap.doubleTap(ev(l, MouseEvent.MOUSE_PRESSED, 52, 11, 2, MouseEvent.BUTTON1, L)), "only on the release (else it acts twice)");
        int ctrl = Alchemy.OS == AlcConstants.OS_MAC ? InputEvent.META_DOWN_MASK : InputEvent.CTRL_DOWN_MASK;
        need(AlcTap.ctrlTap(ev(l, MouseEvent.MOUSE_RELEASED, 52, 11, 1, MouseEvent.BUTTON1, ctrl)), "a Ctrl-tap counts on release");
        need(!AlcTap.ctrlTap(ev(l, MouseEvent.MOUSE_RELEASED, 52, 11, 1, MouseEvent.BUTTON1, 0)), "a plain tap is not a Ctrl-tap");

        // a real list, double-tapped with the pen wobbling: press, drag 2 px, release (no click event)
        final int[] fired = {0};
        JList<String> list = new JList<String>(new String[]{"one", "two"});
        list.setSize(120, 60);
        list.addMouseListener(new java.awt.event.MouseAdapter() {

            @Override
            public void mouseReleased(MouseEvent e) {
                if (AlcTap.doubleTap(e)) {
                    fired[0]++;
                }
            }
        });
        for (int n = 1; n <= 2; n++) {
            list.dispatchEvent(ev(list, MouseEvent.MOUSE_PRESSED, 20, 5, n, MouseEvent.BUTTON1, L));
            list.dispatchEvent(ev(list, MouseEvent.MOUSE_DRAGGED, 22, 6, n, MouseEvent.NOBUTTON, L));
            list.dispatchEvent(ev(list, MouseEvent.MOUSE_RELEASED, 22, 6, n, MouseEvent.BUTTON1, 0));
        }
        need(fired[0] == 1, "a list double-tapped by a wobbling pen acts once (" + fired[0] + ")");

        // a spinner: a wobbling tap on the number starts typing; a real drag changes the value and doesn't
        Alchemy.bundle = java.util.ResourceBundle.getBundle("org/alchemy/core/AlcResourceBundle", java.util.Locale.ENGLISH);
        Alchemy.preferences = new AlcPreferences();
        AlcSpinnerCustom sp = new AlcSpinnerCustom("Test", false, 5, 0, 20, 1);
        sp.setSize(43, 24);
        java.lang.reflect.Field typing = AlcSpinnerCustom.class.getDeclaredField("textInput");
        typing.setAccessible(true);
        sp.dispatchEvent(ev(sp, MouseEvent.MOUSE_PRESSED, 10, 12, 1, MouseEvent.BUTTON1, L));
        sp.dispatchEvent(ev(sp, MouseEvent.MOUSE_DRAGGED, 11, 14, 1, MouseEvent.NOBUTTON, L));
        sp.dispatchEvent(ev(sp, MouseEvent.MOUSE_RELEASED, 11, 14, 1, MouseEvent.BUTTON1, 0));
        need(Boolean.TRUE.equals(typing.get(sp)) && sp.getValue() == 5, "a spinner tapped by a wobbling pen starts typing (value " + sp.getValue() + ")");
        typing.set(sp, false);
        sp.dispatchEvent(ev(sp, MouseEvent.MOUSE_PRESSED, 10, 20, 1, MouseEvent.BUTTON1, L));
        sp.dispatchEvent(ev(sp, MouseEvent.MOUSE_DRAGGED, 10, 19, 1, MouseEvent.NOBUTTON, L));
        sp.dispatchEvent(ev(sp, MouseEvent.MOUSE_DRAGGED, 10, 7, 1, MouseEvent.NOBUTTON, L));
        sp.dispatchEvent(ev(sp, MouseEvent.MOUSE_RELEASED, 10, 7, 1, MouseEvent.BUTTON1, 0));
        need(Boolean.FALSE.equals(typing.get(sp)) && sp.getValue() == 8, "a real drag up changes the value and doesn't start typing (" + sp.getValue() + ")");

        // nothing in Kinseam waits for Java's click (the canvas only passes it on to brushes)
        File root = new File(System.getProperty("kinseam.src", "src"));
        Pattern clicked = Pattern.compile("(?m)^([ \\t]*)public void mouseClicked\\(MouseEvent \\w+\\)\\s*\\{(.*?)\\n\\1\\}", Pattern.DOTALL);
        StringBuilder waiting = new StringBuilder();
        for (File f : files(root)) {
            if (f.getName().equals("AlcCanvas.java") || f.getName().equals("AlcModule.java")) {
                continue;
            }
            String s = new String(Files.readAllBytes(f.toPath()), StandardCharsets.ISO_8859_1);
            Matcher m = clicked.matcher(s);
            while (m.find()) {
                String body = m.group(2).replaceAll("//[^\\n]*", "").trim();
                if (!body.isEmpty()) {
                    waiting.append(' ').append(f.getName());
                }
            }
        }
        need(waiting.length() == 0, "nothing waits for Java's click:" + (waiting.length() == 0 ? " none" : waiting));
        System.out.println(bad == 0 ? "PenTapCheck OK" : "PenTapCheck FAILED " + bad);
        System.exit(bad == 0 ? 0 : 1);
    }

    static java.util.List<File> files(File d) {
        java.util.List<File> out = new java.util.ArrayList<File>();
        File[] all = d.listFiles();
        for (File f : all == null ? new File[0] : all) {
            if (f.isDirectory()) {
                out.addAll(files(f));
            } else if (f.getName().endsWith(".java")) {
                out.add(f);
            }
        }
        return out;
    }
}
