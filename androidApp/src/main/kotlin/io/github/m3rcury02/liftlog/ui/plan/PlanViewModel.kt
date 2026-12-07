package io.github.m3rcury02.liftlog.ui.plan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.m3rcury02.liftlog.AppContainer
import io.github.m3rcury02.liftlog.data.CurrentPlan
import io.github.m3rcury02.liftlog.data.ExerciseEntity
import io.github.m3rcury02.liftlog.data.Mappers
import io.github.m3rcury02.liftlog.data.PlanVersionEntity
import io.github.m3rcury02.liftlog.plan.ConversionPrompt
import io.github.m3rcury02.liftlog.plan.LiftPlan
import io.github.m3rcury02.liftlog.plan.LifterProfile
import io.github.m3rcury02.liftlog.plan.PlanDiff
import io.github.m3rcury02.liftlog.plan.PlanRemap
import io.github.m3rcury02.liftlog.plan.PlanRequest
import io.github.m3rcury02.liftlog.plan.PlanSummary
import io.github.m3rcury02.liftlog.plan.PlanValidator
import io.github.m3rcury02.liftlog.plan.Problem
import io.github.m3rcury02.liftlog.plan.StarterPlan
import io.github.m3rcury02.liftlog.plan.UserEdits
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * A plan that passed validation, under review before Accept (SPEC 4, 8 screen 6). [choices]
 * holds the answer for each possible duplicate: the old id to treat it as, or null to keep it
 * separate.
 */
data class Review(
    val original: LiftPlan,
    val current: LiftPlan?,
    val known: List<PlanDiff.Known>,
    val validatorWarnings: List<Problem>,
    val choices: Map<String, String?> = emptyMap(),
    /** Fields the user changed by hand, per exercise. */
    val edited: Map<String, Set<String>> = emptyMap(),
    /** Hand-edited fields where the user chose the new plan's value ("exerciseId|field"). */
    val takeTheirs: Set<String> = emptySet(),
) {
    /** The plan with every "same lift" choice applied. */
    val remapped: LiftPlan by lazy {
        choices.entries.fold(original) { p, (newId, oldId) ->
            if (oldId != null && PlanRemap.blockedReason(p, newId, oldId) == null) PlanRemap.apply(p, newId, oldId) else p
        }
    }

    /** Where the new plan disagrees with a value the user set by hand (SPEC 8 screen 7). */
    val conflicts: List<UserEdits.Conflict> by lazy {
        current?.let { UserEdits.conflicts(it, remapped, edited) }.orEmpty()
    }

    /** What will be accepted: remaps applied, and "keep mine" values put back. */
    val plan: LiftPlan by lazy {
        val keep = conflicts.filter { key(it) !in takeTheirs }
        if (current == null || keep.isEmpty()) remapped else UserEdits.keepMine(current, remapped, keep)
    }

    /** The hand-edit flags after accepting: fields where the new value was taken are cleared. */
    val editedAfter: Map<String, Set<String>> by lazy {
        edited.mapValues { (id, fields) -> fields.filterNot { "$id|$it" in takeTheirs }.toSet() }
    }

    /** Duplicates as found in the plan as pasted, so choices can be changed back. */
    val duplicates: List<PlanDiff.New> by lazy {
        PlanDiff.compare(current, original, known).new.filter { it.possibleDuplicates.isNotEmpty() }
    }

    val diff: PlanDiff by lazy { PlanDiff.compare(current, plan, known) }

    val summary: PlanSummary by lazy { PlanSummary.of(plan) }

    fun blockedReason(newId: String, oldId: String): String? = PlanRemap.blockedReason(original, newId, oldId)

    companion object {
        fun key(c: UserEdits.Conflict) = "${c.exerciseId}|${c.field}"
    }
}

