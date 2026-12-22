/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ListSelectionModel;
import javax.swing.Timer;

/** Session > Gesture Clips...: record drawings, fire them, learn a MIDI pad for each, set Size and Speed */
final class AlcClipsWindow extends JDialog {

    private static AlcClipsWindow window;
    private static final int THUMB = 48;
    private final DefaultListModel model = new DefaultListModel();
    private final JList list = new JList(model);
    private final JLabel status = new JLabel(" ");
    private final JButton record;
    private final Map<String, ImageIcon> thumbs = new HashMap<String, ImageIcon>();

    static void open() {
        if (window == null) {
            window = new AlcClipsWindow();
        }
        window.refresh(null);
        window.setVisible(true);
        window.toFront();
    }

    static void setShown(boolean show) {
        if (show) {
            open();
        } else if (window != null) {
            window.setVisible(false);
        }
    }

    /** The clip list changed somewhere else (a set was opened) */
    static void refreshIfOpen() {
        if (window != null) {
            window.refresh(null);
        }
    }

    private AlcClipsWindow() {
        super(Alchemy.window, "Gesture Clips", false);
        final AlcClips cl = AlcClips.get();
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setToolTipText("Double-click a clip to fire it in the middle of the canvas");
        list.setCellRenderer(new DefaultListCellRenderer() {

            @Override
            public Component getListCellRendererComponent(JList l, Object v, int i, boolean sel, boolean focus) {
                JLabel c = (JLabel) super.getListCellRendererComponent(l, v, i, sel, focus);
                String n = String.valueOf(v);
                c.setIcon(thumb(n));
                Integer id = AlcMidiMap.get().getBinding(AlcClips.MIDI_PREFIX + n);
                c.setText(id == null ? n : n + "   (pad " + AlcMidi.describe(id) + ")");
                return c;
            }
        });
        list.addMouseListener(new MouseAdapter() {

            @Override
            public void mouseReleased(MouseEvent e) {
                if (AlcTap.doubleTap(e)) {   // (on release: a pen's tap sends no click)
                    fireSelected();
                }
            }
        });
        JScrollPane scroll = new JScrollPane(list);
        scroll.setPreferredSize(new java.awt.Dimension(280, 260));

        record = button("Record", "Record a clip: draw it, then press Stop and name it", new Runnable() {

            public void run() {
                toggleRecord();
            }
        });
        JPanel buttons = new JPanel(new GridLayout(0, 1, 4, 4));
        buttons.add(record);
        buttons.add(button("Fire", "Draw the selected clip in the middle of the canvas (a pad fires it at the pen)", new Runnable() {

            public void run() {
                fireSelected();
            }
        }));
        buttons.add(button("Learn MIDI", "Press a pad or key on your controller to fire the selected clip at the pen", new Runnable() {

            public void run() {
                String n = selected();
                if (n != null) {
                    AlcMidiMap.get().learn(AlcClips.MIDI_PREFIX + n, list);
                }
            }
        }));
        buttons.add(button("Rename...", "Give the selected clip another name (its pad stays)", new Runnable() {

            public void run() {
                String n = selected();
                if (n == null) {
                    return;
                }
                String to = (String) JOptionPane.showInputDialog(AlcClipsWindow.this, "New name:", "Rename clip",
                        JOptionPane.PLAIN_MESSAGE, null, null, n);
                if (to != null && to.trim().length() > 0) {
                    try {
                        cl.rename(n, to);
                        refresh(AlcClip.safe(to));
                    } catch (Exception ex) {
                        JOptionPane.showMessageDialog(AlcClipsWindow.this, ex.getMessage(), "Rename clip", JOptionPane.WARNING_MESSAGE);
                    }
                }
            }
        }));
        buttons.add(button("Delete", "Delete the selected clip file", new Runnable() {

            public void run() {
                String n = selected();
                if (n != null && JOptionPane.showConfirmDialog(AlcClipsWindow.this, "Delete the clip \"" + n + "\"?",
                        "Delete clip", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                    cl.delete(n);
                    refresh(null);
                }
            }
        }));
        JPanel right = new JPanel(new BorderLayout());
        right.add(buttons, BorderLayout.NORTH);

        JPanel sliders = new JPanel(new GridLayout(0, 1, 0, 6));
        sliders.add(cl.sizeSlider());
        sliders.add(cl.speedSlider());
        JLabel tip = new JLabel("<html>Speed all the way up = instant. Right-click a slider to learn a MIDI knob.</html>");
        tip.setFont(tip.getFont().deriveFont(11f));
        sliders.add(tip);

        JPanel main = new JPanel(new BorderLayout(8, 8));
        main.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        main.add(scroll, BorderLayout.CENTER);
        main.add(right, BorderLayout.EAST);
        JPanel south = new JPanel(new BorderLayout(4, 6));
        south.add(sliders, BorderLayout.CENTER);
        south.add(status, BorderLayout.SOUTH);
        main.add(south, BorderLayout.SOUTH);
        setContentPane(main);
        pack();
        setLocationRelativeTo(Alchemy.window);
        cl.addListener(new Runnable() {

            public void run() {
                if (isVisible()) {
                    refresh(selected());
                }
            }
        });
        new Timer(200, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (isVisible()) {
                    status.setText(cl.status());
                    record.setText(cl.isRecording() ? "Stop" : "Record");
                }
            }
        }).start();
    }

    private static JButton button(String text, String tip, final Runnable r) {
        JButton b = new JButton(text);
        b.setToolTipText(tip);
        b.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                r.run();
            }
        });
        return b;
    }

    private String selected() {
        Object o = list.getSelectedValue();
        return o == null ? null : String.valueOf(o);
    }

    private void toggleRecord() {
        AlcClips cl = AlcClips.get();
        if (!cl.isRecording()) {
            cl.startRecording();
            status.setText(cl.status());
            record.setText("Stop");
            return;
        }
        String n = cl.freeName("Clip");
        while (true) {
            n = (String) JOptionPane.showInputDialog(this, "Name for this clip:", "Save clip", JOptionPane.PLAIN_MESSAGE,
                    null, null, n);
            if (n == null || n.trim().length() == 0 || !AlcClips.exists(n)) {
                break;
            }
            int ans = JOptionPane.showConfirmDialog(this, "There is already a clip called " + AlcClip.safe(n) + ". Replace it?",
                    "Save clip", JOptionPane.YES_NO_CANCEL_OPTION);
            if (ans == JOptionPane.YES_OPTION) {
                break;
            } else if (ans != JOptionPane.NO_OPTION) {
                n = null;   // cancel: nothing saved
                break;
            }
        }
        try {
            if (n == null || n.trim().length() == 0) {
                cl.stopRecording(null);   // cancelled: nothing saved
                return;
            }
            AlcClip c = cl.stopRecording(n);
            if (c == null) {
                JOptionPane.showMessageDialog(this, "Nothing was drawn, so no clip was saved.", "Save clip", JOptionPane.INFORMATION_MESSAGE);
            } else {
                thumbs.remove(c.name);
                refresh(c.name);
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Save clip", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void fireSelected() {
        String n = selected();
        if (n == null) {
            return;
        }
        AlcCanvas c = Alchemy.canvas;
        try {
            AlcClips cl = AlcClips.get();
            cl.fire(n, c.getWidth() / 2f, c.getHeight() / 2f, cl.getSize(), cl.getSpeed());
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Clip", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void refresh(String select) {
        Object keep = select != null ? select : list.getSelectedValue();
        model.clear();
        for (String n : AlcClip.names()) {
            model.addElement(n);
        }
        if (keep != null) {
            list.setSelectedValue(keep, true);
        }
        status.setText(AlcClips.get().status());
    }

    /** A small picture of the clip: its finished shapes, or its pen paths */
    private ImageIcon thumb(String name) {
        ImageIcon ic = thumbs.get(name);
        if (ic != null) {
            return ic;
        }
        BufferedImage img = new BufferedImage(THUMB, THUMB, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(20, 20, 20));
        g.fillRect(0, 0, THUMB, THUMB);
        try {
            AlcClip c = AlcClip.load(name);
            GeneralPath all = new GeneralPath();
            for (AlcClip.Stroke s : c.strokes) {
                boolean first = true;
                for (AlcClip.Pen p : s.pens) {
                    if (first) {
                        all.moveTo(p.x, p.y);
                        first = false;
                    } else {
                        all.lineTo(p.x, p.y);
                    }
                }
            }
            Rectangle2D b = all.getBounds2D();
            double k = (THUMB - 8) / Math.max(1, Math.max(b.getWidth(), b.getHeight()));
            AffineTransform t = AffineTransform.getTranslateInstance(THUMB / 2.0, THUMB / 2.0);
            t.scale(k, k);
            t.translate(-b.getCenterX(), -b.getCenterY());
            g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            if (!c.stills.isEmpty()) {
                for (AlcClip.Still s : c.stills) {
                    g.setColor(new Color(s.color | 0xff000000));
                    GeneralPath p = new GeneralPath(s.path);
                    p.transform(t);
                    if (s.style == AlcConstants.STYLE_FILL) {
                        g.fill(p);
                    } else {
                        g.draw(p);
                    }
                }
            } else {
                g.setColor(c.strokes.isEmpty() ? Color.GRAY : new Color(c.strokes.get(0).color | 0xff000000));
                g.draw(t.createTransformedShape(all));
            }
        } catch (Exception ex) {
            g.setColor(Color.GRAY);
            g.drawString("?", THUMB / 2 - 3, THUMB / 2 + 4);
        }
        g.dispose();
        ic = new ImageIcon(img);
        thumbs.put(name, ic);
        return ic;
    }
}
