PART I - FOCUS

CHAPTER 1 - THE FOCUS DASHBOARD

WHAT THE DASHBOARD IS FOR

The Focus tab is where running time lives. It answers three questions at a
glance: what is running right now, what can I start in one tap, and what did I
finish recently. It is deliberately not a configuration centre - the long-
press sheet on a node handles configuration - because the person opening this
tab usually wants to start or resume something, not tune it.

THE THREE REGIONS

The dashboard has a search field at the top for filtering your focus profiles by
name, a list of session cards in the middle, and controls attached to each
running card. A card shows the timer's name, its state, and the elapsed or
remaining time. State matters: a card marked RUNNING is counting right now; one
marked PAUSED is suspended and will resume from where it stopped; one marked
STOPPED or COMPLETED belongs to your log.

Each running card carries Restart and Complete controls. Restart discards
elapsed time and starts the same timer fresh - useful when you have been "on
the clock" but not actually working. Complete ends the timer now and banks the
time it has so far, marking the session done.

SEARCHING PROFILES

The search field filters the profile list as you type. With a handful of
profiles this is a convenience; once you have one profile per mind-map branch -
which the node-first workflow naturally produces - it becomes the fastest way
to reach the right timer. The list updates as you type; tapping a result opens
that timer's screen.

THE SAVED-POMODORO SECTION

Below the live cards, the dashboard lists saved activities and recent history:
the Pomodoro configurations you have kept, and the sessions you have completed.
This is where you go when you want to start something you ran before rather
than configure something new.

WHAT THE DASHBOARD DOES NOT SHOW

The dashboard does not show your detox locks, and it does not show planner
sessions. Those live in their own tabs. This separation is intentional: the
Focus tab is for time, the Detox tab is for blocking, and the Planner tab is for
the plan. They share data - a planner session started from the calendar appears
here as a running card - but each tab keeps one job.

CHAPTER 2 - TIMER MODES

ASCENT AND DESCENT

The app names its two timer modes after their shape. Ascent counts up from
zero, like a stopwatch: you start it, you work, you stop it, and the number it
banks is the time you actually spent. Descent counts down from a target: you
set 25 minutes, press start, and the timer runs to zero and completes itself.

Neither mode is better; they answer different questions. Ascent answers "how
long did that really take?" - the honest answer for reading, debugging, and
creative work, where the work ends when it is done, not when a bell rings.
Descent answers "can I hold this block?" - the better tool for exam
preparation, writing, and any task whose value is in the sustained stretch.

The rule of thumb the app's defaults assume: choose Descent when the task fits
a known block, Ascent when the task is open-ended. When in doubt, Ascent - a
stopwatch has never once interrupted good work.

THE FIVE ENGINE TYPES

Underneath the Ascent/Descent choice sit five timer types that the engine
actually runs.

STOPWATCH - counts up without a target. This is Ascent. It runs until you stop
it; it will complete when you end it, and the time banked is real elapsed work
time minus pauses.

COUNTDOWN - counts down from a duration and completes itself at zero. This is
Descent. Durations come as chips - 1, 5, 10, 15, 25, 30, 45, 60, 90 minutes -
plus a custom minute field for anything in between.

POMODORO - alternates focus and short-break blocks: 25/5, 50/10, and 90/15 are
the presets, with focus and break minutes adjustable. When a focus block ends,
the break begins; when the break ends, the next focus block begins. The
dashboard label tells you which phase you are in - Focus or Short break - so
you are never guessing whether the bell is permission to stop or permission to
scroll.

INTERVAL - the heavy-duty pattern: work minutes, rest minutes, and a round
count. Ten minutes of work, two of rest, for eight rounds, is a session; the
timer walks you through every segment and remembers where it is. This is the
mode for physical training, long memorisation drills, and any work that comes
in waves.

CUSTOM - a saved configuration. Once you have tuned a pattern - a special
Pomodoro ratio, an interval shape, a countdown length - you can save it as a
named configuration and reuse it later without re-entering the numbers.

WHAT THE MODE CHANGES

