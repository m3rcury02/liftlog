package io.github.m3rcury02.liftlog.plan

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A training plan in the `liftplan/1` format (SPEC 3). A plan only holds values; it never
 * changes the app's screens or logic. Build one with [PlanValidator], never by decoding JSON
 * directly, so every rule in SPEC 3.1 has been checked.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class LiftPlan(
    @EncodeDefault val format: String = FORMAT,
    val name: String,
    val notes: String? = null,
    val exercises: List<ExerciseDef>,
    val days: List<PlanDay>,
    @SerialName("block_schedule") val blockSchedule: BlockSchedule? = null,
    val decisions: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
) {
    fun exercise(id: String): ExerciseDef? = exercises.firstOrNull { it.id == id }

    fun day(id: String): PlanDay? = days.firstOrNull { it.id == id }

    companion object {
        const val FORMAT = "liftplan/1"
    }
}

@Serializable
data class ExerciseDef(
    /** PERMANENT: history belongs to this id. */
    val id: String,
    val name: String,
    val load: Load,
    @SerialName("increment_kg") val incrementKg: Double,
    @SerialName("bar_kg") val barKg: Double? = null,
    val unilateral: Boolean = false,
    val swaps: List<String> = emptyList(),
)

@Serializable
enum class Load {
    @SerialName("total")
    TOTAL,

    @SerialName("per_dumbbell")
    PER_DUMBBELL,

    @SerialName("bodyweight_plus")
    BODYWEIGHT_PLUS,

    @SerialName("assisted")
    ASSISTED,
    ;

    /** A 0 kg log on these means "weight not entered" (SPEC 6.2). */
    val isLoaded: Boolean get() = this == TOTAL || this == PER_DUMBBELL
}

@Serializable
data class PlanDay(
    /** PERMANENT. */
    val id: String,
    val name: String,
    val blocks: List<PlanBlock>,
) {
    val lifts: List<PlanLift> get() = blocks.flatMap { it.lifts }
}

@Serializable
data class PlanBlock(val lifts: List<PlanLift>)

@Serializable
data class PlanLift(
    val exercise: String,
    val sets: Int,
    val reps: List<Int>,
    val rir: String,
    @SerialName("rest_after_sec") val restAfterSec: Int,
    @SerialName("rest_text") val restText: String? = null,
    val warmup: Warmup = Warmup.NONE,
    val technique: Technique = Technique.NONE,
    val cue: String? = null,
) {
    val repMin: Int get() = reps[0]
    val repMax: Int get() = reps[1]
    val rirRange: Rir get() = Rir.parse(rir) ?: error("rir was validated: $rir")
}

@Serializable
enum class Warmup {
    @SerialName("none")
    NONE,

    @SerialName("ramp")
    RAMP,

    @SerialName("light")
    LIGHT,
}

@Serializable
enum class Technique {
    @SerialName("none")
    NONE,

    @SerialName("drop")
    DROP,

    @SerialName("myo")
    MYO,

    @SerialName("partials")
    PARTIALS,
}

@Serializable
data class BlockSchedule(
    @SerialName("first_block") val firstBlock: List<Phase>,
    @SerialName("later_blocks") val laterBlocks: List<Phase>,
)

@Serializable
data class Phase(
    val name: String,
    val weeks: Int,
    val sets: SetsRule,
    /** Overrides every lift's RIR; null = each lift's own. */
    val rir: String? = null,
    val techniques: Boolean,
    @SerialName("hold_load") val holdLoad: Boolean = false,
) {
    val rirRange: Rir? get() = rir?.let { Rir.parse(it) }
}

@Serializable
enum class SetsRule {
    @SerialName("base")
    BASE,

    /** Lifts written as 3+ sets get 2 (DECISIONS P18). */
    @SerialName("cap2")
    CAP2,

    /** ceil(sets / 2). */
    @SerialName("half")
    HALF,
    ;

    fun apply(baseSets: Int): Int =
        when (this) {
            BASE -> baseSets
            CAP2 -> if (baseSets >= 3) 2 else baseSets
            HALF -> (baseSets + 1) / 2
        }
}

/** A reps-in-reserve target: "2" → 2..2, "1-2" → 1..2. */
data class Rir(val lo: Int, val hi: Int) {
    /** As the app shows it: "1–2" with an en dash. */
    val display: String get() = if (lo == hi) "$lo" else "$lo–$hi"

    override fun toString(): String = if (lo == hi) "$lo" else "$lo-$hi"

    companion object {
        private val pattern = Regex("""^(\d)(?:-(\d))?$""")

        /** Parses the JSON form (plain hyphen). Returns null for anything else. */
        fun parse(s: String): Rir? {
            val m = pattern.matchEntire(s) ?: return null
            val lo = m.groupValues[1].toInt()
            val hi = m.groupValues[2].ifEmpty { null }?.toInt() ?: lo
            return if (lo <= hi) Rir(lo, hi) else null
        }
    }
}
