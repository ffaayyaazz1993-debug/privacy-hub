# CONNECTOR ARCHITECTURE

## Separation of concepts
- **Hierarchy**: `NodeEntity.parentId`, drawn as branch lines by `MindMapCanvas`, edited by
  `NodeEditDialog`. Connectors never read or write `parentId`.
- **Relationship connector**: `RelationshipConnector` row, drawn as an independent line,
  selectable and editable. Creating/deleting a connector never touches nodes, sessions,
  timers, Detox or hierarchy.

## Data flow
1. `CanvasViewModel.connectors` (StateFlow) collects `repo.connectors.observeByProject(projectId)`.
2. Tool `Connect` sets `connectMode`; first/second node taps call `vm.onCanvasNodeTap(id)`.
3. `onCanvasNodeTap` validates endpoints (no self/invalid), de-duplicates an existing empty
   label pair, inserts a `RelationshipConnector` and selects its id.
4. `MindMapCanvas` draws connectors behind hierarchy edges:
   `ConnectorGeometry.anchor()` -> `control()` -> `points()` -> screen transform.
5. Tap on a line selects it; `ConnectorPanel` edits label/style and delete.
6. Endpoint/control handles appear on the selected connector; drag commits on release via
   `vm.updateConnector()`.
7. Room Flow refresh updates canvas/panel without reloading the whole app.

## Model fields
`id, projectId, sourceNodeId, targetNodeId, label, lineShape, lineColor, lineWidth,
linePattern, startArrow, endArrow, sourceAnchor, targetAnchor, controlDx, controlDy,
labelPosition, createdAt, updatedAt`.

Anchors are normalized 0..1 along the chosen node boundary; control offset is world-space
relative to the auto midpoint, so zoom/pan/rotation do not invalidate geometry. Screen-pixel
coordinates are never stored.

## Deletion policy
- Delete connector: row only; connected nodes and their history are untouched.
- Delete node: repository deletes connectors referencing it (single node or whole subtree)
  in the same transaction as the node deletion.
- Delete project: project FK cascade removes its connectors.
