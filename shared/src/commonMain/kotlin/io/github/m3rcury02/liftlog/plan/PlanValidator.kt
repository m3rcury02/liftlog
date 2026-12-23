package io.github.m3rcury02.liftlog.plan

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/** One problem found in a plan or backup: where (a field path) and what, in plain English. */
data class Problem(val path: String, val message: String) {
    override fun toString(): String = if (path.isEmpty()) message else "$path: $message"
}

data class PlanCheck(val plan: LiftPlan?, val errors: List<Problem>, val warnings: List<Problem>) {
    val ok: Boolean get() = plan != null && errors.isEmpty()
}

/**
 * Enforces every rule in SPEC 3.1 and reports all problems at once, each with its field path
 * (DECISIONS P4). Unknown keys are errors: that's how typos and invented fields get caught.
 */
object PlanValidator {
    /** Strict JSON for plans: no comments, no trailing commas, no unknown keys. */
    val json =
        Json {
            ignoreUnknownKeys = false
            explicitNulls = false
            encodeDefaults = false
            prettyPrint = true
            prettyPrintIndent = "  "
        }

    private val EXERCISE_ID = Regex("^[a-z0-9]+(-[a-z0-9]+)*$")
    private val RIR = Regex("""^\d(-\d)?$""")

    private val ROOT_KEYS =
        setOf("format", "name", "notes", "exercises", "days", "block_schedule", "decisions", "warnings")
    private val EXERCISE_KEYS = setOf("id", "name", "load", "increment_kg", "bar_kg", "unilateral", "swaps")
    private val DAY_KEYS = setOf("id", "name", "blocks")
    private val BLOCK_KEYS = setOf("lifts")
    private val LIFT_KEYS =
        setOf("exercise", "sets", "reps", "rir", "rest_after_sec", "rest_text", "warmup", "technique", "cue")
    private val SCHEDULE_KEYS = setOf("first_block", "later_blocks")
    private val PHASE_KEYS = setOf("name", "weeks", "sets", "rir", "techniques", "hold_load")

    private val LOADS =
        mapOf(
            "total" to Load.TOTAL,
            "per_dumbbell" to Load.PER_DUMBBELL,
            "bodyweight_plus" to Load.BODYWEIGHT_PLUS,
            "assisted" to Load.ASSISTED,
        )
    private val WARMUPS = mapOf("none" to Warmup.NONE, "ramp" to Warmup.RAMP, "light" to Warmup.LIGHT)
    private val TECHNIQUES =
        mapOf(
            "none" to Technique.NONE,
            "drop" to Technique.DROP,
            "myo" to Technique.MYO,
            "partials" to Technique.PARTIALS,
        )
    private val SETS_RULES = mapOf("base" to SetsRule.BASE, "cap2" to SetsRule.CAP2, "half" to SetsRule.HALF)

    /** A whole pasted reply: extract the JSON (SPEC 3.2), then validate it. */
    fun validatePasted(pasted: String): PlanCheck =
        when (val r = JsonExtractor.extract(pasted)) {
            is JsonExtractor.NotFound -> PlanCheck(null, listOf(Problem("", r.message)), emptyList())
            is JsonExtractor.Found -> validateJson(r.json)
        }

    fun validateJson(text: String): PlanCheck {
        val root =
            try {
                json.parseToJsonElement(text)
            } catch (e: SerializationException) {
                return PlanCheck(null, listOf(parseProblem(text, e)), emptyList())
            }
        return validateElement(root)
    }

    /** [prefix] is prepended to every path, e.g. "plan" inside a backup. */
    fun validateElement(root: JsonElement, prefix: String = ""): PlanCheck {
        val w = Walker(prefix)
        w.root(root)
        if (w.errors.isNotEmpty()) return PlanCheck(null, w.errors, emptyList())
        val plan =
            try {
                json.decodeFromJsonElement(LiftPlan.serializer(), root)
            } catch (e: SerializationException) {
                return PlanCheck(null, listOf(Problem(prefix, "Couldn't read the plan: ${e.message}")), emptyList())
            } catch (e: IllegalArgumentException) {
                return PlanCheck(null, listOf(Problem(prefix, "Couldn't read the plan: ${e.message}")), emptyList())
            }
        return PlanCheck(plan, emptyList(), warningsFor(plan, prefix))
    }

