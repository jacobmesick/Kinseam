package org.alchemy.core;

/**
 * A brush's own music controls (AlcAudioMap: Mic Shapes' Volume, Oscilloscope Ribbon's Height...)
 * stay in its Properties as well as in the Audio panel's mirror; only the shared Music
 * controls (AlcMusic, "kinAudio") are hidden behind the "Music settings..." button.
 */
public class OwnControlsCheck {

    static int bad;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            bad++;
        }
    }

    static class MicShapes extends AlcModule {
    }

    public static void main(String[] args) throws Exception {
        if (Alchemy.bundle == null) {
            Alchemy.bundle = java.util.ResourceBundle.getBundle("org/alchemy/core/AlcResourceBundle", java.util.Locale.ENGLISH);
        }
        javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                MicShapes m = new MicShapes();
                m.setName("Mic Shapes");
                AlcToolBarSubSection s = new AlcToolBarSubSection(m);
                AlcSubSlider volume = new AlcSubSlider("Volume", 0, 100, 50);
                AlcSubSlider other = new AlcSubSlider("Size", 0, 100, 50);
                AlcSubToggleButton shared = new AlcSubToggleButton("Music", null);
                shared.putClientProperty("kinAudio", Boolean.TRUE);
                s.add(volume);
                s.add(other);
                s.add(shared);
                need(volume.isVisible(), "the brush's own music control (Volume) shows in Properties");
                need(other.isVisible(), "an ordinary control shows");
                need(!shared.isVisible(), "a shared Music control stays hidden");
                boolean button = false;
                for (java.awt.Component c : s.getControls()) {
                    if (c instanceof AlcSubButton && "Music settings...".equals(((AlcSubButton) c).getText())) {
                        button = true;
                    }
                }
                need(button, "the Music settings... button is there");
            }
        });
        System.exit(bad == 0 ? 0 : 1);
    }
}
