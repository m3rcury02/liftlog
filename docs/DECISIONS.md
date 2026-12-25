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

**P37. No cloud backup** (by Android; since P87 the lifter can sign in to back up to their own Drive).
Android Auto Backup to Google Drive is off ("no data leaves the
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

### Added: several plans, less copying (asked for by the owner, 2026-12-21)
**P72. Several plans, one in use** (the owner chose "one active, quick switch"). The phone keeps a
list of plans (gym, home, travel). One is in use and the workout screen runs it. Each plan has its
own next day, training-cycle dates, hand edits (P9, P55) and versions. Lifts and their history
are shared by all plans.
- With two or more plans, a chip with the plan's name sits at the top of the workout screen: tap
  it to switch, or to "Manage my plans". With one plan nothing is added to the screen.
- My plan lists the plans. The one in use is changed there; another one can be used, renamed or
  removed. Removing (a second tap) only takes it off the list: its versions and sessions stay and
  "Put back" undoes it. The plan in use can't be removed.
- When a checked plan is reviewed, the lifter picks what to do with it: **update** the plan in use
  (a new version, as before), **add it and use it now**, or **add it for later**. The choice starts
  on what was asked for in the plan helper ("Change my plan": update, "Make me a plan": add and
  use). Otherwise it's an update if at least half of the current plan's lifts are still in it. An
  earlier version can only replace the plan it belongs to. A new plan whose name is taken gets
  "(2)": two plans with one name can't be told apart.
- "Past lifts" are lifts on none of the plans. All lifts shows "On your other plans" apart.
- Database version 2: a `saved_plan` table, and `plan_id` on `plan_version` and `session`. The
  migration only adds; what was on the phone becomes the first plan. `settings` is only used
  before there is a plan.
- A plain switch writes no safety copy (P13): it changes nothing that can be lost.
- Found on the way: "Plan accepted…" was sometimes never shown, because it was sent before the
  workout screen was there to show it. Messages now wait for it.

**P73. How a plan reads the shared history.** The last weight carries over between plans: 80 kg
on the gym plan is the starting point on the travel plan. Three things are read per plan:
- Next day and "next set" use only the plan's own sessions: another plan's "Day A" is another day.
- A session counts as an easy week by the cycle of the plan it was done under.
- Progress, stalled and "went backwards" skip sessions done under another plan that asks for
  different reps, as D2 does between days: 60 kg × 15 says little about 6–8 reps. If there is
  nothing else to go by, the latest session is used after all.

**P74. Backups carry every plan.** With one plan the file is the same `liftlog-backup/1` as
before, so older versions of the app still open it. With more it's `liftlog-backup/2`: `plan` is
the one in use, `plan_id` its id, `other_plans` the rest (id, dates, removed or not, plan), and a
log entry's `plan` says which plan it was done under when that isn't the one in use. An id is the
time the plan was added, so importing twice adds a plan once. Imported plans go on the list and
never change which plan is in use. A `/1` backup doesn't name its plan: its history goes to the
plan with the same name, else to the one in use. An older app refuses a `/2` file with an error
instead of losing part of it. A lift done in two workouts on one date is now kept twice.

**P75. The training cycle when switching.** A plan used for the first time starts at week 1 that
week. One used in the last 2 weeks keeps its dates. After a longer break the app asks: start at
week 1, or carry on. It doesn't guess, because the weeks away may or may not have been training.

**P76. Today's sets of a lift stay in one session.** Start a lift on one day or plan, switch, and
the next set goes into the session it was started in. Otherwise the second session would begin at
set 2 and count as a workout of its own.

**P77. Getting to the AI and back with one copy instead of two copies and a paste.** The owner's
limit: users don't always have an API key, so nothing may need one; permissions are fine.
- *Out*: one button per AI app on the phone (ChatGPT, Gemini, Claude, Perplexity, DeepSeek, Grok),
  the last used on top. It opens that app with the message in it. An app that doesn't take text
  is opened with the message copied. "Another app" is the share sheet. The manifest names those
  six apps in `<queries>`; it doesn't ask to see all apps.
- *Back*: after a message was sent, Restbell looks at the clipboard when it comes back to the
  front. If the text was copied after the message was sent, within 24 hours, and has a plan in
  it, the check opens by itself. Each copied text is read once, anything else is dropped, and
  without a sent message the clipboard isn't touched. Android 12+ shows its own "pasted from"
  notice. "Paste the AI's answer" stays as the way in when this doesn't work.
- "Ask the AI to fix it" uses the same buttons. The message now holds the instructions, the
  answer and its problems, because the AI app may open a new chat; "copy" still gives the
  short one for the same chat. (P82 turned this round: the same chat first.)
- The message lists the ids of lifts outside the plan (past lifts, other plans), so the AI reuses
  them and their history carries on. A plan that changes what a known lift's weight means (per
  hand or total) gets a warning in the review.
