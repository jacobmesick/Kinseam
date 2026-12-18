/*
 * This file is part of the Alchemy project - http://al.chemy.org
 * 
 * Copyright (c) 2007-2010 Karl D.D. Willis
 * 
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 * 
 * Alchemy is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 * 
 * You should have received a copy of the GNU General Public License
 * along with Alchemy.  If not, see <http://www.gnu.org/licenses/>.
 */

package org.alchemy.core;

import java.awt.Dimension;
import javax.swing.JPanel;

/**
 *
 * Abstract class to allow multiple toolbar implementations <br>
 * Eg, the regular toolbar as well as a simplified kids one
 * 
 */
public abstract class AlcAbstractToolBar extends JPanel implements AlcConstants {

    /** Keep track of the windowSize */
    Dimension windowSize;
    /** Width of the toolbar */
    int toolBarWidth;
    
    boolean isToolBarVisible() {
        return this.isVisible();
    }

    int getTotalHeight() {
        return this.getHeight();
    }

    void toggleToolBar(int y) {
    }

    void toggleToolBar(int y, boolean startTimer) {
    }

    void setToolBarVisible(boolean visible) {
    }

    void removeSubToolBarSection(int index) {
    }

    /** Kinseam: choose a Create module (brush) */
    /** Kinseam Songs: switch an affect on or off, as if from the Affect menu */
    void setAffect(int index, boolean on) {
    }

    /** Kinseam Songs: show the canvas line weight and style in the toolbar */
    void refreshStroke() {
    }

    void selectCreate(int index) {
    }

    /** Kinseam: the Brushes panel opened or closed */
    void brushPanelChanged() {
    }

    /** Kinseam: open the Brushes panel if it was open last time */
    void openBrushPanelAtStartup() {
    }

    /** Kinseam: the colour bar along the bottom of the window, or null */
    javax.swing.JComponent getColorBar() {
        return null;
    }

    /** Kinseam: show or hide the colour bar as the pen nears the bottom edge */
    void toggleColorBar(int y) {
    }

    /** Kinseam: a press on the canvas - hide the colour bar if it was above it */
    void canvasPressed(int y) {
    }

    /** Kinseam: are the top toolbar and the colour bar kept open? */
    boolean isPinned() {
        return false;
    }

    /** Kinseam: keep the toolbars open (true) or let them hide when the pen moves away */
    void setPinned(boolean pinned) {
    }

    /** Kinseam: the brush changed - the Create button shows its icon */
    void createChanged() {
    }

    /** Kinseam: is the colour bar showing? */
    boolean isColorBarVisible() {
        return false;
    }

    /** Kinseam: the colour picker beside the Color Puck */
    void showColorPickerBeside(java.awt.Component c) {
    }

    /** Kinseam: show or hide the Brushes panel */
    void toggleBrushPanel() {
    }

    void refreshColorButton() {
    }

    /** Kinseam: show the canvas's blend mode */
    void refreshBlend() {
    }

    void refreshTransparencySlider() {
    }

    void resizeToolBar() {
    }

    void resizeToolBar(Dimension windowSize) {
    }
    
    void toggleSubSection(AlcToolBarSubSection subSection){
    }

    void calculateTotalHeight() {
    }

    void detachToolBar() {
    }

    void attachToolBar() {
    }

    void toggleDetachButton(boolean visible) {
    }

    void addPaletteContent() {
    }
    
    void setSwatchLRButtons() {   
    }
    void disableUndo() {   
    }
    void enableUndo() {   
    }
    void setZoomButtonSelected(){
    }
    void refreshRClickPicker(){
    }
    void flipToolBar(){
    }
    void refreshSwatch(){
        
    }

    public void addSubToolBarSection(AlcToolBarSubSection subSection) {
    }

    /** Get a string from the resource bundle */
    String getS(String stringName) {
        return Alchemy.bundle.getString(stringName);
    }

    /** Check if the module should be loaded or not */
    boolean loadModule(AlcModule module) {
        String moduleName = module.getName();
        String moduleNodeName = Alchemy.preferences.modulePrefix + moduleName;
        return AlcPreferences.prefs.getBoolean(moduleNodeName, true);
    }
}