The mode changes three things: what the timer displays, what completes it, and
what detox expects. A countdown can complete itself; a stopwatch cannot, because
it does not know when your work is done. An interval completes one segment at a
time. And detox blocks stay in place for the whole running session regardless of
mode - the shield does not lift between Pomodoro blocks, because the break is
part of the plan, not a gap in it.

A note from real use: the mode you pick at the start sticks for the whole
session. Cannot switch a running stopwatch into a countdown halfway through -
if that happens, complete the session and start the timer you actually wanted.
The split cost is real, and knowing it is part of choosing honestly at the start.

CHAPTER 3 - STARTING FOCUS FROM A NODE

THE LONG-PRESS SHEET

The primary way to start focus in FocusMap is not the Focus tab - it is the
mind map. Long-press any node on the canvas and a compact sheet slides up with
three dropdowns in a single row: Priority, Timer Mode, and Focus.

The long-press sheet opens with a short header showing which node you are starting on
("Working on", its title, and the project it belongs to), because starting a
timer against the wrong node is the easiest mistake in the app to make and the
hardest to notice afterwards.

Below the three dropdowns sits the Shield row - the detox profile this session
will run under. The app can attach a block to the same subject from two
directions at once: the focus profile's own link, stored on the profile, and the
node's own binding, which the auto chain consults only when no explicit choice
exists. Started silently in the past, that coincidence now announces itself. The
row names what Auto would actually pick - the node's binding first, then its
project, then the default - and offers Auto, None, or any single profile. None
bypasses the whole chain: a picked None must not leave a block. The choice rides
in the session's configuration, so a timer started here and the same timer
started from the profile screen obey their own attachments instead of arguing.

Priority carries the node's own priority - None, Low, Medium, High - and
selecting one writes it to the node when you start. Timer Mode keeps the two
shapes the dashboard already knows: Ascent counts up from zero, Descent counts
down the Focus length. Focus sets the length in either mode; in Ascent it is the
length one block will run when the count above 1 chains them, and a plain single
Ascent still counts up until you stop it.

The Pomodoro count below is not a third mode - it multiplies whichever mode is
selected. One is a plain Ascent or Descent session. Above one, the focus length
repeats with five-minute breaks between, and the two shapes collapse into one
cycling pomodoro session: an Ascent with Focus 25 and a count of three runs
seventy-five minutes of work plus ten of breaks as a single session, whose
summary line reads "3 x 25 min focus with 5 min breaks - ends 85 min from
start" because chaining cycles by hand is where people lose the arithmetic. The
count is always visible, not hidden behind a mode choice, and the sheet reopens
at whatever was configured last, so the Pomodoro options you set yesterday are
still there today.

WHY THERE IS NO NAME FIELD

Earlier versions asked you to name the session there, then choose a type from a
row of chips, then pick from presets, then save configurations. Every one of
those controls served a user who was configuring rather than starting. The
current sheet drops all of them: the session is named automatically from the
node and the mode - "Branch 1 - Ascent" - because the name exists for the log,
not for you, and you already know what you are working on.

THE START BUTTON

"Start Timer" is the only green-lit action in the sheet. Pressing it writes the
node's priority if you changed it, creates the session bound to the node, and
starts the foreground service that keeps the timer honest when the app is
backgrounded. The sheet closes, and the timer appears in the notification shade
and on the Focus dashboard.

ONE TAP, NOT TWO

The design goal of the sheet is that the common case is one decision and one
tap: open the sheet, check that the mode and minutes are what you want (they
remember your last choice), press Start. Priority defaults to the node's
existing value, so even the first dropdown usually needs no touch. For the
evening user, starting focus on a node is a two-gesture action from anywhere in
the app: navigate to the map, long-press the node.

WHAT GETS RECORDED

When a session starts this way, it is permanently linked to the node. That link
is what makes analytics meaningful later: time is attributed to a subject, not
to a generic "session". It is also what lets the planner flip a planned session
to COMPLETED when its focus session finishes, and what lets review surface the
node you have quietly neglected.