- A link to a chat gets an explanation, as Restbell can't open it. ChatGPT's Share is said to send a
  link and not the text (from guides, not checked on a phone), so the copy is the main way back.
- *Looked at and not done.* Calling an AI from inside the app: with the owner's own key it could
  be taken out of a public APK; through Firebase AI Logic it works without user keys, but needs the
  INTERNET permission, a Google project the owner runs and answers for, and sends the lifter's
  health answers through it. On-device Gemini Nano takes about 4,000 tokens, too few for the
  instructions and a plan, and only on some phones. Android AppFunctions (Gemini handing the plan
  straight to Restbell, no internet permission) fits best, but is a developer preview on Android 16+.

**P78. Plan files.** The check also takes a file: "Open a plan file", a `.json` file shared to
Restbell, or one tapped in a chat or file manager. Only `content://` addresses are read, up to
2 MB, and the text goes through the same checks as a pasted answer. Restbell offers itself for
`application/json` only, not for every text file. A backup opened this way is recognised and
points to Settings → Import backup.

### Added for the Play release (asked for by the owner, 2026-12-15)
**P79. Play upload key, API access and store graphics.** (Was P74 on its own branch.)
Restbell is on the owner's own Play developer account, the same one as Rupo. The first bundle (1.0.0, versionCode 1, built from `main`) went to internal
testing by hand, as Play requires for a new app. Its upload key was made in a cloud session:
alias `upload`, certificate SHA-256
`A5:D6:56:38:25:16:54:AB:76:63:C0:14:B6:81:C5:0E:4E:DE:F7:06:A3:58:AA:F1:EB:48:38:CE:F5:86:B2:66`.
The owner keeps the key and password, and adds them to the cloud environment as
`RESTBELL_UPLOAD_KEYSTORE_B64` and `RESTBELL_UPLOAD_PASSWORD` for sessions that sign updates;
never in the repo. Cloud
sessions reach the Play Developer API with Rupo's service account (`rupo-publisher@…`, key in
`PLAY_PUBLISHER_KEY_B64`). It needs app permissions on Restbell for the testing tracks and the
store listing, and is not given production release rights. The store listing text is `docs/release/store-listing.md`; its phone
screenshots come from `StoreScreenshots.kt` (P85; 1080 × 1920, Play refuses a long side over twice the
short one). R8's mapping file travels inside the bundle (`BUNDLE-METADATA`), so Play
deobfuscates crashes without a separate upload; the API refuses one for a bundle already
uploaded anyway.

**P80. Release 1.1.0 (versionCode 2)** (asked for by the owner, 2026-12-22): several plans and the
one-copy AI hand-off (P72–P78), with the reworked prompts and the free AI apps in mind (P81, P82). Unless the owner says otherwise it goes to internal testing first,
because it's the first release that migrates the database, and to the closed test once the owner
has updated their own phone over 1.0.0 and found their plan and history intact. Its "What's new" text is in
`docs/release/whats-new.md`. The privacy policy on `main` must be the 22 December version before
testers get it: it's the one the Play listing links to, and it's where the clipboard reading is
explained. Not in this release: the unmerged branches `ccr-6eaee5c7-pmhalt` (ready-made plans,
skip a lift, report a problem, backup reminder) and `claude/serene-hopper-wx6puc` (another
version of the AI hand-off, partly taken over in P82, and the end of the offline rule). Both number their decisions from
P72, so they need new numbers when merged.
*Status, 2026-12-23*: on internal testing, built from `2bf752b` by the Release bundle workflow. The
upload key is now in GitHub's repository secrets (`docs/release/signing.md` 2b), so the environment
variables named in P79 aren't needed. The closed test still has 1.0.0. Replaced on internal testing by
1.2.0 the same day (P84), so the check before the closed test is now done on 1.2.0.

