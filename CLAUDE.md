# Restbell (Android)

Store name **Restbell** (DECISIONS P59); the code, package and file formats keep the original
"liftlog" names. A gym logger for one lifter. An LLM converts a training plan into strict `liftplan/1` JSON;
the user pastes it in, and the app runs it: next lift, weight and reps, double progression,
block phases, progress charts, and a rest timer that rings with the screen off, in silent
mode, with the app swiped away. That timer is why the app exists. v1 shipped with no accounts,
no server and no INTERNET permission; since DECISIONS P73 those are not rules any more, only how
it shipped. Network, a server and an AI inside the app are allowed when a decision records them.

## Where things are decided
- `SPEC.md`: source of truth for behaviour. Read the section for the task before coding.
- `docs/DECISIONS.md`: resolved gaps and contradictions. **Precedence: DECISIONS > SPEC >
  reference.** Record every new decision there, not only in chat (conversations are cleared
  between milestones).
- `reference/lift-log.html`: working web prototype. Port its behaviour and user-facing
  wording, not its code style. If neither SPEC nor reference covers something, stop and ask.
- `docs/PLAN.md`: modules, main classes, milestone order. `PROMPTS.md`: the milestone prompts.
- `examples/`: the lifter's real plan and history. Both must always import cleanly.
- `prompts/plan-import-prompt.md`: the conversion prompt, bundled as an app asset.

## Modules
- `shared/` (Kotlin Multiplatform, `commonMain`): plan models, JSON extraction, validator,
  summary, diff, backup format and merge planning, training engine (progression, stall,
  regression, phases, next set, notes text, plates). Pure Kotlin, fully unit tested.
- `androidApp/`: Compose UI (Material 3), Room database, rest timer (AlarmManager, foreground
  services, notifications), backup files (Storage Access Framework), permissions onboarding.
- Root package `io.github.m3rcury02.liftlog`. Debug builds add the `.debug` id suffix.

## Commands
```
./gradlew ktlintCheck                      # formatting (ktlintFormat to fix)
./gradlew :shared:jvmTest                  # shared unit tests (fast; run these constantly)
./gradlew :androidApp:testDebugUnitTest    # Robolectric: Room, migrations, Compose UI
./gradlew :androidApp:assembleDebug        # APK at androidApp/build/outputs/apk/debug/
./gradlew check                            # everything CI runs
```
Cloud containers have no Android SDK and may get HTTP 429 from Maven Central: follow
`docs/dev-setup.md` first. CI (`.github/workflows/ci.yml`) runs `check` and uploads the debug
APK; `docs/install.md` tells the owner how to put it on the phone.

## Ground rules (SPEC 10, plus decisions)
- `shared` never imports Android or JVM-only APIs. Engine functions take `today` and data as
  parameters; no hidden clocks.
- Never lose user data: no destructive migrations, never delete logs on import, write a
  safety backup before risky operations. History belongs to the **exercise id**, never to a
  plan, day or position.
- Room schema changes: bump the version, export the schema, write a migration **and** a
  migration test. `fallbackToDestructiveMigration` is banned.
- Charts are Compose Canvas. Network, server and other libraries are allowed (P73): add one
  only with a recorded decision, and keep the privacy policy and Play data safety form true.
- Validation is strict: unknown keys are errors, every problem is reported with its field
  path, and nothing is "fixed" silently.
- Dates: kotlinx-datetime, weeks start Monday, "today" is the device's local date.
- Weights are kg, rounded as the prototype does (`roundTo`). A session's working weight is
  set 1's (DECISIONS D1).
- UI: works at 320 dp with no horizontal page scrolling, light and dark themes, TalkBack
  labels on every control, touch targets ≥ 48 dp.
- Write the tests a SPEC section lists before the code. Port reference behaviour exactly,
  then add edge-case tests.

## Workflow
- One milestone per conversation, in `PROMPTS.md` order. A milestone ends with green tests, a
  commit, and a short "check on your phone" list.
- Commit on the session's working branch; push before ending (cloud containers are temporary).
- Debug builds are signed with the committed `androidApp/debug.keystore`, so updates install
  over each other and keep the phone's data. The release upload key never goes in the repo.
- Debug-only tools live in `androidApp/src/debug`.
