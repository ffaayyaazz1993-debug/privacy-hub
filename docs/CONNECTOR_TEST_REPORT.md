# CONNECTOR TEST REPORT

## Automated
`./gradlew testDebugUnitTest` — BUILD SUCCESSFUL.
- `ConnectorTest` (7 tests): endpoint validation, boundary anchors, straight/angled/curved
  paths, label interpolation, hit distance, deterministic auto control, backup round-trip
  with label/shape/colour/arrow.
- Existing suites (incl. `MindMapLayoutTest`, `NodeEditingTest`, backup/timer/Detox tests) pass.

## Device (debug + release, connected Nokia C12 Pro)
- Migration 10 -> 11: existing app opened normally after install, no Room validation crash.
- Tool `Connect` appears in the scrolling top bar and starts connector mode.
- Selecting two nodes created a connector; format panel appeared ("Relationship connector",
  "Label (optional)", "Save label", shape chips).
- DB inspection (debug app): `relationship_connectors` row inserted with
  `sourceNodeId`/`targetNodeId` of tapped nodes; after force-stop/restart the row persisted.
- Tapping the connector line after restart reselected it and reopened the format panel.
- Node hierarchy unchanged before/after connector creation (`nodes.parentId` sampled).

## Limitations / not yet verified on device
- Label edit through the panel text field and endpoint/control-point drag were exercised in
  code and unit-tested for geometry, but device confirmation was flaky because canvas tap
  coordinates shift after restart/auto-arrange; treat those two gestures as needing a
  final manual pass.
- No 50/100/250/500-node stress run on device (see performance report).
- Multi-selection method C not applicable (no multi-select gesture in this app).

## Data safety
- No legacy connector records existed; 0 migrated / 0 archived / 0 failed.
- Hierarchy, Pomodoro sessions, multi-timers and Detox rows untouched by migration or tests.
