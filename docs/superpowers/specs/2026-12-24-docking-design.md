# Docking: panels as tabs in the side bays, named layouts, Tab keeps the status

## Why

Kinseam opens many tool windows during a show (Scenes, Palette, Clips...). Loose windows get lost
behind the canvas, cover the projection preview and have to be dragged back after every restart.
Recommendations 17-18 of the UI review: let them sit as tabs in the side bays that already hold the
Brushes list and the Brushes panel, give one-click arrangements for the three kinds of work, and
keep the status readout visible when everything else is hidden.

## Decided (with Jacob, 2026-12-24)

- **Dockable:** all nine single-instance tool panels: Scenes, Echo Brushes, Colour Palette,
  Gesture Clips, Songs, Player, Spout, Visual Performance, Effects. Each can be a tab in the left
  or right bay, or its own window. Brush Lab stays a window (too big for a bay).
- **Layouts** (View > Layouts): Perform, Build Brushes, Set Up. Defaults:
  - Perform: Brushes list left; Scenes tab right; nothing floating.
  - Build Brushes: Brushes list left; Brushes panel right; Brush Lab open.
  - Set Up: Audio left; Spout + Visual Performance + Effects as tabs right.
  - "Save Current as" overwrites a layout; "Reset Layouts" restores the defaults.
- **Tab** still hides toolbars, menu bar and panels, but a slim status strip (BPM, FPS, strokes,
  LOCKED) stays at the top right.

## Approaches considered

1. **Tabs inside the bay, panels keep their JDialog** (chosen). A bay holds several bodies and
   shows a tab strip once it has two. A panel's content pane moves into the bay as today's
   `AlcSideBay.Host` already does for the two side panels; the dialog keeps all its state, so the
   panels' own code barely changes. A small base class `AlcPanelDialog` routes `setVisible` to
   the tab when the panel is docked, so the panels' existing open/close paths still work.
2. Rewrite the panels as plain JPanels hosted by a dock manager. Cleaner model, but every panel's
   open/close/refresh code would change at once, which is a big risk for show-critical windows.
3. A third-party docking library. It would bring its own look (Kinseam has a strong theme) and a
   dependency the installer would have to carry.

## Shape

- `AlcSideBay`: a list of tabs plus the selected one. `close()`/`open()` hide and show the bay and
  keep its tabs, so Tab (hide everything) still works. A tab strip (caps titles, gold underline,
  wraps into rows) shows when the bay holds two or more panels. The left dock's own
  BRUSHES/AUDIO bar hides then, and its two tabs appear in the strip. Right-click a tab: move it to
  the other side, its own window, or close it. The grip's "Separate window" acts on the shown tab.
- `AlcPanelDialog extends JDialog`: `key`, where it lives (window / left / right, remembered),
  `isUp()` (shown in its window, or its tab shown in an open bay). A docked panel sits in a
  scroll pane, so a narrow bay never cuts it off.
- `AlcLayouts`: a layout is one line of `key=where:open` pairs plus bay widths and the places of
  the floating windows (`AlcWindowMemory`), kept in Preferences.
- View > Panels: each dockable panel with Own Window / Left Bay / Right Bay.

## Left to the builder

The tab strip's exact metrics, the scroll wrapper, and the menu wording.
