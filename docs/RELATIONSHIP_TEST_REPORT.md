# RELATIONSHIP TEST REPORT

## Automated (JVM unit tests)
Command: `./gradlew testDebugUnitTest` -> BUILD SUCCESSFUL.

`RelationshipTest` (new, 7/7 pass):
- `descendantsAreRecursive` — chain + branching descendants correct.
- `candidatesExcludeSelfAndDescendants` — no cycles possible; `null` root option present.
- `candidatesStayInsideProject` — other-project nodes excluded.
- `missingNodeOffersOnlyRootOption` — invalid node degrades safely.
- `untieIsRepresentedByNullParent` — untie allowed; second root laid out.
- `layoutKeepsEveryNodeForMultipleRoots` — no node orphaned after untie.
- `layoutSingleRootUnchanged` — existing single-root arrangement regression guard.

Existing suites still green: `MindMapLayoutTest`, `NodeEditingTest`, `NodePersistenceTest`,
`BackupManagerTest`/`BackupV2/V3`, `MultiTimerTest`, `DetoxCoordinatorTest`, `FsrsTest`.

## Device verification (release build on connected Android)
| Case | Result |
|---|---|
| Select node -> Relationship shows that node | PASS (`Node: Branch 2`) |
| Choose another parent -> Save -> reopen | PASS (bullet on new parent) |
| Untie ("No parent (root)") -> Save -> reopen | PASS (`• No parent (root)`), no edge into node |
| Cancel edit | PASS (no DB change) |
| Delete selected node dialog targets that node | PASS (shows its subtree count) |
| Data preserved after tests | PASS (re-attached / undo used; map unchanged at handover) |

## Not covered / notes
- 500-node stress run not executed on device; list rendering is now a plain scrollable
  column over precomputed candidate ids (no truncation), and layout is O(n).
- No instrumented UI tests for the dialog; verified manually via uiautomator dumps and screenshots.
- Backup import of relationship data was verified by existing Backup tests plus code audit
  (parent-first id remap); not re-exported from device in this pass.
