# LEGACY RELATIONSHIP REMOVAL AUDIT

## 1. What the legacy "Relationship" feature actually was

There was **no relationship entity, table, DAO, type selector, or graph model**. The word
"Relationship" designated a *parent picker* that wrote `NodeEntity.parentId`. It was a
hierarchy editor, not an XMind-style link between topics.

| Component | File (before removal) | Disposition |
|---|---|---|
| Toolbar Relationship icon | `ui/canvas/CanvasScreen.kt` | removed |
| `NodeRelationshipDialog` (parent candidates, Save/Cancel) | `ui/canvas/CanvasScreen.kt` | removed |
| `relationshipFor` state | `ui/canvas/CanvasScreen.kt` | removed |
| `onRelationship` callback (already unused by NodePanel) | `ui/canvas/NodePanel.kt` | removed |
| Legend entry | `ui/canvas/CanvasScreen.kt` | removed |
| `NodeEditing.candidateParents` / `descendantIds` | `domain/model/NodeEditing.kt` | **kept** — hierarchy validation used by `NodeEditDialog` |
| `NodeEditDialog` Parent filter chips | `ui/canvas/NodePanel.kt` | **kept** — this edits hierarchy, a separate concept |
| `NodeEntity.parentId`, indexes, `childrenOf`, `reparentChildren` | `data/db/*` | **kept** — hierarchy must survive |
| Canvas branch lines (`parentId`) | `ui/canvas/MindMapCanvas.kt` | **kept** — hierarchy rendering |

## 2. Database structures

- `nodes.parentId: Long?` (indexed), FK projectId -> projects with CASCADE.
- No `relationships` table existed, so there are **zero legacy connector records**.
- `sessions`, `flashcards`, `detox` tables have node FKs; untouched by this replacement.

## 3. Legacy relationship data

Only hierarchy edges (`child.parentId = parent.id`). These are **not** connector data and
**must not be converted**: the product principle says hierarchy and connectors stay
separate. Converting them would duplicate every branch line as a connector.

## 4. Dependencies removed

Only the UI pieces listed above. `NodeEditing` stays for the hierarchy editor. Nothing in
Pomodoro, multi-timer, Detox, analytics, backup, or project deletion depended on the
legacy parent picker.

## 5. Data that can be migrated

None from a legacy connector table (none existed). The recovery copy of the legacy
hierarchy is the existing JSON backup (`Backup.nodes[].parentId`), which remains supported.

## 6. Data that cannot be migrated safely

Parent-child edges -> connectors: deliberately not migrated (different semantics).

## 7. Proposed replacement architecture

- New `RelationshipConnector` Room entity with separate `sourceNodeId`/`targetNodeId`,
  free-text label, style and geometry fields; its own DAO and Flow.
- `CanvasViewModel` owns connector state and creation mode; `CanvasScreen` hosts
  creation and the format panel; `MindMapCanvas` draws connectors in a layer behind node
  surfaces and handles connector hit-testing/dragging.
- JSON backup gains a connectors array with id remapping; old backups still import.

See `docs/RELATIONSHIP_REPLACEMENT_PLAN.md` and `docs/CONNECTOR_ARCHITECTURE.md`.
