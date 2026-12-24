package org.alchemy.core;

import javax.swing.JButton;

/** Stage Lock: guarded controls grey out and say why, actions are refused with a note, and unlocking puts things back. */
public class StageLockCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) {
        JButton quit = new JButton("Exit");
        quit.setToolTipText("Close Kinseam");
        JButton unload = new JButton("Unload Session");
        unload.setEnabled(false);                          // nothing loaded: off before the lock
        JButton later = new JButton("Next Page");
        later.setEnabled(false);
        AlcStageLock.guard(quit);
        AlcStageLock.guard(unload);
        AlcStageLock.guard(later);

        need(!AlcStageLock.isOn(), "Kinseam starts unlocked");
        need(!AlcStageLock.blocks("Exit"), "unlocked: nothing is blocked");
        need(quit.isEnabled(), "unlocked: guarded controls are untouched");

        int notes = AlcNote.count;
        AlcStageLock.set(true);
        need(AlcStageLock.isOn(), "locked");
        need(!quit.isEnabled() && AlcStageLock.WHY.equals(quit.getToolTipText()),
                "locked: Exit is greyed out and says why: " + quit.getToolTipText());
        need(AlcStageLock.blocks("Exit"), "locked: Exit is refused");
        need(AlcNote.count == notes + 1 && AlcNote.lastText.contains("Stage Lock"),
                "the refusal is a note, not a question: " + AlcNote.lastText);

        later.setEnabled(true);                            // a session loaded while locked turns Next Page on

        AlcStageLock.set(false);
        need(!AlcStageLock.isOn() && !AlcStageLock.blocks("Exit"), "unlocked again: nothing is blocked");
        need(quit.isEnabled() && "Close Kinseam".equals(quit.getToolTipText()), "Exit is back on with its own tooltip");
        need(!unload.isEnabled(), "a control that was off before the lock stays off");
        need(later.isEnabled(), "a control turned on while locked stays on");

        AlcStageLock.toggle();
        need(AlcStageLock.isOn(), "toggle locks");
        AlcStageLock.toggle();
        need(!AlcStageLock.isOn(), "toggle unlocks");

        if (fails > 0) {
            System.out.println(fails + " FAILED");
            System.exit(1);
        }
        System.out.println("STAGE LOCK OK");
    }
}
