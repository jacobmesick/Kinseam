/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 * 
 *  Copyright (c) 2007-2010 Karl D.D. Willis
 * 
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 * 
 *  Alchemy is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 * 
 *  You should have received a copy of the GNU General Public License
 *  along with Alchemy.  If not, see <http://www.gnu.org/licenses/>.
 * 
 */
package org.alchemy.core;

import java.awt.*;
import java.awt.event.*;
import javax.swing.*;

/**
 * A 'section' added to the subtoolbar by a module<br>
 * Contaning subbuttons, subsliders, sublabels etc...
 * 
 */
public class AlcToolBarSubSection {

    private final AlcModule module;
    /** The top panel added to the subtoolbar */
    final JPanel panel;
    /** The content panel that can be shown/hidden */
    private final JPanel contentPanel;
    /** Reference to this */
    private final AlcToolBarSubSection me;
    /** Full width of the content even when it is hidden */
    private int contentWidth;
    /** Arrow to show when the section is hidden */
    private ImageIcon arrow = AlcUtil.getImageIcon("sub-section-arrow.png");
    /** The clickable title button to hide/show the content */
    private AlcSubButton titleButton;
    private final int titleButtonWidth;

    /** Kinseam: every section, so presets can find a module's controls */
    private static final java.util.List<AlcToolBarSubSection> ALL = new java.util.concurrent.CopyOnWriteArrayList<AlcToolBarSubSection>();

    static AlcToolBarSubSection forModule(AlcModule m) {
        for (AlcToolBarSubSection s : ALL) {
            if (s.module == m) {
                return s;
            }
        }
        return null;
    }

    static java.util.List<AlcToolBarSubSection> all() {
        return ALL;
    }

    AlcModule getModule() {
        return module;
    }

    /** Kinseam: the controls in the order they were added - they may be on loan to the Brushes panel */
    private final java.util.List<Component> controls = new java.util.ArrayList<Component>();

    /** The controls in this section */
    Component[] getControls() {
        return controls.toArray(new Component[controls.size()]);
    }

    /**
     * Kinseam Dashboard: a control with this client property set (to Boolean.TRUE) is one of the brush's live
     * controls; the Properties panel shows those first, larger, above the rest.
     */
    public static final String DASHBOARD = "kinseam.dashboard";
    /** the toolbar's slider size (the Dashboard's is larger) */
    static final int TRACK_W = 75, TRACK_H = 15;
    private boolean inPanel;
    private final java.util.List<Runnable> placement = new java.util.ArrayList<Runnable>();

    /** Kinseam: true while the Properties panel shows this section's controls (not the toolbar) */
    public boolean isInPanel() {
        return inPanel;
    }

    /** Kinseam: run when the controls move between the toolbar and the Properties panel */
    public void onPlacement(Runnable r) {
        placement.add(r);
    }

    void setInPanel(boolean on) {
        if (on == inPanel) {
            return;
        }
        inPanel = on;
        for (Runnable r : placement) {
            r.run();
        }
    }

    /** Take back any controls the Brushes panel was showing */
    void restoreControls() {
        for (Component c : controls) {
            if (c instanceof AlcSubSlider) {
                ((AlcSubSlider) c).setTrackSize(TRACK_W, TRACK_H);
            }
        }
        setInPanel(false);
        boolean moved = false;
        for (Component c : controls) {
            if (c.getParent() != contentPanel) {
                moved = true;
            }
        }
        if (!moved) {
            return;
        }
        contentPanel.removeAll();
        for (Component c : controls) {
            contentPanel.add(c);
        }
        contentPanel.revalidate();
    }

