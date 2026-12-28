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
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.prefs.Preferences;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.table.AbstractTableModel;

/**
 * Kinseam: every MIDI mapping in one place (Settings > Keyboard &amp; MIDI, the MIDI tab).
 * The table lists what each knob, fader and pad drives - brush controls, presets, songs,
 * the toolbar and Freeze - with its channel and controller. Add, edit, learn again and
 * delete them here. Below, the MIDI monitor shows every message as it arrives.
 */
final class AlcMidiPanel extends JPanel {

    private static final String FREEZE = "Freeze";
    private final MapModel mapModel = new MapModel();
    private final JTable mapTable = new JTable(mapModel);
    private final MonitorModel monModel = new MonitorModel();
    private final JTable monTable = new JTable(monModel);
    private final JLabel devices = new JLabel(" ");
    private final JLabel hint = new JLabel(" ");
    private boolean paused;

    AlcMidiPanel() {
        super(new BorderLayout(0, 6));
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        AlcMidi.get().use();

        // --- mappings
        mapTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        mapTable.setRowHeight(22);
        mapTable.getColumnModel().getColumn(0).setPreferredWidth(260);
        mapTable.addMouseListener(new MouseAdapter() {

            @Override
            public void mouseReleased(MouseEvent e) {
                if (AlcTap.doubleTap(e)) {   // (on release: a pen's tap sends no click)
                    edit();
                }
            }
        });
        JButton add = new JButton("Add...");
        add.setToolTipText("Map a control to a knob, fader or pad");
        JButton edit = new JButton("Edit...");
        edit.setToolTipText("Change the knob or pad, channel or controller of the selected mapping (double-click works too)");
        JButton learn = new JButton("Learn");
        learn.setToolTipText("Move a knob or press a pad for the selected mapping");
        JButton delete = new JButton("Delete");
        delete.setToolTipText("Remove the selected mapping");
        JButton rescan = new JButton("Find controllers");
        rescan.setToolTipText("Look again for MIDI controllers (after plugging one in)");
        add.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                editDialog(null);
            }
        });
        edit.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                edit();
            }
        });
        learn.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                learnSelected();
            }
        });
        delete.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                deleteSelected();
            }
        });
        rescan.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                AlcMidi.get().close();
                AlcMidi.get().use();
                showDevices();
            }
        });
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        buttons.add(add);
        buttons.add(edit);
        buttons.add(learn);
        buttons.add(delete);
        buttons.add(new JLabel("   "));
        buttons.add(rescan);

        JPanel top = new JPanel(new BorderLayout(0, 4));
        JLabel title = new JLabel("MIDI mappings");
        title.setFont(title.getFont().deriveFont(Font.BOLD));
        title.setForeground(AlcTheme.accent());
        JPanel head = new JPanel(new BorderLayout());
        head.add(title, BorderLayout.WEST);
        head.add(devices, BorderLayout.EAST);
        top.add(head, BorderLayout.NORTH);
        top.add(new JScrollPane(mapTable), BorderLayout.CENTER);
        JPanel south = new JPanel(new BorderLayout());
        south.add(buttons, BorderLayout.NORTH);
        hint.setForeground(AlcTheme.textDim());
        south.add(hint, BorderLayout.SOUTH);
        top.add(south, BorderLayout.SOUTH);

        // --- monitor
        monTable.setRowHeight(20);
        monTable.getColumnModel().getColumn(0).setPreferredWidth(70);
        monTable.getColumnModel().getColumn(1).setPreferredWidth(170);
        monTable.getColumnModel().getColumn(6).setPreferredWidth(220);
        final JButton pause = new JButton("Pause");
        pause.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                paused = !paused;
                pause.setText(paused ? "Resume" : "Pause");
            }
        });
        JButton clear = new JButton("Clear");
        clear.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                monModel.rows.clear();
                monModel.fireTableDataChanged();
            }
        });
        JPanel monHead = new JPanel(new BorderLayout());
        JLabel monTitle = new JLabel("MIDI in - every message as it arrives");
        monTitle.setFont(monTitle.getFont().deriveFont(Font.BOLD));
        monTitle.setForeground(AlcTheme.accent());
        monHead.add(monTitle, BorderLayout.WEST);
        JPanel monButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        monButtons.add(pause);
        monButtons.add(clear);
        monHead.add(monButtons, BorderLayout.EAST);
        JPanel bottom = new JPanel(new BorderLayout(0, 4));
        bottom.add(monHead, BorderLayout.NORTH);
        bottom.add(new JScrollPane(monTable), BorderLayout.CENTER);

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, top, bottom);
        split.setResizeWeight(0.55);
        split.setBorder(null);
        add(split, BorderLayout.CENTER);

        AlcMidi.get().addMonitor(new AlcMidi.Monitor() {

            public void message(final String device, final int channel, final int id, final int value) {
                SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        if (paused || !isShowing()) {
                            return;
                        }
                        monModel.add(device, channel, id, value);
                    }
                });
            }
        });
        // the Value column follows the knobs
        new Timer(200, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (isShowing() && mapModel.getRowCount() > 0) {
                    mapModel.fireTableRowsUpdated(0, mapModel.getRowCount() - 1);
                }
            }
        }).start();
        reload();
    }

    /** Read the mappings again (when the tab is shown) */
    void reload() {
        int sel = mapTable.getSelectedRow();
        String keep = sel >= 0 && sel < mapModel.keys.size() ? mapModel.keys.get(sel) : null;
        mapModel.keys.clear();
        mapModel.ids.clear();
        for (Map.Entry<String, Integer> en : AlcMidiMap.get().allBindings().entrySet()) {
            mapModel.keys.add(en.getKey());
            mapModel.ids.add(en.getValue());
        }
        int fz = AlcLive.get().getMidiControl();
        if (fz >= 0) {
            mapModel.keys.add(0, FREEZE);
            mapModel.ids.add(0, fz);
        }
        mapModel.fireTableDataChanged();
        if (keep != null && mapModel.keys.indexOf(keep) >= 0) {
            int i = mapModel.keys.indexOf(keep);
            mapTable.setRowSelectionInterval(i, i);
        }
        hint.setText(mapModel.keys.isEmpty() ? "Nothing mapped yet. Add one here, or right-click any brush control > Learn MIDI."
                : mapModel.keys.size() + " mappings.  Right-clicking a control > Learn MIDI adds them too.");
        showDevices();
    }

    private void showDevices() {
        List<String> d = AlcMidi.get().getDeviceNames();
        devices.setText(d.isEmpty() ? "No MIDI controllers found" : "Controllers: " + join(d));
        devices.setForeground(d.isEmpty() ? AlcTheme.notice() : AlcTheme.textDim());
    }

    private static String join(List<String> l) {
        StringBuilder b = new StringBuilder();
        for (String s : l) {
            b.append(b.length() == 0 ? "" : ", ").append(s);
        }
        return b.toString();
    }

    private String selectedKey() {
        int r = mapTable.getSelectedRow();
        return r >= 0 && r < mapModel.keys.size() ? mapModel.keys.get(r) : null;
    }

    private void edit() {
        String k = selectedKey();
        if (k == null) {
            hint.setText("Select a mapping first");
            return;
        }
        editDialog(k);
    }

    private void deleteSelected() {
        final String k = selectedKey();
        if (k == null) {
            hint.setText("Select a mapping first");
            return;
        }
        if (JOptionPane.showConfirmDialog(this, "Remove the MIDI mapping for " + pretty(k) + "?", "Delete mapping",
                JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) {
            return;
        }
        if (k.equals(FREEZE)) {
            AlcLive.get().setMidiControl(-1);
        } else {
            AlcMidiMap.get().unbind(k);
        }
        reload();
    }

    private void learnSelected() {
        final String k = selectedKey();
        if (k == null) {
            hint.setText("Select a mapping first");
            return;
        }
        hint.setText("Move a knob or press a pad for " + pretty(k) + "...");
        AlcMidi.get().learnNext(new AlcMidi.Listener() {

            public void control(final int id, int value) {
                final int ch = AlcMidi.get().lastChannel();
                final String dev = AlcMidi.get().lastDevice();
                SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        if (k.equals(FREEZE)) {
                            AlcLive.get().setMidiControl(id);
                        } else {
                            AlcMidiMap.get().bind(k, id, ch, dev);
                        }
                        reload();
                        hint.setText(pretty(k) + " = " + AlcMidi.describe(id) + (ch > 0 ? ", channel " + ch : "") + ", " + dev);
                    }
                });
            }
        });
    }

    /** Add (key null) or edit a mapping */
    private void editDialog(final String key) {
        final JDialog d = new JDialog(SwingUtilities.getWindowAncestor(this), key == null ? "Add MIDI mapping" : "Edit MIDI mapping",
                java.awt.Dialog.ModalityType.APPLICATION_MODAL);
        // what it drives
        final JComboBox control = new JComboBox();
        List<String> all = new ArrayList<String>();
        all.add(FREEZE);
        all.addAll(AlcMidiMap.get().knownControls());
        List<String> pads = presetKeys();
        pads.addAll(AlcScenes.midiKeys());
        pads.addAll(AlcClips.midiKeys());
        pads.add(AlcReplayUi.MIDI_KEY);
        pads.add(AlcShowLog.MIDI_KEY);
        pads.add(AlcShowList.NEXT_KEY);
        pads.add(AlcShowList.BACK_KEY);
        for (String p : pads) {
            if (!all.contains(p)) {
                all.add(p);
            }
        }
        for (String k : AlcMidiMap.get().allBindings().keySet()) {
            if (!all.contains(k)) {
                all.add(k);
            }
        }
        final List<String> keys = new ArrayList<String>();
        for (String k : all) {
            keys.add(k);
            control.addItem(pretty(k));
        }
        if (key != null) {
            control.setSelectedIndex(Math.max(0, keys.indexOf(key)));
            control.setEnabled(false);
        }
        // what drives it
        final JComboBox type = new JComboBox(new String[]{"Note (pad / key)", "CC (knob / fader)"});
        final JSpinner number = new JSpinner(new SpinnerNumberModel(0, 0, 127, 1));
        final JComboBox channel = new JComboBox();
        channel.addItem("Any");
        for (int i = 1; i <= 16; i++) {
            channel.addItem(String.valueOf(i));
        }
        final JComboBox device = new JComboBox();
        device.addItem("Any controller");
        for (String n : AlcMidi.get().getDeviceNames()) {
            device.addItem(n);
        }
        if (key != null) {
            Integer id = key.equals(FREEZE) ? Integer.valueOf(AlcLive.get().getMidiControl()) : AlcMidiMap.get().getBinding(key);
            if (id != null && id >= 0) {
                type.setSelectedIndex(id >= AlcMidi.CC ? 1 : 0);
                number.setValue(id >= AlcMidi.CC ? id - AlcMidi.CC : id);
            }
            Object[] src = key.equals(FREEZE) ? new Object[]{0, ""} : AlcMidiMap.get().getSource(key);
            channel.setSelectedIndex(Math.max(0, Math.min(16, (Integer) src[0])));
            String dev = (String) src[1];
            if (dev.length() > 0) {
                boolean found = false;
                for (int i = 0; i < device.getItemCount(); i++) {
                    found |= dev.equals(device.getItemAt(i));
                }
                if (!found) {
                    device.addItem(dev);   // a controller that isn't plugged in now
                }
                device.setSelectedItem(dev);
            }
        }
        final JLabel learnState = new JLabel(" ");
        learnState.setForeground(AlcTheme.textDim());
        JButton learn = new JButton("Learn from controller");
        learn.setToolTipText("Move a knob or press a pad: type, number, channel and controller are filled in");
        learn.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                learnState.setText("Move a knob or press a pad...");
                AlcMidi.get().learnNext(new AlcMidi.Listener() {

                    public void control(final int id, int value) {
                        final int ch = AlcMidi.get().lastChannel();
                        final String dev = AlcMidi.get().lastDevice();
                        SwingUtilities.invokeLater(new Runnable() {

                            public void run() {
                                type.setSelectedIndex(id >= AlcMidi.CC ? 1 : 0);
                                number.setValue(id >= AlcMidi.CC ? id - AlcMidi.CC : id);
                                channel.setSelectedIndex(Math.max(0, Math.min(16, ch)));
                                boolean found = false;
                                for (int i = 0; i < device.getItemCount(); i++) {
                                    found |= dev.equals(device.getItemAt(i));
                                }
                                if (!found) {
                                    device.addItem(dev);
                                }
                                device.setSelectedItem(dev);
                                learnState.setText("Got " + AlcMidi.describe(id) + ", channel " + ch + " from " + dev);
                            }
                        });
                    }
                });
            }
        });
        final boolean freezeOnly = key != null && key.equals(FREEZE);
        control.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                boolean fz = keys.get(Math.max(0, control.getSelectedIndex())).equals(FREEZE);
                channel.setEnabled(!fz);
                device.setEnabled(!fz);
            }
        });
        channel.setEnabled(!freezeOnly);
        device.setEnabled(!freezeOnly);

        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 4, 4, 4);
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;
        Object[][] rows = {{"Control", control}, {"Type", type}, {"Number", number}, {"Channel", channel}, {"Controller", device}};
        for (int i = 0; i < rows.length; i++) {
            c.gridx = 0;
            c.gridy = i;
            c.weightx = 0;
            form.add(new JLabel((String) rows[i][0]), c);
            c.gridx = 1;
            c.weightx = 1;
            form.add((Component) rows[i][1], c);
        }
        c.gridx = 1;
        c.gridy = rows.length;
        form.add(learn, c);
        c.gridy++;
        form.add(learnState, c);

        JButton ok = new JButton(key == null ? "Add" : "Save");
        JButton cancel = new JButton("Cancel");
        ok.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                String k = keys.get(Math.max(0, control.getSelectedIndex()));
                int n = (Integer) number.getValue();
                int id = type.getSelectedIndex() == 1 ? AlcMidi.CC + n : n;
                int ch = channel.getSelectedIndex();
                String dev = device.getSelectedIndex() <= 0 ? "" : String.valueOf(device.getSelectedItem());
                if (k.equals(FREEZE)) {
                    AlcLive.get().setMidiControl(id);
                } else {
                    AlcMidiMap.get().bind(k, id, ch, dev);
                }
                AlcMidi.get().cancelLearn();
                d.dispose();
                reload();
                int row = mapModel.keys.indexOf(k);
                if (row >= 0) {
                    mapTable.setRowSelectionInterval(row, row);
                }
            }
        });
        cancel.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                AlcMidi.get().cancelLearn();
                d.dispose();
            }
        });
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        bar.add(ok);
        bar.add(cancel);
        JPanel root = new JPanel(new BorderLayout(0, 8));
        root.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        root.add(form, BorderLayout.CENTER);
        root.add(bar, BorderLayout.SOUTH);
        d.setContentPane(root);
        d.pack();
        d.setSize(Math.max(d.getWidth(), 460), d.getHeight());
        d.setLocationRelativeTo(this);
        d.setVisible(true);
    }

    /** "preset:Brush/Name" for every saved preset */
    private static List<String> presetKeys() {
        List<String> out = new ArrayList<String>();
        try {
            Preferences root = Preferences.userRoot().node("org/alchemy/presets");
            for (String brush : root.childrenNames()) {
                for (String name : root.node(brush).childrenNames()) {
                    out.add(AlcPresets.MIDI_PREFIX + brush + "/" + name);
                }
            }
        } catch (Exception ex) {
        }
        return out;
    }

    /** A mapping's key as people read it: "Pulse Shapes > Size", "Preset: Glitter > Wild" */
    static String pretty(String key) {
        if (key.equals(FREEZE)) {
            return "Freeze";
        }
        String k = key;
        String pre = "";
        if (k.startsWith(AlcPresets.MIDI_PREFIX)) {
            k = k.substring(AlcPresets.MIDI_PREFIX.length());
            pre = "Preset: ";
        } else if (k.startsWith(AlcScenes.DROP_PREFIX)) {
            return "Scene on the next drop: " + k.substring(AlcScenes.DROP_PREFIX.length());
        } else if (k.startsWith(AlcScenes.MIDI_PREFIX)) {
            return "Scene: " + k.substring(AlcScenes.MIDI_PREFIX.length());
        } else if (k.equals(AlcClips.RECORD_KEY)) {
            return "Record clip (press again to stop)";
        } else if (k.equals(AlcShowLog.MIDI_KEY)) {
            return "Mark this (in the Show Log, with a replay)";
        } else if (k.equals(AlcShowList.NEXT_KEY)) {
            return "Show List: next brush";
        } else if (k.equals(AlcShowList.BACK_KEY)) {
            return "Show List: previous brush";
        } else if (k.equals(AlcReplayUi.MIDI_KEY)) {
            return "Save replay (the last seconds as a video)";
        } else if (k.startsWith(AlcClips.MIDI_PREFIX)) {
            return "Clip: " + k.substring(AlcClips.MIDI_PREFIX.length());
        } else if (k.startsWith(AlcBrushList.BRUSH_PREFIX)) {
            return "Brush: " + k.substring(AlcBrushList.BRUSH_PREFIX.length());
        } else if (k.startsWith(AlcBrushList.VARIATION_PREFIX)) {
            k = k.substring(AlcBrushList.VARIATION_PREFIX.length());
            pre = "Variation: ";
        }
        return pre + k.replaceFirst("/", "  >  ");
    }

    /** The controls a message drives (for the monitor) */
    private String drives(int id) {
        StringBuilder b = new StringBuilder();
        if (AlcLive.get().getMidiControl() == id) {
            b.append("Freeze");
        }
        for (Map.Entry<String, Integer> en : AlcMidiMap.get().allBindings().entrySet()) {
            if (en.getValue() == id) {
                b.append(b.length() == 0 ? "" : ", ").append(pretty(en.getKey()));
            }
        }
        return b.toString();
    }

    // ------------------------------------------------------------ table models

    private final class MapModel extends AbstractTableModel {

        final List<String> keys = new ArrayList<String>();
        final List<Integer> ids = new ArrayList<Integer>();
        final String[] cols = {"Control", "Type", "Number", "Channel", "Controller", "Value"};

        public int getRowCount() {
            return keys.size();
        }

        public int getColumnCount() {
            return cols.length;
        }

        @Override
        public String getColumnName(int c) {
            return cols[c];
        }

        public Object getValueAt(int r, int c) {
            String k = keys.get(r);
            int id = ids.get(r);
            Object[] src = k.equals(FREEZE) ? new Object[]{0, ""} : AlcMidiMap.get().getSource(k);
            switch (c) {
                case 0:
                    return pretty(k);
                case 1:
                    return id >= AlcMidi.CC ? "CC" : "Note";
                case 2:
                    return id >= AlcMidi.CC ? id - AlcMidi.CC : id;
                case 3:
                    return (Integer) src[0] <= 0 ? "Any" : String.valueOf(src[0]);
                case 4:
                    return ((String) src[1]).length() == 0 ? "Any" : src[1];
                default:
                    return AlcMidi.get().getValue(id);
            }
        }
    }

    private final class MonitorModel extends AbstractTableModel {

        final List<Object[]> rows = new ArrayList<Object[]>();
        final String[] cols = {"Time", "Controller", "Channel", "Type", "Number", "Value", "Drives"};
        private final SimpleDateFormat fmt = new SimpleDateFormat("HH:mm:ss");

        void add(String device, int channel, int id, int value) {
            rows.add(0, new Object[]{fmt.format(new Date()), device, channel, id >= AlcMidi.CC ? "CC" : "Note",
                id >= AlcMidi.CC ? id - AlcMidi.CC : id, value, drives(id)});
            if (rows.size() > 300) {
                rows.remove(rows.size() - 1);
            }
            fireTableDataChanged();
        }

        public int getRowCount() {
            return rows.size();
        }

        public int getColumnCount() {
            return cols.length;
        }

        @Override
        public String getColumnName(int c) {
            return cols[c];
        }

        public Object getValueAt(int r, int c) {
            return rows.get(r)[c];
        }
    }
}
