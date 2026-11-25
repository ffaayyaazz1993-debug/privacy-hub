# RELATIONSHIP FEATURE AUDIT

Project: FocusMap (`C:\Users\ffaay\privacy-hub`)
Scope: the existing Relationship feature (parent assignment on the Mind Map).

## What "Relationship" actually is in this codebase

There is **no separate relationship entity, no relationship types, and no directed
prerequisite/dependency graph**. A relationship is the `parentId` column of
`NodeEntity`: node B's relationship to node A is "B's parent is A". The feature is a
**parent picker**, not a link table. There is nothing to invent; the intended design is
single-parent hierarchy with a tree layout.

Components involved:

| Area | File | Role |
|---|---|---|
| Model | `data/db/Entities.kt` | `NodeEntity.parentId: Long?` (null = root), indexed |
| DAO | `data/db/Daos.kt` | `childrenOf`, `reparentChildren`, `getByProject` |
| Repository | `data/repo/FocusMapRepository.kt` | insert/duplicate/delete policies, import remap |
| Pure rules | `domain/model/NodeEditing.kt` | `descendantIds`, `candidateParents` (cycle prevention) |
| Layout | `domain/layout/MindMapLayout.kt` | tidy two-sided tree placement |
| Canvas | `ui/canvas/MindMapCanvas.kt` | edge (connector) drawing from `parentId` |
| Toolbar action | `ui/canvas/CanvasScreen.kt` | `NodeRelationshipDialog`, toolbar icons, state |
| Editor | `ui/canvas/NodePanel.kt` | `NodeEditDialog` Parent filter chips (same validation) |

## Intended workflow (source of truth)

1. User taps/selects a node (or nothing, in which case actions fall back to the central node).
2. User taps the Relationship icon.
3. Dialog lists every node that can legally become the parent: all nodes in the same
   project except the node itself and its descendants. First entry is
   "No parent (root)" (value `null`), i.e. untie.
4. Current parent is marked with a bullet. User picks one, taps Save.
5. `CanvasViewModel.updateNode(node.copy(parentId = chosen))` writes it; Room persists;
   `nodes` Flow re-emits; canvas edges and layout refresh.

Rules:
- One parent per node (`Long?`). No relationship types.
- No cycles: self and descendants are excluded from candidates.
- Untie = set `parentId = null`; the node becomes an additional root and keeps its children.
- Deleting a node never touches unrelated nodes: subtree delete removes only that subtree;
  "Move children up" reparents children to the deleted node's parent first.
- Backup/import remaps ids parent-first, so multiple roots and parent links survive export.

## Reproduction notes (device, release build)

Observed: selecting "Branch 2", tapping Relationship, picking another parent did nothing
visible; choosing "No parent (root)" appeared not to detach; dialog header sometimes
showed the wrong node ("Central Idea" instead of the selected node).

## Findings (defects)

1. **D1 — Toolbar actions always targeted the central node.**
   Every toolbar icon used `nodes.firstOrNull { it.parentId == null }`, ignoring
   `vm.selectedId`. Selecting a node and tapping Relationship edited the *central* node,
   so the user's chosen node never changed. This is the primary reported failure.
2. **D2 — `NodeRelationshipDialog` duplicated the cycle logic** (`descendants()` local copy)
   and silently truncated the candidate list with `take(12)`. Large maps became unusable
   and the validation could drift from `NodeEditing.candidateParents`.
3. **D3 — Multiple roots were orphaned by the layout.** `MindMapLayout.arrange` only ever
   placed the first `parentId == null` node; after an untie the new root was drawn at its
   old coordinates and auto-arrange ignored it (its subtree positions were never computed).
4. **D4 — `addSibling` on a root silently created a child** (`if (n.parentId == null)
   addChild(n.id)`), so the Sibling action could not produce a sibling at root level.
   (Sibling is currently not exposed in the toolbar; noted for completeness.)

## What is NOT broken (verified by code + tests)

- Room schema/indexes, backup export/import id remapping, delete policies, canvas edge
  drawing (edges are skipped when `parentId == null`, so an untied node has no line).
- `NodeEditDialog`'s Parent chips use the same `NodeEditing.candidateParents` validation.
