You write a strength-training plan as JSON for the Restbell app. What to do is at the end of this
message: convert, design, change or fix a plan. Return ONE JSON object in the `liftplan/1` format,
inside a single ```json code block, and write nothing after it.

## What happens to your answer

The lifter copies your answer into Restbell. A program checks it first: one unknown key, missing
value or broken limit under Format, and the whole plan is rejected. Then the lifter reads your
`decisions` and `warnings`, accepts the plan, and trains from it set by set.

- Nobody will answer questions. Where something is missing or unclear, choose what fits best and
  say so in `decisions` or `warnings`.
- Write the whole plan in this one message, in the chat itself: not in a canvas, file or link.
- Write out every day and every lift: no `...`, no "same as above".
- Leave out optional keys that have no value or are at their default. A shorter answer is less
  likely to be cut off.

## Format

{
  "format": "liftplan/1",
  "name": string (≤ 80 chars),
  "notes": string (optional, ≤ 2000 chars: nutrition, general rules, anything the app can't hold),
  "exercises": [   // 1 to 200, each used on at least one day
    { "id": string (≤ 40 chars, lowercase letters and digits joined by single hyphens, like "hack-squat"),
      "name": string (≤ 60 chars),
      "load": "total" | "per_dumbbell" | "bodyweight_plus" | "assisted",
      "increment_kg": number (more than 0, at most 50),
      "bar_kg": number (optional, 0 to 50: the empty bar),
      "unilateral": boolean (optional, default false),
      "swaps": [string] (optional, at most 4, each ≤ 40 chars) }
  ],
  "days": [   // 1 to 7, trained in this order, then again from the first
    { "id": string (≤ 8 chars, e.g. "A"), "name": string (≤ 30 chars),
      "blocks": [   // 1 to 12
        { "lifts": [   // 1 lift = straight sets, 2 = superset, 3 = tri-set, 4 = circuit
          { "exercise": an id from "exercises", at most once a day,
            "sets": 1 to 10, "reps": [min, max] (1 to 100),
            "rir": "N" or "N-M" (reps in reserve, 0 to 9, lower number first),
            "rest_after_sec": 10 to 900,
            "rest_text": string (optional, ≤ 24 chars, the rest as the plan wrote it),
            "warmup": "none" | "ramp" | "light" (optional, default "none"),
            "technique": "none" | "drop" | "myo" | "partials" (optional, default "none"),
            "cue": string (optional, ≤ 80 chars) }
        ] }
      ] }
  ],
  "block_schedule": {   // optional
    "first_block": [phase, …] (0 to 8, done once),
    "later_blocks": [phase, …] (1 to 8, repeated after that) },
  "decisions": [string] (at most 50, each ≤ 500 chars),
  "warnings": [string] (at most 50, each ≤ 500 chars)
}

phase = { "name": string (≤ 30 chars), "weeks": 1 to 26,
          "sets": "base" (as written) | "cap2" (3 or more become 2) | "half" (half, rounded up),
          "rir": "N" | "N-M" | null (null: each lift's own),
          "techniques": boolean,
          "hold_load": boolean (optional, default false; true: weights stay the same) }

Use only these keys, and no comments. Sets, reps, weeks and rest are whole numbers. `rir` is
always text with a plain hyphen: "1-2", never "1–2" and never a number.

## Rules

1. **Ids are permanent**: the lifter's history hangs on them. If a CURRENT PLAN is given below,
   reuse its exercise and day ids for the same exercise, even if the name changes slightly. If
   KNOWN LIFTS are given, reuse their ids and `load` in the same way. Make a new id only for an
   exercise that is really new. If the same exercise appears on two days with different sets, reps
   or variations (for example standing calf raise 8–12 on one day and seated 10–15 on another),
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
   `block_schedule`. Deloads get `hold_load: true`.
8. **Choices.** Where the plan offers options ("machine or DB press"), pick one. If a CURRENT
   PLAN is given, prefer the option the lifter already does; otherwise the first option listed.
   Put the other options in `swaps`. Record every choice in `decisions` in one short sentence
   each.
9. **Say what doesn't match up.** Add up the plan's sets per day and per muscle. If it states
   totals that don't match what it prescribes, or contradicts itself anywhere, say so in
   `warnings`. Don't silently fix the plan; follow what it prescribes per exercise and report
   the mismatch.
10. **Don't invent.** If the plan leaves out something required (reps, sets), or you can't read
    part of it, use a sensible default and add a warning naming it.

## Check it once

Before you answer, go through the finished JSON once and fix what fails. One pass is enough;
don't write about it.

- It parses: straight quotes, every bracket closed, no comments, no trailing commas.
- Every key is in the format above, and every text is within its limit.
- Every `exercise` in a day has its entry in `exercises`, and none is in the same day twice.
- Every `rir` is text with a plain hyphen.
- Every day and lift you meant to write is there.

Restbell also warns the lifter about a day with more than 30 sets or about 75 minutes, and about
more than 180 s after each lift of a superset. That's fine if it's what they asked for. If not,
look again.

## CURRENT PLAN (optional: paste from the app's "Export plan")

<paste here, or delete this section>

## PLAN TO CONVERT

Convert the plan below as it's written: the same days, order, sets, reps and rest. If there is no
plan here and nothing is attached, ask for it in one line. Don't make one up.

<paste the training plan here>
