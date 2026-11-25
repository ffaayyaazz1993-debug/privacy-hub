# MIND MAP SUMMARY — DELIVERY REPORT

## Audit / removed / migrated
- Existing "Summary" was only a session-statistics dialog (`NodeSummaryDialog`) plus
  analytics "summary" text. It is intentionally preserved (renamed toolbar affordance to
  "Session summary"); no mind-map summary implementation existed.
- Legacy summary records migrated: 0 (none existed). Archived: 0. Failed: 0.

## New architecture
- `MindMapSummary` entity (table `mindmap_summaries`, Room v12): summary id, project,
  parent branch, summary topic node id, ordered member ids, bracket style, topic style,
  text style, timestamps. FKs cascade on project/parent/topic deletion.
- Summary topic is a real `NodeEntity` child of the branch parent; its own children are
  ordinary nodes (subtopics). Membership is never stored in `parentId`.
- Repository cleans membership when a member is deleted and drops empty summaries.

## User flow
Select "Create summary" (top toolbar) -> tap topics -> "N selected" bar with
Create Summary / Cancel -> one summary per eligible parent branch (contiguous siblings
only; roots rejected) -> bracket drawn around members, summary topic node beside it ->
SUMMARY bottom panel opens with text, bracket shape/colour/thickness, text size/bold,
scope buttons, Add Subtopic and Delete Summary. Double-tap summary topic opens the text
dialog. Dragging bracket end handles changes scope.

## Files
Created: `docs/MIND_MAP_SUMMARY_AUDIT.md`, `docs/MIND_MAP_SUMMARY_REPORT.md`,
`ui/canvas/SummaryPanel.kt`, `domain` logic in `CanvasViewModel`, entity/DAO/migration
entries in `Entities.kt`, `Daos.kt`, `FocusMapDatabase.kt`, repository cleanup.
Modified: `CanvasScreen.kt` (toolbar, selection bar, panel, dialog), `MindMapCanvas.kt`
(bracket, styling, handles, selection mode), `BackupManager.kt` (backup v10),
`SummaryTest.kt` added.

## Backup / restore
Backup v10 exports summaries; import remaps parent, topic and member ids via the node id
map and skips invalid references. Older backups (v8/v9, no summaries) still load.

## Tests / builds
`assembleDebug`, `assembleRelease`, `testDebugUnitTest`: BUILD SUCCESSFUL. Summary tests
cover member parsing, backup round-trip and old-backup compatibility.
Device: summary creation for one and two sibling topics persisted Room rows with correct
member ids and topic nodes; selection count and panel verified.

## Known limitations
- Device verification of text save, style changes, scope drag and subtopic creation was
  not completed: those controls sit low in the compact panel and taps were unreliable on
  the connected device. Their state/render logic is implemented and compiles.
- Bracket uses a curved/angled line, not a literal XMind brace asset; no proprietary art.
- Multi-summary overlap avoidance is basic; very dense maps may need manual arrangement.
