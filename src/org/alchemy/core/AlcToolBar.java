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
import javax.swing.BorderFactory;

import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;

import java.util.Random;
        
/**
 * Alchemy Toolbar
 * The disappearing toolbar
 * Housing access to all modules and their sub toolbars
 */
public class AlcToolBar extends AlcAbstractToolBar implements AlcConstants{

    //////////////////////////////////////////////////////////////
    // TOOLBAR ELEMENTS
    //////////////////////////////////////////////////////////////
    /** Popup buttons for the color, create, amd affect buttons in the toolbar
     *  These are declared global so we can hide the popup menus when hiding the toolbar */
    private AlcPopupButton createButton,  affectButton, swatchMenuButton;
    /** Modified version of AlColorButton which just holds a single color */
    AlcSingleColorButton colorButton;
    /** Saved swatch colors are built using this button */
    //private JButton swatchButton;
    /** The main tool bar inside the toolbar */
    private AlcToolBarMain mainToolBar;
    /** Kinseam settings panels */
    private AlcSpoutPanel spoutPanel;

    /** The Spout options window (the toolbar button's right-click, the Player's button) */
    void openSpoutOptions() {
        if (spoutPanel == null) {
            spoutPanel = new AlcSpoutPanel(Alchemy.window);
        }
        spoutPanel.open();
    }

    /** Kinseam: the Visual Performance window (the toolbar button, Claude, a layout) */
    void openLayers() {
        if (layersPanel == null) {
            layersPanel = new AlcLayersPanel(Alchemy.window);
        }
        layersPanel.open();
    }

    private AlcAudioPanel audioPanel;
    private AlcLayersPanel layersPanel;
    private AlcSettingsWindow autoWindow, motionWindow;
    /** Kinseam: the Create menu items, so presets can switch brush from MIDI */
    private final java.util.List<AlcRadioButtonMenuItem> createMenuItems = new java.util.ArrayList<AlcRadioButtonMenuItem>();
    /** Kinseam: the Style button, locked for brushes that need one style */
    private AlcToggleButton styleButton;
    private int styleBeforeLock = 0;

    /** Set and grey out the Style button for a brush that needs one style; free it again after */
    private void applyRequiredStyle(AlcModule m) {
        if (styleButton == null) {
            return;
        }
        int need = m.requiredStyle();
        if (need != 0) {
            if (styleBeforeLock == 0) {
                styleBeforeLock = Alchemy.canvas.getStyle();
            }
            Alchemy.canvas.setStyle(need);
            styleButton.setSelected(need == STYLE_FILL);
            styleButton.setEnabled(false);
            styleButton.setToolTipText(m.getName() + " only draws in this style");
        } else if (!styleButton.isEnabled()) {
            styleButton.setEnabled(true);
            styleButton.setToolTipText(getS("styleDescription"));
            if (styleBeforeLock != 0) {
                Alchemy.canvas.setStyle(styleBeforeLock);
                styleButton.setSelected(styleBeforeLock == STYLE_FILL);
            }
            styleBeforeLock = 0;
        }
    }

    /** Kinseam: the colour palette as its own bar along the bottom of the window */
    private JPanel colorBar;
    private boolean colorBarVisible, colorBarKeyedOn;
    /** Kinseam: keep the top toolbar and the colour bar open (View > Keep Toolbars Open) */
    private static final java.util.prefs.Preferences UI_PREFS = java.util.prefs.Preferences.userRoot().node("org/alchemy/ui");
    private boolean pinned = UI_PREFS.getBoolean("pinToolbars", true);

    @Override
    boolean isPinned() {
        return pinned && !Alchemy.preferences.paletteAttached;
    }

    @Override
    void setPinned(boolean p) {
        pinned = p;
        UI_PREFS.putBoolean("pinToolbars", p);
        toolBarKeyedOn = false;
        setToolBarVisible(p);
        setColorBarVisible(p);
        updateCanvasEvents();
    }

    /** The canvas takes the pen unless a bar that comes and goes is in the way */
    private void updateCanvasEvents() {
        Alchemy.canvas.setEvents(isPinned() || (!toolBarVisible && !colorBarVisible));
    }
    /** Kinseam: Style, Over and Line Weight - lent to the Brushes panel while it is open */
    private JPanel mainTools;
    private JComponent[] commonControls;
    private AlcSeparator commonSeparator;

    /** Kinseam: the Brushes side panel and the brushes it lists */
    private AlcBrushPanel brushPanel;
    private final java.util.List<AlcModule> brushModules = new java.util.ArrayList<AlcModule>();

    AlcBrushPanel brushPanel() {
        if (brushPanel == null) {
            brushPanel = new AlcBrushPanel(Alchemy.window, brushModules);
        }
        return brushPanel;
    }

    /** Kinseam: the Audio side panel (docks on the left) */
    private AlcAudioDock audioDock;

    AlcAudioDock audioDock() {
        if (audioDock == null) {
            audioDock = new AlcAudioDock(Alchemy.window);
        }
        return audioDock;
    }

    /** Kinseam: is the left dock (left = true) or the Brushes panel set to sit inside the main window? */
    static boolean panelInside(boolean left) {
        return java.util.prefs.Preferences.userRoot().node(left ? "org/alchemy/audiodock" : "org/alchemy/brushpanel").getBoolean("inside", false);
    }

    /** Kinseam: move the left dock (left = true) or the Brushes panel inside the main window, or out */
    void setPanelInside(boolean left, boolean in) {
        if (left) {
            audioDock().setInside(in);
        } else {
            brushPanel().setInside(in);
        }
        AlcMenuBar.sidePanelsChanged();
    }

    private boolean brushPanelOpen() {
        return brushPanel != null && brushPanel.isOpen();
    }

    @Override
    void brushPanelChanged() {
        if (brushPanelOpen()) {
            lendCommonControls(brushPanel.strokeRow());
        } else {
            lendCommonControls(null);
        }
        refreshSubToolBar();
    }

    /** Move Style, Over and Line Weight into the Brushes panel, or (target null) back to the toolbar */
    private void lendCommonControls(java.awt.Container target) {
        if (commonControls == null) {
            return;
        }
        if (target != null) {
            for (JComponent c : commonControls) {
                target.add(c);
            }
            target.revalidate();
            target.repaint();
        } else {
            for (int i = 0; i < commonControls.length; i++) {
                if (commonControls[i].getParent() != mainTools) {
                    mainTools.add(commonControls[i], i);
                }
            }
        }
        commonSeparator.setVisible(target == null);
        mainTools.revalidate();
        mainTools.repaint();
    }

    // ------------------------------------------------------------ colour bar (Kinseam)

    @Override
    void refreshSwatch() {
        swatchColorButton.refresh();
        setSwatchLRButtons();
        setRemoveColorButton();
    }

    /** The Create button wears the current brush's icon (with a small arrow: it opens the brushes) */
    @Override
    void createChanged() {
        if (createButton == null || Alchemy.plugins == null) {
            return;
        }
        int i = Alchemy.plugins.currentCreate;
        if (i < 0 || i >= Alchemy.plugins.creates.length) {
            return;
        }
        AlcModule m = Alchemy.plugins.creates[i];
        applyRequiredStyle(m);
        if (audioDock != null) {
            audioDock.brushChanged();
        }
        javax.swing.ImageIcon icon = AlcUtil.getImageIcon(m.getIconUrl());
        if (icon != null && icon.getIconWidth() > 0) {
            int w = Math.max(28, icon.getIconWidth() + 6), h = Math.max(24, icon.getIconHeight());
            java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = im.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            icon.paintIcon(null, g, 0, (h - icon.getIconHeight()) / 2);
            g.setColor(AlcTheme.text());
            g.fillPolygon(new int[]{w - 6, w - 1, w - 3}, new int[]{h - 6, h - 6, h - 3}, 3);
            g.dispose();
            createButton.setIcon(new javax.swing.ImageIcon(im));
            createButton.setRolloverIcon(null);
            createButton.setPressedIcon(null);
        }
        createButton.setToolTipText("Brush: " + m.getName() + " - click for the Brushes panel (K), right-click for the list");
    }

    @Override
    JComponent getColorBar() {
        return colorBar;
    }

    @Override
    boolean isColorBarVisible() {
        return colorBarVisible;
    }

    private int colorBarHeight() {
        return swatchToolBar.getHeight() + GRIP;
    }

    // ---- Kinseam: drag the top edge of the colour bar to make it taller or shorter
    private static final int GRIP = 6, BAR_MIN = 40, BAR_MAX = 320, BAR_DEFAULT = 60;
    private static final java.util.prefs.Preferences BAR_PREFS =
            java.util.prefs.Preferences.userRoot().node("org/alchemy/colourbar");

    private void setColorBarSize(int h, boolean save) {
        h = Math.max(BAR_MIN, Math.min(BAR_MAX, h));
        swatchToolBar.setBarHeight(h);
        applyBarSize(h);
        if (save) {
            BAR_PREFS.putInt("height", h);
            AlcWindowMemory.flushSoon();
        }
        layoutColorBar();
        colorBar.repaint();
    }

    private AlcTwoColour twoColour;
    private Box addRemoveRow;
    private Boolean compactNow;

    /** Kinseam: a short bar drops the button labels and lays the small buttons side by side */
    private void applyBarSize(int h) {
        boolean compact = h < 58;
        colorButton.setPanelHeight(compact ? Math.max(24, h - 6) : 60);
        twoColour.setBarHeight(h);
        if (compactNow == null || compactNow != compact) {
            compactNow = compact;
            setLabels(swatchTools, compact);
            if (addRemoveRow == null) {
                addRemoveRow = new Box(BoxLayout.X_AXIS);
            }
            Box from = compact ? addRemoveBox : addRemoveRow, to = compact ? addRemoveRow : addRemoveBox;
            for (Component c : from.getComponents()) {
                to.add(c);
            }
            for (int i = 0; i < swatchTools.getComponentCount(); i++) {
                if (swatchTools.getComponent(i) == from) {
                    swatchTools.remove(i);
                    swatchTools.add(to, i);
                    break;
                }
            }
        }
        swatchTools.revalidate();
        swatchTools.repaint();
        swatchColorButton.refresh();
    }

    private static void setLabels(Container c, boolean compact) {
        for (Component k : c.getComponents()) {
            if (k instanceof AbstractButton) {
                AbstractButton b = (AbstractButton) k;
                // tall icon buttons (the transparency lock) squeeze to fit a short bar
                if (compact && b.getClientProperty("kinSize") == null && b.getPreferredSize().height > 34) {
                    b.putClientProperty("kinSize", Boolean.TRUE);
                    b.setPreferredSize(new Dimension(Math.min(b.getPreferredSize().width, 34), 34));
                } else if (!compact && b.getClientProperty("kinSize") != null) {
                    b.putClientProperty("kinSize", null);
                    b.setPreferredSize(null);
                }
                if (compact && b.getText() != null && b.getText().length() > 0) {
                    b.putClientProperty("kinText", b.getText());
                    b.setText("");
                } else if (!compact && b.getClientProperty("kinText") != null) {
                    b.setText((String) b.getClientProperty("kinText"));
                    b.putClientProperty("kinText", null);
                }
            } else if (k instanceof JLabel) {
                k.setVisible(!compact);
            } else if (k instanceof Container) {
                setLabels((Container) k, compact);
            }
        }
    }

