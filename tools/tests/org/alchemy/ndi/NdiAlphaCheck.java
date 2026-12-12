/*
 * Kinseam test: NDI wants straight alpha; Kinseam's Spout frames may be premultiplied.
 * Run from the repo root after ./build.sh (needs a JDK 22+):
 *   javac -cp dist/Kinseam.jar -d /tmp/na tools/tests/org/alchemy/ndi/NdiAlphaCheck.java
 *   java -cp /tmp/na:dist/Kinseam.jar org.alchemy.ndi.NdiAlphaCheck
 */
package org.alchemy.ndi;

public class NdiAlphaCheck {

    static int fails;

    static void check(int got, int want, String what) {
        if (got != want) {
            fails++;
            System.out.println(String.format("FAIL: %s: got %08X, wanted %08X", what, got, want));
        }
    }

    public static void main(String[] args) {
        check(NdiFfm.straight(0x00000000), 0x00000000, "clear stays clear");
        check(NdiFfm.straight(0x00123456), 0x00000000, "alpha 0 drops stray colour");
        check(NdiFfm.straight(0xFF3366CC), 0xFF3366CC, "opaque unchanged");
        check(NdiFfm.straight(0x80008000), 0x8000FF00, "half-transparent green comes back full green");
        check(NdiFfm.straight(0x40102030), 0x404080BF, "quarter alpha scales by 255/64, rounded");
        check(NdiFfm.straight(0x10FF0000), 0x10FF0000, "over-bright premultiplied value clamps to 255");
        System.out.println(fails == 0 ? "NdiAlphaCheck OK" : "NdiAlphaCheck FAILED (" + fails + ")");
        System.exit(fails == 0 ? 0 : 1);
    }
}
