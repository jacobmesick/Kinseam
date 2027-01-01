/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 * 
 *  Copyright (c) 2007-2010 Karl D.D. Willis
 *  Copyright (c) 2009 Steren Giannini (steren.giannini@gmail.com)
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
import java.awt.print.*;
import java.io.File;
import java.io.IOException;
import javax.swing.*;

/** 
 * Menubar for Alchemy
 * Housing the usual file, print etc... commands 
 */
class AlcMenuBar extends JMenuBar implements AlcConstants {

    /** Kinseam's project page on GitHub. */
    static final String KINSEAM_WEB = "https://github.com/jacobmesick/Kinseam";


    /** Kinseam: the View menu's puck items (kept in step when a puck is closed on screen) */
    private static final AlcCheckBoxMenuItem[] PUCK_ITEMS = new AlcCheckBoxMenuItem[2];
    private static final AlcCheckBoxMenuItem[] SIDE_ITEMS = new AlcCheckBoxMenuItem[2];

    /** Kinseam: a side panel moved inside the window or out: tick the View menu to match */
    static void sidePanelsChanged() {
        for (int k = 0; k < 2; k++) {
            if (SIDE_ITEMS[k] != null) {
                SIDE_ITEMS[k].setSelected(AlcToolBar.panelInside(k == 0));
            }
        }
    }
    private static final AlcRadioButtonMenuItem[] OUTLINE_ITEMS = new AlcRadioButtonMenuItem[3];
    /** Settings > Steady Hand, one per strength (kept ticked when MCP changes it) */
    static final AlcRadioButtonMenuItem[] STEADY_ITEMS = new AlcRadioButtonMenuItem[AlcSteady.LEVELS.length];
    static final AlcRadioButtonMenuItem[] FLUID_ITEMS = new AlcRadioButtonMenuItem[AlcFluid.QUALITY.length];

