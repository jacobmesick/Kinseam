/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;

/**
 * Kinseam: the picture a node brush will have in the brush list, as it is now, saved or not. It is drawn a moment
 * after the last change, and only while the whole brush is on show and drawing has time to spare.
 */
final class AlcNodePicture extends JPanel {

    /** the brush it is a picture of */
    interface Of {

        AlcRecipe brush();

        String variation();

        /** draw the list's pictures again */
        void update();
    }

    private static final int WAIT_MS = 700;
    /** one that takes longer is drawn only when asked: it would hold up the drawing */
    static final int SLOW_MS = 80;
    /** the brush as it was when it was opened: the picture in the list is of that one */
    private String saved;
    private int took;
    private Of of;
    private BufferedImage picture;
    private boolean wanted, stale = true;
    private final JLabel words = new JLabel(" ");
    private final JButton update = new JButton("Update picture");
    private final Timer soon = new Timer(WAIT_MS, new ActionListener() {

        public void actionPerformed(ActionEvent e) {
            draw();
        }
    });

    AlcNodePicture() {
        super(new BorderLayout(0, 3));
        setBorder(BorderFactory.createEmptyBorder(0, 2, 4, 2));
        soon.setRepeats(false);
        addMouseListener(new java.awt.event.MouseAdapter() {

            @Override
            public void mousePressed(java.awt.event.MouseEvent e) {
                if (stale) {
                    draw();
                }
            }
        });
        add(new JComponent() {

            @Override
            public Dimension getPreferredSize() {
                int w = AlcNodePicture.this.getParent() == null ? 0 : AlcNodePicture.this.getParent().getWidth();
                return new Dimension(200, Math.max(40, Math.min(80, (w < 20 ? 240 : w) / 4)));
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                RoundRectangle2D box = new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 10, 10);
                g2.setColor(AlcBrushPictures.BG);
                g2.fill(box);
                if (picture != null) {
                    double k = Math.min(getWidth() / (double) AlcBrushPictures.W, getHeight() / (double) AlcBrushPictures.H);
                    int w = (int) (AlcBrushPictures.W * k), h = (int) (AlcBrushPictures.H * k);
                    g2.drawImage(picture, (getWidth() - w) / 2, (getHeight() - h) / 2, w, h, null);
                }
                g2.dispose();
            }
        }, BorderLayout.CENTER);
        JPanel under = new JPanel(new BorderLayout(4, 0));
        words.setFont(AlcNodeSkin.SMALL);
        words.setMinimumSize(new Dimension(10, 10));
        under.add(words, BorderLayout.CENTER);
        update.setFont(AlcNodeSkin.SMALL);
        update.setMargin(new java.awt.Insets(2, 6, 2, 6));
        update.setToolTipText("Give the brush list this picture. It is drawn from the brush as saved");
        update.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (of != null) {
                    of.update();
                    say();
                }
            }
        });
        under.add(update, BorderLayout.EAST);
        add(under, BorderLayout.SOUTH);
        say();
    }

    void of(Of o) {
        of = o;
    }

    /** Another brush, or another variation of it: the list has its picture */
    void another() {
        boolean on = of != null && of.brush() != null;
        picture = on ? AlcBrushPictures.get(of.brush().name, of.variation()) : null;
        saved = on ? of.brush().write() : null;
        took = 0;
        say();
        repaint();
        changed();
    }

    /** The brush draws another way now */
    void changed() {
        stale = true;
        if (wanted && took > SLOW_MS) {
            say();
        } else if (wanted) {
            soon.restart();
        }
    }

    /** Is it on show? */
    void wanted(boolean on) {
        if (on && !wanted && stale && took <= SLOW_MS) {
            soon.restart();
        }
        wanted = on;
        if (!on) {
            soon.stop();
        }
    }

    BufferedImage picture() {
        return picture;
    }

    private void say() {
        AlcRecipe r = of == null ? null : of.brush();
        boolean has = r != null && AlcBrushPictures.has(r.name, of.variation());
        words.setText(stale && took > SLOW_MS ? "Click to draw it again" : has ? "In the brush list" : "For the brush list");
        words.setToolTipText(words.getText());
    }

    void draw() {
        if (of == null || of.brush() == null || !wanted || !isShowing()) {
            return;
        }
        if (AlcPerf.getMsPerRender() > AlcNodeView.SLOW_MS) {
            soon.restart();   // drawing comes first: until then, the one the list has
            if (picture == null) {
                picture = AlcBrushPictures.get(of.brush().name, of.variation());
                repaint();
            }
            return;
        }
        if (picture != null && of.brush().write().equals(saved)) {
            stale = false;
            say();
            return;
        }
        long from = System.nanoTime();
        AlcModule lab = AlcBrushPictures.lab();
        BufferedImage im = lab == null ? null : AlcBrushPictures.render(lab, of.brush().copy());
        picture = im == null ? AlcBrushPictures.get(of.brush().name, of.variation()) : im;
        saved = null;
        took = (int) ((System.nanoTime() - from) / 1000000);
        stale = false;
        say();
        repaint();
    }
}
