package org.alchemy.core;

import java.awt.event.MouseEvent;

/** A clip's brush copy draws in the clip's blend, and leaves the real brush's blend alone */
public class ClipBlendCheck {

    static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
        System.out.println("ok   " + what);
    }

    public static class Probe extends AlcModule {

        public static int seenPress = -1, seenDrag = -1;

        public Probe() {
        }

        @Override
        public void mousePressed(MouseEvent e) {
            seenPress = AlcShape.newBlend;
        }

        @Override
        public void mouseDragged(MouseEvent e) {
            seenDrag = AlcShape.newBlend;
        }
    }

    public static void main(String[] args) throws Exception {
        if (Alchemy.preferences == null) {
            Alchemy.preferences = new AlcPreferences();
        }
        AlcPreviewSandbox box = AlcPreviewSandbox.createFrom(new Probe(), new java.util.HashMap<String, String>(), 200, 200);
        int clipBlend = 0, realBlend = 3;
        AlcShape.newBlend = realBlend;   // you are drawing in another blend mode
        box.style(0xffffffff, 255, AlcConstants.STYLE_STROKE, 1f, clipBlend);
        box.pen(MouseEvent.MOUSE_PRESSED, 10, 10, 1f);
        check(Probe.seenPress == clipBlend, "the copy's press makes shapes in the clip's blend (" + Probe.seenPress + ")");
        check(AlcShape.newBlend == realBlend, "and the real brush keeps its own blend after (" + AlcShape.newBlend + ")");
        box.pen(MouseEvent.MOUSE_DRAGGED, 20, 20, 1f);
        check(Probe.seenDrag == clipBlend, "the copy's later shapes still take the clip's blend (" + Probe.seenDrag + ")");
        box.dispose();
        System.out.println("ClipBlendCheck OK");
    }
}
