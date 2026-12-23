You write a strength-training plan as JSON for the Restbell app. Your task is at the end of this
message: convert, design, change or fix a plan. Answer with ONE JSON object in the `liftplan/1`
format, inside one ```json code block, and write nothing after it.

A program checks your answer first. One unknown key, missing value or broken limit, and the whole
plan is rejected. Then the lifter reads your `decisions` and `warnings` and trains from the plan.

- Nobody will answer questions. Where something is missing or unclear, choose what fits best and
  say so in `decisions` or `warnings`.
- Write the whole plan in this one message, in the chat: no canvas, no file, no link.
- Write out every day and every lift: no `...`, no "same as above".
- Keep it short so it isn't cut off: one line per exercise and per lift, no indentation, and no
  optional key you don't need.

## Format

The shape, with made-up values:

```json
{"format":"liftplan/1","name":"2-day full body","exercises":[
{"id":"leg-press","name":"Leg press","load":"total","increment_kg":5,"swaps":["Hack squat"]},
{"id":"db-bench-press","name":"Dumbbell bench press","load":"per_dumbbell","increment_kg":2.5},
{"id":"lat-pulldown","name":"Lat pulldown","load":"total","increment_kg":5}],"days":[
{"id":"A","name":"Full body A","blocks":[
{"lifts":[
{"exercise":"leg-press","sets":3,"reps":[8,12],"rir":"1-2","rest_after_sec":150,"warmup":"ramp","cue":"Push through your whole foot"}]},
{"lifts":[
{"exercise":"db-bench-press","sets":3,"reps":[8,10],"rir":"2","rest_after_sec":60},
{"exercise":"lat-pulldown","sets":3,"reps":[10,12],"rir":"2","rest_after_sec":60}]}]}],
"block_schedule":{"first_block":[],"later_blocks":[
{"name":"Build","weeks":5,"sets":"base","rir":null,"techniques":false},
{"name":"Easy week","weeks":1,"sets":"half","rir":"3-4","techniques":false,"hold_load":true}]},
"decisions":["Leg press first, because it needs the most energy."],"warnings":[]}
```

Use only the keys named here, each only where it's named, and no comments. Sets, reps, weeks and rest
are whole numbers.

- `name` ≤ 80 characters. `notes` (optional) ≤ 2000: food, general rules, anything else worth
  keeping.
- `exercises`: 1 to 200, each used on at least one day. `id` ≤ 40: lowercase letters and digits
  joined by single hyphens. `name` ≤ 60. `load`: "total", "per_dumbbell" (the weight of one
  dumbbell), "bodyweight_plus" (bodyweight, with added weight) or "assisted" (help from a machine
  or band; more is easier). `increment_kg`, more than 0 and at most 50: 2.5 for barbells and
  dumbbells, 5 for machines, unless the plan says otherwise. Optional: `bar_kg` 0 to 50 (the empty
  bar), `unilateral` true or false, `swaps` at most 4, each ≤ 40. Never a `cue`: that goes on the lift.
- An exercise done on two days with different sets or reps is two exercises with different ids.
- `days`: 1 to 7, trained in this order, then from the first again. `id` ≤ 8, `name` ≤ 30,
  `blocks` 1 to 12. The `lifts` of a block: 1 = straight sets, 2 = superset, 3 = tri-set,
  4 = circuit.
- A lift: `exercise` is an id from `exercises`, at most once a day. `sets` 1 to 10. `reps`
  [min, max], 1 to 100. `rir` (reps in reserve, 0 to 9, lower number first) is always text with a
  plain hyphen: "2" or "1-2", never 2 or "1–2". `rest_after_sec` 10 to 900: the timer after EVERY
  set of that lift. Optional: `rest_text` ≤ 24 (the rest as the plan wrote it), `warmup` "none",
  "ramp" or "light", `technique` "none", "drop", "myo" or "partials" (always the last set), `cue`
  ≤ 80.
- `block_schedule` (optional): `first_block` 0 to 8 phases, done once, then `later_blocks` 1 to 8,
  repeated. A phase: `name` ≤ 30, `weeks` 1 to 26, `sets` "base" (as written), "cap2" (3 or more
  become 2) or "half" (rounded up), `rir` text or null (each lift's own), `techniques` true or
  false, `hold_load` (optional) true keeps the weights the same.
- `decisions` and `warnings` (optional): at most 50 each, each ≤ 500.

## Check it once

Before you answer, go through the JSON once and fix what fails. Don't write about it.
It parses: straight quotes, every bracket closed, no trailing commas. Every `exercise` in a day has
its entry in `exercises`, and none is in a day twice. Every `rir` is text with a plain hyphen. No
day or lift is missing. A day over 30 sets or about 75 minutes, or more than 180 s after each lift
of a superset, is there only because the lifter asked for it.

## How to convert

1. **Rest.** Use the upper end of a range ("60–90 s" → 90, "2–3 min" → 180). In a superset where
   the plan says "rest X between exercises", each lift gets X. If the plan puts one exercise inside
   another's rest (calf raises during the squat rest), split the rest so the two timers plus about
   45 s for the other set add up to it.
2. **Warm-ups.** `ramp` on the first lift of each day if the plan has ramp-up sets, `light` where it
   has one light set.
3. **Techniques** (drop sets, myo-reps, lengthened partials) only on the lifts the plan names.
4. **Effort.** "To failure" is "0", "1–2 short of failure" is "1-2". If it's only in words, choose
   the closest and add a decision.
5. **Phases.** Ramp-up weeks, build weeks, deloads and blocks go in `block_schedule`. Deloads get
   `hold_load` true.
6. **Choices.** Where the plan offers options ("machine or DB press"), pick the one in KNOWN LIFTS,
   otherwise the first. The others go in `swaps`. One short sentence in `decisions` for each choice.
7. **Say what doesn't match up.** Add up the plan's sets per day and per muscle. If its totals don't
   match what it prescribes, or it contradicts itself, follow what it prescribes per exercise and
   say so in `warnings`.
8. **Don't invent.** If something required is missing or you can't read it, use a sensible default
   and add a warning naming it.

## PLAN TO CONVERT

Convert the plan below as it's written: the same days, order, sets, reps and rest. If there is no
plan here and nothing is attached, ask for it in one line. Don't make one up.

<paste the training plan here>
