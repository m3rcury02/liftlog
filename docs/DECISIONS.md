# Decisions

Answers to the gaps and contradictions found between `SPEC.md`, `reference/lift-log.html` and
`examples/`. Precedence when building: **this file > SPEC.md > reference**. Each entry is
either **Decided** (confirmed by the owner) or **Proposed** (stands unless the owner objects).
Add new decisions here; conversations get cleared between milestones, and this file doesn't.

## Decided by the owner (2026-12-01)

**D1. One weight per set, but a working weight per session.** SPEC 5 stores weight per set; the
prototype and every rule in SPEC 6 assume one weight per session.
- A session's *working weight* is set 1's weight. Progression, stall, "went backwards", the
  weight chart, "Last" on the day screen and the All lifts change line all use it.
- "Add weight" needs every prescribed set at the top of the range **and** done at the working
  weight or heavier (assisted: same assistance or less). A lighter back-off set doesn't count.
- The 0 kg rule (SPEC 6.2) looks at the working weight.
- The weight stepper sets the weight for the next set to be logged. Logged sets keep their own
  weight. A logged set whose weight differs from the stepper shows its weight. Tapping a logged
  set corrects its weight, reps or RIR (re-save, no timer restart).

**D2. Same-day progression only when rep ranges differ.** SPEC 6.2's "prefer the same day id"
applies only when the current plan has this exercise on another day with a different rep
range. Otherwise use the latest session wherever it was done. Order to look in: same-day
non-deload (when D2 applies) → any non-deload → any session at all (prototype's fallback).

**D3. applicationId and root package `io.github.m3rcury02.liftlog`**, from milestone 1. The app
name and icon are still decided at milestone 9 ("Lift Log" until then). Note: moving from the
sideloaded build to the Play build needs one backup export → import whatever the id, because
Play re-signs the app (see P34).

**D4. Backup clashes: the phone wins.** When backup and phone both have an entry for the same
exercise on the same date with different sets, keep the phone's and list each clash in the
import preview ("Hack squat, 13 Oct: kept the phone's version"). Exact duplicates are skipped
and counted.

## Proposed

### Plan format and validation
**P1. Phase fields.** `name` (1–30), `weeks` (1–26), `sets` and `techniques` are required.
`rir` may be absent or null (both mean each lift's own). `hold_load` is optional, default
false: the real plan omits it on 4 of 6 phases. `first_block` has 0–8 phases, `later_blocks`
1–8 (it repeats forever, so it can't be empty).

**P2. Other required fields.** Day `name` (1–30) and lift `rir` are required, since the
conversion prompt lists them as required. `decisions` and `warnings` are optional (default
empty; ≤ 50 items, ≤ 500 chars each). RIR `"N-M"` needs N ≤ M, plain hyphen only. An en dash
(`"1–2"`) is an error whose message says to use a hyphen. It is never fixed silently. Counts
(sets, reps, rest) must be whole numbers.

**P3. Getting JSON out of a reply (SPEC 3.2).** The text is never rewritten. A fenced block
labelled `json` (any case) wins; if it's invalid, report its errors and don't fall back to
something else. The `{`…`}` fallback respects strings and escapes. "Accept curly quotes only
inside string values" means: inside strings they're ordinary characters. Where they stand in
for JSON quotes, parsing fails with a message that names curly quotes as the cause.

**P4. Validator design.** kotlinx.serialization stops at the first error, so the validator walks
the `JsonElement` tree and collects every problem with its path (`days[1].blocks[0].lifts[2].rir`).
It decodes into models only once the tree is clean.

### Import and diff
**P5. Duplicate-name matching (SPEC 4)** compares names after lowercasing, removing
punctuation, dropping the words db/dumbbell(s)/cable and collapsing spaces. False positives are
expected: your plan's "DB overhead triceps extension" and "Overhead cable triceps extension"
both become "overhead triceps extension". Since a match only asks a question, that's
acceptable. A new name matching several old ones lists them all.

**P6. "Treat as the same lift"** rewrites the new plan's id to the old id before saving. If the
old id is also in the new plan, the definition already under that id is kept. The option is
blocked, with a reason, when it would put one exercise twice in a day.

**P7. A retired id that comes back** is un-archived and shown under Kept ("back in the plan")
with its history.

**P8. Source of truth.** `plan_version.json` holds the current program. The `exercise` table
records every id ever seen, with the latest name and load settings, and `archived` = not in the
current plan.

**P9. `user_edited_fields`** stores exercise fields by name (`increment_kg`) and lift fields by
day (`A.sets`), because the same exercise can be on two days.

### Data and backup
**P10. Sessions.** One session per (date, day id). There's one set row per (session, exercise,
set index). `plan_version_id` is nullable: imported history has no known version.

**P11. Backup contents.** `format`, `exported_at`, `settings` (`block_start`,
`early_deload_week` only, as in the example), `exercises`, `plan`, `log`. Sound, vibration and
silent-mode settings belong to the phone and aren't backed up. Strict parsing: unknown keys are
errors. Ranges: weight 0–1000 kg, reps 1–999, RIR 0–9 or null. Export: one entry per (session,
exercise), with `t` = time of its latest set. Import: each set's `logged_at` = `t`, and a
session's `started_at` = earliest `t`.

**P12. Importing a backup into a phone that already has a plan.** The phone's plan and block
settings stay. Unknown exercises are added (archived unless in the current plan). Logs merge per
D4. The backup's plan is offered as "Import this plan too", which goes through the normal diff.
On an empty phone, the backup's plan becomes version 1 and its settings are used.

**P13. Safety copies.** Before accepting a plan or importing a backup, write an automatic backup
to app-private storage and keep the last 5 (SPEC 10: "backups before risky operations").

**P14. Room** lives in `androidApp` (Room 2.7+, KMP-capable as SPEC 2 asks). Schemas are
exported to `androidApp/schemas/` and committed. DAO and migration tests run on the JVM under
Robolectric, so CI needs no emulator.

### Training engine
**P15. Deload = `hold_load: true`.** The prototype hard-coded phase kinds; liftplan/1 doesn't
have them. A deload week is a week whose phase has `hold_load`. A deload session is one in such
a week with no more sets than that phase gives the lift.

**P16. "Deload this week"** uses the first `hold_load` phase in `later_blocks` (else
`first_block`). `later_blocks` restarts the week after as the next block. The button is hidden
when there's no hold_load phase, no block start, or it's already a deload week. "Undo" appears
only when the early deload is this week (as in the prototype).

**P17. No schedule, no block start, or a date before the start** = full week: base sets, each
lift's RIR, techniques on.

**P18. `cap2` caps every lift with 3+ sets at 2** (SPEC). The prototype capped only lifts with
exactly 3 sets. SPEC wins.

**P19. Phase banner text** is generated from the phase fields, keeping the prototype's style:
"Week 1 · Re-entry · Lifts written as 3+ sets get 2. Stop 3 reps short on every set. No drop
sets, myo-reps or partials." Full phases end with "Deload in N weeks", counted to the next
hold_load phase. The prototype's one-off week-3 tip can't be expressed in liftplan/1 and is
dropped; it can go in the plan's `notes`.

**P20. Technique text.** "Starts in week N of the block." uses the first week in the current
block with techniques on. If none is left this block: "Not used in this block." In a hold_load
week: "Skip it this week (deload)."

**P21. Effective reps use today's RIR target**, as the prototype does: the reps you'd have
reached at today's target. They don't use the target that was in force when you logged.

**P22. Next day** when the last logged day id isn't in the current plan: the first day.

### Rest timer
**P23. No timer after the day's last set**, as in the prototype ("Last set logged. Workout
done."). SPEC 7.1 doesn't cover it.

**P24. After zero** the rest bar turns yellow and shows "+M:SS". −15 hides, Skip becomes Close,
and +15 restarts the timer from now. The bar closes itself 5 min after zero (prototype). Sound
and vibration stop after 30 s (SPEC).

**P25. Notification permission.** SPEC doesn't mention POST_NOTIFICATIONS (Android 13+), but
the countdown, lock-screen display and actions need it. First launch asks for it and for exact
alarms, explaining each. Both are re-checked in `onResume`, with a banner while either is
missing.

**P26. How the alert plays.** `setAlarmClock` fires a receiver, which starts a short foreground
service (type `shortService`). That service plays the sound itself (USAGE_ALARM; when "Ring in
silent mode" is off, it uses a usage that follows the ringer) and vibrates for up to 30 s, so
the alert doesn't depend on notification-channel settings. The fallback countdown service
(exact alarms refused) uses type `specialUse`, because timers can run past shortService's
3 min. It needs a Play Console declaration (milestone 9). Whether alarms may start the service
from the background is exactly what the milestone-1 phone tests check.

**P27. Side effect of `setAlarmClock`.** While a rest runs, Android shows the alarm icon in the
status bar and the rest end as "next alarm" on the lock screen and in clock widgets. That's the
price of the most reliable API.

**P28. Swiping the app away on some phones (Xiaomi and others) acts as a force stop** and
cancels alarms. Only the battery guide can fix that; timer test 2 will show whether yours does.

### Screens
**P29. Navigation.** Day tabs plus "All lifts" across the top; Plan and Settings in the top app
bar. Up to 4 days use fixed tabs (day name, shortened with "…" if long). With 5–7 days the tab
row scrolls sideways; the page itself never does.

**P30. `rest_text`** shows on the plan summary and in the editor, not on the day screen. The Rest
note there already gives the full cycle ("about 3 min between sets of this lift"), and
rest_text can describe a cycle the per-set timer deliberately doesn't (hack squat "2–3 min",
timer 1:00).

**P31. Weekly sets chart.** The dashed plan line follows each week's phase (fewer sets in
re-entry and deload weeks), instead of the prototype's flat base total.

**P32. Look.** Material 3 with the prototype's colours (yellow accent `#F6C22B`, its light and
dark tokens). Its fonts (Atkinson Hyperlegible, Big Shoulders Display; both OFL) are bundled,
since the app has no internet permission.

