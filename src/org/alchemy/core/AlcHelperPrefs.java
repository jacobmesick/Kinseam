/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.HashMap;
import java.util.Map;
import java.util.prefs.AbstractPreferences;
import java.util.prefs.Preferences;
import java.util.prefs.PreferencesFactory;

/**
 * Settings that are forgotten: for a Kinseam that works unseen beside the artist's own. On Windows settings live in the
 * registry wherever Kinseam is started from, so a helper would otherwise read and change the artist's.
 * Used with -Djava.util.prefs.PreferencesFactory=org.alchemy.core.AlcHelperPrefs
 */
public final class AlcHelperPrefs implements PreferencesFactory {

    private static final Preferences USER = new Node(null, ""), SYSTEM = new Node(null, "");

    public Preferences userRoot() {
        return USER;
    }

    public Preferences systemRoot() {
        return SYSTEM;
    }

    private static final class Node extends AbstractPreferences {

        private final Map<String, String> values = new HashMap<String, String>();
        private final Map<String, Node> children = new HashMap<String, Node>();

        Node(AbstractPreferences parent, String name) {
            super(parent, name);
        }

        protected void putSpi(String key, String value) {
            values.put(key, value);
        }

        protected String getSpi(String key) {
            return values.get(key);
        }

        protected void removeSpi(String key) {
            values.remove(key);
        }

        protected void removeNodeSpi() {
            values.clear();
        }

        protected String[] keysSpi() {
            return values.keySet().toArray(new String[0]);
        }

        protected String[] childrenNamesSpi() {
            return children.keySet().toArray(new String[0]);
        }

        protected AbstractPreferences childSpi(String name) {
            Node n = children.get(name);
            if (n == null || n.isRemoved()) {
                n = new Node(this, name);
                children.put(name, n);
            }
            return n;
        }

        protected void syncSpi() {
        }

        protected void flushSpi() {
        }
    }
}
