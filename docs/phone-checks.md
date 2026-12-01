# What to check on the phone

One list per milestone. Install the debug build first (docs/install.md). Tick items off and paste
anything that's wrong back to Claude Code, with what you did and what you saw.

## Milestone 1: rest timer
Run the six tests in docs/timer-tests.md and fill in the table. Menu (⋮) → "Rest timer test
(debug)" opens the test screen.

## Milestone 5: a real workout
Before the session: menu (⋮) → "Load sample backup (debug)". Your plan and all 53 logged
sessions should appear, and the summary line should say which day is next.
- [ ] The day tab with a yellow dot is the day you expect, and opens by default.
- [ ] The phase banner shows the right week of your block (needs the block start from the
      backup: 28 Sep).
- [ ] Each lift shows last time's weight and reps, and a suggestion chip that makes sense
      (e.g. hack squat: Add weight → 82.5 kg).
- [ ] Tap a lift: the weight is filled in from the suggestion, the reps boxes show faint aims,
      the RIR boxes show the target.
- [ ] Type reps → Done: the set turns green ("✓ Saved"), the rest bar appears at the bottom
      with the right time, and the cursor jumps to the next set, on the partner lift in a
      superset (1a → 1b → 1a…).
- [ ] Lock the phone during the rest: it rings and vibrates at zero, and the lock screen shows
      the countdown with −15 s / +15 s / Skip.
- [ ] "Up next" in the rest bar takes you to the right set.
- [ ] Tap "✓ Saved" on a set, change the reps, Save: the set updates and the timer keeps going.
- [ ] Change the weight with −/+ mid-exercise: earlier sets keep their weight; the changed
      set shows "@ 52.5 kg" under it.
- [ ] After the day's last set: "Last set logged. Workout done." and no timer.
- [ ] Dark mode (system setting) looks right; TalkBack reads the Done buttons as
      "Save set 2 and start 1:30 rest".
- [ ] Anything that annoys you during the session: note it and paste the list back.

## Milestone 6: plan import
Test the conversion prompt in Claude or ChatGPT first (PROMPTS.md tip), then:
- [ ] Menu (⋮) → Plan shows your plan: days with sets and estimated minutes, 65 sets a week,
      the block schedule, the converter's choices.
- [ ] "Copy conversion prompt" → paste it into a notes app: the CURRENT PLAN section holds your
      plan's JSON.
- [ ] Paste the LLM's whole reply (chatter and all) into Import plan → Check plan: the summary
      and the changes look right; nothing has changed yet.
- [ ] Paste something broken (delete a comma): every problem is listed with where it is, and
      nothing is imported.
- [ ] If the LLM renamed an exercise id, you get "Possible duplicate" with "Treat as the same
      lift". Choosing it keeps that lift's history.
- [ ] Accept: back on the Day screen, your history is all still there; Plan shows a new version.