**P33. Debug-only features** (timer test screen, "load sample backup") live in the `debug`
source set and never ship in release builds.

### Process
**P34. Getting builds onto your phone from a cloud session.** This container can't reach your
phone over USB. CI builds the debug APK as a downloadable artifact, and I can send it to you in
the chat; you open it on the phone and allow "Install unknown apps". USB/adb is only needed for
crash logs (logcat). Two traps, and their fixes:
- Every fresh container would make a new debug signing key. An update with a different key
  can't install over the old app, and uninstalling deletes your log. Fix: a dedicated debug
  keystore committed to the repo (debug-only, not secret; the release upload key never goes in
  the repo).
- Debug builds get the id suffix `.debug`, so the debug app and the Play app can sit side by
  side during the closed test. You move your log across once with backup → import.

**P35. Versions.** minSdk 26. targetSdk/compileSdk = the latest stable API, checked at milestone
1. JDK 21 toolchain. ktlint for formatting (with Compose naming rules); no detekt.

### Added in milestone 1
**P36. Timer state and sound settings live in SharedPreferences**, not Room. Receivers and
services read them synchronously when an alarm fires, and they belong to the phone (P11). The
Room `settings` row keeps `block_start` and `early_deload_week`. SPEC 5 lists sound_on,
vibrate_on and alarm_volume_mode there; "alarm_volume_mode" is the "Ring in silent mode" switch.

