APPENDIX C - DEVELOPMENT LOG

Every development prompt is recorded here in the order it arrived: the
prompt exactly as given, what was changed in the app, and how the
result works, drawn as a flow. Entries are coded by section - FO for
Focus, MM for Mind Map - then PT for prompt, with the date the prompt
arrived, as HH.MM.SS on DD.MM.YYYY.

FO - FOCUS SECTION

FO.PT/001.10.56.56.07.12.2026

Prompt:
"ab Pomodoro counter is separated from timer mode and it is dependent
on ascent and descent."

Changes:
- Timer Mode box reduced to Ascent | Descent. Pomodoro is no longer a
  mode in that box; it is a count that multiplies whichever mode is
  selected.
- The Pomodoro count row (1-8) is always visible, in both modes.
- Focus minutes apply in Ascent too (previously greyed out): in Ascent
  it is the length one chained block will run.
- Count 1 = one plain Ascent or Descent session. Count above 1 chains
  focus blocks with 5-minute breaks into one cycling Pomodoro session
  (Ascent + Focus 25 + count 3 = one 85-minute session).
- The sheet now remembers its last setup (mode, minutes, count,
  shield), so reopening does not reset to Descent - the "options
  disappeared" problem.

How it works:
    Timer Mode: Ascent | Descent
            |
            v
    Pomodoro count row (always shown, multiplies the mode)
            |
     +------+------+
     |             |
   count = 1    count > 1
     |             |
     v             v
  plain        chained POMODORO
  Ascent /     session (blocks +
  Descent      5-min breaks)
    (sheet prefs persist: last setup reopens as-is)

FO.PT/002.12.18.43.07.12.2026

Prompt:
"main dekh pa raha hoon ki FocusMap related teen app hain: ek personal
usage wala aur do testing wale. ek baar dekh ke confirm karo."
"Focus Map Personal wala jo icon hai, wahi Focus Map FF wale ke do app
nazar aa rahe hain, jismein ek app ka icon, jo ki FF Focus FF ka icon,
Focus Map personal wale ka dikh raha hai."

Changes: none (diagnosis only). Verified on the device: only two
packages exist - the personal build and the FF test build. The third
icon on the home screen was a stale shortcut carrying the test app's
old cached icon; the test build itself already ships a distinct
orange chevron icon (confirmed inside the installed APK).

How it works:
    home screen shows 3 icons
            |
            v
    pm list packages --> 2 apps only
            |
            v
    3rd icon = stale shortcut (cached old icon)
            |
            v
    remove the duplicate shortcut -> Personal (navy) + FF (orange)

FO.PT/003.12.47.06.07.12.2026

Prompt:
"jo humne Pomodoro count banaya tha, feature, ab usko kya karo ki
focus section ke andar, focus profile ke andar, usko apply karo.
Actually Pomodoro counter ka function yeh hai ki, for example, agar
user ne timer mode mein ascent feature activate karke focus mode pe
jaake timer on kiya, timer on karne ke baad 0 se start hoke, agar timer
25 minutes ko pahuncha. 25 minutes pe pahunchne par Pomodoro counter
ka kaam yeh hai ki wo lagataar, for every 25 minutes cycle aur
interval, usko count karke, jo + floating wala button hai, wahan ek
history provide kare. jo aisa ho ki finished 1 Pomodoro: agar user ne
25 minutes se leke 50 minutes, 50 minutes ko pahunch gaya, to 2
Pomodoros completed. isi tarah hona chahiye."

Changes:
- A running session now counts its own finished blocks: every full
  focus block of elapsed time records one finished Pomodoro (25 min
  done = 1 finished, 50 min = 2 finished), persisted per session in a
  new pomodoro_marks table (unique per session + block, so restarts
  never double-record).
- The monitor's existing 1-second tick evaluates each running session
  against its block length (the configured focus length).
- The dashboard's running-session card shows the count line ("2
  Pomodoros finished"), and the floating + button wears the same count
  as a badge - the history lives where the user works.
