# Lift Log for Android: build spec

This is the source of truth for the app. Read all of it before writing code. When this spec and
`reference/lift-log.html` disagree, this spec wins. When something isn't covered, follow how
`reference/lift-log.html` behaves, and if that doesn't cover it either, stop and ask.

## 1. What the app is

A gym logger for one lifter at a time. The user brings a training plan (usually a research
report or a coach's program). An LLM converts it into a strict JSON plan (`liftplan/1`, section 3).
The user pastes that JSON into the app, and the app runs the plan: what to do next, what weight,
how many reps, the rest timer between sets, and progress over time.

The screens and features are fixed. A plan only fills them in. A plan never contains code,
layout or logic, only values from the vocabulary in section 3.

The working prototype is `reference/lift-log.html`: a single web page with the same features,
built and tested over several weeks of real use. Port its behaviour, not its code style.

**The one thing the web version can't do, and the reason this app exists:** a rest timer that
rings reliably with the screen off, in silent mode, with the app in the background or swiped
away.

### Not in v1
- iPhone (but keep the shared logic in a Kotlin Multiplatform module so it can come later)
- Servers, accounts of our own, ads, analytics. (Since DECISIONS P87 the user can sign in with Google to
  back up and sync through their own Google Drive: 5.2. Nothing else uses the internet.)
- Calling an LLM from inside the app (the user copies a prompt out and pastes JSON back)
- Units other than kg
- Social features

## 2. Stack and architecture

- Kotlin, Jetpack Compose (Material 3), minSdk 26, target the latest stable SDK.
- Kotlin Multiplatform project layout:
  - `shared` (commonMain): plan format models (kotlinx.serialization), JSON extraction and
    validation, plan summary, plan diff, the training engine (progression, stall, regression,
    phases, next set, warm-up and technique text, plate maths). Pure Kotlin, no Android
    imports, fully unit tested.
  - `androidApp`: Compose UI, Room database (KMP-capable version), the rest timer (alarm,
    foreground service, notifications), backup files, permissions onboarding.
- State: ViewModels + StateFlow. Dependency injection: keep it simple (manual or Koin). No Hilt
  unless there's a clear need.
- Dates: kotlinx-datetime. Weeks start on Monday. "Today" is the device's local date.
- Charts: draw with Compose Canvas (two charts only, see 8.4). No chart library unless Canvas
  proves too costly.
- Build: Gradle version catalog, ktlint or detekt, GitHub Actions running unit tests.

## 3. Plan format `liftplan/1`

Example: `examples/current-plan.liftplan.json` is the lifter's real current program.

```jsonc
{
  "format": "liftplan/1",                 // required, exact
  "name": "3-day full body",              // required, 1–80 chars
  "notes": "optional free text",          // ≤ 2000 chars, shown on the plan screen
  "exercises": [                          // every exercise the days use; ids unique
    {
      "id": "hack-squat",                 // required, ^[a-z0-9]+(-[a-z0-9]+)*$, ≤ 40; PERMANENT
      "name": "Hack squat",               // required, ≤ 60
      "load": "total",                    // total | per_dumbbell | bodyweight_plus | assisted
      "increment_kg": 2.5,                // > 0, ≤ 50; the jump when progressing
      "bar_kg": 20,                       // optional, 0–50; empty bar for warm-ups and plates
      "unilateral": false,                // optional; one arm/leg at a time, left first
      "swaps": ["Smith squat"]            // optional, ≤ 4 names, ≤ 40 chars each
    }
  ],
  "days": [                               // 1–7 days, done in order, then back to the first
    {
      "id": "A",                          // required, unique, ≤ 8 chars; PERMANENT
      "name": "Day A",                    // ≤ 30
      "blocks": [                         // 1–12 blocks, done in order
        {
          "lifts": [                      // 1–4 lifts. 1 = straight sets, 2 = superset,
            {                             // 3 = tri-set, 4 = circuit
              "exercise": "hack-squat",   // must exist in exercises
              "sets": 3,                  // 1–10
              "reps": [6, 10],            // [min, max], 1–100, min ≤ max
              "rir": "1-2",               // "N" or "N-M", 0–9; reps in reserve target
              "rest_after_sec": 60,       // 10–900; timer after EVERY set of this lift
              "rest_text": "2–3 min",     // optional, ≤ 24, as the source wrote it
              "warmup": "ramp",           // none | ramp | light (default none)
              "technique": "none",        // none | drop | myo | partials (last set only)
              "cue": "Go deep"            // optional, ≤ 80
            }
          ]
        }
      ]
    }
  ],
  "block_schedule": {                     // optional; without it every week is "full"
    "first_block": [ /* phases */ ],
    "later_blocks": [ /* phases, repeated forever */ ]
  },
  "decisions": ["…"],                     // what the converter chose where the source gave options
  "warnings": ["…"]                       // problems the converter found in the source
}
```

A phase is:

```jsonc
{ "name": "Build", "weeks": 2,
  "sets": "base",        // base | cap2 (3+ set lifts get 2) | half (ceil(sets/2))
  "rir": "2",            // overrides every lift's rir; null = use each lift's own
  "techniques": false,   // whether drop/myo/partials are switched on
  "hold_load": false }   // true = no progression suggestions, keep last weights (deloads)
```

### 3.1 Rules the validator enforces
Reject the import with a list of every problem (field path + plain-English message) when:
- `format` isn't exactly `liftplan/1`, JSON doesn't parse, or required fields are missing.
- Any value is outside the ranges above, or an enum has an unknown value.
- Exercise ids or day ids are duplicated or malformed. An exercise is used twice in one day.
- A lift references an exercise that isn't defined.
- Unknown keys appear anywhere. Be strict: this is how typos and invented fields get caught.

Warn, but allow import, when:
- A defined exercise is never used.
- A day has more than 30 sets, or a session's estimated time is over 75 min (see 3.3).
- A superset lift has `rest_after_sec` over 180 (probably meant as the rest for the whole pair).

### 3.2 Getting JSON out of a pasted LLM reply
Users will paste the whole reply. Take the content of the first fenced block labelled `json`.
If there's none, take the first `{` through its matching `}`. Strip a UTF-8 BOM. Accept curly
quotes only inside string values. Never "fix" anything else silently.

### 3.3 Plan summary (shown before accepting an import)
- Sets per day and per week.
- Weekly sets per exercise.
- Estimated session time per day: sum of all rest timers + 45 s per set + 3 min per `ramp` warm-up
  + 1 min per `light` warm-up. Label it as an estimate.
- The converter's `decisions` and `warnings`, prominently, before the Accept button.

## 4. Updating a plan without losing history

History belongs to the **exercise id**, never to a plan, a day or a position. This was the
hardest part of the web prototype; get it right first.

On import, compare the new plan with the current one and show:
- **Kept**: same id (also flag renamed, moved to another day or slot, or changed sets/reps/rir/rest)
- **New**: id not seen before
- **Retired**: id in the old plan but not the new one. Its history stays and it moves to
  "Past lifts"; it is never deleted by an import.
- **Possible duplicate**: a new id whose name closely matches a kept or retired exercise
  (case-insensitive, ignoring "DB/dumbbell", "cable", punctuation). Offer "Treat as the same
  lift" (remap the new id to the old one) or "Keep separate".

Accepting creates a new plan version. Old versions stay in the database. Logs record the plan
version and day id they were done under.

The app has an **Export plan** button that copies the current plan JSON, so the user can paste
it into the LLM along with a new report and ask it to keep the ids.

## 5. Data model (Room)

- `exercise`: id (PK), name, load, increment_kg, bar_kg, unilateral, swaps (JSON), archived,
  user_edited_fields (JSON list; fields the user changed by hand, see 8.6).
- `plan_version`: id, imported_at, name, json (the full plan as accepted), is_current.
- `session`: id, date, day_id, plan_version_id, started_at.
- `set_entry`: id, session_id, exercise_id, set_index, weight_kg, reps, rir (nullable),
  logged_at. Weight is per set, so drop sets and changes mid-exercise can be logged later.
- `settings`: block_start (Monday date or null), early_deload_week (Monday date or null),
  sound_on, vibrate_on, alarm_volume_mode.

### 5.1 Backup (`liftlog-backup/1`)
One JSON file with `settings`, `exercises` (every one, `archived: true` for retired ones),
`plan` (current liftplan) and `log` (one entry per exercise per session: exercise, date, day,
`sets: [{weight_kg, reps, rir}]`, `t` epoch ms). See `examples/history-backup.json`, which is the
lifter's real history from the web prototype and must import cleanly.

- Export: Android share sheet / Storage Access Framework. Import: file picker, validate, show
  what will be added, then merge (skip exact duplicates: same exercise, date, set values).
- Room migrations must never drop data. Write a migration test for every schema change.

### 5.2 Backup and sync with Google Drive (`liftlog-sync/1`, DECISIONS P87)
Optional, and off until the user signs in with Google (Settings, or the last setup step).

- One gzipped JSON file in the app's hidden folder in the user's own Drive (`drive.appdata`): plans with their
  dates and hand edits, the plan in use, exercises, log entries, and the list of deleted entries. Each part
  has `changed` (epoch ms); it's checked as strictly as a backup.
- Merge: the latest change of each part wins. Only an entry on the deleted list is ever removed; one that's
  missing from the copy is kept and uploaded. Merging in any order, or twice, gives the same result.
- A file that can't be read, or that a newer version wrote, is never merged and never replaced.
- Syncs when the app is opened and a few minutes after it's left, with a connection; "Sync now" in Settings.
- Sign out keeps the log on the phone and in Drive. "Delete the copy in Google Drive" removes the copy and
  signs out; the phone's log stays.
- Problems are said in plain words in Settings, and one that needs the user puts a dot on Settings.

## 6. Training engine (port from `reference/lift-log.html`, all in `shared`)

Port these functions' behaviour exactly, then write tests from the cases listed. Names refer to
the reference file.

### 6.1 Order and labels
- Block labels: block number (1-based) + letter when the block has more than one lift: `1`, `2a`,
  `2b`, `3a`, `3b`, `3c`.
- **Next day** (`nextDay`): if something was logged today, today's day. Otherwise the day after
  the last logged one, wrapping around. With no logs, the first day.
- **Next set** (`nextStep`): finish a block before starting the next one. Within a block, the
  lift with the fewest sets logged today goes next, and on a tie it isn't the lift just done.
  So a superset runs 2a, 2b, 2a, 2b… and a tri-set 3a, 3b, 3c, 3a…

### 6.2 Progression (double progression, `plan()`)
For each lift, look at the last session of that exercise before today, skipping deload
sessions (6.4). Prefer the last session done under the **same day id**, so an exercise with
different rep ranges on different days progresses separately. If there isn't one, use any
earlier session.
- Effective reps: where a set's logged RIR is above the target's upper bound, add the
  difference to that set's reps.
- **Too heavy**: the first set's effective reps are 3 or more below the minimum. Suggest
  max(0, min(round_to(w × 0.9, increment), w − increment)). For `assisted`, add one increment of
  assistance instead.
- **Add weight**: every one of the prescribed sets reached the top of the range. Suggest
  w + increment (assisted: − increment, floor 0). Aim for the minimum reps on each set.
- **Same weight**: otherwise. Aim per set = min(max, max(last reps + 1, effective reps)).
- A logged weight of 0 on a `total` or `per_dumbbell` lift means the weight wasn't entered:
  treat it as a first time.
- "Had reps to spare" chip: any set logged with RIR ≥ target upper bound + 2.

### 6.3 Stall and regression
- **Stalled** (`stalled()`): 4+ complete sessions (non-deload), and none of the last 3 added
  weight (assisted: less assistance) or, at the same weight, added total reps. Message: check
  the RIR is honest, then drop about 10% and build back up, or swap to the first swap.
- **Went backwards** (`regressedThisWeek()`): a complete session this week at the same weight as
  the previous session with ≥ 2 fewer total reps (adding RIR when both sessions logged it for
  every set). Two or more lifts in one week shows a "deload early" warning.

### 6.4 Block phases (`phaseAt`, `applyPhase`)
From `block_schedule` and `settings.block_start`: the week number since the block start
decides the phase. `first_block` runs once, then `later_blocks` repeats. "Deload this week"
sets `early_deload_week` to this Monday: that week is a deload, and `later_blocks` starts the
week after.
A phase changes the sets (`base`, `cap2`, `half`), the RIR target and whether techniques are on,
and `hold_load` replaces progression with "Deload: same weight, N sets, 3–4 reps short".
A deload session is one in a deload week with no more than the deload's number of sets; a full
session logged in a deload week still counts for progression.

### 6.5 Notes shown when a lift is open
In this order, only when relevant: Stalled, Warm-up, Effort, Cue, Arms (unilateral), Rest,
technique, Swaps. Wording as in the reference (`notesHTML`, `warmupText`, `techText`,
`effortText`):
- Warm-up `ramp`: about 50% × 8 then 75% × 3–4, rounded to the increment and never below the
  bar. `light`: one set of about 60% × 6–8. Both recalculate as the weight changes.
- Technique text: drop set to about 72.5% of the working weight; when the current phase has
  techniques off, prefix "Starts in week 5 of the block." (use the real week number) or, in a
  deload, "Skip it this week (deload)."
- Rest: "M:SS after every set", the partner lifts, and for blocks of 2+ lifts "about X min
  between sets of this lift" = sum of the block's rests + 45 s per partner set, rounded to ½ min.
- Plates per side for lifts with `bar_kg` (plates 25, 20, 15, 10, 5, 2.5, 1.25).

### 6.6 Tests
Port every behaviour above with unit tests. At minimum, these cases from real use:
- Hack squat, range 6–10, last 50 × 11, 10, 10, increment 2.5 → Add weight, 52.5.
- Seated DB lateral raise logged 0 × 7, 8, 8 → First time, not "drop to 0 kg".
- Leg curl 25 × 20, 14, 11 with RIR 1, 0, 1, range 10–15, target RIR 2 → Same weight, aim 15, 15, 12.
- Assisted pull-up at 30 kg assistance hitting the top of the range → 25 kg assistance.
- Superset logging order 1a, 1b, 1a, 1b, 1a, 1b, then 2a.
- Block start 2026-09-28: 2026-10-01 is re-entry week 1, 2026-10-15 build week 3, 2026-11-04 full
  week 6, 2026-11-25 deload week 9, 2026-12-02 block 2 week 1.
- `examples/history-backup.json` imports with all 53 entries / 142 sets.

## 7. Rest timer (the critical feature)

### 7.1 Behaviour
- Starts automatically when a set is logged, for that lift's `rest_after_sec` (as adjusted by
  the user). One timer at a time; logging another set restarts it.