**P37. No cloud backup.** Android Auto Backup to Google Drive is off ("no data leaves the
device"). Moving to a new phone by cable or direct transfer still works; otherwise use the app's
backup file.

**P38. `shared` builds a JVM target only for now.** The Android app consumes it directly. This
avoids AGP 9's separate KMP-Android plugin. `commonMain` stays pure Kotlin, so iOS targets can be
added later without changing code.

**P39. Toolchain:** AGP 9.5.3 (built-in Kotlin), Kotlin 2.4.21, Gradle 9.9.3, JDK 21.
compileSdk 37.2 (Compose 1.13 needs 37.1+), targetSdk 37, minSdk 26.

**P40. The alert sound is a bundled beep** (the prototype's three tones, looped with a pause),
not the phone's alarm ringtone. It's predictable and short, can't be a 3-minute song, and plays
at the alarm volume.

### Added in milestone 4
**P41. `plan_version.source`**: one column beyond SPEC 5 (`import`, `edit`, `backup`,
`restore`), so the version history can say where each version came from. Restoring an old
version makes a new version; nothing is rewritten.

**P42. Room schemas are packaged as debug-build assets** (`androidApp/schemas`), because
Robolectric's migration tests read them from there. Release builds don't include them.

**P43. Deleting a history entry** removes that exercise's sets from that session, and the
session too if nothing else is left in it. It's a user action with a confirm step (SPEC 8.4),
never an import side effect.

### Added in milestone 5
**P44. Corrections go through one path:** tap a saved set ("✓ Saved") to open a small dialog
with its weight, reps and RIR. Saved sets aren't edited inline, so a stray tap can't change
them. Saving keeps the set's time and doesn't restart the timer (SPEC 8.2).

**P45. "Progress" and "Edit lift"** under an open lift appear once their screens exist
(milestones 7 and 8), so no button does nothing.

**P46. Logging is optimistic.** A saved set shows at once and the cursor moves on; the database
write follows a moment later. The screen and the "next set" logic read the same merged view,
so two quick taps can't log the same set twice.

**P47. The logger shows at most 4 set columns per row.** A lift with more sets wraps to a
second row; the prototype's single row doesn't fit 320 dp.

**P32 (update).** The prototype's colours are in. Bundling its fonts is deferred to the
milestone-9 visual pass; until then the app uses the system sans-serif and monospace fonts.

### Added in milestone 6
**P48. A possible duplicate starts as "Keep separate".** "Treat as the same lift" has to be
chosen. Merging histories is the step that's hard to undo, so it's never the default.

**P49. Making an old plan version current goes through the import review.** The same summary,
diff and Accept, so there's one safe path that never touches logs.

**P50. The Plan screen is in the menu (⋮ → Plan).** With no plan yet, the empty Day screen links
straight to it. The conversion prompt is bundled from `prompts/` as an app asset.

### Added in milestone 7
**P51. Progress opens as its own screen** from an open lift ("Progress · N"). All lifts expands
each lift in place with the same chart and history, plus "Log it on Day X". History can be
edited and deleted in both places; delete needs a second tap within 4 s, as in the prototype.

**P52. Past lifts are archived exercises that have history**, newest name first by A–Z, with
"Last logged …". Their chart reads its target band from their last rep range in history,
since they're no longer in the plan.

**P53. With no block schedule**, the program block card says every week runs the written
targets and offers no date picker or deload button.

### Added in milestone 8
**P54. The Edit lift form** uses the prototype's validation messages (weight jump 0.25–50 kg,
rest 10–900 s…). It accepts "1–2" with an en dash, because it's the app's own form; imported
JSON still has to use a hyphen (P2). Every save runs the full plan validator and becomes a new
version tagged "edit".

**P55. Hand-edit flags on the next import.** Where the new plan disagrees with a field you
changed by hand, the review asks; "Keep mine" is the default. Choosing "Take the new plan's"
clears that flag. Flags where the new plan agrees stay.

**P56. New exercise ids come from the name** and never reuse an id ever seen, past lifts
included ("hack-squat-2"), because history belongs to ids. Adding a lift you've done before
reuses its id and brings its history back.

**P57. The battery guide** shows once on Xiaomi/Redmi/POCO, Samsung, OnePlus, Oppo/Realme and
Vivo, and is always available in Settings. The app doesn't ask for
REQUEST_IGNORE_BATTERY_OPTIMIZATIONS (Play restricts it); it opens the right settings screen,
falling back to the app's details screen.

**P58. Plan editor structure.** Lifts move earlier or later within their block. Blocks move up
or down. A lift can leave its superset, or pair with the block above. A new lift is added as
its own block at the end of the day. Removing a lift that's on no other day moves it to Past
lifts; a day keeps at least one lift.

### Added in milestone 9 (decided by the owner, 2026-12-01)
**P59. Store name: Restbell** ("Restbell: Gym Log & Rest Timer" on Play). At least three apps
called LiftLog / Lift Log were already on Google Play, plus Liftlog+. Every user-visible string
says Restbell. The package (`io.github.m3rcury02.liftlog`), the code and the file formats
(`liftplan/1`, `liftlog-backup/1`) keep their names, so plans and backups made before the rename
still import. Backup files are now named `restbell-backup-YYYY-MM-DD.json`.

**P60. Icon: a yellow bell ringing over a barbell, on near-black** (the prototype's
`#F6C22B` on `#1A1E21`). It's an adaptive vector with a monochrome layer for themed icons, kept
inside the 66 dp safe zone. Source: `docs/release/store/icon.svg`.

### Added in milestone 9
**P32 (done).** The fonts are bundled: Atkinson Hyperlegible Next (text), Big Shoulders
Display (big numbers, headings), Atkinson Hyperlegible Mono (reps, plates). All are variable
fonts under OFL 1.1; the licences are in `assets/licenses` and credited in Settings → About.
They add ~0.4 MB.

**P61. Release signing** reads the upload key from a git-ignored `keystore.properties`, or from
`UPLOAD_*` environment variables in the manual "Release bundle" workflow. Without either, the
release build is unsigned. versionName 1.0.0, versionCode 1.

**P62. Final-pass fix:** the fallback countdown service now always calls `startForeground()`
before stopping when it has nothing to count. Stopping first crashes the app on Android 8+
when the service was started with `startForegroundService()`.

### Added after milestone 9 (asked for by the owner, 2026-12-03)
**P63. Redesign in Material 3 Expressive.** The prototype's look was a draft; the app now uses
`MaterialExpressiveTheme` with the expressive motion scheme, rounder shapes (cards 24 dp, heroes
32 dp) and a full warm colour scheme built around the brand yellow `#F6C22B`. What changed:
- **Readability fix.** Screens without a `Scaffold` (Settings, Plan) had no `Surface` setting
  the content colour, so their text rendered near-black on the dark background. The theme now
  wraps everything in a root `Surface`. Every text/background pair in both schemes is ≥ 4.5:1.
- **Icons:** Material Symbols Rounded as vector drawables (Apache 2.0, licence in
  `assets/licenses`), replacing text glyphs such as ↑ ↓ ✓. No icon library dependency.
- **Shell:** a large heading with icon buttons for Plan and Settings; the day tabs are a
  connected button group (scrolls sideways when a plan has more than four days).
- **Day:** a hero card with a progress ring and a big yellow "Up next" button; blocks get
  shape badges (`MaterialShapes`); lifts sit in segmented groups that animate open.
- **Rest timer:** a floating panel with a wavy progress line. The waves are still
  (`waveSpeed = 0`): constant motion next to a countdown was distracting.
- **Lists:** Settings and Plan use segmented list items; Plan editor rows, history rows and
  version rows follow the same pattern.
- **Secondary screens:** large collapsing top bars; one yellow button per screen for the main
  action (Import plan, Check plan, Accept plan, Save changes, Continue).
- Headings and labels are sentence case ("Past lifts", "The converter’s choices") instead of
  all caps, which reads better and is what TalkBack speaks.
Behaviour, wording of instructions, data and the 48 dp / 320 dp / TalkBack rules are unchanged.
`Screenshots.kt` renders every screen light and dark at 393 and 320 dp with Robolectric
(`./gradlew :androidApp:testDebugUnitTest -Pscreenshots --tests '*Screenshots*'`).

### Added for first-time and non-technical lifters (asked for by the owner, 2026-12-04)
The owner asked for the app to be easy for a lifter in India who isn't tech-savvy. Decided
with the owner: the AI import stays the core way in, made easier; simple English now
(translations later, as their own milestone, with a native speaker checking them); one-tap
logging with reps spare hidden; a "Watch how to do it" button.

**P64. One-tap logging** (replaces the reps grid of SPEC 8.2 and P47). The next set is one card:
a reps stepper (− / +, or type) that starts at today's aim for that set (first time and easy
weeks: the bottom of the rep range), and one big "Done · rest M:SS" ("Done · finish workout"
on the day's last set). A set done as planned is one tap. Saved sets are green rows ("10 reps ·
80 kg") that open the correction dialog (P44); later sets show their aim, faintly. After Done
the next set's card scrolls into view with the keyboard closed; the keyboard opens by itself
only when the weight is still empty. Reps spare (RIR) is asked for only with **Track effort**
on in Settings. Until the user chooses, it's on when the history already has an RIR, so a
lifter who logs it keeps it, and off for new users. Progression works without it (SPEC 6.2).

**P65. Plain words.** The engine's text (SPEC 6.5) and the screens were rewritten for someone
new to the gym, replacing the prototype's wording where it used jargon. "RIR" becomes "reps
spare" ("Stop each set when you could still do 1–2 more reps"; lift rows say "leave 1–2
reps"); "failure" becomes "until you can't do another rep"; a deload is an "easy week" (the
plan's own phase names, such as "Deload", still show); a program block is a "training
cycle"; "Stalled" is "Stuck"; supersets say "take turns, 1a → 1b". A "?" next to each gym
word opens a short explanation (`Term` in `ui/common/Help.kt`); Help lists them all.

**P66. "Watch how to do it"** under an open lift opens a YouTube search for the exercise
name ("<name> exercise proper form") in the YouTube app or the browser. Restbell still has no
INTERNET permission: the other app makes the request, and only when the user taps. Only the
exercise name leaves the phone; the privacy policy says so.

**P67. A guided way to get a plan from an AI** (adds to SPEC 8 screens 5–6; the liftplan/1
format, the validator and the review are unchanged). "My plan" (was "Plan") leads with one
yellow button, "Make my plan with AI" ("Change my plan with AI" once there is one), which opens
a three-step helper:
1. What to do: *I don't have a plan* (the AI designs one), *I have a plan from a trainer or
   the internet* (the AI converts it), or *Change my plan* (only with a plan).
2. A few taps: days a week, minutes, gym or home, experience, goal, and a free "anything
   else" box (injuries, lifts to avoid); for converting, a box to paste the plan into
   (or leave empty and attach a photo in the AI app); for changing, a box and example chips.
3. "Send to an AI app" opens Android's share sheet with the whole message (the bundled
   conversion prompt with the current plan filled in, and its last section replaced by what
   was asked: `ConversionPrompt.build`, `PlanRequest`); "Copy" is there too. Then "Paste the
   AI's answer" reads the clipboard and goes straight to the check and review.