    /** Kinseam: keeps View > Stroke Outline in step with the O key, and shows the change */
    private static void outlineChanged() {
        final int m = AlcOutline.mode();
        SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                if (OUTLINE_ITEMS[m] != null) {
                    OUTLINE_ITEMS[m].setSelected(true);
                }
                if (Alchemy.canvas != null) {
                    Alchemy.canvas.repaint();
                }
            }
        });
    }

    static void refreshPuckItems() {
        for (int k = 0; k < 2; k++) {
            if (PUCK_ITEMS[k] != null) {
                PUCK_ITEMS[k].setSelected(AlcPuck.isShown(k));
            }
        }
    }


    private final static int height = 27;
    private File platformAppDir;
    private PrinterJob printer = null;
    private PageFormat page = null;
    private PageFormat defaultPage = null;
    /** Session stuff global so it can be enabled/disabled */
    private AlcMenuItem nextPageItem,  previousPageItem,  unloadSessionItem;
    /** Unload Background Image - Disabled from Canvas */
    AlcMenuItem unloadBackgroundImageItem;
    private AlcCheckBoxMenuItem linkSessionItem;
    /** Fullscreen toggle global so it can be set on startup */
    AlcCheckBoxMenuItem fullScreenItem, transparentItem;
    /** Export dialog to set image size */
    private AlcExportDialog exportDialog;

    /** Creates a new instance of AlcMenuBar */
    AlcMenuBar() {

        // Default applications directory depending on the platform
        switch (Alchemy.OS) {
            case OS_MAC:
                platformAppDir = new File(File.separator + "Applications");
                this.setBorderPainted(false);
                break;
            case OS_WINDOWS:
                platformAppDir = new File(File.separator + "Program Files");
                break;
            case OS_LINUX:
                platformAppDir = new File(File.separator + "usr" + File.separator + "bin");
                this.setBorder(BorderFactory.createEmptyBorder(1, 1, 1, 1));
                break;
        }
        this.setBackground(AlcToolBar.COLOR_UI_HIGHLIGHT);

        // Recording interval array in milliseconds
        int[] recordingInterval = {500, 1000, 5000, 15000, 30000, 60000, 120000, 300000, 600000};
        // Recording interval array in readable form
        String[] recordingIntervalString = new String[recordingInterval.length];
        // Initialise the array of recording intervals from the bundle
        for (int i = 0; i < recordingIntervalString.length; i++) {
            recordingIntervalString[i] = getS("interval" + recordingInterval[i]);
        }

        //////////////////////////////////////////////////////////////
        // FILE MENU
        //////////////////////////////////////////////////////////////
        AlcMenu fileMenu = new AlcMenu(getS("fileTitle"));

        // Kinseam: Stage Lock - for the show: refuses what would end or replace it (AlcStageLock)
        final AlcCheckBoxMenuItem stageLockItem = new AlcCheckBoxMenuItem();
        AbstractAction stageLockAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcStageLock.toggle();
            }
        };
        stageLockItem.setAction(stageLockAction);
        int stageLockKey = Alchemy.shortcuts.setShortcut(stageLockItem, KeyEvent.VK_L, "Stage Lock", stageLockAction, KEY_MODIFIER | KeyEvent.SHIFT_MASK);
        stageLockItem.setup("Stage Lock", stageLockKey);
        stageLockItem.setToolTipText("For the show: New, Exit, Restart, updates, Unload Session and Open Set are refused until you turn it off. Drawing and everything else keep working.");
        AlcStageLock.onChange(new Runnable() {

            public void run() {
                stageLockItem.setSelected(AlcStageLock.isOn());
            }
        });
        fileMenu.add(stageLockItem);
        fileMenu.add(new JSeparator());

        // New
        String newTitle = getS("newTitle");
        AbstractAction newAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {

                // Kinseam: no "are you sure?" - clearing is in the undo history, so a note says how
                // to get the drawing back instead of asking first
                if (AlcStageLock.blocks("New")) {
                    return;
                }
                if (Alchemy.canvas.shapes.size() > 0) {
                    Alchemy.canvas.clear();
                    AlcNote.say("New canvas. Undo (" + (Alchemy.OS == OS_MAC ? "Cmd" : "Ctrl") + "+Z) brings the drawing back");
                }
            }
        };
        AlcMenuItem newItem = new AlcMenuItem(newAction);
        // Shortcut - Modifier n
        int newKey = Alchemy.shortcuts.setShortcut(newItem, KeyEvent.VK_N, "newTitle", newAction, KEY_MODIFIER);
        newItem.setup(newTitle, newKey);
        AlcStageLock.guard(newItem);
        fileMenu.add(newItem);

        fileMenu.add(new JSeparator());

        // Export
        String exportTitle = getS("exportTitle");
        AbstractAction exportAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                export();
            }
        };
        AlcMenuItem exportItem = new AlcMenuItem(exportAction);
        // Shortcut - Modifier e
        int exportKey = Alchemy.shortcuts.setShortcut(exportItem, KeyEvent.VK_E, "exportTitle", exportAction, KEY_MODIFIER);
        exportItem.setup(exportTitle, exportKey);

        fileMenu.add(exportItem);

        // Kinseam: the drawing as a live wallpaper that moves to the music
        AlcMenuItem wallpaperItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcWallpaper.open();
            }
        });
        wallpaperItem.setup("Add to Wallpaper Engine...");
        AlcWallpaper.item = wallpaperItem;
        fileMenu.add(wallpaperItem);

        fileMenu.add(new JSeparator());

        // Page Setup
        AbstractAction pageAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                pageSetup();
            }
        };
        AlcMenuItem pageItem = new AlcMenuItem(pageAction);
        pageItem.setup(getS("pageSetupTitle"));
        fileMenu.add(pageItem);

        // Print
        String printTitle = getS("printTitle");
        AbstractAction printAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                print();
            }
        };
        AlcMenuItem printItem = new AlcMenuItem(printAction);
        // Shortcut - Modifier p
        int printKey = Alchemy.shortcuts.setShortcut(printItem, KeyEvent.VK_P, "printTitle", printAction, KEY_MODIFIER);
        printItem.setup(printTitle, printKey);
        fileMenu.add(printItem);


        // Exit - not included on a MAC
        if (Alchemy.OS != OS_MAC) {
            fileMenu.add(new JSeparator());

            AbstractAction exitAction = new AbstractAction() {

                public void actionPerformed(ActionEvent e) {
                    Alchemy.window.exitAlchemy();
                }
            };

            AlcMenuItem exitItem = new AlcMenuItem(exitAction);
            exitItem.setup(getS("exitTitle"));
            AlcStageLock.guard(exitItem);
            fileMenu.add(exitItem);
        }

        this.add(fileMenu);

        //////////////////////////////////////////////////////////////
        // EDIT MENU
        //////////////////////////////////////////////////////////////

        AlcMenu editMenu = new AlcMenu(getS("editTitle"));

        // Kinseam: Undo / Redo (strokes, swatches, colours, background, Clear, Flip, brush and effect settings)
        AlcMenuItem undoItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcHistory.undo();
            }
        });
        undoItem.setup("Undo   (Ctrl+Z)");
        editMenu.add(undoItem);
        AlcMenuItem redoItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcHistory.redo();
            }
        });
        redoItem.setup("Redo   (Ctrl+Shift+Z or Ctrl+Y)");
        editMenu.add(redoItem);
        AlcMenuItem historyItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcHistoryWindow.open();
            }
        });
        historyItem.setup("History...");
        historyItem.setToolTipText("Every undo step by name: click one to go straight back to it, or forward again");
        editMenu.add(historyItem);
        editMenu.add(new JSeparator());

        // Copy
        String copyTitle = getS("copyTitle");
        AbstractAction copyAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                copy();
            }
        };
        AlcMenuItem copyItem = new AlcMenuItem(copyAction);
        // Shortcut - Modifier c
        int copyKey = Alchemy.shortcuts.setShortcut(copyItem, KeyEvent.VK_C, "copyTitle", copyAction, KEY_MODIFIER);
        copyItem.setup(copyTitle, copyKey);
        editMenu.add(copyItem);

        
        editMenu.add(new JSeparator());


        // Flip Horizontal
        String flipHorizontalTitle = getS("flipHorizontal");
        AbstractAction flipHorizontalAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                Alchemy.canvas.flipHorizontal();
            }
        };
        AlcMenuItem flipHorizontalItem = new AlcMenuItem(flipHorizontalAction);
        // Shortcut - Modifier ;
        int flipHorizontalKey = Alchemy.shortcuts.setShortcut(flipHorizontalItem, KeyEvent.VK_SEMICOLON, "flipHorizontal", flipHorizontalAction, KEY_MODIFIER);
        flipHorizontalItem.setup(flipHorizontalTitle, flipHorizontalKey);
        editMenu.add(flipHorizontalItem);

        // Flip Vertical
        String flipVerticalTitle = getS("flipVertical");
        AbstractAction flipVerticalAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                Alchemy.canvas.flipVertical();
            }
        };
        AlcMenuItem flipVerticalItem = new AlcMenuItem(flipVerticalAction);
        // Shortcut - Modifier '
        int flipVerticalKey = Alchemy.shortcuts.setShortcut(flipVerticalItem, KeyEvent.VK_QUOTE, "flipVertical", flipVerticalAction, KEY_MODIFIER);
        flipVerticalItem.setup(flipVerticalTitle, flipVerticalKey);
        editMenu.add(flipVerticalItem);

        this.add(editMenu);


        //////////////////////////////////////////////////////////////
        // VIEW MENU
        //////////////////////////////////////////////////////////////
        AlcMenu viewMenu = new AlcMenu(getS("viewTitle"));

        // Fullscreen
        String fullScreenTitle = getS("fullScreenTitle");
        fullScreenItem = new AlcCheckBoxMenuItem();
        AbstractAction fullScreenAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                String source = e.getSource().getClass().getName();
                if (!source.equals("org.alchemy.core.AlcCheckBoxMenuItem")) {
                    fullScreenItem.setState(!fullScreenItem.getState());
                }
                Alchemy.window.setFullscreen(!Alchemy.window.isFullscreen());
            }
        };

        fullScreenItem.setAction(fullScreenAction);
        // Shortcut - Modifier f
        int fullScreenKey = Alchemy.shortcuts.setShortcut(fullScreenItem, KeyEvent.VK_F, "fullScreenTitle", fullScreenAction, KEY_MODIFIER);
        fullScreenItem.setup(fullScreenTitle, fullScreenKey);
        viewMenu.add(fullScreenItem);


        // Transparent Fullscreen
        String transparentTitle = getS("transparentTitle");
        transparentItem = new AlcCheckBoxMenuItem();
        if (Alchemy.window.isTransparent()) {
            transparentItem.setSelected(true);
        }
        AbstractAction transparentAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                String source = e.getSource().getClass().getName();
                if (!source.equals("org.alchemy.core.AlcCheckBoxMenuItem")) {
                    transparentItem.setState(!transparentItem.getState());
                }
                Alchemy.window.setTransparent(!Alchemy.window.isTransparent());
            }
        };

        transparentItem.setAction(transparentAction);
        // Shortcut - Modifier t
        int transparentKey = Alchemy.shortcuts.setShortcut(transparentItem, KeyEvent.VK_T, "transparentTitle", transparentAction, KEY_MODIFIER);
        transparentItem.setup(transparentTitle, transparentKey);
        viewMenu.add(transparentItem);

        // Kinseam: keep the top toolbar and the bottom colour bar on screen
        final AlcCheckBoxMenuItem pinItem = new AlcCheckBoxMenuItem();
        pinItem.setAction(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                Alchemy.toolBar.setPinned(pinItem.isSelected());
            }
        });
        pinItem.setup("Keep Toolbars Open");
        pinItem.setToolTipText("On: the top toolbar and the colour bar stay on screen. Off: they hide until the pen reaches the top or bottom edge.");
        pinItem.setSelected(Alchemy.toolBar.isPinned());
        viewMenu.add(pinItem);

        // Kinseam: the Colour Palette window (also the Palette button on the colour bar)
        AlcMenuItem paletteItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcPaletteWindow.open();
            }
        });
        paletteItem.setup("Colour Palette...");
        viewMenu.add(paletteItem);

        // Kinseam: Sketchbook-style pucks
        for (int k = 0; k < 2; k++) {
            final int kind = k;
            final AlcCheckBoxMenuItem item = new AlcCheckBoxMenuItem();
            item.setAction(new AbstractAction() {

                public void actionPerformed(ActionEvent e) {
                    AlcPuck.setShown(kind, item.isSelected());
                }
            });
            item.setup(kind == AlcPuck.BRUSH ? "Brush Puck" : "Colour Puck");
            item.setSelected(AlcPuck.isShown(kind));
            PUCK_ITEMS[kind] = item;
            viewMenu.add(item);
        }

        // Kinseam: the side panels inside the main window's edges, or windows of their own
        for (int k = 0; k < 2; k++) {
            final boolean left = k == 0;
            final AlcCheckBoxMenuItem item = new AlcCheckBoxMenuItem();
            item.setAction(new AbstractAction() {

                public void actionPerformed(ActionEvent e) {
                    ((AlcToolBar) Alchemy.toolBar).setPanelInside(left, item.isSelected());
                }
            });
            item.setup(left ? "Brush List and Audio Inside the Window" : "Brushes Panel Inside the Window");
            item.setToolTipText(left
                    ? "On: the brush list and Audio sit inside the main window's left edge (they cover the edge of the canvas; the canvas keeps its size). Off: a window of their own."
                    : "On: the Brushes panel sits inside the main window's right edge (it covers the edge of the canvas; the canvas keeps its size). Off: a window of its own.");
            item.setSelected(AlcToolBar.panelInside(left));
            SIDE_ITEMS[k] = item;
            viewMenu.add(item);
        }

        // Kinseam: Fit Window or a fixed canvas size (e.g. 1920 x 1080 to match Resolume)
        viewMenu.add(AlcCanvasSize.menu());

        // Kinseam: an outline around the strokes that only the artist sees
        AlcMenu outlineMenu = new AlcMenu("Stroke Outline");
        outlineMenu.setToolTipText("A thin outline around your strokes, only on your screen - never in Spout, Syphon, NDI, saved pictures or videos. The O key cycles it.");
        ButtonGroup outlineGroup = new ButtonGroup();
        for (int k = AlcOutline.OFF; k <= AlcOutline.ALL; k++) {
            final int m = k;
            String name = AlcOutline.name(m);
            AlcRadioButtonMenuItem item = new AlcRadioButtonMenuItem(0, name);
            item.setAction(new AbstractAction(name) {

                public void actionPerformed(ActionEvent e) {
                    AlcOutline.set(m);
                }
            });
            item.setSelected(AlcOutline.mode() == m);
            item.setToolTipText(m == AlcOutline.RECENT ? "The stroke you are drawing and the last few seconds, fading"
                    : m == AlcOutline.ALL ? "Every stroke on the canvas (the newest " + AlcOutline.MAX + ")" : "No outline");
            OUTLINE_ITEMS[m] = item;
            outlineGroup.add(item);
            outlineMenu.add(item);
        }
        viewMenu.add(outlineMenu);
        // Kinseam: where each tool panel lives, and the named layouts
        viewMenu.add(AlcPanelDialog.menu());
        viewMenu.add(AlcLayouts.menu());
        AlcMenuItem bringBackItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                int n = AlcWindowMemory.bringBack();
                AlcNote.say(n == 0 ? "Every window is already in view" : n + (n == 1 ? " window" : " windows") + " moved back into view");
            }
        });
        bringBackItem.setup("Bring Windows Back");
        bringBackItem.setToolTipText("Moves any window that is off the edge, or on a screen that is not there any more, back into view");
        viewMenu.add(bringBackItem);
        AlcOutline.onChange(new Runnable() {

            public void run() {
                outlineChanged();
            }
        });
        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_O, "Stroke Outline (cycle)", new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcOutline.cycle();
            }
        });

        viewMenu.add(new JSeparator());

        // Load Background Image
        String loadBackgroundImageTitle = getS("loadBackgroundImageTitle");
        AlcMenuItem loadBackgroundImageItem = new AlcMenuItem(loadBackgroundImageTitle);
        AbstractAction loadBackgroundImageAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {

                File file = AlcUtil.showFileChooser(AlcFolders.startDir("background", new File(DIR_DESKTOP)), false);
                AlcFolders.remember("background", file);
                if (file != null && file.exists()) {
                    Image image = null;
                    try {
                        image = AlcUtil.getImage(file.toURI().toURL());
                    } catch (Exception ex) {
                        // Ignore
                        }
                    if (image != null) {
                        Rectangle visibleRect = Alchemy.canvas.getVisibleRect();
                        int x = (visibleRect.width - image.getWidth(null)) / 2;
                        int y = (visibleRect.height - image.getHeight(null)) / 2;
                        Alchemy.canvas.setImageLocation(x, y);
                        Alchemy.canvas.setImageDisplay(true);
                        Alchemy.canvas.setImage(AlcUtil.getBufferedImage(image));
                        Alchemy.canvas.redraw();

                    } else {
                        AlcUtil.showConfirmDialogFromBundle("imageErrorDialogTitle", "imageErrorDialogMessage");
                    }
                } else {
                    System.out.println("Error reading the file...");
                }

            }
        };
        loadBackgroundImageItem.setAction(loadBackgroundImageAction);
        // Shortcut - Modifier l
        int loadBackgroundImageKey = Alchemy.shortcuts.setShortcut(loadBackgroundImageItem, KeyEvent.VK_L, "loadBackgroundImageTitle", loadBackgroundImageAction, KEY_MODIFIER);
        loadBackgroundImageItem.setup(loadBackgroundImageTitle, loadBackgroundImageKey);
        viewMenu.add(loadBackgroundImageItem);

        // Unload Background Image
        AbstractAction unloadBackgroundImageAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {

                Alchemy.canvas.setImageLocation(0, 0);
                Alchemy.canvas.setImageDisplay(false);
                Alchemy.canvas.setImage(null);
                Alchemy.canvas.redraw();
            }
        };
        unloadBackgroundImageItem = new AlcMenuItem(unloadBackgroundImageAction);
        unloadBackgroundImageItem.setup(getS("unloadBackgroundImageTitle"));
        AlcWhy.when(unloadBackgroundImageItem, "No background image is loaded (View > Load Background Image)");
        unloadBackgroundImageItem.setEnabled(false);
        // Kinseam: the background image shows on this screen only, not in Spout
        final AlcCheckBoxMenuItem privateImageItem = new AlcCheckBoxMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                Alchemy.canvas.setImagePrivate(((AlcCheckBoxMenuItem) e.getSource()).getState());
            }
        });
        privateImageItem.setup("Background Image: Only on My Screen");
        privateImageItem.setToolTipText("On: the background image is just for you (tracing, reference) - " + AlcSpout.outputName() + " sends your strokes without it");
        privateImageItem.setState(Alchemy.canvas == null || Alchemy.canvas.isImagePrivate());


        viewMenu.add(unloadBackgroundImageItem);
        viewMenu.add(privateImageItem);
        // Kinseam: textures folder
        viewMenu.add(AlcTextures.createMenu());

        this.add(viewMenu);

        //////////////////////////////////////////////////////////////
        // SESSION MENU
        //////////////////////////////////////////////////////////////
        AlcMenu sessionMenu = new AlcMenu(getS("sessionTitle"));
        sessionMenu.setToolTipText("Your drawings as pages of a PDF (save the canvas as a page, page through an earlier session), and the sets, scenes and clips of a show");

        // Save PDF page
        String savePageTitle = getS("savePageTitle");
        AbstractAction savePageAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                Alchemy.session.manualSavePage();
            }
        };
        AlcMenuItem savePageItem = new AlcMenuItem(savePageAction);
        // Shortcut - Modifier s
        int savePageKey = Alchemy.shortcuts.setShortcut(savePageItem, KeyEvent.VK_S, "savePageTitle", savePageAction, KEY_MODIFIER);
        savePageItem.setup(savePageTitle, savePageKey);


        sessionMenu.add(savePageItem);

        // Save and clear PDF page
        String saveClearTitle = getS("saveClearTitle");
        AbstractAction saveClearPageAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                Alchemy.session.manualSaveClearPage();
            }
        };
        AlcMenuItem saveClearPageItem = new AlcMenuItem(saveClearPageAction);
        int saveClearKey = Alchemy.shortcuts.setShortcut(saveClearPageItem, KeyEvent.VK_D, "saveClearTitle", saveClearPageAction, KEY_MODIFIER);
        saveClearPageItem.setup(saveClearTitle, saveClearKey);
        sessionMenu.add(saveClearPageItem);

        // Kinseam: keep the canvas as editable strokes
        sessionMenu.add(new JSeparator());
        AlcMenuItem saveCanvasItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcCanvasStore.saveAs();
            }
        });
        saveCanvasItem.setup("Save Canvas (editable strokes)...");
        sessionMenu.add(saveCanvasItem);
        AlcMenuItem openCanvasItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcCanvasStore.openFile();
            }
        });
        openCanvasItem.setup("Open Canvas...");
        sessionMenu.add(openCanvasItem);
        AlcMenuItem openLivingItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcLiving.openFile();
            }
        });
        openLivingItem.setup("Open Living SVG...");
        sessionMenu.add(openLivingItem);
        final AlcCheckBoxMenuItem keepCanvasItem = new AlcCheckBoxMenuItem();
        keepCanvasItem.setAction(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcCanvasStore.setKeepBetweenRestarts(keepCanvasItem.isSelected());
            }
        });
        keepCanvasItem.setup("Keep Canvas Between Restarts");
        keepCanvasItem.setSelected(AlcCanvasStore.isKeepBetweenRestarts());
        sessionMenu.add(keepCanvasItem);

        // Kinseam: Player - recorded songs played for the audience from MIDI pads
        AlcMenuItem playerItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcPlayerWindow.open();
            }
        });
        playerItem.setup("Player...");
        sessionMenu.add(playerItem);
        // Kinseam: Render Video - the set as an MP4, played against the DJ's recorded mix
        AlcMenuItem renderItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcRenderWindow.open();
            }
        });
        renderItem.setup("Render Video...");
        sessionMenu.add(renderItem);
        // Kinseam: Replay Buffer - keep the last minute of the output and the music; save it as an MP4
        final AlcCheckBoxMenuItem replayItem = new AlcCheckBoxMenuItem();
        replayItem.setAction(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                final boolean want = replayItem.getState();
                AlcReplayUi.setOn(want, new Runnable() {

                    public void run() {
                        replayItem.setState(AlcReplay.isOn());
                    }
                });
            }
        });
        replayItem.setup("Replay Buffer");
        replayItem.setToolTipText("Keep the last minute of the output and the music, ready to save as a video");
        AlcReplay.addListener(new Runnable() {

            public void run() {
                replayItem.setState(AlcReplay.isOn());
            }
        });
        sessionMenu.add(replayItem);
        AbstractAction saveReplayAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcReplayUi.saveNow();
            }
        };
        AlcMenuItem saveReplayItem = new AlcMenuItem(saveReplayAction);
        int replayMod = KEY_MODIFIER | java.awt.event.InputEvent.SHIFT_MASK;
        int replayKey = Alchemy.shortcuts.setShortcut(saveReplayItem, KeyEvent.VK_R, "Save Replay", saveReplayAction, replayMod);
        saveReplayItem.setup("Save Replay");
        saveReplayItem.setAccelerator(KeyStroke.getKeyStroke(replayKey, replayMod));
        sessionMenu.add(saveReplayItem);
        AlcMenuItem saveReplayAsItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcReplayUi.openDialog();
            }
        });
        saveReplayAsItem.setup("Save Replay As...");
        sessionMenu.add(saveReplayAsItem);
        // Kinseam: the Show List - this show's brushes in order, stepped through with a key, a pad or a pedal
        AlcMenuItem showListItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcAudioDock d = ((AlcToolBar) Alchemy.toolBar).audioDock();
                d.openTab(AlcAudioDock.BRUSHES);
                d.brushList().openShow();
            }
        });
        showListItem.setup("Show List");
        showListItem.setToolTipText("This show's brushes, in order, in the brush list. Right-click a brush to add it");
        sessionMenu.add(showListItem);
        AbstractAction nextAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcShowList.get().step(1);
            }
        };
        AlcMenuItem nextItem = new AlcMenuItem(nextAction);
        int nextKey = Alchemy.shortcuts.setShortcut(nextItem, KeyEvent.VK_PAGE_DOWN, "Next on the Show List", nextAction);
        nextItem.setup("Next on the Show List");
        nextItem.setAccelerator(KeyStroke.getKeyStroke(nextKey, 0));
        nextItem.setToolTipText("Draw with the next brush of the Show List (page turner pedals and clickers send this key too)");
        sessionMenu.add(nextItem);
        AbstractAction backAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcShowList.get().step(-1);
            }
        };
        AlcMenuItem backItem = new AlcMenuItem(backAction);
        int backKey = Alchemy.shortcuts.setShortcut(backItem, KeyEvent.VK_PAGE_UP, "Previous on the Show List", backAction);
        backItem.setup("Previous on the Show List");
        backItem.setAccelerator(KeyStroke.getKeyStroke(backKey, 0));
        backItem.setToolTipText("Draw with the brush before on the Show List");
        sessionMenu.add(backItem);
        // Kinseam: the Show Log - what happened in the show, and a mark for the moments that matter
        final AlcCheckBoxMenuItem showLogItem = new AlcCheckBoxMenuItem();
        showLogItem.setAction(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcShowLog.setOn(showLogItem.getState());
            }
        });
        showLogItem.setup("Show Log");
        showLogItem.setState(AlcShowLog.isOn());
        showLogItem.setToolTipText("While your picture goes out, note what happens: sound, tempo, brushes, Clear, scenes, and a small picture a minute");
        sessionMenu.add(showLogItem);
        AbstractAction markAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcShowLog.mark();
            }
        };
        AlcMenuItem markItem = new AlcMenuItem(markAction);
        int markKey = Alchemy.shortcuts.setShortcut(markItem, KeyEvent.VK_M, "Mark This", markAction);
        markItem.setup("Mark This");
        markItem.setAccelerator(KeyStroke.getKeyStroke(markKey, 0));
        markItem.setToolTipText("Mark this moment in the Show Log with a picture, and save a replay if the Replay Buffer is on");
        sessionMenu.add(markItem);
        AlcMenuItem showFolderItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcShowLog.openFolder();
            }
        });
        showFolderItem.setup("Open the Show's Folder");
        sessionMenu.add(showFolderItem);
        // Kinseam: Scenes - save the whole look, recall it (morphing over bars) live
        AlcMenuItem scenesItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcScenesWindow.open();
            }
        });
        scenesItem.setup("Scenes...");
        sessionMenu.add(scenesItem);
        // Kinseam: Clips - drawings recorded once, fired from a pad at the pen
        AlcMenuItem clipsItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcClipsWindow.open();
            }
        });
        clipsItem.setup("Gesture Clips...");
        sessionMenu.add(clipsItem);
        // Kinseam: Echo Brushes - more brushes draw the same gesture
        AlcMenuItem echoesItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcEchoesWindow.open();
            }
        });
        echoesItem.setup("Echo Brushes...");
        sessionMenu.add(echoesItem);
        // Kinseam: Brush Lab - make your own brushes (recipes for the Brush Lab brush)
        AlcMenuItem labItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcBrushLabWindow.open();
            }
        });
        labItem.setup("Brush Lab...");
        sessionMenu.add(labItem);
        // Kinseam: Puppets - SVG parts that carry the strokes drawn on them
        AlcMenuItem puppetItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcPuppetWindow.open();
            }
        });
        puppetItem.setup("Puppet Layers...");
        sessionMenu.add(puppetItem);
        // Kinseam: Sets - the whole show in one file
        AlcMenuItem saveSetItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcSetsWindow.save();
            }
        });
        saveSetItem.setup("Save Set...");
        sessionMenu.add(saveSetItem);
        AlcMenuItem openSetItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcSetsWindow.open();
            }
        });
        openSetItem.setup("Open Set...");
        AlcStageLock.guard(openSetItem);
        sessionMenu.add(openSetItem);

        sessionMenu.add(new JSeparator());

        // Recording
        String recordingTitle = getS("recordingTitle");
        final AlcCheckBoxMenuItem recordingItem = new AlcCheckBoxMenuItem();
        AbstractAction recordingAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                // If the source is from the key then we need to change the state of the menu item as well
                String source = e.getSource().getClass().getName();
                if (!source.equals("org.alchemy.core.AlcCheckBoxMenuItem")) {
                    //if (e.getActionCommand().equals("r")) {
                    recordingItem.setState(!recordingItem.getState());
                }
                Alchemy.session.setRecording(recordingItem.getState());
                System.out.println("STATE: " + recordingItem.getState());

            }
        };
        recordingItem.setAction(recordingAction);
        // Shortcut - Modifier r
        int recordingKey = Alchemy.shortcuts.setShortcut(recordingItem, KeyEvent.VK_R, "recordingTitle", recordingAction, KEY_MODIFIER);
        recordingItem.setup(recordingTitle, recordingKey);

        recordingItem.setState(Alchemy.preferences.sessionRecordingState);
        if (Alchemy.preferences.sessionRecordingState) {
            Alchemy.session.setRecording(true);
        }
        sessionMenu.add(recordingItem);

        // Interval submenu
        AlcMenu intervalMenu = new AlcMenu(getS("recordIntervalTitle"));
        // Set the opacity and color of this to overide the defaults used for the top menus
        if (Alchemy.OS != OS_LINUX) {
            intervalMenu.setOpaque(true);
            intervalMenu.setBackground(AlcToolBar.COLOR_UI_HIGHLIGHT);
        }
        ButtonGroup group = new ButtonGroup();
        for (int i = 0; i < recordingIntervalString.length; i++) {
            AlcRadioButtonMenuItem intervalItem = new AlcRadioButtonMenuItem(recordingInterval[i], recordingIntervalString[i]);
            // Set the default value to selected
            if (Alchemy.preferences.sessionRecordingInterval == recordingInterval[i]) {
                intervalItem.setSelected(true);
            }
            intervalItem.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {

                    AlcRadioButtonMenuItem source = (AlcRadioButtonMenuItem) e.getSource();
                    Alchemy.session.setTimerInterval(source.getIndex());

                }
            });
            group.add(intervalItem);
            intervalMenu.add(intervalItem);
        }
        intervalMenu.setBorder(BorderFactory.createEmptyBorder(5, 0, 5, 5));
        sessionMenu.add(intervalMenu);

        //sessionMenu.add(new JSeparator());

        // Auto Clear
        AbstractAction autoClearAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcCheckBoxMenuItem source = (AlcCheckBoxMenuItem) e.getSource();
                Alchemy.preferences.sessionAutoClear = source.getState();
            }
        };
        AlcCheckBoxMenuItem autoClearItem = new AlcCheckBoxMenuItem(autoClearAction);
        autoClearItem.setup(getS("autoClearTitle"));
        autoClearItem.setState(Alchemy.preferences.sessionAutoClear);
        sessionMenu.add(autoClearItem);

        sessionMenu.add(new JSeparator());

        // Load Session PDF
        final String loadSessionTitle = getS("loadSessionTitle");
        AbstractAction loadSessionAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                File file = AlcUtil.showFileChooser(AlcFolders.startDir("session", new File(DIR_DESKTOP)), false);
                AlcFolders.remember("session", file);
                if (file != null && file.exists()) {
                    boolean loaded = Alchemy.session.loadSessionFile(file);
                    nextPageItem.setEnabled(loaded);
                    previousPageItem.setEnabled(loaded);
                    unloadSessionItem.setEnabled(loaded);
                    linkSessionItem.setEnabled(loaded);
                }
            }
        };
        AlcMenuItem loadSessionItem = new AlcMenuItem(loadSessionAction);
        loadSessionItem.setup(loadSessionTitle);
        loadSessionItem.setToolTipText("Open a PDF of pages saved in an earlier session; its page shows behind your drawing, and Next and Previous Page flip through it");
        sessionMenu.add(loadSessionItem);

        // Next Page
        final String nextPageTitle = getS("nextPageTitle");
        AbstractAction nextPageAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                Alchemy.session.nextPage();
            }
        };
        nextPageItem = new AlcMenuItem(nextPageAction);
        int nextPageKey = Alchemy.shortcuts.setShortcut(nextPageItem, KeyEvent.VK_RIGHT, "nextPageTitle", nextPageAction, KEY_MODIFIER);
        nextPageItem.setup(nextPageTitle, nextPageKey);
        AlcWhy.when(nextPageItem, "Load a session PDF first (Session > Load Session)");
        sessionMenu.add(nextPageItem);
        nextPageItem.setEnabled(false);

        // Previous Page
        final String previousPageTitle = getS("previousPageTitle");
        AbstractAction previousPageAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                Alchemy.session.previousPage();
            }
        };
        previousPageItem = new AlcMenuItem(previousPageAction);
        int previousPageKey = Alchemy.shortcuts.setShortcut(previousPageItem, KeyEvent.VK_LEFT, "previousPageTitle", previousPageAction, KEY_MODIFIER);
        previousPageItem.setup(previousPageTitle, previousPageKey);
        AlcWhy.when(previousPageItem, "Load a session PDF first (Session > Load Session)");
        sessionMenu.add(previousPageItem);
        previousPageItem.setEnabled(false);

        // Unload Session PDF
        final String unloadSessionTitle = getS("unloadSessionTitle");
        AbstractAction unloadSessionAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                if (AlcStageLock.blocks("Unload Session")) {
                    return;
                }
                Alchemy.session.unloadSessionFile();
                nextPageItem.setEnabled(false);
                previousPageItem.setEnabled(false);
                unloadSessionItem.setEnabled(false);
                linkSessionItem.setEnabled(false);
            }
        };
        unloadSessionItem = new AlcMenuItem(unloadSessionAction);
        unloadSessionItem.setup(unloadSessionTitle);
        AlcStageLock.guard(unloadSessionItem);
        AlcWhy.when(unloadSessionItem, "No session PDF is loaded");
        sessionMenu.add(unloadSessionItem);
        unloadSessionItem.setEnabled(false);


        // Link Session
        String linkSessionTitle = getS("linkSessionTitle");
        linkSessionItem = new AlcCheckBoxMenuItem();
        AbstractAction linkSessionAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcCheckBoxMenuItem source = (AlcCheckBoxMenuItem) e.getSource();
                Alchemy.preferences.sessionLink = source.getState();
            }
        };

        linkSessionItem.setAction(linkSessionAction);
        linkSessionItem.setup(linkSessionTitle);
        linkSessionItem.setToolTipText("When on, each time you save a page the loaded session moves on to its next page, so you can draw over an earlier session page by page");
        AlcWhy.when(linkSessionItem, "Load a session PDF first (Session > Load Session)");
        linkSessionItem.setSelected(Alchemy.preferences.sessionLink);
        sessionMenu.add(linkSessionItem);
        linkSessionItem.setEnabled(false);

        sessionMenu.add(new JSeparator());

        // Restart Session
        String restartTitle = getS("restartTitle");
        AbstractAction restartAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                Alchemy.session.restartSession();
            }
        };
        AlcMenuItem restartItem = new AlcMenuItem(restartAction);
        restartItem.setup(restartTitle);
        sessionMenu.add(restartItem);

        this.add(sessionMenu);


        //////////////////////////////////////////////////////////////
        // SWITCH MENU
        //////////////////////////////////////////////////////////////
        AlcMenu switchMenu = new AlcMenu(getS("switchTitle"));

        // Switch Vector
        String switchVectorTitle = getS("switchVectorTitle");
        AbstractAction switchVectorAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                switchVector();
            }
        };
        AlcMenuItem switchVectorItem = new AlcMenuItem(switchVectorAction);
        // Shortcut - Modifier v
        int vectorKey = Alchemy.shortcuts.setShortcut(switchVectorItem, KeyEvent.VK_V, "switchVectorTitle", switchVectorAction, KEY_MODIFIER);
        switchVectorItem.setup(switchVectorTitle, vectorKey);
        switchMenu.add(switchVectorItem);

        // Switch Bitmaps
        String switchBitmapTitle = getS("switchBitmapTitle");
        AbstractAction switchBitmapAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                switchBitmap();
            }
        };
        AlcMenuItem switchBitmapItem = new AlcMenuItem(switchBitmapAction);
        // Shortcut - Modifier v
        int bitmapKey = Alchemy.shortcuts.setShortcut(switchBitmapItem, KeyEvent.VK_B, "switchBitmapTitle", switchBitmapAction, KEY_MODIFIER);
        switchBitmapItem.setup(switchBitmapTitle, bitmapKey);
        switchMenu.add(switchBitmapItem);

        switchMenu.add(new JSeparator());

        // Switch Vector App
        final String setVectorApp = getS("setVectorApp");
        AbstractAction switchVectorAppAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                File file = AlcUtil.showFileChooser(platformAppDir);
                if (file != null) {
                    System.out.println(file.toString());
                    Alchemy.preferences.switchVectorApp = file.toString();
                }
            }
        };
        AlcMenuItem switchVectorAppItem = new AlcMenuItem(switchVectorAppAction);
        switchVectorAppItem.setup(setVectorApp);
        switchMenu.add(switchVectorAppItem);

        // Format submenu
        AlcMenu formatMenu = new AlcMenu(getS("setVectorFormat"));
        if (Alchemy.OS != OS_LINUX) {
            formatMenu.setOpaque(true);
            formatMenu.setBackground(AlcToolBar.COLOR_UI_HIGHLIGHT);
        }
        ButtonGroup formatGroup = new ButtonGroup();
        //PDF
        AlcRadioButtonMenuItem pdfItem = new AlcRadioButtonMenuItem(Alchemy.preferences.FORMAT_PDF, "PDF");
        if (Alchemy.preferences.switchVectorFormat == Alchemy.preferences.FORMAT_PDF) {
            pdfItem.setSelected(true);
        }
        pdfItem.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                AlcRadioButtonMenuItem source = (AlcRadioButtonMenuItem) e.getSource();
                Alchemy.preferences.switchVectorFormat = source.getIndex();
            }
        });
        formatGroup.add(pdfItem);
        formatMenu.add(pdfItem);
        //SVG
        AlcRadioButtonMenuItem svgItem = new AlcRadioButtonMenuItem(Alchemy.preferences.FORMAT_SVG, "SVG");
        if (Alchemy.preferences.switchVectorFormat == Alchemy.preferences.FORMAT_SVG) {
            svgItem.setSelected(true);
        }
        svgItem.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                AlcRadioButtonMenuItem source = (AlcRadioButtonMenuItem) e.getSource();
                Alchemy.preferences.switchVectorFormat = source.getIndex();
            }
        });
        formatGroup.add(svgItem);
        formatMenu.add(svgItem);
        
        formatMenu.setBorder(BorderFactory.createEmptyBorder(5, 0, 5, 5));
        switchMenu.add(formatMenu);


        // Switch Bitmap App
        final String setBitmapApp = getS("setBitmapApp");
        AbstractAction switchBitmapAppAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                File file = AlcUtil.showFileChooser(platformAppDir);
                if (file != null) {
                    System.out.println(file.toString());
                    Alchemy.preferences.switchBitmapApp = file.toString();
                }
            }
        };
        AlcMenuItem switchBitmapAppItem = new AlcMenuItem(switchBitmapAppAction);
        switchBitmapAppItem.setup(setBitmapApp);
        switchMenu.add(switchBitmapAppItem);
        this.add(switchMenu);

        //////////////////////////////////////////////////////////////
        // SETTINGS MENU
        //////////////////////////////////////////////////////////////
        AlcMenu settingsMenu = new AlcMenu(getS("settingsTitle"));

        // Smoothing
        AbstractAction smoothingAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcCheckBoxMenuItem source = (AlcCheckBoxMenuItem) e.getSource();
                Alchemy.canvas.setSmoothing(source.getState());
                Alchemy.canvas.redraw();
            }
        };
        AlcCheckBoxMenuItem smoothingItem = new AlcCheckBoxMenuItem(smoothingAction);
        smoothingItem.setSelected(Alchemy.preferences.smoothing);
        smoothingItem.setup(getS("smoothingTitle"));
        settingsMenu.add(smoothingItem);

        // Line Smoothing
        AbstractAction lineSmoothingAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcCheckBoxMenuItem source = (AlcCheckBoxMenuItem) e.getSource();
                AlcShape.setLineSmoothing(source.getState());

            }
        };
        AlcCheckBoxMenuItem lineSmoothingItem = new AlcCheckBoxMenuItem(lineSmoothingAction);
        lineSmoothingItem.setSelected(Alchemy.preferences.lineSmoothing);
        AlcShape.setLineSmoothing(Alchemy.preferences.lineSmoothing);
        lineSmoothingItem.setup(getS("lineSmoothingTitle"));
        settingsMenu.add(lineSmoothingItem);

        // Kinseam: Steady Hand - the pen steadied before any brush sees it
        AlcMenu steadyMenu = new AlcMenu("Steady Hand");
        steadyMenu.setToolTipText("Steadies the pen: slow, shaky movement is smoothed, fast gestures stay sharp, and the line ends where you lift");
        ButtonGroup steadyGroup = new ButtonGroup();
        for (int k = AlcSteady.OFF; k <= AlcSteady.STRONG; k++) {
            final int lv = k;
            AlcRadioButtonMenuItem item = new AlcRadioButtonMenuItem(0, AlcSteady.LEVELS[k]);
            item.setAction(new AbstractAction(AlcSteady.LEVELS[k]) {

                public void actionPerformed(ActionEvent e) {
                    AlcSteady.setLevel(lv);
                }
            });
            item.setSelected(AlcSteady.level() == k);
            item.setToolTipText(k == AlcSteady.OFF ? "The pen exactly as the tablet reports it"
                    : k == AlcSteady.LIGHT ? "Takes out tablet jitter; you won't feel it otherwise"
                    : k == AlcSteady.MEDIUM ? "Steadies a shaky hand; a quick stroke stays close to the pen"
                    : "Smooth, calm lines; a quick stroke trails the pen by a few pixels until you lift");
            STEADY_ITEMS[k] = item;
            steadyGroup.add(item);
            steadyMenu.add(item);
        }
        settingsMenu.add(steadyMenu);

        // Kinseam: Pen Input - Windows Ink or the tablet's own driver (Windows only)
        if (Alchemy.OS == OS_WINDOWS) {
            AlcMenu penMenu = new AlcMenu("Pen Input");
            penMenu.setToolTipText("How the tablet's pen reaches Kinseam. If every stroke comes out without pressure, try another");
            ButtonGroup penGroup = new ButtonGroup();
            for (int k = AlcPenRoute.AUTO; k <= AlcPenRoute.DRIVER; k++) {
                final int way = k;
                AlcRadioButtonMenuItem item = new AlcRadioButtonMenuItem(0, AlcPenRoute.NAMES[k]);
                item.setAction(new AbstractAction(AlcPenRoute.NAMES[k]) {

                    public void actionPerformed(ActionEvent e) {
                        Alchemy.canvas.setPenInput(way);
                    }
                });
                item.setSelected(Alchemy.canvas.getPenInput() == k);
                item.setToolTipText(k == AlcPenRoute.AUTO ? "Windows Ink; the tablet's driver only if Windows Ink never brings the pen"
                        : k == AlcPenRoute.INK ? "Only Windows Ink (turn it on in the tablet's own settings)"
                        : "The tablet's own driver (Wintab), for a tablet without Windows Ink");
                penGroup.add(item);
                penMenu.add(item);
            }
            settingsMenu.add(penMenu);
        }

        // Kinseam: Canvas Fluid - the grid of the fluid Brush Lab brushes with Flow: Canvas fluid share
        AlcMenu fluidMenu = new AlcMenu("Canvas Fluid");
        fluidMenu.setToolTipText("How fine the canvas fluid is (Brush Lab, Flow: Canvas fluid): finer shows smaller swirls and costs more");
        ButtonGroup fluidGroup = new ButtonGroup();
        for (int k = AlcFluid.COARSE; k <= AlcFluid.FINE; k++) {
            final int q = k;
            AlcRadioButtonMenuItem item = new AlcRadioButtonMenuItem(0, AlcFluid.QUALITY[k]);
            item.setAction(new AbstractAction(AlcFluid.QUALITY[k]) {

                public void actionPerformed(ActionEvent e) {
                    AlcFluid.setQuality(q);
                }
            });
            item.setSelected(AlcFluid.quality() == k);
            item.setToolTipText(AlcFluid.CELLS[k] + " cells across the canvas" + (k == AlcFluid.COARSE ? ": big lazy swirls, the cheapest"
                    : k == AlcFluid.MEDIUM ? ": the usual" : ": small detailed swirls, about three times the cost of Medium"));
            FLUID_ITEMS[k] = item;
            fluidGroup.add(item);
            fluidMenu.add(item);
        }
        settingsMenu.add(fluidMenu);

        // Kinseam: Interface Size - larger menus and panels for a 4K screen; shows after a restart
        AlcMenu sizeMenu = new AlcMenu("Interface Size");
        sizeMenu.setToolTipText("Makes menus, panels and text larger or smaller than the system sets them; takes effect when Kinseam restarts");
        javax.swing.ButtonGroup sizeGroup = new javax.swing.ButtonGroup();
        for (final int pc : AlcUiScale.SIZES) {
            final javax.swing.JRadioButtonMenuItem it = new javax.swing.JRadioButtonMenuItem(AlcUiScale.label(pc), AlcUiScale.get() == pc);
            it.addActionListener(new java.awt.event.ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    AlcUiScale.set(pc);
                    AlcNote.say("Interface size " + AlcUiScale.label(pc) + " from the next start (Help > Restart Kinseam)");
                }
            });
            sizeGroup.add(it);
            sizeMenu.add(it);
        }
        settingsMenu.add(sizeMenu);

        settingsMenu.add(new JSeparator());

        // Keyboard Shortcuts
        AbstractAction keyboardShortcutsAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                Alchemy.shortcuts.showWindow();
            }
        };
        AlcMenuItem keyboardShortcutsItem = new AlcMenuItem(keyboardShortcutsAction);
        keyboardShortcutsItem.setup(getS("keyboardShortcutsTitle"));
        settingsMenu.add(keyboardShortcutsItem);
        // Kinseam: every MIDI mapping, and a MIDI monitor
        AlcMenuItem midiItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                Alchemy.shortcuts.showMidi();
            }
        });
        midiItem.setup("MIDI Controls...");
        midiItem.setToolTipText("See, add, edit and delete what your MIDI knobs, faders and pads control");
        settingsMenu.add(midiItem);

        if (Alchemy.OS != OS_MAC) {
            // Options
            AbstractAction optionsAction = new AbstractAction() {

                public void actionPerformed(ActionEvent e) {
                    Alchemy.preferences.showWindow();
                }
            };
            AlcMenuItem optionsItem = new AlcMenuItem(optionsAction);
            //optionsItem.setup(getS("optionsTitle"));
            int optionsKey = Alchemy.shortcuts.setShortcut(optionsItem, KeyEvent.VK_O, "optionsTitle", optionsAction, KEY_MODIFIER);
            optionsItem.setup(getS("optionsTitle"), optionsKey);
            settingsMenu.add(optionsItem);
        }

        // Kinseam: interface theme (applies on restart)
        settingsMenu.add(new JSeparator());
        AlcMenu themeMenu = new AlcMenu("Theme");
        javax.swing.ButtonGroup themeGroup = new javax.swing.ButtonGroup();
        String[][] themes = {{"celadon", "Celadon (Kinseam colours)"}, {"classic", "Classic (Alchemy grey)"}};
        for (final String[] t : themes) {
            javax.swing.JRadioButtonMenuItem item = new javax.swing.JRadioButtonMenuItem(t[1]);
            item.setSelected(t[0].equals(AlcTheme.chosen()));
            item.addActionListener(new java.awt.event.ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    if (!t[0].equals(AlcTheme.chosen())) {
                        AlcTheme.choose(t[0]);
                        AlcNote.say("The new theme is used the next time Kinseam starts");
                    }
                }
            });
            themeGroup.add(item);
            themeMenu.add(item);
        }
        settingsMenu.add(themeMenu);

        this.add(settingsMenu);

        //////////////////////////////////////////////////////////////  
        // HELP MENU
        //////////////////////////////////////////////////////////////
        AlcMenu helpMenu = new AlcMenu(getS("helpTitle"));

        // Kinseam: Ctrl+K - find any command or brush by typing part of its name
        AbstractAction findAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcCommandSearch.open();
            }
        };
        AlcMenuItem findItem = new AlcMenuItem(findAction);
        int findKey = Alchemy.shortcuts.setShortcut(findItem, KeyEvent.VK_K, "Find a Command", findAction, KEY_MODIFIER);
        findItem.setup("Find a Command...", findKey);
        findItem.setToolTipText("Type part of any menu command or brush name and press Enter - no need to know which menu it is in");
        helpMenu.add(findItem);
        AlcMenuItem sheetItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                Alchemy.shortcuts.openSheet();
            }
        });
        sheetItem.setup("Keyboard Shortcuts (Printable)");
        sheetItem.setToolTipText("Every keyboard shortcut on one page, as you have them set, to print or keep beside the controller");
        helpMenu.add(sheetItem);

        // Kinseam: the Kinseam Manual - the PDF that ships in lib (works offline at a venue), else online
        AbstractAction helpAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                File manual = new File("lib", "Kinseam-Manual.pdf");
                if (manual.exists()) {
                    AlcUtil.openPDF(manual);
                } else {
                    AlcUtil.openURL(KINSEAM_WEB + "/blob/master/docs/MANUAL.md");
                }
            }
        };

        AlcMenuItem helpItem = new AlcMenuItem(helpAction);
        helpItem.setup("Kinseam Manual");
        helpItem.setToolTipText("From your first stroke to a full show, with pictures (opens the PDF that came with Kinseam)");
        helpMenu.add(helpItem);
        helpMenu.add(new JSeparator());

        // Kinseam: the latest release on GitHub - what's new, then download, install and restart
        AlcMenuItem checkUpdateItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcUpdateCheck.checkFromMenu();
            }
        });
        checkUpdateItem.setup("Check for updates...");
        checkUpdateItem.setToolTipText("Ask GitHub for the latest Kinseam: see what's new, then download it and restart");
        helpMenu.add(checkUpdateItem);
        final AlcCheckBoxMenuItem autoUpdateItem = new AlcCheckBoxMenuItem();
        autoUpdateItem.setAction(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcUpdateCheck.setAutoCheck(autoUpdateItem.isSelected());
            }
        });
        autoUpdateItem.setup("Check for updates at start-up");
        autoUpdateItem.setSelected(AlcUpdateCheck.autoCheck());
        autoUpdateItem.setToolTipText("Once a day, quietly: a small note says when a new Kinseam is ready");
        helpMenu.add(autoUpdateItem);
        // Kinseam: install what is in the update folder - closes, updates and opens again
        AlcMenuItem updateItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcUpdater.installFromMenu();
            }
        });
        updateItem.setup("Install update and restart...");
        AlcStageLock.guard(updateItem);
        updateItem.setToolTipText("Install the new files in Kinseam's update folder (or, if there are none, check for a new release): Kinseam closes, updates and opens again");
        helpMenu.add(updateItem);
        // Kinseam: what works on this computer, in one report to copy and send
        AlcMenuItem selfTestItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcSelfTest.showDialog();
            }
        });
        selfTestItem.setup("Kinseam Self-Test...");
        selfTestItem.setToolTipText("Check the graphics card, Spout or Syphon, NDI, music input and MIDI, and show a report to copy and send");
        helpMenu.add(selfTestItem);
        // Kinseam: the five things a show needs, passed or failed in plain words (also once on the first run)
        AlcMenuItem setupItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcSetupCheck.open();
            }
        });
        setupItem.setup("Check My Setup...");
        setupItem.setToolTipText("Music (clap and watch the meter), MIDI, the picture going out, the graphics card and room for the replay buffer: each passed or not, with what to do");
        helpMenu.add(setupItem);
        AlcMenuItem restartKinseamItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcUpdater.restartFromMenu();
            }
        });
        restartKinseamItem.setup("Restart Kinseam");
        AlcStageLock.guard(restartKinseamItem);
        helpMenu.add(restartKinseamItem);
        helpMenu.add(new JSeparator());
        // Kinseam: let Claude control Kinseam through the Kinseam MCP server (this computer only)
        final AlcCheckBoxMenuItem mcpItem = new AlcCheckBoxMenuItem();
        mcpItem.setAction(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcControl.setEnabled(mcpItem.isSelected());
                AlcMidiMap.toast(Alchemy.window.getContentPane(), mcpItem.isSelected()
                        ? "Claude can control Kinseam (this computer only)" : "Claude can no longer control Kinseam");
            }
        });
        mcpItem.setup("Let Claude Control Kinseam (MCP)");
        mcpItem.setToolTipText("On: Claude (through the Kinseam MCP server) can see and drive Kinseam - brushes, colours, drawing, effects, Spout. Only programs on this computer can connect.");
        mcpItem.setSelected(AlcControl.isEnabled());
        helpMenu.add(mcpItem);
        helpMenu.add(new JSeparator());


        // Kinseam: the project page and a way to report a problem (the Alchemy site and forum are gone)
        AlcMenuItem wwwItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcUtil.openURL(KINSEAM_WEB);
            }
        });
        wwwItem.setup("Kinseam on GitHub");
        wwwItem.setToolTipText("The Kinseam project page: releases, the manual and every brush in pictures");
        helpMenu.add(wwwItem);
        AlcMenuItem forumItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcUtil.openURL(KINSEAM_WEB + "/issues/new");
            }
        });
        forumItem.setup("Report a Problem...");
        forumItem.setToolTipText("Tell us what went wrong on GitHub (Help > Kinseam Self-Test makes a report you can paste in)");
        helpMenu.add(forumItem);

        // About menuitem not included on a MAC
        if (Alchemy.OS != OS_MAC) {
            helpMenu.add(new JSeparator());

            AbstractAction aboutAction = new AbstractAction() {

                public void actionPerformed(ActionEvent e) {
                    Alchemy.window.showAbout();
                }
            };
            AlcMenuItem aboutItem = new AlcMenuItem(aboutAction);
            aboutItem.setup(getS("aboutAlchemyTitle"));
            helpMenu.add(aboutItem);
        }

        this.add(helpMenu);

        // Kinseam: the logo at the left, the status readout at the right
        if (Alchemy.OS != OS_MAC) {
            javax.swing.ImageIcon logo = AlcUtil.getImageIcon("kinseam-icon-16.png");
            if (logo != null) {
                javax.swing.JLabel mark = new javax.swing.JLabel(logo);
                mark.setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 6));
                mark.setToolTipText("Kinseam");
                this.add(mark, 0);
            }
            this.add(javax.swing.Box.createHorizontalGlue());
            this.add(new AlcStatus());
        }
        AlcMenuTasks.arrange(this);   // Kinseam: the menus by task (Draw, Brushes, Audio, Output, Show)
        AlcAllSettings.install(this);   // Settings > All Settings... (Ctrl+,)
    }

    /** Get a string from the resource bundle */
    private String getS(String stringName) {
        return Alchemy.bundle.getString(stringName);
    }

    /** Return the height of the menubar */
    @Override
    public int getHeight() {
        return height;
    }

    /** Print the canvas */
    private void print() {
        if (printer == null) {
            printer = PrinterJob.getPrinterJob();
        }
        if (page == null) {
            page = printer.defaultPage();
            page.setOrientation(PageFormat.LANDSCAPE);
        }

        printer.setPrintable(Alchemy.canvas, page);

        if (printer.printDialog()) {
            try {
                printer.print();
            } catch (Exception e) {
                System.err.println(e);
            }
        }

    }

    private void pageSetup() {
        if (printer == null) {
            printer = PrinterJob.getPrinterJob();
        }
        if (defaultPage == null) {
            //defaultPage = new PageFormat();
            defaultPage = printer.defaultPage();
            defaultPage.setOrientation(PageFormat.LANDSCAPE);
        } else {
            defaultPage = page;
        }
        //aset = new HashPrintRequestAttributeSet();
        page = printer.pageDialog(defaultPage);
    }

    /** Ask for a path and filename to export a PDF to */
    private void export() {

        if (!AlcFileChooser.ready()) {
            return;
        }
        final AlcFileChooser fc = new AlcFileChooser(Alchemy.preferences.exportDirectory);
        fc.setDialogTitle(Alchemy.bundle.getString("exportFileTitle"));
        fc.setAcceptAllFileFilterUsed(false);
//        fc.setFileFilter(new ExportFileFilter("PNG - Transparent"));
        fc.setFileFilter(new ExportFileFilter("PNG"));
        fc.setFileFilter(new ExportFileFilter("JPG"));
//        fc.setFileFilter(new ExportFileFilter("GIF"));
        fc.setFileFilter(new ExportFileFilter("PDF"));
        fc.setFileFilter(new ExportFileFilter("SVG"));
        fc.setSelectedFile(new File(Alchemy.bundle.getString("defaultFileName")));

        // in response to a button click:
        int returnVal = fc.showSaveDialog(this);
        if (returnVal == AlcFileChooser.APPROVE_OPTION) {
            
            File file = fc.getSelectedFile();
            String parent = file.getParent();
            if(parent != null){
                Alchemy.preferences.exportDirectory = parent;
            }
            String format = fc.getFileFilter().getDescription();

            if (format.equals("PDF")) {
                Alchemy.session.saveSinglePdf(file);
            } else if (format.equals("SVG")) {
                Alchemy.session.saveSVG(file, true);
            } else if (format.equals("JPG") || format.equals("PNG")) {
                if(exportDialog == null){
                    exportDialog = new AlcExportDialog();
                }
                exportDialog.showWindow(file, format);
            }
        }
    }

    /** Copy the canvas to the clipboard as an image */
    private void copy() {
        // TODO - Implement Vector clipboard copy function
        // http://www.java2s.com/Code/Java/Swing-JFC/MimeClipboardTest.htm

        // A bug on mac with older versions of java can scramble the clipboard
        // fixed in Java 1.5 Release 3 (4238470)
        Alchemy.canvas.setGuide(false);
        AlcUtil.setClipboard(new AlcImageTransferable(Alchemy.canvas.renderSnapshot(false)), Alchemy.window);
        Alchemy.canvas.setGuide(true);
    }

    /** Make a temporary file, create a PDF, and then open it */
    private void switchVector() {
        try {
            if(Alchemy.preferences.switchVectorFormat == Alchemy.preferences.FORMAT_SVG) {
                File tempVector = File.createTempFile("AlchemyTempVectorFile", ".svg");
                tempVector.deleteOnExit();
                if (Alchemy.session.saveSVG(tempVector)) {
                    openSwitch(tempVector.toString(), Alchemy.preferences.switchVectorApp);
                } else {
                    System.out.println("Didn't save SVG");
                }
            } else {  //Otherwise, save to pdf
                File tempVector = File.createTempFile("AlchemyTempVectorFile", ".pdf");
                tempVector.deleteOnExit();
                if (Alchemy.session.saveSinglePdf(tempVector)) {
                    openSwitch(tempVector.toString(), Alchemy.preferences.switchVectorApp);
                } else {
                    System.out.println("Didn't save PDF");
                }
            }


        } catch (IOException ex) {
            System.err.println(ex);
        }

    }

    /** Make a temporary file, create a PNG, and then open it */
    private void switchBitmap() {
        try {
            File tempBitmap = File.createTempFile("AlchemyTempBitmapFile", ".png");
            tempBitmap.deleteOnExit();
            if (Alchemy.canvas.saveBitmap(tempBitmap)) {
                openSwitch(tempBitmap.toString(), Alchemy.preferences.switchBitmapApp);
            } else {
                System.out.println("Didn't save???");
            }
        } catch (IOException ex) {
            System.err.println(ex);
        }

    }

    /** Open the appropriate application with the temp file and 'switch' */
    private void openSwitch(String file, String app) {
        File path = new File(app);
        try {
            String[] commands = null;
            switch (Alchemy.OS) {
                case OS_MAC:
                    commands = new String[]{"open", "-a", path.getName(), file};
                    break;
                case OS_WINDOWS:
                    //commands = new String[]{"cmd", "/c", "start",  "\""+path.getName()+"\"", file};
                    commands = new String[]{path.getAbsolutePath(), file};
                    break;
                case OS_LINUX:
                    commands = new String[]{path.getName(), file};
                    break;
            }
            if (commands != null) {
                Runtime.getRuntime().exec(commands);
            }
        //Runtime.getRuntime().exec("open "+file);
        } catch (IOException ex) {
            System.err.println(ex);
        }
    }

    @Override
    protected void paintComponent(Graphics g) {
        if (Alchemy.OS != OS_MAC) {
            // Make sure this is not painted on Mac
            // The mac menubar is used instead
            super.paintComponent(g);
        }
    }
}

class ExportFileFilter extends javax.swing.filechooser.FileFilter {

    private final String format;

    ExportFileFilter(String format) {
        this.format = format;
    }

    public boolean accept(File f) {
        return true;
    }

    public String getDescription() {
        return format;
    }
}
