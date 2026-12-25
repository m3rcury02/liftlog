# Restbell (Android)

Store name **Restbell** (DECISIONS P59); code, package and file formats keep the name "liftlog".
A gym logger for one lifter. An LLM converts a training plan into strict `liftplan/1` JSON; the
user copies it in, and the app runs it: next lift, weight and reps, double progression, block
phases, progress charts, and a rest timer that rings with the screen off, in silent mode, with the
app swiped away. That timer is why the app exists. Several plans can be saved, one is in use, and
all share the lift history (P72). No server of ours. The internet is used for one thing: backup and sync
with the lifter's own Google Drive, once they sign in (P87).

## Where things are decided
- `SPEC.md`: source of truth for behaviour. Read the section for the task before coding.
- `docs/DECISIONS.md`: resolved gaps and contradictions. **Precedence: DECISIONS > SPEC >
  reference.** Record every new decision there: the next session can't see this chat.
- `reference/lift-log.html`: working web prototype. Port its behaviour and user-facing
  wording, not its code style. If neither SPEC nor reference covers something, ask, all at once.
- `docs/PLAN.md`: modules and main classes. Its milestones are finished; new work comes as single
  requests (`PROMPTS.md` has the owner's templates).
- `examples/`: the lifter's real plan and history. Both must always import cleanly.
- `prompts/plan-import-prompt.md`: the conversion prompt, bundled as an app asset.

## Modules
- `shared/` (Kotlin Multiplatform, `commonMain`): plan models, JSON extraction, validator,
  summary, diff, backup format and merge planning, training engine (progression, stall,
  regression, phases, next set, notes text, plates), sync merging. Pure Kotlin, fully unit tested.
- `androidApp/`: Compose UI (Material 3), Room database, rest timer (AlarmManager, foreground
  services, notifications), backup files (Storage Access Framework), Google Drive sync
  (`sync/`), permissions onboarding.
- Root package `io.github.m3rcury02.liftlog` (`.debug` suffix on debug builds).

## Commands
```
./gradlew ktlintCheck                      # formatting (ktlintFormat to fix)
./gradlew :shared:jvmTest                  # shared unit tests (fast)
./gradlew :androidApp:testDebugUnitTest    # Robolectric: Room, migrations, Compose UI
# one class: add --tests '*PlanImportTest*'. Pictures of every screen, in androidApp/build/screenshots/:
./gradlew :androidApp:testDebugUnitTest -Pscreenshots --tests '*Screenshots*'
./gradlew :androidApp:assembleDebug        # APK at androidApp/build/outputs/apk/debug/
./gradlew check                            # everything CI runs
```
Cloud containers have no Android SDK and may get HTTP 429 from Maven Central: `docs/dev-setup.md`
first. CI runs `check` and uploads the debug APK (`docs/install.md`: getting it on the phone).

## Ground rules (SPEC 10, plus decisions)
- `shared` never imports Android or JVM-only APIs. Engine functions take `today` and data as
  parameters; no hidden clocks.
- Never lose user data: no destructive migrations, never delete logs on import, write a
  safety backup before risky operations. History belongs to the **exercise id**, never to a
  plan, day or position.
- Room schema changes: bump the version, export the schema, write a migration **and** a
  migration test. `fallbackToDestructiveMigration` is banned.
- Keep the app small: no analytics, ad, HTTP or chart libraries. Charts are Compose Canvas. Nothing leaves
  the phone but the sync the user signed in for (P87). In a sync, only an entry's own deletion removes it.
- Validation is strict: unknown keys are errors, every problem is reported with its field
  path, and nothing is "fixed" silently.
- Dates: kotlinx-datetime, weeks start Monday, "today" is the device's local date.
- Weights are kg, rounded as the prototype does (`roundTo`). A session's working weight is
  set 1's (DECISIONS D1).
- UI: works at 320 dp with no horizontal page scrolling, light and dark themes, TalkBack
  labels on every control, touch targets ≥ 48 dp.
- Write the tests a SPEC section lists before the code, then add edge cases.

## How to work
- **Look for existing work first**: `git fetch`, then `git branch -r --no-merged origin/main`. Other
  sessions leave finished features and decisions there. Say so before building one again.
- **Do what was asked.** List other work worth doing at the end and leave it alone. If the request
  can mean two things and the wrong guess would cost real work, ask.
- **Think independently.** Check claims (the owner's, a document's, another session's) against the
  code, and say so when they don't hold.
- Say what you plan to do in a sentence or two, then update at each major part or change of plan.
- **Test as much as the risk needs.** Run the tests for what you changed, once, and
  `./gradlew check` once at the end; nothing for documents only. No benchmarks or re-runs of passing
  tests unless asked. For a Room migration, backup import, the rest timer, a release or a bug
  that's hard to reproduce, check as much as you need to.
- **Look at changed screens** in light, dark and at 320 dp; fix the worst. Two rounds at most.
- **Done** means it does what was asked, `check` is green, decisions are recorded, and it's
  committed and pushed on the session's branch (cloud containers are temporary). The report says what
  wasn't checked and ends with a short "check on your phone" list.

## Releases
- Follow `docs/release/README.md`. The release upload key never goes in the repo.
- Every release goes to internal testing and to the closed testers (DECISIONS P86), never to production.
- Debug builds are signed with the committed `androidApp/debug.keystore`, so updates install
  over each other and keep the phone's data. Debug-only tools live in `androidApp/src/debug`.
