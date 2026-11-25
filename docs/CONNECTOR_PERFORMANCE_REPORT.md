# CONNECTOR PERFORMANCE REPORT

## Implementation notes
- Connector paths are computed from current node rectangles on each canvas draw; no
  database queries happen inside pointer movement or drawing.
- `CanvasViewModel` holds one StateFlow per project; creation/editing writes only the
  affected connector row.
- Hit-testing uses sampled polyline distance and runs only on pointer down, not on every frame.
- Off-screen connectors are skipped via a cheap bounds overlap check.

## Known cost
- Paths are reallocated every recomposition/draw frame; no cache keyed by
  (connector id, endpoint positions, scale, offset) is implemented yet. With hundreds of
  connectors this can add avoidable allocation pressure.
- Auto layout and node dragging still recompute each affected connector's endpoints; this
  is O(connectors) per frame and acceptable for typical maps but unmeasured at 500 nodes.

## Verification status
- Builds and unit tests pass; no measured regression on the device for small maps.
- 50/100/250/500-node and many-connector stress tests were NOT executed. This is an
  explicit remaining limitation, not a claimed pass.
