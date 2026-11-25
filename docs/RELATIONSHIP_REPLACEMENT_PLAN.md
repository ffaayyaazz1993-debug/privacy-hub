# RELATIONSHIP REPLACEMENT PLAN

## Decisions
1. Delete the legacy "Relationship" parent-picker UI; keep hierarchy editing in `NodeEditDialog`.
2. Add `RelationshipConnector` as an independent entity (not `parentId`).
3. Connectors never modify hierarchy, node positions, sessions, timers or Detox data.
4. Labels are free text; shapes/colours/arrows are per-connector fields.
5. Geometry: normalized boundary anchors (0..1 along the node edge) + world-space control
   point offset. Never screen pixels.
6. Old backups stay importable; connectors are optional in JSON.

## Migration / recovery
- There are no legacy connector records to migrate. Recovery copy of hierarchy data:
  existing JSON backup (`Backup.nodes[].parentId`) plus the documented
  `BackupManager.legacyHierarchySnapshot(nodes)` helper.
- Report: legacy records migrated = 0 (none existed); archived = 0; failed = 0.
- Hierarchy edges deliberately NOT converted into connectors (separate concepts).

## Milestones (implementation status tracked in CONNECTOR_TEST_REPORT)
M1 audit -> M2 recovery plan -> M3 remove UI -> M4 entity/migration -> M5 creation ->
M6 rendering -> M7 selection/labels -> M8 endpoints/control points -> M9 format panel ->
M10 backup -> M11 performance/regression.
