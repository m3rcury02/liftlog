# Prompts for Claude Code

Paste these one at a time, in order. Don't start the next until the current one is done,
tested on your phone where it says so, and committed. Start each in a fresh conversation
(`/clear`) once a milestone is committed. The spec carries the context, so nothing is lost.

Before prompt 0: create an empty folder, put the contents of this kit in it
(`SPEC.md`, `reference/`, `examples/`, `prompts/`), run `git init`, and open Claude Code there.

---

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

---

## Tips
- If Claude Code drifts from the spec, say "Re-read SPEC.md section X and fix the
  differences" rather than describing the fix yourself.
- When something breaks on your phone, paste the exact steps and what happened. For crashes,
  ask it how to get the logcat output and paste that.
- Keep the conversion prompt honest: test prompts/plan-import-prompt.md in Claude or ChatGPT
  with one of your research reports before milestone 6, and refine it there.