- Controls: −15 s, +15 s, Skip, in the app and as notification actions.
- While running: an ongoing notification with a live countdown (chronometer counting down),
  the next set ("Up next: Leg press · set 2"), and the actions. It shows on the lock screen.
- At zero: sound + vibration, even with the screen off, the phone locked, the app swiped away,
  or the phone on silent. The alert repeats for up to 30 s or until dismissed, then stops.
  Tapping it opens the app on the next set.
- The end time is stored as an absolute timestamp, so killing the process or rotating the
  screen never changes it.

### 7.2 How
- Schedule the end with `AlarmManager.setAlarmClock()` (most robust against Doze and phone
  makers' battery savers). This needs `SCHEDULE_EXACT_ALARM`. On Android 14+ it's off by
  default, and this app won't qualify for `USE_EXACT_ALARM` on Google Play, so first launch
  explains why and sends the user to "Alarms & reminders". Re-check in `onResume`.
- If the permission is refused: fall back to a foreground service that holds the countdown and
  fires the alert itself (pick the right foreground service type for the current target SDK
  and document the Play Console declaration it needs), and show a small banner that the timer
  may be less reliable.
- Sound: a notification channel with alarm audio attributes (`USAGE_ALARM`) so it plays in
  silent mode. Settings: "Ring in silent mode" (default on), vibration on/off.
- Battery: detect common OEMs (Xiaomi, Oppo, Vivo, Realme, OnePlus, Samsung) and show a one-time
  guide to exempt the app from battery optimisation, linking to the right settings screen
  where possible.
- Reschedule a running timer after reboot or time change only if its end is still in the
  future.

### 7.3 Manual test protocol (run on a real phone, results in `docs/timer-tests.md`)
For each: 90 s timer, then lock the screen immediately.
1. Screen off, app in background. 2. App swiped from recents. 3. Phone on silent / vibrate.
4. Battery saver on. 5. Phone in a pocket, 3 min timer. 6. Do Not Disturb on (document what
happens; alarms usually pass through). Record phone model, Android version, pass/fail, how late.

## 8. Screens

(Screens 1–3 and 5 were redesigned in 1.2: DECISIONS P84 wins where they differ.)

Match the reference's layout and wording where it makes sense on Android. Phone portrait first,
large touch targets, works one-handed, light and dark themes, TalkBack labels, no horizontal
scrolling at 320 dp.

1. **Day** (home). Tabs for each day plus "All lifts". Header: phase banner, "N of M sets done
   today", progress segments, "Up next" button, warm-up reminder before the first set. Then
   blocks: header ("Superset · rest 1:30 after every set"), lifts with label, name, sets × reps
   · RIR, last weight and reps, and a status chip with the suggestion.
2. **Lift open (inline)**: weight stepper (± increment, numeric keypad), plate diagram, one
   column per set with reps input (placeholder = today's aim), optional RIR input
   (placeholder = target) and Done. After Done: save, start the timer, focus the next set's reps
   input (6.1), which may be another lift. Correcting a saved set re-saves without restarting
   the timer. Below: notes (6.5), "Progress", "Edit lift".
3. **Rest bar**: docked at the bottom while a timer runs (time, progress, −15/+15/Skip, up next,
   sound toggle). Turns yellow at zero.
4. **Progress** for a lift: weight over time (step line) and reps per set (average line with
   min–max range per session and the target band), tap or drag to read a session. History list
   with edit and delete. Weekly sets chart (bars vs the plan's dashed line) on All lifts.
5. **All lifts**: sessions count, program block card (phase, next milestones, block start date
   picker, "Deload this week" with confirm, undo), weekly sets chart, every current lift
   (expand for graph and history), Past lifts.
6. **Plan**: current plan summary, Import plan (paste → validate → summary → diff → decisions
   and warnings → Accept), Export plan, Copy conversion prompt
   (`prompts/plan-import-prompt.md`, bundled as an asset), plan version history.
7. **Edit lift / plan editor**: change a lift's sets, reps, RIR, rest, cue, technique, warm-up,
   increment, bar, load type; add, remove or reorder lifts and blocks. Edits create a new plan
   version. Remember which fields the user changed by hand and, on the next import, show them
   in the diff with "keep mine / take the new plan's".
8. **Settings**: timer sound, ring in silent mode, vibration, exact-alarm status, battery guide,
   backup export/import, about.

## 9. Release (Google Play)

- Package name, app name and icon to be chosen by the owner. Ask before deciding.
- Privacy policy page (no data leaves the device; required by Play even so).
- Data safety form: no data collected or shared.
- Declarations for exact alarms and the foreground service type.
- New personal developer accounts need a closed test with at least 12 testers opted in for 14
  days in a row before production. Set up the closed track as soon as the first usable build
  exists.
- Release signing with Play App Signing; keep the upload key out of the repo.

## 10. Ground rules for the build
- `shared` stays pure Kotlin with tests; nothing in it imports Android.
- Never lose user data: no destructive migrations, no deleting logs on import, backups before
  risky operations.
- Every milestone ends with: tests passing, a commit, and a short list of what to check on the
  phone.
- Keep the app small: no HTTP libraries, no analytics, no ad SDKs. The only network use is 5.2.
