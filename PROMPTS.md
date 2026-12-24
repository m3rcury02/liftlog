# Prompts for Claude Code

For the owner. The first half is for new work: copy the one that fits, fill in the blanks, delete
what you don't need. The second half is the nine prompts the app was built from, all finished.

What they have in common: they say what a good result is and how you'll judge it, say what must
stay the same, and leave how to get there to Claude. The rules that hold every time (tests,
decisions, commits) are in `CLAUDE.md`, so they aren't repeated here.

## A new feature

```
I want: …
Because: …
I'll judge it by: … (things I can see or try, like "I can switch plans in two taps" or
"my history is still there after the update")
Must stay the same: …
How you do it is up to you. If something here doesn't hold up, tell me before you build it.
```

## Something is wrong

```
What I did: …
What happened: …
What I expected: …
Phone and Android version: …
Find the cause first and show it with a failing test, then fix the cause. Change nothing else.
```
Attach the screenshot instead of describing it. For a crash, ask how to get the logcat output.

## A screen should look or work differently

```
Here is a screenshot of the screen as it is, with my changes marked on it. Whatever I haven't
marked stays as it is. Show me before and after, in light and dark.
```
A photo of a sketch on paper works too.

## The second round

The first result is a draft, so plan on one follow-up. Say what to change, not "improve it":
```
Good. Now:
1. … (for example "the weight has to be readable from arm's length")
2. …
Keep everything else as it is. The things I judge it by are the same as before.
```
For something many people will see, add: "Then have a fresh subagent look at it like a picky
first-time user, and fix what it finds. One round." That uses more of your usage limit.

## Something is slow

```
… is slow. Measure it first, then fix the biggest cause. Keep a change only if it's clearly
faster and every test still passes. Show me the times before and after.
```

## Several sources that should agree

```
Compare … with … Tell me what doesn't match up before you change anything.
```
Good for a trainer's plan against the imported one, or SPEC.md against the app.

## A release

```
Release what's on main to internal and closed testing, following docs/release/README.md. Tell me what
changed since the last version, what hasn't been tried on a phone, and what only I can do.
```

## Tips
- One task per conversation; `/clear` in between. What matters is in the documents.
- Say how much checking you want when it isn't obvious: "quick fix, one test run is enough", or
  "check this as much as you need to".
- For a long task, give a time: "aim for about 60 minutes". It may stop before it's finished, so ask
  what's left.
- Start at medium effort. Low is fine for something you can check at a glance.
- If Claude drifts from the spec, say "Re-read SPEC.md section X and fix the differences" rather
  than describing the fix yourself.
- Test `prompts/plan-import-prompt.md` in an AI app with a real plan whenever it changes.

---

# The prompts v1 was built from (finished, December 2026)

Kept as a record. They were pasted one at a time, in order, each in a fresh conversation.

## 0. Plan (use plan mode: Shift+Tab until it says "plan mode")

```
Read SPEC.md completely, then reference/lift-log.html (the working web prototype), then the
files in examples/ and prompts/. Don't write any code yet.

1. Write CLAUDE.md for this repo: what the app is, the module layout, the build and test
   commands, and the ground rules from SPEC.md section 10. Keep it under 80 lines; it should
   point to SPEC.md rather than copy it.
2. Give me an implementation plan following the milestones in PROMPTS.md, with the Gradle
   module layout and the main classes per module.
3. List every ambiguity or contradiction you find between SPEC.md, the reference and the
   examples, with your proposed answer for each. Ask me about anything you'd otherwise guess.
```

## 1. Project skeleton + rest timer spike

```
Milestone 1 from the plan. Create the Kotlin Multiplatform project (shared + androidApp),
Compose, Room, kotlinx.serialization, kotlinx-datetime, the version catalog, and a GitHub
Actions workflow that runs the unit tests.

Then build ONLY the rest timer from SPEC.md section 7, on a bare debug screen with buttons for
30 s, 90 s and 180 s timers, -15/+15/Skip, and the exact-alarm permission flow with its
fallback. No workout UI yet. This milestone exists to prove the timer rings with the screen
off before anything else is built.

Create docs/timer-tests.md with the protocol from section 7.3 as an empty results table. Tell
me exactly how to install the debug build on my phone (USB debugging steps included) and what
to test. Commit when the build is green.
```

After this one: run all six timer tests on your phone and fill in the table. If any fail, paste
the results back to Claude Code and fix before moving on.

