CHAPTER 4 - WHEN LOCKS RUN

THREE WAYS A LOCK BECOMES ACTIVE

A lock runs in exactly three situations, and knowing which one you are in tells
you exactly what will end it.

A STANDALONE LOCK runs when you start it from the profile. It ends when its
duration completes, or when you end it. Nothing else in the app can end or
extend it.

A TIMER-LINKED LOCK runs because a linked focus timer is running. The shield
stays raised for the whole life of the timer - pauses included, because a pause
is a pause of the work, not an end of the session - and lifts when that timer
completes. If several linked timers run, the shield survives until the last of
them ends; a gap between two timers is not a gap in the wall.

A NODE-LINKED LOCK runs because the node bound to it is the subject of an
active session. The planner's "Start focus now" and the node's long-press sheet
both produce node-linked sessions, and the node's detox binding raises its own
shield.

WHAT HAPPENS WHEN A LOCK RUNS

While a lock is active, the profile's apps do not open. Instead the app shows
the tollgate - the interruption screen described in the next chapter - which
offers the blocked app's name, a short line about the active session, and the
choices: pass a toll, or go back. The blocked app's identity is all the shield
ever knows; nothing about what you were doing inside it is visible to the
blocker.

A lock running is visible in the notification shade, in the profile card's
state, and in the live countdown on the profile screen. Ending early is always
available through "End now" - the app does not make the exit expensive, because
an app that traps you is an app you uninstall.

THE ENDING

A lock that completes on its own lifts the shield immediately and writes to the
log: one more run, the minutes added to the total. A lock ended early writes
the minutes it actually held. The log is the record either way, and it is the
number worth looking at after a month - not the number of locks you meant to
run.

CHAPTER 5 - THE TOLLGATE

WHAT THE TOLLGATE IS FOR

A blocker with no exit is a blocker you disable. The tollgate is the exit, and
it is deliberately shaped like a gate rather than a wall: you may pass, but
passing costs something small and universal - a breath, a recall, a look at
your own map - which is exactly the size of friction that kills the impulse
without killing the app.

When you open a blocked app during a lock, the gate appears: the blocked app's
name, a line stating that it is blocked during your focus session, and a choice
of tolls. Choosing a toll and completing it grants a timed pass - the gate says
how many minutes - during which that app opens normally. When the pass expires,
the gate returns.

THE THREE TOLLS

BREATH TOLL - a thirty-second breathing ring. The slowest possible way to spend
half a minute, and the most effective. Most blocked-app opens are reflexes, and
a reflex does not survive thirty seconds of watching a ring breathe. The toll
exists because the impulse is usually gone by the time the ring finishes.

RECALL TOLL - answer one due flashcard from your own deck. The passage costs a
question you needed to review anyway, which makes the toll useful twice: it
interrupts the impulse, and it schedules the interruption as learning. The flash
card appears, you answer it, the pass grants.

MAP TOLL - recall one node from your active project: its title against its
description, the subject's structure pulled up from memory before the subject's
distraction is allowed in. It is the same move as the recall toll, one level up
- where the recall toll tests a fact, the map toll tests the shape.

CHOOSING A TOLL

Any of the three grants the same pass length; the choice is about what kind of
pause you need. The breath toll when you need to slow down. The recall toll when
your deck is due anyway and you feel Efficient. The map toll when you have been
away from the subject too long to remember why it matters. All three work by the
same mechanism - they insert a small, honest cost between the impulse and the
act.

PASSES AND THEIR LEDGER

Every granted pass is recorded as a TollPass with its length and the toll that
bought it; every toll attempt, granted or abandoned, leaves a TollEvent. The
ledger exists for one reason: at the end of the month, "I passed the gate
nineteen times" is a more useful sentence than "I worked hard", and it is
arguably the single most honest number the app produces about anyone.

HONESTY ABOUT LIMITS

The tollgate is gatekeeping by consent. A user determined to reach a blocked
app can end the lock from the profile screen in two taps, and the app records
that too. What the gate changes is the default: the path of least resistance
through a running lock is back to work, and the alternatives all leave records.

CHAPTER 6 - RULES, SCHEDULES, AND SETTINGS

WEB RULES

App blocking catches apps; much of real distraction now lives in a browser. The
web rules feature extends the shield to domains you name, so a lock configured
for an exam can hold the news sites and forums as well as the apps. The rules
are explicit domains, not a general filter - the app blocks what you wrote down,
not what it guessed.

GLOBAL APPS

Global apps are the apps blocked by every lock regardless of profile: the small
set you never want reachable during any focus period. Keeping this list short
and honest is the whole discipline; a global list that blocks your phone app
during a work lock is a lock you will end.

SCHEDULES

A schedule is a standing arrangement - days and a time window - inside which a
profile's locks apply. Schedules make the shield anticipatory rather than
reactive: the lock is ready before the impulse arrives, which is when a shield
is worth having. The schedule is set on the profile's own settings screen, the
same place its week grid and duration live.

DETOX SETTINGS

The settings screen for detox - reachable from Settings via "Open detox
settings" - holds the global behaviour of the shield: which service permissions
are in place, how blocking interacts with the rest of the app, and the privacy-
critical choices. The privacy posture is fixed and stated in the app: the
foreground app's identity only, no content, ever.

CHAPTER 7 - DETOX PATTERNS

THE EXAM PATTERN

An exam profile blocks everything except the calculator and the offline
materials, runs every day for the last two weeks, and pairs with a planner
routine that schedules Descent blocks against the weakest nodes. The toll is
left on breath, because during exam season every pass should cost a pause. The
lock's log after two weeks - runs, minutes held, passes bought - is a better
record of preparation than any self-report written at the time.

THE WORKDAY PATTERN

A work profile blocks the feeds but not the mail, runs on weekdays during work
hours on a schedule, and ties to linked focus timers so the shield rises with
the block rather than with the clock. Passes are permitted and expected here -
some messages are genuinely urgent - and the ledger keeps them visible.

THE WIND-DOWN PATTERN

A night profile blocks the browser after a set hour for a fixed duration, with
the duration set long enough to cover the sleep-onset window and the phone
within arm's reach. Its toll is map, on the theory that the last thing before
sleep should be recall of something you want to keep.

CHAPTER 8 - DETOX TROUBLESHOOTING

BLOCKED APP OPENS ANYWAY

The usual cause is that no lock is actually running - the profile is idle, its
schedule does not cover now, or its linked timer ended. Check the profile card
state and the live countdown first. If a lock is definitely running and the app
still opens, the shield's service may have been killed by the system; check that
the app is exempt from the phone's battery optimisation.

THE TOLLGATE DOES NOT APPEAR

The gate appears when a lock is active and a blocked app comes to the
foreground. If the app opens without the gate, again, no lock was active at
that moment. The third possibility is that the app is not in the profile's set -
blocking is per selected apps by design, so verify the set in the app picker.

USAGE ACCESS WAS DECLINED

Detox cannot see the foreground app's identity without usage access, and a
declined permission means the shield cannot function at all. The onboarding
screen and the settings both return to the system permission page; grant it,
and the shield works from the next lock.

THE LOCK ENDED EARLIER THAN EXPECTED

Ending early is always possible through "End now", and early endings are among
the most common events in any lock log. Check the log for the early end - if
you did not end it, the timer-linked parent may have completed, which lifts the
shield by design.