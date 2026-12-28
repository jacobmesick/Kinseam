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

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.EventQueue;
import java.awt.HeadlessException;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.UIManager;
import javax.swing.filechooser.FileSystemView;

class AlcFileChooser extends JFileChooser implements AlcConstants {

    /** How long asking the system may take before a waiting window shows */
    private static final int PATIENCE_MS = 150;
    /** An answer that took this long means something had to wake up: it is asked again before the file window asks */
    static int slowMs = 1000;
    /** What a file window asks the system about: the desktop, every drive, the network. A sleeping drive takes seconds. */
    static Runnable asking = new Runnable() {

        public void run() {
            FileSystemView v = FileSystemView.getFileSystemView();
            v.getRoots();
            try {
                FileSystemView.class.getMethod("getChooserComboBoxFiles").invoke(v);   // Java 9 and up
            } catch (Exception e) {
                // older Java: the drives below are most of it
            }
            for (File drive : File.listRoots()) {
                drive.isDirectory();
            }
        }
    };
    private static FutureTask<Boolean> question;
    /** a drive stayed slow: file windows do without the list of drives and places */
    private static boolean without;
    private static JDialog waiting;

    /**
     * Call on the Swing thread before making a file window: gets the slow questions to the system answered in the
     * background, so the drawing and everything that goes out keep running. False: the person gave up waiting.
     */
    static boolean ready() {
        if (question == null) {
            final Runnable ask = asking;
            final int slow = slowMs;
            question = new FutureTask<Boolean>(new Callable<Boolean>() {

                public Boolean call() {
                    return took(ask) > slow && took(ask) > slow;
                }
            }) {

                @Override
                protected void done() {
                    EventQueue.invokeLater(new Runnable() {

                        public void run() {
                            if (waiting != null) {
                                waiting.dispose();
                            }
                        }
                    });
                }
            };
            Thread t = new Thread(question, "Kinseam file window");
            t.setDaemon(true);
            t.start();
        }
        try {
            without = question.get(PATIENCE_MS, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            waitFor();
            if (!question.isDone()) {
                return false;   // given up; the question goes on, and the next try joins it
            }
            try {
                without = question.get();
            } catch (Exception ex) {
                without = false;
            }
        } catch (Exception e) {
            without = false;
        }
        question = null;
        return true;
    }

    private static long took(Runnable ask) {
        long t = System.nanoTime();
        try {
            ask.run();
        } catch (RuntimeException e) {
            // the file window copes, or shows what is wrong
        }
        return (System.nanoTime() - t) / 1000000;
    }

    /** Shown until the question is answered (the frame clock, the sound and the outputs go on behind it) */
    private static void waitFor() {
        waiting = new JDialog(Alchemy.window, "Opening the file window", true);
        JPanel p = new JPanel(new BorderLayout(12, 12));
        p.setBorder(BorderFactory.createEmptyBorder(16, 18, 14, 18));
        p.add(new JLabel("<html>Waiting for a drive to answer. One that sleeps, or is on the<br>network, can take a few seconds.</html>"), BorderLayout.CENTER);
        JButton cancel = new JButton("Cancel");
        cancel.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                waiting.dispose();
            }
        });
        JPanel south = new JPanel();
        south.add(cancel);
        p.add(south, BorderLayout.SOUTH);
        waiting.setContentPane(p);
        waiting.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        waiting.pack();
        waiting.setLocationRelativeTo(Alchemy.window);
        if (!question.isDone()) {
            waiting.setVisible(true);
        }
        waiting.dispose();
        waiting = null;
    }

    private static void places(JFileChooser c) {
        if (without) {
            c.putClientProperty("FileChooser.useShellFolder", Boolean.FALSE);
        }
    }

    /** The system's own file window, without the format endings of Export */
    static class Plain extends JFileChooser {

        Plain(File folder) {
            super(folder);
        }

        @Override
        public void updateUI() {
            places(this);
            super.updateUI();
        }
    }

    @Override
    public void updateUI() {
        places(this);   // read while the window is built
        super.updateUI();
    }

    AlcFileChooser() {
        super();
    }

    AlcFileChooser(String currentDirectoryPath) {
        super(currentDirectoryPath);
    }

    AlcFileChooser(File currentDirectory) {
        super(currentDirectory);
    }

    @Override
    protected JDialog createDialog(Component parent) throws HeadlessException {
        JDialog dialog = super.createDialog(parent);
        Point p = AlcUtil.calculateCenter(dialog);
        dialog.setLocation(p.x, p.y);
        dialog.setResizable(false);
        return dialog;
    }

    /** Display a warning dialog when overwriting a file */
    @Override
    public void approveSelection() {

        if (this.getDialogType() == SAVE_DIALOG) {

            // First get the selected format
            String format = this.getFileFilter().getDescription();
            // Use the first three letters as the extension
            String ext = format.substring(0, 3).toLowerCase();
            // Check the extension is properly added
            File fileWithExtension = AlcUtil.addFileExtension(this.getSelectedFile(), ext);

            if (fileWithExtension.exists()) {

                String title, message;
                Object[] options = new Object[2];
                if (Alchemy.OS == OS_MAC) {
                    title = "";
                    message =
                            "<html>" + UIManager.get("OptionPane.css") +
                            "<b>\"" + fileWithExtension.getName() + "\" " + Alchemy.bundle.getString("existsMacDialogTitle") + "</b>" +
                            "<p>" + Alchemy.bundle.getString("existsMacDialogMessage");
                    options[0] = Alchemy.bundle.getString("replace");
                    options[1] = Alchemy.bundle.getString("cancel");
                } else {
                    title = Alchemy.bundle.getString("existsWinDialogTitle");
                    message = "\"" + fileWithExtension.getName() + "\" " + Alchemy.bundle.getString("existsWinDialogMessage");
                    options[0] = Alchemy.bundle.getString("yes");
                    options[1] = Alchemy.bundle.getString("no");
                }


                int result = JOptionPane.showOptionDialog(
                        Alchemy.window,
                        message,
                        title,
                        JOptionPane.YES_NO_OPTION,
                        JOptionPane.WARNING_MESSAGE,
                        null,
                        options,
                        options[0]);

                if (result != JOptionPane.YES_OPTION) {
                    return;
                }
            }
            this.setSelectedFile(fileWithExtension);
        }
        super.approveSelection();
    }
}
