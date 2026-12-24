/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.util.prefs.Preferences;
import javax.swing.UIManager;

/**
 * Kinseam: the interface theme.
 *
 * "Celadon" (default) uses the colours of the Kinseam logo: a dark lacquer ground,
 * celadon green surfaces and gold for anything switched on. "Classic" is Alchemy's
 * original light grey. The theme is chosen in Settings and applies on restart.
 */
public final class AlcTheme {

    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/theme");
    /** true for the Celadon theme, false for Classic */
    public static final boolean CELADON = !"classic".equals(PREFS.get("theme", "celadon"));

    // ------------------------------------------------------ the logo palette
    public static final Color LACQUER = new Color(0x0F1613);
    public static final Color CELADON_GREEN = new Color(0x3B564A);
    public static final Color CRACKLE = new Color(0x86A898);
    public static final Color GOLD = new Color(0xDDB65C);
    public static final Color GOLD_LIGHT = new Color(0xF7E2A6);
    public static final Color BONE = new Color(0xE6ECE8);
    public static final Color MUTED = new Color(0xA7C2B4);
    /** Kintsugi accents beside the gold - for things that need their own colour
     *  (audio bands, song timeline marks, warnings) */
    public static final Color COPPER = new Color(0xC9844F);
    public static final Color JADE = new Color(0x6FB894);
    public static final Color SEAFOAM = new Color(0x8FC3C9);
    public static final Color CINNABAR = new Color(0xD0583F);
    /** Kinseam: a hot orange for "heaviest" - warm, but not the red kept for live, recording and danger */
    public static final Color EMBER = new Color(0xE8923A);
    /** The darkest surfaces: canvas surround, timeline wells */
    public static final Color WELL = new Color(0x111A16);
    public static final Color WELL_LIGHT = new Color(0x1A2620);

    // --------------------------------------------- interface colours (Celadon)
    private static final Color C_BG = new Color(0x17221D);
    private static final Color C_START = new Color(0x1F2E27);
    private static final Color C_END = new Color(0x16201B);
    private static final Color C_LINE = new Color(0x3B564A);
    private static final Color C_HIGHLIGHT = new Color(0x1C2A23);
    private static final Color C_BOX = new Color(0x2B3E35);

    private AlcTheme() {
    }

    private static String fontName;

