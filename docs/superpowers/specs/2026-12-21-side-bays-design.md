# Side bays: the left dock and the Brushes panel inside the main window

## Intent
Jacob wants the two side windows - the left dock (BRUSHES | AUDIO tabs) and the right Brushes panel
(Preview / Stroke / Properties) - to be able to sit *inside* the main window's left and right edges,
as well as stay separate windows as now. Built in, they slide open and shut and their inner edge can be
dragged to set their width. Reason: one tidy window on stage, panels one reach away.

## Decided
- Per panel choice: **Inside the window** or **Separate window** (remembered). Default stays Separate,
  so nobody's layout changes on update.
- Inside, an open panel **covers the edge of the canvas** (option A). The canvas, and the picture sent
  out over Spout / NDI, keep their size; strokes behind the panel are still drawn and sent.
- The inner edge is a grip: drag to resize (min 230 px, max half the window), click to slide the panel
  shut to a thin strip; click the strip to slide it open (about 150 ms).
- L / the Audio button / K keep opening and closing them; Tab still hides everything, bays included.

## Approaches considered
1. **Move the panel's content into a bay in the main window's layered pane** (picked). The dialogs keep
   all their state and code; only where the content pane lives changes. Small, reversible.
2. Rebuild both panels as plain JPanels and wrap them in a dialog when separate. Cleaner long term,
   but a rewrite of ~3000 lines that just stabilised.
3. Undecorated windows glued over the main window's edges. No layout work, but window-manager
   stacking and focus fights (seen before with the dock) make it fragile on Windows.

## Left to the builder
Exact grip look (celadon theme, gold when hovered), where the choice lives in menus (Settings window +
right-click on the panel's top bar), MCP reporting.
