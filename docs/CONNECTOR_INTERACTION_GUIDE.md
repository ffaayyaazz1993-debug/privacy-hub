# CONNECTOR INTERACTION GUIDE

## Right-side Edit menu
Right dock order: Zoom In -> Zoom Out -> Tap to Fit -> Edit. Tapping Edit opens a compact pop-out with "Edit Node" (existing node editor) and "Relationship Connector" (enters connector mode from the selected node). Entering connector mode highlights all connectors attached to that node and their endpoint nodes; a chip strip above the existing bottom panel lets you pick one of several connectors. The panel itself is unchanged.

## Create
- Method A: select a node, tap the link icon in the top bar, tap a second node.
- Method B: tap the link icon with no selection, tap the first node, tap the second node.
- Method C (two-node multi-select): not implemented; the app has no multi-selection gesture.
- Tapping the same node twice cancels. An exact duplicate pair with an empty label selects
  the existing connector instead of inserting another.

## Select / edit
- Tap a connector line: selects it; handles appear (round endpoints, square control point).
- Double-tap the line: opens the free-text label dialog.
- Selected connector shows one scrollable bottom panel with seven sections:
  1. Label (multiline field; Save Label appears only while text is unsaved and disappears after saving), 2. Line Shape (Curved/Straight/Angled),
  3. Line Style (Solid/Dashed), 4. Arrowheads (independent Start/End toggles),
  5. Line Width (slider, value in px; Room write only on drag release),
  6. Theme / Colour (circular swatches with accessibility descriptions),
  7. Connector Actions (Reset Geometry, Reset Style, Edit Label, Delete Connector with
  confirmation). Panel has a max height and scrolls vertically; no horizontal clipping.

## Drag
- Drag an endpoint circle onto another node: endpoint association changes on release;
  invalid drop keeps the previous connection.
- Drag the square control point: changes curvature (world-space offset), preserved across
  node movement.
- Drag a node: moves the node; connector endpoints follow because they are recomputed from
  node boundaries.
- Pinch zoom / drag empty canvas: standard pan and zoom; connectors stay aligned.

## Notes
- Connectors are drawn behind node surfaces to keep labels readable.
- Long-press menu and double-tap on nodes remain node actions; connector gestures take
  priority only when a connector (or its handles) is hit.
- The legacy parent picker ("Relationship") is gone; hierarchy is edited from the node's
  Edit dialog (Parent chips), which is a different feature.
