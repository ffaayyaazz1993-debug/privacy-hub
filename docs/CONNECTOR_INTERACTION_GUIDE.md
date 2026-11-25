# CONNECTOR INTERACTION GUIDE

## Create
- Method A: select a node, tap the link icon in the top bar, tap a second node.
- Method B: tap the link icon with no selection, tap the first node, tap the second node.
- Method C (two-node multi-select): not implemented; the app has no multi-selection gesture.
- Tapping the same node twice cancels. An exact duplicate pair with an empty label selects
  the existing connector instead of inserting another.

## Select / edit
- Tap a connector line: selects it; handles appear (round endpoints, square control point).
- Double-tap the line: opens the free-text label dialog.
- Selected connector shows a compact format panel: label field, Save label, Curved /
  Straight / Angled, Dashed, Start arrow, End arrow, width cycle, colour presets,
  Reset geometry, Reset style, Edit label, Delete connector.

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