    public AlcToolBarSubSection(final AlcModule module) {

        this.module = module;
        if (AlcPreviewSandbox.current == null) {
            ALL.add(this);   // (the live preview's own copy of the controls isn't listed)
        }
        this.me = this;

        panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        panel.setOpaque(false);
        contentPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 0));
        contentPanel.setOpaque(false);

        // TITLE BUTTON
        titleButton = new AlcSubButton(module.getName());
        titleButton.setFont(AlcConstants.FONT_SMALL_BOLD);
        titleButton.setVerticalTextPosition(AbstractButton.CENTER);
        titleButton.setHorizontalTextPosition(AbstractButton.LEADING);
        titleButtonWidth = titleButton.getPreferredSize().width;
        // Set the height to the maximum 25 so all other components are correctly centred1
        titleButton.setPreferredSize(new Dimension(titleButtonWidth, 25));
        
        titleButton.setIconTextGap(4);

        titleButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {

                // Toggle the sub section on/off
                Alchemy.toolBar.toggleSubSection(me);
            }
        });

        panel.add(titleButton);

        // CONTENT PANEL
        contentPanel.setOpaque(false);
        panel.add(contentPanel);

    }

    /** Show/Hide the content panel
     * @param visible   Boolean to show/hide the content panel
     */
    void setContentVisible(boolean visible) {
        contentPanel.setVisible(visible);
        if (visible) {
            titleButton.setIcon(null);
            titleButton.setPreferredSize(new Dimension(titleButtonWidth, 25));
            
        } else {
            titleButton.setIcon(arrow);
            titleButton.setPreferredSize(new Dimension(titleButtonWidth + 7, 25)); // Textgap + arrow width
            
        }
    }

    /** Check if the content panel is visible
     * @return  Visibility state of the content panel
     */
    boolean isContentVisible() {
        return contentPanel.isVisible();
    }

    /** Get the width of the content panel 
     * @return int of the content panel width
     */
    int getContentWidth() {
        return contentWidth;
    }

    /** Add content
     * @param comp  The component to add
     */
    public void add(Component comp) {
        // Kinseam: the shared Music settings live in the Audio panel (This Brush) - here they
        // stay hidden (MIDI, presets and songs still use them) and one button opens that panel.
        // A brush's own music controls (Oscilloscope Ribbon's Height...) stay here too: the Audio panel
        // shows copies that follow them.
        boolean shared = isSharedMusic(comp);
        if (shared || isAudioControl(comp)) {
            if (shared) {
                comp.setVisible(false);
            }
            if (!audioButtonAdded) {
                audioButtonAdded = true;
                AlcSubButton open = new AlcSubButton("Music settings...", null);
                open.setToolTipText("This brush's music settings are in the Audio panel (This Brush)");
                open.addActionListener(new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        if (Alchemy.toolBar instanceof AlcToolBar) {
                            ((AlcToolBar) Alchemy.toolBar).audioDock().openTab(AlcAudioDock.AUDIO);
                        }
                    }
                });
                controls.add(open);
                contentPanel.add(open);
            }
        }
        controls.add(comp);
        contentPanel.add(comp);
        if (AlcPreviewSandbox.current == null) {
            AlcMidiMap.get().register(module.getName(), comp);
            watchForSongs(comp);
        }
        contentWidth = contentPanel.getLayout().preferredLayoutSize(contentPanel).width;
    }

    private boolean audioButtonAdded;

    private static boolean isSharedMusic(Component comp) {
        return comp instanceof javax.swing.JComponent
                && Boolean.TRUE.equals(((javax.swing.JComponent) comp).getClientProperty("kinAudio"));
    }

    private boolean isAudioControl(Component comp) {
        if (isSharedMusic(comp)) {
            return true;
        }
        AlcAudioMap.Entry entry = AlcAudioMap.of(module);
        if (entry == null) {
            return false;
        }
        for (String n : entry.main) {
            if (AlcAudioMap.matches(comp, n)) {
                return true;
            }
        }
        for (String n : entry.more) {
            if (AlcAudioMap.matches(comp, n)) {
                return true;
            }
        }
        return false;
    }

    /** Kinseam Songs: report every change of this control to the recorder */
    private void watchForSongs(final Component comp) {
        if (module == null) {
            return;
        }
        final String name = module.getName();
        if (comp instanceof AlcSubSlider) {
            ((AlcSubSlider) comp).addChangeListener(new javax.swing.event.ChangeListener() {

                private int last = Integer.MIN_VALUE;

                public void stateChanged(javax.swing.event.ChangeEvent e) {
                    int v = ((AlcSubSlider) comp).getValue();
                    if (v != last) {
                        last = v;
                        // Kinseam: the music moving a modulated slider is not a setting change
                        // (not recorded into the song, and the preview needn't restart)
                        if (AlcModulation.isApplying() || AlcScenes.isApplying()) {
                            return;
                        }
                        AlcSongs.get().control(name, comp);
                        AlcPreviewSandbox.settingsChanged(module);
                    }
                }
            });
        } else if (comp instanceof javax.swing.JToggleButton) {
            ((javax.swing.JToggleButton) comp).addItemListener(new java.awt.event.ItemListener() {

                public void itemStateChanged(java.awt.event.ItemEvent e) {
                    AlcSongs.get().control(name, comp);
                    AlcPreviewSandbox.settingsChanged(module);
                }
            });
        } else if (comp instanceof AlcSubComboBox) {
            ((AlcSubComboBox) comp).getComboBox().addActionListener(new java.awt.event.ActionListener() {

                public void actionPerformed(java.awt.event.ActionEvent e) {
                    AlcSongs.get().control(name, comp);
                    AlcPreviewSandbox.settingsChanged(module);
                }
            });
        }
    }

    /** Remove content
     * @param comp  The component to remove
     */
    public void remove(Component comp) {
        controls.remove(comp);
        if (comp.getParent() != null) {
            comp.getParent().remove(comp);
        }
        contentWidth = contentPanel.getLayout().preferredLayoutSize(panel).width;
    }

    /** Kinseam: controls were shown or hidden: measure again and lay out */
    public void refit() {
        contentWidth = contentPanel.getLayout().preferredLayoutSize(contentPanel).width;
        contentPanel.revalidate();
        panel.revalidate();
        panel.repaint();
    }

    /** Revalidate the content */
    public void revalidate() {
        contentPanel.revalidate();
    }

    int getWidth() {
        Dimension layoutSize = panel.getLayout().preferredLayoutSize(panel);
        // Plus extra to account for padding on the sides
        return layoutSize.width;
    }

    int getIndex() {
        return module.getIndex();
    }

    int getModuleType() {
        return module.getModuleType();
    }
}
