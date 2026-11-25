# RELATIONSHIP ROOT CAUSE REPORT

## Symptom
Selecting a node and using Relationship (change parent / untie) did nothing, or acted on
the wrong node. Reopening the dialog sometimes showed the central node's data.

## Lifecycle traced
select node -> tap Relationship icon -> `relationshipFor = <node>` -> `NodeRelationshipDialog`
-> pick candidate -> `vm.updateNode(node.copy(parentId = chosen))` -> Room update ->
`nodes` Flow re-emit -> canvas redraw.

## Root cause 1 (primary): wrong action target
`CanvasScreen` toolbar lambdas used `nodes.firstOrNull { it.parentId == null }` instead of
the selected node. Reproducible proof on device: select "Branch 2", open Relationship —
dialog header read `Node: Central Idea`. All toolbar actions (Relationship, Child, Edit,
Rename, Timer, Delete, Summary, Boundary) suffered the same defect. Because the dialog
was editing the central node, choosing a parent either changed an unrelated root or was a
no-op; from the user's side the feature "did not work".

Fixed in commit `fec1cbd`: added
`val actionNode = selected ?: nodes.firstOrNull { it.parentId == null }`
and all toolbar actions use it.

## Root cause 2: duplicated + truncated candidate validation
`NodeRelationshipDialog` carried its own recursive `descendants()` and `candidates.take(12)`.
Consequences: divergence risk from `NodeEditing.candidateParents` (used by the editor), and
silently missing candidates beyond the 12th on larger maps. Fixed: dialog now calls
`NodeEditing.candidateParents` directly and renders the full list in a scrollable column.

## Root cause 3: layout dropped additional roots after untie
`MindMapLayout.arrange` computed positions only for `nodes.firstOrNull { parentId == null }`
and its subtree. A node untied to `parentId = null` kept stale coordinates; auto-arrange
never repositioned it or its children. Canvas drawing itself was fine (edges are skipped
for `parentId == null`), but the map looked like the untie had not taken effect.
Fixed: `arrange` now lays out every root side by side, horizontally centred; single-root
output is unchanged (existing `MindMapLayoutTest` still passes).

## Ruled out
- Button callbacks not firing (icons wired; tap verified).
- Wrong project scoping (candidates filtered by `projectId`).
- Persistence failure (Room update + Flow re-emit confirmed via dialog reopen).
- Edge rendering bug (edge path uses live `parentId`; verified lines follow reparent).
- Backup/import corruption (`remapNodes` is parent-first, multiple roots supported).

## Evidence
- Device (release, commit `fec1cbd`): select "Branch 2" -> Relationship header `Node: Branch 2`;
  choose "Branch 1" -> Save -> reopen shows `• Branch 1`.
- Untie test: choose "No parent (root)" -> Save -> reopen shows `• No parent (root)`;
  no connector line remains into that node.
- Unit tests: `app/src/test/java/com/privacyhub/app/RelationshipTest.kt` (7 tests).
