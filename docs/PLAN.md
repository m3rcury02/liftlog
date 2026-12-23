# Implementation plan

Follows the milestones in `PROMPTS.md`. Behaviour is in `SPEC.md` and the resolved gaps are in
`docs/DECISIONS.md`. This file only covers *how*: modules, classes and the order of work.
Root package: `io.github.m3rcury02.liftlog` (written `…` below).

## Gradle layout

```
settings.gradle.kts            :shared, :androidApp
gradle/libs.versions.toml      every version in one place
build.gradle.kts               plugin aliases (apply false), ktlint
shared/                        Kotlin Multiplatform, commonMain only (pure Kotlin)
  build.gradle.kts             targets: jvm() for fast tests + Android library target
                               (iOS targets added later; commonMain stays iOS-ready)
  src/commonMain/kotlin/…      plan/, backup/, engine/
  src/commonTest/kotlin/…      unit tests (kotlin.test); fixtures read from /examples
androidApp/
  build.gradle.kts             Compose, Room (KSP), Robolectric for JVM tests
  schemas/                     exported Room schemas (committed)
  debug.keystore               shared debug signing key (DECISIONS P34)
  src/main/…                   app code, no INTERNET permission
  src/debug/…                  timer test screen, "load sample backup"
  src/test/…                   Robolectric: DAO, migration, repository, Compose UI tests
.github/workflows/ci.yml       ktlint, shared tests, app unit tests, debug APK artifact
docs/                          DECISIONS.md, PLAN.md, timer-tests.md
```

Dependencies: Compose BOM + Material 3, Navigation Compose, Lifecycle ViewModel, Room 2.7+
with KSP, kotlinx.serialization-json, kotlinx-datetime, kotlinx-coroutines, AndroidX
DataStore (timer state and preferences), Robolectric and Compose UI test for JVM tests. No
network, analytics or chart libraries. Dependency injection is a hand-written `AppContainer`.

## `shared` main classes

**`…plan`** (SPEC 3, 4)
- `LiftPlan`, `ExerciseDef`, `PlanDay`, `PlanBlock`, `PlanLift`, `BlockSchedule`, `Phase`: the
  `@Serializable` models. Enums `Load`, `Warmup`, `Technique`, `SetsRule`. `Rir(lo, hi)`
  parses `"N"` and `"N-M"`.
- `JsonExtractor`: pasted reply → JSON text (fenced block, then brace matching, strips the BOM).
- `PastedAnswer`: why a paste can't be used (cut off, no plan, a link, a backup, our own message).
- `ConversionPrompt`, `PlanDesign`, `CompactJson`: the messages for the AI, short enough for free apps.
- `PlanValidator`: walks the `JsonElement` tree and returns `ValidationResult(errors, warnings)`
  of `Problem(path, message)`. It decodes to `LiftPlan` only when there are no errors.
- `PlanSummary`: sets per day and week, weekly sets per exercise, estimated minutes per day.
- `PlanDiff`: kept (with renamed / moved / changed flags), new, retired and possible
  duplicates. `NameMatcher` handles the normalisation; `Remap` applies "same lift".

**`…backup`** (SPEC 5.1)
- `Backup`, `BackupSettings`, `BackupExercise`, `BackupLogEntry`, `BackupSet`, plus
  `BackupCodec` (strict parse and validate, encode).
- `BackupMergePlan`: pure. Given what's already stored, it computes what to add, the exact
  duplicates and the clashes (D4). The app applies the result in one transaction.

**`…engine`** (SPEC 6). Every function takes `today: LocalDate` and its data as arguments.
- `History` / `SessionLog`: logs as the engine sees them (exercise, date, day id, sets, time),
  plus `workingWeight` (D1).
- `Phases`: `phaseAt(date, schedule, settings)` → `PhaseInfo(block, week, phase)`.
  `applyPhase(lift, phase)` → `EffectiveLift` (sets, RIR, techniques on, hold load).
  `isDeloadSession`, and "next week where…" for the milestones line.
- `Order`: block labels (`1`, `2a`), `nextDay`, `nextStep`.
- `Progression`: `plan()` → `Suggestion` (First, AddWeight, SameWeight, TooHeavy, Deload)
  with weight, per-set aims and the "had reps to spare" flag.
- `Stall` (`stalled`) and `Regression` (`regressedThisWeek`).
- `LiftNotes`: warm-up, effort, technique, rest and stall text, and the ordered note list
  (SPEC 6.5), with the prototype's wording.
- `Plates`: plates per side. `Format`: `num`, `fmtClock`, `halfMin`, `roundTo`.
- `WeeklySets`: data for the weekly sets chart (milestone 7).

## `androidApp` main classes