**P81. The prompts say how the answer is judged** (2026-12-22, from a December 2026 prompting
guide on claude.dev; kept for the free AI apps of P82). The messages go to whichever AI app the lifter
has, often a free one, so only the advice that helps any model was taken:
- *Give it the full problem and the pass list.* The prompt says what happens to the answer (a
  program rejects the whole plan over one wrong value, then the lifter trains from it) and states
  every limit in `PlanValidator`. Several were missing, so an AI could fail on a rule it had never
  been told. A test tries the limits on the validator and looks for them in the prompt. The
  wording started from the 14 December branch (`claude/serene-hopper-wx6puc`).
- *Say that nobody will answer questions.* The one exception: a plan to convert that isn't there.
  The AI asks for it instead of making one up.
- *Say how much to check.* One pass over a short list before answering, and no text about it.
- *Whatever isn't mentioned stays as it is.* For a change and for a fix. "Keep every id" became
  "a different exercise never takes over an old one's id": swapping leg press for lunges must not
  give the lunges the leg press's history.
- *Point back to the rules instead of repeating them.* The fix message for the same chat.
- *Ask what doesn't match up.* Converting did already; designing now also asks where the answers
  and the rules couldn't all be met.
- One opening for all four jobs. "You convert a training plan" also stood above a request to
  design one.
Not taken: leaving the "how" open. The article gives a strong model a goal and lets it find the
way; P70's numbers (sets, reps, rest, pain advice) stay, because they make every AI build the same
kind of plan, and they keep it careful for beginners and people with health problems. Also not taken:
subagents, long runs, second review rounds and API settings, which a chat app doesn't offer.

