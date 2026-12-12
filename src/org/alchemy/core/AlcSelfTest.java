/*
 *  This file is part of Kinseam (a fork of Alchemy).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.prefs.Preferences;
import javax.sound.midi.MidiDevice;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.Sequencer;
import javax.sound.midi.Synthesizer;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Line;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.TargetDataLine;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

/**
 * Kinseam Self-Test: one plain-text report of what works on this computer
 * (graphics card, Spout or Syphon, NDI, music input, MIDI) and the last errors,
 * for sending to whoever helps when something does not work.
 * Written to kinseam-selftest.txt in Kinseam's folder.
 */
public final class AlcSelfTest {

    static final String FILE_NAME = "kinseam-selftest.txt";
    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/selftest");
    /** Whether the parts Kinseam needs passed in the last run */
    private static volatile boolean requiredPassed;

    private AlcSelfTest() {
    }

    /** The version stamped into the jar by build.sh, or "dev" */
    static String version() {
        InputStream in = AlcSelfTest.class.getResourceAsStream("/org/alchemy/data/version.txt");
        if (in == null) {
            return "dev";
        }
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            String v = r.readLine();
            r.close();
            return v == null || v.trim().length() == 0 ? "dev" : v.trim();
        } catch (Exception e) {
            return "dev";
        }
    }

    /** Run every check, write kinseam-selftest.txt and return the report */
    static synchronized String run() {
        boolean mac = Alchemy.OS == AlcConstants.OS_MAC;
        StringBuilder sb = new StringBuilder();
        line(sb, "Kinseam", version());
        line(sb, "Date", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z").format(new Date()));
        line(sb, "Machine", mac ? command("sysctl", "-n", "hw.model") : System.getProperty("os.arch"));
        line(sb, "Chip", chip(mac));
        line(sb, "OS", System.getProperty("os.name") + " " + System.getProperty("os.version") + " (" + System.getProperty("os.arch") + ")");
        line(sb, "Java", System.getProperty("java.version") + " " + System.getProperty("java.vm.name"));
        String gpu;
        try {
            gpu = AlcGpu.probe();
        } catch (Throwable t) {
            gpu = "CRASH " + t;
        }
        line(sb, "Graphics card", gpu);
        String out = AlcSpout.probePlatform();
        line(sb, mac ? "Syphon" : "Spout", out);
        String ndi;
        try {
            ndi = AlcNdi.get().probe();
        } catch (Throwable t) {
            ndi = "FAIL " + t;
        }
        line(sb, "NDI", ndi);
        line(sb, "Music input", musicInput());
        line(sb, "MIDI", midiInputs());
        sb.append("Recent errors:\n");
        sb.append(recentErrors(20));
        requiredPassed = !gpu.startsWith("CRASH") && !out.startsWith("FAIL");
        String report = sb.toString();
        try {
            Writer w = new OutputStreamWriter(new FileOutputStream(new File(System.getProperty("user.dir"), FILE_NAME)), "UTF-8");
            w.write(report);
            w.close();
        } catch (Exception e) {
            System.err.println("Kinseam: could not write " + FILE_NAME + ": " + e);
        }
        return report;
    }

    static boolean requiredPassed() {
        return requiredPassed;
    }

    private static void line(StringBuilder sb, String key, String value) {
        sb.append(key).append(": ").append(value == null || value.length() == 0 ? "unknown" : value.replace('\n', ' ')).append('\n');
    }

    private static String chip(boolean mac) {
        if (mac) {
            return command("sysctl", "-n", "machdep.cpu.brand_string");
        }
        String id = System.getenv("PROCESSOR_IDENTIFIER");
        if (id != null) {
            return id;
        }
        File cpu = new File("/proc/cpuinfo");
        if (cpu.isFile()) {
            try {
                BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(cpu), "UTF-8"));
                try {
                    String l;
                    while ((l = r.readLine()) != null) {
                        if (l.startsWith("model name")) {
                            return l.substring(l.indexOf(':') + 1).trim();
                        }
                    }
                } finally {
                    r.close();
                }
            } catch (Exception e) {
                // fall through
            }
        }
        return System.getProperty("os.arch");
    }

    /** First line a small system command prints, or "unknown" */
    private static String command(String... cmd) {
        try {
            Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), "UTF-8"));
            String l = r.readLine();
            r.close();
            p.waitFor();
            return l == null ? "unknown" : l.trim();
        } catch (Exception e) {
            return "unknown";
        }
    }

    private static String musicInput() {
        try {
            Line.Info want = new Line.Info(TargetDataLine.class);
            for (Mixer.Info mi : AudioSystem.getMixerInfo()) {
                if (AudioSystem.getMixer(mi).isLineSupported(want)) {
                    return mi.getName();
                }
            }
        } catch (Throwable t) {
            return "none (" + t.getClass().getSimpleName() + ")";
        }
        return "none";
    }

    private static String midiInputs() {
        List<String> names = new ArrayList<String>();
        try {
            for (MidiDevice.Info i : MidiSystem.getMidiDeviceInfo()) {
                MidiDevice d = MidiSystem.getMidiDevice(i);
                if (d instanceof Sequencer || d instanceof Synthesizer || d.getMaxTransmitters() == 0) {
                    continue;
                }
                if (!names.contains(i.getName())) {
                    names.add(i.getName());
                }
            }
        } catch (Throwable t) {
            return "none (" + t.getClass().getSimpleName() + ")";
        }
        if (names.isEmpty()) {
            return "none";
        }
        StringBuilder sb = new StringBuilder();
        for (String n : names) {
            sb.append(sb.length() > 0 ? ", " : "").append(n);
        }
        return sb.toString();
    }

    private static String recentErrors(int lines) {
        File f = new File(System.getProperty("user.dir"), "kinseam-err.txt");
        if (!f.isFile()) {
            return "(none)\n";
        }
        try {
            ArrayList<String> all = new ArrayList<String>();
            BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
            try {
                String l;
                while ((l = r.readLine()) != null) {
                    all.add(l);
                    if (all.size() > lines) {
                        all.remove(0);
                    }
                }
            } finally {
                r.close();
            }
            if (all.isEmpty()) {
                return "(none)\n";
            }
            StringBuilder sb = new StringBuilder();
            for (String l : all) {
                sb.append(l).append('\n');
            }
            return sb.toString();
        } catch (Exception e) {
            return "(could not read kinseam-err.txt: " + e + ")\n";
        }
    }

    // ------------------------------------------------------------ dialog

    /** Help > Kinseam Self-Test...: run the checks away from the screen thread, then show the report */
    static void showDialog() {
        new Thread("Kinseam Self-Test") {

            @Override
            public void run() {
                final String report = AlcSelfTest.run();
                SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        dialog(report);
                    }
                });
            }
        }.start();
    }

    private static void dialog(final String report) {
        final JDialog d = new JDialog(Alchemy.window, "Kinseam Self-Test", false);
        JTextArea text = new JTextArea(report, 24, 80);
        text.setEditable(false);
        text.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        text.setCaretPosition(0);
        JButton copy = new JButton("Copy");
        copy.setToolTipText("Copy the report, to paste in a message");
        copy.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(report), null);
            }
        });
        JButton close = new JButton("Close");
        close.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                d.dispose();
            }
        });
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(copy);
        buttons.add(close);
        d.getContentPane().add(new JScrollPane(text), BorderLayout.CENTER);
        d.getContentPane().add(buttons, BorderLayout.SOUTH);
        d.pack();
        d.setLocationRelativeTo(Alchemy.window);
        d.setVisible(true);
    }

    /** On the Mac, the first start of a new version shows the self-test once */
    static void checkAtStartup() {
        if (Alchemy.OS != AlcConstants.OS_MAC) {
            return;
        }
        String v = version();
        if (!v.equals(PREFS.get("lastVersion", ""))) {
            PREFS.put("lastVersion", v);
            showDialog();
        }
    }
}
