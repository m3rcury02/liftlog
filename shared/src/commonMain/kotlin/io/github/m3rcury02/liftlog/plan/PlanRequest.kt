package io.github.m3rcury02.liftlog.plan

/**
 * The plan helper's answers (DECISIONS P67): what the lifter wants from the AI, turned into
 * the prompt by [ConversionPrompt.build]. Every answer is optional except [mode].
 */
data class PlanRequest(
    val mode: Mode,
    val daysPerWeek: Int? = null,
    val minutes: Int? = null,
    val place: Place? = null,
    val experience: Experience? = null,
    val goal: Goal? = null,
    /** Injuries, age, exercises they like or can't do: anything the AI should know. */
    val notes: String = "",
    /** [Mode.CONVERT]: the plan as the lifter has it. [Mode.CHANGE]: what to change. */
    val text: String = "",
) {
    enum class Mode {
        /** No plan yet: the AI designs one from the answers. */
        DESIGN,

        /** A plan from a trainer, a document or a photo: the AI converts it. */
        CONVERT,

        /** Change the current plan as asked, keeping its ids. */
        CHANGE,
    }

    enum class Place(val label: String, val prompt: String) {
        GYM("Gym with machines", "a full gym with machines, cables, barbells and dumbbells"),
        HOME("Home or small gym", "home or a small gym: dumbbells and a bench, no machines"),
    }

    enum class Experience(val label: String, val prompt: String) {
        NEW("New", "new to weight training (less than 6 months)"),
        SOME("6 months – 2 years", "has trained for 6 months to 2 years"),
        LONG("2+ years", "has trained regularly for more than 2 years"),
    }

    enum class Goal(val label: String, val prompt: String) {
        MUSCLE("Build muscle", "build muscle"),
        STRENGTH("Get stronger", "get stronger"),
        FIT("Lose fat, get fit", "lose fat and get fitter"),
        HEALTH("Stay healthy", "stay healthy and active"),
    }

    /** "About the lifter" lines, only for what was answered. */
    fun aboutLines(): List<String> =
        buildList {
            daysPerWeek?.let { add("Days a week: $it") }
            minutes?.let { add("Time per workout: about $it min, warm-up included") }
            place?.let { add("Where: ${it.prompt}") }
            experience?.let { add("Experience: ${it.prompt}") }
            goal?.let { add("Goal: ${it.prompt}") }
            notes.trim().takeIf { it.isNotEmpty() }?.let { add("Notes from the lifter: $it") }
        }
}
