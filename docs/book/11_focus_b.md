CHAPTER 4 - RUNNING, PAUSING, AND COMPLETING

THE NOTIFICATION IS THE COCKPIT

While a timer runs, its home is the notification shade. The notification shows
the timer's name, the time - counting up or down - and the controls that make
sense for the current state. For an Ascent stopwatch you can pause and stop. For
a Descent countdown you can pause and stop. For an interval or Pomodoro you can
pause and skip the current segment.

This matters because of how work actually goes. You start a session, the phone
goes in your pocket, and an hour later you need to end it without unlocking,
finding the app, and navigating. The notification is the fastest path back to
control, and on a lock screen the timer controls are usually available without
unlocking.

PAUSE AND RESUME

Pause suspends the timer and remembers where it was. The clock stops accruing
time - this is the crucial property - and the session keeps the identity, the
node link, and the phase it was in. Resume picks up from the paused moment, not
from the original start.

Pause is also honest accounting. The elapsed time reported for a session is
working time, not wall-clock time, because paused minutes do not count. Whether
that honesty ever cost anyone a grade is a question for the user's conscience,
not the app's.

A pause event on a Pomodoro profile is additionally written into that profile's
own statistics as an elapsed record, so you can see afterwards how often the
block was interrupted. The map of your interruptions is often more useful than
the map of your successes.

RESTART

Restart abandons the current run and starts the same timer from zero. Use it
when you have been technically running but practically daydreaming - the
honesty property again. Restart is on the dashboard card, one tap, and it does
not ask for confirmation because its cost is small and its hesitation is worse.

COMPLETE

Complete ends the session now and banks the elapsed time. A countdown that
reaches zero completes itself, and its banked time equals its planned duration -
that is what "ran to end" means in the app's statistics, and natural
completions are recorded differently from early ones.

When a session completes, three things happen beyond the log entry. The node
it belonged to accrues its focus seconds. A planned session linked to it flips
from PLANNED to COMPLETED, if one was waiting. And any linked detox releases
its grip, if that timer was the only thing holding the lock.

SKIP

Interval and Pomodoro sessions carry a skip control, which ends the current
segment early and moves to the next. Skipping is not failure - it is how you
tighten a session that has drifted, and the app records it as SKIPPED so your
logs tell the truth about how the session actually ran.

THE THREE WAYS A SESSION CAN END

Every session ends as COMPLETED, STOPPED, or SKIPPED, and the difference shows
up in your statistics for as long as the data lives. Completed means the block
was honoured - either it ran to zero or you ended it deliberately. Stopped means
you quit a running timer with time planned. Skipped means a segment within a
larger structure was cut short. None of these is shameful; all of them are
informative.

CHAPTER 5 - MULTIPLE TIMERS

WHY MULTIPLE TIMERS EXIST

Sometimes you are running two clocks at once: a 25-minute Descent for the essay
you are writing, and a stopwatch for the total evening's study. Or you are
reviewing flashcards on a five-minute countdown while an attendance-style
interval for your practical work keeps its own count. The app allows any number
of independent timers to run at the same time, each with its own name, state,
and notification controls.

The trade-off is visible in the notification shade: two running timers mean two
notifications, and the discipline of finishing what you started is entirely
yours. The app does not police focus; it records it.

THE ACTIVE-TIMERS WARNING

Because multiple timers are allowed, they can also be started by accident. When
you open the start sheet on a node that already has a running or paused timer, a
warning card appears at the top of the sheet: the count of active timers on that
node, and a line stating that starting here adds another independent timer. A
button in the card jumps to the existing timers so you can check before
duplicating.

This warning exists because of how the app was actually used in testing: a
long-press that arrived during an active session produced a second session
against the same node, splitting the statistics and confusing the planner's
completion flip. If you see the card, read it.

LINKED TIMERS AND DETOX

When a timer is linked to a detox profile - through the profile's link setting -
the detox shield stays raised for the whole life of that timer. With several
timers running, the shield survives until the last linked timer ends, not the
first. The rule is protective by design: a break between timers should not
become an accidental gap in the wall.

CHAPTER 6 - FOCUS PROFILES AND LINKING

WHAT A PROFILE IS

A focus profile is a saved timer identity: a name, a timer type, and the
configuration that goes with it. Profiles appear in the Focus dashboard's list
and in its search results, and they are the thing you return to when the same
kind of session happens repeatedly.

Profiles are created naturally by the node-first workflow - every node you run
a timer on gains a profile for it - or explicitly through the Timers screen,
where you can name a timer, pick its type, and set its parameters before ever
running it.

EDITING AND DELETING

Tapping a profile on the dashboard opens its edit screen. From there you can
adjust the parameters and save, keeping the numbers on that profile for next
time, or delete the profile outright. Deleting asks for confirmation and says
plainly that the profile and its saved settings will be removed - and it means
exactly that; the history of sessions you ran under it stays where it is.

LINKING A PROFILE TO ANOTHER

The Timers screen offers Link focus profile: the ability to tie one profile's
configuration to another so settings travel together. Unlink reverses it. This
exists for the evening user who runs the same session shape across several
subjects and wants a change in one place to appear in the others.

KNOWN LIMIT

A timer started from the planner's detail sheet runs as an independent session
and does not currently appear as a card on the Focus dashboard while running -
you will find it in the notification shade and in history. The app knows about
this gap; until it closes, use the node sheet when you want dashboard presence.