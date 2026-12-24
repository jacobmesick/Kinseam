/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.*;
import java.awt.event.*;
import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.prefs.Preferences;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;

/**
 * Kinseam: the Audio panel. Docks to the left of the main window (the Brushes panel docks
 * on the right), can be pulled out, resized and dragged taller or shorter, and remembers
 * all of it. Shows the input, the live spectrum with the bands the brushes listen to
 * (drag their ends), genre presets, and the music settings of the brush in use.
 */
final class AlcAudioDock extends JDialog implements AlcConstants {

    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/audiodock");
    private static final int SNAP = 40, MIN_W = 220;
    static final Color[] BAND_COLORS = {
        // Kinseam palette: gold, copper, jade, seafoam, bone
        AlcTheme.GOLD, AlcTheme.COPPER, AlcTheme.JADE, AlcTheme.SEAFOAM, new Color(0xD8D2BC)};

    private final AlcAudio audio = AlcAudio.get();
    private final AlcAudioBands bands = AlcAudioBands.get();
    private int selected = AlcAudioBands.KICK;
    private final long[] flashUntil = new long[AlcAudioBands.COUNT];
    private final int[] lastHits = new int[AlcAudioBands.COUNT];

    private final JLabel status = new JLabel(" ");
    private final AlcAudioClock clock = AlcAudioClock.get();
    private final JLabel tempoLabel = dim("Tempo");
    private final JLabel oscStatus = dim(" ");
    private final JToggleButton lockBox = new JToggleButton("Lock");
    private final JComboBox inputBox = new JComboBox();
    private boolean filling;
    private final JComboBox presetBox = new JComboBox();
    private boolean fillingPresets;
    private final Spectrum spectrum = new Spectrum();
    private final Lanes lanes = new Lanes();
    private final JLabel bandTitle = new JLabel(" ");
    private final JSlider sensSlider = slider(0, 100, 50);
    private final JLabel sensLabel = dim("Sensitivity");
    private final JSlider gapSlider = slider(30, 1000, 180);
    private final JLabel gapLabel = dim("Gap between hits");
    private final JSlider smoothSlider = slider(0, 100, 30);
    private final JLabel smoothLabel = dim("Smoothing");
    private final JPanel drumRows = new JPanel();
    private boolean updating;
    private final JPanel brushBox = new JPanel();
    private final JLabel brushName = new JLabel(" ");
    private AlcModule shownBrush;
    private final Timer refresh;

    private int userHeight = PREFS.getInt("height", 0);
    private int placedHeight = -1;
    private boolean docked = PREFS.getBoolean("docked", true);
    private boolean placing;

    private final JLabel lateLabel;
    private final JSlider late;

    private static String lateText(int ms) {
        return ms == 0 ? "React late: off" : "React late: " + ms + " ms";
    }

    // ---------------------------------------------------------------- Kinseam: the BRUSHES / AUDIO tabs

    static final String BRUSHES = "brushes", AUDIO = "audio";
    private final java.awt.CardLayout cardLayout = new java.awt.CardLayout();
    private final JPanel cards = new JPanel(cardLayout);
    private AlcBrushList brushList;
    private String tab = AUDIO.equals(PREFS.get("tab", BRUSHES)) ? AUDIO : BRUSHES;
    private final TabBar tabBar = new TabBar();

    /** the tab showing: "brushes" or "audio" */
    String tab() {
        return tab;
    }

    /** the brush list (BRUSHES tab) */
    AlcBrushList brushList() {
        return brushList;
    }

    private void showTab(String t) {
        tab = BRUSHES.equals(t) ? BRUSHES : AUDIO;
        PREFS.put("tab", tab);
        cardLayout.show(cards, tab);
        setTitle(BRUSHES.equals(tab) ? "Brushes" : "Audio");
        tabBar.repaint();
        if (BRUSHES.equals(tab)) {
            brushList.refresh();
        } else if (host != null && isOpen()) {   // (while it is being built there is no host yet: open() starts the audio)
            audio.use();
            fillInputs();
            showBrush(currentBrush());
        }
    }

    /** open on a tab */
    void openTab(String t) {
        if (!isOpen()) {
            tab = BRUSHES.equals(t) ? BRUSHES : AUDIO;
            open();
        }
        showTab(t);
    }

    /** a tab's key or button: show that tab, or close the dock if it is already showing */
    void toggleTab(String t) {
        if (isOpen() && tab.equals(BRUSHES.equals(t) ? BRUSHES : AUDIO)) {
            close();
        } else {
            openTab(t);
        }
    }

    /** BRUSHES | AUDIO along the top */
    private final class TabBar extends javax.swing.JComponent {

        TabBar() {
            setPreferredSize(new Dimension(MIN_W, 30));
            setToolTipText("L: the brush list. The Audio button: input, bands and this brush's music settings");
            addMouseListener(new java.awt.event.MouseAdapter() {

                @Override
                public void mousePressed(java.awt.event.MouseEvent e) {
                    if (e.isPopupTrigger() || SwingUtilities.isRightMouseButton(e)) {
                        placeMenu().show(TabBar.this, e.getX(), e.getY());
                        return;
                    }
                    showTab(e.getX() < split() ? BRUSHES : AUDIO);
                }
            });
        }

        private int split() {
            return getFontMetrics(FONT_MEDIUM.deriveFont(Font.BOLD, 11.5f)).stringWidth("BRUSHES") + 32;
        }

        @Override
        protected void paintComponent(java.awt.Graphics g0) {
            java.awt.Graphics2D g = (java.awt.Graphics2D) g0;
            g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(AlcTheme.bg());
            g.fillRect(0, 0, getWidth(), getHeight());
            Font f = FONT_MEDIUM.deriveFont(Font.BOLD, 11.5f);
            g.setFont(f);
            int a = split();
            String[] names = {"BRUSHES", "AUDIO"};
            int[] xs = {0, a};
            int[] ws = {a, g.getFontMetrics().stringWidth("AUDIO") + 32};
            for (int i = 0; i < 2; i++) {
                boolean on = (i == 0) == BRUSHES.equals(tab);
                g.setColor(on ? AlcTheme.accent() : AlcTheme.textDim());
                g.drawString(names[i], xs[i] + 16, getHeight() - 11);
                if (on) {
                    g.fillRect(xs[i], getHeight() - 3, ws[i], 3);
                }
            }
            g.setColor(AlcTheme.line());
            g.drawLine(0, getHeight() - 1, getWidth(), getHeight() - 1);
        }
    }