    /**
     * The interface font: Noto Sans (bundled, so Kinseam looks the same on every computer)
     * on the Celadon theme, the system sans serif on Classic.
     */
    static java.awt.Font font(int style, float size) {
        if (fontName == null) {
            fontName = "SansSerif";
            if (CELADON) {
                try {
                    for (String f : new String[]{"NotoSans-Regular.ttf", "NotoSans-Bold.ttf"}) {
                        java.io.InputStream in = AlcTheme.class.getResourceAsStream("/org/alchemy/data/fonts/" + f);
                        if (in == null) {
                            continue;
                        }
                        java.awt.Font font = java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT, in);
                        in.close();
                        java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().registerFont(font);
                        fontName = font.getFamily();
                    }
                } catch (Exception e) {
                    fontName = "SansSerif";
                }
            }
        }
        return new java.awt.Font(fontName, style, Math.round(size));
    }

    static Color bg() {
        return CELADON ? C_BG : new Color(225, 225, 225);
    }

    static Color start() {
        return CELADON ? withAlpha(C_START, 245) : new Color(235, 235, 235, 240);
    }

    static Color end() {
        return CELADON ? withAlpha(C_END, 245) : new Color(215, 215, 215, 240);
    }

    static Color line() {
        return CELADON ? C_LINE : new Color(140, 140, 140);
    }

    static Color lineAlpha() {
        return CELADON ? withAlpha(C_LINE, 160) : new Color(140, 140, 140, 128);
    }

    static Color highlight() {
        return CELADON ? C_HIGHLIGHT : new Color(231, 231, 231);
    }

    static Color box() {
        return CELADON ? C_BOX : new Color(190, 190, 190);
    }

    /** Text on the interface */
    public static Color text() {
        return CELADON ? BONE : Color.BLACK;
    }

    /** Secondary text, outlines of controls */
    public static Color textDim() {
        return CELADON ? MUTED : Color.GRAY;
    }

    /** Something switched on or being dragged */
    public static Color accent() {
        return CELADON ? GOLD : Color.BLACK;
    }

    /** Good / busy / too much (meters, warnings) */
    public static Color good() {
        return CELADON ? JADE : new Color(0x3C9A4E);
    }

    public static Color warn() {
        return CELADON ? GOLD : new Color(0xD08A00);
    }

    /** Something to know about that is not wrong (no MIDI device yet): gold, never red */
    public static Color notice() {
        return warn();
    }

    /** Red: only for live, recording, destructive and real problems */
    public static Color bad() {
        return CELADON ? CINNABAR : new Color(0xC83020);
    }

    /** A field whose text isn't valid */
    public static Color fieldError() {
        return CELADON ? new Color(0x4A2019) : new Color(0xFFC8C8);
    }

    /** Text fields, spinners, slider wells */
    public static Color field() {
        return CELADON ? new Color(0x0E1512) : Color.WHITE;
    }

    private static Color withAlpha(Color c, int a) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), a);
    }

    /** Save the theme for the next start: "celadon" or "classic" */
    public static void choose(String name) {
        PREFS.put("theme", name);
    }

    public static String chosen() {
        return PREFS.get("theme", "celadon");
    }

    /**
     * Set up the look and feel. Celadon uses Nimbus with the logo palette, so every
     * window (Layers, Audio, Spout, Preferences, file dialogs) matches the toolbar.
     * @return true if the theme's look and feel was installed
     */
    static boolean installLookAndFeel() {
        if (!CELADON) {
            return false;
        }
        try {
            UIManager.put("control", C_BG);
            UIManager.put("info", C_START);
            UIManager.put("nimbusBase", new Color(0x24342C));
            UIManager.put("nimbusBlueGrey", C_LINE);
            UIManager.put("nimbusLightBackground", new Color(0x111A16));
            UIManager.put("nimbusSelectionBackground", CELADON_GREEN);
            UIManager.put("nimbusSelectedText", BONE);
            UIManager.put("nimbusFocus", GOLD);
            UIManager.put("nimbusOrange", GOLD);
            UIManager.put("nimbusGreen", CRACKLE);
            UIManager.put("nimbusInfoBlue", CELADON_GREEN);
            UIManager.put("nimbusAlertYellow", GOLD);
            UIManager.put("nimbusDisabledText", new Color(0x6E8579));
            UIManager.put("text", BONE);
            UIManager.put("menuText", BONE);
            UIManager.put("infoText", BONE);
            UIManager.put("textForeground", BONE);
            UIManager.put("textBackground", CELADON_GREEN);
            UIManager.put("textHighlight", CELADON_GREEN);
            UIManager.put("textHighlightText", BONE);
            UIManager.put("defaultFont", new javax.swing.plaf.FontUIResource(font(java.awt.Font.PLAIN, 12)));
            UIManager.setLookAndFeel("javax.swing.plaf.nimbus.NimbusLookAndFeel");
            // the menu bar: flat, same colour as the menus, bone text
            javax.swing.UIDefaults d = UIManager.getLookAndFeelDefaults();
            d.put("defaultFont", new javax.swing.plaf.FontUIResource(font(java.awt.Font.PLAIN, 12)));
            javax.swing.Painter<javax.swing.JComponent> flat = new javax.swing.Painter<javax.swing.JComponent>() {

                public void paint(java.awt.Graphics2D g, javax.swing.JComponent c, int w, int h) {
                    g.setColor(C_HIGHLIGHT);
                    g.fillRect(0, 0, w, h);
                }
            };
            javax.swing.Painter<javax.swing.JComponent> none = new javax.swing.Painter<javax.swing.JComponent>() {

                public void paint(java.awt.Graphics2D g, javax.swing.JComponent c, int w, int h) {
                }
            };
            d.put("MenuBar[Enabled].backgroundPainter", flat);
            d.put("MenuBar[Enabled].borderPainter", none);
            d.put("MenuBar:Menu[Enabled].textForeground", BONE);
            d.put("MenuBar:Menu[Selected].textForeground", GOLD_LIGHT);
            d.put("MenuBar:Menu[Disabled].textForeground", new Color(0x6E8579));
            // menu and list text (the menus, the Affect list) in bone white, as in the Properties box
            for (String k : new String[]{"MenuItem", "CheckBoxMenuItem", "RadioButtonMenuItem", "Menu"}) {
                for (String st : new String[]{"Enabled", "MouseOver", "Selected", "MouseOver+Selected", "Enabled+Selected"}) {
                    d.put(k + "[" + st + "].textForeground", BONE);
                }
                d.put(k + "[Disabled].textForeground", new Color(0x6E8579));
                d.put(k + ":MenuItemAccelerator[Enabled].textForeground", MUTED);
                d.put(k + ":MenuItemAccelerator[MouseOver].textForeground", BONE);
            }
            d.put("MenuItem.foreground", BONE);
            d.put("Menu.foreground", BONE);
            d.put("CheckBoxMenuItem.foreground", BONE);
            d.put("RadioButtonMenuItem.foreground", BONE);
            return true;
        } catch (Exception e) {
            System.err.println("Kinseam: Celadon theme unavailable, using the system look - " + e);
            return false;
        }
    }

    /**
     * Recolour an interface icon for the dark theme: its grey ink becomes bone
     * (or gold for the "on" / "pressed" versions); coloured pixels are left alone.
     */
    static Image tint(Image src, String name) {
        if (!CELADON || src == null || name == null) {
            return src;
        }
        String n = name.toLowerCase();
        // pictures that are content, not ink: leave them exactly as they are
        if (n.contains("about") || n.contains("kinseam-icon") || n.contains("alchemy-logo")
                || n.contains("cursor") || n.contains("color-picker")) {
            return src;
        }
        boolean active = n.contains("-on.") || n.contains("-down.") || n.contains("-on-") || n.contains("-down-");
        Color ink = active ? GOLD : BONE;
        int w = src.getWidth(null), h = src.getHeight(null);
        if (w <= 0 || h <= 0) {
            return src;
        }
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        out.getGraphics().drawImage(src, 0, 0, null);
        int bgR = C_HIGHLIGHT.getRed(), bgG = C_HIGHLIGHT.getGreen(), bgB = C_HIGHLIGHT.getBlue();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int p = out.getRGB(x, y);
                int a = p >>> 24;
                if (a == 0) {
                    continue;
                }
                int r = (p >> 16) & 255, g = (p >> 8) & 255, b = p & 255;
                int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
                if (max - min > 40) {
                    // Alchemy marked "on" and "hover" in green, cyan and blue: those become gold.
                    // Other colours (reds, oranges, swatches) are content: keep them.
                    float[] hsb = Color.RGBtoHSB(r, g, b, null);
                    float hue = hsb[0] * 360;
                    if (hue >= 95 && hue <= 232) {
                        float v = Math.min(1f, hsb[2] * 1.05f);
                        Color gold = active ? GOLD : GOLD_LIGHT;
                        int nr = Math.round(gold.getRed() * v), ng = Math.round(gold.getGreen() * v), nb = Math.round(gold.getBlue() * v);
                        out.setRGB(x, y, (a << 24) | (nr << 16) | (ng << 8) | nb);
                    }
                    continue;
                }
                // grey ink: dark -> ink colour, light -> the toolbar's own surface
                float l = max / 255f;
                int nr = Math.round(ink.getRed() * (1 - l) + bgR * l);
                int ng = Math.round(ink.getGreen() * (1 - l) + bgG * l);
                int nb = Math.round(ink.getBlue() * (1 - l) + bgB * l);
                out.setRGB(x, y, (a << 24) | (nr << 16) | (ng << 8) | nb);
            }
        }
        return out;
    }
}
