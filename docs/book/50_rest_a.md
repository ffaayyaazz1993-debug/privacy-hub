PART V - THE REST OF THE WORKSPACE

CHAPTER 1 - THE HOME DASHBOARD

WHAT HOME IS FOR

Home is the morning surface. It opens on today's focus number, the count of
sessions completed today, the recent mind maps you were inside, and one "Start
focus" button for the user who wants to begin before deciding anything. It is
the smallest screen in the app and the one seen first every day.

TODAY'S FOCUS

The headline figure is the focus time accumulated today across every running and
completed session. It is a day-level number, deliberately: it answers "did
today happen?" without demanding an interpretation. A zero before noon is
information; a zero at ten at night is a conversation with tomorrow's routine.

SESSIONS COMPLETED

The second figure counts the sessions that finished today. Read together with
the focus number it distinguishes a long day from a productive one: three hours
in two sessions is a different fact from three hours in nine, and the sessions
count is how you tell them apart at a glance.

RECENT MIND MAPS

The recent list is the fastest route back into thinking - the projects you were
last inside, with a "Create a mind map" entry beside them for the days the next
map is the answer. The list is recency-ordered; it is memory, not a filing
system, and it is meant to be.

THE ONE-BUTTON START

"Start focus" starts a focus session without choosing a node first - the
button for "I have ten minutes, just start". The session it creates is not
node-bound, which means it will not attribute to a subject; that is the price of
the one-tap start, and it is the right price most of the time. When the session
needs to belong somewhere, the map is two taps away and the long-press sheet is
waiting.

CHAPTER 2 - ANALYTICS

WHAT IS MEASURED

The analytics tab answers the questions the loop's measure stage generates: how
did time actually distribute, and what is the review system actually retaining.
It reads the same database as the calendar and the maps - there is no separate
tracking to feed - which is why its numbers reconcile with the planner's
statuses.

THE FOCUS FIGURES

Focus totals by type and period, so the answer to "how much of my focus time is
Pomodoro versus stopwatch" is read off rather than remembered. Session history
is listed with its statuses, so the split between completed, stopped, and
skipped is visible as the shape of your discipline, not a mood.

THE REVIEW FIGURES

The review section reports the deck's size, the reviews done, the due count, and
the overdue count; then the retention numbers - remembered, forgotten, and the
recall accuracy that follows from them - and finally the streak of review days
and the average time a review takes. Read together they answer the only
question that matters about studying: not whether you spent the hours, but
whether the material survived.

READING THE NUMBERS HONESTLY

Two habits make analytics useful. First, read the misses before the hits - the
data exists to contradict you. Second, compare weeks, not days: a single day's
focus total is noise, and a single day's accuracy is a smaller sample than it
feels.

CHAPTER 3 - REVIEW AND SPACED REPETITION

THE IDEA

Re-reading feels like learning because recognition is easy. Recall is hard, and
recall is what a test asks for. The review system turns what you learned into
questions and brings them back at intervals chosen by how you answer - near
intervals for what you forgot, longer for what you remembered - so the effort of
recall is spent where the forgetting is.

THE REVIEW SCREEN

The screen opens on the queue: the cards due now, with a start-review button
that begins the session at the daily limit the settings set. During review, the
question appears first - "Reveal answer" is a choice, not a formality - and
afterwards the card is marked Remembered or Forgotten. Hints are available on
the question side and explanations live with the answer.

A session's running counts - cards reviewed, remembered, forgotten - show as you
go, and ending the session records the day. The browse view lists the whole
deck with search across questions and answers, for the days when what you need
is to find one card, not to be quizzed.

WRITING GOOD CARDS

One fact per card, in your own words. A question that needs two answers is two
cards. The source node's summary is the best raw material for cards, because a
summary you wrote yourself is already a recall-shaped sentence.

THE SCHEDULER

Behind the queue, the scheduler computes each card's next due time from the
recall history - remembered cards stretch, forgotten cards shorten - and the
analytics tab reports the aggregate: accuracy, streak, and the average review
time. The system is deliberately boring; its value is entirely in the interval.

CHAPTER 4 - TEMPLATES AND WORKSPACES

WHAT TEMPLATES ARE

A workspace template is a prebuilt starting shape: a project structure with its
suggested nodes, suggested focus profiles with their patterns already tuned, and
suggested sessions to schedule. Templates exist because the first hour of any
new project is the same hour, and repeating it is a tax on the interesting part.

USING A TEMPLATE

The template dashboard lists what each template builds - its nodes, its
suggested session patterns with their durations - and what adopting it will add
: a new project, its node skeleton, and profiles whose configurations you can
keep or adjust. The templates are suggestions, not commitments: after
generation the map is yours to rearrange, and nothing about it is special after
the first edit.

WHEN TO IGNORE THEM

If the subject does not fit the skeleton comfortably, start from an empty map
instead. A half-used template is heavier than a clean canvas, and the point of
a template is to save the first hour, not to prescribe the shape.

CHAPTER 5 - CAPTURE AND EXPORT

CAPTURE

Capture is the app's quick-in channel: a way to record something - a thought, a
snippet, a reference - without deciding where it belongs yet. Unstructured
capture is the honest answer to the friction that kills most systems at the
moment of intake, and the captured item is afterwards attached to a node, a
flashcard, or a reference where it becomes useful.

EXPORT

Export exists so nothing you make is trapped. The app can export its data - the
PDF export for documents, the text exports for the raw material - producing
files you keep, read elsewhere, or hand to someone else. The privacy posture
this implies is the point: the app's data lives on the device, and export is the
door out, not the leash in.

READERS

The reader activity opens documents inside the app, so reading and mapping can
happen in one place. What you read can become a node, a flashcard, or a
reference without leaving the flow.

CHAPTER 6 - SETTINGS, PRIVACY, AND THE APP'S PROMISES

WHAT SETTINGS HOLDS

Settings carries the app-wide switches, the detox settings entry point, and the
permission states. It is a small screen on purpose: the app's configurability
lives in its features - profiles, routines, links - not in a wall of preferences.

THE PRIVACY POSTURE

Three claims, kept deliberately narrow. Detox observes the foreground app's
identity to enforce blocks and reads no screen content of any app. The app's
own data lives in its local database, with no account and no default sync. And
export means the data leaves whenever you want, in formats that outlive the
app. Every feature above was built to fit inside these three claims; where a
feature could not fit - reading message bodies, for instance - it was not built.

NOTIFICATIONS AND FOREGROUND BEHAVIOUR

Timers live in a foreground service with a notification, because a timer that
the system can quietly kill is worse than no timer. Notification permission is
requested at the first Start, and the running timer's controls live in the
shade where a lock screen can usually reach them.