The helper keeps its answers if Android closes Restbell while the user is in the AI app.
Restbell is also a share target for text ("Restbell plan"): sharing the AI's answer to it opens
the check with that text. When the check finds problems, "Ask the AI to fix it" sends the AI a
message with every problem and its field path (`ConversionPrompt.fixMessage`, at most 40);
nothing is fixed silently and nothing is imported. The helper asks the AI to write its notes
and warnings in simple English; the review calls them "Notes from the AI" and "Things to
check". "Copy the AI instructions", "Paste the AI's answer" and "Edit by hand" stay on My plan
for users who know the old way. No plans are built in: the owner chose to keep the AI import
as the way in.

**P68. Help and Settings.** A Help screen (the "?" in the top bar, and in Settings) has a
workout step by step, how getting a plan works, what to do if the timer doesn't ring (with
"Show the setup steps again"), and every gym word from P65. Settings has a "Workout" group
with the Track effort switch (P64).

**P69. First-run setup, one step per screen** (replaces the single onboarding screen of
SPEC 7.2 and P25). Welcome (what Restbell does in three lines, "No account, no internet, no
ads"), then numbered steps: *Let Restbell ring* (notifications and Alarms & reminders, as
before; "Skip for now" when either is off), *Keep the timer alive* (only on the phone makers
P28 lists: their battery-saver steps and "Open battery settings"; it replaces the one-time
battery dialog, which still shows for users who finished setup before this), and *Try it*: a
real 10-second rest, so the user locks the phone and hears it ring before their first workout
("It rang · Next" stops it; a running workout rest is never replaced). The last screen leads to
"Make my plan" (the P67 helper) or "Later"; with a plan already, "Start training". Help → "Show
the setup steps again" runs it again, and Back on its first screen closes it.

