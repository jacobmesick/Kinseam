# Brush Lab button, recipe brushes in the list, and Edit for every brush - design

## Intent

The Brush Lab is the favourite way to make brushes, but it hides behind one brush (Brush Lab) and
its Recipe list. The artist wants it one click away from the top toolbar, like Performance; brushes
made there should show up in the brush list like any other brush; and every brush should have an
Edit button. Editing a Lab brush edits its recipe; editing a built-in (hand-written) brush means its
own sliders, tied to the music, kept as a preset of that brush.

## Goals

1. A **Brush Lab** button in the top toolbar (after Performance) opens the Brush Lab window.
2. Every recipe the artist saved (not the seven built-ins) appears in the Brushes panel as its own
   brush, after the brushes that come with Kinseam. Picking it draws with Brush Lab on that recipe.
   Saving, renaming or deleting a recipe updates the list at once. The Create menu (right-click on
   the Create button) lists them too, and MCP `select_brush` finds them by name.
3. An **Edit...** button in the Brushes panel's Properties, for every brush.
   - Brush Lab or a recipe brush: opens the Lab on that recipe (as today's Edit... on Brush Lab).
   - Any other brush: opens the Brush Lab window on a **brush view**: that brush's own sliders and
     switches, each slider with **+ wire** (a source from the music or the tempo waves, how far,
     how smooth - the existing Modulation), and **Save as preset...**.
4. A preset now also keeps the brush's music wires. Loading a preset saved this way puts exactly
   its wires back (wires on that brush not in the preset are taken off). Presets saved before keep
   working and leave wires as they are.

## Non-goals

- Rebuilding built-in brushes as recipes, or editing how a built-in brush draws.
- Built-in recipes as separate brushes (they stay in Brush Lab's Recipe list; the list stays short).
- MIDI pad brush picks and Scenes naming a recipe brush (a Scene already keeps Brush Lab's recipe).

## Anti-goals

- Changing what an existing preset, Scene, Song or saved canvas does when loaded.
- A second wiring system: the brush view's wires are Modulation bindings, visible and editable in
  the Modulation panel and over MCP as before.

## Approaches considered

- **Recipe brushes as list entries pointing at Brush Lab (chosen).** One Brush Lab module draws
  them all; an entry selects Brush Lab and its recipe. Small, and everything that already knows
  Brush Lab (presets, Scenes, MIDI) keeps working.
- One module instance per recipe. The plugin loader makes one instance per module zip, so this
  would mean generating modules or reworking the loader - large, for no visible gain.
- Brush view as a separate window. Rejected: the artist asked for the Lab window; one window with
  two views keeps it in one place.

## Decisions (the builder's calls, marked)

- The toolbar button is labelled "Lab" with its own icon; tooltip "Brush Lab: make new brushes and
  edit this one". It opens the Lab on the current brush: the recipe view for Brush Lab/recipe
  brushes, the brush view for others (the recipe view is one click away with **New brush...**).
  *(my call)*
- Recipe brush rows show the Brush Lab picture and a small "Lab" mark. *(my call)*
- The brush view lists the controls of the brush's tool bar section that are visible there (the
  music settings already have their own home in the Audio panel). *(my call)*

## Left to the builder

Layout details of the brush view, the icon drawing, test names.