    fun encode(plan: LiftPlan): String = json.encodeToString(LiftPlan.serializer(), plan)

    /** The same plan in about half the length, one line per lift, for a message to an AI (DECISIONS P82). */
    fun encodeCompact(plan: LiftPlan): String = CompactJson.of(encode(plan))

    /** SPEC 3.1 "warn, but allow import". */
    fun warningsFor(plan: LiftPlan, prefix: String = ""): List<Problem> {
        val out = mutableListOf<Problem>()

        fun p(path: String) = if (prefix.isEmpty()) path else "$prefix.$path"
        val used = plan.days.flatMap { d -> d.lifts.map { it.exercise } }.toSet()
        plan.exercises.forEachIndexed { i, e ->
            if (e.id !in used) out += Problem(p("exercises[$i]"), "\"${e.id}\" isn't used on any day.")
        }
        plan.days.forEachIndexed { di, d ->
            val sets = d.lifts.sumOf { it.sets }
            if (sets > 30) out += Problem(p("days[$di]"), "${d.name} has $sets sets, more than 30.")
            val min = PlanSummary.estimatedMinutes(d)
            if (min > 75) out += Problem(p("days[$di]"), "${d.name} is estimated at about $min min, over 75.")
            d.blocks.forEachIndexed { bi, b ->
                if (b.lifts.size >= 2) {
                    b.lifts.forEachIndexed { li, l ->
                        if (l.restAfterSec > 180) {
                            out +=
                                Problem(
                                    p("days[$di].blocks[$bi].lifts[$li].rest_after_sec"),
                                    "${l.restAfterSec} s after every set of a lift in a superset. " +
                                        "That's probably the rest for the whole round, not for each lift.",
                                )
                        }
                    }
                }
            }
        }
        return out
    }

    private fun parseProblem(text: String, e: SerializationException): Problem {
        val curly = JsonExtractor.hasCurlyQuotesOutsideStrings(text)
        val offset = Regex("""offset (\d+)""").find(e.message.orEmpty())?.groupValues?.get(1)?.toIntOrNull()
        val where =
            offset?.let { o ->
                val before = text.substring(0, o.coerceAtMost(text.length))
                val line = before.count { it == '\n' } + 1
                val col = o - (before.lastIndexOf('\n') + 1) + 1
                " at line $line, column $col"
            }.orEmpty()
        val why =
            if (curly) {
                "It uses curly quotes (“ ” or ‘ ’) where JSON needs straight quotes (\"). " +
                    "Ask for the plan again as plain JSON in a code block."
            } else {
                e.message.orEmpty().lineSequence().firstOrNull()?.substringBefore(" at path")?.take(160).orEmpty()
            }
        return Problem("", "Not valid JSON$where. $why".trim())
    }

    internal class Walker(private val prefix: String) {
        val errors = mutableListOf<Problem>()

        fun err(path: String, message: String) {
            errors +=
                Problem(
                    if (prefix.isEmpty()) {
                        path
                    } else if (path.isEmpty()) {
                        prefix
                    } else {
                        "$prefix.$path"
                    },
                    message,
                )
        }

        fun root(e: JsonElement) {
            val o = e as? JsonObject ?: return err("", "The plan must be a JSON object { … }.")
            keys(o, "", ROOT_KEYS)
            val format = o["format"]
            when {
                format == null -> err("format", "is missing. It must be \"liftplan/1\".")
                format !is JsonPrimitive || !format.isString || format.content != LiftPlan.FORMAT ->
                    err("format", "must be exactly \"liftplan/1\" (got $format).")
            }
            str(o, "name", "name", required = true, max = 80)
            str(o, "notes", "notes", required = false, min = 0, max = 2000)
            strList(o, "decisions", "decisions", maxItems = 50, maxLen = 500)
            strList(o, "warnings", "warnings", maxItems = 50, maxLen = 500)

            val ids = mutableMapOf<String, Int>()
            arr(o, "exercises", "exercises", required = true, sizes = 1..200)?.forEachIndexed { i, ex ->
                exercise(ex, "exercises[$i]")?.let { id ->
                    val first = ids[id]
                    if (first !=
                        null
                    ) {
                        err(
                            "exercises[$i].id",
                            "\"$id\" is used twice (also exercises[$first]). Ids must be unique.",
                        )
                    } else {
                        ids[id] = i
                    }
                }
            }
            val dayIds = mutableMapOf<String, Int>()
            arr(o, "days", "days", required = true, sizes = 1..7)?.forEachIndexed { i, d ->
                day(d, "days[$i]", ids.keys)?.let { id ->
                    val first = dayIds[id]
                    if (first !=
                        null
                    ) {
                        err("days[$i].id", "\"$id\" is used twice (also days[$first]). Day ids must be unique.")
                    } else {
                        dayIds[id] = i
                    }
                }
            }
            o["block_schedule"]?.let { schedule(it, "block_schedule") }
        }