- Scope correction received mid-work ("node sheet pe kaam karne ki
  zarurat nahi, sirf focus section focus profile ke andar"): the
  counter was built for the focus profile/dashboard only.

How it works:
    session running (Ascent from 0, or Descent)
            |
            v   every 1s tick
    elapsed / block length = finished blocks
            |
     new block crossed? -- no --> keep waiting
            | yes
            v
    pomodoro_marks row written (session, block #, time)
            |
            v
    dashboard card line "N Pomodoros finished"
    + FAB badge shows N

FO.PT/004.12.54.13.07.12.2026

Prompt:
"maine is 'active timers' wale window ko completely delete kar dene ke
liye bola tha. abhi bhi ye kyun chal raha hai?"

Changes:
- The separate Active timers screen is deleted outright: the screen
  file, its navigation route, and every entry point to it (Home,
  Focus dashboard, canvas, node sheet).
- Running timers are managed where they belong: inside the focus
  profile rows on the dashboard, and the dashboard session card whose
  dismiss stops the session.

How it works:
    before: sheet / dashboard / canvas --> Active timers window
            |
    after:  all entry points removed, route deleted
            |
            v
    dashboard profile rows + session card
    (Start / Pause / Resume / Stop live there)

FO.PT/005.13.27.04.07.12.2026

Prompt:
"Pomodoro counter develop karo bhai, focus profile pe."
(with the standing instruction: both Ascent and Descent modes, on the
Focus tab)

Changes:
- Verified on the device from real focus profiles: an Ascent profile
  session carries workSeconds 1500 (block = the profile's focus
  length) and an open stopwatch; a Descent profile session carries the
  same block length against its countdown. The counter ticks in both.
- Completion now also writes the final blocks: a Descent session that
  ends exactly on a block boundary completes between two monitor
  ticks, so complete() records the same marks from the actual
  duration (idempotent with the live ticks).
- The profile screen itself carries the counter line under the dial
  while its session runs - visible whichever Focus surface is open.

How it works:
    profile start (Ascent or Descent)
            |
            v
    config workSeconds = focus length (the block)
            |
     +------+------+
     |             |
   Ascent       Descent
  ticks live   ticks live, and the
  at 25/50m    final block is written
               by complete() at the end
            |
            v
    card line + FAB badge + profile-screen line

FO.PT/006.13.45.28.07.12.2026

Prompt:
"Focus profile ke andar dialer ke neeche jo detox button hai, wo sirf
when completely new profile pe hi kaam karta hai... Once you start the
timer, the Detox button doesn't respond. to humein pehle, start hone
ke baad bhi Detox button ko functioning rakho, wo on ho sake, aur
Start, Restart, Pause, aur Resume, in sab buttons, yaani ki dono ko
independent rakho. Whether it is Resume, Pause, whether you Start or
Restart, it doesn't matter. Detox profile should work independent of
these buttons."

Changes:
- The detox row under the dial is no longer locked while a timer runs.
  The toggle pill and the profile picker stay live controls at all
  times.
- Toggling on (or re-picking the profile) mid-session writes the choice
  into the session config at once and activates the block immediately:
  for Ascent until the session stops, for countdown modes for the time
  remaining.
- Toggling off releases the block immediately, even from PAUSED.
- None of this touches Start, Restart, Pause or Resume: the timer's
  own state machine is unchanged, and the detox link lives beside it.
  Verified on the device: ON mid-run produced an ACTIVE block, OFF
  released it while the timer kept running.

How it works:
    session running, user toggles Detox
            |
      +-----+-----+
      |           |
     ON          OFF
      |           |
      v           v
    config    config updated,
    updated + block released
    block     (timer untouched)
    activated
      |
      v
    Start/Pause/Resume state unchanged throughout

FO.PT/007.18.52.47.07.12.2026

Prompt:
"Number one, focus inside the focus profile. Ascent mode, user starts
the timer without switching the detox button - the timer still starts
and runs. Second: Ascent running, after 5 minutes elapsed the user
switches detox on with a 25-minute profile - the timer is the master
clock, so detox blocks only 20 minutes (25 minus elapsed). Switch at
10 minutes gives 15, at 20 minutes gives 5. Third: Ascent running,
after 5 minutes the user pauses and switches detox on (25-minute
profile) - profile is selected, detox stays on for 20 minutes, and on
Resume the dialer resumes normally."

Changes:
- Case 1 (start with detox OFF): no block arms at all. Both start
  paths and Restart now activate detox only when the user actually
  switched it on (profile toggle or sheet shield choice); the old
  silent fallback to node/project/default resolution at start is
  gone - an unasked-for block can no longer appear.
- Case 2 (switch on mid-run): the timer is the master clock. The
  activation end is aligned to (session effective start + profile
  duration), pause-aware, so switching on at elapsed E of a P-minute
  profile blocks for P - E minutes. If E already exceeds P, the toggle
  is recorded but no block arms.
- Case 3 (switch on while paused): the same alignment uses the frozen
  elapsed, so paused time never consumes the block; the activation
  starts suspended (PAUSED) and Resume restores it through the normal
  pause behaviour. All three verified on the device (5-minute profile:
  endsAt minus session start = exactly 300s when toggled at ~65s;
  pause excluded 23s).
- Bug found and fixed while verifying: Resume never actually restored
  a paused block (the lookup only saw ACTIVE rows, so PAUSED-to-ACTIVE
  was dead code). Pause/resume lookup now sees the latest row in any
  status; release and live-toggle paths were fixed the same way.

How it works:
    Start (detox OFF)        Start (detox ON)
          |                        |
          v                        v
    timer runs, no block     block armed for profile length
          |
    +-----+--------------+----------------+
    |                    |                |
  ON while running   ON/ OFF while     (any time)
    |                paused                 |
    v                    v                  v
  endsAt = start + P   same end,        Resume ->
  (blocks P-E mins)    starts PAUSED    ACTIVE again

FO.PT/008.21.09.30.07.12.2026

Prompt:
"Focus profile ke andar: Ascent start, detox ON + profile select,
5 minutes blocking worked (Calendar locked). But on returning to the
Branch 2 focus profile, the detox button shows automatically OFF -
yet the block still works. Switching it ON again and opening
Calendar: detox no longer blocks."

Changes:
- Root cause: the toggle state was loaded from the saved profile
  template (still detox off), not from the running session. Re-entry
  showed OFF while the block was live; flipping it on passed a null
  profile id, which re-resolved through the fallback chain to a
  DIFFERENT detox profile and silently unblocked the chosen apps.
- The screen now syncs the toggle from the running session: the live
  activation's profile when one is guarding, otherwise the session's
  own stored choice.
- setSessionDetox falls back to the session's stored profile when
  called with null, so a missing argument can never rebind a session
  to a guessed profile mid-run.
- Verified on device (FF): enable mid-run, leave and re-enter (toggle
  now correctly shows on), toggle off/on again (still the same
  profile in the database), Calendar still Toll-Gated after a 12s
  background gap. Same build installed on the personal app, guard
  card reading On there too.

How it works:
    session running, detox ON (profile P)
          |
    leave screen, come back
          |
    toggle now syncs from LIVE session (was: from template -> OFF)
          |
    toggle OFF -> ON again
          |
    still profile P (was: null -> guessed profile -> unblocked)
