# Fluid Flow part 3: Walls from shapes. Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Shapes already on the canvas become walls for both kinds of flow. A filled shape is
a solid obstacle; an outline is a wall line, so a drawn box is a container: pour fluid in and
watch it slosh and bounce off the walls with the music as the force.

**Architecture:** `AlcWalls` (core, no Swing) is a grid at the canvas fluid's resolution,
drawn from the still shapes (fills solid, outlines thickened to at least 1.5 cells), with a
signed distance and the direction out of the nearest wall (Bridson ch. 4), and which open
cells are enclosed (a container). `AlcFlow.advance` keeps points out of walls (Bounce splits
the motion into along and into the wall); `AlcFluid` treats wall cells as solid (Bridson
ch. 5). The Brush Lab module rebuilds the map only when the set of still shapes changes.

**Spec:** `docs/superpowers/specs/2026-12-22-fluid-flow-design.md`, Walls.

## Global Constraints
- ASCII Java; vector output; fixed steps; no cost when no brush uses Shapes walls.

## Rulings
1. Walls are `off | edge | shapes | both` (both: Edge and shapes).
2. A shape is a wall if it is on the canvas and is not part of a Brush Lab stroke that is being
   drawn, flowing, or moved by Live wires. (Other brushes' moving shapes can't be told apart;
   they count as walls at the moment the map is built.)
3. The map is rebuilt when the set of wall shapes changes (added, removed, a stroke stops
   moving). A shape still being drawn by another brush is caught on the next change.
4. The distance is a chamfer distance on the grid (3-4 weights), good to a fraction of a cell.
5. A point moves at most half a cell per step while walls are on (no tunnelling).
6. The wander limit is off for a point drawn inside a container.

## Tasks
1. `AlcWalls` + `WallsCheck` (map: fills, outlines, thin outlines unbroken, gaps, enclosed,
   distance, normals).
2. `AlcFlow` walls (held, bounce, drawn-inside-a-wall, container, no tunnelling) and `AlcFluid`
   solid cells (nothing into a wall, a closed box keeps it, a gap leaks), tests in WallsCheck.
3. Recipe walls values, Lab window Walls list, BrushLab map upkeep, `AlcShape.wallPaths()`,
   `performance` walls line, flow.sh (a box holds a fluid brush; a bar stops a Rise brush).
4. Manual, MCP text, suite, installer 2026.12.21.25.