        /** Returns the exercise id if it's well-formed. */
        fun exercise(e: JsonElement, path: String): String? {
            val o = obj(e, path) ?: return null
            keys(o, path, EXERCISE_KEYS)
            val id = str(o, "id", "$path.id", required = true, max = 40)
            if (id != null && !EXERCISE_ID.matches(id)) {
                err(
                    "$path.id",
                    "\"$id\" must be lowercase letters and digits joined by single hyphens, like \"hack-squat\".",
                )
            }
            str(o, "name", "$path.name", required = true, max = 60)
            enum(o, "load", "$path.load", required = true, LOADS)
            num(o, "increment_kg", "$path.increment_kg", required = true, "more than 0 and at most 50") {
                it > 0 &&
                    it <= 50
            }
            num(o, "bar_kg", "$path.bar_kg", required = false, "from 0 to 50") { it in 0.0..50.0 }
            bool(o, "unilateral", "$path.unilateral", required = false)
            strList(o, "swaps", "$path.swaps", maxItems = 4, maxLen = 40)
            return id?.takeIf { EXERCISE_ID.matches(it) }
        }

        fun day(e: JsonElement, path: String, exerciseIds: Set<String>): String? {
            val o = obj(e, path) ?: return null
            keys(o, path, DAY_KEYS)
            val id = str(o, "id", "$path.id", required = true, max = 8)
            if (id != null && id != id.trim()) err("$path.id", "\"$id\" mustn't start or end with a space.")
            str(o, "name", "$path.name", required = true, max = 30)
            val seen = mutableMapOf<String, String>()
            arr(o, "blocks", "$path.blocks", required = true, sizes = 1..12)?.forEachIndexed { bi, b ->
                val bp = "$path.blocks[$bi]"
                val bo = obj(b, bp) ?: return@forEachIndexed
                keys(bo, bp, BLOCK_KEYS)
                arr(bo, "lifts", "$bp.lifts", required = true, sizes = 1..4)?.forEachIndexed { li, l ->
                    val lp = "$bp.lifts[$li]"
                    val ex = lift(l, lp)
                    if (ex != null) {
                        if (ex !in exerciseIds) {
                            err("$lp.exercise", "\"$ex\" isn't defined in \"exercises\".")
                        }
                        val first = seen[ex]
                        if (first != null) {
                            err(
                                "$lp.exercise",
                                "\"$ex\" is already on this day (${first.removePrefix(
                                    "$path.",
                                )}). An exercise can appear once per day.",
                            )
                        } else {
                            seen[ex] = lp
                        }
                    }
                }
            }
            return id
        }

        fun lift(e: JsonElement, path: String): String? {
            val o = obj(e, path) ?: return null
            keys(o, path, LIFT_KEYS)
            val ex = str(o, "exercise", "$path.exercise", required = true, max = 40)
            int(o, "sets", "$path.sets", required = true, 1..10)
            reps(o, path)
            rir(o["rir"], "$path.rir", required = true)
            int(o, "rest_after_sec", "$path.rest_after_sec", required = true, 10..900)
            str(o, "rest_text", "$path.rest_text", required = false, max = 24)
            enum(o, "warmup", "$path.warmup", required = false, WARMUPS)
            enum(o, "technique", "$path.technique", required = false, TECHNIQUES)
            str(o, "cue", "$path.cue", required = false, max = 80)
            return ex
        }

        fun reps(o: JsonObject, path: String) {
            val p = "$path.reps"
            val a = o["reps"] ?: return err(p, "is missing. Give the rep range as [min, max], like [8, 12].")
            if (a !is JsonArray || a.size != 2) return err(p, "must be [min, max], like [8, 12] (got $a).")
            val lo = wholeNumber(a[0])
            val hi = wholeNumber(a[1])
            if (lo == null || hi == null) return err(p, "must be two whole numbers, like [8, 12] (got $a).")
            if (lo !in 1..100 || hi !in 1..100) return err(p, "reps must be from 1 to 100 (got $a).")
            if (lo > hi) err(p, "the minimum ($lo) is more than the maximum ($hi).")
        }

        fun rir(e: JsonElement?, path: String, required: Boolean, nullable: Boolean = false) {
            when {
                e == null ->
                    if (required) {
                        err(
                            path,
                            "is missing. Give reps in reserve as \"N\" or \"N-M\", like \"1-2\".",
                        )
                    }
                e is JsonNull -> if (!nullable) err(path, "can't be null. Give reps in reserve as \"N\" or \"N-M\".")
                e !is JsonPrimitive || !e.isString -> err(path, "must be text, like \"2\" or \"1-2\" (got $e).")
                e.content.any { it == '–' || it == '—' } ->
                    err(
                        path,
                        "use a plain hyphen: \"${e.content.replace(
                            '–',
                            '-',
                        ).replace('—', '-')}\", not \"${e.content}\".",
                    )
                !RIR.matches(
                    e.content,
                ) -> err(path, "must be \"N\" or \"N-M\" with numbers from 0 to 9 (got \"${e.content}\").")
                Rir.parse(
                    e.content,
                ) == null -> err(path, "\"${e.content}\": the first number can't be bigger than the second.")
            }
        }

        fun schedule(e: JsonElement, path: String) {
            val o = obj(e, path) ?: return
            keys(o, path, SCHEDULE_KEYS)
            arr(o, "first_block", "$path.first_block", required = true, sizes = 0..8)?.forEachIndexed { i, p ->
                phase(p, "$path.first_block[$i]")
            }
            arr(o, "later_blocks", "$path.later_blocks", required = true, sizes = 1..8)?.forEachIndexed { i, p ->
                phase(p, "$path.later_blocks[$i]")
            }
        }

        fun phase(e: JsonElement, path: String) {
            val o = obj(e, path) ?: return
            keys(o, path, PHASE_KEYS)
            str(o, "name", "$path.name", required = true, max = 30)
            int(o, "weeks", "$path.weeks", required = true, 1..26)
            enum(o, "sets", "$path.sets", required = true, SETS_RULES)
            rir(o["rir"], "$path.rir", required = false, nullable = true)
            bool(o, "techniques", "$path.techniques", required = true)
            bool(o, "hold_load", "$path.hold_load", required = false)
        }

        // ---- primitives ----

        fun obj(e: JsonElement, path: String): JsonObject? =
            e as? JsonObject ?: run {
                err(path, "must be an object { … } (got ${short(e)}).")
                null
            }

        fun keys(o: JsonObject, path: String, allowed: Set<String>) {
            for (k in o.keys) {
                if (k !in allowed) {
                    val near = allowed.minByOrNull { editDistance(it, k) }?.takeIf { editDistance(it, k) <= 3 }
                    val hint =
                        when {
                            // A right key in the wrong place: free ChatGPT put form tips here (DECISIONS P83).
                            allowed === EXERCISE_KEYS && k in LIFT_KEYS -> " It belongs on the lift in \"days\", not in \"exercises\"."
                            allowed === LIFT_KEYS && k in EXERCISE_KEYS -> " It belongs on the exercise in \"exercises\", not on the lift."
                            near != null -> " Did you mean \"$near\"?"
                            else -> ""
                        }
                    err(if (path.isEmpty()) k else "$path.$k", "unknown key \"$k\".$hint")
                }
            }
        }

        fun str(o: JsonObject, key: String, path: String, required: Boolean, max: Int, min: Int = 1): String? {
            val e =
                o[key] ?: run {
                    if (required) err(path, "is missing.")
                    return null
                }
            if (e !is JsonPrimitive || !e.isString) {
                err(path, "must be text in quotes (got ${short(e)}).")
                return null
            }
            val s = e.content
            if (s.isBlank() && min > 0) {
                err(path, "is empty.")
                return null
            }
            if (s.length !in min..max) {
                err(path, "must be at most $max characters (got ${s.length}).")
                return null
            }
            return s
        }

        fun strList(o: JsonObject, key: String, path: String, maxItems: Int, maxLen: Int) {
            val a = arr(o, key, path, required = false, sizes = 0..maxItems) ?: return
            a.forEachIndexed { i, e ->
                when {
                    e !is JsonPrimitive || !e.isString -> err("$path[$i]", "must be text in quotes (got ${short(e)}).")
                    e.content.isBlank() -> err("$path[$i]", "is empty.")
                    e.content.length > maxLen ->
                        err(
                            "$path[$i]",
                            "must be at most $maxLen characters (got ${e.content.length}).",
                        )
                }
            }
        }

        fun arr(o: JsonObject, key: String, path: String, required: Boolean, sizes: IntRange): JsonArray? {
            val e =
                o[key] ?: run {
                    if (required) err(path, "is missing.")
                    return null
                }
            if (e !is JsonArray) {
                err(path, "must be a list [ … ] (got ${short(e)}).")
                return null
            }
            if (e.size !in sizes) {
                val what = if (sizes.first == sizes.last) "${sizes.first}" else "${sizes.first} to ${sizes.last}"
                err(path, "must have $what items (got ${e.size}).")
                return if (e.size > sizes.last) e else null
            }
            return e
        }

        fun int(o: JsonObject, key: String, path: String, required: Boolean, range: IntRange): Int? {
            val e =
                o[key] ?: run {
                    if (required) err(path, "is missing.")
                    return null
                }
            val n =
                wholeNumber(e) ?: run {
                    err(path, "must be a whole number (got ${short(e)}).")
                    return null
                }
            if (n !in range) {
                err(path, "must be from ${range.first} to ${range.last} (got $n).")
                return null
            }
            return n
        }

        fun num(
            o: JsonObject,
            key: String,
            path: String,
            required: Boolean,
            rule: String,
            ok: (Double) -> Boolean,
        ): Double? {
            val e =
                o[key] ?: run {
                    if (required) err(path, "is missing.")
                    return null
                }
            val n =
                (e as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull ?: run {
                    err(path, "must be a number (got ${short(e)}).")
                    return null
                }
            if (!ok(n)) {
                err(path, "must be $rule (got ${e.content}).")
                return null
            }
            return n
        }

        fun bool(o: JsonObject, key: String, path: String, required: Boolean): Boolean? {
            val e =
                o[key] ?: run {
                    if (required) err(path, "is missing. Use true or false.")
                    return null
                }
            return (e as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull ?: run {
                err(path, "must be true or false (got ${short(e)}).")
                null
            }
        }

        fun <E> enum(o: JsonObject, key: String, path: String, required: Boolean, values: Map<String, E>): E? {
            val e =
                o[key] ?: run {
                    if (required) err(path, "is missing. Use one of: ${values.keys.joinToString(", ")}.")
                    return null
                }
            val s = (e as? JsonPrimitive)?.takeIf { it.isString }?.content
            return values[s] ?: run {
                err(path, "must be one of: ${values.keys.joinToString(", ")} (got ${short(e)}).")
                null
            }
        }

        fun wholeNumber(e: JsonElement): Int? {
            val p = e as? JsonPrimitive ?: return null
            if (p.isString) return null
            // "3" yes; "3.0" or "3.5" no: counts are whole numbers (DECISIONS P2).
            if (!Regex("^-?\\d+$").matches(p.content)) return null
            return p.longOrNull?.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()
        }

        fun short(e: JsonElement): String {
            val s = e.toString()
            return if (s.length > 40) s.take(37) + "…" else s
        }
    }

    internal fun editDistance(a: String, b: String): Int {
        val d = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = d[0]
            d[0] = i
            for (j in 1..b.length) {
                val tmp = d[j]
                d[j] = minOf(d[j] + 1, d[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = tmp
            }
        }
        return d[b.length]
    }
}
