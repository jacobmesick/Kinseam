/*
 * This file is part of the Alchemy project - http://al.chemy.org
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.imageio.ImageIO;
import javax.swing.*;
import org.alchemy.core.AlcSubComboBox;
import org.alchemy.core.AlcTheme;

/**
 * Kinseam Texture Fill: the textures as a grid of small pictures - (none) first, + (add) last.
 * It is a view of the brush's (hidden) list, so MIDI, songs, presets and undo work as before.
 * Hover a picture for its name and a bigger preview.
 */
final class TextureGrid extends JPanel {

    private static final int CELL = 22, GAP = 2, PITCH = CELL + GAP;
    private static final Map<String, Image> THUMBS = new HashMap<String, Image>();
    private static final ExecutorService LOADER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Texture Fill thumbnails");
        t.setDaemon(true);
        return t;
    });

    private final AlcSubComboBox box;
    private final List<String> files;   // the brush's list of texture files (same order as the box, after (none))
    private final File folder;
    private final String title;
    private int hover = -1;

    TextureGrid(String title, AlcSubComboBox box, List<String> files, File folder) {
        this.title = title;
        this.box = box;
        this.files = files;
        this.folder = folder;
        setOpaque(false);
        ToolTipManager.sharedInstance().registerComponent(this);
        box.getComboBox().addActionListener(e -> repaint());
        MouseAdapter m = new MouseAdapter() {

            @Override
            public void mousePressed(MouseEvent e) {
                int i = cellAt(e.getX(), e.getY());
                if (i >= 0 && SwingUtilities.isLeftMouseButton(e)) {
                    box.selectByHand(i);   // the + cell opens the file chooser, as the list did
                    repaint();
                }
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                int i = cellAt(e.getX(), e.getY());
                if (i != hover) {
                    hover = i;
                    repaint();
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                hover = -1;
                repaint();
            }
        };
        addMouseListener(m);
        addMouseMotionListener(m);
        // make the pictures straight away, not on first sight
        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & java.awt.event.HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing()) {
                for (String f : files) {
                    thumb(f);
                }
            }
        });
    }

    private int count() {
        return files.size() + 2;   // (none), the files, +
    }

    private int columns() {
        Container p = getParent();
        int w = getWidth() > 0 ? getWidth() : (p != null && p.getWidth() > 0 ? p.getWidth() : 8 * PITCH);
        int fit = Math.max(1, (w - 2) / PITCH);
        return Math.min(count(), fit);
    }

    private int cellAt(int x, int y) {
        int top = labelHeight();
        if (y < top) {
            return -1;
        }
        int c = x / PITCH, r = (y - top) / PITCH;
        int cols = columns();
        if (c >= cols || x % PITCH >= CELL || (y - top) % PITCH >= CELL) {
            return -1;
        }
        int i = r * cols + c;
        return i < count() ? i : -1;
    }

    private int labelHeight() {
        return getFontMetrics(labelFont()).getHeight() + 1;
    }

    private Font labelFont() {
        Font f = UIManager.getFont("Label.font");
        return (f != null ? f : new Font(Font.SANS_SERIF, Font.PLAIN, 11)).deriveFont(10f);
    }

    @Override
    public Dimension getPreferredSize() {
        // wraps to the panel it is in (Properties); one long row in the top toolbar
        Container p = getParent();
        int avail = p != null && p.getWidth() > 0 && p.getWidth() < 600 ? p.getWidth() - 4 : count() * PITCH;
        int cols = Math.max(1, Math.min(count(), avail / PITCH));
        int rows = (count() + cols - 1) / cols;
        return new Dimension(cols * PITCH + 2, labelHeight() + rows * PITCH);
    }

    @Override
    public Dimension getMaximumSize() {
        return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
    }

    /** The preview opens to the left of the grid, never under the pointer (so it can't catch a click) */
    @Override
    public Point getToolTipLocation(MouseEvent e) {
        int i = cellAt(e.getX(), e.getY());
        int cols = columns();
        int y = i >= 0 ? labelHeight() + (i / cols) * PITCH : e.getY();
        boolean picture = i > 0 && i < count() - 1;
        return new Point(picture ? -160 : -330, y);
    }

    @Override
    public String getToolTipText(MouseEvent e) {
        int i = cellAt(e.getX(), e.getY());
        if (i < 0) {
            return box.getToolTipText();
        }
        if (i == 0) {
            return title + ": none";
        }
        if (i == count() - 1) {
            return "Add your own textures (PNG or JPG; a square image that repeats works best)";
        }
        String name = files.get(i - 1);
        File f = new File(folder, name);
        return "<html><b>" + TextureFill.labelOf(name) + "</b><br><img src='" + f.toURI() + "' width=128 height=128></html>";
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setFont(labelFont());
        g.setColor(AlcTheme.textDim());
        g.drawString(title, 1, g.getFontMetrics().getAscent());
        int top = labelHeight();
        int cols = columns(), sel = box.getComboBox().getSelectedIndex();
        for (int i = 0; i < count(); i++) {
            int x = (i % cols) * PITCH + 1, y = top + (i / cols) * PITCH;
            g.setColor(AlcTheme.WELL);
            g.fillRect(x, y, CELL, CELL);
            if (i == 0) {
                // none: an empty cell with a slash
                g.setColor(AlcTheme.textDim());
                g.drawLine(x + 5, y + CELL - 6, x + CELL - 6, y + 5);
            } else if (i == count() - 1) {
                g.setColor(AlcTheme.textDim());
                g.setStroke(new BasicStroke(1.6f));
                g.drawLine(x + CELL / 2, y + 6, x + CELL / 2, y + CELL - 6);
                g.drawLine(x + 6, y + CELL / 2, x + CELL - 6, y + CELL / 2);
                g.setStroke(new BasicStroke(1f));
            } else {
                Image t = thumb(files.get(i - 1));
                if (t != null) {
                    g.drawImage(t, x, y, null);
                }
            }
            if (i == sel) {
                g.setColor(AlcTheme.accent());
                g.setStroke(new BasicStroke(2f));
                g.drawRect(x, y, CELL - 1, CELL - 1);
                g.setStroke(new BasicStroke(1f));
            } else if (i == hover) {
                g.setColor(AlcTheme.text());
                g.drawRect(x, y, CELL - 1, CELL - 1);
            }
        }
        g.dispose();
    }

    /** The small picture, made in the background the first time it's needed */
    private Image thumb(final String name) {
        synchronized (THUMBS) {
            if (THUMBS.containsKey(name)) {
                return THUMBS.get(name);
            }
            THUMBS.put(name, null);   // being made
        }
        LOADER.submit(() -> {
            Image img = null;
            try {
                BufferedImage src = ImageIO.read(new File(folder, name));
                if (src != null) {
                    // averaged down in steps, so fine patterns read clearly at this size
                    BufferedImage cur = src;
                    int w = src.getWidth(), h = src.getHeight();
                    while (w / 2 >= CELL * 2 && h / 2 >= CELL * 2) {
                        w /= 2;
                        h /= 2;
                        BufferedImage half = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
                        Graphics2D hg = half.createGraphics();
                        hg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                        hg.drawImage(cur, 0, 0, w, h, null);
                        hg.dispose();
                        cur = half;
                    }
                    BufferedImage t = new BufferedImage(CELL, CELL, BufferedImage.TYPE_INT_RGB);
                    Graphics2D tg = t.createGraphics();
                    tg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                    tg.drawImage(cur, 0, 0, CELL, CELL, null);
                    tg.dispose();
                    img = t;
                }
            } catch (Exception ex) {
                // unreadable: the cell stays empty
            }
            synchronized (THUMBS) {
                THUMBS.put(name, img);
            }
            SwingUtilities.invokeLater(() -> {
                // the grid may sit inside a lent panel: repaint the whole window it's in
                Component root = SwingUtilities.getRoot(TextureGrid.this);
                if (root != null) {
                    root.repaint();
                }
                repaint();
            });
        });
        return null;
    }

    /** A file was added or replaced: make its picture again */
    static void forget(String name) {
        synchronized (THUMBS) {
            THUMBS.remove(name);
        }
    }
}