    private JComponent makeColorBarGrip() {
        final JComponent grip = new JComponent() {

            @Override
            protected void paintComponent(Graphics g) {
                g.setColor(COLOR_UI_START);
                g.fillRect(0, 0, getWidth(), getHeight());
                g.setColor(COLOR_UI_LINE);
                g.drawLine(0, 0, getWidth(), 0);
                int cx = getWidth() / 2;
                g.fillRoundRect(cx - 20, 2, 40, 3, 3, 3);
            }
        };
        grip.setOpaque(true);
        grip.setPreferredSize(new Dimension(10, GRIP));
        grip.setCursor(Cursor.getPredefinedCursor(Cursor.N_RESIZE_CURSOR));
        grip.setToolTipText("Drag to resize the colour bar - double-click or right-click to reset");
        MouseAdapter m = new MouseAdapter() {

            private int startY, startH;

            @Override
            public void mousePressed(MouseEvent e) {
                if (SwingUtilities.isRightMouseButton(e)) {
                    JPopupMenu pm = new JPopupMenu();
                    JMenuItem reset = new JMenuItem("Reset colour bar size");
                    reset.addActionListener(new ActionListener() {

                        public void actionPerformed(ActionEvent ev) {
                            setColorBarSize(BAR_DEFAULT, true);
                        }
                    });
                    pm.add(reset);
                    pm.show(grip, e.getX(), e.getY());
                    return;
                }
                startY = e.getYOnScreen();
                startH = swatchToolBar.getHeight();
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e)) {
                    setColorBarSize(startH + (startY - e.getYOnScreen()), false);
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (AlcTap.doubleTap(e)) {   // double-tap: back to the usual size (on release: a pen's tap sends no click)
                    setColorBarSize(BAR_DEFAULT, true);
                } else if (SwingUtilities.isLeftMouseButton(e)) {
                    setColorBarSize(swatchToolBar.getHeight(), true);
                }
            }
        };
        grip.addMouseListener(m);
        grip.addMouseMotionListener(m);
        return grip;
    }

    /** Put the colour bar along the bottom of the window */
    private void layoutColorBar() {
        java.awt.Container p = colorBar.getParent();
        if (p != null) {
            java.awt.Rectangle nb = new java.awt.Rectangle(0, p.getHeight() - colorBarHeight(), p.getWidth(), colorBarHeight());
            if (!nb.equals(colorBar.getBounds())) {
                colorBar.setBounds(nb);
                colorBar.validate();
                // the colour square and swatches draw at their real size once the bar has one
                colorButton.refresh();
                swatchColorButton.refresh();
            }
        }
    }

    void setColorBarVisible(boolean visible) {
        if (visible == colorBarVisible) {
            return;
        }
        colorBarVisible = visible;
        if (visible) {
            layoutColorBar();
        } else {
            colorBarKeyedOn = false;
            colorButton.hidePopup();
            swatchMenuButton.hidePopup();
            Alchemy.canvas.restoreCursor();
        }
        colorBar.setVisible(visible);
        updateCanvasEvents();
    }

    @Override
    void toggleColorBar(int y) {
        java.awt.Container p = colorBar.getParent();
        if (p == null) {
            return;
        }
        int h = p.getHeight();
        if (y > h - 10) {
            setColorBarVisible(true);
        } else if (isPinned()) {
            return;   // kept open: never hides by itself
        } else if (colorBarVisible && y < h - colorBarHeight() - 5 && !colorBarKeyedOn
                && !colorButton.isPopupVisible() && !swatchMenuButton.isPopupVisible()) {
            setColorBarVisible(false);
        }
    }

    @Override
    void canvasPressed(int y) {
        if (isPinned()) {
            return;
        }
        java.awt.Container p = colorBar.getParent();
        if (colorBarVisible && p != null && y < p.getHeight() - colorBarHeight()) {
            setColorBarVisible(false);
        }
    }

    @Override
    void openBrushPanelAtStartup() {
        if (AlcBrushPanel.wasOpen()) {
            brushPanel().open();
        }
        if (AlcAudioDock.wasOpen()) {
            audioDock().open();
        }
    }

    private AlcSpinner lineWidthSpinnerRef;

    @Override
    void refreshStroke() {
        if (lineWidthSpinnerRef != null && lineWidthSpinnerRef.getValue() != Math.round(Alchemy.canvas.getLineWidth())) {
            lineWidthSpinnerRef.setValue(Math.max(1, Math.round(Alchemy.canvas.getLineWidth())));
        }
        if (styleButton != null) {
            styleButton.setSelected(Alchemy.canvas.getStyle() == STYLE_FILL);
        }
        if (underOverRef != null && underOverRef.isSelected() != Alchemy.canvas.getDrawUnder()) {
            underOverRef.setSelected(Alchemy.canvas.getDrawUnder());
            underOverRef.setText(getS(Alchemy.canvas.getDrawUnder() ? "underTitle" : "overTitle"));
        }
    }

    private AlcToggleButton underOverRef;

    private AlcToggleButton songsButton;
    private boolean songsBusy;

    /** Lit while a song is recording, waiting or playing */
    void songsActive(boolean busy) {
        songsBusy = busy;
        if (songsButton != null) {
            songsButton.setSelected(busy);
        }
    }

    private final java.util.List<AlcCheckBoxMenuItem> affectMenuItems = new java.util.ArrayList<AlcCheckBoxMenuItem>();

    @Override
    void setAffect(int index, boolean on) {
        for (AlcCheckBoxMenuItem item : affectMenuItems) {
            if (item.getIndex() == index && item.isSelected() != on) {
                // a source other than the menu item flips the check and applies it
                item.getAction().actionPerformed(new ActionEvent(this, ActionEvent.ACTION_PERFORMED, "song"));
            }
        }
    }

    /** Kinseam: the artist's Brush Lab recipes, listed after the modules in the Create menu */
    private final java.util.List<Component> recipeItems = new java.util.ArrayList<Component>();
    private java.util.List<String> recipeItemNames = java.util.Collections.emptyList();
    private ButtonGroup createGroup;

    /** Rebuild the recipe items when the recipes change; tick the brush in use (Swing thread) */
    private void refreshRecipeItems() {
        if (createButton == null || createGroup == null) {
            return;
        }
        java.util.List<String> names = AlcRecipes.userNames();
        if (!names.equals(recipeItemNames)) {
            for (Component c : recipeItems) {
                createButton.removeItem(c);
                if (c instanceof AbstractButton) {
                    createGroup.remove((AbstractButton) c);
                }
            }
            recipeItems.clear();
            recipeItemNames = new java.util.ArrayList<String>(names);
            if (!names.isEmpty() && AlcBrushEntries.lab(Alchemy.plugins.creates) != null) {
                JSeparator sep = new JSeparator();
                recipeItems.add(sep);
                createButton.addItem(sep);
                for (final String n : names) {
                    final AlcBrushEntries.Entry e = AlcBrushEntries.find(n);
                    if (e == null || !e.isRecipe()) {
                        continue;   // a module of the same name wins
                    }
                    JRadioButtonMenuItem item = new JRadioButtonMenuItem(n + "  (Lab)");
                    item.setFont(FONT_MEDIUM);
                    item.setToolTipText("A Brush Lab brush of yours");
                    item.addActionListener(new ActionListener() {

                        public void actionPerformed(ActionEvent ev) {
                            AlcBrushEntries.select(e);
                        }
                    });
                    createGroup.add(item);
                    recipeItems.add(item);
                    createButton.addItem(item);
                }
            }
        }
        markCreateItem();
    }

    /** Tick the Create menu item of the brush in use: a recipe item when Brush Lab draws one */
    private void markCreateItem() {
        AlcBrushEntries.Entry cur = AlcBrushEntries.current();
        if (cur == null) {
            return;
        }
        if (cur.isRecipe()) {
            for (Component c : recipeItems) {
                if (c instanceof JRadioButtonMenuItem && ((JRadioButtonMenuItem) c).getText().equals(cur.recipe + "  (Lab)")) {
                    ((JRadioButtonMenuItem) c).setSelected(true);
                }
            }
        } else {
            for (AlcRadioButtonMenuItem item : createMenuItems) {
                if (item.getIndex() == cur.module.getIndex()) {
                    item.setSelected(true);
                }
            }
        }
    }

    /** Select a Create module, as if chosen from the Create menu */
    @Override
    void selectCreate(int index) {
        if (Alchemy.plugins.currentCreate == index) {
            return;
        }
        removeSubToolBarSection(0);
        Alchemy.plugins.setCurrentCreate(index);
        markCreateItem();
    }
    /** The swatch tool bar inside the toolbar */
    private AlcToolBarMain swatchToolBar;
    /** The sub toolbar below the main toolbar */
    private AlcToolBarSub subToolBar;
    /** Container holding the main and sub toolbars */
    JPanel toolBars;

    /** The swatch toolbar area that holds saved colors */
    //private JPanel swatchColors;
    private JPanel swatchColorPanel;
    private AlcSwatchColorButton swatchColorButton;
   
    /** The rest of the swatch toolbar */  
    private JPanel swatchTools;
    private Box addRemoveBox;
    private Box transparencyBox;
    
    /** Swatch Color Control Buttons */
    private AlcButton removeFromSwatchButton;
    private AlcButton moveColorLeftButton;
    private AlcButton moveColorRightButton;
    
    private AlcButton undoButton;
    private AlcToggleButton zoomButton;
    
    /** Detach toolbar button */ 
    private JButton detachButton;
    /** Transparency slider */
    private AlcSlider transparencySlider;
    /** Sections within the sub toolbar - either loaded or not */
    private AlcToolBarSubSection[] affectSubToolBarSections;
    /** The create section within the sub toolbar - index of the loaded section */
    private AlcToolBarSubSection createSubToolBarSection;
    /** Number of current sub toolbar sections loaded */
    private int currentSubToolBarSections = 0;
    /** Color picker */
    private AlcColorPicker lClickPicker,  rClickPicker;
    /** Foreground Background Button - gets updated when the colors are swapped */
    //AlcToggleButton fgbgButton;
    //////////////////////////////////////////////////////////////
    // TOOLBAR CONTROL
    //////////////////////////////////////////////////////////////
    /** Visibility of the ToolBar */
    private boolean toolBarVisible = true;
    /** Kinseam: TAB hides the toolbars, the menu bar and the open panels, and brings them back */
    private AlcHideAll hideAll;

    AlcHideAll hideAll() {
        return hideAll;
    }
    /** If the toolbar has been turned on by a key or not */
    private boolean toolBarKeyedOn = false;
    /** Height of the ToolBar */
    private static int toolBarHeight = 60;
    /** Total height of all tool bars */
    private int totalHeight = 60;
    /** Timer to delay the hiding of the toolbar */
    private javax.swing.Timer toolBarTimer;
    /** Cursor inside toolbar or not */
    private boolean insideToolBar;
    
    private Random random = new Random();
    
    private boolean swatched=false;
    private AbstractAction toolBarFlipAction;
    
 
    /** Schedule update for the Foreground/Background button */
    //private boolean updateSwapButton = false;
    /**
     * Creates a new instance of AlcToolBar
     */
    AlcToolBar() {
        
        // General Toolbar settings
        this.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 0));
        this.setOpaque(false);
        this.setName("Toolbar");
        this.setLayout(new BorderLayout());
        
        // Create a container for the two toolbars
        toolBars = new JPanel(new BorderLayout());
        toolBars.setOpaque(false);
        
        // Flip between main and swatch toolbars
        toolBarFlipAction = new AbstractAction() {
            public void actionPerformed(ActionEvent e) {
                flipToolBar();
            }           
        };
        
        // Kinseam: Shift+TAB shows or hides the colour bar; TAB hides everything (and brings it back)
        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_TAB, "Show or Hide the Colour Bar", toolBarFlipAction, KeyEvent.SHIFT_MASK);
        hideAll = new AlcHideAll(Alchemy.window, new AlcHideAll.Bars() {

            public boolean toolBar() {
                return toolBarVisible;
            }

            public void toolBar(boolean visible) {
                setToolBarVisible(visible);
                toolBarKeyedOn = visible;   // brought back by a key: it stays
            }

            public boolean colourBar() {
                return colorBarVisible;
            }

            public void colourBar(boolean visible) {
                setColorBarVisible(visible);
                if (visible) {
                    colorBarKeyedOn = true;
                }
            }

            public boolean menuBar() {
                return Alchemy.menuBar != null && Alchemy.menuBar.isVisible();
            }

            public void menuBar(boolean visible) {
                if (Alchemy.menuBar != null) {
                    Alchemy.menuBar.setVisible(visible);
                    Alchemy.window.getRootPane().revalidate();
                }
                AlcStatus.floatOver(!visible);   // the status stays in sight
            }
        });
        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_TAB, "Hide Everything (Toolbars, Menus and Panels)", new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                hideAll.toggle();
            }
        });
               
        // Create and add the main toolbar      
        mainToolBar = loadToolBar();
        toolBars.add("Center", mainToolBar);
        
        // Create the swatch toolbar, don't show till toolbar flip
        swatchToolBar = loadSwatchBar();
        colorBar = new JPanel(new BorderLayout());
        colorBar.setOpaque(false);
        colorBar.add(swatchToolBar, BorderLayout.CENTER);
        colorBar.add(makeColorBarGrip(), BorderLayout.NORTH);
        swatchToolBar.setBarHeight(Math.max(BAR_MIN, Math.min(BAR_MAX, BAR_PREFS.getInt("height", BAR_DEFAULT))));
        applyBarSize(swatchToolBar.getHeight());
        colorBar.setVisible(false);
        
        // Create and add the sub toolbar
        subToolBar = loadSubToolBar();
        // Make it invisible until it gets some content
        toolBars.add("South", subToolBar);
        subToolBar.setVisible(true);

        if (!Alchemy.preferences.paletteAttached) {
            this.add("South", toolBars);
        }

        // Hide the toolbar with the space key
        AbstractAction toolBarAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                if (!Alchemy.preferences.paletteAttached) {
                    if (toolBarVisible) {
                        setToolBarVisible(false);
                        toolBarKeyedOn = false;
                    } else {
                        setToolBarVisible(true);
                        toolBarKeyedOn = true;
                    }
                }
            }
        };
        
        // Shortcut - SPACE
        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_SPACE, "toggleToolBar", toolBarAction);
          
        // Hide the cursor with the H key
        AbstractAction hideCursorAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                if (Alchemy.canvas.getCursor() == CURSOR_BLANK) {
                    Alchemy.canvas.setCursor(CURSOR_CROSS);
                } else {
                    Alchemy.canvas.setCursor(CURSOR_BLANK);
                }
            }
        };

        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_H, "toggleCursor", hideCursorAction);

        // Kinseam: Shift+H - Hold (brush and variation changes from Scenes and Songs wait)
        AbstractAction holdAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcHold.setHeld(!AlcHold.held());
            }
        };
        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_H, "Hold", holdAction, KeyEvent.SHIFT_MASK);

        // Start the eyedropper with the I key
        AbstractAction eyedropperAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                        lClickPicker.startEyeDropper();
            }
        };

        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_I, "startEyeDropper", eyedropperAction);

        this.windowSize = new Dimension(Alchemy.window.getWindowSize().width, mainToolBar.getHeight());

        // Turn off the visibility until the mouse enters the top of the screen
        // (Kinseam: unless the toolbars are kept open)
        setToolBarVisible(isPinned());
        setColorBarVisible(isPinned());
        updateCanvasEvents();
    }
    
    private AlcToolBarMain loadSwatchBar(){

        AlcToolBarMain toolBarGroup = new AlcToolBarMain();

        JPanel toolBar = new JPanel();
        toolBar.setOpaque(false);  
        toolBar.setLayout(new BorderLayout());        
        
        swatchTools = new JPanel();
        swatchTools.setOpaque(false);
        swatchTools.setLayout(new FlowLayout(FlowLayout.LEFT, 5, 2));
        
        addRemoveBox = new Box(BoxLayout.Y_AXIS);
        transparencyBox = new Box(BoxLayout.X_AXIS);         
        
        swatchColorPanel = new JPanel();
        swatchColorPanel.setLayout(new BorderLayout());
        swatchColorPanel.setOpaque(false);
        
        swatchColorButton = new AlcSwatchColorButton();
        
        //////////////////////////////////////////////////////////////
        // Switch to Tools Bar Button
        //////////////////////////////////////////////////////////////

        AlcButton deswatchButton = new AlcButton(toolBarFlipAction);
        deswatchButton.setup("", getS("flipToolbarDescription"), AlcUtil.getUrlPath("switch-swatch.png"));
        //total top margin is 8 - 2 by Jpanel, 6 here
        deswatchButton.setBorder(BorderFactory.createEmptyBorder(6, 5, 6, 5));
        // Kinseam: the colour palette is its own bar now - no flip button
 
        //////////////////////////////////////////////////////////////
        // Swatch Menu
        //////////////////////////////////////////////////////////////       
        
        swatchMenuButton = new AlcPopupButton(getS("swatchMenuTitle"), getS("swatchMenuDescription"), AlcUtil.getUrlPath("swatchMenu.png"));
        
        //------------------------------------------------------------
        // Swatch Menu -> Clear Swatch
        
        AlcMenuItem clearSwatch; 
         
        AbstractAction clearSwatchAction = new AbstractAction() {
            public void actionPerformed(ActionEvent e) {                
                Alchemy.canvas.swatch.clear();
                Alchemy.canvas.activeSwatchIndex = -1;
                swatchColorButton.refresh();
                setSwatchLRButtons();
                setRemoveColorButton();          
            }
        };
        clearSwatch = new AlcMenuItem(clearSwatchAction);
        clearSwatch.setup(getS("clearSwatchTitle"));
        swatchMenuButton.addItem(clearSwatch);
        
        //------------------------------------------------------------
        // Swatch Menu -> Set Background Color
        
        AlcMenuItem setBackgroundColor; 
         
        AbstractAction setBackgroundAction = new AbstractAction() {
            public void actionPerformed(ActionEvent e) {                
                ActionListener colorAction = new ActionListener() {
                    public void actionPerformed(ActionEvent event) {             
                        Alchemy.canvas.setBackgroundColor(Alchemy.colorSelector.getColor());
                    }
                };
                
                Alchemy.colorSelector.show(colorAction, null, Alchemy.canvas.getBackgroundColor());
            }
        };
        setBackgroundColor = new AlcMenuItem(setBackgroundAction);
        setBackgroundColor.setup(getS("setBackgroundTitle"));
        swatchMenuButton.addItem(setBackgroundColor);
       
        //------------------------------------------------------------
        // Swatch Menu -> ColourLovers.com Swatch        
        
        AlcMenuItem setColourLovers; 
         
        AbstractAction setColourLoversAction = new AbstractAction() {
            public void actionPerformed(ActionEvent e) {                
 //               Alchemy.colourIO.setCLSwatch(random.nextInt(3000)+1);
                Alchemy.colourIO.clc.getCL(random.nextInt(999)+1);
                swatchColorButton.refresh();
                setSwatchLRButtons();
                setRemoveColorButton();
                    
            }
        };
        setColourLovers = new AlcMenuItem(setColourLoversAction);
        setColourLovers.setup(getS("getColourLoversTitle"));
        // Kinseam: "Get random swatch" (COLOURlovers.com) taken out of the menu

        // Kinseam: show or hide the second colour beside the colour square
        final AlcMenuItem twoColourItem = new AlcMenuItem(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                boolean on = !twoColour.isVisible();
                AlcTwoColour.setShown(on);
                twoColour.setVisible(on);
                swatchTools.revalidate();
                swatchTools.repaint();
                ((AlcMenuItem) e.getSource()).setText(on ? "Hide Second Colour" : "Two Colours (W swaps)");
            }
        });
        twoColourItem.setup(AlcTwoColour.isShown() ? "Hide Second Colour" : "Two Colours (W swaps)");
        swatchMenuButton.addItem(twoColourItem);
        
        //------------------------------------------------------------
        // Swatch Menu -> Modulate Swatch     
        
        AlcMenuItem modulateSwatch; 
         
        AbstractAction modulateSwatchAction = new AbstractAction() {
            public void actionPerformed(ActionEvent e) {                
                Alchemy.colourIO.launchModulateDialog();
                swatchColorButton.refresh();
            }
        };
        modulateSwatch = new AlcMenuItem(modulateSwatchAction);
        modulateSwatch.setup(getS("modulateSwatchTitle"));
        swatchMenuButton.addItem(modulateSwatch);
        
        AlcMenuItem repeatMod; 
         
        AbstractAction repeatModAction = new AbstractAction() {
            public void actionPerformed(ActionEvent e) {                
                Alchemy.colourIO.modulateSwatch();
                swatchColorButton.refresh();
            }
        };
        repeatMod = new AlcMenuItem(repeatModAction);
        repeatMod.setup(getS("repeatModulationTitle"));
        swatchMenuButton.addItem(repeatMod);
        //repeatMod.setEnabled(false);
        
        //------------------------------------------------------------
        // Swatch Menu -> Load Swatch
        AlcMenuItem loadSwatch; 
         
        AbstractAction loadSwatchAction = new AbstractAction() {
            public void actionPerformed(ActionEvent e) {                
                Alchemy.colourIO.importFileSwatch();
                swatchColorButton.refresh();
                setSwatchLRButtons();
                setRemoveColorButton();
                    
            }
        };
        loadSwatch = new AlcMenuItem(loadSwatchAction);
        loadSwatch.setup(getS("importSwatchTitle"));
        swatchMenuButton.addItem(loadSwatch);
        
        //------------------------------------------------------------
        // Swatch Menu -> Save Swatch
        AlcMenuItem saveSwatch; 
         
        AbstractAction saveSwatchAction = new AbstractAction() {
            public void actionPerformed(ActionEvent e) {                
                Alchemy.colourIO.exportSwatch();                    
            }
        };
        saveSwatch = new AlcMenuItem(saveSwatchAction);
        saveSwatch.setup(getS("exportSwatchTitle"));
        swatchMenuButton.addItem(saveSwatch);
 
        // ---------------
        // END SWATCH MENU
        // ---------------
        
        //total top margin is 8 - 2 by Jpanel, 6 here
        swatchMenuButton.setBorder(BorderFactory.createEmptyBorder(6, 5, 0, 5));
        swatchTools.add(swatchMenuButton);

        // Kinseam: the Colour Palette window (recovered from the Dec 2 build)
        AlcButton paletteButton = new AlcButton(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcPaletteWindow.open();
            }
        });
        paletteButton.setup("Palette", "Open your colour palettes: click a colour to draw with it, edit and save palettes",
                AlcUtil.getUrlPath("palette-window.png"));
        swatchTools.add(paletteButton);
        AlcToolHighlight.watch(paletteButton, new AlcToolHighlight.Test() {

            public boolean get() {
                return AlcPaletteWindow.isOpen();
            }
        }, null);
        AlcToolHighlight.watch(swatchMenuButton, new AlcToolHighlight.Test() {

            public boolean get() {
                return swatchMenuButton.isPopupVisible();
            }
        }, null);
        swatchTools.add(new AlcSeparator());
        
        //////////////////////////////////////////////////////////////
        // TRANSPARENCY LOCK
        //////////////////////////////////////////////////////////////
        
        final AlcToggleButton lockButton = new AlcToggleButton();
        AbstractAction toggleLockAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                Alchemy.canvas.toggleAlphaLocked();
                swatchColorButton.refresh();
            }
        };

        lockButton.setAction(toggleLockAction);
        lockButton.setup("", getS("alphaLockDescription"), AlcUtil.getUrlPath("lock.png"));
        lockButton.setSelected(Alchemy.canvas.isAlphaLocked());

        transparencyBox.add(lockButton);
        
        //////////////////////////////////////////////////////////////
        // TRANSPARENCY SLIDER
        //////////////////////////////////////////////////////////////
        
        transparencySlider = new AlcSlider(getS("transparencyTitle"), getS("transparencyDescription"), 0, 255, 254);
        transparencySlider.addChangeListener(
                new ChangeListener() {

                    public void stateChanged(ChangeEvent e) {

                        //JSlider source = (JSlider) e.getSource();
                        if (!transparencySlider.getValueIsAdjusting()) {
                            Alchemy.canvas.setAlpha(transparencySlider.getValue());
                            refreshColorButton();
                            swatchColorButton.refresh();
                        }
                    }
                });

        transparencyBox.add(transparencySlider);

        //////////////////////////////////////////////////////////////
        // KINSEAM BLEND MODE (for the strokes drawn next; each keeps its own)
        //////////////////////////////////////////////////////////////
        blendBox = new javax.swing.JComboBox<String>(AlcBlend.NAMES);
        blendBox.setFont(blendBox.getFont().deriveFont(11f));
        blendBox.setFocusable(false);
        blendBox.setMaximumSize(blendBox.getPreferredSize());
        blendBox.setSelectedIndex(Alchemy.canvas.getBlend());
        blendBox.setToolTipText(blendTip(Alchemy.canvas.getBlend()));
        blendBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (!refreshingBlend && blendBox.getSelectedIndex() >= 0) {
                    Alchemy.canvas.setBlend(blendBox.getSelectedIndex());
                    String note = Alchemy.canvas.blendNote();
                    if (note != null) {
                        AlcMidiMap.toast(blendBox, note);
                    }
                }
            }
        });
        transparencyBox.add(javax.swing.Box.createHorizontalStrut(4));
        transparencyBox.add(blendBox);
        swatchTools.add(transparencyBox);
        
        //////////////////////////////////////////////////////////////
        // Current Color Button
        //////////////////////////////////////////////////////////////
                    
        String colorTitle = getS("colorTitle");
        colorButton = new AlcSingleColorButton(colorTitle, getS("colorDescription"), 64);
        lClickPicker = new AlcColorPicker(colorButton,0);
        rClickPicker = new AlcColorPicker(colorButton,1);
        
        colorButton.addlClickItem(lClickPicker);
        colorButton.addrClickItem(rClickPicker);
        swatchTools.add(colorButton);

        // Kinseam: the second colour - click or W swaps it with the colour square
        twoColour = new AlcTwoColour();
        twoColour.setVisible(AlcTwoColour.isShown());
        swatchTools.add(twoColour);
        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_W, "Swap Colours", new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                if (twoColour.isVisible()) {
                    twoColour.swap();
                }
            }
        });
        
        //////////////////////////////////////////////////////////////
        // SWATCH NUMBERPAD ACTIONS
        ////////////////////////////////////////////////////////////// 
        
        AbstractAction transparencyUpAction = new AbstractAction() {
            public void actionPerformed(ActionEvent e) {
                if(Alchemy.canvas.getAlpha()<255){
                    if(Alchemy.canvas.getAlpha()>245){
                        Alchemy.canvas.setAlpha(255);
                    }else{
                        Alchemy.canvas.setAlpha(Alchemy.canvas.getAlpha()+10);
                    }
                    swatchColorButton.refresh();
                    refreshColorButton();
                }
            }
        };
        AbstractAction transparencyDownAction = new AbstractAction() {
            public void actionPerformed(ActionEvent e) {
                if(Alchemy.canvas.getAlpha()>0){
                    if(Alchemy.canvas.getAlpha()<10){
                        Alchemy.canvas.setAlpha(0);
                    }else{
                        Alchemy.canvas.setAlpha(Alchemy.canvas.getAlpha()-10);
                    }
                    swatchColorButton.refresh();
                    refreshColorButton();
                }
            }
        };
        AbstractAction nextColorAction = new AbstractAction() {
            public void actionPerformed(ActionEvent e) {
                if(Alchemy.canvas.activeSwatchIndex<Alchemy.canvas.swatch.size()-1){
                    Alchemy.canvas.activeSwatchIndex++;                
                }else{
                    Alchemy.canvas.activeSwatchIndex=0;
                }
                updateSwatchColorChange();
            }
        };
        AbstractAction prevColorAction = new AbstractAction() {
            public void actionPerformed(ActionEvent e) {
                if(Alchemy.canvas.activeSwatchIndex==0){
                    Alchemy.canvas.activeSwatchIndex=Alchemy.canvas.swatch.size()-1;                
                }else{
                    Alchemy.canvas.activeSwatchIndex--;
                }
                updateSwatchColorChange();
            }
        };
        
        // x key sets active color to background color - to "erase"
        
        AbstractAction setEraseColor = new AbstractAction() {
            public void actionPerformed(ActionEvent e) {
                if(Alchemy.canvas.getColor().getRGB()==Alchemy.canvas.getBackgroundColor().getRGB()){
                    Alchemy.canvas.setColor(Alchemy.canvas.previousColor);                 
                }else{
                    Alchemy.canvas.setColor(Alchemy.canvas.getBackgroundColor());
                }
                refreshColorButton();
            }
        };
        
        Alchemy.shortcuts.setShortcut(null,KeyEvent.VK_X, getS("eraseQuickKey"),setEraseColor);
        
        
        //////////////////////////////////////////////////////////////
        // SWATCH NUMBERPAD SHORTCUTS
        ////////////////////////////////////////////////////////////// 
        
        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_MULTIPLY, getS("transparencyUp"), transparencyUpAction);
        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_DIVIDE, getS("transparencyDown"), transparencyDownAction);
        final int VK_ADD = 0x6B;
        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_ADD,  getS("nextColor"), nextColorAction);
        final int VK_SUBTRACT = 0x6D;
        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_SUBTRACT, getS("previousColor"), prevColorAction);
        final int VK_DECIMAL = 0x6E;
        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_DECIMAL, getS("repeatModulation"), repeatModAction);
        
        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_NUMPAD0, getS("swatchQuickKey")+" 0", buildSwatchQuickKey(0));
        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_NUMPAD1, getS("swatchQuickKey")+" 1", buildSwatchQuickKey(1));
        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_NUMPAD2, getS("swatchQuickKey")+" 2", buildSwatchQuickKey(2));
        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_NUMPAD3, getS("swatchQuickKey")+" 3", buildSwatchQuickKey(3));
        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_NUMPAD4, getS("swatchQuickKey")+" 4", buildSwatchQuickKey(4));
        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_NUMPAD5, getS("swatchQuickKey")+" 5", buildSwatchQuickKey(5));
        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_NUMPAD6, getS("swatchQuickKey")+" 6", buildSwatchQuickKey(6));
        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_NUMPAD7, getS("swatchQuickKey")+" 7", buildSwatchQuickKey(7));
        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_NUMPAD8, getS("swatchQuickKey")+" 8", buildSwatchQuickKey(8));
        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_NUMPAD9, getS("swatchQuickKey")+" 9", buildSwatchQuickKey(9));
              
        //////////////////////////////////////////////////////////////
        // ADD COLOR TO SWATCH BUTTON
        //////////////////////////////////////////////////////////////
                
        AbstractAction addToSwatchAction = new AbstractAction() {
            public void actionPerformed(ActionEvent e) {                
                Alchemy.canvas.addCurrentColorToSwatch();
                
                if(!removeFromSwatchButton.isEnabled()){
                    removeFromSwatchButton.setEnabled(true);
                }
                setSwatchLRButtons(); 
                swatchColorButton.refresh();
            }
        };
        AlcButton addToSwatchButton = new AlcButton(addToSwatchAction);
        addToSwatchButton.setup("", getS("addToSwatchDescription"), AlcUtil.getUrlPath("add.png"));
        addToSwatchButton.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 0));
        //addRemoveBox.setBorder(BorderFactory.createLineBorder(Color.GREEN, 1));
        addRemoveBox.add(addToSwatchButton);
                      
        //////////////////////////////////////////////////////////////
        // REMOVE COLOR FROM SWATCH BUTTON
        //////////////////////////////////////////////////////////////
                
        AbstractAction removeFromSwatchAction = new AbstractAction() {
            public void actionPerformed(ActionEvent e) {                
                
               Alchemy.canvas.swatch.remove(Alchemy.canvas.activeSwatchIndex);
               if(Alchemy.canvas.activeSwatchIndex>=Alchemy.canvas.swatch.size()){
                  Alchemy.canvas.activeSwatchIndex=Alchemy.canvas.swatch.size()-1;
               }
               
               setSwatchLRButtons(); 
               
               if(Alchemy.canvas.swatch.isEmpty()){
                  removeFromSwatchButton.setEnabled(false);
                  swatchColorButton.clear();
               }else{
                  swatchColorButton.refresh();
               }
               
            }
        };
        
        removeFromSwatchButton = new AlcButton(removeFromSwatchAction);
        AlcWhy.when(removeFromSwatchButton, "The swatch is empty: add a colour to it first");
        removeFromSwatchButton.setup("", getS("removeFromSwatchDescription"), AlcUtil.getUrlPath("remove.png"));
        
        //add a little gap between buttons
        removeFromSwatchButton.setBorder(BorderFactory.createEmptyBorder(5, 0, 0, 0));
        
        addRemoveBox.add(removeFromSwatchButton);

        swatchTools.add(addRemoveBox);
             
        //////////////////////////////////////////////////////////////
        // SEPARATOR
        //////////////////////////////////////////////////////////////
        swatchTools.add(new AlcSeparator());
        //////////////////////////////////////////////////////////////
        // Move Active Color Left Button
        //////////////////////////////////////////////////////////////
                
        AbstractAction moveColorLeftAction = new AbstractAction() {
            public void actionPerformed(ActionEvent e) {                
               if(Alchemy.canvas.activeSwatchIndex>0){ 
                   Alchemy.canvas.swatch.add(Alchemy.canvas.activeSwatchIndex-1,
                                             Alchemy.canvas.swatch.get(Alchemy.canvas.activeSwatchIndex));
                   Alchemy.canvas.swatch.remove(Alchemy.canvas.activeSwatchIndex+1);

                   Alchemy.canvas.activeSwatchIndex--;

                   setSwatchLRButtons();

                   swatchColorButton.refresh();               
               }
            }
        };
        
        moveColorLeftButton = new AlcButton(moveColorLeftAction);
        AlcWhy.when(moveColorLeftButton, "This colour is already first in the swatch");
        moveColorLeftButton.setup("", getS("removeFromSwatchDescription"), 
                                  AlcUtil.getUrlPath("swatchLeft.png"));
        
        swatchColorPanel.add(moveColorLeftButton, BorderLayout.WEST);
        
        
        
        //////////////////////////////////////////////////////////////
        // Move Active Color Right Button
        //////////////////////////////////////////////////////////////
                
        AbstractAction moveColorRightAction = new AbstractAction() {
            public void actionPerformed(ActionEvent e) {                
               if(Alchemy.canvas.activeSwatchIndex<Alchemy.canvas.swatch.size()-1){ 
                   Alchemy.canvas.swatch.add(Alchemy.canvas.activeSwatchIndex+2,
                                             Alchemy.canvas.swatch.get(Alchemy.canvas.activeSwatchIndex));
                   Alchemy.canvas.swatch.remove(Alchemy.canvas.activeSwatchIndex);

                   Alchemy.canvas.activeSwatchIndex++;

                   setSwatchLRButtons();

                   swatchColorButton.refresh();               
               }
            }
        };
        
        moveColorRightButton = new AlcButton(moveColorRightAction);
        AlcWhy.when(moveColorRightButton, "This colour is already last in the swatch");
        moveColorRightButton.setup("", getS("removeFromSwatchDescription"), 
                                  AlcUtil.getUrlPath("swatchRight.png"));
        
        swatchColorPanel.add(moveColorRightButton, BorderLayout.EAST);
        

        // Build Swatch if there are saved colors
        if (Alchemy.canvas.swatch.size()>0){   
            swatchColorButton.refresh();
        }
        
        setRemoveColorButton();
        setSwatchLRButtons();
        
        //////////////////////////////////////////////////////////////       
        // Add all the swatch stuff to the toolBar
        //////////////////////////////////////////////////////////////
        
        // Kinseam: the tools keep their own size and sit centred when the bar is taller
        JPanel toolsCentre = new JPanel(null) {

            @Override
            public Dimension getPreferredSize() {
                return swatchTools.getPreferredSize();
            }

            @Override
            public void doLayout() {
                Dimension d = swatchTools.getPreferredSize();
                swatchTools.setBounds(0, Math.max(0, (getHeight() - d.height) / 2), d.width, d.height);
            }
        };
        toolsCentre.setOpaque(false);
        toolsCentre.add(swatchTools);
        toolBar.add(toolsCentre, BorderLayout.WEST);
        
        swatchColorPanel.add(swatchColorButton, BorderLayout.CENTER);
        
        toolBar.add(swatchColorPanel, BorderLayout.CENTER);
        
        toolBarGroup.add(toolBar, BorderLayout.CENTER);
        
        return toolBarGroup;     
    }
    
    /** Load the tool bar */
    private AlcToolBarMain loadToolBar() {
        // Create the main toolbar
        AlcToolBarMain toolBarGroup = new AlcToolBarMain();

        JPanel toolBar = new JPanel();
        toolBar.setOpaque(false);
        toolBar.setLayout(new FlowLayout(FlowLayout.LEFT, 10, 8));
        
        //////////////////////////////////////////////////////////////
        // SWITCH TO SWATCH BAR BUTTON
        //////////////////////////////////////////////////////////////

        AlcButton reswatchButton = new AlcButton(toolBarFlipAction);
        reswatchButton.setup("", getS("flipToolbarDescription"), AlcUtil.getUrlPath("switch-tools.png"));
        reswatchButton.setBorder(BorderFactory.createEmptyBorder(0, 0, 5, 0));
        // Kinseam: no flip button - the colour palette is its own bar at the bottom (TAB shows it)

        //////////////////////////////////////////////////////////////
        // STYLE BUTTON
        //////////////////////////////////////////////////////////////
        String styleTitle = getS("styleTitle");
        final AlcToggleButton styleButton = new AlcToggleButton();
        this.styleButton = styleButton;
        AbstractAction styleAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                if (!styleButton.isEnabled()) {
                    return;   // Kinseam: the brush needs one style (the S key does nothing too)
                }
                Alchemy.canvas.toggleStyle();
                // Only toogle the button manually if it is triggered by a key
                if (!e.getSource().getClass().getName().endsWith("AlcToggleButton")) {
                    styleButton.setSelected(!styleButton.isSelected());
                }
            }
        };

        styleButton.setAction(styleAction);
        styleButton.setup(styleTitle, getS("styleDescription"), AlcUtil.getUrlPath("style.png"));

        // Shortcut - s
        Alchemy.shortcuts.setShortcut(styleButton, KeyEvent.VK_S, "styleTitle", styleAction);

        toolBar.add(styleButton);

        //////////////////////////////////////////////////////////////
        // UNDER OVER BUTTON
        //////////////////////////////////////////////////////////////
        String underOverTitle = getS("overTitle");
        final AlcToggleButton underOverButton = new AlcToggleButton();

        AbstractAction underOverAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {

                if (!e.getSource().getClass().getName().endsWith("AlcToggleButton")) {
                    // Only toogle the button manually if it is triggered by a key
                    underOverButton.setSelected(!underOverButton.isSelected());
                }

                if (underOverButton.isSelected()) {
                    underOverButton.setText(getS("underTitle"));
                } else {
                    underOverButton.setText(getS("overTitle"));
                }


                Alchemy.canvas.setDrawUnder(!Alchemy.canvas.getDrawUnder());
            }
        };
        underOverButton.setAction(underOverAction);
        underOverRef = underOverButton;
        underOverButton.setup(underOverTitle, getS("underOverDescription"), AlcUtil.getUrlPath("underOver.png"));

        // Hack here to make the sizes the same
        Dimension underOverButtonSize = underOverButton.getPreferredSize();
        underOverButton.setText(getS("underTitle"));
        Dimension underOverButtonNewSize = underOverButton.getPreferredSize();
        if (underOverButtonSize.width > underOverButtonNewSize.width) {
            underOverButton.setPreferredSize(underOverButtonSize);
        } else {
            underOverButton.setPreferredSize(underOverButtonNewSize);
        }
        underOverButton.setText(underOverTitle);

        // Shortcut - d
        Alchemy.shortcuts.setShortcut(styleButton, KeyEvent.VK_D, "underOverTitle", underOverAction);

        toolBar.add(underOverButton);


        //////////////////////////////////////////////////////////////
        // LINE WIDTH SPINNER
        //////////////////////////////////////////////////////////////
        final int lineWidthSpinnerMin = 1;
        final int lineWidthSpinnerMax = 75;

        final AlcSpinner lineWidthSpinner = new AlcSpinner(
                getS("lineWeightTitle"),
                lineWidthSpinnerMin,
                lineWidthSpinnerMax,
                (int) Alchemy.canvas.getLineWidth(),
                1);

        lineWidthSpinner.setToolTip(getS("lineWeightDescription"));

        lineWidthSpinnerRef = lineWidthSpinner;
        lineWidthSpinner.addChangeListener(
                new ChangeListener() {

                    public void stateChanged(ChangeEvent e) {
                        Alchemy.canvas.setLineWidth(lineWidthSpinner.getValue());
                    }
                });

        AbstractAction lineWidthDownAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                // Kinseam: a brush with its own Size (Brush Lab) gets bigger or smaller by 10%
                AlcSubSlider size = AlcPuck.sizeSlider();
                if (size != null) {
                    size.setValue(Math.max(size.getMin(), Math.min(size.getMax(), size.getValue() - 10)));
                    return;
                }
                lineWidthSpinner.setPreviousValue();
                Alchemy.canvas.setLineWidth(lineWidthSpinner.getValue());
            }
        };

        AbstractAction lineWidthUpAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                // Kinseam: a brush with its own Size (Brush Lab) gets bigger or smaller by 10%
                AlcSubSlider size = AlcPuck.sizeSlider();
                if (size != null) {
                    size.setValue(Math.max(size.getMin(), Math.min(size.getMax(), size.getValue() + 10)));
                    return;
                }
                lineWidthSpinner.setNextValue();
                Alchemy.canvas.setLineWidth(lineWidthSpinner.getValue());
            }
        };

        Alchemy.shortcuts.setShortcut(lineWidthSpinner, KeyEvent.VK_OPEN_BRACKET, "lineWeightDownTitle", lineWidthDownAction);
        Alchemy.shortcuts.setShortcut(lineWidthSpinner, KeyEvent.VK_CLOSE_BRACKET, "lineWeightUpTitle", lineWidthUpAction);

        toolBar.add(lineWidthSpinner);

        // Kinseam: Presets beside the stroke options - in the Brushes panel's STROKE row
        // while the panel is open, here in the toolbar when it is closed
        final AlcButton presetsButton = new AlcButton(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcPresets.showMenu((java.awt.Component) e.getSource());
            }
        });
        presetsButton.setup("Presets", "Save and recall brush settings; learn a MIDI pad for each preset",
                AlcUtil.getUrlPath("presets.png"));
        toolBar.add(presetsButton);
        mainTools = toolBar;
        commonControls = new JComponent[]{styleButton, underOverButton, lineWidthSpinner, presetsButton};

        //////////////////////////////////////////////////////////////
        // SEPARATOR
        //////////////////////////////////////////////////////////////
        commonSeparator = new AlcSeparator();
        toolBar.add(commonSeparator);

        //////////////////////////////////////////////////////////////
        // CREATE
        //////////////////////////////////////////////////////////////
        createButton = new AlcPopupButton(getS("createTitle"), getS("createDescription"), AlcUtil.getUrlPath("create.png"));
        AlcToolHighlight.watch(createButton, new AlcToolHighlight.Test() {

            public boolean get() {
                return createButton.isPopupVisible();
            }
        }, null);
        // Button group for the radio buttons
        ButtonGroup group = new ButtonGroup();
        // Start the keyboard shortcuts from here
        int zero = KeyEvent.VK_0;
        int createCount = 0;

        // Populate the Popup Menu
        for (int i = 0; i < Alchemy.plugins.creates.length; i++) {

            // The current module
            AlcModule currentModule = Alchemy.plugins.creates[i];

            // Check if this module should be loaded
            if (loadModule(currentModule)) {

                final AlcRadioButtonMenuItem createMenuItem = new AlcRadioButtonMenuItem();

                AbstractAction createMenuItemAction = new AbstractAction() {

                    public void actionPerformed(ActionEvent e) {
                        // Check that the module is not already selected
                        if (Alchemy.plugins.currentCreate != createMenuItem.getIndex()) {
                            // Remove the subtoolbar of the create module
                            removeSubToolBarSection(0);
                            Alchemy.plugins.setCurrentCreate(createMenuItem.getIndex());
                        }


                        // When triggered by a key toggle the check box
                        if (!e.getSource().getClass().getName().endsWith("AlcRadioButtonMenuItem")) {
                            createMenuItem.setSelected(!createMenuItem.isSelected());

                        } else {
                            Point loc = createMenuItem.getLocation();
                            //Rectangle butLoc = createButton.getBounds();
                            int heightFromWindow = loc.y + 50;
                            //System.out.println(loc + " " + heightFromWindow);
                            toggleToolBar(heightFromWindow, true);
                        }
                    }
                };

                createMenuItem.setAction(createMenuItemAction);
                createMenuItem.setup(currentModule);
                brushModules.add(currentModule);
                createMenuItems.add(createMenuItem);

                if (createCount == 0) {
                    createMenuItem.setSelected(true);
                }

                group.add(createMenuItem);
                createButton.addItem(createMenuItem);

                // The first 9 modules are mapped to keys 1 - 9
                if (createCount < 9) {
                    Alchemy.shortcuts.setShortcut(createMenuItem, zero + createCount + 1, currentModule.getName(), createMenuItemAction);

                // The 10th module is mapped to the 0 key
                } else if (createCount == 9) {
                    Alchemy.shortcuts.setShortcut(createMenuItem, zero, currentModule.getName(), createMenuItemAction);

                // The next 9 modules are mapped to keys 1 - 9 with the ALT key
                } else if (createCount > 9) {
                    Alchemy.shortcuts.setShortcut(createMenuItem, zero + (createCount - 9), currentModule.getName(), createMenuItemAction, KeyEvent.ALT_MASK);
                }
                createCount++;
            }
        }

        createGroup = group;
        refreshRecipeItems();
        AlcRecipes.addListener(new Runnable() {

            public void run() {
                SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        refreshRecipeItems();
                    }
                });
            }
        });

        toolBar.add(createButton);
        // Kinseam: the Create button opens the Brushes panel (right click for the old list); K too
        final Runnable toggleBrushes = new Runnable() {

            public void run() {
                createButton.hidePopup();
                brushPanel().toggle();
            }
        };
        createButton.setOpener(toggleBrushes);
        createButton.setToolTipText("Brushes - open or close the Brushes panel (K). Right click for the brush list.");
        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_K, "Brushes panel", new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                toggleBrushes.run();
            }
        });


        //////////////////////////////////////////////////////////////
        // AFFECT
        //////////////////////////////////////////////////////////////
        if (Alchemy.plugins.getNumberOfAffectModules() > 0) {
            affectButton = new AlcPopupButton(getS("affectTitle"), getS("affectDescription"), AlcUtil.getUrlPath("affect.png"));
            AlcToolHighlight.watch(affectButton, new AlcToolHighlight.Test() {

                public boolean get() {
                    return affectButton.isPopupVisible();
                }
            }, new AlcToolHighlight.Test() {

                public boolean get() {
                    return Alchemy.plugins.hasCurrentAffects();   // gold while an Affect is on
                }
            });

            int affectCount = 0;


            for (int i = 0; i < Alchemy.plugins.affects.length; i++) {
                // The current module
                AlcModule currentModule = Alchemy.plugins.affects[i];

                // To load or not
                boolean load = loadModule(currentModule);

                if (load) {
                    final AlcCheckBoxMenuItem affectMenuItem = new AlcCheckBoxMenuItem();

                    AbstractAction affectMenuItemAction = new AbstractAction() {

                        public void actionPerformed(ActionEvent e) {

                            if (!e.getSource().getClass().getName().endsWith("AlcCheckBoxMenuItem")) {
                                affectMenuItem.setSelected(!affectMenuItem.isSelected());
                            }

                            // SELECTED
                            if (affectMenuItem.isSelected()) {
                                Alchemy.plugins.addAffect(affectMenuItem.getIndex());

                            // DESELECTED
                            } else {
                                Alchemy.plugins.removeAffect(affectMenuItem.getIndex());
                                // Index is offset to allow for the create module to always be first
                                removeSubToolBarSection(affectMenuItem.getIndex() + 1);
                            }

                            // When triggered by a key toggle the check box
                            if (e.getSource().getClass().getName().endsWith("AlcCheckBoxMenuItem")) {
                                Point loc = affectMenuItem.getLocation();
                                int heightFromWindow = loc.y + 50;
                                toggleToolBar(heightFromWindow, true);
                            }
                        }
                    };

                    affectMenuItem.setAction(affectMenuItemAction);
                    affectMenuItems.add(affectMenuItem);
                    affectMenuItem.setup(currentModule);
                    affectButton.addItem(affectMenuItem);

                    // Range from 0 - 8 mapped to keys 1 - 9
                    if (affectCount < 9) {
                        Alchemy.shortcuts.setShortcut(affectMenuItem, zero + affectCount + 1, currentModule.getName(), affectMenuItemAction, KEY_MODIFIER);
                    // The 10th module is mapped to the 0 key
                    } else if (affectCount == 9) {
                        Alchemy.shortcuts.setShortcut(affectMenuItem, zero, currentModule.getName(), affectMenuItemAction, KEY_MODIFIER);
                    // The next 9 modules are mapped to keys 1 - 9 with the SHIFT key
                    } else if (affectCount > 9) {
                        Alchemy.shortcuts.setShortcut(affectMenuItem, zero + (affectCount - 9), currentModule.getName(), affectMenuItemAction, KeyEvent.SHIFT_MASK);
                    }
                    affectCount++;
                }
            }
            toolBar.add(affectButton);
        }

        //////////////////////////////////////////////////////////////
        // SEPARATOR
        //////////////////////////////////////////////////////////////
        toolBar.add(new AlcSeparator());

        //////////////////////////////////////////////////////////////
        // ZOOM BUTTON
        //////////////////////////////////////////////////////////////
        
        String zoomTitle = getS("zoomTitle");
        zoomButton = new AlcToggleButton();
          
        AbstractAction zoomAction = new AbstractAction() {
            public void actionPerformed(ActionEvent e) {
                // quick-key used
                if (!e.getSource().getClass().getName().endsWith("AlcToggleButton")) {               
                    if(Alchemy.canvas.zoomCanvas(true)){
                        zoomButton.setSelected(!zoomButton.isSelected());
                    }
                }else{
                    Alchemy.canvas.startZoomMousing();
                    if(zoomButton.isSelected()){
                        // Dont set button selected if zooming, wait till zoom location is selected
                        zoomButton.setSelected(false);
                    }
                }           
            }
        };
        
        zoomButton.setAction(zoomAction);
        zoomButton.setup(zoomTitle, getS("zoomDescription"), AlcUtil.getUrlPath("zoom.png"));

        toolBar.add(zoomButton);
        
        // Shortcuts - Modifier Delete/Backspace
        Alchemy.canvas.getActionMap().put(zoomTitle, zoomAction);    
        Alchemy.shortcuts.setShortcut(zoomButton, KeyEvent.VK_Z, getS("zoomTitle"), zoomAction);
        
        //////////////////////////////////////////////////////////////
        // UNDO BUTTON
        //////////////////////////////////////////////////////////////
        
        String undoTitle = getS("undoTitle");
          
        AbstractAction undoAction = new AbstractAction() {
            public void actionPerformed(ActionEvent e) { 
                // Kinseam: one undo list - strokes, swatches, colours, background, Clear, Flip
                AlcHistory.undo();
            }
        };
        undoButton = new AlcButton(undoAction);
        AlcWhy.when(undoButton, "Nothing to undo yet");
        undoButton.setup(undoTitle, getS("undoDescription"), AlcUtil.getUrlPath("undo.png"));
        // Shortcuts - Modifier Delete/Backspace
        Alchemy.shortcuts.setShortcut(undoButton, KeyEvent.VK_Z, "undoTitle", undoAction, KEY_MODIFIER);
        Alchemy.canvas.getActionMap().put(undoTitle, undoAction);
        // Kinseam: redo - Ctrl+Shift+Z or Ctrl+Y
        AbstractAction redoAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcHistory.redo();
            }
        };
        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_Z, "Redo", redoAction, KEY_MODIFIER | KeyEvent.SHIFT_MASK);
        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_Y, "Redo (Y)", redoAction, KEY_MODIFIER);
        
        if(Alchemy.canvas.getUndoDepth()>0){
            toolBar.add(undoButton);
        }
        undoButton.setEnabled(false);
        
        //////////////////////////////////////////////////////////////
        // CLEAR BUTTON
        //////////////////////////////////////////////////////////////
        String clearTitle = getS("clearTitle");
        final AlcButton[] clearRef = new AlcButton[1];
        AbstractAction clearAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                if (!AlcPuppets.get().clearOne()) {   // Kinseam puppets: one layer painted on alone is cleared alone
                    Alchemy.canvas.clear();
                }
                if (clearRef[0] != null) {
                    AlcToolHighlight.flash(clearRef[0]);
                }
            }
        };
        AlcButton clearButton = new AlcButton(clearAction);
        clearRef[0] = clearButton;
        clearButton.setup(clearTitle, getS("clearDescription"), AlcUtil.getUrlPath("clear.png"));
        // Kinseam: Clear on a MIDI pad (right-click > Learn MIDI)
        AlcMidiMap.get().register("Toolbar", clearButton);
        AlcToolHighlight.watch(clearButton, null, null);
        // Shortcuts - Modifier Delete/Backspace
        Alchemy.shortcuts.setShortcut(clearButton, KeyEvent.VK_BACK_SPACE, "clearTitle", clearAction, KEY_MODIFIER);
        Alchemy.canvas.getActionMap().put(clearTitle, clearAction);
        // Kinseam: Clear is added after Textures, at the end of the tools

        //////////////////////////////////////////////////////////////
        // SPOUT BUTTON (Kinseam)
        //////////////////////////////////////////////////////////////
        final AlcToggleButton spoutButton = new AlcToggleButton();
        AbstractAction spoutAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcSpout spout = AlcSpout.get();
                if (spoutButton.isSelected()) {
                    if (!spout.start()) {
                        spoutButton.setSelected(false);
                        AlcNote.problem(AlcSpout.outputName() + " did not start: " + spout.getStatus()
                                + ". The picture is not going out; Settings > Spout Options shows more");
                    }
                } else {
                    spout.stop();
                }
            }
        };
        spoutButton.setAction(spoutAction);
        spoutButton.setup(AlcSpout.outputName(), "Send the canvas live to Resolume and other " + AlcSpout.outputName() + " apps (right-click for options)",
                AlcUtil.getUrlPath("spout.png"));
        spoutButton.addMouseListener(new java.awt.event.MouseAdapter() {

            @Override
            public void mousePressed(java.awt.event.MouseEvent e) {
                if (javax.swing.SwingUtilities.isRightMouseButton(e)) {
                    openSpoutOptions();
                }
            }
        });
        AlcSpout.get().addListener(new Runnable() {

            public void run() {
                spoutButton.setSelected(AlcSpout.get().isOn());   // started or stopped elsewhere (the Player)
            }
        });
        toolBar.add(spoutButton);
        AlcToolHighlight.watch(spoutButton, new AlcToolHighlight.Test() {

            public boolean get() {
                return spoutPanel != null && spoutPanel.isUp();
            }
        }, new AlcToolHighlight.Test() {

            public boolean get() {
                return AlcSpout.get().isOn();
            }
        });

        //////////////////////////////////////////////////////////////
        // AUDIO BUTTON (Kinseam)
        //////////////////////////////////////////////////////////////
        AbstractAction audioAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                audioDock().toggle();
            }
        };
        // Kinseam: L shows or hides the brush list (the BRUSHES tab of the left dock)
        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_L, "Brush List", new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                audioDock().toggleTab(AlcAudioDock.BRUSHES);
            }
        });
        AlcButton audioButton = new AlcButton(audioAction);
        audioButton.setup("Audio", "The Audio panel: input, spectrum, bands, genre presets and this brush's music settings",
                AlcUtil.getUrlPath("audio.png"));
        toolBar.add(audioButton);
        AlcToolHighlight.watch(audioButton, new AlcToolHighlight.Test() {

            public boolean get() {
                return audioDock != null && audioDock.isOpen();
            }
        }, new AlcToolHighlight.Test() {

            public boolean get() {
                return AlcAudio.get().isRunning();
            }
        });

        //////////////////////////////////////////////////////////////
        // FREEZE BUTTON (Kinseam Live -> Bake)
        //////////////////////////////////////////////////////////////
        AbstractAction freezeAction = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcLive.get().freeze();
            }
        };
        final AlcButton freezeButton = new AlcButton(freezeAction);
        freezeButton.setup("Freeze", "Bake live strokes into permanent shapes - Enter key or a MIDI button (right-click to learn)",
                AlcUtil.getUrlPath("freeze.png"));
        freezeButton.addMouseListener(new java.awt.event.MouseAdapter() {

            @Override
            public void mousePressed(java.awt.event.MouseEvent e) {
                if (javax.swing.SwingUtilities.isRightMouseButton(e)) {
                    AlcFreezeLearn.show(freezeButton);
                }
            }
        });
        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_ENTER, "Freeze", freezeAction);
        toolBar.add(freezeButton);
        // gold for a moment whenever Freeze happens (button, Enter, MIDI)
        final long[] freezeSeen = {AlcLive.get().getFreezeCount(), 0};
        AlcToolHighlight.watch(freezeButton, null, new AlcToolHighlight.Test() {

            public boolean get() {
                int c = AlcLive.get().getFreezeCount();
                if (c != freezeSeen[0]) {
                    freezeSeen[0] = c;
                    freezeSeen[1] = AlcTime.ms();
                }
                return AlcTime.ms() - freezeSeen[1] < 450;
            }
        });

        //////////////////////////////////////////////////////////////
        // LAYERS BUTTON (Kinseam): stroke limit
        //////////////////////////////////////////////////////////////
        AlcButton layersButton = new AlcButton(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                openLayers();
            }
        });
        layersButton.setup("Performance", "Visual Performance: frame rate, graphics card, processor cores and the stroke limit",
                AlcUtil.getUrlPath("performance.png"));
        toolBar.add(layersButton);
        // Kinseam: the Brush Lab window, on the brush in use
        final AlcButton labButton = new AlcButton(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcBrushLabWindow.openFor(Alchemy.plugins.creates[Alchemy.plugins.currentCreate]);
            }
        });
        labButton.setup("Brush Lab", "Brush Lab: edit the brush in use (settings, music wires, presets) or make a brush of your own",
                AlcUtil.getUrlPath("lab.png"));
        toolBar.add(labButton);
        // Kinseam: the Puppet Layers window
        final AlcButton puppetsButton = new AlcButton(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcPuppetWindow.open();
            }
        });
        puppetsButton.setup("Puppet Layers", "Puppet Layers: SVG parts to draw on that hang together and dance to the music",
                AlcUtil.getUrlPath("puppets.png"));
        toolBar.add(puppetsButton);
        AlcToolHighlight.watch(labButton, new AlcToolHighlight.Test() {

            public boolean get() {
                return AlcBrushLabWindow.isOpen();
            }
        }, null);
        AlcToolHighlight.watch(puppetsButton, new AlcToolHighlight.Test() {

            public boolean get() {
                return AlcPuppetWindow.isOpen();
            }
        }, null);
        // Kinseam: GPU effects
        final AlcButton effectsButton = new AlcButton(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcGpuFx.togglePanel(Alchemy.window);
            }
        });
        effectsButton.setup("Effects", "Effects on the graphics card: feedback trails, glow and blur, pumped by the music",
                AlcUtil.getUrlPath("effects.png"));
        toolBar.add(effectsButton);
        // Kinseam: shape mode - Freehand, Click Polygon, Straighten, Curve, Circle, Ellipse, Arc (G cycles)
        final AlcPopupButton shapeButton = new AlcPopupButton("Shape", "How strokes are drawn: Freehand, Click Polygon (click the corners), Straighten (straight edges), Curve, Circle, Ellipse or Arc - G cycles", AlcUtil.getUrlPath("geometry.png"));
        final AlcRadioButtonMenuItem[] shapeItems = new AlcRadioButtonMenuItem[AlcGeometry.NAMES.length];
        ButtonGroup shapeGroup = new ButtonGroup();
        String[] shapeTips = {"Draw as you move (as always)",
            "Click each corner. Click the first corner to close, double-click or Enter to finish open, Backspace takes back a corner, Esc cancels",
            "Draw roughly - the edges become straight when you lift the pen (hold Shift as you lift: edges snap to 15 degree steps)",
            "Click to place points; press and drag to bend the curve through a point. Click the first point to close, double-click, right-click or Enter to finish open, Backspace takes back a point, Esc cancels",
            "Press at the centre and drag out the radius",
            "Drag a box from corner to corner (hold Shift for a circle)",
            "Drag from one end to the other, then move the pen to bend it and click. Esc cancels"};
        for (int i = 0; i < AlcGeometry.NAMES.length; i++) {
            final int m = i;
            AlcRadioButtonMenuItem item = new AlcRadioButtonMenuItem(i, AlcGeometry.NAMES[i]);
            item.setAction(new AbstractAction(AlcGeometry.NAMES[i]) {

                public void actionPerformed(ActionEvent e) {
                    AlcGeometry.setMode(m);
                }
            });
            item.setToolTipText(shapeTips[i]);
            item.setSelected(AlcGeometry.getMode() == i);
            shapeGroup.add(item);
            shapeButton.addItem(item);
            shapeItems[i] = item;
        }
        AlcGeometry.onChange(new Runnable() {

            public void run() {
                shapeItems[AlcGeometry.getMode()].setSelected(true);
            }
        });
        toolBar.add(shapeButton);
        AlcToolHighlight.watch(shapeButton, new AlcToolHighlight.Test() {

            public boolean get() {
                return false;
            }
        }, new AlcToolHighlight.Test() {

            public boolean get() {
                return AlcGeometry.getMode() != AlcGeometry.FREEHAND;
            }
        });
        Alchemy.shortcuts.setShortcut(null, KeyEvent.VK_G, "Shape mode (cycle)", new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcGeometry.cycle();
            }
        });
        AlcToolHighlight.watch(effectsButton, new AlcToolHighlight.Test() {

            public boolean get() {
                return AlcGpuFx.isPanelVisible();
            }
        }, new AlcToolHighlight.Test() {

            public boolean get() {
                return AlcGpuFx.active() && AlcGpu.isActive();
            }
        });
        AlcToolHighlight.watch(layersButton, new AlcToolHighlight.Test() {

            public boolean get() {
                return layersPanel != null && layersPanel.isUp();
            }
        }, new AlcToolHighlight.Test() {

            public boolean get() {
                return AlcLayerLimit.get().isEnabled();
            }
        });

        //////////////////////////////////////////////////////////////
        // PRESETS, AUTO-DRAW, MOTION (Kinseam)
        //////////////////////////////////////////////////////////////
        // Kinseam: Presets sits with the stroke options (see commonControls)

        final AlcToggleButton autoButton = new AlcToggleButton();
        autoButton.setAction(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcAutoDraw.get().setEnabled(autoButton.isSelected());
            }
        });
        autoButton.setup("Auto", "Redraw your last stroke on the beat, a little different each time (right-click for options)",
                AlcUtil.getUrlPath("auto.png"));
        autoButton.addMouseListener(new java.awt.event.MouseAdapter() {

            @Override
            public void mousePressed(java.awt.event.MouseEvent e) {
                if (javax.swing.SwingUtilities.isRightMouseButton(e)) {
                    if (autoWindow == null) {
                        autoWindow = AlcSettingsWindow.auto();
                    }
                    autoWindow.open();
                }
            }
        });
        AlcAutoDraw.get().setOnChange(new Runnable() {

            public void run() {
                autoButton.setSelected(AlcAutoDraw.get().isEnabled());
            }
        });
        toolBar.add(autoButton);
        AlcToolHighlight.watch(autoButton, new AlcToolHighlight.Test() {

            public boolean get() {
                return autoWindow != null && autoWindow.isVisible();
            }
        }, new AlcToolHighlight.Test() {

            public boolean get() {
                return AlcAutoDraw.get().isEnabled();
            }
        });

        final AlcToggleButton motionButton = new AlcToggleButton();
        motionButton.setAction(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcMotion.get().setEnabled(motionButton.isSelected());
            }
        });
        motionButton.setup("Motion", "Slowly turn, zoom and drift everything drawn - a feedback tunnel (right-click for options)",
                AlcUtil.getUrlPath("motion.png"));
        motionButton.addMouseListener(new java.awt.event.MouseAdapter() {

            @Override
            public void mousePressed(java.awt.event.MouseEvent e) {
                if (javax.swing.SwingUtilities.isRightMouseButton(e)) {
                    if (motionWindow == null) {
                        motionWindow = AlcSettingsWindow.motion();
                    }
                    motionWindow.open();
                }
            }
        });
        AlcMotion.get().setOnChange(new Runnable() {

            public void run() {
                motionButton.setSelected(AlcMotion.get().isEnabled());
                // settings changed from a scene or MCP: build the options window afresh next time
                if (motionWindow != null && !motionWindow.isVisible()) {
                    motionWindow.dispose();
                    motionWindow = null;
                }
            }
        });
        toolBar.add(motionButton);
        AlcToolHighlight.watch(motionButton, new AlcToolHighlight.Test() {

            public boolean get() {
                return motionWindow != null && motionWindow.isVisible();
            }
        }, new AlcToolHighlight.Test() {

            public boolean get() {
                return AlcMotion.get().isEnabled();
            }
        });

        // Kinseam Songs: record a performance, play it back in time with the song
        songsButton = new AlcToggleButton();
        songsButton.setAction(new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                AlcSongsPanel.get().toggle();
                songsButton.setSelected(songsBusy);
            }
        });
        songsButton.setup("Songs", "Record what you draw and play it back in time with a song - your set list",
                AlcUtil.getUrlPath("songs.png"));
        toolBar.add(songsButton);
        AlcToolHighlight.watch(songsButton, new AlcToolHighlight.Test() {

            public boolean get() {
                return AlcSongsPanel.peek() != null && AlcSongsPanel.peek().isUp();
            }
        }, new AlcToolHighlight.Test() {

            public boolean get() {
                AlcSongs s = AlcSongs.get();
                return s.isRecording() || s.isPlaying() || s.isArmed();
            }
        });
        javax.swing.SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                AlcSongsPanel.get();   // ready for MIDI pads before it is opened
                AlcPlayer.get();       // the Player's pads too
                AlcMotionControls.install();   // and Motion's sliders and style pads
                AlcClips.installControls();    // and the clips' Size and Speed
            }
        });

        // Kinseam: the Shape Files and Textures folder buttons are gone - shapes are added from
        // the stamp brush (Add Shapes...) and textures from View > Textures > Add Textures...
        // Kinseam: Clear sits at the end of the tools
        toolBar.add(new AlcSeparator());
        toolBar.add(clearButton);

        //////////////////////////////////////////////////////////////
        // DETACH BUTTON
        //////////////////////////////////////////////////////////////

        JPanel topAlign = new JPanel();
        topAlign.setOpaque(false);
        topAlign.setLayout(new BoxLayout(topAlign, BoxLayout.PAGE_AXIS));

        detachButton = new JButton(AlcUtil.getImageIcon("palette-detach.png"));
        detachButton.setRolloverIcon(AlcUtil.getImageIcon("palette-detach-over.png"));
        detachButton.setToolTipText(
                "Detach the toolbar to a seperate palette");

        // Compensate for the windows border
        if (Alchemy.OS == OS_MAC) {
            detachButton.setMargin(new Insets(2, 0, 0, 2));
        } else {
            detachButton.setMargin(new Insets(2, 0, 0, 7));
        }

        detachButton.setBorderPainted(false);
        detachButton.setContentAreaFilled(false);
        detachButton.setFocusPainted(false);

        detachButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                Alchemy.window.setPalette(true);
            }
        });

        topAlign.add(detachButton);

        // Right edge: Clear, then the detach button
        JPanel rightSide = new JPanel();
        rightSide.setOpaque(false);
        rightSide.setLayout(new FlowLayout(FlowLayout.RIGHT, 10, 8));
        JPanel rightGroup = new JPanel(new BorderLayout());
        rightGroup.setOpaque(false);
        rightGroup.add(rightSide, BorderLayout.CENTER);
        rightGroup.add(topAlign, BorderLayout.LINE_END);

        toolBarGroup.add(toolBar, BorderLayout.LINE_START);
        toolBarGroup.add(rightGroup, BorderLayout.LINE_END);
        return toolBarGroup;
    }

