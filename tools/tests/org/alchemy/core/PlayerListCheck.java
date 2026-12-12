/*
 * Kinseam test: the Player's song order (arrange, next with skip and loop, move).
 * Run from the repo root after ./build.sh:
 *   javac -cp dist/Kinseam.jar -d /tmp/pl tools/tests/org/alchemy/core/PlayerListCheck.java
 *   java -cp /tmp/pl:dist/Kinseam.jar org.alchemy.core.PlayerListCheck
 */
package org.alchemy.core;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class PlayerListCheck {

    static int fails;

    static void check(boolean ok, String what) {
        if (!ok) {
            fails++;
            System.out.println("FAIL: " + what);
        }
    }

    static List<String> l(String... s) {
        return Arrays.asList(s);
    }

    static Set<String> s(String... s) {
        return new HashSet<String>(Arrays.asList(s));
    }

    static boolean eq(Object a, Object b) {
        return a == null ? b == null : a.equals(b);
    }

    public static void main(String[] a) {
        check(AlcPlayerList.arrange(l("c", "a", "x"), l("a", "b", "c")).equals(l("c", "a", "b")), "arrange keeps order, drops gone, adds new");
        check(AlcPlayerList.arrange(Collections.<String>emptyList(), l("a", "b")).equals(l("a", "b")), "arrange from nothing");
        check(AlcPlayerList.arrange(l("a", "a"), l("a")).equals(l("a")), "arrange drops duplicates");
        List<String> abc = l("a", "b", "c");
        check(eq(AlcPlayerList.next(abc, s(), null, false), "a"), "next from nothing is the first");
        check(eq(AlcPlayerList.next(abc, s(), "a", false), "b"), "next after a is b");
        check(eq(AlcPlayerList.next(abc, s("b"), "a", false), "c"), "next skips b");
        check(eq(AlcPlayerList.next(abc, s(), "c", false), null), "no next after the last without loop");
        check(eq(AlcPlayerList.next(abc, s(), "c", true), "a"), "loop goes to the top");
        check(eq(AlcPlayerList.next(abc, s("a", "b", "c"), "a", true), null), "all skipped: nothing");
        check(eq(AlcPlayerList.next(l("a"), s(), "a", true), "a"), "loop with one song plays it again");
        check(eq(AlcPlayerList.next(l("a", "b"), s(), "zz", false), "a"), "unknown current: the first");
        check(eq(AlcPlayerList.next(Collections.<String>emptyList(), s(), null, true), null), "empty list: nothing");
        check(AlcPlayerList.move(abc, 0, 2).equals(l("b", "c", "a")), "move first to last");
        check(AlcPlayerList.move(abc, 2, 0).equals(l("c", "a", "b")), "move last to first");
        check(AlcPlayerList.move(abc, 5, 0).equals(abc), "move out of range: unchanged");
        check(AlcPlayerList.split(AlcPlayerList.join(l("a", "b c"))).equals(l("a", "b c")), "join and split");
        check(AlcPlayerList.split(null).isEmpty() && AlcPlayerList.split("").isEmpty(), "split of nothing is empty");
        System.out.println(fails == 0 ? "PlayerListCheck OK" : "PlayerListCheck FAIL " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
