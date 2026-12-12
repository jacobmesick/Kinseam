/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - the Player's song order
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** The Player's song order: song file names, kept in the order the VJ arranged them */
final class AlcPlayerList {

    private AlcPlayerList() {
    }

    /** The saved order, without songs that are gone, with new songs at the end (folder order) */
    static List<String> arrange(List<String> saved, List<String> folder) {
        Set<String> there = new LinkedHashSet<String>(folder);
        LinkedHashSet<String> out = new LinkedHashSet<String>();
        for (String n : saved) {
            if (there.contains(n)) {
                out.add(n);
            }
        }
        out.addAll(folder);
        return new ArrayList<String>(out);
    }

    /** The next song to play after current (skipped songs passed over), or null */
    static String next(List<String> order, Set<String> skipped, String current, boolean loop) {
        int at = current == null ? -1 : order.indexOf(current);
        for (int i = at + 1; i < order.size(); i++) {
            if (!skipped.contains(order.get(i))) {
                return order.get(i);
            }
        }
        if (!loop && at >= 0) {
            return null;
        }
        for (int i = 0; i <= Math.min(at, order.size() - 1); i++) {
            if (!skipped.contains(order.get(i))) {
                return order.get(i);
            }
        }
        return null;
    }

    /** A copy with the song at 'from' moved to index 'to' */
    static List<String> move(List<String> order, int from, int to) {
        List<String> out = new ArrayList<String>(order);
        if (from < 0 || from >= out.size() || to < 0 || to >= out.size()) {
            return out;
        }
        out.add(to, out.remove(from));
        return out;
    }

    static String join(List<String> names) {
        StringBuilder b = new StringBuilder();
        for (String n : names) {
            if (b.length() > 0) {
                b.append('\n');
            }
            b.append(n);
        }
        return b.toString();
    }

    static List<String> split(String s) {
        List<String> out = new ArrayList<String>();
        if (s == null) {
            return out;
        }
        for (String n : s.split("\n")) {
            if (n.length() > 0) {
                out.add(n);
            }
        }
        return out;
    }
}