//////////////////////////////////////////////////////////////
// TOOLBAR
//////////////////////////////////////////////////////////////

    @Override
    void resizeToolBar() {
        Dimension toolBarWindowSize = new Dimension(this.windowSize.width, totalHeight);
        resizeToolBar(toolBarWindowSize);
    }

    @Override
    void resizeToolBar( Dimension windowSize) {
        this.setBounds(0, 0, windowSize.width, totalHeight);
        this.windowSize = windowSize;
        if (colorBarVisible) {
            layoutColorBar();
        }
        this.revalidate();
        this.repaint();
        checkSubSections();
        
//        if(!Alchemy.canvas.swatch.isEmpty()){
//            swatchColorButton.refresh();
//        }

    }
    
    /** Refresh the toolbar */
    private void refreshToolBar() {
        // Recalculate the total height of the tool bar
        calculateTotalHeight();
        // Then resize it
        resizeToolBar();
    }

    /** Function to control the display of the Ui toolbar
     * 
     * @param y     The height of the mouse to check against
     */
    @Override
    void toggleToolBar( int y) {
        toggleToolBar(y, false);
    }

    /** Function to control the display of the Ui toolbar 
     * 
     * @param y             The height of the mouse to check against
     * @param startTimer    To force start the timer
     */
    @Override
    void toggleToolBar( int y, boolean startTimer) {
        if (isPinned()) {
            // kept open: the pen at the top edge only brings it back after Space hid it
            if (y < 10 && !toolBarVisible) {
                setToolBarVisible(true);
            }
            return;
        }
        if (y < 10) {
            // Show the toolbar
            setToolBarVisible(true);
            insideToolBar = true;
            // Kill mouse zooming when toggling the toolbar
            Alchemy.canvas.stopZoomMousing();

        } else if (y > getTotalHeight() + 5) {
            // If rolling out of a popup menu set the toolbar to dissapear with a timer
            if (isPopupMenusVisible() || toolBarTimer != null || startTimer) {
                // Set the timer
                setTimer();

            } else {
                // If the toolbar has not been turned on with a shortcut key    
                if (!toolBarKeyedOn) {
                    setToolBarVisible(false);
                }

            }
            insideToolBar = false;

        // Inside the middle of the toolbar
        } else {
            insideToolBar = true;
            toolBarKeyedOn = false;
        }

    }

    /** Set the visibility of the UI Toolbar */
    @Override
    void setToolBarVisible( boolean visible) {
        if (visible != toolBarVisible) {
            this.setVisible(visible);
            toolBarVisible = visible;
            updateCanvasEvents();
            if (!visible) {
                // Be sure to set the cursor back to the cross hair
                Alchemy.canvas.restoreCursor();
                //Alchemy.canvas.setCursor(CURSOR_CROSS);
                this.setCursor(CURSOR_ARROW);
                colorButton.hidePopup();
                createButton.hidePopup();
                swatchMenuButton.hidePopup();
                if (affectButton != null) {
                    affectButton.hidePopup();
                }
            }
        }
    }

    /** Return the visibility of the UI Toolbar */
    @Override
    boolean isToolBarVisible() {
        return toolBarVisible;
    }

    /** Return the height of the UI Toolbar */
    int getToolBarHeight() {
        return toolBarHeight;
    }

    /** Calculate the total height of the toolbar and its subtoolbars */
    @Override
    void calculateTotalHeight() {
        // Start with the main toolbar height
        int newTotalHeight = mainToolBar.getHeight();
        if (subToolBar.isVisible()) {
            newTotalHeight += subToolBar.getHeight();
        }

        if (Alchemy.OS != OS_MAC) {
            // Add the height of the menubar if this is not a mac
            newTotalHeight += Alchemy.menuBar.getHeight();
        }

        this.totalHeight = newTotalHeight;
    }

    /** Return the total height of the toolbar and its subtoolbars */
    @Override
    int getTotalHeight() {
        return totalHeight;
    }

