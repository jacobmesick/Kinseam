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
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.BorderFactory;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;

/** Options for the built-in Spout output (Kinseam). */
class AlcSpoutPanel extends AlcPanelDialog {

    private final AlcSpout spout = AlcSpout.get();
    private final JLabel status = new JLabel(" ");
    private final JLabel ndiStatus = new JLabel(" ");
    private JCheckBox ndiBox;
    private final Timer refresh;

    AlcSpoutPanel(java.awt.Frame owner) {
        super(owner, AlcSpout.outputName(), "spout");
        AlcWindowMemory.remember(this, "spout");
        setResizable(false);
        JPanel p = new JPanel(new GridBagLayout());
        p.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(3, 3, 3, 3);
        c.anchor = GridBagConstraints.WEST;
        c.gridx = 0;
        int row = 0;

        final JCheckBox transparent = new JCheckBox("Transparent - send only the drawing, no background", spout.isTransparent());
        transparent.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                spout.setTransparent(transparent.isSelected());
            }
        });
        c.gridy = row++;
        p.add(transparent, c);

        final JCheckBox premult = new JCheckBox("Premultiplied alpha (on for Resolume)", spout.isPremultiply());
        premult.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                spout.setPremultiply(premult.isSelected());
            }
        });
        c.gridy = row++;
        p.add(premult, c);

        final JCheckBox hd = new JCheckBox("Always 1920x1080 (canvas fitted inside)", spout.isHd());
        hd.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                spout.setHd(hd.isSelected());
            }
        });
        c.gridy = row++;
        p.add(hd, c);

        JPanel fpsRow = new JPanel(new BorderLayout(8, 0));
        final JLabel fpsLabel = new JLabel("FPS " + spout.getFps());
        final JSlider fps = new JSlider(5, 60, spout.getFps());
        fps.setPreferredSize(new Dimension(220, fps.getPreferredSize().height));
        fps.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                spout.setFps(fps.getValue());
                fpsLabel.setText("FPS " + fps.getValue());
            }
        });
        fpsRow.add(fpsLabel, BorderLayout.WEST);
        fpsRow.add(fps, BorderLayout.CENTER);
        c.gridy = row++;
        p.add(fpsRow, c);

        status.setFont(status.getFont().deriveFont(Font.PLAIN, 11f));
        c.gridy = row++;
        p.add(status, c);

        if (Alchemy.OS == AlcConstants.OS_MAC) {
            final JCheckBox flip = new JCheckBox("Flip vertically (if Resolume shows Kinseam upside down)", spout.isFlip());
            flip.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    spout.setFlip(flip.isSelected());
                }
            });
            c.gridy = row++;
            p.add(flip, c);
        }

        // ---------------- Kinseam: NDI, a second output (network, or apps that take NDI)
        final AlcNdi ndi = AlcNdi.get();
        c.gridy = row++;
        p.add(new javax.swing.JSeparator(), c);
        ndiBox = new JCheckBox("Also send NDI - to other computers, or apps that take NDI", ndi.isOn());
        ndiBox.setToolTipText("Sends the same picture over NDI as \"<this computer> (" + AlcSpout.SENDER_NAME
                + ")\". Uses some processor time while on. Needs the free NDI Tools (ndi.video).");
        ndiBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (!ndi.setOn(ndiBox.isSelected())) {
                    ndiBox.setSelected(false);
                }
                ndiStatus.setText("NDI: " + ndi.getStatus());
            }
        });
        c.gridy = row++;
        p.add(ndiBox, c);
        ndiStatus.setFont(ndiStatus.getFont().deriveFont(Font.PLAIN, 11f));
        c.gridy = row++;
        p.add(ndiStatus, c);
        javax.swing.JLabel tm = new javax.swing.JLabel("NDI\u00AE is a registered trademark of Vizrt NDI AB.");
        tm.setFont(tm.getFont().deriveFont(Font.PLAIN, 10f));
        tm.setForeground(java.awt.Color.GRAY);
        c.gridy = row++;
        p.add(tm, c);

        // Spout input on Windows, Syphon input on the Mac (Linux has neither, but the list stays empty)
        {
            // ---------------- Kinseam: Spout/Syphon input (draw over live video)
            final AlcSpoutIn in = AlcSpoutIn.get();
            c.gridy = row++;
            p.add(new javax.swing.JSeparator(), c);
            c.gridy = row++;
            javax.swing.JLabel inTitle = new javax.swing.JLabel("Input - draw over live video from another app");
            inTitle.setFont(inTitle.getFont().deriveFont(Font.BOLD));
            p.add(inTitle, c);
            final javax.swing.JComboBox<String> senders = new javax.swing.JComboBox<String>();
            senders.setEditable(true);
            senders.setPrototypeDisplayValue("Resolume Arena output - long name");
            final Runnable fill = new Runnable() {

                public void run() {
                    String keep = in.getSenderWanted();
                    senders.removeAllItems();
                    senders.addItem("(active sender)");
                    for (String n : in.listSenders()) {
                        if (n != null && n.length() > 0) {
                            senders.addItem(n);
                        }
                    }
                    senders.setSelectedItem(keep.length() == 0 ? "(active sender)" : keep);
                }
            };
            fill.run();
            senders.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    Object o = senders.getSelectedItem();
                    String n = o == null || "(active sender)".equals(o) ? "" : o.toString().trim();
                    if (!n.equals(in.getSenderWanted())) {
                        in.setSender(n);
                    }
                }
            });
            javax.swing.JButton refreshList = new javax.swing.JButton("Refresh");
            refreshList.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    fill.run();
                }
            });
            JPanel senderRow = new JPanel(new BorderLayout(6, 0));
            senderRow.add(new javax.swing.JLabel("Sender"), BorderLayout.WEST);
            senderRow.add(senders, BorderLayout.CENTER);
            senderRow.add(refreshList, BorderLayout.EAST);
            final JCheckBox receive = new JCheckBox("Show this sender behind the canvas", in.isRunning());
            receive.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    if (receive.isSelected()) {
                        if (AlcSpout.SENDER_NAME.equalsIgnoreCase(in.getSenderWanted())
                                || in.getSenderWanted().toLowerCase().startsWith(AlcSpout.SENDER_NAME.toLowerCase() + " - ")) {
                            javax.swing.JOptionPane.showMessageDialog(AlcSpoutPanel.this,
                                    "That is Kinseam's own output - receiving it makes a video feedback loop.\n"
                                    + "It can look wild; turn Transparent on above to stop it growing.",
                                    AlcSpoutIn.word() + " input", javax.swing.JOptionPane.INFORMATION_MESSAGE);
                        }
                        if (!in.start()) {
                            receive.setSelected(false);
                        }
                    } else {
                        in.stop();
                    }
                }
            });
            c.gridy = row++;
            p.add(receive, c);
            c.gridy = row++;
            c.fill = GridBagConstraints.HORIZONTAL;
            p.add(senderRow, c);
            c.fill = GridBagConstraints.NONE;
            final javax.swing.JLabel inStatus = new javax.swing.JLabel(" ");
            inStatus.setFont(inStatus.getFont().deriveFont(Font.PLAIN, 11f));
            c.gridy = row++;
            p.add(inStatus, c);
            new Timer(300, new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    if (isUp()) {
                        inStatus.setText("Input: " + in.getStatus());
                        receive.setSelected(in.isRunning());
                    }
                }
            }).start();
        }

        getContentPane().add(p);
        pack();
        refresh = new Timer(250, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                status.setText(AlcSpout.outputName() + ": " + spout.getStatus());
                ndiStatus.setText("NDI: " + AlcNdi.get().getStatus());
                ndiBox.setSelected(AlcNdi.get().isOn());
            }
        });
        addWindowListener(new WindowAdapter() {

            @Override
            public void windowClosing(WindowEvent e) {
                refresh.stop();
            }
        });
    }

    void open() {
        AlcWindowMemory.place(this, "spout", false);   // Kinseam: where it was last time
        setVisible(true);
        refresh.start();
    }
}
