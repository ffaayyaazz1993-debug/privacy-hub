# RELATIONSHIP REPAIR REPORT

## Files modified
| File | Change |
|---|---|
| `ui/canvas/CanvasScreen.kt` | Toolbar actions target the selected node (`actionNode`), central node only as fallback. `NodeRelationshipDialog` now uses `NodeEditing.candidateParents` (single validation source), renders all candidates in a scrollable column, keeps "No parent (root)" first. |
| `domain/layout/MindMapLayout.kt` | `arrange()` supports multiple roots (each tree laid out side by side, group centred); single-root output unchanged; degenerate cycle-in-data case falls back to first node instead of infinite loop risk. |
| `app/src/test/java/com/privacyhub/app/RelationshipTest.kt` | New: 7 JVM tests for relationship rules and multi-root layout. |

## Repairs mapped to requirements
- **Creation/management**: selecting source node then Relationship -> candidate list -> Save.
  Cancel leaves data untouched. Correct node id saved (`node.copy(parentId = chosen)`).
- **Validation**: self + descendants excluded (`NodeEditing.descendantIds`), same-project
  only, duplicates impossible (single choice replaces `parentId`; `updateNode` updates the
  existing row, never inserts).
- **Data integrity**: no new entities; parentId index exists; delete policies unchanged;
  node rename/move keeps `parentId`.
- **Untie**: `parentId = null`, node becomes an extra root; layout now places it so it is
  visible and arrangeable; canvas draws no edge into it.
- **Mind map visualisation**: edges derive from live `parentId`, so they update on reparent,
  untie, pan, zoom, drag, screen changes and restart (state loaded from Room).
- **Synchronisation**: single Flow (`nodes`) refresh drives canvas + dialogs; no full-app reload.
- **Editing/deletion**: edit updates the original record; delete acts on the selected node's
  subtree or moves children up; unrelated nodes untouched.
- **Backup**: unchanged remap path already handles `parentId` including multiple roots.

## Verification performed
1. `./gradlew assembleDebug testDebugUnitTest` — BUILD SUCCESSFUL, all unit tests pass
   (including previous MindMapLayoutTest/NodeEditingTest).
2. Release build succeeds (`assembleRelease`).
3. Device: select "Branch 2" -> Relationship header shows `Node: Branch 2`; choose
   "Branch 1", Save; reopen -> bullet on "Branch 1". Restored afterwards.
4. Device: untie ("No parent (root)") persisted across dialog reopen; no edge remains.
5. Device: Delete on selected node shows that node's subtree count; cancelled to preserve data.

## Remaining limitations
- Relationship is hierarchical single-parent only (by design); there are no typed or
  directed links and none were added.
- With many roots, horizontal spacing is heuristic (`H_GAP*depth + 520 + 240` per root);
  extremely deep multi-root maps may need manual pan.
- `addSibling` is not exposed in the current toolbar (removed as duplicate of "+"); its
  root fallback still creates a child rather than a sibling root. Not part of the
  Relationship feature contract.