//////////////////////////////////////////////////////////////
// SUBTOOLBAR
//////////////////////////////////////////////////////////////
    private AlcToolBarSub loadSubToolBar() {
        // Initialise the references to the sub toolbar sections
        affectSubToolBarSections = new AlcToolBarSubSection[Alchemy.plugins.getNumberOfAffectModules()];
        // Set to a negative value to indicate no initially loaded sections
        createSubToolBarSection =
                null;

        // Add the SubToolBar
        AlcToolBarSub toolBar = new AlcToolBarSub();

        return toolBar;
    }

    /** 
     * Add a Create Module sub-toolbar
     * @param subSection     The subtoolbar section to be added
     */
    @Override
    public void addSubToolBarSection(AlcToolBarSubSection subSection) {

        //subSection.revalidate();
        subSection.setContentVisible(false);

        // Kinseam: count a section once - setting up a brush that is not the one in use
        // (bringing back a saved canvas) replaces the section without removing it first
        if (subSection.getModuleType() == MODULE_CREATE) {
            if (createSubToolBarSection == null) {
                currentSubToolBarSections++;
            }
            createSubToolBarSection = subSection;

        // AFFECT
        } else {
            if (affectSubToolBarSections[subSection.getIndex()] == null) {
                currentSubToolBarSections++;
            }
            affectSubToolBarSections[subSection.getIndex()] = subSection;
        }

        toggleSubSection(subSection);

        // Refresh the sub toolbar with the new contents
        refreshSubToolBar();
    }

    /** Remove a subtoolbar section at the specified index */
    @Override
    void removeSubToolBarSection(int index) {
        // If the index is 0 then it is a create section
        if (index == 0) {
            // If not null then remove it and increment the count down
            if (createSubToolBarSection != null) {
                createSubToolBarSection = null;
                currentSubToolBarSections--;

            }

        // Otherwise it is an affect and we take away 1 for the offset
        } else {
            int offsetIndex = index - 1;
            // If not null then remove it and increment the count down
            if (affectSubToolBarSections[offsetIndex] != null) {
                affectSubToolBarSections[offsetIndex] = null;
                currentSubToolBarSections--;

            }
        }
        // Refresh the sub toolbar
        refreshSubToolBar();
    }

    private void refreshSubToolBar() {
        // Remove everything...
        subToolBar.removeAll();

        // If there is a create section add that first - or, with the Brushes panel open,
        // show its controls in the panel's Properties box instead
        int shown = 0;
        if (brushPanelOpen()) {
            brushPanel.showSection(createSubToolBarSection);
        } else if (createSubToolBarSection != null) {
            createSubToolBarSection.restoreControls();
            subToolBar.add(createSubToolBarSection.panel);
            shown++;
        }
        // Add the affect sections
        for (int i = 0; i < affectSubToolBarSections.length; i++) {

            if (affectSubToolBarSections[i] != null) {

                // If there is odd number of components then add a separator
                if ((subToolBar.getComponentCount() % 2) != 0) {
                    subToolBar.add(new AlcSubSeparator());
                }
                // Then add the section
                subToolBar.add(affectSubToolBarSections[i].panel);
                shown++;
            }
        }

        if (shown > 0) {
            subToolBar.setVisible(true);
        } else {
            if (!Alchemy.preferences.paletteAttached) {
                subToolBar.setVisible(false);
            }
        }
        subToolBar.revalidate();
        subToolBar.repaint();
        refreshToolBar();
    }

    /** Check if the sub sections are overflowing and trim them as required*/
    private void checkSubSections() {
        if (isSubSectionOverflow()) {
            trimSubSection();
        }
    }

    /** Test if the sub sections are overflowing */
    private boolean isSubSectionOverflow() {
        int layoutWidth = subToolBar.getContentWidth();
        //System.out.println("SubToolbar layout width:" + layoutWidth + "/" + windowSize.width);
        if (layoutWidth > windowSize.width) {
            //System.out.println("Bigger");
            return true;
        } else {
            //System.out.println("Smaller");
            return false;
        }
    }

    /** Toggle the visibility of a subsection */
    @Override
    void toggleSubSection( AlcToolBarSubSection subSection) {

        // Hide the section
        if (subSection.isContentVisible()) {
            subSection.setContentVisible(false);
        //System.out.println("Hide - Content Visible");

        // Show the section?
        } else {

            //System.out.println(subToolBar.getContentWidth() + subSection.getContentWidth() + " vs " +  windowSize.width);

            // YES IT WILL FIT so make it visible
            if (subToolBar.getContentWidth() + subSection.getContentWidth() < windowSize.width) {
                subSection.setContentVisible(true);

            //System.out.println("Show - No Overflow");

            // NO IT WON"T FIT so hide some other sections
            } else {
                if (currentSubToolBarSections > 1) {
                    // Loop backwards and try and collapse the affect modules first
                    for (int i = affectSubToolBarSections.length - 1; i >= 0; i--) {
                        // If the section exists and is visible, hide it
                        if (affectSubToolBarSections[i] != null) {
                            if (affectSubToolBarSections[i].isContentVisible()) {
                                affectSubToolBarSections[i].setContentVisible(false);
                                //System.out.println("Hide " + Alchemy.plugins.affects[i].getName());
                                // Check if everything will fit in
                                if (subToolBar.getContentWidth() + subSection.getContentWidth() < windowSize.width) {
                                    //System.out.println("Show " + Alchemy.plugins.affects[subSection.getIndex()].getName() + " - Others hidden so its ok");
                                    subSection.setContentVisible(true);
                                    return;
                                }
                            }
                        }
                    }
                    if (createSubToolBarSection.isContentVisible()) {
                        createSubToolBarSection.setContentVisible(false);
                        if (subToolBar.getContentWidth() + subSection.getContentWidth() < windowSize.width) {
                            subSection.setContentVisible(true);
                            return;
                        }
                    }
                }
            }
        }
    }

    /** Loop over the sub sections and hide their content until it all fits in */
    private void trimSubSection() {
        if (currentSubToolBarSections > 1) {
            // Loop backwards and try and collapse the affect modules first
            for (int i = affectSubToolBarSections.length - 1; i >= 0; i--) {
                // If the section exists and is visible, hide it
                if (affectSubToolBarSections[i] != null) {
                    if (affectSubToolBarSections[i].isContentVisible()) {
                        affectSubToolBarSections[i].setContentVisible(false);
                        if (!isSubSectionOverflow()) {
                            return;
                        }
                    }
                }
            }
            if (createSubToolBarSection.isContentVisible()) {
                createSubToolBarSection.setContentVisible(false);
            }
        }
    }