- **`timer/`**: `RestTimerState` (end as epoch ms, total, day, up next; kept in DataStore),
  `RestTimerController` (start, ±15, skip, restore), `AlarmScheduler` (`setAlarmClock` and
  `canScheduleExactAlarms`), `RestAlarmReceiver`, `TimerActionReceiver` (notification
  actions), `RestAlertService` (shortService: sound and vibration for up to 30 s),
  `FallbackCountdownService` (specialUse, used when exact alarms are refused),
  `TimerNotifications` (channels, live countdown with chronometer, "rest over"),
  `RescheduleReceiver` (boot, time or timezone change, app update, exact-alarm permission
  granted).
- **`permissions/`**: `OnboardingScreen` (notifications and exact alarms, explained),
  `PermissionState` (re-checked in `onResume`), `OemBatteryGuide` (detects the maker, opens
  the right settings screen).
- **`data/`**: `LiftLogDatabase`; entities `ExerciseEntity`, `PlanVersionEntity`,
  `SessionEntity`, `SetEntryEntity`, `SettingsEntity`; matching DAOs; `Converters`.
  Repositories `LogRepository`, `PlanRepository`, `SettingsRepository`, `BackupRepository`
  (files through the Storage Access Framework, safety copies per P13).
- **`ui/`** (layout: P84): `AppRoot` (back stack), `AppFrame` (the four places, bottom bar), `theme/`
  (colours, type, fonts). `day/` (`WorkoutPlace`: header and day buttons; `DayScreen`: the list;
  `LiftScreen`: the logger; `DayModel`, `PlateDiagram`). `rest/` (`RestBar`, and `RestDock` in the logger).
  `progress/` (`LiftChart`, `WeeklySetsChart`, `HistoryList`). `all/` (`AllLiftsScreen`,
  `ProgramBlockCard`). `plan/` (`PlanScreen`, `ImportFlow`, `DiffView`, `VersionHistory`).
  `editor/` (`EditLiftScreen`, `PlanEditor`). `settings/` (`SettingsScreen`).
- **Several plans** (DECISIONS P72–P76): `SavedPlan`, `PlanStore` and `SeveralPlans` (the
  migration) in `data/`; `Program.comparable` and `CycleStart` in `shared`; `PlanSwitch` in
  `ui/plan/`, the plan switcher in `WorkoutPlace`.
- **AI hand-off** (P77, P78): `SendToAi`, `CopiedAnswer` in `ui/plan/`, `Links.aiApps`,
  `PlanFile` in `data/`, `ConversionPrompt.fixRequest` and `isAnswer` in `shared`.
- **`AppContainer`** (manual DI), **`MainActivity`**, and an `AppNav` graph.

## Milestones

| # | Delivers | Proven by |
|---|----------|-----------|
| 1 | Project skeleton, version catalog, ktlint, CI. Rest timer on a debug screen (30/90/180 s, −15/+15/Skip, exact-alarm flow and fallback). `docs/timer-tests.md`. | CI green; you run the 6 phone tests from SPEC 7.3 |
| 2 | liftplan/1 and backup models, extractor, validator, summary, diff | 22/20/23 = 65 sets; backup parses; one test per rule |
| 3 | Training engine | SPEC 6.6 cases first, plus edge cases found while porting |
| 4 | Room, repositories, first plan version, backup export/import and merge, migration test setup | Example backup: 28 exercises (3 archived), 53 entries / 142 sets; importing twice adds nothing |
| 5 | Day screen, inline logger, rest bar wired to the timer; debug "load sample backup" | Compose UI test for the 1a,1b,1a… order; a real workout |
| 6 | Plan screen: import flow, export, copy conversion prompt, version history | Tests for diff decisions; import your plan again |
| 7 | Progress charts, history edit/delete, weekly sets, All lifts, block card | UI tests; check against the prototype |
| 8 | Plan editor and settings | New version per save; "keep mine" on the next import |
| 9 | Release prep (asks for name and icon first) | Checklist in SPEC 9 |

Every milestone ends with tests passing, a commit on the working branch, and a short list of
what to check on the phone.

### Milestone 1 order (the risky one first)
1. Install the Android SDK in the container; pick current stable AGP, Kotlin, compileSdk and
   targetSdk.
2. Skeleton that builds: `:shared` with one trivial test, `:androidApp` with an empty Compose
   screen, ktlint, CI.
3. Timer: state and controller → alarm scheduling → alert service → ongoing notification with
   actions → reschedule receiver → exact-alarm onboarding and fallback service → debug screen.
4. JVM tests for the controller's time maths (±15 past zero, restore after process death,
   reschedule only if the end is in the future).
5. Debug APK as a CI artifact; install steps for you; `docs/timer-tests.md`.
