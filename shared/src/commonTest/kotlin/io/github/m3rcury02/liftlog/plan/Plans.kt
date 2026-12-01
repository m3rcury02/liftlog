package io.github.m3rcury02.liftlog.plan

/** A small valid plan to break in tests: one superset day and one straight-sets day. */
object Plans {
    val minimal =
        """
        {
          "format": "liftplan/1",
          "name": "Test plan",
          "exercises": [
            { "id": "hack-squat", "name": "Hack squat", "load": "total", "increment_kg": 2.5, "bar_kg": 20 },
            { "id": "lat-pulldown", "name": "Lat pulldown", "load": "total", "increment_kg": 5 },
            { "id": "leg-curl", "name": "Leg curl", "load": "total", "increment_kg": 5 }
          ],
          "days": [
            { "id": "A", "name": "Day A", "blocks": [
              { "lifts": [
                { "exercise": "hack-squat", "sets": 3, "reps": [6, 10], "rir": "1-2", "rest_after_sec": 90, "warmup": "ramp" },
                { "exercise": "lat-pulldown", "sets": 3, "reps": [8, 12], "rir": "1-2", "rest_after_sec": 90 }
              ] },
              { "lifts": [ { "exercise": "leg-curl", "sets": 2, "reps": [10, 15], "rir": "0-1", "rest_after_sec": 60 } ] }
            ] },
            { "id": "B", "name": "Day B", "blocks": [
              { "lifts": [ { "exercise": "hack-squat", "sets": 3, "reps": [8, 12], "rir": "2", "rest_after_sec": 120 } ] }
            ] }
          ],
          "block_schedule": {
            "first_block": [ { "name": "Build", "weeks": 2, "sets": "cap2", "rir": "3", "techniques": false } ],
            "later_blocks": [
              { "name": "Full targets", "weeks": 4, "sets": "base", "rir": null, "techniques": true },
              { "name": "Deload", "weeks": 1, "sets": "half", "rir": "3-4", "techniques": false, "hold_load": true }
            ]
          },
          "decisions": ["Picked hack squat."],
          "warnings": []
        }
        """.trimIndent()
}