**P82. Made for free ChatGPT and free Gemini** (asked for by the owner, 2026-12-22: "the users are
probably going to use free chatgpt and free Gemini"). What those allowed in December 2026, from
OpenAI's and Google's own pages:
- ChatGPT Free: unlimited text chats, 3 file uploads a day, a chat of 27,000 tokens with the answers
  included. A paste over 10,000 characters becomes a file.
- Gemini without a plan: a chat of 32,000 tokens. Its use limit has no published number, and long
  messages use it up faster.

So the scarce things are files and long messages, not the number of messages:
- *Under 10,000 characters* (`ConversionPrompt.FREE_LIMIT`, with a test). Each job sends only its own
  sections. Only a change sends the whole current plan; a new plan gets its lift and day ids, which
  is all the history needs. Plans go out without indentation, and the AI is asked to answer that way,
  so it's less likely to be cut off. Ids of past lifts fill the room that's left.
- *Longer when it has to be.* A change to the owner's plan (25 lifts) takes about 12,000 characters,
  7,500 of them the plan. It's never shortened. The screen says that ChatGPT may turn the message
  into a file.
- *Follow-ups go to the same chat.* That chat has the instructions and the plan, so the message is
  short. Sending would open a new chat, so it's copied and the AI app reopened where it was left.
  "Can't find the chat?" still sends everything to a new one.
- *Each thing that goes wrong has its own card and next step* (`PastedAnswer`, from the 14 December
  branch): cut off, no plan in it, a link, a backup, Restbell's own message, mistakes. The own
  message matters most: its example is a valid plan and could have been imported as the answer.
- *No AI app:* "Get ChatGPT" and "Get Gemini" open the Play Store. The photo tip says that free apps
  take only a few photos a day.

Checks stay as strict as before. **Not tested on the real apps**: whether text shared to ChatGPT (and
not pasted) also becomes a file, whether reopening it shows the same chat, and how often a free model
gets the plan right first time. All three are in `docs/phone-checks.md`.

**P83. A form tip goes on the lift** (asked for by the owner, 2026-12-23). On 22 December one "design a
plan" message went to each app's website, with a made-up lifter. Gemini's plan passed the check first
time. ChatGPT's failed on one slip, twice: `cue` on an exercise instead of on the lift. Our own rule
invited it, since it named `cue` under the heading "Exercises". The instructions now say where it goes,
and with that wording ChatGPT passed first time. If it still happens, the check says where the key
belongs, not "Did you mean "id"?". It isn't moved by itself: nothing is fixed silently.
That was one answer per version, so it isn't a success rate, and the service used doesn't say which
model answered. Seen but not changed: both ChatGPT plans ran 63 to 75 minutes a day when 60 were asked
for, and Gemini's page shows JSON as a tree, so text selected by hand there may not be readable.

**P84. The 1.2 redesign: four places, and a logger that fills the screen** (asked for by the owner,
2026-12-23: "Upgrade the ui ux fully so it is practical and feels premium to use"). It replaces SPEC 8
screens 1–3 and 5 where they differ, and the layout parts of P29, P44 and P64. What the app does,
stores and calculates is unchanged.
What was in the way at the gym: a lift opened inside the day's list, in the strip left between the
header and the rest bar, so on a small phone the reps and Done were never on screen together. The
day's first lift was half a screen down. Plan, Settings and "All lifts" were small icons and a tab.
- *Four places in a bottom bar:* Workout, Progress (it was the "All lifts" tab), Plan, Settings. The
  running rest sits above the bar in all four; tapping it opens the next set. Help is on Workout and
  in Settings. Back goes to the screen you came from (a short back stack), and from a place to Workout.
- *The logger has the whole window* (`LiftScreen`). Weight and reps are two big steppers, one set at a
  time. Done stays at the bottom, in reach of a thumb, with the rest above it in the same panel (time,
  −15, +15, Skip). A test holds it to this: in a 320 × 640 dp window, during a rest, on a lift with a
  warm-up done for the first time, weight, reps and Done are all visible without scrolling. The sets are
  a row of pills: green ones are saved (tap to correct). The lifts of a superset are a switch at the
  top. Done still moves on by itself (6.1).
- *One yellow action per screen.* On the day that's "Start workout" / "Up next", always at the bottom.
  Chosen tabs and chips are black or white instead. When the rest is over its panel turns yellow, so
  Done turns dark to stand out.
- *Holding − or +* keeps stepping. Steps tick, Done gives a firmer buzz, a refused set another one.
- *Calmer look:* quieter neutrals instead of beige, no icon discs except where the colour means something
  (a warning, the plan in use), lift rows without the effort (it's in the logger), no extra
  letter-spacing, figures of one width in the text face. The mono face is only for the pasted plan. The
  training week is one line that opens.
- *Movement:* a new screen or lift fades and slides in (240 ms). The old one is dropped at once, not
  cross-faded, so its messages and effects never run twice. Android's "remove animations" turns it off.
- *The "Rest over" notification* now really opens the next set, wherever the app was (SPEC 7.1);
  before, it only brought the app to the front.
Considered and left out: an app-wide "gym mode", swiping between sets (too easy to do by accident with
a set half typed), and streaks or scores (not asked for, and they would reward training on rest days).
**Seen only in rendered pictures and tests, not on a phone**: how the buzzes and the movement feel.
*Status, 2026-12-23*: 1.2.0 (versionCode 3) is on internal testing, built from `b44fd31` by the Release
bundle workflow. It's 1.2.0 and not 1.1.1 because the whole interface changed. versionCode 3 is used up:
the next upload needs 4. The store listing's screenshots were redone after it (P85).

**P85. Store screenshots: the 1.2 design, with headlines and made-up training** (asked for by the owner,
2026-12-24). Seven pictures, made in one go by `StoreScreenshots.kt`: the real app in a plain frame
under a headline of two short lines, which stays within the top fifth.
- *Made-up training* (`StoreSample`): the old ones showed the owner's own plan and history from
  `examples/`. The sample is nine ordinary weeks of a common three-day plan.
- *No debug menu:* the old ones showed the ⋮ menu, which only debug builds have. `DebugTools.showMenu`
  turns it off for these pictures.
- *Headlines say only what the app does.* No ranking, price or "no ads" claims, which Play doesn't
  want in store graphics, and no other company's name ("an AI app").
*Status, 2026-12-24*: on the Play listing (en-US phone screenshots), which all tracks share. Google may
still review them. The feature graphic is still the old one.

**P86. Every release goes to the closed testers too** (the owner, 2026-12-24: "Push all to closed testers
always"). A release goes to internal testing and, in the same session, to the closed track, without
waiting for the owner's own phone check. That replaces the order in P80. Production stays the owner's
alone (P79). Because nobody has tried a build on a phone before testers get it, a release needs `check`
green on the exact commit, the bundle's signature, version and permissions checked, and, when the
database changes, its migration tests. Play can't take an update back: a mistake needs a new versionCode.
- *Status*: 1.2.0 (versionCode 3) is on both tracks since 2026-12-24.
- *One person, one test.* The owner's internal and closed testers are the same people. Google's help says
  that someone who opts into the internal test "is no longer eligible to receive an open or closed test"
  until they opt out of it and into the other (answer 9845334, read 2026-12-24). It doesn't say whether
  they still count towards the 12 testers for 14 days, so testers belong in the closed test only.
  `docs/release/closed-test.md` says how to move them without losing their log.

**P87. Backup and sync through the lifter's own Google Drive** (asked for by the owner, 2026-12-25: "add
Google sign in so people can backup and sync their data"). This ends SPEC 1's "no accounts, no cloud sync,
no INTERNET permission" and changes P37. The owner had already lifted those rules on 2026-12-14, in a
decision that was never merged (branch `claude/serene-hopper-wx6puc`, numbered P73 there).
- *Optional.* Off until the lifter signs in, in Settings or on the last step of the setup. Everything works
  without it, and nothing is sent before it. The rest timer doesn't know it exists.
- *No server.* The copy is one file in the app's own hidden folder in the lifter's Drive. Restbell can reach
  nothing else there (`drive.appdata`, which Google lists as non-sensitive), and the owner can't see
  anybody's log. Own accounts on a server were turned down: they'd cost money every month and make the
  owner answerable for strangers' health data. Android's own cloud backup (P37) stays off: it needs no
  sign-in, but it only restores on a new phone, doesn't sync, and the lifter can't see whether it worked.
- *Small.* Google Play services' sign-in library is the only new one. Drive is called with Android's own HTTP
  client, and syncing in the background is a plain Android job. Play services keep the tokens.
- *Merging* (`SyncMerge`, pure): every plan, exercise and log entry carries when it last changed, and the
  latest change wins. **An entry is only taken off a phone because it was deleted on another one, never
  because it's missing from the copy.** A deleted copy, a wiped phone, or two phones uploading at once
  therefore can't delete anything. Two phones that changed the *same* lift of the same workout while
  both were offline: the later change wins as a whole.
- *What changed since the last sync* is found by comparing with a note of it (`files/sync/last.json`), so the
  database didn't change (still version 2). Losing the note costs nothing: the next sync counts as the first.
- *First sync* with training on both sides: everything is kept. The same plan, or the only one with that name,
  is one plan, because a one-plan backup imported on a new phone gave it a new id. The plan in use in
  Drive stays in use.
- *Files are never overwritten.* A sync reads every file in the folder, adds the merged one and only then
  deletes the ones it read. A file that can't be read, or is from a newer Restbell, stops the sync before
  anything is changed. A new copy must read back correctly before it goes up.
- *Deleting the copy* signs this phone out before a waiting sync gets its turn, or that one would put the copy
  back. Another phone that's still signed in does make a new copy; the question before deleting says so.
- *Safety copies* before a sync changes or removes anything on the phone, in their own folder
  (`files/safety-sync`, last 5), so they don't push out the ones from imports and plan changes (P13).
- *When:* on opening the app (at most every 10 minutes) and five minutes after leaving it, once there's a
  connection. Every set turns the screen off, so without the wait a workout would be twenty uploads.
- *A backup that quietly stopped is worse than none:* Settings gets a dot in the bottom bar when a sync needs
  the lifter, or when none has worked for three days.
- *Not synced:* timer settings (they belong to the phone, P11), answers to the AI questions (they can name
  health conditions), and older plan versions.
- *Signing certificates:* Play signs Restbell with three (Android 17 has its own two), and Google must know
  all of them. `docs/release/google-sign-in.md` has them and the owner's steps.
- *Status, 2026-12-25*: built and tested against a stand-in for Google Drive. **Never run against the real
  Google**, which needs the owner's set-up first. Not released: before it goes to testers, the set-up,
  the Data safety form, the listing text and screenshot 7 must be done.