//////////////////////////////////////////////////////////////
// POPUP MENUS
//////////////////////////////////////////////////////////////
    /** Check if any of the popup menus are visible */
    boolean isPopupMenusVisible() {

        if (colorButton.isPopupVisible()) {
            return true;
        }

        if (createButton.isPopupVisible()) {
           return true;
        }
        if (affectButton != null) {
            if (affectButton.isPopupVisible()) {
                return true;
            }

        }
        return false;
    }

    /** Sets and manages a timer used to delay hiding of the toolbar */
    private void setTimer() {
        if (toolBarTimer == null) {
            toolBarTimer = new javax.swing.Timer(1000, new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    if (!insideToolBar && !isPinned()) {
                        if (isPopupMenusVisible()) {
                            if (!colorButton.isInside() && !createButton.isInside() && !affectButton.isInside()) {
                                //System.out.println("Timer setting visibility");
                                setToolBarVisible(false);
                                insideToolBar = false;
                            }

                        } else {
                            setToolBarVisible(false);
                            insideToolBar =
                                    false;
                        }

                    }
                    toolBarTimer.stop();
                    toolBarTimer =
                            null;
                }
            });
            toolBarTimer.start();
        }

    }
    //////////////////////////////////////////////////////////////
    // PALETTE
    //////////////////////////////////////////////////////////////
    /** Called when detaching the toolbar into the palette */
    @Override
    void detachToolBar() {
        if (!subToolBar.isVisible()) {
            subToolBar.setVisible(true);
        }

        this.setToolBarVisible(false);
        this.remove(toolBars);
        this.remove(Alchemy.menuBar);
    }

    /** Called when attaching the toolbar from the palette */
    @Override
    void attachToolBar() {
        if (Alchemy.OS != OS_MAC) {
            Alchemy.window.setJMenuBar(null);
            this.add("North", Alchemy.menuBar);
        }

        if (currentSubToolBarSections < 1) {
            subToolBar.setVisible(false);
        }

        this.add("South", toolBars);
        this.calculateTotalHeight();
        this.detachButton.setVisible(true);
        this.revalidate();
        refreshToolBar();
        this.setToolBarVisible(true);
        // Request focus here to enable key mapping on windows
        this.requestFocus();
    }

    /** Toggle the visibility of the detach button */
    @Override
    void toggleDetachButton( boolean visible) {
        detachButton.setVisible(visible);
    }

    /** Add the toolbar content to the palette */
    @Override
    void addPaletteContent() {
        Alchemy.palette.addContent(toolBars);
    }
    //////////////////////////////////////////////////////////////
    // UTLITY
    //////////////////////////////////////////////////////////////
    /** Refreshes the colors of the CURRENT COLOR button */
    @Override
    void refreshColorButton() {
        colorButton.refresh();
    }

    /** Kinseam: the colour picker, opened from the Color Puck */
    void showColorPickerBeside(java.awt.Component c) {
        colorButton.showPickerBeside(c);
    }

    /** Kinseam: the Brushes panel, opened from the Brush Puck */
    void toggleBrushPanel() {
        brushPanel().toggle();
    }

    @Override
    void refreshTransparencySlider() {
        transparencySlider.setValue(Alchemy.canvas.getAlpha());
    }
    
    /** updates the swatch move color l/r buttons */
    @Override
    void setSwatchLRButtons(){
        if(Alchemy.canvas.activeSwatchIndex<=0){
            moveColorLeftButton.setEnabled(false);
        }else{
            moveColorLeftButton.setEnabled(true);
        }
        if(Alchemy.canvas.activeSwatchIndex==Alchemy.canvas.swatch.size()-1){
            moveColorRightButton.setEnabled(false);
        }else{
            moveColorRightButton.setEnabled(true);
        }
    }
    
    void setRemoveColorButton(){
        if(Alchemy.canvas.swatch.isEmpty()){
            removeFromSwatchButton.setEnabled(false);
        }else{
            removeFromSwatchButton.setEnabled(true);

        }
    }
    @Override
    void disableUndo() {
        if (undoButton.isEnabled()){
        undoButton.setEnabled(false);
        }
    }
    @Override
    void enableUndo() { 
        if (!undoButton.isEnabled()){
        undoButton.setEnabled(true);
        }
    }
    @Override
    void setZoomButtonSelected(){
        zoomButton.setSelected(true);
    }
    
    
    /** Helps build swatch quick keys for numberpad color switching */
    AbstractAction buildSwatchQuickKey(final int i){
        AbstractAction sKA = new AbstractAction() {
            public void actionPerformed(ActionEvent e) {               
                if(Alchemy.canvas.swatch.size()>i){
                    Alchemy.canvas.activeSwatchIndex=i;
                    updateSwatchColorChange();
                }
            }
        };
        return sKA;
    }
    private void updateSwatchColorChange(){
        Alchemy.canvas.setColor(Alchemy.canvas.swatch.get(Alchemy.canvas.activeSwatchIndex));
        if(!Alchemy.canvas.isAlphaLocked()){
           Alchemy.canvas.setAlpha(Alchemy.canvas.swatch.get(Alchemy.canvas.activeSwatchIndex).getAlpha());
        }
        setSwatchLRButtons(); 
        swatchColorButton.refresh();
        colorButton.refresh();
    }
    
    @Override
    public void refreshRClickPicker(){
        rClickPicker.refreshRClick();
    }
    @Override
    /** TAB: Kinseam shows or hides the colour bar at the bottom of the window */
    public void flipToolBar(){
        if (colorBarVisible) {
            setColorBarVisible(false);
        } else {
            setColorBarVisible(true);
            // keyed on: it stays until TAB again or a click on the canvas
            colorBarKeyedOn = true;
        }
    }

    private javax.swing.JComboBox<String> blendBox;
    private boolean refreshingBlend;

    private String blendTip(int b) {
        return "<html>" + getS("blendDescription") + "<br><b>" + AlcBlend.NAMES[b] + "</b>: " + AlcBlend.TIPS[b] + "</html>";
    }

    /** Kinseam: show the canvas's blend mode */
    @Override
    void refreshBlend() {
        if (blendBox == null) {
            return;
        }
        refreshingBlend = true;
        try {
            blendBox.setSelectedIndex(Alchemy.canvas.getBlend());
            blendBox.setToolTipText(blendTip(Alchemy.canvas.getBlend()));
        } finally {
            refreshingBlend = false;
        }
    }
}