**P70. A plan made for the lifter: the questions and the rules** (asked for by the owner,
2026-12-04; extends P67). "Make me a plan" asks, one topic per page, every answer optional:
1. *Your goal*: build muscle / get stronger / lose fat, get fit / stay healthy; body parts to
   improve most (chest, back, shoulders, arms, legs, glutes, belly / core).
2. *Your week*: the weekdays they can train, or (days change) how many; minutes per workout.
3. *Where you train*: big gym / local gym / home; for a local gym or home, what it has
   (dumbbells, barbell, bench, rack, pull-up bar, cable, leg press, other machines, bands,
   kettlebell; the last three gym machines aren't offered for home).
4. *About you*: experience (new / 6 months–2 years / 2+ years) and "coming back after a
   break"; age range; pain or injury (lower back, knees, shoulders, elbows or wrists, neck,
   hips); health (high blood pressure, diabetes, heart problem, asthma, pregnant); "tell us
   more" only once one of those is ticked. A line says Restbell and the AI aren't doctors.
5. *A few more things*: the rest of the week (sitting job, physical work, sport, running or
   cycling, yoga); the split (only for lifters with 6+ months); exercises they want and don't
   want or can't do; anything else.
Each answer changes the message, not only its "About the lifter" list: `PlanDesign` turns the
answers into numbered rules with numbers (split from the days and back-to-back weekdays;
weekly hard sets per muscle 6–10 / 10–14 / 12–20 by experience, focus muscles at the top;
reps, effort and rest by goal; only the listed equipment; easy-to-learn lifts and a form cue on
every lift for beginners; 1–3 swaps per exercise for a busy gym; techniques only for 2+ years;
a block schedule with an "Easy start" after a break and an "Easy week" every 5–6 weeks; the
time check with the app's estimate; per-area pain advice; careful effort, no sets under 6 reps
and a doctor warning with a health condition, for teenagers and over-60s). The send page shows
"What the AI will know about you", with "Change my answers". The answers are kept on the phone
(not in backups: they're quick to give again) and go with "Change my plan" too, so a change
doesn't undo what suits the lifter; with "I already have a plan" they only help choose between
the plan's options and add warnings.
Not asked, on purpose: sex (the plan follows the body parts they choose instead), height and
weight (they matter for food, which the plan doesn't hold), current lifts or maxes (beginners
can't say; the app's starting-weight hint and double progression find the weights in a week or
two), diet. The real fit comes from the app over the weeks (progression, stuck lifts, easy
weeks), not from more questions.

### Added for public downloads (asked for by the owner, 2026-12-06)
**P71. APKs on GitHub Releases.** Public downloads are the release build, never the debug one:
the debug APK is "Restbell debug", is debuggable, carries the owner's plan and history
(`examples/` as debug assets) and a debug menu that loads them, and is signed with the debug key
committed to this public repo, so anyone could sign a fake update. The release APK is signed
with a key made for GitHub downloads, kept by the owner, not in the repo (fingerprint and steps
in `docs/release/github-releases.md`). Releases stay marked pre-release until they've run on a
few phones. This session can't create releases or change repository settings, so the owner
publishes them on GitHub; the APK, notes and checksum are prepared here.


### Added for a seamless AI hand-off (asked for by the owner, 2026-12-14)
The owner asked for the step from the AI back to the app to be as seamless as possible, for
someone who has never done it. The liftplan/1 format, the validator (strict, nothing fixed) and
the review are unchanged.

**P72. Fewer steps, and a plain answer to every way the hand-off goes wrong** (extends P67).
- **The answer is found by itself.** After Restbell sends or copies a message for the AI, it
  waits up to 2 hours for the answer. When Restbell gets the focus back (the plan helper's last
  page, or the paste screen) and something was copied since it asked, it checks it without a tap,
  if it may hold a plan (or is a chat link, to explain). It looks at the clip's copy time first
  (`ClipDescription.getTimestamp`, no "pasted" notice) and reads the text only for a new clip,
  once. The waiting time is kept in preferences, since Android may close Restbell while the AI
  app is open. "Paste the AI's answer" stays for phones where this doesn't work.
- **AI apps by name.** The helper shows "Send to ChatGPT" (and up to two more of ChatGPT,
  Gemini, Claude, Meta AI, Perplexity, DeepSeek, Grok, the one used last first) for those
  installed, opening the app with the message typed in. An app that doesn't take shared text gets
  "Copy and open …". "Another app" opens the share sheet; Copy stays. With none installed, the
  share sheet leads and "Get ChatGPT" / "Get Gemini" open the Play Store. The manifest's
  `<queries>` names these packages, so nothing else on the phone is visible to Restbell.
- **What was pasted, in plain words** (`PastedAnswer`, before the validator): Restbell's own
  message ("send it to the AI first", with the send buttons), a chat link from an AI app's Share
  button ("tap Copy, not Share"), a backup file ("restore it in Settings"), no plan at all (the
  AI asked a question or wrote prose), an answer cut off (copied too early, or the AI stopped:
  closed code block = finished; otherwise more than one brace still open = cut off), or a whole
  plan with mistakes. Restbell's message holds the current plan, which is valid: before this it
  would have been "imported" as an unchanged plan.
- **The fix message stands on its own.** The share sheet opens a new chat in ChatGPT and
  Gemini, where the AI has never seen the first message, so P67's "send it back to the same chat"
  didn't hold. The fix message now carries the problems, the plan as the AI wrote it and the
  prompt's format and rules. The short follow-ups for a cut-off answer or no plan need the earlier
  messages, so they are copied and the AI app used last is opened where it was left.
- **The prompt states every limit the validator enforces** (lengths of rest_text, swaps,
  decisions and warnings, days 1–7, blocks 1–12, phases…), "rir" with a plain hyphen, and how to
  answer: straight away without questions, in the chat (not a canvas or file), never shortened
  with "...", optional keys at their default left out to keep it short. A test keeps the prompt in
  step with the validator.
Not done, on purpose: fixing an AI's mistakes in the app (P2, P3), even ones with one meaning
such as an en dash; built-in plans (P67).

### Restrictions lifted (decided by the owner, 2026-12-14)
**P73. Offline is not Restbell's identity.** The owner lifted the limits that were set for the
app. What Restbell is for is unchanged: the rest timer, and running a plan. These are **no longer
rules**: no INTERNET permission and no network libraries (SPEC 1, SPEC 10); no server and no
accounts; no LLM called from inside the app (SPEC 1); no cloud backup (P37); no built-in plans
(P67); "keep the app small" (no analytics, ad or chart libraries); and the "not done, on purpose"
list at the end of P72 (fixing an AI's mistakes inside the app). Each one comes back in only as
a new decision that says what is added, who pays for it, and what leaves the phone.

Kept, because they cost the lifter nothing and protect their data (the owner can still overrule
any of them): never lose data, no destructive migrations, safety backups before risky
operations, history belongs to the exercise id; the strict validator is the gate before any plan
is saved, whoever wrote it, an AI in the app included (it may ask the AI to repair its answer,
but the plan the lifter reviews is the one that passed, never a silently altered one); `shared`
stays pure Kotlin and takes "today" as a parameter (it can then also run on a server); tests,
320 dp, TalkBack and touch targets; the committed debug keystore; the release key never in the
repo.

Still binding, from outside: Google Play policy (exact alarms, foreground service types, the data
safety form, which must name any data sent off the phone, such as answers sent to an AI
provider, and in-app reporting of AI-generated content), privacy law for health and fitness
data (consent before it leaves the phone), Android makers' battery limits, and an AI's cost,
latency and mistakes.

Nothing ships from this decision on its own: the manifest still removes INTERNET and the privacy
policy still says nothing leaves the phone, so the store listing stays true, until a feature
that needs the network is decided and built. The redesign of getting a plan (an AI called from
the app) waits on the owner: who pays, which AI provider, and whether copy and paste stays as
the free fallback.
