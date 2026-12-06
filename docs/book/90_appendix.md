APPENDIX A - TWO VARIANTS OF ONE APP

THE PERSONAL BUILD

The app you use every day is the personal build, running under the app name
FocusMap. Its data is the real data: your maps, your sessions, your decks. Its
stability matters more than its features, which is why every change lands here
only after passing elsewhere.

THE FAST-FORWARD BUILD

Alongside it ships a second identity, FocusMap FF, installable at the same time
on the same device because it carries its own application identity and its own
storage. Its purpose is testing: a place where sessions, locks, and routines can
be pushed hard without touching a single number in the personal app. The two
builds share identical features and interface - the FF variant differs in name,
icon, and data, nothing else.

What this scale enables: try the risky workflow - a month of routines
compressed, every planner gesture, every toll - on the FF copy, where a wrecked
database costs nothing. The personal build receives only what survived that.

HOW TESTING SHAPES THIS BOOK

The features, flows, and statuses described in this book were each walked on a
real device, on both variants, using the same gestures a person makes: launch,
tap, long-press, swipe, read the screen, tap again. Where a walk exposed
friction - chips that overflowed off a phone screen, a dropdown whose values
wrapped mid-word, a calendar row that flipped to completed on the wrong day -
the fix was made and the book describes the result. Where a walk exposed a limit
that remains - the planner-started timer's dashboard absence, the reminder
scheduling's storage without firing - the book says so instead of promising.

APPENDIX B - GLOSSARY

ASCENT - a timer that counts up from zero without a target; the open-ended mode.

DESCENT - a timer that counts down from a target and completes at zero.

NODE - a single titled element of a mind map; the unit that focus time, review
cards, and detox links attach to.

BOUNDARY - a labelled box drawn around a set of nodes, grouping without moving.

TOLL - the small cost a blocked app must pay to open during an active lock:
a breath, a recall, or a map recall.

PASS - the timed window granted by a completed toll, during which one blocked
app opens.

ROUTINE - a repeating schedule that generates planned sessions into the
calendar.

PLANNED SESSION - a calendar entry whose lifecycle - PLANNED, RUNNING,
COMPLETED, MISSED, RESCHEDULED - tracks real follow-through.

FSRS - the spaced-repetition scheme behind the review queue, scheduling the next
review by recall history.

USAGE ACCESS - the system permission by which detox identifies the foreground
app by name only, with no content read.

APPENDIX C - WHEN THINGS GO WRONG

A complete index of the failure modes named in each part, in one place:

The timer looks frozen in the background - battery optimisation killed the
foreground service; exempt the app and start a fresh session.

The blocked app opens without a tollgate - no lock is actually active; check
the profile card state, the schedule, and the linked timer.

The planner row will not turn green - the linked focus session is still
running; completion, not start, does the flip.

The dropdowns or chips look wrong at a large font - the layout was rebuilt for
that case; if a control is unreachable, rotate to landscape or report it.

The map lost its place - fit-to-screen; then search for the lost node by title.

A deleted planned session - the undo window is short; re-create from the day
view.

APPENDIX D - COLOPHON

This book was written from the app's actual behaviour, verified on device across
both variants. It describes FocusMap as it is: a workspace for people who need
their attention defended and their progress measured, built around the loop of
think, organise, focus, execute, measure, and review. Where the app ends - its
limits, its known gaps, its honest unfinished parts - the book ends with it,
because a manual that promises more than the software delivers is not a manual.

If you read this far, you have the whole loop: the map to think with, the node
to focus on, the shield to hold the world back, the calendar to keep the week
honest, and the numbers to keep you honest with yourself. Now go long-press a
node.