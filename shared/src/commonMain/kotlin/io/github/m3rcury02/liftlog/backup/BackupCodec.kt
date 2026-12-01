package io.github.m3rcury02.liftlog.backup

import io.github.m3rcury02.liftlog.plan.LiftPlan
import io.github.m3rcury02.liftlog.plan.PlanValidator
import io.github.m3rcury02.liftlog.plan.Problem
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

data class BackupCheck(val backup: Backup?, val errors: List<Problem>) {
    val ok: Boolean get() = backup != null && errors.isEmpty()
}

/** Reads and writes `liftlog-backup/1` strictly (DECISIONS P11): unknown keys are errors. */
object BackupCodec {
    private val json =
        Json {
            ignoreUnknownKeys = false
            explicitNulls = false
            encodeDefaults = false
            prettyPrint = true
            prettyPrintIndent = "  "
        }

    private val ROOT_KEYS = setOf("format", "exported_at", "settings", "exercises", "plan", "log")
    private val SETTINGS_KEYS = setOf("block_start", "early_deload_week")
    private val EXERCISE_KEYS = setOf("id", "name", "load", "increment_kg", "bar_kg", "unilateral", "swaps", "archived")
    private val ENTRY_KEYS = setOf("exercise", "date", "day", "sets", "t")
    private val SET_KEYS = setOf("weight_kg", "reps", "rir")
    private val LOADS = mapOf("total" to 0, "per_dumbbell" to 1, "bodyweight_plus" to 2, "assisted" to 3)
    private val EXERCISE_ID = Regex("^[a-z0-9]+(-[a-z0-9]+)*$")
    private val DATE = Regex("""^\d{4}-\d{2}-\d{2}$""")

    fun encode(backup: Backup): String = json.encodeToString(Backup.serializer(), backup)

    fun parse(text: String): BackupCheck {
        val root =
            try {
                json.parseToJsonElement(text.trimStart(Char(0xFEFF)))
            } catch (e: SerializationException) {
                return BackupCheck(
                    null,
                    listOf(Problem("", "This isn't a Restbell backup: the file isn't valid JSON.")),
                )
            }
        val w = PlanValidator.Walker("")
        val o = root as? JsonObject ?: return BackupCheck(null, listOf(Problem("", "This isn't a Restbell backup.")))
        val format = (o["format"] as? JsonPrimitive)?.content
        if (format != Backup.FORMAT) {
            return BackupCheck(
                null,
                listOf(
                    Problem(
                        "format",
                        "must be \"${Backup.FORMAT}\" (got ${o["format"]}). This isn't a Restbell backup.",
                    ),
                ),
            )
        }
        w.keys(o, "", ROOT_KEYS)
        w.str(o, "exported_at", "exported_at", required = false, max = 40)

        (o["settings"])?.let { s ->
            w.obj(s, "settings")?.let { so ->
                w.keys(so, "settings", SETTINGS_KEYS)
                date(w, so["block_start"], "settings.block_start", nullable = true)
                date(w, so["early_deload_week"], "settings.early_deload_week", nullable = true)
            }
        }

        val ids = mutableSetOf<String>()
        w.arr(o, "exercises", "exercises", required = true, sizes = 0..1000)?.forEachIndexed { i, e ->
            val p = "exercises[$i]"
            val eo = w.obj(e, p) ?: return@forEachIndexed
            w.keys(eo, p, EXERCISE_KEYS)
            val id = w.str(eo, "id", "$p.id", required = true, max = 40)
            if (id != null) {
                if (!EXERCISE_ID.matches(id)) w.err("$p.id", "\"$id\" isn't a valid exercise id.")
                if (!ids.add(id)) w.err("$p.id", "\"$id\" is listed twice.")
            }
            w.str(eo, "name", "$p.name", required = true, max = 60)
            w.enum(eo, "load", "$p.load", required = true, LOADS)
            w.num(eo, "increment_kg", "$p.increment_kg", required = true, "more than 0 and at most 50") {
                it > 0 &&
                    it <= 50
            }
            w.num(eo, "bar_kg", "$p.bar_kg", required = false, "from 0 to 50") { it in 0.0..50.0 }
            w.bool(eo, "unilateral", "$p.unilateral", required = false)
            w.strList(eo, "swaps", "$p.swaps", maxItems = 4, maxLen = 40)
            w.bool(eo, "archived", "$p.archived", required = false)
        }

        w.arr(o, "log", "log", required = true, sizes = 0..1_000_000)?.forEachIndexed { i, e ->
            val p = "log[$i]"
            val eo = w.obj(e, p) ?: return@forEachIndexed
            w.keys(eo, p, ENTRY_KEYS)
            val ex = w.str(eo, "exercise", "$p.exercise", required = true, max = 40)
            if (ex != null && ex !in ids) w.err("$p.exercise", "\"$ex\" isn't in \"exercises\".")
            date(w, eo["date"], "$p.date", nullable = false)
            w.str(eo, "day", "$p.day", required = true, max = 8)
            val t = eo["t"]
            if (t == null || (t as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull?.takeIf { it >= 0 } == null) {
                w.err("$p.t", "must be a time in epoch milliseconds (got ${t ?: "nothing"}).")
            }
            w.arr(eo, "sets", "$p.sets", required = true, sizes = 1..30)?.forEachIndexed { si, s ->
                val sp = "$p.sets[$si]"
                val so = w.obj(s, sp) ?: return@forEachIndexed
                w.keys(so, sp, SET_KEYS)
                w.num(so, "weight_kg", "$sp.weight_kg", required = true, "from 0 to 1000") { it in 0.0..1000.0 }
                w.int(so, "reps", "$sp.reps", required = true, 1..999)
                val rir = so["rir"]
                if (rir != null && rir !is JsonNull) w.int(so, "rir", "$sp.rir", required = false, 0..9)
            }
        }

        val plan = o["plan"]?.takeIf { it !is JsonNull }
        val planCheck = plan?.let { PlanValidator.validateElement(it, "plan") }
        val errors = w.errors + planCheck?.errors.orEmpty()
        if (errors.isNotEmpty()) return BackupCheck(null, errors)

        return try {
            BackupCheck(json.decodeFromJsonElement(Backup.serializer(), root), emptyList())
        } catch (e: SerializationException) {
            BackupCheck(null, listOf(Problem("", "Couldn't read the backup: ${e.message}")))
        } catch (e: IllegalArgumentException) {
            BackupCheck(null, listOf(Problem("", "Couldn't read the backup: ${e.message}")))
        }
    }

    private fun date(w: PlanValidator.Walker, e: JsonElement?, path: String, nullable: Boolean) {
        if (e == null || e is JsonNull) {
            if (!nullable) w.err(path, "is missing. Use a date like \"2026-09-28\".")
            return
        }
        val s = (e as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (s == null || !DATE.matches(s) || runCatching { LocalDate.parse(s) }.isFailure) {
            w.err(path, "must be a date like \"2026-09-28\" (got $e).")
        }
    }

    /** The plan a backup carries, if any (already validated by [parse]). */
    fun planOf(backup: Backup): LiftPlan? = backup.plan
}
