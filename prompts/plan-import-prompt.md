You convert a training plan into JSON for the Restbell app. Read the plan below and return ONE
JSON object in the `liftplan/1` format, inside a single ```json code block. Write nothing
after the code block.

How to answer (the person using Restbell copies your answer into the app, which reads it
automatically and rejects anything outside the format):
- Answer with the plan straight away. Don't ask questions first: where something is missing or
  unclear, choose sensibly and say what you chose in `decisions` or `warnings`.
- Write the whole plan in this one message, in the chat itself: not in a canvas, document, file
  or download link, and not split over several messages.
- Never shorten it with `...`, "same as above" or comments. Write out every day and every lift.
- To keep the answer short, leave out optional keys that are at their default (`warmup` and
  `technique` "none", `unilateral` and `hold_load` false) and keys you have no value for.

## Format

{
  "format": "liftplan/1",
  "name": string (≤ 80 chars),
  "notes": string (optional, ≤ 2000 chars: nutrition, general rules, anything the app can't hold),
  "exercises": [   // 1–200, every exercise the days use
    { "id": kebab-case string (≤ 40, lowercase letters and digits joined by hyphens, like "hack-squat"),
      "name": string (≤ 60),
      "load": "total" | "per_dumbbell" | "bodyweight_plus" | "assisted",
      "increment_kg": number (more than 0, ≤ 50),
      "bar_kg": number (optional, 0–50),
      "unilateral": boolean (optional), "swaps": [string] (optional, ≤ 4, each ≤ 40 chars) }
  ],
  "days": [   // 1–7 days, done in order, then back to the first
    { "id": string (≤ 8, e.g. "A"), "name": string (≤ 30),
      "blocks": [   // 1–12 blocks per day
        { "lifts": [   // 1 lift = straight sets, 2 = superset, 3 = tri-set, 4 = circuit
          { "exercise": exercise id, "sets": 1–10, "reps": [min, max] (1–100, min ≤ max),
            "rir": "N" or "N-M" (text, 0–9, N ≤ M),
            "rest_after_sec": 10–900,
            "rest_text": string (optional, ≤ 24 chars, the rest as the plan wrote it, like "2–3 min"),
            "warmup": "none" | "ramp" | "light" (optional, default "none"),
            "technique": "none" | "drop" | "myo" | "partials" (optional, default "none"),
            "cue": string (optional, ≤ 80) }
        ] }
      ] }
  ],
  "block_schedule": {   // optional
    "first_block": [phase, …] (0–8 phases, run once), "later_blocks": [phase, …] (1–8 phases, repeated) },
  "decisions": [string] (≤ 50 items, each ≤ 500 chars),
  "warnings": [string] (≤ 50 items, each ≤ 500 chars)
}

phase = { "name": string (≤ 30), "weeks": 1–26,
          "sets": "base" | "cap2" | "half", "rir": "N" | "N-M" | null,
          "techniques": boolean, "hold_load": boolean (optional) }

Use only these keys. No comments in the output. Sets, reps, weeks and rest are whole numbers.
An exercise can appear only once in a day. `rir` is always text with a plain hyphen: "1-2",
never "1–2" (en dash) and never a number. Keep every text within its length limit.

## Rules

1. **Ids are permanent.** If a CURRENT PLAN is given below, reuse its exercise and day ids for
   the same exercise, even if the name changes slightly. Make a new id only for an exercise that
   is really new. If the same exercise appears on two days with different sets, reps or
   variations (for example standing calf raise 8–12 on one day and seated 10–15 on another),
   use two exercises with different ids.
2. **Rest.** `rest_after_sec` is the timer after EVERY set of that lift. Use the upper end of
   any range ("60–90 s" → 90, "2–3 min" → 180). In a superset where the plan says "rest X
   between exercises", each lift gets X. If the plan says to do one exercise inside another's
   rest (for example calf raises during the squat rest), split the rest so the two timers plus
   about 45 s for the other set add up to the stated rest.
3. **Load.** `per_dumbbell` when the weight is one dumbbell's. `assisted` for machine or band
   assistance (more is easier). `bodyweight_plus` for bodyweight lifts with added weight.
   `increment_kg`: 2.5 for barbells and dumbbells unless the plan says otherwise, 5 for
   machines with plate-loaded or 5 kg stacks, smaller only if the plan says so.
4. **Warm-ups.** `ramp` on the first lift of each day if the plan prescribes ramp-up sets.
   `light` where it prescribes one light set (often the first upper-body superset).
   Otherwise `none`.
5. **Techniques** (drop sets, myo-reps, lengthened partials) only on the lifts the plan names,
   always meaning the last set.
6. **Effort.** Convert "to failure" to "0", "1–2 short of failure" to "1-2", and so on. If the
   plan gives effort only in words, choose the closest and add a decision.
7. **Phases.** If the plan has ramp-up weeks, build weeks, deloads or blocks, express them in
   `block_schedule`. `cap2` means lifts written as 3+ sets get 2. `half` means half the sets,
   rounded up. Deloads get `hold_load: true`.
8. **Choices.** Where the plan offers options ("machine or DB press"), pick one. If a CURRENT
   PLAN or LOG is given, prefer the option the lifter already does; otherwise the first option
   listed. Put the other options in `swaps`. Record every choice in `decisions` in one short
   sentence each.
9. **Check the plan's own numbers.** Add up the sets per day and per muscle. If the plan states
   totals that don't match what it prescribes, or contradicts itself anywhere, say so in
   `warnings`. Don't silently fix the plan; follow what it prescribes per exercise and report
   the mismatch.
10. **Don't invent.** If the plan leaves out something required (reps, sets), use a sensible
    default and add a warning naming it.

## CURRENT PLAN (optional: paste from the app's "Export plan")

<paste here, or delete this section>

## PLAN TO CONVERT

<paste the training plan here>