## 2. Plan format, validator, summary, diff

```
Milestone 2: SPEC.md sections 3 and 4, all in the shared module. Models for liftplan/1 and
liftlog-backup/1 with kotlinx.serialization (strict: unknown keys are errors), JSON extraction
from a pasted LLM reply (3.2), the validator with every rule in 3.1 returning all problems with
field paths, the plan summary (3.3) and the plan diff with duplicate detection (4).

Tests: examples/current-plan.liftplan.json is valid and summarises to 22/20/23 sets per day,
65 per week. examples/history-backup.json parses. Plus a test per validation rule, broken
inputs included (invalid JSON, a reply with chatter around the code block, unknown key, bad
enum, missing exercise, duplicate id, reps min > max). Commit.
```

## 3. Training engine

```
Milestone 3: SPEC.md section 6, in the shared module. Port next day, next set, block labels,
progression, stall, regression, block phases, warm-up, technique, effort and rest text, and
plate maths from reference/lift-log.html (plan, nextStep, nextDay, stalled,
regressedThisWeek, phaseAt, applyPhase, warmupText, techText, effortText, notesHTML,
platesHTML). Keep the wording of the user-facing text.

Write the tests in 6.6 first, then make them pass. Add tests for edge cases you find while
porting and list them in your summary. Commit.
```

## 4. Database and backup

```
Milestone 4: SPEC.md section 5. Room entities and DAOs, a repository layer, the first plan
version created from an imported plan, and backup export/import through the Storage Access
Framework with the merge rules in 5.1. Add a Room migration test setup now, even with one
schema version.

Test: importing examples/history-backup.json into an empty database gives 28 exercises
(3 archived), 53 log entries and 142 sets; importing it twice adds nothing. Commit.
```

## 5. Workout screen + timer integration

```
Milestone 5: SPEC.md section 8, screens 1–3: the day screen, the inline lift logger and the
rest bar, wired to the engine, the database and the milestone-1 timer. Logging a set saves it,
starts that lift's timer and moves focus to the next set's reps input, which may be on another
lift. Follow reference/lift-log.html for layout and wording, adapted to Material 3. Light and
dark themes, TalkBack labels, nothing overflowing at 320 dp.

Add a debug-only menu item to load examples/history-backup.json so I can test with my real
data. Compose UI tests for the logging flow (superset order 1a, 1b, 1a, 1b…). Commit, then
tell me what to check on my phone during a real workout.
```

After this one: do a real workout with it. Note everything that annoys you and paste the list
back before the next prompt.

## 6. Plan import flow

```
Milestone 6: SPEC.md section 8 screen 6 and section 4. Plan screen with Import plan (paste box
→ extract → validate with every error listed → summary → diff → decisions and warnings →
Accept), Export plan (copies JSON), Copy conversion prompt (bundle
prompts/plan-import-prompt.md as an asset; the button copies it with the current plan already
pasted into its CURRENT PLAN section), and plan version history. Duplicate-name detection with
"same lift / keep separate". Never delete logs. Commit.
```

## 7. Progress, history, All lifts, block phases

```
Milestone 7: SPEC.md section 8 screens 4 and 5. Lift progress chart (weight step line; reps
per set with average line, min–max range and target band; tap or drag to read a session),
history with edit and delete, the weekly sets chart against the plan, the All lifts list with
Past lifts, and the program block card (block start picker, phase banner, next milestones,
Deload this week with confirm and undo, the "went backwards" warning). Draw charts with
Compose Canvas; follow the reference's chart design. Commit.
```

## 8. Plan editor and settings

```
Milestone 8: SPEC.md section 8 screens 7 and 8. Edit a lift, add/remove/reorder lifts and
blocks, each save making a new plan version, user-edited fields remembered and shown on the
next import as "keep mine / take the new plan's". Settings: sound, ring in silent mode,
vibration, exact-alarm status, the OEM battery guide, backup export/import. Commit.
```

## 9. Release prep

```
Milestone 9: SPEC.md section 9. Ask me for the app name, package name and icon direction
before doing anything with them. Then: release build config with R8, Play App Signing setup
steps, the privacy policy text (as a markdown file I can host), the Data safety answers, the
exact-alarm and foreground service declarations with the justification text, store listing
draft, and a checklist for the 12-tester / 14-day closed test. Run a final pass over the whole
app for crashes, accessibility and data safety (no destructive migrations, no log deletion).
```
