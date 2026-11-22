# Node editing audit (M1)

Source-verified against `privacy-hub` at `fc3e0b6`.

- `MindMapCanvas.kt` already selects a node on single tap (`vm.selectedId = hitTest(...)`) and drags it with `vm.beginMove/moveNode/endMove`. No second gesture system is needed.
- `CanvasScreen.kt` observes `vm.selectedId` and renders `NodePanel` plus `NodeEditDialog`; `vm.updateNode()` updates the existing Room row by primary key (`NodeDao.update`) and `reload()`s.
- `NodePanel.kt` has an Edit chip, but it sits 8th in a `horizontalScroll` Row after Start focus, Recall, Review, Progress, Detox, Child and Sibling. On a phone the panel opens with Edit off-screen, so the user sees no edit action. That is the reported "nodes are not editable" bug.
- `NodeEntity` (Room v5) has title, description, notes, position, estimated sessions, completed sessions, focus seconds, status, priority, task fields, collapsed and timestamps. No colour/icon columns exist yet.
- `FocusMapRepository.deleteNodeSubtree()` deletes descendants and their sessions/cards silently; no confirmation or reparent option exists.
- Parent changes are not exposed in the editor; cycle prevention is not implemented.

Conclusion: selection, drag and persistence already work. The fix is to surface Edit in a permanent top toolbar and extend the existing dialog/CRUD paths, not to rebuild the mind map.
