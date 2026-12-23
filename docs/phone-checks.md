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

## Milestone 7: progress and All lifts
- [ ] All lifts tab: "N sessions logged since 29 Sep", the block card shows this week's phase
      and the next milestones, the weekly sets chart has bars and a dashed plan line.
- [ ] Tap a lift: the weight step line and reps chart appear; tap or drag across the chart and
      the line above it reads that session. With TalkBack, swipe up/down on the chart offers
      "Previous session" / "Next session".
- [ ] History under the chart: Edit a past session's sets, then Delete one (needs two taps).
- [ ] Past lifts lists bench press, cable curl and hammer curl with their history.
- [ ] Change the block start date (it can't be in the future): the phase banner on the Day
      screen follows. "Deload this week" needs two taps; "Undo the deload" puts it back.
- [ ] On an open lift, "Progress · N" opens the lift's chart and history.

## Milestone 8: editor and settings
- [ ] Open a lift → Edit lift: change sets and rest, Save. The Day screen shows the new
      prescription; Plan shows a new version marked "Edited".
- [ ] Plan → Edit plan: move a block, take a lift out of its superset, add a lift (new, and one
      you've done before). Its history comes back with it.
- [ ] Import your plan again after an edit: the review asks "Keep mine / Take the new plan's"
      for what you changed.
- [ ] Settings: switch off "Ring in silent mode", put the phone on silent: the rest ends with
      no sound or vibration, just the notification. Switch it back on.
- [ ] Settings → Export backup to Google Drive or Files, then Import backup the same file:
      "Nothing new: everything in it is already on this phone."
- [ ] On a Xiaomi, Samsung, OnePlus, Oppo, Realme or Vivo: the battery guide appears once and
      "Open settings" lands on a useful screen.

## Milestone 9: release candidate (the Play build from internal testing)
- [ ] The launcher shows **Restbell** with the bell-over-barbell icon; with themed icons on
      (Android 13+), it turns monochrome correctly.
- [ ] Fonts look right: condensed heavy numbers (weights, rest clock), readable body text.
- [ ] Move your log from the debug app (export → import) and check the history is complete.
- [ ] Run docs/timer-tests.md once more **on the Play build**: R8 shrinking is only in release
      builds, so this is the build that matters.
- [ ] Turn Alarms & reminders off for Restbell and run one rest: the fallback banner shows and
      the alert still rings (this is the path whose crash was fixed in this milestone).

## Redesign (Material 3 Expressive)
Install over the old build (your data stays). Check in light **and** dark mode (system setting).
- [ ] Every screen is readable in dark mode, Settings and Plan especially (they were near-black).
- [ ] Day tabs: the selected day is yellow, the next-up day has a dot; tapping switches days.
- [ ] Tap "Up next": it opens the right lift and set. Long lift names wrap to two lines.
- [ ] Open and close a lift: it slides open smoothly, no jump.
- [ ] Log a set: the rest panel floats at the bottom with the countdown and a yellow progress
      line; −15s / +15s / Skip and the sound button work; "Up next" in it takes you there.
- [ ] The rest panel never hides a Done button you need (scroll still reaches the last set).
- [ ] Settings: switches toggle; Alarms & reminders and Notifications show Allowed or Off.
- [ ] Plan: Import plan, Copy conversion prompt, Export plan and Edit plan all work.
- [ ] Progress: the edit (pencil) and delete (bin) buttons work; delete asks for a second tap.
- [ ] Turn on TalkBack for a minute: icon buttons say what they do (Plan, Settings, Back,
      "Raise by 2.5 kg", "Delete Thu 22 Oct", …).
- [ ] Set the system font size to the largest: nothing is cut off or overlaps.

## Easy for a first-time lifter (DECISIONS P64–P69)
Best done with someone who has never seen the app, on their phone, without help from you.
- [ ] Fresh install: the setup shows one step per screen. "Set it up", allow both permissions,
      the battery step (Xiaomi, Samsung, Vivo, Oppo, Realme, OnePlus only), then "Start a
      10-second test", lock the phone: it rings. "It rang · Next" stops the sound.
- [ ] "Make my plan" → "Make me a plan" → tap a few answers → Next: there's a button for each AI
      app on your phone, and the message arrives ready to send.
- [ ] In the AI app, copy its whole answer, come back, "Paste the AI's answer": the check opens
      with the new plan. Also try sharing the answer to Restbell from the AI app's share menu.
- [ ] "Make me a plan": five short pages; every question can be skipped. Equipment only shows for
      a local gym or home, "Tell us more" only after ticking a pain or health condition, the split
      only for 6+ months of lifting. The last page lists what the AI will know about you.
- [ ] Try the message with your own answers in ChatGPT and in Gemini: does the plan use only
      your equipment, fit your minutes (check the estimate on My plan), avoid your sore area, and
      explain its choices in "Notes from the AI"? Paste anything odd back to Claude Code.
- [ ] Leave the helper and open it again: your answers are still there.
- [ ] Make the AI's answer wrong on purpose (delete a line): "Ask the AI to fix it" copies
      the list of problems for the same chat; the AI's next answer passes.
- [ ] Leave Restbell for a few minutes in the AI app: when you come back, the helper still has
      your answers.
- [ ] Logging: the reps box is already filled with the target, so a set done as planned is one
      tap on "Done". The − / + buttons change the reps. No "reps spare" box unless Track effort
      is on in Settings (it stays on for you, since your history has it).
- [ ] Every "?" opens a short explanation; Help lists all the gym words.
- [ ] "Watch how to do it" opens YouTube on a search for that lift.
- [ ] Help → "Show the setup steps again" works, and Back on its first screen returns to the app.
- [ ] Largest system font size, 320 dp-wide phone if you have one: nothing cut off.

## Several plans, less copying (DECISIONS P72–P78)
Export a backup first (Settings → Export backup), then install over the old build.
- [ ] Your plan, next day, training week and history are exactly as before. No plan name at the top
      yet: you have one plan.
- [ ] My plan → "Change it or add a plan with AI" → "Make me a plan" → "Send to ChatGPT": ChatGPT
      opens with the message in it. Does it go in a new chat? Do the same with Gemini: does it take
      the message, or does the button say "Copy it and open Gemini"?
- [ ] In the AI app tap Copy under the answer and go back to Restbell: the check opens by itself.
      Android may say "Restbell pasted from ChatGPT".
- [ ] Copy something else (a phone number) and come back to Restbell: nothing happens.
- [ ] In the review, "Add it as a new plan and use it now" is chosen. Accept: the new plan's name is
      at the top, and lifts you know start from your last weights.
- [ ] Tap the name at the top, switch back: next day and training week are where you left them.
- [ ] Do a set of a lift that's on both plans, switch, do the next set: it's one entry in History.
- [ ] My plan: rename the other plan, remove it (two taps), put it back.
- [ ] Export a backup with two plans; on the debug app or another phone, import it: both plans arrive.
- [ ] Send a plan file (.json) to yourself in WhatsApp or Drive and tap it: Restbell is offered.
- [ ] Share an answer from ChatGPT to Restbell: if a link arrives, Restbell explains to use Copy.
- [ ] The prompts (P81), in each AI app you use: ask for a new plan, then for a change that swaps one
      lift. Both pass the check first time, nothing you didn't mention has changed, and the new lift
      is listed as new, not as the old one renamed.
- [ ] "I already have a plan" with the box empty and no photo attached: the AI asks for the plan
      instead of making one up.
- [ ] Free ChatGPT and free Gemini (P82), signed in without a paid plan. In each: ask for a new plan.
      Does the message arrive as text or as a file? Does the answer pass the first time?
- [ ] In the same two: change your current plan. It's a long message; note whether ChatGPT refuses it
      after a few in one day.
- [ ] Copy an answer while the AI is still writing: Restbell says it was cut off. Tap "Copy the message
      and open …": the same chat is open, not a new one.

## The 1.2 redesign (DECISIONS P84)
Where the lists above name the old layout ("All lifts" tab, rest bar controls, "✓ Saved"), this one counts.
- [ ] After updating: your plan, next day, training week and history are as before.
- [ ] Log one whole workout with the yellow button and Done only. Is there ever a moment you have to
      scroll or hunt for something between sets?
- [ ] One-handed: can your thumb reach Done, +, − and Skip without shifting your grip?
- [ ] Hold + on the weight: it speeds up, and stops when you let go. The ticks and the firmer buzz on
      Done feel right, not annoying (they follow the phone's own touch
      feedback setting; phones with a weak vibration motor get none, Android decides).
- [ ] During a rest, look at Progress, Plan and Settings: the time stays above the bottom bar. Tap it:
      you're on the next set.
- [ ] Lock the phone and tap "Rest over": Restbell opens on the next set.
- [ ] Type a weight with the keyboard: Done stays above it.
- [ ] Back with the edge gesture: from the logger to the day, from Edit lift to the logger.
- [ ] Settings → Accessibility → Remove animations: nothing slides or fades any more.
- [ ] TalkBack: the − and + buttons, the green sets, the bottom bar and the rest all say what they are.
