# LEGACY RELATIONSHIP MIGRATION

## Inventory
Legacy "Relationship" was implemented entirely as UI around `NodeEntity.parentId`:
toolbar icon -> parent picker dialog -> `updateNode(copy(parentId = ...))`.
No separate table, DAO, entity, or connector-style record existed in any database version
(1..10). Git history shows only hierarchy/parent-picker work, never a connector table.

## Export / recovery copy
The existing JSON backup already exports every node with `projectId` and `parentId`, so it
is a complete recovery copy of the legacy hierarchy. A helper,
`BackupManager.legacyHierarchySnapshot(nodes)`, produces the same information as a compact
standalone JSON array for archival before schema changes.

## Migration result
- Connector records migrated from legacy: 0 (source records did not exist).
- Hierarchy records preserved unchanged: all `nodes.parentId` values.
- Unsupported legacy records archived: 0.
- Failed migrations: 0.

## Non-migration rule
Parent-child edges are NOT converted to connectors. A connector is an additional,
independent link; converting branches would duplicate the hierarchy and blur the two
concepts. Users who want a connector along a branch can create it explicitly with the new
tool.

## Schema safety
Room migration 10 -> 11 only creates the new `relationship_connectors` table and indices.
No existing table is rebuilt, altered or dropped; node/timer/Detox data is untouched.
