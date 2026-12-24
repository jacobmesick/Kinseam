/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import javax.swing.JComponent;

/**
 * Kinseam: a greyed-out control says why on hover ("Load a session first"), and gets its own
 * tooltip back when it is on again. Register the reason once with when(); after that the usual
 * setEnabled() calls are enough. set() changes the reason and the state together.
 */
final class AlcWhy {

    private static final String WHY = "kinseam.why", OWN = "kinseam.why.own", HOOKED = "kinseam.why.hooked";

    private AlcWhy() {
    }

    /** Say why whenever the control is greyed out. */
    static void when(final JComponent c, String why) {
        c.putClientProperty(WHY, why);
        if (c.getClientProperty(HOOKED) == null) {
            c.putClientProperty(HOOKED, Boolean.TRUE);
            c.addPropertyChangeListener("enabled", e -> apply(c));
        }
        apply(c);
    }

    /** On or off, and when off, this reason. */
    static void set(JComponent c, boolean on, String why) {
        if (!on) {
            when(c, why);
        }
        c.setEnabled(on);
        if (c.getClientProperty(HOOKED) != null) {
            apply(c);   // the reason may change while the state does not
        }
    }

    /** Why the control is greyed out, or null (it is on, or no reason was given) */
    static String reason(JComponent c) {
        return c.isEnabled() ? null : (String) c.getClientProperty(WHY);
    }

    private static void apply(JComponent c) {
        String why = (String) c.getClientProperty(WHY);
        if (!c.isEnabled()) {
            String t = c.getToolTipText();
            if (c.getClientProperty(OWN) == null) {
                c.putClientProperty(OWN, t == null ? "" : t);
            }
            c.setToolTipText(why);
        } else {
            Object own = c.getClientProperty(OWN);
            if (own != null) {
                c.putClientProperty(OWN, null);
                c.setToolTipText(((String) own).length() == 0 ? null : (String) own);
            }
        }
    }
}
