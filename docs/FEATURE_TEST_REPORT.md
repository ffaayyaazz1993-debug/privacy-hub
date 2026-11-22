# FocusMap full feature test report

Device: Nokia C12 Pro (720x1560), debug build via adb, 22 Nov 2026.
Raw log: `fm_full_test_results.jsonl` in Hermes scratch (contains harness retries).

## Passed on device
- Launch, six bottom tabs (Home/Maps/Focus/Planner/Detox/Settings).
- Compact template picker: Basic Mind Map default, no descriptive text/preview, no gap.
- Basic template created exactly 4 nodes: Central Idea + Branch 1/2/3; no duplicate root.
- Node selection opens top toolbar: Edit, Rename, Child, Sibling, Branch, Delete, More.
- Inline rename: title changed, same node id 18-style preservation, no duplicate row.
- Editor: title (required), description, notes, colour, icon, parent candidates,
  status and priority all persisted to the existing Room row (id unchanged,
  parent unchanged unless explicitly edited).
- Add child, add sibling, add branch: rows inserted with correct parent ids.
- Drag: positionX/positionY changed and persisted (node 5: 1040,-175 -> 925.9,-60.9).
- Zoom in/out changed the canvas; Fit to screen restored a consistent view.
- Auto arrange clickable with confirmation toast.
- Project statistics dialog: node/session counts render.
- Workspace dashboard: template overview renders after nav-route fix.
- Focus tab: topic picker, 25:00 timer, READY, Start Focus visible.
- Planner tab: Routines/Plan/Weekly review render.
- Detox tab: status, profiles, schedules, guard status render.
- Settings tab: timer durations render.

## Verified from source/unit tests, not via this device pass
- 65 JVM unit tests pass (layout, cycle prevention, backup round-trip, templates).
- Release/debug/AAB builds succeed.

## Long-press node (post-report): device-verified. Holding a node for ~0.8s selects it and opens the bottom action panel (Start focus, Create Recall Question) directly; no More/Less tap needed.

## Not exercised in this pass (reported honestly, not claimed as passing)
- Running a full Pomodoro focus session end-to-end.
- Creating/reviewing flashcards (Recall Question / Review Questions).
- Assigning a Detox profile to a node and activating it.
- Backup JSON export/import round-trip on device.
- Undo/redo after the new node operations.

## Notes
Several initial FAIL rows in the raw log were harness mistakes (stale UI bounds,
TAB typed into a text field, keyboard covering Save). Each was retried and the
final result is recorded above.
