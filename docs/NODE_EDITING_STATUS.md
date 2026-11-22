# Node editing and management — implementation status

Project: `C:/Users/ffaay/privacy-hub`. Base: `7b2b4d7` and later commits in this phase.

## M1 — audit (done)
`docs/NODE_EDITING_AUDIT.md`. Root cause: Edit was the 8th chip in a bottom
horizontal-scroll row, so it was off-screen when a node was selected. Selection,
drag, Room update and reload already worked.

## M2 — node-specific toolbar (done, device-verified)
`CanvasScreen.kt` now replaces the global canvas tools with a node toolbar at the
TOP whenever a node is selected: Edit, Rename, Child, Sibling, Branch, Delete, More.
On the Nokia C12 Pro, selecting a node exposed Edit/Rename/Child/Sibling in the
top toolbar at y≈180–236.

## M3 — editor (done, device-verified)
`NodeEditDialog` now edits title (required), multiline description and notes,
estimated sessions, status, priority, colour, optional one-character icon and
parent. Room v6 added additive `colorArgb`/`icon` columns; canvas renders them.
Old backups (v5 and earlier) remain importable. Device dialog showed all fields.

## M4 — inline rename (done, device-verified)
Top Rename chip (or tapping the node title) switches to an autofocused inline
field with Save/Cancel/IME-done. A device rename changed title to
`Research and ResourcesRenamed` on node id 18 with no duplicate row.

## M5 — safe delete (done, device-verified)
Delete opens a confirmation showing descendant count. Options:
delete subtree, move children to the deleted node's parent (preserving their
sessions/cards), or cancel. Device dialog reported `3 descendant node(s)`.

## M6 — hierarchy (done)
Editor parent candidates exclude the node and all descendants via the pure
`NodeEditing.candidateParents()` rule, preventing cycles. Position is not changed
unless the user edits it elsewhere.

## M7 — persistence and sync (done)
Updates use `NodeDao.update` on the existing primary key, preserving id, parent
unless explicitly changed, session records and Detox assignments. `reload()`
refreshes canvas labels/edges. JVM tests cover cycle prevention, title validation,
identity preservation and v6 backup round-trip.

## M8 — regression/release
`build_node_final2.log`: `BUILD SUCCESSFUL`, 63 JVM tests pass, 0 failures.
Debug, release APK and release AAB all built. Device checks covered selection,
top toolbar, editor, inline rename and delete confirmation. Pan/zoom/drag,
Pomodoro, Detox and Focus Window were not re-verified in this phase beyond
compile/test regressions.


## Toolbar button fix (post-M8)
- Workspace dashboard was navigating to `dashboard/{projectId}` with no matching
  NavHost destination, causing `IllegalArgumentException` (confirmed in crash log).
  Added the `TemplateDashboardScreen` composable route.
- Project statistics opens correctly (22 nodes shown on the test project).
- Fit to screen restores the pre-zoom view exactly (screenshot diff before zoom
  vs after fit = 0 changed pixels).
- Auto arrange runs; a Toast now confirms "Mind map auto-arranged" because a
  tidy tree can look unchanged.
- Final: `build_nav_final.log` BUILD SUCCESSFUL, ? JVM tests pass.


## Node sizing (post-M8)
Node boxes now grow with the label: 24-character lines, 20px/char estimate,
520px max width, 52px base height plus 18px per extra line, and H_GAP raised to
520px. Canvas draws multiline labels inside the computed rect, so hit-testing,
edges and the visible box stay in sync. Device screenshot: Study map now shows
"Research and Resources", "Lecture Notes", "Concepts to Review", "Practice
Questions" and "Examination Preparation" in full; only nodes clipped by the
top edge of the viewport remain partially visible. Final build: BUILD SUCCESSFUL,
64 JVM tests pass.


## Default new map template
`WorkspaceTemplates.BASIC` is now first in the picker: "Central Idea" with
"Branch 1/2/3". Device-verified: creating a new mind map defaults to Basic Mind
Map and produces exactly four nodes (one root + three children), with no duplicate
root. Template creation now reuses the root inserted by `repo.createProject`,
and branch positions are spread vertically using the current H_GAP.


## Template picker cleanup
Chip row is horizontally scrollable with single-line labels (no tall gap under
short chips). Removed purpose, description, workflow and Preview text from the
dialog: it now shows only template chips, project name, category, Create/Cancel.
Final code difference compiled and passed 65 JVM tests (`build_picker_final2.log`).
Device screenshot confirmed the no-gap chip layout before the text removal; the
final compact dialog was not screenshotted because the handset was on its pattern
lock at that point.
