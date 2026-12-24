package org.alchemy.core;

/** LIVE and REC: shown only while something is sent or recorded, and big enough to read across a room */
public class OnAirCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) {
        need(AlcOnAir.liveWhat(false, false) == null, "nothing sent: no LIVE");
        need("Spout".equals(AlcOnAir.liveWhat(true, false)), "Spout sending: LIVE names Spout");
        need("NDI".equals(AlcOnAir.liveWhat(false, true)), "NDI sending: LIVE names NDI");
        need("Spout and NDI".equals(AlcOnAir.liveWhat(true, true)), "both: names both");

        AlcBadge b = new AlcBadge("LIVE", AlcBadge.LIVE);
        need(b.getFont().getSize() >= 15 && b.getFont().isBold(), "big bold letters: " + b.getFont());
        need(b.getPreferredSize().height >= 24, "a tall badge: " + b.getPreferredSize());
        need(b.getForeground().equals(java.awt.Color.WHITE), "white on red");
        need(!b.isOpaque(), "paints its own rounded pill");

        javax.swing.JLabel live = AlcOnAir.live();
        need(!live.isVisible(), "the LIVE badge hides while nothing is sent");

        if (fails > 0) {
            System.out.println(fails + " FAILED");
            System.exit(1);
        }
        System.out.println("ON AIR OK");
    }
}