class PlanViewModel(private val c: AppContainer, private val now: () -> Long = System::currentTimeMillis) : ViewModel() {
    val current: StateFlow<CurrentPlan?> = c.plans.current.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val versions: StateFlow<List<PlanVersionEntity>> = c.plans.versions.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val exercises: StateFlow<List<ExerciseEntity>> = c.plans.exercises.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    var pasted by mutableStateOf("")
    var problems by mutableStateOf<List<Problem>>(emptyList())
    var review by mutableStateOf<Review?>(null)
    var busy by mutableStateOf(false)

    /** The ready-made plan under review, if that's where the review came from: Back returns to the list. */
    var starter by mutableStateOf<String?>(null)
        private set

    /** Start an import, optionally with text already in the box (an old version, a backup's plan). */
    fun startImport(text: String = "") {
        starter = null
        pasted = text
        problems = emptyList()
        review = null
        if (text.isNotBlank()) check()
    }

    /** Review a ready-made plan (DECISIONS P72): the same check, summary, diff and Accept as any import. */
    fun startStarter(s: StarterPlan) {
        startImport(s.json)
        starter = s.id
    }

    /** Extract, validate, then summary and diff (SPEC 3.1–3.3, 4). Nothing is saved here. */
    fun check() {
        val r = PlanValidator.validatePasted(pasted)
        if (!r.ok) {
            problems = r.errors
            review = null
            return
        }
        problems = emptyList()
        review =
            Review(
                original = r.plan!!,
                current = current.value?.plan,
                known = exercises.value.map { PlanDiff.Known(it.id, it.name, it.archived) },
                validatorWarnings = r.warnings,
                edited = editedFlags(),
            )
    }

    /** Fields the user changed by hand, per exercise, as the database last reported them. */
    fun editedFlags(): Map<String, Set<String>> =
        exercises.value.associate { it.id to Mappers.decodeList(it.userEditedFields).toSet() }.filterValues { it.isNotEmpty() }

    fun choose(newId: String, oldId: String?) {
        val r = review ?: return
        review = r.copy(choices = r.choices + (newId to oldId))
    }

    /** "Keep mine" (false) or "Take the new plan's" (true) for a hand-edited field. */
    fun takeTheirs(c: UserEdits.Conflict, theirs: Boolean) {
        val r = review ?: return
        val k = Review.key(c)
        review = r.copy(takeTheirs = if (theirs) r.takeTheirs + k else r.takeTheirs - k)
    }

    fun backToPaste() {
        review = null
    }

    /** Accept: a new plan version. Logs are never touched; a safety copy is written first. */
    fun accept(onDone: (String) -> Unit) {
        val r = review ?: return
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                c.plans.acceptImport(r.plan, now(), r.editedAfter)
                val n = versions.value.size + 1
                review = null
                pasted = ""
                starter = null
                onDone("Plan accepted: version $n. Your history is unchanged.")
            } finally {
                busy = false
            }
        }
    }

    fun exportJson(): String? = current.value?.plan?.let(PlanValidator::encode)

    private fun template(): String = c.appContext.assets.open(PROMPT_ASSET).bufferedReader().use { it.readText() }

    fun conversionPrompt(): String = ConversionPrompt.fill(template(), exportJson())

    /** The plan helper's message for the AI (DECISIONS P67), with the current plan in it. */
    fun helperPrompt(r: PlanRequest): String = ConversionPrompt.build(template(), exportJson(), r)

    /** The lifter's answers from last time (DECISIONS P70), or none. */
    fun savedProfile(): LifterProfile = LifterProfile.decode(c.prefs.lifterProfile)

    fun saveProfile(p: LifterProfile) {
        c.prefs.lifterProfile = if (p.isEmpty) null else LifterProfile.encode(p)
    }

    /** What to send back to the AI when its answer didn't pass the checks. */
    fun fixMessage(): String = ConversionPrompt.fixMessage(problems)

    suspend fun versionJson(id: Long): String? = c.plans.version(id)?.let(PlanValidator::encode)

    companion object {
        const val PROMPT_ASSET = "plan-import-prompt.md"

        fun factory(c: AppContainer) =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = PlanViewModel(c) as T
            }
    }
}
