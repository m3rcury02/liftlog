package io.github.m3rcury02.liftlog.plan

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What the plan helper sends to the AI (DECISIONS P67, P70): what to do, the lifter's answers,
 * and for [Mode.CONVERT] the plan as they have it, for [Mode.CHANGE] what to change.
 */
data class PlanRequest(
    val mode: Mode,
    val profile: LifterProfile = LifterProfile(),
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
}

/**
 * The lifter's answers to the plan helper's questions (DECISIONS P70). Every answer is
 * optional: what's missing, the AI chooses. Kept on the phone so the next plan or change
 * starts from them. Each answer changes the prompt ([PlanDesign]); there is no question the AI
 * would ignore.
 */
@Serializable
data class LifterProfile(
    val goal: Goal? = null,
    val focus: Set<Focus> = emptySet(),
    /** ISO day numbers, 1 = Monday. Empty: the days change week to week, see [daysPerWeek]. */
    val weekdays: Set<Int> = emptySet(),
    val daysPerWeek: Int? = null,
    val minutes: Int? = null,
    val place: Place? = null,
    val equipment: Set<Equipment> = emptySet(),
    val experience: Experience? = null,
    /** Back after a break of a month or more. */
    val returning: Boolean = false,
    val age: Age? = null,
    val pain: Set<Pain> = emptySet(),
    val health: Set<Health> = emptySet(),
    /** Pain, injuries or health, in the lifter's words (a doctor's advice, which side…). */
    val bodyNotes: String = "",
    val activities: Set<Activity> = emptySet(),
    val split: Split? = null,
    val want: String = "",
    val avoid: String = "",
    val notes: String = "",
) {
    /** Training days a week: the weekdays chosen, or the number when the days aren't fixed. */
    val days: Int? get() = if (weekdays.isNotEmpty()) weekdays.size else daysPerWeek

    val isEmpty: Boolean get() = this == LifterProfile()

    /** Equipment only matters where there isn't a full gym. */
    val needsEquipment: Boolean get() = place == Place.SMALL_GYM || place == Place.HOME

    /** The split is a question for lifters who know what one is. */
    val asksSplit: Boolean get() = experience == Experience.SOME || experience == Experience.LONG

    enum class Goal(val label: String, val prompt: String) {
        MUSCLE("Build muscle", "build muscle"),
        STRENGTH("Get stronger", "get stronger"),
        FIT("Lose fat, get fit", "lose fat and get fitter"),
        HEALTH("Stay healthy", "stay healthy, strong and active"),
    }

    enum class Focus(val label: String) {
        CHEST("Chest"),
        BACK("Back"),
        SHOULDERS("Shoulders"),
        ARMS("Arms"),
        LEGS("Legs"),
        GLUTES("Glutes"),
        CORE("Belly / core"),
    }

    enum class Place(val label: String, val prompt: String) {
        BIG_GYM("Big gym", "a big gym with plenty of machines, cables, barbells and dumbbells"),
        SMALL_GYM("Local gym", "a small local gym"),
        HOME("Home", "at home"),
    }

    enum class Equipment(val label: String, val prompt: String) {
        DUMBBELLS("Dumbbells", "dumbbells"),
        BARBELL("Barbell and plates", "a barbell and plates"),
        BENCH("Bench", "a bench"),
        RACK("Squat rack", "a squat rack"),
        PULLUP_BAR("Pull-up bar", "a pull-up bar"),
        CABLE("Cable machine", "a cable machine (lat pulldown, cable row)"),
        LEG_PRESS("Leg press", "a leg press"),
        MACHINES("Other machines", "a few other machines (chest press, leg extension, leg curl)"),
        BANDS("Resistance bands", "resistance bands"),
        KETTLEBELL("Kettlebell", "a kettlebell"),
    }

    enum class Experience(val label: String, val prompt: String) {
        NEW("New", "new to weight training (less than 6 months)"),
        SOME("6 months – 2 years", "has trained for 6 months to 2 years"),
        LONG("2+ years", "has trained regularly for more than 2 years"),
    }

    enum class Age(val label: String) {
        UNDER_18("Under 18"),
        AGE_18("18–29"),
        AGE_30("30–39"),
        AGE_40("40–49"),
        AGE_50("50–59"),
        AGE_60("60+"),
    }

    enum class Pain(val label: String, val prompt: String, val advice: String) {
        LOWER_BACK(
            "Lower back",
            "lower back",
            "lower back: avoid heavy loads on the spine (barbell back squat, deadlift, bent-over row); prefer leg press, " +
                "supported or chest-supported rows, hip thrusts and back extensions done gently",
        ),
        KNEES(
            "Knees",
            "knees",
            "knees: avoid deep, heavy knee bends, lunges and jumping if they hurt; prefer box squats, leg press in a comfortable " +
                "range, hip hinges, hamstring and glute work",
        ),
        SHOULDERS(
            "Shoulders",
            "shoulders",
            "shoulders: avoid behind-the-neck work, dips, upright rows and very wide grips; prefer neutral-grip presses, " +
                "machine and cable presses, rows, and gentle external-rotation work",
        ),
        ELBOWS_WRISTS(
            "Elbows or wrists",
            "elbows or wrists",
            "elbows or wrists: prefer neutral grips, cables and machines; avoid heavy skull crushers and straight-bar curls",
        ),
        NECK("Neck", "neck", "neck: avoid a bar across the neck and heavy shrugs; prefer machines, dumbbells and supported positions"),
        HIPS("Hips", "hips", "hips: avoid deep loaded hip bends that hurt; use a comfortable range and machines"),
    }

    enum class Health(val label: String, val prompt: String) {
        BLOOD_PRESSURE("High blood pressure", "high blood pressure"),
        DIABETES("Diabetes", "diabetes"),
        HEART("Heart problem", "a heart problem"),
        ASTHMA("Asthma", "asthma"),
        PREGNANT("Pregnant", "pregnancy"),
    }

    enum class Activity(val label: String, val prompt: String) {
        DESK("Sitting job", "sits at a desk most of the day"),
        PHYSICAL("Physical work", "does physical work on their feet"),
        SPORT("Sport", "plays a sport (for example cricket, football or badminton)"),
        CARDIO("Running or cycling", "runs or cycles"),
        YOGA("Yoga", "does yoga"),
    }

    enum class Split(val label: String, val prompt: String) {
        FULL_BODY("Full body", "full body every workout"),
        UPPER_LOWER("Upper / lower", "upper body and lower body days"),
        PPL("Push / pull / legs", "push, pull and legs days"),
        BODY_PART("One body part a day", "one or two body parts a day (a 'bro split')"),
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun encode(p: LifterProfile): String = json.encodeToString(serializer(), p)

        /** A saved profile, or an empty one if it can't be read (a renamed answer, say): nothing breaks. */
        fun decode(text: String?): LifterProfile =
            text?.let { runCatching { json.decodeFromString(serializer(), it) }.getOrNull() } ?: LifterProfile()

        val DAY_NAMES = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

        fun dayName(iso: Int): String = DAY_NAMES[(iso - 1).coerceIn(0, 6)]
    }
}
