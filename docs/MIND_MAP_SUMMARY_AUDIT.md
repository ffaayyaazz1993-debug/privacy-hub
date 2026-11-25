# MIND MAP SUMMARY AUDIT

## Existing "Summary" feature (audit result)
The only existing Summary UI is a **session statistics dialog**:
- Toolbar `Summary` (BarChart icon) -> `summaryFor` state -> `NodeSummaryDialog`
  (`ui/canvas/CanvasScreen.kt`), showing node title, description and focus-session totals.
- `NodePanel.onSummary` opens the same statistics dialog.
- `TextExports.kt` writes `SUMMARY:` lines in a text export.
- Focus/Timer/Review screens contain "summary" text for detox summaries, quick summaries
  and review summaries.

There is **no mind-map Summary entity, table, DAO, bracket rendering, grouping data,
summary topic, multi-topic selection, or summary persistence** anywhere in the project.
Room versions 1..11 contain no summary table. JSON backups contain no summary records.

## Decision
- The session statistics dialog UI was removed on user instruction; analytics/report "summary" text is unchanged:
  they are unrelated and are explicitly protected by the task.
- Its toolbar button, `NodePanel.onSummary` parameter and `NodeSummaryDialog` were deleted.
  The new mind-map Summary system and Relationship Connector engine remain untouched.
- Add a new, independent mind-map Summary system (entity, DAO, Room v12, canvas bracket,
  summary topic nodes, backup v10). No legacy records exist to migrate: migrated=0,
  archived=0, failed=0.

## Existing canvas facts reused
- Nodes are `NodeEntity` rows with world-space `positionX/positionY` and `parentId`.
- `MindMapLayout.nodeRect()` gives world bounds; canvas applies `offset`/`scale`.
- Single-tap selection, double-tap edit, long-press menu, dragging and pan/zoom live in
  `MindMapCanvas` pointer input; Summary selection mode must not disturb them.
- No multi-selection mechanism exists, so a dedicated Summary selection mode is added.
