# Mind Map — Navigation Pattern Trace

Traced from source only (no code changed). Route file: `ui/Nav.kt`.

## 1. Entry points (how a user reaches the mind map dashboard)

| From | Action | Route |
|---|---|---|
| Bottom nav "Maps" tab | tap | `Routes.MAPS` |
| Home screen | `onGoMaps` | `navigate(Routes.MAPS)` |
| Focus screen | `onGoMaps` | `navigate(Routes.MAPS)` |
| Search result | tap project | `canvas/{projectId}` (direct, skips list) |
| Search result node | tap node | `canvas/{projectId}` |
| Review screen | `onOpenCanvas` | `canvas/{projectId}` |
| Focus profile setup (pick/move) | `MAPS_PICK` / `MAPS_MOVE` | `canvas_pick/{projectId}` |

## 2. The dashboard — `MapsScreen` (`ui/maps/MapsScreen.kt`)

Contents:
- Search field (filters `repo.projects.observeAll()` or `search(q)`)
- Project cards: title, node count, updated time. **Card tap → `onOpenProject` → `navigate(Routes.canvas(projectId))`**
- Card 3-dot menu: Rename (AlertDialog with OutlinedTextField), Duplicate, Delete (confirm dialog)
- FAB: `ExtendedFloatingActionButton` "New mind map" (Icons.Rounded.Add) → `showCreate = true`

## 3. Create flow — the naming step

`showCreate = true` opens **`TemplatePickerDialog`** (`ui/template/TemplatePickerDialog.kt`):

- Dialog title: **"New mind map — choose a workspace"**
- Row of template chips (`WorkspaceTemplates.ALL`, FilterChip, horizontally scrollable)
- **"Project name"** `OutlinedTextField` — prefilled with the chosen template's name, fully editable → *this is the "ability to name the title"*
- **"Category (optional)"** `OutlinedTextField`
- "Create" button — enabled only when name is non-blank → `onCreate(template, title, category)`

## 4. Save + jump — `MapsViewModel.createFromTemplate`

1. Blank-title guard (silent return)
2. `WorkspaceTemplates.createProject(repo, template, title, category)` → inserts project + a root node with the same title
3. Saves `ProjectTemplateEntity` (template id/version, pomodoro presets, detox suggestion)
4. `onCreated(id)` → `MapsScreen` passes `onOpenProject` → **`nav.navigate(Routes.canvas(id))`**

→ After saving the title the user is taken immediately into the brand-new canvas screen of that project — no return to the list. This matches the observed behaviour.

## 5. The canvas — `CanvasScreen` (`ui/canvas/CanvasScreen.kt`, route `canvas/{projectId}`)

This is the "whole new different screen inside the created title":

**Top bar**
- Back arrow → `onBack` (pop back to the dashboard)
- Project title (`project?.title`, fallback "Mind map")

**Toolbar row** (horizontally scrollable icon buttons)
| Icon | Action |
|---|---|
| AccountTree — "Central child" | `vm.addChild(selected.id)` if the selected node is the central root; otherwise Toast "Select the central node first." |
| Add — "Add branch (+)" | `vm.addBranch()` |
| Link — "Connect" | `vm.startConnect(actionNode?.id)` + Toast "Tap another node to connect" |
| SelectAll — "Create summary" | `vm.toggleSummaryMode()` |
| Boundary icon | opens boundary panel for selected/multi-selected nodes |

**Node interaction**
- Node tap → selects it (drives the toolbar actions above)
- Node long-press / action row → "Edit Node" panel (`NodePanel`): rename, timers (`onAddTimer`), detox (`NodeDetoxDialog`), planner link (`onOpenPlanner`), history (`NodeHistoryDialog`)
- Drag → move node (`MindMapLayout` snap + overlap checks)
- Multi-select mode → "N nodes selected" bar with Clear/Done
- Summary mode → "Create Summary" after selecting nodes; edit via "Summary text" dialog
- Relationship mode → tap second node to connect; label via "Connector label" dialog
- Boundary / Connector / Summary side panels + `ProjectStatsDialog` + toolbar-symbols help dialog

**Data layer** — `CanvasViewModel` (`ui/canvas/CanvasViewModel.kt`): nodes flow per project, `addChild(parentId)`, `addBranch()`, connectors, summaries, undo stack; persists via `FocusMapRepository`.

## 6. Variant routes (same dashboard, different destination)

- `composable(Routes.MAPS_PICK)` and `composable(Routes.MAPS_MOVE)` reuse `MapsScreen` but `onOpenProject` → `navigate(Routes.canvasPick(projectId))` ("canvas_pick/{id}") — used by Focus profile setup for pick / move operations instead of opening the canvas directly.

## 7. Flow summary

```
Bottom nav "Maps" (or Home/Focus "Go to maps")
  → MapsScreen (search + project cards + "New mind map" FAB)
      → FAB tap
          → TemplatePickerDialog (choose workspace + NAME + category + Create)
              → MapsViewModel.createFromTemplate
                  → repo.createProject(title) + root node
                      → onCreated(id) → navigate("canvas/{id}")
                          → CanvasScreen (back + title + toolbar + draggable canvas + node/panels/dialogs)
                              → Back arrow → pop to MapsScreen
```

Key files: `ui/Nav.kt`, `ui/FocusMapApp.kt` (routes), `ui/maps/MapsScreen.kt`, `ui/maps/MapsViewModel.kt`, `ui/template/TemplatePickerDialog.kt`, `ui/canvas/CanvasScreen.kt`, `ui/canvas/CanvasViewModel.kt`, `domain/template/WorkspaceTemplates`.