    AlcAudioDock(Frame owner) {
        super(owner, "Audio", false);
        setDefaultCloseOperation(HIDE_ON_CLOSE);
        // Kinseam: showing the dock leaves the keys with the canvas (click the search box to type)
        setAutoRequestFocus(false);
        Color bg = AlcTheme.bg();

        JPanel col = new Column();
        col.setLayout(new BoxLayout(col, BoxLayout.PAGE_AXIS));
        col.setBackground(bg);

        // ------------------------------------------------ header: listening, BPM
        status.setFont(FONT_SMALL);
        status.setForeground(AlcTheme.textDim());
        status.setBorder(new EmptyBorder(8, 12, 8, 12));
        col.add(left(status));
        col.add(line());

        // ------------------------------------------------ input
        JPanel input = section("INPUT");
        input.add(left(dim("Device (remembered)")));
        inputBox.setFont(FONT_SMALL);
        inputBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                Object sel = inputBox.getSelectedItem();
                if (!filling && sel != null && !sel.equals(audio.getInputName())) {
                    audio.setInputName(sel.toString());
                }
            }
        });
        input.add(full(inputBox));
        final JLabel gainLabel = dim("Gain " + audio.getGain() + "%");
        input.add(gap(6));
        input.add(left(gainLabel));
        final JSlider gain = slider(25, 400, audio.getGain());
        gain.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                audio.setGain(gain.getValue());
                gainLabel.setText("Gain " + gain.getValue() + "%");
            }
        });
        input.add(full(gain));
        final JCheckBox auto = new JCheckBox("Auto-gain (quiet and loud tracks both fill the meters)", audio.isAutoGain());
        auto.setFont(FONT_SMALL);
        auto.setOpaque(false);
        auto.setForeground(AlcTheme.text());
        auto.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                audio.setAutoGain(auto.isSelected());
            }
        });
        input.add(left(auto));
        // Kinseam: React late, for a stream whose sound reaches viewers later than Kinseam hears it
        input.add(gap(6));
        lateLabel = dim(lateText(audio.getReactLate()));
        input.add(left(lateLabel));
        late = slider(0, AlcAudio.MAX_REACT_LATE_MS, audio.getReactLate());
        late.setToolTipText("Streaming: hold the music back this long before reacting, so the picture moves in time "
                + "with a stream whose sound runs late. Your drawing still shows at once. 0: react at once");
        late.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                int ms = late.getValue() / 10 * 10;
                lateLabel.setText(lateText(ms));
                if (!late.getValueIsAdjusting()) {
                    audio.setReactLate(ms);   // a new delay starts from silence: set it once, on release
                }
            }
        });
        input.add(full(late));
        input.add(gap(4));
        input.add(left(dim("Level")));
        input.add(full(new Meter()));
        // tempo clock (for brushes timed to bar divisions)
        input.add(gap(6));
        input.add(left(tempoLabel));
        JPanel tempo = new JPanel(new GridLayout(1, 3, 4, 0));
        tempo.setOpaque(false);
        JButton tap = new JButton("Tap");
        tap.setToolTipText("Tap along to set the tempo (locks it)");
        tap.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                clock.tap();
                lockBox.setSelected(clock.isLocked());
            }
        });
        lockBox.setSelected(clock.isLocked());
        lockBox.setToolTipText("Hold the tempo steady instead of following the detected BPM");
        lockBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                clock.setLocked(lockBox.isSelected());
            }
        });
        JButton sync = new JButton("Resync");
        sync.setToolTipText("Press on the 1: the bar starts now");
        sync.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                clock.resync();
            }
        });
        for (AbstractButton b : new AbstractButton[]{tap, lockBox, sync}) {
            b.setFont(FONT_SMALL);
            b.setFocusable(false);
            tempo.add(b);
        }
        input.add(full(tempo));
        // tempo from OSC (Resolume's OSC output)
        input.add(gap(6));
        JPanel oscRow = new JPanel(new BorderLayout(6, 0));
        oscRow.setOpaque(false);
        final AlcOscSync osc = AlcOscSync.get();
        final JCheckBox oscBox = new JCheckBox("Tempo from OSC, port", osc.isEnabled());
        oscBox.setFont(FONT_SMALL);
        oscBox.setOpaque(false);
        oscBox.setForeground(AlcTheme.text());
        oscBox.setToolTipText("Follow the BPM and Resync that Resolume (or another app) sends over OSC");
        final JSpinner portBox = new JSpinner(new SpinnerNumberModel(osc.getPort(), 1024, 65535, 1));
        portBox.setFont(FONT_SMALL);
        portBox.setEditor(new JSpinner.NumberEditor(portBox, "#"));
        portBox.setToolTipText("The port Resolume sends OSC to (Preferences > OSC > Output)");
        oscBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                osc.setEnabled(oscBox.isSelected());
            }
        });
        portBox.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                osc.setPort((Integer) portBox.getValue());
            }
        });
        oscRow.add(oscBox, BorderLayout.CENTER);
        oscRow.add(portBox, BorderLayout.EAST);
        input.add(full(oscRow));
        input.add(left(oscStatus));
        col.add(input);
        col.add(line());

        // ------------------------------------------------ spectrum and bands
        JPanel spec = section("SPECTRUM & BANDS");
        JPanel presetRow = new JPanel(new BorderLayout(6, 0));
        presetRow.setOpaque(false);
        presetBox.setFont(FONT_SMALL);
        presetBox.setToolTipText("Genre presets set every band's range, sensitivity and gap - a starting point to adjust");
        presetBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                Object sel = presetBox.getSelectedItem();
                if (!fillingPresets && sel != null && !sel.equals(bands.getPreset()) && !"Custom".equals(sel)) {
                    bands.applyPreset(sel.toString());
                }
            }
        });
        JButton save = new JButton("Save...");
        save.setFont(FONT_SMALL);
        save.setToolTipText("Save the bands as your own preset");
        save.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                String name = JOptionPane.showInputDialog(AlcAudioDock.this, "Name for this preset:", "Save Preset", JOptionPane.PLAIN_MESSAGE);
                if (name != null && name.trim().length() > 0) {
                    if (bands.isBuiltIn(name.trim())) {
                        JOptionPane.showMessageDialog(AlcAudioDock.this, "\"" + name.trim() + "\" is a built-in preset - pick another name.");
                        return;
                    }
                    bands.savePreset(name);
                }
            }
        });
        presetRow.add(dim("Preset"), BorderLayout.WEST);
        presetRow.add(presetBox, BorderLayout.CENTER);
        presetRow.add(save, BorderLayout.EAST);
        spec.add(full(presetRow));
        spec.add(gap(6));
        spec.add(full(spectrum));
        spec.add(gap(4));
        spec.add(left(dim("Click a band; drag its ends or its middle")));
        spec.add(gap(2));
        spec.add(full(lanes));
        spec.add(gap(6));

        JPanel box = new JPanel();
        box.setLayout(new BoxLayout(box, BoxLayout.PAGE_AXIS));
        box.setBackground(AlcTheme.highlight());
        box.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(AlcTheme.line()), new EmptyBorder(6, 8, 6, 8)));
        bandTitle.setFont(FONT_SMALL_BOLD);
        bandTitle.setForeground(AlcTheme.text());
        box.add(left(bandTitle));
        drumRows.setLayout(new BoxLayout(drumRows, BoxLayout.PAGE_AXIS));
        drumRows.setOpaque(false);
        drumRows.add(left(sensLabel));
        drumRows.add(full(sensSlider));
        drumRows.add(left(gapLabel));
        drumRows.add(full(gapSlider));
        box.add(full(drumRows));
        box.add(left(smoothLabel));
        box.add(full(smoothSlider));
        sensSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                sensLabel.setText("Sensitivity " + sensSlider.getValue());
                if (!updating) {
                    bands.setSensitivity(selected, sensSlider.getValue());
                }
            }
        });
        gapSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                gapLabel.setText("Gap between hits " + gapSlider.getValue() + " ms");
                if (!updating) {
                    bands.setGap(selected, gapSlider.getValue());
                }
            }
        });
        smoothSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                smoothLabel.setText("Smoothing " + smoothSlider.getValue() + " (all bands)");
                if (!updating) {
                    bands.setSmoothing(smoothSlider.getValue());
                }
            }
        });
        spec.add(full(box));
        col.add(spec);
        col.add(line());

        // ------------------------------------------------ this brush
        JPanel brush = section("THIS BRUSH");
        brushName.setFont(FONT_SMALL_BOLD);
        brushName.setForeground(AlcTheme.text());
        brush.add(left(brushName));
        brush.add(gap(4));
        brushBox.setLayout(new BoxLayout(brushBox, BoxLayout.PAGE_AXIS));
        brushBox.setOpaque(false);
        brush.add(full(brushBox));
        col.add(brush);
        col.add(Box.createVerticalGlue());

        JScrollPane scroll = new JScrollPane(col, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(null);
        scroll.getViewport().setBackground(bg);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        getContentPane().setBackground(bg);
        // Kinseam: two tabs share the left dock - BRUSHES (the brush list) and AUDIO
        brushList = new AlcBrushList();
        cards.setOpaque(false);
        cards.add(brushList, BRUSHES);
        cards.add(scroll, AUDIO);
        getContentPane().add(tabBar, BorderLayout.NORTH);
        getContentPane().add(cards, BorderLayout.CENTER);
        showTab(tab);
        // Kinseam: sharing a side bay, BRUSHES and AUDIO become tabs in the bay's strip
        ((javax.swing.JComponent) getContentPane()).putClientProperty(AlcSideBay.SUBTABS, new AlcSideBay.SubTabs() {

            public String[] names() {
                return new String[]{"BRUSHES", "AUDIO"};
            }

            public String current() {
                return BRUSHES.equals(tab) ? "BRUSHES" : "AUDIO";
            }

            public void open(String name) {
                showTab("AUDIO".equals(name) ? AUDIO : BRUSHES);
            }

            public void ownBar(boolean visible) {
                tabBar.setVisible(visible);
            }
        });
        ((javax.swing.JComponent) getContentPane()).putClientProperty(AlcSideBay.ACTIONS, new AlcSideBay.TabActions() {

            public String otherSide() {
                return null;
            }

            public void move() {
            }

            public void ownWindow() {
                setInside(false);
            }

            public void close() {
                AlcAudioDock.this.close();
            }
        });

        bands.addListener(new Runnable() {

            public void run() {
                SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        syncBands();
                    }
                });
            }
        });
        syncBands();

        refresh = new Timer(33, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                tick();
            }
        });

        // ------------------------------------------------ size and docking (mirror of the Brushes panel)
        int w = Math.max(MIN_W, PREFS.getInt("width", 300));
        setSize(w, Math.max(400, owner.getHeight()));
        setMinimumSize(new Dimension(MIN_W, 240));
        addComponentListener(new ComponentAdapter() {

            @Override
            public void componentMoved(ComponentEvent e) {
                if (placing || !isVisible()) {
                    return;
                }
                Rectangle d = dockBounds();
                boolean near = Math.abs(getX() - d.x) < SNAP && Math.abs(getY() - d.y) < SNAP * 2;
                if (near != docked) {
                    docked = near;
                    PREFS.putBoolean("docked", docked);
                }
                if (docked && (getX() != d.x || getY() != d.y)) {
                    dock();
                } else if (!docked) {
                    PREFS.putInt("x", getX());
                    PREFS.putInt("y", getY());
                    AlcWindowMemory.flushSoon();
                }
            }

            @Override
            public void componentResized(ComponentEvent e) {
                if (placing || !isVisible()) {
                    return;
                }
                PREFS.putInt("width", getWidth());
                if (getHeight() != placedHeight) {
                    userHeight = getHeight();
                    PREFS.putInt("height", userHeight);
                }
                AlcWindowMemory.flushSoon();
                if (docked) {
                    dock();
                }
            }
        });
        owner.addComponentListener(new ComponentAdapter() {

            @Override
            public void componentMoved(ComponentEvent e) {
                if (docked && isVisible()) {
                    dock();
                }
            }

            @Override
            public void componentResized(ComponentEvent e) {
                if (docked && isVisible()) {
                    dock();
                }
            }
        });
        getRootPane().getActionMap().setParent(((JFrame) owner).getRootPane().getActionMap());

        // Kinseam: or inside the main window's left edge
        host = new AlcSideBay.Host(this, AlcWindow.leftBay);
        if (host.canGoInside()) {
            host.bay().setOnSeparate(new Runnable() {

                public void run() {
                    setInside(false);
                }
            });
            if (PREFS.getBoolean("inside", false)) {
                host.moveIn();
            }
        }
    }

    // ---------------------------------------------------------------- inside the window or its own

    private final AlcSideBay.Host host;

    /** sitting inside the main window's left edge (not a window of its own) */
    boolean isInside() {
        return host.isInside();
    }

    /** open: showing in its window, or in the bay */
    boolean isOpen() {
        return host.isOpen();
    }

    /** move into the main window's left edge, or back into a window of its own; stays open if open */
    void setInside(boolean in) {
        if (in == host.isInside() || (in && !host.canGoInside())) {
            return;
        }
        boolean was = isOpen();
        if (was) {
            close();
        }
        if (in) {
            host.moveIn();
        } else {
            host.moveOut();
        }
        PREFS.putBoolean("inside", in);
        AlcWindowMemory.flushSoon();
        AlcMenuBar.sidePanelsChanged();
        if (was) {
            open();
        }
    }

    /** right-click on the tabs */
    private javax.swing.JPopupMenu placeMenu() {
        javax.swing.JPopupMenu menu = new javax.swing.JPopupMenu();
        final boolean in = isInside();
        javax.swing.JMenuItem item = new javax.swing.JMenuItem(in ? "Separate window" : "Inside the window");
        item.setToolTipText(in ? "Put the brush list and Audio back in a window of their own"
                : "Put the brush list and Audio inside the main window's left edge (covers the edge of the canvas; the canvas keeps its size)");
        item.setEnabled(in || host.canGoInside());
        item.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                setInside(!in);
            }
        });
        menu.add(item);
        return menu;
    }

    // ---------------------------------------------------------------- open / close

    /** the Audio button */
    void toggle() {
        toggleTab(AUDIO);
    }

    void open() {
        if (AUDIO.equals(tab)) {
            audio.use();
            fillInputs();
            showBrush(currentBrush());
        } else {
            brushList.refresh();
        }
        if (host.isInside()) {
            host.show();
        } else {
            copyShortcuts();
            if (docked) {
                dock();
            } else {
                Point p = new Point(PREFS.getInt("x", 0), PREFS.getInt("y", 0));
                if (!onScreen(p)) {
                    docked = true;
                    dock();
                } else {
                    placing = true;
                    setBounds(p.x, p.y, getWidth(), userHeight > 0 ? userHeight : getHeight());
                    placing = false;
                }
            }
            setVisible(true);
        }
        refresh.start();
        PREFS.putBoolean("open", true);
        getOwner().requestFocus();
    }

    void close() {
        if (host.isInside()) {
            host.hide();
        } else {
            PREFS.putInt("x", getX());
            PREFS.putInt("y", getY());
            setVisible(false);
        }
        refresh.stop();
        PREFS.putBoolean("open", false);
    }

    @Override
    protected void processWindowEvent(WindowEvent e) {
        if (e.getID() == WindowEvent.WINDOW_CLOSING) {
            close();
            return;
        }
        super.processWindowEvent(e);
    }

    /** Was the panel open when Kinseam last closed? (open the first time) */
    static boolean wasOpen() {
        return PREFS.getBoolean("open", true);
    }

    /** The brush in use changed */
    void brushChanged() {
        if (brushList != null) {
            brushList.brushChanged();
        }
        if (isOpen()) {
            showBrush(currentBrush());
        }
    }

    private static AlcModule currentBrush() {
        AlcPlugins pl = Alchemy.plugins;
        if (pl == null || pl.creates == null || pl.currentCreate < 0 || pl.currentCreate >= pl.creates.length) {
            return null;
        }
        return pl.creates[pl.currentCreate];
    }

    // ---------------------------------------------------------------- input

    private void fillInputs() {
        filling = true;
        try {
            inputBox.removeAllItems();
            List<String> names = audio.getInputNames();
            for (String n : names) {
                inputBox.addItem(n);
            }
            String saved = audio.getSavedInputName();
            if (saved != null && !names.contains(saved)) {
                inputBox.addItem(saved);
            }
            if (saved != null) {
                inputBox.setSelectedItem(saved);
            } else if (audio.getInputName() != null) {
                inputBox.setSelectedItem(audio.getInputName());
            }
        } finally {
            filling = false;
        }
    }

    // ---------------------------------------------------------------- bands

    private void syncBands() {
        fillingPresets = true;
        try {
            presetBox.removeAllItems();
            for (String n : bands.presetNames()) {
                presetBox.addItem(n);
            }
            presetBox.setSelectedItem(bands.getPreset());
        } finally {
            fillingPresets = false;
        }
        select(selected);
    }

    private void select(int i) {
        selected = i;
        AlcAudioBands.Band b = bands.bands[i];
        updating = true;
        try {
            bandTitle.setText(AlcAudioBands.NAMES[i] + "  \u00B7  " + AlcAudioBands.rangeText(b));
            boolean drum = AlcAudioBands.DRUM[i];
            drumRows.setVisible(drum);
            if (drum) {
                sensSlider.setValue(b.sensitivity);
                gapSlider.setValue(b.gap);
                sensLabel.setText("Sensitivity " + b.sensitivity);
                gapLabel.setText("Gap between hits " + b.gap + " ms");
            }
            smoothSlider.setValue(bands.getSmoothing());
            smoothLabel.setText("Smoothing " + bands.getSmoothing() + " (all bands)");
        } finally {
            updating = false;
        }
        lanes.repaint();
        spectrum.repaint();
    }

    private void tick() {
        // React late can also be set over MCP: keep the slider in step (not while it is dragged)
        if (!late.getValueIsAdjusting() && late.getValue() / 10 * 10 != audio.getReactLate()) {
            late.setValue(audio.getReactLate());
            lateLabel.setText(lateText(audio.getReactLate()));
        }
        float bpm = audio.getBpm();
        boolean on = audio.isRunning();
        boolean fromOsc = AlcOscSync.get().getBpm() > 0;
        tempoLabel.setText(String.format("Tempo %.1f BPM%s  \u00B7  beat %d", clock.getBpm(),
                fromOsc ? " (OSC)" : clock.isLocked() ? " (locked)" : "", clock.beatOfBar()));
        oscStatus.setText(AlcOscSync.get().isEnabled() ? AlcOscSync.get().getStatus() : " ");
        status.setText(audio.getStatus() + (bpm > 0 ? String.format("  \u00B7  %.0f BPM", bpm) : ""));
        status.setForeground(on && audio.msSinceBeat() < 120 ? AlcTheme.accent() : AlcTheme.textDim());
        int[] hits = {0, audio.getKickCount(), audio.getSnareCount(), audio.getHatCount(), 0};
        long now = AlcTime.ms();
        for (int i = 0; i < hits.length; i++) {
            if (hits[i] != lastHits[i]) {
                lastHits[i] = hits[i];
                flashUntil[i] = now + 110;
            }
        }
        repaintLive(spectrum);
        repaintLive(lanes);
        for (Component c : meters) {
            repaintLive(c);
        }
    }

    private static void repaintLive(Component c) {
        if (c.isShowing()) {
            c.repaint();
        }
    }

    // ---------------------------------------------------------------- this brush

    /** The dock itself is changing a brush's music settings (no need to rebuild) */
    private boolean dockEdit;
    private boolean musicRefreshQueued;

    {
        // the same settings in the Brushes panel moved: show the new values here
        AlcMusic.setListener(new AlcMusic.Listener() {

            public void musicChanged(AlcMusic m) {
                if (dockEdit || musicRefreshQueued || !isOpen() || m != AlcMusic.of(shownBrush)) {
                    return;
                }
                musicRefreshQueued = true;
                SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        musicRefreshQueued = false;
                        showBrush(shownBrush);
                    }
                });
            }
        });
    }

    private void showBrush(AlcModule m) {
        shownBrush = m;
        unbindMirrors();
        brushBox.removeAll();
        brushName.setText(m == null ? " " : m.getName());
        final AlcMusic mu = AlcMusic.of(m);
        if (mu == null) {
            // Kinseam: brushes with their own audio settings - show those controls here,
            // kept in step with the same controls in the Brushes panel
            if (!showOwnAudio(m)) {
                JLabel l = dim("<html>This brush doesn't react to the music.</html>");
                brushBox.add(left(l));
            }
        } else {
            final JCheckBox music = new JCheckBox("Music (the strokes move with the audio)", mu.isOn());
            music.setFont(FONT_SMALL);
            music.setOpaque(false);
            music.setForeground(AlcTheme.text());
            music.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    dockEdit = true;
                    mu.setOn(music.isSelected());
                    dockEdit = false;
                }
            });
            AlcMidiMap.get().menuFor(music, mu.musicControl());
            undoCheck(music, "Music");
            brushBox.add(left(music));
            brushBox.add(gap(4));
            brushBox.add(left(dim("Listens to")));
            JPanel pills = new JPanel(new AlcBrushPanel.WrapLayout(FlowLayout.LEFT, 4, 4));
            pills.setOpaque(false);
            ButtonGroup group = new ButtonGroup();
            for (int i = 0; i < AlcMusic.LISTEN.length; i++) {
                final int idx = i;
                JToggleButton p = new JToggleButton(AlcMusic.LISTEN[i]);
                p.setFont(FONT_SMALL);
                p.setFocusable(false);
                p.setMargin(new Insets(2, 8, 2, 8));
                p.setSelected(mu.getListen() == i);
                p.setToolTipText(AlcMusic.describe(i));
                final int[] before = {mu.getListen()};
                p.addMouseListener(new java.awt.event.MouseAdapter() {

                    @Override
                    public void mousePressed(java.awt.event.MouseEvent e) {
                        before[0] = mu.getListen();
                    }
                });
                p.addActionListener(new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        dockEdit = true;
                        mu.setListen(idx);
                        dockEdit = false;
                        final int b = before[0];
                        if (b != idx && !AlcHistory.isApplying()) {
                            AlcHistory.setting("Listens to", new Runnable() {

                                public void run() {
                                    mu.setListen(b);
                                }
                            }, new Runnable() {

                                public void run() {
                                    mu.setListen(idx);
                                }
                            });
                        }
                    }
                });
                group.add(p);
                pills.add(p);
            }
            brushBox.add(full(pills));
            JPanel timingRow = new JPanel(new BorderLayout(6, 0));
            timingRow.setOpaque(false);
            final JComboBox timing = new JComboBox(AlcAudioClock.DIVISIONS);
            timing.setFont(FONT_SMALL);
            timing.setSelectedIndex(mu.getTiming());
            timing.setToolTipText("Hits: react to the hits it hears. 1/1 .. 1/16: pulse on the tempo clock (1/1 = once a bar, 1/4 = every beat)");
            timing.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    dockEdit = true;
                    mu.setTiming(timing.getSelectedIndex());
                    dockEdit = false;
                }
            });
            undoCombo(timing, "Timing");
            timingRow.add(dim("Timing"), BorderLayout.WEST);
            timingRow.add(timing, BorderLayout.CENTER);
            brushBox.add(gap(4));
            brushBox.add(full(timingRow));
            linkSlider(mu.reactControl(), addSlider(brushBox, "React", "How strongly the strokes move with the music", mu.getReact(), new AlcSubControls.Setter() {

                public void set(int v) {
                    dockEdit = true;
                    mu.setReact(v);
                    dockEdit = false;
                }
            }));
            final JPanel more = new JPanel();
            more.setLayout(new BoxLayout(more, BoxLayout.PAGE_AXIS));
            more.setOpaque(false);
            linkSlider(mu.swellControl(), addSlider(more, "Swell", "How much each hit makes the strokes grow", mu.getSwell(), new AlcSubControls.Setter() {

                public void set(int v) {
                    dockEdit = true;
                    mu.setSwell(v);
                    dockEdit = false;
                }
            }));
            linkSlider(mu.rippleControl(), addSlider(more, "Ripple", "How much the sound wave ripples along the strokes", mu.getRipple(), new AlcSubControls.Setter() {

                public void set(int v) {
                    dockEdit = true;
                    mu.setRipple(v);
                    dockEdit = false;
                }
            }));
            final JCheckBox moreBox = new JCheckBox("More", PREFS.getBoolean("more", false));
            moreBox.setFont(FONT_SMALL);
            moreBox.setOpaque(false);
            moreBox.setForeground(AlcTheme.textDim());
            moreBox.setToolTipText("Show Swell and Ripple (React moves both together)");
            more.setVisible(moreBox.isSelected());
            moreBox.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    PREFS.putBoolean("more", moreBox.isSelected());
                    more.setVisible(moreBox.isSelected());
                    brushBox.revalidate();
                }
            });
            brushBox.add(left(moreBox));
            brushBox.add(full(more));
            // Kinseam: a brush with the music settings and its own (Transient Stamp's drums)
            if (AlcAudioMap.of(m) != null) {
                brushBox.add(gap(8));
                showOwnAudio(m);
            }
        }
        if (m != null) {
            addReactions(m, mu != null);
        }
        brushBox.revalidate();
        brushBox.repaint();
    }

    // ------------------------------------------------ this brush: the shared reactions

    /** Reactions every brush has: amount and band for each, and Keep per stroke */
    private void addReactions(AlcModule m, boolean hasMusic) {
        AlcReactions.Controls rc = AlcReactions.get().controls(m.getName());
        brushBox.add(gap(8));
        final JCheckBox show = new JCheckBox("Reactions", PREFS.getBoolean("reactions", true));
        show.setFont(FONT_SMALL_BOLD);
        show.setOpaque(false);
        show.setForeground(AlcTheme.text());
        show.setToolTipText("Audio reactions any brush can use: amount and what each listens to");
        final JPanel box = new JPanel();
        box.setLayout(new BoxLayout(box, BoxLayout.PAGE_AXIS));
        box.setOpaque(false);
        box.setVisible(show.isSelected());
        show.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                PREFS.putBoolean("reactions", show.isSelected());
                box.setVisible(show.isSelected());
                brushBox.revalidate();
            }
        });
        brushBox.add(left(show));
        for (int i = 0; i < AlcReactions.N; i++) {
            if (hasMusic && (i == AlcReactions.SWELL || i == AlcReactions.RIPPLE)) {
                continue;   // this brush's own Swell and Ripple are above
            }
            box.add(reactionRow(rc.amount[i], rc.band[i]));
        }
        mirror(box, rc.keep);
        brushBox.add(full(box));
    }

    /** One line: name, amount, band - linked to the hidden controls (MIDI, undo) */
    private JComponent reactionRow(final AlcSubSlider orig, AlcSubComboBox band) {
        JPanel row = new JPanel(new BorderLayout(4, 0));
        row.setOpaque(false);
        final String name = orig.getTitle();
        final JLabel l = dim(name);
        l.setPreferredSize(new java.awt.Dimension(62, l.getPreferredSize().height));
        l.setToolTipText(orig.getToolTipText());
        final JSlider s = slider(0, 100, orig.getValue());
        s.setToolTipText(orig.getToolTipText());
        final boolean[] busy = {false};
        s.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                if (!busy[0] && orig.getValue() != s.getValue()) {
                    busy[0] = true;
                    orig.setValue(s.getValue());
                    busy[0] = false;
                }
            }
        });
        final ChangeListener follow = new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                if (!busy[0] && s.getValue() != orig.getValue()) {
                    busy[0] = true;
                    s.setValue(orig.getValue());
                    busy[0] = false;
                }
            }
        };
        orig.addChangeListener(follow);
        unbinders.add(new Runnable() {

            public void run() {
                orig.removeChangeListener(follow);
            }
        });
        AlcMidiMap.get().menuFor(s, orig);
        undoSlider(s, name);
        final JComboBox b = new JComboBox(band.getComboBox().getModel());
        unbinders.add(new Runnable() {

            public void run() {
                b.setModel(new DefaultComboBoxModel());
            }
        });
        b.setFont(FONT_SMALL);
        b.setToolTipText(band.getToolTipText());
        b.setPreferredSize(new java.awt.Dimension(70, b.getPreferredSize().height));
        undoCombo(b, name + " band");
        row.add(l, BorderLayout.WEST);
        row.add(s, BorderLayout.CENTER);
        row.add(b, BorderLayout.EAST);
        return full(row);
    }

    // ------------------------------------------------ this brush: its own audio controls

    /** Undo the links between the shown mirrors and the brush's own controls */
    private final java.util.List<Runnable> unbinders = new java.util.ArrayList<Runnable>();

    private void unbindMirrors() {
        for (Runnable r : unbinders) {
            r.run();
        }
        unbinders.clear();
    }

    /**
     * Show the brush's own music controls (listed in AlcAudioMap). Each one here moves
     * the brush's control in the Brushes panel, and follows it when that one moves, so
     * MIDI mapping, presets and the brush itself see a single setting.
     * @return false if the brush has no music controls
     */
    private boolean showOwnAudio(AlcModule m) {
        AlcAudioMap.Entry entry = AlcAudioMap.of(m);
        AlcToolBarSubSection section = AlcToolBarSubSection.forModule(m);
        if (entry == null || section == null) {
            return false;
        }
        Component[] controls = section.getControls();
        int shown = 0;
        for (String name : entry.main) {
            if (mirror(brushBox, find(controls, name))) {
                shown++;
            }
        }
        final JPanel more = new JPanel();
        more.setLayout(new BoxLayout(more, BoxLayout.PAGE_AXIS));
        more.setOpaque(false);
        int extra = 0;
        for (String name : entry.more) {
            if (mirror(more, find(controls, name))) {
                extra++;
            }
        }
        if (extra > 0) {
            final JCheckBox moreBox = new JCheckBox("More", PREFS.getBoolean("more", false));
            moreBox.setFont(FONT_SMALL);
            moreBox.setOpaque(false);
            moreBox.setForeground(AlcTheme.textDim());
            moreBox.setToolTipText("Show this brush's finer music settings");
            more.setVisible(moreBox.isSelected());
            moreBox.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    PREFS.putBoolean("more", moreBox.isSelected());
                    more.setVisible(moreBox.isSelected());
                    brushBox.revalidate();
                }
            });
            brushBox.add(left(moreBox));
            brushBox.add(full(more));
        }
        if (shown + extra > 0) {
            brushBox.add(gap(4));
            brushBox.add(left(dim("<html>The rest of this brush's settings are in the Brushes panel.</html>")));
        }
        return shown + extra > 0;
    }

    private static Component find(Component[] controls, String name) {
        for (Component c : controls) {
            if (AlcAudioMap.matches(c, name)) {
                return c;
            }
        }
        return null;
    }

    /** Add a control here that drives (and follows) the brush's own control */
    private boolean mirror(JPanel to, Component c) {
        if (c instanceof AlcSubSlider) {
            final AlcSubSlider orig = (AlcSubSlider) c;
            final String name = orig.getTitle();
            final JLabel l = dim(name + " " + orig.getValue());
            final JSlider s = slider(orig.getMin(), orig.getMax(), orig.getValue());
            s.setToolTipText(orig.getToolTipText());
            final boolean[] busy = {false};
            s.addChangeListener(new ChangeListener() {

                public void stateChanged(ChangeEvent e) {
                    l.setText(name + " " + s.getValue());
                    if (!busy[0] && orig.getValue() != s.getValue()) {
                        busy[0] = true;
                        orig.setValue(s.getValue());
                        busy[0] = false;
                    }
                }
            });
            final ChangeListener follow = new ChangeListener() {

                public void stateChanged(ChangeEvent e) {
                    if (!busy[0] && s.getValue() != orig.getValue()) {
                        busy[0] = true;
                        s.setValue(orig.getValue());
                        busy[0] = false;
                    }
                }
            };
            orig.addChangeListener(follow);
            unbinders.add(new Runnable() {

                public void run() {
                    orig.removeChangeListener(follow);
                }
            });
            AlcMidiMap.get().menuFor(s, orig);
            undoSlider(s, name);
            to.add(left(l));
            to.add(full(s));
            return true;
        }
        if (c instanceof AlcSubToggleButton) {
            final AlcSubToggleButton orig = (AlcSubToggleButton) c;
            final JCheckBox box = new JCheckBox(orig.getText(), orig.isSelected());
            box.setFont(FONT_SMALL);
            box.setOpaque(false);
            box.setForeground(AlcTheme.text());
            box.setToolTipText(orig.getToolTipText());
            box.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    if (orig.isSelected() != box.isSelected()) {
                        // a click, so the brush hears about it exactly as from its own button
                        // (this panel's box records the undo step, not the hidden button too)
                        AlcHistory.quietly(new Runnable() {

                            public void run() {
                                orig.doClick(0);
                            }
                        });
                    }
                    box.setSelected(orig.isSelected());
                }
            });
            final java.awt.event.ItemListener follow = new java.awt.event.ItemListener() {

                public void itemStateChanged(java.awt.event.ItemEvent e) {
                    box.setSelected(orig.isSelected());
                }
            };
            orig.addItemListener(follow);
            unbinders.add(new Runnable() {

                public void run() {
                    orig.removeItemListener(follow);
                }
            });
            AlcMidiMap.get().menuFor(box, orig);
            undoCheck(box, orig.getText());
            to.add(left(box));
            return true;
        }
        if (c instanceof AlcSubComboBox) {
            AlcSubComboBox orig = (AlcSubComboBox) c;
            // the same list and selection as the brush's own: choosing here is choosing there
            JComboBox own = orig.getComboBox();
            final JComboBox box = new JComboBox(own.getModel());
            unbinders.add(new Runnable() {

                public void run() {
                    box.setModel(new DefaultComboBoxModel());   // let go of the brush's list
                }
            });
            box.setFont(FONT_SMALL);
            box.setToolTipText(orig.getToolTipText());
            undoCombo(box, orig.getLabel());
            JPanel row = new JPanel(new BorderLayout(6, 0));
            row.setOpaque(false);
            row.add(dim(orig.getLabel()), BorderLayout.WEST);
            row.add(box, BorderLayout.CENTER);
            to.add(gap(2));
            to.add(full(row));
            to.add(gap(2));
            return true;
        }
        return false;
    }

    private JSlider addSlider(JPanel to, final String name, String tip, int value, final AlcSubControls.Setter setter) {
        final JLabel l = dim(name + " " + value);
        final JSlider s = slider(0, 100, value);
        s.setToolTipText(tip);
        s.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                l.setText(name + " " + s.getValue());
                setter.set(s.getValue());
            }
        });
        to.add(left(l));
        to.add(full(s));
        return s;
    }

    // ---- Kinseam: the controls here learn MIDI for the brush's own controls and are undo steps

    private void linkSlider(Component original, JSlider s) {
        if (original != null) {
            AlcMidiMap.get().menuFor(s, original);
        }
        undoSlider(s, original instanceof AlcSubSlider ? ((AlcSubSlider) original).getTitle() : "Music");
    }

    private static void undoSlider(final JSlider s, final String name) {
        s.addMouseListener(new java.awt.event.MouseAdapter() {

            private int before;

            @Override
            public void mousePressed(java.awt.event.MouseEvent e) {
                before = s.getValue();
            }

            @Override
            public void mouseReleased(java.awt.event.MouseEvent e) {
                final int b = before;
                SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        final int a = s.getValue();
                        if (a != b && !AlcHistory.isApplying()) {
                            AlcHistory.setting(name, new Runnable() {

                                public void run() {
                                    s.setValue(b);
                                }
                            }, new Runnable() {

                                public void run() {
                                    s.setValue(a);
                                }
                            });
                        }
                    }
                });
            }
        });
    }

    private static void undoCheck(final AbstractButton box, final String name) {
        box.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (AlcHistory.isApplying()) {
                    return;
                }
                final boolean now = box.isSelected();
                AlcHistory.setting(name, new Runnable() {

                    public void run() {
                        if (box.isSelected() == now) {
                            box.doClick(0);
                        }
                    }
                }, new Runnable() {

                    public void run() {
                        if (box.isSelected() != now) {
                            box.doClick(0);
                        }
                    }
                });
            }
        });
    }

    private static void undoCombo(final JComboBox box, final String name) {
        box.addPopupMenuListener(new javax.swing.event.PopupMenuListener() {

            private int before;

            public void popupMenuWillBecomeVisible(javax.swing.event.PopupMenuEvent e) {
                before = box.getSelectedIndex();
            }

            public void popupMenuWillBecomeInvisible(javax.swing.event.PopupMenuEvent e) {
                final int b = before;
                SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        final int a = box.getSelectedIndex();
                        if (a != b && b >= 0 && !AlcHistory.isApplying()) {
                            AlcHistory.setting(name, new Runnable() {

                                public void run() {
                                    if (b < box.getItemCount()) {
                                        box.setSelectedIndex(b);
                                    }
                                }
                            }, new Runnable() {

                                public void run() {
                                    if (a < box.getItemCount()) {
                                        box.setSelectedIndex(a);
                                    }
                                }
                            });
                        }
                    }
                });
            }

            public void popupMenuCanceled(javax.swing.event.PopupMenuEvent e) {
            }
        });
    }

    // ---------------------------------------------------------------- spectrum and lanes

    /** x position (0..w) of a frequency on the log axis */
    static float xOf(float hz, int w) {
        return (float) (w * Math.log10(hz / AlcAudioBands.MIN_HZ) / 3.0);
    }

    static float hzOf(float x, int w) {
        return (float) (AlcAudioBands.MIN_HZ * Math.pow(1000, Math.max(0, Math.min(1, x / Math.max(1, w)))));
    }

    /** The live spectrum on a log axis, the selected band tinted */
    private final class Spectrum extends JComponent {

        private float[] cols = new float[0];

        Spectrum() {
            setPreferredSize(new Dimension(260, 110));
            setMinimumSize(new Dimension(100, 110));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 110));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0;
            int w = getWidth(), h = getHeight() - 14;
            g.setColor(AlcTheme.LACQUER);
            g.fillRect(0, 0, w, h);
            AlcAudioBands.Band sel = bands.bands[selected];
            Color sc = BAND_COLORS[selected];
            int sx0 = Math.round(xOf(sel.lo, w)), sx1 = Math.round(xOf(sel.hi, w));
            g.setColor(new Color(sc.getRed(), sc.getGreen(), sc.getBlue(), 40));
            g.fillRect(sx0, 0, Math.max(1, sx1 - sx0), h);
            // columns, each the loudest bin under it
            int n = Math.max(8, w / 5);
            if (cols.length != n) {
                cols = new float[n];
            }
            float[] spec = audio.getSpectrum();
            int bins = spec == null ? 0 : spec.length;
            java.util.Arrays.fill(cols, -1);
            for (int k = 1; k < bins; k++) {
                float hz = audio.getSpectrumHz(k);
                if (hz < AlcAudioBands.MIN_HZ * 0.9f || hz > AlcAudioBands.MAX_HZ) {
                    continue;
                }
                int c = Math.max(0, Math.min(n - 1, (int) (xOf(Math.max(hz, AlcAudioBands.MIN_HZ), w) / w * n)));
                cols[c] = Math.max(cols[c], spec[k]);
            }
            // columns at the low end can fall between two readings: draw a straight line
            // between the readings on each side (not a made-up repeating pattern)
            int prev = -1;
            for (int c = 0; c < n; c++) {
                if (cols[c] >= 0) {
                    if (prev >= 0 && c - prev > 1) {
                        for (int j = prev + 1; j < c; j++) {
                            float t = (j - prev) / (float) (c - prev);
                            cols[j] = cols[prev] + (cols[c] - cols[prev]) * t;
                        }
                    }
                    prev = c;
                }
            }
            float firstVal = 0;
            for (int c = 0; c < n; c++) {
                if (cols[c] >= 0) {
                    firstVal = cols[c];
                    break;
                }
            }
            for (int c = 0; c < n; c++) {
                if (cols[c] < 0) {
                    cols[c] = c < prev ? firstVal : (prev >= 0 ? cols[prev] : 0);
                }
            }
            float cw = w / (float) n;
            for (int c = 0; c < n; c++) {
                float x = c * cw;
                float hz = hzOf(x + cw / 2, w);
                boolean in = hz >= sel.lo && hz <= sel.hi;
                g.setColor(in ? sc : AlcTheme.CELADON_GREEN);
                int bh = Math.round(cols[c] * (h - 4));
                g.fill(new Rectangle2D.Float(x + 0.5f, h - bh, Math.max(1, cw - 1), bh));
            }
            g.setColor(AlcTheme.line());
            g.drawRect(0, 0, w - 1, h - 1);
            // axis
            g.setFont(FONT_SMALL.deriveFont(9f));
            g.setColor(AlcTheme.textDim());
            float[] ticks = {20, 100, 1000, 10000};
            String[] names = {"20", "100", "1k", "10k"};
            for (int i = 0; i < ticks.length; i++) {
                g.drawString(names[i], Math.round(xOf(ticks[i], w)) + 2, h + 11);
            }
        }
    }

    /** One row per band: its range as a strip with handles; click to select, drag to change */
    private final class Lanes extends JComponent {

        private static final int ROW = 30, STRIP_Y = 16, STRIP_H = 8, GRAB = 7;
        private int dragBand = -1, dragMode;   // 0 lo, 1 hi, 2 both
        private float dragStartX, dragLo, dragHi;

        Lanes() {
            int h = ROW * AlcAudioBands.COUNT;
            setPreferredSize(new Dimension(260, h));
            setMinimumSize(new Dimension(100, h));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, h));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            MouseAdapter ma = new MouseAdapter() {

                @Override
                public void mousePressed(MouseEvent e) {
                    int i = Math.max(0, Math.min(AlcAudioBands.COUNT - 1, e.getY() / ROW));
                    if (i != selected) {
                        select(i);
                    }
                    AlcAudioBands.Band b = bands.bands[i];
                    int w = getWidth();
                    float x0 = xOf(b.lo, w), x1 = xOf(b.hi, w);
                    float x = e.getX();
                    dragBand = i;
                    dragStartX = x;
                    dragLo = x0;
                    dragHi = x1;
                    if (Math.abs(x - x0) <= GRAB) {
                        dragMode = 0;
                    } else if (Math.abs(x - x1) <= GRAB && i != AlcAudioBands.HIGHS) {
                        dragMode = 1;
                    } else if (x > x0 && x < x1) {
                        dragMode = 2;
                    } else {
                        dragBand = -1;
                    }
                }

                @Override
                public void mouseDragged(MouseEvent e) {
                    if (dragBand < 0) {
                        return;
                    }
                    int w = getWidth();
                    float dx = e.getX() - dragStartX;
                    float lo = dragLo, hi = dragHi;
                    if (dragMode == 0) {
                        lo = Math.min(dragLo + dx, dragHi - 6);
                    } else if (dragMode == 1) {
                        hi = Math.max(dragHi + dx, dragLo + 6);
                    } else {
                        float span = dragHi - dragLo;
                        lo = Math.max(0, Math.min(w - span, dragLo + dx));
                        hi = lo + span;
                    }
                    bands.setRange(dragBand, hzOf(lo, w), hzOf(hi, w));
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    dragBand = -1;
                }

                @Override
                public void mouseMoved(MouseEvent e) {
                    int i = Math.max(0, Math.min(AlcAudioBands.COUNT - 1, e.getY() / ROW));
                    AlcAudioBands.Band b = bands.bands[i];
                    int w = getWidth();
                    float x = e.getX();
                    boolean edge = Math.abs(x - xOf(b.lo, w)) <= GRAB || (i != AlcAudioBands.HIGHS && Math.abs(x - xOf(b.hi, w)) <= GRAB);
                    setCursor(Cursor.getPredefinedCursor(edge ? Cursor.E_RESIZE_CURSOR : Cursor.HAND_CURSOR));
                }
            };
            addMouseListener(ma);
            addMouseMotionListener(ma);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0;
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            long now = AlcTime.ms();
            g.setFont(FONT_SMALL);
            FontMetrics fm = g.getFontMetrics();
            for (int i = 0; i < AlcAudioBands.COUNT; i++) {
                int y = i * ROW;
                AlcAudioBands.Band b = bands.bands[i];
                Color c = BAND_COLORS[i];
                if (i == selected) {
                    g.setColor(AlcTheme.highlight());
                    g.fillRoundRect(0, y + 1, w, ROW - 2, 6, 6);
                    g.setColor(c);
                    g.drawRoundRect(0, y + 1, w - 1, ROW - 3, 6, 6);
                }
                // hit light for drums
                boolean drum = AlcAudioBands.DRUM[i];
                boolean lit = drum && now < flashUntil[i];
                g.setColor(lit ? c : (drum ? AlcTheme.CELADON_GREEN : c));
                g.fillOval(6, y + 5, 8, 8);
                g.setColor(AlcTheme.text());
                g.drawString(AlcAudioBands.NAMES[i], 18, y + 13);
                g.setColor(AlcTheme.textDim());
                String r = AlcAudioBands.rangeText(b);
                g.drawString(r, w - fm.stringWidth(r) - 6, y + 13);
                // strip
                int sy = y + STRIP_Y;
                g.setColor(AlcTheme.box());
                g.fillRoundRect(4, sy, w - 8, STRIP_H, 4, 4);
                int x0 = Math.round(xOf(b.lo, w)), x1 = Math.round(xOf(b.hi, w));
                x0 = Math.max(4, x0);
                x1 = Math.min(w - 4, x1);
                g.setColor(c);
                g.fillRoundRect(x0, sy, Math.max(4, x1 - x0), STRIP_H, 4, 4);
                g.setColor(AlcTheme.text());
                g.fillRoundRect(x0 - 2, sy - 3, 4, STRIP_H + 6, 2, 2);
                if (i != AlcAudioBands.HIGHS) {
                    g.fillRoundRect(x1 - 2, sy - 3, 4, STRIP_H + 6, 2, 2);
                }
            }
        }
    }

    private final java.util.List<Component> meters = new java.util.ArrayList<Component>();

    /** Level meter */
    private final class Meter extends JComponent {

        Meter() {
            setPreferredSize(new Dimension(200, 10));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 10));
            meters.add(this);
        }

        @Override
        protected void paintComponent(Graphics g) {
            int w = getWidth();
            g.setColor(AlcTheme.box());
            g.fillRect(0, 2, w, 6);
            g.setColor(AlcTheme.CRACKLE);
            g.fillRect(0, 2, Math.round(w * Math.min(1f, audio.getLevel())), 6);
        }
    }

    // ---------------------------------------------------------------- docking

    /** Where the panel sits when docked: just left of the main window, or over its left
     *  side when there is no room on the screen (full screen, maximised) */
    private Rectangle dockBounds() {
        Window o = getOwner();
        Rectangle w = o.getBounds();
        GraphicsConfiguration gc = o.getGraphicsConfiguration();
        Rectangle scr = gc.getBounds();
        Insets in = Toolkit.getDefaultToolkit().getScreenInsets(gc);
        Rectangle area = new Rectangle(scr.x + in.left, scr.y + in.top, scr.width - in.left - in.right, scr.height - in.top - in.bottom);
        int width = Math.max(MIN_W, getWidth());
        int x = w.x - width;
        if (x < area.x) {
            x = Math.max(w.x, area.x);
        }
        int y = Math.max(area.y, w.y);
        int bottom = Math.min(area.y + area.height, w.y + w.height);
        int h = userHeight > 0 ? userHeight : bottom - y;
        h = Math.min(h, area.y + area.height - y);
        return new Rectangle(x, y, width, Math.max(240, h));
    }

    private void dock() {
        placing = true;
        Rectangle b = dockBounds();
        placedHeight = b.height;
        setBounds(b);
        placing = false;
    }

    private static boolean onScreen(Point p) {
        for (GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
            if (d.getDefaultConfiguration().getBounds().contains(p.x + 20, p.y + 20)) {
                return true;
            }
        }
        return false;
    }

    private void copyShortcuts() {
        InputMap from = ((JFrame) getOwner()).getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        InputMap to = getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        KeyStroke[] keys = from.allKeys();
        if (keys != null) {
            for (KeyStroke k : keys) {
                to.put(k, from.get(k));
            }
        }
    }

    // ---------------------------------------------------------------- pieces

    /** The panel's contents: always as wide as the panel, scrolling up and down */
    private static final class Column extends JPanel implements Scrollable {

        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        public int getScrollableUnitIncrement(Rectangle r, int o, int d) {
            return 16;
        }

        public int getScrollableBlockIncrement(Rectangle r, int o, int d) {
            return r.height - 32;
        }

        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }

    private static JPanel section(String name) {
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.PAGE_AXIS));
        p.setOpaque(false);
        p.setBorder(new EmptyBorder(8, 12, 10, 12));
        JLabel l = new JLabel(name);
        l.setFont(FONT_SMALL_BOLD);
        l.setForeground(AlcTheme.accent());
        p.add(left(l));
        p.add(gap(6));
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        return p;
    }

    private static JLabel dim(String text) {
        JLabel l = new JLabel(text);
        l.setFont(FONT_SMALL);
        l.setForeground(AlcTheme.textDim());
        return l;
    }

    private static JSlider slider(int min, int max, int value) {
        JSlider s = new JSlider(min, max, Math.max(min, Math.min(max, value)));
        s.setOpaque(false);
        s.setFocusable(false);
        return s;
    }

    private static JComponent left(JComponent c) {
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        return c;
    }

    /** Stretch across the panel, as tall as it wants to be (even when that changes later) */
    private static JComponent full(JComponent c) {
        JPanel wrap = new JPanel(new BorderLayout()) {

            @Override
            public Dimension getMaximumSize() {
                return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
            }
        };
        wrap.setOpaque(false);
        wrap.add(c, BorderLayout.CENTER);
        wrap.setAlignmentX(Component.LEFT_ALIGNMENT);
        return wrap;
    }

    private static Component gap(int h) {
        Component c = Box.createVerticalStrut(h);
        ((JComponent) c).setAlignmentX(Component.LEFT_ALIGNMENT);
        return c;
    }

    private static JComponent line() {
        JPanel l = new JPanel();
        l.setBackground(AlcTheme.line());
        l.setPreferredSize(new Dimension(1, 1));
        l.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1));
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        return l;
    }
}
